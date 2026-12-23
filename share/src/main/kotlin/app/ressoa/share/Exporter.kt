package app.ressoa.share

import app.ressoa.data.RessoaFile
import app.ressoa.engine.AudioEngine
import app.ressoa.engine.SongRenderer
import app.ressoa.engine.SoundBank
import app.ressoa.theory.Song
import app.ressoa.theory.midi.MidiWriter
import java.io.File

/** Escreve uma música em arquivo. Roda inteiro na thread de quem chama, que não pode ser a da interface. */
class Exporter(
    private val codecs: Codecs,
    private val bank: SoundBank,
    private val cover: (Song) -> ByteArray?,
    private val pack: suspend (Song) -> RessoaFile,
) {
    /**
     * [progress] recebe de 0 a 1 e é chamada muitas vezes por segundo de música: quem quiser cancelar lança dali. Com [clip], o vídeo leva
     * só o trecho mais conhecido.
     */
    suspend fun write(
        song: Song, format: ShareFormat, look: VideoLook, file: File, clip: Boolean = false, progress: (Float) -> Unit,
    ) = when (format) {
        ShareFormat.AUDIO -> writeAudio(song, file, progress)
        ShareFormat.VIDEO -> writeVideo(song, look, file, if (clip && canClip(song)) Excerpt.best(song) else null, progress)
        ShareFormat.PICTURE -> codecs.picture(song, look.theme, file)
        ShareFormat.WAV -> WavWriter(file, bits = 24).use { wav -> render(song, progress, sink = wav::add) }
        ShareFormat.MIDI -> file.writeBytes(MidiWriter.write(song))
        ShareFormat.RESSOA -> file.writeBytes(pack(song).toBytes())
    }

    /** O toque vai em WAV: é o único formato que o Android repete sem nenhum silêncio entre uma volta e outra. */
    fun writeRingtone(song: Song, kind: RingtoneKind, file: File, progress: (Float) -> Unit) {
        bank.prepare(song)
        val sound = ringtoneOf(song, kind, bank, progress)
        WavWriter(file, bits = 16).use { it.add(sound, 0, sound.size / 2) }
    }

    private fun writeAudio(song: Song, file: File, progress: (Float) -> Unit) =
        Mp4Writer(file, song.tags(cover(song)), picture = false).use { mp4 ->
            codecs.audio().use { audio ->
                var length = 0L
                render(song, progress) { sound, offset, frames ->
                    audio.encode(sound, offset, frames, mp4::addAudio)
                    length += frames
                }
                audio.finish(mp4::addAudio)
                mp4.finishAudio(audio.config, audio.priming, length)
            }
        }

    private fun writeVideo(song: Song, look: VideoLook, file: File, excerpt: Excerpt?, progress: (Float) -> Unit) =
        Mp4Writer(file, song.tags(cover(song)), picture = true).use { mp4 ->
            codecs.audio().use { audio ->
                var video: VideoCodec? = null
                try {
                    var frame = 0
                    var length = 0L
                    var first = 0
                    lateinit var engine: AudioEngine
                    render(song, progress, excerpt, { engine = it }) { sound, offset, frames ->
                        val painter = video ?: codecs.video(engine, song, look).also {
                            video = it
                            first = offset
                        }
                        audio.encode(sound, offset, frames, mp4::addAudio)
                        length += frames
                        // Nunca pelo relógio: o quadro sai quando o som dele já existe, demore o que demorar para desenhar.
                        while (songSample(frame, audio.priming) <= length) {
                            painter.draw(frame, first + songSample(frame, audio.priming), mp4::addVideo)
                            frame++
                        }
                    }
                    audio.finish(mp4::addAudio)
                    val painter = checkNotNull(video) { "a música não tem som" }
                    painter.finish(mp4::addVideo)
                    mp4.finishVideo(audio.config, painter.config, VIDEO_WIDTH, VIDEO_HEIGHT)
                } finally {
                    video?.close()
                }
            }
        }

    private fun render(
        song: Song, progress: (Float) -> Unit, excerpt: Excerpt? = null, prepare: (AudioEngine) -> Unit = {},
        sink: (FloatArray, offset: Int, frames: Int) -> Unit,
    ) {
        // Sem isto, a nota cuja gravação ainda não abriu sairia com a de uma vizinha.
        bank.prepare(song)
        val last = excerpt?.frames(song)?.toLong() ?: Long.MAX_VALUE
        // A cauda do último acorde passa do fim escrito.
        val expected = if (excerpt != null) last.toDouble() else (song.seconds + 2) * AudioEngine.SAMPLE_RATE
        var done = 0L
        val renderer = SongRenderer(bank) { engine ->
            prepare(engine)
            if (excerpt != null) engine.song.seek(excerpt.from.toDouble())
        }
        try {
            renderer.render(song) { sound, offset, frames ->
                val count = minOf(frames.toLong(), last - done).toInt()
                if (excerpt != null) soften(sound, offset, count, done, last)
                sink(sound, offset, count)
                done += count
                progress((done / expected).toFloat().coerceAtMost(0.99f))
                if (done >= last) throw Enough()
            }
        } catch (_: Enough) {
        }
    }

    /** O trecho sai do meio da música: entra depressa, para não perder a primeira nota, e se despede devagar. */
    private fun soften(sound: FloatArray, offset: Int, frames: Int, done: Long, last: Long) {
        for (i in 0 until frames) {
            val at = done + i
            if (at >= FADE_IN && last - at > FADE_OUT) continue
            val gain = minOf(ramp(at / FADE_IN), ramp((last - 1 - at) / FADE_OUT))
            sound[(offset + i) * 2] *= gain
            sound[(offset + i) * 2 + 1] *= gain
        }
    }

    private companion object {
        const val FADE_IN = AudioEngine.SAMPLE_RATE * 0.12
        const val FADE_OUT = AudioEngine.SAMPLE_RATE * 1.6
    }
}

/** Uma música de menos de trinta segundos vai toda: não há o que escolher. */
internal fun canClip(song: Song): Boolean = song.seconds > Excerpt.MAX_SECONDS

/** A amostra da música que se ouve no quadro [frame] do vídeo. As primeiras são o silêncio que o codificador de som pôs na frente. */
internal fun songSample(frame: Int, priming: Int): Long = frame.toLong() * Mp4Writer.FRAME_SAMPLES - priming
