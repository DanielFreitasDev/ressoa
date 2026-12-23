package app.ressoa.feature.speaker

import android.content.Context
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableDoubleStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.ressoa.data.CurvePoint
import app.ressoa.data.RessoaData
import app.ressoa.data.Settings
import app.ressoa.data.Speaker
import app.ressoa.engine.AudioEngine
import app.ressoa.engine.EventKind
import app.ressoa.engine.EventReader
import app.ressoa.engine.Motion
import app.ressoa.engine.SweepMode
import app.ressoa.engine.ToneSettings
import app.ressoa.engine.ToneVoice
import app.ressoa.playback.OutputKind
import app.ressoa.playback.OutputRoute
import app.ressoa.playback.SoundHub
import app.ressoa.playback.SpeakerCatalog
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.drop
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlin.math.abs
import kotlin.math.roundToInt

enum class SpeakerTab { SPOT, SHAKE, GUARD, SYNC, SAVED }

/** Como terminou a última tentativa de achar o ponto. */
internal enum class Outcome { FOUND, FOUND_BUMPED, BY_HAND, WEAK, MOVED, DISAGREE, UNCLEAR, NO_SENSOR, INTERRUPTED }

/** De onde veio o grave que a caixinha alcança. */
internal enum class ReachSource { ANNOUNCED, MEASURED, TYPED }

/** A caixinha em uso e a medida que está sendo feita nela. */
@Stable
class SpeakerState internal constructor(
    private val hub: SoundHub, private val data: RessoaData, private val scope: CoroutineScope, private val sensor: TremorSensor,
    /** Agora, ou o instante de um quadro da tela, no relógio de `System.nanoTime`. */
    private val clock: (frame: Long?) -> Long,
) {
    constructor(context: Context, hub: SoundHub, data: RessoaData, scope: CoroutineScope) :
        this(hub, data, scope, Accelerometer(context), { it ?: System.nanoTime() })

    val route: StateFlow<OutputRoute> get() = hub.route
    val muted: StateFlow<Boolean> get() = hub.muted
    val saved: StateFlow<List<Speaker>> = data.speakers.observe().stateIn(scope, SharingStarted.Lazily, emptyList())

    /** O que já se guardou da caixinha em uso. */
    val here: StateFlow<Speaker?> =
        combine(hub.route, saved) { route, all -> all.firstOrNull { it.deviceKey == route.key } }
            .stateIn(scope, SharingStarted.Eagerly, null)
    internal val settings: StateFlow<Settings> = data.preferences.settings.stateIn(scope, SharingStarted.Lazily, Settings())

    var tab by mutableStateOf(SpeakerTab.SPOT)
        private set

    private val tone = SpeakerTone(hub, scope)
    val sounding: StateFlow<Boolean> get() = tone.playing
    private val editing = Mutex()

    /** O que [listen] leu por último: a frequência que chega ao ouvido agora e a força dela. */
    internal var heardHz = 0.0
        private set
    internal var heardLevel = 0f
        private set
    private val sounds = FloatArray(AudioEngine.SNAPSHOT_STRIDE)

    /** Lê do motor o que se ouve em [nanos]. Uma vez por quadro, para o desenho. */
    internal fun listen(nanos: Long) {
        val any = tone.playing.value && hub.engine.snapshot(hub.audibleFrame(clock(nanos)), sounds) > 0 && sounds[1] < 0
        heardHz = if (any) sounds[3].toDouble() else 0.0
        heardLevel = if (any) sounds[4] else 0f
    }

    init {
        // Outra caixinha: o que está na tela não vale para ela.
        scope.launch {
            hub.route.map { it.key }.distinctUntilChanged().drop(1).collect {
                quiet()
                outcome = null
                curve = null
                offTheSpot = null
                offset = null
                typingReach = false
            }
        }
    }

    fun enter() {
        tone.allowed = true
    }

    /** Para o som e o sensor: esta tela não toca nem mede sem ninguém olhando. */
    fun leave() {
        tone.allowed = false
        quiet()
        typingReach = false
        askingToUnprotect = false
        forgotten = null
    }

    private fun quiet() {
        stopMeasuring()
        tone.stop()
        stopClaps()
    }

    fun open(next: SpeakerTab) {
        if (next == tab) return
        quiet()
        typingReach = false
        askingToUnprotect = false
        tab = next
    }

    private fun edit(key: String, name: String, change: (Speaker) -> Speaker) {
        scope.launch { editing.withLock { data.speakers.save(change(data.speakers.get(key) ?: Speaker(key, name))) } }
    }

    private fun editHere(change: (Speaker) -> Speaker) = route.value.let { edit(it.key, it.name, change) }

    // ---- achar o ponto ----

    internal val sweep = SweepPlan()
    var measuring by mutableStateOf(false)
        private set
    internal var outcome by mutableStateOf<Outcome?>(null)
        private set

    /** Segundos da varredura que já se ouviram. */
    internal var elapsed by mutableDoubleStateOf(0.0)
        private set

    /** O celular se mexeu na medida em andamento. */
    internal var bumped by mutableStateOf(false)
        private set

    /** A curva da medida de agora; nula mostra a guardada. */
    internal var curve by mutableStateOf<FloatArray?>(null)
        private set

    /** Até onde o sensor mede direto. */
    internal var clearHz by mutableDoubleStateOf(0.0)
        private set

    /** A medida não achou ponto: a tela mostra o que ela viu, e não o ponto antigo. */
    internal val refused: Boolean
        get() = outcome in setOf(Outcome.WEAK, Outcome.MOVED, Outcome.DISAGREE, Outcome.UNCLEAR, Outcome.NO_SENSOR, Outcome.INTERRUPTED)

    /** O ponto achado está onde o sensor já sente menos. */
    internal val pastTheSensor: Boolean get() = (here.value?.shakeHz ?: 0f) > clearHz
    private var probing: Job? = null
    private val log = TremorLog()

    fun toggleMeasuring() = if (measuring) stopMeasuring() else measure()

    private fun stopMeasuring() {
        probing?.cancel()
        probing = null
        if (measuring) endMeasure()
    }

    private fun endMeasure() {
        sensor.stop()
        tone.stop()
        measuring = false
        hub.still.value = false
    }

    private fun measure() {
        measuring = true
        hub.still.value = true
        outcome = null
        bumped = false
        elapsed = 0.0
        curve = if (sensor.available) FloatArray(Tremor.POINTS) else null
        val probe = Probe()
        probing = scope.launch {
            log.clear()
            if (sensor.available) sensor.start(log::add)
            val gain = if (route.value.lowHz == null) UNKNOWN_GAIN else SWEEP_GAIN
            val motion = Motion(sweep = Motion.Sweep(sweep.fromHz, sweep.toHz, sweep.seconds.toFloat(), SweepMode.PING_PONG))
            val sound = ToneSettings(listOf(ToneVoice(hz = sweep.fromHz, gain = gain)), motion)
            tone.start(sound, SWEEP_RAMP, route.value.name, resumes = false)
            val whole = tone.playing.value && probe.listen()
            val report = if (whole && sensor.available) probe.read() else null
            endMeasure()
            when {
                report != null -> conclude(report)
                else -> {
                    curve = null
                    outcome = if (whole) Outcome.NO_SENSOR else Outcome.INTERRUPTED
                }
            }
        }
    }

    private fun conclude(report: TremorReport) {
        show(report)
        outcome = when (report.finding) {
            Finding.FOUND -> if (report.bumped) Outcome.FOUND_BUMPED else Outcome.FOUND
            Finding.WEAK -> Outcome.WEAK
            Finding.MOVED -> Outcome.MOVED
            Finding.DISAGREE -> Outcome.DISAGREE
            Finding.UNCLEAR -> Outcome.UNCLEAR
        }
        if (report.finding != Finding.FOUND) return
        val points = List(Tremor.POINTS) { CurvePoint(Tremor.hz(it).toFloat(), report.curve[it]) }
        val announced = SpeakerCatalog.match(route.value.name) != null
        offTheSpot = null
        editHere { old ->
            val reach = if (announced || reachSource(old, false) == ReachSource.TYPED) old.bassLimitHz else report.reachHz?.toFloat()
            old.copy(shakeHz = tenth(report.peakHz).toFloat(), curve = points, bassLimitHz = reach)
        }
    }

    private fun show(report: TremorReport) {
        curve = report.curve
        clearHz = report.clearHz
        bumped = report.bumped
    }

    /** A pessoa sentiu o ponto. Vale com ou sem sensor. */
    fun markHere() {
        if (!measuring) return
        // Entre sentir e tocar passa um instante, e a varredura já andou.
        val hz = sweep.hz(elapsed - REACTION)
        stopMeasuring()
        outcome = Outcome.BY_HAND
        saveSpot(hz)
    }

    private fun saveSpot(hz: Double) {
        offTheSpot = null
        curve = null
        editHere { it.copy(shakeHz = tenth(hz).toFloat()) }
    }

    /** Uma varredura em andamento: junta o que se ouviu com o que o celular sentiu. */
    private inner class Probe {
        private val events = EventReader().also { while (hub.engine.events(it) > 0) Unit }
        private var start = -1L
        private val snapshot = FloatArray(AudioEngine.SNAPSHOT_STRIDE * AudioEngine.SNAPSHOT_MAX)

        /** Diferença entre o relógio do que se ouve e o do celular, em segundos. Cada leitura treme um pouco; a do meio é a boa. */
        private val shifts = ArrayDeque<Double>()
        private val driveAt = ArrayList<Double>()
        private val driveLevel = ArrayList<Float>()

        /** Acompanha a varredura até o fim. Falso se o som parou antes. */
        suspend fun listen(): Boolean = coroutineScope {
            // Filha desta medida: quem a encerra leva junto a curva que ainda estava sendo calculada.
            var reading: Job? = null
            var next = 2.0
            var asked = false
            var at = 0.0
            while (at < sweep.total + 0.2 && (asked || tone.playing.value)) {
                val nanos = clock(null)
                if (start < 0) findStart()
                if (start >= 0) {
                    at = observe(nanos)
                    if (at >= next && sensor.available && reading?.isActive != true) {
                        next = at + 0.4
                        reading = launch { show(read()) }
                    }
                    // O motor está à frente do ouvido: ele para na hora certa, e a medida espera o resto chegar.
                    if (!asked && hub.engine.frames >= start + (sweep.total * AudioEngine.SAMPLE_RATE).toLong()) {
                        asked = true
                        tone.stop()
                    }
                }
                delay(16)
            }
            reading?.cancel()
            asked
        }

        private fun findStart() {
            while (start < 0 && hub.engine.events(events) > 0) {
                for (i in 0 until events.count) if (events.type(i) == EventKind.TONE_ON) start = events.frames[i]
            }
        }

        private fun observe(nanos: Long): Double {
            val frame = hub.audibleFrame(nanos)
            val at = (frame - start).toDouble() / AudioEngine.SAMPLE_RATE
            if (at < 0) return at
            shifts += at - nanos / 1e9
            if (shifts.size > 400) shifts.removeFirst()
            val sounding = hub.engine.snapshot(frame, snapshot) > 0
            driveAt += at
            driveLevel += if (sounding) snapshot[4] else 0f
            elapsed = at.coerceAtMost(sweep.total)
            return at
        }

        suspend fun read(): TremorReport {
            val shift = shifts.sorted()[shifts.size / 2]
            val track = log.track { it / 1e9 + shift }
            val times = driveAt.toDoubleArray()
            val levels = driveLevel.toFloatArray()
            return withContext(Dispatchers.Default) {
                Tremor.read(track, sweep) { at ->
                    val i = times.binarySearch(at).let { if (it >= 0) it else -it - 1 }
                    levels[i.coerceAtMost(levels.lastIndex)]
                }
            }
        }
    }

    // ---- treme-caixa ----

    /** Frequência escolhida fora do ponto; nula segue o ponto. */
    private var offTheSpot by mutableStateOf<Double?>(null)

    internal fun shakeHz(saved: Speaker?): Double =
        offTheSpot ?: saved?.shakeHz?.toDouble() ?: maxOf(DEFAULT_HZ, route.value.lowHz ?: 0.0).coerceAtMost(sweep.toHz)

    /** A frequência no ar ainda não é a guardada como ponto. */
    internal fun isOffTheSpot(saved: Speaker?): Boolean = saved?.shakeHz?.toDouble()?.let { tenth(it) != tenth(shakeHz(saved)) } ?: true

    internal fun setShakeHz(hz: Double) {
        offTheSpot = tenth(hz.coerceIn(sweep.fromHz, sweep.toHz))
        tone.retune(steady(), route.value.name)
    }

    internal fun stepShake(by: Double) = setShakeHz(shakeHz(here.value) + by)

    fun toggleShake() {
        if (tone.playing.value) return tone.stop()
        tone.start(steady(), SHAKE_RAMP, route.value.name, resumes = true)
    }

    internal fun keepSpot() = saveSpot(shakeHz(here.value))

    internal fun backToSpot() {
        offTheSpot = null
        tone.retune(steady(), route.value.name)
    }

    private fun steady() = ToneSettings(listOf(ToneVoice(hz = shakeHz(here.value))))

    internal fun setSongsUseSpot(on: Boolean) = change { it.copy(songsUseSpot = on) }
    internal fun setHarmonics(on: Boolean) = change { it.copy(bassHarmonics = on) }

    private fun change(transform: (Settings) -> Settings) {
        scope.launch { data.preferences.update(transform) }
    }

    // ---- proteção e grave ----

    /** A chave da proteção foi tocada para desligar e espera a confirmação. */
    internal var askingToUnprotect by mutableStateOf(false)
        private set
    internal var typingReach by mutableStateOf(false)

    internal fun setProtection(on: Boolean) {
        askingToUnprotect = !on
        if (on) change { it.copy(speakerProtection = true) }
    }

    internal fun answerUnprotect(yes: Boolean) {
        askingToUnprotect = false
        if (yes) change { it.copy(speakerProtection = false) }
    }

    /** Nulo volta ao que o fabricante anuncia. */
    internal fun setReach(hz: Double?) {
        typingReach = false
        editHere { it.copy(bassLimitHz = hz?.toFloat()) }
    }

    internal fun announcedHz(route: OutputRoute): Double? = SpeakerCatalog.match(route.name)?.lowHz

    /** De onde veio o limite de [saved]; nulo quando não se sabe o limite. O medido se reconhece por sair da própria curva. */
    internal fun reachSource(saved: Speaker?, announced: Boolean): ReachSource? = when {
        saved?.bassLimitHz == null -> if (announced) ReachSource.ANNOUNCED else null
        saved.curve.any { abs(it.hz - saved.bassLimitHz!!) < 0.01f } -> ReachSource.MEASURED
        else -> ReachSource.TYPED
    }

    // ---- sincronia ----

    private val claps = Claps(hub, scope)
    var clapping by mutableStateOf(false)
        private set

    /** Ajuste em milissegundos enquanto o dedo não sai do controle; nulo mostra o guardado. */
    private var offset by mutableStateOf<Int?>(null)

    /** Toques dados no teste cego; nulo fora dele. */
    internal var blindTaps by mutableStateOf<Int?>(null)
        private set
    internal var blindFailed by mutableStateOf(false)
        private set
    private val taps = ArrayList<Double>()

    /** O atraso que o celular já conhece e desconta, em milissegundos. */
    internal var reportedMillis by mutableIntStateOf(0)
        private set
    private var watching: Job? = null

    internal fun offsetMillis(saved: Speaker?): Int = offset ?: saved?.syncOffsetMs ?: 0

    fun toggleClaps() = if (clapping) stopClaps() else startClaps()

    private fun startClaps() {
        clapping = true
        blindFailed = false
        claps.start()
        watching = scope.launch {
            while (true) {
                delay(500)
                // No começo a saída ainda não mediu o próprio atraso.
                if (hub.output.running) reportedMillis = hub.output.latencyMillis.roundToInt()
            }
        }
    }

    private fun stopClaps() {
        watching?.cancel()
        claps.stop()
        clapping = false
        blindTaps = null
    }

    /** O visual do app inteiro já anda com o valor novo; o disco recebe quando o dedo sai, em [keepOffset]. */
    internal fun setOffset(millis: Int) {
        val next = millis.coerceIn(-MAX_OFFSET, MAX_OFFSET)
        offset = next
        blindFailed = false
        hub.output.syncOffset = next / 1000f
    }

    internal fun keepOffset() {
        val millis = offset ?: return
        editHere { it.copy(syncOffsetMs = millis) }
    }

    internal fun stepOffset(by: Int) {
        setOffset(offsetMillis(here.value) + by)
        keepOffset()
    }

    /** Segundos desde a última palma ouvida em [nanos]. */
    internal fun sinceClap(nanos: Long): Float {
        claps.refresh()
        return claps.since(hub.audibleFrame(clock(nanos)))
    }

    internal fun startBlind() {
        if (!clapping) startClaps()
        blindFailed = false
        taps.clear()
        blindTaps = 0
    }

    internal fun stopBlind() {
        blindTaps = null
    }

    /** Um toque do teste cego, no relógio de `System.nanoTime`. */
    internal fun tapBlind(nanos: Long) {
        if (blindTaps == null) return
        claps.refresh()
        // Mede contra o que o celular informa, sem o ajuste que já estava valendo.
        val frame = hub.audibleFrame(nanos) + (hub.output.syncOffset * AudioEngine.SAMPLE_RATE).toLong()
        taps += claps.delayOf(frame) ?: return
        blindTaps = taps.size
        if (taps.size < BLIND_TAPS) return
        blindTaps = null
        val found = delayFrom(taps)
        if (found == null) {
            blindFailed = true
        } else {
            setOffset((found * 1000).roundToInt())
            keepOffset()
        }
    }

    // ---- guardadas ----

    /** A última esquecida, enquanto dá para voltar atrás. */
    internal var forgotten by mutableStateOf<Speaker?>(null)
        private set

    internal fun rename(speaker: Speaker, name: String) {
        if (name.isNotBlank()) edit(speaker.deviceKey, speaker.name) { it.copy(name = name.trim()) }
    }

    internal fun forget(speaker: Speaker) {
        forgotten = speaker
        if (speaker.deviceKey == route.value.key) {
            offTheSpot = null
            offset = null
            outcome = null
            curve = null
        }
        scope.launch { editing.withLock { data.speakers.delete(speaker.deviceKey) } }
    }

    internal fun undoForget() {
        val speaker = forgotten ?: return
        forgotten = null
        scope.launch { editing.withLock { data.speakers.save(speaker) } }
    }

    internal fun measureAgain() {
        open(SpeakerTab.SPOT)
        outcome = null
    }

    internal companion object {
        /** Um grave comum de caixinha, para quem ainda não mediu a sua. */
        const val DEFAULT_HZ = 60.0
        const val SWEEP_GAIN = 0.8f

        /** Sem saber até onde ela vai, a proteção não tem de onde partir: a varredura toca com metade da força. */
        const val UNKNOWN_GAIN = 0.4f

        /** A varredura começa do silêncio e leva isto até o volume cheio, ainda no grave mais fundo. */
        const val SWEEP_RAMP = 4f
        const val SHAKE_RAMP = 1.5f

        /** Entre sentir o tremor mais forte e tocar na tela, em segundos. */
        const val REACTION = 0.35
        const val MAX_OFFSET = 400
        const val BLIND_TAPS = 10

        fun tenth(hz: Double): Double = (hz * 10).roundToInt() / 10.0
    }
}

/** Se há uma caixinha de verdade no fim do som. */
internal val OutputRoute.isSpeaker: Boolean get() = kind == OutputKind.SPEAKER
