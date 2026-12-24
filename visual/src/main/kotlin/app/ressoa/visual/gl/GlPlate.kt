package app.ressoa.visual.gl

import app.ressoa.visual.LinearColor
import app.ressoa.visual.Shading
import app.ressoa.visual.StageSettings
import app.ressoa.visual.StageSpace

/** Os riscos do metal escovado, calculados uma vez por tamanho de tela e guardados em uma textura. */
class BrushedMetal(private val gl: Gl, private val screen: FullScreen) {
    private var target: RenderTexture? = null
    private var density = 0f

    val texture: Int get() = target!!.texture

    fun bake(width: Int, height: Int, density: Float) {
        val old = target
        if (old != null && old.width == width && old.height == height && this.density == density) return
        old?.delete()
        this.density = density
        val fresh = RenderTexture(gl, width, height, Gl.R8)
        target = fresh
        val p = GlProgram.draw(gl, FullScreen.VERTEX, Glsl.RANDOM + Shading.PLATE + FRAGMENT)
        gl.disable(Gl.BLEND)
        fresh.bind()
        p.use()
        p.set("uSize", width.toFloat(), height.toFloat())
        p.set("uDensity", density)
        screen.draw()
        p.delete()
    }

    fun delete() {
        target?.delete()
        target = null
    }

    private companion object {
        const val FRAGMENT = """
in vec2 vUv;
out vec4 oColor;
uniform vec2 uSize;
uniform float uDensity;
void main() { oColor = vec4(brushedMetal(vUv * uSize, uDensity)); }
"""
    }
}

/** A placa em repouso, para os efeitos em OpenGL desenharem por cima. É a mesma da Placa e dos efeitos em AGSL. */
class GlPlate(private val gl: Gl, private val screen: FullScreen) {
    private val brushed = BrushedMetal(gl, screen)
    private val program = GlProgram.draw(gl, FullScreen.VERTEX, Glsl.RANDOM + Glsl.OUTPUT + Shading.PLATE + FRAGMENT)

    /** Riscos da escovação, para quem quiser continuar o metal em outra peça. Existe depois do primeiro [draw]. */
    val brushedTexture: Int get() = brushed.texture

    /** Cobre [framebuffer] inteiro. [drive], de 0 a 1, deixa a cor da nota encostar de leve no metal. */
    fun draw(settings: StageSettings, space: StageSpace, tint: LinearColor, drive: Float, framebuffer: Int) {
        brushed.bake(space.width, space.height, settings.density)
        gl.bindFramebuffer(Gl.FRAMEBUFFER, framebuffer)
        gl.viewport(0, 0, space.width, space.height)
        gl.disable(Gl.BLEND)
        gl.disable(Gl.DEPTH_TEST)
        program.use()
        gl.activeTexture(Gl.TEXTURE0)
        gl.bindTexture(Gl.TEXTURE_2D, brushed.texture)
        program.set("uBrushed", 0)
        program.set("uSize", space.width.toFloat(), space.height.toFloat())
        program.set("uLight", space.centerX, space.centerY, space.light)
        program.set("uPlate", settings.theme.plateColor)
        program.set("uTint", tint)
        program.set("uDark", if (settings.theme.isDark) 1f else 0f)
        program.set("uDrive", drive)
        screen.draw()
    }

    fun delete() {
        brushed.delete()
        program.delete()
    }

    private companion object {
        const val FRAGMENT = """
in vec2 vUv;
out vec4 oColor;
uniform sampler2D uBrushed;
uniform vec2 uSize;
uniform vec3 uLight, uPlate, uTint;  // uLight: centro do palco e unidade da luz, em pixels
uniform float uDark, uDrive;
void main() {
  vec2 px = vec2(vUv.x, 1.0 - vUv.y) * uSize;
  vec3 c = plateSurface(uPlate, uTint, uDark, uDrive, (px - uLight.xy) / uLight.z, texture(uBrushed, vUv).r - 0.5, 0.0);
  oColor = vec4(toScreen(c, gl_FragCoord.xy), 1.0);
}
"""
    }
}
