package app.ressoa.theory

/** Músicas pequenas, inventadas para os testes. Cada nota é (altura, duração em semínimas); altura 0 é pausa. */
object ToolSongs {
    private const val Q = Song.PPQ

    fun line(vararg notes: Pair<Int, Double>, velocity: Int = 96, from: Int = 0): List<Note> {
        var at = from
        return notes.mapNotNull { (pitch, beats) ->
            val length = (beats * Q).toInt()
            Note(at, length, pitch, velocity).takeIf { pitch > 0 }.also { at += length }
        }
    }

    private fun chordMarks(barTicks: Int, vararg chords: Chord) = chords.mapIndexed { i, c -> ChordMark(i * barTicks, c) }

    private fun maj(root: Int) = Chord(root, ChordQuality.MAJOR)
    private fun min(root: Int) = Chord(root, ChordQuality.MINOR)
    private fun dom(root: Int) = Chord(root, ChordQuality.DOMINANT7)

    /** Valsa em Sol maior, 16 compassos, com baixo no primeiro tempo e acorde nos outros dois. */
    fun waltz(): Song {
        val theme = line(
            74 to 2.0, 71 to 1.0, 67 to 1.0, 69 to 1.0, 71 to 1.0, 72 to 2.0, 76 to 1.0, 74 to 3.0,
            72 to 1.0, 71 to 1.0, 69 to 1.0, 71 to 2.0, 67 to 1.0, 69 to 1.5, 71 to 0.5, 72 to 1.0, 69 to 3.0,
            74 to 2.0, 71 to 1.0, 67 to 1.0, 69 to 1.0, 71 to 1.0, 72 to 2.0, 76 to 1.0, 79 to 3.0,
            76 to 1.0, 74 to 1.0, 72 to 1.0, 71 to 2.0, 74 to 1.0, 69 to 1.0, 71 to 0.5, 72 to 0.5, 66 to 1.0, 67 to 3.0,
        )
        val harmony = listOf(
            maj(7), maj(7), maj(0), maj(7), dom(2), maj(7), min(9), dom(2),
            maj(7), min(4), maj(0), maj(7), maj(0), maj(7), dom(2), maj(7),
        )
        val bass = harmony.mapIndexed { i, c -> Note(i * 3 * Q, 3 * Q, 36 + (c.root - 0).mod(12), 90) }
        val chords = harmony.flatMapIndexed { i, c ->
            listOf(1, 2).flatMap { beat -> c.pitchClasses.map { Note((i * 3 + beat) * Q, Q - 60, 55 + (it - 7).mod(12), 64) } }
        }
        return Song(
            "valsa", "Valsa de teste",
            listOf(Track(Role.MELODY, "violin", theme), Track(Role.HARMONY, "piano", chords), Track(Role.BASS, "cello", bass)),
            lengthTicks = 48 * Q, tempos = listOf(TempoMark(0, 150.0)), meters = listOf(MeterMark(0, 3, 4)),
            keys = listOf(KeyMark(0, Key(7, false))), chords = chordMarks(3 * Q, *harmony.toTypedArray()),
            sections = listOf(SectionMark(0, SectionKind.A), SectionMark(24 * Q, SectionKind.B, "Volta")),
        )
    }

    /** Dó maior em 4/4, 8 compassos, colcheias seguidas, com bateria. */
    fun march(): Song {
        val theme = line(
            60 to .5, 62 to .5, 64 to .5, 65 to .5, 67 to 1.0, 64 to 1.0, 69 to .5, 67 to .5, 65 to .5, 64 to .5, 65 to 2.0,
            67 to .5, 65 to .5, 64 to .5, 62 to .5, 64 to 1.0, 72 to 1.0, 71 to .5, 69 to .5, 67 to .5, 65 to .5, 62 to 2.0,
            60 to .5, 62 to .5, 64 to .5, 65 to .5, 67 to 1.0, 72 to 1.0, 69 to .5, 71 to .5, 72 to .5, 69 to .5, 65 to 2.0,
            64 to 1.0, 67 to 1.0, 65 to .5, 64 to .5, 62 to .5, 59 to .5, 60 to 4.0,
        )
        val harmony = listOf(maj(0), maj(5), maj(0), dom(7), maj(0), maj(5), dom(7), maj(0))
        val bar = 4 * Q
        val chords = harmony.flatMapIndexed { i, c -> c.pitchClasses.map { Note(i * bar, bar, 48 + it, 60) } }
        val bass = harmony.flatMapIndexed { i, c -> listOf(0, 2).map { Note(i * bar + it * Q, 2 * Q, 36 + c.root, 88) } }
        val drums = (0 until 32).flatMap {
            val beat = if (it % 2 == 0) Drum.KICK else Drum.SNARE
            listOf(Note(it * Q, 60, beat.midi, 100), Note(it * Q + 240, 60, Drum.HAT_CLOSED.midi, 60))
        }
        return Song(
            "marcha", "Marcha de teste",
            listOf(
                Track(Role.MELODY, "flute", theme), Track(Role.PAD, "string-ensemble", chords),
                Track(Role.BASS, "tuba", bass), Track(Role.DRUMS, "kit-acoustic", drums),
            ),
            lengthTicks = 8 * bar, tempos = listOf(TempoMark(0, 112.0)), chords = chordMarks(bar, *harmony.toTypedArray()),
        )
    }

    /** Lá menor que acelera no meio, sem cifra marcada e sem bateria: o caso de uma partitura importada. */
    fun minorTune(): Song {
        val theme = line(
            69 to 1.0, 72 to 1.0, 76 to 1.5, 74 to .5, 72 to 1.0, 71 to 1.0, 69 to 2.0, 65 to 1.0, 69 to 1.0, 74 to 1.5, 72 to .5,
            71 to 1.0, 68 to 1.0, 71 to 2.0, 76 to 1.0, 72 to 1.0, 69 to 1.5, 71 to .5, 72 to 1.0, 74 to 1.0, 77 to 2.0,
            76 to .5, 74 to .5, 72 to .5, 71 to .5, 74 to 1.0, 68 to 1.0, 69 to 4.0,
        )
        val roots = listOf(listOf(45, 52, 57, 60), listOf(45, 52, 57, 60), listOf(50, 53, 57, 62), listOf(40, 52, 56, 59),
            listOf(45, 52, 57, 60), listOf(50, 53, 57, 62), listOf(40, 52, 56, 59), listOf(45, 52, 57, 60))
        val left = roots.flatMapIndexed { i, c ->
            (0 until 8).map { Note(i * 4 * Q + it * 240, 240, c[listOf(0, 1, 2, 3, 2, 1, 2, 1)[it]], 58) }
        }
        return Song(
            "menor", "Tema menor", listOf(Track(Role.MELODY, "piano", theme), Track(Role.HARMONY, "piano", left)),
            lengthTicks = 32 * Q, tempos = listOf(TempoMark(0, 72.0), TempoMark(16 * Q, 132.0)), keys = listOf(KeyMark(0, Key(9, true))),
        )
    }

    /** 6/8 em Ré maior, com anacruse de uma colcheia em compasso próprio. */
    fun jig(): Song {
        val e = Q / 2
        val theme = line(
            69 to .5, 74 to 1.0, 69 to .5, 66 to 1.0, 69 to .5, 71 to 1.0, 74 to .5, 69 to 1.5,
            67 to 1.0, 71 to .5, 66 to 1.0, 69 to .5, 64 to 1.5, 69 to 1.5,
        )
        val bass = listOf(50, 43, 43, 45).flatMapIndexed { i, p -> listOf(0, 3).map { Note(e + (i * 6 + it) * e, 3 * e, p, 80) } }
        val chords = listOf(maj(2), maj(7), maj(7), maj(9)).mapIndexed { i, c -> ChordMark(e + i * 6 * e, c) }
        return Song(
            "jiga", "Jiga de teste", listOf(Track(Role.MELODY, "violin", theme), Track(Role.BASS, "cello", bass)),
            lengthTicks = 25 * e, tempos = listOf(TempoMark(0, 150.0)),
            meters = listOf(MeterMark(0, 1, 8), MeterMark(e, 6, 8)), keys = listOf(KeyMark(0, Key(2, false))), chords = chords,
        )
    }

    val all get() = listOf(waltz(), march(), minorTune(), jig())
}

/** Compasso a compasso, com nomes de nota: é assim que se lê o resultado sem ouvir. */
fun Song.print(tracks: Collection<Role> = Role.entries): String = buildString {
    val starts = TempoMap(this@print).barStarts(lengthTicks)
    appendLine("== $title  ${key.label()}  ${meters.joinToString { "${it.beats}/${it.unit}@${it.tick}" }}  " +
        tempos.take(6).joinToString { "%.0f@%d".format(it.bpm, it.tick) })
    this@print.tracks.filter { it.role in tracks }.forEach { t ->
        appendLine("-- ${t.role} ${t.timbre} '${t.name}' ${t.notes.size} notas ${t.sound}")
        t.automation.forEach { a ->
            appendLine("   ${a.target}: " + a.points.take(8).joinToString { "%d=%.2f".format(it.tick, it.value) })
        }
        starts.forEachIndexed { i, s ->
            val end = starts.getOrNull(i + 1) ?: lengthTicks
            val chord = chords.lastOrNull { it.tick <= s }?.chord?.label().orEmpty()
            val inside = t.notes.filter { it.start in s until end }.sortedBy { it.start }
            appendLine("   %3d %-6s ".format(i + 1, chord) + inside.joinToString(" ") { n ->
                val what = if (t.role == Role.DRUMS) Drum.byMidi(n.pitch)?.name ?: "?" else Pitch.name(n.pitch, english = true)
                "%.2f:%s(%.2f)".format((n.start - s) / 480.0, what, n.length / 480.0)
            })
        }
    }
}
