package com.example.data

import android.util.Base64
import com.example.domain.TailscaleSecurity
import com.example.model.ServerConfig
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.withContext
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.InputStream
import java.io.OutputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.security.MessageDigest
import java.security.SecureRandom
import javax.net.ssl.SSLSocketFactory

/**
 * Pure standard-library RFC 6455 WebSocket client for low-latency persistent terminal streaming
 * over Tailscale/loopback without adding third-party networking SDKs.
 */
object TailscaleWebSocketClient {

    class WebSocketUnsupportedException(message: String) : IllegalStateException(message)

    private const val MAX_FRAME_BYTES = 262_144
    private const val WS_MAGIC_GUID = "258EAFA5-E914-47DA-95CA-C5AB0DC85B11"

    suspend fun streamSession(
        config: ServerConfig,
        path: String,
        useTls: Boolean = config.effectiveUseTls,
        onFrameText: (String) -> Unit
    ) = withContext(Dispatchers.IO) {
        require(TailscaleSecurity.isAllowedServerHost(config.host)) {
            "WebSocket host blocked by Tailscale security policy."
        }
        val socket: Socket = if (useTls) {
            val pinCfg = config.toTlsPinConfig()
            val factory = if (pinCfg != null) {
                HttpClientPool.buildPinnedClient(pinCfg, connectMs = 4_000L, readMs = 15_000L)
                    .getOrThrow().sslSocketFactory
            } else {
                SSLSocketFactory.getDefault() as SSLSocketFactory
            }
            factory.createSocket()
        } else {
            Socket()
        }
        socket.use { sock ->
            sock.connect(InetSocketAddress(config.host, config.port), 4_000)
            sock.soTimeout = 15_000

            val nonce = ByteArray(16).also { SecureRandom().nextBytes(it) }
            val wsKey = Base64.encodeToString(nonce, Base64.NO_WRAP)
            val expectedAccept = Base64.encodeToString(
                MessageDigest.getInstance("SHA-1").digest((wsKey + WS_MAGIC_GUID).toByteArray(Charsets.US_ASCII)),
                Base64.NO_WRAP
            )

            val out = sock.getOutputStream()
            val req = buildString {
                append("GET $path HTTP/1.1\r\n")
                append("Host: ${config.host}:${config.port}\r\n")
                append("Upgrade: websocket\r\n")
                append("Connection: Upgrade\r\n")
                append("Sec-WebSocket-Key: $wsKey\r\n")
                append("Sec-WebSocket-Version: 13\r\n")
                append("Authorization: Bearer ${config.authToken}\r\n")
                append("\r\n")
            }
            out.write(req.toByteArray(Charsets.UTF_8))
            out.flush()

            val input = BufferedInputStream(sock.getInputStream())
            val statusLine = readHttpLine(input)
            if (!statusLine.startsWith("HTTP/1.1 101")) {
                throw WebSocketUnsupportedException("Server did not upgrade to WebSocket ($statusLine)")
            }
            var acceptHeader = ""
            while (true) {
                val line = readHttpLine(input)
                if (line.isEmpty()) break
                if (line.startsWith("Sec-WebSocket-Accept:", ignoreCase = true)) {
                    acceptHeader = line.substringAfter(':').trim()
                }
            }
            if (acceptHeader.isNotEmpty() && acceptHeader != expectedAccept) {
                throw WebSocketUnsupportedException("Invalid WebSocket accept digest.")
            }

            while (currentCoroutineContext().isActive) {
                val b0 = input.read()
                if (b0 == -1) break
                val b1 = input.read()
                if (b1 == -1) break

                val opcode = b0 and 0x0F
                val masked = (b1 and 0x80) != 0
                var len = (b1 and 0x7F).toLong()
                when {
                    len == 126L -> {
                        len = ((readByte(input) shl 8) or readByte(input)).toLong()
                    }
                    len == 127L -> {
                        var extended = 0L
                        repeat(8) { extended = (extended shl 8) or readByte(input).toLong() }
                        len = extended
                    }
                }
                if (len < 0 || len > MAX_FRAME_BYTES) {
                    error("WebSocket frame exceeded safe bound ($len bytes).")
                }
                val maskKey = if (masked) ByteArray(4) { readByte(input).toByte() } else null
                val payload = ByteArray(len.toInt())
                var offset = 0
                while (offset < payload.size) {
                    val read = input.read(payload, offset, payload.size - offset)
                    if (read == -1) throw EOFException("Unexpected end of WebSocket frame")
                    offset += read
                }
                if (maskKey != null) {
                    for (i in payload.indices) {
                        payload[i] = (payload[i].toInt() xor maskKey[i % 4].toInt()).toByte()
                    }
                }

                when (opcode) {
                    0x1, 0x0 -> onFrameText(payload.toString(Charsets.UTF_8))
                    0x8 -> {
                        sendControlFrame(out, 0x8, ByteArray(0))
                        break
                    }
                    0x9 -> sendControlFrame(out, 0xA, payload)
                }
            }
        }
    }

    private fun sendControlFrame(out: OutputStream, opcode: Int, payload: ByteArray) {
        val maskedPayload = payload.take(125).toByteArray()
        val mask = ByteArray(4).also { SecureRandom().nextBytes(it) }
        val header = byteArrayOf((0x80 or opcode).toByte(), (0x80 or maskedPayload.size).toByte())
        val frame = ByteArrayOutputStream().apply {
            write(header)
            write(mask)
            for (i in maskedPayload.indices) {
                write(maskedPayload[i].toInt() xor mask[i % 4].toInt())
            }
        }
        out.write(frame.toByteArray())
        out.flush()
    }

    private fun readHttpLine(input: InputStream): String {
        val buf = ByteArrayOutputStream()
        while (true) {
            val ch = input.read()
            if (ch == -1 || ch == '\n'.code) break
            if (ch != '\r'.code) buf.write(ch)
            if (buf.size() > 8192) break
        }
        return buf.toString(Charsets.UTF_8.name())
    }

    private fun readByte(input: InputStream): Int {
        val v = input.read()
        if (v == -1) throw EOFException("Unexpected WebSocket stream EOF")
        return v
    }
}
