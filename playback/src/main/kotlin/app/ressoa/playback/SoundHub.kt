package app.ressoa.playback

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import androidx.core.content.ContextCompat
import app.ressoa.engine.AudioEngine
import app.ressoa.engine.EngineOutput
import app.ressoa.engine.SpeakerGuard
import app.ressoa.engine.android.AudioOutput
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

/**
 * Dono do motor no celular. Abre a saída quando algo vai soar, fecha quando nada soa há alguns segundos e se comporta como um bom
 * player: pausa quando outro app toma o som ou quando o fone é puxado, e volta quando a interrupção acaba.
 *
 * As funções são chamadas da thread principal, e [scope] precisa ser dela.
 */
class SoundHub(context: Context, private val scope: CoroutineScope, openOutput: (AudioEngine) -> EngineOutput = ::AudioOutput) {
    private val app = context.applicationContext
    private val audio = app.getSystemService(AudioManager::class.java)

    val engine = AudioEngine()
    val output: EngineOutput = openOutput(engine)

    private val _tonePlaying = MutableStateFlow(false)
    val tonePlaying: StateFlow<Boolean> = _tonePlaying.asStateFlow()

    /** Abrir e fechar a saída conversa com o sistema e pode levar dezenas de milissegundos: na thread da tela, ela engasgaria. */
    private val door = Dispatchers.IO.limitedParallelism(1)

    private var closing: Job? = null
    private var resumeAfterLoss = false
    private var hasFocus = false

    private val attributes: AudioAttributes = AudioAttributes.Builder()
        .setUsage(AudioAttributes.USAGE_MEDIA)
        .setContentType(AudioAttributes.CONTENT_TYPE_MUSIC)
        .build()

    private val focusRequest = AudioFocusRequest.Builder(AudioManager.AUDIOFOCUS_GAIN)
        .setAudioAttributes(attributes)
        .setOnAudioFocusChangeListener(::onFocus)
        .build()

    private val watcher = RouteWatcher(app, attributes)

    /** O que se sabe da caixinha em uso além do que o Android conta: medido ou escolhido na tela Caixinha. */
    private val known = MutableStateFlow<KnownSpeaker?>(null)

    /** Por onde o som sai, já com o que foi salvo sobre o aparelho. */
    val route: StateFlow<OutputRoute> = combine(watcher.route, known) { route, speaker ->
        if (speaker?.key == route.key && speaker.lowHz != null) route.copy(lowHz = speaker.lowHz) else route
    }.stateIn(scope, SharingStarted.Eagerly, watcher.route.value)

    /** O volume do celular está no zero. */
    val muted: StateFlow<Boolean> get() = watcher.muted

    /** Reduz o que a caixa não alcança e os agudos fortes demais. */
    var protection = true
        set(value) {
            field = value
            protect(route.value)
        }

    private val noisy = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            // O fone saiu ou a caixinha desligou: sem esta pausa, o som pularia para o alto-falante do celular.
            resumeAfterLoss = false
            stopEverything()
        }
    }

    init {
        ContextCompat.registerReceiver(app, noisy, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY), ContextCompat.RECEIVER_NOT_EXPORTED)
        scope.launch { route.collect(::protect) }
    }

    /** Ajustes salvos de uma caixinha. Valem enquanto o som sair por ela. */
    fun setKnownSpeaker(speaker: KnownSpeaker?) {
        known.value = speaker
        output.syncOffset = if (speaker?.key == watcher.route.value.key) speaker.syncOffsetSeconds else 0f
    }

    private fun protect(route: OutputRoute) {
        // O alto-falante do celular já se protege sozinho: baixar o volume dele só esconderia o som.
        val low = if (route.kind == OutputKind.PHONE) 0.0 else (route.lowHz ?: 0.0) * GUARD_MARGIN
        engine.setGuard(SpeakerGuard(protection, low, OutputRoute.HIGH_HZ))
    }

    /** Amostra do motor que está sendo ouvida em [nanos]; o visual desenha a partir dela. */
    fun audibleFrame(nanos: Long): Long = if (output.running) output.audibleFrame(nanos) else engine.frames

    fun playTone(on: Boolean) {
        if (on) {
            if (!acquire()) return
            engine.setToneRamp(rampSeconds())
            engine.playTone(true)
            _tonePlaying.value = true
        } else {
            resumeAfterLoss = false
            silenceTone()
        }
    }

    /** Em caixa, o grave começa baixo e sobe devagar: dá tempo de baixar o volume antes de ela sofrer. */
    private fun rampSeconds(): Float = when {
        !protection || route.value.kind != OutputKind.SPEAKER -> 0.05f
        engine.tone.value.voices.minOf { it.hz } < GENTLE_BELOW_HZ -> 1.2f
        else -> 0.3f
    }

    private fun silenceTone() {
        engine.playTone(false)
        _tonePlaying.value = false
        closeWhenQuiet()
    }

    /** Abre a saída sem tocar nada, para a primeira nota de um teclado não atrasar. */
    fun warmUp() {
        closing?.cancel()
        open()
    }

    fun coolDown() {
        if (!_tonePlaying.value) closeWhenQuiet()
    }

    private fun acquire(): Boolean {
        closing?.cancel()
        if (!hasFocus) {
            if (audio.requestAudioFocus(focusRequest) != AudioManager.AUDIOFOCUS_REQUEST_GRANTED) return false
            hasFocus = true
        }
        open()
        return true
    }

    /** O motor já está pronto para soar: o som começa quando a saída pedir as primeiras amostras. */
    private fun open() {
        scope.launch { if (!withContext(door) { output.start(live = true) }) stopEverything() }
    }

    private fun closeWhenQuiet() {
        closing?.cancel()
        closing = scope.launch {
            delay(1_500)
            while (!engine.idle) delay(250)
            delay(2_500)
            withContext(door) { output.stop() }
            if (hasFocus) audio.abandonAudioFocusRequest(focusRequest)
            hasFocus = false
        }
    }

    private fun stopEverything() = silenceTone()

    private fun onFocus(change: Int) {
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS -> {
                hasFocus = false
                resumeAfterLoss = false
                stopEverything()
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                resumeAfterLoss = _tonePlaying.value
                stopEverything()
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
                hasFocus = true
                if (resumeAfterLoss) playTone(true)
                resumeAfterLoss = false
            }
        }
    }

    private companion object {
        /** O grave anunciado é otimista, então a redução começa um pouco acima dele. */
        const val GUARD_MARGIN = 1.15
        const val GENTLE_BELOW_HZ = 200.0
    }
}

/** O que ficou salvo sobre uma caixinha. [key] é a de [OutputRoute]. */
data class KnownSpeaker(val key: String, val lowHz: Double?, val syncOffsetSeconds: Float)
