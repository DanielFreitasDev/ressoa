package app.ressoa.visual.lab

import app.ressoa.visual.ShaderEffect
import app.ressoa.visual.ShaderSource
import app.ressoa.visual.ShaderStage
import app.ressoa.visual.SoundFrame
import app.ressoa.visual.StageSettings
import app.ressoa.visual.Uniforms
import app.ressoa.visual.gl.FullScreen
import app.ressoa.visual.gl.Gl
import app.ressoa.visual.gl.GlProgram
import org.jetbrains.skia.Canvas
import org.jetbrains.skia.Paint
import org.jetbrains.skia.Rect
import org.jetbrains.skia.RuntimeEffect
import org.jetbrains.skia.RuntimeShaderBuilder

/**
 * Roda um efeito em AGSL na placa de vídeo do computador, pelo OpenGL. O texto do shader é o mesmo do celular; antes de desenhar, a
 * Skia (a biblioteca que compila o AGSL no Android) confere que ele vale lá também.
 */
class ShaderRunner(private val gl: Gl, val effect: ShaderEffect) {
    private val screen = FullScreen(gl)
    private val program: GlProgram
    private val stage = ShaderStage()
    private val uniforms: Uniforms

    init {
        RuntimeEffect.makeForShader(LiveShaders.refresh(ShaderSource.agsl(effect))).close()
        program = GlProgram.draw(gl, FullScreen.VERTEX, ShaderSource.glsl(effect))
        uniforms = object : Uniforms {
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
    }

    /** Desenha por cima do que já está em [framebuffer], cuja largura é a da tela dividida por [pixel]. */
    fun draw(frame: SoundFrame, settings: StageSettings, width: Int, height: Int, pixel: Float, dissolve: Float, framebuffer: Int) {
        gl.bindFramebuffer(Gl.FRAMEBUFFER, framebuffer)
        gl.viewport(0, 0, (width / pixel).toInt(), (height / pixel).toInt())
        gl.enable(Gl.BLEND)
        gl.blendFunc(Gl.ONE, Gl.ONE_MINUS_SRC_ALPHA)
        program.use()
        stage.update(effect, frame, settings, width, height, pixel, dissolve, uniforms)
        screen.draw()
        gl.disable(Gl.BLEND)
    }

    fun delete() {
        screen.delete()
        program.delete()
    }
}

/** O mesmo efeito desenhado pela Skia, no processador: lento, mas é o caminho do Android. Serve aos testes. */
class SkiaRunner(val effect: ShaderEffect) : AutoCloseable {
    private val runtime = RuntimeEffect.makeForShader(LiveShaders.refresh(ShaderSource.agsl(effect)))
    private val builder = RuntimeShaderBuilder(runtime)
    private val stage = ShaderStage()
    private val uniforms = object : Uniforms {
        override fun set(name: String, x: Float) = builder.uniform(name, x)
        override fun set(name: String, x: Float, y: Float) = builder.uniform(name, x, y)
        override fun set(name: String, x: Float, y: Float, z: Float) = builder.uniform(name, x, y, z)
        override fun set(name: String, x: Float, y: Float, z: Float, w: Float) = builder.uniform(name, x, y, z, w)
        override fun set(name: String, size: Int, values: FloatArray) = builder.uniform(name, values)
    }

    /** Um quadro de som. Chame em todos, mesmo sem desenhar: o efeito guarda o andamento dele em Kotlin. */
    fun update(frame: SoundFrame, settings: StageSettings, width: Int, height: Int, dissolve: Float) =
        stage.update(effect, frame, settings, width, height, 1f, dissolve, uniforms)

    fun draw(canvas: Canvas, width: Int, height: Int) {
        builder.makeShader().use { shader ->
            Paint().use { paint ->
                paint.shader = shader
                canvas.drawRect(Rect.makeWH(width.toFloat(), height.toFloat()), paint)
            }
        }
    }

    override fun close() {
        builder.close()
        runtime.close()
    }
}
