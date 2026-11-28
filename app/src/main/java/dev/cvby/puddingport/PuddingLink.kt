package dev.cvby.puddingport

import android.Manifest
import android.bluetooth.BluetoothAdapter
import android.bluetooth.BluetoothDevice
import android.bluetooth.BluetoothSocket
import android.content.Context
import android.content.pm.PackageManager
import android.os.Build
import androidx.core.content.ContextCompat
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.CancellationException

import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import java.util.UUID

class PuddingLink(private val context: Context, private val logger: SessionLogger, private val onUpdate: (String, Map<Int,Int>) -> Unit) {
    companion object { val SPP_UUID: UUID = UUID.fromString("00001101-0000-1000-8000-00805f9b34fb") }
    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.IO)
    private var socket: BluetoothSocket? = null
    private var ioJob: Job? = null
    @Volatile private var running = false

    fun hasConnectPermission(): Boolean = Build.VERSION.SDK_INT < 31 ||
        ContextCompat.checkSelfPermission(context, Manifest.permission.BLUETOOTH_CONNECT) == PackageManager.PERMISSION_GRANTED

    fun pairedPuddingDevices(): List<BluetoothDevice> {
        if (!hasConnectPermission()) return emptyList()
        return runCatching { BluetoothAdapter.getDefaultAdapter()?.bondedDevices.orEmpty().filter { (it.name ?: "").contains("pudding", true) } }
            .onFailure { logger.log("ERROR", "列举配对设备失败: ${it.javaClass.simpleName}: ${it.message}") }
            .getOrDefault(emptyList())
    }

    fun connect(device: BluetoothDevice) {
        disconnect()
        if (!hasConnectPermission()) { onUpdate("缺少蓝牙连接权限", emptyMap()); return }
        ioJob = scope.launch {
            try {
                onUpdate("正在连接 ${device.name ?: "Pudding"}…", emptyMap())
                logger.log("INFO", "开始连接 ${device.name} (${device.address}) UUID=$SPP_UUID")
                val s = device.createRfcommSocketToServiceRecord(SPP_UUID)
                socket = s
                s.connect()
                running = true
                logger.log("INFO", "RFCOMM 已连接")
                onUpdate("已连接 · ${device.name}", emptyMap())
                val decoder = GaiaStreamDecoder()
                val input = s.inputStream
                val output = s.outputStream
                val readBuffer = ByteArray(512)
                var lastQuery = 0L
                while (isActive && running) {
                    if (input.available() > 0) {
                        val n = input.read(readBuffer)
                        if (n < 0) break
                        val chunk = readBuffer.copyOf(n)
                        logger.log("RX", chunk.toHex())
                        decoder.feed(chunk).forEach { frame ->
                            logger.log("FRAME", frame.body.toHex())
                            val levels = GaiaStreamDecoder.batteryLevels(frame.body)
                            if (levels.isNotEmpty()) {
                                logger.log("BATTERY", "左=${levels[1] ?: "未更新"} 右=${levels[2] ?: "未更新"} 盒=${levels[3] ?: "未更新"}")
                                onUpdate("已连接 · ${device.name}", levels)
                                if (Build.VERSION.SDK_INT >= 34) {
                                    runCatching {
                                        val update = android.content.Intent("dev.cvby.puddingport.BATTERY_UPDATE")
                                            .setPackage("com.android.bluetooth")
                                            .putExtra("address", device.address)
                                        levels.forEach { (slot, level) -> update.putExtra("level$slot", level) }
                                        val options = android.app.BroadcastOptions.makeBasic().setShareIdentityEnabled(true)
                                        context.sendOrderedBroadcast(update, null, options.toBundle())
                                        logger.log("INFO", "系统 metadata 广播已发送: ${levels.entries.joinToString { "${it.key}=${it.value}%" }}")
                                    }.onFailure { logger.log("WARN", "电量广播失败: ${it.javaClass.simpleName}") }
                                }
                            }
                        }
                    }
                    val now = System.currentTimeMillis()
                    if (now - lastQuery >= 5000) {
                        val query = byteArrayOf(0xff.toByte(), 0x04, 0x00, 0x02, 0x00, 0x1d, 0x1a, 0x01, 0x01, 0x02)
                        output.write(query); output.flush()
                        logger.log("TX", "电量查询 ${query.toHex()}")
                        onUpdate("已连接 · ${device.name}", emptyMap())
                        lastQuery = now
                    }
                    delay(40)
                }
                logger.log("WARN", "RFCOMM 读取结束")
                onUpdate("连接已断开", emptyMap())
            } catch (e: CancellationException) {
                logger.log("INFO", "连接任务已取消")
            } catch (e: Exception) {
                logger.log("ERROR", "连接/通信异常 ${e.javaClass.simpleName}: ${e.message}")
                onUpdate("连接错误 · ${e.message ?: e.javaClass.simpleName}", emptyMap())
            } finally {
                running = false
                runCatching { socket?.close() }
                socket = null
            }
        }
    }

    fun disconnect() {
        running = false
        ioJob?.cancel()
        runCatching { socket?.close() }
        socket = null
        logger.log("INFO", "断开 RFCOMM")
    }

    fun close() { disconnect(); scope.cancel() }
}