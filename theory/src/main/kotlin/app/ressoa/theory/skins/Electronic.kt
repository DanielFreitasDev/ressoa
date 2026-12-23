package app.ressoa.theory.skins

import app.ressoa.theory.AutomationTarget
import app.ressoa.theory.Chord
import app.ressoa.theory.Drum
import app.ressoa.theory.Kit
import app.ressoa.theory.MasterSound
import app.ressoa.theory.Note
import app.ressoa.theory.Role
import app.ressoa.theory.SectionKind
import app.ressoa.theory.SectionMark
import app.ressoa.theory.Song
import app.ressoa.theory.Track
import app.ressoa.theory.TrackSound
import app.ressoa.theory.suggest.Bar
import app.ressoa.theory.suggest.Voicing
import app.ressoa.theory.suggest.hasPickup
import app.ressoa.theory.suggest.topLine

/**
 * Versão de pista: a melodia no lugar, e em volta dela a forma da música eletrônica, com introdução, levada, pausa, subida e
 * drop. Tudo é contado em pulsos do compasso, então três por quatro, seis por oito e música que acelera seguem funcionando.
 */
internal class Electronic(private val layers: Layers) {
    private enum class Energy { INTRO, GROOVE, BREAK, DROP, OUTRO }

    private class Block(val energy: Energy, val bars: List<Bar>) {
        val start get() = bars.first().start
        val end get() = bars.last().end
        val middle get() = bars[bars.size / 2].start
    }

    /** Passo da pista: [ticks] entre dois bumbos e [count] passos por compasso. */
    private class Floor(val bar: Bar, val ticks: Int) {
        val count = bar.length / ticks
        val threes = count % 3 == 0

        /** Passo de três colcheias (6/8): dividi-lo ao meio brigaria com a melodia, que anda de três em três. */
        val triple = bar.pulse.ternary && ticks % bar.pulse.ticks == 0
        val offbeat = if (triple) ticks * 2 / 3 else ticks / 2
        val quick = if (triple) ticks / 6 else ticks / 4
        fun at(step: Int) = bar.start + step * ticks
        fun clap(step: Int) = if (threes) step % 3 == 2 else step % 2 == 1
    }

    private val song = layers.song
    private val floors: Map<Int, Floor> = floors()
    private val blocks = blocks()
    private val end = song.lengthTicks

    fun dress(): Song {
        val melody = fitLine(layers.melody, 60..91, limit = 48..96)
        val drop = blocks.filter { it.energy == Energy.DROP }
        fun inDrop(n: Note) = drop.any { n.start in it.start until it.end }
        val counter = layers.counters.firstOrNull()?.let { fitLine(topLine(it.notes), 52..88, limit = 40..98) }.orEmpty()
        val stack = (melody + fitTrack(layers.underMelody, "supersaw")).filter(::inDrop)
        val tracks = listOf(
            Track(
                Role.MELODY, "lead-soft", melody, "Tema", TrackSound(gainDb = 0f, reverb = 0.25f, delay = 0.22f, sidechain = 0.15f),
                listOf(curve(AutomationTarget.LOW_PASS_HZ, 1800f, 5000f, 1500f, 9000f, 12000f)),
            ),
            Track(
                Role.COUNTER, "supersaw", stack, "Tema aberto",
                TrackSound(gainDb = -5f, reverb = 0.28f, delay = 0.15f, chorus = 0.2f, lowCutHz = 220f, sidechain = 0.35f),
            ),
            Track(
                Role.COUNTER, "pluck", counter, "Contracanto",
                TrackSound(gainDb = -6f, pan = 0.25f, reverb = 0.25f, delay = 0.25f, sidechain = 0.3f),
            ),
            Track(
                Role.PAD, "pad-warm", pad(), "Camada",
                TrackSound(gainDb = -8f, reverb = 0.4f, chorus = 0.3f, lowCutHz = 180f, sidechain = 0.6f),
                listOf(curve(AutomationTarget.LOW_PASS_HZ, 500f, 2200f, 700f, 7000f, 6500f)),
            ),
            Track(
                Role.HARMONY, "chord-stab", stabs(), "Acordes",
                TrackSound(gainDb = -8f, reverb = 0.22f, delay = 0.2f, lowCutHz = 200f, sidechain = 0.45f),
                listOf(curve(AutomationTarget.LOW_PASS_HZ, 900f, 2600f, 900f, 5000f, 7500f)),
            ),
            Track(
                Role.ARPEGGIO, "pluck", arpeggio(), "Arpejo",
                TrackSound(gainDb = -11f, pan = -0.25f, reverb = 0.3f, delay = 0.35f, sidechain = 0.4f),
                listOf(curve(AutomationTarget.LOW_PASS_HZ, 1200f, 2500f, 900f, 8000f, 7000f)),
            ),
            Track(
                Role.BASS, "bass-pluck", bass(), "Baixo", TrackSound(gainDb = -2f, reverb = 0f, mono = true, sidechain = 0.5f),
                listOf(curve(AutomationTarget.LOW_PASS_HZ, 300f, 900f, 400f, 1200f, 2600f)),
            ),
            Track(Role.SUB, "sub", sub(), "Sub", TrackSound(gainDb = -3f, reverb = 0f, mono = true, legato = true, sidechain = 0.75f)),
            Track(Role.DRUMS, Kit.TR909.id, drums(), "Bateria", TrackSound(gainDb = -1f, reverb = 0.05f)),
            Track(Role.EFFECTS, "fx-riser", risers(), "Subida", TrackSound(gainDb = -12f, reverb = 0.35f)),
            Track(Role.EFFECTS, "fx-impact", impacts(), "Impacto", TrackSound(gainDb = -7f, reverb = 0.45f)),
        ).filter { it.notes.isNotEmpty() }
        return song.copy(tracks = tracks, sections = sections(), master = MasterSound(reverbSize = 0.6f, delayBeats = 0.75f, glue = 0.5f))
    }

    /**
     * O bumbo cai em cada tempo, desde que isso dê entre 80 e 180 batidas por minuto; num adagio ele dobra. O passo só muda
     * quando sai de verdade da faixa, para um rubato não ficar trocando a levada.
     */
    private fun floors(): Map<Int, Floor> {
        var divide = 1
        return layers.bars.associate { bar ->
            val p = bar.pulse
            val bpm = layers.tempo.bpm(bar.start) * Song.PPQ / p.ticks
            val halves = if (p.ternary) 3 else 2
            if (divide == 1 && bpm < 76) divide = halves
            if (divide > 1 && bpm * divide > 200) divide = 1
            // Compasso muito rápido ou de unidade miúda anda de dois em dois, se couber.
            val wide = if (divide == 1 && bpm > 200 && p.count % 2 == 0) 2 else 1
            bar.index to Floor(bar, p.ticks * wide / divide)
        }
    }

    private fun floor(bar: Bar) = floors.getValue(bar.index)

    /** Blocos de 8 compassos, ou de 4 numa música curta, com a pausa a caminho do drop final. */
    private fun blocks(): List<Block> {
        val bars = if (layers.bars.hasPickup()) layers.bars.drop(1) else layers.bars
        val size = if (bars.size < 40) 4 else 8
        val groups = bars.chunked(size).toMutableList()
        // Sobra pequena no fim engorda o último bloco em vez de virar um trecho sem propósito.
        if (groups.size > 1 && groups.last().size <= size / 2) groups.removeLast().let { groups[groups.lastIndex] = groups.last() + it }
        return groups.zip(form(groups.size)) { list, energy -> Block(energy, list) }
    }

    private fun form(n: Int): List<Energy> {
        val i = Energy.INTRO
        val g = Energy.GROOVE
        val b = Energy.BREAK
        val d = Energy.DROP
        val o = Energy.OUTRO
        return when (n) {
            1 -> listOf(d)
            2 -> listOf(g, d)
            3 -> listOf(i, g, d)
            4 -> listOf(i, g, b, d)
            5 -> listOf(i, g, b, d, d)
            6 -> listOf(i, g, b, d, d, o)
            7 -> listOf(i, g, g, b, d, d, o)
            8 -> listOf(i, g, b, d, g, b, d, d)
            else -> {
                // Peça longa repete o ciclo levada, levada, pausa, drop. Pausa sem drop depois dela seria uma promessa vazia.
                val middle = List(n - 9) { listOf(g, g, b, d)[it % 4] }
                listOf(i, g, b, d) + (if (middle.lastOrNull() == b) middle.dropLast(1) + g else middle) + listOf(g, b, d, d, o)
            }
        }
    }

    private fun sections(): List<SectionMark> = blocks.flatMapIndexed { i, block ->
        val at = if (i == 0) 0 else block.start
        when (block.energy) {
            Energy.INTRO -> listOf(SectionMark(at, SectionKind.INTRO))
            Energy.GROOVE -> listOf(SectionMark(at, SectionKind.A))
            Energy.BREAK -> listOf(SectionMark(at, SectionKind.BREAK), SectionMark(block.middle, SectionKind.BUILD))
            Energy.DROP -> if (blocks.getOrNull(i - 1)?.energy == Energy.DROP) emptyList() else listOf(SectionMark(at, SectionKind.DROP))
            Energy.OUTRO -> listOf(SectionMark(at, SectionKind.OUTRO))
        }
    }

    /** Curva que acompanha a energia: abre na introdução, respira na levada, fecha na pausa e escancara até o drop. */
    private fun curve(target: AutomationTarget, intro: Float, groove: Float, pause: Float, build: Float, drop: Float) = lane(
        target,
        blocks.flatMap { b ->
            val last = b.end - 1
            when (b.energy) {
                Energy.INTRO -> listOf(b.start to intro, last to groove)
                Energy.GROOVE -> listOf(b.start to groove, b.middle to groove * 1.5f, last to groove)
                Energy.BREAK -> listOf(b.start to groove, b.bars[1 % b.bars.size].start to pause, b.middle to pause, last to build)
                Energy.DROP -> listOf(b.start to drop, b.middle to drop * 0.7f, last to drop)
                Energy.OUTRO -> listOf(b.start to groove, last to intro)
            }
        },
    )

    private fun isLast(bar: Bar) = bar.index == layers.bars.lastIndex

    private fun low(chord: Chord, bottom: Int = 28) = bottom + (chord.bass - bottom).mod(12)

    /** Toca [write] em cada compasso dos blocos com a energia pedida. O último compasso da música fica para o acorde final. */
    private fun inBlocks(vararg energies: Energy, write: (Block, Bar, Floor) -> List<Note>): List<Note> =
        blocks.filter { it.energy in energies }.flatMap { b -> b.bars.filter { !isLast(it) }.flatMap { write(b, it, floor(it)) } }

    private fun drums(): List<Note> {
        fun hit(tick: Int, drum: Drum, velocity: Int) = Note(tick, 60, drum.midi, velocity)
        val beat = inBlocks(Energy.INTRO, Energy.GROOVE, Energy.DROP, Energy.OUTRO) { block, bar, f ->
            val full = block.energy == Energy.DROP
            val opening = block.energy == Energy.INTRO && bar.start < block.middle
            (0 until f.count).flatMap { s ->
                buildList {
                    if (!opening) add(hit(f.at(s), Drum.KICK, if (s == 0) 118 else 110))
                    if (block.energy != Energy.INTRO && f.clap(s)) add(hit(f.at(s), Drum.CLAP, 96))
                    add(hit(f.at(s) + f.offbeat, if (full) Drum.HAT_OPEN else Drum.HAT_CLOSED, if (full) 82 else 70))
                    if (f.triple) add(hit(f.at(s) + f.ticks / 3, Drum.HAT_CLOSED, 50))
                    if (full && !f.triple) {
                        add(hit(f.at(s) + f.quick, Drum.HAT_CLOSED, 46))
                        add(hit(f.at(s) + f.quick * 3, Drum.HAT_CLOSED, 52))
                    }
                }
            }
        }
        val build = blocks.filter { it.energy == Energy.BREAK }.flatMap { b ->
            val rising = b.bars.filter { it.start >= b.middle }
            rising.flatMapIndexed { i, bar ->
                val f = floor(bar)
                // A caixa dobra a cada etapa; no último compasso o bumbo some, e a falta dele faz o drop pesar.
                val step = f.ticks / listOf(1, 2, 4)[(i * 3 / rising.size).coerceAtMost(2)]
                (bar.start until bar.end step step).map { tick ->
                    val progress = (tick - b.middle).toFloat() / (b.end - b.middle)
                    hit(tick, Drum.SNARE, (50 + 60 * progress).toInt())
                }
            }
        }
        val accents = blocks.filter { it.energy == Energy.DROP || it.energy == Energy.OUTRO }.map { hit(it.start, Drum.CRASH, 100) }
        val last = layers.bars.last().start
        val all = beat + build + accents + hit(last, Drum.KICK, 118) + hit(last, Drum.CRASH, 96)
        return all.distinctBy { it.start to it.pitch }.sortedBy { it.start }
    }

    /** Baixo no contratempo, entre os bumbos; no drop ganha mais uma batida e galopa. */
    private fun bass(): List<Note> = inBlocks(Energy.GROOVE, Energy.DROP, Energy.OUTRO) { block, _, f ->
        val hits = when {
            f.triple -> listOf(f.ticks / 3, f.offbeat)
            block.energy == Energy.DROP -> listOf(f.offbeat, f.quick * 3)
            else -> listOf(f.offbeat)
        }
        (0 until f.count).flatMap { s ->
            hits.mapIndexed { i, offset ->
                val tick = f.at(s) + offset
                val length = (hits.getOrNull(i + 1) ?: f.ticks) - offset
                Note(tick, length * 3 / 4, low(layers.chordAt(tick), bottom = 36), if (i == 0) 104 else 90)
            }
        }
    }

    /**
     * Sub sustentado, que o bumbo empurra para baixo a cada batida. A oitava começa em 41 Hz, o fim da faixa que caixa comum
     * ainda reproduz; quase todas as notas ficam até 65 Hz, e só Dó♯, Ré e Ré♯ passam um pouco (até 78 Hz).
     */
    private fun sub(): List<Note> {
        val on = blocks.filter { it.energy == Energy.GROOVE || it.energy == Energy.DROP }
        val body = layers.chordSpans().filter { s -> on.any { s.start >= it.start && s.start < it.end } }
        val held = body.map { Note(it.start, it.end - it.start, low(it.chord), 100) }
        val last = layers.bars.last()
        return held.filter { it.start < last.start } + Note(last.start, last.length, low(layers.chordAt(last.start)), 100)
    }

    private fun pad(): List<Note> {
        var voices = emptyList<Int>()
        return layers.chordSpans().flatMap { s ->
            voices = Voicing.upper(s.chord, voices, 55..76)
            voices.map { Note(s.start, s.end - s.start, it, 70) }
        }
    }

    /** Acordes curtos, com uma antecipação no fim do compasso para empurrar para o próximo. */
    private fun stabs(): List<Note> {
        var voices = emptyList<Int>()
        return inBlocks(Energy.GROOVE, Energy.DROP, Energy.OUTRO) { _, _, f ->
            val hits = (0 until f.count).filter { !it.isKickOnly(f) }.map { f.at(it) + if (f.triple) f.offbeat else f.quick * 3 }
            (listOf(f.bar.start) + hits).flatMap { tick ->
                voices = Voicing.upper(layers.chordAt(tick), voices, 57..79)
                voices.map { Note(tick, f.quick, it, if (tick == f.bar.start) 88 else 76) }
            }
        }
    }

    // Um passo sim, um não: acorde em toda batida esconderia a melodia.
    private fun Int.isKickOnly(f: Floor) = if (f.threes) this % 3 == 1 else this % 2 == 0

    private fun arpeggio(): List<Note> {
        var voices = emptyList<Int>()
        return inBlocks(Energy.INTRO, Energy.BREAK, Energy.DROP) { _, bar, f ->
            (bar.start until bar.end step f.quick).mapIndexed { i, tick ->
                voices = Voicing.upper(layers.chordAt(tick), voices, 64..86)
                val order = voices + (voices.first() + 12)
                // Três contra quatro: a nota forte cai cada vez num lugar, e o desenho não cansa.
                Note(tick, f.quick, order[i * 3 % order.size].let { if (it > 98) it - 12 else it }, if (i % 3 == 0) 84 else 64)
            }
        }
    }

    private fun risers(): List<Note> = blocks.filter { it.energy == Energy.BREAK }.map { Note(it.middle, it.end - it.middle, 60, 90) }

    private fun impacts(): List<Note> = blocks
        .filterIndexed { i, b -> b.energy == Energy.DROP && blocks.getOrNull(i - 1)?.energy != Energy.DROP }
        .map { Note(it.start, minOf(Song.PPQ * 4, end - it.start), low(layers.chordAt(it.start), bottom = 36), 110) }
}
