package app.ressoa.sound.ui

import android.content.Context
import androidx.compose.foundation.layout.Spacer
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Immutable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.graphics.StrokeJoin
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.unit.dp
import app.ressoa.data.UserTimbre
import app.ressoa.engine.factory.SavedTimbre
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.InputStream
import kotlin.math.abs

/**
 * O retrato de um timbre: um ciclo da onda dele, de -1 a 1, e como o volume anda depois do toque, de 0 a 1. Os dos timbres do app foram
 * medidos no som que o motor faz (`SoundPrintsTest`, em `:feature:notes`) e moram em `res/raw/sound_prints.txt`.
 */
@Immutable
class SoundPrint(val wave: FloatArray, val envelope: FloatArray) {
    /** Uma letra por ponto: o arquivo inteiro cabe em poucos quilobytes. */
    fun encode(): String = wave.joinToString("") { letter((it + 1) / 2) } + " " + envelope.joinToString("") { letter(it) }

    companion object {
        const val WAVE_POINTS = 48
        const val ENVELOPE_POINTS = 24
        private const val LETTERS = "0123456789ABCDEFGHIJKLMNOPQRSTUVWXYZabcdefghijklmnopqrstuvwxyz"

        private fun letter(value: Float) = LETTERS[(value.coerceIn(0f, 1f) * (LETTERS.length - 1) + 0.5f).toInt()].toString()

        private fun numbers(text: String) = FloatArray(text.length) { LETTERS.indexOf(text[it]).toFloat() / (LETTERS.length - 1) }

        fun decode(wave: String, envelope: String): SoundPrint =
            SoundPrint(numbers(wave).also { for (i in it.indices) it[i] = it[i] * 2 - 1 }, numbers(envelope))

        @Volatile
        private var all: Map<String, SoundPrint>? = null

        /** Os de todos os timbres e baterias do app, pelo id. Lê do disco na primeira vez. */
        fun all(context: Context): Map<String, SoundPrint> =
            all ?: read(context.resources.openRawResource(R.raw.sound_prints)).also { all = it }

        private fun read(file: InputStream) = file.bufferedReader().useLines { lines ->
            lines.filter { it.isNotBlank() }
                .associate { line -> line.split(' ').let { (id, wave, envelope) -> id to decode(wave, envelope) } }
        }

        /** O de um timbre da pessoa, tirado dos ajustes dele. Nulo se ele veio de uma versão mais nova do app. */
        fun of(timbre: UserTimbre): SoundPrint? {
            val wave = SavedTimbre.wave(timbre.kind, timbre.json, WAVE_POINTS) ?: return null
            val top = wave.maxOf { abs(it) }.coerceAtLeast(1e-4f)
            return SoundPrint(FloatArray(wave.size) { wave[it] / top }, FloatArray(ENVELOPE_POINTS) { i -> minOf(1f, (i + 1) / 4f) })
        }
    }
}

/** O retrato de [timbre], ou nulo enquanto ele não foi lido. */
@Composable
fun rememberSoundPrint(timbre: String, mine: UserTimbre? = null): SoundPrint? {
    val context = LocalContext.current
    val print by produceState<SoundPrint?>(null, timbre, mine) {
        // Ler um arquivo não espera a vez das contas: medir timbres e montar músicas ocupam aquela fila por segundos.
        value = if (mine != null) withContext(Dispatchers.Default) { SoundPrint.of(mine) }
        else withContext(Dispatchers.IO) { SoundPrint.all(context)[timbre] }
    }
    return print
}

/** O som em um risco: a onda do timbre crescendo e sumindo como ele cresce e some. */
@Composable
fun SoundPrintGlyph(print: SoundPrint?, color: () -> Color, modifier: Modifier = Modifier, bold: Boolean = false) = Spacer(
    modifier.drawWithCache {
        val path = Path()
        val line = Stroke((if (bold) 2.4.dp else 1.5.dp).toPx(), cap = StrokeCap.Round, join = StrokeJoin.Round)
        if (print != null) {
            val steps = CYCLES * print.wave.size
            val reach = (size.height - line.width) / 2
            for (i in 0..steps) {
                val at = i.toFloat() / steps
                val e = at * (print.envelope.size - 1)
                val k = e.toInt().coerceAtMost(print.envelope.size - 2)
                val loud = print.envelope[k] + (print.envelope[k + 1] - print.envelope[k]) * (e - k)
                val x = line.width / 2 + at * (size.width - line.width)
                val y = size.height / 2 - print.wave[i % print.wave.size] * loud * reach
                if (i == 0) path.moveTo(x, y) else path.lineTo(x, y)
            }
        }
        onDrawBehind { drawPath(path, color(), style = line) }
    },
)

private const val CYCLES = 5
