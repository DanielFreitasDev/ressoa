package app.ressoa.share

import app.ressoa.visual.GlEffect
import app.ressoa.visual.ShaderEffect
import app.ressoa.visual.ShaderSource
import app.ressoa.visual.ShaderStage
import app.ressoa.visual.SoundFrame
import app.ressoa.visual.StageSettings
import app.ressoa.visual.Uniforms
import app.ressoa.visual.gl.FullScreen
import app.ressoa.visual.gl.Gl
import app.ressoa.visual.gl.GlProgram

/** Um efeito em AGSL desenhado pelo OpenGL: o codificador de vídeo recebe quadros do OpenGL, e o `RuntimeShader` só pinta em telas. */
internal class ShaderPicture(private val effect: ShaderEffect) : GlEffect {
    override val id get() = effect.id
    override val resting get() = effect.resting
    private val stage = ShaderStage()
    private lateinit var gl: Gl
    private lateinit var screen: FullScreen
    private lateinit var program: GlProgram
    private var width = 0
    private var height = 0

    private val uniforms = object : Uniforms {
        override fun set(name: String, x: Float) = program.set(name, x)
        override fun set(name: String, x: Float, y: Float) = program.set(name, x, y)
        override fun set(name: String, x: Float, y: Float, z: Float) = program.set(name, x, y, z)
        override fun set(name: String, x: Float, y: Float, z: Float, w: Float) = program.set(name, x, y, z, w)
        override fun set(name: String, size: Int, values: FloatArray) {
            val at = program.at(name)
            when (size) {
                1 -> gl.uniform1fv(at, values.size, values)
                2 -> gl.uniform2fv(at, values.size / 2, values)
                3 -> gl.uniform3fv(at, values.size / 3, values)
                4 -> gl.uniform4fv(at, values.size / 4, values)
                else -> error("vetor de $size componentes não existe")
            }
        }
    }

    override fun create(gl: Gl) {
        this.gl = gl
        screen = FullScreen(gl)
        program = GlProgram.draw(gl, FullScreen.VERTEX, ShaderSource.glsl(effect))
    }

    override fun resize(width: Int, height: Int) {
        this.width = width
        this.height = height
    }

    override fun draw(frame: SoundFrame, settings: StageSettings, framebuffer: Int) {
        gl.bindFramebuffer(Gl.FRAMEBUFFER, framebuffer)
        gl.viewport(0, 0, width, height)
        gl.disable(Gl.BLEND)
        program.use()
        stage.update(effect, frame, settings, width, height, pixel = 1f, dissolve = 1f, uniforms)
        screen.draw()
    }

    override fun destroy() {
        screen.delete()
        program.delete()
    }
}
