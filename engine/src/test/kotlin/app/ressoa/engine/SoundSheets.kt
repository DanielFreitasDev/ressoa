package app.ressoa.engine

import app.ressoa.theory.Kit
import app.ressoa.theory.Timbres
import org.junit.Assume.assumeTrue
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.test.Test

/**
 * Grava as peças e os efeitos em `build/sons`, para `tools/sons/folhas_baterias.py` desenhar. Só roda com `RESSOA_SONS=1`: são dezenas
 * de megabytes, e quem confere números é o [SynthKitsTest].
 */
class SoundSheets {
    private val folder = File("../build/sons")

    @Test
    fun `grava as baterias e os efeitos de sintese`() {
        assumeTrue(System.getenv("RESSOA_SONS") == "1")
        val table = StringBuilder()
        fun save(group: String, name: String, instrument: Instrument, pitch: Float, held: Float, total: Float) {
            fun play(velocity: Float) = SoundProbe(instrument.play(pitch, velocity, held, total))
            val normal = play(0.8f)
            val full = play(1f)
            write(File(folder, "$group/$name.f32"), normal.sound)
            table.append("$group $name ${normal.momentary} ${normal.peak} ${full.peak} ${full.momentary - play(0.3f).momentary}\n")
        }
        for (kit in Kit.entries) {
            val pieces = SynthKits[kit]
            val instrument = Instrument.kit(pieces)
            pieces.keys.sorted().forEach { save(kit.name, it.name, instrument, it.midi.toFloat(), held = 0.1f, total = 4f) }
            instrument.retire()
        }
        for ((id, patch) in SynthEffects.all) {
            val instrument = Instrument.synth(patch)
            val pitch = Timbres[id]!!.run { (low + high) / 2f }
            for (held in listOf(2f, 4f, 16f)) save("FX", "$id-${held.toInt()}", instrument, pitch, held, total = held + 4f)
            instrument.retire()
        }
        File(folder, "medidas.txt").writeText(table.toString())
    }

    private fun write(file: File, sound: FloatArray) {
        val end = (sound.indexOfLast { abs(it) > 2e-5f } / 2 + 1) * 2
        val bytes = ByteBuffer.allocate(end * Float.SIZE_BYTES).order(ByteOrder.LITTLE_ENDIAN)
        for (i in 0 until end) bytes.putFloat(sound[i])
        file.parentFile.mkdirs()
        file.writeBytes(bytes.array())
    }
}
