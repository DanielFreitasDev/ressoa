package app.ressoa.visual.android

import android.util.Log
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Modifier
import androidx.compose.ui.composed
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.layout.boundsInWindow
import androidx.compose.ui.layout.findRootCoordinates
import androidx.compose.ui.layout.onGloballyPositioned
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.ressoa.engine.AudioEngine
import app.ressoa.visual.EffectDirector
import app.ressoa.visual.EffectId
import app.ressoa.visual.SoundFrame
import app.ressoa.visual.StageGlide
import app.ressoa.visual.StageSettings
import app.ressoa.visual.StageTheme
import app.ressoa.visual.StageTransition
import app.ressoa.visual.StillSound
import java.util.concurrent.CopyOnWriteArrayList
import kotlin.math.roundToInt

/** O que a interface pede ao palco. Cada mudança publica um pedido novo inteiro, que a thread do desenho lê sem trava. */
data class StageRequest(
    val theme: StageTheme = StageTheme.DARK,
    /** Efeito travado pela pessoa. Nulo deixa o app escolher: pela música, se a área mostra uma ([followsSong]), ou [rest]. */
    val locked: EffectId? = null,
    val rest: EffectId = EffectId.PLATE,
    val followsSong: Boolean = false,
    /** Que som parado combina com a tela aberta. */
    val still: StillSound = StillSound.LAST,
    val reduced: Boolean = false,
    val density: Float = 3f,
    /** Parte livre da tela, onde o desenho se centraliza. */
    val focus: Rect? = null,
    /** A área da tela aberta em que [focus] está. É maior do que ele quando uma gaveta cobre um pedaço. */
    val place: Rect? = null,
    /**
     * Áreas com texto, de que a matéria desvia, cada uma com quem a pediu. Fora as que estão dentro de outra, cabem
     * [StageSettings.COVERS].
     */
    val covered: Map<Any, Rect> = emptyMap(),
    /** Frequência da figura de antes do primeiro som. Zero enquanto o app não leu a da última vez: a placa espera sem areia. */
    val idleHz: Double = 0.0,
    val touchX: Float = 0f,
    val touchY: Float = 0f,
    val touchForce: Float = 0f,
    /** Outra tela cobre o palco inteiro: ele para de desenhar até ela sair. */
    val paused: Boolean = false,
) {
    /** Copia para [settings], que cada camada reaproveita entre os quadros. As áreas vão para [glide], que as leva até o lugar. */
    internal fun applyTo(settings: StageSettings, glide: StageGlide) {
        settings.theme = theme
        settings.reduced = reduced
        settings.density = density
        glide.aim[0] = focus?.left ?: 0f
        glide.aim[1] = focus?.top ?: 0f
        glide.aim[2] = focus?.right ?: 0f
        glide.aim[3] = focus?.bottom ?: 0f
        glide.uncover()
        for ((key, area) in covered) glide.cover(key, area.left, area.top, area.right, area.bottom)
        settings.touchX = touchX
        settings.touchY = touchY
        settings.touchForce = touchForce
    }
}

/**
 * Liga a interface ao palco, que é uma superfície só atrás do app inteiro.
 *
 * [audibleFrame] diz qual amostra do motor o ouvido escuta em um instante: é com ela que a imagem anda junto do som, mesmo
 * com o atraso do Bluetooth.
 */
@Stable
class StageController(val engine: AudioEngine, val audibleFrame: (nanos: Long) -> Long) {
    @Volatile
    var request = StageRequest()
        private set

    /** As duas camadas do palco, que dormem quando nada se move, são acordadas por aqui. */
    internal val listeners = CopyOnWriteArrayList<() -> Unit>()

    /** Quem está em cena, para as duas camadas trocarem de efeito juntas. */
    internal val transition = StageTransition(EffectId.PLATE, onStart = ::wake)

    /** O efeito em cena ou que está entrando, para a interface mostrar. */
    var effect by mutableStateOf(EffectId.PLATE)
        private set

    /** A nota que se ouve em um arquivo do celular, para a interface ter a cor dela. Nula sem arquivo ou em silêncio. */
    var fileNote by mutableStateOf<Int?>(null)
        private set

    /**
     * Os que este aparelho não consegue desenhar. Cada marca de placa de vídeo tem o seu compilador, e os testes do computador não alcançam
     * todos: um efeito recusado dá lugar a outro, em vez de fechar o app.
     */
    var refused by mutableStateOf(emptySet<EffectId>())
        private set

    /**
     * A tela aberta não deixou lugar para o desenho, como em meia tela dividida, e quem a monta põe a placa lisa no lugar dele. Sem isto,
     * valeria como livre a janela inteira, e a matéria passaria por trás de tudo o que se lê.
     */
    var crowded by mutableStateOf(false)
        private set

    private val director = EffectDirector()

    private val covers = LinkedHashMap<Any, Rect>()
    private val focuses = LinkedHashMap<Any, StageFocus>()
    private val sheets = LinkedHashMap<Any, StageSheet>()

    fun update(change: (StageRequest) -> StageRequest) {
        val next = change(request)
        if (next == request) return
        request = next
        wake()
    }

    internal fun wake() = listeners.forEach { it() }

    /** Trava [effect] ou, com nulo, deixa o app escolher: pela música que toca, se [followsSong], ou [rest]. */
    fun choose(effect: EffectId?, rest: EffectId = EffectId.PLATE, followsSong: Boolean = false) {
        update { it.copy(locked = effect, rest = rest, followsSong = followsSong) }
        if (effect != null || !followsSong) show(effect ?: rest)
    }

    private fun show(effect: EffectId, endNanos: Long = 0L, cut: Boolean = false) {
        val possible = effect.orAnother(refused)
        if (this.effect != possible) this.effect = possible
        transition.request(possible, endNanos, cut)
    }

    /** As duas camadas avisam por aqui, cada uma da sua thread. */
    @Synchronized
    internal fun refuse(effect: EffectId, why: Exception) {
        Log.e("Ressoa", "este aparelho não desenha o efeito ${effect.pt}", why)
        refused += effect
        val instead = effect.orAnother(refused)
        if (this.effect == effect) this.effect = instead
        transition.refuse(effect, instead)
        wake()
    }

    /**
     * No automático, a música troca a cena. A camada que desenha o efeito principal chama a cada quadro, com o som que vai ser ouvido em
     * [present]; durante uma troca as duas desenham, e só uma pode contar o tempo.
     */
    internal fun direct(sound: SoundFrame, present: Long) = synchronized(director) {
        hear(sound)
        val wanted = request
        if (wanted.locked != null || !wanted.followsSong) return@synchronized
        val effect = director.direct(sound) ?: wanted.rest
        show(effect, present + (director.inSeconds * 1e9).toLong(), director.cut)
    }

    /** Guarda a nota do arquivo. Sem som nenhum, [sound] é nulo. */
    internal fun hear(sound: SoundFrame?) {
        val note = if (sound != null && sound.fromFile && sound.playing) sound.leadMidi.roundToInt() else null
        if (note != fileNote) fileNote = note
    }

    fun touch(x: Float, y: Float, force: Float) = update { it.copy(touchX = x, touchY = y, touchForce = force) }

    internal fun cover(key: Any, bounds: Rect?) {
        if (bounds == null || bounds.isEmpty) covers.remove(key) else covers[key] = bounds
        aim()
    }

    /** Manda quem chegou por último. A tela que está saindo ainda se mexe, com as barras do Android, e não toma o palco de volta. */
    internal fun focus(key: Any, focus: StageFocus?) {
        if (focus == null) focuses.remove(key) else focuses[key] = focus
        aim()
    }

    internal fun sheet(key: Any, sheet: StageSheet?) {
        if (sheet == null) sheets.remove(key) else sheets[key] = sheet
        aim()
    }

    private fun aim() {
        val ruler = focuses.values.lastOrNull()
        val whole = ruler?.area ?: Rect.Zero
        crowded = minOf(whole.width, whole.height) < LEAST_ROOM * request.density
        // Os textos da tela nova podem chegar antes da área livre dela: sozinhos, valeriam para a anterior.
        if (crowded) return
        val free = sheets.values.fold(whole) { left, sheet -> sheet.cut(left) }
        update { it.copy(focus = free, place = whole, covered = if (ruler?.bare == true) emptyMap() else covers.toMap()) }
    }

    private companion object {
        /** A menor área em que um desenho ainda se entende, em dp. Acima do teclado deitado sobram 33. */
        const val LEAST_ROOM = 24f
    }
}

/** A área livre de uma tela. Com [bare], nela não há texto: os controles que ainda estão sumindo já não seguram a cena. */
internal data class StageFocus(val area: Rect, val bare: Boolean)

/** Uma gaveta que para em [place] e ainda está [down] pixels abaixo dele. Nos últimos [fade] antes da borda dela o palco já some. */
internal data class StageSheet(val place: Rect, val fade: Float, val down: Float) {
    /** Zero com ela fora da tela, e 1 no lugar. */
    private val risen get() = 1f - (down / place.height).coerceIn(0f, 1f)

    /**
     * O que fica à vista de [free]. A gaveta que passa pela frente corta embaixo. A que fica do lado, como no celular deitado, corta a
     * direita, e quando só encosta na beira não muda nada. Quem decide é o lugar onde ela para: no caminho, a conta trocaria de lado.
     */
    fun cut(free: Rect): Rect {
        val covered = free.intersect(place)
        if (covered.isEmpty || covered.width < free.width * TOUCH) return free
        val above = (place.top - free.top) * free.width
        val beside = (place.left - free.left) * free.height
        if (beside > maxOf(above, 0f)) {
            val right = maxOf(place.left - fade, free.left + free.width * LEAST)
            return free.copy(right = free.right + (minOf(right, free.right) - free.right) * risen)
        }
        return free.copy(bottom = minOf(free.bottom, maxOf(place.top + down - fade * risen, free.top + free.height * LEAST)))
    }

    private companion object {
        /** Com a tela dividida, uma gaveta pode cobrir o palco quase todo. Menos que isto, o desenho seria um risco. */
        const val LEAST = 0.3f

        /** Parte da largura do palco que ainda conta como beira. */
        const val TOUCH = 0.12f
    }
}

val LocalStage = staticCompositionLocalOf<StageController?> { null }

/** O desenho do palco se centraliza na área deste elemento. Com [bare], ele a tem só para si, sem texto nenhum. */
fun Modifier.stageFocus(stage: StageController?, bare: Boolean = false): Modifier = if (stage == null) this else composed {
    val key = remember { Any() }
    DisposableEffect(stage) { onDispose { stage.focus(key, null) } }
    onGloballyPositioned { stage.focus(key, StageFocus(it.boundsInWindow(), bare)) }
}

/**
 * Uma gaveta que sobe por cima do palco: o desenho sobe com ela e cabe inteiro na parte que continua à vista. [down] é quanto ela está
 * abaixo do lugar onde para, em pixels, e [fade], a faixa logo acima da borda em que o palco já some.
 */
fun Modifier.stageSheet(stage: StageController?, fade: Dp, down: () -> Float): Modifier = if (stage == null) this else composed {
    val key = remember { Any() }
    val above = with(LocalDensity.current) { fade.toPx() }
    val now by rememberUpdatedState(down)
    var place by remember { mutableStateOf<Rect?>(null) }
    LaunchedEffect(stage, above) {
        try {
            snapshotFlow { place?.let { StageSheet(it, above, now()) } }.collect { stage.sheet(key, it) }
        } finally {
            stage.sheet(key, null)
        }
    }
    onGloballyPositioned { place = it.boundsInWindow() }
}

enum class StageEdge { TOP, BOTTOM, START, END }

/**
 * A areia desvia deste elemento e de uma margem em volta, para o texto dele continuar fácil de ler. Com [upTo], a área limpa
 * segue até aquelas bordas da janela, sem deixar uma faixa de areia presa entre o elemento e a borda.
 */
fun Modifier.stageClear(stage: StageController?, vararg upTo: StageEdge, margin: Dp = 8.dp): Modifier =
    if (stage == null) this else composed {
    val key = remember { Any() }
    val extra = with(LocalDensity.current) { margin.toPx() }
    DisposableEffect(stage) { onDispose { stage.cover(key, null) } }
    onGloballyPositioned {
        val b = it.boundsInWindow()
        val window = it.findRootCoordinates().size
        stage.cover(
            key,
            Rect(
                if (StageEdge.START in upTo) 0f else b.left - extra,
                if (StageEdge.TOP in upTo) 0f else b.top - extra,
                if (StageEdge.END in upTo) window.width.toFloat() else b.right + extra,
                if (StageEdge.BOTTOM in upTo) window.height.toFloat() else b.bottom + extra,
            ),
        )
    }
}

/**
 * Área limpa em volta de algo que muda de largura sem novo layout, como o número de Hz: a areia corre rente a ele. Encosta na borda da
 * janela que estiver perto. Com o palco de um lado, como no celular deitado, não o atravessa.
 */
@Stable
class StageIsland internal constructor(private val stage: StageController?, private val margin: Float) {
    private var place = Rect.Zero
    private var window = 0f
    private var width = 0f

    fun resize(width: Float) {
        this.width = width
        publish()
    }

    internal fun place(bounds: Rect, window: Float) {
        place = bounds
        this.window = window
        publish()
    }

    internal fun remove() = stage?.cover(this, null)

    private fun publish() {
        if (place.isEmpty || width <= 0f) return
        val near = margin * 3
        val end = place.left + width + margin
        stage?.cover(
            this,
            Rect(
                if (place.left <= near) 0f else place.left - margin, place.top - margin / 2,
                if (end >= window - near) window else end, place.bottom + margin,
            ),
        )
    }
}

@Composable
fun rememberStageIsland(margin: Dp = 10.dp): StageIsland {
    val stage = LocalStage.current
    val space = with(LocalDensity.current) { margin.toPx() }
    val island = remember(stage, space) { StageIsland(stage, space) }
    DisposableEffect(island) { onDispose { island.remove() } }
    return island
}

fun Modifier.stageIsland(island: StageIsland): Modifier =
    onGloballyPositioned { island.place(it.boundsInWindow(), it.findRootCoordinates().size.width.toFloat()) }
