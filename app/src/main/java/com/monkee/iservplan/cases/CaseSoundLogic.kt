package com.monkee.iservplan.cases

enum class RevealSoundTier {
    COMMON,
    RARE,
    EPIC,
    COVERT,
    LEGENDARY
}

/**
 * Pure-Kotlin sound mapping, volume clamping, playback rate, and tick rate-limiting helpers.
 */
object CaseSoundLogic {

    const val DEFAULT_MIN_TICK_INTERVAL_MS = 45L

    fun revealSoundForRarity(rarity: Rarity): RevealSoundTier = when (rarity) {
        Rarity.CONSUMER, Rarity.INDUSTRIAL -> RevealSoundTier.COMMON
        Rarity.MIL_SPEC, Rarity.RESTRICTED -> RevealSoundTier.RARE
        Rarity.CLASSIFIED -> RevealSoundTier.EPIC
        Rarity.COVERT -> RevealSoundTier.COVERT
        Rarity.SPECIAL -> RevealSoundTier.LEGENDARY
    }

    fun clampVolume(volume: Float): Float {
        if (volume.isNaN()) return 0f
        return volume.coerceIn(0f, 1f)
    }

    fun tickPlaybackRate(speedNormalized: Float): Float {
        val clamped = if (speedNormalized.isNaN()) 0f else speedNormalized.coerceIn(0f, 1f)
        return 0.85f + clamped * 0.60f
    }
}

class TickRateLimiter(
    private val minIntervalMs: Long = CaseSoundLogic.DEFAULT_MIN_TICK_INTERVAL_MS
) {
    private var lastTickMs: Long = Long.MIN_VALUE

    fun shouldPlay(nowMs: Long): Boolean {
        if (lastTickMs != Long.MIN_VALUE && nowMs - lastTickMs < minIntervalMs) {
            return false
        }
        lastTickMs = nowMs
        return true
    }

    fun reset() {
        lastTickMs = Long.MIN_VALUE
    }
}
