package app.ressoa.feature.speaker

import app.ressoa.engine.ToneSettings
import app.ressoa.playback.NowPlaying
import app.ressoa.playback.SoundHub
import app.ressoa.playback.SoundSource
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull

/**
 * O som desta tela. Usa o gerador da área Frequência, que é onde a proteção da caixa age, e ao parar devolve a ele o som que a pessoa
 * tinha lá.
 */
internal class SpeakerTone(private val hub: SoundHub, private val scope: CoroutineScope) : SoundSource {
    private val engine get() = hub.engine
    private val _playing = MutableStateFlow(false)
    override val playing: StateFlow<Boolean> = _playing.asStateFlow()
    private val _now = MutableStateFlow<NowPlaying?>(null)
    override val now: StateFlow<NowPlaying?> = _now.asStateFlow()

    /** Com a tela fechada, o grave sai dos controles de fora do app, e os botões da caixinha não o religam sem ninguém ver. */
    var allowed = false
        set(value) {
            field = value
            if (!value) _now.value = null
        }
    override val canPlay get() = allowed && (starting || resumes)

    private var wanted = ToneSettings()
    private var ramp = 1f
    private var borrowed: ToneSettings? = null

    /** O último som que a Caixinha pôs no motor. Se ele ainda está lá, ninguém mais mexeu, e o de antes pode voltar. */
    private var placed: ToneSettings? = null
    private var changing: Job? = null

    /** Falso no meio de uma medida: depois de uma ligação, por exemplo, uma varredura que voltasse sozinha não mediria nada. */
    private var resumes = false
    private var starting = false

    /** O som sai do zero e leva [rampSeconds] até o volume cheio. Com [resumes], ele volta sozinho depois de uma interrupção. */
    fun start(settings: ToneSettings, rampSeconds: Float, title: String, resumes: Boolean) {
        wanted = settings
        ramp = rampSeconds
        _now.value = NowPlaying(title)
        this.resumes = resumes
        starting = true
        hub.play(this)
        starting = false
    }

    /** Muda o som que está tocando, sem recomeçar. */
    fun retune(settings: ToneSettings, title: String) {
        wanted = settings
        _now.value = NowPlaying(title)
        if (borrowed != null && _playing.value) place(settings)
    }

    private fun place(settings: ToneSettings) {
        placed = settings
        engine.setTone(settings)
    }

    fun stop() {
        if (_playing.value) hub.pause(this)
    }

    override fun onPlay() {
        _playing.value = true
        changing?.cancel()
        changing = scope.launch {
            // A rampa só vale para um som que começa do silêncio.
            silence()
            if (borrowed == null) borrowed = engine.tone.value
            place(wanted)
            engine.setToneRamp(ramp)
            engine.playTone(true)
        }
    }

    override fun onPause() {
        if (!_playing.value) return
        _playing.value = false
        engine.playTone(false)
        changing?.cancel()
        changing = scope.launch {
            // Trocar de som antes do silêncio faria a nota escorregar no finzinho.
            silence()
            val before = borrowed ?: return@launch
            if (engine.tone.value == placed) engine.setTone(before)
            borrowed = null
        }
    }

    private suspend fun silence() = withTimeoutOrNull(600) { while (engine.toneHz > 0 && !hub.tonePlaying.value) delay(8) }
}
