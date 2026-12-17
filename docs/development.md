# Development

## Tooling

- JDK **17**
- Android SDK compile/target **35**, min **26**
- Android Gradle Plugin 8.7.3, Kotlin 2.0.21, Compose BOM 2024.12.01
- Hilt 2.53.1 (KSP)

Point Gradle at the SDK with `local.properties` (`sdk.dir=…`). That file is gitignored.

## Commands

```bash
./gradlew :app:assembleDebug
./gradlew :app:installDebug
./gradlew testDebugUnitTest
```

Release assemble is blocked unless `keystore.properties` exists and `storeFile` points at a real keystore. Copy [`keystore.properties.example`](../keystore.properties.example) and keep `keystore.properties`, `*.jks`, and `*.keystore` out of git (see `.gitignore`). GitHub Actions signing is [build automation](build-automation.md).

Debug application id is `com.burton.mqtt.debug` so it can sit next to a signed install.

```bash
./scripts/install-git-hooks.sh
```

## Layout

```
app/src/main/java/com/burton/mqtt/
  MainActivity.kt           sign-in gate, plugs, enroll
  data/api/                 cookie session, broker JSON
  data/ble/                 scan, GATT RPC framing, Shelly session
  domain/                   plug model, Gen4 filter, enroll order
  ui/login, plugs, enroll, theme
app/src/test/java/…         framing, MQTT JSON, Gen4 filter, enroll order
```

Unit tests do not need a plug or a broker. A physical Shelly Plug Gen4 in its setup window is the manual check for Bluetooth.

## Talking to a local broker

Change the server on the sign-in screen. The emulator's host loopback is `http://10.0.2.2:8093`. A physical phone needs the LAN address of the machine running Burton MQTT. The plug still has to reach the MQTT host written by the broker (`BURTON_MQTT_PUBLIC`), which is separate from the HTTPS origin.
