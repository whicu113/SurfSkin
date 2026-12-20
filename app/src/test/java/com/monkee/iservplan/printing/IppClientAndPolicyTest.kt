package com.monkee.iservplan.printing

import com.monkee.iservplan.printing.core.PrinterSupportState
import com.monkee.iservplan.printing.ipp.AddressResolutionResult
import com.monkee.iservplan.printing.ipp.DnsResolver
import com.monkee.iservplan.printing.ipp.IppAddressPolicy
import com.monkee.iservplan.printing.ipp.IppAttribute
import com.monkee.iservplan.printing.ipp.IppAttributeGroup
import com.monkee.iservplan.printing.ipp.IppClient
import com.monkee.iservplan.printing.ipp.IppConstants
import com.monkee.iservplan.printing.ipp.IppDecodeLimits
import com.monkee.iservplan.printing.ipp.IppEncoder
import com.monkee.iservplan.printing.ipp.IppResponse
import com.monkee.iservplan.printing.ipp.IppTransport
import com.monkee.iservplan.printing.ipp.IppValue
import com.monkee.iservplan.printing.security.InMemoryTofuPinStore
import com.monkee.iservplan.printing.security.PinChallenge
import com.monkee.iservplan.printing.security.TofuCertificateException
import com.monkee.iservplan.printing.security.TofuPinningTrustManager
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNotNull
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test
import java.io.ByteArrayOutputStream
import java.math.BigInteger
import java.net.InetAddress
import java.net.ServerSocket
import java.nio.charset.StandardCharsets
import java.security.Principal
import java.security.PublicKey
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import java.util.Date
import java.util.concurrent.Executors
import javax.net.ssl.X509TrustManager
import javax.security.auth.x500.X500Principal

class IppClientAndPolicyTest {

    private fun testPolicy() = IppAddressPolicy(
        allowLoopbackForTesting = false,
        dnsResolver = DnsResolver { host ->
            when (host) {
                "public.example" -> listOf(InetAddress.getByName("8.8.8.8"))
                "localhost" -> listOf(InetAddress.getByName("127.0.0.1"))
                "mixed.local" -> listOf(
                    InetAddress.getByName("192.168.1.50"),
                    InetAddress.getByName("8.8.8.8")
                )
                "printer.local" -> listOf(InetAddress.getByName("192.168.1.44"))
                else -> listOf(InetAddress.getByName(host))
            }
        }
    )

    @Test
    fun `address policy rejects public IPv4, IPv6 and public hostnames`() {
        val policy = testPolicy()
        assertTrue(policy.parseAndResolve("ipps://8.8.8.8") is AddressResolutionResult.Rejected)
        assertTrue(policy.parseAndResolve("ipps://[2001:4860:4860::8888]") is AddressResolutionResult.Rejected)
        assertTrue(policy.parseAndResolve("ipps://public.example") is AddressResolutionResult.Rejected)
        assertTrue(policy.parseAndResolve("ipp://0.0.0.0") is AddressResolutionResult.Rejected)
        assertTrue(policy.parseAndResolve("ipp://224.0.0.1") is AddressResolutionResult.Rejected)
    }

    @Test
    fun `address policy rejects loopback addresses by default`() {
        val policy = testPolicy()
        assertTrue(policy.parseAndResolve("ipp://127.0.0.1") is AddressResolutionResult.Rejected)
        assertTrue(policy.parseAndResolve("ipp://[::1]") is AddressResolutionResult.Rejected)
        assertTrue(policy.parseAndResolve("ipp://localhost") is AddressResolutionResult.Rejected)
    }

    @Test
    fun `address policy rejects mixed DNS resolution containing any public IP`() {
        val policy = testPolicy()
        assertTrue(policy.parseAndResolve("ipps://mixed.local") is AddressResolutionResult.Rejected)
    }

    @Test
    fun `address policy allows private RFC 1918, link-local, ULA and dot-local private targets`() {
        val policy = testPolicy()
        val private10 = policy.parseAndResolve("10.0.0.15") as AddressResolutionResult.Allowed
        assertEquals(631, private10.target.port)
        assertEquals("/ipp/print", private10.target.path)
        assertTrue(private10.target.encrypted)

        assertTrue(policy.parseAndResolve("ipp://172.16.5.10:631/printers/laser") is AddressResolutionResult.Allowed)
        assertTrue(policy.parseAndResolve("ipps://169.254.10.20") is AddressResolutionResult.Allowed)
        assertTrue(policy.parseAndResolve("ipps://[fe80::1]") is AddressResolutionResult.Allowed)
        assertTrue(policy.parseAndResolve("ipps://[fd12:3456::1]") is AddressResolutionResult.Allowed)
        assertTrue(policy.parseAndResolve("ipps://printer.local") is AddressResolutionResult.Allowed)
    }

    @Test
    fun `ipp client succeeds with Content-Length and warns on unencrypted ipp`() {
        val ippBytes = IppEncoder.encodeResponse(samplePrinterResponse())
        val httpResponse = buildHttp200(ippBytes, chunked = false)

        withFakeServer(httpResponse) { port ->
            val client = testLoopbackClient()
            val outcome = client.getPrinterAttributes("ipp://127.0.0.1:$port/ipp/print")

            assertTrue(outcome.isSuccess)
            assertFalse(outcome.encrypted)
            assertTrue(outcome.warnings.any { it.contains("Unverschlüsselte") })
            assertEquals("FakeLab Printer", outcome.printerInfo.name)
            assertEquals(PrinterSupportState.SUPPORTED, outcome.capabilities.mediaFormats.printerSupport)
        }
    }

    @Test
    fun `ipp client succeeds with chunked transfer encoding`() {
        val ippBytes = IppEncoder.encodeResponse(samplePrinterResponse())
        val httpResponse = buildHttp200(ippBytes, chunked = true)

        withFakeServer(httpResponse) { port ->
            val client = testLoopbackClient()
            val outcome = client.getPrinterAttributes("ipp://127.0.0.1:$port/ipp/print")

            assertTrue(outcome.isSuccess)
            assertEquals("FakeLab Printer", outcome.printerInfo.name)
        }
    }

    @Test
    fun `ipp client rejects truncated response cleanly`() {
        val client = boundedLoopbackClient()
        val truncated = "HTTP/1.1 200 OK\r\nContent-Length: 50\r\n\r\nabc".toByteArray(StandardCharsets.US_ASCII)
        withFakeServer(truncated) { port ->
            val outcome = client.getPrinterAttributes("ipp://127.0.0.1:$port")
            assertFalse(outcome.isSuccess)
            assertNotNull(outcome.errorMessage)
            assertEquals(PrinterSupportState.UNKNOWN, outcome.capabilities.mediaFormats.printerSupport)
        }
    }

    @Test
    fun `ipp client rejects oversized response cleanly`() {
        val client = boundedLoopbackClient()
        val oversized = buildHttp200(ByteArray(300), chunked = false)
        withFakeServer(oversized) { port ->
            val outcome = client.getPrinterAttributes("ipp://127.0.0.1:$port")
            assertFalse(outcome.isSuccess)
            assertEquals(PrinterSupportState.UNKNOWN, outcome.capabilities.mediaFormats.printerSupport)
        }
    }

    @Test
    fun `ipp client handles read timeout cleanly`() {
        val client = boundedLoopbackClient()
        withSilentServer(sleepMs = 800) { port ->
            val outcome = client.getPrinterAttributes("ipp://127.0.0.1:$port")
            assertFalse(outcome.isSuccess)
            assertEquals(PrinterSupportState.UNKNOWN, outcome.capabilities.mediaFormats.printerSupport)
        }
    }

    @Test
    fun `ipp client ignores HTTP 302 redirect`() {
        val client = boundedLoopbackClient()
        val redirect = "HTTP/1.1 302 Found\r\nLocation: http://127.0.0.1:9999/\r\nContent-Length: 0\r\n\r\n"
            .toByteArray(StandardCharsets.US_ASCII)
        withFakeServer(redirect) { port ->
            val outcome = client.getPrinterAttributes("ipp://127.0.0.1:$port")
            assertFalse(outcome.isSuccess)
            assertTrue(outcome.errorMessage.orEmpty().contains("Weiterleitungen"))
        }
    }

    @Test
    fun `tofu trust manager requires confirmation on first self-signed contact`() {
        val pinStore = InMemoryTofuPinStore()
        val certA = FakeX509Certificate(byteArrayOf(1, 2, 3, 4), "CN=PrinterA", "CN=PrinterA")
        val tm = TofuPinningTrustManager("192.168.1.10:631", pinStore, null, alwaysRejectSystemTm())

        val ex = runCatching { tm.checkServerTrusted(arrayOf(certA), "RSA") }.exceptionOrNull()
        assertTrue(ex is TofuCertificateException)
        assertTrue((ex as TofuCertificateException).challenge is PinChallenge.ConfirmationRequired)
        assertNull(pinStore.getPin("192.168.1.10:631"))
    }

    @Test
    fun `tofu trust manager accepts, stores and clears confirmed self-signed fingerprint`() {
        val pinStore = InMemoryTofuPinStore()
        val certA = FakeX509Certificate(byteArrayOf(1, 2, 3, 4), "CN=PrinterA", "CN=PrinterA")
        val fpA = TofuPinningTrustManager.computeSha256Fingerprint(certA)

        TofuPinningTrustManager("192.168.1.10:631", pinStore, fpA, alwaysRejectSystemTm())
            .checkServerTrusted(arrayOf(certA), "RSA")
        assertEquals(fpA, pinStore.getPin("192.168.1.10:631"))

        // Subsequent connection succeeds without re-confirming
        TofuPinningTrustManager("192.168.1.10:631", pinStore, null, alwaysRejectSystemTm())
            .checkServerTrusted(arrayOf(certA), "RSA")

        // Clearing pin removes stored fingerprint
        pinStore.clearPin("192.168.1.10:631")
        assertNull(pinStore.getPin("192.168.1.10:631"))
    }

    @Test
    fun `tofu trust manager aborts on fingerprint mismatch without auto-replacing`() {
        val pinStore = InMemoryTofuPinStore()
        val certA = FakeX509Certificate(byteArrayOf(1, 2, 3, 4), "CN=PrinterA", "CN=PrinterA")
        val certB = FakeX509Certificate(byteArrayOf(9, 8, 7, 6), "CN=PrinterB", "CN=PrinterB")
        val fpA = TofuPinningTrustManager.computeSha256Fingerprint(certA)
        pinStore.savePin("192.168.1.10:631", fpA)

        val tm = TofuPinningTrustManager("192.168.1.10:631", pinStore, null, alwaysRejectSystemTm())
        val ex = runCatching { tm.checkServerTrusted(arrayOf(certB), "RSA") }.exceptionOrNull()
        assertTrue(ex is TofuCertificateException)
        assertTrue((ex as TofuCertificateException).challenge is PinChallenge.Mismatch)
        // Stored pin must remain unchanged
        assertEquals(fpA, pinStore.getPin("192.168.1.10:631"))
    }

    @Test
    fun `tofu trust manager delegates CA-signed certificates to standard check and does not weaken it`() {
        val pinStore = InMemoryTofuPinStore()
        // Non-self-signed cert (issuer != subject) that fails system CA verification (e.g. expired/untrusted CA)
        val invalidCaCert = FakeX509Certificate(
            rawEncoded = byteArrayOf(5, 5, 5, 5),
            subjectDn = "CN=Printer",
            issuerDn = "CN=UntrustedSchoolCA"
        )
        val fp = TofuPinningTrustManager.computeSha256Fingerprint(invalidCaCert)

        // Even if userConfirmedFingerprint is passed, TOFU must NOT bypass standard CA failure for non-self-signed certs
        val tm = TofuPinningTrustManager("192.168.1.10:631", pinStore, fp, alwaysRejectSystemTm())
        val ex = runCatching { tm.checkServerTrusted(arrayOf(invalidCaCert), "RSA") }.exceptionOrNull()
        assertTrue(ex is CertificateException)
        assertFalse(ex is TofuCertificateException)
        assertNull(pinStore.getPin("192.168.1.10:631"))

        // Valid CA-signed cert accepted by systemTrustManager passes without TOFU prompt
        val validSystemTm = object : X509TrustManager {
            override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {}
            override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {}
            override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
        }
        TofuPinningTrustManager("192.168.1.10:631", pinStore, null, validSystemTm)
            .checkServerTrusted(arrayOf(invalidCaCert), "RSA")
    }

    private fun alwaysRejectSystemTm() = object : X509TrustManager {
        override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {}
        override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
            throw CertificateException("Untrusted by system CA")
        }
        override fun getAcceptedIssuers(): Array<X509Certificate> = emptyArray()
    }

    private fun testLoopbackClient(): IppClient = IppClient(
        addressPolicy = IppAddressPolicy(allowLoopbackForTesting = true),
        pinStore = InMemoryTofuPinStore()
    )

    private fun boundedLoopbackClient(): IppClient {
        val limits = IppDecodeLimits(maxMessageBytes = 128)
        return IppClient(
            addressPolicy = IppAddressPolicy(allowLoopbackForTesting = true),
            pinStore = InMemoryTofuPinStore(),
            limits = limits,
            transport = IppTransport(connectTimeoutMs = 1_000, readTimeoutMs = 300, maxMessageBytes = limits.maxMessageBytes)
        )
    }

    private fun samplePrinterResponse(): IppResponse = IppResponse(
        majorVersion = 2,
        minorVersion = 0,
        statusCode = IppConstants.STATUS_OK,
        requestId = 1,
        groups = listOf(
            IppAttributeGroup(
                IppConstants.TAG_PRINTER_ATTRIBUTES,
                listOf(
                    IppAttribute("printer-make-and-model", listOf(IppValue.TextValue(IppConstants.TAG_TEXT_WITHOUT_LANGUAGE, "FakeLab Printer"))),
                    IppAttribute("media-supported", listOf(IppValue.TextValue(IppConstants.TAG_KEYWORD, "iso_a4_210x297mm")))
                )
            )
        )
    )

    private fun buildHttp200(body: ByteArray, chunked: Boolean): ByteArray {
        val out = ByteArrayOutputStream()
        if (!chunked) {
            out.write("HTTP/1.1 200 OK\r\nContent-Type: application/ipp\r\nContent-Length: ${body.size}\r\n\r\n".toByteArray(StandardCharsets.US_ASCII))
            out.write(body)
        } else {
            out.write("HTTP/1.1 200 OK\r\nContent-Type: application/ipp\r\nTransfer-Encoding: chunked\r\n\r\n".toByteArray(StandardCharsets.US_ASCII))
            val split = (body.size / 2).coerceAtLeast(1)
            val part1 = body.copyOfRange(0, split)
            val part2 = body.copyOfRange(split, body.size)
            out.write("${part1.size.toString(16)}\r\n".toByteArray(StandardCharsets.US_ASCII))
            out.write(part1)
            out.write("\r\n".toByteArray(StandardCharsets.US_ASCII))
            if (part2.isNotEmpty()) {
                out.write("${part2.size.toString(16)}\r\n".toByteArray(StandardCharsets.US_ASCII))
                out.write(part2)
                out.write("\r\n".toByteArray(StandardCharsets.US_ASCII))
            }
            out.write("0\r\n\r\n".toByteArray(StandardCharsets.US_ASCII))
        }
        return out.toByteArray()
    }

    private fun withFakeServer(responseBytes: ByteArray, block: (Int) -> Unit) {
        val executor = Executors.newSingleThreadExecutor()
        val server = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))
        try {
            executor.submit {
                server.accept().use { client ->
                    val input = client.getInputStream()
                    val buf = ByteArray(1024)
                    input.read(buf)
                    client.getOutputStream().apply {
                        write(responseBytes)
                        flush()
                    }
                }
            }
            block(server.localPort)
        } finally {
            server.close()
            executor.shutdownNow()
        }
    }

    private fun withSilentServer(sleepMs: Long, block: (Int) -> Unit) {
        val executor = Executors.newSingleThreadExecutor()
        val server = ServerSocket(0, 1, InetAddress.getByName("127.0.0.1"))
        try {
            executor.submit {
                server.accept().use {
                    Thread.sleep(sleepMs)
                }
            }
            block(server.localPort)
        } finally {
            server.close()
            executor.shutdownNow()
        }
    }

    private class FakeX509Certificate(
        private val rawEncoded: ByteArray,
        private val subjectDn: String,
        private val issuerDn: String
    ) : X509Certificate() {
        override fun getEncoded(): ByteArray = rawEncoded
        override fun getSubjectX500Principal(): X500Principal = X500Principal(subjectDn)
        override fun getIssuerX500Principal(): X500Principal = X500Principal(issuerDn)
        override fun hasUnsupportedCriticalExtension(): Boolean = false
        override fun getCriticalExtensionOIDs(): MutableSet<String>? = null
        override fun getNonCriticalExtensionOIDs(): MutableSet<String>? = null
        override fun getExtensionValue(oid: String?): ByteArray? = null
        override fun checkValidity() {}
        override fun checkValidity(date: Date?) {}
        override fun getVersion(): Int = 3
        override fun getSerialNumber(): BigInteger = BigInteger.ONE
        override fun getIssuerDN(): Principal = X500Principal(issuerDn)
        override fun getSubjectDN(): Principal = X500Principal(subjectDn)
        override fun getNotBefore(): Date = Date(0)
        override fun getNotAfter(): Date = Date(Long.MAX_VALUE)
        override fun getTBSCertificate(): ByteArray = rawEncoded
        override fun getSignature(): ByteArray = rawEncoded
        override fun getSigAlgName(): String = "SHA256withRSA"
        override fun getSigAlgOID(): String = "1.2.840.113549.1.1.11"
        override fun getSigAlgParams(): ByteArray? = null
        override fun getIssuerUniqueID(): BooleanArray? = null
        override fun getSubjectUniqueID(): BooleanArray? = null
        override fun getKeyUsage(): BooleanArray? = null
        override fun getBasicConstraints(): Int = -1
        override fun verify(key: PublicKey?) {}
        override fun verify(key: PublicKey?, sigProvider: String?) {}
        override fun toString(): String = subjectDn
        override fun getPublicKey(): PublicKey = throw UnsupportedOperationException()
    }
}
