package app.ressoa.playback

import kotlinx.coroutines.flow.StateFlow

/** Um tocador com fila: o das músicas em notas ou o dos arquivos do celular. A mesma tela comanda os dois. */
interface Deck : SoundSource {
    val order: StateFlow<PlayOrder>
    fun setOrder(order: PlayOrder)
    fun toggle()
}
