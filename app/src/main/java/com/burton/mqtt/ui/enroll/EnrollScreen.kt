package com.burton.mqtt.ui.enroll

import android.Manifest
import android.content.pm.PackageManager
import android.os.Build
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBarsPadding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.input.KeyboardType
import androidx.compose.ui.text.input.PasswordVisualTransformation
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.hilt.navigation.compose.hiltViewModel
import androidx.lifecycle.ViewModel
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewModelScope
import com.burton.mqtt.data.api.ApiException
import com.burton.mqtt.data.ble.ShellyScanner
import com.burton.mqtt.data.ble.ShellySession
import com.burton.mqtt.di.SignedOutBus
import com.burton.mqtt.domain.EnrollmentException
import com.burton.mqtt.domain.EnrollPlug
import com.burton.mqtt.domain.Plug
import com.burton.mqtt.domain.ShellyIdentity
import com.burton.mqtt.domain.ShellySighting
import com.burton.mqtt.domain.isGen4Plug
import com.burton.mqtt.domain.provisionAllowsRpc
import com.burton.mqtt.domain.suggestedPlugName
import com.burton.mqtt.domain.wifiNeedsSetup
import com.burton.mqtt.ui.components.EmptyStateCard
import com.burton.mqtt.ui.theme.BurtonBlack
import com.burton.mqtt.ui.theme.BurtonCharcoal
import com.burton.mqtt.ui.theme.BurtonDanger
import com.burton.mqtt.ui.theme.BurtonIvory
import com.burton.mqtt.ui.theme.BurtonLine
import com.burton.mqtt.ui.theme.BurtonMute
import com.burton.mqtt.ui.theme.BurtonSand
import dagger.hilt.android.lifecycle.HiltViewModel
import dagger.hilt.android.qualifiers.ApplicationContext
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import javax.inject.Inject
import android.content.Context

data class EnrollUi(
    val scanning: Boolean = false,
    val devices: List<ShellySighting> = emptyList(),
    val selected: ShellySighting? = null,
    val needsWifi: Boolean = false,
    val name: String = "",
    val ssid: String = "",
    val wifiPassword: String = "",
    val step: String? = null,
    val error: String? = null,
    val done: Plug? = null,
)

@HiltViewModel
class EnrollViewModel @Inject constructor(
    @ApplicationContext private val context: Context,
    private val scanner: ShellyScanner,
    private val enroll: EnrollPlug,
    private val signedOut: SignedOutBus,
) : ViewModel() {
    private val _ui = MutableStateFlow(EnrollUi())
    val ui = _ui.asStateFlow()
    private var scanJob: Job? = null
    private var session: ShellySession? = null

    fun startScan() {
        session?.close()
        session = null
        scanJob?.cancel()
        _ui.value = EnrollUi(scanning = true)
        scanJob = viewModelScope.launch {
            try {
                scanner.scan().collect { devices ->
                    _ui.update { it.copy(devices = devices, scanning = true, error = null) }
                }
            } catch (error: Exception) {
                _ui.update {
                    it.copy(scanning = false, error = error.message ?: "Bluetooth scan failed.")
                }
            }
        }
    }

    fun select(sighting: ShellySighting) {
        scanJob?.cancel()
        session?.close()
        _ui.update {
            it.copy(scanning = false, selected = sighting, step = "Connecting", error = null, done = null)
        }
        val link = ShellySession(context, sighting.address)
        session = link
        viewModelScope.launch {
            try {
                link.open()
                val identity = link.identity()
                val rejection = rejection(identity)
                if (rejection != null) {
                    link.close()
                    session = null
                    _ui.update { it.copy(step = null, error = rejection, selected = null) }
                    return@launch
                }
                val needsWifi = wifiNeedsSetup(link.stationIp())
                _ui.update {
                    it.copy(
                        step = null,
                        needsWifi = needsWifi,
                        name = suggestedPlugName(identity),
                    )
                }
            } catch (error: Exception) {
                link.close()
                session = null
                _ui.update {
                    it.copy(
                        step = null,
                        selected = null,
                        error = error.message ?: "Could not connect to the plug.",
                    )
                }
            }
        }
    }

    fun name(value: String) = _ui.update { it.copy(name = value, error = null) }
    fun ssid(value: String) = _ui.update { it.copy(ssid = value, error = null) }
    fun wifiPassword(value: String) = _ui.update { it.copy(wifiPassword = value, error = null) }

    fun connect() {
        val link = session ?: return
        val state = _ui.value
        if (state.step != null) return
        viewModelScope.launch {
            try {
                _ui.update { it.copy(step = "Saving the plug", error = null) }
                val plug = enroll.run(
                    link = link,
                    name = state.name,
                    ssid = state.ssid,
                    wifiPassword = state.wifiPassword,
                )
                link.close()
                session = null
                val message = if (plug.online) {
                    "${plug.name} is online."
                } else {
                    "${plug.name} is saved. It has not come online yet."
                }
                _ui.update {
                    it.copy(
                        step = message,
                        done = plug,
                        error = null,
                        selected = null,
                        devices = emptyList(),
                        scanning = false,
                    )
                }
            } catch (error: Exception) {
                if (error is ApiException && error.code == 401) signedOut.emit()
                link.close()
                session = null
                _ui.update {
                    it.copy(
                        step = null,
                        selected = null,
                        error = error.message ?: "Could not enroll the plug.",
                    )
                }
            }
        }
    }

    override fun onCleared() {
        scanJob?.cancel()
        session?.close()
        super.onCleared()
    }

    private fun rejection(identity: ShellyIdentity): String? = when {
        !isGen4Plug(identity.gen, identity.app, identity.model) -> "This is not a Shelly Plug Gen4."
        !provisionAllowsRpc(identity.provision) ->
            "The plug's setup window is closed. Reset its network, power it on, and scan again."
        else -> null
    }
}

@Composable
fun EnrollScreen(
    onBack: () -> Unit,
    onDone: () -> Unit,
    viewModel: EnrollViewModel = hiltViewModel(),
) {
    val context = LocalContext.current
    var permitted by remember { mutableStateOf(hasBlePermission(context)) }
    val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestMultiplePermissions()) {
        permitted = hasBlePermission(context)
    }
    val ui by viewModel.ui.collectAsStateWithLifecycle()
    DisposableEffect(permitted) {
        if (permitted && ui.selected == null && ui.done == null) viewModel.startScan()
        onDispose { }
    }
    Column(
        modifier = Modifier
            .fillMaxSize()
            .statusBarsPadding()
            .navigationBarsPadding()
            .padding(horizontal = 20.dp, vertical = 20.dp)
            .verticalScroll(rememberScrollState()),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Text("Find a plug", style = MaterialTheme.typography.headlineLarge, color = BurtonIvory)
        Text(
            "Power the plug and scan within 15 minutes of a network reset.",
            style = MaterialTheme.typography.bodyLarge,
            color = BurtonMute,
        )
        when {
            !permitted -> EmptyStateCard(
                title = "Bluetooth is required",
                action = "Allow Bluetooth",
                onClick = { launcher.launch(blePermissions()) },
            )
            ui.done != null -> Unit
            ui.selected != null -> EnrollForm(ui, viewModel)
            ui.devices.isEmpty() -> {
                if (ui.scanning) {
                    Text("Looking for Shelly plugs", color = BurtonMute)
                } else {
                    EmptyStateCard(title = "No plugs nearby")
                }
            }
            else -> ui.devices.forEach { device ->
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .background(BurtonCharcoal, RoundedCornerShape(14.dp))
                        .clickable { viewModel.select(device) }
                        .padding(horizontal = 16.dp, vertical = 14.dp),
                ) {
                    Text(device.name, style = MaterialTheme.typography.titleMedium, color = BurtonIvory)
                    Text(device.address, style = MaterialTheme.typography.bodyMedium, color = BurtonMute)
                }
            }
        }
        ui.step?.let { Text(it, color = BurtonSand, style = MaterialTheme.typography.bodyLarge) }
        ui.error?.let { Text(it, color = BurtonDanger, style = MaterialTheme.typography.bodyMedium) }
        if (ui.done != null) {
            TextButton(onClick = onDone) { Text("Back to plugs", color = BurtonSand) }
        } else {
            TextButton(onClick = onBack) { Text("Cancel", color = BurtonMute) }
        }
    }
}

@Composable
private fun EnrollForm(ui: EnrollUi, viewModel: EnrollViewModel) {
    val colors = OutlinedTextFieldDefaults.colors(
        focusedTextColor = BurtonIvory,
        unfocusedTextColor = BurtonIvory,
        focusedBorderColor = BurtonSand,
        unfocusedBorderColor = BurtonLine,
        focusedLabelColor = BurtonSand,
        unfocusedLabelColor = BurtonMute,
        cursorColor = BurtonSand,
    )
    Text(ui.selected?.name.orEmpty(), color = BurtonIvory, style = MaterialTheme.typography.titleMedium)
    OutlinedTextField(
        value = ui.name,
        onValueChange = viewModel::name,
        label = { Text("Name") },
        singleLine = true,
        modifier = Modifier.fillMaxWidth(),
        colors = colors,
    )
    if (ui.needsWifi) {
        OutlinedTextField(
            value = ui.ssid,
            onValueChange = viewModel::ssid,
            label = { Text("Wi-Fi name") },
            singleLine = true,
            modifier = Modifier.fillMaxWidth(),
            colors = colors,
        )
        OutlinedTextField(
            value = ui.wifiPassword,
            onValueChange = viewModel::wifiPassword,
            label = { Text("Wi-Fi password") },
            singleLine = true,
            visualTransformation = PasswordVisualTransformation(),
            keyboardOptions = KeyboardOptions(keyboardType = KeyboardType.Password),
            modifier = Modifier.fillMaxWidth(),
            colors = colors,
        )
    }
    val busy = ui.step != null
    Button(
        onClick = viewModel::connect,
        enabled = !busy && ui.name.isNotBlank() && (!ui.needsWifi || ui.ssid.isNotBlank()),
        modifier = Modifier.fillMaxWidth(),
        colors = ButtonDefaults.buttonColors(
            containerColor = BurtonSand,
            contentColor = BurtonBlack,
            disabledContainerColor = BurtonLine,
            disabledContentColor = BurtonMute,
        ),
    ) {
        if (busy) {
            CircularProgressIndicator(color = BurtonBlack, strokeWidth = 2.dp)
        } else {
            Text("Connect")
        }
    }
}

private fun blePermissions(): Array<String> =
    if (Build.VERSION.SDK_INT >= 31) {
        arrayOf(Manifest.permission.BLUETOOTH_SCAN, Manifest.permission.BLUETOOTH_CONNECT)
    } else {
        arrayOf(Manifest.permission.ACCESS_FINE_LOCATION)
    }

private fun hasBlePermission(context: android.content.Context): Boolean =
    blePermissions().all {
        ContextCompat.checkSelfPermission(context, it) == PackageManager.PERMISSION_GRANTED
    }
