package com.minlauncher.app.data

import com.minlauncher.app.model.AppEntry
import com.minlauncher.app.model.TopAppsMode
import org.junit.Assert.assertEquals
import org.junit.Assert.assertFalse
import org.junit.Assert.assertNull
import org.junit.Assert.assertTrue
import org.junit.Test

class TopAppsResolverTest {

    private fun app(index: Int, pkg: String = "com.app.$index", label: String = "App $index"): AppEntry {
        return AppEntry(
            componentKey = "$pkg/.MainActivity",
            packageName = pkg,
            activityName = ".MainActivity",
            label = label
        )
    }

    @Test
    fun hybridMode_keepsPinnedPositions_andAutoFillsWithoutDuplicates() {
        val allApps = (1..10).map { app(it) }
        val pinnedSlots = mapOf(
            0 to allApps[4].componentKey, // App 5 pinned at slot 0
            3 to allApps[7].componentKey  // App 8 pinned at slot 3
        )
        val rankedUsage = listOf(
            allApps[4].packageName, // already pinned at slot 0 -> skipped
            allApps[0].packageName, // App 1 -> slot 1
            allApps[1].packageName, // App 2 -> slot 2
            allApps[2].packageName, // App 3 -> slot 4
            allApps[7].packageName, // already pinned at slot 3 -> skipped
            allApps[3].packageName  // App 4 -> slot 5
        )
        val localCounts = mapOf(
            allApps[5].componentKey to 12, // App 6 -> slot 6
            allApps[8].componentKey to 4   // App 9 -> slot 7
        )

        val result = TopAppsResolver.resolveTopSlots(
            allApps = allApps,
            hiddenApps = emptySet(),
            pinnedSlots = pinnedSlots,
            mode = TopAppsMode.HYBRID,
            rankedPackageUsage = rankedUsage,
            localLaunchCounts = localCounts
        )

        assertEquals(8, result.size)
        assertEquals(allApps[4], result[0].app)
        assertTrue(result[0].isPinned)

        assertEquals(allApps[0], result[1].app)
        assertFalse(result[1].isPinned)

        assertEquals(allApps[1], result[2].app)
        assertEquals(allApps[7], result[3].app)
        assertTrue(result[3].isPinned)

        assertEquals(allApps[2], result[4].app)
        assertEquals(allApps[3], result[5].app)
        assertEquals(allApps[5], result[6].app)
        assertEquals(allApps[8], result[7].app)
    }

    @Test
    fun hiddenOrUninstalledPinnedApps_fallBackToAutoCandidates() {
        val allApps = (1..4).map { app(it) }
        val pinnedSlots = mapOf(
            0 to "com.deleted/.Main",
            1 to allApps[0].componentKey // hidden
        )

        val result = TopAppsResolver.resolveTopSlots(
            allApps = allApps,
            hiddenApps = setOf(allApps[0].componentKey),
            pinnedSlots = pinnedSlots,
            mode = TopAppsMode.HYBRID,
            rankedPackageUsage = listOf(allApps[0].packageName, allApps[1].packageName, allApps[2].packageName),
            localLaunchCounts = emptyMap()
        )

        assertEquals(allApps[1], result[0].app)
        assertFalse(result[0].isPinned)
        assertEquals(allApps[2], result[1].app)
        assertNull(result[2].app)
    }

    @Test
    fun manualOnlyMode_leavesUnpinnedSlotsEmpty() {
        val allApps = (1..5).map { app(it) }
        val pinnedSlots = mapOf(2 to allApps[0].componentKey)

        val result = TopAppsResolver.resolveTopSlots(
            allApps = allApps,
            hiddenApps = emptySet(),
            pinnedSlots = pinnedSlots,
            mode = TopAppsMode.MANUAL_ONLY,
            rankedPackageUsage = allApps.map { it.packageName },
            localLaunchCounts = allApps.associate { it.componentKey to 10 }
        )

        assertNull(result[0].app)
        assertNull(result[1].app)
        assertEquals(allApps[0], result[2].app)
        assertTrue(result[2].isPinned)
        assertNull(result[3].app)
    }
}
