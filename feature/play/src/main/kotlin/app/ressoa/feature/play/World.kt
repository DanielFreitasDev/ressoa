package app.ressoa.feature.play

import androidx.compose.ui.graphics.drawscope.DrawScope
import app.ressoa.visual.StageTheme
import kotlin.math.min

/** Algo que o leitor de tela consegue achar e tocar. */
internal class Spot(val label: Int, val x: Float, val y: Float, val radius: Float, val number: Int = 0, val tap: () -> Unit)

/**
 * Uma cena da área da criança: o que cada dedo faz soar e a matéria que responde. Não conhece Compose além do desenho, então os
 * testes a movem direto, com o relógio que quiserem.
 *
 * Todas as medidas chegam em pixels. [ceiling] é onde o arco de figuras termina: abaixo dele nada fica escondido.
 */
internal abstract class World(protected val sound: KidSound, val voices: VoiceSet, seed: Int) {
    protected val dice = Dice(seed)
    protected var width = 0f
    protected var height = 0f
    protected var ceiling = 0f
    protected var dp = 1f
    var ink = Ink(StageTheme.DARK)
        private set

    /** Quanto desenhar, de 0 a 1: cai com "Reduzir efeitos" e quando os quadros atrasam. */
    var quality = 1f
    var reduced = false

    /** Mais larga que alta: as figuras se arrumam em fila. */
    protected val wide: Boolean get() = width > height

    /** Quanto as figuras crescem em uma tela maior que a de um celular. */
    protected val spread: Float get() = (min(width, height) / (384 * dp)).coerceIn(1f, 1.5f)

    /** O raio de um grão. No claro ele é um pouco maior, porque limalha escura em metal claro parece mais fina. */
    protected val speck: Float get() = (if (ink.dark) 0.95f else 1.05f) * dp

    fun paint(theme: StageTheme) {
        if (ink.theme != theme) ink = Ink(theme)
    }

    fun resize(width: Float, height: Float, ceiling: Float, dp: Float) {
        if (width == this.width && height == this.height && ceiling == this.ceiling && dp == this.dp) return
        this.width = width
        this.height = height
        this.ceiling = ceiling
        this.dp = dp
        layout()
        arrangement++
    }

    /** Muda sempre que as peças trocam de lugar. */
    var arrangement = 0
        protected set

    /** A cena abriu. */
    fun enter() {
        sound.tune(voices)
        greet()
    }

    protected abstract fun layout()

    /** Um primeiro som, para mostrar o que a cena faz. */
    abstract fun greet()
    abstract fun down(finger: Int, x: Float, y: Float)
    abstract fun move(finger: Int, x: Float, y: Float)
    abstract fun up(finger: Int)

    /** Avança [dt] segundos. Falso quando a areia assentou e nada mais se move. */
    abstract fun step(dt: Float): Boolean

    /** O que fica atrás dos grãos, em traços. */
    open fun backdrop(scope: DrawScope) = Unit

    abstract fun fill(mesh: GrainMesh)

    /** O que se desenha por cima dos grãos. */
    open fun front(scope: DrawScope) = Unit

    open val spots: List<Spot> get() = emptyList()

    /** Quantos grãos usar de [full]. */
    protected fun some(full: Int): Int = (full * quality * if (reduced) 0.5f else 1f).toInt()
}

/** Dedos que tocam ao mesmo tempo. */
internal const val FINGERS = 10

/** A nota da escada para uma posição de 0 (grave) a 1 (agudo). */
internal fun List<Int>.rung(t: Float): Int = this[(t.coerceIn(0f, 1f) * (size - 0.001f)).toInt()]
