package com.minlauncher.app.data

import com.minlauncher.app.model.AppEntry
import com.minlauncher.app.model.TopAppsMode
import com.minlauncher.app.model.TopSlot

/**
 * Resolves the 8 quick-access home slots using pinned selections and automatic usage fallbacks.
 */
object TopAppsResolver {

    const val SLOT_COUNT = 8

    fun resolveTopSlots(
        allApps: List<AppEntry>,
        hiddenApps: Set<String>,
        pinnedSlots: Map<Int, String>,
        mode: TopAppsMode,
        rankedPackageUsage: List<String>,
        localLaunchCounts: Map<String, Int>,
        slotCount: Int = SLOT_COUNT
    ): List<TopSlot> {
        val visibleApps = allApps.filterNot { it.componentKey in hiddenApps }
        val byComponent = visibleApps.associateBy { it.componentKey }

        val slots = arrayOfNulls<TopSlot>(slotCount)
        val usedComponents = mutableSetOf<String>()

        // Step 1: Place user-pinned apps into their designated slots.
        for (index in 0 until slotCount) {
            val pinnedKey = pinnedSlots[index] ?: continue
            val app = byComponent[pinnedKey] ?: continue
            if (usedComponents.add(app.componentKey)) {
                slots[index] = TopSlot(index = index, app = app, isPinned = true)
            }
        }

        // Step 2: Fill remaining empty slots from usage stats / local launch counts in HYBRID mode.
        if (mode == TopAppsMode.HYBRID) {
            val candidates = buildAutoCandidates(
                visibleApps = visibleApps,
                usedComponents = usedComponents,
                rankedPackageUsage = rankedPackageUsage,
                localLaunchCounts = localLaunchCounts
            )
            var candidateIdx = 0
            for (index in 0 until slotCount) {
                if (slots[index] == null) {
                    val autoApp = candidates.getOrNull(candidateIdx++)
                    slots[index] = TopSlot(index = index, app = autoApp, isPinned = false)
                }
            }
        } else {
            for (index in 0 until slotCount) {
                if (slots[index] == null) {
                    slots[index] = TopSlot(index = index, app = null, isPinned = false)
                }
            }
        }

        return slots.mapIndexed { idx, slot ->
            slot ?: TopSlot(index = idx, app = null, isPinned = false)
        }
    }

    private fun buildAutoCandidates(
        visibleApps: List<AppEntry>,
        usedComponents: MutableSet<String>,
        rankedPackageUsage: List<String>,
        localLaunchCounts: Map<String, Int>
    ): List<AppEntry> {
        val result = mutableListOf<AppEntry>()
        val added = usedComponents.toMutableSet()
        val appsByPackage = visibleApps.groupBy { it.packageName }

        // Prioritize system-wide foreground usage ranking first.
        for (pkg in rankedPackageUsage) {
            val app = appsByPackage[pkg]?.firstOrNull { it.componentKey !in added } ?: continue
            if (added.add(app.componentKey)) {
                result.add(app)
            }
        }

        // Fall back to apps launched from inside minLauncher ordered by launch count.
        val locallyRanked = visibleApps
            .filter { it.componentKey !in added && (localLaunchCounts[it.componentKey] ?: 0) > 0 }
            .sortedWith(
                compareByDescending<AppEntry> { localLaunchCounts[it.componentKey] ?: 0 }
                    .thenBy(String.CASE_INSENSITIVE_ORDER) { it.label }
            )

        for (app in locallyRanked) {
            if (added.add(app.componentKey)) {
                result.add(app)
            }
        }

        return result
    }
}
