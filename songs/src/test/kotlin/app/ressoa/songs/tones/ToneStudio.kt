package app.ressoa.songs.tones

import app.ressoa.engine.AudioEngine
import app.ressoa.engine.LoudnessMeter
import app.ressoa.engine.SongRenderer
import app.ressoa.engine.SoundBank
import app.ressoa.songs.ToneKind
import app.ressoa.theory.AutomationTarget
import app.ressoa.theory.Song
import java.io.File
import kotlin.math.abs
import kotlin.math.min
import kotlin.math.roundToInt

/** O som de um toque como ele vai para um arquivo, em estéreo intercalado a 48 kHz. */
class Take(val sound: FloatArray, val lufs: Float, val peakDb: Float, val limiterDb: Double)

/**
 * Grava os toques com o motor do app.
 *
 * O arquivo de um toque que se repete é uma volta do meio, e não a primeira: ela já traz a cauda da volta anterior. O corte fica
 * [LEAD] quadros antes do compasso, onde só há cauda, e nesse trecho uma volta se dissolve na seguinte. Assim o último quadro
 * continua no primeiro mesmo com timbres que nunca soam duas vezes iguais.
 */
class ToneStudio(samples: File = File("../samples/src/main/assets/samples")) {
    private val bank = SoundBank({ File(samples, it).inputStream() })

    fun take(song: Song, kind: ToneKind): Take = if (kind.loops) turn(song) else once(song)

    private fun turn(song: Song): Take = AudioEngine(bank).use { engine ->
        prepare(song)
        check(engine.song.load(song)) { "${song.id} não carregou" }
        engine.song.setLoop(0, song.lengthTicks)
        engine.song.play()
        val length = song.seconds * AudioEngine.SAMPLE_RATE
        val frames = length.roundToInt()
        engine.render(frames - LEAD)
        var limiter = 1f
        val sound = FloatArray(frames * 2)
        for (at in 0 until frames step CHUNK) {
            engine.render(minOf(CHUNK, frames - at)).copyInto(sound, at * 2)
            limiter = min(limiter, engine.limiterGain)
        }
        val next = engine.render(LEAD)
        for (i in next.indices) {
            val mix = (i / 2) / LEAD.toFloat()
            sound[i] = next[i] * (1 - mix) + sound[i] * mix
        }
        // Medido em duas voltas: é assim que se ouve, e a emenda também conta.
        LoudnessMeter().use { meter ->
            repeat(2) { meter.add(sound) }
            meter.read().let { Take(sound, it.integrated, it.truePeakDb, Ruler.db(limiter.toDouble())) }
        }
    }

    /** O aviso acaba no fim da partitura. O volume é o do momento mais forte, porque o integrado precisa de um som mais longo. */
    private fun once(song: Song): Take {
        val frames = (song.seconds * AudioEngine.SAMPLE_RATE).roundToInt()
        var limiter = 1f
        val sound = whole(song) { limiter = min(limiter, it) }.copyOf(frames * 2)
        return LoudnessMeter().use { meter ->
            val hop = AudioEngine.SAMPLE_RATE / 10
            val padded = sound.copyOf(maxOf(sound.size, hop * 2 * 4) + hop * 2 * 4)
            val loudest = (0 until padded.size / 2 / hop).maxOf { at ->
                meter.add(padded, at * hop, hop)
                if (at < 3) -70f else meter.read().momentary
            }
            Take(sound, loudest, meter.read().truePeakDb, Ruler.db(limiter.toDouble()))
        }
    }

    /** Tudo o que um aviso soa, com a cauda que passar do fim da partitura. */
    fun whole(song: Song, limiter: (Float) -> Unit = {}): FloatArray {
        prepare(song)
        val parts = mutableListOf<FloatArray>()
        lateinit var engine: AudioEngine
        SongRenderer(bank) { engine = it }.render(song) { sound, offset, count ->
            parts += sound.copyOfRange(offset * 2, (offset + count) * 2)
            limiter(engine.limiterGain)
        }
        val all = FloatArray(parts.sumOf { it.size })
        var at = 0
        parts.forEach { part -> part.copyInto(all, at).also { at += part.size } }
        return all
    }

    /** O mesmo toque no volume combinado do tipo dele. O limitador faz o volume não subir em linha reta, e por isso ele tenta de novo. */
    fun level(tone: Tone): Song {
        var song = tone.song
        repeat(4) {
            val miss = target(tone.kind) - take(song, tone.kind).lufs
            if (abs(miss) < 0.1f) return song
            song = song.louder(miss)
        }
        return song
    }

    private fun prepare(song: Song) = bank.prepare(song).let { check(it.complete) { "${song.id}: ${it.noRoom} ${it.broken}" } }

    companion object {
        const val LEAD = 960
        private const val CHUNK = 256

        /** Quadros do arquivo até a primeira nota: a dissolvência e o atraso do limitador. */
        const val ATTACK = LEAD + 102

        fun target(kind: ToneKind) = if (kind == ToneKind.ALERT) -15f else -14f
    }
}

/** Sobe tudo por igual. A automação de volume manda no valor fixo, então ela sobe junto. */
fun Song.louder(db: Float): Song = copy(
    tracks = tracks.map { track ->
        track.copy(
            sound = track.sound.copy(gainDb = (track.sound.gainDb + db).tenth()),
            automation = track.automation.map { lane ->
                if (lane.target != AutomationTarget.GAIN_DB) return@map lane
                lane.copy(points = lane.points.map { it.copy(value = (it.value + db).tenth()) })
            },
        )
    },
)

private fun Float.tenth() = (this * 10).roundToInt() / 10f
