# Darham VPN — multi-protocol engine integration

## Current implementation status

- WireGuard: implemented through the WireGuard Android backend.
- VLESS, VMess, Shadowsocks, Trojan, Hysteria2, TUIC, SOCKS, HTTP, OpenVPN and JSON: the current app parser can identify some input formats, but these are **not yet connected** to an Android tunnel engine.
- Subscription import: not a working multi-profile import pipeline yet.

Do not label a profile connected unless the selected engine reports a successful start.

## Engine direction

Use the official sing-box Android library (libbox) as the multi-protocol engine, while retaining the existing WireGuard backend until parity and regression tests are complete.

The upstream Android project consumes local AAR files:

- `app/libs/libbox.aar`
- `app/libs/libbox-legacy.aar` (legacy Android build only)

These AARs are generated/released as part of the upstream Android build. They are not interchangeable with an arbitrary Maven coordinate. The app must include the matching native ABI libraries and the Java/Kotlin API generated for the exact sing-box version.

## Required integration work

1. Pin an official sing-box-for-android source revision and its matching sing-box core revision.
2. Build or obtain the official `libbox.aar` and verify its checksum, ABI coverage and API surface.
3. Add a dedicated Android `VpnService` adapter using the matching libbox platform interface, file descriptor/TUN handoff, protect socket callback, DNS and route setup, lifecycle, notifications and foreground-service requirements.
4. Keep WireGuard routing isolated and prevent simultaneous ownership of the Android VPN interface.
5. Convert supported share links into native sing-box outbound JSON with strict validation. Preserve TLS, SNI, ALPN, fingerprint, Reality, transport, flow, UDP and protocol-specific options where supported.
6. Parse subscription responses into multiple independent profiles; do not treat a subscription URL as a single outbound.
7. Validate native JSON/config before starting. Surface engine logs and actionable errors; never report success based only on parsing.
8. Add unit tests for URI parsing and conversion, plus Android instrumentation tests for VPN permission, connect, disconnect, process death and reconnect.

## Planned protocol coverage

Subject to the pinned sing-box core version and the options actually supported by that version:

- VLESS (including supported TLS/Reality and transports)
- VMess
- Shadowsocks
- Trojan
- Hysteria 2
- TUIC
- SOCKS and HTTP outbound
- native sing-box JSON
- compatible V2Ray share links and subscription formats

WireGuard and OpenVPN require separate compatibility decisions: WireGuard is already handled by the existing backend; OpenVPN is not a sing-box outbound and needs a separate engine or an explicit unsupported status.

## Build integrity

Do not add a guessed Maven coordinate for libbox. The official upstream Android Gradle project references local AAR files, so the app should not claim multi-protocol runtime support until the matching AAR and VPN adapter are present and a real connection has been tested.
