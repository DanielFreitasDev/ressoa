package app.ressoa.playback

import app.ressoa.engine.toys.Toy
import app.ressoa.engine.toys.Toys
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

/** O som da área Frequência: as ondas da pessoa ou uma brincadeira no lugar delas. A tela diz em [describe] o que a tela bloqueada mostra. */
class ToneSource internal constructor(private val hub: SoundHub) : SoundSource {
    private val _playing = MutableStateFlow(false)
    override val playing: StateFlow<Boolean> = _playing.asStateFlow()

    private val _now = MutableStateFlow<NowPlaying?>(null)
    override val now: StateFlow<NowPlaying?> = _now.asStateFlow()

    fun describe(title: String, detail: String, cover: ByteArray? = null) {
        _now.value = NowPlaying(title, detail, cover = cover)
    }

    private var toy: Toy? = null
    private var toyHz = 0.0

    /** Põe [toy] no lugar das ondas, do começo; nulo volta para elas. */
    fun setToy(toy: Toy?, hz: Double = toy?.baseHz ?: 0.0) {
        this.toy = toy
        toyHz = hz
        if (_playing.value) load()
    }

    /** Leva a brincadeira para [hz] sem recomeçar. */
    fun tuneToy(hz: Double) {
        val toy = toy ?: return
        toyHz = hz
        if (_playing.value) hub.engine.transposeScene(toy.layers.indices.map { toy.transpose(it, hz) })
    }

    /** Brincar e a Caixinha tomam o motor emprestado, e devolvem as ondas: por isso a brincadeira se carrega de novo a cada começo. */
    private fun load() = toy?.let { hub.engine.loadScene(it.layersAt(toyHz)) } ?: hub.engine.restoreTone()

    override fun onPlay() {
        load()
        hub.engine.setToneRamp(rampSeconds())
        hub.engine.playTone(true)
        _playing.value = true
    }

    override fun onPause() {
        hub.engine.playTone(false)
        _playing.value = false
    }

    /** Em caixa, o grave começa baixo e sobe devagar: dá tempo de baixar o volume antes de ela sofrer. */
    private fun rampSeconds(): Float = when {
        !hub.protection || hub.route.value.kind != OutputKind.SPEAKER -> if (toy == null) 0.05f else Toys.RAMP_SECONDS
        // Uma rampa longa engoliria a primeira batida da brincadeira.
        toy == null && hub.engine.tone.value.voices.minOf { it.hz } < GENTLE_BELOW_HZ -> 1.2f
        else -> 0.3f
    }

    private companion object {
        const val GENTLE_BELOW_HZ = 200.0
    }
}
