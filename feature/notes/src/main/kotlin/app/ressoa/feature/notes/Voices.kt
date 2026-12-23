package app.ressoa.feature.notes

import app.ressoa.engine.AudioEngine
import app.ressoa.engine.ChannelControl
import app.ressoa.engine.LiveNotes
import app.ressoa.engine.LoudnessMeter
import app.ressoa.engine.OutputParam
import app.ressoa.engine.SoundBank
import app.ressoa.engine.SpeakerGuard
import app.ressoa.theory.Pitch
import app.ressoa.theory.Role
import app.ressoa.theory.Timbres
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.withContext
import kotlin.math.log10
import kotlin.math.pow

/**
 * O timbre que toca os acordes quando o escolhido é [id]. Os que têm uma voz só, em que cada nota cala a anterior, passam o acorde para um
 * parente que toca várias.
 */
internal fun chordTimbre(id: String): String = when (id) {
    "sub" -> "sine"
    "bass-808", "bass-acid" -> "bass-pluck"
    "bass-growl" -> "synth-brass"
    "bass-wobble" -> "pad-pulse"
    "log-drum" -> "marimba"
    "theremin" -> "synth-flute"
    else -> id
}

/** O que o canal do teremim faz com o som em um ponto do palco: o corte dos agudos, a saturação e o volume que desfaz os dois. */
internal class Shine(val cutHz: Float, val drive: Float, val gainDb: Float) {
    companion object {
        /** As oitavas que o corte percorre de baixo até em cima do palco. */
        const val OCTAVES = 5f

        /** Com o dedo embaixo, o corte fica [floor] oitavas acima do lugar mais fechado. */
        fun of(pitch: Float, bright: Float, floor: Float = 0f, gainDb: Float = 0f): Shine {
            val b = bright.coerceIn(0f, 1f)
            // O corte acompanha a nota: no mesmo ponto do palco, uma aguda não fica mais abafada que uma grave.
            val cut = Pitch.midiToHz(pitch.toDouble()).toFloat() * 1.25f * 2f.pow(floor + b * (OCTAVES - floor))
            return Shine(cut.coerceAtMost(18_000f), ((b - 0.3f) / 0.7f).coerceAtLeast(0f) * 0.75f, gainDb)
        }
    }
}

/**
 * Quantos decibéis cada brilho tira ou põe em um timbre, para o teremim desfazer: subir o dedo abre o som, e não o volume. Vale também
 * para os timbres da pessoa, e por isso é medido no motor, e não escrito.
 */
internal class Evenness private constructor(private val lowest: Float, private val rows: List<Row>) {
    /** Uma altura medida. Onde o corte mais fechado apagaria o som, [floor] o abre algumas oitavas. */
    private class Row(val floor: Float, val gains: FloatArray)

    fun shine(pitch: Float, bright: Float): Shine {
        val p = ((pitch - lowest) / STEP).coerceIn(0f, rows.lastIndex.toFloat())
        val row = p.toInt().coerceAtMost(rows.lastIndex - 1)
        val b = bright.coerceIn(0f, 1f) * (LEVELS - 1)
        val column = b.toInt().coerceAtMost(LEVELS - 2)
        fun gain(gains: FloatArray) = mix(gains[column], gains[column + 1], b - column)
        val gain = mix(gain(rows[row].gains), gain(rows[row + 1].gains), p - row)
        return Shine.of(pitch, bright, mix(rows[row].floor, rows[row + 1].floor, p - row), gain)
    }

    companion object {
        private const val STEP = 8f
        private const val LEVELS = 7
        private const val RATE = AudioEngine.SAMPLE_RATE

        private fun mix(a: Float, b: Float, share: Float) = a + (b - a) * share

        /** Toca o timbre em motores só para isto, em volta de [middle]. Pesa: fora da thread da tela. */
        suspend fun measure(bank: SoundBank, id: String, middle: Int): Evenness = withContext(Dispatchers.Default.limitedParallelism(4)) {
            val lowest = middle - 24f
            Evenness(lowest, (0..(48 / STEP).toInt()).map { async { row(bank, id, lowest + it * STEP) } }.awaitAll())
        }

        private fun row(bank: SoundBank, id: String, pitch: Float): Row {
            val plain = loudness(bank, id, pitch, null)
            fun lost(level: Int, floor: Float) = plain - loudness(bank, id, pitch, Shine.of(pitch, level / (LEVELS - 1f), floor))
            var floor = 0f
            var most = lost(0, floor)
            while (most > MOST && floor < Shine.OCTAVES) most = lost(0, ++floor)
            return Row(floor, FloatArray(LEVELS) { (if (it == 0) most else lost(it, floor)).coerceIn(-MOST, MOST) })
        }

        /**
         * O volume médio de alguns sorteios de [seeds]: em um timbre de ondas desafinadas, cada nota nasce em um ponto do balanço. O motor
         * é novo a cada um para o sorteio se repetir, e a única diferença entre duas medidas ser o brilho.
         */
        fun loudness(bank: SoundBank, id: String, pitch: Float, shine: Shine?, seeds: IntRange = 0..1): Float =
            10 * log10(seeds.map { 10f.pow(once(bank, id, pitch, shine, it) / 10) }.average().toFloat())

        private fun once(bank: SoundBank, id: String, pitch: Float, shine: Shine?, seed: Int): Float = AudioEngine(bank).use { engine ->
            engine.setGuard(SpeakerGuard(enabled = false))
            engine.setOutput(OutputParam.BASS_HARMONICS, 0f)
            repeat(seed * 2) { engine.live.release(engine.live.start(pitch, 0.01f, LiveNotes.FIRST_CHANNEL + LiveNotes.CHANNELS - 1)) }
            // Uma voz de cada lado: no mesmo lado, duas ondas iguais se somariam ou se apagariam conforme a fase.
            val channels = List(2) { LiveNotes.FIRST_CHANNEL + it }
            channels.forEachIndexed { it, channel ->
                bank.assign(engine, channel, Role.MELODY, id)
                engine.live.setChannel(ChannelControl.PAN, it * 2f - 1, channel)
                // Baixo o bastante para não encostar no limitador.
                engine.live.setChannel(ChannelControl.GAIN_DB, (shine?.gainDb ?: 0f) - 12f, channel)
                engine.live.setChannel(ChannelControl.LOW_PASS_HZ, shine?.cutHz ?: 0f, channel)
                engine.live.setChannel(ChannelControl.DRIVE, shine?.drive ?: 0f, channel)
            }
            // Os controles do canal andam aos poucos até o lugar pedido.
            engine.render((SETTLE * RATE).toInt())
            channels.forEach { engine.live.start(pitch, Theremin.FORCE, it) }
            // Um timbre que morre sozinho se ouve no ataque; um que fica, depois dele.
            if (Timbres[id]?.sustains != false) engine.render((ATTACK * RATE).toInt())
            LoudnessMeter().use { it.add(engine.render((WINDOW * RATE).toInt())); it.read().momentary }
        }

        private const val SETTLE = 0.1f
        private const val ATTACK = 0.1f
        private const val WINDOW = 0.42f

        /** Mais do que isto de volta traria junto o ruído do que o corte apagou. */
        private const val MOST = 12f
    }
}
