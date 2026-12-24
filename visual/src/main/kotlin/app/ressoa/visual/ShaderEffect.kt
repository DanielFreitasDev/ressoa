package app.ressoa.visual

import app.ressoa.visual.gl.Glsl

/** Os parâmetros de um shader. No Android é o `RuntimeShader`; no laboratório, um programa do OpenGL ou a Skia. */
interface Uniforms {
    fun set(name: String, x: Float)
    fun set(name: String, x: Float, y: Float)
    fun set(name: String, x: Float, y: Float, z: Float)
    fun set(name: String, x: Float, y: Float, z: Float, w: Float)

    /** Vetor de [size] componentes repetido: precisa ter exatamente o tamanho declarado no shader. */
    fun set(name: String, size: Int, values: FloatArray)
    fun set(name: String, color: LinearColor) = set(name, color.r, color.g, color.b)
}

/**
 * Efeito 2D sem memória entre quadros, escrito em AGSL. O que precisa lembrar algo (fases, molas) lembra em Kotlin, em [update].
 *
 * [source] declara os próprios `uniform` e uma função `vec3 paint(vec2 px)`, que devolve a cor em luz linear do pixel `px` (origem no
 * alto à esquerda). O resto vem pronto de [ShaderSource]: a placa, o ruído, o tema, as áreas cobertas e a dissolução em grãos.
 */
interface ShaderEffect {
    val id: EffectId
    val source: String

    /** Verdade para superfícies, que sangram pelos lados da tela; falso para um objeto que cabe inteiro na área livre. */
    val bleeds: Boolean

    /** Nada mais se move: o palco pode parar de desenhar até o som voltar ou a tela mudar. */
    val resting: Boolean

    /** Avança até o som de [frame], uma vez por quadro, e entrega os parâmetros próprios do efeito. */
    fun update(frame: SoundFrame, settings: StageSettings, space: StageSpace, uniforms: Uniforms)
}

/** Monta o shader completo de um [ShaderEffect]. */
object ShaderSource {
    private const val HEAD = """
uniform vec2 uSize;              // tela, em pixels
uniform vec4 uStage;             // centro (x, y) e unidade do palco em pixels; pontos por dp
uniform float uLight;            // unidade da luz da chapa, em pixels
uniform float uPixel;            // lado de um pixel desenhado, em pixels da tela: cresce quando a qualidade baixa
uniform float uDark;             // 1 no tema escuro, 0 no claro
uniform vec3 uPlate;             // cores do tema, em luz linear
uniform vec3 uGrain;
uniform vec3 uGrainResting;
uniform vec4 uCalm;              // maior área coberta, em pixels
uniform vec4 uCovered[${StageSettings.COVERS}];        // áreas cobertas, em unidades do palco
uniform float uCoveredCount;
uniform vec3 uTouch;             // dedo, em unidades do palco, e força
uniform float uDissolve;         // 1 fora das trocas de efeito
"""

    private const val TOOLS = """
vec2 toStage(vec2 px) { return (px - uStage.xy) / uStage.z; }
vec2 toLight(vec2 px) { return (px - uStage.xy) / uLight; }
// Distância até a área coberta mais próxima, em unidades do palco. Negativa é dentro dela.
float freeSpace(vec2 at) {
  float d = 20.0;
  for (int i = 0; i < ${StageSettings.COVERS}; ++i) {
    if (float(i) < uCoveredCount) {
      vec4 a = uCovered[i];
      vec2 q = abs(at - (a.xy + a.zw) * 0.5) - (a.zw - a.xy) * 0.5;
      d = min(d, length(max(q, vec2(0.0))) + min(max(q.x, q.y), 0.0));
    }
  }
  return d;
}
"""

    private const val DISSOLVED = """
vec3 bare(vec2 px) { return plateSurface(uPlate, vec3(0.0), uDark, 0.0, toLight(px), brushedMetal(px, uStage.w) - 0.5, 0.0); }
vec4 dissolved(vec2 px) {
  if (uDissolve >= 1.0) return vec4(toScreen(paint(px), px), 1.0);
  vec4 grain = grainAt(px, uStage.w, uDissolve);
  if (grain.x <= 0.0) return vec4(0.0);
  // O grão traz a matéria de onde veio. A chapa é a daqui, senão os riscos do metal sairiam do lugar.
  vec2 from = px + grainDrift(grain.zw, uStage.w, uDissolve);
  vec3 plate = bare(px);
  vec3 c = max(paint(from) - bare(from) + plate, vec3(0.0));
  c *= 1.0 - 0.45 * grain.y * matter(toScreen(c, px), toScreen(plate, px));
  return vec4(toScreen(c, px) * grain.x, grain.x);
}
"""

    private const val AGSL_MAIN = "half4 main(float2 px) { return half4(dissolved(px)); }\n"

    private const val GLSL_MAIN = """
out vec4 oColor;
void main() { oColor = dissolved(vec2(gl_FragCoord.x * uPixel, uSize.y - gl_FragCoord.y * uPixel)); }
"""

    private fun body(effect: ShaderEffect) =
        HEAD + Shading.NOISE + Glsl.OUTPUT + Shading.PLATE + Shading.GRAINS + TOOLS + effect.source + DISSOLVED

    /** Para o `RuntimeShader` do Android e para a Skia. */
    fun agsl(effect: ShaderEffect): String = body(effect) + AGSL_MAIN

    /** O mesmo texto para o OpenGL ES, sem o cabeçalho de versão: é como o laboratório mede o tempo na placa de vídeo. */
    fun glsl(effect: ShaderEffect): String = body(effect) + GLSL_MAIN
}

/** Entrega a um shader o que é igual em todos: tela, tema, áreas cobertas, dedo e troca de efeito. Uma por camada de desenho. */
class ShaderStage {
    private val space = StageSpace()

    /** [pixel] é o lado de um pixel desenhado, em pixels da tela; [dissolve], quanto do efeito já chegou. */
    fun update(
        effect: ShaderEffect, frame: SoundFrame, settings: StageSettings, width: Int, height: Int, pixel: Float, dissolve: Float,
        uniforms: Uniforms,
    ) {
        space.fit(settings, width, height, effect.bleeds)
        val theme = settings.theme
        uniforms.set("uSize", width.toFloat(), height.toFloat())
        uniforms.set("uStage", space.centerX, space.centerY, space.unit, settings.density)
        uniforms.set("uLight", space.light)
        uniforms.set("uPixel", pixel)
        uniforms.set("uDark", if (theme.isDark) 1f else 0f)
        uniforms.set("uPlate", theme.plateColor)
        uniforms.set("uGrain", theme.grainColor)
        uniforms.set("uGrainResting", theme.grainRestingColor)
        uniforms.set("uCalm", space.calm[0], space.calm[1], space.calm[2], space.calm[3])
        uniforms.set("uCovered", 4, space.covered)
        uniforms.set("uCoveredCount", space.coveredCount.toFloat())
        uniforms.set("uTouch", space.x(settings.touchX), space.y(settings.touchY), settings.touchForce)
        uniforms.set("uDissolve", dissolve)
        effect.update(frame, settings, space, uniforms)
    }
}
