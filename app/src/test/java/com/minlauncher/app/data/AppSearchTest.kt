package com.minlauncher.app.data

import com.minlauncher.app.model.AppEntry
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class AppSearchTest {

    private fun app(label: String, pkg: String = "com.example.${label.lowercase().replace(" ", "")}"): AppEntry {
        return AppEntry(
            componentKey = "$pkg/.MainActivity",
            packageName = pkg,
            activityName = ".MainActivity",
            label = label
        )
    }

    private val sampleApps = listOf(
        app("Calculator"),
        app("Calendar"),
        app("Camera"),
        app("Digital Wellbeing"),
        app("Discord"),
        app("Facebook"),
        app("Facebook Lite"),
        app("Files by Google"),
        app("Firefox Beta"),
        app("Google Calendar"),
        app("Images"),
        app("Instagram"),
        app("Instagram Lite"),
        app("Messages"),
        app("Proton Mail"),
        app("Settings"),
        app("Signal"),
        app("Spotify"),
        app("System"),
        app("WhatsApp"),
        app("YouTube"),
        app("YouTube Music")
    )

    @Test
    fun abbreviations_rankExpectedAppFirst() {
        val igResults = AppSearch.filterAndRank(sampleApps, emptySet(), "ig")
        assertEquals("Instagram", igResults.first().label)
        assertTrue(igResults.any { it.label == "Instagram Lite" })

        val fbResults = AppSearch.filterAndRank(sampleApps, emptySet(), "fb")
        assertEquals("Facebook", fbResults.first().label)

        val ytResults = AppSearch.filterAndRank(sampleApps, emptySet(), "yt")
        assertEquals("YouTube", ytResults.first().label)
    }

    @Test
    fun acronymsAndCamelCase_rankMultiWordAppsTop() {
        val ytm = AppSearch.filterAndRank(sampleApps, emptySet(), "ytm")
        assertEquals("YouTube Music", ytm.first().label)

        val pm = AppSearch.filterAndRank(sampleApps, emptySet(), "pm")
        assertEquals("Proton Mail", pm.first().label)

        val gcal = AppSearch.filterAndRank(sampleApps, emptySet(), "gcal")
        assertEquals("Google Calendar", gcal.first().label)

        val wa = AppSearch.filterAndRank(sampleApps, emptySet(), "wa")
        assertEquals("WhatsApp", wa.first().label)
    }

    @Test
    fun prefixAndSubsequence_rankIntuitivelyAndExcludeHidden() {
        val calc = AppSearch.filterAndRank(sampleApps, emptySet(), "calc")
        assertEquals("Calculator", calc.first().label)

        val msg = AppSearch.filterAndRank(sampleApps, emptySet(), "msg")
        assertEquals("Messages", msg.first().label)

        val sptf = AppSearch.filterAndRank(sampleApps, emptySet(), "sptf")
        assertEquals("Spotify", sptf.first().label)

        val hidden = setOf(sampleApps.first { it.label == "Instagram" }.componentKey)
        val igWithoutHidden = AppSearch.filterAndRank(sampleApps, hidden, "ig")
        assertEquals("Instagram Lite", igWithoutHidden.first().label)
    }

    @Test
    fun blankQuery_preservesOrderAndFiltersHidden() {
        val hidden = setOf(sampleApps.first { it.label == "Camera" }.componentKey)
        val visible = AppSearch.filterAndRank(sampleApps, hidden, "   ")
        assertEquals(sampleApps.size - 1, visible.size)
        assertTrue(visible.none { it.label == "Camera" })
    }
}
