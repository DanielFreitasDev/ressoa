package app.ressoa.shots

import android.view.inspector.WindowInspector
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.material3.LocalRippleConfiguration
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.snapshots.Snapshot
import androidx.compose.ui.Modifier
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.semantics.SemanticsProperties
import androidx.compose.ui.semantics.getOrNull
import androidx.compose.ui.test.MainTestClock
import androidx.compose.ui.test.SemanticsMatcher
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.junit4.ComposeTestRule
import androidx.compose.ui.test.junit4.v2.createEmptyComposeRule
import androidx.compose.ui.text.TextLayoutResult
import androidx.compose.ui.unit.dp
import androidx.test.core.app.ActivityScenario
import app.ressoa.design.LocalSheetHeader
import app.ressoa.design.R
import app.ressoa.design.Ressoa
import app.ressoa.design.RessoaTheme
import app.ressoa.design.ShellSizes
import app.ressoa.design.ThemeChoice
import app.ressoa.design.isWide
import com.github.takahirom.roborazzi.ExperimentalRoborazziApi
import com.github.takahirom.roborazzi.RoborazziOptions
import com.github.takahirom.roborazzi.captureScreenRoboImage
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.job
import org.junit.rules.TestRule
import org.junit.runner.Description
import org.junit.runners.model.Statement
import org.robolectric.RuntimeEnvironment
import org.robolectric.shadows.ShadowLooper
import org.robolectric.util.ReflectionHelpers.callInstanceMethod
import java.io.File
import java.util.concurrent.TimeUnit

/** Onde a tela aparece no app montado, e com isso quanto da janela é dela. */
enum class Place {
    /** A janela toda, até atrás das barras do Android: Brincar e as folhas que se abrem por cima de tudo. */
    WINDOW,

    /** Uma tela aberta por cima das áreas. */
    SCREEN,

    /** Uma das quatro áreas, entre o alto do app e a barra das áreas. */
    AREA,
}

/** Um jeito de ver a tela: tamanho do aparelho em dp, tema, letra e idioma. */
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

    internal fun qualifiers(place: Place): String {
        val (w, h) = room(place)
        return listOf(
            if (english) "en-rUS" else "pt-rBR", "w${w}dp", "h${h}dp", if (w > h) "land" else "port",
            if (dark) "night" else "notnight", "hdpi",
        ).joinToString("-")
    }

    /** O pedaço da janela que sobra para a tela. Na janela inteira, a foto mostraria uma folga que a pessoa não tem. */
    private fun room(place: Place): Pair<Int, Int> {
        if (place == Place.WINDOW || this in split) return width to height
        val under = height - ANDROID_BARS
        if (place == Place.SCREEN) return width to under
        val rest = under - ShellSizes.top.value.toInt()
        return if (isWide(width.dp, under.dp)) Pair(width - ShellSizes.side.value.toInt(), rest)
        else Pair(width, rest - ShellSizes.bottom.value.toInt())
    }

    companion object {
        /** A barra do relógio e a dos gestos. */
        private const val ANDROID_BARS = 24 + 24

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
 *
 * @param place onde a tela mora no app: a foto sai do tamanho que ela tem de verdade.
 */
class Shots(private val place: Place = Place.SCREEN) : TestRule {
    private val compose = createEmptyComposeRule()

    /** As tarefas da tela aberta. */
    private var work: Job? = null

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
    @OptIn(ExperimentalRoborazziApi::class, ExperimentalCoroutinesApi::class)
    private fun shoot(
        file: String, look: Look, dark: Boolean, font: Float, settle: Long = 900, act: ComposeTestRule.() -> Unit,
        content: @Composable () -> Unit,
    ) {
        RuntimeEnvironment.setQualifiers("+" + look.qualifiers(place))
        RuntimeEnvironment.setFontScale(font)
        val clock = compose.mainClock
        clock.autoAdvance = false
        ActivityScenario.launch(ComponentActivity::class.java).use { scenario ->
            scenario.onActivity { activity ->
                activity.setContent {
                    work = rememberCoroutineScope().coroutineContext.job.parent
                    RessoaTheme(if (dark) ThemeChoice.DARK else ThemeChoice.LIGHT) {
                        // A onda do toque corre na thread de desenho, no relógio de verdade: cada foto a pegaria em um ponto.
                        CompositionLocalProvider(
                            LocalRippleConfiguration provides null,
                            LocalSheetHeader provides if (place == Place.AREA) 0.dp else LocalSheetHeader.current,
                        ) {
                            Box(Modifier.fillMaxSize().background(Ressoa.material.plate)) { content() }
                        }
                    }
                }
            }
            pass(settle)
            compose.act()
            pass(settle)
            paintNow()
            captureScreenRoboImage("src/test/capturas/$file.png", RoborazziOptions(compareOptions = tolerant))
            check(cutKeys().isEmpty()) { "$file: a palavra não cabe na tecla: ${cutKeys()}" }
            check(thinKeys().isEmpty()) { "$file: baixas demais para o dedo: ${thinKeys()}" }
            // A foto não mostra o que o leitor de tela diz, e quem fez a tela não ouve.
            val wrong = compose.readAloud(File("build/leitura/$file.txt"))
            check(wrong.isEmpty()) { "$file: o leitor de tela diria errado: $wrong" }
        }
    }

    /** A cada quadro, espera o que a tela foi buscar em outra thread: um desenho, um texto do disco. */
    private fun pass(millis: Long) {
        val clock = compose.mainClock
        val end = clock.currentTime + millis
        val limit = System.nanoTime() + 60_000_000_000
        while (clock.currentTime < end) {
            clock.pass(FRAME_MS)
            while (work?.isBusyOn(Dispatchers.Default, Dispatchers.IO) == true) {
                check(System.nanoTime() < limit) { "a tela não terminou o que fazia em outra thread" }
                Thread.sleep(1)
                ShadowLooper.idleMainLooper()
            }
        }
    }

    /**
     * Pinta o que as janelas têm agora. A thread de desenho do Android pula um quadro pedido menos de 2 ms depois do anterior e o pinta
     * 16 ms mais tarde, no relógio de verdade. Aqui os quadros nascem quase juntos, e um teste rápido fotografava antes disso: a foto saía
     * com o quadro velho, ou toda branca.
     */
    private fun paintNow() {
        val renderers = WindowInspector.getGlobalWindowViews().map { window ->
            window.invalidate()
            callInstanceMethod<Any>(window, "getThreadedRenderer")
        }
        renderers.forEach { callInstanceMethod<Any?>(it, "forceDrawNextFrame") }
        ShadowLooper.idleMainLooper()
        renderers.forEach { callInstanceMethod<Any?>(it, "fence") }
    }

    /** As teclas com a palavra cortada. A foto mostra, mas só a quem olha cada uma com calma. */
    private fun cutKeys(): List<String> = compose
        .onAllNodes(hasClickAction() and SemanticsMatcher.keyIsDefined(SemanticsActions.GetTextLayoutResult), useUnmergedTree = true)
        .fetchSemanticsNodes().mapNotNull { node ->
            val drawn = ArrayList<TextLayoutResult>()
            node.config[SemanticsActions.GetTextLayoutResult].action?.invoke(drawn)
            drawn.firstOrNull { it.isLineEllipsized(it.lineCount - 1) }?.layoutInput?.text?.text
        }

    /**
     * O que se toca e a falta de altura espremeu, ou tirou da tela. Uma tecla de 12 dp já passou por aqui, com a palavra inteira
     * dentro.
     */
    private fun thinKeys(): List<String> {
        // O palco também se toca, e em uma janela pequena quase some de propósito.
        val stage = hasContentDescription(RuntimeEnvironment.getApplication().getString(R.string.stage_area))
        val touched = hasClickAction() or SemanticsMatcher.keyIsDefined(SemanticsActions.SetProgress)
        return compose.onAllNodes(touched and !stage, useUnmergedTree = true).fetchSemanticsNodes().mapNotNull {
            val height = it.size.height / it.layoutInfo.density.density
            val name = it.config.getOrNull(SemanticsProperties.ContentDescription) ?: it.config.getOrNull(SemanticsProperties.Text)
            if (height < LEAST_TOUCH) "$name, %.0f dp".format(height) else null
        }
    }

    private companion object {
        /** A menor altura, em dp, de algo que se toca: a das regras de acessibilidade da web (WCAG 2.2, critério 2.5.8). */
        const val LEAST_TOUCH = 23.9f

        /** Tolera o serrilhado de uma letra; não tolera um botão fora do lugar. */
        val tolerant = RoborazziOptions.CompareOptions(changeThreshold = 0.004f)
    }
}

/**
 * O tempo passa quadro a quadro, com a fila da tela em dia em cada um. Avançar de uma vez deixa a mudança que o teste acabou de fazer
 * chegar em um quadro qualquer, e a foto de algo que se mexe sai diferente a cada vez. O relógio do Android anda junto: é por ele que uma
 * nota de prova termina.
 */
fun MainTestClock.pass(millis: Long) {
    val end = currentTime + millis
    do {
        Snapshot.sendApplyNotifications()
        ShadowLooper.idleMainLooper(FRAME_MS, TimeUnit.MILLISECONDS)
        advanceTimeByFrame()
    } while (currentTime < end)
}

/** O passo do `advanceTimeByFrame`. */
private const val FRAME_MS = 16L
