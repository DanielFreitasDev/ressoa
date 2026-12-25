package app.ressoa.visual

import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.min
import kotlin.math.sin

/**
 * A virada de um instrumento que acompanha o lado comprido da área livre. Quando ela muda de feitio, ele gira um quarto de volta até o
 * lugar novo, em vez de trocar de lado em um quadro, e encolhe no caminho o bastante para não passar por cima dos textos.
 */
internal class QuarterTurn {
    /** Verdade quando o instrumento está deitado, ou a caminho disso. */
    var lying = true
        private set

    /** O giro que ainda falta, com o encolhimento: o ponto (x, y) aparece em (x · [cos] − y · [sin], x · [sin] + y · [cos]). */
    var cos = 1f
        private set
    var sin = 0f
        private set

    /** De 0, quando ele acaba de virar, a 1, no lugar. */
    val done: Float get() = 1f - min(1f, abs(angle) / QUARTER)

    private var angle = 0f
    private var speed = 0f

    /** Com [jump], ele já aparece no lugar. */
    fun follow(space: StageSpace, delta: Float, jump: Boolean) {
        val wide = space.right - space.left
        val tall = space.bottom - space.top
        val turned = lying != wide >= tall
        lying = wide >= tall
        val rush = speed + PACE * angle
        val rest = exp(-PACE * delta)
        angle = (angle + rush * delta) * rest
        speed = (speed - PACE * rush * delta) * rest
        if (turned) angle += if (lying) QUARTER else -QUARTER
        if (jump || abs(angle) < SETTLED && abs(speed) < SETTLED) {
            angle = 0f
            speed = 0f
        }
        val along = abs(cos(angle))
        val aside = abs(sin(angle))
        // Onde não há texto, a ponta pode sair da tela.
        val openSides = space.left <= EDGE && space.right >= space.width - EDGE
        val openEnds = space.top <= EDGE && space.bottom >= space.height - EDGE
        val size = min(
            if (openSides) 1f else wide / (wide * along + tall * aside),
            if (openEnds) 1f else tall / (tall * along + wide * aside),
        )
        cos = cos(angle) * size
        sin = sin(angle) * size
    }

    private companion object {
        const val QUARTER = (PI / 2).toFloat()

        /** A mesma pressa com que o palco desliza na troca de tela. */
        const val PACE = StageGlide.PACE
        const val SETTLED = 1e-4f
        const val EDGE = 2f
    }
}
