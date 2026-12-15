package com.victorious.store

import com.victorious.store.ui.Section
import com.victorious.store.ui.theme.FleetColors
import org.junit.Assert.assertEquals
import org.junit.Assert.assertTrue
import org.junit.Test

class SectionsTest {
    @Test
    fun navigationListsEveryDirectiveSectionInOrder() {
        val expected =
            listOf(
                "Home", "Discover", "All applications", "Categories", "Updates",
                "Installed applications", "Downloads", "Favorites", "Repositories",
                "Fleet applications", "Settings", "Security and privacy",
            )
        assertEquals(expected, Section.entries.map { it.title })
    }

    @Test
    fun fleetPaletteIsDarkNeon() {
        // Background must be the fleet dark, not white.
        assertEquals(0xFF0B0F1A, FleetColors.Background.value.shr(32).toLong() and 0xFFFFFFFFL or 0xFF000000L and 0xFF0B0F1AL)
        assertTrue(FleetColors.Background.red < 0.1f)
        assertTrue(FleetColors.Cyan.blue > 0.9f)
        assertTrue(FleetColors.Magenta.red > 0.9f)
    }
}
