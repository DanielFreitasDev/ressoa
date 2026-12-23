package app.ressoa

import android.app.Application
import androidx.lifecycle.DefaultLifecycleObserver
import androidx.lifecycle.LifecycleOwner
import androidx.lifecycle.ProcessLifecycleOwner
import app.ressoa.data.RessoaData
import app.ressoa.data.Settings
import app.ressoa.feature.frequency.FrequencyState
import app.ressoa.playback.KnownSpeaker
import app.ressoa.playback.SoundHub
import app.ressoa.visual.android.StageController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filterNotNull
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch

class RessoaApp : Application() {
    /** Criado no primeiro uso: abrir o widget, por exemplo, não precisa do motor. */
    val container by lazy { AppContainer(this) }
}

/** Tudo o que vive enquanto o app vive. São poucas peças, então a montagem à mão é mais clara que uma biblioteca de injeção. */
class AppContainer(app: Application) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val data = RessoaData(app, scope)

    /** Nulo até a primeira leitura do disco. A abertura do app espera por ela, para o tema não piscar. */
    val settings: StateFlow<Settings?> = data.preferences.settings.stateIn(scope, SharingStarted.Eagerly, null)

    val hub = SoundHub(app, scope)
    val stage = StageController(hub.engine, hub::audibleFrame)
    val frequency = FrequencyState(hub, data, scope)

    init {
        val ready = settings.filterNotNull()
        scope.launch { frequency.restore(ready.first().lastTone) }
        scope.launch { ready.map { it.speakerProtection }.distinctUntilChanged().collect { hub.protection = it } }
        scope.launch {
            @OptIn(ExperimentalCoroutinesApi::class)
            hub.route.map { it.key }.distinctUntilChanged().flatMapLatest(data.speakers::observe).collect { saved ->
                hub.setKnownSpeaker(saved?.let { KnownSpeaker(it.deviceKey, it.bassLimitHz?.toDouble(), it.syncOffsetMs / 1000f) })
            }
        }
        ProcessLifecycleOwner.get().lifecycle.addObserver(object : DefaultLifecycleObserver {
            override fun onStop(owner: LifecycleOwner) {
                // Depois daqui o Android pode encerrar o app sem avisar.
                scope.launch { data.songs.flush() }
            }
        })
    }

    fun change(transform: (Settings) -> Settings) {
        scope.launch { data.preferences.update(transform) }
    }
}
