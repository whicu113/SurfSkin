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
    val openingHistory: List<OpeningRecord> = emptyList()
) {
    companion object {
        const val CURRENT_SCHEMA_VERSION = 1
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
            instances.add(
                ItemInstance(
                    instanceId = instanceId,
                    itemId = itemId,
                    acquiredAtEpochMs = acquiredAt,
                    source = source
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

        return LockerParseResult.Success(
            PlayerData(
                schemaVersion = PlayerData.CURRENT_SCHEMA_VERSION,
                playerId = playerId,
                instances = instances,
                lastDailyClaimEpochMs = lastClaim,
                pendingReveal = pendingReveal,
                openingHistory = history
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
}
