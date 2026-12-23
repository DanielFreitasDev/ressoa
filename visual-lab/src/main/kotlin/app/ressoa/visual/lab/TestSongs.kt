package app.ressoa.visual.lab

import app.ressoa.theory.Chord
import app.ressoa.theory.ChordMark
import app.ressoa.theory.ChordQuality
import app.ressoa.theory.Note
import app.ressoa.theory.Role
import app.ressoa.theory.SectionKind
import app.ressoa.theory.SectionMark
import app.ressoa.theory.Song
import app.ressoa.theory.TempoMark
import app.ressoa.theory.Track
import app.ressoa.theory.TrackSound
import app.ressoa.theory.mix.AutoMix

/**
 * Duas músicas curtas, escritas só para olhar os efeitos: uma calma, de três camadas, e uma eletrônica com subida e drop. Usam só timbres
 * de síntese, para tocarem também nos testes, que não têm as gravações.
 */
object TestSongs {
    private const val BEAT = Song.PPQ
    private const val BAR = BEAT * 4

    fun named(name: String): Song? = when (name) {
        "calma" -> calm()
        "eletronica" -> electronic()
        else -> null
    }

    private val calmChords = listOf(
        Chord(9, ChordQuality.MINOR7), Chord(5, ChordQuality.MAJOR7), Chord(0, ChordQuality.MAJOR), Chord(7, ChordQuality.SUS4),
        Chord(9, ChordQuality.MINOR7), Chord(2, ChordQuality.MINOR9), Chord(4, ChordQuality.DOMINANT7), Chord(9, ChordQuality.MINOR),
    )

    /** Oito compassos em Lá menor, 76 batidas por minuto: cerca de 25 segundos. */
    fun calm(): Song {
        val melody = tune(
            "0:76:2 2:72:1 3:74:1 | 0:69:3 3:72:1 | 0:79:1.5 1.5:76:0.5 2:72:2 | 0:74:4 | 0:76:1 1:81:2 3:79:1 | 0:77:2 2:74:2 | " +
                "0:80:1.5 1.5:76:1.5 3:71:1 | 0:69:4",
            88,
        )
        val song = Song(
            id = "teste-calma",
            title = "Calma",
            lengthTicks = 8 * BAR,
            tempos = listOf(TempoMark(0, 76.0)),
            sections = listOf(SectionMark(0, SectionKind.A), SectionMark(4 * BAR, SectionKind.B)),
            chords = calmChords.mapIndexed { i, c -> ChordMark(i * BAR, c) },
            tracks = listOf(
                Track(Role.MELODY, "synth-flute", melody, sound = TrackSound(pan = 0.1f)),
                Track(
                    Role.HARMONY,
                    "fm-keys",
                    calmChords.flatMapIndexed { i, c -> chord(c, 55, i * BAR, BAR - 20, 62) },
                    sound = TrackSound(pan = -0.25f),
                ),
                Track(Role.BASS, "bass-round", calmChords.flatMapIndexed { i, c ->
                    listOf(note(low(c, 33), i * BAR, BEAT * 5 / 2, 86), note(low(c, 33) + 7, i * BAR + BEAT * 5 / 2, BEAT * 3 / 2 - 20, 70))
                }),
            ),
        )
        return AutoMix.mix(song)
    }

    /** 126 batidas por minuto: 2 compassos de entrada, 4 de tema, 4 de subida, 8 de drop e 2 de saída, cerca de 38 segundos. */
    fun electronic(): Song {
        val loop = listOf(
            Chord(5, ChordQuality.MINOR),
            Chord(1, ChordQuality.MAJOR),
            Chord(8, ChordQuality.MAJOR),
            Chord(3, ChordQuality.DOMINANT7),
        )
        val kicks = ArrayList<Note>()
        val drums = ArrayList<Note>()
        val bass = ArrayList<Note>()
        val pad = ArrayList<Note>()
        val arpeggio = ArrayList<Note>()
        val lead = ArrayList<Note>()
        val hook = tune("0:77:0.75 0.75:77:0.75 1.5:80:0.5 2:84:1 3:82:0.5 3.5:80:0.5 | 0:77:1 1:75:0.5 1.5:73:1 2.5:75:1.5", 112)
        for (bar in 0 until 20) {
            val at = bar * BAR
            val c = loop[bar % 4]
            val drop = bar in 10..17
            val build = bar in 6..9
            if (bar < 6 || drop) for (b in 0..3) kicks += note(36, at + b * BEAT, BEAT / 4, if (drop) 124 else 104)
            if (bar in 2..5 || drop) {
                for (b in 0..3) drums += note(42, at + b * BEAT + BEAT / 2, BEAT / 8, 84)
                for (b in listOf(1, 3)) drums += note(39, at + b * BEAT, BEAT / 8, 96)
            }
            if (build) {
                // Os toques dobram de velocidade a cada compasso, até o silêncio que prepara o drop.
                val hits = intArrayOf(4, 8, 16, 24)[bar - 6]
                val grid = if (bar == 9) 32 else hits
                for (h in 0 until hits) drums += note(38, at + h * BAR / grid, BEAT / 8, 60 + 12 * (bar - 6) + h * 20 / hits)
            }
            if (bar in 2..5 || drop) for (e in 0..7) if (e % 2 == 1 || drop) {
                bass += note(low(c, 29), at + e * BEAT / 2, BEAT / 2 - 40, if (drop) 118 else 92)
            }
            if (bar < 10 || bar >= 18) pad += chord(c, 56, at, if (bar == 9) BEAT * 3 else BAR - 10, 70)
            if (bar in 4..9 || drop) {
                val tones = c.quality.intervals.take(3)
                val steps = if (bar == 9) 12 else 16
                for (s in 0 until steps) {
                    arpeggio += note(65 + (c.root - 5).mod(12) + tones[s % 3] + if (s % 6 >= 3) 12 else 0, at + s * BEAT / 4, BEAT / 5, 74)
                }
            }
            if (drop) lead += hook.filter { it.start / BAR == bar % 2 }.map { it.copy(start = it.start % BAR + at) }
        }
        val song = Song(
            id = "teste-eletronica",
            title = "Eletrônica",
            lengthTicks = 20 * BAR,
            tempos = listOf(TempoMark(0, 126.0)),
            sections = listOf(
                SectionMark(0, SectionKind.INTRO), SectionMark(2 * BAR, SectionKind.A), SectionMark(6 * BAR, SectionKind.BUILD),
                SectionMark(10 * BAR, SectionKind.DROP), SectionMark(18 * BAR, SectionKind.OUTRO),
            ),
            chords = (0 until 20).map { ChordMark(it * BAR, loop[it % 4]) },
            tracks = listOf(
                Track(Role.DRUMS, "kit-909", (kicks + drums).sortedBy { it.start }),
                Track(Role.BASS, "bass-pluck", bass, sound = TrackSound(mono = true)),
                Track(Role.PAD, "synth-strings", pad),
                Track(Role.ARPEGGIO, "pluck", arpeggio, sound = TrackSound(pan = 0.35f)),
                Track(Role.MELODY, "supersaw", lead, sound = TrackSound(pan = -0.1f)),
            ),
        )
        return AutoMix.mix(song)
    }

    private fun note(pitch: Int, start: Int, length: Int, velocity: Int) = Note(start, length, pitch, velocity)

    private fun low(c: Chord, from: Int) = from + (c.root - from).mod(12)

    private fun chord(c: Chord, from: Int, start: Int, length: Int, velocity: Int) =
        c.quality.intervals.map { note(low(c, from) + it, start, length, velocity) }

    /** `batida:altura:batidas`, com os compassos separados por barra. */
    private fun tune(text: String, velocity: Int): List<Note> = text.split("|").flatMapIndexed { bar, notes ->
        notes.trim().split(" ").map {
            val (beat, pitch, length) = it.split(":")
            note(pitch.toInt(), bar * BAR + (beat.toDouble() * BEAT).toInt(), (length.toDouble() * BEAT * 0.94).toInt(), velocity)
        }
    }
}
