package com.monkee.iservplan.printing

import com.monkee.iservplan.ui.screens.MainChromePolicy
import org.junit.Assert.assertFalse
import org.junit.Assert.assertTrue
import org.junit.Test

class MainChromePolicyTest {

    @Test
    fun `printing mode hides bottom tab bar, top app bar and mode switch bar`() {
        val originalIservMode = false
        val isAuthPage = false
        val showingNativePlan = false
        val isPrintMode = true

        assertFalse(MainChromePolicy.showBottomTabBar(originalIservMode, isAuthPage, isPrintMode))
        assertFalse(MainChromePolicy.showTopAppBar(originalIservMode, showingNativePlan, isPrintMode))
        assertFalse(MainChromePolicy.showModeSwitchBar(originalIservMode, isAuthPage, showingNativePlan, isPrintMode))
    }

    @Test
    fun `normal non-plan views keep bottom navigation, top bar and mode switch bar`() {
        val originalIservMode = false
        val isAuthPage = false
        val showingNativePlan = false
        val isPrintMode = false

        assertTrue(MainChromePolicy.showBottomTabBar(originalIservMode, isAuthPage, isPrintMode))
        assertTrue(MainChromePolicy.showTopAppBar(originalIservMode, showingNativePlan, isPrintMode))
        assertTrue(MainChromePolicy.showModeSwitchBar(originalIservMode, isAuthPage, showingNativePlan, isPrintMode))
    }

    @Test
    fun `native plan view keeps bottom navigation but hides top bar and mode switch bar`() {
        val originalIservMode = false
        val isAuthPage = false
        val showingNativePlan = true
        val isPrintMode = false

        assertTrue(MainChromePolicy.showBottomTabBar(originalIservMode, isAuthPage, isPrintMode))
        assertFalse(MainChromePolicy.showTopAppBar(originalIservMode, showingNativePlan, isPrintMode))
        assertFalse(MainChromePolicy.showModeSwitchBar(originalIservMode, isAuthPage, showingNativePlan, isPrintMode))
    }

    @Test
    fun `auth page keeps only the existing top bar behavior`() {
        val originalIservMode = false
        val isAuthPage = true
        val showingNativePlan = false
        val isPrintMode = false

        assertFalse(MainChromePolicy.showBottomTabBar(originalIservMode, isAuthPage, isPrintMode))
        assertTrue(MainChromePolicy.showTopAppBar(originalIservMode, showingNativePlan, isPrintMode))
        assertFalse(MainChromePolicy.showModeSwitchBar(originalIservMode, isAuthPage, showingNativePlan, isPrintMode))
    }

    @Test
    fun `original IServ mode hides all custom chrome in every view mode`() {
        val originalIservMode = true

        assertFalse(MainChromePolicy.showBottomTabBar(originalIservMode, isAuthPage = false, isPrintMode = false))
        assertFalse(MainChromePolicy.showBottomTabBar(originalIservMode, isAuthPage = true, isPrintMode = true))
        assertFalse(MainChromePolicy.showTopAppBar(originalIservMode, showingNativePlan = false, isPrintMode = false))
        assertFalse(MainChromePolicy.showTopAppBar(originalIservMode, showingNativePlan = false, isPrintMode = true))
        assertFalse(MainChromePolicy.showModeSwitchBar(originalIservMode, isAuthPage = false, showingNativePlan = false, isPrintMode = false))
        assertFalse(MainChromePolicy.showModeSwitchBar(originalIservMode, isAuthPage = false, showingNativePlan = false, isPrintMode = true))
    }
}
