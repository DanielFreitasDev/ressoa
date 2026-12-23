package app.ressoa.visual

import app.ressoa.theory.Pitch
import app.ressoa.theory.Role
import app.ressoa.theory.SectionKind
import app.ressoa.visual.gl.FullScreen
import app.ressoa.visual.gl.Gl
import app.ressoa.visual.gl.GlPlate
import app.ressoa.visual.gl.GlProgram
import app.ressoa.visual.gl.Glsl
import app.ressoa.visual.gl.GrainArt
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Lissajous: um cordão de areia no ar, no caminho que as notas traçam juntas.
 *
 * A mais grave move o cordão para os lados, outra para cima e para baixo, e a terceira para perto e para longe: um acorde vira um nó no
 * espaço. A razão entre as notas é que fecha a figura. Quinta justa é 3:2 e fica parada; o que sobra da razão exata gira o desenho, e
 * numa segunda menor sobra tanto que ele não sossega. Uma nota sozinha traça os próprios harmônicos. Quando o som para, o cordão cai na
 * placa e fica o desenho.
 */
class LissajousEffect : GlEffect {
    /** Uma altura ouvida há pouco e quanto dela ainda está na memória. */
    private class Heard {
        var midi = -1
        var hz = 0.0
        var weight = 0f
        var level = 0f
        val shape = FloatArray(4)
    }

    override val id = EffectId.LISSAJOUS

    private lateinit var gl: Gl
    private lateinit var screen: FullScreen
    private lateinit var plate: GlPlate
    private lateinit var simulate: GlProgram
    private lateinit var grains: GlProgram
    private var grainBuffer = 0
    private var grainArray = 0
    private var width = 0
    private var height = 0
    private var frameIndex = 0
    private var fresh = true

    private val space = StageSpace()
    private val heard = Array(MEMORY) { Heard() }

    /** Voltas de cada eixo em um traçado inteiro, e as notas (MIDI) que deram nelas; -1 é eixo sem nota. */
    private val turns = floatArrayOf(2f, 3f, 0f)
    private val notes = intArrayOf(-1, -1, -1)
    private val offered = intArrayOf(-1, -1, -1)
    private var offeredFor = 0f
    private var heldFor = 9f

    /** Avanço do eixo grave: parado quando a razão é justa. */
    private var phase = 0.5f
    private var drift = 0f
    private var unrest = 0f
    private var depth = 0f
    private val shape = floatArrayOf(1f, 0f, 0f, 0f)
    private val colors = Array(3) { LinearColor(1f, 1f, 1f) }

    /** A última nota da melodia, ou -1: numa música rápida a figura não troca a cada nota, mas a cor dela, sim. */
    private var singing = -1
    private var sungFor = 0f
    private var painted = 0f

    private var flow = 0f
    private var sway = 0f
    private var clock = 0f
    private var size = 0.8f
    private var thick = 0.02f
    private var energy = 0f
    private var drive = 0f
    private var punch = 0f
    private var burst = 0f
    private var sections = -1
    private var quiet = 0f

    override val resting: Boolean get() = !fresh && quiet > 3f

    override fun create(gl: Gl) {
        this.gl = gl
        screen = FullScreen(gl)
        plate = GlPlate(gl, screen)
        simulate = GlProgram.compute(gl, Glsl.RANDOM + GrainArt.BURIED + SIMULATE)
        grains = GlProgram.draw(gl, Glsl.RANDOM + GrainArt.PUT + GRAIN_VERTEX, Glsl.OUTPUT + GrainArt.FRAGMENT)
        grainBuffer = gl.genBuffer()
        gl.bindBuffer(Gl.SHADER_STORAGE_BUFFER, grainBuffer)
        gl.bufferData(Gl.SHADER_STORAGE_BUFFER, GRAINS * GRAIN_BYTES, Gl.DYNAMIC_COPY)
        grainArray = gl.genVertexArray()
        gl.bindVertexArray(grainArray)
        gl.bindBuffer(Gl.ARRAY_BUFFER, grainBuffer)
        for (i in 0..2) {
            gl.enableVertexAttribArray(i)
            gl.vertexAttribPointer(i, 4, Gl.FLOAT, false, GRAIN_BYTES, i * 16)
        }
        gl.bindVertexArray(0)
    }

    override fun resize(width: Int, height: Int) {
        if (width == this.width && height == this.height) return
        this.width = width
        this.height = height
        fresh = true
    }

    override fun draw(frame: SoundFrame, settings: StageSettings, framebuffer: Int) {
        val dt = frame.delta.coerceIn(0.001f, 0.05f)
        space.fit(settings, width, height, bleeds = false)
        remember(frame, dt)
        choose(dt)
        follow(frame, settings, dt)
        if (fresh) {
            step(settings, dt, reset = true)
            fresh = false
        }
        step(settings, dt, reset = false)
        gl.memoryBarrier(Gl.VERTEX_ATTRIB_ARRAY_BARRIER_BIT)
        plate.draw(settings, space, colors[1], drive * 0.6f, framebuffer)
        gl.enable(Gl.BLEND)
        gl.blendFunc(Gl.ONE, Gl.ONE_MINUS_SRC_ALPHA)
        drawGrains(settings)
        gl.disable(Gl.BLEND)
    }

    // ---- as notas ----

    /** Guarda cada altura por meio segundo: um arpejo ou uma melodia rápida também formam um intervalo no ouvido. */
    private fun remember(frame: SoundFrame, dt: Float) {
        for (h in heard) h.level = 0f
        // Entre uma nota e a próxima a cor espera, para não piscar.
        sungFor += dt
        if (sungFor > 0.5f) singing = -1
        var loudest = 0.05f
        for (i in 0 until frame.voiceCount) {
            val v = frame.voices[i]
            if (v.noise > 0.5f || v.role == Role.DRUMS || v.role == Role.EFFECTS || v.level < 0.01f) continue
            val midi = Pitch.hzToMidi(v.hz).roundToInt()
            var spot: Heard? = null
            for (h in heard) {
                if (h.midi == midi) {
                    spot = h
                    break
                }
                if (spot == null || h.weight < spot.weight) spot = h
            }
            if (v.role == Role.MELODY && !v.tone && !v.releasing && v.level > loudest && frame.score != null) {
                loudest = v.level
                singing = midi
                sungFor = 0f
            }
            val h = spot!!
            if (h.midi != midi) {
                h.midi = midi
                h.weight = 0f
            }
            h.hz = v.hz
            h.level = max(h.level, v.level * if (v.role == Role.MELODY) 1.5f else 1f)
            h.shape[0] = v.sine
            h.shape[1] = v.triangle
            h.shape[2] = v.square
            h.shape[3] = v.saw
        }
        for (h in heard) {
            h.weight += (h.level - h.weight) * (1f - exp(-dt / if (h.level > h.weight) 0.05f else 0.30f))
            if (h.weight < 0.004f) h.midi = -1
        }
    }

    /** A mais grave e as duas que mais se ouvem acima dela. Só troca quando a escolha nova se firma. */
    private fun choose(dt: Float) {
        heldFor += dt
        var top = 0f
        for (h in heard) if (h.midi >= 0) top = max(top, h.weight)
        if (top < 0.01f) return
        var low = 128
        for (h in heard) if (h.midi >= 0 && h.weight > top * 0.28f) low = min(low, h.midi)
        var second = -1
        var third = -1
        for (pass in 0..1) {
            var best = 0f
            for (h in heard) {
                if (h.midi <= low || h.weight < top * 0.22f || h.weight <= best) continue
                val step = Pitch.pitchClass(h.midi - low)
                // A oitava só entra quando não há outra coisa: ela dobra a nota, e não o acorde.
                if (step == 0 && !(pass == 0 && lonely(low, top))) continue
                if (pass == 1 && (h.midi == second || Pitch.pitchClass(h.midi - second) == 0)) continue
                best = h.weight
                if (pass == 0) second = h.midi else third = h.midi
            }
            if (second < 0) break
        }
        if (low == offered[0] && second == offered[1] && third == offered[2]) {
            offeredFor += dt
        } else {
            offered[0] = low
            offered[1] = second
            offered[2] = third
            offeredFor = 0f
        }
        val same = offered.contentEquals(notes)
        if (!same && (notes[0] < 0 || offeredFor > 0.07f && heldFor > 0.70f)) take()
    }

    private fun lonely(low: Int, top: Float): Boolean {
        for (h in heard) if (h.midi > low && h.weight > top * 0.22f && Pitch.pitchClass(h.midi - low) != 0) return false
        return true
    }

    private fun take() {
        val was0 = turns[0]
        val was1 = turns[1]
        val was2 = turns[2]
        offered.copyInto(notes)
        heldFor = 0f
        if (notes[1] < 0) {
            // Sozinha, a nota traça a si mesma com o segundo e o terceiro harmônicos.
            turns[0] = 1f
            turns[1] = 2f
            turns[2] = 3f
            drift = 0f
        } else {
            val step = Pitch.pitchClass(notes[1] - notes[0]).let { if (it == 0) 12 else it }
            turns[0] = UNDER[step].toFloat()
            turns[1] = OVER[step].toFloat()
            // Sobra ou falta para a razão exata, em centésimos de semitom.
            val exact = 12.0 * kotlin.math.log2(OVER[step].toDouble() / UNDER[step])
            val cents = ((step - exact) * 100).toFloat()
            drift = if (abs(cents) < 3f) 0f else (cents * 0.0052f).coerceIn(-0.55f, 0.55f)
            turns[2] = if (notes[2] < 0) 0f else (turns[0] * 2.0.pow(Pitch.pitchClass(notes[2] - notes[0]) / 12.0)).roundToInt().toFloat()
        }
        // O ponto em que a figura está mais aberta: um quarto de volta adiante, ela se fecharia em uma linha.
        val bothOdd = turns[0] % 2f == 1f && turns[1] % 2f == 1f
        if (turns[0] != was0 || turns[1] != was1 || turns[2] != was2) phase = if (bothOdd) 0.25f / max(turns[0], turns[1]) else 0f
    }

    private fun roughness(low: Int, high: Int) = if (low < 0 || high < 0) 0f else ROUGH[Pitch.pitchClass(high - low)]

    private fun follow(frame: SoundFrame, settings: StageSettings, dt: Float) {
        val loud = frame.level > 0.01f
        val calm = if (settings.reduced) 0.4f else 1f
        energy += ((if (loud) 1f else 0f) - energy) * (1f - exp(-dt / if (loud) 0.14f else 0.25f))
        drive += (frame.level.pow(0.5f) - drive) * (1f - exp(-dt / 0.10f))
        quiet = if (loud || settings.touchForce > 0f) 0f else quiet + dt
        punch = max((if (loud) frame.beat else 0f), punch * exp(-dt / 0.10f))
        burst *= exp(-dt / 0.35f)
        if (sections >= 0 && frame.sectionCount != sections && frame.section == SectionKind.DROP) burst = calm
        sections = frame.sectionCount

        val rough = max(roughness(notes[0], notes[1]), max(roughness(notes[0], notes[2]), roughness(notes[1], notes[2]) * 0.8f))
        unrest += (max(rough, frame.tension * 0.5f) * calm - unrest) * (1f - exp(-dt / 0.25f))
        depth += ((if (notes[1] < 0) 0.62f else if (notes[2] < 0) 0.10f else 0.70f) - depth) * (1f - exp(-dt / 0.25f))

        val moving = dt * energy
        phase = (phase + moving * drift * calm) % 1f
        flow = (flow + moving * (0.045f + 0.10f * drive + 0.16f * frame.build) * calm) % 1f
        sway += moving * 0.36f * calm
        clock += moving * (0.7f + 1.6f * unrest) * calm

        val wanted = 0.57f + 0.27f * drive + 0.04f * punch * calm - 0.10f * frame.build
        size += (wanted - size) * (1f - exp(-dt / 0.09f))
        val low = if (notes[0] < 0) 55 else notes[0]
        // Grave é grosso, agudo é fino; e a areia é sempre a mesma: figura mais comprida, cordão mais fino.
        val loops = turns[0] + turns[1] + turns[2] * 0.7f
        val wide = (0.046f - 0.00033f * (low - 36)).coerceIn(0.026f, 0.050f) * (5.5f / max(3.5f, loops)).pow(0.40f)
        thick += (wide - thick) * (1f - exp(-dt / 0.2f))

        val ease = 1f - exp(-dt / 0.16f)
        for (h in heard) {
            if (h.midi < 0) continue
            if (h.midi == notes[1] || notes[1] < 0 && h.midi == notes[0]) for (k in 0..3) shape[k] += (h.shape[k] - shape[k]) * ease
        }
        for (k in 0..2) {
            val own = if (notes[k] >= 0) notes[k] else notes[0]
            // A melodia fica no eixo que mais se vê; se a nota dela já era a do fundo, as duas trocam de lugar.
            val midi = when {
                singing < 0 || singing == notes[0] -> own
                k == 1 -> singing
                k == 2 && singing == notes[2] && notes[1] >= 0 -> notes[1]
                else -> own
            }
            // Rápido: entre duas cores opostas do círculo, o meio do caminho é cinza.
            if (midi >= 0) colors[k] = colors[k].mix(settings.theme.note(midi.toDouble()), 1f - exp(-dt / 0.06f))
        }
        painted += ((if (notes[0] >= 0 && loud) 1f else 0f) - painted) * (1f - exp(-dt / if (loud) 0.12f else 0.8f))
    }

    // ---- areia ----

    private fun setFigure(p: GlProgram) {
        p.set("uTurns", turns[0], turns[1], turns[2])
        p.set("uShape", shape[0], shape[1], shape[2], shape[3])
    }

    private fun step(s: StageSettings, dt: Float, reset: Boolean) {
        frameIndex++
        simulate.use()
        setFigure(simulate)
        // Numa área alta ou larga a figura se estica um pouco, sem deixar de ser a mesma.
        val across = (space.right - space.left) / 2f / space.unit
        val tall = (space.bottom - space.top) / 2f / space.unit
        simulate.set("uFrame", frameIndex)
        simulate.set("uReset", if (reset) 1 else 0)
        simulate.set("uDt", dt)
        simulate.set("uReach", size * min(across, 1.45f), size * min(tall, 1.45f), size * depth)
        // Quase em uníssono, a volta inteira passaria por um risco: o anel só abre e fecha até perto dele.
        val ring = turns[0] == 1f && turns[1] == 1f
        simulate.set("uMove", if (ring) 0.25f + 0.16f * sin((phase - 0.25f) * 2f * PI.toFloat()) else phase, flow, sway, clock)
        simulate.set("uForce", energy, unrest, punch * if (s.reduced) 0.3f else 1f, burst)
        simulate.set("uThick", thick)
        simulate.set("uCoveredCount", space.coveredCount)
        simulate.set4("uCovered", 4, space.covered)
        simulate.set("uTouch", space.x(s.touchX), space.y(s.touchY), s.touchForce)
        gl.bindBufferBase(Gl.SHADER_STORAGE_BUFFER, 0, grainBuffer)
        gl.dispatchCompute(GRAINS / GROUP, 1, 1)
        gl.memoryBarrier(Gl.SHADER_STORAGE_BARRIER_BIT)
    }

    private fun drawGrains(s: StageSettings) {
        grains.use()
        grains.set("uSize", width.toFloat(), height.toFloat())
        grains.set("uStage", space.centerX, space.centerY, space.unit)
        val share = 0.35f + 0.65f * s.quality
        val used = (GRAINS * share).toInt()
        // Com menos areia, cada grão cresce um pouco: o cordão fica mais rústico, e não ralo.
        grains.set("uGrain", s.density * (if (s.theme.isDark) 0.52f else 0.40f) * share.pow(-0.45f))
        grains.set("uDark", if (s.theme.isDark) 1f else 0f)
        grains.set("uResting", s.theme.grainRestingColor)
        grains.set("uAwake", s.theme.grainColor)
        grains.set("uEnergy", energy, painted)
        grains.set("uFirst", colors[0])
        grains.set("uSecond", colors[1])
        grains.set("uThird", colors[2])
        gl.bindVertexArray(grainArray)
        // A sombra na placa, por baixo de tudo.
        grains.set("uShadow", 1f)
        grains.set("uSlice", -9f, 9f, 0f)
        gl.drawArrays(Gl.POINTS, 0, used)
        // Do fundo para a frente, em fatias: cada uma escurece a de trás antes de se desenhar, e o cruzamento mostra quem passa por cima.
        for (k in 0 until SLICES) {
            val from = if (k == 0) -9f else -0.5f + (k - 1) / (SLICES - 2f)
            val to = if (k == SLICES - 1) 9f else -0.5f + k / (SLICES - 2f)
            if (k > 0 && depth > 0.2f) {
                grains.set("uShadow", 1f)
                grains.set("uSlice", from, to, 1f)
                gl.drawArrays(Gl.POINTS, 0, used / 2)
            }
            grains.set("uShadow", 0f)
            grains.set("uSlice", from, to, 1f)
            gl.drawArrays(Gl.POINTS, 0, used)
        }
        gl.bindVertexArray(0)
    }

    override fun destroy() {
        listOf(simulate, grains).forEach { it.delete() }
        plate.delete()
        screen.delete()
        gl.deleteBuffer(grainBuffer)
        gl.deleteVertexArray(grainArray)
    }

    private companion object {
        const val MEMORY = 16
        const val SLICES = 6
        const val GROUP = 256
        const val GRAINS = 49_152
        const val GRAIN_BYTES = 48

        /**
         * A razão mais simples perto de cada intervalo, de 0 a 12 semitons. Nas segundas menores e na sétima maior a mais simples está a
         * um semitom inteiro dali, e é isso que faz a figura girar sem parar.
         */
        val OVER = intArrayOf(1, 1, 8, 6, 5, 4, 7, 3, 8, 5, 7, 2, 2)
        val UNDER = intArrayOf(1, 1, 7, 5, 4, 3, 5, 2, 5, 3, 4, 1, 1)

        /** Aspereza de cada intervalo, de 0 (combina) a 1. */
        val ROUGH = floatArrayOf(0f, 1f, 0.55f, 0.14f, 0.10f, 0.05f, 0.80f, 0f, 0.18f, 0.12f, 0.45f, 0.85f)

        const val SIMULATE = """
layout(local_size_x = 256) in;
// lugar e sombreado | velocidade e estado (-1 no cordão, -2 caindo, 0 ou mais solto há tantos segundos) | cor e ângulo na tela
struct Grain { vec4 place; vec4 speed; vec4 look; };
layout(std430, binding = 0) buffer Grains { Grain grains[]; };
uniform int uFrame, uReset, uCoveredCount;
uniform float uDt, uThick;
uniform vec3 uTurns, uReach, uTouch;
uniform vec4 uMove;   // fase, correnteza, balanço, agitação
uniform vec4 uForce;  // som, inquietação, bumbo, estouro
uniform vec4 uShape;
uniform vec4 uCovered[4];
const float TAU = 6.2831853;
const float FLOOR = -0.62;

// A onda do timbre: o cordão da quadrada tem cantos e o da serra, quinas de um lado só.
vec2 tone(float a) {
  float s1 = sin(a), c1 = cos(a);
  float s2 = 2.0 * s1 * c1, c2 = 1.0 - 2.0 * s1 * s1;
  float s3 = s2 * c1 + c2 * s1, c3 = c2 * c1 - s2 * s1;
  float two = -0.24 * uShape.w, three = 0.26 * uShape.z - 0.10 * uShape.y + 0.08 * uShape.w;
  return vec2(s1 + two * s2 + three * s3, c1 + 2.0 * two * c2 + 3.0 * three * c3) / (1.0 + 0.30 * uShape.w - 0.12 * uShape.z);
}
void curve(float t, out vec3 at, out vec3 way) {
  vec3 a = TAU * (uTurns * t + vec3(uMove.x, 0.0, 0.11));
  vec2 x = tone(a.x), y = tone(a.y), z = uTurns.z > 0.5 ? tone(a.z) : vec2(0.0);
  if (uTurns.z < 0.5) z = vec2(sin(TAU * t * 1.0), 0.0);
  at = vec3(x.x, y.x, z.x);
  way = vec3(x.y, y.y, z.y) * uTurns;
}

void main() {
  uint i = gl_GlobalInvocationID.x;
  uint s = pcg(i * 1973u + uint(uFrame) * 26699u);
  uint own = pcg(i * 7919u + 13u);
  float along = rand(own), haste = rand(own), a = rand(own), b = rand(own), c = rand(own);
  vec4 g = grains[i].place, v = grains[i].speed, look = grains[i].look;

  float t = fract(along + uMove.y);
  vec3 at, way;
  curve(t, at, way);
  vec3 share = way * way;
  // Cada trecho fica quase todo com uma nota: um décimo da cor oposta já deixaria o amarelo e o verde cinzentos.
  share *= share;
  share *= share;
  share /= share.x + share.y + share.z + 1e-4;
  at *= uReach;
  way = normalize(way * uReach + 1e-5);
  // Inquieto, o cordão ondula fora do lugar; em paz, é um fio liso.
  float rough = uForce.y;
  vec2 q = vec2(t * 26.0, uMove.w * 1.6);
  at += rough * 0.055 * (vec3(noise2(q), noise2(q + 37.0), noise2(q + 91.0)) - 0.5);

  // O olhar balança em volta da figura: é o que mostra que ela tem fundo.
  float solid = clamp(uReach.z * 1.6, 0.25, 1.0), yaw = 0.42 * sin(uMove.z) * solid, pitch = 0.26 * sin(uMove.z * 0.73 + 1.0) * solid;
  mat3 turn = mat3(cos(yaw), 0.0, -sin(yaw), 0.0, 1.0, 0.0, sin(yaw), 0.0, cos(yaw)) *
              mat3(1.0, 0.0, 0.0, 0.0, cos(pitch), sin(pitch), 0.0, -sin(pitch), cos(pitch));
  at = turn * at;
  way = turn * way;

  // Lugar do grão na grossura do cordão.
  vec3 across = normalize(cross(way, vec3(0.03, 0.02, 1.0)));
  vec3 up = cross(across, way);
  float spin = a * TAU, out_ = sqrt(b);
  vec3 skin = across * cos(spin) + up * sin(spin);
  float fray = 1.0 + rough * 1.7 * c * c * c * c;
  vec3 home = at + skin * out_ * uThick * fray;
  home *= 1.0 + 0.035 * uForce.z;

  vec2 finger = home.xy - uTouch.xy;
  float near = exp(-dot(finger, finger) / 0.040) * uTouch.z;
  home.xy += normalize(finger + 1e-4) * near * 0.20;

  if (uReset == 1) {
    // Antes do primeiro som, o desenho já está na placa.
    vec2 spread = vec2(rand(s) + rand(s) - 1.0, rand(s) + rand(s) - 1.0);
    g.xyz = vec3(at.xy + skin.xy * out_ * uThick * 0.8 + spread * (haste > 0.8 ? 0.10 : 0.012), FLOOR);
    v = vec4(0.0, 0.0, 0.0, -2.0);
  }

  bool awake = uForce.x > 0.35;
  if (awake && v.w < -1.5) v.w = -1.0;
  if (!awake && v.w > -1.5 && v.w < 0.0) {
    // A pressa de alcançar o cordão não pode virar um voo que ainda dure quando a tela já descansa.
    v.xyz *= min(1.0, 0.5 / (length(v.xyz) + 1e-4));
    v.w = -2.0;
  }
  float light = 0.0;
  if (v.w == -1.0) {
    vec3 before = g.xyz;
    float chase = mix(9.0, 44.0, haste * haste);
    g.xyz += (home - g.xyz) * (1.0 - exp(-uDt * chase));
    v.xyz = (g.xyz - before) / uDt;
    // O lado virado para a luz clareia: é um cordão redondo, e não uma fita.
    light = dot(skin, normalize(vec3(-0.42, -0.72, 0.55))) * out_;
    float chance = 0.010 + 0.07 * rough + 0.45 * uForce.z * uForce.z * uForce.z + 3.2 * uForce.w;
    if (rand(s) < chance * uDt * step(0.25, c)) {
      vec3 toss = normalize(vec3(rand(s), rand(s), rand(s)) * 2.0 - 1.0 + 1e-4);
      v.xyz = v.xyz * min(0.3, 0.6 / (length(v.xyz) + 1e-4)) + skin * (0.10 + 0.35 * uForce.z) + toss * (0.10 + 0.25 * rand(s));
      v.xyz += normalize(at + 1e-4) * uForce.w * (0.4 + 1.0 * rand(s));
      v.w = 0.0;
    }
  } else {
    if (g.z > FLOOR) {
      v.z -= 1.9 * uDt;
      v.xy *= exp(-uDt * 1.6);
    } else {
      v.xy *= exp(-uDt * 12.0);
    }
    if (v.w >= 0.0) v.w += uDt * uForce.x;
    vec2 d = g.xy - uTouch.xy;
    float force = exp(-dot(d, d) / 0.022) * uTouch.z;
    if (force > mix(0.02, 0.75, a * b)) v.xy += normalize(d + 1e-4) * force * uDt * 16.0;
    for (int n = 0; n < uCoveredCount; ++n) {
      vec2 outward;
      float inside = buried(g.xy, uCovered[n], outward);
      if (inside > -0.02 - 0.16 * c * c) v.xy += outward * (0.35 + 7.0 * max(inside, 0.0)) * uDt * 9.0;
    }
    g.xyz += v.xyz * uDt;
    if (g.z < FLOOR) {
      g.z = FLOOR;
      v.z = v.z < -0.30 ? -v.z * 0.22 : 0.0;
      v.xy = v.xy * 0.5 + (vec2(rand(s), rand(s)) - 0.5) * 0.05;
    }
    if (v.w > mix(0.9, 3.4, c)) v = vec4(0.0, 0.0, 0.0, -1.0);
  }
  g.w = light;
  look = vec4(share, atan(way.y, way.x));
  grains[i].place = g;
  grains[i].speed = v;
  grains[i].look = look;
}
"""

        const val GRAIN_VERTEX = """
layout(location = 0) in vec4 aPlace;
layout(location = 1) in vec4 aSpeed;
layout(location = 2) in vec4 aLook;
uniform vec2 uSize, uEnergy;  // som e quanto da cor aparece
uniform vec3 uStage, uResting, uAwake, uFirst, uSecond, uThird, uSlice;
uniform float uGrain, uDark;
out vec3 vColor;
out float vAlpha;
const float FLOOR = -0.62;
void main() {
  if (aPlace.z < uSlice.x || aPlace.z >= uSlice.y) {
    gl_Position = vec4(2.0, 2.0, 0.0, 1.0);
    gl_PointSize = 1.0;
    return;
  }
  uint s = pcg(uint(gl_VertexID) * 9781u + 77u);
  float r1 = rand(s), r2 = rand(s), r3 = rand(s), r4 = rand(s);
  bool rides = aSpeed.w == -1.0;
  // O grão que voa para longe não pode virar uma pedra na frente da tela.
  float deep = min(aPlace.z, 0.8), high = max(0.0, deep - FLOOR);
  float size = uGrain * mix(0.72, 1.70, r1 * r1 * r1);
  float stretch = uDark > 0.5 ? mix(1.0, 1.4, r2) : mix(2.0, 4.6, r2 * r2);
  float angle = r3 * 6.2831853;
  // A limalha se deita ao longo do cordão.
  if (rides && uDark < 0.5) angle = aLook.w + (r3 - 0.5) * 1.3;
  vec2 at = aPlace.xy / (1.0 - deep * 0.20);
  float grow = 1.0 / (1.0 - deep * 0.34);
  if (uShadow > 0.5 && uSlice.z > 0.5) {
    // A sombra curta, sobre o trecho do cordão que passa atrás.
    vec2 px = uStage.xy + at * uStage.z + vec2(0.9, 1.9) * uGrain;
    vColor = vec3(0.0);
    vAlpha = rides ? (uDark > 0.5 ? 0.22 : 0.10) : 0.0;
    putGrain(px, uSize, size * grow * 2.6, 1.0, 0.0, 0.0);
    return;
  }
  if (uShadow > 0.5) {
    vec2 ground = aPlace.xy / (1.0 - FLOOR * 0.20) + vec2(0.30, 0.56) * high * 0.52;
    vColor = vec3(0.0);
    vAlpha = (uDark > 0.5 ? 0.60 : 0.22) / (1.0 + high * high * 24.0 + high * 4.0);
    putGrain(uStage.xy + ground * uStage.z + vec2(0.20, 0.42) * uGrain, uSize, size * (1.0 + high * 4.6), 1.0, 0.0, 0.0);
    return;
  }
  vec3 tint = (uFirst * aLook.x + uSecond * aLook.y + uThird * aLook.z);
  float stir = clamp(length(aSpeed.xyz) * 0.8, 0.0, 1.0);
  vec3 awake = mix(uAwake, tint, uEnergy.y * (rides ? 0.93 : 0.80));
  float ridge = rides ? 1.0 + aPlace.w * (uDark > 0.5 ? 0.62 : 0.50) : 1.0;
  // Quem está no fundo recebe menos luz.
  float far = mix(uDark > 0.5 ? 0.50 : 0.86, 1.10, smoothstep(-0.55, 0.45, aPlace.z));
  if (high < 0.01) far = 1.0;
  vColor = mix(uResting, awake, uEnergy.x * (0.82 + 0.18 * stir)) * mix(0.66, 1.14, r4) * max(ridge, 0.25) * mix(1.0, far, uEnergy.x);
  vAlpha = 1.0;
  putGrain(uStage.xy + at * uStage.z, uSize, size * grow, stretch, angle, r2 * 6.2831853);
}
"""
    }
}
