package com.monkee.iservplan.ui.screens

/**
 * Pure visibility rules for the outer MainScreen chrome (top bar, mode switch bar,
 * bottom Tagesband navigation). Kept free of Android/Compose imports so navigation
 * visibility can be covered by JVM unit tests.
 */
internal object MainChromePolicy {

    fun showBottomTabBar(
        originalIservMode: Boolean,
        isAuthPage: Boolean,
        isPrintMode: Boolean
    ): Boolean = !originalIservMode && !isAuthPage && !isPrintMode

    fun showTopAppBar(
        originalIservMode: Boolean,
        showingNativePlan: Boolean,
        isPrintMode: Boolean
    ): Boolean = !originalIservMode && !showingNativePlan && !isPrintMode

    fun showModeSwitchBar(
        originalIservMode: Boolean,
        isAuthPage: Boolean,
        showingNativePlan: Boolean,
        isPrintMode: Boolean
    ): Boolean = !originalIservMode && !isAuthPage && !showingNativePlan && !isPrintMode
}
