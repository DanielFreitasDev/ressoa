package app.ressoa.feature.settings

import android.app.Application
import android.content.ClipboardManager
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import androidx.activity.ComponentActivity
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.ui.Modifier
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasScrollToNodeAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.v2.createAndroidComposeRule
import androidx.compose.ui.test.onAllNodesWithContentDescription
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollToNode
import androidx.test.core.app.ApplicationProvider
import app.ressoa.design.RessoaTheme
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.Shadows.shadowOf
import org.robolectric.annotation.Config
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
@Config(qualifiers = "pt-rBR-w384dp-h832dp-hdpi")
class CreditsTest {
    @get:Rule
    val compose = createAndroidComposeRule<ComponentActivity>()

    private val app = ApplicationProvider.getApplicationContext<Application>()
    private val credits = readCredits()
    private val first = credits.recordings.first()
    private var left = false

    private fun open() = compose.setContent { RessoaTheme { CreditsContent(credits, { left = true }, Modifier.fillMaxSize()) } }

    private fun scrollTo(text: String) = compose.onNode(hasScrollToNodeAction()).performScrollToNode(hasText(text))

    @Test
    fun `cada licenca citada tem o texto completo dentro do app`() {
        val cited = (credits.recordings.mapNotNull { it.license } + credits.libraries.map { it.license } + credits.font.license).toSet()
        assertEquals(cited, credits.licenses.map { it.id }.toSet())
        cited.forEach { id ->
            val text = app.assets.open(Credits.licensePath(id)).bufferedReader().use { it.readText() }
            assertTrue(licenseParagraphs(text).sumOf { it.length } > 400, id)
        }
    }

    @Test
    fun `em ingles nenhum instrumento fica em portugues`() {
        val words = Regex("""\b(de|do|da|e|com|por|notas|sem)\b""")
        val shown = credits.recordings.flatMap { r -> r.sounds.map { it.name.en } + listOfNotNull(r.house?.en, r.terms?.en) } +
            credits.references.map { it.use.en }
        assertEquals(emptyList(), shown.filter { words.containsMatchIn(it) })
    }

    @Test
    fun `os paragrafos da licenca perdem so as quebras de terminal`() =
        assertEquals(
            listOf("um dois", "* três quatro", "* cinco"),
            licenseParagraphs("  um\n  dois\n\n=====\n\n * três\nquatro\n * cinco\n"),
        )

    @Test
    fun `a licenca abre por cima da lista e o voltar a fecha`() {
        open()
        compose.onAllNodesWithText(credits.license(first.license!!).name).onFirst().performClick()
        compose.waitUntil { compose.onAllNodesWithText(first.names.first()).fetchSemanticsNodes().isEmpty() }
        compose.runOnUiThread { compose.activity.onBackPressedDispatcher.onBackPressed() }
        compose.onNodeWithText(first.names.first()).assertIsDisplayed()
        assertFalse(left)
    }

    @Test
    fun `a biblioteca mostra as pecas e as versoes que entram no app`() {
        open()
        val library = credits.libraries.last()
        scrollTo(library.name)
        compose.onNodeWithText(library.name).performClick()
        compose.waitUntil { compose.onAllNodesWithText(library.parts.first()).fetchSemanticsNodes().isNotEmpty() }
    }

    @Test
    fun `a lista inteira de acervos abre, e a linha mostra o endereco`() {
        open()
        val more = "Ver os ${credits.scores.size} acervos"
        scrollTo(more)
        compose.onNodeWithText(more).performClick()
        val last = credits.scores.last()
        scrollTo(last.name.pt)
        compose.onNodeWithText(last.name.pt).performClick()
        compose.onNodeWithText(shortAddress(last.url)).assertExists()
    }

    @Test
    fun `o endereco vai para o navegador do celular`() {
        shadowOf(app.packageManager).apply {
            val web = IntentFilter(Intent.ACTION_VIEW).apply {
                addDataScheme("https")
                addCategory(Intent.CATEGORY_DEFAULT)
            }
            val browser = ComponentName("navegador", "navegador.Tela")
            addActivityIfNotPresent(browser)
            addIntentFilterForActivity(browser, web)
        }
        open()
        compose.onNodeWithText(shortAddress(first.url)).performClick()
        val sent = shadowOf(app).nextStartedActivity
        assertEquals(Intent.ACTION_VIEW to first.url, sent.action to sent.dataString)
    }

    @Test
    fun `sem navegador, o endereco e copiado`() {
        shadowOf(app).checkActivities(true)
        open()
        compose.onNodeWithText(shortAddress(first.url)).performClick()
        assertEquals(first.url, copied())
    }

    @Test
    fun `o botao copia o endereco inteiro`() {
        open()
        compose.onAllNodesWithContentDescription("Copiar o endereço").onFirst().performClick()
        assertEquals(first.url, copied())
    }

    private fun copied() = (app.getSystemService(Context.CLIPBOARD_SERVICE) as ClipboardManager).primaryClip?.getItemAt(0)?.text?.toString()
}
