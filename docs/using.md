# Using the app

## Sign in

The first screen asks for the Burton MQTT server and passphrase. The server defaults to `https://mqtt.burton.work`. Sign-in stores the session cookie on the phone. The passphrase is not saved.

## Plugs

The home screen lists plugs already enrolled on the broker. Each row shows the name, whether the plug is online, and power when the broker has a reading. The switch sends `Switch.Set` through the broker. It stays off while the plug is offline.

An empty list is a card titled **No plugs yet**. Tap **Find a plug**.

## Find a plug

Power the plug and scan within about 15 minutes, before it has joined Wi-Fi. A plug that already finished setup has to be network-reset so Bluetooth RPC is open again.

The scan lists nearby devices whose name starts with Shelly. After you tap one, the phone connects and reads `Shelly.GetDeviceInfo`. Anything that is not a Gen4 plug is refused. A plug whose provisioning state is `complete` or `locked` is refused with a reset hint.

If the plug has no Wi-Fi address, enter the network name and password. The phone writes MQTT settings first, then Wi-Fi, then reboots the plug. The broker host, user, topic, and TLS flag are whatever `POST /api/devices` returned. The MQTT password is sent to the plug once and is not kept.

When the plug already has an address, only the MQTT settings are written.

The screen waits until the broker reports the plug online, or tells you the plug was saved and has not connected yet.
