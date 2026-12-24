package app.ressoa.visual.gl

import app.ressoa.visual.GlEffect
import app.ressoa.visual.Shading
import app.ressoa.visual.SoundFrame
import app.ressoa.visual.StageSettings

/** Troca entre dois efeitos em OpenGL: os dois seguem vivos em texturas e a matéria do novo chega grão por grão. */
class GlDissolve(private val gl: Gl) {
    private val screen = FullScreen(gl)
    private val program = GlProgram.draw(gl, FullScreen.VERTEX, Glsl.RANDOM + Shading.GRAINS + FRAGMENT)
    private var old: RenderTexture? = null
    private var new: RenderTexture? = null

    fun draw(
        from: GlEffect, to: GlEffect, amount: Float, frame: SoundFrame, settings: StageSettings, width: Int, height: Int, framebuffer: Int,
    ) {
        if (old?.width != width || old?.height != height) {
            release()
            old = RenderTexture(gl, width, height, Gl.RGBA8)
            new = RenderTexture(gl, width, height, Gl.RGBA8)
        }
        from.draw(frame, settings, old!!.framebuffer)
        to.draw(frame, settings, new!!.framebuffer)
        gl.bindFramebuffer(Gl.FRAMEBUFFER, framebuffer)
        gl.viewport(0, 0, width, height)
        gl.disable(Gl.BLEND)
        gl.disable(Gl.DEPTH_TEST)
        program.use()
        gl.activeTexture(Gl.TEXTURE0)
        gl.bindTexture(Gl.TEXTURE_2D, old!!.texture)
        gl.activeTexture(Gl.TEXTURE0 + 1)
        gl.bindTexture(Gl.TEXTURE_2D, new!!.texture)
        program.set("uOld", 0)
        program.set("uNew", 1)
        program.set("uSize", width.toFloat(), height.toFloat())
        program.set("uDensity", settings.density)
        program.set("uAmount", amount)
        screen.draw()
    }

    /** Devolve a memória das texturas: fora das trocas elas não servem para nada. */
    fun release() {
        old?.delete()
        new?.delete()
        old = null
        new = null
    }

    fun delete() {
        release()
        screen.delete()
        program.delete()
    }

    private companion object {
        const val FRAGMENT = """
in vec2 vUv;
out vec4 oColor;
uniform sampler2D uOld, uNew;
uniform vec2 uSize;
uniform float uDensity, uAmount;
vec3 look(sampler2D image, vec2 px) { return texture(image, vec2(px.x, uSize.y - px.y) / uSize).rgb; }
void main() {
  vec2 px = vec2(vUv.x, 1.0 - vUv.y) * uSize;
  vec4 grain = grainAt(px, uDensity, uAmount);
  vec3 c = look(uOld, px);
  if (grain.x > 0.0) {
    // Onde o grão não traz matéria vale a chapa daqui, com os riscos do metal no lugar.
    vec3 here = look(uNew, px);
    vec3 n = look(uNew, px + grainDrift(grain.zw, uDensity, uAmount));
    n = mix(here, n, matter(n, here));
    c = mix(c, n * (1.0 - 0.25 * grain.y * matter(n, c)), grain.x);
  }
  oColor = vec4(c, 1.0);
}
"""
    }
}
