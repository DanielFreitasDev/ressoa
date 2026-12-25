package app.ressoa.engine

import app.ressoa.theory.AutomationLane
import app.ressoa.theory.AutomationPoint
import app.ressoa.theory.AutomationTarget
import app.ressoa.theory.MeterMark
import app.ressoa.theory.Note
import app.ressoa.theory.Role
import app.ressoa.theory.SectionKind
import app.ressoa.theory.SectionMark
import app.ressoa.theory.Song
import app.ressoa.theory.TempoMap
import app.ressoa.theory.TempoMark
import app.ressoa.theory.Track
import app.ressoa.theory.TrackSound
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.test.AfterTest
import kotlin.test.Test
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFailsWith
import kotlin.test.assertFalse
import kotlin.test.assertTrue
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout

class SongPlayerTest {
    private val bar = Song.PPQ * 4

    /** Um seno em todos os canais: aqui interessa a música, e não o timbre. */
    private val sine = Instrument.synth(patch {})
    private val bank = InstrumentBank { engine, channel, _, _ -> engine.setInstrument(channel, sine.handle) }

    @AfterTest
    fun limpa() = sine.retire()

    private fun engine() = AudioEngine(bank).also { engine ->
        repeat(LiveNotes.CHANNELS) { engine.setInstrument(LiveNotes.FIRST_CHANNEL + it, sine.handle) }
    }

    /** Oito compassos: melodia, baixo que se abaixa e bateria, com mudança de andamento e um drop no compasso 5. */
    private val song = Song(
        id = "teste",
        title = "Teste",
        lengthTicks = bar * 8,
        tempos = listOf(TempoMark(0, 120.0), TempoMark(bar * 4, 150.0)),
        sections = listOf(
            SectionMark(0, SectionKind.INTRO),
            SectionMark(bar * 2, SectionKind.BUILD),
            SectionMark(bar * 5, SectionKind.DROP),
        ),
        tracks = listOf(
            Track(Role.MELODY, "piano", List(64) { Note(it * 240, 200, 60 + it % 12, 90) }, sound = TrackSound(gainDb = -6f)),
            Track(
                Role.BASS, "sub", List(32) { Note(it * 480, 440, 36 + it % 5, 100) },
                sound = TrackSound(gainDb = -8f, sidechain = 0.7f, mono = true),
            ),
            Track(
                Role.DRUMS, "caixa", List(32) { Note(it * 480, 60, if (it % 2 == 0) 36 else 38, 110) },
                sound = TrackSound(gainDb = -10f),
            ),
        ),
    )

    private fun AudioEngine.advance(seconds: Double): FloatArray = render((seconds * 48_000).toInt()).also { song.refresh(frames) }

    @Test
    fun `compila suingue, automacao e 16 faixas`() {
        val swung = song.copy(
            swing = 1f,
            swingGrid = 240,
            sections = listOf(SectionMark(bar, SectionKind.DROP), SectionMark(0, SectionKind.A)),
            tracks = List(16) { i ->
                Track(
                    role = if (i == 0) Role.SUB else if (i == 15) Role.DRUMS else Role.PAD,
                    timbre = "t$i",
                    notes = listOf(Note(240, 240, 60 + i, 127), Note(0, 240, 50, 64)),
                    sound = TrackSound(mono = i < 2, legato = i == 3, highCutHz = 900f, lowCutHz = 40f, sidechain = 0.5f),
                    automation = listOf(AutomationLane(AutomationTarget.PAN, listOf(AutomationPoint(240, -1f), AutomationPoint(480, 1f)))),
                )
            },
        )
        val c = SongCompiler.compile(swung)
        assertEquals(16, c.trackCount)
        assertEquals(32 * 5, c.notes.size)
        // Tercina cheia: a segunda colcheia sai do tique 240 para o 320, e o par termina no lugar.
        assertContentEquals(intArrayOf(320, 160, 0, 60, 127, 0, 320, 0, 50, 64), c.notes.copyOf(10))
        assertContentEquals(intArrayOf(320, 480), c.laneTicks.copyOf(2))
        assertContentEquals(intArrayOf(15, AutomationTarget.PAN.ordinal, 2), c.lanes.copyOfRange(45, 48))
        assertEquals(SectionKind.A, c.sectionKind(0))
        assertEquals(SectionKind.DROP, c.sectionKind(1))
        val per = ChannelControl.entries.size
        assertEquals(900f, c.sounds[per * 4 + ChannelControl.LOW_PASS_HZ.ordinal])
        assertEquals(40f, c.sounds[per * 4 + ChannelControl.HIGH_PASS_HZ.ordinal])
        assertEquals(listOf(2f, 1f, 0f), List(3) { c.sounds[per * it + ChannelControl.MONO.ordinal] })
        assertEquals(listOf(0, 2, 1), listOf(c.flags[0], c.flags[3], c.flags[15]))
        assertEquals(1f, c.master[MasterParam.MONO_BASS.ordinal])
        engine().use { engine ->
            assertTrue(engine.song.load(swung))
            engine.song.play()
            engine.advance(1.0)
            assertTrue(engine.song.state.value.playing)
        }
        assertFailsWith<IllegalArgumentException> { SongCompiler.compile(swung.copy(tracks = swung.tracks + swung.tracks[1])) }
        assertFailsWith<IllegalArgumentException> { SongCompiler.compile(song.copy(lengthTicks = 0)) }
    }

    @Test
    fun `tres faixas tocam, pulam, repetem e chegam ao fim`(): Unit = engine().use { engine ->
        val player = engine.song
        val assigned = mutableListOf<String>()
        assertTrue(player.load(song))
        AudioEngine({ _, channel, role, timbre -> assigned += "$channel $role $timbre" }).use { it.song.load(song) }
        assertEquals(listOf("0 MELODY piano", "1 BASS sub", "2 DRUMS caixa"), assigned)

        player.play()
        assertTrue(player.state.value.playing, "o pedido aparece antes do som")
        assertEquals(SongPhase.STOPPED, player.state.value.phase)
        val first = engine.advance(1.0)
        assertTrue(first.any { abs(it) > 0.05f })
        val map = TempoMap(song)
        assertEquals(SongPhase.PLAYING, player.state.value.phase)
        // A posição é a do som na saída, que vem depois do limitador.
        val heard = 1.0 - NativeEngine.outputDelay() / 48_000.0
        assertEquals(heard, player.position.value.seconds, 1e-4)
        assertEquals(map.tick(heard), player.position.value.tick, 0.1)
        assertEquals(120.0, player.position.value.bpm, 1e-3)

        // Pular muda a tela na hora, e a fotografia antiga não a leva de volta.
        player.seek(bar * 4.0)
        player.refresh(engine.frames)
        assertEquals(bar * 4.0, player.position.value.tick)
        engine.advance(0.5)
        assertEquals(map.seconds(bar * 4) + 0.5, player.position.value.seconds, 0.003)
        assertEquals(150.0, player.position.value.bpm, 1e-3)
        assertEquals(SectionKind.BUILD, player.state.value.sectionKind)
        assertEquals(4, player.state.value.bar)

        player.seekSeconds(map.seconds(bar * 5) + 0.01)
        engine.advance(0.1)
        assertEquals(SectionKind.DROP, player.state.value.sectionKind)

        // Laço de um compasso: três segundos depois, ainda está lá dentro.
        player.setLoop(bar, bar * 2)
        player.seek(bar.toDouble())
        repeat(30) {
            engine.advance(0.1)
            assertTrue(player.position.value.tick in bar - 10.0..bar * 2.0, "saiu do laço: ${player.position.value.tick}")
        }
        player.clearLoop()

        player.seek(0.0)
        player.repeat(2)
        engine.advance(9.0)
        assertTrue(player.position.value.tick < bar * 2, "saiu da repetição")
        player.repeat(0)
        player.jumpToDrop()
        engine.advance(2.1)
        assertEquals(SectionKind.DROP, player.state.value.sectionKind)

        player.setSpeed(2.0)
        player.setTranspose(-3)
        player.setTrackOn(2, false)
        player.setTrack(0, ChannelControl.LOW_PASS_HZ, 800f)
        player.setMaster(MasterParam.DELAY_BEATS, 0.5f)
        assertEquals(setOf(2), player.state.value.mutedTracks)
        engine.advance(0.1)
        assertEquals(300.0, player.position.value.bpm, 1e-3)
        player.pause()
        engine.advance(0.2)
        assertEquals(SongPhase.PAUSED, player.state.value.phase)
        val rest = player.position.value.tick
        engine.advance(0.5)
        assertEquals(rest, player.position.value.tick)

        player.play()
        repeat(200) { if (!player.state.value.ended) engine.advance(0.1) }
        assertTrue(player.state.value.ended)
        assertFalse(player.state.value.playing)
        engine.advance(1.5)
        assertTrue(engine.idle)
        assertTrue(player.load(null))
        assertEquals(null, player.state.value.song)
    }

    @Test
    fun `avisos trazem notas, bumbos, batidas, compassos, secoes e o fim`(): Unit = engine().use { engine ->
        engine.song.load(song)
        engine.song.play()
        val reader = EventReader()
        val seen = IntArray(10)
        var last = 0L
        while (seen[EventKind.SONG_END] == 0 && engine.frames < 48_000 * 40) {
            engine.render(4_096)
            do {
                val n = engine.events(reader)
                for (i in 0 until n) {
                    seen[reader.type(i)]++
                    assertTrue(reader.frames[i] >= last)
                    last = reader.frames[i]
                }
            } while (n == 256)
        }
        println("  avisos: ${EventKind.NOTE_ON}..${EventKind.SONG_END} = ${seen.drop(3)}")
        assertEquals(listOf(128, 128, 16, 3, 8, 32, 1), seen.drop(3))
    }

    @Test
    fun `mede o volume e grava um WAV de 24 bits`() {
        val renderer = SongRenderer(bank)
        val loudness = renderer.measure(song)
        val file = File.createTempFile("ressoa", ".wav")
        try {
            renderer.writeWav(song, file)
            val bytes = ByteBuffer.wrap(file.readBytes()).order(ByteOrder.LITTLE_ENDIAN)
            assertEquals("RIFF", String(ByteArray(4) { bytes.get(it) }))
            assertEquals(bytes.capacity() - 8, bytes.getInt(4))
            assertEquals(48_000, bytes.getInt(24))
            assertEquals(24, bytes.getShort(34).toInt())
            assertEquals(bytes.capacity() - 44, bytes.getInt(40))
            val samples = FloatArray((bytes.capacity() - 44) / 3) {
                // Lê quatro bytes terminando na amostra; o deslocamento joga fora o primeiro e estende o sinal.
                (bytes.getInt(44 + it * 3 - 1) shr 8) / 8_388_608f
            }
            val again = LoudnessMeter().use {
                it.add(samples)
                it.read()
            }
            val seconds = samples.size / 2 / 48_000.0
            println("  %.2f s, $loudness".format(seconds))
            println("  relido do WAV: $again")
            assertEquals(loudness.integrated, again.integrated, 0.01f)
            assertEquals(loudness.truePeakDb, again.truePeakDb, 0.01f)
            assertTrue(loudness.integrated in -40f..-5f)
            assertTrue(seconds > TempoMap(song).seconds(song.lengthTicks))
            // A primeira nota começa na primeira amostra do arquivo, sem o atraso do limitador.
            assertTrue((0 until 400).any { abs(samples[it]) > 1e-3f })
        } finally {
            file.delete()
        }
        val quieter = SongRenderer(bank) { it.setOutput(OutputParam.MUSIC_GAIN_DB, -6f) }.measure(song)
        assertEquals(loudness.integrated - 6f, quieter.integrated, 0.6f)
        assertFailsWith<IllegalStateException> { SongRenderer(bank) { it.song.setLoop(0, bar) }.measure(song) }
    }

    @Test
    fun `compasso composto e contagem de entrada`(): Unit = engine().use { engine ->
        engine.song.load(song.copy(meters = listOf(MeterMark(0, 6, 8))))
        engine.song.play(countInBars = 1)
        engine.advance(1.0)
        assertEquals(SongPhase.COUNT_IN, engine.song.state.value.phase)
        engine.advance(1.0)
        // Um compasso de 6/8 a 120 BPM na semínima leva 1,5 s.
        assertEquals(SongPhase.PLAYING, engine.song.state.value.phase)
        assertEquals(0.5, engine.song.position.value.seconds, 0.003)
    }

    @Test
    fun `follow mantem o estado em dia ate ser cancelado`(): Unit = runBlocking {
        engine().use { engine ->
            engine.song.load(song)
            engine.song.play()
            val job = launch { engine.song.follow(everyMillis = 1) { engine.frames } }
            withTimeout(5_000) {
                while (engine.song.position.value.seconds < 0.5) {
                    engine.render(480)
                    kotlinx.coroutines.yield()
                }
            }
            job.cancelAndJoin()
            assertEquals(SongPhase.PLAYING, engine.song.state.value.phase)
        }
    }

    @Test
    fun `notas ao vivo comecam, deslizam e soltam`(): Unit = engine().use { engine ->
        val snapshot = FloatArray(AudioEngine.SNAPSHOT_MAX * AudioEngine.SNAPSHOT_STRIDE)
        val a = engine.live.start(69f)
        val b = engine.live.start(60f, velocity = 0.5f, channel = 23)
        assertEquals(16, LiveNotes.channelOf(a))
        assertEquals(23, LiveNotes.channelOf(b))
        engine.render(9_600)
        assertEquals(2, engine.snapshot(engine.frames, snapshot))
        assertEquals(setOf(a.toFloat(), b.toFloat()), setOf(snapshot[0], snapshot[7]))
        engine.live.slide(a, 81f, 0.05f)
        engine.live.release(b)
        engine.render(48_000)
        assertEquals(1, engine.snapshot(engine.frames, snapshot))
        assertEquals(880f, snapshot[3], 0.5f)
        engine.live.setChannel(ChannelControl.GAIN_DB, -20f)
        engine.live.releaseAll()
        engine.render(48_000)
        assertEquals(0, engine.snapshot(engine.frames, snapshot))
        assertFailsWith<IllegalArgumentException> { engine.live.start(60f, channel = 3) }
    }

    @Test
    fun `nota marcada espera a amostra dela, e soltar antes a desmarca`(): Unit = engine().use { engine ->
        engine.render(1_000)
        val at = engine.frames + 4_801
        val kept = engine.live.start(69f, at = at)
        engine.live.release(kept, at + 2_400)
        val given = engine.live.start(72f, at = at)
        engine.live.release(given)
        engine.render(20_000)
        val reader = EventReader()
        engine.events(reader)
        val seen = List(reader.count) { Triple(reader.type(it), reader.id(it), reader.frames[it]) }
        assertEquals(listOf(Triple(EventKind.NOTE_ON, kept, at), Triple(EventKind.NOTE_OFF, kept, at + 2_400)), seen)
    }

    @Test
    fun `arquivo de 44,1 kHz passa pela fila e sai em 48`(): Unit = engine().use { engine ->
        PcmFeed(44_100).use { feed ->
            assertTrue(engine.attach(feed))
            val sound = FloatArray(44_100 * 2 * 2) { (0.5 * sin(2 * PI * 440 * (it / 2) / 44_100)).toFloat() }
            var at = feed.write(sound)
            assertTrue(at in 40_000 until 88_200, "a fila guarda cerca de um segundo: $at")
            feed.playing = true
            while (at < 88_200) {
                engine.render(4_800)
                at += feed.write(sound, at)
            }
            feed.finish()
            val state = DoubleArray(SongField.COUNT)
            assertTrue(engine.songState(engine.frames, state))
            assertEquals(feed.position.toDouble(), state[SongField.FILE_FRAME], 400.0)
            while (!feed.ended && engine.frames < 200_000) engine.render(4_800)
            assertTrue(feed.ended)
            assertEquals(0, feed.underruns)
            assertEquals(88_200.0, feed.position.toDouble(), 100.0)
            // Soltar com o motor tocando é seguro, e a fila fechada recusa em vez de derrubar o app.
            feed.close()
            engine.render(4_800)
            assertFailsWith<IllegalStateException> { feed.room }
            assertTrue(engine.attach(null))
            engine.render(4_800)
        }
    }
}
