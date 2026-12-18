package com.monkee.iservplan.printing.security

import android.content.Context
import java.security.KeyStore
import java.security.MessageDigest
import java.security.cert.CertificateException
import java.security.cert.X509Certificate
import javax.net.ssl.SSLContext
import javax.net.ssl.SSLSocketFactory
import javax.net.ssl.TrustManagerFactory
import javax.net.ssl.X509TrustManager

interface TofuPinStore {
    fun getPin(hostPort: String): String?
    fun savePin(hostPort: String, sha256Fingerprint: String)
    fun clearPin(hostPort: String)
}

class InMemoryTofuPinStore : TofuPinStore {
    private val pins = LinkedHashMap<String, String>()

    override fun getPin(hostPort: String): String? = pins[hostPort]

    override fun savePin(hostPort: String, sha256Fingerprint: String) {
        pins[hostPort] = sha256Fingerprint
    }

    override fun clearPin(hostPort: String) {
        pins.remove(hostPort)
    }
}

class SharedPreferencesTofuPinStore(context: Context) : TofuPinStore {
    private val prefs = context.applicationContext
        .getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE)

    override fun getPin(hostPort: String): String? = prefs.getString(hostPort, null)

    override fun savePin(hostPort: String, sha256Fingerprint: String) {
        prefs.edit().putString(hostPort, sha256Fingerprint).apply()
    }

    override fun clearPin(hostPort: String) {
        prefs.edit().remove(hostPort).apply()
    }

    companion object {
        private const val PREFS_NAME = "surfskin_printing_tofu_pins"
    }
}

sealed class PinChallenge {
    abstract val hostPort: String
    abstract val actualFingerprint: String
    abstract val subject: String

    data class ConfirmationRequired(
        override val hostPort: String,
        override val actualFingerprint: String,
        override val subject: String
    ) : PinChallenge()

    data class Mismatch(
        override val hostPort: String,
        val expectedFingerprint: String,
        override val actualFingerprint: String,
        override val subject: String
    ) : PinChallenge()
}

class TofuCertificateException(
    val challenge: PinChallenge
) : CertificateException(
    when (challenge) {
        is PinChallenge.ConfirmationRequired ->
            "Zertifikat für ${challenge.hostPort} muss zuerst bestätigt werden."
        is PinChallenge.Mismatch ->
            "WARNUNG: Zertifikats-Fingerabdruck für ${challenge.hostPort} hat sich geändert!"
    }
)

/**
 * Connection-scoped [X509TrustManager] implementing TOFU (Trust On First Use) SHA-256 pinning.
 * Never installed globally; only used on a single [SSLContext] per connection.
 */
class TofuPinningTrustManager(
    private val hostPort: String,
    private val pinStore: TofuPinStore,
    private val userConfirmedFingerprint: String? = null,
    private val systemTrustManager: X509TrustManager? = defaultSystemTrustManager()
) : X509TrustManager {

    override fun checkClientTrusted(chain: Array<out X509Certificate>?, authType: String?) {
        throw CertificateException("Client-Zertifikate werden nicht unterstützt.")
    }

    override fun checkServerTrusted(chain: Array<out X509Certificate>?, authType: String?) {
        if (chain.isNullOrEmpty()) {
            throw CertificateException("Leere Zertifikatskette.")
        }
        val leaf = chain[0]
        val actualFingerprint = computeSha256Fingerprint(leaf)
        val subject = leaf.subjectX500Principal?.name.orEmpty().ifBlank { hostPort }

        // 1. Always run standard system CA verification first.
        //    TOFU never weakens standard CA verification.
        val systemFailure: CertificateException? = try {
            val tm = systemTrustManager
                ?: throw CertificateException("Kein System-TrustManager verfügbar.")
            tm.checkServerTrusted(chain, authType)
            null
        } catch (e: CertificateException) {
            e
        }
        if (systemFailure == null) {
            return
        }

        // 2. TOFU applies ONLY when system verification fails AND the leaf certificate is self-signed.
        if (!isSelfSigned(chain)) {
            throw systemFailure
        }

        val storedPin = pinStore.getPin(hostPort)
        if (storedPin != null) {
            if (storedPin.equals(actualFingerprint, ignoreCase = true)) {
                return
            }
            throw TofuCertificateException(
                PinChallenge.Mismatch(
                    hostPort = hostPort,
                    expectedFingerprint = storedPin,
                    actualFingerprint = actualFingerprint,
                    subject = subject
                )
            )
        }

        if (userConfirmedFingerprint != null &&
            userConfirmedFingerprint.equals(actualFingerprint, ignoreCase = true)
        ) {
            pinStore.savePin(hostPort, actualFingerprint)
            return
        }

        throw TofuCertificateException(
            PinChallenge.ConfirmationRequired(
                hostPort = hostPort,
                actualFingerprint = actualFingerprint,
                subject = subject
            )
        )
    }

    private fun isSelfSigned(chain: Array<out X509Certificate>): Boolean {
        if (chain.size != 1) return false
        val leaf = chain[0]
        return leaf.issuerX500Principal == leaf.subjectX500Principal
    }

    override fun getAcceptedIssuers(): Array<X509Certificate> =
        systemTrustManager?.acceptedIssuers ?: emptyArray()

    companion object {
        fun createScopedSslSocketFactory(
            hostPort: String,
            pinStore: TofuPinStore,
            userConfirmedFingerprint: String? = null,
            systemTrustManager: X509TrustManager? = defaultSystemTrustManager()
        ): SSLSocketFactory {
            val tm = TofuPinningTrustManager(
                hostPort = hostPort,
                pinStore = pinStore,
                userConfirmedFingerprint = userConfirmedFingerprint,
                systemTrustManager = systemTrustManager
            )
            val sslContext = SSLContext.getInstance("TLS")
            sslContext.init(null, arrayOf(tm), null)
            return sslContext.socketFactory
        }

        fun computeSha256Fingerprint(cert: X509Certificate): String {
            val digest = MessageDigest.getInstance("SHA-256").digest(cert.encoded)
            return digest.joinToString(":") { "%02X".format(it) }
        }

        fun defaultSystemTrustManager(): X509TrustManager? {
            return try {
                val factory = TrustManagerFactory.getInstance(TrustManagerFactory.getDefaultAlgorithm())
                factory.init(null as KeyStore?)
                factory.trustManagers.filterIsInstance<X509TrustManager>().firstOrNull()
            } catch (_: Exception) {
                null
            }
        }
    }
}
