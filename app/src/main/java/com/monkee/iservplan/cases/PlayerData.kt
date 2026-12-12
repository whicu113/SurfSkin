package com.monkee.iservplan.cases

import org.json.JSONArray
import org.json.JSONObject
import java.util.UUID

data class OpeningRecord(
    val instanceId: String,
    val itemId: String,
    val rarity: Rarity,
    val openedAtEpochMs: Long,
    val source: ItemSource = ItemSource.DAILY_CASE
)

/**
 * Pure-Kotlin locker state. Contains no settings (sound/motion flags live in PrefsManager).
 */
data class PlayerData(
    val schemaVersion: Int = CURRENT_SCHEMA_VERSION,
    val playerId: String = UUID.randomUUID().toString(),
    val instances: List<ItemInstance> = emptyList(),
    val lastDailyClaimEpochMs: Long? = null,
    val pendingReveal: String? = null,
    val openingHistory: List<OpeningRecord> = emptyList(),
    val openTrades: List<OpenTrade> = emptyList(),
    val processedTradeIds: Set<String> = emptySet(),
    val tradeHistory: List<TradeHistoryRecord> = emptyList()
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 4
        const val MAX_PROCESSED_TRADE_IDS = 500
    }
}

sealed class LockerParseResult {
    data class Success(val data: PlayerData) : LockerParseResult()
    data class Error(val message: String) : LockerParseResult()
}

/**
 * JSON serialization, schema migration chain (N -> N+1), and validation for [PlayerData].
 * Pure Kotlin (uses org.json only; no android.* imports).
 */
object PlayerDataSerializer {

    const val MAX_JSON_BYTES = 1_048_576 // 1 MiB safety cap

    fun toJson(data: PlayerData): String {
        val root = JSONObject().apply {
            put("schemaVersion", PlayerData.CURRENT_SCHEMA_VERSION)
            put("playerId", data.playerId)
            if (data.lastDailyClaimEpochMs != null) {
                put("lastDailyClaimEpochMs", data.lastDailyClaimEpochMs)
            } else {
                put("lastDailyClaimEpochMs", JSONObject.NULL)
            }
            if (data.pendingReveal != null) {
                put("pendingReveal", data.pendingReveal)
            } else {
                put("pendingReveal", JSONObject.NULL)
            }
            put("instances", JSONArray().apply {
                data.instances.forEach { inst ->
                    put(JSONObject().apply {
                        put("instanceId", inst.instanceId)
                        put("itemId", inst.itemId)
                        put("acquiredAtEpochMs", inst.acquiredAtEpochMs)
                        put("source", inst.source.name)
                        if (inst.reservedByTradeId != null) {
                            put("reservedByTradeId", inst.reservedByTradeId)
                        } else {
                            put("reservedByTradeId", JSONObject.NULL)
                        }
                    })
                }
            })
            put("openingHistory", JSONArray().apply {
                data.openingHistory.forEach { rec ->
                    put(JSONObject().apply {
                        put("instanceId", rec.instanceId)
                        put("itemId", rec.itemId)
                        put("rarity", rec.rarity.name)
                        put("openedAtEpochMs", rec.openedAtEpochMs)
                        put("source", rec.source.name)
                    })
                }
            })
            put("openTrades", JSONArray().apply {
                data.openTrades.forEach { trade ->
                    put(JSONObject().apply {
                        put("tradeId", trade.tradeId)
                        put("role", trade.role.name)
                        put("status", trade.status.name)
                        put("mode", trade.mode.name)
                        if (trade.partnerId != null) {
                            put("partnerId", trade.partnerId)
                        } else {
                            put("partnerId", JSONObject.NULL)
                        }
                        put("initiatorItems", encodeTradeItems(trade.initiatorItems))
                        put("responderItems", encodeTradeItems(trade.responderItems))
                        put("wants", encodeTradeWants(trade.wants))
                        put("createdAtEpochMs", trade.createdAtEpochMs)
                        put("expiresAtEpochMs", trade.expiresAtEpochMs)
                        put("lastMessageHash", trade.lastMessageHash)
                        if (trade.lastOutgoingPayload != null) {
                            put("lastOutgoingPayload", trade.lastOutgoingPayload)
                        } else {
                            put("lastOutgoingPayload", JSONObject.NULL)
                        }
                    })
                }
            })
            put("processedTradeIds", JSONArray().apply {
                val bounded = boundProcessedTradeIds(data.processedTradeIds)
                bounded.forEach { put(it) }
            })
            put("tradeHistory", JSONArray().apply {
                data.tradeHistory.forEach { rec ->
                    put(JSONObject().apply {
                        put("tradeId", rec.tradeId)
                        put("partnerId", rec.partnerId)
                        put("role", rec.role.name)
                        put("mode", rec.mode.name)
                        put("givenItems", encodeTradeItems(rec.givenItems))
                        put("receivedItems", encodeTradeItems(rec.receivedItems))
                        put("wants", encodeTradeWants(rec.wants))
                        put("completedAtEpochMs", rec.completedAtEpochMs)
                        if (rec.receiptPayload != null) {
                            put("receiptPayload", rec.receiptPayload)
                        } else {
                            put("receiptPayload", JSONObject.NULL)
                        }
                    })
                }
            })
        }
        return root.toString()
    }

    fun fromJson(raw: String, maxBytes: Int = MAX_JSON_BYTES): LockerParseResult {
        if (raw.isBlank()) return LockerParseResult.Error("Leere Locker-Daten.")
        if (raw.toByteArray(Charsets.UTF_8).size > maxBytes) {
            return LockerParseResult.Error("Locker-Daten überschreiten das Größenlimit ($maxBytes Bytes).")
        }

        val root = try {
            JSONObject(raw)
        } catch (_: Exception) {
            return LockerParseResult.Error("Ungültiges JSON-Format.")
        }

        if (!root.has("schemaVersion")) {
            return LockerParseResult.Error("Fehlende schemaVersion.")
        }
        val version = root.optInt("schemaVersion", -1)
        if (version < 0 || version > PlayerData.CURRENT_SCHEMA_VERSION) {
            return LockerParseResult.Error("Nicht unterstützte schemaVersion: $version.")
        }

        val migrated = try {
            migrateToCurrent(root, version)
        } catch (e: Exception) {
            return LockerParseResult.Error("Migration fehlgeschlagen: ${e.message ?: "unbekannt"}")
        }

        val playerId = migrated.optString("playerId", "").trim()
        if (playerId.isEmpty()) {
            return LockerParseResult.Error("Fehlende playerId.")
        }

        val lastClaim = if (migrated.isNull("lastDailyClaimEpochMs")) {
            null
        } else {
            val v = migrated.optLong("lastDailyClaimEpochMs", -1L)
            if (v < 0L) return LockerParseResult.Error("Ungültiger lastDailyClaimEpochMs-Wert.")
            v
        }

        val pendingReveal = if (migrated.isNull("pendingReveal")) {
            null
        } else {
            migrated.optString("pendingReveal", "").takeIf { it.isNotBlank() }
        }

        val instancesArr = migrated.optJSONArray("instances")
            ?: return LockerParseResult.Error("Fehlendes instances-Array.")
        val instances = ArrayList<ItemInstance>(instancesArr.length())
        val seenInstanceIds = HashSet<String>(instancesArr.length())

        for (i in 0 until instancesArr.length()) {
            val obj = instancesArr.optJSONObject(i)
                ?: return LockerParseResult.Error("Ungültiger Eintrag in instances[$i].")
            val instanceId = obj.optString("instanceId", "").trim()
            val itemId = obj.optString("itemId", "").trim()
            if (instanceId.isEmpty() || itemId.isEmpty()) {
                return LockerParseResult.Error("Leere instanceId oder itemId in instances[$i].")
            }
            if (!seenInstanceIds.add(instanceId)) {
                return LockerParseResult.Error("Doppelte instanceId gefunden: $instanceId")
            }
            val acquiredAt = obj.optLong("acquiredAtEpochMs", 0L)
            val sourceName = obj.optString("source", ItemSource.DAILY_CASE.name)
            val source = ItemSource.entries.firstOrNull { it.name == sourceName } ?: ItemSource.DAILY_CASE
            val reservedByTradeId = if (obj.isNull("reservedByTradeId")) {
                null
            } else {
                obj.optString("reservedByTradeId", "").trim().takeIf { it.isNotEmpty() }
            }
            instances.add(
                ItemInstance(
                    instanceId = instanceId,
                    itemId = itemId,
                    acquiredAtEpochMs = acquiredAt,
                    source = source,
                    reservedByTradeId = reservedByTradeId
                )
            )
        }

        val historyArr = migrated.optJSONArray("openingHistory") ?: JSONArray()
        val history = ArrayList<OpeningRecord>(historyArr.length())
        for (i in 0 until historyArr.length()) {
            val obj = historyArr.optJSONObject(i) ?: continue
            val instanceId = obj.optString("instanceId", "").trim()
            val itemId = obj.optString("itemId", "").trim()
            if (instanceId.isEmpty() || itemId.isEmpty()) continue
            val rarityName = obj.optString("rarity", Rarity.CONSUMER.name)
            val rarity = Rarity.entries.firstOrNull { it.name == rarityName } ?: Rarity.CONSUMER
            val openedAt = obj.optLong("openedAtEpochMs", 0L)
            val sourceName = obj.optString("source", ItemSource.DAILY_CASE.name)
            val source = ItemSource.entries.firstOrNull { it.name == sourceName } ?: ItemSource.DAILY_CASE
            history.add(OpeningRecord(instanceId, itemId, rarity, openedAt, source))
        }

        val openTradesArr = migrated.optJSONArray("openTrades") ?: JSONArray()
        val openTrades = ArrayList<OpenTrade>(openTradesArr.length())
        for (i in 0 until openTradesArr.length()) {
            val obj = openTradesArr.optJSONObject(i) ?: continue
            val tradeId = obj.optString("tradeId", "").trim()
            val role = TradeRole.entries.firstOrNull { it.name == obj.optString("role", "") }
            val status = OpenTradeStatus.entries.firstOrNull { it.name == obj.optString("status", "") }
            val mode = TradeMode.entries.firstOrNull { it.name == obj.optString("mode", TradeMode.SECURE.name) }
                ?: TradeMode.SECURE
            val lastMessageHash = obj.optString("lastMessageHash", "").trim()
            if (tradeId.isEmpty() || role == null || status == null || lastMessageHash.isEmpty()) continue
            val partnerId = if (obj.isNull("partnerId")) {
                null
            } else {
                obj.optString("partnerId", "").trim().takeIf { it.isNotEmpty() }
            }
            val initiatorItems = parseTradeItems(obj.optJSONArray("initiatorItems"))
            val responderItems = parseTradeItems(obj.optJSONArray("responderItems"))
            val wants = parseTradeWants(obj.optJSONArray("wants"))
            val createdAt = obj.optLong("createdAtEpochMs", 0L)
            val expiresAt = obj.optLong("expiresAtEpochMs", 0L)
            val lastOutgoingPayload = if (obj.isNull("lastOutgoingPayload")) {
                null
            } else {
                obj.optString("lastOutgoingPayload", "").trim().takeIf { it.isNotEmpty() }
            }
            openTrades.add(
                OpenTrade(
                    tradeId = tradeId,
                    role = role,
                    status = status,
                    mode = mode,
                    partnerId = partnerId,
                    initiatorItems = initiatorItems,
                    responderItems = responderItems,
                    wants = wants,
                    createdAtEpochMs = createdAt,
                    expiresAtEpochMs = expiresAt,
                    lastMessageHash = lastMessageHash,
                    lastOutgoingPayload = lastOutgoingPayload
                )
            )
        }

        val processedArr = migrated.optJSONArray("processedTradeIds") ?: JSONArray()
        val rawProcessed = LinkedHashSet<String>(processedArr.length())
        for (i in 0 until processedArr.length()) {
            val id = processedArr.optString(i, "").trim()
            if (id.isNotEmpty()) {
                rawProcessed.add(id)
            }
        }
        val processedTradeIds = boundProcessedTradeIds(rawProcessed)

        val tradeHistoryArr = migrated.optJSONArray("tradeHistory") ?: JSONArray()
        val tradeHistory = ArrayList<TradeHistoryRecord>(tradeHistoryArr.length())
        for (i in 0 until tradeHistoryArr.length()) {
            val obj = tradeHistoryArr.optJSONObject(i) ?: continue
            val tradeId = obj.optString("tradeId", "").trim()
            val partnerId = obj.optString("partnerId", "").trim()
            val role = TradeRole.entries.firstOrNull { it.name == obj.optString("role", "") }
            val mode = TradeMode.entries.firstOrNull { it.name == obj.optString("mode", TradeMode.SECURE.name) }
                ?: TradeMode.SECURE
            if (tradeId.isEmpty() || partnerId.isEmpty() || role == null) continue
            val receiptPayload = if (obj.isNull("receiptPayload")) {
                null
            } else {
                obj.optString("receiptPayload", "").trim().takeIf { it.isNotEmpty() }
            }
            tradeHistory.add(
                TradeHistoryRecord(
                    tradeId = tradeId,
                    partnerId = partnerId,
                    role = role,
                    mode = mode,
                    givenItems = parseTradeItems(obj.optJSONArray("givenItems")),
                    receivedItems = parseTradeItems(obj.optJSONArray("receivedItems")),
                    wants = parseTradeWants(obj.optJSONArray("wants")),
                    completedAtEpochMs = obj.optLong("completedAtEpochMs", 0L),
                    receiptPayload = receiptPayload
                )
            )
        }

        return LockerParseResult.Success(
            PlayerData(
                schemaVersion = PlayerData.CURRENT_SCHEMA_VERSION,
                playerId = playerId,
                instances = instances,
                lastDailyClaimEpochMs = lastClaim,
                pendingReveal = pendingReveal,
                openingHistory = history,
                openTrades = openTrades,
                processedTradeIds = processedTradeIds,
                tradeHistory = tradeHistory
            )
        )
    }

    /**
     * Sequential migration chain from schemaVersion N to N+1 up to [PlayerData.CURRENT_SCHEMA_VERSION].
     */
    fun migrateToCurrent(root: JSONObject, fromVersion: Int): JSONObject {
        var current = JSONObject(root.toString())
        var version = fromVersion
        while (version < PlayerData.CURRENT_SCHEMA_VERSION) {
            current = when (version) {
                0 -> migrateV0ToV1(current)
                1 -> migrateV1ToV2(current)
                2 -> migrateV2ToV3(current)
                3 -> migrateV3ToV4(current)
                else -> throw IllegalStateException("No migration path from v$version")
            }
            version++
        }
        return current
    }

    /**
     * Migrates a legacy v0 locker payload (`items` / `lastClaimMs`) to v1 (`instances` / `lastDailyClaimEpochMs`).
     */
    private fun migrateV0ToV1(v0: JSONObject): JSONObject {
        val out = JSONObject()
        out.put("schemaVersion", 1)
        out.put("playerId", v0.optString("playerId", "").ifBlank { UUID.randomUUID().toString() })

        val lastClaim = when {
            v0.has("lastDailyClaimEpochMs") && !v0.isNull("lastDailyClaimEpochMs") ->
                v0.optLong("lastDailyClaimEpochMs")
            v0.has("lastClaimMs") && !v0.isNull("lastClaimMs") ->
                v0.optLong("lastClaimMs")
            else -> null
        }
        out.put("lastDailyClaimEpochMs", lastClaim ?: JSONObject.NULL)
        out.put("pendingReveal", if (v0.isNull("pendingReveal")) JSONObject.NULL else v0.optString("pendingReveal", ""))

        val srcInstances = v0.optJSONArray("instances") ?: v0.optJSONArray("items") ?: JSONArray()
        val dstInstances = JSONArray()
        for (i in 0 until srcInstances.length()) {
            val item = srcInstances.optJSONObject(i) ?: continue
            dstInstances.put(JSONObject().apply {
                put("instanceId", item.optString("instanceId", "").ifBlank { UUID.randomUUID().toString() })
                put("itemId", item.optString("itemId", item.optString("id", "")))
                put("acquiredAtEpochMs", item.optLong("acquiredAtEpochMs", item.optLong("acquiredAt", 0L)))
                put("source", item.optString("source", ItemSource.DAILY_CASE.name))
            })
        }
        out.put("instances", dstInstances)
        out.put("openingHistory", v0.optJSONArray("openingHistory") ?: JSONArray())
        return out
    }

    /**
     * Migrates a v1 locker payload to v2 by adding trade fields and nullable [ItemInstance.reservedByTradeId]
     * while preserving all existing instances, timestamps, and opening history.
     */
    private fun migrateV1ToV2(v1: JSONObject): JSONObject {
        val out = JSONObject(v1.toString())
        out.put("schemaVersion", 2)
        val instances = out.optJSONArray("instances")
        if (instances != null) {
            for (i in 0 until instances.length()) {
                val obj = instances.optJSONObject(i) ?: continue
                if (!obj.has("reservedByTradeId")) {
                    obj.put("reservedByTradeId", JSONObject.NULL)
                }
            }
        }
        if (!out.has("openTrades")) out.put("openTrades", JSONArray())
        if (!out.has("processedTradeIds")) out.put("processedTradeIds", JSONArray())
        if (!out.has("tradeHistory")) out.put("tradeHistory", JSONArray())
        return out
    }

    /**
     * Migrates a v2 locker payload to v3 by adding nullable `lastOutgoingPayload` on openTrades
     * and `receiptPayload` on tradeHistory so outgoing QR payloads can be re-displayed after restart.
     */
    private fun migrateV2ToV3(v2: JSONObject): JSONObject {
        val out = JSONObject(v2.toString())
        out.put("schemaVersion", 3)
        val openTrades = out.optJSONArray("openTrades")
        if (openTrades != null) {
            for (i in 0 until openTrades.length()) {
                val obj = openTrades.optJSONObject(i) ?: continue
                if (!obj.has("lastOutgoingPayload")) {
                    obj.put("lastOutgoingPayload", JSONObject.NULL)
                }
            }
        }
        val tradeHistory = out.optJSONArray("tradeHistory")
        if (tradeHistory != null) {
            for (i in 0 until tradeHistory.length()) {
                val obj = tradeHistory.optJSONObject(i) ?: continue
                if (!obj.has("receiptPayload")) {
                    obj.put("receiptPayload", JSONObject.NULL)
                }
            }
        }
        return out
    }

    /**
     * Migrates a v3 locker payload to v4 by adding `mode` (`SECURE`) and `wants` (`[]`)
     * to openTrades and tradeHistory without losing any existing data.
     */
    private fun migrateV3ToV4(v3: JSONObject): JSONObject {
        val out = JSONObject(v3.toString())
        out.put("schemaVersion", 4)
        val openTrades = out.optJSONArray("openTrades")
        if (openTrades != null) {
            for (i in 0 until openTrades.length()) {
                val obj = openTrades.optJSONObject(i) ?: continue
                if (!obj.has("mode")) obj.put("mode", TradeMode.SECURE.name)
                if (!obj.has("wants")) obj.put("wants", JSONArray())
            }
        }
        val tradeHistory = out.optJSONArray("tradeHistory")
        if (tradeHistory != null) {
            for (i in 0 until tradeHistory.length()) {
                val obj = tradeHistory.optJSONObject(i) ?: continue
                if (!obj.has("mode")) obj.put("mode", TradeMode.SECURE.name)
                if (!obj.has("wants")) obj.put("wants", JSONArray())
            }
        }
        return out
    }

    private fun encodeTradeWants(wants: List<TradeWant>): JSONArray {
        return JSONArray().apply {
            wants.forEach { w ->
                put(JSONObject().apply {
                    put("itemId", w.itemId)
                    put("quantity", w.quantity)
                })
            }
        }
    }

    private fun parseTradeWants(arr: JSONArray?): List<TradeWant> {
        if (arr == null) return emptyList()
        val result = ArrayList<TradeWant>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val itemId = obj.optString("itemId", "").trim()
            val qty = obj.optInt("quantity", 1)
            if (itemId.isNotEmpty() && qty >= 1) {
                result.add(TradeWant(itemId = itemId, quantity = qty))
            }
        }
        return result
    }

    private fun encodeTradeItems(items: List<TradeItemRef>): JSONArray {
        return JSONArray().apply {
            items.forEach { ref ->
                put(JSONObject().apply {
                    put("instanceId", ref.instanceId)
                    put("itemId", ref.itemId)
                })
            }
        }
    }

    private fun parseTradeItems(arr: JSONArray?): List<TradeItemRef> {
        if (arr == null) return emptyList()
        val result = ArrayList<TradeItemRef>(arr.length())
        for (i in 0 until arr.length()) {
            val obj = arr.optJSONObject(i) ?: continue
            val instanceId = obj.optString("instanceId", "").trim()
            val itemId = obj.optString("itemId", "").trim()
            if (instanceId.isNotEmpty() && itemId.isNotEmpty()) {
                result.add(TradeItemRef(instanceId = instanceId, itemId = itemId))
            }
        }
        return result
    }

    internal fun boundProcessedTradeIds(
        ids: Set<String>,
        maxSize: Int = PlayerData.MAX_PROCESSED_TRADE_IDS
    ): Set<String> {
        if (maxSize <= 0) return emptySet()
        val result = LinkedHashSet<String>()
        val list = ids.toList()
        val start = (list.size - maxSize).coerceAtLeast(0)
        for (i in start until list.size) {
            result.add(list[i])
        }
        return result
    }
}
