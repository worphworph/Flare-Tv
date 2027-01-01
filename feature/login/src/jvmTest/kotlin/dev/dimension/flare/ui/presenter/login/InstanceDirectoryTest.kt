package dev.dimension.flare.ui.presenter.login

import dev.dimension.flare.model.RecommendedInstance
import dev.dimension.flare.ui.model.UiInstance
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class InstanceDirectoryTest {
    private val tech = UiInstance("TechHub", "Technology and programming", null, "techhub.social", "mastodon", null, 3000, categories = listOf("technology"), languages = listOf("en"))
    private val science = UiInstance("Science", "Space research", null, "science.example", "mastodon", null, 9000)

    @Test fun matchesNameDomainDescriptionAndMultipleTokens() {
        assertTrue(matchesInstanceQuery(tech, "TECHHUB"))
        assertTrue(matchesInstanceQuery(tech, "techhub.social"))
        assertTrue(matchesInstanceQuery(tech, "programming"))
        assertTrue(matchesInstanceQuery(tech, "techhub programming"))
        assertTrue(matchesInstanceQuery(tech, "technology en"))
        assertFalse(matchesInstanceQuery(tech, "space"))
        assertTrue(matchesInstanceQuery(science, " "))
    }

    @Test fun popularitySortOverridesRecommendationPriorityAndDeduplicates() {
        val entries = listOf(RecommendedInstance(tech, priority = 100), RecommendedInstance(science), RecommendedInstance(tech))
        assertEquals(listOf(tech, science), orderRecommendedInstances(entries, false))
        assertEquals(listOf(science, tech), orderRecommendedInstances(entries, true))
    }
}
