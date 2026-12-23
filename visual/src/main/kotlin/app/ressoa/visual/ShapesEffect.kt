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
import app.ressoa.visual.gl.floatBuffer
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Formas: cada nota é um sólido de areia prensada, com a forma do timbre.
 *
 * No ataque, a areia da placa corre e se junta; enquanto a nota soa, o sólido fica inteiro no ar e a superfície ondula na altura dela;
 * quando o volume cai, ele se desfaz grão por grão e a areia volta para a placa, de onde sai a próxima nota. Quanto do sólido está de pé
 * é o próprio envelope: um piano se desmancha devagar, um órgão some de uma vez.
 */
class ShapesEffect : GlEffect {
    private class Solid {
        var id = 0
        var used = false
        var fed = false
        var midi = 60f
        var x = 0f
        var y = 0f
        var vx = 0f
        var vy = 0f
        var homeX = 0f
        var homeY = 0f
        var wanted = 0.2f
        var radius = 0.2f

        /** Volume de agora perto do maior que a nota já teve: é o envelope, sem importar se ela é forte ou fraca. */
        var level = 0f
        var top = 0f
        var gone = 1f
        var hot = 0f
        var spin = 0f
        var lean = 0f
        var pace = 0f
        var ripple = 0f
        var waves = 4f
        var hit = 0f
        var tinted = 1f
        var tint = LinearColor(1f, 1f, 1f)
        val form = floatArrayOf(1f, 0f, 0f, 0f)
        val turn = FloatArray(12)
    }

    override val id = EffectId.SHAPES

    private lateinit var gl: Gl
    private lateinit var screen: FullScreen
    private lateinit var plate: GlPlate
    private lateinit var simulate: GlProgram
    private lateinit var body: GlProgram
    private lateinit var shade: GlProgram
    private lateinit var grains: GlProgram
    private var meshArray = 0
    private var meshBuffer = 0
    private var indexBuffer = 0
    private var indexCount = 0
    private var empty = 0
    private var grainBuffer = 0
    private var grainArray = 0
    private var width = 0
    private var height = 0
    private var frameIndex = 0
    private var fresh = true

    private val space = StageSpace()
    private val solids = Array(SOLIDS) { Solid() }
    private var across = 1f
    private var tall = 1f
    private var energy = 0f
    private var drive = 0f
    private var quiet = 0f
    private var jolt = 0f
    private var squeeze = 0f
    private var aroundX = 0f
    private var aroundY = 0f
    private var sections = -1
    private var luck = 5
    private var tint = LinearColor(1f, 1f, 1f)
    private var tinted = false

    override val resting: Boolean get() = !fresh && quiet > 2.5f

    override fun create(gl: Gl) {
        this.gl = gl
        screen = FullScreen(gl)
        plate = GlPlate(gl, screen)
        simulate = GlProgram.compute(gl, Glsl.RANDOM + GrainArt.BURIED + SOLID + SIMULATE)
        body = GlProgram.draw(gl, SOLID + BODY_VERTEX, Glsl.RANDOM + Glsl.OUTPUT + BODY_FRAGMENT)
        shade = GlProgram.draw(gl, SOLID + SHADE_VERTEX, SOLID + SHADE_FRAGMENT)
        grains = GlProgram.draw(gl, Glsl.RANDOM + GrainArt.PUT + GRAIN_VERTEX, Glsl.OUTPUT + GrainArt.FRAGMENT)
        empty = gl.genVertexArray()
        buildMesh()
        grainBuffer = gl.genBuffer()
        gl.bindBuffer(Gl.SHADER_STORAGE_BUFFER, grainBuffer)
        gl.bufferData(Gl.SHADER_STORAGE_BUFFER, SOLIDS * GRAINS * GRAIN_BYTES, Gl.DYNAMIC_COPY)
        grainArray = gl.genVertexArray()
        gl.bindVertexArray(grainArray)
        gl.bindBuffer(Gl.ARRAY_BUFFER, grainBuffer)
        for (i in 0..1) {
            gl.enableVertexAttribArray(i)
            gl.vertexAttribPointer(i, 4, Gl.FLOAT, false, GRAIN_BYTES, i * 16)
        }
        gl.bindVertexArray(0)
    }

    /** Uma esfera de paralelos e meridianos: o shader puxa cada ponto para a forma do timbre. */
    private fun buildMesh() {
        val vertices = floatBuffer((RINGS + 1) * (SPOKES + 1) * 2)
        for (r in 0..RINGS) for (a in 0..SPOKES) {
            vertices.put((PI * (r.toDouble() / RINGS - 0.5)).toFloat()).put((2 * PI * a / SPOKES).toFloat())
        }
        vertices.flip()
        indexCount = RINGS * SPOKES * 6
        val indices = ByteBuffer.allocateDirect(indexCount * 4).order(ByteOrder.nativeOrder()).asIntBuffer()
        for (r in 0 until RINGS) for (a in 0 until SPOKES) {
            val i = r * (SPOKES + 1) + a
            val j = i + SPOKES + 1
            indices.put(i).put(j).put(i + 1).put(i + 1).put(j).put(j + 1)
        }
        indices.flip()
        meshArray = gl.genVertexArray()
        gl.bindVertexArray(meshArray)
        meshBuffer = gl.genBuffer()
        gl.bindBuffer(Gl.ARRAY_BUFFER, meshBuffer)
        gl.bufferData(Gl.ARRAY_BUFFER, vertices, Gl.STATIC_DRAW)
        gl.enableVertexAttribArray(0)
        gl.vertexAttribPointer(0, 2, Gl.FLOAT, false, 8, 0)
        indexBuffer = gl.genBuffer()
        gl.bindBuffer(Gl.ELEMENT_ARRAY_BUFFER, indexBuffer)
        gl.bufferDataInt(Gl.ELEMENT_ARRAY_BUFFER, indices, Gl.STATIC_DRAW)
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
        across = (space.right - space.left) / 2f / space.unit
        tall = (space.bottom - space.top) / 2f / space.unit
        if (fresh) heap()
        follow(frame, settings, dt)
        arrange(settings, dt)
        step(settings, dt, reset = fresh)
        fresh = false
        gl.memoryBarrier(Gl.VERTEX_ATTRIB_ARRAY_BARRIER_BIT)

        plate.draw(settings, space, tint, drive * 0.6f, framebuffer)
        gl.enable(Gl.BLEND)
        gl.blendFunc(Gl.ONE, Gl.ONE_MINUS_SRC_ALPHA)
        drawGrains(settings, flying = false)
        drawShades(settings)
        drawBodies(settings)
        drawGrains(settings, flying = true)
        gl.bindVertexArray(0)
        gl.disable(Gl.BLEND)
    }

    /** Antes da primeira nota, a areia de cada sólido espera em um montinho, espalhados por igual na placa. */
    private fun heap() {
        for ((i, s) in solids.withIndex()) {
            val r = sqrt((i + 0.5f) / SOLIDS) * 0.95f
            s.used = false
            s.x = r * cos(i * 2.39996f) * across
            s.y = r * sin(i * 2.39996f) * tall
        }
    }

    // ---- som ----

    private fun follow(frame: SoundFrame, settings: StageSettings, dt: Float) {
        val loud = frame.level > 0.01f
        energy += ((if (loud) 1f else 0f) - energy) * (1f - exp(-dt / if (loud) 0.18f else 0.9f))
        drive += (frame.level.pow(0.5f) - drive) * (1f - exp(-dt / 0.10f))
        quiet = if (loud || settings.touchForce > 0f) 0f else quiet + dt
        jolt = max(if (loud) frame.beat else 0f, jolt * exp(-dt / 0.10f)) * if (settings.reduced) 0.4f else 1f
        if (loud) {
            val wanted = settings.theme.note(frame.leadMidi)
            tint = if (tinted) tint.mix(wanted, 1f - exp(-dt / 0.15f)) else wanted
            tinted = true
        }
        squeeze += ((if (settings.reduced) 0f else frame.build) - squeeze) * (1f - exp(-dt / 0.12f))
        if (sections >= 0 && frame.sectionCount != sections && frame.section == SectionKind.DROP) scatter(settings)
        sections = frame.sectionCount

        for (s in solids) s.fed = false
        for (i in 0 until frame.voiceCount) {
            val v = frame.voices[i]
            if (v.level < 0.006f || v.role == Role.EFFECTS || frame.isMuted(v)) continue
            feed(v, settings)
        }
    }

    private fun feed(v: SoundVoice, settings: StageSettings) {
        var s: Solid? = null
        for (k in solids) if (k.used && k.id == v.id) s = k
        if (s == null) {
            // Nota que já ia embora quando o efeito entrou não nasce agora.
            if (v.releasing) return
            s = start(v) ?: return
        }
        s.fed = true
        s.top = max(s.top, v.level)
        s.level = v.level
        s.midi = Pitch.hzToMidi(v.hz).toFloat()
        val noisy = v.noise > 0.5f
        // Grave é grande, agudo é pequeno; nota ruidosa é só uma pedrinha.
        val large = (0.45f * 2f.pow(-(s.midi - 36f) / 36f)).coerceIn(0.10f, 0.48f)
        s.wanted = if (noisy) 0.075f + 0.07f * v.velocity else large * (0.84f + 0.26f * s.top.pow(0.5f))
        s.waves = (2f + (s.midi - 30f) * 0.17f).coerceIn(2f, 14f)
        s.pace = 0.35f + (s.midi - 36f) * 0.011f
        s.tinted = if (noisy) 0f else 1f
        s.tint = if (noisy) settings.theme.grainColor else settings.theme.frequency(v.hz)
        s.form[0] = if (noisy) 1f else v.sine
        s.form[1] = v.triangle
        s.form[2] = v.square
        s.form[3] = v.saw
        // Meio seno e meio serra daria uma abóbora: a parte com pontas manda na silhueta, e o seno só a arredonda.
        s.form[0] *= 0.35f
        var sum = 0f
        for (k in 0..3) sum += s.form[k]
        for (k in 0..3) s.form[k] = if (sum > 0f) s.form[k] / sum else if (k == 0) 1f else 0f
    }

    private fun start(v: SoundVoice): Solid? {
        val noisy = v.noise > 0.5f
        if (noisy) {
            var pebbles = 0
            for (k in solids) if (k.used && k.tinted == 0f) pebbles++
            if (pebbles >= PEBBLES) return null
        }
        val midi = Pitch.hzToMidi(v.hz).toFloat()
        // Do grave à esquerda ao agudo à direita, como no teclado; o baixo embaixo e a melodia em cima.
        var homeX = ((midi - 64f) / 30f).coerceIn(-1f, 1f) * 0.74f + 0.12f * signed()
        val homeY = when (v.role) {
            Role.MELODY -> -0.52f
            Role.BASS, Role.SUB -> 0.40f
            Role.DRUMS -> 0.75f * signed()
            else -> 0f
        } + 0.16f * signed()
        if (noisy) homeX = if (random() < 0.5f) -0.9f else 0.9f
        var best: Solid? = null
        // A areia mais perto é que se junta: a de longe atravessaria a tela.
        for (k in solids) if (!k.used && (best == null || far(k, homeX, homeY) < far(best, homeX, homeY))) best = k
        if (best == null) for (k in solids) if (!k.fed && (best == null || k.gone > best.gone)) best = k
        val s = best ?: return null
        s.id = v.id
        s.used = true
        s.top = 0f
        s.gone = 1f
        s.hit = 1f
        s.homeX = homeX
        s.homeY = homeY
        s.x = (s.homeX - aroundX) * across
        s.y = (s.homeY - aroundY) * tall
        s.vx = 0f
        s.vy = 0f
        s.radius = 0f
        s.spin = random() * 2f * PI.toFloat()
        s.lean = random() * 2f * PI.toFloat()
        return s
    }

    private fun far(s: Solid, homeX: Float, homeY: Float) = hypot(s.x - (homeX - aroundX) * across, s.y - (homeY - aroundY) * tall)

    /** No drop, o que a subida apertou no meio se espalha de uma vez. */
    private fun scatter(settings: StageSettings) {
        val force = if (settings.reduced) 0.5f else 2.6f
        for (s in solids) {
            if (!s.used) continue
            val d = max(0.05f, hypot(s.x, s.y))
            s.vx += s.x / d * force
            s.vy += s.y / d * force
            s.hit = 1f
        }
        jolt = 1f
        squeeze = 0f
    }

    /** Os sólidos procuram o lugar da nota e se empurram para não se cobrirem. */
    private fun arrange(settings: StageSettings, dt: Float) {
        var area = 0f
        var middleX = 0f
        var middleY = 0f
        for (s in solids) {
            if (!s.used) continue
            val a = s.wanted * s.wanted * 4f
            area += a
            middleX += s.homeX * a
            middleY += s.homeY * a
        }
        // O conjunto fica no meio do palco; dentro dele, cada nota guarda o seu lado.
        val shift = 1f - exp(-dt / 0.35f)
        aroundX += (middleX / max(area, 0.01f) * 0.85f - aroundX) * shift
        aroundY += (middleY / max(area, 0.01f) * 0.85f - aroundY) * shift
        val fit = min(1.25f, sqrt(across * tall * 4f * 0.46f / max(area, 0.01f)))
        val calm = if (settings.reduced) 0.45f else 1f
        for (s in solids) {
            if (!s.used) continue
            if (!s.fed) s.level *= exp(-dt / 0.10f)
            // Meio volume ainda é um sólido quase inteiro; ele só se abre de verdade no fim da nota.
            val left = (s.level / max(s.top, 1e-4f)).coerceIn(0f, 1f)
            val gone = 1f - left.pow(0.42f)
            s.gone += (gone - s.gone) * (1f - exp(-dt / if (gone < s.gone) 0.055f else 0.09f))
            s.hot += ((if (s.fed) 1f else 0f) - s.hot) * (1f - exp(-dt / if (s.fed) 0.03f else 0.30f))
            s.hit *= exp(-dt / 0.16f)
            s.radius += (s.wanted * fit * (1f + 0.10f * s.hit) - s.radius) * (1f - exp(-dt / 0.07f))
            s.ripple = (s.ripple + dt * s.pace * 2f * PI.toFloat()) % (2f * PI.toFloat())
            s.spin += dt * (0.25f + 0.5f * left) * calm * if (s.id % 2 == 0) 1f else -1f
            s.lean += dt * 0.7f * calm
            val pull = 1f - 0.55f * squeeze
            s.vx += ((s.homeX - aroundX) * across * pull - s.x) * 14f * dt
            s.vy += ((s.homeY - aroundY) * tall * pull - s.y) * 14f * dt
            val keep = exp(-dt * 5.5f)
            s.vx *= keep
            s.vy *= keep
            s.x += s.vx * dt
            s.y += s.vy * dt
            if (s.gone > 0.985f && !s.fed) s.used = false
            pose(s)
        }
        repeat(3) { spread() }
    }

    private fun spread() {
        for (i in solids.indices) {
            val a = solids[i]
            if (!a.used) continue
            for (k in i + 1 until SOLIDS) {
                val b = solids[k]
                if (!b.used) continue
                val dx = b.x - a.x
                val dy = b.y - a.y
                val d = max(1e-3f, hypot(dx, dy))
                val over = (a.radius + b.radius) * 1.10f - d
                if (over <= 0f) continue
                val share = b.radius * b.radius / (a.radius * a.radius + b.radius * b.radius + 1e-6f)
                val push = over * 0.35f / d
                a.x -= dx * push * share
                a.y -= dy * push * share
                b.x += dx * push * (1f - share)
                b.y += dy * push * (1f - share)
            }
            val roomX = max(0f, across - a.radius * 1.08f)
            val roomY = max(0f, tall - a.radius * 1.08f)
            a.x = a.x.coerceIn(-roomX, roomX)
            a.y = a.y.coerceIn(-roomY, roomY)
        }
    }

    /** Matriz de giro, em três colunas: roda de frente para quem olha e balança, para mostrar o volume. */
    private fun pose(s: Solid) {
        val a = 0.50f + 0.16f * sin(s.lean)
        val b = 0.42f * cos(s.lean * 0.7f)
        val cz = cos(s.spin)
        val sz = sin(s.spin)
        val cx = cos(a)
        val sx = sin(a)
        val cy = cos(b)
        val sy = sin(b)
        val t = s.turn
        // Ry(b) * Rx(a) * Rz(spin)
        t[0] = cy * cz + sy * sx * sz
        t[1] = cx * sz
        t[2] = -sy * cz + cy * sx * sz
        t[4] = -cy * sz + sy * sx * cz
        t[5] = cx * cz
        t[6] = sy * sz + cy * sx * cz
        t[8] = sy * cx
        t[9] = -sx
        t[10] = cy * cx
    }

    private fun random(): Float {
        luck = luck * 1664525 + 1013904223
        return (luck ushr 8) / 16777216f
    }

    private fun signed() = random() * 2f - 1f

    // ---- desenho ----

    private fun lift(s: Solid) = s.radius * 1.05f + 0.10f + 0.10f * jolt * (1f - 0.5f * s.radius)

    private fun setSolid(p: GlProgram, s: Solid) {
        p.set("uSpot", s.x, s.y, lift(s), s.radius)
        p.set4("uTurn", 3, s.turn)
        p.set("uForm", s.form[0], s.form[1], s.form[2], s.form[3])
        p.set("uWave", s.waves, s.ripple, 0.035f * min(1f, s.level * 1.6f) * (1f - s.gone) + 0.05f * s.hit, s.gone)
    }

    private fun setStage(p: GlProgram, s: StageSettings) {
        p.set("uSize", width.toFloat(), height.toFloat())
        p.set("uStage", space.centerX, space.centerY, space.unit)
        p.set("uDark", if (s.theme.isDark) 1f else 0f)
    }

    private fun step(s: StageSettings, dt: Float, reset: Boolean) {
        frameIndex++
        simulate.use()
        simulate.set("uFrame", frameIndex)
        simulate.set("uReset", if (reset) 1 else 0)
        simulate.set("uDt", dt)
        simulate.set("uJolt", jolt)
        simulate.set("uCoveredCount", space.coveredCount)
        simulate.set4("uCovered", 4, space.covered)
        simulate.set("uTouch", space.x(s.touchX), space.y(s.touchY), s.touchForce)
        gl.bindBufferBase(Gl.SHADER_STORAGE_BUFFER, 0, grainBuffer)
        for ((i, k) in solids.withIndex()) {
            setSolid(simulate, k)
            simulate.set("uFirst", i * GRAINS)
            simulate.set("uAlive", if (k.used) 1 else 0)
            gl.dispatchCompute(GRAINS / GROUP, 1, 1)
        }
        gl.memoryBarrier(Gl.SHADER_STORAGE_BARRIER_BIT)
    }

    private fun drawShades(s: StageSettings) {
        shade.use()
        setStage(shade, s)
        gl.bindVertexArray(empty)
        for (k in solids) {
            if (!k.used) continue
            setSolid(shade, k)
            shade.set("uDepth", (if (s.theme.isDark) 0.85f else 0.42f) * (1f - k.gone).pow(0.7f))
            gl.drawArrays(Gl.TRIANGLE_STRIP, 0, 4)
        }
    }

    private fun drawBodies(s: StageSettings) {
        body.use()
        setStage(body, s)
        body.set("uAwake", s.theme.grainColor)
        body.set("uResting", s.theme.grainRestingColor)
        body.set("uGrain", s.density * if (s.theme.isDark) 0.52f else 0.42f)
        gl.bindVertexArray(meshArray)
        for (k in solids) {
            if (!k.used || k.gone > 0.97f) continue
            setSolid(body, k)
            body.set("uTint", k.tint.r, k.tint.g, k.tint.b, k.tinted * k.hot)
            // Pelos buracos vê-se o lado de dentro: primeiro as costas, depois a frente.
            if (k.gone > 0.02f) {
                body.set("uFront", 0f)
                gl.drawElements(Gl.TRIANGLES, indexCount, Gl.UNSIGNED_INT, 0)
            }
            body.set("uFront", 1f)
            gl.drawElements(Gl.TRIANGLES, indexCount, Gl.UNSIGNED_INT, 0)
        }
    }

    private fun drawGrains(s: StageSettings, flying: Boolean) {
        grains.use()
        setStage(grains, s)
        grains.set("uGrain", s.density * if (s.theme.isDark) 0.54f else 0.42f)
        grains.set("uResting", s.theme.grainRestingColor)
        grains.set("uAwake", s.theme.grainColor)
        grains.set("uEnergy", energy)
        grains.set("uFlying", if (flying) 1f else 0f)
        gl.bindVertexArray(grainArray)
        val used = (GRAINS * (0.4f + 0.6f * s.quality)).toInt()
        for (shadow in 1 downTo 0) {
            grains.set("uShadow", shadow.toFloat())
            for ((i, k) in solids.withIndex()) {
                grains.set("uTint", k.tint.r, k.tint.g, k.tint.b, k.tinted * k.hot)
                gl.drawArrays(Gl.POINTS, i * GRAINS, used)
            }
        }
    }

    override fun destroy() {
        listOf(simulate, body, shade, grains).forEach { it.delete() }
        plate.delete()
        screen.delete()
        intArrayOf(meshBuffer, indexBuffer, grainBuffer).forEach(gl::deleteBuffer)
        intArrayOf(meshArray, grainArray, empty).forEach(gl::deleteVertexArray)
    }

    private companion object {
        const val SOLIDS = 16
        const val PEBBLES = 3
        const val RINGS = 44

        /** Divide por 3, 4 e 9: as pontas, os cantos e as lâminas caem em cima de um meridiano. */
        const val SPOKES = 144
        const val GRAINS = 1280
        const val GROUP = 256
        const val GRAIN_BYTES = 32

        /** As quatro formas do timbre, com volume: a silhueta é a das teclas e do disco. */
        const val SOLID = """
const float TAU = 6.2831853;
uniform vec4 uSpot;     // x, y, altura do centro, raio
uniform vec4 uTurn[3];  // giro
uniform vec4 uForm;     // seno, triângulo, quadrada, serra
uniform vec4 uWave;     // quantas ondas na superfície, fase, altura delas, quanto já se desfez
float three(float a) {
  float t = mod(a + TAU * 0.25, TAU / 3.0) - TAU / 6.0;
  return mix(0.56 / max(cos(t), 0.5), 0.80, 0.30);
}
float four(float a) {
  vec2 q = abs(vec2(cos(a), sin(a)));
  return min(0.80 / max(q.x, q.y), 1.07);
}
float blade(float a) { return mix(0.74, 1.04, fract(a / TAU * 9.0 + 0.001)); }
float bulge(float x, float e) { return sign(x) * pow(abs(x), e); }
// Ponto da superfície para uma latitude e uma longitude.
vec3 solid(float lat, float lon) {
  float c = cos(lat), s = sin(lat);
  vec2 way = vec2(cos(lon), sin(lon));
  vec3 p = uForm.x * vec3(way * c, s);
  if (uForm.y > 0.0) p += uForm.y * vec3(way * three(lon) * 1.12 * bulge(c, 0.42), 0.56 * bulge(s, 0.62));
  if (uForm.z > 0.0) p += uForm.z * vec3(way * four(lon) * bulge(c, 0.24), 0.78 * bulge(s, 0.24));
  if (uForm.w > 0.0) p += uForm.w * vec3(way * blade(lon) * bulge(c, 0.22), 0.36 * bulge(s, 0.30));
  // O som corre pela superfície em anéis: poucos e largos no grave, muitos e finos no agudo.
  float ring = sin(lat * uWave.x - uWave.y) * uWave.z;
  return p * (1.0 + ring) * (1.0 - 0.12 * uWave.w);
}
mat3 turned() { return mat3(uTurn[0].xyz, uTurn[1].xyz, uTurn[2].xyz); }
"""

        const val SIMULATE = """
layout(local_size_x = 256) in;
struct Grain { vec4 place; vec4 speed; };  // x, y, altura, luz | velocidade e se está preso (1), no ar (0) ou no chão (-1)
layout(std430, binding = 0) buffer Grains { Grain grains[]; };
uniform int uFrame, uReset, uFirst, uAlive, uCoveredCount;
uniform float uDt, uJolt;
uniform vec4 uCovered[4];
uniform vec3 uTouch;

void main() {
  uint i = gl_GlobalInvocationID.x + uint(uFirst);
  uint s = pcg(i * 1973u + uint(uFrame) * 26699u);
  uint own = pcg(i * 7919u + 13u);
  float nature = rand(own), nature2 = rand(own), nature3 = rand(own), order = rand(own);
  vec4 g = grains[i].place, v = grains[i].speed;
  if (uReset == 1) {
    float r = sqrt(-2.0 * log(rand(s) + 1e-4)) * mix(0.04, 0.17, nature), a = rand(s) * TAU;
    g = vec4(uSpot.xy + r * vec2(cos(a), sin(a)), 0.0, 1.0);
    v = vec4(0.0, 0.0, 0.0, -1.0);
  }
  float lat = asin(clamp(nature * 2.0 - 1.0, -1.0, 1.0)), lon = nature2 * TAU;
  bool holds = uAlive == 1 && order > uWave.w * 1.12;
  if (holds) {
    vec3 p = turned() * solid(lat, lon) * uSpot.w * 1.004;
    vec3 home = vec3(uSpot.xy + p.xy, uSpot.z + p.z);
    vec3 before = g.xyz;
    float chase = v.w > 0.5 ? 60.0 : mix(14.0, 40.0, nature3);
    g.xyz += (home - g.xyz) * (1.0 - exp(-uDt * chase));
    v.xyz = (g.xyz - before) / uDt;
    if (distance(g.xyz, home) < 0.02) v.w = 1.0;
    else if (v.w < 0.5) v.w = 0.0;
    g.w = clamp(dot(normalize(p), normalize(vec3(-0.40, -0.62, 0.675))), 0.0, 1.0);
  } else {
    if (v.w > 0.5) {
      // Solto: leva um pouco do giro e cai.
      vec3 out_ = normalize(g.xyz - uSpot.xyz + 1e-4);
      v.xyz = clamp(v.xyz * 0.25, -0.4, 0.4) + out_ * (0.05 + 0.25 * rand(s)) + (vec3(rand(s), rand(s), rand(s)) - 0.5) * 0.10;
      v.w = 0.0;
    }
    // Quem ainda corria para o sólido quando ele se desfez não pode sair da tela como um tiro.
    float fast = length(v.xyz);
    if (fast > 0.9) v.xyz *= 0.9 / fast;
    g.w = mix(g.w, 0.75, 1.0 - exp(-uDt * 4.0));
    if (g.z > 0.0) {
      v.z -= 2.6 * uDt;
      v.xy *= exp(-uDt * 1.2);
      v.w = 0.0;
    } else {
      v.xy *= exp(-uDt * 11.0);
      v.w = -1.0;
      if (uJolt > 0.5 && rand(s) < uDt * 30.0) v.z = uJolt * (0.10 + 0.50 * rand(s) * nature3);
    }
    vec2 d = g.xy - uTouch.xy;
    float near = exp(-dot(d, d) / 0.022) * uTouch.z;
    if (near > mix(0.02, 0.75, nature * nature2)) v.xy += normalize(d + 1e-4) * near * uDt * 16.0;
    for (int n = 0; n < uCoveredCount; ++n) {
      vec2 outward;
      float inside = buried(g.xy, uCovered[n], outward);
      if (inside > -0.02 - 0.16 * nature3 * nature3) v.xy += outward * (0.35 + 7.0 * max(inside, 0.0)) * uDt * 9.0;
    }
    g.xyz += v.xyz * uDt;
    if (g.z < 0.0) {
      g.z = 0.0;
      v.xy = v.xy * 0.55 + (vec2(rand(s), rand(s)) - 0.5) * min(0.35, -v.z * 0.22);
      v.z = v.z < -0.30 ? -v.z * 0.24 : 0.0;
    }
  }
  grains[i].place = g;
  grains[i].speed = v;
}
"""

        const val SHADE_VERTEX = """
uniform vec2 uSize;
uniform vec3 uStage;
out vec2 vAt;
void main() {
  vAt = (vec2(float(gl_VertexID & 1), float(gl_VertexID >> 1)) * 2.0 - 1.0) * 1.9;
  // A sombra cai para longe da luz tanto quanto o sólido está alto.
  vec2 at = uSpot.xy + vec2(0.40, 0.62) * uSpot.z * 0.52 + vAt * uSpot.w;
  vec2 px = uStage.xy + at * uStage.z;
  gl_Position = vec4(px.x / uSize.x * 2.0 - 1.0, 1.0 - px.y / uSize.y * 2.0, 0.0, 1.0);
}
"""

        const val SHADE_FRAGMENT = """
in vec2 vAt;
out vec4 oColor;
uniform float uDepth;
void main() {
  mat3 t = turned();
  // A silhueta girada, achatada pela inclinação do sólido.
  vec2 q = vec2(dot(vAt, t[0].xy), dot(vAt, t[1].xy));
  float a = atan(q.y, q.x);
  float edge = uForm.x + uForm.y * three(a) * 1.12 + uForm.z * four(a) + uForm.w * 0.90;
  float d = length(vAt) / edge;
  float soft = 0.34 + 0.25 * uSpot.z;
  float dark = 1.0 - smoothstep(1.0 - soft, 1.0 + soft, d);
  oColor = vec4(0.0, 0.0, 0.0, dark * uDepth);
}
"""

        const val BODY_VERTEX = """
layout(location = 0) in vec2 aSpot;  // latitude e longitude
uniform vec2 uSize;
uniform vec3 uStage;
out vec3 vAt;      // no sólido
out vec3 vFace;    // para onde a superfície olha, no sólido
out vec3 vNormal;  // na tela
void main() {
  vec3 p = solid(aSpot.x, aSpot.y);
  float e = 0.012;
  float lat = clamp(aSpot.x, -1.5607, 1.5607);
  vec3 along = solid(lat + e, aSpot.y) - solid(lat - e, aSpot.y);
  vec3 round_ = solid(lat, aSpot.y + e) - solid(lat, aSpot.y - e);
  vec3 n = cross(round_, along);
  mat3 t = turned();
  vFace = normalize(n + p * 1e-5);
  vNormal = t * vFace;
  vAt = p;
  vec2 px = uStage.xy + (uSpot.xy + (t * p).xy * uSpot.w) * uStage.z;
  px.y -= uSpot.z * uStage.z * 0.10;
  gl_Position = vec4(px.x / uSize.x * 2.0 - 1.0, 1.0 - px.y / uSize.y * 2.0, 0.0, 1.0);
}
"""

        /** Areia prensada: a luz do sólido inteiro e, por cima, cada grão com a sua. */
        const val BODY_FRAGMENT = """
in vec3 vAt;
in vec3 vFace;
in vec3 vNormal;
out vec4 oColor;
uniform vec3 uStage, uResting, uAwake;
uniform vec4 uSpot, uWave, uTint;
uniform float uDark, uGrain, uFront;
const vec3 LAMP = vec3(-0.40, -0.62, 0.675);

// Luz do grão, quanto ele cobre e a vez dele de se soltar.
vec3 grainAt(vec2 p, float side, float salt) {
  vec2 q = p / side, cell = floor(q);
  float a = hash21(cell + salt), b = hash21(cell + salt + 31.0), c = hash21(cell + salt + 77.0);
  vec2 d = q - cell - mix(vec2(0.28), vec2(0.72), vec2(a, b));
  float turn = 6.2831853 * fract(a * 17.0 + c);
  d = vec2(cos(turn) * d.x + sin(turn) * d.y, cos(turn) * d.y - sin(turn) * d.x) * (uDark > 0.5 ? vec2(0.92, 1.10) : vec2(0.78, 1.45));
  float r = length(d) / mix(0.36, 0.56, c);
  float soft = 1.6 / (side * uSpot.w * uStage.z);
  float light = 0.86 + 0.9 * clamp(-d.y - d.x * 0.6, -0.45, 0.5);
  return vec3(light * mix(0.72, 1.12, b), 1.0 - smoothstep(1.0 - soft, 1.0 + soft, r), fract(b * 7.0 + c * 3.0));
}

void main() {
  bool front = gl_FrontFacing;
  if (front != (uFront > 0.5)) discard;
  vec3 n = normalize(vNormal);
  if (n.z < 0.0) n = -n;
  // Cada grão mora em uma face do cubo mais perto dele, para não esticar.
  vec3 w = abs(vFace);
  vec2 p = w.z > max(w.x, w.y) ? vAt.xy : w.x > w.y ? vAt.yz + 9.0 : vAt.xz + 21.0;
  float side = uGrain * 2.7 / (uSpot.w * uStage.z);
  vec3 floor_ = grainAt(mat2(0.41, -0.91, 0.91, 0.41) * p, side * 0.9, 800.0);
  vec3 low = grainAt(p, side, 0.0), high = grainAt(mat2(0.82, 0.57, -0.57, 0.82) * p, side * 1.3, 400.0);
  float patch_ = noise2(p * 3.1 + 5.0) * 0.6 + noise2(p * 9.0) * 0.4;
  // Ele se desfaz em manchas que crescem, e a borda de cada mancha é de grãos.
  float gone = uWave.w * 1.18;
  float keepLow = step(gone, 0.62 * patch_ + 0.38 * low.z + 0.12), keepHigh = step(gone, 0.62 * patch_ + 0.38 * high.z + 0.06);
  float alpha = max(low.y * keepLow, high.y * keepHigh);
  float solid_ = step(gone, 0.62 * patch_ + 0.30);
  alpha = max(alpha, solid_);
  if (alpha < 0.01) discard;

  float sun = max(dot(n, LAMP), 0.0);
  vec3 half_ = normalize(LAMP + vec3(0.0, 0.0, 1.0));
  float sheen = pow(max(dot(n, half_), 0.0), 18.0);
  float rim = pow(1.0 - n.z, 3.0);
  float sky = 0.5 + 0.5 * dot(n, vec3(-0.1, -0.55, 0.8));
  vec3 sand = mix(uAwake, uTint.rgb, uTint.a * 0.86);
  float grain = mix(mix(0.46, floor_.x * 0.80, floor_.y), low.x, low.y * keepLow);
  grain = mix(grain, high.x, high.y * keepHigh);
  vec3 c;
  if (uDark > 0.5) {
    c = sand * grain * (0.030 + 0.10 * sky + 0.94 * sun * sun + 0.06 * sun) + sand * 0.10 * rim * sky;
    c += mix(sand, vec3(1.0), 0.5) * sheen * 0.10 * grain;
  } else {
    // Limalha prensada: escura, com o brilho do metal nas pontas viradas para a luz.
    c = sand * grain * (0.20 + 0.32 * sky + 0.95 * sun) + sand * sheen * 0.25;
    // Só alguns grãos têm a face virada para a luz: é o que faz o metal cintilar.
    c += vec3(0.95, 0.97, 1.0) * (0.15 + sheen) * 0.55 * sun * smoothstep(0.24, 0.10, high.z) * high.y;
    c += rim * 0.05;
  }
  if (!front) c *= 0.22;
  // A borda se afina: sem isso ela sairia serrilhada.
  float edge = front ? smoothstep(0.0, 0.10, n.z) : 1.0;
  alpha *= mix(edge, 1.0, 0.35);
  oColor = vec4(toScreen(c, gl_FragCoord.xy) * alpha, alpha);
}
"""

        const val GRAIN_VERTEX = """
layout(location = 0) in vec4 aPlace;
layout(location = 1) in vec4 aSpeed;
uniform vec2 uSize;
uniform vec3 uStage, uResting, uAwake;
uniform vec4 uTint;
uniform float uGrain, uDark, uEnergy, uFlying;
out vec3 vColor;
out float vAlpha;
void main() {
  bool flies = aSpeed.w > -0.5;
  if (flies != (uFlying > 0.5)) {
    gl_Position = vec4(2.0, 2.0, 0.0, 1.0);
    gl_PointSize = 1.0;
    return;
  }
  uint s = pcg(uint(gl_VertexID) * 9781u + 77u);
  float r1 = rand(s), r2 = rand(s), r3 = rand(s), r4 = rand(s);
  bool rides = aSpeed.w > 0.5;
  float up = aPlace.z, fast = length(aSpeed.xy);
  float size = uGrain * mix(0.72, 1.75, r1 * r1 * r1) * (1.0 + up * 0.25);
  float stretch = uDark > 0.5 ? mix(1.0, 1.4, r2) : mix(2.0, 4.6, r2 * r2);
  float angle = r3 * 6.2831853;
  if (!rides && fast > 0.3) {
    angle = atan(aSpeed.y, aSpeed.x);
    stretch = min(stretch + fast * 0.5, 5.0);
  }
  vec2 px = uStage.xy + aPlace.xy * uStage.z;
  if (uShadow > 0.5) {
    px += vec2(0.35, 0.75) * uGrain * 0.55 + vec2(0.40, 0.62) * up * uStage.z * 0.52;
    size *= 1.0 + up * 2.5;
    vColor = vec3(0.0);
    vAlpha = rides ? 0.0 : (uDark > 0.5 ? 0.60 : 0.22) / (1.0 + up * 12.0);
  } else {
    px.y -= up * uStage.z * 0.10;
    vec3 awake = mix(uAwake, uTint.rgb, uTint.a * (rides ? 0.92 : flies ? 0.80 : 0.25));
    // Parada na placa, a areia fica em segundo plano: quem aparece é o sólido.
    float light = 0.95;
    if (!flies) light = mix(0.95, uDark > 0.5 ? 0.62 : 0.95, uEnergy);
    else if (rides) light = uDark > 0.5 ? 0.22 + 0.95 * aPlace.w : 0.55 + 0.6 * aPlace.w;
    vColor = mix(uResting, awake, uEnergy * (flies ? 1.0 : 0.72)) * mix(0.64, 1.14, r4) * light;
    vAlpha = 1.0;
  }
  putGrain(px, uSize, size, stretch, angle, r2 * 6.2831853);
}
"""
    }
}
