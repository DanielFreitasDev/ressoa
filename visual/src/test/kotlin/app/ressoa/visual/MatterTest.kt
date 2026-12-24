package app.ressoa.visual

import app.ressoa.engine.AudioEngine
import app.ressoa.engine.SoundBank
import app.ressoa.theory.Kit
import app.ressoa.theory.Note
import app.ressoa.theory.Pitch
import app.ressoa.theory.Role
import app.ressoa.theory.SectionKind
import app.ressoa.theory.SectionMark
import app.ressoa.theory.Song
import app.ressoa.theory.TempoMark
import app.ressoa.theory.Track
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/** Água, Osciloscópio e Placa: o que a música pede da matéria, medido sem desenhar. */
class MatterTest {
    private val beat = Song.PPQ
    private val bar = 4 * beat

    /** Eletrônica a 140 com baixo e subgrave juntos; subida no compasso 2 e drop no 4, aos [DROP] segundos. */
    private fun electronic(melody: Int = 100) = Song(
        id = "forte",
        title = "Forte",
        lengthTicks = 8 * bar,
        tempos = listOf(TempoMark(0, 140.0)),
        sections = listOf(SectionMark(0, SectionKind.A), SectionMark(2 * bar, SectionKind.BUILD), SectionMark(4 * bar, SectionKind.DROP)),
        tracks = listOf(
            Track(
                Role.MELODY,
                "supersaw",
                List(128) { Note(it * beat / 4, beat / 4 - 10, 69 + intArrayOf(0, 3, 7, 10, 12)[it % 5], melody) },
            ),
            Track(Role.PAD, "organ", List(8) { Note(it * bar, bar - 20, 57 + it % 3 * 2, 80) }),
            Track(Role.BASS, "saw", List(64) { Note(it * beat / 2, beat / 2 - 20, 33 + it / 8 % 3 * 2, 110) }),
            Track(Role.SUB, "sine", List(32) { Note(it * beat, beat - 20, 40 + it / 4 % 2 * 3, 110) }),
            Track(
                Role.DRUMS,
                Kit.TR909.id,
                List(16) { Note((it + 16) * beat, 60, 36, 120) } + List(64) { Note(it * beat / 2, 60, 42, 100) },
            ),
        ),
    )

    /** Uma nota a cada 0,6 s e nada mais. */
    private fun piano(velocity: Int) = Song(
        id = "calma",
        title = "Calma",
        lengthTicks = 8 * bar,
        tempos = listOf(TempoMark(0, 100.0)),
        tracks = listOf(Track(Role.MELODY, "sine", List(16) { Note(it * beat, beat - 20, 62 + it * 5 % 13, velocity) })),
    )

    private fun play(song: Song, seconds: Double, each: (SoundFrame, Double) -> Unit) =
        AudioEngine(SoundBank({ error("sem gravações") })).use { engine ->
            assertTrue(engine.song.load(song))
            engine.song.play()
            val probe = SoundProbe(engine)
            for (i in 0 until (seconds * 120).toInt()) {
                engine.render(STEP)
                each(probe.update(engine.frames, STEP / 48_000f), (i + 1) / 120.0)
            }
        }

    private class Sent : Uniforms {
        val lists = HashMap<String, FloatArray>()
        val numbers = HashMap<String, Float>()
        override fun set(name: String, x: Float) { numbers[name] = x }
        override fun set(name: String, x: Float, y: Float) = Unit
        override fun set(name: String, x: Float, y: Float, z: Float) = Unit
        override fun set(name: String, x: Float, y: Float, z: Float, w: Float) = Unit
        override fun set(name: String, size: Int, values: FloatArray) { lists[name] = values.copyOf() }
    }

    /** Uma fonte da água como o shader a recebe. */
    private class Ring(val x: Float, val y: Float, val number: Float, val strength: Float, val color: List<Float>)

    private fun rings(sent: Sent): List<Ring> = List(sent.numbers.getValue("uSources").toInt()) { i ->
        val place = sent.lists.getValue("uPlace")
        val wave = sent.lists.getValue("uWave")
        // Quanto ainda se vê do anel que ela soltou por último. O canto da tela mais longe fica a menos de três unidades.
        val left = if (wave[i * 4 + 2] > 3f) 0f else wave[i * 4] * exp(-wave[i * 4 + 2] * wave[i * 4 + 3])
        Ring(place[i * 4], place[i * 4 + 1], place[i * 4 + 2], left, List(3) { sent.lists.getValue("uColor")[i * 4 + it] })
    }

    @Test
    fun `nenhuma fonte da agua e cortada nem troca de cor no meio do caminho`() {
        val water = WaterEffect()
        val settings = StageSettings()
        val space = StageSpace().apply { fit(settings, 1440, 3120, bleeds = true) }
        val sent = Sent()
        var before = emptyList<Ring>()
        var busiest = 0
        play(electronic(), 13.0) { frame, at ->
            water.update(frame, settings, space, sent)
            val now = rings(sent)
            busiest = max(busiest, now.size)
            for (ring in before) {
                val same = now.minByOrNull {
                    hypot(it.x - ring.x, it.y - ring.y) + abs(it.number / ring.number - 1) + abs(it.strength - ring.strength)
                }
                val found = same != null && hypot(same.x - ring.x, same.y - ring.y) < 0.1f && abs(same.number / ring.number - 1) < 0.1f
                assertTrue(found || ring.strength < 0.05f, "aos $at s sumiu uma fonte de força ${ring.strength}")
                // A onda do drop toma a cor do baixo que chega uns milésimos depois dela.
                if (found && ring.strength > 0.1f && abs(at - DROP) > 0.3) {
                    val change = ring.color.indices.sumOf { abs(ring.color[it] - same.color[it]).toDouble() }
                    assertTrue(change < 0.05, "aos $at s uma fonte mudou de cor de uma vez")
                }
            }
            before = now
        }
        assertTrue(busiest in 4..12, "a música cheia acendeu $busiest fontes")
    }

    @Test
    fun `em um palco baixo a agua continua nascendo dentro dele`() {
        // A medida de Criar no celular: a melodia pingava a 20 pontos da borda, e metade dos anéis ficava embaixo do título.
        val settings = StageSettings().apply { floatArrayOf(0f, 308f, 1440f, 1100f).copyInto(focus) }
        val space = StageSpace().apply { fit(settings, 1440, 3120, bleeds = true) }
        val room = space.y(1100f) - space.y(308f)
        val inside = space.y(308f) + 0.15f * room..space.y(1100f) - 0.15f * room
        val water = WaterEffect()
        val sent = Sent()
        for (song in listOf(electronic(), piano(100))) play(song, 8.0) { frame, at ->
            water.update(frame, settings, space, sent)
            for (ring in rings(sent)) assertTrue(ring.y in inside, "aos $at s uma fonte nasceu em ${ring.y}, fora de $inside")
            val rest = sent.lists.getValue("uRings")[1]
            assertTrue(rest in inside, "aos $at s o pó descansaria em volta de $rest, fora de $inside")
        }
    }

    @Test
    fun `baixo e subgrave disputando nao trocam o grave da agua`() {
        val deep = DeepVoice()
        val frame = SoundFrame().apply { voiceCount = 2; delta = 1 / 120f }
        val (bass, sub) = frame.voices
        bass.apply { role = Role.BASS; hz = Pitch.midiToHz(40.0) }
        sub.apply { role = Role.SUB; hz = Pitch.midiToHz(33.0) }
        var changes = 0
        var note = -1
        repeat(240) {
            bass.level = if (it % 2 == 0) 0.6f else 0.5f
            sub.level = if (it % 2 == 0) 0.5f else 0.6f
            deep.update(frame)
            if (deep.note != note) changes++
            note = deep.note
        }
        assertEquals(1, changes, "o mais forte mudava a cada quadro, e a água foi atrás")
        // Quando o baixo muda de nota de verdade, a água vai junto.
        val other = if (note == 40) bass else sub
        other.hz = Pitch.midiToHz(note + 5.0)
        other.level = 0.7f
        repeat(18) { deep.update(frame) }
        assertEquals(note + 5, deep.note)
    }

    /** Altura média do traço entre dois instantes, na régua de -1 a 1. */
    private fun height(song: Song, vararg spans: ClosedFloatingPointRange<Double>): List<Float> {
        val trace = WaveTrace()
        val music = MusicTrace(512)
        val sum = FloatArray(spans.size)
        val count = IntArray(spans.size)
        play(song, spans.maxOf { it.endInclusive }) { frame, at ->
            trace.push(frame)
            music.update(frame, trace, frame.delta)
            val tall = music.heights.max() - music.heights.min()
            spans.forEachIndexed { i, span -> if (at in span) { sum[i] += tall; count[i]++ } }
        }
        return sum.indices.map { sum[it] / count[it] }
    }

    @Test
    fun `o drop e o maior desenho do osciloscopio e musica baixa faz um traco baixo`() {
        val (build, slam) = height(electronic(), DROP - 1.0..DROP, DROP + 0.08..DROP + 0.6)
        val (loud) = height(piano(127), 1.0..8.0)
        val (soft) = height(piano(25), 1.0..8.0)
        println("altura do traço: subida %.2f, drop %.2f, piano forte %.2f, piano baixinho %.2f".format(build, slam, loud, soft))
        assertTrue(slam > build * 1.05f, "o drop ($slam) não passa da subida ($build)")
        assertTrue(soft < loud * 0.7f, "baixinho ($soft) parece tão alto quanto forte ($loud)")
    }

    @Test
    fun `agudo mostra ao menos o dobro de ciclos do grave`() {
        assertTrue(MusicTrace.cycles(1500.0) > 2 * MusicTrace.cycles(45.0))
        assertTrue(MusicTrace.cycles(20.0) >= 1.0 && MusicTrace.cycles(22_000.0) <= 8.0)
    }

    @Test
    fun `no quadro do drop a placa ja tem a figura nova`() {
        val modes = PlateModes()
        var sections = 0
        var checked = false
        play(electronic(), DROP + 0.5) { frame, at ->
            val before = modes.figureHz
            modes.update(frame)
            if (frame.sectionCount != sections && frame.section == SectionKind.DROP) {
                checked = true
                assertTrue(modes.figureHz < before, "aos $at s a figura continuou fina: $before e ${modes.figureHz} Hz")
                assertEquals(0f, modes.figureAge)
            }
            sections = frame.sectionCount
        }
        assertTrue(checked, "o drop não chegou")
    }

    @Test
    fun `em um piano calmo a placa troca com as notas`() {
        val modes = PlateModes()
        var changes = 0
        var before = 0.0
        play(piano(70), 9.0) { frame, _ ->
            modes.update(frame)
            if (modes.figureHz != before) changes++
            before = modes.figureHz
        }
        assertTrue(changes >= 12, "quinze notas mudaram a figura só $changes vezes")
    }

    /** Diferença entre a figura e o espelho dela na diagonal, de 0 a 1. */
    private fun lopsided(vararg hz: Double): Double {
        val modes = PlateModes()
        val frame = SoundFrame().apply { delta = 1 / 60f; voiceCount = hz.size }
        hz.forEachIndexed { i, f -> frame.voices[i].apply { this.hz = f; level = 0.8f; tone = true } }
        repeat(120) { modes.update(frame) }
        var apart = 0.0
        var total = 0.0
        for (i in 0..40) for (k in 0 until i) {
            val a = abs(modes.displacement(i / 40.0, k / 40.0))
            val b = abs(modes.displacement(k / 40.0, i / 40.0))
            apart += abs(a - b)
            total += max(a, b)
        }
        return apart / total
    }

    @Test
    fun `acorde tenso entorta a figura e nota sozinha continua simetrica`() {
        val alone = lopsided(261.6)
        val calm = lopsided(261.6, 329.6, 392.0)
        val tense = lopsided(261.6, 277.2, 370.0)
        println("torção da figura: nota %.3f, acorde maior %.3f, acorde tenso %.3f".format(alone, calm, tense))
        assertTrue(alone < 1e-3, "a figura de uma nota só mudou: $alone")
        assertTrue(calm < 0.02 && tense > 0.15, "acorde calmo $calm e tenso $tense parecem iguais")
    }

    private val turns = List(200) { it / 200f }

    @Test
    fun `de uma nota a outra cada grao tem uma das duas cores, e nenhuma terceira`() {
        for (step in 1..11) {
            val tint = NoteTint()
            val from = StageTheme.DARK.note(59.0)
            val to = StageTheme.DARK.note(59.0 + step)
            tint.follow(from, FRAME)
            var both = 0
            var before = 0
            repeat(60) {
                tint.follow(to, FRAME)
                val seen = turns.map(tint::of)
                assertEquals(emptySet(), seen.toSet() - from - to, "a $step semitons apareceu uma terceira cor")
                val changed = seen.count { it == to }
                assertTrue(changed >= before, "a $step semitons um grão voltou à cor antiga")
                before = changed
                if (changed in 20..180) both++
            }
            assertTrue(both >= 15, "a $step semitons as duas cores só convivem por $both quadros")
            assertEquals(setOf(to), turns.map(tint::of).toSet())
            assertEquals(to, tint.color)
        }
    }

    @Test
    fun `notas mais rapidas que a troca nao inventam cor`() {
        val notes = List(12) { StageTheme.LIGHT.note(60.0 + it * 5 % 12) }
        val tint = NoteTint()
        var played = 0
        for (note in notes) {
            played++
            repeat(4) {
                tint.follow(note, FRAME)
                assertEquals(emptySet(), turns.map(tint::of).toSet() - notes.take(played).toSet())
            }
        }
        repeat(40) { tint.follow(notes.last(), FRAME) }
        assertEquals(notes.last(), tint.color)
    }

    @Test
    fun `a altura que escorrega de uma nota a outra nao mostra as do meio`() {
        val (from, to) = StageTheme.DARK.note(59.0) to StageTheme.DARK.note(64.0)
        val tint = NoteTint()
        tint.follow(from, FRAME)
        for (midi in listOf(60.5, 62.5, 63.6)) {
            tint.follow(StageTheme.DARK.note(midi), FRAME)
            assertEquals(setOf(from), turns.map(tint::of).toSet())
        }
        repeat(60) {
            tint.follow(to, FRAME)
            assertEquals(emptySet(), turns.map(tint::of).toSet() - from - to)
        }
        assertEquals(to, tint.color)
    }

    @Test
    fun `um dedo que arrasta a frequencia leva a cor junto`() {
        val tint = NoteTint()
        for (k in 0..120) {
            val now = StageTheme.DARK.note(48.0 + k / 10.0)
            tint.follow(now, FRAME)
            assertEquals(setOf(now), turns.map(tint::of).toSet())
        }
    }

    private companion object {
        const val FRAME = 1f / 120
        const val STEP = 400
        const val DROP = 4 * 4 * 60.0 / 140
    }
}
