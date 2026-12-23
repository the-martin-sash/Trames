package app.slipnet.trames.core

import java.io.IOException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.ServerSocket
import java.net.Socket
import java.net.SocketAddress
import javax.net.SocketFactory

/**
 * Trames: sends the TLS ClientHello in two parts cut in the middle of the site
 * name (the idea of ByeDPI; the code comes from WM), so a filter that reads
 * single packets does not see the name. No help when the address itself is
 * blocked. Pure JVM.
 */
object HelloSplit {
    enum class Mode {
        /** Two TLS records, each in a TCP segment of its own. */
        RECORDS,
        /** One TLS record cut into two TCP segments. */
        SEGMENTS
    }

    /** Sockets for an HTTP client whose requests all go to [host]. */
    fun factory(host: String, mode: Mode): SocketFactory = object : SocketFactory() {
        override fun createSocket(): Socket = SplitSocket(host, mode)
        override fun createSocket(h: String?, p: Int): Socket = throw UnsupportedOperationException()
        override fun createSocket(h: String?, p: Int, l: InetAddress?, lp: Int): Socket = throw UnsupportedOperationException()
        override fun createSocket(a: InetAddress?, p: Int): Socket = throw UnsupportedOperationException()
        override fun createSocket(a: InetAddress?, p: Int, l: InetAddress?, lp: Int): Socket = throw UnsupportedOperationException()
    }

    /**
     * Connects to the target through a one-connection relay on 127.0.0.1 that
     * does the cutting: Android's TLS writes to the socket's descriptor
     * directly and would bypass a wrapped stream.
     */
    private class SplitSocket(private val host: String, private val mode: Mode) : Socket() {
        private val remote = Socket()

        override fun connect(endpoint: SocketAddress) = connect(endpoint, 0)

        override fun connect(endpoint: SocketAddress, timeout: Int) {
            try {
                remote.tcpNoDelay = true
                remote.connect(endpoint, timeout)
                ServerSocket(0, 1, InetAddress.getByName("127.0.0.1")).use { listener ->
                    listener.soTimeout = 2_000
                    super.connect(listener.localSocketAddress, 2_000)
                    val local = listener.accept()
                    if (local.port != localPort) {
                        local.close()
                        throw IOException("another program took the relay")
                    }
                    pump("hello-up", local, remote) { out, inp -> firstRecord(inp)?.let { writeParts(out, cut(it, host, mode)) } }
                    pump("hello-down", remote, local) { _, _ -> }
                }
            } catch (e: Exception) {
                close()
                throw e
            }
        }

        override fun close() {
            // null while Socket's own constructor runs
            @Suppress("UNNECESSARY_SAFE_CALL")
            try { remote?.close() } catch (_: Exception) {}
            super.close()
        }
    }

    private fun pump(name: String, from: Socket, to: Socket, first: (OutputStream, InputStream) -> Unit) {
        Thread({
            try {
                val inp = from.getInputStream()
                val out = to.getOutputStream()
                first(out, inp)
                val buf = ByteArray(16 * 1024)
                while (true) {
                    val n = inp.read(buf)
                    if (n < 0) break
                    out.write(buf, 0, n)
                }
            } catch (_: Exception) {
            } finally {
                try { from.close() } catch (_: Exception) {}
                try { to.close() } catch (_: Exception) {}
            }
        }, name).apply { isDaemon = true }.start()
    }

    private fun writeParts(out: OutputStream, parts: List<ByteArray>) {
        for ((i, p) in parts.withIndex()) {
            if (i > 0) Thread.sleep(60)
            out.write(p)
            out.flush()
        }
    }

    /** The first TLS record: header (5 bytes) and body; what was read if it isn't one. */
    private fun firstRecord(inp: InputStream): ByteArray? {
        val head = readUpTo(inp, 5)
        if (head.isEmpty()) return null
        if (head.size < 5 || head[0].toInt() != 0x16) return head
        val len = ((head[3].toInt() and 0xff) shl 8) or (head[4].toInt() and 0xff)
        return head + readUpTo(inp, len)
    }

    private fun readUpTo(inp: InputStream, n: Int): ByteArray {
        val b = ByteArray(n)
        var off = 0
        while (off < n) {
            val r = inp.read(b, off, n - off)
            if (r < 0) break
            off += r
        }
        return b.copyOf(off)
    }

    fun cut(record: ByteArray, host: String, mode: Mode): List<ByteArray> {
        if (record.size < 60 || record[0].toInt() != 0x16) return listOf(record)
        val name = host.toByteArray(Charsets.US_ASCII)
        val at = (5..record.size - name.size).firstOrNull { i -> name.indices.all { record[i + it] == name[it] } }
        // in the middle of the name, or of the record if there is no name
        val pos = if (at != null) at + name.size / 2 else record.size / 2
        val a = record.copyOfRange(0, pos)
        val b = record.copyOfRange(pos, record.size)
        if (mode == Mode.SEGMENTS) return listOf(a, b)
        fun rec(body: ByteArray) =
            byteArrayOf(0x16, record[1], record[2], (body.size shr 8).toByte(), body.size.toByte()) + body
        return listOf(rec(a.copyOfRange(5, a.size)), rec(b))
    }
}
