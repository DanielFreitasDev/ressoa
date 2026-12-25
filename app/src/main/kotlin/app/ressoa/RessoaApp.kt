package app.ressoa

import android.app.Application
import android.content.Context
import android.content.Intent
import android.database.SQLException
import android.os.SystemClock
import android.util.Log
import android.widget.Toast
import androidx.compose.runtime.snapshotFlow
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import app.ressoa.data.RessoaData
import app.ressoa.data.Settings
import app.ressoa.design.inEnglish
import app.ressoa.engine.AudioEngine
import app.ressoa.engine.SoundBank
import app.ressoa.engine.ToneSettings
import app.ressoa.engine.ToneVoice
import app.ressoa.feature.create.CreateState
import app.ressoa.feature.editor.EditorState
import app.ressoa.feature.factory.FactoryState
import app.ressoa.feature.frequency.FrequencyState
import app.ressoa.feature.frequency.shortHz
import app.ressoa.feature.notes.NotesState
import app.ressoa.feature.play.PlayState
import app.ressoa.feature.songs.SongsState
import app.ressoa.feature.speaker.SpeakerState
import app.ressoa.playback.BassHaptics
import app.ressoa.playback.FileDeck
import app.ressoa.playback.Heard
import app.ressoa.playback.KnownSpeaker
import app.ressoa.playback.PhoneAudio
import app.ressoa.playback.SessionPlayer
import app.ressoa.playback.Shaker
import app.ressoa.playback.SongDeck
import app.ressoa.playback.SoundHub
import app.ressoa.samples.Recordings
import app.ressoa.share.ShareOwner
import app.ressoa.share.ShareState
import app.ressoa.share.VideoLook
import app.ressoa.songs.SongCatalog
import app.ressoa.songs.ToneCatalog
import app.ressoa.sound.ui.UserSounds
import app.ressoa.theory.Pitch
import app.ressoa.visual.android.StageController
import kotlinx.coroutines.CoroutineExceptionHandler
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.collectLatest
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.IOException
import kotlin.concurrent.thread

class RessoaApp : Application(), ShareOwner {
    private var warnedAt = 0L

    /** Com o celular sem espaço, o som e a tela seguem, e a pessoa fica sabendo. Outro erro continua a derrubar o app, para aparecer. */
    private val storage = CoroutineExceptionHandler { _, e ->
        if (e !is SQLException && e !is IOException) throw e
        Log.e("Ressoa", "não deu para salvar", e)
        mainExecutor.execute(::warnUnsaved)
    }
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate + storage)
    val data by lazy { RessoaData(this, scope) }

    private val parts = MutableStateFlow<AppContainer?>(null)

    /** Criado no primeiro uso: desenhar o widget, por exemplo, não precisa do motor. */
    val container by lazy { AppContainer(this).also { parts.value = it } }

    /** A área Frequência soa agora. Quem está fora da tela acompanha por aqui, mesmo antes de o app ser montado. */
    @OptIn(ExperimentalCoroutinesApi::class)
    val tonePlaying: Flow<Boolean> = parts.flatMapLatest { it?.hub?.tonePlaying ?: flowOf(false) }

    override val share get() = container.share

    override fun attachBaseContext(base: Context) {
        super.attachBaseContext(base)
        // A tela pede o motor assim que nasce. Daqui ele se prepara enquanto o Android ainda abre o app.
        thread(name = "motor") { AudioEngine.warmUp() }
    }

    /** O app já está montado. */
    val running: Boolean get() = parts.value != null

    private fun warnUnsaved() {
        // Uma mudança grava em mais de um lugar: um aviso basta para todos.
        val now = SystemClock.elapsedRealtime()
        if (warnedAt != 0L && now - warnedAt < 10_000) return
        warnedAt = now
        Toast.makeText(this, R.string.not_saved, Toast.LENGTH_LONG).show()
    }
}

/**
 * O app, ou nulo enquanto o Android devolve a cópia de segurança: nessa hora ele abre o processo com um [Application] qualquer, e ainda
 * assim pode chamar o widget, um serviço ou a tela. Cair ali interromperia a volta dos dados, com os de antes já apagados. Quem recebe
 * nulo não faz nada, e o Android encerra o processo quando a cópia termina.
 */
val Context.ressoaApp: RessoaApp? get() = applicationContext as? RessoaApp

/** Tudo o que vive enquanto o app vive. São poucas peças, então a montagem à mão é mais clara que uma biblioteca de injeção. */
class AppContainer(app: RessoaApp) {
    private val scope = app.scope
    val data = app.data

    /** Nulo até a primeira leitura do disco. A abertura do app espera por ela, para o tema não piscar. */
    val settings: StateFlow<Settings?> = data.preferences.settings.stateIn(scope, SharingStarted.Eagerly, null)

    /** As gravações dos instrumentos e o que se guarda delas na memória. */
    private val bank = SoundBank(Recordings.source(app.assets))
    private val userSounds = UserSounds(data.timbres, bank)
    val hub = SoundHub(app, scope, bank)
    val stage = StageController(hub.engine, hub::audibleFrame)
    private val haptics = BassHaptics(hub, scope, Shaker.of(app))
    val frequency = FrequencyState(hub, data, scope)

    /** A frequência em que a caixinha em uso treme mais, medida na tela Caixinha. Nula enquanto ninguém mediu. */
    private val spot = MutableStateFlow<Double?>(null)

    /** A que as músicas usam. Sem medida, ou se a pessoa não quer o ponto nelas, vale a que se espera de uma caixinha dessas. */
    private val songShakeHz = combine(spot, hub.route, settings) { measured, route, now ->
        measured?.takeIf { now?.songsUseSpot != false } ?: route.likelySpotHz
    }.stateIn(scope, SharingStarted.Eagerly, hub.route.value.likelySpotHz)
    private val phone = PhoneAudio(app, scope)
    private val catalog = SongCatalog(app.assets)
    val songs = SongsState(
        hub, songDeck(), FileDeck(app, hub, scope, phone), catalog, data, phone, scope, songDeck(), ToneCatalog(app.assets), songShakeHz,
    )

    /** A música em que a pessoa trabalha: a mesma em Criar e no editor. */
    private val workbench = songDeck()
    val create = CreateState(hub, workbench, songDeck(), data, scope, userSounds, english = { app.inEnglish })
    val editor = EditorState(hub, workbench, data, scope, userSounds, catalog::load)
    val notes = NotesState(hub, songDeck(), data, scope, userSounds)
    val factory = FactoryState(hub, data, scope, userSounds)
    val play = PlayState(hub, data, scope)
    val speaker = SpeakerState(app, hub, data, scope)

    val share = ShareState(
        app, scope, data.exchange, bank, SandPicture::cover, { stage.request.run { VideoLook(locked, theme, reduced) } },
    )

    /** O que a tela bloqueada e os botões da caixinha comandam. */
    val sessionPlayer by lazy { SessionPlayer(hub, scope) }

    init {
        val ready = settings.filterNotNull()
        scope.launch {
            frequency.restore(ready.first())
            stage.update { it.copy(idleHz = frequency.mainHz) }
        }
        scope.launch { ready.map { it.speakerProtection }.distinctUntilChanged().collect { hub.protection = it } }
        scope.launch { ready.map { it.bassHarmonics }.distinctUntilChanged().collect { hub.bassHarmonics = it } }
        scope.launch { ready.collect { haptics.enabled.value = it.bassVibration } }
        scope.launch {
            @OptIn(ExperimentalCoroutinesApi::class)
            hub.route.map { it.key }.distinctUntilChanged().flatMapLatest(data.speakers::observe).collect { saved ->
                spot.value = saved?.shakeHz?.toDouble()
                hub.setKnownSpeaker(saved?.let { KnownSpeaker(it.deviceKey, it.bassLimitHz?.toDouble(), it.syncOffsetMs / 1000f) })
            }
        }
        scope.launch {
            @OptIn(ExperimentalCoroutinesApi::class)
            hub.current.flatMapLatest { it?.playing ?: flowOf(false) }.distinctUntilChanged().filter { it }.collect { keepSounding(app) }
        }
        scope.launch {
            val sound = snapshotFlow { Triple(frequency.tone, frequency.toy, frequency.mainHz) }
            combine(sound, hub.tonePlaying) { heard, on -> heard to on }.collectLatest { (heard, on) ->
                if (!on) return@collectLatest
                val (tone, toy, hz) = heard
                val locale = app.resources.configuration.locales[0]
                val english = app.inEnglish
                val height = "${shortHz(if (toy == null) tone.main.hz else hz, locale)} Hz"
                val title = if (toy == null) height else if (english) toy.en else toy.pt
                val detail = if (toy == null) Pitch.nearest(tone.main.hz).label(english) else height
                hub.tone.describe(title, detail, hub.tone.now.value?.cover)
                // A roda muda a frequência muitas vezes por segundo: a figura espera ela parar.
                delay(300)
                val figure = if (toy == null) tone else ToneSettings(listOf(ToneVoice(hz = hz)))
                // Se a placa precisar nascer de novo em silêncio, nasce com a última figura que soou.
                stage.update { it.copy(idleHz = figure.main.hz) }
                hub.tone.describe(title, detail, withContext(Dispatchers.Default) { SandPicture.cover(figure) })
            }
        }
        scope.launch {
            combine(ready.map { it.favoriteTone }, hub.tonePlaying) { tone, on -> tone to on }
                .distinctUntilChanged()
                .collect { refreshFavorite(app) }
        }
        // O som pode nascer do widget ou do botão da caixinha, sem tela nenhuma. Se ela já está à vista, onStart chega na hora.
        hub.eco = true
        ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStart(owner: LifecycleOwner) {
                hub.eco = false
            }

            override fun onStop(owner: LifecycleOwner) {
                hub.eco = true
                // Depois daqui o Android pode encerrar o app sem avisar.
                scope.launch { data.songs.flush() }
                frequency.flush()
                songs.flush()
                // Sem favorita, o widget mostra a última frequência usada.
                refreshFavorite(app)
            }
        })
    }

    private fun songDeck() = SongDeck(
        hub, scope,
        {
            withContext(Dispatchers.IO) {
                userSounds.bring(it.song)
                bank.prepare(it.song, it.transpose) { isActive }
            }
        },
        songShakeHz::value, SandPicture::cover,
    )

    /** O que se compartilha sai tão forte quanto as outras músicas, mesmo com camadas caladas ou com um timbre da pessoa. */
    suspend fun leveled(heard: Heard): Heard {
        userSounds.measure(heard.song)
        return withContext(Dispatchers.Default) { heard.leveled() }
    }

    /** Com este serviço de pé, o Android deixa o som seguir com a tela apagada e mostra os controles nela. */
    private fun keepSounding(app: RessoaApp) {
        try {
            app.startService(Intent(app, SoundService::class.java))
        } catch (_: IllegalStateException) {
            // App fora da tela: só o widget e os controles de fora tocam daqui, e eles mesmos já abriram o serviço.
        }
    }

    /**
     * Toca a frequência favorita ou, se já há uma frequência tocando, para. Sem favorita, toca a última. No fim conta em [done] se
     * algo ficou tocando.
     */
    fun toggleFavorite(done: (playing: Boolean) -> Unit) {
        if (hub.tonePlaying.value) {
            hub.playTone(false)
            scope.launch {
                // Trocar o som antes de ele sumir faria ouvir a troca.
                delay(FADE_MS)
                if (!hub.tonePlaying.value) frequency.giveBackIfUntouched()
            }
            return done(false)
        }
        scope.launch {
            val saved = settings.filterNotNull().first()
            // Com o app acabando de nascer, o som da última vez pode ainda não ter chegado à tela.
            frequency.restore(saved)
            frequency.recall(saved.favoriteTone?.tone ?: saved.lastTone)
            hub.playTone(true)
            done(hub.tonePlaying.value)
        }
    }

    fun change(transform: (Settings) -> Settings) {
        scope.launch { data.preferences.update(transform) }
    }

    private companion object {
        const val FADE_MS = 500L
    }
}
