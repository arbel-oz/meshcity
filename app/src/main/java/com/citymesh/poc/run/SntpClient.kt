package com.citymesh.poc.run

import com.citymesh.poc.contract.Clock
import com.citymesh.poc.contract.Constants
import java.io.IOException
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress
import java.nio.ByteBuffer

/**
 * Minimal SNTP (RFC 4330) client over UDP 123. Blocking: call it from an IO dispatcher.
 * The only network call of the app (AGENTS.md §9).
 */
class SntpClient(
    private val clock: Clock,
    private val host: String = Constants.SNTP_HOST,
    private val timeoutMs: Int = 2_000,
) {
    /** Sends one request; returns null on any failure or timeout. */
    fun query(): SntpSample? =
        try {
            DatagramSocket().use { socket ->
                socket.soTimeout = timeoutMs
                val request = ByteArray(PACKET_SIZE).also { it[0] = CLIENT_MODE_V3 }
                val address = InetAddress.getByName(host)
                val t0 = clock.nowMs()
                writeTimestamp(request, TRANSMIT_OFFSET, t0)
                socket.send(DatagramPacket(request, request.size, address, PORT))
                val reply = ByteArray(PACKET_SIZE)
                socket.receive(DatagramPacket(reply, reply.size))
                val t3 = clock.nowMs()
                if (!isValidReply(reply)) return null
                SntpSample(t0, readTimestamp(reply, RECEIVE_OFFSET), readTimestamp(reply, TRANSMIT_OFFSET), t3)
            }
        } catch (_: IOException) {
            null
        } catch (_: SecurityException) {
            null
        }

    // RFC 4330 §5: server mode, stratum 1..15, non-zero transmit time (kiss-o'-death fails this).
    private fun isValidReply(reply: ByteArray): Boolean {
        val mode = reply[0].toInt() and 0x07
        val stratum = reply[1].toInt() and 0xFF
        val transmitNonZero = (TRANSMIT_OFFSET until TRANSMIT_OFFSET + 8).any { reply[it] != 0.toByte() }
        return mode == SERVER_MODE && stratum in 1..15 && transmitNonZero
    }

    private companion object {
        const val PORT = 123
        const val PACKET_SIZE = 48
        const val CLIENT_MODE_V3: Byte = 0x1B
        const val SERVER_MODE = 4
        const val RECEIVE_OFFSET = 32
        const val TRANSMIT_OFFSET = 40
        const val NTP_EPOCH_OFFSET_SEC = 2_208_988_800L

        fun readTimestamp(
            buffer: ByteArray,
            offset: Int,
        ): Long {
            val data = ByteBuffer.wrap(buffer, offset, 8)
            val seconds = data.int.toLong() and 0xFFFF_FFFFL
            val fraction = data.int.toLong() and 0xFFFF_FFFFL
            return (seconds - NTP_EPOCH_OFFSET_SEC) * 1_000 + fraction * 1_000 / 0x1_0000_0000L
        }

        fun writeTimestamp(
            buffer: ByteArray,
            offset: Int,
            timeMs: Long,
        ) {
            val seconds = timeMs / 1_000 + NTP_EPOCH_OFFSET_SEC
            val fraction = (timeMs % 1_000) * 0x1_0000_0000L / 1_000
            ByteBuffer.wrap(buffer, offset, 8).putInt(seconds.toInt()).putInt(fraction.toInt())
        }
    }
}
