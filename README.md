# Burton MQTT

Android enrollment for a Shelly Plug Gen4. The phone finds the plug over Bluetooth and writes the MQTT settings from [Burton MQTT](https://github.com/Burton-Workspaces/burton-mqtt). The plug then dials [mqtt.burton.work](https://mqtt.burton.work) on its own. Shelly Cloud is not used.

Signed APKs are published on [GitHub Releases](https://github.com/Burton-Workspaces/burton-mqtt-android/releases). Burton App Hub and Droidify read [burton-app-dist](https://github.com/Burton-Workspaces/burton-app-dist) (`https://burton-workspaces.github.io/burton-app-dist/fdroid/repo`).

## What it does

- **Sign in** — passphrase for mqtt.burton.work. The session cookie stays on the phone.
- **Plugs** — enrolled plugs, with online state, power, and on/off
- **Find a plug** — Bluetooth scan during Shelly's open setup window, then Wi-Fi (when the plug has no address) and `Mqtt.SetConfig`

The broker address, user, topic, and TLS flag come from `POST /api/devices`. The one-time MQTT password is sent to the plug and is not stored.

## Requirements

- Android 8.0+ (API 26)
- Bluetooth, and a Shelly Plug Gen4 in its setup window (about 15 minutes after power-on, or after a network reset)
- A Burton MQTT passphrase

## Docs

| Doc | Contents |
| --- | --- |
| [Using the app](docs/using.md) | Sign-in, scan, and enrollment |
| [Architecture](docs/architecture.md) | Broker API, BLE RPC, and what is stored |
| [Development](docs/development.md) | Build, run, test, layout |
| [Build automation](docs/build-automation.md) | GitHub Actions, workflow permissions, signing secrets |
| [Releases](docs/releases.md) | SemVer, local build + publish walkthrough, GitHub Releases |
| [F-Droid / Droidify](docs/fdroid.md) | Shared Burton catalog, Fingerprint, Pages publish script |
| [Contributing](CONTRIBUTING.md) | Conventional Commits (required) |

## Quick start (debug)

```bash
./gradlew :app:installDebug
```

Debug builds use application id `com.burton.mqtt.debug`. Release builds need a keystore; see [docs/releases.md](docs/releases.md).

```bash
./gradlew testDebugUnitTest
```
