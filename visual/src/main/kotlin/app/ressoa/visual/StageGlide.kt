package app.ressoa.visual

import kotlin.math.abs
import kotlin.math.exp

/**
 * Leva o desenho de uma área livre a outra. Trocada em um quadro só, a figura inteira pularia.
 *
 * Só desliza quando a tela troca de área. Uma gaveta que sobe também muda a parte livre, mas ali o desenho anda colado na borda dela.
 */
class StageGlide {
    /** A parte livre de agora, em pixels, na ordem de [StageSettings.focus]. */
    val aim = FloatArray(4)
    private var place: Any? = null
    private val away = FloatArray(4)
    private val speed = FloatArray(4)

    /**
     * Escreve em [focus] onde o desenho fica depois de mais [delta] segundos. [place] é a área da tela aberta, sem contar a gaveta. Com
     * [jump] ele vai de uma vez: para quem pediu menos movimento, a tela inteira deslizando incomoda mais do que um corte.
     */
    fun follow(focus: FloatArray, place: Any?, delta: Float, jump: Boolean) {
        if (place != this.place) {
            for (i in away.indices) away[i] = if (this.place == null || jump) 0f else focus[i] - aim[i]
            if (this.place == null || jump) speed.fill(0f)
            this.place = place
        }
        val left = exp(-PACE * delta)
        for (i in away.indices) {
            val push = (speed[i] + PACE * away[i]) * delta
            away[i] = (away[i] + push) * left
            speed[i] = (speed[i] - PACE * push) * left
            if (abs(away[i]) < 0.5f && abs(speed[i]) < 20f) {
                away[i] = 0f
                speed[i] = 0f
            }
            focus[i] = aim[i] + away[i]
        }
    }

    /** Outra tela cobriu o palco, ou a janela mudou de tamanho: na volta não há de onde deslizar. */
    fun forget() {
        place = null
    }

    private companion object {
        /** A pressa da mola, que chega sem passar do ponto: em três décimos de segundo faltam 5% do caminho. */
        const val PACE = 16f
    }
}
