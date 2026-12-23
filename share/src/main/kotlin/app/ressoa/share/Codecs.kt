package app.ressoa.share

import app.ressoa.engine.AudioEngine
import app.ressoa.theory.Song
import app.ressoa.visual.EffectId
import app.ressoa.visual.StageTheme
import java.io.File

/** Como o vídeo é desenhado: o tema do palco e o efeito travado nele. Sem um travado, a música escolhe e troca. */
data class VideoLook(val effect: EffectId? = null, val theme: StageTheme = StageTheme.DARK, val reduced: Boolean = false)

/** O que só o Android sabe fazer. Nos testes, codificadores de mentira tomam o lugar. */
interface Codecs {
    fun audio(): AudioCodec

    /** Tudo no codificador de vídeo roda na thread que o abriu: o OpenGL é dela. */
    fun video(engine: AudioEngine, song: Song, look: VideoLook): VideoCodec

    /** Escreve em [file] o retrato de [song], do tamanho da tela. */
    fun picture(song: Song, theme: StageTheme, file: File)
}

/** Som em AAC. Cada pacote que sai são 1024 amostras. */
interface AudioCodec : AutoCloseable {
    /** Amostras que o codificador põe antes da primeira de verdade. */
    val priming: Int

    /** Dados de abertura do decodificador. Só valem depois de [finish]. */
    val config: ByteArray

    fun encode(sound: FloatArray, offset: Int, frames: Int, out: (packet: ByteArray) -> Unit)
    fun finish(out: (packet: ByteArray) -> Unit)
}

/** Imagem em H.264, com marcas de início. */
interface VideoCodec : AutoCloseable {
    val config: ByteArray

    /** Desenha o quadro [index] com o som que o motor tinha na amostra [heard]. */
    fun draw(index: Int, heard: Long, out: (picture: ByteArray, key: Boolean) -> Unit)
    fun finish(out: (picture: ByteArray, key: Boolean) -> Unit)
}

/** Vídeo em pé, no tamanho em que os aplicativos de mensagem mostram a tela cheia. */
internal const val VIDEO_WIDTH = 1080
internal const val VIDEO_HEIGHT = 1920
