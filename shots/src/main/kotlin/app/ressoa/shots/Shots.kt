package app.ressoa.shots

import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.MainTestClock
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.test.core.app.ActivityScenario
import app.ressoa.design.Ressoa
import app.ressoa.design.RessoaTheme
import app.ressoa.design.ThemeChoice
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureScreenRoboImage
import org.junit.rules.TestRule
import org.junit.runner.Description
import org.junit.runners.model.Statement
import org.robolectric.RuntimeEnvironment
import org.robolectric.shadows.ShadowLooper

/** Um jeito de ver a tela: tamanho em dp, tema, letra e idioma. */
enum class Look(val label: String, val width: Int, val height: Int, val dark: Boolean, val font: Float = 1f, val english: Boolean = false) {
    DARK("escuro", 384, 832, true),
    LIGHT("claro", 384, 832, false),
    BIG_TEXT("letra-200", 384, 832, true, font = 2f),
    BIG_TEXT_LIGHT("letra-200-claro", 384, 832, false, font = 2f),
    LANDSCAPE("deitado", 832, 384, true),
    LANDSCAPE_LIGHT("deitado-claro", 832, 384, false),
    LANDSCAPE_BIG_TEXT("deitado-letra-200", 832, 384, true, font = 2f),
    LANDSCAPE_BIG_TEXT_LIGHT("deitado-letra-200-claro", 832, 384, false, font = 2f),
    TABLET("tablet", 1280, 800, false),
    ENGLISH("ingles", 384, 832, false, english = true),

    // Tela dividida com outro app ou janela solta no DeX: o que sobra para a área, já sem as barras.
    SPLIT_SMALL("dividida-300x267", 300, 267, true),
    SPLIT_TINY("dividida-300x198", 300, 198, true),
    SPLIT_SQUARE("dividida-384x400", 384, 400, false),
    SPLIT_WIDE("dividida-600x384", 600, 384, true),
    ;

    internal val qualifiers: String
        get() = listOf(
            if (english) "en-rUS" else "pt-rBR", "w${width}dp", "h${height}dp", if (width > height) "land" else "port",
            if (dark) "night" else "notnight", "hdpi",
        ).joinToString("-")

    companion object {
        /** Todas as combinações de tema, posição e letra que a seção 12 do pedido cobra, mais tablet e inglês. Para a abertura da tela. */
        val all = listOf(
            DARK, LIGHT, BIG_TEXT, BIG_TEXT_LIGHT, LANDSCAPE, LANDSCAPE_LIGHT, LANDSCAPE_BIG_TEXT, LANDSCAPE_BIG_TEXT_LIGHT,
            TABLET, ENGLISH,
        )

        /** Os jeitos em que mais aparece defeito. Para os outros estados da tela. */
        val main = listOf(DARK, LIGHT, BIG_TEXT, LANDSCAPE)

        /** Metade da tela ou menos. */
        val split = listOf(SPLIT_SMALL, SPLIT_TINY, SPLIT_SQUARE, SPLIT_WIDE)
    }
}

/**
 * Regra de teste que abre um pedaço de interface em vários jeitos de ver e guarda um PNG de cada, em `src/test/capturas`.
 *
 * Sem opções, compara com o PNG guardado e falha se mudou. Com `-Pcapturas=gravar`, grava por cima.
 */
class Shots : TestRule {
    private val compose = createEmptyComposeRule()

    override fun apply(base: Statement, description: Description): Statement = compose.apply(base, description)

    /** [act] mexe na tela antes da foto (toques, texto), e depois dele a tela tem [settle] milissegundos para se acomodar. */
    fun take(
        name: String, looks: List<Look> = Look.main, settle: Long = 900, act: ComposeTestRule.() -> Unit = {},
        content: @Composable () -> Unit,
    ) {
        for (look in looks) shoot("$name-${look.label}", look, look.dark, look.font, settle, act, content)
    }

    /** Os quatro tamanhos de janela, cada um também no outro tema e com a letra a 200%. */
    fun split(name: String, act: ComposeTestRule.() -> Unit = {}, content: @Composable () -> Unit) {
        take("dividida-$name", Look.split, act = act, content = content)
        for (look in Look.split) shoot("dividida-$name-outro-tema-${look.label}", look, !look.dark, look.font, act = act, content = content)
        for (look in Look.split) shoot("dividida-$name-letra-200-${look.label}", look, look.dark, font = 2f, act = act, content = content)
    }

    /** O relógio das animações é parado e só anda com [pass], porque uma tela com som tocando nunca fica ociosa. */
    @OptIn(ExperimentalRoborazziApi::class)
    private fun shoot(
        file: String, look: Look, dark: Boolean, font: Float, settle: Long = 900, act: ComposeTestRule.() -> Unit,
        content: @Composable () -> Unit,
    ) {
        RuntimeEnvironment.setQualifiers("+" + look.qualifiers)
        RuntimeEnvironment.setFontScale(font)
        val clock = compose.mainClock
        clock.autoAdvance = false
        ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.setContent {
                    RessoaTheme(if (dark) ThemeChoice.DARK else ThemeChoice.LIGHT) {
                        Box(Modifier.fillMaxSize().background(Ressoa.material.plate)) { content() }
                    }
                }
            }
            clock.pass(settle)
            compose.act()
            clock.pass(settle)
            captureScreenRoboImage("src/test/capturas/$file.png", RoborazziOptions(compareOptions = tolerant))
            check(cutKeys().isEmpty()) { "$file: a palavra não cabe na tecla: ${cutKeys()}" }
        }
    }

    /** As teclas com a palavra cortada. A foto mostra, mas só a quem olha cada uma com calma. */
    private fun cutKeys(): List<String> = compose
        .onAllNodes(hasClickAction() and SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), useUnmergedTree = true)
        .fetchSemanticsNodes().mapNotNull { node ->
            val drawn = ArrayList<TextLayoutResult>()
            node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(drawn)
            drawn.firstOrNull { it.isLineEllipsized(it.lineCount - 1) }?.layoutInput?.text?.text
        }

    private companion object {
        /** Tolera o serrilhado de uma letra; não tolera um botão fora do lugar. */
        val tolerant = RoborazziOptions.CompareOptions(changeThreshold = 0.004f)
    }
}

/**
 * O tempo passa quadro a quadro, com a fila da tela em dia em cada um. Avançar de uma vez deixa a mudança que o teste acabou de fazer
 * chegar em um quadro qualquer, e a foto de algo que se mexe sai diferente a cada vez.
 */
fun MainTestClock.pass(millis: Long) {
    val end = currentTime + millis
    do {
        Snapshot.sendApplyNotifications()
        ShadowLooper.idleMainLooper()
        advanceTimeByFrame()
    } while (currentTime < end)
}
