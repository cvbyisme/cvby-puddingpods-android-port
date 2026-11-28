package dev.cvby.puddingport

import android.Manifest
import android.bluetooth.BluetoothDevice
import android.content.ClipData
import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.content.pm.PackageManager
import android.os.Build
import android.os.Bundle
import android.os.Handler
import android.os.Looper
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.*
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.BluetoothConnected
import androidx.compose.material.icons.filled.ContentCopy
import androidx.compose.material.icons.filled.Headphones
import androidx.compose.material.icons.filled.Refresh
import androidx.compose.material.icons.filled.Share
import androidx.compose.material3.*
import androidx.compose.runtime.*
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.text.font.FontFamily
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat

class MainActivity : ComponentActivity() {
    private lateinit var logger: SessionLogger
    private lateinit var link: PuddingLink
    private val mainHandler = Handler(Looper.getMainLooper())
    private var status by mutableStateOf("未连接")
    private var devices by mutableStateOf<List<BluetoothDevice>>(emptyList())
    private var left by mutableStateOf<Int?>(null)
    private var right by mutableStateOf<Int?>(null)
    private var case by mutableStateOf<Int?>(null)
    private var logText by mutableStateOf("")
    private var connected by mutableStateOf(false)
    private var connecting by mutableStateOf(false)
    private var showLogs by mutableStateOf(true)
    private var restartMessage by mutableStateOf<String?>(null)

    override fun onCreate(savedInstanceState: Bundle?) {
        super.onCreate(savedInstanceState)
        logger = SessionLogger(this)
        link = PuddingLink(this, logger) { newStatus, values ->
            mainHandler.post {
                status = newStatus
                connected = newStatus.startsWith("已连接")
                connecting = newStatus.startsWith("正在连接")
                values[1]?.let { left = it }; values[2]?.let { right = it }; values[3]?.let { case = it }
                refreshLogs()
            }
        }
        refreshLogs()
        setContent {
            val context = LocalContext.current
            val launcher = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { granted ->
                logger.log(if (granted) "INFO" else "WARN", "BLUETOOTH_CONNECT permission=$granted")
                if (granted) refreshDevices()
                refreshLogs()
            }
            val requiredPermission = if (Build.VERSION.SDK_INT >= 31) Manifest.permission.BLUETOOTH_CONNECT else null
            LaunchedEffect(Unit) {
                if (requiredPermission != null && ContextCompat.checkSelfPermission(context, requiredPermission) != PackageManager.PERMISSION_GRANTED) launcher.launch(requiredPermission) else refreshDevices()
            }
            PortTheme {
                PortScreen(status, devices, left, right, case, connected, connecting, logText, showLogs,
                    onToggleLogs = { showLogs = !showLogs },
                    onRefreshDevices = { if (requiredPermission != null && ContextCompat.checkSelfPermission(context, requiredPermission) != PackageManager.PERMISSION_GRANTED) launcher.launch(requiredPermission) else refreshDevices() },
                    onConnect = { device -> logger.log("INFO", "用户选择设备 ${safeName(device)}"); link.connect(device); refreshLogs() },
                    onDisconnect = { link.disconnect(); status = "未连接"; connected = false; refreshLogs() },
                    onCopyLogs = { copyLogs(context) }, onShareLogs = { shareLogs(context) },
                    onClearLogs = { logger.clear(); logger.log("INFO", "日志已清空"); refreshLogs() },
                    restartMessage = restartMessage,
                    onRestartBluetooth = { restartBluetooth() })
            }
        }
    }

    private fun restartBluetooth() {
        if (!::link.isInitialized) return
        link.disconnect()
        connected = false
        connecting = false
        status = "正在请求重启蓝牙…"
        runCatching {
            val adapter = android.bluetooth.BluetoothAdapter.getDefaultAdapter()
            if (adapter == null) {
                restartMessage = "找不到蓝牙适配器；请到系统设置手动重启蓝牙。"
                return
            }
            @Suppress("DEPRECATION")
            val accepted = adapter.disable()
            if (!accepted) {
                restartMessage = "系统未接受关闭蓝牙请求；请到系统设置手动重启蓝牙。"
                return
            }
            restartMessage = "正在重启蓝牙；当前 RFCOMM 连接已断开。"
            mainHandler.postDelayed({
                @Suppress("DEPRECATION")
                val enabled = runCatching { adapter.enable() }.getOrDefault(false)
                restartMessage = if (enabled) "已请求重新开启蓝牙。等系统蓝牙恢复后重新连接耳机。"
                    else "蓝牙已请求关闭，但系统未允许自动重开；请到系统设置手动开启。"
                status = "蓝牙重启请求已发送"
                logger.log("INFO", restartMessage ?: "蓝牙重启请求已发送")
                refreshDevices()
            }, 1800)
        }.onFailure {
            restartMessage = "重启蓝牙失败：${it.javaClass.simpleName}；请到系统设置手动重启。"
            logger.log("ERROR", restartMessage ?: "重启蓝牙失败")
        }
    }

    private fun safeName(device: BluetoothDevice) = runCatching { device.name ?: "MOONDROP Pudding" }.getOrDefault("MOONDROP Pudding")
    private fun refreshDevices() {
        devices = link.pairedPuddingDevices()
        logger.log("INFO", "扫描已配对名称含 Pudding 的设备: ${devices.size} 个")
        if (devices.isEmpty()) status = if (link.hasConnectPermission()) "未找到已配对的 Pudding 耳机" else "等待蓝牙权限"
        refreshLogs()
    }
    private fun refreshLogs() { if (::logger.isInitialized) logText = logger.read() }
    private fun copyLogs(context: Context) {
        (context.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).setPrimaryClip(ClipData.newPlainText("PuddingPods session log", logger.read()))
        logger.log("INFO", "日志已复制到剪贴板"); refreshLogs()
    }
    private fun shareLogs(context: Context) {
        val send = Intent(Intent.ACTION_SEND).apply { type = "text/plain"; putExtra(Intent.EXTRA_SUBJECT, "PuddingPods 测试日志"); putExtra(Intent.EXTRA_TEXT, logger.read()) }
        startActivity(Intent.createChooser(send, "分享测试日志"))
    }
    override fun onDestroy() { if (::link.isInitialized) link.close(); super.onDestroy() }
}

@Composable
private fun PortTheme(content: @Composable () -> Unit) {
    val context = LocalContext.current
    val dark = isSystemInDarkTheme()
    val scheme = if (Build.VERSION.SDK_INT >= 31) { if (dark) dynamicDarkColorScheme(context) else dynamicLightColorScheme(context) } else if (dark) darkColorScheme() else lightColorScheme()
    MaterialTheme(colorScheme = scheme, content = content)
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun PortScreen(status: String, devices: List<BluetoothDevice>, left: Int?, right: Int?, case: Int?, connected: Boolean, connecting: Boolean, logs: String, showLogs: Boolean, onToggleLogs: () -> Unit, onRefreshDevices: () -> Unit, onConnect: (BluetoothDevice) -> Unit, onDisconnect: () -> Unit, onCopyLogs: () -> Unit, onShareLogs: () -> Unit, onClearLogs: () -> Unit, restartMessage: String?, onRestartBluetooth: () -> Unit) {
    Scaffold(topBar = { TopAppBar(title = { Text("PuddingPods · 电量测试") }) }) { padding ->
        LazyColumn(Modifier.fillMaxSize().padding(padding).padding(horizontal = 16.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            item { Spacer(Modifier.height(2.dp)) }
            item { ConnectionCard(status, connected, connecting, devices, onRefreshDevices, onConnect, onDisconnect) }
            item { BatteryCard(left, right, case, connected) }
            item { RestartCard(restartMessage, onRestartBluetooth) }
            item { LogCard(logs, showLogs, onToggleLogs, onCopyLogs, onShareLogs, onClearLogs) }
            item { Text("测试版：连接已配对的 Pudding 耳机，通过 GAIA 查询电量，并尝试同步到系统蓝牙 metadata 与 Google 电池小组件。", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant, modifier = Modifier.padding(bottom = 24.dp)) }
        }
    }
}

@Composable
private fun ConnectionCard(status: String, connected: Boolean, connecting: Boolean, devices: List<BluetoothDevice>, onRefresh: () -> Unit, onConnect: (BluetoothDevice) -> Unit, onDisconnect: () -> Unit) {
    ElevatedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(12.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                Icon(Icons.Filled.BluetoothConnected, null, tint = if (connected) MaterialTheme.colorScheme.primary else MaterialTheme.colorScheme.onSurfaceVariant)
                Column(Modifier.weight(1f)) { Text("耳机连接", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold); Text(status, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                if (connecting) CircularProgressIndicator(Modifier.size(22.dp), strokeWidth = 2.dp)
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                OutlinedButton(onClick = onRefresh, enabled = !connecting) { Icon(Icons.Filled.Refresh, null); Text("刷新配对设备", Modifier.padding(start = 6.dp)) }
                if (connected || connecting) Button(onClick = onDisconnect) { Text("断开") }
            }
            if (devices.isEmpty()) Text("请先在系统蓝牙设置中配对 MOONDROP Pudding，再点刷新。", style = MaterialTheme.typography.bodySmall)
            devices.forEach { device ->
                val name = runCatching { device.name ?: "MOONDROP Pudding" }.getOrDefault("MOONDROP Pudding")
                val address = runCatching { device.address }.getOrDefault("Bluetooth address unavailable")
                Card(Modifier.fillMaxWidth()) {
                    Row(Modifier.padding(12.dp), verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                        Icon(Icons.Filled.Headphones, null, tint = MaterialTheme.colorScheme.primary)
                        Column(Modifier.weight(1f)) { Text(name, fontWeight = FontWeight.Medium); Text(address, style = MaterialTheme.typography.labelSmall, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        Button(onClick = { onConnect(device) }, enabled = !connecting && !connected) { Text("连接") }
                    }
                }
            }
        }
    }
}

@Composable
private fun RestartCard(message: String?, onRestartBluetooth: () -> Unit) {
    ElevatedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            Text("刷新系统蓝牙数据", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            Text("重启蓝牙服务会短暂断开所有蓝牙设备；不会重启手机。Android 可能拒绝普通 App 控制蓝牙，此时请手动到系统设置重启。", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            OutlinedButton(onClick = onRestartBluetooth) { Text("重启蓝牙服务") }
            if (message != null) Text(message, style = MaterialTheme.typography.bodySmall)
        }
    }
}

@Composable
private fun BatteryCard(left: Int?, right: Int?, case: Int?, connected: Boolean) {
    ElevatedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(18.dp), verticalArrangement = Arrangement.spacedBy(14.dp)) {
            Text("GAIA 电量", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
            BatteryRow("左耳", left); BatteryRow("右耳", right); BatteryRow("充电盒", case)
            if (!connected) Text("连接后每 5 秒查询；未读到的值显示为 —，不会误报 0%。", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
        }
    }
}

@Composable
private fun BatteryRow(label: String, level: Int?) {
    Column(verticalArrangement = Arrangement.spacedBy(5.dp)) {
        Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.SpaceBetween, verticalAlignment = Alignment.CenterVertically) {
            Text(label, style = MaterialTheme.typography.bodyLarge); Text(level?.let { "$it%" } ?: "—", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold)
        }
        LinearProgressIndicator(progress = { (level ?: 0).coerceIn(0, 100) / 100f }, modifier = Modifier.fillMaxWidth())
    }
}

@Composable
private fun LogCard(logs: String, expanded: Boolean, onToggle: () -> Unit, onCopy: () -> Unit, onShare: () -> Unit, onClear: () -> Unit) {
    ElevatedCard(Modifier.fillMaxWidth()) {
        Column(Modifier.padding(16.dp), verticalArrangement = Arrangement.spacedBy(10.dp)) {
            Row(verticalAlignment = Alignment.CenterVertically) { Text("连接日志", style = MaterialTheme.typography.titleMedium, fontWeight = FontWeight.SemiBold, modifier = Modifier.weight(1f)); OutlinedButton(onClick = onToggle) { Text(if (expanded) "收起" else "展开") } }
            Text("日志保存在应用私有目录，包含蓝牙地址和 GAIA 原始包；分享前请自行检查。", style = MaterialTheme.typography.bodySmall, color = MaterialTheme.colorScheme.onSurfaceVariant)
            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                OutlinedButton(onClick = onCopy) { Icon(Icons.Filled.ContentCopy, null); Text("复制", Modifier.padding(start = 4.dp)) }
                OutlinedButton(onClick = onShare) { Icon(Icons.Filled.Share, null); Text("分享", Modifier.padding(start = 4.dp)) }
                OutlinedButton(onClick = onClear) { Text("清空") }
            }
            if (expanded) { HorizontalDivider(); Text(logs.ifBlank { "等待事件…" }, fontFamily = FontFamily.Monospace, style = MaterialTheme.typography.labelSmall, modifier = Modifier.height(220.dp).verticalScroll(rememberScrollState()).fillMaxWidth()) }
        }
    }
}