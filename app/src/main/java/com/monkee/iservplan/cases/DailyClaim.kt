package com.monkee.iservplan.cases

import java.time.Instant
import java.time.ZoneId
import java.time.ZoneOffset
import java.util.Random
import org.json.JSONObject

enum class ClaimLockReason {
    COOLDOWN,
    CLOCK_ROLLBACK
}

sealed class DailyClaimResult {
    data class Success(
        val updatedData: PlayerData,
        val awardedItem: ItemDef,
        val awardedInstance: ItemInstance
    ) : DailyClaimResult()

    data class Locked(
        val lockedUntilEpochMs: Long,
        val remainingMs: Long,
        val reason: ClaimLockReason
    ) : DailyClaimResult()
}

/**
 * Pure-Kotlin 24-hour Daily Case claim transaction.
 * Injects [nowEpochMs] and [random] for deterministic testing (no System.currentTimeMillis calls).
 */
object DailyClaim {

    const val COOLDOWN_MS: Long = 24L * 60L * 60L * 1000L

    fun remainingCooldownMs(nowEpochMs: Long, data: PlayerData): Long {
        val last = data.lastDailyClaimEpochMs ?: return 0L
        if (nowEpochMs < last) {
            return (last - nowEpochMs) + COOLDOWN_MS
        }
        val elapsed = nowEpochMs - last
        return (COOLDOWN_MS - elapsed).coerceAtLeast(0L)
    }

    /**
     * Attempts to claim a Daily Case at [nowEpochMs].
     * Returns [DailyClaimResult.Success] with reward, timestamp, and pendingReveal updated in ONE
     * [PlayerData] snapshot so the caller can persist atomically before animating.
     */
    fun claim(
        nowEpochMs: Long,
        data: PlayerData,
        random: Random,
        dropTable: DropTable = DropTable(),
        catalog: List<ItemDef> = ItemCatalog.ITEMS,
        ignoreCooldown: Boolean = false,
        forcedRarity: Rarity? = null
    ): DailyClaimResult {
        val last = data.lastDailyClaimEpochMs
        if (!ignoreCooldown && last != null) {
            if (nowEpochMs < last) {
                val lockedUntil = last + COOLDOWN_MS
                return DailyClaimResult.Locked(
                    lockedUntilEpochMs = lockedUntil,
                    remainingMs = lockedUntil - nowEpochMs,
                    reason = ClaimLockReason.CLOCK_ROLLBACK
                )
            }
            val elapsed = nowEpochMs - last
            if (elapsed < COOLDOWN_MS) {
                val lockedUntil = last + COOLDOWN_MS
                return DailyClaimResult.Locked(
                    lockedUntilEpochMs = lockedUntil,
                    remainingMs = COOLDOWN_MS - elapsed,
                    reason = ClaimLockReason.COOLDOWN
                )
            }
        }

        val itemSource = if (ignoreCooldown) ItemSource.DEBUG else ItemSource.DAILY_CASE
        val effectiveForcedRarity = if (ignoreCooldown) forcedRarity else null
        val awardedItem = if (effectiveForcedRarity != null) {
            val pool = catalog.filter { it.rarity == effectiveForcedRarity }.ifEmpty { catalog }
            pool[random.nextInt(pool.size)]
        } else {
            dropTable.pickItem(random, catalog)
        }
        val instance = ItemInstance.create(
            itemId = awardedItem.id,
            acquiredAtEpochMs = nowEpochMs,
            source = itemSource
        )
        val record = OpeningRecord(
            instanceId = instance.instanceId,
            itemId = awardedItem.id,
            rarity = awardedItem.rarity,
            openedAtEpochMs = nowEpochMs,
            source = itemSource
        )

        val updated = data.copy(
            instances = data.instances + instance,
            lastDailyClaimEpochMs = if (ignoreCooldown) data.lastDailyClaimEpochMs else nowEpochMs,
            pendingReveal = instance.instanceId,
            openingHistory = data.openingHistory + record
        )
        return DailyClaimResult.Success(
            updatedData = updated,
            awardedItem = awardedItem,
            awardedInstance = instance
        )
    }

    fun clearPendingReveal(data: PlayerData): PlayerData {
        return if (data.pendingReveal == null) data else data.copy(pendingReveal = null)
    }

    fun resetDailyTimer(data: PlayerData): PlayerData {
        return data.copy(lastDailyClaimEpochMs = 0L)
    }

    fun deleteDebugItems(data: PlayerData): PlayerData {
        val keptInstances = data.instances.filter { it.source != ItemSource.DEBUG }
        val keptIds = keptInstances.map { it.instanceId }.toSet()
        val keptHistory = data.openingHistory.filter { it.source != ItemSource.DEBUG }
        val nextPending = data.pendingReveal?.takeIf { it in keptIds }
        return data.copy(
            instances = keptInstances,
            openingHistory = keptHistory,
            pendingReveal = nextPending
        )
    }
}

data class BackupPreview(
    val sourceSchemaVersion: Int,
    val totalInstances: Int,
    val uniqueItemCount: Int,
    val ownedCatalogCount: Int,
    val totalCatalogCount: Int,
    val lastDailyClaimEpochMs: Long?,
    val openTradeCount: Int,
    val historyCount: Int
)

sealed class BackupInspectResult {
    data class Success(
        val importedData: PlayerData,
        val preview: BackupPreview
    ) : BackupInspectResult()

    data class Error(val message: String) : BackupInspectResult()
}

/**
 * Locker-only backup export/import helpers (never touches PrefsManager / iservplan_prefs).
 */
object LockerBackup {

    const val BACKUP_REMINDER_INTERVAL_MS: Long = 14L * 24L * 60L * 60L * 1000L

    fun defaultBackupFileName(
        nowEpochMs: Long,
        zoneId: ZoneId = ZoneOffset.UTC
    ): String {
        val date = Instant.ofEpochMilli(nowEpochMs).atZone(zoneId).toLocalDate()
        return "surfskin_backup_$date.json"
    }

    fun shouldShowBackupReminder(
        nowEpochMs: Long,
        lastBackupEpochMs: Long?,
        dismissedUntilEpochMs: Long?
    ): Boolean {
        if (dismissedUntilEpochMs != null && dismissedUntilEpochMs > 0L && nowEpochMs < dismissedUntilEpochMs) {
            return false
        }
        if (lastBackupEpochMs == null || lastBackupEpochMs <= 0L) {
            return true
        }
        return (nowEpochMs - lastBackupEpochMs) >= BACKUP_REMINDER_INTERVAL_MS
    }

    fun exportJson(data: PlayerData): String = PlayerDataSerializer.toJson(data)

    fun importJson(
        raw: String,
        maxBytes: Int = PlayerDataSerializer.MAX_JSON_BYTES
    ): LockerParseResult = PlayerDataSerializer.fromJson(raw, maxBytes)

    fun inspectBackupJson(
        raw: String,
        maxBytes: Int = PlayerDataSerializer.MAX_JSON_BYTES,
        catalog: List<ItemDef> = ItemCatalog.ITEMS
    ): BackupInspectResult {
        val parsed = PlayerDataSerializer.fromJson(raw, maxBytes)
        if (parsed is LockerParseResult.Error) {
            return BackupInspectResult.Error(parsed.message)
        }
        val sourceVersion = try {
            JSONObject(raw).optInt("schemaVersion", PlayerData.CURRENT_SCHEMA_VERSION)
        } catch (_: Exception) {
            PlayerData.CURRENT_SCHEMA_VERSION
        }
        val data = (parsed as LockerParseResult.Success).data
        val preview = computePreview(data, sourceVersion, catalog)
        return BackupInspectResult.Success(importedData = data, preview = preview)
    }

    fun computePreview(
        data: PlayerData,
        sourceSchemaVersion: Int = data.schemaVersion,
        catalog: List<ItemDef> = ItemCatalog.ITEMS
    ): BackupPreview {
        val uniqueOwnedIds = data.instances.asSequence().map { it.itemId }.toHashSet()
        val catalogIds = catalog.asSequence().map { it.id }.toHashSet()
        val ownedCatalogCount = uniqueOwnedIds.count { it in catalogIds }
        return BackupPreview(
            sourceSchemaVersion = sourceSchemaVersion,
            totalInstances = data.instances.size,
            uniqueItemCount = uniqueOwnedIds.size,
            ownedCatalogCount = ownedCatalogCount,
            totalCatalogCount = catalog.size,
            lastDailyClaimEpochMs = data.lastDailyClaimEpochMs,
            openTradeCount = data.openTrades.size,
            historyCount = data.tradeHistory.size
        )
    }

    /**
     * Prepares the restored [PlayerData] snapshot:
     * - Drops all open trades (`SECURE` and `QUICK`) and clears `reservedByTradeId` on all instances.
     * - Unions `processedTradeIds` with [current] (bounded) to preserve replay protection.
     * - Keeps the LATER `lastDailyClaimEpochMs` between [current] and [imported] so backups cannot bypass the 24h lock.
     * - Uses `tradeHistory` and `instances` (including any debug items) from [imported].
     */
    fun prepareRestore(
        current: PlayerData,
        imported: PlayerData
    ): PlayerData {
        val unlockedInstances = imported.instances.map { inst ->
            if (inst.reservedByTradeId == null) inst else inst.copy(reservedByTradeId = null)
        }
        val mergedProcessed = PlayerDataSerializer.boundProcessedTradeIds(
            current.processedTradeIds + imported.processedTradeIds
        )
        val mergedClaim = when {
            current.lastDailyClaimEpochMs == null -> imported.lastDailyClaimEpochMs
            imported.lastDailyClaimEpochMs == null -> current.lastDailyClaimEpochMs
            else -> maxOf(current.lastDailyClaimEpochMs, imported.lastDailyClaimEpochMs)
        }
        return imported.copy(
            schemaVersion = PlayerData.CURRENT_SCHEMA_VERSION,
            instances = unlockedInstances,
            lastDailyClaimEpochMs = mergedClaim,
            pendingReveal = null,
            openTrades = emptyList(),
            processedTradeIds = mergedProcessed
        )
    }
}
