package app.ressoa.playback

import android.content.Context
import android.database.ContentObserver
import android.media.AudioAttributes
import android.media.AudioDeviceCallback
import android.media.AudioDeviceInfo
import android.media.AudioManager
import android.os.Handler
import android.os.Looper
import android.provider.Settings
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow

enum class OutputKind { PHONE, HEADPHONES, SPEAKER }

/** Por onde o som sai agora, e o que esse aparelho alcança. */
data class OutputRoute(
    val kind: OutputKind = OutputKind.PHONE,
    val name: String = "",
    /** Reconhece o mesmo aparelho da próxima vez. */
    val key: String = "phone",
    /** Grave que o aparelho ainda alcança, em Hz. Nulo quando não se sabe ou quando não há limite que importe. */
    val lowHz: Double? = PHONE_LOW_HZ,
    val wireless: Boolean = false,
) {
    /**
     * Abaixo daqui a proteção baixa o volume; 0 quando não há o que proteger. O alto-falante do celular já se protege sozinho: baixar
     * o volume dele só esconderia o som. De uma caixinha que ninguém conhece se espera o mesmo que de uma comum.
     */
    val guardHz: Double get() = if (kind == OutputKind.SPEAKER) (lowHz ?: COMMON_LOW_HZ) * GUARD_MARGIN else 0.0

    /** Onde ela deve tremer mais, enquanto ninguém mede: em um grave comum ou, se ela não chega nele, no mais fundo que alcança. */
    val likelySpotHz: Double
        get() = if (kind == OutputKind.SPEAKER) (lowHz ?: 0.0).coerceIn(COMMON_LOW_HZ, TOP_SPOT_HZ) else COMMON_LOW_HZ

    /** O que atrapalha ouvir uma frequência por aqui. */
    fun hint(hz: Double): RouteHint? = when {
        hz > HIGH_HZ -> RouteHint.TOO_HIGH
        kind == OutputKind.SPEAKER && lowHz == null -> RouteHint.SPEAKER_UNKNOWN.takeIf { hz < COMMON_LOW_HZ }
        lowHz == null || hz >= lowHz -> null
        kind == OutputKind.PHONE -> RouteHint.PHONE_TOO_LOW
        else -> RouteHint.SPEAKER_TOO_LOW
    }

    companion object {
        /** O alto-falante de um celular quase não move ar abaixo disto. */
        const val PHONE_LOW_HZ = 150.0

        /** Criança escuta agudos que adulto já não percebe: daqui para cima o volume cai. */
        const val HIGH_HZ = 12_000.0

        /** O grave da caixinha do meio do [SpeakerCatalog]: o melhor palpite para uma que não está nele. */
        private const val COMMON_LOW_HZ = 60.0

        /** O ponto se procura até aqui. */
        private const val TOP_SPOT_HZ = 200.0

        /** O grave anunciado é otimista, então a redução começa um pouco acima dele. */
        private const val GUARD_MARGIN = 1.15
    }
}

enum class RouteHint { MUTED, PHONE_TOO_LOW, SPEAKER_TOO_LOW, SPEAKER_UNKNOWN, TOO_HIGH }

/** Acompanha a saída que o Android escolheu para a música do app, e se o volume está no zero. */
internal class RouteWatcher(context: Context, private val attributes: AudioAttributes) {
    private val audio = context.getSystemService(AudioManager::class.java)
    private val main = Handler(Looper.getMainLooper())

    private val _route = MutableStateFlow(read())
    val route: StateFlow<OutputRoute> = _route.asStateFlow()

    private val _muted = MutableStateFlow(silent())
    val muted: StateFlow<Boolean> = _muted.asStateFlow()

    private val devices = object : AudioDeviceCallback() {
        override fun onAudioDevicesAdded(added: Array<out AudioDeviceInfo>) = changed()
        override fun onAudioDevicesRemoved(removed: Array<out AudioDeviceInfo>) = changed()
    }

    // O Android não avisa a mudança de volume, mas a grava nos ajustes do sistema.
    private val volume = object : ContentObserver(main) {
        override fun onChange(selfChange: Boolean) {
            _muted.value = silent()
        }
    }

    init {
        audio.registerAudioDeviceCallback(devices, main)
        context.contentResolver.registerContentObserver(Settings.System.CONTENT_URI, true, volume)
    }

    private fun changed() {
        refresh()
        // O aparelho aparece na lista um pouco antes de o som mudar para ele.
        main.postDelayed(::refresh, 600)
    }

    private fun refresh() {
        _route.value = read()
        _muted.value = silent()
    }

    private fun silent() = !audio.isVolumeFixed && audio.getStreamVolume(AudioManager.STREAM_MUSIC) == 0

    private fun read(): OutputRoute =
        audio.getAudioDevicesForAttributes(attributes).firstOrNull()?.let { routeOf(it.type, it.productName.toString()) } ?: OutputRoute()
}

/** O Bluetooth clássico não conta ao app se é fone ou caixinha. Nestes, o próprio nome diz: fone alcança o grave inteiro. */
private val HEADPHONE_NAME = Regex("""buds|pods|fone|phone|headset|\bW[HF]-""", RegexOption.IGNORE_CASE)

/** Do tipo de aparelho do Android para o que importa aqui. O mesmo nome por Bluetooth clássico ou LE é a mesma caixinha. */
internal fun routeOf(type: Int, name: String): OutputRoute {
    fun wireless(kind: OutputKind) =
        OutputRoute(kind, name, "bt:$name", SpeakerCatalog.match(name)?.lowHz.takeIf { kind == OutputKind.SPEAKER }, wireless = true)
    return when (type) {
        AudioDeviceInfo.TYPE_BUILTIN_SPEAKER, AudioDeviceInfo.TYPE_BUILTIN_SPEAKER_SAFE, AudioDeviceInfo.TYPE_BUILTIN_EARPIECE ->
            OutputRoute()
        AudioDeviceInfo.TYPE_WIRED_HEADSET, AudioDeviceInfo.TYPE_WIRED_HEADPHONES, AudioDeviceInfo.TYPE_USB_HEADSET ->
            OutputRoute(OutputKind.HEADPHONES, name, "wired", lowHz = null)
        AudioDeviceInfo.TYPE_BLE_HEADSET, AudioDeviceInfo.TYPE_HEARING_AID, AudioDeviceInfo.TYPE_BLE_HEARING_AID ->
            wireless(OutputKind.HEADPHONES)
        AudioDeviceInfo.TYPE_BLUETOOTH_A2DP, AudioDeviceInfo.TYPE_BLUETOOTH_SCO ->
            wireless(if (HEADPHONE_NAME in name) OutputKind.HEADPHONES else OutputKind.SPEAKER)
        AudioDeviceInfo.TYPE_BLE_SPEAKER, AudioDeviceInfo.TYPE_BLE_BROADCAST -> wireless(OutputKind.SPEAKER)
        else -> OutputRoute(OutputKind.SPEAKER, name, "other:$name", SpeakerCatalog.match(name)?.lowHz)
    }
}
