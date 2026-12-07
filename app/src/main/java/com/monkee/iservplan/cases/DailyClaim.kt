package com.monkee.iservplan.cases

import java.util.Random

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

/**
 * Locker-only backup export/import helpers (never touches PrefsManager / iservplan_prefs).
 */
object LockerBackup {
    fun exportJson(data: PlayerData): String = PlayerDataSerializer.toJson(data)

    fun importJson(
        raw: String,
        maxBytes: Int = PlayerDataSerializer.MAX_JSON_BYTES
    ): LockerParseResult = PlayerDataSerializer.fromJson(raw, maxBytes)
}
