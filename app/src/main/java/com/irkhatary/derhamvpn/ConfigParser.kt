package com.irkhatary.derhamvpn

import android.util.Base64
import org.json.JSONObject

enum class ConfigProtocol(val title: String) {
    WIREGUARD("WireGuard"),
    SHADOWSOCKS("Shadowsocks"),
    VLESS("VLESS"),
    VMESS("VMess"),
    TROJAN("Trojan"),
    HYSTERIA2("Hysteria2"),
    TUIC("TUIC"),
    OPENVPN("OpenVPN"),
    SOCKS("SOCKS"),
    HTTP("HTTP Proxy"),
    SING_BOX_JSON("Sing-box JSON"),
    V2RAY_JSON("V2Ray JSON"),
    SUBSCRIPTION("Subscription")
}

data class DetectedConfig(val protocol: ConfigProtocol, val raw: String)

object ConfigParser {
    fun parse(input: String): DetectedConfig {
        require(input.isNotBlank()) { "متن کانفیگ خالی است." }
        val raw = input.trim()
        if (raw.contains("[Interface]", ignoreCase = true) &&
            raw.contains("[Peer]", ignoreCase = true)
        ) return DetectedConfig(ConfigProtocol.WIREGUARD, raw)
        if (raw.lineSequence().any { it.trim().equals("client", true) } &&
            raw.lineSequence().any { it.trim().startsWith("remote ", true) }
        ) return DetectedConfig(ConfigProtocol.OPENVPN, raw)

        val lines = raw.lines().map { it.trim() }.filter { it.isNotEmpty() && !it.startsWith("#") }
        val first = lines.firstOrNull() ?: raw

        val protocol = when {
            first.startsWith("ss://", true) -> ConfigProtocol.SHADOWSOCKS
            first.startsWith("vless://", true) -> ConfigProtocol.VLESS
            first.startsWith("vmess://", true) -> ConfigProtocol.VMESS
            first.startsWith("trojan://", true) -> ConfigProtocol.TROJAN
            first.startsWith("hysteria2://", true) || first.startsWith("hy2://", true) -> ConfigProtocol.HYSTERIA2
            first.startsWith("tuic://", true) -> ConfigProtocol.TUIC
            first.startsWith("socks://", true) || first.startsWith("socks5://", true) -> ConfigProtocol.SOCKS
            first.startsWith("https://", true) -> ConfigProtocol.SUBSCRIPTION
            first.startsWith("http://", true) ->
                if (first.substringAfter("://").substringBefore('/').contains("@")) ConfigProtocol.HTTP
                else ConfigProtocol.SUBSCRIPTION
            first.startsWith("{") -> detectJson(raw)
            else -> detectBase64Subscription(raw)
        }
        return DetectedConfig(protocol, raw)
    }

    private fun detectJson(raw: String): ConfigProtocol {
        val json = JSONObject(raw)
        return when {
            json.has("outbounds") && json.has("inbounds") -> {
                val outbounds = json.optJSONArray("outbounds")
                val firstType = outbounds?.optJSONObject(0)?.optString("type").orEmpty()
                if (firstType.isNotBlank()) ConfigProtocol.SING_BOX_JSON else ConfigProtocol.V2RAY_JSON
            }
            json.has("outbounds") -> ConfigProtocol.V2RAY_JSON
            else -> throw IllegalArgumentException("ساختار JSON شناخته‌شده نیست.")
        }
    }

    private fun detectBase64Subscription(raw: String): ConfigProtocol {
        val compact = raw.replace("\\s".toRegex(), "")
        if (compact.length < 16 || compact.any { !(it.isLetterOrDigit() || it in "+/=_-") }) {
            throw IllegalArgumentException("لینک یا فرمت کانفیگ پشتیبانی‌شده پیدا نشد.")
        }
        val decoded = runCatching {
            Base64.decode(compact, Base64.DEFAULT).toString(Charsets.UTF_8)
        }.getOrNull().orEmpty()
        val decodedLines = decoded.lines().map { it.trim() }.filter { it.isNotEmpty() }
        val supported = decodedLines.firstOrNull {
            it.startsWith("ss://", true) || it.startsWith("vless://", true) ||
                it.startsWith("vmess://", true) || it.startsWith("trojan://", true) ||
                it.startsWith("hysteria2://", true) || it.startsWith("hy2://", true) ||
                it.startsWith("tuic://", true)
        }
        if (supported != null) return parse(supported).protocol
        throw IllegalArgumentException("لینک اشتراک Base64 معتبر یا قابل‌شناسایی نیست.")
    }
}
