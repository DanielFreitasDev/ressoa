package app.ressoa

import android.app.Application
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.v2.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import app.ressoa.design.RessoaTheme
import app.ressoa.shots.Look
import app.ressoa.shots.Place
import app.ressoa.shots.Shots
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import kotlin.test.assertEquals

// O app inteiro não faz falta aqui, e a abertura dele carrega o motor e o banco.
@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class)
class KidsSheetShots {
    @get:Rule
    val shots = Shots(Place.WINDOW)

    @Test
    fun `antes da primeira vez`() = shots.take("brincar-antes", Look.all) { KidsSheet(true, onStart = {}, onDismiss = {}) }
}

@RunWith(RobolectricTestRunner::class)
@Config(application = Application::class, qualifiers = "pt-rBR-w384dp-h832dp")
class KidsSheetTest {
    @get:Rule
    val compose = createComposeRule()

    private var asking by mutableStateOf(true)
    private var started = 0

    private fun open() = compose.setContent {
        RessoaTheme { KidsSheet(asking, onStart = { started++ }, onDismiss = { asking = false }) }
    }

    @Test
    fun `comecar entra em Brincar`() {
        open()
        compose.onNodeWithText("Começar").performClick()
        assertEquals(1, started)
    }

    @Test
    fun `fechar a gaveta nao entra nem conta como lida`() {
        open()
        compose.onNode(hasContentDescription("Fechar") and hasClickAction()).performClick()
        compose.waitForIdle()
        assertEquals(false, asking)
        assertEquals(0, started)
        compose.onNodeWithText("Começar").assertDoesNotExist()
    }
}
