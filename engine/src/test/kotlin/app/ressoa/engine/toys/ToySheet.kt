package app.ressoa.engine.toys

import app.ressoa.engine.AudioEngine
import java.io.File
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** O que uma brincadeira soou, e o quanto o limitador precisou segurar. */
class Take(val sound: FloatArray, val limiter: Float) {
    val loudness = Loudness(sound)
    val phone by lazy { Loudness(onPhoneSpeaker(sound)) }
    fun level(toy: Toy) = loudness.level(toy)
    fun phoneLevel(toy: Toy) = phone.level(toy)
    private fun Loudness.level(toy: Toy) = if (toy.sparse) momentaryMax else integrated
}

fun Toy.record(seconds: Double = 10.0, hz: Double = baseHz): Take = AudioEngine().use { engine ->
    engine.setToneRamp(Toys.RAMP_SECONDS)
    engine.loadScene(layersAt(hz))
    engine.playTone(true)
    val block = 480
    val blocks = (seconds * AudioEngine.SAMPLE_RATE / block).toInt()
    val sound = FloatArray(blocks * block * 2)
    var limiter = 1f
    repeat(blocks) { i ->
        engine.render(block).copyInto(sound, i * block * 2)
        limiter = minOf(limiter, engine.limiterGain)
    }
    Take(sound, limiter)
}

/**
 * Grava cada brincadeira em WAV e escreve `medidas.tsv` e `retratos.tsv`, para `tools/brincadeiras/folha.py` desenhar.
 * Argumentos: a pasta de saída e, se quiser só algumas, os ids.
 */
fun main(args: Array<String>) {
    val out = File(args[0]).apply { mkdirs() }
    val chosen = if (args.size > 1) args.drop(1).map { Toys[it] ?: error("não existe $it") } else Toys.all
    File(out, "retratos.tsv").printWriter().use { table ->
        chosen.forEach { table.println((listOf(it.id, ToyPortrait.BANDS) + ToyPortrait.of(it).values.toList()).joinToString("\t")) }
    }
    File(out, "medidas.tsv").printWriter().use { table ->
        chosen.forEach { toy ->
            val take = toy.record()
            writeWav(File(out, "${toy.id}.wav"), take.sound)
            val l = take.loudness
            val line = listOf(
                toy.id, toy.sparse, l.integrated, l.momentaryMax, l.quietest(6.0), take.limiter, toy.gain, toy.pt,
                toy.portraitSeconds, take.phoneLevel(toy),
            )
            table.println(line.joinToString("\t") { if (it is Double) "%.2f".format(java.util.Locale.ROOT, it) else it.toString() })
        }
    }
}

private fun writeWav(file: File, sound: FloatArray) {
    val bytes = sound.size * 4
    val buffer = ByteBuffer.allocate(44 + bytes).order(ByteOrder.LITTLE_ENDIAN)
    buffer.put("RIFF".toByteArray()).putInt(36 + bytes).put("WAVEfmt ".toByteArray()).putInt(16).putShort(3).putShort(2)
    buffer.putInt(AudioEngine.SAMPLE_RATE).putInt(AudioEngine.SAMPLE_RATE * 8).putShort(8).putShort(32)
    buffer.put("data".toByteArray()).putInt(bytes)
    sound.forEach { buffer.putFloat(it) }
    file.writeBytes(buffer.array())
}
