package app.ressoa.feature.editor

import app.ressoa.data.SongOrigin
import app.ressoa.engine.SongRenderer
import app.ressoa.engine.SoundBank
import app.ressoa.engine.ToneSettings
import app.ressoa.engine.ToneVoice
import app.ressoa.engine.WaveKind
import app.ressoa.engine.factory.Inventor
import app.ressoa.engine.factory.Knob
import app.ressoa.engine.factory.TimbreDesign
import app.ressoa.engine.factory.ToneTimbre
import app.ressoa.engine.factory.ToyNote
import app.ressoa.feature.editor.Bench.Companion.ELISE
import app.ressoa.sound.ui.UserSounds
import app.ressoa.theory.Role
import app.ressoa.theory.Song
import app.ressoa.theory.Track
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.math.abs
import kotlin.test.assertContentEquals
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

/** Uma faixa com o timbre que a pessoa criou, do toque ao som, com o motor e o banco de verdade. */
@RunWith(RobolectricTestRunner::class)
class UserTimbreTest {
    private val bench = Bench()
    private val state = bench.state

    /** Um celular que acabou de ligar o app: nenhum timbre da pessoa no banco. */
    private fun freshBank() = SoundBank({ error("sem gravações") })

    /** Só a faixa [track], no começo da música: a conta inteira de uma música demora. */
    private fun Song.solo(track: Track, seconds: Int = 20): Song {
        val end = (seconds * Song.PPQ * tempos.first().bpm / 60).toInt()
        return copy(tracks = listOf(track.copy(notes = track.notes.filter { it.end <= end })), lengthTicks = minOf(lengthTicks, end))
    }

    private fun SoundBank.audio(song: Song): FloatArray {
        val pieces = mutableListOf<FloatArray>()
        SongRenderer(this).render(song) { sound, from, frames -> pieces += sound.copyOfRange(from * 2, (from + frames) * 2) }
        return FloatArray(pieces.sumOf { it.size }).also { out -> pieces.fold(0) { at, piece -> piece.copyInto(out, at); at + piece.size } }
    }

    private fun setTimbre(index: Int, timbre: String) {
        state.setTimbre(index, timbre)
        bench.waitFor("a troca de timbre") { bench.song.tracks[index].timbre == timbre }
        bench.waitFor("o tocador receber") { bench.deck.state.value.let { !it.loading && it.song == bench.song } }
    }

    private fun follow(id: String, teach: SoundBank.() -> Unit) {
        bench.open(ELISE)
        val original = bench.song.tracks[0].timbre
        setTimbre(0, id)
        val changed = bench.song

        // O banco que o tocador usa tem o som da pessoa, e não o neutro.
        val part = changed.solo(changed.tracks[0], seconds = 4)
        val right = freshBank().apply(teach).audio(part)
        assertContentEquals(right, bench.hub.bank.audio(part))
        assertFalse(right.contentEquals(freshBank().audio(part)), "o timbre soa igual ao neutro")

        state.undo()
        assertEquals(original, bench.song.tracks[0].timbre)
        state.redo()
        assertEquals(changed, bench.song)

        val copy = changed.id
        state.close()
        bench.waitFor("a música ir para o disco") { bench.saved(copy) == changed }
        bench.open("peixe-vivo")
        bench.open(copy)
        assertEquals(id, bench.song.tracks[0].timbre)

        // Ao abrir o app de novo, preparar a música basta: nenhuma outra tela precisa ter lido os timbres.
        val cold = freshBank()
        bench.await { UserSounds(bench.data.timbres, cold).bring(bench.song) }
        assertContentEquals(right, cold.audio(part))
    }

    @Test
    fun `um timbre da Fabrica soa, salva, reabre e desfaz`() {
        val design = TimbreDesign().with(Knob.SUSTAIN, 0f).with(Knob.DECAY, 3f)
        val id = bench.design("Sino da varanda", design)
        follow(id) { put(id, design.patch()) }
    }

    @Test
    fun `um som que virou nota soa, salva, reabre e desfaz`() {
        val tone = ToneSettings(listOf(ToneVoice(hz = 110.0), ToneVoice(wave = WaveKind.SQUARE, hz = 165.0, gain = 0.5f)))
        val id = bench.tone("Zumbido", tone)
        follow(id) { put(id, ToneTimbre.patch(tone)) }
    }

    @Test
    fun `uma brincadeira que virou nota soa, salva, reabre e desfaz`() {
        val toy = ToyNote("laser", 700.0)
        val id = bench.toy("Laser", toy)
        follow(id) { put(id, toy) }
    }

    @Test
    fun `trocar para um timbre da pessoa quase nao muda o volume da faixa`() {
        val plain = TimbreDesign()
        val inventor = Inventor(4)
        val timbres = mapOf(
            "padrão" to plain,
            "seco" to plain.with(Knob.SUSTAIN, 0f).with(Knob.DECAY, 0.15f),
            "sino" to plain.with(Knob.SUSTAIN, 0f).with(Knob.DECAY, 3f).with(Knob.RELEASE, 2f),
            "entra devagar" to plain.with(Knob.ATTACK, 0.6f).with(Knob.RELEASE, 1f),
        ).mapValues { (name, design) -> bench.design(name, design) } +
            List(6) { inventor.invent() }.associate { "inventado, ${it.pt}" to bench.design(it.pt, it.design) } +
            mapOf(
                "seno" to bench.tone("seno", ToneSettings(listOf(ToneVoice(hz = 60.0)))),
                "quadrada" to bench.tone("quadrada", ToneSettings(listOf(ToneVoice(wave = WaveKind.SQUARE, hz = 220.0)))),
                "laser" to bench.toy("laser", ToyNote("laser", 700.0)),
                "sirene" to bench.toy("sirene", ToyNote("sirene", 600.0)),
            )
        val renderer = SongRenderer(bench.hub.bank)
        val far = mutableListOf<String>()
        for ((song, role) in listOf(ELISE to Role.MELODY, ELISE to Role.BASS, "canone-em-re" to Role.MELODY)) {
            // A troca se acerta pelo volume da faixa inteira: por isso o editor abre só o pedaço que se mede.
            val piece = bench.song(song).let { whole -> whole.solo(whole.tracks.first { it.role == role }).copy(id = "$song-$role") }
            bench.await { bench.data.songs.save(piece, SongOrigin.EDITED) }
            bench.open(piece.id)
            // As gravações estão vazias no teste: a faixa sai de uma onda.
            setTimbre(0, "triangle")
            fun loudness() = renderer.measure(bench.song).integrated
            val before = loudness()
            for ((name, id) in timbres) {
                setTimbre(0, id)
                val change = loudness() - before
                println("volume, $song $role, $name: %+.1f LU".format(change))
                if (abs(change) > 3) far += "$song $role, $name: $change"
                // De volta à onda pela lista, e não por desfazer: sair de um timbre da pessoa também não pode mudar o volume.
                setTimbre(0, "triangle")
                val back = loudness() - before
                if (abs(back) > 1) far += "$song $role, de volta de $name: $back"
            }
        }
        assertTrue(far.isEmpty(), far.joinToString("\n"))
    }
}
