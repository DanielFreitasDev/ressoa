package app.ressoa.visual

import app.ressoa.engine.AudioEngine
import app.ressoa.theory.Role
import app.ressoa.visual.gl.Clearing
import app.ressoa.visual.gl.FullScreen
import app.ressoa.visual.gl.Gl
import app.ressoa.visual.gl.GlPlate
import app.ressoa.visual.gl.GlProgram
import app.ressoa.visual.gl.GlProgram.Companion.GROUP
import app.ressoa.visual.gl.Glsl
import app.ressoa.visual.gl.GrainArt
import app.ressoa.visual.gl.RenderTexture
import app.ressoa.visual.gl.floatBuffer
import app.ressoa.visual.gl.readGrains
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * Osciloscópio: um cordão de areia que a onda do áudio empurra sobre a placa.
 *
 * A forma do cordão são as amostras que o ouvido está escutando, travadas no começo de um ciclo ([WaveTrace]) para ficarem paradas.
 * Cada grão persegue o próprio lugar no cordão com a pressa que tem; quando a onda muda, os lentos ficam para trás. Por onde o cordão
 * passou sobra uma poeira rala, que some grão por grão. Das cristas saltam grãos que caem em volta, e onde a onda é íngreme o cordão
 * se desfia, soltando areia pela encosta. Em silêncio, tudo volta para a linha.
 */
class ScopeEffect : GlEffect {
    override val id = EffectId.SCOPE

    private lateinit var gl: Gl
    private lateinit var screen: FullScreen
    private lateinit var plate: GlPlate
    private lateinit var simulate: GlProgram
    private lateinit var grains: GlProgram
    private lateinit var ribbon: GlProgram
    private lateinit var fade: GlProgram
    private lateinit var dust: GlProgram
    private var wake: RenderTexture? = null
    private var grainBuffer = 0
    private var grainArray = 0
    private var looseArray = 0
    private var pathBuffer = 0
    private var stripBuffer = 0
    private val stripArrays = IntArray(THREADS)
    private var width = 0
    private var height = 0
    private var frameIndex = 0
    private var fresh = true

    private val space = StageSpace()
    private val trace = WaveTrace()
    private val music = MusicTrace(RAW)
    private val raw = FloatArray(RAW + 1)
    private val length = FloatArray(RAW + 1)
    private val path = floatBuffer(THREADS * POINTS * 4)
    private val strip = floatBuffer(THREADS * POINTS * 2 * 4)
    private val radius = FloatArray(THREADS)
    private val peak = FloatArray(THREADS)

    /** 0 com um traço só, 1 com esquerda e direita separadas; no meio, os dois se afastando. */
    private var apart = 0f
    private val drawns = Array(THREADS) { FloatArray(RAW + 1) }
    private val shown = Array(THREADS) { FloatArray(96) }
    private var lockHz = 60.0

    /** Lados em que os controles interrompem o cordão. */
    private var tiedLeft = false
    private var tiedRight = false
    private var span = 0.0
    private var energy = 0f
    private var drive = 0f
    private var quiet = 0f
    private val tint = NoteTint()
    private val tints = Array(THREADS * TINTS) { NoteTint() }
    private val shares = FloatArray(THREADS * TINTS) { 1f }
    private val notes = FloatArray(THREADS * TINTS * NoteTint.LAYERS * 4)
    private val dustNotes = FloatArray(NoteTint.LAYERS * 4)

    /** Quanto a areia que se desfia do cordão já andou, em voltas. */
    private var shed = 0f

    /** A área livre do último quadro: se ela muda em silêncio, a areia ainda precisa de um instante para ir atrás da linha. */
    private val layout = FloatArray(4)

    override val resting: Boolean get() = !fresh && quiet > SETTLED

    override fun create(gl: Gl) {
        this.gl = gl
        screen = FullScreen(gl)
        plate = GlPlate(gl, screen)
        simulate = GlProgram.compute(gl, Glsl.RANDOM + Glsl.PAIR + GrainArt.BURIED + SIMULATE)
        val vertex = Glsl.RANDOM + Glsl.PAIR + GrainArt.PUT + NOTES + NoteTint.SHADER + GRAIN_VERTEX
        grains = GlProgram.draw(gl, vertex, Glsl.OUTPUT + GrainArt.FRAGMENT)
        ribbon = GlProgram.draw(gl, RIBBON_VERTEX, RIBBON_FRAGMENT)
        fade = GlProgram.draw(gl, FullScreen.VERTEX, FADE_FRAGMENT)
        dust = GlProgram.draw(gl, FullScreen.VERTEX, Glsl.RANDOM + Glsl.OUTPUT + DUST_NOTES + NoteTint.SHADER + DUST_CLEAR + DUST_FRAGMENT)

        grainBuffer = gl.genBuffer()
        gl.bindBuffer(Gl.SHADER_STORAGE_BUFFER, grainBuffer)
        gl.bufferData(Gl.SHADER_STORAGE_BUFFER, GRAINS * GRAIN_BYTES, Gl.DYNAMIC_COPY)
        pathBuffer = gl.genBuffer()
        gl.bindBuffer(Gl.SHADER_STORAGE_BUFFER, pathBuffer)
        gl.bufferData(Gl.SHADER_STORAGE_BUFFER, THREADS * POINTS * 16, Gl.DYNAMIC_DRAW)
        grainArray = gl.genVertexArray()
        gl.readGrains(grainArray, grainBuffer, GRAIN_BYTES / 16)
        looseArray = gl.genVertexArray()
        gl.readGrains(looseArray, grainBuffer, GRAIN_BYTES / 16, first = CORD)
        stripBuffer = gl.genBuffer()
        gl.bindBuffer(Gl.ARRAY_BUFFER, stripBuffer)
        gl.bufferData(Gl.ARRAY_BUFFER, THREADS * POINTS * 2 * 16, Gl.DYNAMIC_DRAW)
        for (t in stripArrays.indices) {
            stripArrays[t] = gl.genVertexArray()
            gl.readGrains(stripArrays[t], stripBuffer, 1, first = t * POINTS * 2)
        }
    }

    override fun resize(width: Int, height: Int) {
        if (width == this.width && height == this.height) return
        this.width = width
        this.height = height
        wake?.delete()
        wake = RenderTexture(gl, width / 2, height / 2, Gl.R16F)
        fresh = true
    }

    override fun draw(frame: SoundFrame, settings: StageSettings, framebuffer: Int) {
        val dt = settings.pace(frame)
        space.fit(settings, width, height, bleeds = false)
        trace.push(frame)
        music.update(frame, trace, dt)
        follow(frame, settings, dt)
        layCord(frame, settings, dt)
        if (fresh) {
            step(settings, dt, reset = true)
            fresh = false
        }
        step(settings, dt, reset = false)
        gl.memoryBarrier(Gl.VERTEX_ATTRIB_ARRAY_BARRIER_BIT)
        dragWake(settings, dt)

        plate.draw(settings, space, tint.color, drive * 0.8f, framebuffer)
        gl.enable(Gl.BLEND)
        gl.blendFunc(Gl.ONE, Gl.ONE_MINUS_SRC_ALPHA)
        drawDust(settings)
        drawGrains(settings)
        gl.disable(Gl.BLEND)
    }

    private fun follow(frame: SoundFrame, settings: StageSettings, dt: Float) {
        val loud = frame.level > 0.01f
        energy += ((if (loud) 1f else 0f) - energy) * (1f - exp(-dt / if (loud) 0.18f else 0.9f))
        val push = frame.level.pow(0.5f) * if (music.lead.active) 0.65f + 0.6f * frame.beat else 1f
        drive += (push - drive) * (1f - exp(-dt / 0.10f))
        // No drop o cordão estala e joga areia para os dois lados.
        if (music.lead.sinceDrop < 0.15f && frame.score?.hasKicks == true) drive = SLAM
        quiet = if (loud || settings.touchForce > 0f) 0f else quiet + dt
        if (moved()) quiet = min(quiet, SETTLED - 2f)
        shed = (shed + dt * (0.35f + 0.75f * drive)) % 1024f
        // Com a música inteira, um traço só, do tamanho da área livre: dois teriam metade cada um e diriam quase o mesmo.
        val split = !music.lead.active && (frame.voiceCount > 1 && loud && trace.isStereo() || apart > 0.02f && loud && trace.isStereo())
        apart += ((if (split) 1f else 0f) - apart) * (1f - exp(-dt / 0.22f))
        if (!loud) return

        // Ruído não tem altura, e por isso não tem cor.
        val wanted = when {
            music.lead.active && music.lead.hz > 0 -> settings.theme.note(music.lead.midi)
            isNoise(frame) -> settings.theme.grainColor
            else -> settings.theme.note(frame.leadMidi)
        }
        val pace = if (music.lead.active && music.lead.sinceDrop < 0.3f) NoteTint.SLAM else NoteTint.CHANGE
        tint.follow(wanted, dt, pace)
        if (music.lead.active) {
            // A cor é a da onda que se vê, e não a de tudo que soa junto.
            for (i in tints.indices) setTint(i, wanted, 1f, dt, pace)
        } else {
            for (t in 0 until THREADS) shareColors(frame, settings, t, wanted, dt)
        }
    }

    private fun moved(): Boolean {
        val now = floatArrayOf(space.left, space.top, space.right, space.bottom)
        if (now.contentEquals(layout)) return false
        now.copyInto(layout)
        return true
    }

    /** Os grãos se dividem entre as cores das ondas daquele lado, na proporção do volume: dá para ver quantas são. */
    private fun shareColors(frame: SoundFrame, settings: StageSettings, thread: Int, main: LinearColor, dt: Float) {
        val side = if (apart > 0.02f) thread else 2
        var total = 0f
        var n = 0
        for (i in 0 until frame.voiceCount) {
            val level = heardOn(frame.voices[i], side)
            if (n >= TINTS || level <= 0.03f) continue
            total += level
            n++
        }
        val first = thread * TINTS
        var share = 0f
        var k = 0
        for (i in 0 until frame.voiceCount) {
            val v = frame.voices[i]
            val level = heardOn(v, side)
            if (k >= TINTS || level <= 0.03f) continue
            share += level / total
            val own = if (v.noise > 0.5f) settings.theme.grainColor else settings.theme.frequency(v.hz)
            setTint(first + k++, own, share, dt, NoteTint.CHANGE)
        }
        while (k < TINTS) setTint(first + k++, main, 1f, dt, NoteTint.CHANGE)
    }

    private fun setTint(i: Int, c: LinearColor, share: Float, dt: Float, pace: Float) {
        tints[i].follow(c, dt, pace)
        tints[i].put(notes, i)
        shares[i] = share
    }

    /** Frequência que trava o traço: a mais grave entre as fortes daquele lado, porque o ciclo dela contém os das outras. */
    private fun lockFrequency(frame: SoundFrame, side: Int): Double {
        var loudest = 0f
        for (i in 0 until frame.voiceCount) loudest = max(loudest, weight(frame.voices[i], side))
        if (loudest < 0.004f) return lockHz
        var hz = Double.MAX_VALUE
        for (i in 0 until frame.voiceCount) {
            val v = frame.voices[i]
            if (weight(v, side) >= loudest * 0.35f) hz = min(hz, v.hz)
        }
        return hz
    }

    private fun weight(v: SoundVoice, side: Int): Float {
        if (v.noise > 0.5f || v.role == Role.DRUMS) return 0f
        return heardOn(v, side)
    }

    /** Volume da voz no lado 0 (esquerdo), 1 (direito) ou nos dois juntos. */
    private fun heardOn(v: SoundVoice, side: Int): Float = v.level * when (side) {
        0 -> min(1f, 1f - v.pan)
        1 -> min(1f, 1f + v.pan)
        else -> 1f
    }

    private fun isNoise(frame: SoundFrame): Boolean {
        var noise = 0f
        var tone = 0f
        for (i in 0 until frame.voiceCount) {
            val v = frame.voices[i]
            if (v.noise > 0.5f) noise += v.level else tone += v.level
        }
        return noise > tone
    }

    /** Calcula por onde passa cada cordão, em pontos à mesma distância uns dos outros ao longo dele. */
    private fun layCord(frame: SoundFrame, settings: StageSettings, dt: Float) {
        path.clear()
        strip.clear()
        val split = apart > 0.02f
        tiedLeft = blocked(settings, left = true)
        tiedRight = blocked(settings, left = false)
        val x0 = if (tiedLeft) space.x(space.left) + 0.06f else space.x(0f) - 0.03f
        val x1 = if (tiedRight) space.x(space.right) - 0.06f else space.x(width.toFloat()) + 0.03f
        val room = (space.bottom - space.top) / 2f / space.unit
        if (music.lead.active) {
            layMusic(settings, x0, x1, room)
            send()
            return
        }
        val noisy = isNoise(frame)
        val morph = 1f - exp(-dt / 0.030f)
        for (t in 0 until THREADS) {
            val wave = if (t == 0) trace.left else trace.right
            val hz = lockFrequency(frame, if (split) t else 2)
            if (t == 0) lockHz = hz
            span = if (noisy) AudioEngine.SAMPLE_RATE * 0.012 else min(AudioEngine.SAMPLE_RATE * MusicTrace.cycles(hz) / hz, LONGEST)
            val start = if (noisy) {
                trace.end - span - 16
            } else {
                trace.steady(wave, trace.cycleStart(wave, hz, span + 14), hz, span, shown[t])
            }
            val step = span / RAW
            var top = 0f
            val drawn = drawns[t]
            for (i in 0..RAW) {
                // Quando o trecho muda, a onda passa de um desenho ao outro em vez de saltar.
                drawn[i] += (trace.at(wave, start + i * step, step) - drawn[i]) * morph
                raw[i] = drawn[i]
                top = max(top, abs(raw[i]))
            }
            peak[t] = if (top > peak[t]) top else max(top, peak[t] * exp(-dt / 0.35f))
            // O volume comprime: baixinho ainda aparece, e o mais alto cabe na tela.
            val fit = room * (0.74f - 0.36f * apart) * peak[t].coerceIn(0f, 1f).pow(0.5f)
            val gain = if (peak[t] > 1e-4f) fit / peak[t] else 0f
            val middle = apart * room * if (t == 0) -0.44f else 0.44f
            place(t, x0, x1, middle, gain, max(fit, 1e-3f), settings)
        }
        send()
    }

    private fun layMusic(settings: StageSettings, x0: Float, x1: Float, room: Float) {
        if (music.lead.hz > 0) lockHz = music.lead.hz
        music.heights.copyInto(raw)
        val fit = room * 0.94f
        for (t in 0 until THREADS) {
            // Os dois cordões, se vinham separados da Frequência, se juntam neste.
            raw.copyInto(drawns[t])
            place(t, x0, x1, apart * room * if (t == 0) -0.44f else 0.44f, fit, fit, settings)
        }
    }

    private fun send() {
        path.flip()
        strip.flip()
        gl.bindBuffer(Gl.SHADER_STORAGE_BUFFER, pathBuffer)
        gl.bufferSubData(Gl.SHADER_STORAGE_BUFFER, 0, path)
        gl.bindBuffer(Gl.ARRAY_BUFFER, stripBuffer)
        gl.bufferSubData(Gl.ARRAY_BUFFER, 0, strip)
    }

    /** O cordão atravessa a tela, menos quando os controles ocupam aquele lado (deitado). */
    private fun blocked(settings: StageSettings, left: Boolean): Boolean {
        for (i in 0 until settings.coveredCount) {
            val c = settings.covered[i]
            if (c[1] > space.centerY || c[3] < space.centerY) continue
            if (left && c[0] <= 2f || !left && c[2] >= width - 2f) return true
        }
        return false
    }

    private fun place(thread: Int, x0: Float, x1: Float, middle: Float, gain: Float, fit: Float, settings: StageSettings) {
        val dx = (x1 - x0) / RAW
        if (tiedLeft || tiedRight) for (i in 0..RAW) raw[i] *= 0.55f + 0.45f * slack(i * dx, x1 - x0, 0.34f)
        length[0] = 0f
        for (i in 1..RAW) length[i] = length[i - 1] + hypot(dx, (raw[i] - raw[i - 1]) * gain)
        val total = length[RAW]
        // A areia é sempre a mesma: quanto mais comprido o cordão, mais fino ele fica.
        val share = if (apart > 0.02f) 0.5f else 1f
        val grain = grainSize(settings)
        val thick = CORD * share * grain * grain * 3.8f / (total * space.unit * 2f * 2.3f)
        radius[thread] = thick.coerceIn(settings.density * 1.9f, settings.density * 4.6f) / space.unit
        var i = 0
        for (k in 0 until POINTS) {
            val at = total * k / (POINTS - 1)
            while (i < RAW - 1 && length[i + 1] < at) i++
            val f = ((at - length[i]) / max(1e-6f, length[i + 1] - length[i])).coerceIn(0f, 1f)
            val v = raw[i] + (raw[i + 1] - raw[i]) * f
            path.put(x0 + (i + f) * dx).put(middle - v * gain).put((v * gain / fit).coerceIn(-1f, 1f)).put(radius[thread])
        }
        // A fita é o mesmo caminho com dois lados, para a sombra e o rastro.
        val base = thread * POINTS * 4
        for (k in 0 until POINTS) {
            val a = base + max(0, k - 1) * 4
            val b = base + min(POINTS - 1, k + 1) * 4
            val tx = path.get(b) - path.get(a)
            val ty = path.get(b + 1) - path.get(a + 1)
            val l = max(1e-6f, hypot(tx, ty))
            for (side in -1..1 step 2) {
                strip.put(path.get(base + k * 4)).put(path.get(base + k * 4 + 1)).put(-ty / l * side).put(tx / l * side)
            }
        }
    }

    /** Perto dos controles a onda baixa um pouco; ali o próprio cordão se desmancha em grãos, em vez de acabar em um corte. */
    private fun slack(at: Float, whole: Float, reach: Float): Float {
        val near = min(if (tiedLeft) at else reach, if (tiedRight) whole - at else reach)
        val t = (near / reach).coerceIn(0f, 1f)
        return t * t * (3f - 2f * t)
    }

    private fun grainSize(s: StageSettings) = s.density * if (s.theme.isDark) 0.52f else 0.38f

    private fun step(s: StageSettings, dt: Float, reset: Boolean) {
        frameIndex++
        simulate.use()
        simulate.set("uFrame", frameIndex)
        simulate.set("uReset", if (reset) 1 else 0)
        simulate.set("uDt", dt)
        simulate.set("uDrive", drive * if (s.reduced) 0.35f else 1f)
        simulate.set("uEnergy", energy)
        simulate.set("uThreads", if (apart > 0.02f) 2 else 1)
        simulate.set("uCalm", if (quiet > 0.2f) 1 else 0)
        simulate.set("uShed", shed)
        simulate.set("uDark", if (s.theme.isDark) 1f else 0f)
        val far = 1e3f
        simulate.set("uEnds", if (tiedLeft) space.x(space.left) + 0.03f else -far, if (tiedRight) space.x(space.right) - 0.03f else far)
        simulate.set("uTurns", (ln(lockHz / 25.0) / ln(640.0)).toFloat().coerceIn(0f, 1f))
        simulate.set("uMin", space.x(0f), space.y(0f))
        simulate.set("uMax", space.x(width.toFloat()), space.y(height.toFloat()))
        simulate.set("uCoveredCount", space.coveredCount)
        simulate.set4("uCovered", StageSettings.COVERS, space.covered)
        simulate.set("uTouch", space.x(s.touchX), space.y(s.touchY), s.touchForce)
        gl.bindBufferBase(Gl.SHADER_STORAGE_BUFFER, 0, grainBuffer)
        gl.bindBufferBase(Gl.SHADER_STORAGE_BUFFER, 1, pathBuffer)
        gl.dispatchCompute(GRAINS / GROUP, 1, 1)
        gl.memoryBarrier(Gl.SHADER_STORAGE_BARRIER_BIT)
    }

    private fun setStage(p: GlProgram) {
        p.set("uSize", width.toFloat(), height.toFloat())
        p.set("uStage", space.centerX, space.centerY, space.unit)
    }

    private fun drawThreads() {
        for (t in 0 until if (apart > 0.02f) 2 else 1) {
            gl.bindVertexArray(stripArrays[t])
            gl.drawArrays(Gl.TRIANGLE_STRIP, POINTS * 2)
        }
        gl.bindVertexArray(0)
    }

    private fun dragWake(s: StageSettings, dt: Float) {
        val w = wake ?: return
        w.bind()
        gl.enable(Gl.BLEND)
        gl.disable(Gl.DEPTH_TEST)
        gl.blendFunc(Gl.ZERO, Gl.SRC_ALPHA)
        fade.use()
        fade.set("uKeep", exp(-dt / if (quiet > 0.2f) 0.22f else 0.55f))
        screen.draw()
        gl.blendFunc(Gl.ONE, Gl.ONE)
        gl.blendEquation(Gl.MAX)
        ribbon.use()
        setStage(ribbon)
        ribbon.set("uReach", max(radius[0] * space.unit * 1.7f, 3f * s.density))
        ribbon.set("uColor", 1f, 0f, 0f, 1f)
        drawThreads()
        gl.blendEquation(Gl.FUNC_ADD)
        gl.disable(Gl.BLEND)
    }

    private fun drawDust(s: StageSettings) {
        dust.use()
        gl.activeTexture(Gl.TEXTURE0)
        gl.bindTexture(Gl.TEXTURE_2D, wake!!.texture)
        dust.set("uWake", 0)
        setStage(dust)
        dust.set("uCoveredCount", space.coveredCount)
        dust.set4("uCovered", StageSettings.COVERS, space.covered)
        dust.set("uDensity", s.density)
        dust.set("uDark", if (s.theme.isDark) 1f else 0f)
        dust.set("uResting", s.theme.grainRestingColor)
        tint.put(dustNotes, 0)
        dust.set4("uNotes", NoteTint.LAYERS, dustNotes)
        dust.set("uEnergy", energy)
        screen.draw()
    }

    private fun drawGrains(s: StageSettings) {
        grains.use()
        setStage(grains)
        grains.set("uGrain", grainSize(s))
        grains.set("uDark", if (s.theme.isDark) 1f else 0f)
        grains.set("uResting", s.theme.grainRestingColor)
        grains.set("uAwake", s.theme.grainColor)
        grains.set4("uNotes", THREADS * TINTS * NoteTint.LAYERS, notes)
        grains.set4("uShares", THREADS, shares)
        grains.set("uThreads", if (apart > 0.02f) THREADS else 1)
        grains.set("uEnergy", energy)
        // A limalha pesa mais no claro do que a areia no escuro: com metade dos grãos soltos, os dois temas dizem o mesmo.
        val loose = ((GRAINS - CORD) * max(0.35f, s.quality) * if (s.theme.isDark) 1f else 0.5f).toInt()
        grains.set("uShadow", 1f)
        // Vibrando, o cordão descola da placa: a sombra se afasta e amacia. Cada grão faz a sua, e por isso ela nunca se solta dele.
        val lift = min(drive, 1f) * if (s.reduced) 0.4f else 1f
        val r = radius[0] * space.unit
        grains.set("uShift", r * (0.40f + 0.8f * lift), r * (0.85f + 1.8f * lift))
        grains.set("uBlot", 2.4f + 1.2f * lift, (if (s.theme.isDark) 0.34f else 0.11f) / (1f + 0.8f * lift))
        drawGrains(grainArray, 0, (CORD * 0.5f * max(0.5f, s.quality)).toInt())
        drawGrains(looseArray, CORD, loose)
        grains.set("uShadow", 0f)
        drawGrains(grainArray, 0, CORD + loose)
        gl.bindVertexArray(0)
    }

    private fun drawGrains(array: Int, first: Int, count: Int) {
        grains.set("uFirst", first)
        gl.bindVertexArray(array)
        gl.drawArrays(Gl.POINTS, count)
    }

    override fun destroy() {
        listOf(simulate, grains, ribbon, fade, dust).forEach { it.delete() }
        plate.delete()
        screen.delete()
        wake?.delete()
        gl.deleteBuffer(grainBuffer)
        gl.deleteBuffer(pathBuffer)
        gl.deleteBuffer(stripBuffer)
        gl.deleteVertexArray(grainArray)
        gl.deleteVertexArray(looseArray)
        stripArrays.forEach(gl::deleteVertexArray)
    }

    private companion object {
        const val THREADS = 2
        const val TINTS = 4
        const val RAW = 1024
        const val POINTS = 512
        const val LONGEST = 14_000.0

        /** Força do cordão no instante do drop; o volume mais alto dá 1,25. */
        const val SLAM = 1.8f
        const val GRAIN_BYTES = 32

        /** Os primeiros formam o cordão; os outros são a poeira, que sai dele e volta. */
        const val CORD = 45_056
        const val GRAINS = CORD + 16_384

        /** Segundos de silêncio até a poeira toda voltar para a linha. */
        const val SETTLED = 4f
        const val NOTES = "uniform vec4 uNotes[32];\n"
        const val DUST_NOTES = "uniform vec4 uNotes[4];\n"

        const val SIMULATE = """
struct Grain { vec4 place; vec4 speed; };  // x, y, altura, luz e ângulo empacotados | vx, vy, vz, idade (negativa: no cordão)
layout(std430, binding = 0) buffer Grains { Grain grains[]; };
layout(std430, binding = 1) readonly buffer Path { vec4 path[]; };  // x, y, desvio de -1 a 1, raio do cordão
uniform int uFrame, uReset, uCoveredCount, uThreads, uCalm;
uniform float uDt, uDrive, uEnergy, uTurns, uShed, uDark;
uniform vec2 uMin, uMax, uEnds;  // uEnds: onde o cordão precisa ter acabado, dos dois lados
uniform vec4 uCovered[${StageSettings.COVERS}];
uniform vec3 uTouch;
const int POINTS = 512;
const uint CORD = 45056u;
const float LOOSENS = 0.62;  // a que distância do fim o cordão começa a se desmanchar

vec4 cord(int thread, float along, out vec2 way) {
  float at = along * float(POINTS - 1);
  int k = min(int(at), POINTS - 2);
  vec4 p0 = path[thread * POINTS + k], p1 = path[thread * POINTS + k + 1];
  way = normalize(p1.xy - p0.xy + vec2(1e-6, 0.0));
  return mix(p0, p1, at - float(k));
}

void main() {
  uint i = gl_GlobalInvocationID.x;
  uint s = pcg(i * 1973u + uint(uFrame) * 26699u);
  uint own = pcg(i * 7919u + 13u);
  float along = rand(own), haste = rand(own), a = rand(own), b = rand(own), c = rand(own), e = rand(own);
  float bell = strays(rand(own)) * cos(6.2831853 * rand(own)), aside = rand(own) - 0.5;
  int thread = int(i % uint(uThreads));
  bool loose = i >= CORD;

  vec2 way;
  vec4 p = cord(thread, along, way);
  // Onde os controles começam sobram cada vez menos grãos no cordão; os outros ficam onde ele está inteiro.
  float whole = 1.0;
  bool moved = false;
  for (int n = 0; n < 4; ++n) {
    whole = clamp(min(p.x - uEnds.x, uEnds.y - p.x) / LOOSENS, 0.0, 1.0);
    if (rand(own) < whole * 1.4) break;
    moved = true;
    along = rand(own);
    p = cord(thread, along, way);
  }
  vec2 side = vec2(-way.y, way.x);
  float off = a + b - 1.0;  // mais grãos no meio do cordão que nas beiras
  float steep = smoothstep(0.50, 0.97, abs(way.y));
  vec2 home = p.xy + side * off * p.w * mix(1.30, 0.85, steep);
  float frayed = 1.0 - whole;
  frayed *= frayed * step(e, 0.75);
  home += vec2(aside, bell * 0.5) * frayed * 0.34;
  // Quem passaria do fim volta para dentro: parados nele, os grãos desenhariam uma linha em pé.
  home.x = uEnds.y - abs(uEnds.y - (uEnds.x + abs(home.x - uEnds.x)));

  // Na encosta a onda corre, e uma parte do cordão não acompanha: ela verte pela placa, abrindo, e some no caminho.
  float shed = 0.0;
  if (!loose && c < 0.42 && uCalm == 0) {
    shed = fract(e * 13.0 + uShed * mix(0.55, 1.25, haste));
    float go = (0.12 + 0.88 * steep) * (0.55 + 0.55 * min(uDrive, 1.2)) * mix(0.05, 0.75, a * a);
    home += side * off * shed * go * 0.45 + vec2(0.0, (0.25 * shed + 0.75 * shed * shed) * go);
  }
  // O dedo empurra o cordão para o lado, como empurraria um fio de areia de verdade.
  vec2 finger = home - uTouch.xy;
  float near = exp(-dot(finger, finger) / 0.030) * uTouch.z;
  home += normalize(finger + 1e-4) * near * 0.16;

  // Em silêncio, uma parte da poeira descansa em volta da linha: a placa de quem usa nunca está limpa.
  bool around = loose && c < 0.34;
  vec2 rest = around ? home + side * bell * mix(0.022, 0.085, haste * haste) : home;

  // Assentada, ela já está a ponto de encolher: quando o som volta, a linha antiga some logo.
  float settled = mix(0.5, 2.6, c) * 0.6;

  vec4 g = grains[i].place, v = grains[i].speed;
  if (uReset == 1) {
    g.xyz = vec3(rest, 0.0);
    v = vec4(0.0, 0.0, 0.0, around ? settled : -1.0);
  }

  float shade = 0.0, lean = 0.0;
  if (!loose || v.w < 0.0) {
    vec2 before = g.xy;
    // No estalo do drop até o grão mais lento acompanha: atrasado, ele achataria a onda na hora em que ela é maior.
    float chase = mix(16.0, 85.0, haste) * (1.0 + 6.0 * clamp(uDrive - 1.3, 0.0, 0.5));
    // Quem chegou ao fim da encosta, ou trocou a ponta por outro lugar, recomeça no cordão sem atravessar a placa. Os outros só
    // escorregam por ele quando a onda muda, e recomeçar abriria falhas no meio; no drop é melhor saltar do que se arrastar.
    bool again = -1.0 - v.w > shed + 0.4 || abs(home.x - g.x) > (moved || whole < 1.0 || uDrive > 1.35 ? 0.22 : 0.90);
    g.xy = again ? home : g.xy + (home - g.xy) * (1.0 - exp(-uDt * chase));
    g.z = 0.0;
    v.xy = again ? vec2(0.0) : (g.xy - before) / uDt;
    v.w = -1.0 - shed;
    shade = dot(side, normalize(vec2(-0.42, -0.72))) * off * 1.5;
    lean = heading(way) / 3.14159265;
    if (loose && uCalm == 0) {
      // Nas cristas o cordão freia e volta: é ali que ele arremessa os grãos.
      float crest = p.z * p.z;
      float chance = (0.05 + 1.5 * crest) * uDrive * uDt * 1.5;
      if (rand(s) < chance) {
        float outward = -sign(p.z) * (rand(s) < 0.8 ? 1.0 : -1.0);
        float turn = (rand(s) - 0.5) * 2.4;
        float push = uDrive * (0.12 + 0.95 * rand(s) * rand(s)) * mix(1.0, 0.45, uTurns);
        v = vec4(sin(turn) * push, outward * cos(turn) * push, (0.25 + 0.75 * rand(s)) * uDrive * mix(0.9, 0.5, uTurns), 0.0);
        g.z = 0.001;
      }
    } else if (around && uCalm == 1) {
      v.w = settled;
    }
  } else {
    if (g.z > 0.0) {
      v.z -= 4.6 * uDt;
      v.xy *= exp(-uDt * 1.3);
    } else {
      v.xy *= exp(-uDt * 14.0);
      v.w += uDt * (uDark > 0.5 ? 1.0 : 1.6);
    }
    for (int n = 0; n < uCoveredCount; ++n) {
      vec2 outward;
      float inside = buried(g.xy, uCovered[n], outward);
      if (inside > -0.02) v.xy += outward * (0.35 + 7.0 * max(inside, 0.0)) * uDt * 9.0;
      // Perto dos controles o grão some mais cedo, cada um na sua distância: parados na divisa, eles a desenhariam. Embaixo de um
      // texto que acabou de chegar, some logo.
      if (inside > -0.20 * a * a - 0.01) v.w += uDt * (7.0 + 60.0 * max(inside, 0.0));
    }
    vec2 d = g.xy - uTouch.xy;
    // Cada grão tem o seu atrito: a clareira aberta pelo dedo fica com a borda solta, e não recortada.
    float force = exp(-dot(d, d) / 0.020) * uTouch.z;
    if (force > mix(0.02, 0.75, a * b)) v.xy += normalize(d + 1e-4) * force * uDt * 16.0;
    g.xyz += v.xyz * uDt;
    if (g.z < 0.0) {
      g.z = 0.0;
      v.z = v.z < -0.25 ? -v.z * 0.28 : 0.0;
      v.xy *= 0.6;
    }
    bool gone = any(lessThan(g.xy, uMin)) || any(greaterThan(g.xy, uMax));
    if (uCalm == 1) {
      // O som acabou: cada grão desliza de volta para a linha na sua pressa, e em um segundo a onda antiga sumiu.
      g.xy += (rest - g.xy) * (1.0 - exp(-uDt * mix(4.4, 10.0, haste)));
      v.w = max(min(v.w, settled), v.w - uDt * 3.0);
      if (gone || !around && distance(g.xy, rest) < 0.006) {
        g.xy = rest;
        v = vec4(0.0, 0.0, 0.0, around ? settled : -1.0);
      }
    } else if (gone || v.w > mix(0.5, 2.6, c)) {
      v = vec4(0.0, 0.0, 0.0, -1.0);
      g.xy = home;
    }
  }
  g.w = pair(vec2(clamp(shade, -1.0, 1.0), lean));
  grains[i].place = g;
  grains[i].speed = v;
}
"""

        const val GRAIN_VERTEX = """
layout(location = 0) in vec4 aPlace;
layout(location = 1) in vec4 aSpeed;
uniform vec2 uSize;
uniform vec3 uStage, uResting, uAwake;
uniform vec4 uShares[2];  // um por cordão: a soma das partes de cada onda até ela
uniform int uThreads, uFirst;
uniform float uGrain, uDark, uEnergy;
uniform vec2 uShift, uBlot;  // para onde cai a sombra do cordão; tamanho e força da mancha de cada grão dele
out vec3 vColor;
out float vAlpha;

void main() {
  vec2 look = unpair(aPlace.w);
  int grain = uFirst + gl_VertexID;
  uint s = pcg(uint(grain) * 9781u + 77u);
  float r1 = rand(s), r2 = rand(s), r3 = rand(s), r4 = rand(s), r5 = rand(s);
  bool rides = aSpeed.w < 0.0;
  float up = aPlace.z;
  float size = uGrain * mix(0.72, 1.70, r1 * r1 * r1) * (1.0 + up * 1.5);
  // A poeira velha encolhe antes de voltar para o cordão.
  uint own = pcg(uint(grain) * 7919u + 13u);
  rand(own); rand(own); rand(own); rand(own);
  float life = mix(0.5, 2.6, rand(own));
  float left = 1.0 - (rides ? smoothstep(0.35, 1.0, -1.0 - aSpeed.w) : smoothstep(life * 0.6, life, aSpeed.w));
  size *= left;
  vec2 px = uStage.xy + aPlace.xy * uStage.z;
  float stretch = uDark > 0.5 ? mix(1.0, 1.4, r2) : mix(2.2, 5.0, r2 * r2);
  float angle = r3 * 6.2831853;
  float stir = clamp(length(aSpeed.xy) * 1.4 + up * 6.0, 0.0, 1.0);
  if (rides && uDark < 0.5) angle = look.y * 3.14159265 + (r3 - 0.5) * 1.3;

  if (uShadow > 0.5) {
    px += vec2(0.35, 0.75) * uGrain * 0.55 + vec2(0.30, 0.62) * up * uStage.z * 0.42;
    size *= 1.0 + up * 3.0;
    vColor = vec3(0.0);
    vAlpha = (uDark > 0.5 ? 0.60 : 0.12) * left / (1.0 + up * 26.0);
    if (rides) {
      px += uShift;
      size = uGrain * uBlot.x;
      stretch = 1.0;
      // Longe do cordão o grão já caiu na placa, e a sombra some com ele.
      vAlpha = uBlot.y * left * (2.0 + aSpeed.w) * (2.0 + aSpeed.w);
    }
  } else {
    px.y -= up * uStage.z * 0.34;
    int thread = grain % uThreads;
    vec4 upTo = uShares[thread];
    int wave = r5 < upTo.x ? 0 : r5 < upTo.y ? 1 : r5 < upTo.z ? 2 : 3;
    vec3 tint = noteOf(thread * 4 + wave, turnAt(px.x / uSize.x, rand(s)));
    // No claro o grão solto não tem o brilho que o separa da placa: ele leva a cor da nota inteira, ou pareceria sujeira.
    vec3 awake = mix(uAwake, tint, uDark > 0.5 || rides ? 0.66 + 0.30 * stir : 0.96);
    float ridge = rides ? max(0.30, 1.0 + look.x * (uDark > 0.5 ? 0.75 : 0.55)) : 1.0;
    vColor = mix(uResting, awake, uEnergy * (uDark > 0.5 || rides ? 0.78 + 0.22 * stir : 1.0)) * mix(0.66, 1.16, r4) * ridge;
    vAlpha = 1.0;
  }
  putGrain(px, uSize, size, stretch, angle, r2 * 6.2831853);
}
"""

        const val RIBBON_VERTEX = """
layout(location = 0) in vec4 aPath;  // x, y, para que lado
uniform vec2 uSize;
uniform vec3 uStage;
uniform float uReach;
out float vSide;
void main() {
  vec2 px = uStage.xy + aPath.xy * uStage.z + aPath.zw * uReach;
  vSide = (gl_VertexID & 1) == 0 ? -1.0 : 1.0;
  gl_Position = vec4(px.x / uSize.x * 2.0 - 1.0, 1.0 - px.y / uSize.y * 2.0, 0.0, 1.0);
}
"""

        const val RIBBON_FRAGMENT = """
in float vSide;
out vec4 oColor;
uniform vec4 uColor;
void main() {
  float a = 1.0 - smoothstep(0.25, 1.0, abs(vSide));
  oColor = vec4(uColor.rgb * a, uColor.a * a);
}
"""

        const val FADE_FRAGMENT = """
out vec4 oColor;
uniform float uKeep;
void main() { oColor = vec4(0.0, 0.0, 0.0, uKeep); }
"""

        const val DUST_CLEAR = GrainArt.BURIED + Clearing.GLSL

        /** O rastro: cada ponto da placa tem um grão com o próprio limite, e só aparece enquanto o rastro ali passa dele. */
        const val DUST_FRAGMENT = """
in vec2 vUv;
out vec4 oColor;
uniform highp sampler2D uWake;
uniform vec2 uSize;
uniform vec3 uResting, uStage;
uniform float uDensity, uDark, uEnergy;
void main() {
  vec2 q = vec2(vUv.x, 1.0 - vUv.y) * uSize / (uDensity * 1.5);
  if (texture(uWake, vUv).r < 0.02) discard;
  vec2 first = floor(q - 0.5);
  vec3 col = vec3(0.0);
  float cover = 0.0;
  // O grão mora em qualquer ponto da célula dele e pode passar da borda: no meio delas, todos formariam linhas e colunas.
  for (int n = 0; n < 4; ++n) {
    vec2 cell = first + vec2(float(n & 1), float(n >> 1));
    float a = hash21(cell), b = hash21(cell + 51.0), c = hash21(cell + 17.0);
    vec2 heart = cell + vec2(b, c);
    vec2 at = heart * uDensity * 1.5 / uSize;
    float left = texture(uWake, vec2(at.x, 1.0 - at.y)).r;
    float grown = clamp((left * (uDark > 0.5 ? 0.55 : 0.46) - (uDark > 0.5 ? 0.0 : 0.16) - a) * 6.0, 0.0, 1.0);
    // O rastro de antes fica na placa, e um texto pode ter chegado ali.
    if (grown <= 0.0 || freeSpace((at * uSize - uStage.xy) / uStage.z) < 0.05 * c) continue;
    float size = mix(0.20, 0.36, fract(b * 7.0 + a * 3.0)) * grown;
    float soft = 1.0 / (size * uDensity * 1.5) + 0.02;
    float here = 1.0 - smoothstep(1.0 - soft, 1.0 + soft, length(q - heart) / size);
    if (here <= cover) continue;
    cover = here;
    col = mix(uResting, noteOf(0, turnAt(at.x, fract(c * 5.0 + a * 11.0))), uEnergy * (uDark > 0.5 ? 0.8 : 1.0)) * (0.62 + 0.5 * c);
  }
  if (cover <= 0.0) discard;
  float alpha = cover * (uDark > 0.5 ? 0.9 : 0.75);
  oColor = vec4(toScreen(col * (uDark > 0.5 ? 0.55 : 1.0), gl_FragCoord.xy) * alpha, alpha);
}
"""
    }
}
