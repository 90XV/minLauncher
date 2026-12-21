package com.minlauncher.app.model

import org.junit.Assert.assertEquals
import org.junit.Test

class LauncherPagesTest {

    @Test
    fun resolveLauncherPages_noAddons_hasSingleHomePage() {
        val layout = resolveLauncherPages(emptyList())
        assertEquals(listOf(LauncherPage.Home), layout.pages)
        assertEquals(0, layout.homeIndex)
    }

    @Test
    fun resolveLauncherPages_leftAndRightAddons_placesHomeInCenter() {
        val left = InstalledAddon(AddonId.READER, SwipeSide.LEFT)
        val layoutLeft = resolveLauncherPages(listOf(left))
        assertEquals(listOf(LauncherPage.Addon(left), LauncherPage.Home), layoutLeft.pages)
        assertEquals(1, layoutLeft.homeIndex)

        val right = InstalledAddon(AddonId.READER, SwipeSide.RIGHT)
        val layoutRight = resolveLauncherPages(listOf(right))
        assertEquals(listOf(LauncherPage.Home, LauncherPage.Addon(right)), layoutRight.pages)
        assertEquals(0, layoutRight.homeIndex)
    }
}
