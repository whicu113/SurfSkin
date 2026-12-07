package com.monkee.iservplan.cases

import org.json.JSONArray
import org.json.JSONObject
import java.io.ByteArrayOutputStream
import java.security.MessageDigest
import java.util.Base64
import java.util.zip.DataFormatException
import java.util.zip.Deflater
import java.util.zip.Inflater

enum class TradeDecodeError {
    TOO_LARGE,
    UNSUPPORTED_VERSION,
    CHECKSUM_MISMATCH,
    EXPIRED,
    UNKNOWN_TYPE,
    UNKNOWN_ITEM,
    DUPLICATE_INSTANCE_ID,
    INVALID_FIELDS
}

sealed class TradeDecodeResult {
    data class Success(
        val message: TradeMessage,
        val messageHash: String
    ) : TradeDecodeResult()

    data class Error(
        val error: TradeDecodeError,
        val message: String
    ) : TradeDecodeResult()
}

/**
 * Pure-Kotlin compact QR trade protocol (`v = 1`).
 *
 * Wire format: `Base64UrlNoPadding( Deflate(compactJsonUtf8) || SHA256(deflated)[0..7] )`.
 *
 * Honest security note:
 * The appended 8-byte SHA-256 checksum detects transmission corruption and naive payload
 * tampering, but it does NOT prove that offered items actually exist on the sender's device
 * or that the sender is honest, because there is no central server or asymmetric trust anchor.
 */
object TradeProtocol {

    const val PROTOCOL_VERSION = 1
    const val MAX_ITEMS_PER_SIDE = 5
    const val DEFAULT_EXPIRY_MS = 15L * 60L * 1000L
    const val MAX_ENCODED_BYTES = 4096
    const val MAX_DECOMPRESSED_BYTES = 16_384
    const val CHECKSUM_BYTES = 8

    fun messageHash(message: TradeMessage): String {
        val jsonBytes = toCompactJson(message).toByteArray(Charsets.UTF_8)
        val digest = sha256(jsonBytes)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(digest)
    }

    fun encode(message: TradeMessage): String {
        require(message.version == PROTOCOL_VERSION) { "Unsupported protocol version: ${message.version}" }
        require(message.tradeId.isNotBlank()) { "tradeId must not be blank" }
        require(message.senderId.isNotBlank()) { "senderId must not be blank" }
        require(message.initiatorItems.size in 1..MAX_ITEMS_PER_SIDE) {
            "initiatorItems count must be 1..$MAX_ITEMS_PER_SIDE"
        }
        if (message.type == TradeMessageType.OFFER) {
            require(message.responderItems.isEmpty()) { "OFFER must not contain responderItems" }
            require(message.prevHash.isNullOrBlank()) { "OFFER must not contain prevHash" }
        } else {
            require(message.responderItems.size in 1..MAX_ITEMS_PER_SIDE) {
                "${message.type} responderItems count must be 1..$MAX_ITEMS_PER_SIDE"
            }
            require(!message.prevHash.isNullOrBlank()) { "${message.type} requires prevHash" }
        }
        require(message.createdAtEpochMs > 0L) { "createdAtEpochMs must be > 0" }
        require(message.expiresAtEpochMs > message.createdAtEpochMs) {
            "expiresAtEpochMs must be > createdAtEpochMs"
        }
        return encodeJsonString(toCompactJson(message))
    }

    fun decode(
        encoded: String,
        nowEpochMs: Long,
        catalog: List<ItemDef> = ItemCatalog.ITEMS,
        maxEncodedBytes: Int = MAX_ENCODED_BYTES
    ): TradeDecodeResult {
        if (encoded.isBlank()) {
            return TradeDecodeResult.Error(TradeDecodeError.INVALID_FIELDS, "Leeres Trade-Paket.")
        }
        val inputBytes = encoded.toByteArray(Charsets.UTF_8)
        if (inputBytes.size > maxEncodedBytes) {
            return TradeDecodeResult.Error(
                TradeDecodeError.TOO_LARGE,
                "Trade-Paket überschreitet das Größenlimit ($maxEncodedBytes Bytes)."
            )
        }

        val wireBytes = try {
            Base64.getUrlDecoder().decode(encoded)
        } catch (_: IllegalArgumentException) {
            return TradeDecodeResult.Error(TradeDecodeError.INVALID_FIELDS, "Ungültige Base64url-Kodierung.")
        }

        if (wireBytes.size <= CHECKSUM_BYTES) {
            return TradeDecodeResult.Error(TradeDecodeError.INVALID_FIELDS, "Trade-Paket ist unvollständig.")
        }

        val splitIndex = wireBytes.size - CHECKSUM_BYTES
        val compressed = wireBytes.copyOfRange(0, splitIndex)
        val receivedChecksum = wireBytes.copyOfRange(splitIndex, wireBytes.size)
        val expectedChecksum = sha256(compressed).copyOfRange(0, CHECKSUM_BYTES)
        if (!MessageDigest.isEqual(expectedChecksum, receivedChecksum)) {
            return TradeDecodeResult.Error(
                TradeDecodeError.CHECKSUM_MISMATCH,
                "Prüfsumme des Trade-Pakets stimmt nicht."
            )
        }

        val jsonBytes = when (val inflated = inflateBounded(compressed, MAX_DECOMPRESSED_BYTES)) {
            is InflateOutcome.Success -> inflated.bytes
            is InflateOutcome.TooLarge -> return TradeDecodeResult.Error(
                TradeDecodeError.TOO_LARGE,
                "Entpacktes Trade-Paket überschreitet das Größenlimit."
            )
            is InflateOutcome.Corrupt -> return TradeDecodeResult.Error(
                TradeDecodeError.INVALID_FIELDS,
                "Komprimierte Trade-Daten sind beschädigt."
            )
        }

        val root = try {
            JSONObject(jsonBytes.toString(Charsets.UTF_8))
        } catch (_: Exception) {
            return TradeDecodeResult.Error(TradeDecodeError.INVALID_FIELDS, "Ungültiges JSON im Trade-Paket.")
        }

        val rawVersion = root.opt("v")
        if (rawVersion !is Number || rawVersion.toDouble() != rawVersion.toInt().toDouble()) {
            return TradeDecodeResult.Error(TradeDecodeError.UNSUPPORTED_VERSION, "Fehlende oder ungültige Protokollversion.")
        }
        val version = rawVersion.toInt()
        if (version != PROTOCOL_VERSION) {
            return TradeDecodeResult.Error(
                TradeDecodeError.UNSUPPORTED_VERSION,
                "Nicht unterstützte Protokollversion: $version."
            )
        }

        val typeName = (root.opt("t") as? String)?.trim().orEmpty()
        val type = TradeMessageType.entries.firstOrNull { it.name == typeName }
            ?: return TradeDecodeResult.Error(
                TradeDecodeError.UNKNOWN_TYPE,
                "Unbekannter Nachrichtentyp: ${typeName.ifEmpty { "<leer>" }}."
            )

        val tradeId = (root.opt("tid") as? String)?.trim().orEmpty()
        val senderId = (root.opt("sid") as? String)?.trim().orEmpty()
        if (tradeId.isEmpty() || senderId.isEmpty()) {
            return TradeDecodeResult.Error(TradeDecodeError.INVALID_FIELDS, "Fehlende tradeId oder senderId.")
        }

        val createdAt = (root.opt("ca") as? Number)?.toLong() ?: -1L
        val expiresAt = (root.opt("ea") as? Number)?.toLong() ?: -1L
        if (createdAt <= 0L || expiresAt <= createdAt) {
            return TradeDecodeResult.Error(TradeDecodeError.INVALID_FIELDS, "Ungültige Zeitstempel (ca/ea).")
        }

        val prevHash = if (!root.has("ph") || root.isNull("ph")) {
            null
        } else {
            (root.opt("ph") as? String)?.trim()
                ?: return TradeDecodeResult.Error(TradeDecodeError.INVALID_FIELDS, "Ungültiger prevHash.")
        }

        if (type == TradeMessageType.OFFER) {
            if (!prevHash.isNullOrEmpty()) {
                return TradeDecodeResult.Error(TradeDecodeError.INVALID_FIELDS, "OFFER darf keinen prevHash enthalten.")
            }
        } else {
            if (prevHash.isNullOrEmpty()) {
                return TradeDecodeResult.Error(TradeDecodeError.INVALID_FIELDS, "$type benötigt einen prevHash.")
            }
        }

        val initiatorItems = parseItemsArray(root.optJSONArray("it"))
            ?: return TradeDecodeResult.Error(TradeDecodeError.INVALID_FIELDS, "Ungültige Angebots-Items (it).")
        if (initiatorItems.isEmpty() || initiatorItems.size > MAX_ITEMS_PER_SIDE) {
            return TradeDecodeResult.Error(
                TradeDecodeError.INVALID_FIELDS,
                "Angebotsseite muss 1 bis $MAX_ITEMS_PER_SIDE Items enthalten."
            )
        }

        val responderItems = if (!root.has("cit") || root.isNull("cit")) {
            emptyList()
        } else {
            parseItemsArray(root.optJSONArray("cit"))
                ?: return TradeDecodeResult.Error(TradeDecodeError.INVALID_FIELDS, "Ungültige Gegenangebots-Items (cit).")
        }

        if (type == TradeMessageType.OFFER) {
            if (responderItems.isNotEmpty()) {
                return TradeDecodeResult.Error(TradeDecodeError.INVALID_FIELDS, "OFFER darf keine Gegen-Items enthalten.")
            }
        } else {
            if (responderItems.isEmpty() || responderItems.size > MAX_ITEMS_PER_SIDE) {
                return TradeDecodeResult.Error(
                    TradeDecodeError.INVALID_FIELDS,
                    "Gegenangebot muss 1 bis $MAX_ITEMS_PER_SIDE Items enthalten."
                )
            }
        }

        val seenInstanceIds = HashSet<String>(initiatorItems.size + responderItems.size)
        for (ref in initiatorItems + responderItems) {
            if (!seenInstanceIds.add(ref.instanceId)) {
                return TradeDecodeResult.Error(
                    TradeDecodeError.DUPLICATE_INSTANCE_ID,
                    "Doppelte instanceId im Trade-Paket: ${ref.instanceId}."
                )
            }
        }

        val validItemIds = catalog.asSequence().map { it.id }.toHashSet()
        for (ref in initiatorItems + responderItems) {
            if (ref.itemId !in validItemIds) {
                return TradeDecodeResult.Error(
                    TradeDecodeError.UNKNOWN_ITEM,
                    "Unbekannte itemId im Trade-Paket: ${ref.itemId}."
                )
            }
        }

        if (nowEpochMs >= expiresAt) {
            return TradeDecodeResult.Error(
                TradeDecodeError.EXPIRED,
                "Das Trade-Angebot ist abgelaufen."
            )
        }

        val message = TradeMessage(
            version = version,
            type = type,
            tradeId = tradeId,
            senderId = senderId,
            initiatorItems = initiatorItems,
            responderItems = responderItems,
            createdAtEpochMs = createdAt,
            expiresAtEpochMs = expiresAt,
            prevHash = prevHash
        )
        return TradeDecodeResult.Success(
            message = message,
            messageHash = messageHash(message)
        )
    }

    internal fun encodeJsonString(json: String): String {
        val compressed = deflate(json.toByteArray(Charsets.UTF_8))
        val checksum = sha256(compressed).copyOfRange(0, CHECKSUM_BYTES)
        val combined = ByteArray(compressed.size + CHECKSUM_BYTES)
        System.arraycopy(compressed, 0, combined, 0, compressed.size)
        System.arraycopy(checksum, 0, combined, compressed.size, CHECKSUM_BYTES)
        return Base64.getUrlEncoder().withoutPadding().encodeToString(combined)
    }

    private fun toCompactJson(message: TradeMessage): String {
        val root = JSONObject().apply {
            put("v", message.version)
            put("t", message.type.name)
            put("tid", message.tradeId)
            put("sid", message.senderId)
            put("it", encodeItemsArray(message.initiatorItems))
            if (message.responderItems.isNotEmpty()) {
                put("cit", encodeItemsArray(message.responderItems))
            }
            put("ca", message.createdAtEpochMs)
            put("ea", message.expiresAtEpochMs)
            if (!message.prevHash.isNullOrBlank()) {
                put("ph", message.prevHash)
            }
        }
        return root.toString()
    }

    private fun encodeItemsArray(items: List<TradeItemRef>): JSONArray {
        return JSONArray().apply {
            items.forEach { ref ->
                put(JSONObject().apply {
                    put("i", ref.instanceId)
                    put("d", ref.itemId)
                })
            }
        }
    }

    private fun parseItemsArray(arr: JSONArray?): List<TradeItemRef>? {
        if (arr == null) return null
        val list = ArrayList<TradeItemRef>(arr.length())
        for (idx in 0 until arr.length()) {
            val obj = arr.optJSONObject(idx) ?: return null
            val instanceId = (obj.opt("i") as? String)?.trim().orEmpty()
            val itemId = (obj.opt("d") as? String)?.trim().orEmpty()
            if (instanceId.isEmpty() || itemId.isEmpty()) return null
            list.add(TradeItemRef(instanceId = instanceId, itemId = itemId))
        }
        return list
    }

    private fun sha256(bytes: ByteArray): ByteArray {
        return MessageDigest.getInstance("SHA-256").digest(bytes)
    }

    private fun deflate(input: ByteArray): ByteArray {
        val deflater = Deflater(Deflater.BEST_COMPRESSION)
        try {
            deflater.setInput(input)
            deflater.finish()
            val out = ByteArrayOutputStream(input.size)
            val buf = ByteArray(1024)
            while (!deflater.finished()) {
                val count = deflater.deflate(buf)
                if (count <= 0) break
                out.write(buf, 0, count)
            }
            return out.toByteArray()
        } finally {
            deflater.end()
        }
    }

    private sealed class InflateOutcome {
        data class Success(val bytes: ByteArray) : InflateOutcome()
        object TooLarge : InflateOutcome()
        object Corrupt : InflateOutcome()
    }

    private fun inflateBounded(compressed: ByteArray, maxBytes: Int): InflateOutcome {
        val inflater = Inflater()
        try {
            inflater.setInput(compressed)
            val out = ByteArrayOutputStream()
            val buf = ByteArray(1024)
            var total = 0
            while (!inflater.finished()) {
                val count = try {
                    inflater.inflate(buf)
                } catch (_: DataFormatException) {
                    return InflateOutcome.Corrupt
                }
                if (count == 0) {
                    if (inflater.needsInput() || inflater.needsDictionary()) {
                        return InflateOutcome.Corrupt
                    }
                    break
                }
                total += count
                if (total > maxBytes) {
                    return InflateOutcome.TooLarge
                }
                out.write(buf, 0, count)
            }
            return InflateOutcome.Success(out.toByteArray())
        } finally {
            inflater.end()
        }
    }
}
