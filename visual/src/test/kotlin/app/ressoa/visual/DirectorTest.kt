package app.ressoa.visual

import app.ressoa.engine.SongCompiler
import app.ressoa.engine.SongPhase
import app.ressoa.engine.SongScore
import app.ressoa.theory.Note
import app.ressoa.theory.Role
import app.ressoa.theory.SectionKind
import app.ressoa.theory.SectionKind.A
import app.ressoa.theory.SectionKind.BREAK
import app.ressoa.theory.SectionKind.BUILD
import app.ressoa.theory.SectionKind.DROP
import app.ressoa.theory.SectionKind.INTRO
import app.ressoa.theory.SectionKind.OUTRO
import app.ressoa.theory.SectionMark
import app.ressoa.theory.Song
import app.ressoa.theory.TempoMap
import app.ressoa.theory.TempoMark
import app.ressoa.theory.Track
import java.io.File
import kotlin.math.roundToInt
import kotlin.random.Random
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNotEquals
import kotlin.test.assertNull
import kotlin.test.assertTrue

class DirectorTest {
    private val bar = Song.PPQ * 4

    /** A 120 batidas por minuto, um compasso dura 2 s. */
    private fun score(id: String, vararg sections: Pair<SectionKind, Int>, kit: String? = "kit-909"): SongScore {
        var at = 0
        val marks = sections.map { (kind, bars) -> SectionMark(at, kind).also { at += bars * bar } }
        val song = Song(
            id = id, title = id, lengthTicks = at, tempos = listOf(TempoMark(0, 120.0)), sections = marks,
            tracks = listOfNotNull(
                Track(Role.MELODY, "sine", List(at / bar) { Note(it * bar, bar / 2, 72, 90) }),
                kit?.let { Track(Role.DRUMS, it, List(at / Song.PPQ) { Note(it * Song.PPQ, 120, 36, 100) }) },
            ),
        )
        return SongCompiler.compile(song).score
    }

    private val club = arrayOf(INTRO to 8, A to 16, BUILD to 4, DROP to 16, BREAK to 8, BUILD to 4, DROP to 16, OUTRO to 8)

    @Test
    fun `a cena troca em cada drop e a ultima e o retrato`() {
        val score = score("festa", *club)
        val scenes = EffectDirector.plan(score)
        val drops = (0 until score.sectionCount).filter { score.sectionKind(it) == DROP }.map { score.sectionStart(it) }
        assertEquals(drops, scenes.filter { it.cut }.map { it.tick })
        assertEquals(EffectId.CONSTELLATION, scenes.last().effect)
        assertEquals(0, scenes.first().tick)
        scenes.zipWithNext { a, b -> assertTrue(a.effect != b.effect && b.tick - a.tick >= 4 * bar, "${a.effect} e ${b.effect}") }
        assertTrue(scenes.map { it.effect }.toSet().size >= 5, "${scenes.map { it.effect }}")
    }

    @Test
    fun `sem bumbo o apice cresce devagar e nao chama o alto-falante`() {
        for (id in listOf("valsa", "noturno", "coral", "sonata", "estudo", "ária")) {
            val scenes = EffectDirector.plan(score(id, *club, kit = null))
            val strong = setOf(EffectId.SPEAKER, EffectId.FIREWORKS)
            assertTrue(scenes.none { it.cut || it.effect in strong }, "$id: ${scenes.map { it.effect }}")
        }
    }

    @Test
    fun `bumbo de orquestra nao vira pista`() {
        val seen = HashSet<EffectId>()
        for (id in listOf("abertura", "galope", "marcha", "dança", "sinfonia", "ópera")) {
            val score = score(id, *club, kit = "kit-orchestra")
            assertTrue(score.hasKicks && !score.isClub)
            val scenes = EffectDirector.plan(score)
            assertTrue(scenes.none { it.cut || it.effect == EffectId.SPEAKER }, "$id: ${scenes.map { it.effect }}")
            scenes.mapTo(seen) { it.effect }
        }
        assertTrue(EffectId.FIREWORKS in seen, "o ápice de orquestra ainda ganha fogos: $seen")
    }

    @Test
    fun `cada musica tem o seu roteiro, sempre o mesmo`() {
        fun effects(id: String) = EffectDirector.plan(score(id, *club)).map { it.effect }
        assertEquals(effects("festa"), effects("festa"))
        assertNotEquals(effects("festa"), effects("baile"))
    }

    @Test
    fun `cantiga curta e musica sem secoes tambem terminam no retrato`() {
        for (bars in listOf(6, 15, 60)) {
            val scenes = EffectDirector.plan(score("sem secoes $bars", A to bars))
            assertEquals(EffectId.CONSTELLATION, scenes.last().effect, "$bars compassos")
            assertTrue(scenes.last().tick in 0..<bars * bar)
        }
    }

    @Test
    fun `musica curta demais para um retrato tem uma cena so`() {
        // Quatro batidas gravadas em Notas e metade dos toques do celular acabam antes de um retrato se completar.
        for (kind in SectionKind.entries) for (bars in 1..3) for (kit in listOf(null, "kit-909")) {
            val scenes = EffectDirector.plan(score("curta $bars", kind to bars, kit = kit))
            assertEquals(listOf(0), scenes.map { it.tick }, "$bars compassos de $kind")
            assertNotEquals(EffectId.CONSTELLATION, scenes.single().effect, "$bars compassos de $kind")
        }
        val tones = File("../songs/src/main/assets/tones").listFiles { file -> file.name != "toques.json" }!!
        assertTrue(tones.size >= 40)
        for (file in tones) {
            val score = SongCompiler.compile(Song.decode(file.readText())).score
            assertEquals(0, EffectDirector.plan(score).first().tick, file.name)
        }
    }

    @Test
    fun `qualquer formato de musica ganha um roteiro que cabe nela`() {
        val random = Random(17)
        repeat(3_000) { round ->
            val sections = List(random.nextInt(0, 7)) { SectionKind.entries.random(random) to random.nextInt(0, 9) }
            var at = random.nextInt(0, 3) * bar
            val marks = sections.map { (kind, bars) -> SectionMark(at, kind).also { at += bars * bar } }
            val length = maxOf(60, at + random.nextInt(-bar, 2 * bar))
            val song = Song(
                id = "forma-$round", title = "", lengthTicks = length, sections = marks,
                tempos = listOf(TempoMark(0, random.nextDouble(40.0, 260.0)), TempoMark(length / 2, random.nextDouble(40.0, 260.0))),
                tracks = listOf(Track(Role.MELODY, "sine", List(length / bar) { Note(it * bar, bar / 2, 72, 90) })),
            )
            val scenes = EffectDirector.plan(SongCompiler.compile(song).score)
            val ticks = scenes.map { it.tick }
            assertEquals(0, ticks.first(), "$sections, $length")
            assertTrue(ticks.zipWithNext().all { (a, b) -> a < b } && ticks.last() <= length, "$ticks em $length: $sections")
        }
    }

    @Test
    fun `todas as musicas do app ganham um roteiro com cenas de bom tamanho`() {
        val lists = setOf("catalogo.json", "eletronica.json", "volumes.json")
        val files = File("../songs/src/main/assets/songs").listFiles { file -> file.name !in lists }!!
        val seen = HashMap<EffectId, Double>()
        for (file in files) {
            val song = Song.decode(file.readText())
            val score = SongCompiler.compile(song).score
            val map = TempoMap(song)
            val scenes = EffectDirector.plan(score)
            val starts = scenes.map { map.seconds(it.tick) } + map.seconds(song.lengthTicks)
            val lengths = starts.zipWithNext { a, b -> b - a }
            assertTrue(scenes.size >= 2 && lengths.all { it in 5.9..62.0 }, "${song.id}: ${lengths.map { it.roundToInt() }}")
            assertTrue(lengths.last() >= 7.9, "${song.id}: o retrato só tem ${lengths.last()} s")
            // Nas de pista, o último drop é o momento mais forte: o retrato só entra depois dele.
            val peak = (0 until score.sectionCount).last().let { i -> (0..i).last { score.sectionStart(it) <= scenes.last().tick } }
            if (song.id.matches(Regex("e[ab]\\d\\d-.*"))) assertTrue(score.sectionKind(peak) != DROP, "${song.id}: retrato em cima do drop")
            scenes.zip(lengths) { scene, seconds -> seen.merge(scene.effect, seconds, Double::plus) }
        }
        val total = seen.values.sum()
        println(seen.entries.sortedByDescending { it.value }.joinToString { "${it.key} ${(it.value / total * 100).roundToInt()}%" })
        assertEquals(EffectId.entries.toSet(), seen.keys, "algum efeito nunca aparece sozinho")
    }

    @Test
    fun `o efeito do drop e chamado antes e tem hora certa para chegar`() {
        val frame = SoundFrame().apply {
            score = score("festa", *club)
            phase = SongPhase.PLAYING
            bpm = 120.0
        }
        val director = EffectDirector()
        val drop = 28 * bar
        frame.tick = drop - 5.0 * Song.PPQ
        val build = director.direct(frame)
        assertEquals(0f, director.inSeconds)
        frame.tick = drop - 2.0 * Song.PPQ
        val next = director.direct(frame)
        assertNotEquals(build, next)
        assertEquals(1f, director.inSeconds, 0.01f)
        assertTrue(director.cut)
        frame.tick = drop.toDouble()
        assertEquals(next, director.direct(frame))
        frame.phase = SongPhase.PAUSED
        frame.tick = drop - 2.0 * Song.PPQ
        assertEquals(build, director.direct(frame), "em pausa, vale a cena do lugar onde a música parou")
    }

    @Test
    fun `em um arquivo, a cena troca na batida quando a musica cresce`() {
        val director = EffectDirector()
        val frame = SoundFrame().apply { fromFile = true; playing = true; delta = 1 / 60f }
        assertNull(EffectDirector().direct(SoundFrame()))
        val changes = ArrayList<Double>()
        var before = director.direct(frame)
        for (i in 1..60 * 60) {
            val t = i / 60.0
            frame.level = if (t < 20) 0.15f else 0.5f
            if (i % 30 == 0) frame.beatCount++
            val now = director.direct(frame)
            if (now != before) changes += t
            before = now
        }
        assertTrue(changes.first() in 20.0..21.5, "trocas em $changes")
        assertTrue(changes.size == 2 && changes.zipWithNext { a, b -> b - a }.all { it > 25 }, "trocas em $changes")
    }

    @Test
    fun `troca marcada termina na hora pedida, e o corte e rapido`() {
        val t = StageTransition(EffectId.PLATE, durationNanos = 800)
        t.request(EffectId.SPEAKER, endNanos = 5_000, cut = true)
        t.ready(EffectId.SPEAKER, 1_000)
        assertEquals(0f, t.progress(t.at(4_799), 4_799))
        assertEquals(0.5f, t.progress(t.at(4_900), 4_900), 0.01f)
        assertEquals(EffectId.SPEAKER, t.at(5_000).to)
        assertTrue(!t.at(5_000).changing)
        t.request(EffectId.WATER, endNanos = 5_100)
        t.ready(EffectId.WATER, 6_000)
        assertEquals(0f, t.progress(t.at(6_000), 6_000), "atrasou para ficar pronta: a passagem começa agora, sem pular")
        assertEquals(0.5f, t.progress(t.at(6_400), 6_400), 0.01f)
    }

    @Test
    fun `efeito que o aparelho recusa sai sem aparecer, e a cena nunca fica vazia`() {
        val t = StageTransition(EffectId.PLATE, durationNanos = 800)
        t.request(EffectId.DUNES)
        t.refuse(EffectId.DUNES, instead = EffectId.PLATE)
        assertEquals(EffectId.PLATE to null, t.at(0).let { it.to to it.from }, "quem estava em cena fica")
        t.request(EffectId.WATER)
        t.request(EffectId.RIVER)
        t.refuse(EffectId.WATER, instead = EffectId.PLATE)
        assertEquals(EffectId.RIVER to EffectId.PLATE, t.at(0).let { it.to to it.from }, "o pedido que esperava segue")
        val opening = StageTransition(EffectId.PLATE)
        opening.refuse(EffectId.PLATE, instead = EffectId.SCOPE)
        assertEquals(EffectId.SCOPE to null, opening.at(0).let { it.to to it.from }, "na abertura não há quem fique")
    }

    @Test
    fun `cada troca que comeca avisa, para a camada que dorme acordar`() {
        var calls = 0
        val t = StageTransition(EffectId.PLATE, durationNanos = 800, onStart = { calls++ })
        t.request(EffectId.PLATE)
        assertEquals(0, calls)
        t.request(EffectId.WATER)
        assertEquals(1, calls)
        t.ready(EffectId.WATER, 1_000)
        t.request(EffectId.DUNES)
        assertEquals(1, calls, "a troca em andamento termina antes")
        assertEquals(EffectId.DUNES, t.at(1_800).to)
        assertEquals(2, calls)
    }
}
