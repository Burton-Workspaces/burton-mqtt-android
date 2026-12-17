# Architecture

The phone is a provisioning client. The plug dials Burton MQTT itself after enrollment. This app does not bridge Bluetooth to the broker.

```
Phone --HTTPS--> mqtt.burton.work  (passphrase session, device create)
Phone --BLE RPC--> Shelly Plug Gen4  (Mqtt.SetConfig, Wifi.SetConfig)
Plug  --MQTT----> mqtt.burton.work
```

## Broker

`POST /api/login` with the passphrase. Requests send the `burton_mqtt_session` cookie and do not send `Origin`. `POST /api/devices` returns the plug id, a one-time MQTT password, and `mqtt.server`, `mqtt.user`, `mqtt.topicPrefix`, and `mqtt.tls`. Later calls use `GET /api/devices`, `GET /api/devices/:id`, and `POST /api/devices/:id/switch`.

If writing the settings to the plug fails, the phone deletes that device so the broker does not keep a password the plug never received. A slow plug that was configured successfully is left in place.

## Bluetooth

GATT service `5f6d4f53-5f52-5043-5f53-56435f49445f`. The phone writes a 4-byte big-endian length to the TX control characteristic, then the JSON payload to the data characteristic in MTU-sized chunks. The plug notifies the response length on the RX control characteristic. The phone reads the body from the data characteristic.

`Mqtt.SetConfig` uses the same fields as the broker enrollment script: `enable`, `server`, `user`, `pass`, `topic_prefix`, `rpc_ntf`, `status_ntf`, `enable_control`, and `ssl_ca: "*"` only when `tls` is true.

## On the phone

The session cookie and server origin live in encrypted preferences. The MQTT password does not. Debug and release installs are separate application ids (`com.burton.mqtt.debug` and `com.burton.mqtt`).
