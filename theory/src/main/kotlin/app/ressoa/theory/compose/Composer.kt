package app.ressoa.theory.compose

import app.ressoa.theory.ChordMark
import app.ressoa.theory.Key
import app.ressoa.theory.KeyMark
import app.ressoa.theory.MeterMark
import app.ressoa.theory.Note
import app.ressoa.theory.Role
import app.ressoa.theory.Scale
import app.ressoa.theory.SectionMark
import app.ressoa.theory.Song
import app.ressoa.theory.TempoMap
import app.ressoa.theory.TempoMark
import app.ressoa.theory.Timbres
import app.ressoa.theory.Track
import app.ressoa.theory.mix.AutoMix
import app.ressoa.theory.mix.Places
import kotlin.math.abs

/** Escreve músicas inteiras. A mesma entrada dá sempre a mesma música. */
object Composer {
    /** Rascunhos por pedido: o primeiro que o [Critic] aprova por inteiro vence. */
    private const val DRAFTS = 12

    /** Os últimos semitons de cada instrumento existem, mas soam no limite. */
    private const val TOP_MARGIN = 3

    fun compose(request: ComposeRequest): Song = compose(request, null, emptyMap())

    /**
     * Refaz as camadas que não estão em [keep]. A harmonia, a forma e o andamento ficam: é o que garante que o novo
     * combine com o travado. Sem nada travado, sai uma música nova. Uma melodia sem notas não conta como travada: é escrita outra.
     */
    fun recompose(song: Song, request: ComposeRequest, keep: Set<Role>, seed: Long): Song {
        val fresh = request.copy(seed = seed)
        val kept = song.tracks.filter { it.role in keep && (it.role != Role.MELODY || it.notes.isNotEmpty()) }
        if (kept.isEmpty()) return compose(fresh)
        val plan = Blueprint.of(song, request.style, request.mood)
        return bestOf(Rng(seed).fork("refazer"), fresh.seconds) { rng -> render(fresh, plan, rng, kept, song, null, emptyMap()) }
    }

    /**
     * Músicas irmãs de [base]: mesmo estilo, desenho de melodia e densidade próximos, notas diferentes. Se a melodia de [base] foi
     * apagada, primeiro nasce uma para a base que sobrou, e as irmãs saem dela.
     */
    fun similar(request: ComposeRequest, base: Song, count: Int): List<Song> {
        val accompaniment = Role.entries.toSet() - Role.MELODY
        val liked = if (Likenesses.hears(base, request.style)) base else recompose(base, request, accompaniment, request.seed)
        val likeness = Likenesses.of(liked, request.style)
        val sounds = liked.tracks.associate { it.role to it.timbre }
        val seeds = Rng(request.seed).fork("parecidas")
        val found = mutableListOf<Song>()
        while (found.size < count) {
            val options = List(2) { compose(request.copy(seed = seeds.nextLong(), key = null, seedNotes = null), likeness, sounds) }
            val melodies = (found + liked).map { it.track(Role.MELODY)?.notes }
            found += options.filter { it.track(
                Role.MELODY,
            )?.notes !in melodies }.ifEmpty { options }.minBy { Likenesses.distance(it, liked) }
        }
        return found
    }

    private fun compose(request: ComposeRequest, likeness: Likeness?, sounds: Map<Role, String>): Song {
        val fitted = request.copy(seconds = request.seconds.coerceIn(Forms.SECONDS))
        return bestOf(Rng(fitted.seed).fork(fitted.style.id).fork(fitted.mood.name), fitted.seconds) { rng ->
            render(fitted, Blueprint.plan(fitted, rng), rng, emptyList(), null, likeness, sounds)
        }
    }

    private fun bestOf(rng: Rng, seconds: Int, draft: (Rng) -> Song): Song {
        var best: Song? = null
        var fewest = Int.MAX_VALUE
        var lastError: NoMelody? = null
        repeat(DRAFTS) { i ->
            val song = try {
                draft(rng.fork("rascunho$i"))
            } catch (e: NoMelody) {
                lastError = e
                return@repeat
            }
            val broken = Critic.failures(song, seconds).size
            if (broken == 0) return song
            if (broken < fewest) {
                fewest = broken
                best = song
            }
        }
        return best ?: throw checkNotNull(lastError)
    }

    private fun render(
        request: ComposeRequest, plan: Blueprint, rng: Rng, kept: List<Track>, base: Song?, likeness: Likeness?, sounds: Map<Role, String>,
    ): Song {
        val style = request.style
        val arranger = Arranger(plan, rng.fork("arranjo"), sounds)
        val lockedMelody = kept.firstOrNull { it.role == Role.MELODY }
        val melody = lockedMelody?.notes ?: run {
            val layer = style.layers.first { it.role == Role.MELODY }
            val range = Timbres[arranger.timbre(layer)]!!
            val seeds = request.seedNotes?.takeIf { it.isNotEmpty() }?.let { fold(it, range.low, range.high) }
            MelodyWriter(
                style, request.mood, plan.tonic, plan.kind, plan.line, range.low, range.high - TOP_MARGIN, rng.fork("melodia"), seeds,
                likeness,
            )
                .write(plan.sections)
        }
        val tracks = (kept + arranger.arrange(melody, kept)).sortedBy { it.role.ordinal }
        val places = if (style.club == null) Places.SONG else Places.CLUB
        if (base != null) return AutoMix.mix(base.copy(id = id(request), tracks = tracks, seed = request.seed), places, kept)
        val song = Song(
            id = id(request),
            title = Titles.of(style, request.mood, request.english, rng.fork("título")),
            tracks = tracks,
            lengthTicks = plan.form.lengthTicks,
            tempos = tempos(plan, plan.form.bpm),
            meters = listOf(MeterMark(0, style.beats, style.unit)),
            keys = keys(plan),
            sections = plan.sections.map { SectionMark(it.start, it.kind, it.label) },
            chords = plan.chords.map { ChordMark(it.first, it.second) },
            composer = "Ressoa",
            style = style.id,
            seed = request.seed,
            swing = style.swing,
            swingGrid = style.swingGrid,
            master = style.master,
        )
        // O ralentando muda a duração; o andamento se ajusta para a música caber no tempo pedido.
        val bpm = (plan.form.bpm * TempoMap(song).seconds(song.lengthTicks) / request.seconds)
            .coerceIn(style.bpm.start, maxOf(style.bpm.endInclusive, plan.form.bpm))
            // Na pista, andamento inteiro: é como quem mistura músicas conta.
            .let { if (style.club == null) it else Math.round(it).toDouble() }
        return AutoMix.mix(song.copy(tempos = tempos(plan, bpm)), places)
    }

    private fun id(request: ComposeRequest): String =
        "compor-${request.style.id}-${request.mood.name.lowercase()}-${request.seconds}-${java.lang.Long.toUnsignedString(
            request.seed, 36,
        )}"

    private fun keys(plan: Blueprint): List<KeyMark> {
        val out = mutableListOf(KeyMark(0, plan.key))
        plan.sections.forEach { s ->
            val key = Key((plan.tonic + s.transpose).mod(12), plan.kind.minorish)
            if (key != out.last().key) out += KeyMark(s.start, key)
        }
        return out
    }

    private fun tempos(plan: Blueprint, bpm: Double): List<TempoMark> {
        val base = TempoMark(0, round(bpm))
        if (plan.style.ending != Ending.RITARDANDO) return listOf(base)
        val cell = plan.style.cellTicks
        val from = plan.form.lengthTicks - 2 * cell
        val beat = Song.PPQ * 4 / plan.style.unit
        val beats = cell / beat
        return listOf(base) + (1..beats).map { i ->
            val place = i / beats.toDouble()
            TempoMark(from + i * beat, round(bpm * (1 - 0.32 * place * place)))
        }
    }

    private fun round(bpm: Double): Double = Math.round(bpm * 100) / 100.0

    /**
     * Traz as notas escolhidas para a faixa do instrumento. O desenho fica igual: só muda de oitava, todo mundo junto.
     * Se um salto passar de uma oitava, ou ficar sem compensação, a nota da ponta também troca de oitava.
     */
    private fun fold(seeds: List<Int>, low: Int, high: Int): List<Int> {
        val line = mutableListOf(seeds.first())
        seeds.drop(1).forEach { wanted ->
            val last = line.last()
            var pitch = wanted
            while (pitch - last > 12) pitch -= 12
            while (last - pitch > 12) pitch += 12
            val jump = line.getOrNull(line.size - 2)?.let { last - it } ?: 0
            if (abs(jump) >= LineSolver.BIG_LEAP && (pitch - last) * jump >= 0) pitch = if (jump > 0) last - (last - pitch).mod(
                12,
            ) else last + (pitch - last).mod(12)
            if (abs(jump) >= LineSolver.BIG_LEAP && pitch == last) pitch += if (jump > 0) -12 else 12
            line += pitch
        }
        val middle = (low + 5 + high - 7) / 2.0
        val shift = (-10..10).map { it * 12 }.minBy { s ->
            val outside = line.count { it + s < low || it + s > high - 5 }
            outside * 1000 + abs(s) + maxOf(0.0, abs(line.average() + s - middle) - 9) * 4
        }
        return line.map { it + shift }
    }
}

/** Compara melodias pelo que se percebe de ouvido: desenho e quantidade de notas. */
object Likenesses {
    /** Há melodia bastante na primeira parte A para servir de modelo. A pessoa pode ter apagado um pedaço, ou tudo, no editor. */
    fun hears(song: Song, style: Style): Boolean {
        val section = song.sections.firstOrNull { it.label.startsWith("A") } ?: return false
        val stop = song.sections.firstOrNull { it.tick > section.tick }?.tick ?: song.lengthTicks
        val melody = song.track(Role.MELODY)?.notes.orEmpty().filter { it.start in section.tick until stop }
        return opening(melody, section.tick, style) != null
    }

    /** Onde começa a primeira célula com um motivo, que precisa de duas notas ou mais. */
    private fun opening(melody: List<Note>, start: Int, style: Style): Int? =
        melody.groupBy { (it.start - start) / style.cellTicks }.filterValues { cell -> cell.distinctBy { it.start }.size >= 2 }
            .keys.minOrNull()?.let { start + it * style.cellTicks }

    /** Só vale para uma música em que [hears] ouviu a melodia. */
    fun of(song: Song, style: Style): Likeness {
        val section = song.sections.first { it.label.startsWith("A") }
        val stop = song.sections.firstOrNull { it.tick > section.tick }?.tick ?: song.lengthTicks
        val melody = song.track(Role.MELODY)!!.notes.filter { it.start in section.tick until stop }
        val from = checkNotNull(opening(melody, section.tick, style)) { "sem melodia para imitar" }
        // Se a pessoa empilhou notas, a de cima é a que se canta.
        val first = melody.filter { it.start in from until from + style.cellTicks }.sortedWith(compareBy({ it.start }, { -it.pitch }))
            .distinctBy { it.start }
        val kind = style.modes.filter { it.kind.minorish == song.key.minor }.ifEmpty { style.modes }
            .maxBy { m -> melody.count { (it.pitch - song.key.tonic).mod(12) in m.kind.steps } }.kind
        val scale = Scale(song.key.pitchClass, kind)
        val degrees = first.map { scale.degree(scale.snap(it.pitch))!! }
        val notes = first.mapIndexed { i, n ->
            val next = first.getOrNull(i + 1)?.start ?: (from + style.cellTicks)
            // A nota soa menos que o escrito; volta ao valor cheio da grade.
            val length = minOf(next - n.start, ((n.length + 119) / 120) * 120)
            MotifNote(n.start - from, length, degrees[i] - degrees.first())
        }
        return Likeness(Motif(style.cellTicks, notes), melody.size / ((stop - section.tick) / 480.0), melody.map { it.pitch }.average())
    }

    /** 0 = igual; combina a diferença de contorno com a de densidade. */
    fun distance(a: Song, b: Song): Double {
        val x = contour(a)
        val y = contour(b)
        val shape = x.indices.sumOf { abs(x[it] - y[it]) } / x.size
        val da = density(a)
        val db = density(b)
        return shape / 4 + abs(da - db) / maxOf(da, db)
    }

    /** Altura média em 16 fatias da primeira parte A, contada a partir da média dela. */
    fun contour(song: Song): DoubleArray {
        val section = song.sections.first { it.label.startsWith("A") }
        val stop = song.sections.firstOrNull { it.tick > section.tick }?.tick ?: song.lengthTicks
        val notes = song.track(Role.MELODY)!!.notes.filter { it.start in section.tick until stop }
        val mean = notes.map { it.pitch }.average()
        var last = notes.first().pitch.toDouble()
        return DoubleArray(16) { i ->
            val from = section.tick + (stop - section.tick) * i / 16
            val to = section.tick + (stop - section.tick) * (i + 1) / 16
            notes.filter { it.start in from until to }.takeIf { it.isNotEmpty() }?.let { last = it.map(Note::pitch).average() }
            last - mean
        }
    }

    fun density(song: Song): Double = song.track(Role.MELODY)!!.notes.size / (song.lengthTicks / 480.0)
}

/** Nomes de brincadeira para a música já nascer com título. As duas línguas têm listas na mesma ordem: a semente escolhe o mesmo nome. */
object Titles {
    private val portuguese = mapOf(
        Mood.HAPPY to listOf("do quintal", "de domingo", "da feira", "do balanço", "da primavera"),
        Mood.CALM to listOf("da rede", "do fim de tarde", "da garoa", "da varanda", "do riacho"),
        Mood.DREAMY to listOf("da lua cheia", "das nuvens", "do vaga-lume", "do céu de algodão", "das estrelas"),
        Mood.MYSTERIOUS to listOf("do farol apagado", "da neblina", "do porão", "da coruja", "do corredor"),
        Mood.SAD to listOf("da saudade", "da carta antiga", "da chuva", "da estação vazia", "do adeus"),
        Mood.HEROIC to listOf("do dragão", "da montanha", "do cavaleiro", "da grande viagem", "do castelo"),
        Mood.RESTLESS to listOf("da corrida", "da tempestade", "do relâmpago", "da hora do recreio", "do trem"),
        Mood.FUNNY to listOf("do pato", "da meia furada", "do soluço", "da formiga", "do chapéu voador"),
    )

    private val english = mapOf(
        Mood.HAPPY to listOf("in the backyard", "on a Sunday", "at the fair", "on the swing", "in spring"),
        Mood.CALM to listOf("in the hammock", "at sunset", "in the drizzle", "on the porch", "by the stream"),
        Mood.DREAMY to listOf("of the full moon", "in the clouds", "of the firefly", "of the cotton sky", "of the stars"),
        Mood.MYSTERIOUS to listOf("of the dark lighthouse", "in the mist", "in the cellar", "of the owl", "down the hallway"),
        Mood.SAD to listOf("of longing", "of the old letter", "in the rain", "at the empty station", "of goodbye"),
        Mood.HEROIC to listOf("of the dragon", "of the mountain", "of the knight", "of the great journey", "of the castle"),
        Mood.RESTLESS to listOf("of the race", "in the storm", "of the lightning", "at recess", "of the train"),
        Mood.FUNNY to listOf("of the duck", "of the holey sock", "of the hiccups", "of the ant", "of the flying hat"),
    )

    fun of(style: Style, mood: Mood, inEnglish: Boolean, rng: Rng): String =
        if (inEnglish) "${style.en} ${rng.pick(english.getValue(mood))}" else "${style.pt} ${rng.pick(portuguese.getValue(mood))}"
}
