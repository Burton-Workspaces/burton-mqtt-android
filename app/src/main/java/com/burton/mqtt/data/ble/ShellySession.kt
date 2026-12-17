package com.burton.mqtt.data.ble

import android.annotation.SuppressLint
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothGatt
import android.bluetooth.BluetoothGattCallback
import android.bluetooth.BluetoothGattCharacteristic
import android.bluetooth.BluetoothGattDescriptor
import android.bluetooth.BluetoothManager
import android.bluetooth.BluetoothProfile
import android.content.Context
import android.os.Build
import android.os.Handler
import android.os.HandlerThread
import com.burton.mqtt.domain.EnrollmentException
import com.burton.mqtt.domain.MqttSettings
import com.burton.mqtt.domain.ShellyIdentity
import com.burton.mqtt.domain.ShellyLink
import kotlinx.coroutines.TimeoutCancellationException
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.withTimeout
import org.json.JSONObject
import java.util.UUID

/**
 * Shelly mOS RPC over GATT. Request length is a 4-byte big-endian write on the
 * TX control characteristic, then the JSON payload on the data characteristic.
 * The response length arrives as a notify on RX control; the body is read from
 * the data characteristic.
 */
@SuppressLint("MissingPermission")
class ShellySession(
    context: Context,
    private val address: String,
) : ShellyLink {
    private val appContext = context.applicationContext
    private val events = Channel<GattEvent>(Channel.UNLIMITED)
    private val thread = HandlerThread("shelly-ble-$address").apply { start() }
    private var gatt: BluetoothGatt? = null
    private var dataChar: BluetoothGattCharacteristic? = null
    private var txChar: BluetoothGattCharacteristic? = null
    private var rxChar: BluetoothGattCharacteristic? = null
    private var mtu = 23
    private var nextId = 1
    private var opened = false
    private var closed = false

    suspend fun open() {
        if (opened) return
        val manager = appContext.getSystemService(BluetoothManager::class.java)
            ?: throw EnrollmentException("Turn Bluetooth on to find the plug.")
        val adapter = manager.adapter ?: throw EnrollmentException("Turn Bluetooth on to find the plug.")
        val device = adapter.getRemoteDevice(address)
        val callback = object : BluetoothGattCallback() {
            override fun onConnectionStateChange(gatt: BluetoothGatt, status: Int, newState: Int) {
                events.trySend(GattEvent.Connection(newState == BluetoothProfile.STATE_CONNECTED, status))
                if (newState == BluetoothProfile.STATE_CONNECTED && status == BluetoothGatt.GATT_SUCCESS) {
                    gatt.discoverServices()
                }
            }

            override fun onServicesDiscovered(gatt: BluetoothGatt, status: Int) {
                events.trySend(GattEvent.Services(status))
            }

            override fun onMtuChanged(gatt: BluetoothGatt, mtu: Int, status: Int) {
                events.trySend(GattEvent.Mtu(mtu, status))
            }

            override fun onCharacteristicWrite(
                gatt: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic,
                status: Int,
            ) {
                events.trySend(GattEvent.Written(characteristic.uuid, status))
            }

            override fun onDescriptorWrite(
                gatt: BluetoothGatt,
                descriptor: BluetoothGattDescriptor,
                status: Int,
            ) {
                events.trySend(GattEvent.Descriptor(status))
            }

            @Deprecated("Deprecated in Java")
            override fun onCharacteristicRead(
                gatt: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic,
                status: Int,
            ) {
                if (Build.VERSION.SDK_INT < 33) {
                    events.trySend(
                        GattEvent.Read(characteristic.uuid, characteristic.value ?: ByteArray(0), status),
                    )
                }
            }

            override fun onCharacteristicRead(
                gatt: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic,
                value: ByteArray,
                status: Int,
            ) {
                if (Build.VERSION.SDK_INT >= 33) {
                    events.trySend(GattEvent.Read(characteristic.uuid, value, status))
                }
            }

            @Deprecated("Deprecated in Java")
            override fun onCharacteristicChanged(
                gatt: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic,
            ) {
                if (Build.VERSION.SDK_INT < 33) {
                    events.trySend(GattEvent.Notify(characteristic.uuid, characteristic.value ?: ByteArray(0)))
                }
            }

            override fun onCharacteristicChanged(
                gatt: BluetoothGatt,
                characteristic: BluetoothGattCharacteristic,
                value: ByteArray,
            ) {
                if (Build.VERSION.SDK_INT >= 33) {
                    events.trySend(GattEvent.Notify(characteristic.uuid, value))
                }
            }
        }
        val connection = device.connectGatt(
            appContext,
            false,
            callback,
            BluetoothDevice.TRANSPORT_LE,
            BluetoothDevice.PHY_LE_1M_MASK,
            Handler(thread.looper),
        ) ?: run {
            close()
            throw EnrollmentException("Could not connect to the plug.")
        }
        gatt = connection
        try {
            val connected = awaitEvent(15_000) { it is GattEvent.Connection } as GattEvent.Connection
            if (!connected.up || connected.status != BluetoothGatt.GATT_SUCCESS) {
                throw EnrollmentException("Could not connect to the plug.")
            }
            val services = awaitEvent(10_000) { it is GattEvent.Services } as GattEvent.Services
            if (services.status != BluetoothGatt.GATT_SUCCESS) {
                throw EnrollmentException("Could not read the plug's Bluetooth services.")
            }
            val service = gatt?.getService(SERVICE)
                ?: throw EnrollmentException("This device does not expose Shelly Bluetooth RPC.")
            dataChar = service.getCharacteristic(DATA)
            txChar = service.getCharacteristic(TX)
            rxChar = service.getCharacteristic(RX)
            if (dataChar == null || txChar == null || rxChar == null) {
                throw EnrollmentException("This device does not expose Shelly Bluetooth RPC.")
            }
            gatt?.requestMtu(247)
            val mtuEvent = awaitEvent(5_000) { it is GattEvent.Mtu } as GattEvent.Mtu
            if (mtuEvent.status == BluetoothGatt.GATT_SUCCESS) mtu = mtuEvent.mtu
            enableNotify(rxChar!!)
            opened = true
        } catch (error: Exception) {
            close()
            if (error is EnrollmentException) throw error
            throw EnrollmentException(error.message ?: "Could not connect to the plug.")
        }
    }

    fun close() {
        if (closed) return
        closed = true
        opened = false
        gatt?.close()
        gatt = null
        thread.quitSafely()
    }

    override suspend fun identity(): ShellyIdentity {
        val response = call("Shelly.GetDeviceInfo", JSONObject())
        val result = response.optJSONObject("result") ?: response
        val rawName = result.optString("name")
        return ShellyIdentity(
            id = result.optString("id"),
            name = rawName,
            gen = if (result.has("gen") && !result.isNull("gen")) result.getInt("gen") else null,
            app = result.optString("app"),
            model = result.optString("model"),
            provision = result.optString("provision").ifBlank { null },
        )
    }

    override suspend fun stationIp(): String? {
        val response = call("Wifi.GetStatus", JSONObject())
        val result = response.optJSONObject("result") ?: response
        val ip = result.optString("sta_ip")
        return ip.takeIf { it.isNotBlank() && !it.equals("null", ignoreCase = true) }
    }

    override suspend fun setMqtt(settings: MqttSettings, password: String) {
        val config = JSONObject(
            ShellyFrames.mqttConfig(
                server = settings.server,
                user = settings.user,
                pass = password,
                topicPrefix = settings.topicPrefix,
                tls = settings.tls,
            ),
        )
        val response = call("Mqtt.SetConfig", JSONObject().put("config", config))
        if (response.has("error")) {
            throw EnrollmentException("The plug rejected the MQTT settings.")
        }
    }

    override suspend fun setWifi(ssid: String, password: String) {
        val sta = JSONObject()
            .put("enable", true)
            .put("ssid", ssid)
            .put("pass", password)
        val response = call("Wifi.SetConfig", JSONObject().put("config", JSONObject().put("sta", sta)))
        if (response.has("error")) {
            throw EnrollmentException("The plug rejected the Wi-Fi settings.")
        }
    }

    override suspend fun reboot() {
        try {
            call("Shelly.Reboot", JSONObject().put("delay_ms", 500))
        } catch (error: Exception) {
            val dropped = error is EnrollmentException && error.message == "The plug disconnected."
            if (error !is TimeoutCancellationException && !dropped) throw error
        }
    }

    private suspend fun call(method: String, params: JSONObject): JSONObject {
        val id = nextId++
        val payload = ShellyFrames.request(id, method, params.toString()).toByteArray(Charsets.UTF_8)
        val tx = txChar ?: throw EnrollmentException("The plug disconnected.")
        val data = dataChar ?: throw EnrollmentException("The plug disconnected.")
        write(tx, ShellyFrames.lengthPrefix(payload.size))
        val chunkSize = (mtu - 3).coerceAtLeast(20)
        for (chunk in ShellyFrames.chunks(payload, chunkSize)) {
            write(data, chunk)
        }
        val notify = awaitEvent(15_000) {
            it is GattEvent.Notify && it.uuid == RX && it.value.size >= 4
        } as GattEvent.Notify
        val expected = ShellyFrames.readLength(notify.value)
        if (expected <= 0 || expected > 64 * 1024) {
            throw EnrollmentException("The plug sent an invalid response.")
        }
        val buffer = ByteArray(expected)
        var filled = 0
        while (filled < expected) {
            read(data)
            val read = awaitEvent(8_000) {
                it is GattEvent.Read && it.uuid == DATA
            } as GattEvent.Read
            if (read.status != BluetoothGatt.GATT_SUCCESS || read.value.isEmpty()) {
                throw EnrollmentException("The plug stopped answering.")
            }
            val copy = minOf(read.value.size, expected - filled)
            read.value.copyInto(buffer, filled, 0, copy)
            filled += copy
        }
        val response = JSONObject(buffer.toString(Charsets.UTF_8))
        if (response.has("id") && response.optInt("id") != id) {
            throw EnrollmentException("The plug answered a different request.")
        }
        if (response.has("error")) {
            val message = response.optJSONObject("error")?.optString("message").orEmpty()
            throw EnrollmentException(message.ifBlank { "The plug rejected the request." })
        }
        return response
    }

    private suspend fun write(characteristic: BluetoothGattCharacteristic, value: ByteArray) {
        val gatt = gatt ?: throw EnrollmentException("The plug disconnected.")
        val started = if (Build.VERSION.SDK_INT >= 33) {
            gatt.writeCharacteristic(characteristic, value, BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT) == 0
        } else {
            characteristic.writeType = BluetoothGattCharacteristic.WRITE_TYPE_DEFAULT
            characteristic.value = value
            gatt.writeCharacteristic(characteristic)
        }
        if (!started) throw EnrollmentException("Could not write to the plug.")
        val written = awaitEvent(8_000) {
            it is GattEvent.Written && it.uuid == characteristic.uuid
        } as GattEvent.Written
        if (written.status != BluetoothGatt.GATT_SUCCESS) {
            throw EnrollmentException("The plug rejected a Bluetooth write.")
        }
    }

    private fun read(characteristic: BluetoothGattCharacteristic) {
        val gatt = gatt ?: throw EnrollmentException("The plug disconnected.")
        if (!gatt.readCharacteristic(characteristic)) {
            throw EnrollmentException("Could not read from the plug.")
        }
    }

    private suspend fun enableNotify(characteristic: BluetoothGattCharacteristic) {
        val gatt = gatt ?: throw EnrollmentException("The plug disconnected.")
        if (!gatt.setCharacteristicNotification(characteristic, true)) {
            throw EnrollmentException("Could not listen for the plug's response.")
        }
        val descriptor = characteristic.getDescriptor(CCCD)
            ?: throw EnrollmentException("Could not listen for the plug's response.")
        val value = BluetoothGattDescriptor.ENABLE_NOTIFICATION_VALUE
        val started = if (Build.VERSION.SDK_INT >= 33) {
            gatt.writeDescriptor(descriptor, value) == 0
        } else {
            descriptor.value = value
            gatt.writeDescriptor(descriptor)
        }
        if (!started) throw EnrollmentException("Could not listen for the plug's response.")
        val written = awaitEvent(8_000) { it is GattEvent.Descriptor } as GattEvent.Descriptor
        if (written.status != BluetoothGatt.GATT_SUCCESS) {
            throw EnrollmentException("Could not listen for the plug's response.")
        }
    }

    private suspend fun awaitEvent(timeoutMs: Long, predicate: (GattEvent) -> Boolean): GattEvent {
        return withTimeout(timeoutMs) {
            while (true) {
                val event = events.receive()
                val disconnected = event is GattEvent.Connection && !event.up
                if (disconnected && !predicate(event)) {
                    throw EnrollmentException("The plug disconnected.")
                }
                if (predicate(event)) {
                    return@withTimeout event
                }
            }
            @Suppress("UNREACHABLE_CODE")
            error("unreachable")
        }
    }

    private sealed interface GattEvent {
        data class Connection(val up: Boolean, val status: Int) : GattEvent
        data class Services(val status: Int) : GattEvent
        data class Mtu(val mtu: Int, val status: Int) : GattEvent
        data class Written(val uuid: UUID, val status: Int) : GattEvent
        data class Descriptor(val status: Int) : GattEvent
        data class Read(val uuid: UUID, val value: ByteArray, val status: Int) : GattEvent
        data class Notify(val uuid: UUID, val value: ByteArray) : GattEvent
    }

    companion object {
        val SERVICE: UUID = UUID.fromString("5f6d4f53-5f52-5043-5f53-56435f49445f")
        val DATA: UUID = UUID.fromString("5f6d4f53-5f52-5043-5f64-6174615f5f5f")
        val TX: UUID = UUID.fromString("5f6d4f53-5f52-5043-5f74-785f63746c5f")
        val RX: UUID = UUID.fromString("5f6d4f53-5f52-5043-5f72-785f63746c5f")
        private val CCCD: UUID = UUID.fromString("00002902-0000-1000-8000-00805f9b34fb")
    }
}
