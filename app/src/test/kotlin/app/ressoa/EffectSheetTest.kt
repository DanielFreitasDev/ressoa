package app.ressoa

import android.app.Application
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsNotEnabled
import androidx.compose.ui.test.assertIsNotSelected
import androidx.compose.ui.test.assertIsSelected
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import app.ressoa.data.AppArea
import app.ressoa.design.RessoaTheme
import app.ressoa.shots.Look
import app.ressoa.shots.Place
import app.ressoa.shots.Shots
import app.ressoa.visual.EffectId
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

// O app inteiro não faz falta aqui, e a abertura dele carrega o motor e o banco.
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class EffectSheetShots {
    @get:Rule
    val shots = Shots(Place.WINDOW)

    @Test
    fun `a musica escolhe`() = shots.take("efeito-automatico", Look.all) {
        EffectSheet(true, AppArea.SONGS, locked = null, playing = EffectId.DUNES, onLock = {}, onDismiss = {})
    }

    @Test
    fun `um efeito travado`() = shots.take("efeito-travado", Look.main + Look.ENGLISH) {
        EffectSheet(true, AppArea.FREQUENCY, locked = EffectId.WATER, playing = EffectId.WATER, onLock = {}, onDismiss = {})
    }
}

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "pt-rBR-w384dp-h832dp")
class EffectSheetTest {
    @get:Rule
    val compose = createComposeRule()

    private var locked by mutableStateOf<EffectId?>(null)

    @Composable
    private fun Sheet() = RessoaTheme {
        EffectSheet(true, AppArea.SONGS, locked, playing = locked ?: EffectId.RIVER, onLock = { locked = it }, onDismiss = {})
    }

    @Test
    fun `tocar em um efeito trava, e o automatico solta`() {
        compose.setContent { Sheet() }
        for (effect in EffectId.entries) {
            compose.onNode(hasContentDescription(effect.pt, substring = true)).performScrollTo().performClick()
            assertEquals(effect, locked)
        }
        compose.onNodeWithText("Automático").performScrollTo().performClick()
        assertEquals(null, locked)
    }

    @Test
    fun `efeito que o aparelho recusa nao se escolhe, e a gaveta diz qual e`() {
        locked = EffectId.WATER
        compose.setContent {
            RessoaTheme {
                EffectSheet(
                    true, AppArea.SONGS, locked, playing = EffectId.PLATE, onLock = { locked = it }, onDismiss = {},
                    refused = setOf(EffectId.FIREWORKS, EffectId.WATER),
                )
            }
        }
        compose.onNode(hasContentDescription("Água.", substring = true)).assertIsNotEnabled().assertIsNotSelected()
        compose.onNode(hasContentDescription("Placa.", substring = true)).assertIsSelected()
        compose.onNodeWithText("Água, Fogos.", substring = true).assertExists()
    }

    @Test
    fun `desligar o automatico segura o efeito que estava em cena`() {
        compose.setContent { Sheet() }
        compose.onNodeWithText("Automático").performClick()
        assertEquals(EffectId.RIVER, locked)
    }
}
