package app.slipnet.trames.core

import java.io.DataInputStream
import java.net.InetSocketAddress
import java.net.Socket

/**
 * Trames: one DNS question through a built-in SOCKS5 bridge (SSH, DNS tunnels,
 * SOCKS5…), sent the way hev-socks5-tunnel does it for them: command 5,
 * UDP packets inside the TCP connection. External cores don't know this command,
 * and the bridges don't know the standard UDP ASSOCIATE. Pure JVM.
 */
object FwdUdpCheck {
    const val CMD_ASSOCIATE = 3
    const val CMD_FWD_UDP = 5

    /** Number of answers, or null if there was no usable reply. */
    fun dnsAnswers(
        host: String,
        port: Int,
        user: String?,
        pass: String?,
        name: String = SocksCheck.TARGET_HOST,
        timeoutMs: Int = 8_000,
        command: Int = CMD_FWD_UDP
    ): Int? = try {
        Socket().use { s ->
            s.soTimeout = timeoutMs
            s.connect(InetSocketAddress(if (host == "0.0.0.0" || host == "::") "127.0.0.1" else host, port), 2_000)
            val out = s.getOutputStream()
            val input = DataInputStream(s.getInputStream())
            val auth = !user.isNullOrEmpty() && !pass.isNullOrEmpty()
            out.write(byteArrayOf(5, 1, if (auth) 2 else 0))
            out.flush()
            val greet = ByteArray(2).also { input.readFully(it) }
            require(greet[1].toInt() == if (auth) 2 else 0)
            if (auth) {
                val u = user!!.toByteArray()
                val p = pass!!.toByteArray()
                out.write(byteArrayOf(1, u.size.toByte()) + u + byteArrayOf(p.size.toByte()) + p)
                out.flush()
                require(ByteArray(2).also { input.readFully(it) }[1].toInt() == 0)
            }
            out.write(byteArrayOf(5, command.toByte(), 0, 1, 0, 0, 0, 0, 0, 0))
            out.flush()
            val head = ByteArray(10).also { input.readFully(it) }
            require(head[1].toInt() == 0)
            val query = byteArrayOf(0x12, 0x34, 1, 0, 0, 1, 0, 0, 0, 0, 0, 0) +
                name.split('.').fold(ByteArray(0)) { a, l -> a + l.length.toByte() + l.toByteArray() } +
                byteArrayOf(0, 0, 1, 0, 1)
            // [length:2][header length:1][SOCKS5 address][packet]
            val addr = byteArrayOf(1, 1, 1, 1, 1, 0, 53)
            out.write(byteArrayOf((query.size shr 8).toByte(), query.size.toByte(), (3 + addr.size).toByte()) + addr + query)
            out.flush()
            val size = input.readUnsignedShort()
            input.skipBytes(input.readUnsignedByte() - 3)
            val answer = ByteArray(size).also { input.readFully(it) }
            require(size >= 12 && answer[0] == query[0] && answer[1] == query[1])
            ((answer[6].toInt() and 0xff) shl 8) or (answer[7].toInt() and 0xff)
        }
    } catch (_: Exception) {
        null
    }
}
