package app.ressoa.visual

import app.ressoa.engine.SongScore
import app.ressoa.theory.SectionKind
import app.ressoa.theory.Song
import app.ressoa.theory.TempoMap
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min

/**
 * Escolhe o efeito no modo automático.
 *
 * Cada música ganha um roteiro tirado dela mesma: a seção diz que tipo de cena cabe, e o nome da música, qual delas. Assim duas músicas
 * não ficam iguais, e a mesma fica igual todas as vezes. A última cena é a Constelação, que termina no retrato da melodia.
 *
 * Um arquivo do celular não tem partitura: a cena troca em uma batida, quando a música cresce ou quando já faz tempo.
 */
class EffectDirector {
    private var planned: SongScore? = null
    private var scenes: List<Scene> = emptyList()
    private val ear = Ear()

    /** Em quantos segundos o efeito devolvido por [direct] precisa estar inteiro na tela. */
    var inSeconds = 0f
        private set

    /** A troca é um corte, como no drop, e não uma passagem suave. */
    var cut = false
        private set

    /** Quem deve estar em cena agora, ou já entrando; nulo quando não há música, e a escolha é de quem chamou. */
    fun direct(frame: SoundFrame): EffectId? {
        inSeconds = 0f
        cut = false
        if (frame.fromFile) return ear.choose(frame)
        val score = frame.score ?: return null
        if (score !== planned) {
            planned = score
            scenes = plan(score)
        }
        if (scenes.isEmpty()) return null
        var at = scenes.size - 1
        while (at > 0 && scenes[at].tick > frame.tick) at--
        val next = scenes.getOrNull(at + 1)
        if (next != null && frame.phase.sounds && frame.bpm > 0) {
            val left = ((next.tick - frame.tick) / Song.PPQ * 60 / frame.bpm).toFloat()
            // O próximo começa a se preparar um pouco antes: assim ele chega na hora, e não depois dela.
            if (left < LEAD) {
                inSeconds = left
                cut = next.cut
                return next.effect
            }
        }
        // Um toque de dois segundos não pode passar metade dele chegando.
        cut = scenes.size == 1 && scenes[0].cut
        return scenes[at].effect
    }

    /** Um trecho da música com o mesmo efeito, a partir de [tick]. */
    internal class Scene(val tick: Int, val effect: EffectId, val cut: Boolean)

    /** Escolhe pelo ouvido. */
    private class Ear {
        private var now = 0f
        private var usual = 0f
        private var age = 0f
        private var beats = 0
        private var source: SoundFrame? = null
        private var turn = 0
        private var effect = EffectId.DUNES
        private var before = effect

        fun choose(frame: SoundFrame): EffectId {
            // Cada camada do palco conta as próprias batidas: quando a outra assume, a diferença não é uma batida.
            val beat = frame.beatCount != beats && frame === source
            beats = frame.beatCount
            source = frame
            if (!frame.playing) return effect
            age += frame.delta
            now += (frame.level - now) * (1f - exp(-frame.delta / 0.6f))
            usual += (frame.level - usual) * (1f - exp(-frame.delta / 9f))
            val grew = now > usual * 1.35f + 0.03f
            if (beat && (grew && age > SHORT || age > LONG) || age > LONG * 1.4f) {
                val pool = if (grew) PEAK else if (now < usual * 0.8f) CALM else FLOW
                do effect = pool[turn++ * 5 % pool.size] while (effect == before)
                before = effect
                age = 0f
            }
            return effect
        }
    }

    companion object {
        /** Quanto antes da hora o efeito seguinte é chamado. */
        private const val LEAD = 1.2f

        /** Uma cena não dura menos nem muito mais do que isto, em segundos. */
        private const val SHORT = 12f
        private const val LONG = 34f

        private val CALM = listOf(EffectId.AURORA, EffectId.WATER, EffectId.STRINGS, EffectId.LISSAJOUS)
        private val FLOW = listOf(EffectId.RIVER, EffectId.DUNES, EffectId.PLATE, EffectId.STRINGS, EffectId.SHAPES, EffectId.WATER)
        private val RISE = listOf(EffectId.SCOPE, EffectId.DUNES, EffectId.LISSAJOUS)
        private val PEAK = listOf(EffectId.SPEAKER, EffectId.SHAPES, EffectId.FIREWORKS, EffectId.PLATE)

        /** O ápice de uma orquestra bate forte, mas em um bumbo de couro: um cone de caixa de som não combina com ele. */
        private val GALA = listOf(EffectId.FIREWORKS, EffectId.SHAPES, EffectId.DUNES, EffectId.PLATE)

        /** O ápice de uma música sem bumbo cresce, não bate: um alto-falante de grave não combina com um piano. */
        private val SWELL = listOf(EffectId.DUNES, EffectId.SHAPES, EffectId.PLATE, EffectId.RIVER)

        /** Respondem já na primeira nota: servem para o que acaba em poucos segundos. */
        private val BRIEF = listOf(EffectId.STRINGS, EffectId.SHAPES, EffectId.PLATE, EffectId.WATER)

        /** O retrato leva este tempo para se completar, em segundos. */
        private const val PORTRAIT = 8f

        private fun pool(kind: SectionKind, score: SongScore) = when (kind) {
            SectionKind.INTRO, SectionKind.BREAK, SectionKind.OUTRO -> CALM
            SectionKind.BUILD -> RISE
            SectionKind.DROP -> if (score.isClub) PEAK else if (score.hasKicks) GALA else SWELL
            else -> FLOW
        }

        /** O roteiro de uma música: onde cada cena começa e quem aparece nela. */
        internal fun plan(score: SongScore): List<Scene> {
            val map = TempoMap(score.song)
            val end = map.seconds(score.lengthTicks)
            val seed = score.song.id.hashCode() and 0xFFFF
            // Quatro notas gravadas ou um toque de mensagem acabam antes de o retrato se completar: uma cena só, do começo ao fim.
            if (end < PORTRAIT) {
                val effect = if (score.melody.isEmpty()) EffectId.SHAPES else BRIEF[seed % BRIEF.size]
                return listOf(Scene(0, effect, true))
            }
            val bars = map.barStarts(score.lengthTicks)
            // Onde as cenas podem começar: nas seções e, dentro de uma seção longa, no compasso que a divide em partes parecidas.
            val spots = ArrayList<Pair<Int, SectionKind>>()
            // Um MIDI de fora pode ter duas marcas no mesmo lugar: a seção que fica vazia não ganha cena.
            val sections = (0 until score.sectionCount).map { Triple(score.sectionStart(it), score.sectionEnd(it), score.sectionKind(it)) }
                .filter { (from, to) -> to > from }
            for ((from, to, kind) in sections.ifEmpty { listOf(Triple(0, score.lengthTicks, SectionKind.A)) }) {
                val seconds = map.seconds(to) - map.seconds(from)
                val parts = max(1, (seconds / LONG + 0.4).toInt())
                for (part in 0 until parts) {
                    val wanted = map.tick(map.seconds(from) + seconds * part / parts)
                    val tick = if (part == 0) from else bars.minByOrNull { abs(it - wanted) } ?: wanted.toInt()
                    spots += tick to kind
                }
            }
            if (spots.first().first > 0) spots.add(0, 0 to SectionKind.INTRO)
            val finale = finale(spots, bars, map, end)

            val used = HashMap<EffectId, Int>()
            val scenes = ArrayList<Scene>()
            for ((i, spot) in spots.withIndex()) {
                val (tick, kind) = spot
                if (tick >= finale) break
                // O corte seco é da pista. Em uma valsa ou em uma sinfonia, a cena do ápice chega aos poucos, na mesma hora.
                val drop = kind == SectionKind.DROP
                val previous = scenes.lastOrNull()
                val now = map.seconds(tick)
                val soon = previous != null && now - map.seconds(previous.tick) < SHORT
                // Uma subida de poucos segundos fica com a cena que já estava: quem troca é o drop.
                val next = spots.getOrNull(i + 1)
                val brief = next != null && next.second == SectionKind.DROP && map.seconds(next.first) - now < SHORT / 2
                if (previous != null && !drop && (soon || brief)) continue
                val pool = pool(kind, score)
                val order = pool.indices.map { pool[(it + seed) % pool.size] }
                val effect = order.filter { it != previous?.effect }.minBy { used[it] ?: 0 }
                used[effect] = (used[effect] ?: 0) + 1
                scenes += Scene(tick, effect, drop && score.isClub)
            }
            // Sem tempo de se mostrar antes do retrato, a última cena cede o lugar à anterior.
            while (scenes.size > 1 && map.seconds(finale) - map.seconds(scenes.last().tick) < SHORT / 2) scenes.removeLast()
            if (scenes.isEmpty() && finale > 0) scenes += Scene(0, EffectId.RIVER, false)
            scenes += Scene(finale, EffectId.CONSTELLATION, false)
            return scenes
        }

        /**
         * Onde o retrato começa: na primeira virada do último quinto da música, com no máximo 40 s, e nunca em um drop, que é a hora da
         * cena mais forte.
         */
        private fun finale(spots: List<Pair<Int, SectionKind>>, bars: List<Int>, map: TempoMap, end: Double): Int {
            val range = max(end - 40.0, min(end * 0.8, end - SHORT))..end - PORTRAIT
            val (peaks, calm) = spots.filter { map.seconds(it.first) in range }.partition { it.second == SectionKind.DROP }
            calm.firstOrNull()?.let { return it.first }
            // O último ápice vai quase até o fim: o retrato espera o quanto pode.
            val last = spots.last { map.seconds(it.first) <= end - PORTRAIT }
            if (peaks.isNotEmpty() || last.second == SectionKind.DROP) return bars.last { map.seconds(it) <= end - PORTRAIT }
            return bars.minByOrNull { abs(map.seconds(it) - end * 0.75) } ?: 0
        }
    }
}
