package app.ressoa.studio

import app.ressoa.engine.AudioEngine
import app.ressoa.engine.LiveNotes
import app.ressoa.engine.SongRenderer
import app.ressoa.engine.SoundBank
import app.ressoa.engine.toys.Toy
import app.ressoa.engine.toys.Toys
import app.ressoa.theory.Drum
import app.ressoa.theory.Kit
import app.ressoa.theory.Role
import app.ressoa.theory.Song
import app.ressoa.theory.TimbreInfo
import app.ressoa.theory.Timbres
import java.io.File

/** O que o app toca sem ser música: cada timbre, cada bateria, cada brincadeira e cada toque de celular. */
class Sounds(private val studio: Studio) {
    /** [kind] diz o que soa e como: um timbre é medido em uma nota só e em um acorde tocado com toda a força. */
    class Take(val kind: String, val id: String, val play: (Sink) -> Unit)

    fun all(): List<Take> =
        Timbres.all.flatMap {
            listOf(Take("nota", it.id) { sink -> keys(it, 1, 0.8f, sink) }, Take("acorde", it.id) { sink -> keys(it, 4, 1f, sink) })
        } +
            Kit.entries.map { Take("bateria", it.id) { sink -> kit(it, sink) } } +
            Toys.all.map { Take("brincadeira", it.id) { sink -> toy(it, sink) } } +
            tones().map { file -> Take("toque", file.nameWithoutExtension) { sink -> tone(file, sink) } }

    private fun keys(info: TimbreInfo, notes: Int, force: Float, sink: Sink) = live(info.id, Role.MELODY) { engine ->
        val root = ((info.low + info.high) / 2).coerceAtMost(info.high - CHORD.last())
        val held = CHORD.take(notes).map { engine.live.start((root + it).toFloat(), force) }
        engine.flow(2.0, sink)
        held.forEach(engine.live::release)
        engine.flow(1.5, sink)
    }

    private fun kit(kit: Kit, sink: Sink) = live(kit.id, Role.DRUMS) { engine ->
        for (drum in Drum.entries) {
            val hit = engine.live.start(drum.midi.toFloat(), 1f)
            engine.flow(0.35, sink)
            engine.live.release(hit)
        }
        engine.flow(1.5, sink)
    }

    private fun live(id: String, role: Role, play: (AudioEngine) -> Unit) {
        val bank: SoundBank = studio.bank
        bank.prepare(id)
        AudioEngine(bank).use { engine ->
            bank.assign(engine, LiveNotes.FIRST_CHANNEL, role, id)
            play(engine)
        }
    }

    /** Como em Frequência: da partida até ela se repetir, e a parada. */
    private fun toy(toy: Toy, sink: Sink) = AudioEngine().use { engine ->
        engine.loadScene(toy.layersAt(toy.baseHz))
        engine.setToneRamp(Toys.RAMP_SECONDS)
        engine.playTone(true)
        engine.flow(maxOf(6.0, toy.portraitSeconds * 2.0), sink)
        engine.playTone(false)
        engine.flow(1.0, sink)
    }

    private fun tones(): List<File> =
        File(studio.root, "songs/src/main/assets/tones").listFiles { f -> f.extension == "json" && f.name != "toques.json" }!!.sorted()

    private fun tone(file: File, sink: Sink) {
        val song = Song.decode(file.readText())
        studio.bank.prepare(song)
        SongRenderer(studio.bank).render(song, sink)
    }

    private fun AudioEngine.flow(seconds: Double, sink: Sink) {
        var left = (seconds * AudioEngine.SAMPLE_RATE).toInt()
        while (left > 0) {
            val frames = minOf(left, BLOCK)
            sink(render(frames), 0, frames)
            left -= frames
        }
    }

    private companion object {
        const val BLOCK = 4_800
        val CHORD = listOf(0, 4, 7, 12)
    }
}
