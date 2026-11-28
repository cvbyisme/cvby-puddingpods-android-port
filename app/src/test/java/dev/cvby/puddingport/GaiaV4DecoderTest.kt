package dev.cvby.puddingport

import org.junit.Assert.assertEquals
import org.junit.Test

class GaiaV4DecoderTest {
    private val response = "FF 04 00 06 00 1D 1B 01 01 64 02 64 03 5E".hex()

    @Test fun readsAllThreeBatteriesAtEveryPacketSplit() {
        for (split in 1 until response.size) {
            val decoder = GaiaStreamDecoder()
            assertEquals(0, decoder.feed(response.copyOfRange(0, split)).size)
            val frame = decoder.feed(response.copyOfRange(split, response.size)).single()
            assertEquals(mapOf(1 to 100, 2 to 100, 3 to 94), GaiaStreamDecoder.batteryLevels(frame.body))
        }
    }

    @Test fun readsConcatenatedFrames() {
        val decoder = GaiaStreamDecoder()
        assertEquals(2, decoder.feed(response + response).size)
    }

    @Test fun invalidBatteryIsIgnored() {
        val body = "00 1D 1B 01 02 FF".hex()
        assertEquals(emptyMap<Int, Int>(), GaiaStreamDecoder.batteryLevels(body))
    }

    private fun String.hex() = trim().split(Regex("\\s+")).map { it.toInt(16).toByte() }.toByteArray()
}