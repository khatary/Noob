# درهم VPN

Android VPN client prototype with multi-format configuration import.

## Configuration import
The app recognizes and can save:
- WireGuard configuration files.
- Shadowsocks links (`ss://`).
- VLESS (`vless://`) and VMess (`vmess://`) links.
- Trojan (`trojan://`) links.
- Hysteria2 (`hysteria2://`, `hy2://`) and TUIC (`tuic://`) links.
- SOCKS links, HTTP proxy links, V2Ray JSON, sing-box JSON, and Base64 subscription payloads.

## Connection engine status
- WireGuard: implemented with the official WireGuard tunnel library.
- Other detected formats: import and local storage are implemented; their native connection engines are not yet integrated. Selecting one will show an explicit unsupported-engine message rather than pretending to connect.

## Build
`gradle assembleDebug`

APK: `app/build/outputs/apk/debug/app-debug.apk`

The GitHub Actions workflow downloads the IR_Khatary DNS launcher icon from the DNS repository and packages it into the debug build.
