package app.ressoa.visual

import app.ressoa.theory.Pitch
import app.ressoa.theory.Role
import app.ressoa.theory.SectionKind
import app.ressoa.visual.gl.FullScreen
import app.ressoa.visual.gl.Gl
import app.ressoa.visual.gl.GlPlate
import app.ressoa.visual.gl.GlProgram
import app.ressoa.visual.gl.GlProgram.Companion.GROUP
import app.ressoa.visual.gl.Glsl
import app.ressoa.visual.gl.GrainArt
import app.ressoa.visual.gl.readGrains
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Cordas: doze cordas de aço esticadas sobre a placa, uma para cada nota da escala.
 *
 * Dobrar a frequência divide a corda em dobro de partes: o Dó grave é um ventre só, e cada oitava acima parte o anterior ao meio. Em
 * cima disso vão os harmônicos do timbre, com as mesmas contas de uma corda dedilhada. O olho não acompanha a vibração, então o que se
 * vê é o tempo que ela passa em cada lugar, com uma cópia em câmera lenta por cima. A areia salta dos ventres e se junta nos nós.
 */
class StringsEffect : GlEffect {
    private class Wire {
        /** Amplitude de cada parcial (quantos ventres), em unidades do palco: a de agora e a que o som pede. */
        val now = FloatArray(MODES + 1)
        val wanted = FloatArray(MODES + 1)
        val sent = FloatArray(PARTIALS * 4)
        var count = 0

        /** Ângulo da câmera lenta e o menor número de ventres, que marca o passo dela. */
        var turn = 0f
        var loops = 1
        var swing = 0f
        var level = 0f
        var loudest = 0f
        var lastId = -1
        var pinch = 0f
        var tint = LinearColor(1f, 1f, 1f)
    }

    override val id = EffectId.STRINGS

    private lateinit var gl: Gl
    private lateinit var screen: FullScreen
    private lateinit var plate: GlPlate
    private lateinit var simulate: GlProgram
    private lateinit var blur: GlProgram
    private lateinit var steel: GlProgram
    private lateinit var bridge: GlProgram
    private lateinit var grains: GlProgram
    private var empty = 0
    private var grainBuffer = 0
    /** Um por corda, cada um apontado para a areia dela. */
    private val grainArrays = IntArray(WIRES)
    private var width = 0
    private var height = 0
    private var frameIndex = 0
    private var fresh = true

    private val space = StageSpace()
    private val wires = Array(WIRES) { Wire() }

    /** Cor e força de cada corda agora: o grão solto toma a da corda mais perto dele. */
    private val sounding = FloatArray(WIRES * 4)

    private val turn = QuarterTurn()

    /** Verdade quando as cordas vão da esquerda para a direita. */
    private val lying: Boolean get() = turn.lying
    private var half = 1f
    private var gap = 0.1f

    /** As cordas do quadro anterior. Quando elas mudam de lugar, a areia caída entre elas vai junto. */
    private var wasLying = true
    private var wasHalf = 1f
    private var wasGap = 0.1f

    private var pull = 0f
    private var sections = -1
    private var energy = 0f
    private var drive = 0f
    private var quiet = 0f
    private var jolt = 0f
    private var tint = LinearColor(1f, 1f, 1f)
    private var tinted = false

    /** Quanto as cordas caladas se recolhem: com som, sim; puxadas pela subida, elas voltam todas à cena. */
    private val hush: Float get() = energy * (1f - 0.8f * min(1f, pull * 1.5f))

    override val resting: Boolean get() = !fresh && quiet > 2.5f

    override fun create(gl: Gl) {
        this.gl = gl
        screen = FullScreen(gl)
        plate = GlPlate(gl, screen)
        simulate = GlProgram.compute(gl, Glsl.RANDOM + GrainArt.BURIED + WIRE + SIMULATE)
        blur = GlProgram.draw(gl, WIRE + SPIN + BLUR_VERTEX, Glsl.RANDOM + Glsl.OUTPUT + DYED + BLUR_FRAGMENT)
        steel = GlProgram.draw(gl, WIRE + SPIN + STEEL_VERTEX, Glsl.RANDOM + Glsl.OUTPUT + DYED + STEEL_FRAGMENT)
        bridge = GlProgram.draw(gl, FullScreen.VERTEX, Glsl.RANDOM + Glsl.OUTPUT + SPIN + BRIDGE_FRAGMENT)
        grains = GlProgram.draw(gl, Glsl.RANDOM + GrainArt.PUT + WIRE + SPIN + GRAIN_VERTEX, Glsl.OUTPUT + GrainArt.FRAGMENT)
        empty = gl.genVertexArray()
        grainBuffer = gl.genBuffer()
        gl.bindBuffer(Gl.SHADER_STORAGE_BUFFER, grainBuffer)
        gl.bufferData(Gl.SHADER_STORAGE_BUFFER, WIRES * GRAINS * GRAIN_BYTES, Gl.DYNAMIC_COPY)
        for (i in grainArrays.indices) {
            grainArrays[i] = gl.genVertexArray()
            gl.readGrains(grainArrays[i], grainBuffer, GRAIN_BYTES / 16, first = i * GRAINS)
        }
    }

    override fun resize(width: Int, height: Int) {
        if (width == this.width && height == this.height) return
        this.width = width
        this.height = height
        fresh = true
    }

    override fun draw(frame: SoundFrame, settings: StageSettings, framebuffer: Int) {
        val dt = settings.pace(frame)
        space.fit(settings, width, height, bleeds = false)
        stretch(dt, jump = fresh || settings.reduced)
        follow(frame, settings, dt)
        for (i in 0 until WIRES) move(i, settings, dt)
        simulate(settings, dt, reset = fresh)
        fresh = false
        gl.memoryBarrier(Gl.VERTEX_ATTRIB_ARRAY_BARRIER_BIT)

        plate.draw(settings, space, tint, drive * 0.6f, framebuffer)
        gl.enable(Gl.BLEND)
        gl.blendFunc(Gl.ONE, Gl.ONE_MINUS_SRC_ALPHA)
        drawBridge(settings, shadow = true)
        gl.bindVertexArray(empty)
        drawBlur(settings, shadow = true)
        drawSteel(settings, shadow = true)
        drawGrains(settings, loose = true)
        gl.bindVertexArray(empty)
        drawBlur(settings, shadow = false)
        drawSteel(settings, shadow = false)
        drawBridge(settings, shadow = false)
        drawGrains(settings, loose = false)
        gl.bindVertexArray(0)
        gl.disable(Gl.BLEND)
    }

    /** As cordas acompanham o lado comprido da área livre. */
    private fun stretch(dt: Float, jump: Boolean) {
        wasLying = lying
        wasHalf = half
        wasGap = gap
        val wide = (space.right - space.left) / space.unit
        val tall = (space.bottom - space.top) / space.unit
        turn.follow(space, dt, jump)
        half = (if (lying) wide else tall) / 2f - 0.115f
        val room = if (lying) tall else wide
        gap = room / (WIRES + 1.2f)
    }

    private fun across(wire: Int, gap: Float = this.gap, lying: Boolean = this.lying): Float =
        (wire - (WIRES - 1) / 2f) * gap * if (lying) -1f else 1f

    /** Meia espessura da corda, em pixels: a do Dó é a mais grossa. */
    private fun gauge(wire: Int, settings: StageSettings): Float {
        val fit = min(1f, gap * space.unit / (settings.density * 24f))
        return settings.density * (2.1f - 1.25f * wire / (WIRES - 1)) * max(0.55f, fit)
    }

    // ---- som ----

    private fun follow(frame: SoundFrame, settings: StageSettings, dt: Float) {
        val loud = frame.isHeard
        energy += ((if (loud) 1f else 0f) - energy) * (1f - exp(-dt / if (loud) 0.18f else 0.45f))
        drive += (frame.level.pow(0.5f) - drive) * (1f - exp(-dt / 0.10f))
        quiet = if (loud || settings.touchForce > 0f) 0f else quiet + dt
        jolt += ((if (loud) frame.beat else 0f) - jolt) * (1f - exp(-dt / 0.012f))
        if (loud) {
            val wanted = settings.theme.note(frame.leadMidi)
            tint = if (tinted) tint.mix(wanted, 1f - exp(-dt / 0.15f)) else wanted
            tinted = true
        }
        for (w in wires) {
            w.wanted.fill(0f)
            w.loudest = 0f
        }
        for (i in 0 until frame.voiceCount) {
            val v = frame.voices[i]
            if (v.noise > 0.5f || v.role == Role.DRUMS || v.role == Role.EFFECTS || v.level < 0.004f) continue
            pluck(v, settings)
        }
        val calm = if (settings.reduced) 0.5f else 1f
        // O bumbo sacode a mesa: todas as cordas respondem um pouco, sem cor.
        for (w in wires) w.wanted[1] += gap * 0.13f * jolt * calm
        // O chimbal arrepia todas em ondas miúdas, cada uma com o seu tanto de ventres: iguais, elas formariam faixas pela tela.
        for ((i, w) in wires.withIndex()) w.wanted[SHIVER + i * 5 % WIRES] += gap * 0.09f * frame.cymbal * calm

        val tense = if (settings.reduced) 0f else frame.build * frame.build
        pull += (tense - pull) * (1f - exp(-dt / 0.10f))
        if (sections >= 0 && frame.sectionCount != sections && frame.section == SectionKind.DROP && !settings.reduced) release()
        sections = frame.sectionCount
    }

    private fun pluck(v: SoundVoice, settings: StageSettings) {
        val midi = Pitch.hzToMidi(v.hz)
        val nearest = midi.roundToInt()
        val w = wires[Pitch.pitchClass(nearest)]
        val loops = 1 shl ((nearest - 36).floorDiv(12)).coerceIn(0, 4)
        // Grave é grande, agudo é pequeno: como na corda de verdade, mais ventres, cada um menor.
        val size = gap * 2.0f * v.level.pow(0.40f) / loops.toFloat().pow(0.40f) * if (settings.reduced) 0.55f else 1f
        // Uma onda da área Frequência não foi dedilhada: a pura é um ventre liso, só com a fundamental.
        val soft = if (v.tone) 0f else v.sine + v.triangle
        for (h in 1..OVERTONES) {
            val mode = loops * h
            if (mode > MODES) break
            val odd = if (h % 2 == 1) 1f else 0f
            val sign = if (h % 4 == 3) -1f else 1f
            var a = v.triangle * odd * sign / (h * h) + v.square * odd / h + v.saw / h
            if (h == 1) a += v.sine
            // Corda dedilhada perto da ponta: os harmônicos entram fortes e se apagam antes da fundamental.
            a += soft * sin(h * PI * PLUCK).toFloat() / h * 0.9f * exp(-v.age * (h - 1) * 1.6f) * if (h == 1) 0f else 1f
            w.wanted[mode] += size * a * 0.80f
        }
        if (v.level > w.loudest) {
            w.loudest = v.level
            w.tint = settings.theme.frequency(v.hz)
            if (v.id != w.lastId && !v.releasing && v.age < 0.2f) {
                // Cada dedilhada recomeça com a corda puxada para um lado só.
                w.lastId = v.id
                w.turn = 0f
            }
        }
    }

    /** O drop solta as doze cordas que a subida vinha puxando: a dobra vira exatamente a soma de parciais que ela é. */
    private fun release() {
        for (w in wires) {
            for (n in 1..24) {
                w.now[n] += pull * PULLED * gap * (2 / (n * n * PI * PI * 0.25) * sin(n * PI * 0.5)).toFloat()
            }
            w.turn = 0f
            w.level = max(w.level, 0.45f)
        }
        pull = 0f
    }

    private fun move(i: Int, settings: StageSettings, dt: Float) {
        val w = wires[i]
        val rise = 1f - exp(-dt / 0.012f)
        w.level += (w.loudest.pow(0.35f) - w.level) * (1f - exp(-dt / if (w.loudest > w.level) 0.03f else 0.35f))
        w.swing = 0f
        w.loops = MODES
        for (n in 1..MODES) {
            // No fim da nota, o ventre murcha: os parciais altos primeiro. Mais depressa que isso, os acordes de um drop fariam piscar a
            // tela clara.
            val fall = 1f - exp(-dt / (0.30f / (1f + 0.10f * n)))
            w.now[n] += (w.wanted[n] - w.now[n]) * if (abs(w.wanted[n]) > abs(w.now[n])) rise else fall
            if (abs(w.now[n]) > gap * 0.02f && n < w.loops) w.loops = n
        }
        if (w.loops == MODES) w.loops = 1
        w.count = 0
        for (k in 0 until PARTIALS) {
            var best = 0
            for (n in 1..MODES) {
                if (abs(w.now[n]) <= gap * 0.002f || best != 0 && abs(w.now[n]) <= abs(w.now[best])) continue
                var used = false
                for (j in 0 until k) if (w.sent[j * 4].toInt() == n) used = true
                if (!used) best = n
            }
            if (best == 0) break
            w.sent[k * 4] = best.toFloat()
            w.sent[k * 4 + 1] = w.now[best]
            w.swing += abs(w.now[best])
            w.count++
        }
        val pace = 0.85f * w.loops.toFloat().pow(0.25f) / w.loops
        w.turn = (w.turn + dt * pace * 2f * PI.toFloat()) % (2f * PI.toFloat())

        // O dedo empurra a corda para o lado e a deixa em dois trechos retos.
        var push = 0f
        if (settings.touchForce > 0f) {
            val d = across(i) - fingerAcross(settings)
            if (abs(d) < gap) push = (if (d >= 0) 1f else -1f) * (gap - abs(d)) * min(1f, settings.touchForce)
        }
        w.pinch += (push - w.pinch) * (1f - exp(-dt / 0.05f))
    }

    private fun fingerAcross(s: StageSettings) = if (lying) space.y(s.touchY) else space.x(s.touchX)
    private fun fingerAlong(s: StageSettings) = if (lying) space.x(s.touchX) else space.y(s.touchY)

    // ---- desenho ----

    private fun setWire(p: GlProgram, i: Int, s: StageSettings) {
        val w = wires[i]
        p.set("uCount", w.count)
        if (w.count > 0) p.set4("uPartials", PARTIALS, w.sent)
        p.set("uLay", half, across(i), if (lying) 1f else 0f, gauge(i, s) / space.unit)
        val at = ((fingerAlong(s) / half + 1f) / 2f).coerceIn(0.04f, 0.96f)
        p.set("uPull", 0.5f, pull * PULLED * gap * if (lying) -1f else 1f, at, w.pinch)
    }

    private fun setStage(p: GlProgram, s: StageSettings) {
        p.set("uSize", width.toFloat(), height.toFloat())
        p.set("uStage", space.centerX, space.centerY, space.unit)
        p.set("uDark", if (s.theme.isDark) 1f else 0f)
        p.set("uSpin", turn.cos, turn.sin)
    }

    private fun simulate(s: StageSettings, dt: Float, reset: Boolean) {
        frameIndex++
        simulate.use()
        simulate.set("uFrame", frameIndex)
        simulate.set("uReset", if (reset) 1 else 0)
        simulate.set("uDt", dt)
        simulate.set("uEnergy", energy)
        simulate.set("uGap", gap)
        simulate.set("uJolt", jolt)
        // Areia não gruda em aço; limalha, sim: no claro a corda é um ímã, e o que ela solta volta logo.
        simulate.set("uCling", if (s.theme.isDark) 0f else 1f)
        simulate.set("uCoveredCount", space.coveredCount)
        simulate.set4("uCovered", StageSettings.COVERS, space.covered)
        simulate.set("uTouch", space.x(s.touchX), space.y(s.touchY), s.touchForce)
        gl.bindBufferBase(Gl.SHADER_STORAGE_BUFFER, 0, grainBuffer)
        for (i in 0 until WIRES) {
            setWire(simulate, i, s)
            simulate.set("uWas", wasHalf, across(i, wasGap, wasLying), if (wasLying) 1f else 0f, wasGap)
            simulate.set("uFirst", i * GRAINS)
            gl.dispatchCompute(GRAINS / GROUP, 1, 1)
        }
        gl.memoryBarrier(Gl.SHADER_STORAGE_BARRIER_BIT)
    }

    private fun drawBlur(s: StageSettings, shadow: Boolean) {
        blur.use()
        setStage(blur, s)
        val times = (10 + 18 * s.quality).toInt()
        blur.set("uTimes", times.toFloat())
        blur.set("uSpan", SEGMENTS.toFloat())
        blur.set("uShift", if (shadow) 0.014f else 0f, if (shadow) 0.030f else 0f)
        blur.set("uAwake", s.theme.grainColor)
        for (i in 0 until WIRES) {
            val w = wires[i]
            if (w.swing * space.unit < 1.5f) continue
            setWire(blur, i, s)
            blur.set("uLoops", w.loops.toFloat())
            // Enquanto a corda mal sai do lugar, o borrão seria só uma barra atrás dela.
            val gauge = gauge(i, s)
            blur.set("uSeen", ((w.swing * space.unit - gauge) / (2.5f * gauge)).coerceIn(0f, 1f))
            blur.set("uTint", w.tint.r, w.tint.g, w.tint.b, if (shadow) -1f else min(1f, w.level * 1.6f))
            gl.drawArraysInstanced(Gl.TRIANGLE_STRIP, (SEGMENTS + 1) * 2, times)
        }
    }

    private fun drawSteel(s: StageSettings, shadow: Boolean) {
        steel.use()
        setStage(steel, s)
        steel.set("uSpan", SEGMENTS.toFloat())
        // Depois do cavalete a corda segue até sair da tela; do lado dos controles, ela acaba nele.
        val before = if (lying) space.left else space.top
        val after = if (lying) width - space.right else height - space.bottom
        steel.set("uEnds", -tail(before), 1f + tail(after))
        steel.set("uShift", if (shadow) 0.010f else 0f, if (shadow) 0.022f else 0f)
        for (i in 0 until WIRES) {
            val w = wires[i]
            setWire(steel, i, s)
            steel.set("uTurn", w.turn)
            steel.set("uHush", hush)
            steel.set("uWound", if (i < 7) 1f else 0f)
            steel.set("uTint", w.tint.r, w.tint.g, w.tint.b, if (shadow) -1f else min(1f, w.level * 1.3f))
            gl.drawArrays(Gl.TRIANGLE_STRIP, (SEGMENTS + 1) * 2)
        }
    }

    /** Quanto de corda sobra depois do cavalete, a [margin] pixels da borda: ela cresce para fora enquanto ele chega lá. */
    private fun tail(margin: Float) = 0.12f * turn.done * (1f - (margin - 2f) / (0.115f * space.unit)).coerceIn(0f, 1f)

    private fun drawBridge(s: StageSettings, shadow: Boolean) {
        bridge.use()
        setStage(bridge, s)
        bridge.set("uLay", half, gap, if (lying) 1f else 0f, if (shadow) 1f else 0f)
        gl.activeTexture(Gl.TEXTURE0)
        gl.bindTexture(Gl.TEXTURE_2D, plate.brushedTexture)
        bridge.set("uBrushed", 0)
        // Só as duas pontas: o resto da tela não precisa passar por este shader.
        for (side in -1..1 step 2) {
            val along = side * half
            val reach = 0.13f
            val wide = gap * (WIRES + 1) / 2f + 0.06f
            var x0 = Float.MAX_VALUE
            var y0 = Float.MAX_VALUE
            var x1 = -Float.MAX_VALUE
            var y1 = -Float.MAX_VALUE
            for (corner in 0 until 4) {
                val a = along + if (corner and 1 == 0) -reach else reach
                val b = if (corner and 2 == 0) -wide else wide
                val x = if (lying) a else b
                val y = if (lying) b else a
                val px = space.centerX + space.unit * (x * turn.cos - y * turn.sin)
                val py = space.centerY + space.unit * (x * turn.sin + y * turn.cos)
                x0 = min(x0, px)
                y0 = min(y0, py)
                x1 = max(x1, px)
                y1 = max(y1, py)
            }
            gl.viewport(x0.toInt(), (height - y1).toInt(), (x1 - x0).toInt(), (y1 - y0).toInt())
            bridge.set("uSide", side.toFloat())
            screen.draw()
        }
        gl.viewport(0, 0, width, height)
    }

    private fun drawGrains(s: StageSettings, loose: Boolean) {
        grains.use()
        setStage(grains, s)
        grains.set("uGrain", s.density * if (s.theme.isDark) 0.52f else 0.40f)
        grains.set("uResting", s.theme.grainRestingColor)
        grains.set("uAwake", s.theme.grainColor)
        grains.set("uEnergy", energy)
        grains.set("uHush", hush)
        grains.set("uLoose", if (loose) 1f else 0f)
        grains.set("uGap", gap * if (lying) -1f else 1f)
        for ((i, w) in wires.withIndex()) {
            sounding[i * 4] = w.tint.r
            sounding[i * 4 + 1] = w.tint.g
            sounding[i * 4 + 2] = w.tint.b
            sounding[i * 4 + 3] = min(1f, w.level * 1.5f)
        }
        grains.set4("uSounding", WIRES, sounding)
        val used = (GRAINS * (0.4f + 0.6f * s.quality)).toInt()
        for (i in 0 until WIRES) {
            val w = wires[i]
            setWire(grains, i, s)
            grains.set("uTurn", w.turn)
            grains.set("uOwn", i)
            grains.set("uFirst", i * GRAINS)
            gl.bindVertexArray(grainArrays[i])
            if (loose) {
                grains.set("uShadow", 1f)
                gl.drawArrays(Gl.POINTS, used)
            }
            grains.set("uShadow", 0f)
            gl.drawArrays(Gl.POINTS, used)
        }
    }

    override fun destroy() {
        listOf(simulate, blur, steel, bridge, grains).forEach { it.delete() }
        plate.delete()
        screen.delete()
        gl.deleteBuffer(grainBuffer)
        grainArrays.forEach(gl::deleteVertexArray)
        gl.deleteVertexArray(empty)
    }

    private companion object {
        const val WIRES = 12
        const val MODES = 64
        const val PARTIALS = 12
        const val OVERTONES = 8
        const val SEGMENTS = 256
        const val GRAINS = 1024
        const val GRAIN_BYTES = 32

        /** De quantos ventres para cima o chimbal mexe as cordas. */
        const val SHIVER = 21

        /** Onde a corda é dedilhada, da ponta: perto dela, como em um violão. */
        const val PLUCK = 0.14

        /** Quanto a subida puxa as cordas, em distâncias entre elas. */
        const val PULLED = 1.05f

        /** A corda: soma dos parciais, mais a dobra de quem a puxa. */
        const val WIRE = """
const float PI = 3.14159265;
uniform int uCount;
uniform vec4 uPartials[12];  // quantos ventres e amplitude
uniform vec4 uLay;           // meio comprimento, lugar entre as outras, 1 se deitada, meia espessura
uniform vec4 uPull;          // onde e quanto a música puxa; onde e quanto o dedo empurra
float wave(float u, float turn) {
  if (u <= 0.0 || u >= 1.0) return 0.0;
  float y = 0.0;
  for (int i = 0; i < uCount; ++i) y += uPartials[i].y * sin(uPartials[i].x * PI * u) * cos(uPartials[i].x * turn);
  return y;
}
float held(float u) {
  if (u <= 0.0 || u >= 1.0) return 0.0;
  return uPull.y * min(u / uPull.x, (1.0 - u) / (1.0 - uPull.x)) + uPull.w * min(u / uPull.z, (1.0 - u) / (1.0 - uPull.z));
}
// Quanto a corda se afasta do repouso em média naquele ponto.
float swingAt(float u) {
  float e = 0.0;
  for (int i = 0; i < uCount; ++i) {
    float a = uPartials[i].y * sin(uPartials[i].x * PI * u);
    e += a * a;
  }
  return sqrt(e);
}
vec2 lay(float u, float across) {
  float along = (u * 2.0 - 1.0) * uLay.x;
  return uLay.z > 0.5 ? vec2(along, across) : vec2(across, along);
}
"""

        /** O instrumento inteiro ainda a caminho do lugar. Veja [QuarterTurn]. */
        const val SPIN = """
uniform vec2 uSpin;
vec2 spun(vec2 at) { return vec2(at.x * uSpin.x - at.y * uSpin.y, at.x * uSpin.y + at.y * uSpin.x); }
vec2 unspun(vec2 at) { return vec2(at.x * uSpin.x + at.y * uSpin.y, at.y * uSpin.x - at.x * uSpin.y) / dot(uSpin, uSpin); }
"""

        /** Uma faixa entre dois instantes seguidos: quanto mais depressa a corda passa, mais larga e mais rala. */
        const val BLUR_VERTEX = """
uniform vec2 uSize, uShift;
uniform vec3 uStage;
uniform float uTimes, uSpan, uLoops;
out float vDense;
out float vNode;
void main() {
  float u = float(gl_VertexID >> 1) / uSpan;
  float lap = PI / uLoops / uTimes;
  float y0 = wave(u, float(gl_InstanceID) * lap), y1 = wave(u, float(gl_InstanceID + 1) * lap);
  float g = uLay.w;
  float low = min(y0, y1) - g, high = max(y0, y1) + g;
  vDense = 2.0 * g / (high - low) / uTimes;
  vNode = u;
  vec2 at = spun(lay(u, uLay.y + held(u) + ((gl_VertexID & 1) == 0 ? low : high))) + uShift;
  vec2 px = uStage.xy + at * uStage.z;
  gl_Position = vec4(px.x / uSize.x * 2.0 - 1.0, 1.0 - px.y / uSize.y * 2.0, 0.0, 1.0);
}
"""

        /** Quanto da cor da nota aparece: fraca, ela mexe pouco a corda, mas nunca fica cinza. A cor só sai no fim, com o som. */
        const val DYED = """
float dyed(float heard) {
  float a = clamp(heard, 0.0, 1.0);
  return max(sqrt(a), 0.92 * smoothstep(0.02, 0.16, a));
}
"""

        const val BLUR_FRAGMENT = """
in float vDense;
in float vNode;
out vec4 oColor;
uniform vec3 uAwake;
uniform vec4 uTint;
uniform float uDark, uSeen;
void main() {
  if (uTint.a < 0.0) {
    oColor = vec4(0.0, 0.0, 0.0, min(1.0 - exp(-vDense * (uDark > 0.5 ? 3.0 : 1.3)), uDark > 0.5 ? 0.50 : 0.12) * uSeen);
    return;
  }
  // Sem nota, quem mexe a corda é o bumbo ou o drop: um véu leve, para não virar uma barra clara.
  // No claro, a cor precisa de mais corpo, até na nota fraca: um véu fino sobre o alumínio só parece sujo.
  float dose = clamp(uTint.a, 0.0, 1.0);
  if (uDark < 0.5) dose = max(sqrt(dose), 0.75 * dyed(dose));
  float a = (1.0 - exp(-vDense * (uDark > 0.5 ? 11.0 : 8.0) * mix(uDark > 0.5 ? 0.10 : 0.03, 1.0, dose))) * uSeen;
  vec3 c = mix(uAwake * (uDark > 0.5 ? 0.6 : 1.0), uTint.rgb, dyed(uTint.a));
  oColor = vec4(toScreen(c, gl_FragCoord.xy) * a, a);
}
"""

        const val STEEL_VERTEX = """
uniform vec2 uSize, uShift;
uniform vec3 uStage;
uniform vec4 uTint;
uniform float uSpan, uTurn;
uniform vec2 uEnds;  // de onde até onde a corda é desenhada: 0 e 1 são os cavaletes
out vec2 vAt;  // ao longo, em pixels, e de um lado (-1) ao outro (1)
out float vWide;
void main() {
  float u = mix(uEnds.x, uEnds.y, float(gl_VertexID >> 1) / uSpan);
  float e = 0.5 / uSpan;
  float y = wave(u, uTurn) + held(u);
  float slope = (wave(u + e, uTurn) + held(u + e) - wave(u - e, uTurn) - held(u - e)) / (4.0 * e * uLay.x);
  float side = (gl_VertexID & 1) == 0 ? -1.0 : 1.0;
  float soft = uTint.a < 0.0 ? 3.0 : 1.0;
  vWide = uLay.w * uStage.z + soft;
  vec2 n = normalize(vec2(-slope, 1.0)) * side * vWide / uStage.z;
  float along = (u * 2.0 - 1.0) * uLay.x + n.x;
  vec2 at = uLay.z > 0.5 ? vec2(along, uLay.y + y + n.y) : vec2(uLay.y + y + n.y, along);
  at = spun(at) + uShift;
  vAt = vec2(along * uStage.z, side);
  vec2 px = uStage.xy + at * uStage.z;
  gl_Position = vec4(px.x / uSize.x * 2.0 - 1.0, 1.0 - px.y / uSize.y * 2.0, 0.0, 1.0);
}
"""

        /** Aço redondo com a luz do alto à esquerda; as cordas graves são enroladas com outro fio. */
        const val STEEL_FRAGMENT = """
in vec2 vAt;
in float vWide;
out vec4 oColor;
uniform vec4 uTint, uLay;
uniform float uDark, uWound, uHush;
void main() {
  float g = vWide - (uTint.a < 0.0 ? 3.0 : 1.0);
  float across = vAt.y * vWide;
  if (uTint.a < 0.0) {
    float a = (1.0 - smoothstep(g - 2.0, vWide, abs(across))) * (uDark > 0.5 ? 0.70 : 0.30);
    oColor = vec4(0.0, 0.0, 0.0, a);
    return;
  }
  float cover = 1.0 - smoothstep(g - 0.5, g + 0.7, abs(across));
  float v = clamp(across / g, -1.0, 1.0);
  // O fio enrolado: degraus inclinados, cada um com a sua luz.
  float lean = vAt.x + across * 0.55;
  float coil = uWound > 0.5 ? 0.5 + 0.5 * cos(lean * 6.2831853 / max(3.0, g * 1.05)) : 1.0;
  float lit = (v + 0.42) / 0.26, far = (v - 0.72) / 0.22;
  float shine = exp(-lit * lit), back = exp(-far * far);
  float body = sqrt(max(0.0, 1.0 - v * v));
  vec3 metal = uDark > 0.5 ? vec3(0.060, 0.061, 0.064) : vec3(0.20, 0.205, 0.215);
  vec3 c = metal * (0.35 + 0.65 * body) * mix(0.45, 1.0, coil);
  c += (uDark > 0.5 ? 0.36 : 0.62) * shine * mix(0.35, 1.0, coil * coil) * vec3(1.0, 0.99, 0.97);
  c += (uDark > 0.5 ? 0.030 : 0.10) * back;
  // No escuro, a corda calada se recolhe enquanto outra soa: quem brilha é a nota.
  if (uDark > 0.5) c *= 1.0 - 0.45 * uHush;
  // No claro o fio soa na cor da nota por inteiro: o branco do brilho a lavaria.
  vec3 color = uTint.rgb * (uDark > 0.5 ? 0.85 + 1.05 * shine : 0.80 + 0.90 * shine) * mix(0.70, 1.0, coil);
  color += (uDark > 0.5 ? 0.20 : 0.06) * shine;
  c = mix(c, color, dyed(uTint.a) * (uDark > 0.5 ? 0.92 : 0.97));
  oColor = vec4(toScreen(c, gl_FragCoord.xy) * cover, cover);
}
"""

        /** Cavalete e pestana: uma barra do metal da placa, com um entalhe para cada corda. */
        const val BRIDGE_FRAGMENT = """
out vec4 oColor;
uniform sampler2D uBrushed;
uniform vec2 uSize;
uniform vec3 uStage;
uniform vec4 uLay;  // meio comprimento, distância entre cordas, 1 se deitadas, 1 na sombra
uniform float uDark, uSide;
void main() {
  vec2 px = vec2(gl_FragCoord.x, uSize.y - gl_FragCoord.y);
  vec2 at = (px - uStage.xy) / uStage.z;
  if (uLay.w > 0.5) at -= vec2(0.016, 0.034);
  at = unspun(at);
  vec2 p = uLay.z > 0.5 ? at : at.yx;  // ao longo das cordas, através delas
  p.x -= uSide * (uLay.x + 0.012);
  vec2 room = vec2(0.030, uLay.y * 6.25);
  vec2 q = abs(p) - room + 0.018;
  float d = length(max(q, 0.0)) + min(max(q.x, q.y), 0.0) - 0.018;
  float pixel = 1.0 / (uStage.z * length(uSpin));
  if (uLay.w > 0.5) {
    float a = (1.0 - smoothstep(-0.030, 0.022, d)) * (uDark > 0.5 ? 0.85 : 0.40);
    oColor = vec4(0.0, 0.0, 0.0, a);
    return;
  }
  float cover = 1.0 - smoothstep(-pixel, pixel, d);
  if (cover <= 0.0) discard;
  // Barra abaulada: a luz vem do alto à esquerda.
  vec2 lamp = unspun(vec2(-0.40, -0.62)) * length(uSpin);
  if (uLay.z < 0.5) lamp = lamp.yx;
  float dome = clamp(p.x / room.x, -1.0, 1.0);
  vec3 n = normalize(vec3(dome * 0.95, sign(p.y) * smoothstep(-0.018, 0.0, abs(p.y) - room.y) * 0.8, 0.85));
  float sun = max(dot(n, normalize(vec3(lamp, 0.675))), 0.0);
  float brushed = texture(uBrushed, gl_FragCoord.xy / uSize).r - 0.5;
  float base = uDark > 0.5 ? 0.050 : 0.52;
  float c = base * (0.35 + 0.95 * sun) * (1.0 + brushed * 0.5) + (uDark > 0.5 ? 0.16 : 0.40) * pow(sun, 22.0);
  // Entalhes.
  float slot = (fract(p.y / uLay.y) - 0.5) * uLay.y;
  if (abs(p.y) < uLay.y * 6.0) {
    float cut = abs(slot) - 0.0105;
    c *= mix(0.22, 1.0, smoothstep(-pixel, pixel * 2.0, cut));
    c += (uDark > 0.5 ? 0.05 : 0.20) * (1.0 - smoothstep(0.0, 0.004, abs(cut - 0.002))) * step(0.0, slot);
  }
  oColor = vec4(toScreen(vec3(0.97, 0.985, 1.0) * c, gl_FragCoord.xy) * cover, cover);
}
"""

        const val SIMULATE = """
// Montado na corda: lugar nela (0 a 1), desvio, 0, 0. Solto: x, y, altura, 1. | velocidade e idade
struct Grain { vec4 place; vec4 speed; };
layout(std430, binding = 0) buffer Grains { Grain grains[]; };
uniform int uFrame, uReset, uFirst, uCoveredCount;
uniform vec4 uCovered[${StageSettings.COVERS}];
uniform vec4 uWas;  // a corda no quadro anterior: meio comprimento, lugar entre as outras, 1 se deitada e a distância até a vizinha
uniform float uDt, uEnergy, uGap, uJolt, uCling;
uniform vec3 uTouch;

void main() {
  uint i = gl_GlobalInvocationID.x + uint(uFirst);
  uint s = pcg(i * 1973u + uint(uFrame) * 26699u);
  uint own = pcg(i * 7919u + 13u);
  float nature = rand(own), nature2 = rand(own), nature3 = rand(own);
  vec4 g = grains[i].place, v = grains[i].speed;
  if (uReset == 1) {
    bool lies = nature3 < mix(0.14, 0.05, uCling);
    float u = rand(s);
    // Um pouco de areia já caiu entre as cordas.
    float off = (rand(s) + rand(s) - 1.0) * uGap * mix(0.9, 0.35, uCling);
    g = lies ? vec4(lay(u, uLay.y + off), 0.0, 1.0) : vec4(u, rand(s) * 2.0 - 1.0, 0.0, 0.0);
    v = vec4(0.0);
  }
  if (g.w < 0.5) {
    float u = g.x, swing = swingAt(u);
    float grip = mix(0.006, 0.022, nature * nature);
    v.w += uDt * uEnergy;
    if (swing > grip) {
      float e = 0.002;
      float down = swingAt(u - e) - swingAt(u + e);
      float loose = sqrt(swing - grip);
      if (rand(s) < uDt * 45.0) {
        if (rand(s) < (0.10 + 0.5 * swing / uGap) * mix(1.0, 0.45, uCling)) {
          // Arremessado pela corda para um dos lados.
          float turn = rand(s) * 2.0 - 1.0, side = rand(s) < 0.5 ? -1.0 : 1.0;
          vec2 at = lay(u, uLay.y + held(u) + side * swing);
          float push = loose * (0.35 + 1.3 * rand(s) * rand(s));
          vec2 way = uLay.z > 0.5 ? vec2(turn * 0.45, side) : vec2(side, turn * 0.45);
          g = vec4(at, 0.02, 1.0);
          v = vec4(way * push * mix(1.0, 0.55, uCling), loose * (0.6 + 1.6 * rand(s)), 0.0);
        } else {
          // Os que ficam andam para onde a corda se mexe menos, e lá param.
          g.x += sign(down) * loose * (0.015 + 0.055 * rand(s));
        }
      }
    }
    if (g.w < 0.5 && (g.x < 0.004 || g.x > 0.996)) g.x = clamp(g.x, 0.004 + 0.02 * nature2, 0.996 - 0.02 * nature2);
  } else {
    if (uReset == 0 && uWas != vec4(uLay.xyz, uGap)) {
      vec2 at = uWas.z > 0.5 ? g.xy : g.yx;
      g.xy = lay((at.x / uWas.x + 1.0) * 0.5, uLay.y + (at.y - uWas.y) / uWas.w * uGap);
    }
    if (g.z > 0.0) {
      v.z -= 3.4 * uDt;
      v.xy *= exp(-uDt * 1.1);
    } else {
      v.xy *= exp(-uDt * 12.0);
      v.w += uDt * uEnergy;
      // O bumbo faz a mesa inteira saltar um pouco.
      if (uJolt > 0.55 && rand(s) < uDt * 26.0) v.z = uJolt * (0.10 + 0.45 * rand(s) * nature);
    }
    float away = (uLay.z > 0.5 ? g.y : g.x) - uLay.y;
    float home = -clamp(away * 14.0, -1.0, 1.0) * uCling * uDt * (g.z > 0.0 ? 1.0 : 3.0);
    v.xy += uLay.z > 0.5 ? vec2(0.0, home) : vec2(home, 0.0);
    vec2 d = g.xy - uTouch.xy;
    float near = exp(-dot(d, d) / 0.020) * uTouch.z;
    if (near > mix(0.02, 0.75, nature * nature2)) v.xy += normalize(d + 1e-4) * near * uDt * 16.0;
    for (int n = 0; n < uCoveredCount; ++n) {
      vec2 outward;
      float inside = buried(g.xy, uCovered[n], outward);
      if (inside > -0.02 - 0.10 * nature3 * nature3) v.xy += outward * (0.35 + 7.0 * max(inside, 0.0)) * uDt * 9.0;
    }
    g.xyz += v.xyz * uDt;
    if (g.z < 0.0) {
      g.z = 0.0;
      v.z = v.z < -0.25 ? -v.z * 0.25 : 0.0;
      v.xy *= 0.55;
    }
    // Só com som a areia da placa volta para a corda: no silêncio ela fica onde caiu.
    if (v.w > mix(0.8, 7.0, nature2) * mix(1.0, 0.22, uCling)) {
      g = vec4(rand(s), rand(s) * 2.0 - 1.0, 0.0, 0.0);
      v = vec4(0.0);
    }
  }
  grains[i].place = g;
  grains[i].speed = v;
}
"""

        const val GRAIN_VERTEX = """
layout(location = 0) in vec4 aPlace;
layout(location = 1) in vec4 aSpeed;
uniform vec2 uSize;
uniform vec3 uStage, uResting, uAwake;
uniform vec4 uSounding[12];  // cor e força de cada corda
uniform int uOwn, uFirst;
uniform float uTurn, uGrain, uDark, uEnergy, uHush, uLoose, uGap;
out vec3 vColor;
out float vAlpha;
void main() {
  uint s = pcg(uint(uFirst + gl_VertexID) * 9781u + 77u);
  float r1 = rand(s), r2 = rand(s), r3 = rand(s), r4 = rand(s);
  bool rides = aPlace.w < 0.5;
  bool low = !rides && aPlace.z < 0.10;
  // Os que estão no chão passam por baixo das cordas; os montados e os que voam, por cima.
  if ((uLoose > 0.5) != low) {
    gl_Position = vec4(2.0, 2.0, 0.0, 1.0);
    gl_PointSize = 1.0;
    return;
  }
  float size = uGrain * mix(0.72, 1.75, r1 * r1 * r1), up = rides ? 0.0 : aPlace.z;
  // No claro, a limalha solta entre as cordas é miúda, e com som metade dela some: ela não pode disputar com a nota.
  if (uDark < 0.5 && low) size *= 0.70 * (1.0 - 0.95 * uHush * step(0.5, fract(r4 * 13.0)));
  vec2 at = rides ? lay(aPlace.x, uLay.y + held(aPlace.x) + wave(aPlace.x, uTurn) + aPlace.y * uLay.w * 1.25) : aPlace.xy;
  vec2 px = uStage.xy + spun(at) * uStage.z;
  float stir = clamp(length(aSpeed.xy) * 1.6 + up * 5.0, 0.0, 1.0);
  float stretch = uDark > 0.5 ? mix(1.0, 1.4, r2) : mix(2.0, 4.8, r2 * r2);
  float angle = r3 * 6.2831853;
  if (rides && uDark < 0.5) {
    stretch = mix(1.6, 3.0, r2);
    angle = (uLay.z > 0.5 ? 0.0 : 1.5708) + atan(uSpin.y, uSpin.x) + (r3 - 0.5) * 1.8;
  }
  if (uShadow > 0.5) {
    px += vec2(0.35, 0.75) * uGrain * 0.55 + vec2(0.30, 0.62) * up * uStage.z * 0.42;
    size *= 1.0 + up * 3.0;
    vColor = vec3(0.0);
    vAlpha = (uDark > 0.5 ? 0.60 : 0.15) / (1.0 + up * 26.0);
  } else {
    px.y -= up * uStage.z * 0.34;
    float beside = (uLay.z > 0.5 ? at.y : at.x) / uGap + 5.5;
    vec4 tint = uSounding[rides ? uOwn : clamp(int(beside + 0.5), 0, 11)];
    // Entre duas cordas, o grão toma menos cor do que encostado em uma.
    if (!rides) tint.a *= 1.0 - 0.45 * smoothstep(0.20, 0.55, abs(fract(beside + 0.5) - 0.5));
    float heard = max(clamp(tint.a * 1.6, 0.0, 1.0), 0.75 * smoothstep(0.02, 0.16, tint.a));
    vec3 awake = mix(uAwake, tint.rgb, 0.92 * heard);
    vColor = mix(uResting, awake, max(uEnergy * max(stir, heard), uEnergy - uHush)) * mix(0.62, 1.16, r4);
    // Longe da nota, a areia fica em segundo plano: apagada no escuro e, no claro, sem o contraste do preto.
    float aside = uHush * (1.0 - heard) * (low ? 1.0 : 1.0 - 0.7 * stir);
    if (uDark > 0.5) vColor *= 1.0 - (low ? 0.80 : 0.70) * aside;
    else vColor = mix(vColor * (1.0 + 0.35 * uEnergy * heard), uResting * 1.9, (low ? 0.80 : 0.55) * aside);
    vAlpha = 1.0;
  }
  putGrain(px, uSize, size * (1.0 + up * 1.2), stretch, angle, r2 * 6.2831853);
}
"""
    }
}
