package app.ressoa.visual

import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min

/**
 * Leva o palco de uma tela a outra: a figura desliza até a área livre nova, e as áreas com texto entram e saem pela borda da tela em que
 * encostam, como cortinas. Trocadas em um quadro só, a figura pularia, e a cena encheria de uma vez o lugar dos controles.
 *
 * Só desliza quando a tela troca de área. Uma gaveta que sobe também muda a parte livre, mas ali o desenho anda colado na borda dela.
 */
class StageGlide {
    /** A parte livre de agora, em pixels, na ordem de [StageSettings.focus]. */
    val aim = FloatArray(4)
    private val focus = Slide()
    private val covers = ArrayList<Cover>()
    private val spot = FloatArray(4)
    private var place: Any? = null

    /** Segundos desde que a tela trocou de área. */
    private var since = SETTLED

    /** A cena está se mudando para a tela nova. O atraso destes quadros não diz quanto ela custa depois. */
    val changing get() = since < LEAVING

    /** Começa um pedido novo de áreas com texto, que chegam depois, uma a uma, em [cover]. */
    fun uncover() {
        for (cover in covers) cover.asked = false
    }

    /** Uma área com texto, em pixels. Pela [key] se sabe que é a mesma do pedido anterior. */
    fun cover(key: Any, left: Float, top: Float, right: Float, bottom: Float) {
        val cover = covers.firstOrNull { it.key == key } ?: Cover(key).also(covers::add)
        cover.asked = true
        cover.area[0] = left
        cover.area[1] = top
        cover.area[2] = right
        cover.area[3] = bottom
    }

    /**
     * Escreve em [settings] onde ficam o desenho e as áreas com texto depois de mais [delta] segundos. [place] é a área da tela aberta, sem
     * contar a gaveta. Com efeitos reduzidos tudo vai de uma vez: para quem pediu menos movimento, a tela inteira deslizando incomoda mais
     * do que um corte.
     */
    fun follow(settings: StageSettings, place: Any?, delta: Float, width: Int, height: Int) {
        val arrives = place != this.place
        val cut = arrives && this.place == null || settings.reduced
        since = if (cut) SETTLED else if (arrives) 0f else since + delta
        this.place = place
        if (cut) focus.settle()
        focus.follow(aim, since < MEASURING, delta)
        focus.now.copyInto(settings.focus)
        for (cover in covers) move(cover, cut, delta, width, height)
        covers.removeAll { !it.asked && (!it.leaving || it.slide.arrived) }
        write(settings)
    }

    /** Outra tela cobriu o palco, ou a janela mudou de tamanho: na volta não há de onde deslizar. */
    fun forget() {
        place = null
    }

    private fun move(cover: Cover, cut: Boolean, delta: Float, width: Int, height: Int) {
        if (!cover.onStage) {
            // Os textos da tela nova podem chegar um instante antes dela. Sem esperar um quadro, eles piscariam inteiros e só depois
            // entrariam.
            if (!changing && !cut && !cover.waited) {
                cover.waited = true
                return
            }
            cover.onStage = true
            if (changing) enter(cover, width, height)
        }
        if (cut) cover.slide.settle()
        // Fora de uma troca de tela, quem some, some na hora.
        val leaving = !cover.asked && !cut && (cover.leaving || changing)
        val turns = leaving != cover.leaving
        cover.leaving = leaving
        if (leaving) shrink(cover.area, width, height, spot) else cover.area.copyInto(spot)
        cover.slide.follow(spot, turns || since < MEASURING, delta)
    }

    /** Põe [cover] encolhida na borda, para entrar por ela. O pedaço que outra área já cobre não se abre para fechar de novo. */
    private fun enter(cover: Cover, width: Int, height: Int) {
        val goal = cover.area
        val moving = shrink(goal, width, height, spot)
        val still = moving xor 2
        val across = 1 - moving % 2
        for (other in covers) {
            val now = other.slide.now
            if (other === cover || !other.onStage) continue
            if (now[across] > goal[across] + SEAM || now[across + 2] < goal[across + 2] - SEAM) continue
            if (moving < still) {
                if (now[still] >= goal[still] - SEAM) spot[moving] = min(spot[moving], max(goal[moving], now[moving]))
            } else {
                if (now[still] <= goal[still] + SEAM) spot[moving] = max(spot[moving], min(goal[moving], now[moving]))
            }
        }
        cover.slide.start(spot, goal)
    }

    /**
     * Escreve em [to] a [area] encolhida na borda da tela em que ela encosta. Devolve o lado que anda, na ordem de
     * [StageSettings.focus].
     */
    private fun shrink(area: FloatArray, width: Int, height: Int, to: FloatArray): Int {
        val left = area[0] <= EDGE
        val top = area[1] <= EDGE
        val right = area[2] >= width - EDGE
        val bottom = area[3] >= height - EDGE
        val moving = when {
            top != bottom -> if (bottom) 1 else 3
            left != right -> if (right) 0 else 2
            else -> if (area[1] + area[3] > height) 1 else 3
        }
        area.copyInto(to)
        to[moving] = area[moving xor 2]
        return moving
    }

    /** Os efeitos aceitam poucas áreas: primeiro as que têm texto agora, da maior para a menor, e sem as que estão dentro de outra. */
    private fun write(settings: StageSettings) {
        for (cover in covers) {
            val now = cover.slide.now
            val size = max(0f, now[2] - now[0]) * max(0f, now[3] - now[1])
            cover.rank = if (size < 1f) 0f else if (cover.leaving) size else size + FIRST
        }
        var count = 0
        while (count < StageSettings.COVERS) {
            var next: Cover? = null
            for (cover in covers) if (cover.rank > (next?.rank ?: 0f)) next = cover
            if (next == null) break
            next.rank = 0f
            val now = next.slide.now
            var hidden = false
            for (i in 0 until count) {
                val other = settings.covered[i]
                if (other[0] <= now[0] && other[1] <= now[1] && other[2] >= now[2] && other[3] >= now[3]) hidden = true
            }
            if (!hidden) now.copyInto(settings.covered[count++])
        }
        settings.coveredCount = count
    }

    private class Cover(val key: Any) {
        val area = FloatArray(4)
        val slide = Slide()
        var asked = true
        var waited = false
        var onStage = false
        var leaving = false
        var rank = 0f
    }

    /** Quatro lados que chegam ao lugar com uma mola que não passa do ponto. */
    private class Slide {
        val now = FloatArray(4)
        private val goal = FloatArray(4)
        private val away = FloatArray(4)
        private val speed = FloatArray(4)
        val arrived get() = away.all { it == 0f }

        fun settle() {
            away.fill(0f)
            speed.fill(0f)
        }

        fun start(from: FloatArray, goal: FloatArray) {
            speed.fill(0f)
            for (i in away.indices) away[i] = from[i] - goal[i]
            goal.copyInto(this.goal)
        }

        /**
         * Se [goal] mudou, com [smooth] ainda há esse caminho a andar. Sem ele, o que mudou vale na hora, e só termina o que já vinha
         * andando.
         */
        fun follow(goal: FloatArray, smooth: Boolean, delta: Float) {
            val left = exp(-PACE * delta)
            for (i in away.indices) {
                if (smooth) away[i] += this.goal[i] - goal[i]
                this.goal[i] = goal[i]
                val push = (speed[i] + PACE * away[i]) * delta
                away[i] = (away[i] + push) * left
                speed[i] = (speed[i] - PACE * push) * left
                if (abs(away[i]) < 0.5f && abs(speed[i]) < 20f) {
                    away[i] = 0f
                    speed[i] = 0f
                }
                now[i] = goal[i] + away[i]
            }
        }
    }

    internal companion object {
        /** A pressa da mola, que chega sem passar do ponto: em três décimos de segundo faltam 5% do caminho. */
        const val PACE = 16f

        /** Segundos em que as medidas da tela nova ainda podem estar chegando. Depois deles, o que muda é a tela que se mexe. */
        private const val MEASURING = 0.05f

        /** Segundos em que a tela que sai ainda pode estar sumindo. */
        private const val LEAVING = 0.5f
        private const val SETTLED = Float.MAX_VALUE

        /** Até quantos pixels da borda da tela uma área conta como encostada nela, e o mesmo entre duas áreas. */
        private const val EDGE = 2f
        private const val SEAM = 4f

        /** Mais do que os pontos de qualquer tela. */
        private const val FIRST = 1e9f
    }
}
