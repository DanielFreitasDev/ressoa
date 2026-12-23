package app.ressoa.engine

import app.ressoa.theory.Drum
import app.ressoa.theory.Kit
import app.ressoa.theory.Note
import app.ressoa.theory.Role
import app.ressoa.theory.Song
import app.ressoa.theory.TempoMark
import app.ressoa.theory.Timbres
import app.ressoa.theory.Track
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.int
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.lang.management.ManagementFactory
import kotlin.math.abs
import kotlin.math.log2
import kotlin.test.Test
import kotlin.test.assertEquals

class SynthKitsTest {
    private val synthetic = Kit.entries - SoundBank.RECORDED

    /** Junta todas as falhas: ver uma de cada vez esconderia o desenho do problema. */
    private fun check(block: MutableList<String>.() -> Unit) = assertEquals("", buildList(block).joinToString("\n"))

    private fun eachPiece(kits: Collection<Kit> = Kit.entries, action: (Kit, Drum, SoundProbe) -> Unit) =
        kits.forEach { kit -> sounds.getValue(kit).forEach { (drum, probe) -> action(kit, drum, probe) } }

    @Test
    fun `toda peca soa em toda bateria`() = check {
        for (kit in Kit.entries) {
            val here = SynthKits[kit].keys + if (kit in SoundBank.RECORDED) recorded(kit) else emptySet()
            (Drum.entries - here).forEach { add("$kit não tem $it") }
            SynthKits[kit].forEach { (drum, piece) -> piece.patch.outOfRange().forEach { add("$kit $drum: $it") } }
        }
        eachPiece { kit, drum, probe ->
            if (!probe.sound.all { it.isFinite() }) add("$kit $drum tem um número inválido")
            if (probe.momentary < -30f) add("$kit $drum soa em ${probe.momentary} LUFS")
        }
    }

    /** As peças do pacote de gravações ou, enquanto ele não estiver no projeto, as que ele vai trazer. */
    private fun recorded(kit: Kit): Set<Drum> {
        val map = File("../samples/src/main/assets/samples/${kit.id}/map.json")
        if (!map.exists()) return Drum.entries.toSet() - MISSING.getValue(kit)
        return Json.parseToJsonElement(map.readText()).jsonObject.getValue("pieces").jsonArray
            .mapNotNull { Drum.byMidi(it.jsonObject.getValue("drum").jsonPrimitive.int) }.toSet()
    }

    @Test
    fun `o conjunto e equilibrado`() = check {
        for (kit in synthetic) {
            val kick = sounds.getValue(kit).getValue(Drum.KICK).momentary
            val hat = sounds.getValue(kit).getValue(Drum.HAT_CLOSED).momentary
            if (hat - kick !in -14f..-8f) add("$kit: chimbal a ${hat - kick} dB do bumbo")
            for ((drum, probe) in sounds.getValue(kit)) {
                val allowed = when (drum) {
                    Drum.KICK, Drum.SNARE -> -18f..-14f
                    Drum.HAT_CLOSED -> continue
                    // No pé, o chimbal é ainda mais discreto que o fechado.
                    Drum.HAT_PEDAL -> hat - 3f..kick
                    else -> hat..kick
                }
                if (probe.momentary !in allowed) add("$kit $drum em ${probe.momentary} LUFS, fora de $allowed")
            }
        }
    }

    @Test
    fun `os picos cabem e nada fica fora do centro da onda`() = check {
        for (kit in Kit.entries) for ((drum, full) in play(SynthKits[kit], 1f, seconds = 3f)) {
            val ceiling = if (drum == Drum.KICK) -1.0 else -3.0
            if (full.peakDb > ceiling) add("$kit $drum chega a ${full.peakDb} dBFS")
            val normal = sounds.getValue(kit).getValue(drum)
            if (normal.peakDb > -3.0) add("$kit $drum com força 0,8 chega a ${normal.peakDb} dBFS")
            // Um tambor grave e curto espalha um pouco de energia até ali sem estar deslocado; os outros não têm por quê.
            val drift = if (normal.strongestHz < 150) 0.03 else 0.005
            if (normal.share(0.0, 20.0) > drift) add("$kit $drum tem ${normal.share(0.0, 20.0)} da energia abaixo de 20 Hz")
        }
    }

    @Test
    fun `o bumbo e grave, no centro e imediato`() = check {
        for (kit in synthetic) {
            val kick = sounds.getValue(kit).getValue(Drum.KICK)
            val top = if (kit == Kit.BREAKS || kit == Kit.LOFI) 100.0 else 65.0
            if (kick.strongestHz !in 40.0..top) add("$kit: bumbo em ${kick.strongestHz} Hz")
            if (kick.share(30.0, 120.0) < 0.6) add("$kit: só ${kick.share(30.0, 120.0)} da energia do bumbo é grave")
            if (kick.firstPeak() >= 0.005) add("$kit: o bumbo demora ${kick.firstPeak()} s")
            for (drum in listOf(Drum.KICK, Drum.KICK_SOFT)) {
                val sound = sounds.getValue(kit).getValue(drum).sound
                if ((0 until sound.size / 2).any { sound[it * 2] != sound[it * 2 + 1] }) add("$kit $drum sai do centro")
            }
        }
    }

    @Test
    fun `a cauda do bumbo afinado soa na nota que ele declara`() = check {
        for (kit in Kit.entries) {
            val note = kit.kickNote ?: continue
            // O ataque desce duas oitavas em 0,1 s: só depois dele existe uma nota para medir.
            val whole = sounds.getValue(kit).getValue(Drum.KICK).sound
            val tail = SoundProbe(whole.copyOfRange(AudioEngine.SAMPLE_RATE * 12 / 100 * 2, whole.size))
            val heard = 69 + 12 * log2(tail.strongestHz / 440)
            if (abs(heard - note) > 0.5) add("$kit: a cauda soa na nota $heard, e não na $note")
        }
    }

    @Test
    fun `pratos nao tem grave e nada apita`() = check {
        eachPiece { kit, drum, probe ->
            if (drum in PLATES && probe.share(0.0, 300.0) > 0.001) add("$kit $drum tem ${probe.share(0.0, 300.0)} abaixo de 300 Hz")
            val whistle = probe.narrowest(2_000.0, 5_000.0)
            if (whistle > 0.25) add("$kit $drum tem $whistle da energia em um sexto de oitava entre 2 e 5 kHz")
        }
    }

    @Test
    fun `a forca muda o volume`() = check {
        for (kit in Kit.entries) {
            val soft = play(SynthKits[kit], 0.3f, seconds = 1f)
            play(SynthKits[kit], 1f, seconds = 1f).forEach { (drum, loud) ->
                val range = loud.momentary - soft.getValue(drum).momentary
                if (range < 6f) add("$kit $drum só muda $range dB")
            }
        }
    }

    @Test
    fun `dois golpes seguidos nunca sao iguais`() = check {
        for (kit in Kit.entries) AudioEngine().use { engine ->
            val instrument = Instrument.kit(SynthKits[kit])
            engine.setInstrument(LiveNotes.FIRST_CHANNEL, instrument.handle)
            engine.render(4_800)
            for (drum in SynthKits[kit].keys) {
                fun strike(): FloatArray {
                    val id = engine.live.start(drum.midi.toFloat())
                    val sound = engine.render(9_600)
                    engine.live.release(id)
                    engine.render(3 * AudioEngine.SAMPLE_RATE)
                    return sound
                }
                val one = strike()
                val two = strike()
                val change = one.indices.sumOf { (one[it] - two[it]).toDouble().let { d -> d * d } } / one.sumOf { it.toDouble() * it }
                val least = if (drum in NOISY) 0.5 else 1e-4
                if (change < least) add("$kit $drum repete: muda $change")
            }
        }
    }

    @Test
    fun `a subida cresce ate o fim e a descida faz o contrario`() = check {
        for (held in listOf(2f, 4f, 16f)) {
            for ((id, way) in mapOf("fx-riser" to 1, "fx-downlifter" to -1)) {
                val probe = effect(id, held)
                val centers = List(10) { probe.part(held * it / 10.0, held * (it + 1) / 10.0).centroidHz }
                if (centers.zipWithNext().any { (a, b) -> (b - a) * way <= 0 }) add("$id de $held s: o centro anda $centers")
            }
            val riser = effect("fx-riser", held)
            val levels = List(10) { riser.part(held * it / 10.0, held * (it + 1) / 10.0).rms }
            if (levels.zipWithNext().any { (a, b) -> b <= a }) add("o volume da subida de $held s não cresce o tempo todo: $levels")
            val after = riser.part(held + 0.05, held + 1.0).peak
            if (after > 1e-4f) add("a subida de $held s ainda soa depois do fim: $after")
        }
    }

    @Test
    fun `os efeitos ficam perto do volume combinado e o impacto tem cauda`() = check {
        for (id in SynthEffects.all.keys) {
            assertEquals(emptyList(), SynthEffects.all.getValue(id).outOfRange(), id)
            for (held in listOf(2f, 4f, 16f)) {
                val volume = effect(id, held).momentary
                if (volume !in -21f..-14.5f) add("$id de $held s soa em $volume LUFS")
                val loud = effect(id, held, velocity = 1f).peakDb
                if (loud > -1.0) add("$id de $held s chega a $loud dBFS")
            }
        }
        val tail = effect("fx-impact", 0.5f).fallsBy(50.0)
        if (tail !in 2.0..4.0) add("a cauda do impacto dura $tail s")
    }

    private fun effect(id: String, held: Float, velocity: Float = 0.8f): SoundProbe {
        val instrument = Instrument.synth(SynthEffects.all.getValue(id))
        val pitch = Timbres[id]!!.run { (low + high) / 2f }
        return SoundProbe(instrument.play(pitch, velocity, held, total = held + 5f)).also { instrument.retire() }
    }

    /**
     * O custo é contado em notas de seno do próprio motor, tocadas na mesma hora. Em porcentagem de um núcleo o número subia um terço
     * com a máquina ocupada, sem o código ter mudado; a régua sofre os mesmos vizinhos e vale em qualquer computador. Sessenta notas
     * são um pouco menos que um décimo de um núcleo livre do Ryzen 5 4600G.
     */
    @Test
    fun `a levada mais cheia custa menos que 60 notas de seno`() = check {
        val bank = SoundBank({ error("não deveria abrir $it") })
        for (kit in synthetic) {
            val sine = cost(bank, sines) / SINES
            val load = cost(bank, busy(kit))
            println("custo de $kit: ${"%.0f notas, %.1f %% de um núcleo agora".format(load / sine, load * 100)}")
            if (load / sine > 60) add("$kit custa ${load / sine} notas de seno")
        }
    }

    /** Partes de um núcleo que a música ocupa. Para cada bloco vale a volta mais barata: um vizinho não atrapalha sempre os mesmos. */
    private fun cost(bank: SoundBank, song: Song): Double {
        val clock = ManagementFactory.getThreadMXBean()
        val rounds = List(ROUNDS) {
            buildList {
                var last = clock.currentThreadCpuTime
                SongRenderer(bank).render(song) { _, _, _ -> clock.currentThreadCpuTime.let { add(it - last); last = it } }
            }
        }
        return rounds.first().indices.sumOf { block -> rounds.minOf { it[block] } } / 1e9 / song.seconds
    }

    private val sines = Song(
        id = "regua", title = "Régua", lengthTicks = 8 * Song.PPQ, tempos = listOf(TempoMark(0, 120.0)),
        tracks = listOf(Track(Role.MELODY, "sine", List(SINES) { Note(0, 8 * Song.PPQ, 48 + it, 100) })),
    )

    /** Jungle a 165 BPM com tudo somado: mais peças por compasso do que qualquer levada do compositor. */
    private fun busy(kit: Kit): Song {
        val lines = mapOf(
            Drum.KICK to "x.x...x...xx.x..", Drum.SNARE to "....x..x.x..x..x", Drum.CLAP to "....x.......x...",
            Drum.HAT_CLOSED to "xx.xxx.xxx.xxx.x", Drum.HAT_OPEN to "..x...x...x...x.", Drum.RIDE to "x.x.x.x.x.x.x.x.",
            Drum.CRASH to "x.......x.......", Drum.TAMBOURINE to "x.xxx.xxx.xxx.xx", Drum.SHAKER to "xxxxxxxxxxxxxxxx",
            Drum.CONGA_OPEN to "...x..x....x..x.", Drum.CONGA_LOW to "x.......x...x...", Drum.TOM_LOW to "..........x..x..",
            Drum.COWBELL to "..x..x....x.....", Drum.RIM to "...x..x...x..x..",
        )
        val step = Song.PPQ / 4
        val bars = 8
        val notes = (0 until bars).flatMap { bar ->
            lines.flatMap { (drum, text) ->
                text.indices.filter { text[it] == 'x' }.map { Note((bar * 16 + it) * step, step, drum.midi, 100) }
            }
        }.sortedBy { it.start }
        return Song(
            id = "cheia", title = "Cheia", lengthTicks = bars * 16 * step, tempos = listOf(TempoMark(0, 165.0)),
            tracks = listOf(Track(Role.DRUMS, kit.id, notes)),
        )
    }

    private companion object {
        const val ROUNDS = 8
        const val SINES = 16

        /** Cada peça com força 0,8. Fica aqui porque o JUnit cria a classe de novo a cada teste. */
        val sounds: Map<Kit, Map<Drum, SoundProbe>> by lazy {
            Kit.entries.associateWith { kit -> play(SynthKits[kit], 0.8f, seconds = 3f) }
        }

        fun play(pieces: Map<Drum, SynthPiece>, velocity: Float, seconds: Float): Map<Drum, SoundProbe> {
            val instrument = Instrument.kit(pieces)
            return pieces.keys.associateWith { drum ->
                SoundProbe(instrument.play(drum.midi.toFloat(), velocity, held = 0.1f, total = seconds).withoutSilence())
            }.also { instrument.retire() }
        }

        /** O silêncio do fim não muda nenhuma medida e encheria a memória. */
        private fun FloatArray.withoutSilence() = copyOf((indexOfLast { abs(it) > 1e-6f } / 2 + 1) * 2)

        val PLATES = setOf(Drum.HAT_CLOSED, Drum.HAT_PEDAL, Drum.HAT_OPEN, Drum.CRASH, Drum.RIDE)

        /** Repetidas em rajada: aqui a semelhança se ouve como metralhadora. */
        val NOISY = PLATES + setOf(Drum.CLAP, Drum.SHAKER, Drum.TAMBOURINE)

        val MISSING = mapOf(
            Kit.ACOUSTIC to setOf(
                Drum.AGOGO_HIGH, Drum.AGOGO_LOW, Drum.GUIRO, Drum.CUICA_LOW, Drum.CUICA_HIGH, Drum.SURDO_MUTE, Drum.SURDO, Drum.TAMBORIM,
            ),
            Kit.BRAZIL to PLATES,
            Kit.ORCHESTRA to setOf(
                Drum.CLAP, Drum.HAT_CLOSED, Drum.HAT_PEDAL, Drum.HAT_OPEN, Drum.TOM_MID, Drum.COWBELL, Drum.CONGA_MUTE, Drum.CONGA_OPEN,
                Drum.CONGA_LOW, Drum.AGOGO_HIGH, Drum.AGOGO_LOW, Drum.SHAKER, Drum.CUICA_LOW, Drum.CUICA_HIGH, Drum.SURDO_MUTE,
                Drum.SURDO, Drum.TAMBORIM,
            ),
        )
    }
}
