package app.ressoa.benchmark

import android.view.accessibility.AccessibilityNodeInfo
import androidx.test.platform.app.InstrumentationRegistry
import androidx.test.uiautomator.StaleObjectException
import androidx.test.uiautomator.UiAutomatorTestScope
import androidx.test.uiautomator.textAsString

const val APP = "io.github.danielfreitasdev.ressoa"

/** O que a pessoa mais faz no app. O mesmo caminho grava o Baseline Profile e mede a fluidez. */
enum class Path(val steps: UiAutomatorTestScope.() -> Unit) {
    TONE({
        tap("Frequência")
        tap("Tocar")
        tap("Uma oitava acima")
        tap("Quadrada")
        tap("Brincadeiras")
        look(1_500)
        tap("Onda")
        tap("Parar")
    }),
    NOTES({
        tap("Notas")
        tap("Teclado")
        for (key in listOf("Dó4", "Mi4", "Sol4")) tap(key)
        tap("Grade")
        tap("Bateria")
        for (piece in listOf("Bumbo", "Caixa", "Bumbo", "Caixa")) tap(piece)
        tap("Teremim")
        look(1_000)
        tap("Teclado")
    }),
    SONGS({
        tap("Músicas")
        tap("Brasil")
        tap("Clássicos")
        tap("Für Elise")
        look(3_000)
        tap("Camadas")
        tap("Andamento")
        tap("Roupagem")
        look(2_000)
        tap("Pausar")
        tap("Lista")
    }),
    COMPOSE({
        tap("Criar")
        tap("Camadas")
        tap("Minhas músicas")
        tap("Compor")
        look(3_000)
    }),
}

/** O app em português, qualquer que seja a língua do aparelho: os caminhos acham as peças pelo nome. */
fun UiAutomatorTestScope.speakPortuguese() {
    device.executeShellCommand("cmd locale set-app-locales $APP --locales pt-BR")
}

/**
 * Toca na peça com esse nome, escrito na tela ou dito pelo leitor de tela. A ferramenta guarda uma cópia da tela e, logo depois de
 * uma troca de aba, pode achar nela uma peça que já saiu: aí joga a cópia fora e procura de novo.
 */
fun UiAutomatorTestScope.tap(name: String) {
    try {
        onElement { named(name) }.click()
    } catch (_: StaleObjectException) {
        InstrumentationRegistry.getInstrumentation().uiAutomation.clearCache()
        onElement { named(name) }.click()
    }
}

fun AccessibilityNodeInfo.named(name: String) = textAsString() == name || contentDescription?.toString() == name

/** Deixa a música e o efeito andarem. */
fun look(millis: Long) = Thread.sleep(millis)
