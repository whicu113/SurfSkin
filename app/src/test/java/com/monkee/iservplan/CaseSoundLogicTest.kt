package com.monkee.iservplan

import com.monkee.iservplan.cases.CaseSoundLogic
import com.monkee.iservplan.cases.Rarity
import com.monkee.iservplan.cases.RevealSoundTier
import com.monkee.iservplan.cases.TickRateLimiter
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class CaseSoundLogicTest {

    @Test
    fun `revealSoundForRarity maps all 7 rarities to expected sound tiers`() {
        assertEquals(RevealSoundTier.COMMON, CaseSoundLogic.revealSoundForRarity(Rarity.CONSUMER))
        assertEquals(RevealSoundTier.COMMON, CaseSoundLogic.revealSoundForRarity(Rarity.INDUSTRIAL))
        assertEquals(RevealSoundTier.RARE, CaseSoundLogic.revealSoundForRarity(Rarity.MIL_SPEC))
        assertEquals(RevealSoundTier.RARE, CaseSoundLogic.revealSoundForRarity(Rarity.RESTRICTED))
        assertEquals(RevealSoundTier.EPIC, CaseSoundLogic.revealSoundForRarity(Rarity.CLASSIFIED))
        assertEquals(RevealSoundTier.COVERT, CaseSoundLogic.revealSoundForRarity(Rarity.COVERT))
        assertEquals(RevealSoundTier.LEGENDARY, CaseSoundLogic.revealSoundForRarity(Rarity.SPECIAL))
    }

    @Test
    fun `tickRateLimiter prevents stream stacking within minIntervalMs`() {
        val limiter = TickRateLimiter(minIntervalMs = 45L)
        assertTrue(limiter.shouldPlay(1000L))
        assertFalse(limiter.shouldPlay(1020L))
        assertFalse(limiter.shouldPlay(1044L))
        assertTrue(limiter.shouldPlay(1045L))
        limiter.reset()
        assertTrue(limiter.shouldPlay(1046L))
    }

    @Test
    fun `clampVolume restricts values to 0f to 1f and handles NaN`() {
        assertEquals(0f, CaseSoundLogic.clampVolume(-0.5f), 1e-6f)
        assertEquals(0.8f, CaseSoundLogic.clampVolume(0.8f), 1e-6f)
        assertEquals(1f, CaseSoundLogic.clampVolume(1.75f), 1e-6f)
        assertEquals(0f, CaseSoundLogic.clampVolume(Float.NaN), 1e-6f)
    }
}
