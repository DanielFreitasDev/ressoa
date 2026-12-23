package app.ressoa.playback

import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow

/** O que o celular mostra na tela bloqueada e nos botões da caixinha sobre o que está tocando. */
class NowPlaying(
    val title: String,
    val artist: String = "",
    /** Nulo quando o som não tem fim, como uma frequência. */
    val seconds: Double? = null,
    val canSkip: Boolean = false,
    /** Imagem PNG da capa. */
    val cover: ByteArray? = null,
)

/**
 * Algo que toca até alguém mandar parar: uma frequência, uma música, um arquivo do celular. O [SoundHub] garante que só um toca por
 * vez e cuida das interrupções; notas de teclado soam por cima de qualquer um e não passam por aqui.
 */
interface SoundSource {
    /** O que a pessoa pediu. Muda na hora do toque. */
    val playing: StateFlow<Boolean>
    val now: StateFlow<NowPlaying?>

    /** Falso quando a tela que cuida deste som fechou: um botão de fora do app não pode religá-lo. */
    val canPlay: Boolean get() = true

    /** Quantos segundos da música passam em cada segundo do relógio. A barra da tela bloqueada anda sozinha neste passo. */
    val speed: StateFlow<Double> get() = STEADY

    /** Só o [SoundHub] chama as duas: quem quer tocar usa [SoundHub.play] e [SoundHub.pause]. */
    fun onPlay()
    fun onPause()

    fun next() = Unit
    fun previous() = Unit
    fun seek(seconds: Double) = Unit
    fun position(): Double = 0.0

    private companion object {
        val STEADY = MutableStateFlow(1.0)
    }
}
