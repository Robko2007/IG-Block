package com.focuslock.app.lock

import android.os.SystemClock
import java.net.DatagramPacket
import java.net.DatagramSocket
import java.net.InetAddress

/** Minimal SNTP client (one UDP packet). Returns epoch millis or null when offline. */
object SntpClient {
    private val HOSTS = listOf("time.google.com", "pool.ntp.org", "time.cloudflare.com")
    private const val NTP_TO_UNIX_SECONDS = 2_208_988_800L

    fun fetchTimeMillis(timeoutMs: Int = 2500): Long? {
        for (host in HOSTS) {
            try {
                return query(host, timeoutMs)
            } catch (_: Exception) {
                // try next host
            }
        }
        return null
    }

    private fun query(host: String, timeoutMs: Int): Long {
        DatagramSocket().use { socket ->
            socket.soTimeout = timeoutMs
            val addr = InetAddress.getByName(host)
            val buf = ByteArray(48)
            buf[0] = 0x1B // LI=0, VN=3, Mode=3 (client)
            val t0 = SystemClock.elapsedRealtime()
            socket.send(DatagramPacket(buf, buf.size, addr, 123))
            val resp = DatagramPacket(ByteArray(48), 48)
            socket.receive(resp)
            val rtt = SystemClock.elapsedRealtime() - t0
            val d = resp.data
            require((d[0].toInt() and 0x07) == 4) { "not a server reply" }
            val secs = readUInt32(d, 40)
            val frac = readUInt32(d, 44)
            require(secs > 0) { "empty timestamp" }
            val ms = (secs - NTP_TO_UNIX_SECONDS) * 1000 + (frac * 1000) / 0x1_0000_0000L
            return ms + rtt / 2
        }
    }

    private fun readUInt32(b: ByteArray, o: Int): Long =
        ((b[o].toLong() and 0xFF) shl 24) or ((b[o + 1].toLong() and 0xFF) shl 16) or
            ((b[o + 2].toLong() and 0xFF) shl 8) or (b[o + 3].toLong() and 0xFF)
}
