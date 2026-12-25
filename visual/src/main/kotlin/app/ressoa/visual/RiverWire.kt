package app.ressoa.visual

import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min

/** Onde o fio do Rio está esticado, em pixels. Ele só atravessa o que está livre: um painel ao lado faz com que ele acabe antes. */
internal class RiverWire {
    var from = 0f
        private set
    var to = 0f
        private set
    var y = 0f
        private set

    /** A que altura da área livre ele fica, de 0 a 1. */
    private var depth = 0f

    /** Leva o fio à altura [wanted] da área livre, de 0 a 1. Com [jump], ele já aparece lá. */
    fun stretch(space: StageSpace, settings: StageSettings, wanted: Float, delta: Float, jump: Boolean) {
        depth += (wanted - depth) * if (jump) 1f else 1f - exp(-delta / 0.3f)
        // O palco já desliza de uma tela a outra. Com mais uma demora aqui, o fio passava por cima dos controles que voltavam.
        y = space.top + (space.bottom - space.top) * depth
        var left = 0f
        var right = space.width.toFloat()
        for (i in 0 until settings.coveredCount) {
            val area = settings.covered[i]
            if (y < area[1] || y > area[3]) continue
            if (area[2] <= space.centerX) left = max(left, area[2]) else if (area[0] >= space.centerX) right = min(right, area[0])
        }
        // O texto que chega o empurra. O que sai dá lugar, e ele se estica até a borda nova.
        val ease = if (jump || settings.reduced) 1f else 1f - exp(-delta / 0.08f)
        from = max(left, from + (left - from) * ease)
        to = min(right, to + (right - to) * ease)
    }
}
