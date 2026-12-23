package app.ressoa.visual

import app.ressoa.theory.Pitch
import app.ressoa.visual.gl.FullScreen
import app.ressoa.visual.gl.Gl
import app.ressoa.visual.gl.GlProgram
import app.ressoa.visual.gl.Glsl
import app.ressoa.visual.gl.RenderTexture
import kotlin.math.PI
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sqrt

/**
 * Placa: grãos que pulam onde o metal vibra e se juntam nas linhas paradas da figura de Chladni.
 *
 * Cada grão é simulado na placa de vídeo. Ele leva um chute aleatório proporcional à vibração embaixo dele, cai com a
 * gravidade e, quando o chão para de tremer, o atrito o segura. As linhas nascem disso, e não de um desenho pronto.
 */
class PlateEffect : GlEffect {
    override val id = EffectId.PLATE

    private lateinit var gl: Gl
    private lateinit var simulate: GlProgram
    private lateinit var grains: GlProgram
    private lateinit var plate: GlProgram
    private lateinit var fieldPass: GlProgram
    private lateinit var screen: FullScreen
    private var field: RenderTexture? = null
    private var brushed: RenderTexture? = null
    private var brushedDensity = 0f
    private var buffer = 0
    private var vao = 0
    private var width = 0
    private var height = 0
    private var count = 0
    private var frameIndex = 0
    private var needsSettling = true
    private var phase = 0f
    private val modes = PlateModes()

    private var drive = 0f
    private var energy = 0f
    private var noise = 0f
    private var color = LinearColor(1f, 1f, 1f)
    private var colorReady = false
    private var quietSeconds = 0f

    // Depois que a chapa para, os grãos ainda levam um instante para cair e perder a cor.
    override val resting: Boolean get() = !needsSettling && quietSeconds > 5f

    override fun create(gl: Gl) {
        this.gl = gl
        simulate = GlProgram.compute(gl, FIELD + Glsl.RANDOM + SIMULATE)
        grains = GlProgram.draw(gl, Glsl.RANDOM + GRAIN_VERTEX, Glsl.OUTPUT + GRAIN_FRAGMENT)
        plate = GlProgram.draw(gl, FullScreen.VERTEX, Glsl.OUTPUT + PLATE_FRAGMENT)
        fieldPass = GlProgram.draw(gl, FullScreen.VERTEX, FIELD + FIELD_FRAGMENT)
        screen = FullScreen(gl)
    }

    override fun resize(width: Int, height: Int) {
        if (width == this.width && height == this.height) return
        this.width = width
        this.height = height
        field?.delete()
        // O brilho da chapa muda devagar no espaço: um mapa pequeno, lido com suavização, basta.
        val shrink = max(1f, min(width, height) / 220f)
        field = RenderTexture(gl, (width / shrink).toInt(), (height / shrink).toInt(), Gl.RGBA16F)
        brushed?.delete()
        brushed = null
        allocateGrains()
    }

    private fun allocateGrains() {
        if (buffer != 0) gl.deleteBuffer(buffer)
        if (vao != 0) gl.deleteVertexArray(vao)
        count = (width.toLong() * height / 19).coerceIn(MIN_GRAINS.toLong(), MAX_GRAINS.toLong()).toInt() / GROUP * GROUP
        buffer = gl.genBuffer()
        gl.bindBuffer(Gl.SHADER_STORAGE_BUFFER, buffer)
        gl.bufferData(Gl.SHADER_STORAGE_BUFFER, count * GRAIN_BYTES, Gl.DYNAMIC_COPY)
        vao = gl.genVertexArray()
        gl.bindVertexArray(vao)
        gl.bindBuffer(Gl.ARRAY_BUFFER, buffer)
        gl.enableVertexAttribArray(0)
        gl.vertexAttribPointer(0, 4, Gl.FLOAT, false, GRAIN_BYTES, 0)
        gl.enableVertexAttribArray(1)
        gl.vertexAttribPointer(1, 4, Gl.FLOAT, false, GRAIN_BYTES, 16)
        gl.bindVertexArray(0)
        needsSettling = true
    }

    override fun draw(frame: SoundFrame, settings: StageSettings, framebuffer: Int) {
        modes.update(frame)
        val dt = frame.delta.coerceIn(0.001f, 0.05f)
        follow(frame, settings, dt)

        val fx = settings.focus
        val hasFocus = fx[2] > fx[0] && fx[3] > fx[1]
        val left = if (hasFocus) fx[0] else 0f
        val top = if (hasFocus) fx[1] else 0f
        val right = if (hasFocus) fx[2] else width.toFloat()
        val bottom = if (hasFocus) fx[3] else height.toFloat()
        val unit = min(right - left, bottom - top) / 2f
        val cx = (left + right) / 2f
        val cy = (top + bottom) / 2f

        val used = (count * max(settings.quality, MIN_GRAINS.toFloat() / count)).toInt().coerceAtMost(count) / GROUP * GROUP
        if (needsSettling) {
            needsSettling = false
            step(settings, unit, cx, cy, 0f, count, reset = true, drive = 0f)
            if (modes.count > 0) repeat(260) { step(settings, unit, cx, cy, 1f / 90f, count, reset = false, drive = 0.8f) }
            repeat(40) { step(settings, unit, cx, cy, 1f / 60f, count, reset = false, drive = 0f) }
        }
        val steps = if (dt > 0.012f) 2 else 1
        repeat(steps) { step(settings, unit, cx, cy, dt / steps, used, reset = false, drive = drive) }
        gl.memoryBarrier(Gl.VERTEX_ATTRIB_ARRAY_BARRIER_BIT)

        bakeBrushedMetal(settings.density)
        drawField(unit, cx, cy)
        drawPlate(settings, unit, cx, cy, framebuffer)
        drawGrains(settings, unit, cx, cy, used)
    }

    private fun follow(frame: SoundFrame, settings: StageSettings, dt: Float) {
        val loud = sqrt(frame.level.coerceIn(0f, 1f))
        val rise = 1f - exp(-dt / 0.05f)
        val fall = 1f - exp(-dt / 0.22f)
        drive += (loud - drive) * if (loud > drive) rise else fall
        energy += ((if (loud > 0.01f) 1f else 0f) - energy) * (1f - exp(-dt / if (loud > 0.01f) 0.18f else 0.9f))
        var noisy = 0f
        var total = 1e-6f
        for (i in 0 until frame.voiceCount) {
            noisy += frame.voices[i].noise * frame.voices[i].level
            total += frame.voices[i].level
        }
        noise += ((noisy / total).coerceIn(0f, 1f) - noise) * rise
        quietSeconds = if (loud > 0.01f || settings.touchForce > 0f) 0f else quietSeconds + dt
        if (frame.voiceCount > 0 && loud > 0.01f) {
            val wanted = settings.theme.note(frame.leadMidi)
            color = if (colorReady) color.mix(wanted, 1f - exp(-dt / 0.12f)) else wanted
            colorReady = true
        } else if (!colorReady) {
            color = settings.theme.note(Pitch.hzToMidi(60.0))
        }
        // Câmera lenta: a chapa ondula devagar, mais depressa no agudo, sem nunca piscar.
        phase = (phase + dt * (1.1f + 1.6f * (1f - modes.halfWave)) * 2f * PI.toFloat()) % (2f * PI.toFloat())
    }

    private fun grainSize(s: StageSettings) = s.density * if (s.theme.isDark) 0.50f else 0.36f

    private fun setModes(p: GlProgram) {
        p.set("uModeCount", modes.count)
        if (modes.count > 0) p.set4("uModes", modes.count, modes.selected)
    }

    private fun step(s: StageSettings, unit: Float, cx: Float, cy: Float, dt: Float, used: Int, reset: Boolean, drive: Float) {
        frameIndex++
        simulate.use()
        setModes(simulate)
        simulate.set("uCount", used)
        simulate.set("uFrame", frameIndex)
        simulate.set("uReset", if (reset) 1 else 0)
        simulate.set("uDt", dt)
        simulate.set("uDrive", drive * if (s.reduced) 0.6f else 1f)
        simulate.set("uNoise", noise)
        simulate.set("uHalfWave", modes.halfWave)
        simulate.set("uUnit", unit)
        simulate.set("uGrain", grainSize(s))
        simulate.set("uMin", -cx / unit, -cy / unit)
        simulate.set("uMax", (width - cx) / unit, (height - cy) / unit)
        simulate.set("uCoveredCount", s.coveredCount)
        for (i in 0 until s.coveredCount) {
            val c = s.covered[i]
            // Área encostada na borda da tela continua para fora dela: a areia só pode sair pelo lado do palco.
            val x0 = if (c[0] <= 2f) -FAR else (c[0] - cx) / unit
            val y0 = if (c[1] <= 2f) -FAR else (c[1] - cy) / unit
            val x1 = if (c[2] >= width - 2f) FAR else (c[2] - cx) / unit
            val y1 = if (c[3] >= height - 2f) FAR else (c[3] - cy) / unit
            simulate.set(COVERED[i], x0, y0, x1, y1)
        }
        simulate.set("uTouch", (s.touchX - cx) / unit, (s.touchY - cy) / unit, s.touchForce)
        gl.bindBufferBase(Gl.SHADER_STORAGE_BUFFER, 0, buffer)
        gl.dispatchCompute(used / GROUP, 1, 1)
        gl.memoryBarrier(Gl.SHADER_STORAGE_BARRIER_BIT)
    }

    private fun drawField(unit: Float, cx: Float, cy: Float) {
        val f = field ?: return
        gl.disable(Gl.BLEND)
        gl.disable(Gl.DEPTH_TEST)
        f.bind()
        fieldPass.use()
        setModes(fieldPass)
        fieldPass.set("uMin", -cx / unit, -cy / unit)
        fieldPass.set("uMax", (width - cx) / unit, (height - cy) / unit)
        screen.draw()
    }

    private fun largestCovered(s: StageSettings): FloatArray? {
        var best: FloatArray? = null
        var area = 0f
        for (i in 0 until s.coveredCount) {
            val c = s.covered[i]
            val a = (c[2] - c[0]) * (c[3] - c[1])
            if (a > area) {
                area = a
                best = c
            }
        }
        return best
    }

    private fun bakeBrushedMetal(density: Float) {
        if (brushed != null && brushedDensity == density) return
        brushedDensity = density
        brushed?.delete()
        val target = RenderTexture(gl, width, height, Gl.R8)
        brushed = target
        val p = GlProgram.draw(gl, FullScreen.VERTEX, Glsl.RANDOM + BRUSHED_FRAGMENT)
        gl.disable(Gl.BLEND)
        target.bind()
        p.use()
        p.set("uSize", width.toFloat(), height.toFloat())
        p.set("uDensity", density)
        screen.draw()
        p.delete()
    }

    private fun drawPlate(s: StageSettings, unit: Float, cx: Float, cy: Float, framebuffer: Int) {
        gl.bindFramebuffer(Gl.FRAMEBUFFER, framebuffer)
        gl.viewport(0, 0, width, height)
        plate.use()
        gl.activeTexture(Gl.TEXTURE0)
        gl.bindTexture(Gl.TEXTURE_2D, field!!.texture)
        plate.set("uField", 0)
        gl.activeTexture(Gl.TEXTURE0 + 1)
        gl.bindTexture(Gl.TEXTURE_2D, brushed!!.texture)
        plate.set("uBrushed", 1)
        plate.set("uSize", width.toFloat(), height.toFloat())
        plate.set("uCenter", cx, cy)
        plate.set("uUnit", unit)
        val calm = largestCovered(s)
        if (calm == null) plate.set("uCalm", -1e6f, -1e6f, -1e6f, -1e6f) else plate.set("uCalm", calm[0], calm[1], calm[2], calm[3])
        plate.set("uPlate", LinearColor.fromArgb(s.theme.plate))
        plate.set("uTint", color)
        plate.set("uDark", if (s.theme.isDark) 1f else 0f)
        plate.set("uDrive", drive * if (s.reduced) 0.4f else 1f)
        plate.set("uPhase", phase)
        plate.set("uHalfWave", modes.halfWave)
        screen.draw()
    }

    private fun drawGrains(s: StageSettings, unit: Float, cx: Float, cy: Float, used: Int) {
        gl.enable(Gl.BLEND)
        gl.blendFunc(Gl.ONE, Gl.ONE_MINUS_SRC_ALPHA)
        grains.use()
        grains.set("uSize", width.toFloat(), height.toFloat())
        grains.set("uCenter", cx, cy)
        grains.set("uUnit", unit)
        grains.set("uGrain", grainSize(s))
        grains.set("uDark", if (s.theme.isDark) 1f else 0f)
        grains.set("uResting", LinearColor.fromArgb(s.theme.grainResting))
        grains.set("uAwake", LinearColor.fromArgb(s.theme.grain))
        grains.set("uTint", color)
        grains.set("uEnergy", energy)
        gl.bindVertexArray(vao)
        if (s.quality > 0.35f) {
            grains.set("uShadow", 1f)
            gl.drawArrays(Gl.POINTS, 0, used)
        }
        grains.set("uShadow", 0f)
        gl.drawArrays(Gl.POINTS, 0, used)
        gl.bindVertexArray(0)
        gl.disable(Gl.BLEND)
    }

    override fun destroy() {
        simulate.delete()
        grains.delete()
        plate.delete()
        fieldPass.delete()
        screen.delete()
        field?.delete()
        brushed?.delete()
        gl.deleteBuffer(buffer)
        gl.deleteVertexArray(vao)
    }

    private companion object {
        const val GROUP = 256
        const val FAR = 20f
        const val GRAIN_BYTES = 32
        const val MIN_GRAINS = 32_768
        const val MAX_GRAINS = 196_608
        val COVERED = arrayOf("uCovered[0]", "uCovered[1]", "uCovered[2]", "uCovered[3]")

        const val FIELD = """
#define PI 3.14159265
uniform int uModeCount;
uniform vec4 uModes[10];
// Deslocamento da chapa e para que lado ele cresce.
float field(vec2 p, out vec2 slope) {
  float u = 0.0;
  slope = vec2(0.0);
  for (int k = 0; k < uModeCount; ++k) {
    vec4 m = uModes[k];
    float a = m.x * PI, b = m.y * PI;
    vec2 ca = cos(a * p), sa = sin(a * p), cb = cos(b * p), sb = sin(b * p);
    u += m.w * (ca.x * cb.y + m.z * cb.x * ca.y);
    slope.x -= m.w * (a * sa.x * cb.y + m.z * b * sb.x * ca.y);
    slope.y -= m.w * (b * ca.x * sb.y + m.z * a * cb.x * sa.y);
  }
  return u;
}
"""

        const val SIMULATE = """
layout(local_size_x = 256) in;
struct Grain { vec4 place; vec4 speed; };  // x, y, altura, luz e ângulo empacotados | vx, vy, vz, agitação
layout(std430, binding = 0) buffer Grains { Grain grains[]; };
uniform int uCount, uFrame, uReset, uCoveredCount;
uniform float uDt, uDrive, uNoise, uHalfWave, uUnit, uGrain;
uniform vec2 uMin, uMax;
uniform vec4 uCovered[4];
uniform vec3 uTouch;

// Quanto o ponto está para dentro de uma área coberta, e para que lado fica a saída. Negativo é área livre.
float buried(vec2 at, vec4 area, out vec2 outward) {
  vec2 d = at - (area.xy + area.zw) * 0.5, q = abs(d) - (area.zw - area.xy) * 0.5;
  outward = q.x > q.y ? vec2(sign(d.x), 0.0) : vec2(0.0, sign(d.y));
  return -max(q.x, q.y);
}

// Um lugar qualquer da placa que não esteja coberto por texto.
vec2 anywhere(inout uint s) {
  vec2 at = uMin;
  for (int n = 0; n < 6; ++n) {
    at = mix(uMin, uMax, vec2(rand(s), rand(s)));
    bool free = true;
    vec2 ignore;
    for (int k = 0; k < uCoveredCount; ++k) free = free && buried(at, uCovered[k], ignore) < 0.0;
    if (free) break;
  }
  return at;
}

void main() {
  uint i = gl_GlobalInvocationID.x;
  if (i >= uint(uCount) && uReset == 0) return;
  uint s = pcg(i * 1973u + uint(uFrame) * 26699u);
  if (uReset == 1) {
    grains[i].place = vec4(anywhere(s), 0.0, uintBitsToFloat(packSnorm2x16(vec2(0.0))));
    grains[i].speed = vec4(0.0);
    return;
  }
  vec4 g = grains[i].place, v = grains[i].speed;
  uint own = pcg(i * 7919u + 13u);
  float nature = rand(own), nature2 = rand(own);

  vec2 slope;
  float u = field(g.xy, slope);
  float steep = max(length(slope), 0.4 / uHalfWave);
  float shake = abs(u) * uDrive;
  // Com ruído não existe linha parada: a chapa inteira treme sem ordem.
  shake = mix(shake, uDrive * (0.35 + 0.5 * rand(s)), uNoise * 0.85);

  float grip = mix(0.010, 0.060, nature * nature);  // cada grão tem o próprio atrito
  if (g.z <= 0.0) {
    if (shake > grip) {
      float kick = shake - grip;
      // Vários chutes por segundo, quanto mais forte a vibração, mais alto e mais longe.
      if (rand(s) < uDt * 70.0) {
        float turn = rand(s) * 2.0 * PI;
        float far = sqrt(kick) * (0.25 + rand(s));
        // No agudo a chapa se move menos e as linhas ficam juntas: o pulo encolhe com a onda, ou erraria a linha.
        v.xy += vec2(cos(turn), sin(turn)) * far * min(0.46, 1.5 * uHalfWave);
        v.z = sqrt(kick) * (0.35 + 0.9 * rand(s)) * min(0.95, 0.30 + 1.7 * uHalfWave);
      }
      // Morro abaixo, até a linha que não se move.
      vec2 home = -sign(u) * slope / max(length(slope), 1e-4);
      float away = min(abs(u) / steep, uHalfWave);
      v.xy += home * away * uDt * 40.0 * (0.4 + uDrive) * (1.0 - uNoise);
    }
    v.xy *= exp(-uDt * (shake > grip ? 6.5 : 26.0));
  } else {
    v.z -= 5.2 * uDt;
    v.xy *= exp(-uDt * 1.2);
  }

  for (int k = 0; k < uCoveredCount; ++k) {
    // O texto empurra a areia para fora. Cada grão resiste um pouco mais ou menos e a borda serpenteia, como areia
    // varrida com a mão; sem isso sobraria um corte reto.
    vec2 size = uCovered[k].zw - uCovered[k].xy, outward;
    float soft = min(min(size.x, size.y) * 0.22, 0.17);
    float inside = buried(g.xy, uCovered[k], outward);
    if (inside > 0.0) {
      float wave = noise2(g.xy * 3.7 + 9.0) * 0.6 + noise2(g.xy * 11.0) * 0.25;
      inside -= soft * (0.75 * wave + 0.9 * nature2 * nature2 * nature2);
      if (inside > 0.0) v.xy += outward * (0.35 + 7.0 * inside) * uDt * 9.0;
    }
  }
  if (uTouch.z > 0.0) {
    vec2 d = g.xy - uTouch.xy;
    float near = exp(-dot(d, d) / 0.020) * uTouch.z;
    if (near > 0.02) {
      v.xy += normalize(d + 1e-4) * near * uDt * 16.0;
      if (g.z <= 0.0 && rand(s) < uDt * 60.0 * near) v.z = near * rand(s) * 0.7;
    }
  }

  g.xyz += v.xyz * uDt;
  if (g.z < 0.0) {
    g.z = 0.0;
    v.z = -v.z * 0.28;
    if (v.z < 0.10) v.z = 0.0;
  }
  // Quem sai por uma borda volta por outra parte da placa, para a areia nunca acabar.
  vec2 room = vec2(0.04);
  if (any(lessThan(g.xy, uMin - room)) || any(greaterThan(g.xy, uMax + room))) {
    g.xy = anywhere(s);
    g.z = 0.0;
    v = vec4(0.0);
  }
  float stir = clamp(length(v.xy) * 1.6 + g.z * 6.0, 0.0, 1.0);
  v.w += (stir - v.w) * (1.0 - exp(-uDt * (stir > v.w ? 18.0 : 3.0)));

  // Onde os grãos se juntam eles formam um montinho: o lado virado para a luz clareia, o outro escurece. O ângulo da
  // linha serve à limalha, que se deita ao longo dela como em volta de um ímã.
  float real = length(slope);
  vec2 look = vec2(0.0);
  if (real > 0.05) {
    float side = clamp(u / real * uUnit / (uGrain * 9.0), -1.0, 1.0);
    look.x = dot(slope / real, normalize(vec2(-0.42, -0.72))) * side * (1.0 - abs(side) * 0.35) * max(0.0, 1.0 - g.z * 8.0);
    look.y = atan(slope.x, -slope.y) / PI;
  }
  g.w = uintBitsToFloat(packSnorm2x16(look));
  grains[i].place = g;
  grains[i].speed = v;
}
"""

        const val FIELD_FRAGMENT = """
in vec2 vUv;
out vec4 oColor;
uniform vec2 uMin, uMax;
void main() {
  vec2 p = mix(uMin, uMax, vec2(vUv.x, 1.0 - vUv.y));
  vec2 slope;
  float u = field(p, slope);
  oColor = vec4(u, slope, 1.0);
}
"""

        const val BRUSHED_FRAGMENT = """
in vec2 vUv;
out vec4 oColor;
uniform vec2 uSize;
uniform float uDensity;
// Riscos finos do metal escovado, quase horizontais.
void main() {
  vec2 px = vUv * uSize;
  vec2 q = vec2(px.x / (uDensity * 90.0), px.y / (uDensity * 0.55));
  float n = noise2(q) * 0.55 + noise2(q * vec2(2.7, 2.1) + 11.0) * 0.30 + noise2(q * vec2(0.31, 0.47) + 7.0) * 0.45;
  oColor = vec4(n / 1.30);
}
"""

        const val PLATE_FRAGMENT = """
in vec2 vUv;
out vec4 oColor;
uniform sampler2D uField, uBrushed;
uniform vec2 uSize, uCenter;
uniform vec3 uPlate, uTint;
uniform vec4 uCalm;
uniform float uUnit, uDark, uDrive, uPhase, uHalfWave;

void main() {
  vec2 px = vec2(vUv.x, 1.0 - vUv.y) * uSize;
  vec3 f = texture(uField, vUv).xyz;
  float sway = cos(uPhase);
  // A chapa ondula: a inclinação muda por onde a luz passa.
  vec2 tilt = f.yz * uHalfWave * uDrive * sway;
  vec2 at = (px - uCenter) / uUnit;
  float grain = texture(uBrushed, vUv).r - 0.5;

  // Uma luz larga vem de cima e um pouco da esquerda, e escorre pela escovação.
  vec2 lamp = at - vec2(-0.25, -1.25);
  float sheen = exp(-dot(lamp * vec2(0.55, 0.85), lamp * vec2(0.55, 0.85)));
  // Embaixo dos controles a chapa ondula menos, para o texto continuar fácil de ler.
  vec2 deep = min(px - uCalm.xy, uCalm.zw - px) / uUnit;
  float ripple = dot(tilt, vec2(0.45, 0.9)) * (1.0 - 0.62 * smoothstep(-0.05, 0.30, min(deep.x, deep.y)));
  float edge = smoothstep(2.6, 0.4, length(at * vec2(0.9, 0.75)));

  vec3 c = uPlate;
  if (uDark > 0.5) {
    c *= 0.78 + 0.34 * edge;
    c += vec3(0.0105, 0.0110, 0.0118) * sheen * (1.0 + grain * 0.9);
    c *= 1.0 + grain * 0.22;
    c += (vec3(0.011) + uTint * 0.009) * max(ripple, 0.0) * (0.5 + 0.9 * sheen) * (1.0 + grain * 0.8);
    c *= 1.0 - 0.30 * clamp(-ripple, 0.0, 1.0);
    c += uTint * uDrive * 0.0040 * edge;
  } else {
    c *= 0.86 + 0.13 * edge;
    c += vec3(0.050) * sheen * (1.0 + grain * 0.6);
    c *= 1.0 + grain * 0.105;
    c *= 1.0 + ripple * 0.075;
    c = mix(c, c * (0.86 + 0.34 * uTint), uDrive * 0.16 * edge);
  }
  oColor = vec4(toScreen(c, gl_FragCoord.xy), 1.0);
}
"""

        const val GRAIN_VERTEX = """
layout(location = 0) in vec4 aPlace;
layout(location = 1) in vec4 aSpeed;
uniform vec2 uSize, uCenter;
uniform vec3 uResting, uAwake, uTint;
uniform float uUnit, uGrain, uDark, uEnergy, uShadow;
out vec3 vColor;
flat out vec4 vShape;  // ângulo, alongamento, borda em pontos, fase do contorno
out float vAlpha;

void main() {
  vec2 look = unpackSnorm2x16(floatBitsToUint(aPlace.w));
  uint s = pcg(uint(gl_VertexID) * 9781u + 77u);
  float r1 = rand(s), r2 = rand(s), r3 = rand(s), r4 = rand(s);
  float up = aPlace.z;
  float size = uGrain * mix(0.70, 1.75, r1 * r1 * r1) * (1.0 + up * 1.5);
  vec2 px = uCenter + aPlace.xy * uUnit;
  float stretch = uDark > 0.5 ? mix(1.0, 1.4, r2) : mix(2.2, 6.0, r2 * r2);
  float angle = r3 * 6.2831853;

  float ridge = 1.0 + look.x * 0.55;
  if (uDark < 0.5 && look.y != 0.0) angle = mix(angle, look.y * 3.14159265 + (r3 - 0.5) * 1.1, (1.0 - aSpeed.w) * 0.85);
  ridge = max(ridge, 0.35);

  if (uShadow > 0.5) {
    px += (vec2(0.35, 0.75) * uGrain * 0.55 + vec2(0.30, 0.62) * up * uUnit * 0.42);
    size *= 1.0 + up * 3.0;
    vColor = vec3(0.0);
    vAlpha = (uDark > 0.5 ? 0.60 : 0.22) / (1.0 + up * 26.0);
  } else {
    px.y -= up * uUnit * 0.34;  // a câmera olha um pouco de lado, então o pulo aparece
    float tone = mix(0.60, 1.18, r4) * (uDark > 0.5 ? ridge : mix(1.0, ridge, 0.6));
    vec3 awake = mix(uAwake, uTint, 0.62 + 0.34 * aSpeed.w);
    vec3 c = mix(uResting, awake, uEnergy * (0.72 + 0.28 * aSpeed.w));
    vColor = c * tone;
    vAlpha = 1.0;
  }
  float extent = size * stretch + 1.0;
  gl_Position = vec4(px.x / uSize.x * 2.0 - 1.0, 1.0 - px.y / uSize.y * 2.0, 0.0, 1.0);
  gl_PointSize = extent * 2.0;
  vShape = vec4(angle, stretch, extent / size, r2 * 6.2831853);
}
"""

        const val GRAIN_FRAGMENT = """
in vec3 vColor;
in float vAlpha;
flat in vec4 vShape;
out vec4 oColor;
uniform float uShadow, uDark;
void main() {
  vec2 q = (gl_PointCoord * 2.0 - 1.0) * vShape.z;
  float c = cos(vShape.x), s = sin(vShape.x);
  q = vec2(c * q.x + s * q.y, -s * q.x + c * q.y);
  q.x /= vShape.y;
  float turn = atan(q.y, q.x);
  // Contorno irregular: nenhum grão de areia é uma bola.
  float edge = 1.0 + 0.07 * sin(turn * 3.0 + vShape.w) + 0.06 * sin(turn * 5.0 - vShape.w * 2.0);
  float r = length(q) / edge;
  float soft = fwidth(r) + 0.02;
  float a = 1.0 - smoothstep(1.0 - soft, 1.0 + soft * (uShadow > 0.5 ? 3.0 : 0.6), r);
  if (a <= 0.003) discard;
  if (uShadow > 0.5) {
    oColor = vec4(0.0, 0.0, 0.0, a * vAlpha);
    return;
  }
  vec3 n = normalize(vec3(q / edge, sqrt(max(0.0, 1.0 - min(r * r, 1.0))) + 0.25));
  vec2 lamp = vec2(-0.42, -0.72);
  lamp = vec2(c * lamp.x + s * lamp.y, -s * lamp.x + c * lamp.y);
  float light = clamp(dot(n, normalize(vec3(lamp, 0.62))), 0.0, 1.0);
  vec3 lit = vColor * (uDark > 0.5 ? 0.42 + 0.78 * light : 0.62 + 0.55 * light);
  float glint = pow(light, 14.0) * (uDark > 0.5 ? 0.22 : 0.40);
  lit += glint * mix(vec3(1.0), vColor, 0.4);
  a *= vAlpha;
  oColor = vec4(toScreen(lit, gl_FragCoord.xy) * a, a);
}
"""
    }
}
