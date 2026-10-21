package com.nova.iptv.ui.guide

import androidx.compose.ui.graphics.Color
import com.nova.iptv.domain.model.Program
import org.junit.Assert.assertEquals
import org.junit.Assert.assertNull
import org.junit.Test

class GuideCategoryPolicyTest {
    @Test
    fun mapsCommonGenresWithoutChangingUnknownCategories() {
        assertEquals(Color(0xFF43A047), GuideCategoryPolicy.colorForCategory("Sports"))
        assertEquals(Color(0xFFE53935), GuideCategoryPolicy.colorForCategory("Movies"))
        assertEquals(Color(0xFF1E88E5), GuideCategoryPolicy.colorForCategory("News"))
        assertEquals(Color(0xFFFB8C00), GuideCategoryPolicy.colorForCategory("Kids & Animation"))
        assertNull(GuideCategoryPolicy.colorForCategory("General Entertainment"))
        assertNull(GuideCategoryPolicy.colorForCategory(""))
    }

    @Test
    fun usesFirstRecognizedProgramCategoryAndFallsBackToSingularCategory() {
        val multipleCategories = Program(
            id = "p1",
            channelId = "c1",
            title = "Programme",
            startMs = 0,
            endMs = 60_000,
            categories = listOf("General", "Documentary"),
        )
        assertEquals(Color(0xFF8E24AA), GuideCategoryPolicy.colorFor(multipleCategories))

        val legacyCategory = multipleCategories.copy(categories = emptyList(), category = "Football")
        assertEquals(Color(0xFF43A047), GuideCategoryPolicy.colorFor(legacyCategory))
    }
}
