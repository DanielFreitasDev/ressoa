package app.ressoa.feature.factory

import app.ressoa.data.SongOrigin
import app.ressoa.engine.Motion
import app.ressoa.engine.ToneSettings
import app.ressoa.engine.ToneVoice
import app.ressoa.engine.WaveKind
import app.ressoa.engine.factory.FilterStyle
import app.ressoa.engine.factory.Knob
import app.ressoa.engine.factory.SavedTimbre
import app.ressoa.engine.factory.SwayStyle
import app.ressoa.engine.factory.TimbreDesign
import app.ressoa.engine.factory.ToyNote
import app.ressoa.engine.factory.ToyTimbre
import app.ressoa.playback.SongDeck
import app.ressoa.theory.Note
import app.ressoa.theory.Pitch
import app.ressoa.theory.Role
import app.ressoa.theory.Song
import app.ressoa.theory.Track
import java.util.concurrent.TimeUnit
import kotlin.math.abs
import kotlin.math.log10
import kotlin.math.roundToInt
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertIs
import kotlin.test.assertNotEquals
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertSame
import kotlin.test.assertTrue
import kotlinx.coroutines.runBlocking
import org.junit.After
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.shadows.ShadowLooper

/** A Fábrica por trás da tela. Os sons são medidos no motor de verdade, pelo mesmo caminho do dedo no piano. */
@RunWith(RobolectricTestRunner::class)
class FactoryStateTest {
    private val bench = TestBench()
    private val state = bench.state
    private val c4 = Pitch.midiToHz(60.0)

    @After
    fun fecha() = bench.close()

    /** Um som simples para medir: serra ou seno, sem nada em volta. */
    private fun plain(bars: List<Float> = List(TimbreDesign.BARS) { 1f / (it + 1) }) {
        bench.open()
        bench.turn {
            setBars(bars)
            set(FilterStyle.OFF)
            set(Knob.ROOM to 0f, Knob.SUSTAIN to 1f, Knob.ATTACK to 0.005f, Knob.RELEASE to 0.05f)
        }
    }

    private val sine = List(TimbreDesign.BARS) { if (it == 0) 1f else 0f }

    /** Mede com o controle baixo e alto. O resultado sai na saída do teste, para conferir a olho. */
    private fun compare(
        knob: Knob, low: Float, high: Float, held: Double = 1.0, note: Int = 60, measure: Ear.() -> Double,
    ): Pair<Double, Double> {
        bench.turn { set(knob to low) }
        val a = bench.hear(note, held).measure()
        bench.turn { set(knob to high) }
        val b = bench.hear(note, held).measure()
        println("%-14s de %-7s a %-7s mede %.4f e depois %.4f".format(knob, low, high, a, b))
        return a to b
    }

    private fun Pair<Double, Double>.grows(times: Double, what: String) = assertTrue(second > first * times, "$what: de $first a $second")

    @Test
    fun `timbre estragado no banco fica de fora e os outros abrem`() {
        runBlocking {
            bench.data.timbres.save("Bom", SavedTimbre.DESIGN, TimbreDesign().toJson())
            bench.data.timbres.save("Sem onda", SavedTimbre.TONE, """{"voices":[]}""")
            bench.data.timbres.save("Outro bom", SavedTimbre.TONE, """{"voices":[{"wave":"SQUARE"}]}""")
        }
        bench.waitFor("os timbres abrirem") { state.shelf.size == 2 }
        assertEquals(setOf("Bom", "Outro bom"), state.shelf.map { it.timbre.name }.toSet())
    }

    @Test
    fun `cada barra muda o proprio harmonico`() {
        plain(sine)
        val before = bench.hear().tone(c4 * 5, 0.3, 0.9)
        bench.turn { setBar(4, 0.5f) }
        val after = bench.hear()
        assertTrue(after.tone(c4 * 5, 0.3, 0.9) > before * 50 + 1e-4)
        assertEquals(0.5, after.tone(c4 * 5, 0.3, 0.9) / after.tone(c4, 0.3, 0.9), 0.03)
        bench.turn { setBar(4, 0f) }
        assertTrue(bench.hear().let { it.tone(c4 * 5, 0.3, 0.9) / it.tone(c4, 0.3, 0.9) } < 0.002)
    }

    @Test
    fun `os quatro pontos do envelope mudam o comeco, a queda, o meio e o fim`() {
        plain()
        // O volume nos primeiros 50 ms, em parte do que a nota alcança.
        compare(Knob.ATTACK, 0.5f, 0.005f) { level(0.01, 0.06) / level(0.7, 0.95) }.grows(3.0, "entrada")
        bench.turn { set(Knob.SUSTAIN to 0f) }
        compare(Knob.DECAY, 0.1f, 3f) { level(0.4, 0.6) }.grows(3.0, "queda")
        bench.turn { set(Knob.DECAY to 0.1f) }
        compare(Knob.SUSTAIN, 0.2f, 1f) { level(0.7, 0.95) / level(0.0, 0.05) }.grows(2.0, "volume preso")
        compare(Knob.RELEASE, 0.05f, 2f) { level(1.2, 1.5) }.grows(10.0, "ao soltar")
    }

    @Test
    fun `o filtro muda o brilho`() {
        plain()
        // Sem filtro, a medida vem antes de qualquer nota filtrada: veja o teste seguinte.
        val open = bench.hear().brightness(c4, 0.3, 0.9)
        bench.turn { set(FilterStyle.LOW); set(Knob.FOLLOW to 0f, Knob.RESONANCE to 0f) }
        compare(Knob.CUT, 400f, 6000f) { brightness(c4, 0.3, 0.9) }.grows(2.0, "corte")
        bench.turn { set(Knob.CUT to (c4 * 6).toFloat()) }
        compare(Knob.RESONANCE, 0f, 0.6f) { tone(c4 * 6, 0.3, 0.9) / tone(c4, 0.3, 0.9) }.grows(3.0, "assobio")
        bench.turn { set(Knob.RESONANCE to 0f, Knob.CUT to 900f) }
        compare(Knob.FOLLOW, 0f, 1f, note = 84) { brightness(c4 * 4, 0.3, 0.9) }.grows(1.5, "acompanha")
        bench.turn { set(Knob.CUT to 400f, Knob.SWEEP_TIME to 0.5f) }
        compare(Knob.SWEEP, 0f, 4f) { brightness(c4, 0.0, 0.15) }.grows(1.5, "abre no ataque")
        compare(Knob.SWEEP_TIME, 0.03f, 3f) { brightness(c4, 0.3, 0.5) }.grows(1.5, "tempo até voltar")
        bench.turn { set(Knob.SWEEP to 0f, Knob.CUT to 1500f) }
        fun of(style: FilterStyle): Double {
            bench.turn { set(style) }
            return bench.hear().brightness(c4, 0.3, 0.9)
        }
        val low = of(FilterStyle.LOW)
        val high = of(FilterStyle.HIGH)
        assertTrue(low < open && open < high, "só o grave $low, tudo $open, só o agudo $high")
        assertTrue(of(FilterStyle.BAND) in low..high)
    }

    @Test
    fun `tudo deixa passar tudo mesmo depois de uma nota filtrada`() {
        plain()
        val open = bench.hear().brightness(c4, 0.3, 0.9)
        bench.turn { set(FilterStyle.LOW); set(Knob.CUT to 400f) }
        bench.hear()
        bench.turn { set(FilterStyle.OFF) }
        assertEquals(open, bench.hear().brightness(c4, 0.3, 0.9), 0.02)
    }

    @Test
    fun `os movimentos balancam a altura, o volume e o brilho`() {
        plain(sine)
        bench.turn { set(Knob.VIBRATO_SPEED to 5f) }
        compare(Knob.VIBRATO, 0f, 1f, held = 2.0) { pitches(0.8, 1.9).swing() }.grows(20.0, "vibrato")
        compare(Knob.VIBRATO_SPEED, 2f, 8f, held = 2.5) { pitches(0.9, 2.4).turns().toDouble() }.let { (slow, fast) ->
            assertEquals(3.0, slow, 1.0)
            assertEquals(12.0, fast, 1.0)
        }
        bench.turn { set(Knob.VIBRATO to 0f, Knob.SWAY_SPEED to 4f) }
        compare(Knob.SWAY_VOLUME, 0f, 0.8f, held = 2.0) { levels(0.8, 1.9).swing() }.grows(5.0, "volume que balança")
        compare(Knob.SWAY_SPEED, 2f, 8f, held = 2.5) { levels(0.4, 2.4).turns().toDouble() }.let { (slow, fast) ->
            assertEquals(4.0, slow, 1.0)
            assertEquals(16.0, fast, 1.0)
        }
        fun steepest() = bench.hear(held = 2.0).levels(0.5, 1.9, 0.01).zipWithNext { a, b -> abs(a - b) }.max()
        val smooth = steepest()
        bench.turn { set(SwayStyle.ON_OFF) }
        assertTrue(steepest() > smooth * 1.5, "liga e desliga muda de uma vez")
        bench.turn {
            setBars(List(TimbreDesign.BARS) { 1f / (it + 1) })
            set(FilterStyle.LOW)
            set(SwayStyle.SMOOTH)
            set(Knob.SWAY_VOLUME to 0f, Knob.SWAY_SPEED to 2f, Knob.CUT to 1500f)
        }
        compare(Knob.SWAY_BRIGHT, 0f, 2.5f, held = 2.0) { (0..9).map { brightness(c4, 0.8 + it * 0.1, 0.9 + it * 0.1) }.swing() }
            .grows(4.0, "brilho que balança")
    }

    @Test
    fun `os efeitos engrossam, sujam e abrem o som`() {
        plain(sine)
        compare(Knob.DIRT, 0f, 0.8f) { brightness(c4, 0.3, 0.9) + 0.001 }.grows(20.0, "sujeira")
        bench.turn { set(Knob.DIRT to 0f) }
        compare(Knob.METAL, 0f, 0.8f) { between(c4, 0.05, 0.9) + 1e-6 }.grows(20.0, "metal")
        bench.turn { set(Knob.METAL to 0f) }
        compare(Knob.BREATH, 0f, 0.8f) { between(c4, 0.05, 0.9) + 1e-6 }.grows(20.0, "sopro")
        bench.turn { set(Knob.BREATH to 0f, Knob.SPREAD to 0.6f) }
        compare(Knob.UNISON, 1f, 7f) { width(0.3, 0.9) + 1e-4 }.grows(20.0, "uníssono")
        compare(Knob.SPREAD, 0.05f, 1f) { width(0.3, 0.9) }.grows(1.3, "abertura")
        bench.turn { set(Knob.UNISON to 1f) }
        compare(Knob.ROOM, 0f, 0.8f) { level(1.3, 1.9) + 1e-6 }.grows(20.0, "sala")
        bench.turn { set(Knob.ROOM to 0f) }
        compare(Knob.ECHO, 0f, 0.8f) { level(1.3, 1.9) + 1e-6 }.grows(20.0, "eco")
        bench.turn { set(Knob.ECHO to 0f) }
        compare(Knob.CHORUS, 0f, 0.8f) { width(0.3, 0.9) + 1e-4 }.grows(10.0, "coro")
    }

    @Test
    fun `mexer com a frase tocando muda o som em seguida, sem recomecar e sem estalo`() {
        plain()
        bench.turn { set(FilterStyle.LOW); set(Knob.CUT to 300f, Knob.ATTACK to 0.01f, Knob.RELEASE to 0.1f) }
        state.settle()
        state.toggle()
        bench.waitFor("a frase") { state.deck.playing.value && bench.hub.engine.song.state.value.loop != null }
        val engine = bench.hub.engine
        val song = engine.song.state.value.song
        val dark = engine.render(Ear.RATE * 2)
        val ticks = ArrayList<Double>()
        val moving = ArrayList<Float>()
        for (i in 1..40) {
            bench.turn { set(Knob.CUT to 300f + 100f * i) }
            moving += engine.render(2_400).asList()
            engine.song.refresh(engine.frames)
            ticks += engine.song.position.value.tick
        }
        assertSame(song, engine.song.state.value.song, "a frase não pode ser trocada")
        // 50 ms de cada vez, no andamento da frase; a única volta é a do fim do trecho.
        assertTrue(ticks.zipWithNext().count { (a, b) -> b < a } <= 1, "a frase recomeçou: $ticks")
        val step = 0.05 * 104 / 60 * 480
        assertTrue(ticks.zipWithNext().filter { (a, b) -> b > a }.all { (a, b) -> abs(b - a - step) < 1.0 })
        val bright = engine.render(Ear.RATE * 2)
        fun edge(sound: FloatArray) = Ear(sound).jolt() / Ear(sound).level(0.0, 2.0)
        val calm = maxOf(edge(dark), edge(bright))
        println("estalo: ${edge(dark)} parado no escuro, ${edge(bright)} no claro, ${edge(moving.toFloatArray())} mexendo")
        assertTrue(edge(moving.toFloatArray()) < calm * 1.3)
        assertTrue(edge(bright) > edge(dark) * 2, "o corte mudou")
        // Meio segundo basta para o próximo toque já vir com o som novo.
        bench.turn { set(Knob.CUT to 300f) }
        engine.render(Ear.RATE / 2)
        assertEquals(edge(dark), edge(engine.render(Ear.RATE * 2)), edge(dark) * 0.3)
    }

    @Test
    fun `a bancada nao mexe na musica de outra area`() {
        plain()
        val other = SongDeck(bench.hub, bench.scope, {}, { 60.0 })
        other.open(Phrase.of(60, "outra"))
        bench.waitFor("a outra música") { other.state.value.song != null && !other.state.value.loading && other.playing.value }
        val engine = bench.hub.engine
        engine.render(100)
        val before = Ear(engine.render(Ear.RATE)).level(0.0, 1.0)
        bench.turn { setBars(sine.map { it * 0.02f }); set(FilterStyle.HIGH); set(Knob.CUT to 16_000f) }
        assertTrue(engine.song.state.value.song === other.state.value.song)
        val after = Ear(engine.render(Ear.RATE)).level(0.0, 1.0)
        assertTrue(after > before * 0.5, "a outra música mudou de som: de $before a $after")
        other.toggle()
    }

    @Test
    fun `inventar, variar e desfazer`() {
        bench.open()
        val first = state.bench
        assertFalse(state.canUndo)
        state.invent()
        assertTrue(state.making)
        bench.waitInventor()
        val made = state.bench
        assertNotEquals(first.craft, made.craft)
        assertTrue(assertNotNull(made.name).pt.isNotBlank() && made.name.en.isNotBlank())

        state.vary()
        assertTrue(state.varying && state.relatives.isEmpty())
        bench.waitInventor()
        assertEquals(4, state.relatives.map { it.bench.craft }.toSet().size)
        assertEquals(made, state.bench, "ver os parentes não troca o timbre")
        state.choose(1)
        state.choose(3)
        assertEquals(state.relatives[3].bench, state.bench)
        state.undo()
        assertEquals(made, state.bench, "desfazer volta ao de antes dos parentes, e não ao parente anterior")
        assertTrue(state.varying)
        state.choose(2)
        state.show(FactoryTab.FILTER)
        assertFalse(state.varying)
        state.set(Knob.CUT to 500f)
        state.set(Knob.CUT to 700f)
        state.settle()
        state.undo()
        state.undo()
        assertEquals(made, state.bench, "o arrasto inteiro é um passo")
        state.undo()
        assertEquals(first, state.bench)
        assertFalse(state.canUndo)
    }

    private fun shelfOf(count: Int) = bench.waitFor("$count na lista") { state.shelf.size == count }

    @Test
    fun `guardar e abrir de novo da o mesmo timbre`() {
        bench.open()
        state.invent()
        bench.waitInventor()
        state.set(Knob.CUT to 1234f)
        state.settle()
        state.save("  Sino do mar ")
        shelfOf(1)
        bench.waitFor("guardado") { state.saved }
        val design = assertNotNull(state.design)
        val id = assertNotNull(state.bench.id)

        // Como em outra abertura do app: outro estado, o mesmo disco.
        val again = FactoryState(bench.hub, bench.data, bench.scope, bench.sounds)
        again.open(id)
        bench.waitFor("abrir") { again.bench.id == id && again.saved }
        assertEquals(design, again.design)
        assertEquals("Sino do mar", again.bench.name?.pt)
        assertNotEquals(bench.hub.bank.sound("user:nenhum").handle, bench.hub.bank.sound(id).handle)
    }

    @Test
    fun `o banco aprende os timbres guardados quando o app abre e quando eles mudam`() {
        val id = runBlocking { bench.data.timbres.save("Grave", SavedTimbre.DESIGN, TimbreDesign().toJson()) }
        shelfOf(1)
        val first = bench.hub.bank.sound(id).handle
        runBlocking { bench.data.timbres.save("Grave", SavedTimbre.DESIGN, TimbreDesign().with(Knob.CUT, 200f).toJson(), id) }
        bench.waitFor("o som novo no banco") { bench.hub.bank.sound(id).handle != first }
        val second = bench.hub.bank.sound(id).handle
        state.rename(state.shelf.single().timbre, "Bem grave")
        bench.waitFor("o nome novo") { state.shelf.single().timbre.name == "Bem grave" }
        assertEquals(second, bench.hub.bank.sound(id).handle, "mudar só o nome não refaz o som")
    }

    @Test
    fun `mesmo nome troca, outro nome cria, e ninguem apaga um terceiro`() {
        bench.open()
        state.save("Sino")
        shelfOf(1)
        bench.waitFor("guardado") { state.saved }
        state.set(Knob.CUT to 900f)
        state.settle()
        assertFalse(state.saved)
        assertTrue(state.replaces("sino"))
        assertFalse(state.replaces("Flauta"))
        state.save("Sino")
        bench.waitFor("trocado") { state.saved }
        assertEquals(1, state.shelf.size)
        state.save("Flauta")
        bench.waitFor("renomeado") { state.shelf.single().timbre.name == "Flauta" }
        state.set(Knob.CUT to 1900f)
        state.settle()
        state.save("Sino")
        shelfOf(2)
        bench.waitFor("guardado") { state.saved }
        // Um som novo com o nome de outro que já existe ganha um número.
        state.invent()
        bench.waitInventor()
        state.save("Flauta")
        shelfOf(3)
        assertEquals(setOf("Flauta", "Sino", "Flauta 2"), state.shelf.map { it.timbre.name }.toSet())
    }

    @Test
    fun `duplicar, apagar e desfazer`() {
        bench.open()
        state.save("Sino")
        shelfOf(1)
        val original = state.shelf.single().timbre
        state.duplicate(original)
        shelfOf(2)
        val copy = state.shelf.single { it.timbre.id != original.id }.timbre
        assertEquals("Sino 2", copy.name)
        assertEquals(original.json, copy.json)
        state.erase(original)
        shelfOf(1)
        assertFalse(state.saved, "o da bancada deixou de estar guardado")
        state.restore()
        shelfOf(2)
        assertNull(state.erased)
        assertTrue(state.shelf.any { it.timbre.id == original.id && it.timbre.name == "Sino" && it.timbre.json == original.json })
        assertTrue(state.saved)
    }

    @Test
    fun `abrir um timbre igual ao da bancada tambem toca a previa`() {
        bench.open()
        state.save("Sino")
        shelfOf(1)
        state.duplicate(state.shelf.single().timbre)
        shelfOf(2)
        val copy = state.shelf.single { it.timbre.name == "Sino 2" }.timbre
        state.open(copy.id, listen = true)
        bench.waitFor("a prévia") { state.hand == state.bench.note }
        assertEquals(copy.id, state.bench.id)
        ShadowLooper.idleMainLooper(4, TimeUnit.SECONDS)
        assertNull(state.hand)
        // Nada fica devendo: mexer em um controle depois não solta outra prévia.
        bench.turn { set(Knob.CUT to 700f) }
        assertNull(state.hand)
    }

    @Test
    fun `um timbre de versao mais nova aparece na lista e nao derruba nada`() {
        val id = runBlocking { bench.data.timbres.save("Futuro", "granular", "{}") }
        shelfOf(1)
        assertNull(state.shelf.single().craft)
        state.open(id)
        bench.waitFor("nada") { state.bench.id == null }
    }

    private val tone = ToneSettings(
        listOf(ToneVoice(wave = WaveKind.SAW_UP, hz = 220.0, gain = 0.8f), ToneVoice(wave = WaveKind.TRIANGLE, hz = 330.7, gain = 0.3f)),
    )

    @Test
    fun `virar nota soa como a area Frequencia`() {
        bench.hub.engine.setTone(tone)
        bench.hub.playTone(true)
        bench.hub.engine.render(Ear.RATE / 2)
        val area = Ear(bench.hub.engine.render(Ear.RATE))
        val untouched = state.bench
        val id = bench.receive(Craft.Tone(tone), "Serra em Lá3")
        assertFalse(bench.hub.tonePlaying.value, "o som contínuo dá lugar às notas")
        assertEquals(untouched, state.bench, "quem trabalhava em outro timbre não o perde")
        bench.change { open(id) }
        assertIs<Craft.Tone>(state.bench.craft)
        assertEquals(57, state.bench.note)
        val note = bench.hear(state.bench.note)
        val apart = 20 * log10(note.tone(220.0, 0.3, 0.9) / area.tone(220.0, 0.1, 0.9))
        for (n in 2..20) {
            val off = 20 * log10(note.tone(220.0 * n, 0.3, 0.9) / area.tone(220.0 * n, 0.1, 0.9)) - apart
            assertEquals(0.0, off, 1.0, "harmônico $n")
        }
        // De novo o mesmo som: é o mesmo timbre.
        assertEquals(id, bench.receive(Craft.Tone(tone), "Serra em Lá3"))
        shelfOf(1)
        assertEquals("Serra em Lá3", state.shelf.single().timbre.name)
        assertTrue(state.saved)
    }

    @Test
    fun `dois toques seguidos em Virar nota guardam um timbre so`() {
        val ids = mutableListOf<String>()
        repeat(2) { state.receive(Craft.Tone(tone), "Serra") { ids += it } }
        bench.waitFor("os dois") { ids.size == 2 }
        assertEquals(ids[0], ids[1])
        shelfOf(1)
    }

    @Test
    fun `uma brincadeira vira nota, toca no teclado e nao tem barras`() {
        val laser = ToyNote("laser", 700.0)
        val id = bench.receive(Craft.Toy(laser), "Laser")
        // O banco já sabe tocá-la: Notas abre com o som certo, e não com o neutro.
        assertNotEquals(bench.hub.bank.sound("user:nenhum").handle, bench.hub.bank.sound(id).handle)
        // Em outra altura é outro som, com outro nome.
        bench.receive(Craft.Toy(laser.copy(hz = 900.0)), "Laser")
        shelfOf(2)
        assertEquals(setOf("Laser", "Laser 2"), state.shelf.map { it.timbre.name }.toSet())

        bench.change { open(id) }
        assertEquals(Craft.Toy(laser), state.bench.craft)
        assertEquals(ToyTimbre.key(laser).roundToInt(), state.bench.note)
        assertTrue(state.wave.maxOf { abs(it) } > 0.9f, "a onda dela aparece")
        assertTrue(bench.hear(state.bench.note).level(0.1, 0.9) > 0.01)
        assertNull(state.design)
        val before = state.bench
        state.reshape()
        state.vary()
        assertFalse(state.canVary || state.varying || state.making)
        assertEquals(before, state.bench)
        assertTrue(state.saved)
    }

    @Test
    fun `apagar conta quantas musicas usam o timbre`() {
        val id = runBlocking { bench.data.timbres.save("Sino", SavedTimbre.DESIGN, TimbreDesign().toJson()) }
        shelfOf(1)
        runBlocking {
            for (n in 1..2) {
                val tracks = listOf(Track(Role.MELODY, id, listOf(Note(0, 480, 60, 90))))
                bench.data.songs.save(Song("m$n", "Música $n", tracks, 1_920), SongOrigin.COMPOSED)
            }
        }
        state.erase(state.shelf.single().timbre)
        bench.waitFor("apagado") { state.shelf.isEmpty() }
        assertEquals(2, state.erased?.songs)
        state.restore()
        shelfOf(1)
        assertEquals(id, state.shelf.single().timbre.id)
    }

    @Test
    fun `transformar em barras guarda o timbre da Frequencia como estava`() {
        bench.openReceived(Craft.Tone(tone), "Serra")
        bench.waitFor("aberto") { state.saved }
        val drawn = state.wave
        bench.turn { reshape() }
        val design = assertNotNull(state.design)
        assertNull(state.bench.id)
        // Uma serra: cada harmônico com a força dividida pelo número dele. O triângulo não está em um múltiplo dela e fica de fora.
        for (n in 1..TimbreDesign.BARS) assertEquals(1f / n, design.bars[n - 1], 0.02f)
        assertTrue(drawn.zip(state.wave) { a, b -> abs(a - b) }.max() > 0f)
        state.undo()
        assertIs<Craft.Tone>(state.bench.craft)
        assertTrue(state.saved)
    }

    @Test
    fun `variar um som da Frequencia avisa antes de muda-lo`() {
        bench.openReceived(Craft.Tone(tone), "Serra")
        bench.waitFor("aberto") { state.saved }
        val before = state.bench
        state.vary()
        assertTrue(state.varying)
        assertFalse(state.making, "nada é inventado antes de a pessoa aceitar")
        assertEquals(before, state.bench)
        state.closeRelatives()
        assertEquals(before, state.bench)

        state.vary()
        state.varyAnyway()
        bench.waitInventor()
        assertNotNull(state.design)
        state.undo()
        assertEquals(before, state.bench)
    }

    @Test
    fun `os nomes dos timbres da Frequencia`() {
        val nouns = WaveKind.entries.map { "W${it.ordinal}" }.toTypedArray()
        val moves = arrayOf("%s que varre", "%s que pulsa", "%s que treme", "%s que balança")
        assertEquals("W3 em Lá3", toneName(tone, nouns, moves, "%1\$s em %2\$s", english = false))
        assertEquals("W3 in A3", toneName(tone, nouns, moves, "%1\$s in %2\$s", english = true))
        val moving = tone.copy(motion = Motion(vibrato = Motion.Vibrato(5f, 0.5f)))
        assertEquals("W3 que treme", toneName(moving, nouns, moves, "%1\$s em %2\$s", english = false))
    }

    @Test
    fun `riscar as barras nao pula nenhuma e quase zero e zero`() {
        val flat = List(32) { 0f }
        val up = rake(flat, 2.5f, 0.2f, 12.5f, 1f)
        assertTrue((2..12).all { up[it] > 0 } && up[1] == 0f && up[13] == 0f)
        rake(flat, 12.5f, 1f, 2.5f, 0.2f).zip(up).forEach { (back, there) -> assertEquals(there, back, 1e-5f) }
        assertEquals(1f, up[12])
        assertEquals(0f, barOf(0.02f))
        for (bar in listOf(0.01f, 0.25f, 0.5f, 1f)) assertEquals(bar, barOf(levelOf(bar)), 1e-5f)
    }
}
