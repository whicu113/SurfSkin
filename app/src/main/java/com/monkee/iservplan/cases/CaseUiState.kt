package com.monkee.iservplan.cases

data class CaseUiState(
    val data: PlayerData = PlayerData(),
    val canClaim: Boolean = false,
    val millisUntilNextClaim: Long = 0L,
    val pendingReveal: ItemInstance? = null,
    val isClaiming: Boolean = false,
    val isTrading: Boolean = false,
    val isBackingUp: Boolean = false,
    val debugUnlimitedMode: Boolean = false,
    val debugForcedRarity: Rarity? = null,
    val simulatedPartnerData: PlayerData? = null
)

/**
 * Formats a remaining cooldown duration in milliseconds as "HH:MM:SS".
 */
fun formatCountdown(ms: Long): String {
    val clampedSeconds = (ms.coerceAtLeast(0L)) / 1000L
    val hours = clampedSeconds / 3600L
    val minutes = (clampedSeconds % 3600L) / 60L
    val seconds = clampedSeconds % 60L
    return "%02d:%02d:%02d".format(hours, minutes, seconds)
}
