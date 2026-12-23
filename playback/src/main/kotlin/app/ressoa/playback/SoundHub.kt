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
import app.ressoa.engine.android.AudioOutput
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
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

    private val noisy = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            // O fone saiu ou a caixinha desligou: sem esta pausa, o som pularia para o alto-falante do celular.
            resumeAfterLoss = false
            stopEverything()
        }
    }

    init {
        ContextCompat.registerReceiver(app, noisy, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY), ContextCompat.RECEIVER_NOT_EXPORTED)
    }

    /** Amostra do motor que está sendo ouvida em [nanos]; o visual desenha a partir dela. */
    fun audibleFrame(nanos: Long): Long = if (output.running) output.audibleFrame(nanos) else engine.frames

    fun playTone(on: Boolean) {
        if (on) {
            if (!acquire()) return
            engine.playTone(true)
            _tonePlaying.value = true
        } else {
            resumeAfterLoss = false
            silenceTone()
        }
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
}
