package app.animix

import app.animix.core.CatalogSource
import app.animix.core.RichText
import app.animix.core.Settings
import app.animix.core.SettingsPreferences
import app.animix.core.ThemeMode
import app.animix.data.library.LocalDay
import app.animix.data.mal.MalTag
import app.animix.data.mal.toFilter
import app.animix.data.russianSynopsis
import app.animix.ui.theme.activeWinterTheme
import app.animix.ui.theme.winterSeasonYear
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class BetaSixRegressionTest {
    @Test fun catalogPreferenceSurvivesRestart() {
        val settings = Settings(catalogSource = CatalogSource.Shikimori)
        assertEquals(CatalogSource.MyAnimeList, SettingsPreferences.decode(androidx.datastore.preferences.core.emptyPreferences()).catalogSource)
        assertEquals(CatalogSource.Shikimori, SettingsPreferences.decode(SettingsPreferences.encode(settings)).catalogSource)
    }

    @Test fun unavailableRussianSynopsisDoesNotFallBackToEnglish() {
        val english = RichText.plain("The story follows the crew.")
        val russian = RichText.plain("История о команде пиратов.")
        assertTrue(russianSynopsis(null, english).isBlank)
        assertEquals(russian, russianSynopsis(english, russian))
    }

    @Test fun winterExpiresWithoutOverwritingPermanentTheme() {
        val saved = Settings(themeMode = ThemeMode.Dawn, winterThemeYear = 2026)
        val restored = SettingsPreferences.decode(SettingsPreferences.encode(saved))
        assertNull(winterSeasonYear(LocalDay(2026, 11, 30)))
        assertEquals(2026, winterSeasonYear(LocalDay(2026, 12, 1)))
        val season = winterSeasonYear(LocalDay(2027, 2, 28))
        assertTrue(activeWinterTheme(restored.winterThemeYear, season, setOf(2026)))
        assertFalse(activeWinterTheme(restored.winterThemeYear, season, setOf(2025)))
        assertFalse(activeWinterTheme(restored.winterThemeYear, winterSeasonYear(LocalDay(2027, 3, 1)), setOf(2026)))
        assertFalse(activeWinterTheme(restored.winterThemeYear, winterSeasonYear(LocalDay(2027, 12, 1)), setOf(2026, 2027)))
        assertEquals(ThemeMode.Dawn, restored.themeMode)
        assertNull(SettingsPreferences.decode(SettingsPreferences.encode(restored.copy(winterThemeYear = null),
            SettingsPreferences.encode(restored))).winterThemeYear)
    }

    @Test fun malFiltersUseRussianLabelsAndSeparateThemesFromGenresAndDemographics() {
        val cast = MalTag(50, "Adult Cast").toFilter()
        assertEquals("Взрослые герои", cast.title)
        assertTrue(cast.isTheme)
        assertEquals("Антропоморфные персонажи", MalTag(51, "Anthropomorphic").toFilter().title)
        assertFalse(MalTag(41, "Suspense").toFilter().isDemographic)
        assertFalse(MalTag(41, "Suspense").toFilter().isTheme)
        assertTrue(MalTag(15, "Kids").toFilter().isDemographic)
    }
}
