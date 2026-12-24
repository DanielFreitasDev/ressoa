package app.ressoa.share

import app.ressoa.engine.AudioEngine
import app.ressoa.visual.EffectId
import app.ressoa.visual.Effects
import app.ressoa.visual.GlEffect
import app.ressoa.visual.SoundProbe
import app.ressoa.visual.StageSettings
import app.ressoa.visual.gl.FullScreen
import app.ressoa.visual.gl.Gl
import app.ressoa.visual.gl.GlProgram
import java.nio.ByteBuffer

/** Letreiro já desenhado: só a força de cada ponto, com a primeira linha no alto, e o lugar dele no quadro. */
class Caption(val x: Int, val y: Int, val width: Int, val height: Int, val alpha: ByteBuffer)

/** O mesmo efeito do palco, em OpenGL. */
internal fun videoEffect(id: EffectId): GlEffect =
    if (Effects.isShader(id)) ShaderPicture(Effects.createShader(id)) else Effects.createGl(id)

/** O palco do vídeo: a figura acaba acima do letreiro, e a matéria solta desvia dele. */
internal fun videoStage(look: VideoLook, width: Int, caption: Caption) = StageSettings().apply {
    theme = look.theme
    reduced = look.reduced
    density = width / PHONE_WIDTH
    val room = 12 * density
    focus[2] = width.toFloat()
    focus[3] = caption.y - room
    covered[0][0] = caption.x - room
    covered[0][1] = caption.y - room
    covered[0][2] = caption.x + caption.width + room
    covered[0][3] = caption.y + caption.height + room
    coveredCount = 1
}

/** Largura de um celular comum, em dp: o grão do vídeo fica do tamanho do grão da tela. */
private const val PHONE_WIDTH = 384f

/** Um quadro do vídeo: a cena e, embaixo dela, o letreiro. */
class VideoPicture(
    private val gl: Gl,
    engine: AudioEngine,
    look: VideoLook,
    private val width: Int,
    private val height: Int,
    private val caption: Caption,
) {
    private val probe = SoundProbe(engine)
    private val scene = VideoScene(gl, look.effect, width, height)
    private var drawn = 0L
    private val settings = videoStage(look, width, caption)
    private val screen = FullScreen(gl)
    private val stamp = GlProgram.draw(gl, FullScreen.VERTEX, STAMP)
    private val letters = gl.genTexture()
    private val ink = look.theme.grain

    init {
        gl.bindTexture(Gl.TEXTURE_2D, letters)
        gl.texStorage2D(Gl.TEXTURE_2D, 1, Gl.RGBA8, caption.width, caption.height)
        gl.texSubImage2D(Gl.TEXTURE_2D, 0, 0, 0, caption.width, caption.height, Gl.RGBA, Gl.UNSIGNED_BYTE, caption.alpha)
        gl.texParameteri(Gl.TEXTURE_2D, Gl.TEXTURE_MIN_FILTER, Gl.LINEAR)
        gl.texParameteri(Gl.TEXTURE_2D, Gl.TEXTURE_MAG_FILTER, Gl.LINEAR)
        gl.texParameteri(Gl.TEXTURE_2D, Gl.TEXTURE_WRAP_S, Gl.CLAMP_TO_EDGE)
        gl.texParameteri(Gl.TEXTURE_2D, Gl.TEXTURE_WRAP_T, Gl.CLAMP_TO_EDGE)
    }

    /** Desenha em [framebuffer] o som que o motor tinha na amostra [heard]. */
    fun draw(heard: Long, framebuffer: Int) {
        scene.draw(probe.update(heard, 1f / Mp4Writer.FPS), settings, drawn++ * 1_000_000_000 / Mp4Writer.FPS, framebuffer)
        gl.bindFramebuffer(Gl.FRAMEBUFFER, framebuffer)
        // A linha zero do OpenGL é a de baixo.
        gl.viewport(caption.x, height - caption.y - caption.height, caption.width, caption.height)
        gl.enable(Gl.BLEND)
        gl.blendFunc(Gl.ONE, Gl.ONE_MINUS_SRC_ALPHA)
        gl.activeTexture(Gl.TEXTURE0)
        gl.bindTexture(Gl.TEXTURE_2D, letters)
        stamp.use()
        stamp.set("uLetters", 0)
        stamp.set("uInk", (ink shr 16 and 0xFF) / 255f, (ink shr 8 and 0xFF) / 255f, (ink and 0xFF) / 255f)
        screen.draw()
        gl.disable(Gl.BLEND)
        gl.viewport(0, 0, width, height)
    }

    fun delete() {
        scene.destroy()
        screen.delete()
        stamp.delete()
        gl.deleteTexture(letters)
    }

    private companion object {
        const val STAMP = """
in vec2 vUv;
out vec4 oColor;
uniform sampler2D uLetters;
uniform vec3 uInk;
void main() {
  float a = texture(uLetters, vec2(vUv.x, 1.0 - vUv.y)).a;
  oColor = vec4(uInk * a, a);
}
"""
    }
}
