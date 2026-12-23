package app.ressoa.studio

import app.ressoa.engine.SongRenderer
import app.ressoa.theory.Song
import java.nio.ByteBuffer
import java.nio.ByteOrder

/** O que o ffmpeg mede: volume integrado em LUFS e pico verdadeiro em dBTP. */
class Measured(val lufs: Double, val truePeakDb: Double)

/** Mede com o filtro `ebur128` do ffmpeg, um medidor que não é nosso. O áudio vai direto para ele, sem passar pelo disco. */
fun SongRenderer.ffmpeg(song: Song): Measured {
    val process = ProcessBuilder(
        "ffmpeg", "-hide_banner", "-nostats", "-f", "f32le", "-ar", "48000", "-ac", "2", "-i", "-", "-af", "ebur128=peak=true:framelog=quiet", "-f", "null", "-",
    ).redirectErrorStream(true).start()
    // O relatório sai só no fim, e é curto: cabe no cano sem ninguém ler enquanto o áudio entra.
    process.outputStream.use { out ->
        render(song) { sound, offset, frames ->
            val bytes = ByteBuffer.allocate(frames * 8).order(ByteOrder.LITTLE_ENDIAN)
            for (i in offset * 2 until (offset + frames) * 2) bytes.putFloat(sound[i])
            out.write(bytes.array())
        }
    }
    val report = process.inputStream.bufferedReader().readText()
    check(process.waitFor() == 0) { report }
    val summary = report.substringAfter("Summary:")
    fun value(name: String) = Regex("""$name:\s+(-?[\d.]+|-?inf)""").find(summary)?.groupValues?.get(1)?.replace("inf", "Infinity")?.toDouble() ?: error(report)
    return Measured(value("I"), value("Peak"))
}
