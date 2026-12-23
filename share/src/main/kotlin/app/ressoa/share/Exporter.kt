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
    /** [progress] recebe de 0 a 1 e é chamada muitas vezes por segundo de música: quem quiser cancelar lança dali. */
    suspend fun write(song: Song, format: ShareFormat, look: VideoLook, file: File, progress: (Float) -> Unit) = when (format) {
        ShareFormat.AUDIO -> writeAudio(song, file, progress)
        ShareFormat.VIDEO -> writeVideo(song, look, file, progress)
        ShareFormat.WAV -> WavWriter(file, bits = 24).use { wav -> render(song, progress, sink = wav::add) }
        ShareFormat.MIDI -> file.writeBytes(MidiWriter.write(song))
        ShareFormat.RESSOA -> file.writeBytes(pack(song).toBytes())
    }

    /** O toque vai em WAV: é o único formato que o Android repete sem nenhum silêncio entre uma volta e outra. */
    fun writeRingtone(song: Song, kind: RingtoneKind, file: File, progress: (Float) -> Unit) {
        bank.prepare(song)
        val sound = if (kind.loops) {
            loopOf(song, Excerpt.best(song), bank, progress)
        } else {
            onceOf(song, Excerpt.best(song, Excerpt.SHORT_SECONDS), bank, progress)
        }
        raise(sound, kind.loops)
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

    private fun writeVideo(song: Song, look: VideoLook, file: File, progress: (Float) -> Unit) =
        Mp4Writer(file, song.tags(cover(song)), picture = true).use { mp4 ->
            codecs.audio().use { audio ->
                var video: VideoCodec? = null
                try {
                    var frame = 0
                    var length = 0L
                    var first = 0
                    lateinit var engine: AudioEngine
                    render(song, progress, { engine = it }) { sound, offset, frames ->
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
        song: Song, progress: (Float) -> Unit, prepare: (AudioEngine) -> Unit = {}, sink: (FloatArray, offset: Int, frames: Int) -> Unit,
    ) {
        // Sem isto, a nota cuja gravação ainda não abriu sairia com a de uma vizinha.
        bank.prepare(song)
        // A cauda do último acorde passa do fim escrito.
        val expected = (song.seconds + 2) * AudioEngine.SAMPLE_RATE
        var done = 0L
        SongRenderer(bank, prepare).render(song) { sound, offset, frames ->
            sink(sound, offset, frames)
            done += frames
            progress((done / expected).toFloat().coerceAtMost(0.99f))
        }
    }
}

/** A amostra da música que se ouve no quadro [frame] do vídeo. As primeiras são o silêncio que o codificador de som pôs na frente. */
internal fun songSample(frame: Int, priming: Int): Long = frame.toLong() * Mp4Writer.FRAME_SAMPLES - priming
