package app.ressoa.feature.play

import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableIntStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import app.ressoa.data.RessoaData
import app.ressoa.playback.SoundHub
import app.ressoa.visual.StageTheme
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withTimeoutOrNull
import kotlin.math.exp

/**
 * A área da criança: a cena aberta, os dedos na tela e a saída. Enquanto ela está aberta, o motor fica no modo infantil, com teto
 * de volume próprio e sem nada acima de 8 kHz.
 */
@Stable
class PlayState(private val hub: SoundHub, private val data: RessoaData, private val scope: CoroutineScope) {
    private val sound = KidSound(hub)
    private val worlds = arrayOfNulls<World>(Place.entries.size)
    internal val arc = Arc()
    internal val mesh by lazy { GrainMesh() }

    internal var place by mutableStateOf(Place.FIREWORKS)
        private set
    internal val world: World get() = worlds[place.ordinal] ?: create(place).also { worlds[place.ordinal] = it }

    /** Algo se move, então a tela pede quadros. Parada, ela não gasta nada. */
    internal var awake by mutableStateOf(true)
        private set

    /** Muda a cada quadro; o desenho lê para saber que envelheceu. */
    internal var tick by mutableIntStateOf(0)
        private set

    /** Muda quando as peças da cena trocam de lugar: o leitor de tela precisa saber. */
    internal var arrangement by mutableIntStateOf(0)
        private set

    /** Quanto dos dois segundos da saída já passou, de 0 a 1. */
    internal var hold by mutableFloatStateOf(0f)
        private set

    /** Os dois segundos passaram: a tela já pode fechar. */
    internal var leaving by mutableStateOf(false)
        private set

    /** Quanto os anéis dos cantos aparecem. */
    internal var cornersShown = 0f
        private set
    internal var remind = 0f
        private set

    private val fingers = LongArray(FINGERS) { FREE }
    private val job = IntArray(FINGERS)

    internal var isOpen = false
        private set
    private var entered = false
    private var warm = false
    private var limits: Job? = null
    private var closing: Job? = null

    private var width = 0f
    private var height = 0f
    private var dp = 1f
    private var theme = StageTheme.DARK
    private var reduced = false
    private var lastNanos = 0L
    private var pace = 1f / 120

    /** A última nota e quanto ela ainda brilha. */
    internal val glowNote: Int get() = sound.glowNote
    internal val glow: Float get() = sound.glow

    private fun create(place: Place): World = when (place) {
        Place.FIREWORKS -> Fireworks(sound)
        Place.SEA -> Sea(sound)
        Place.SPACE -> Space(sound)
        Place.ANIMALS -> Animals(sound)
        Place.BUBBLES -> Bubbles(sound)
        Place.DRUMS -> Drums(sound)
        Place.SEQUENCE -> SequenceGame(sound)
        Place.HIGH_LOW -> HighLowGame(sound)
        Place.FIND -> FindGame(sound)
    }

    /** A área abriu: cala o que tocava e liga o modo infantil. */
    internal fun open() {
        if (isOpen) return
        isOpen = true
        entered = false
        leaving = false
        hold = 0f
        closing?.cancel()
        hub.current.value?.let { if (it.playing.value) hub.pause(it) }
        if (!warm) hub.warmUp()
        warm = true
        sound.fadeTo(1f)
        hub.engine.setKidsMode(true, DEFAULT_CAP)
        limits = scope.launch {
            data.preferences.settings.map { it.kidsMaxVolume }.distinctUntilChanged().collect { hub.engine.setKidsMode(true, it) }
        }
        enter()
    }

    /** O som da criança some devagar, e só depois o volume e os canais voltam ao que eram. */
    internal fun close() {
        if (!isOpen) return
        isOpen = false
        limits?.cancel()
        hush()
        closing = scope.launch {
            for (k in FADE_STEPS downTo 0) {
                val left = k / FADE_STEPS.toFloat()
                sound.fadeTo(left * left)
                delay(FADE_MILLIS / FADE_STEPS)
            }
            // O eco que sobra termina ainda dentro do teto: desligá-lo antes faria a cauda subir de volume.
            withTimeoutOrNull(TAIL_MILLIS) { while (!hub.engine.idle) delay(40) }
            sound.restore()
            hub.engine.setKidsMode(false, DEFAULT_CAP)
            hub.coolDown()
            warm = false
        }
    }

    /** Solta tudo o que soa e esquece os dedos: o app saiu da tela ou a área fechou. */
    internal fun hush() {
        for (slot in fingers.indices) if (fingers[slot] != FREE) lift(slot)
        sound.silence()
    }

    internal fun resize(
        width: Float, height: Float, dp: Float, left: Float, top: Float, right: Float, theme: StageTheme, reduced: Boolean,
    ) {
        val ceiling = arc.bottom
        arc.resize(width, height, dp, left, top, right)
        // A cena se arruma de novo e esquece as peças que os dedos seguravam: sem soltar antes, a nota de cada um ficaria presa.
        if (width != this.width || height != this.height || dp != this.dp || ceiling != arc.bottom) letGo()
        this.width = width
        this.height = height
        this.dp = dp
        this.theme = theme
        this.reduced = reduced
        fit()
        enter()
        wake()
    }

    private fun fit() = world.let {
        it.reduced = reduced
        it.paint(theme)
        it.resize(width, height, arc.bottom, dp)
        arrangement++
    }

    private fun enter() {
        if (entered || !isOpen || width == 0f) return
        entered = true
        fit()
        world.enter()
        // Quem abriu foi um adulto: é a hora de ele ver por onde se sai.
        remind = WELCOME_SECONDS
        wake()
    }

    internal fun go(next: Place) {
        if (next == place) return
        if (!isOpen) {
            place = next
            return
        }
        letGo()
        place = next
        fit()
        world.enter()
        wake()
    }

    /** O leitor de tela tocou em uma peça. */
    internal fun tap(spot: Spot) {
        spot.tap()
        wake()
    }

    /** Toca o som de apresentação da cena, para quem não alcança a tela com o dedo. */
    internal fun sample() {
        world.greet()
        wake()
    }

    /** Sai na hora: para quem usa leitor de tela, que não consegue segurar dois cantos. */
    internal fun leave() {
        if (leaving) return
        close()
        leaving = true
    }

    /** O gesto de voltar não fecha nada: só mostra por onde se sai. */
    internal fun showWayOut() {
        remind = 2.5f
        wake()
    }

    /** Um [mouse] não segura dois cantos ao mesmo tempo: para ele, um canto vale pelos dois. */
    internal fun down(id: Long, x: Float, y: Float, mouse: Boolean = false) {
        val slot = fingers.indexOf(FREE)
        if (slot < 0 || !isOpen) return
        fingers[slot] = id
        val corner = arc.cornerAt(x, y)
        val target = if (corner < 0) arc.at(x, y) else null
        job[slot] = when {
            corner >= 0 -> if (mouse) BOTH else corner
            target != null -> ARC
            else -> WORLD
        }
        if (target != null) go(target) else if (corner < 0) world.down(slot, x, y)
        wake()
    }

    internal fun move(id: Long, x: Float, y: Float) {
        val slot = fingers.indexOf(id)
        if (slot < 0) return
        // Quem escorrega para fora do canto deixou de segurar.
        val corner = arc.cornerAt(x, y)
        val slipped = if (job[slot] == BOTH) corner < 0 else job[slot] <= RIGHT && corner != job[slot]
        if (slipped) job[slot] = ARC
        if (job[slot] == WORLD) world.move(slot, x, y)
        wake()
    }

    internal fun up(id: Long) {
        val slot = fingers.indexOf(id)
        if (slot >= 0) lift(slot)
        wake()
    }

    /** Tira da cena os dedos que tocavam nela. Cada um precisa sair da tela e tocar de novo. */
    private fun letGo() {
        for (slot in fingers.indices) if (job[slot] == WORLD && fingers[slot] != FREE) lift(slot)
    }

    private fun lift(slot: Int) {
        fingers[slot] = FREE
        if (job[slot] == WORLD) world.up(slot)
    }

    private fun holding(corner: Int): Boolean {
        for (i in fingers.indices) if (fingers[i] != FREE && (job[i] == corner || job[i] == BOTH)) return true
        return false
    }

    /** Pede quadros até tudo parar outra vez. */
    internal fun wake() {
        awake = true
    }

    internal fun frame(nanos: Long) {
        val dt = if (lastNanos == 0L) 1f / 120 else ((nanos - lastNanos) / 1e9f).coerceIn(0f, 0.25f)
        lastNanos = nanos
        if (step(dt)) return
        lastNanos = 0L
        awake = false
    }

    /** Avança [dt] segundos. Falso quando não há mais nada se movendo. */
    internal fun step(dt: Float): Boolean {
        // Fechada, a área ainda aparece por um instante, mas nada nela pode começar a soar.
        if (!isOpen) return false
        val left = holding(LEFT)
        val right = holding(RIGHT)
        hold = if (left && right) (hold + dt / HOLD_SECONDS).coerceAtMost(1f) else (hold - dt * 3).coerceAtLeast(0f)
        remind = (remind - dt).coerceAtLeast(0f)
        val wanted = if (left || right || remind > 0f) 1f else 0f
        cornersShown += (wanted - cornersShown) * (1 - exp(-dt / 0.12f))
        if (hold >= 1f) leave()

        adapt(dt)
        // Um quadro que atrasou não vira um salto: a física anda no máximo um trinta avos de segundo.
        val calm = dt.coerceAtMost(1f / 30)
        val moving = world.step(calm)
        val sounding = sound.step(calm)
        if (world.arrangement != seen) {
            seen = world.arrangement
            arrangement++
        }
        tick++
        return moving || sounding || left || right || hold > 0f || cornersShown > 0.01f || sound.glow > 0.01f
    }

    private var seen = -1

    /** Menos grãos quando os quadros atrasam, e todos de volta quando sobra tempo. */
    private fun adapt(dt: Float) {
        pace += (dt.coerceAtMost(0.05f) - pace) * 0.04f
        val world = world
        if (pace > 1f / 52) world.quality = (world.quality - 0.01f).coerceAtLeast(0.4f)
        else if (pace < 1f / 57) world.quality = (world.quality + 0.004f).coerceAtMost(1f)
    }

    internal companion object {
        const val HOLD_SECONDS = 2f
        private const val WELCOME_SECONDS = 4f
        private const val DEFAULT_CAP = 0.5f
        private const val FADE_STEPS = 16
        private const val FADE_MILLIS = 420L
        private const val TAIL_MILLIS = 1_500L
        private const val FREE = Long.MIN_VALUE

        // O que cada dedo está fazendo.
        private const val LEFT = 0
        private const val RIGHT = 1
        private const val BOTH = 2
        private const val ARC = 3
        private const val WORLD = 4
    }
}
