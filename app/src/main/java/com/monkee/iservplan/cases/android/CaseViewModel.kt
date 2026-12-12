package com.monkee.iservplan.cases.android

import com.monkee.iservplan.cases.CaseUiState
import com.monkee.iservplan.cases.DailyClaim
import com.monkee.iservplan.cases.DailyClaimResult
import com.monkee.iservplan.cases.OpenTrade
import com.monkee.iservplan.cases.PlayerData
import com.monkee.iservplan.cases.Rarity
import com.monkee.iservplan.cases.SimulatedTradePartner
import com.monkee.iservplan.cases.TradeEngine
import com.monkee.iservplan.cases.TradeHistoryRecord
import com.monkee.iservplan.cases.TradeMessage
import com.monkee.iservplan.cases.TradeProtocol
import com.monkee.iservplan.cases.TradeResult
import com.monkee.iservplan.cases.TradeWant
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
    private val trading = AtomicBoolean(false)
    private val backingUp = AtomicBoolean(false)
    private val secureRandom = SecureRandom()
    private var debugUnlimitedEnabled = false
    private var debugForcedRarity: Rarity? = null
    private var simulatedPartnerData: PlayerData? = null

    init {
        refresh()
    }

    fun refresh(nowEpochMs: Long = System.currentTimeMillis()) {
        scope.launch {
            val data = repository.loadAndCleanupExpired(nowEpochMs)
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

    fun toggleSimulatedPartner(nowEpochMs: Long = System.currentTimeMillis()): Boolean {
        if (!repository.isDebuggable) return false
        simulatedPartnerData = if (simulatedPartnerData == null) {
            SimulatedTradePartner.createInitialData(nowEpochMs)
        } else {
            null
        }
        publish(_uiState.value.data, nowEpochMs, isClaiming = _uiState.value.isClaiming)
        return simulatedPartnerData != null
    }

    fun updateSimulatedPartnerData(
        updated: PlayerData,
        nowEpochMs: Long = System.currentTimeMillis()
    ) {
        if (!repository.isDebuggable) return
        simulatedPartnerData = updated
        publish(_uiState.value.data, nowEpochMs, isClaiming = _uiState.value.isClaiming)
    }

    suspend fun createTradeOffer(
        instanceIds: List<String>,
        nowEpochMs: Long = System.currentTimeMillis()
    ): TradeRepoResult<Pair<TradeMessage, String>>? {
        return runGuardedTrade(nowEpochMs) { data ->
            when (val res = TradeEngine.createOffer(data, instanceIds, nowEpochMs)) {
                is TradeResult.Error -> res
                is TradeResult.Success -> TradeResult.Success(
                    res.updatedData,
                    res.value to TradeProtocol.encode(res.value)
                )
            }
        }
    }

    suspend fun createCounterOffer(
        offer: TradeMessage,
        counterInstanceIds: List<String>,
        nowEpochMs: Long = System.currentTimeMillis()
    ): TradeRepoResult<Pair<TradeMessage, String>>? {
        return runGuardedTrade(nowEpochMs) { data ->
            when (val res = TradeEngine.createCounterOffer(data, offer, counterInstanceIds, nowEpochMs)) {
                is TradeResult.Error -> res
                is TradeResult.Success -> TradeResult.Success(
                    res.updatedData,
                    res.value to TradeProtocol.encode(res.value)
                )
            }
        }
    }

    suspend fun acceptCounterOffer(
        counter: TradeMessage,
        nowEpochMs: Long = System.currentTimeMillis()
    ): TradeRepoResult<Pair<TradeMessage, String>>? {
        return runGuardedTrade(nowEpochMs) { data ->
            when (val res = TradeEngine.acceptCounterOffer(data, counter, nowEpochMs)) {
                is TradeResult.Error -> res
                is TradeResult.Success -> TradeResult.Success(
                    res.updatedData,
                    res.value to TradeProtocol.encode(res.value)
                )
            }
        }
    }

    suspend fun finalizeAsResponder(
        accept: TradeMessage,
        nowEpochMs: Long = System.currentTimeMillis()
    ): TradeRepoResult<Pair<TradeMessage, String>>? {
        return runGuardedTrade(nowEpochMs) { data ->
            when (val res = TradeEngine.finalizeAsResponder(data, accept, nowEpochMs)) {
                is TradeResult.Error -> res
                is TradeResult.Success -> TradeResult.Success(
                    res.updatedData,
                    res.value to TradeProtocol.encode(res.value)
                )
            }
        }
    }

    suspend fun finalizeAsInitiator(
        receipt: TradeMessage,
        nowEpochMs: Long = System.currentTimeMillis()
    ): TradeRepoResult<TradeHistoryRecord>? {
        return runGuardedTrade(nowEpochMs) { data ->
            TradeEngine.finalizeAsInitiator(data, receipt, nowEpochMs)
        }
    }

    suspend fun createQuickTradeOffer(
        instanceIds: List<String>,
        wants: List<TradeWant>,
        nowEpochMs: Long = System.currentTimeMillis()
    ): TradeRepoResult<Pair<TradeMessage, String>>? {
        return runGuardedTrade(nowEpochMs) { data ->
            when (val res = TradeEngine.createQuickOffer(data, instanceIds, wants, nowEpochMs)) {
                is TradeResult.Error -> res
                is TradeResult.Success -> TradeResult.Success(
                    res.updatedData,
                    res.value to TradeProtocol.encode(res.value)
                )
            }
        }
    }

    suspend fun acceptQuickOffer(
        offer: TradeMessage,
        preferredInstanceIds: List<String> = emptyList(),
        nowEpochMs: Long = System.currentTimeMillis()
    ): TradeRepoResult<Pair<TradeMessage, String>>? {
        return runGuardedTrade(nowEpochMs) { data ->
            when (val res = TradeEngine.acceptQuickOffer(data, offer, nowEpochMs, preferredInstanceIds)) {
                is TradeResult.Error -> res
                is TradeResult.Success -> TradeResult.Success(
                    res.updatedData,
                    res.value to TradeProtocol.encode(res.value)
                )
            }
        }
    }

    suspend fun finalizeQuickAsInitiator(
        receipt: TradeMessage,
        nowEpochMs: Long = System.currentTimeMillis()
    ): TradeRepoResult<TradeHistoryRecord>? {
        return runGuardedTrade(nowEpochMs) { data ->
            TradeEngine.finalizeQuickAsInitiator(data, receipt, nowEpochMs)
        }
    }

    suspend fun cancelTrade(
        tradeId: String,
        nowEpochMs: Long = System.currentTimeMillis()
    ): TradeRepoResult<OpenTrade>? {
        return runGuardedTrade(nowEpochMs) { data ->
            TradeEngine.cancelTrade(data, tradeId)
        }
    }

    suspend fun cleanupExpiredTrades(nowEpochMs: Long = System.currentTimeMillis()) {
        val cleaned = repository.cleanupExpiredTrades(nowEpochMs)
        publish(cleaned, nowEpochMs, isClaiming = _uiState.value.isClaiming)
    }

    suspend fun exportBackupJson(nowEpochMs: Long = System.currentTimeMillis()): Result<String>? {
        if (!backingUp.compareAndSet(false, true)) return null
        publish(
            _uiState.value.data,
            nowEpochMs,
            isClaiming = _uiState.value.isClaiming,
            isTrading = _uiState.value.isTrading,
            isBackingUp = true
        )
        return try {
            Result.success(repository.exportLockerJson())
        } catch (e: Exception) {
            Result.failure(e)
        } finally {
            backingUp.set(false)
            publish(
                _uiState.value.data,
                nowEpochMs,
                isClaiming = _uiState.value.isClaiming,
                isTrading = _uiState.value.isTrading,
                isBackingUp = false
            )
        }
    }

    suspend fun restoreBackup(
        imported: PlayerData,
        nowEpochMs: Long = System.currentTimeMillis()
    ): RestoreRepoResult? {
        if (!backingUp.compareAndSet(false, true)) return null
        publish(
            _uiState.value.data,
            nowEpochMs,
            isClaiming = _uiState.value.isClaiming,
            isTrading = _uiState.value.isTrading,
            isBackingUp = true
        )
        return try {
            val res = repository.restoreLockerBackup(imported, nowEpochMs)
            val nextData = when (res) {
                is RestoreRepoResult.Success -> res.updatedData
                is RestoreRepoResult.Error -> res.currentData
            }
            publish(
                nextData,
                nowEpochMs,
                isClaiming = _uiState.value.isClaiming,
                isTrading = _uiState.value.isTrading,
                isBackingUp = false
            )
            res
        } finally {
            backingUp.set(false)
        }
    }

    private suspend fun <T> runGuardedTrade(
        nowEpochMs: Long,
        mutate: (PlayerData) -> TradeResult<T>
    ): TradeRepoResult<T>? {
        if (!trading.compareAndSet(false, true)) return null
        publish(_uiState.value.data, nowEpochMs, isClaiming = _uiState.value.isClaiming, isTrading = true)
        return try {
            val repoResult = repository.runTradeMutation(mutate)
            val nextData = when (repoResult) {
                is TradeRepoResult.Success -> repoResult.updatedData
                is TradeRepoResult.TradeFailed -> repoResult.currentData
                is TradeRepoResult.SaveFailed -> repoResult.currentData
            }
            publish(nextData, nowEpochMs, isClaiming = _uiState.value.isClaiming, isTrading = false)
            repoResult
        } finally {
            trading.set(false)
        }
    }

    private fun publish(
        data: PlayerData,
        nowEpochMs: Long,
        isClaiming: Boolean,
        isTrading: Boolean = false,
        isBackingUp: Boolean = false
    ) {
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
            isTrading = isTrading,
            isBackingUp = isBackingUp,
            debugUnlimitedMode = repository.isDebuggable && debugUnlimitedEnabled,
            debugForcedRarity = if (repository.isDebuggable) debugForcedRarity else null,
            simulatedPartnerData = if (repository.isDebuggable) simulatedPartnerData else null
        )
    }
}
