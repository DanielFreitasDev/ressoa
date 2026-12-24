package app.ressoa.visual.lab

import app.ressoa.engine.AudioEngine
import app.ressoa.visual.EffectId
import app.ressoa.visual.SoundFrame
import app.ressoa.visual.StageSettings
import app.ressoa.visual.StageTheme
import app.ressoa.visual.gl.Gl
import app.ressoa.visual.gl.RenderTexture
import java.awt.image.BufferedImage
import kotlin.math.abs
import kotlin.test.assertEquals

/** O palco de um celular, com as áreas cobertas da tela Frequência. */
internal class StageScene(private val gl: Gl, id: EffectId, theme: StageTheme) : AutoCloseable {
    private val settings = StageSettings().apply {
        this.theme = theme
        density = WIDTH / 411f
        floatArrayOf(0f, TOP, WIDTH.toFloat(), PANEL).copyInto(focus)
        covers.forEachIndexed { i, it -> it.copyInto(covered[i]) }
        coveredCount = covers.size
    }
    private val target = RenderTexture(gl, WIDTH, HEIGHT, Gl.RGBA8)
    private val grabber = FrameGrabber(gl, target)
    private val stage = LabStage(gl, id, WIDTH, HEIGHT)
    private var nanos = 0L

    /** A parte livre do palco agora. */
    val free: FloatArray get() = settings.focus.copyOf()

    private fun draw(frame: SoundFrame) {
        nanos += 1_000_000_000L / FPS
        stage.draw(frame, settings, nanos, target.framebuffer)
        assertEquals(Gl.NO_ERROR, gl.getError())
    }

    fun image(): BufferedImage = grabber.image()

    /** [seconds] em silêncio, com o número [hz] na tela. */
    fun wait(seconds: Int, hz: Double = 60.0): BufferedImage {
        repeat(seconds * FPS) {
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

    /** Um painel que sobe até [top], ou volta. */
    fun panel(top: Float) {
        endAt(top)
        settings.covered[covers.lastIndex][1] = top
    }

    /** O desenho passa a caber acima de [bottom], e o painel continua onde está: é o que faz uma gaveta por cima dele. */
    fun endAt(bottom: Float) {
        settings.focus[3] = bottom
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
