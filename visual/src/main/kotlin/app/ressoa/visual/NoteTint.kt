package app.ressoa.visual

import kotlin.math.abs
import kotlin.math.max

/**
 * A cor de uma porção de areia que passa de uma nota a outra. Cada grão troca no próprio instante, de uma vez: durante a passagem as duas
 * cores convivem grão a grão, e nenhuma terceira aparece. Andar pelo círculo das notas mostraria notas que não soam, e misturar as duas
 * na areia inteira daria cinza, que aqui é silêncio. Sorteados ao acaso, rosa e verde vistos de longe também dariam cinza: a cor nova
 * entra varrendo o palco, e os grãos só se misturam na frente dela.
 *
 * Com notas rápidas há mais de uma troca ao mesmo tempo: as [LAYERS] últimas cores ficam em camadas, da mais velha para a mais nova.
 */
internal class NoteTint {
    private val colors = Array(LAYERS) { LinearColor(1f, 1f, 1f) }

    /** Parte dos grãos, de 0 a 1, que já trocou para a camada. A primeira é o chão: todos já passaram por ela. */
    private val shares = FloatArray(LAYERS)
    private var count = 0

    /** As cores de agora misturadas, para a luz que cai na placa inteira. */
    var color = colors[0]
        private set

    /** Vai para [target]; uma troca inteira leva [seconds]. A primeira cor chega inteira. */
    fun follow(target: LinearColor, dt: Float, seconds: Float = CHANGE) {
        for (k in 1 until count) shares[k] += dt / seconds
        var done = 0
        for (k in 1 until count) if (shares[k] >= 1f) done = k
        drop(done)
        if (count == 0) {
            push(target)
        } else if (target != colors[count - 1]) {
            // Um dedo arrastando a frequência muda a cor aos poucos: a mesma camada acompanha, em vez de abrir uma por quadro.
            // E a altura que escorrega de uma nota a outra passa depressa pelas do meio: até um grão trocar, a cor ainda pode mudar.
            if (near(target, colors[count - 1]) || count > 1 && shares[count - 1] <= 0f) {
                colors[count - 1] = target
            } else {
                if (count == LAYERS) drop(1)
                push(target)
            }
        }
        shares[0] = 1f
        color = colors[0]
        for (k in 1 until count) color = color.mix(colors[k], max(0f, shares[k]))
    }

    private fun drop(old: Int) {
        for (k in old until count) {
            colors[k - old] = colors[k]
            shares[k - old] = shares[k]
        }
        count -= old
    }

    private fun push(target: LinearColor) {
        colors[count] = target
        shares[count++] = WAIT
    }

    private fun near(a: LinearColor, b: LinearColor): Boolean {
        val (la, ca, ha) = Oklch.fromLinear(a)
        val (lb, cb, hb) = Oklch.fromLinear(b)
        val turn = abs(((ha - hb) % 360 + 540) % 360 - 180)
        return abs(la - lb) < 0.05 && abs(ca - cb) < 0.05 && turn < SLIDE
    }

    /** A cor do grão que troca no instante [turn], de 0 a 1. É a mesma conta de `noteOf`, no shader. */
    fun of(turn: Float): LinearColor {
        var c = colors[0]
        for (k in 1 until count) if (turn < shares[k]) c = colors[k]
        return c
    }

    /** Escreve as camadas em [to], quatro números cada: a cor e a parte que já trocou. */
    fun put(to: FloatArray, group: Int) {
        for (k in 0 until LAYERS) {
            val at = (group * LAYERS + k) * 4
            val c = colors[k]
            to[at] = c.r
            to[at + 1] = c.g
            to[at + 2] = c.b
            to[at + 3] = if (k < count) shares[k] else 0f
        }
    }

    companion object {
        const val LAYERS = 4

        /** Uma troca comum, e a do drop, em segundos. */
        const val CHANGE = 0.24f
        const val SLAM = 0.09f

        /** Onde a troca começa: abaixo de zero, é a espera para ver se a nota nova fica. São 36 ms em uma troca comum. */
        const val WAIT = -0.15f

        /** Até quantos graus do círculo das notas a cor escorrega; mais que isso é outra nota. */
        private const val SLIDE = 20.0

        /** A hora em que a nota nova chega a um grão, de 0 a 1. */
        const val TURN = """
float turnAt(float along, float luck) { return min(0.72 * clamp(along, 0.0, 1.0) + 0.28 * luck, 0.999); }
"""

        /** Quem usa declara antes `uniform vec4 uNotes[…]`, com quatro por porção de areia. */
        const val SHADER = TURN + """
vec3 noteOf(int group, float turn) {
  vec3 c = uNotes[group * 4].rgb;
  for (int k = 1; k < 4; ++k) if (turn < uNotes[group * 4 + k].w) c = uNotes[group * 4 + k].rgb;
  return c;
}
"""
    }
}
