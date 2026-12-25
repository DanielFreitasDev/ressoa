package app.ressoa.visual.lab

import app.ressoa.engine.AudioEngine
import app.ressoa.visual.EffectId
import app.ressoa.visual.SoundFrame
import app.ressoa.visual.StageGlide
import app.ressoa.visual.StageSettings
import app.ressoa.visual.StageTheme
import app.ressoa.visual.gl.Gl
import app.ressoa.visual.gl.RenderTexture
import java.awt.image.BufferedImage
import kotlin.math.abs
import kotlin.test.assertEquals

/** O palco de um celular, em pé ou [lying], com as áreas cobertas da tela Frequência. */
internal class StageScene(
    private val gl: Gl, id: EffectId, theme: StageTheme, lying: Boolean = false, reduced: Boolean = false,
) : AutoCloseable {
    private val width = if (lying) HEIGHT else WIDTH
    private val height = if (lying) WIDTH else HEIGHT
    private val settings = StageSettings().apply {
        this.theme = theme
        this.reduced = reduced
        density = WIDTH / 411f
    }
    private val glide = StageGlide()
    private val usual = if (lying) floatArrayOf(118f, 107f, 664f, 506f) else floatArrayOf(0f, TOP, WIDTH.toFloat(), PANEL)
    private val texts = (if (lying) lyingCovers else covers).map { it.copyOf() }
    private var full = false
    private val target = RenderTexture(gl, width, height, Gl.RGBA8)
    private val grabber = FrameGrabber(gl, target)
    private val stage = LabStage(gl, id, width, height)
    private var nanos = 0L

    init {
        controls()
    }

    /** A parte livre do palco agora. */
    val free: FloatArray get() = settings.focus.copyOf()

    /** Onde começa o que cobre a largura toda embaixo. Em tela cheia, é o fim da tela. */
    val curtain: Float
        get() = settings.covered.take(settings.coveredCount)
            .filter { it[0] <= 0f && it[2] >= width && it[3] >= height }.minOfOrNull { it[1] } ?: height.toFloat()

    private fun draw(frame: SoundFrame) {
        nanos += 1_000_000_000L / FPS
        glide.follow(settings, full, 1f / FPS, width, height)
        stage.draw(frame, settings, nanos, target.framebuffer)
        assertEquals(Gl.NO_ERROR, gl.getError())
    }

    fun image(): BufferedImage = grabber.image()

    /** [seconds] em silêncio, com o número [hz] na tela. */
    fun wait(seconds: Int, hz: Double = 60.0): BufferedImage = still(seconds * FPS, hz)

    fun still(count: Int, hz: Double = 60.0): BufferedImage {
        repeat(count) {
            draw(SoundFrame().apply {
                delta = 1f / FPS
                idleHz = hz
            })
        }
        return image()
    }

    fun play(source: SoundSource, seconds: Int): BufferedImage {
        frames(source, seconds * FPS)
        return image()
    }

    fun frames(source: SoundSource, count: Int) = repeat(count) { draw(source.next(AudioEngine.SAMPLE_RATE / FPS)) }

    /** Fica do tamanho em que [other] está neste quadro, com os textos onde eles estão. */
    fun copy(other: StageScene) {
        other.settings.focus.copyInto(glide.aim)
        glide.uncover()
        repeat(other.settings.coveredCount) { i ->
            val text = other.settings.covered[i]
            glide.cover(i, text[0], text[1], text[2], text[3])
        }
    }

    /** Um painel que sobe até [top], ou volta. */
    fun panel(top: Float) {
        endAt(top)
        texts.last()[1] = top
        ask()
    }

    /** O desenho passa a caber acima de [bottom], e o painel continua onde está: é o que faz uma gaveta por cima dele. */
    fun endAt(bottom: Float) {
        glide.aim[3] = bottom
    }

    private fun ask() {
        glide.uncover()
        texts.forEachIndexed { i, it -> glide.cover(i, it[0], it[1], it[2], it[3]) }
    }

    /** Só o palco, sem texto nenhum, e a cena desliza até ele. */
    fun fullScreen() {
        full = true
        floatArrayOf(0f, 0f, width.toFloat(), height.toFloat()).copyInto(glide.aim)
        glide.uncover()
    }

    /** Os controles voltam. */
    fun controls() {
        full = false
        usual.copyInto(glide.aim)
        ask()
    }

    /** Um dedo no meio do palco, por [count] quadros em silêncio. */
    fun tap(count: Int) {
        settings.touchX = width / 2f
        settings.touchY = (settings.focus[1] + settings.focus[3]) / 2
        settings.touchForce = 1f
        still(count)
        settings.touchForce = 0f
    }

    override fun close() {
        stage.destroy()
        target.delete()
    }

    companion object {
        const val FPS = 60
        const val WIDTH = 540
        const val HEIGHT = 1170

        /** Onde acabam os ícones e onde começa o painel. */
        const val TOP = 115f
        const val PANEL = 578f

        /** Onde o painel começa quando está aberto. */
        const val OPEN = 330f
        val covers = listOf(
            floatArrayOf(0f, 0f, 150f, 102f), floatArrayOf(248f, 0f, WIDTH.toFloat(), TOP),
            floatArrayOf(0f, PANEL, WIDTH.toFloat(), HEIGHT.toFloat()),
        )

        /** Deitado: as quatro áreas, o nome do app e os controles, que vão do alto até embaixo. */
        val lyingCovers = listOf(
            floatArrayOf(0f, 0f, 129f, WIDTH.toFloat()), floatArrayOf(118f, 0f, 270f, 94f),
            floatArrayOf(652f, 0f, HEIGHT.toFloat(), WIDTH.toFloat()),
        )
    }
}

private const val NEAR = 2
private const val CONTRAST = 14
private const val BLOCK = 9

/** Parte de um retângulo com matéria por cima da placa: pontos bem mais claros ou mais escuros do que os vizinhos. */
internal fun matter(image: BufferedImage, area: FloatArray): Float {
    var found = 0
    var all = 0
    for (y in area[1].toInt() + NEAR until area[3].toInt() - NEAR) for (x in area[0].toInt() + NEAR until area[2].toInt() - NEAR) {
        val around = light(image, x - NEAR, y) + light(image, x + NEAR, y) + light(image, x, y - NEAR) + light(image, x, y + NEAR)
        if (abs(light(image, x, y) * 4 - around) > CONTRAST * 4) found++
        all++
    }
    return found / all.toFloat()
}

private fun light(image: BufferedImage, x: Int, y: Int): Int {
    val p = image.getRGB(x, y)
    return ((p shr 16 and 255) + 2 * (p shr 8 and 255) + (p and 255)) / 4
}

/** Brilho médio em quadrados de 9 pontos: os grãos trocam de lugar entre si, e o desenho é o mesmo. */
internal fun blocks(image: BufferedImage) = List((StageScene.PANEL / BLOCK).toInt()) { row ->
    List(StageScene.WIDTH / BLOCK) { column ->
        val points = BLOCK * BLOCK
        (0 until points).sumOf { light(image, column * BLOCK + it % BLOCK, row * BLOCK + it / BLOCK) } / points.toFloat()
    }
}.flatten()

internal fun apart(a: List<Float>, b: List<Float>) = a.indices.sumOf { abs(a[it] - b[it]).toDouble() }.toFloat() / a.size
