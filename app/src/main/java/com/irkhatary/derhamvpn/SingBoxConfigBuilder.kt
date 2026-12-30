package com.irkhatary.derhamvpn

import android.util.Base64
import org.json.JSONArray
import org.json.JSONObject
import java.net.URI
import java.net.URLDecoder

/** Converts common share links to sing-box JSON. Does not itself start the VPN service. */
object SingBoxConfigBuilder {
    fun build(input: String): String {
        val lines = input.lineSequence().map { it.trim() }
            .filter { it.isNotEmpty() && !it.startsWith("#") && !it.startsWith("//") }.toList()
        require(lines.isNotEmpty()) { "کانفیگ خالی است." }
        val outbounds = JSONArray()
        var index = 0
        for (line in lines) {
            if (line.startsWith("{")) {
                val json = JSONObject(line)
                if (json.has("outbounds") && json.has("inbounds")) return json.toString(2)
                if (json.has("outbounds")) {
                    val source = json.optJSONArray("outbounds") ?: continue
                    for (i in 0 until source.length()) outbounds.put(source.getJSONObject(i))
                    continue
                }
            }
            val outbound = when {
                line.startsWith("vmess://", true) -> parseVmess(line, index++)
                line.startsWith("ss://", true) -> parseShadowsocks(line, index++)
                else -> {
                    val uri = runCatching { URI(line) }.getOrElse {
                        throw IllegalArgumentException("لینک کانفیگ معتبر نیست: " + it.message)
                    }
                    when (uri.scheme?.lowercase()) {
                        "vless" -> parseVless(uri, index++)
                        "trojan" -> parseTrojan(uri, index++)
                        "hysteria2", "hy2" -> parseHysteria2(uri, index++)
                        "tuic" -> parseTuic(uri, index++)
                        "socks", "socks5" -> parseSocks(uri, index++)
                        "http", "https" -> parseHttp(uri, index++)
                        else -> throw IllegalArgumentException("پروتکل " + uri.scheme + " پشتیبانی نمی‌شود.")
                    }
                }
            }
            outbounds.put(outbound)
        }
        require(outbounds.length() > 0) { "هیچ سرور قابل استفاده‌ای پیدا نشد." }
        outbounds.put(JSONObject().put("type", "direct").put("tag", "direct"))
        return JSONObject()
            .put("log", JSONObject().put("level", "info"))
            .put("dns", JSONObject().put("servers", JSONArray().put(
                JSONObject().put("tag", "dns-remote").put("address", "https://1.1.1.1/dns-query").put("detour", "proxy")
            )))
            .put("inbounds", JSONArray().put(
                JSONObject().put("type", "tun").put("tag", "tun-in").put("interface_name", "tun0")
                    .put("inet4_address", JSONArray().put("172.19.0.1/30"))
                    .put("inet6_address", JSONArray().put("fdfe:dcba:9876::1/126"))
                    .put("auto_route", true).put("strict_route", true).put("stack", "system")
            ))
            .put("outbounds", outbounds)
            .put("route", JSONObject().put("auto_detect_interface", true).put("final", "proxy")
                .put("rules", JSONArray().put(JSONObject().put("protocol", "dns").put("action", "hijack-dns"))))
            .toString(2)
    }

    private fun base(type: String, tag: String, host: String, port: Int) =
        JSONObject().put("type", type).put("tag", tag).put("server", host).put("server_port", port)

    private fun parseVless(uri: URI, n: Int): JSONObject {
        val q = query(uri)
        val out = base("vless", "proxy-" + n, host(uri), port(uri)).put("uuid", decode(uri.rawUserInfo.orEmpty()))
        require(q["encryption"].isNullOrBlank() || q["encryption"] == "none") { "VLESS encryption غیر استاندارد پشتیبانی نمی‌شود." }
        addTransport(out, q); addTls(out, q)
        q["flow"]?.takeIf { it.isNotBlank() }?.let { out.put("flow", it) }
        return out
    }

    private fun parseTrojan(uri: URI, n: Int): JSONObject {
        val q = query(uri)
        val out = base("trojan", "proxy-" + n, host(uri), port(uri)).put("password", decode(uri.rawUserInfo.orEmpty()))
        addTransport(out, q); addTls(out, q, true)
        return out
    }

    private fun parseShadowsocks(line: String, n: Int): JSONObject {
        val uri = URI(line)
        val body = line.substringAfter("ss://").substringBefore("#")
        val at = body.indexOf('@')
        val methodPassword: String
        val serverPart: String
        if (at >= 0) {
            methodPassword = decodeBase64(body.substring(0, at).substringBefore("?"))
            serverPart = body.substring(at + 1).substringBefore("?")
        } else {
            val full = decodeBase64(body.substringBefore("?"))
            val split = full.lastIndexOf('@')
            require(split > 0) { "فرمت Shadowsocks معتبر نیست." }
            methodPassword = full.substring(0, split); serverPart = full.substring(split + 1)
        }
        val mp = methodPassword.indexOf(':')
        require(mp > 0 && mp < methodPassword.lastIndex) { "روش رمزگذاری یا رمز Shadowsocks نامعتبر است." }
        val endpoint = URI("ss://" + serverPart)
        val out = base("shadowsocks", "proxy-" + n, host(endpoint), port(endpoint))
            .put("method", methodPassword.substring(0, mp)).put("password", methodPassword.substring(mp + 1))
        query(uri)["plugin"]?.takeIf { it.isNotBlank() }?.let {
            out.put("plugin", it.substringBefore(';')).put("plugin_opts", it.substringAfter(';', ""))
        }
        return out
    }

    private fun parseVmess(line: String, n: Int): JSONObject {
        val j = JSONObject(decodeBase64(line.substringAfter("://").substringBefore("#")))
        val out = base("vmess", "proxy-" + n, j.optString("add"), j.optInt("port", 0))
            .put("uuid", j.optString("id")).put("security", j.optString("scy", "auto"))
        val net = j.optString("net", "tcp")
        if (net != "tcp") {
            val t = JSONObject().put("type", net)
            if (net == "ws") {
                t.put("path", j.optString("path", "/"))
                if (j.optString("host").isNotBlank()) t.put("headers", JSONObject().put("Host", j.optString("host")))
            }
            if (net == "grpc") t.put("service_name", j.optString("path"))
            out.put("transport", t)
        }
        if (j.optString("tls") == "tls" || j.optString("tls") == "true") {
            val tls = JSONObject().put("enabled", true)
            if (j.optString("sni").isNotBlank()) tls.put("server_name", j.optString("sni"))
            out.put("tls", tls)
        }
        return out
    }

    private fun parseHysteria2(uri: URI, n: Int): JSONObject {
        val q = query(uri)
        val out = base("hysteria2", "proxy-" + n, host(uri), port(uri)).put("password", decode(uri.rawUserInfo.orEmpty()))
        q["obfs"]?.let { out.put("obfs", JSONObject().put("type", it).put("password", q["obfs-password"] ?: "")) }
        addTls(out, q, true)
        q["upmbps"]?.toIntOrNull()?.let { out.put("up_mbps", it) }
        q["downmbps"]?.toIntOrNull()?.let { out.put("down_mbps", it) }
        return out
    }

    private fun parseTuic(uri: URI, n: Int): JSONObject {
        val q = query(uri); val user = decode(uri.rawUserInfo.orEmpty()).split(':', limit = 2)
        require(user.size == 2) { "شناسه یا رمز TUIC ناقص است." }
        val out = base("tuic", "proxy-" + n, host(uri), port(uri)).put("uuid", user[0]).put("password", user[1])
            .put("congestion_control", q["congestion_control"] ?: "bbr")
            .put("udp_relay_mode", q["udp_relay_mode"] ?: "native")
        addTls(out, q, true); return out
    }

    private fun parseSocks(uri: URI, n: Int): JSONObject {
        val out = base("socks", "proxy-" + n, host(uri), port(uri))
        uri.rawUserInfo?.let { decode(it).split(':', limit = 2).takeIf { a -> a.size == 2 }?.let { a -> out.put("username", a[0]).put("password", a[1]) } }
        return out
    }

    private fun parseHttp(uri: URI, n: Int): JSONObject {
        val out = base("http", "proxy-" + n, host(uri), port(uri))
        uri.rawUserInfo?.let { decode(it).split(':', limit = 2).takeIf { a -> a.size == 2 }?.let { a -> out.put("username", a[0]).put("password", a[1]) } }
        if (uri.scheme.equals("https", true)) out.put("tls", JSONObject().put("enabled", true))
        return out
    }

    private fun addTransport(out: JSONObject, q: Map<String, String>) {
        when (q["type"] ?: q["network"] ?: "tcp") {
            "ws" -> {
                val t = JSONObject().put("type", "ws")
                q["path"]?.let { t.put("path", it) }
                q["host"]?.let { t.put("headers", JSONObject().put("Host", it)) }
                out.put("transport", t)
            }
            "grpc" -> out.put("transport", JSONObject().put("type", "grpc")
                .put("service_name", q["serviceName"] ?: q["service_name"] ?: ""))
            "httpupgrade" -> out.put("transport", JSONObject().put("type", "httpupgrade")
                .put("path", q["path"] ?: "/").put("host", q["host"] ?: ""))
            "tcp", "raw", "" -> Unit
            else -> throw IllegalArgumentException("نوع انتقال " + q["type"] + " هنوز تبدیل نشده است.")
        }
    }

    private fun addTls(out: JSONObject, q: Map<String, String>, force: Boolean = false) {
        val security = q["security"] ?: if (force) "tls" else "none"
        if (security == "none" && !force) return
        val tls = JSONObject().put("enabled", true)
        q["sni"]?.let { tls.put("server_name", it) }
        q["alpn"]?.let { tls.put("alpn", JSONArray(it.split(',').map(String::trim))) }
        q["fp"]?.let { tls.put("utls", JSONObject().put("enabled", true).put("fingerprint", it)) }
        if (security == "reality") {
            val reality = JSONObject().put("enabled", true)
            q["pbk"]?.let { reality.put("public_key", it) }
            q["sid"]?.let { reality.put("short_id", it) }
            tls.put("reality", reality)
            if (!tls.has("utls")) tls.put("utls", JSONObject().put("enabled", true).put("fingerprint", "chrome"))
        }
        out.put("tls", tls)
    }

    private fun host(uri: URI): String = uri.host ?: throw IllegalArgumentException("آدرس سرور در کانفیگ وجود ندارد.")
    private fun port(uri: URI): Int = uri.port.takeIf { it in 1..65535 }
        ?: throw IllegalArgumentException("پورت سرور نامعتبر است.")
    private fun query(uri: URI): Map<String, String> = uri.rawQuery?.split('&')?.mapNotNull {
        val p = it.split('=', limit = 2)
        if (p[0].isBlank()) null else decode(p[0]) to decode(p.getOrElse(1) { "" })
    }?.toMap().orEmpty()
    private fun decode(s: String): String = URLDecoder.decode(s, "UTF-8")
    private fun decodeBase64(s: String): String {
        val normalized = s.replace('-', '+').replace('_', '/')
        return runCatching { String(Base64.decode(normalized, Base64.DEFAULT), Charsets.UTF_8) }
            .getOrElse { throw IllegalArgumentException("Base64 کانفیگ معتبر نیست.") }
    }
}