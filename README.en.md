# Guardsent

[Português brasileiro](README.md)

Guardsent is an open-source Android app lock built with Kotlin and Jetpack Compose. It monitors foreground app events and asks Android to authenticate access to selected apps. Protection depends on Android permissions and background execution; it is not a substitute for the device lock screen and cannot guarantee protection against theft or removal.

## Project status

The latest published stable release is [v0.3.14](https://github.com/pethersonzada/guardsent-mobile/releases/tag/v0.3.14). [v0.3.15-beta.1](https://github.com/pethersonzada/guardsent-mobile/releases/tag/v0.3.15-beta.1) is an experimental release. This branch may contain changes that have not been published or tested on physical devices.

## Features in this branch

- User-selected apps protected with an overlay and Android BiometricPrompt, using a strong biometric or device credential.
- Experimental child sessions with optional time limits, allowed apps, a separate parental PIN and local profiles. A parent can start a saved profile directly or edit allowed apps during an unexpired session.
- Optional Guardsent Home, which can hide apps in its own list. It does not hide apps from third-party launchers.
- Optional Android device administrator, enabled through the system dialog, adding a step before removal. The device owner may disable it; uninstall protection is not absolute.
- Stable and experimental update channels with APK origin, integrity, package, version and certificate checks.

The app does not receive fingerprint data or the device credential. The parental PIN is entered into the app and verified locally; a protected verifier is stored instead of persisting the plaintext PIN. There is no account, backend, advertising or usage telemetry. Network access is used for updates.

## Install and build

Download signed APKs only from [official releases](https://github.com/pethersonzada/guardsent-mobile/releases). Installing an update requires confirmation in Android. To monitor apps, the user must grant usage access and overlay permission. Device manufacturers may restrict background execution.

This branch requires Android 14 or later (`minSdk 34`) and targets Android 16 (`targetSdk 36`). These build settings do not imply that every device or Android version has been tested.

Development requires JDK 17 and Android SDK 36:

```sh
./gradlew :app:testDebugUnitTest :app:lintDebug :app:assembleDebug
```

CI cannot replace testing on physical devices. See the [architecture](docs/ARCHITECTURE.md), [child session documentation](docs/CHILD_SESSION.md), [uninstall protection](docs/protecao-contra-desinstalacao.md), [security policy](SECURITY.md) and [contribution guide](CONTRIBUTING.md). The detailed documentation is currently in Portuguese.

## License

[MIT](LICENSE).

Features described here reflect the development branch; check installed version and release notes for availability.
