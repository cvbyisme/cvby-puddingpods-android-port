package dev.cvby.puddingport

import java.io.ByteArrayOutputStream
import java.util.LinkedHashMap

data class GaiaFrame(val body: ByteArray)

/** Incremental GAIA v4 RFCOMM decoder. Frame length field covers payload only. */
class GaiaStreamDecoder {
    private val pending = ByteArrayOutputStream()

    @Synchronized
    fun feed(chunk: ByteArray): List<GaiaFrame> {
        val old = pending.toByteArray()
        pending.reset()
        pending.write(old)
        pending.write(chunk)
        val data = pending.toByteArray()
        val result = mutableListOf<GaiaFrame>()
        var pos = 0
        while (data.size - pos >= 2) {
            if ((data[pos].toInt() and 0xff) != 0xff || (data[pos + 1].toInt() and 0xff) != 0x04) {
                pos++
                continue
            }
            if (data.size - pos < 4) break
            val payloadLength = ((data[pos + 2].toInt() and 0xff) shl 8) or (data[pos + 3].toInt() and 0xff)
            if (payloadLength > 4096) { pos++; continue }
            val totalLength = 8 + payloadLength
            if (data.size - pos < totalLength) break
            result += GaiaFrame(data.copyOfRange(pos + 4, pos + totalLength))
            pos += totalLength
        }
        pending.reset()
        if (pos < data.size) pending.write(data, pos, data.size - pos)
        return result
    }

    companion object {
        fun batteryLevels(body: ByteArray): Map<Int, Int> {
            if (body.size < 4 || body[1].u() != 0x1d || body[2].u() != 0x1b || body[3].u() != 0x01) return emptyMap()
            if ((body.size - 4) % 2 != 0) return emptyMap()
            val out = LinkedHashMap<Int, Int>()
            var i = 4
            while (i + 1 < body.size) {
                val id = body[i].u()
                val level = body[i + 1].u()
                if (id in 1..3 && level <= 100) out[id] = level
                i += 2
            }
            return out
        }
        private fun Byte.u() = toInt() and 0xff
    }
}

fun ByteArray.toHex(): String = joinToString(" ") { "%02X".format(it.toInt() and 0xff) }