package com.monkee.iservplan.printing.ipp

import com.monkee.iservplan.printing.security.PinChallenge
import com.monkee.iservplan.printing.security.TofuCertificateException
import com.monkee.iservplan.printing.security.TofuPinStore
import com.monkee.iservplan.printing.security.TofuPinningTrustManager
import java.io.BufferedInputStream
import java.io.ByteArrayOutputStream
import java.io.EOFException
import java.io.InputStream
import java.net.InetSocketAddress
import java.net.Socket
import java.net.SocketTimeoutException
import java.nio.charset.StandardCharsets
import javax.net.ssl.SSLSocket
import javax.net.ssl.SSLSocketFactory
import javax.net.ssl.X509TrustManager

sealed class IppTransportResult {
    data class Success(val body: ByteArray) : IppTransportResult()
    data class PinChallengeResult(val challenge: PinChallenge) : IppTransportResult()
    data class Error(val message: String) : IppTransportResult()
}

fun interface SslSocketFactoryProvider {
    fun create(hostPort: String, pinStore: TofuPinStore, confirmedFingerprint: String?): SSLSocketFactory
}

/**
 * Minimal HTTP/1.1 over Socket (ipp://) / SSLSocket (ipps://) transport for IPP requests.
 * - Connect timeout: 5s, Read timeout: 10s
 * - Does not follow HTTP 3xx redirects
 * - Supports Content-Length and Transfer-Encoding: chunked
 * - Enforces [maxMessageBytes] while reading
 */
class IppTransport(
    private val connectTimeoutMs: Int = CONNECT_TIMEOUT_MS,
    private val readTimeoutMs: Int = READ_TIMEOUT_MS,
    private val maxMessageBytes: Int = IppDecodeLimits().maxMessageBytes,
    private val sslSocketFactoryProvider: SslSocketFactoryProvider = DefaultSslSocketFactoryProvider()
) {
    fun postIpp(
        target: ResolvedIppTarget,
        requestBytes: ByteArray,
        pinStore: TofuPinStore,
        confirmedFingerprint: String? = null
    ): IppTransportResult {
        var socket: Socket? = null
        return try {
            val rawSocket = Socket()
            rawSocket.connect(InetSocketAddress(target.resolvedAddress, target.port), connectTimeoutMs)
            rawSocket.soTimeout = readTimeoutMs

            socket = if (target.encrypted) {
                val factory = sslSocketFactoryProvider.create(
                    target.hostPort,
                    pinStore,
                    confirmedFingerprint
                )
                val sslSocket = factory.createSocket(
                    rawSocket,
                    target.host,
                    target.port,
                    true
                ) as SSLSocket
                sslSocket.soTimeout = readTimeoutMs
                sslSocket.startHandshake()
                sslSocket
            } else {
                rawSocket
            }

            val out = socket.getOutputStream()
            val headers = buildString {
                append("POST ").append(target.path).append(" HTTP/1.1\r\n")
                append("Host: ").append(target.hostHeader).append("\r\n")
                append("Content-Type: application/ipp\r\n")
                append("Content-Length: ").append(requestBytes.size).append("\r\n")
                append("Connection: close\r\n")
                append("\r\n")
            }.toByteArray(StandardCharsets.US_ASCII)
            out.write(headers)
            out.write(requestBytes)
            out.flush()

            val input = BufferedInputStream(socket.getInputStream())
            readHttpResponse(input)
        } catch (e: Throwable) {
            val tofu = findTofuException(e)
            if (tofu != null) {
                IppTransportResult.PinChallengeResult(tofu.challenge)
            } else if (e is SocketTimeoutException) {
                IppTransportResult.Error("Zeitüberschreitung beim Verbinden oder Lesen vom Drucker.")
            } else {
                IppTransportResult.Error("Verbindungsfehler: ${e.message ?: e.javaClass.simpleName}")
            }
        } finally {
            try {
                socket?.close()
            } catch (_: Exception) {
            }
        }
    }

    private fun readHttpResponse(input: InputStream): IppTransportResult {
        val statusLine = readAsciiLine(input, MAX_HEADER_LINE_BYTES)
            ?: return IppTransportResult.Error("Leere HTTP-Antwort vom Drucker.")
        val statusParts = statusLine.split(" ", limit = 3)
        val statusCode = statusParts.getOrNull(1)?.toIntOrNull()
            ?: return IppTransportResult.Error("Ungültige HTTP-Statuszeile.")

        val headers = LinkedHashMap<String, String>()
        var headerBytes = statusLine.length
        while (true) {
            val line = readAsciiLine(input, MAX_HEADER_LINE_BYTES)
                ?: return IppTransportResult.Error("Abgeschnittene HTTP-Header.")
            headerBytes += line.length
            if (headerBytes > MAX_TOTAL_HEADER_BYTES) {
                return IppTransportResult.Error("HTTP-Header überschreiten Größenlimit.")
            }
            if (line.isEmpty()) break
            val colon = line.indexOf(':')
            if (colon > 0) {
                val key = line.substring(0, colon).trim().lowercase()
                val value = line.substring(colon + 1).trim()
                headers[key] = value
            }
        }

        if (statusCode in 300..399) {
            return IppTransportResult.Error("Weiterleitungen werden aus Sicherheitsgründen ignoriert (HTTP $statusCode).")
        }
        if (statusCode != 200) {
            return IppTransportResult.Error("Drucker antwortete mit HTTP $statusCode.")
        }

        val transferEncoding = headers["transfer-encoding"]?.lowercase().orEmpty()
        val bodyBytes = if (transferEncoding.contains("chunked")) {
            readChunkedBody(input)
        } else {
            val contentLength = headers["content-length"]?.toIntOrNull()
            if (contentLength != null) {
                if (contentLength < 0 || contentLength > maxMessageBytes) {
                    return IppTransportResult.Error("Antwort überschreitet Größenlimit ($contentLength Bytes).")
                }
                readFixedLengthBody(input, contentLength)
            } else {
                readUntilEofBounded(input)
            }
        } ?: return IppTransportResult.Error("Antwort abgeschnitten oder Größenlimit überschritten.")

        return IppTransportResult.Success(bodyBytes)
    }

    private fun readFixedLengthBody(input: InputStream, length: Int): ByteArray? {
        val result = ByteArray(length)
        var offset = 0
        while (offset < length) {
            val read = input.read(result, offset, length - offset)
            if (read == -1) return null
            offset += read
        }
        return result
    }

    private fun readChunkedBody(input: InputStream): ByteArray? {
        val out = ByteArrayOutputStream()
        while (true) {
            val sizeLine = readAsciiLine(input, MAX_HEADER_LINE_BYTES) ?: return null
            val semi = sizeLine.indexOf(';')
            val hex = (if (semi >= 0) sizeLine.substring(0, semi) else sizeLine).trim()
            val chunkSize = hex.toIntOrNull(16) ?: return null
            if (chunkSize < 0) return null
            if (chunkSize == 0) {
                // Consume optional trailing headers until empty line
                while (true) {
                    val trailer = readAsciiLine(input, MAX_HEADER_LINE_BYTES) ?: break
                    if (trailer.isEmpty()) break
                }
                return out.toByteArray()
            }
            if (out.size() + chunkSize > maxMessageBytes) {
                return null
            }
            val chunk = readFixedLengthBody(input, chunkSize) ?: return null
            out.write(chunk)
            val crlf = readAsciiLine(input, 8) ?: return null
            if (crlf.isNotEmpty()) return null
        }
    }

    private fun readUntilEofBounded(input: InputStream): ByteArray? {
        val out = ByteArrayOutputStream()
        val buf = ByteArray(4096)
        while (true) {
            val read = input.read(buf)
            if (read == -1) break
            if (out.size() + read > maxMessageBytes) return null
            out.write(buf, 0, read)
        }
        return out.toByteArray()
    }

    private fun readAsciiLine(input: InputStream, maxLen: Int): String? {
        val out = ByteArrayOutputStream()
        while (true) {
            val b = input.read()
            if (b == -1) {
                return if (out.size() == 0) null else throw EOFException("Unerwartetes Stream-Ende")
            }
            if (b == '\n'.code) {
                val bytes = out.toByteArray()
                val len = if (bytes.isNotEmpty() && bytes.last() == '\r'.code.toByte()) {
                    bytes.size - 1
                } else {
                    bytes.size
                }
                return String(bytes, 0, len, StandardCharsets.US_ASCII)
            }
            if (out.size() >= maxLen) return null
            out.write(b)
        }
    }

    private fun findTofuException(t: Throwable?): TofuCertificateException? {
        var cur = t
        var guard = 0
        while (cur != null && guard < 10) {
            if (cur is TofuCertificateException) return cur
            cur = cur.cause
            guard++
        }
        return null
    }

    class DefaultSslSocketFactoryProvider(
        private val systemTrustManager: X509TrustManager? = TofuPinningTrustManager.defaultSystemTrustManager()
    ) : SslSocketFactoryProvider {
        override fun create(
            hostPort: String,
            pinStore: TofuPinStore,
            confirmedFingerprint: String?
        ): SSLSocketFactory = TofuPinningTrustManager.createScopedSslSocketFactory(
            hostPort = hostPort,
            pinStore = pinStore,
            userConfirmedFingerprint = confirmedFingerprint,
            systemTrustManager = systemTrustManager
        )
    }

    companion object {
        const val CONNECT_TIMEOUT_MS = 5_000
        const val READ_TIMEOUT_MS = 10_000
        private const val MAX_HEADER_LINE_BYTES = 4096
        private const val MAX_TOTAL_HEADER_BYTES = 16 * 1024
    }
}
