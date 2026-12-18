package com.monkee.iservplan.printing.ipp

import com.monkee.iservplan.printing.core.CapabilitiesEngine
import com.monkee.iservplan.printing.core.PrinterCapabilities
import com.monkee.iservplan.printing.core.PrinterInfo
import com.monkee.iservplan.printing.security.PinChallenge
import com.monkee.iservplan.printing.security.TofuPinStore

data class IppQueryOutcome(
    val printerInfo: PrinterInfo,
    val capabilities: PrinterCapabilities,
    val decodeResult: IppDecodeResult?,
    val encrypted: Boolean,
    val warnings: List<String>,
    val pinChallenge: PinChallenge? = null,
    val errorMessage: String? = null,
    val resolvedHostPort: String? = null
) {
    val isSuccess: Boolean
        get() = decodeResult is IppDecodeResult.Success && errorMessage == null && pinChallenge == null
}

/**
 * Read-only IPP client for querying printer capabilities (`Get-Printer-Attributes`).
 * Never crashes on network/TLS/decode errors; maps failures to clear error states and UNKNOWN capabilities.
 */
class IppClient(
    private val addressPolicy: IppAddressPolicy = IppAddressPolicy(),
    private val pinStore: TofuPinStore,
    private val limits: IppDecodeLimits = IppDecodeLimits(),
    private val transport: IppTransport = IppTransport(maxMessageBytes = limits.maxMessageBytes),
    private val decoder: IppDecoder = IppDecoder(limits = limits)
) {
    fun getPrinterAttributes(
        rawAddress: String,
        confirmedFingerprint: String? = null
    ): IppQueryOutcome {
        val resolution = addressPolicy.parseAndResolve(rawAddress)
        if (resolution is AddressResolutionResult.Rejected) {
            return errorOutcome(
                uri = rawAddress.trim(),
                encrypted = false,
                warnings = emptyList(),
                error = resolution.reason
            )
        }

        val target = (resolution as AddressResolutionResult.Allowed).target
        val warnings = mutableListOf<String>()
        if (!target.encrypted) {
            warnings.add(UNENCRYPTED_IPP_WARNING)
        }

        val requestBytes = IppEncoder.encodeGetPrinterAttributes(
            printerUri = target.printerUri,
            requestId = 1
        )

        return when (val transportResult = transport.postIpp(
            target = target,
            requestBytes = requestBytes,
            pinStore = pinStore,
            confirmedFingerprint = confirmedFingerprint
        )) {
            is IppTransportResult.PinChallengeResult -> {
                val challenge = transportResult.challenge
                val msg = when (challenge) {
                    is PinChallenge.ConfirmationRequired ->
                        "Selbstsigniertes oder unbekanntes Zertifikat. Fingerabdruck prüfen und bestätigen."
                    is PinChallenge.Mismatch ->
                        "WARNUNG: Zertifikats-Fingerabdruck für ${challenge.hostPort} weicht vom gespeicherten Pin ab! Verbindung abgebrochen."
                }
                IppQueryOutcome(
                    printerInfo = PrinterInfo(uri = target.printerUri, name = target.host),
                    capabilities = CapabilitiesEngine.unknownCapabilities(),
                    decodeResult = null,
                    encrypted = target.encrypted,
                    warnings = warnings,
                    pinChallenge = challenge,
                    errorMessage = msg,
                    resolvedHostPort = target.hostPort
                )
            }

            is IppTransportResult.Error -> {
                errorOutcome(
                    uri = target.printerUri,
                    fallbackName = target.host,
                    encrypted = target.encrypted,
                    warnings = warnings,
                    error = transportResult.message,
                    resolvedHostPort = target.hostPort
                )
            }

            is IppTransportResult.Success -> {
                val decoded = decoder.decodeResponse(transportResult.body)
                when (decoded) {
                    is IppDecodeResult.Error -> {
                        IppQueryOutcome(
                            printerInfo = PrinterInfo(uri = target.printerUri, name = target.host),
                            capabilities = CapabilitiesEngine.unknownCapabilities(),
                            decodeResult = decoded,
                            encrypted = target.encrypted,
                            warnings = warnings,
                            errorMessage = decoded.reason,
                            resolvedHostPort = target.hostPort
                        )
                    }
                    is IppDecodeResult.Success -> {
                        val info = CapabilitiesEngine.buildPrinterInfo(
                            uri = target.printerUri,
                            fallbackName = target.host,
                            response = decoded.response
                        )
                        val caps = CapabilitiesEngine.evaluateCapabilities(decoded.response)
                        IppQueryOutcome(
                            printerInfo = info,
                            capabilities = caps,
                            decodeResult = decoded,
                            encrypted = target.encrypted,
                            warnings = warnings,
                            errorMessage = null,
                            resolvedHostPort = target.hostPort
                        )
                    }
                }
            }
        }
    }

    private fun errorOutcome(
        uri: String,
        fallbackName: String = uri,
        encrypted: Boolean,
        warnings: List<String>,
        error: String,
        resolvedHostPort: String? = null
    ): IppQueryOutcome = IppQueryOutcome(
        printerInfo = PrinterInfo(uri = uri, name = fallbackName),
        capabilities = CapabilitiesEngine.unknownCapabilities(),
        decodeResult = null,
        encrypted = encrypted,
        warnings = warnings,
        errorMessage = error,
        resolvedHostPort = resolvedHostPort
    )

    companion object {
        const val UNENCRYPTED_IPP_WARNING =
            "Unverschlüsselte ipp://-Verbindung im lokalen Netzwerk: Daten werden im Klartext übertragen."
    }
}
