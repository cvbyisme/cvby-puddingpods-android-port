package dev.cvby.puddingport

import android.content.Context
import java.io.File
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

class SessionLogger(context: Context) {
    private val file = File(context.filesDir, "puddingpods-session.log")
    private val format = SimpleDateFormat("yyyy-MM-dd HH:mm:ss.SSS", Locale.US)

    @Synchronized
    fun log(level: String, message: String) {
        runCatching {
            file.appendText("${format.format(Date())} [$level] $message\n")
        }
    }

    @Synchronized
    fun read(): String = runCatching { file.takeIf { it.exists() }?.readText().orEmpty() }
        .getOrDefault("读取日志失败")

    fun path(): String = file.absolutePath
    fun clear() { runCatching { file.writeText("") } }
}