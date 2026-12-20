package com.monkee.iservplan.printing.ipp

import java.net.Inet4Address
import java.net.Inet6Address
import java.net.InetAddress
import java.net.URI

fun interface DnsResolver {
    fun resolveAll(host: String): List<InetAddress>
}

object SystemDnsResolver : DnsResolver {
    override fun resolveAll(host: String): List<InetAddress> =
        InetAddress.getAllByName(host).toList()
}

data class ResolvedIppTarget(
    val scheme: String,
    val host: String,
    val port: Int,
    val path: String,
    val resolvedAddress: InetAddress,
    val encrypted: Boolean
) {
    val hostPort: String = "$host:$port"
    val hostHeader: String = if (host.contains(":")) "[$host]:$port" else "$host:$port"
    val printerUri: String = "$scheme://$hostHeader$path"
}

sealed class AddressResolutionResult {
    data class Allowed(val target: ResolvedIppTarget) : AddressResolutionResult()
    data class Rejected(val reason: String) : AddressResolutionResult()
}

/**
 * Enforces private-network-only addressing for IPP/IPPS targets.
 * - Resolves hostnames once and checks ALL returned addresses.
 * - Connects strictly to the validated [InetAddress] (no second DNS lookup).
 * - Rejects public, multicast, unspecified (0.0.0.0 / ::), and loopback addresses
 *   (loopback is only permitted when [allowLoopbackForTesting] is true).
 */
class IppAddressPolicy(
    private val allowLoopbackForTesting: Boolean = false,
    private val dnsResolver: DnsResolver = SystemDnsResolver
) {
    fun parseAndResolve(rawInput: String): AddressResolutionResult {
        val trimmed = rawInput.trim()
        if (trimmed.isEmpty()) {
            return AddressResolutionResult.Rejected("Bitte eine Druckeradresse eingeben.")
        }

        val normalizedInput = if (trimmed.contains("://")) trimmed else "ipps://$trimmed"
        val uri = try {
            URI(normalizedInput)
        } catch (e: Exception) {
            return AddressResolutionResult.Rejected("Ungültige Drucker-URI.")
        }

        val scheme = uri.scheme?.lowercase() ?: return AddressResolutionResult.Rejected("Fehlendes URI-Schema.")
        if (scheme != "ipp" && scheme != "ipps") {
            return AddressResolutionResult.Rejected("Nur ipp:// und ipps:// werden unterstützt (nicht $scheme://).")
        }

        val host = uri.host?.trim()?.removePrefix("[")?.removeSuffix("]")
            ?.takeIf { it.isNotEmpty() }
            ?: return AddressResolutionResult.Rejected("Kein gültiger Hostname oder keine IP-Adresse gefunden.")

        val port = if (uri.port == -1) DEFAULT_IPP_PORT else uri.port
        if (port !in 1..65535) {
            return AddressResolutionResult.Rejected("Ungültiger Port: $port")
        }

        val path = uri.rawPath?.takeIf { it.isNotBlank() } ?: DEFAULT_IPP_PATH
        if (!path.startsWith("/")) {
            return AddressResolutionResult.Rejected("Pfad muss mit '/' beginnen.")
        }

        val addresses = try {
            dnsResolver.resolveAll(host)
        } catch (e: Exception) {
            return AddressResolutionResult.Rejected("Hostname '$host' konnte nicht aufgelöst werden.")
        }

        if (addresses.isEmpty()) {
            return AddressResolutionResult.Rejected("Keine IP-Adresse für '$host' gefunden.")
        }

        for (addr in addresses) {
            val rejection = validateAddress(addr, host)
            if (rejection != null) {
                return AddressResolutionResult.Rejected(rejection)
            }
        }

        val selected = addresses.first()
        return AddressResolutionResult.Allowed(
            ResolvedIppTarget(
                scheme = scheme,
                host = host,
                port = port,
                path = path,
                resolvedAddress = selected,
                encrypted = (scheme == "ipps")
            )
        )
    }

    private fun validateAddress(addr: InetAddress, host: String): String? {
        if (addr.isAnyLocalAddress) {
            return "Unspezifizierte Adresse (0.0.0.0 / ::) ist nicht erlaubt."
        }
        if (addr.isMulticastAddress) {
            return "Multicast-Adressen sind für IPP-Ziele nicht erlaubt."
        }
        if (addr.isLoopbackAddress) {
            return if (allowLoopbackForTesting) null
            else "Loopback-Adressen sind im Produktivbetrieb nicht erlaubt."
        }
        if (isPrivateOrLinkLocal(addr)) {
            return null
        }
        // Even if hostname ends with .local, all resolved IPs must still be private/link-local
        return "Öffentliche oder nicht-private IP-Adresse für '$host' abgelehnt (nur RFC 1918, Link-Local, fc00::/7 und fe80::/10 erlaubt)."
    }

    companion object {
        const val DEFAULT_IPP_PORT = 631
        const val DEFAULT_IPP_PATH = "/ipp/print"

        fun isPrivateOrLinkLocal(addr: InetAddress): Boolean {
            val bytes = addr.address
            return when (addr) {
                is Inet4Address -> {
                    val b0 = bytes[0].toInt() and 0xFF
                    val b1 = bytes[1].toInt() and 0xFF
                    when {
                        b0 == 10 -> true // 10.0.0.0/8 (RFC 1918)
                        b0 == 172 && b1 in 16..31 -> true // 172.16.0.0/12 (RFC 1918)
                        b0 == 192 && b1 == 168 -> true // 192.168.0.0/16 (RFC 1918)
                        b0 == 169 && b1 == 254 -> true // 169.254.0.0/16 (Link-Local)
                        else -> false
                    }
                }
                is Inet6Address -> {
                    val b0 = bytes[0].toInt() and 0xFF
                    val b1 = bytes[1].toInt() and 0xFF
                    val isLinkLocal = (b0 == 0xFE) && ((b1 and 0xC0) == 0x80) // fe80::/10
                    val isUniqueLocal = (b0 and 0xFE) == 0xFC // fc00::/7
                    isLinkLocal || isUniqueLocal
                }
                else -> false
            }
        }
    }
}
