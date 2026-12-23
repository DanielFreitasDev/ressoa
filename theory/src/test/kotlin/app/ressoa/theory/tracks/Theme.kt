package app.ressoa.theory.tracks

import app.ressoa.theory.Note
import app.ressoa.theory.Role
import app.ressoa.theory.Song
import app.ressoa.theory.compose.Tune
import java.io.File
import kotlin.math.ceil
import kotlin.math.roundToInt

/**
 * Pedaço de uma música do catálogo e o lugar dele na versão. O tempo se conta em semicolcheias. Dentro do pedaço nada muda além do
 * tom e da velocidade, que é uma só: por isso o ritmo e os intervalos são os da partitura conferida.
 */
class Cut(
    /** Compasso de origem, a partir de 1, e o passo dentro dele. */
    val bar: Int,
    val step: Double,
    /** Compasso e passo em que o pedaço para, sem incluí-lo. */
    val endBar: Int,
    val endStep: Double,
    /** Quantas semicolcheias da versão valem uma do original. */
    val rate: Double,
    /** Onde o passo zero de [bar] cai no tema. */
    val at: Double,
    val octave: Int = 0,
    /** Fermata: até onde a última nota se estende, contado do começo do tema. */
    val hold: Double? = null,
)

/** Os compassos [from] a [to], com [upbeat] passos de anacruse; os últimos [trim] ficam de fora porque já são a anacruse do seguinte. */
fun bars(
    from: Int, to: Int, rate: Double = 1.0, at: Double = 0.0, upbeat: Double = 0.0, trim: Double = 0.0, octave: Int = 0,
        hold: Double? = null,
) = Cut(from, -upbeat, to + 1, -trim, rate, at, octave, hold)

/** Um pedaço por compasso, um a cada [every] passos: é como um compasso de três tempos ganha o quarto. */
fun barByBar(from: Int, to: Int, rate: Double = 1.0, every: Double = 16.0, upbeat: Double = 0.0, at: Double = 0.0, octave: Int = 0) =
    (from..to).map { bars(it, it, rate, at + (it - from) * every, upbeat, trim = upbeat, octave = octave) }

/** A música conferida de onde um tema sai. */
class Source(val id: String) {
    val song: Song by lazy { Song.decode(File(Tracks.folder, "$id.json").readText()) }

    /** Tique em que começa cada compasso. */
    private val starts: List<Int> by lazy {
        buildList {
            var at = 0
            while (at < song.lengthTicks) {
                add(at)
                at += song.meters.last { it.tick <= at }.barTicks
            }
            add(song.lengthTicks)
        }
    }

    fun tick(bar: Int, step: Double): Int = starts[bar - 1] + (step * STEP).roundToInt()

    /** As notas do pedaço, como estão na partitura. */
    fun notes(cut: Cut, track: Int? = null): List<Note> {
        val line = if (track == null) song.track(Role.MELODY)!! else song.tracks[track]
        val range = tick(cut.bar, cut.step) until tick(cut.endBar, cut.endStep)
        return line.notes.filter { it.start in range }.sortedBy { it.start }
    }

    /** Copia os pedaços para o tom e o compasso da versão. */
    fun theme(cuts: List<Cut>, shift: Int, track: Int? = null): Tune.Parsed {
        val notes = cuts.flatMap { cut ->
            val zero = tick(cut.bar, 0.0)
            fun move(tick: Int) = (cut.at * STEP + (tick - zero) * cut.rate).roundToInt()
            val copied = notes(cut, track).map { n ->
                val start = move(n.start)
                Note(start, minOf(move(n.end) - start, LONGEST), n.pitch + shift + 12 * cut.octave, 80)
            }
            require(copied.isNotEmpty()) { "$id: nenhuma nota no compasso ${cut.bar}" }
            if (cut.hold == null) return@flatMap copied
            copied.dropLast(1) + copied.last().let { it.copy(length = (cut.hold * STEP).roundToInt() - it.start) }
        }
        // O tamanho vem dos compassos copiados, não da última nota, que pode ser curta.
        val end = cuts.maxOf { cut ->
            val stop = tick(cut.endBar, cut.endStep) - tick(cut.bar, 0.0)
            maxOf(cut.at * STEP + stop * cut.rate, (cut.hold ?: 0.0) * STEP)
        }
        return Tune.Parsed(notes, ceil((end - 1) / BAR).toInt())
    }

    companion object {
        const val STEP = 120
        const val BAR = 1920

        /** Só a última nota da música enche um compasso; as outras param pouco antes. */
        const val LONGEST = 15 * STEP
    }
}
