package com.monkee.iservplan.cases.android

import com.monkee.iservplan.cases.CaseUiState
import com.monkee.iservplan.cases.DailyClaim
import com.monkee.iservplan.cases.DailyClaimResult
import com.monkee.iservplan.cases.PlayerData
import com.monkee.iservplan.cases.Rarity
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import java.security.SecureRandom
import java.util.concurrent.atomic.AtomicBoolean

/**
 * Plain state holder for Daily Case claiming and reveal acknowledgement.
 * Loads [PlayerData] on init, guards against double-taps, and persists via [CaseRepository]
 * before returning the awarded result.
 */
class CaseViewModel(
    private val repository: CaseRepository,
    private val scope: CoroutineScope
) {
    private val _uiState = MutableStateFlow(CaseUiState())
    val uiState: StateFlow<CaseUiState> = _uiState.asStateFlow()

    private val claiming = AtomicBoolean(false)
    private val secureRandom = SecureRandom()
    private var debugUnlimitedEnabled = false
    private var debugForcedRarity: Rarity? = null

    init {
        refresh()
    }

    fun refresh(nowEpochMs: Long = System.currentTimeMillis()) {
        scope.launch {
            val data = repository.load()
            publish(data, nowEpochMs, isClaiming = false)
        }
    }

    suspend fun claimDaily(nowEpochMs: Long = System.currentTimeMillis()): DailyClaimResult? {
        if (!claiming.compareAndSet(false, true)) return null
        _uiState.value = _uiState.value.copy(isClaiming = true)
        return try {
            val result = repository.claimDailyCase(
                nowEpochMs = nowEpochMs,
                random = secureRandom
            )
            when (result) {
                is DailyClaimResult.Success -> publish(result.updatedData, nowEpochMs, isClaiming = false)
                is DailyClaimResult.Locked -> {
                    val current = repository.load()
                    publish(current, nowEpochMs, isClaiming = false)
                }
            }
            result
        } finally {
            claiming.set(false)
        }
    }

    fun acknowledgeReveal(nowEpochMs: Long = System.currentTimeMillis()) {
        scope.launch {
            val updated = repository.clearPendingReveal()
            publish(updated, nowEpochMs, isClaiming = false)
        }
    }

    fun setDebugUnlimitedMode(enabled: Boolean, nowEpochMs: Long = System.currentTimeMillis()) {
        if (!repository.isDebuggable) return
        debugUnlimitedEnabled = enabled
        publish(_uiState.value.data, nowEpochMs, isClaiming = _uiState.value.isClaiming)
    }

    fun setDebugForcedRarity(rarity: Rarity?, nowEpochMs: Long = System.currentTimeMillis()) {
        if (!repository.isDebuggable) return
        debugForcedRarity = rarity
        publish(_uiState.value.data, nowEpochMs, isClaiming = _uiState.value.isClaiming)
    }

    suspend fun debugClaimUnlimited(nowEpochMs: Long = System.currentTimeMillis()): DailyClaimResult? {
        if (!repository.isDebuggable) return null
        if (!claiming.compareAndSet(false, true)) return null
        _uiState.value = _uiState.value.copy(isClaiming = true)
        return try {
            val result = repository.debugClaimUnlimited(
                nowEpochMs = nowEpochMs,
                random = secureRandom,
                forcedRarity = debugForcedRarity
            )
            if (result is DailyClaimResult.Success) {
                publish(result.updatedData, nowEpochMs, isClaiming = false)
            } else {
                publish(repository.load(), nowEpochMs, isClaiming = false)
            }
            result
        } finally {
            claiming.set(false)
        }
    }

    fun resetDailyTimer(nowEpochMs: Long = System.currentTimeMillis()) {
        if (!repository.isDebuggable) return
        scope.launch {
            val updated = repository.resetDailyTimer() ?: return@launch
            publish(updated, nowEpochMs, isClaiming = false)
        }
    }

    fun deleteDebugItems(nowEpochMs: Long = System.currentTimeMillis()) {
        if (!repository.isDebuggable) return
        scope.launch {
            val updated = repository.deleteDebugItems() ?: return@launch
            publish(updated, nowEpochMs, isClaiming = false)
        }
    }

    private fun publish(data: PlayerData, nowEpochMs: Long, isClaiming: Boolean) {
        val remaining = DailyClaim.remainingCooldownMs(nowEpochMs, data)
        val pending = data.pendingReveal?.let { id ->
            data.instances.firstOrNull { it.instanceId == id }
        }
        _uiState.value = CaseUiState(
            data = data,
            canClaim = remaining == 0L,
            millisUntilNextClaim = remaining,
            pendingReveal = pending,
            isClaiming = isClaiming,
            debugUnlimitedMode = repository.isDebuggable && debugUnlimitedEnabled,
            debugForcedRarity = if (repository.isDebuggable) debugForcedRarity else null
        )
    }
}
