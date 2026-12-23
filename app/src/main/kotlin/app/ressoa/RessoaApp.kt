package app.ressoa

import android.app.Application
import app.ressoa.feature.frequency.FrequencyState
import app.ressoa.playback.SoundHub
import app.ressoa.visual.android.StageController
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob

class RessoaApp : Application() {
    /** Criado no primeiro uso: abrir o widget, por exemplo, não precisa do motor. */
    val container by lazy { AppContainer(this) }
}

/** Tudo o que vive enquanto o app vive. São poucas peças, então a montagem à mão é mais clara que uma biblioteca de injeção. */
class AppContainer(app: Application) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    val hub = SoundHub(app, scope)
    val stage = StageController(hub.engine, hub::audibleFrame)
    val frequency = FrequencyState(hub)
}
