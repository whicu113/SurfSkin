package com.monkee.iservplan.cases.android

import android.content.Context
import android.media.AudioAttributes
import android.media.SoundPool
import android.os.SystemClock
import com.monkee.iservplan.R
import com.monkee.iservplan.cases.CaseSoundEvents
import com.monkee.iservplan.cases.CaseSoundLogic
import com.monkee.iservplan.cases.Rarity
import com.monkee.iservplan.cases.RevealSoundTier
import com.monkee.iservplan.cases.TickRateLimiter
import com.monkee.iservplan.data.PrefsManager
import java.util.Collections
import java.util.concurrent.ConcurrentHashMap

/**
 * Android [SoundPool]-backed implementation of [CaseSoundEvents].
 * Preloads all local WAV assets from res/raw at construction, respects [PrefsManager] sound settings,
 * limits tick stream rate, and cleans up via [release].
 */
class SoundPoolCaseSounds(
    context: Context,
    private val prefsManager: PrefsManager
) : CaseSoundEvents {

    private val soundPool: SoundPool
    private val loadedIds = Collections.newSetFromMap(ConcurrentHashMap<Int, Boolean>())
    private val activeStreams = Collections.newSetFromMap(ConcurrentHashMap<Int, Boolean>())
    private val tickLimiter = TickRateLimiter()
    @Volatile
    private var released = false

    private val buttonClickId: Int
    private val chestOpenId: Int
    private val chestMechanicalId: Int
    private val rouletteStartId: Int
    private val tickId: Int
    private val stopThudId: Int
    private val revealCommonId: Int
    private val revealRareId: Int
    private val revealEpicId: Int
    private val revealCovertId: Int
    private val revealLegendaryId: Int
    private val itemHoverId: Int

    init {
        val appCtx = context.applicationContext
        val attrs = AudioAttributes.Builder()
            .setUsage(AudioAttributes.USAGE_GAME)
            .setContentType(AudioAttributes.CONTENT_TYPE_SONIFICATION)
            .build()
        soundPool = SoundPool.Builder()
            .setMaxStreams(6)
            .setAudioAttributes(attrs)
            .build()

        soundPool.setOnLoadCompleteListener { _, sampleId, status ->
            if (status == 0) {
                loadedIds.add(sampleId)
            }
        }

        buttonClickId = soundPool.load(appCtx, R.raw.button_click, 1)
        chestOpenId = soundPool.load(appCtx, R.raw.chest_open, 1)
        chestMechanicalId = soundPool.load(appCtx, R.raw.chest_mechanical, 1)
        rouletteStartId = soundPool.load(appCtx, R.raw.roulette_start, 1)
        tickId = soundPool.load(appCtx, R.raw.tick, 1)
        stopThudId = soundPool.load(appCtx, R.raw.stop_thud, 1)
        revealCommonId = soundPool.load(appCtx, R.raw.reveal_common, 1)
        revealRareId = soundPool.load(appCtx, R.raw.reveal_rare, 1)
        revealEpicId = soundPool.load(appCtx, R.raw.reveal_epic, 1)
        revealCovertId = soundPool.load(appCtx, R.raw.reveal_covert, 1)
        revealLegendaryId = soundPool.load(appCtx, R.raw.reveal_legendary, 1)
        itemHoverId = soundPool.load(appCtx, R.raw.item_hover, 1)
    }

    override fun onButtonClick() {
        play(buttonClickId, gain = 0.85f)
    }

    override fun onChestOpen() {
        play(chestOpenId, gain = 1.0f)
    }

    override fun onChestMechanical() {
        play(chestMechanicalId, gain = 0.9f)
    }

    override fun onRouletteStart() {
        tickLimiter.reset()
        play(rouletteStartId, gain = 0.95f)
    }

    override fun onTick(speedNormalized: Float) {
        if (!tickLimiter.shouldPlay(SystemClock.elapsedRealtime())) return
        val rate = CaseSoundLogic.tickPlaybackRate(speedNormalized)
        play(tickId, gain = 0.75f, rate = rate)
    }

    override fun onStop() {
        play(stopThudId, gain = 1.0f)
    }

    override fun onReveal(rarity: Rarity) {
        val id = when (CaseSoundLogic.revealSoundForRarity(rarity)) {
            RevealSoundTier.COMMON -> revealCommonId
            RevealSoundTier.RARE -> revealRareId
            RevealSoundTier.EPIC -> revealEpicId
            RevealSoundTier.COVERT -> revealCovertId
            RevealSoundTier.LEGENDARY -> revealLegendaryId
        }
        play(id, gain = 1.0f)
    }

    override fun onItemHover() {
        play(itemHoverId, gain = 0.45f)
    }

    override fun stopAll() {
        if (released) return
        val snapshot = activeStreams.toList()
        activeStreams.clear()
        snapshot.forEach { streamId ->
            try {
                soundPool.stop(streamId)
            } catch (_: Exception) {
            }
        }
    }

    fun release() {
        if (released) return
        released = true
        activeStreams.clear()
        loadedIds.clear()
        soundPool.release()
    }

    private fun play(soundId: Int, gain: Float, rate: Float = 1.0f) {
        if (released || !prefsManager.caseSoundEnabled) return
        if (soundId !in loadedIds) return
        val master = CaseSoundLogic.clampVolume(prefsManager.caseSoundVolume)
        val vol = CaseSoundLogic.clampVolume(master * gain)
        if (vol <= 0f) return
        val streamId = soundPool.play(soundId, vol, vol, 1, 0, rate)
        if (streamId != 0) {
            activeStreams.add(streamId)
        }
    }
}
