package app.ressoa.playback

import android.content.Context
import android.net.Uri
import app.ressoa.engine.LoudnessMeter
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Deferred
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.async
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.ensureActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import java.io.DataInputStream
import java.io.DataOutputStream
import java.io.File
import java.io.IOException
import java.security.MessageDigest
import kotlin.math.log10
import kotlin.math.pow
import kotlin.math.sqrt

/** O que se sabe de um arquivo sem tocá-lo: o desenho do volume, de 0 a 1, e o ganho que o deixa tão alto quanto os outros. */
class FileSketch(val volume: FloatArray, val gain: Float) {
    companion object {
        const val COLUMNS = 160

        /** Para um arquivo ainda não medido: o que falta às gravações modernas, que são as mais altas. */
        const val UNKNOWN_GAIN = 0.6f

        /**
         * Gravações modernas têm uns 6 dB a mais que as antigas. Baixar as altas deixa folga para o reforço do grave não
         * esbarrar no limitador; as baixas sobem só até onde o pico delas permite.
         */
        internal fun gain(lufs: Float, peakDb: Float): Float {
            val wanted = TARGET_LUFS - lufs
            val db = if (wanted > 0) wanted.coerceAtMost((-1 - peakDb).coerceIn(0f, 6f)) else wanted
            return 10f.pow(db / 20)
        }

        private const val TARGET_LUFS = -14f
    }
}

/** Mede cada arquivo uma vez e guarda o resultado na pasta de cache do app. */
internal class FileSketches(context: Context, private val scope: CoroutineScope) {
    private val app = context.applicationContext
    private val folder = File(app.cacheDir, "volumes")
    private val known = HashMap<String, Deferred<FileSketch?>>()

    /** Medir ocupa um núcleo por alguns segundos: um de cada vez, para a música que está tocando não engasgar. */
    private val turn = Mutex()

    /** Nulo se o arquivo não abre. Chamada da thread principal. */
    suspend fun get(uri: String): FileSketch? {
        val work = known.getOrPut(uri) { start(uri) }
        // Uma falha não fica guardada: o arquivo pode estar em um cartão ou em uma nuvem que ainda volta.
        return work.await().also { if (it == null) known.remove(uri, work) }
    }

    private fun start(uri: String): Deferred<FileSketch?> = scope.async(Dispatchers.IO) {
        val file = File(folder, name(uri))
        read(file) ?: try {
            turn.withLock { measure(uri) }.also { write(file, it) }
        } catch (_: IOException) {
            null
        } catch (_: SecurityException) {
            null
        } catch (_: IllegalStateException) {
            null
        } catch (_: IllegalArgumentException) {
            null
        }
    }

    fun forget(uri: String) {
        known.remove(uri)
        scope.launch(Dispatchers.IO) { File(folder, name(uri)).delete() }
    }

    private suspend fun measure(uri: String): FileSketch = PcmReader(app, Uri.parse(uri)).use { reader ->
        LoudnessMeter().use { meter ->
            // Uma medida a cada pedaço de som, uns 20 a 90 ms. No fim elas são juntadas nas colunas do desenho.
            val levels = ArrayList<Float>()
            while (true) {
                currentCoroutineContext().ensureActive()
                val block = reader.next() ?: break
                var sum = 0.0
                for (v in block.sound) sum += v * v
                levels += sqrt(sum / block.sound.size.coerceAtLeast(1)).toFloat()
                // O medidor foi feito para 48 kHz. Em 44,1 kHz a curva dele anda 8% para o lado, e o erro fica abaixo de 0,3 dB.
                meter.add(block.sound, 0, block.sound.size / 2)
            }
            if (levels.isEmpty()) throw IOException("arquivo sem som")
            val loudness = meter.read()
            FileSketch(columns(levels), FileSketch.gain(loudness.integrated, loudness.truePeakDb))
        }
    }

    private fun name(uri: String) =
        MessageDigest.getInstance("SHA-256").digest(uri.toByteArray()).take(12).joinToString("") { "%02x".format(it) }

    private fun read(file: File): FileSketch? = try {
        if (!file.exists()) null else DataInputStream(file.inputStream().buffered()).use { input ->
            val gain = input.readFloat()
            FileSketch(FloatArray(FileSketch.COLUMNS) { input.readUnsignedByte() / 255f }, gain)
        }
    } catch (_: IOException) {
        null
    }

    private fun write(file: File, sketch: FileSketch) {
        folder.mkdirs()
        val fresh = File(folder, file.name + ".novo")
        DataOutputStream(fresh.outputStream().buffered()).use { out ->
            out.writeFloat(sketch.gain)
            sketch.volume.forEach { out.writeByte((it * 255).toInt()) }
        }
        fresh.renameTo(file)
    }

    internal companion object {
        /** Junta as medidas em [FileSketch.COLUMNS] colunas, em dB, com o trecho mais alto em 1 e 40 dB abaixo dele em 0. */
        fun columns(levels: List<Float>): FloatArray {
            val means = FloatArray(FileSketch.COLUMNS) { i ->
                val from = i * levels.size / FileSketch.COLUMNS
                val to = ((i + 1) * levels.size / FileSketch.COLUMNS).coerceAtLeast(from + 1).coerceAtMost(levels.size)
                val part = levels.subList(from.coerceAtMost(levels.size - 1), to)
                sqrt(part.sumOf { (it * it).toDouble() } / part.size).toFloat()
            }
            val top = means.max().coerceAtLeast(1e-6f)
            return FloatArray(means.size) { (1 + 20 * log10((means[it] / top).coerceAtLeast(1e-6f)) / 40).coerceIn(0f, 1f) }
        }
    }
}
