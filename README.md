# درهم VPN

Android WireGuard client prototype using the official WireGuard tunnel engine.

## Features
- Real WireGuard tunnel via the official `com.wireguard.android:tunnel` library.
- Import standard WireGuard `.conf` files.
- Paste and validate full WireGuard configuration text.
- Store configurations in app-private internal storage.
- Connect/disconnect through Android's VPN permission flow.
- Debug APK built by GitHub Actions.

## Build
`gradle assembleDebug`

APK: `app/build/outputs/apk/debug/app-debug.apk`

The GitHub Actions workflow downloads the IR_Khatary DNS launcher icon from the DNS repository and packages it into the debug build.
