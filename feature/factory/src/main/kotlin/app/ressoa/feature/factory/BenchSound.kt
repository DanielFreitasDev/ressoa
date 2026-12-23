package app.ressoa.feature.factory

import app.ressoa.engine.Instrument
import app.ressoa.engine.SoundShape
import app.ressoa.playback.SongDeck
import app.ressoa.playback.SoundHub
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Leva o timbre da bancada ao motor: monta o som em outra thread e troca o instrumento da frase e o do piano sem parar nada. Enquanto o
 * dedo arrasta, só o pedido mais novo é montado. A nota que já soa termina com o som antigo.
 *
 * O instrumento é daqui, e não do `SoundBank`: o banco guarda para sempre cada som que recebe, e um arrasto cria dezenas por segundo.
 */
internal class BenchSound(
    private val hub: SoundHub, scope: CoroutineScope, private val deck: SongDeck,
    private val onReady: (craft: Craft, wave: FloatArray) -> Unit,
) {
    private val wanted = MutableStateFlow<Craft?>(null)
    private var instrument: Instrument? = null

    init {
        scope.launch {
            wanted.filterNotNull().collect { craft ->
                val (wave, made) = withContext(Dispatchers.Default) {
                    craft.wave(WAVE_POINTS) to Instrument.synth(craft.patch(), SoundShape.CUSTOM)
                }
                put(made)
                onReady(craft, wave)
            }
        }
        // Ao receber a frase, o motor usa o som do banco: o da bancada entra logo depois, venha o pedido da tela ou da caixinha.
        scope.launch { hub.engine.song.state.map { it.song }.distinctUntilChanged().filterNotNull().collect { dressPhrase() } }
    }

    fun show(craft: Craft) {
        wanted.value = craft
    }

    private fun dressPhrase() {
        val song = hub.engine.song.state.value.song ?: return
        // O motor pode estar com a música de outra área, e o canal é dela.
        if (song !== deck.state.value.song) return
        instrument?.let { hub.engine.setInstrument(PHRASE_CHANNEL, it.handle) }
        if (deck.transport.value.loop == null) deck.setLoop(Phrase.loop.first, Phrase.loop.last + 1)
    }

    private fun put(made: Instrument) {
        val old = instrument
        instrument = made
        hub.engine.setInstrument(HAND_CHANNEL, made.handle)
        dressPhrase()
        old?.retire { hub.engine.retireInstrument(it) }
    }

    companion object {
        const val WAVE_POINTS = 256

        /** Só a Fábrica usa este canal ao vivo; a área Notas começa pelo primeiro. */
        const val HAND_CHANNEL = 23
        private const val PHRASE_CHANNEL = 0
    }
}
