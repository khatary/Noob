package com.irkhatary.derhamvpn

import android.content.Intent
import android.content.BroadcastReceiver
import android.content.IntentFilter
import android.net.VpnService
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.core.content.ContextCompat
import androidx.activity.compose.setContent
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.animation.core.RepeatMode
import androidx.compose.animation.core.animateFloat
import androidx.compose.animation.core.infiniteRepeatable
import androidx.compose.animation.core.rememberInfiniteTransition
import androidx.compose.animation.core.tween
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.border
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Add
import androidx.compose.material.icons.filled.Check
import androidx.compose.material.icons.filled.Delete
import androidx.compose.material.icons.filled.PowerSettingsNew
import androidx.compose.material.icons.filled.Security
import androidx.compose.material.icons.filled.UploadFile
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.scale
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalClipboardManager
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

private val Night = Color(0xFF080B14)
private val Panel = Color(0xFF111A2B)
private val Panel2 = Color(0xFF17243A)
private val Cyan = Color(0xFF29D8E8)
private val Violet = Color(0xFF8A5CFF)
private val Mint = Color(0xFF43E0A2)
private val Soft = Color(0xFF9AAAC2)
private val MainText = Color(0xFFF2F7FF)

data class SavedTunnel(val name: String, val file: File)

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        window.statusBarColor = android.graphics.Color.rgb(8, 11, 20)
        window.navigationBarColor = android.graphics.Color.rgb(8, 11, 20)
        setContent { DerhamVpnApp() }
    }
}

@Composable
private fun DerhamVpnApp() {
    val context = androidx.compose.ui.platform.LocalContext.current
    val scope = rememberCoroutineScope()
    val clipboard = LocalClipboardManager.current
    val configDir = remember { File(context.filesDir, "wireguard-configs").apply { mkdirs() } }
    var saved by remember { mutableStateOf(loadConfigs(configDir)) }
    var selected by remember { mutableStateOf(saved.firstOrNull()) }
    var configText by remember { mutableStateOf("") }
    var showPaste by remember { mutableStateOf(false) }
    var pasteText by remember { mutableStateOf("") }
    var isConnected by remember { mutableStateOf(false) }
    var connecting by remember { mutableStateOf(false) }
    var status by remember { mutableStateOf("آماده اتصال") }
    var error by remember { mutableStateOf("") }
    var connectedSeconds by remember { mutableIntStateOf(0) }
    var serviceEvent by remember { mutableIntStateOf(0) }
    var serviceEventMessage by remember { mutableStateOf("") }

    DisposableEffect(context) {
        val receiver = object : BroadcastReceiver() {
            override fun onReceive(ctx: android.content.Context?, intent: Intent?) {
                if (intent?.action != com.v2ray.ang.AppConfig.BROADCAST_ACTION_ACTIVITY) return
                serviceEvent = intent.getIntExtra("key", 0)
                serviceEventMessage = intent.getSerializableExtra("content")?.toString().orEmpty()
            }
        }
        ContextCompat.registerReceiver(
            context, receiver,
            IntentFilter(com.v2ray.ang.AppConfig.BROADCAST_ACTION_ACTIVITY),
            ContextCompat.RECEIVER_NOT_EXPORTED
        )
        onDispose { runCatching { context.unregisterReceiver(receiver) } }
    }

    fun saveConfig(name: String, raw: String) {
        try {
            require(raw.isNotBlank()) { "متن کانفیگ خالی است." }
            if (!configDir.exists() && !configDir.mkdirs()) {
                throw IllegalStateException("ساخت پوشه ذخیره‌سازی ناموفق بود.")
            }
            val safeName = name.trim().ifBlank { "کانفیگ" }
                .replace(Regex("[^\\p{L}\\p{N}._ -]"), "_").take(36)
            val file = File(configDir, "${System.currentTimeMillis()}_${safeName}.conf")
            file.outputStream().buffered().use { it.write(raw.toByteArray(Charsets.UTF_8)); it.flush() }
            check(file.exists() && file.length() > 0L) { "فایل ذخیره‌شده خالی است." }
            val refreshed = loadConfigs(configDir)
            check(refreshed.any { it.file.absolutePath == file.absolutePath }) { "کانفیگ در فهرست ذخیره‌شده‌ها پیدا نشد." }
            saved = refreshed
            selected = refreshed.first { it.file.absolutePath == file.absolutePath }
            configText = ""
            status = "کانفیگ با موفقیت ذخیره شد"
            error = ""
        } catch (e: Exception) {
            status = "ذخیره کانفیگ ناموفق بود"
            error = e.localizedMessage ?: "خطای ناشناخته هنگام ذخیره‌سازی"
        }
    }

    fun startConnection() {
        val item = selected ?: return
        connecting = true
        status = "در حال راه‌اندازی موتور اتصال..."
        scope.launch {
            try {
                val raw = withContext(Dispatchers.IO) { item.file.readText() }
                val imported = withContext(Dispatchers.IO) { DarhamCoreBridge.importAndSelect(raw) }
                if (imported <= 0) throw IllegalStateException("موتور v2rayNG نتوانست این کانفیگ را وارد کند.")
                serviceEvent = 0
                serviceEventMessage = ""
                val started = withContext(Dispatchers.Main) { DarhamCoreBridge.start(context) }
                if (!started) throw IllegalStateException("سرویس VPN نتوانست راه‌اندازی شود. مجوز VPN و لاگ برنامه را بررسی کن.")
                var result = 0
                for (attempt in 0 until 40) {
                    delay(400)
                    result = serviceEvent
                    if (result == com.v2ray.ang.AppConfig.MSG_STATE_START_SUCCESS ||
                        result == com.v2ray.ang.AppConfig.MSG_STATE_START_FAILURE) break
                }
                if (result != com.v2ray.ang.AppConfig.MSG_STATE_START_SUCCESS) {
                    val detail = serviceEventMessage.ifBlank { "سرویس پاسخی از موتور دریافت نکرد." }
                    throw IllegalStateException(detail)
                }
                isConnected = true; connecting = false; connectedSeconds = 0
                status = "اتصال برقرار است"; error = ""
            } catch (e: Exception) {
                connecting = false; isConnected = false; status = "اتصال ناموفق"
                error = e.message ?: "راه‌اندازی موتور اتصال ناموفق بود"
            }
        }
    }

    val vpnPermission = rememberLauncherForActivityResult(ActivityResultContracts.StartActivityForResult()) { result ->
        if (result.resultCode == android.app.Activity.RESULT_OK) startConnection()
        else {
            connecting = false
            status = "مجوز VPN داده نشد"
        }
    }

    val filePicker = rememberLauncherForActivityResult(ActivityResultContracts.OpenDocument()) { uri ->
        if (uri != null) {
            runCatching {
                val raw = context.contentResolver.openInputStream(uri)?.use { it.readBytes().toString(Charsets.UTF_8) }
                    ?: throw IllegalStateException("فایل قابل خواندن نیست")
                val detected = ConfigParser.parse(raw)
                var displayName = detected.protocol.title
                context.contentResolver.query(uri, null, null, null, null)?.use { cursor ->
                    val index = cursor.getColumnIndex(android.provider.OpenableColumns.DISPLAY_NAME)
                    if (index >= 0 && cursor.moveToFirst()) displayName = cursor.getString(index) ?: displayName
                }
                saveConfig(displayName.substringBeforeLast('.', displayName), raw)
            }.onFailure { error = "فایل کانفیگ معتبر نیست: ${it.message}" }
        }
    }

    LaunchedEffect(isConnected) {
        while (isConnected) {
            delay(1000)
            connectedSeconds++
        }
    }

    fun connectOrDisconnect() {
        if (connecting) return
        if (isConnected) {
            connecting = true; status = "در حال قطع اتصال..."
            scope.launch {
                try {
                    serviceEvent = 0
                    serviceEventMessage = ""
                    withContext(Dispatchers.Main) { DarhamCoreBridge.stop(context) }
                    var result = 0
                    for (attempt in 0 until 30) {
                        delay(300)
                        result = serviceEvent
                        if (result == com.v2ray.ang.AppConfig.MSG_STATE_STOP_SUCCESS) break
                    }
                    if (result != com.v2ray.ang.AppConfig.MSG_STATE_STOP_SUCCESS) {
                        throw IllegalStateException(serviceEventMessage.ifBlank { "تأیید قطع اتصال از سرویس دریافت نشد." })
                    }
                    isConnected = false
                    connectedSeconds = 0; status = "اتصال قطع شد"; error = ""
                } catch (e: Exception) { error = e.message ?: "قطع اتصال انجام نشد" }
                finally { connecting = false }
            }
            return
        }
        if (selected == null) { error = "ابتدا یک کانفیگ وارد یا انتخاب کن."; return }
        val intent = VpnService.prepare(context)
        if (intent == null) startConnection() else vpnPermission.launch(intent)
    }

    MaterialTheme(colorScheme = darkColorScheme(primary = Cyan, background = Night, surface = Panel, onBackground = MainText, onSurface = MainText)) {
        Box(Modifier.fillMaxSize().background(Brush.verticalGradient(listOf(Color(0xFF0C1424), Night, Color(0xFF090D18))))) {
            Column(
                Modifier.fillMaxSize().verticalScroll(rememberScrollState()).padding(horizontal = 20.dp),
                horizontalAlignment = Alignment.CenterHorizontally
            ) {
                Spacer(Modifier.height(24.dp))
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    Column {
                        Text("DARHAM", color = MainText, fontSize = 25.sp, fontWeight = FontWeight.Black, letterSpacing = 2.sp)
                        Text("MULTI-PROTOCOL VPN", color = Cyan, fontSize = 10.sp, fontWeight = FontWeight.Bold, letterSpacing = 3.sp)
                    }
                    Spacer(Modifier.weight(1f))
                    Surface(color = Panel2, shape = RoundedCornerShape(30.dp), border = BorderStroke(1.dp, Color(0x334BD9E7))) {
                        Row(Modifier.padding(horizontal = 12.dp, vertical = 8.dp), verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Security, null, tint = Cyan, modifier = Modifier.size(16.dp))
                            Spacer(Modifier.width(6.dp))
                            Text("پشتیبانی چندفرمتی", color = Soft, fontSize = 10.sp)
                        }
                    }
                }
                Spacer(Modifier.height(24.dp))
                Text("اتصال امن، ساده و سریع", color = MainText, fontSize = 19.sp, fontWeight = FontWeight.Bold)
                Text("کانفیگ اختصاصی خودت را وارد کن", color = Soft, fontSize = 12.sp)
                Spacer(Modifier.height(24.dp))

                val pulse = rememberInfiniteTransition(label = "vpnPulse")
                val pulseScale by pulse.animateFloat(
                    initialValue = 1f, targetValue = 1.07f,
                    animationSpec = infiniteRepeatable(tween(1100), RepeatMode.Reverse), label = "pulseScale"
                )
                Box(Modifier.size(224.dp), contentAlignment = Alignment.Center) {
                    Box(Modifier.size(210.dp).border(1.dp, (if (isConnected) Mint else Cyan).copy(alpha = 0.18f), CircleShape))
                    Box(Modifier.size(184.dp).border(1.dp, (if (isConnected) Mint else Violet).copy(alpha = 0.30f), CircleShape))
                    Box(
                        Modifier.size(152.dp).scale(if (connecting) pulseScale else 1f)
                            .background(Brush.linearGradient(if (isConnected) listOf(Color(0xFF1D8D73), Color(0xFF174E61)) else listOf(Color(0xFF263B67), Color(0xFF281C55))), CircleShape)
                            .border(2.dp, if (isConnected) Mint else Cyan, CircleShape)
                            .clickable { connectOrDisconnect() },
                        contentAlignment = Alignment.Center
                    ) {
                        Column(horizontalAlignment = Alignment.CenterHorizontally) {
                            Icon(if (isConnected) Icons.Default.Check else Icons.Default.PowerSettingsNew, null, tint = Color.White, modifier = Modifier.size(42.dp))
                            Spacer(Modifier.height(6.dp))
                            Text(if (connecting) "..." else if (isConnected) "CONNECTED" else "CONNECT", color = Color.White, fontWeight = FontWeight.Black, fontSize = 12.sp, letterSpacing = 1.sp)
                        }
                    }
                }
                Text(status, color = if (isConnected) Mint else if (error.isNotBlank()) Color(0xFFFF7185) else Soft, fontSize = 14.sp, fontWeight = FontWeight.SemiBold)
                if (isConnected) Text("مدت اتصال  ${formatDuration(connectedSeconds)}", color = Soft, fontSize = 12.sp)
                if (error.isNotBlank()) {
                    Spacer(Modifier.height(8.dp))
                    Text(error, color = Color(0xFFFF8292), fontSize = 11.sp, textAlign = TextAlign.Center)
                }
                Spacer(Modifier.height(22.dp))

                Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                    ActionCard(Modifier.weight(1f), "وارد کردن فایل", "انتخاب فایل .conf", Icons.Default.UploadFile) {
                        filePicker.launch(arrayOf("text/plain", "application/octet-stream", "*/*"))
                    }
                    ActionCard(Modifier.weight(1f), "Paste کانفیگ", "چسباندن متن", Icons.Default.Add) {
                        pasteText = clipboard.getText()?.text.orEmpty()
                        showPaste = true
                    }
                }

                Spacer(Modifier.height(18.dp))
                Card(Modifier.fillMaxWidth(), colors = CardDefaults.cardColors(containerColor = Panel), shape = RoundedCornerShape(22.dp), border = BorderStroke(1.dp, Color(0x2234C9DA))) {
                    Column(Modifier.padding(16.dp)) {
                        Row(verticalAlignment = Alignment.CenterVertically) {
                            Icon(Icons.Default.Add, null, tint = Cyan)
                            Spacer(Modifier.width(8.dp))
                            Text("کانفیگ‌های من", color = MainText, fontSize = 16.sp, fontWeight = FontWeight.Bold)
                            Spacer(Modifier.weight(1f))
                            Text("${saved.size} مورد", color = Soft, fontSize = 11.sp)
                        }
                        Spacer(Modifier.height(12.dp))
                        if (saved.isEmpty()) {
                            Text("هنوز کانفیگی اضافه نشده است.", color = Soft, fontSize = 12.sp)
                        } else {
                            saved.forEach { item ->
                                Row(
                                    Modifier.fillMaxWidth().padding(vertical = 5.dp)
                                        .background(if (selected?.file == item.file) Panel2 else Color.Transparent, RoundedCornerShape(13.dp))
                                        .clickable { selected = item; error = ""; status = "کانفیگ انتخاب شد" }
                                        .padding(12.dp),
                                    verticalAlignment = Alignment.CenterVertically
                                ) {
                                    Icon(Icons.Default.Security, null, tint = if (selected?.file == item.file) Cyan else Soft, modifier = Modifier.size(19.dp))
                                    Spacer(Modifier.width(9.dp))
                                    Text(item.name, color = MainText, fontSize = 13.sp, modifier = Modifier.weight(1f), maxLines = 1)
                                    if (selected?.file == item.file) Text("انتخاب‌شده", color = Mint, fontSize = 10.sp)
                                    Icon(Icons.Default.Delete, null, tint = Color(0xFF9A6575), modifier = Modifier.padding(start = 10.dp).size(18.dp).clickable {
                                        if (isConnected && selected?.file == item.file) error = "ابتدا VPN را قطع کن."
                                        else {
                                            item.file.delete()
                                            saved = loadConfigs(configDir)
                                            selected = saved.firstOrNull()
                                        }
                                    })
                                }
                            }
                        }
                    }
                }
                Spacer(Modifier.height(18.dp))
                Text("اتصال از طریق موتور چندپروتکلی دَرهم VPN مدیریت می‌شود.", color = Soft, fontSize = 10.sp, textAlign = TextAlign.Center)
                Text("کلید خصوصی کانفیگ فقط در حافظه داخلی برنامه نگهداری می‌شود.", color = Soft.copy(alpha = 0.75f), fontSize = 10.sp, textAlign = TextAlign.Center)
                Spacer(Modifier.height(28.dp))
            }
        }
    }

    if (showPaste) {
        AlertDialog(
            onDismissRequest = { showPaste = false },
            containerColor = Panel,
            title = { Text("وارد کردن کانفیگ", color = MainText) },
            text = {
                Column {
                    OutlinedTextField(
                        value = pasteText, onValueChange = { pasteText = it },
                        modifier = Modifier.fillMaxWidth().height(220.dp),
                        placeholder = { Text("لینک یا متن کانفیگ را وارد کن...") },
                        textStyle = LocalTextStyle.current.copy(fontSize = 11.sp, color = MainText)
                    )
                    Text("WireGuard، OpenVPN، VLESS، VMess، Trojan، Shadowsocks، Hysteria2، TUIC، SOCKS و JSON شناسایی می‌شوند.", color = Soft, fontSize = 10.sp)
                }
            },
            confirmButton = {
                TextButton(onClick = {
                    runCatching { ConfigParser.parse(pasteText) }
                        .onSuccess { detected ->
                            saveConfig("${detected.protocol.title} ${saved.size + 1}", pasteText)
                            showPaste = false
                        }
                        .onFailure { error = "فرمت کانفیگ شناسایی نشد: ${it.message}" }
                }) { Text("ذخیره کانفیگ", color = Cyan) }
            },
            dismissButton = { TextButton(onClick = { showPaste = false }) { Text("انصراف", color = Soft) } }
        )
    }
}

@Composable
private fun ActionCard(modifier: Modifier, title: String, subtitle: String, icon: androidx.compose.ui.graphics.vector.ImageVector, onClick: () -> Unit) {
    Card(modifier.clickable(onClick = onClick), colors = CardDefaults.cardColors(containerColor = Panel2), shape = RoundedCornerShape(18.dp), border = BorderStroke(1.dp, Color(0x3342D5E4))) {
        Column(Modifier.fillMaxWidth().padding(14.dp), horizontalAlignment = Alignment.CenterHorizontally) {
            Icon(icon, null, tint = Cyan, modifier = Modifier.size(25.dp))
            Spacer(Modifier.height(8.dp))
            Text(title, color = MainText, fontSize = 12.sp, fontWeight = FontWeight.Bold)
            Text(subtitle, color = Soft, fontSize = 9.sp)
        }
    }
}

private fun loadConfigs(dir: File): List<SavedTunnel> =
    dir.listFiles()?.filter { it.isFile && it.extension.equals("conf", true) }
        ?.sortedByDescending { it.lastModified() }
        ?.map { SavedTunnel(it.nameWithoutExtension.substringAfter('_', it.nameWithoutExtension), it) }
        ?: emptyList()

private fun formatDuration(seconds: Int): String {
    val h = seconds / 3600
    val m = (seconds % 3600) / 60
    val s = seconds % 60
    return "%02d:%02d:%02d".format(h, m, s)
}
