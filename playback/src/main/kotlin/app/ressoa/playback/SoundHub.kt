package app.ressoa.playback

import android.content.BroadcastReceiver
import android.content.Context
import android.content.Intent
import android.content.IntentFilter
import android.media.AudioAttributes
import android.media.AudioFocusRequest
import android.media.AudioManager
import android.os.SystemClock
import androidx.core.content.ContextCompat
import app.ressoa.engine.AudioEngine
import app.ressoa.engine.EngineOutput
import app.ressoa.engine.LiveNotes
import app.ressoa.engine.OutputParam
import app.ressoa.engine.SoundBank
import app.ressoa.engine.SpeakerGuard
import app.ressoa.engine.android.AudioOutput
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.log10

/**
 * Dono do motor no celular. Abre a saída quando algo vai soar, fecha quando nada soa há alguns segundos, deixa só um [SoundSource]
 * tocar por vez e se comporta como um bom player: pausa quando outro app toma o som ou quando o fone é puxado, e volta quando a
 * interrupção acaba.
 *
 * As funções são chamadas da thread principal, e [scope] precisa ser dela.
 */
class SoundHub(
    context: Context,
    private val scope: CoroutineScope,
    /** Todos os sons do app. */
    val bank: SoundBank,
    openOutput: (AudioEngine) -> EngineOutput = ::AudioOutput,
) {
    private val app = context.applicationContext
    private val audio = app.getSystemService(AudioManager::class.java)

    val engine = AudioEngine(bank)
    val output: EngineOutput = openOutput(engine)

    private val _current = MutableStateFlow<SoundSource?>(null)

    /** O que está tocando ou tocou por último. */
    val current: StateFlow<SoundSource?> = _current.asStateFlow()

    /** A área Frequência como algo que toca. */
    val tone = ToneSource(this)
    val tonePlaying: StateFlow<Boolean> get() = tone.playing

    /** Abrir e fechar a saída conversa com o sistema e pode levar dezenas de milissegundos: na thread da tela, ela engasgaria. */
    private val door = Dispatchers.IO.limitedParallelism(1)

    private var closing: Job? = null
    private val _waiting = MutableStateFlow(false)

    /** Uma ligação ou um aviso tomou a vez do som, e ele volta sozinho no fim. Pausar enquanto isso desiste da volta. */
    val waiting: StateFlow<Boolean> = _waiting.asStateFlow()
    private var hasFocus = false

    /** Telas de tocar com o dedo que estão abertas. */
    private var instruments = 0

    /**
     * App fora da tela: o motor para de guardar o que só o visual usa, as contas ficam mais espaçadas e a próxima saída a abrir é a que
     * gasta menos. Trocar de saída cala o som por um instante, então a música só troca na virada para a próxima.
     */
    var eco = false
        set(value) {
            field = value
            engine.setEco(value)
            _awake.value = !value && output.running
            restInstruments()
            changing?.cancel()
            changing = scope.launch { changeUnderTone() }
        }
    private var changing: Job? = null

    /** A saída aberta é a de resposta rápida, que gasta mais. */
    private var quick = true

    /** Quanto do tom se ouve: o sono abaixa aos poucos, e a troca de saída cala por um instante. */
    private var toneLevel = 1f
        set(value) {
            field = value
            engine.setToneLevel(value)
        }

    private val _awake = MutableStateFlow(false)

    /** A saída está aberta e o app, na tela: vale a pena acompanhar o som. */
    val awake: StateFlow<Boolean> = _awake.asStateFlow()

    /** O acelerômetro está medindo a caixinha, e uma vibração do próprio celular estragaria a medida. */
    val still = MutableStateFlow(false)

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

    /** Em caixa pequena, o grave das músicas que ela não alcança ganha harmônicos que ela alcança. */
    var bassHarmonics = true
        set(value) {
            field = value
            protect(route.value)
        }

    private val _sleepAt = MutableStateFlow<Long?>(null)

    /** Quando o som vai sumir sozinho, no relógio de `SystemClock.elapsedRealtime`. */
    val sleepAt: StateFlow<Long?> = _sleepAt.asStateFlow()
    private var sleeping: Job? = null

    private val noisy = object : BroadcastReceiver() {
        override fun onReceive(context: Context, intent: Intent) {
            // O fone saiu ou a caixinha desligou: sem esta pausa, o som pularia para o alto-falante do celular.
            _waiting.value = false
            silence()
        }
    }

    /** Um tom pode soar a noite inteira sem virada nenhuma: ele abaixa, troca de saída e volta. */
    private suspend fun changeUnderTone() {
        // Quem só espia uma mensagem e volta não ouve troca nenhuma.
        if (eco) delay(5_000)
        if (!tonePlaying.value || quick != eco) return
        engine.setToneLevel(0f)
        try {
            delay(120)
            start()
        } finally {
            engine.setToneLevel(toneLevel)
        }
    }

    private suspend fun start(): Boolean {
        val live = !eco
        return withContext(door) { output.start(live) }.also { if (it) quick = live }
    }

    /**
     * O Android pode tomar a saída, como quando a caixinha some, e ela nem sempre reabre sozinha. Com algo tocando, tenta outra vez; se não
     * der, a tela mostra que parou, em vez de fingir que toca.
     */
    private suspend fun keepOpen() {
        while (true) {
            delay(1_000)
            if (!output.running && !start()) silence()
        }
    }

    init {
        ContextCompat.registerReceiver(
            app, noisy, IntentFilter(AudioManager.ACTION_AUDIO_BECOMING_NOISY), ContextCompat.RECEIVER_NOT_EXPORTED,
        )
        scope.launch { route.collect(::protect) }
        scope.launch {
            @OptIn(ExperimentalCoroutinesApi::class)
            current.flatMapLatest { it?.playing ?: flowOf(false) }.collectLatest { on -> if (on) keepOpen() }
        }
    }

    /** Amostra do motor que está sendo ouvida em [nanos]; o visual desenha a partir dela. */
    fun audibleFrame(nanos: Long): Long = if (output.running) output.audibleFrame(nanos) else engine.frames

    fun play(source: SoundSource) {
        // Pegar a vez para não tocar nada calaria o outro app à toa.
        if (!source.canPlay || !acquire()) return
        _waiting.value = false
        _current.value?.let { if (it !== source) it.onPause() }
        _current.value = source
        source.onPlay()
    }

    fun pause(source: SoundSource) {
        _waiting.value = false
        source.onPause()
        closeWhenQuiet(soon = route.value.wireless)
    }

    /** Deixa [source] parado à mão dos controles de fora do app. O que já esteve em cena desde a abertura fica. */
    fun offer(source: SoundSource) {
        if (_current.value == null) _current.value = source
    }

    fun playTone(on: Boolean) = if (on) play(tone) else pause(tone)

    /**
     * Pede a vez ao Android e abre a saída, que fecha sozinha no silêncio. Falso quando outro som manda, como em uma ligação: nada novo
     * deve soar.
     */
    fun ready(): Boolean = (hasFocus && output.running || acquire()).also { if (it) closeWhenQuiet() }

    /**
     * Toca uma nota de teclado, por cima do que estiver tocando, na amostra [at] quando ela vem marcada. Devolve o número dela para
     * `engine.live`, ou [LiveNotes.NONE] quando o app não está com a vez.
     */
    fun note(pitch: Float, velocity: Float = 0.8f, channel: Int = LiveNotes.FIRST_CHANNEL, at: Long = LiveNotes.NOW): Int =
        if (ready()) engine.live.start(pitch, velocity, channel, at) else LiveNotes.NONE

    /** Uma tela de tocar com o dedo abriu: a saída fica pronta, para a primeira nota não atrasar. Combine com [coolDown]. */
    fun warmUp() {
        instruments++
        open()
        closeWhenQuiet()
    }

    fun coolDown() {
        instruments = (instruments - 1).coerceAtLeast(0)
        closeWhenQuiet()
    }

    /**
     * Com o app fora da tela, ninguém toca com o dedo: a saída pode fechar. Na volta, ela abre antes da primeira nota. O que já está
     * tocando fica como está, porque trocar de saída cortaria o som.
     */
    private fun restInstruments() {
        if (instruments == 0 || _current.value?.playing?.value == true) return
        if (!eco) open()
        closeWhenQuiet()
    }

    /** Daqui a [minutes] minutos o som some devagar e para. Nulo desiste. */
    fun sleepIn(minutes: Int?) {
        sleeping?.cancel()
        _sleepAt.value = minutes?.let { SystemClock.elapsedRealtime() + it * 60_000L }
        if (minutes == null) return
        sleeping = scope.launch {
            try {
                delay(minutes * 60_000L)
                for (step in FADE_STEPS downTo 0) {
                    val left = step / FADE_STEPS.toFloat()
                    toneLevel = left * left
                    engine.setOutput(OutputParam.MUSIC_GAIN_DB, if (step == 0) -90f else 40f * log10(left))
                    delay(FADE_MILLIS / FADE_STEPS)
                }
                _current.value?.let(::pause)
                // Antes do silêncio, o volume de volta traria junto o resto do eco. Quem já mandou tocar de novo não espera por isso.
                withTimeoutOrNull(LONGEST_TAIL_MILLIS) { while (!engine.idle && _current.value?.playing?.value != true) delay(20) }
            } finally {
                toneLevel = 1f
                engine.setOutput(OutputParam.MUSIC_GAIN_DB, 0f)
                _sleepAt.value = null
            }
        }
    }

    /** Ajustes salvos de uma caixinha. Valem enquanto o som sair por ela. */
    fun setKnownSpeaker(speaker: KnownSpeaker?) {
        known.value = speaker
        output.syncOffset = if (speaker?.key == watcher.route.value.key) speaker.syncOffsetSeconds else 0f
    }

    private fun protect(route: OutputRoute) {
        engine.setGuard(SpeakerGuard(protection, route.guardHz, OutputRoute.HIGH_HZ))
        // No alto-falante do celular o corte só abre espaço para o que se ouve: não é proteção, e não se desliga com ela.
        val cuts = protection || route.kind == OutputKind.PHONE
        engine.setOutput(OutputParam.SPEAKER_LOW_HZ, if (cuts) (route.lowHz ?: 0.0).toFloat() else 0f)
        engine.setOutput(OutputParam.BASS_HARMONICS, if (route.lowHz == null || !bassHarmonics) 0f else HARMONICS)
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
        scope.launch {
            if (start()) _awake.value = !eco else silence()
        }
    }

    /**
     * Fecha a saída depois de um silêncio seguido. As telas de tocar com o dedo a seguram, para a nota seguinte não atrasar.
     *
     * Sem fio, a saída aberta tem outro preço: mesmo em silêncio, o Android diz à caixinha que a música toca, e o botão dela pede outra
     * pausa em vez de continuar. Por isso a pausa ali fecha assim que o motor se cala ([soon]), e as telas de tocar seguram menos tempo.
     */
    private fun closeWhenQuiet(soon: Boolean = false) {
        closing?.cancel()
        closing = scope.launch {
            if (!soon) delay(1_500)
            var quiet = 0
            while (quiet < if (soon) 1 else patience()) {
                delay(CHECK_MILLIS)
                quiet = if (engine.idle) quiet + 1 else 0
            }
            withContext(door) { output.stop() }
            _awake.value = false
            if (hasFocus) audio.abandonAudioFocusRequest(focusRequest)
            hasFocus = false
        }
    }

    /** Quantas conferidas seguidas em silêncio fecham a saída agora. */
    private fun patience() = when {
        eco || instruments == 0 -> QUIET_CHECKS
        route.value.wireless -> HAND_CHECKS
        else -> Int.MAX_VALUE
    }

    private fun silence() {
        _current.value?.onPause()
        // Os bichos de Brincar falam pelo tom sem passar por uma fonte de som.
        engine.playTone(false)
        repeat(LiveNotes.CHANNELS) { engine.live.releaseAll(LiveNotes.FIRST_CHANNEL + it) }
        closeWhenQuiet()
    }

    private fun onFocus(change: Int) {
        when (change) {
            AudioManager.AUDIOFOCUS_LOSS -> {
                hasFocus = false
                _waiting.value = false
                silence()
            }
            AudioManager.AUDIOFOCUS_LOSS_TRANSIENT -> {
                // O pedido continua na fila do Android, que devolve a vez no fim da ligação, dure ela o quanto durar.
                hasFocus = false
                // Antes do silêncio: quem mostra o som lá fora precisa saber, já na pausa, que ela não veio da pessoa.
                _current.value?.let { if (it.playing.value) _waiting.value = it.canPlay }
                silence()
            }
            AudioManager.AUDIOFOCUS_GAIN -> {
                hasFocus = true
                val source = _current.value
                if (_waiting.value && source?.canPlay == true) play(source) else closeWhenQuiet()
                _waiting.value = false
            }
        }
    }

    internal companion object {
        const val HARMONICS = 0.6f
        const val FADE_STEPS = 100
        const val FADE_MILLIS = 12_000L

        const val CHECK_MILLIS = 250L

        /** Dois segundos e meio. */
        const val QUIET_CHECKS = 10

        /** Meio minuto: quem para um instante para pensar na próxima nota não a ouve atrasada. */
        const val HAND_CHECKS = 120
        const val LONGEST_TAIL_MILLIS = 3_000L
    }
}

/** O que ficou salvo sobre uma caixinha. [key] é a de [OutputRoute]. */
data class KnownSpeaker(val key: String, val lowHz: Double?, val syncOffsetSeconds: Float)
