package app.ressoa.visual.gl

import java.nio.ByteBuffer
import java.nio.ByteOrder
import java.nio.FloatBuffer

/** Programa de shader com os endereços dos parâmetros guardados: procurá-los pelo nome a cada quadro custa caro. */
class GlProgram private constructor(private val gl: Gl, val id: Int) {
    private val locations = HashMap<String, Int>()

    fun use() = gl.useProgram(id)
    fun at(name: String): Int = locations.getOrPut(name) { gl.uniformLocation(id, name) }

    fun set(name: String, v: Int) = gl.uniform1i(at(name), v)
    fun set(name: String, v: Float) = gl.uniform1f(at(name), v)
    fun set(name: String, a: Float, b: Float) = gl.uniform2f(at(name), a, b)
    fun set(name: String, a: Float, b: Float, c: Float) = gl.uniform3f(at(name), a, b, c)
    fun set(name: String, a: Float, b: Float, c: Float, d: Float) = gl.uniform4f(at(name), a, b, c, d)
    fun set(name: String, c: app.ressoa.visual.LinearColor) = gl.uniform3f(at(name), c.r, c.g, c.b)
    fun set4(name: String, count: Int, v: FloatArray) = gl.uniform4fv(at(name), count, v)

    fun delete() = gl.deleteProgram(id)

    companion object {
        /** Pontos calculados juntos. É o máximo que a norma garante; a contagem de cada efeito é múltipla dele. */
        const val GROUP = 128

        /**
         * O começo de todo programa. A norma não diz quanto vale o ângulo de um vetor nulo, e há placa que responde "não é número": o meio
         * exato de um grão viraria um ponto estragado.
         */
        private const val HEADER = """#version 310 es
precision highp float;
precision highp int;
float heading(vec2 v) { return v == vec2(0.0) ? 0.0 : atan(v.y, v.x); }
"""

        fun draw(gl: Gl, vertex: String, fragment: String) =
            link(gl, listOf(Gl.VERTEX_SHADER to HEADER + vertex, Gl.FRAGMENT_SHADER to HEADER + fragment))

        fun compute(gl: Gl, source: String) =
            link(gl, listOf(Gl.COMPUTE_SHADER to HEADER + "layout(local_size_x = $GROUP) in;\n" + source))

        private fun link(gl: Gl, parts: List<Pair<Int, String>>): GlProgram {
            val program = gl.createProgram()
            val shaders = parts.map { (type, source) ->
                val shader = gl.createShader(type)
                gl.shaderSource(shader, source)
                gl.compileShader(shader)
                check(gl.shaderCompiled(shader)) { "shader não compilou:\n${gl.shaderLog(shader)}\n${numbered(source)}" }
                gl.attachShader(program, shader)
                shader
            }
            gl.linkProgram(program)
            check(gl.programLinked(program)) { "programa não ligou:\n${gl.programLog(program)}" }
            shaders.forEach(gl::deleteShader)
            return GlProgram(gl, program)
        }

        private fun numbered(source: String) = source.lines().mapIndexed { i, l -> "${i + 1}: $l" }.joinToString("\n")
    }
}

/** Textura que recebe desenho. */
class RenderTexture(
    private val gl: Gl,
    val width: Int,
    val height: Int,
    format: Int,
    filter: Int = Gl.LINEAR,
    wrap: Int = Gl.CLAMP_TO_EDGE,
) {
    val texture = gl.genTexture()
    val framebuffer = gl.genFramebuffer()

    init {
        gl.bindTexture(Gl.TEXTURE_2D, texture)
        gl.texStorage2D(Gl.TEXTURE_2D, 1, format, width, height)
        gl.texParameteri(Gl.TEXTURE_2D, Gl.TEXTURE_MIN_FILTER, filter)
        gl.texParameteri(Gl.TEXTURE_2D, Gl.TEXTURE_MAG_FILTER, filter)
        gl.texParameteri(Gl.TEXTURE_2D, Gl.TEXTURE_WRAP_S, wrap)
        gl.texParameteri(Gl.TEXTURE_2D, Gl.TEXTURE_WRAP_T, wrap)
        gl.bindFramebuffer(Gl.FRAMEBUFFER, framebuffer)
        gl.framebufferTexture2D(Gl.FRAMEBUFFER, Gl.COLOR_ATTACHMENT0, Gl.TEXTURE_2D, texture, 0)
        check(gl.framebufferComplete(Gl.FRAMEBUFFER)) { "este aparelho não desenha em texturas do formato $format" }
    }

    fun bind() {
        gl.bindFramebuffer(Gl.FRAMEBUFFER, framebuffer)
        gl.viewport(0, 0, width, height)
    }

    fun delete() {
        gl.deleteTexture(texture)
        gl.deleteFramebuffer(framebuffer)
    }
}

/**
 * Faz [array] ler [buffer] como grãos de [parts] grupos de quatro números, com o vértice 0 no grão [first].
 *
 * Quem desenha um pedaço da memória aponta para ele e começa do zero. Depois de um desenho que começa no meio, o OpenGL do emulador
 * encurta a leitura do seguinte: os grãos do fim chegam zerados e se empilham no centro do palco.
 */
fun Gl.readGrains(array: Int, buffer: Int, parts: Int, first: Int = 0) {
    val bytes = parts * 16
    bindVertexArray(array)
    bindBuffer(Gl.ARRAY_BUFFER, buffer)
    for (i in 0 until parts) {
        enableVertexAttribArray(i)
        vertexAttribPointer(i, 4, Gl.FLOAT, false, bytes, first * bytes + i * 16)
    }
    bindVertexArray(0)
}

/** Triângulo que cobre a tela inteira; o vértice nasce do próprio número, sem buffer. */
class FullScreen(private val gl: Gl) {
    private val vao = gl.genVertexArray()

    fun draw() {
        gl.bindVertexArray(vao)
        gl.drawArrays(Gl.TRIANGLES, 0, 3)
        gl.bindVertexArray(0)
    }

    fun delete() = gl.deleteVertexArray(vao)

    companion object {
        const val VERTEX = """
out vec2 vUv;
void main() {
  vUv = vec2(float((gl_VertexID << 1) & 2), float(gl_VertexID & 2));
  gl_Position = vec4(vUv * 2.0 - 1.0, 0.0, 1.0);
}
"""
    }
}

fun floatBuffer(count: Int): FloatBuffer = ByteBuffer.allocateDirect(count * 4).order(ByteOrder.nativeOrder()).asFloatBuffer()

/** Trechos de GLSL usados por mais de um efeito. */
object Glsl {
    /** Números aleatórios a partir de inteiros: iguais em qualquer placa de vídeo, sem o desgaste do truque do seno. */
    const val RANDOM = """
uint pcg(uint v) {
  uint s = v * 747796405u + 2891336453u;
  uint w = ((s >> ((s >> 28u) + 4u)) ^ s) * 277803737u;
  return (w >> 22u) ^ w;
}
float rand(inout uint s) { s = pcg(s); return float(s >> 8u) * (1.0 / 16777216.0); }
// Distância de um sorteio em sino: a maioria perto de zero, poucos longe. `even` vai de 0 a 1. Perto de 1 o logaritmo passa de zero, e
// a raiz de um negativo tiraria o grão da tela para sempre.
float strays(float even) { return sqrt(max(0.0, -2.0 * log(even + 1e-4))); }
float hash21(vec2 p) {
  uvec2 q = uvec2(ivec2(floor(p)) + 32768);
  return float(pcg(q.x + pcg(q.y)) >> 8u) * (1.0 / 16777216.0);
}
float noise2(vec2 p) {
  vec2 i = floor(p), f = p - i;
  f = f * f * (3.0 - 2.0 * f);
  return mix(mix(hash21(i), hash21(i + vec2(1.0, 0.0)), f.x), mix(hash21(i + vec2(0.0, 1.0)), hash21(i + 1.0), f.x), f.y);
}
"""

    /**
     * Dois números de -1 a 1 dentro de um só, como um inteiro. Nos bits de um decimal, certos pares virariam "não é número" ou pequenos
     * demais, e há placa que troca os dois por zero.
     */
    const val PAIR = """
float pair(vec2 v) { vec2 q = floor(clamp(v, -1.0, 1.0) * 2047.0 + 0.5); return q.x + q.y * 4096.0; }
vec2 unpair(float p) { float y = floor(p / 4096.0 + 0.5); return vec2(p - y * 4096.0, y) / 2047.0; }
"""

    /** Luz linear para a curva da tela, com um ruído mínimo que apaga as faixas dos degradês escuros. */
    const val OUTPUT = """
vec3 toScreen(vec3 c, vec2 pixel) {
  c = clamp(c, 0.0, 1.0);
  vec3 s = mix(c * 12.92, 1.055 * pow(c, vec3(1.0 / 2.4)) - 0.055, step(0.0031308, c));
  return s + (fract(52.9829189 * fract(dot(pixel, vec2(0.06711056, 0.00583715)))) - 0.5) / 255.0;
}
"""
}
