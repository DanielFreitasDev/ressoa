package app.ressoa.playback

import android.content.Context
import android.net.Uri
import android.util.Log
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.sin
import kotlin.math.sqrt
import kotlin.test.assertEquals
import kotlin.test.assertTrue

/**
 * Lê cada formato que a lista "Do meu celular" aceita, com os decodificadores do próprio aparelho, e compara com a conta que gerou o som:
 * à esquerda um tom que sobe, à direita duas notas. Os arquivos saíram do `ffmpeg` com a mesma conta, em `aevalsrc`.
 */
@RunWith(AndroidJUnit4::class)
class PcmReaderTest {
    private val context = ApplicationProvider.getApplicationContext<Context>()

    /** Quem cria o arquivo com perda também mexe no volume. Aqui está o que o próprio `ffmpeg` lê em cada um deles. */
    private val written = mapOf("som.mp3" to 0.970, "som.m4a" to 0.998, "som.ogg" to 1.010)

    private fun original(side: Int, t: Double) =
        if (side == 0) 0.4 * sin(2 * PI * (300 * t + 400 * t * t)) else 0.3 * sin(2 * PI * 523.25 * t) + 0.2 * sin(2 * PI * 1567.98 * t)

    @Test
    fun cadaFormatoChegaIgualAoOriginal() {
        val names = context.assets.list("formatos")!!.toList()
        assertEquals(8, names.size, "$names")
        val wrong = names.mapNotNull { name -> check(name)?.let { "$name: $it" } }
        assertTrue(wrong.isEmpty(), wrong.joinToString("\n"))
    }

    /** O que há de errado com o arquivo, ou nulo. */
    private fun check(name: String): String? {
        val file = File(context.cacheDir, name)
        context.assets.open("formatos/$name").use { input -> file.outputStream().use(input::copyTo) }
        val sound = ArrayList<Float>()
        var rate = 0
        PcmReader(context, Uri.fromFile(file)).use { reader ->
            while (true) {
                val block = reader.next() ?: break
                rate = block.rate
                block.sound.forEach(sound::add)
            }
        }
        file.delete()
        val frames = sound.size / 2
        val lossless = name.endsWith("wav") || name.endsWith("flac")
        // MP3, AAC e Vorbis podem deixar um silêncio curto na frente e outro no fim.
        val shift = if (lossless) 0 else (0..3_000).maxBy { compare(sound, rate, it, 0, step = 7).first }
        val sides = (0..1).map { compare(sound, rate, shift, it, step = 1) }
        val like = sides.minOf { it.first }
        val off = sides.maxOf { abs(it.second / (written[name] ?: 1.0) - 1) }
        val report = "$frames quadros a $rate Hz, atraso de $shift, semelhança %.5f, volume a %.4f do certo".format(like, off)
        Log.i("Ressoa", "$name: $report")
        val extra = abs(frames - rate / 2)
        val right = if (lossless) like > 0.99999 && off < 0.0001 && extra == 0 else like > 0.995 && off < 0.01 && extra < 3_000
        return if (right) null else report
    }

    /** A semelhança de um lado do som com a conta, de 0 a 1, e o volume dele em relação ao dela. */
    private fun compare(sound: List<Float>, rate: Int, shift: Int, side: Int, step: Int): Pair<Double, Double> {
        var both = 0.0
        var heard = 1e-9
        var wanted = 1e-9
        for (i in 0 until minOf(sound.size / 2 - shift, rate * 2 / 5) step step) {
            val a = sound[(i + shift) * 2 + side].toDouble()
            val b = original(side, i.toDouble() / rate)
            both += a * b
            heard += a * a
            wanted += b * b
        }
        return both / sqrt(heard * wanted) to both / wanted
    }
}
