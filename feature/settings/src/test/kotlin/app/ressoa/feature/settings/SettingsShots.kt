package app.ressoa.feature.settings

import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import app.ressoa.data.Settings
import app.ressoa.data.ThemeSetting
import app.ressoa.shots.Look
import app.ressoa.shots.Shots
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner

@RunWith(RobolectricTestRunner::class)
class SettingsShots {
    @get:Rule
    val shots = Shots()

    private val links = SettingsLinks(back = {}, speaker = {}, credits = {}, language = {})

    @Test
    fun `lista de ajustes`() = shots.take("ajustes", Look.all) {
        SettingsScreen(Settings(theme = ThemeSetting.DARK), {}, speakers = 2, version = "1.0.0", links, Modifier.fillMaxSize())
    }
}
