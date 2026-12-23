package app.ressoa.theory.compose

import app.ressoa.theory.Drum
import app.ressoa.theory.Pitch
import app.ressoa.theory.Role
import app.ressoa.theory.Song

/** Partitura em texto: acordes em cima, melodia embaixo, um compasso por coluna. É como se lê a música sem ouvir. */
object Sheet {
    fun print(song: Song, grid: Int = 120): String = buildString {
        val bar = song.meters.first().barTicks
        val style = Styles[song.style!!]!!
        appendLine(
            "${song.title} | ${song.key.label()} | ${song.tempos.first().bpm} BPM | " +
                song.tracks.joinToString { "${it.role}:${it.timbre}" },
        )
        val melody = song.track(Role.MELODY)!!.notes
        for (start in 0 until song.lengthTicks step bar) {
            song.sections.firstOrNull { it.tick == start }?.let { appendLine("[${it.label}]") }
            val names =
                song.chords.filter { it.tick in start until start + bar }.joinToString(
                    " ",
                ) { it.chord.label(flats = song.key.prefersFlats) }.ifEmpty { "%" }
            val notes = melody.filter { it.start in start until start + bar }
            val steps = CharArray(bar / grid) { '.' }
            notes.forEach { n -> steps[(n.start - start) / grid] = 'x' }
            val line =
                notes.joinToString(" ") { n ->
                    val beats = "%.1f".format(n.length / 480.0).trimEnd('0').trimEnd(',', '.')
                    Pitch.name(n.pitch, flats = song.key.prefersFlats) + ":" + beats
                }
            val mark = if ((start - song.sections.last { it.tick <= start }.tick) % style.phraseTicks == 0) ">" else " "
            appendLine("$mark%3d %-22s %-16s %s".format(start / bar + 1, names, String(steps), line))
        }
    }

    fun layers(song: Song): String = buildString {
        val cell = Styles[song.style!!]!!.cellTicks
        song.tracks.forEach { t ->
            val cells = (0 until song.lengthTicks step cell).joinToString("") { c ->
                if (t.notes.any { it.start < c + cell && it.end > c }) "#" else "."
            }
            appendLine("%-9s ".format(t.role) + cells)
        }
    }

    fun bar(song: Song, index: Int): String = buildString {
        val cell = Styles[song.style!!]!!.cellTicks
        val from = index * cell
        song.tracks.forEach { t ->
            t.notes.filter { it.start in from until from + cell }.groupBy { it.pitch }.toSortedMap().forEach { (p, ns) ->
                val steps = CharArray(cell / 60) { '.' }
                ns.forEach { steps[(it.start - from) / 60] = 'x' }
                val name = if (t.role == Role.DRUMS) Drum.byMidi(p)?.pt ?: "$p" else Pitch.name(p)
                appendLine("%-9s %-18s %s v%d".format(t.role, name, String(steps), ns.first().velocity))
            }
        }
    }
}

fun main(args: Array<String>) {
    if (args.firstOrNull() == "sheet") {
        val style = Styles[args[1]]!!
        val song = Composer.compose(ComposeRequest(style, Mood.valueOf(args[2]), args[3].toInt(), args[4].toLong()))
        println(Sheet.print(song))
        println(Sheet.layers(song))
        args.getOrNull(5)?.let { println(Sheet.bar(song, it.toInt())) }
        Critic.review(song, args[3].toInt()).forEach { println((if (it.passed) "ok  " else "NÃO ") + it.rule + ": " + it.detail) }
        return
    }
    val styles = if (args.firstOrNull() == "club") ClubStyles.all else Styles.all
    val failures = sortedMapOf<String, Int>()
    val start = System.nanoTime()
    var count = 0
    val lengths = args.getOrNull(1)?.split(',')?.map { it.toInt() } ?: listOf(30, 60, 120)
    for (style in styles) for (mood in Mood.entries) for (seconds in lengths) {
        count++
        val song = try {
            Composer.compose(ComposeRequest(style, mood, seconds, count * 7L))
        } catch (e: Exception) {
            println("ERRO ${style.id} $mood $seconds: $e\n   ${e.stackTrace.take(4).joinToString("\n   ")}")
            continue
        }
        Critic.failures(song, seconds).forEach {
            failures.merge("${style.id} ${it.rule}", 1, Int::plus)
            println("${style.id} $mood $seconds ${it.rule}: ${it.detail.take(200)}")
        }
    }
    println("$count músicas em %.1f s".format((System.nanoTime() - start) / 1e9))
    println(failures.entries.sortedByDescending { it.value }.joinToString("\n"))
}
