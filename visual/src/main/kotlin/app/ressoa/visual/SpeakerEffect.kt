package app.ressoa.visual

import app.ressoa.engine.AudioEngine
import app.ressoa.theory.Role
import app.ressoa.visual.gl.FullScreen
import app.ressoa.visual.gl.Gl
import app.ressoa.visual.gl.GlPlate
import app.ressoa.visual.gl.GlProgram
import app.ressoa.visual.gl.GlProgram.Companion.GROUP
import app.ressoa.visual.gl.Glsl
import app.ressoa.visual.gl.GrainArt
import app.ressoa.visual.gl.RenderTexture
import app.ressoa.visual.gl.floatBuffer
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Alto-falante: um cone montado na placa, visto de perto e em câmera lenta, com areia em cima.
 *
 * O deslocamento do cone é a onda que se ouve, passada pelo filtro que um cone pesado é: ele acompanha o grave e quase não sai do lugar no
 * agudo. A câmera lenta percorre um ciclo da onda real por segundo, mais ou menos. A areia pula quando o cone foge dela para baixo mais
 * depressa que a gravidade; no agudo, o papel treme em anéis e ela se junta nos círculos parados, como na Placa.
 */
class SpeakerEffect : GlEffect {
    override val id = EffectId.SPEAKER

    private lateinit var gl: Gl
    private lateinit var screen: FullScreen
    private lateinit var plate: GlPlate
    private lateinit var simulate: GlProgram
    private lateinit var body: GlProgram
    private lateinit var paste: GlProgram
    private lateinit var grains: GlProgram
    private var meshArray = 0
    private var meshBuffer = 0
    private var indexBuffer = 0
    private var indexCount = 0
    private var grainArray = 0
    private var grainBuffer = 0
    private var smooth: Multisampled? = null
    private var width = 0
    private var height = 0
    private var frameIndex = 0
    private var fresh = true

    private val space = StageSpace()
    private val change = StageChange()

    /** Raio do alto-falante em unidades do palco, e quanto a câmera se inclina. */
    private var fit = FIT
    private var tilt = TILT

    /** O palco mudou, e nenhum passo da areia contou isso ainda. O cone de antes aparecia com este tamanho e esta inclinação. */
    private var opens = false
    private var fitBefore = FIT
    private var tiltBefore = TILT
    private val trace = WaveTrace()
    private val low = FloatArray(WaveTrace.SIZE)
    private var lowState = 0f
    private var peak = 0f
    private var cycle = 0.0
    private var lockHz = 60.0

    /** Deslocamento do cone, positivo para fora, e a velocidade dele, em raios do alto-falante. */
    private var push = 0f
    private var speed = 0f

    /** Onde a mola do cone sossega, na música. */
    private var rest = 0f
    private var drive = 0f

    /** Quanto o papel treme em anéis: o volume que o cone inteiro não consegue acompanhar. */
    private var shiver = 0f
    private var hiss = 0f
    private val rings = FloatArray(GROUPS) { 1f }

    /** A areia se divide entre as notas: cada parte tem a cor da sua e se junta nos círculos dela. Aqui, a soma das partes até ali. */
    private val shares = FloatArray(GROUPS) { 1f }
    private val notes = FloatArray(GROUPS * NoteTint.LAYERS * 4)
    private val colors = Array(GROUPS) { NoteTint() }
    private val lead = MusicLead()
    private var beats = 0
    private var sinceBeat = 9f

    /** Em que ponto do vaivém lento de uma nota sustentada o cone está, em radianos. */
    private var breath = 0f
    private var bassHz = 60.0

    /** Até que velocidade o cone joga um grão para cima. */
    private var toss = TOSS

    /** Com que força a areia corre para os círculos: entre dois bumbos há menos de meio segundo para ela chegar. */
    private var homing = HOMING
    private var energy = 0f
    private var quiet = 0f
    private val tint = NoteTint()

    override val resting: Boolean get() = !fresh && quiet > 3f

    override fun create(gl: Gl) {
        this.gl = gl
        screen = FullScreen(gl)
        plate = GlPlate(gl, screen)
        simulate = GlProgram.compute(gl, Glsl.RANDOM + GrainArt.BURIED + PROFILE + SIMULATE)
        body = GlProgram.draw(gl, PROFILE + BODY_VERTEX, Glsl.RANDOM + Glsl.OUTPUT + PROFILE + BODY_FRAGMENT)
        paste = GlProgram.draw(gl, FullScreen.VERTEX, PASTE_FRAGMENT)
        val vertex = Glsl.RANDOM + GrainArt.PUT + GrainArt.BURIED + PROFILE + NOTES + NoteTint.SHADER + GRAIN_VERTEX
        grains = GlProgram.draw(gl, vertex, Glsl.OUTPUT + GrainArt.FRAGMENT)
        buildMesh()
        grainBuffer = gl.genBuffer()
        gl.bindBuffer(Gl.SHADER_STORAGE_BUFFER, grainBuffer)
        gl.bufferData(Gl.SHADER_STORAGE_BUFFER, GRAINS * GRAIN_BYTES, Gl.DYNAMIC_COPY)
        grainArray = gl.genVertexArray()
        gl.bindVertexArray(grainArray)
        gl.bindBuffer(Gl.ARRAY_BUFFER, grainBuffer)
        gl.enableVertexAttribArray(0)
        gl.vertexAttribPointer(0, 4, Gl.FLOAT, false, GRAIN_BYTES, 0)
        gl.enableVertexAttribArray(1)
        gl.vertexAttribPointer(1, 4, Gl.FLOAT, false, GRAIN_BYTES, 16)
        gl.bindVertexArray(0)
    }

    /** Um disco de anéis; a altura de cada ponto sai do perfil, no shader. */
    private fun buildMesh() {
        val vertices = floatBuffer((RINGS + 1) * (SPOKES + 1) * 2)
        for (r in 0..RINGS) for (a in 0..SPOKES) {
            vertices.put(r.toFloat() / RINGS).put((2 * PI * a / SPOKES).toFloat())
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
        val dt = settings.pace(frame)
        space.fit(settings, width, height, bleeds = false)
        opens = change.read(space)
        fitBefore = fit
        tiltBefore = tilt
        approach()
        follow(frame, settings, dt)
        if (fresh) {
            step(settings, dt, reset = true)
            fresh = false
        }
        val steps = max(1, (dt * STEPS_PER_SECOND).roundToInt())
        repeat(steps) {
            move(dt / steps)
            step(settings, dt / steps, reset = false)
            opens = false
        }
        gl.memoryBarrier(Gl.VERTEX_ATTRIB_ARRAY_BARRIER_BIT)

        val scale = space.unit * fit
        val side = scale * 2f * 1.06f
        // Só o que aparece: de perto o aro sai pelos lados da tela, e inclinado ele é mais baixo do que largo.
        val across = ceil(min(side, width.toFloat())).toInt()
        val high = ceil(side * 0.97f).toInt()
        // Com a qualidade baixa o corpo é desenhado menor e esticado: é nele que está quase todo o custo, e não nos grãos.
        val sharp = 0.5f + 0.5f * settings.quality.coerceIn(0f, 1f)
        val target = sized(ceil(across * sharp).toInt(), ceil(high * sharp).toInt())
        drawBody(settings, target, scale * sharp)
        plate.draw(settings, space, tint.color, drive * 0.5f, framebuffer)
        gl.enable(Gl.BLEND)
        gl.blendFunc(Gl.ONE, Gl.ONE_MINUS_SRC_ALPHA)
        gl.viewport(
            (space.centerX - across / 2f).toInt(), (height - space.centerY - high / 2f).toInt(), across, high,
        )
        paste.use()
        gl.activeTexture(Gl.TEXTURE0)
        gl.bindTexture(Gl.TEXTURE_2D, target.resolved.texture)
        paste.set("uBody", 0)
        paste.set("uDark", if (settings.theme.isDark) 1f else 0f)
        paste.set("uSpan", across / (2f * scale), high / (2f * scale))
        paste.set("uFlat", cos(tilt))
        screen.draw()
        gl.viewport(0, 0, width, height)
        drawGrains(settings, scale)
        gl.disable(Gl.BLEND)
    }

    /** Em uma área bem mais alta que larga, a câmera chega perto: o papel ocupa a largura toda, e o aro sai pelos lados. */
    private fun approach() {
        val tall = ((space.bottom - space.top) / (space.right - space.left) - 1.1f) / 0.9f
        val near = tall.coerceIn(0f, 1f).let { it * it * (3f - 2f * it) }
        fit = FIT * (1f + CLOSER * near)
        tilt = TILT - 0.12f * near
    }

    private fun follow(frame: SoundFrame, settings: StageSettings, dt: Float) {
        trace.push(frame)
        for (i in trace.fresh downTo 1) {
            val at = WaveTrace.index(trace.end - i)
            lowState += ((trace.left[at] + trace.right[at]) * 0.5f - lowState) * FILTER
            low[at] = lowState
        }
        val loud = frame.level > 0.01f
        energy += ((if (loud) 1f else 0f) - energy) * (1f - exp(-dt / if (loud) 0.18f else 0.9f))
        drive += (sqrt(frame.level) - drive) * (1f - exp(-dt / 0.08f))
        lead.update(frame, dt)
        quiet = if (loud || settings.touchForce > 0f) 0f else quiet + dt

        var loudest = 0f
        for (i in 0 until frame.voiceCount) if (frame.voices[i].noise < 0.5f) loudest = max(loudest, frame.voices[i].level)
        if (loudest > 0.004f) {
            var hz = Double.MAX_VALUE
            for (i in 0 until frame.voiceCount) {
                val v = frame.voices[i]
                if (v.noise < 0.5f && v.level >= loudest * 0.3f) hz = min(hz, v.hz)
            }
            lockHz = hz
        }
        if (loud && lead.active && lead.hz > 0) {
            tint.follow(settings.theme.note(lead.midi), dt, pace())
        } else if (loud) {
            // Ruído não tem altura, e por isso não tem cor.
            val wanted = if (loudest > 0.004f) settings.theme.note(frame.leadMidi) else settings.theme.grainColor
            tint.follow(wanted, dt)
        }

        if (loud) shareSand(frame, settings, dt)
        if (lead.active) pump(frame, settings, dt) else followWave(frame, settings, dt)
    }

    /** Em que notas a areia se divide: as ondas que soam, ou, na música, a que manda e o baixo. */
    private fun shareSand(frame: SoundFrame, settings: StageSettings, dt: Float) {
        var n = 0
        if (lead.active) {
            for (i in 0 until frame.voiceCount) {
                val v = frame.voices[i]
                if ((v.role == Role.BASS || v.role == Role.SUB) && !v.releasing && v.level > 0.05f) bassHz = v.hz
            }
            val hz = if (lead.hz > 0) lead.hz else bassHz
            // A mesma nota, oitavas acima, até caber mais de um círculo no papel: um baixo sozinho não desenharia nenhum.
            setGroup(n++, lifted(hz, 330.0), settings.theme.frequency(hz), 0.64f, dt)
            setGroup(n++, lifted(bassHz, 165.0), settings.theme.frequency(bassHz), 1f, dt)
        } else {
            var total = 0f
            for (i in 0 until frame.voiceCount) if (frame.voices[i].noise < 0.5f && n < GROUPS) {
                total += frame.voices[i].level
                n++
            }
            n = 0
            var share = 0f
            if (total > 0.01f) for (i in 0 until frame.voiceCount) {
                val v = frame.voices[i]
                if (v.noise >= 0.5f || n >= GROUPS) continue
                share += v.level / total
                setGroup(n++, v.hz, settings.theme.frequency(v.hz), share, dt)
            }
        }
        while (n < GROUPS) setGroup(n++, lockHz, tint.color, 1f, dt)
    }

    private fun lifted(hz: Double, floor: Double): Double {
        var up = hz.coerceAtLeast(10.0)
        while (up < floor) up *= 2
        return up
    }

    private fun setGroup(i: Int, hz: Double, color: LinearColor, share: Float, dt: Float) {
        rings[i] += ((hz.coerceIn(60.0, 22_000.0) / 200.0).pow(0.5).toFloat() - rings[i]) * (1f - exp(-dt / 0.15f))
        colors[i].follow(color, dt, pace())
        colors[i].put(notes, i)
        shares[i] = share
    }

    private fun pace() = if (lead.active && lead.sinceDrop < 0.3f) NoteTint.SLAM else NoteTint.CHANGE

    /**
     * Na música, o que se vê é a batida: ela empurra o cone, que balança e para antes da próxima. Uma câmera lenta da onda andaria fora do
     * ritmo. Entre uma batida e outra a areia tem tempo de voltar aos círculos da nota que manda. Quem balança é [move].
     */
    private fun pump(frame: SoundFrame, settings: StageSettings, dt: Float) {
        val calm = if (settings.reduced) 0.35f else 1f
        // Um piano não tem bumbo: ali a batida ouvida é uma nota mais forte, e um empurrão inteiro varreria a areia.
        val kick = if (frame.fromFile || frame.score?.hasKicks == true) 2.1f else 1.1f
        sinceBeat = if (frame.beatCount != beats) 0f else sinceBeat + dt
        if (frame.beatCount != beats) speed += kick * frame.beat * calm
        if (lead.dropped) speed = 3.4f * calm
        beats = frame.beatCount
        for (i in 0 until frame.voiceCount) {
            val v = frame.voices[i]
            // Sem bumbo, cada nota ainda dá um toque no papel.
            if (v.role != Role.DRUMS && v.noise < 0.5f && !v.releasing && v.age <= frame.delta) speed += 0.16f * drive * calm
        }
        toss = if (lead.sinceDrop < 0.1f) TOSS else 0.30f
        homing = HOMING * 2f
        rest = breathe(dt) * calm - settings.touchForce * 0.030f
        shiver += (drive * 0.75f - shiver) * (1f - exp(-dt / 0.08f))
        // O chimbal não empurra o cone: ele faz o papel tremer mais, em anéis.
        hiss = frame.cymbal
    }

    /**
     * Anda o cone junto com a areia, em passos sempre curtos. Com um passo por quadro, um celular que atrasa engolia o empurrão da batida:
     * a 20 quadros por segundo o freio da mola tirava 95% dele antes de a areia sentir.
     */
    private fun move(delta: Float) {
        if (lead.active) speed += ((rest - push) * SPRING * SPRING - 2f * 0.34f * SPRING * speed) * delta
        push += speed * delta
    }

    /**
     * Um acorde sustentado não bate, mas o cone de verdade não para de ir e vir. Longe da última batida ele balança devagar, tanto quanto
     * o grave está forte.
     */
    private fun breathe(dt: Float): Float {
        listenLow(1600)
        breath = (breath + dt * 2f * PI.toFloat() * 0.85f) % (2f * PI.toFloat())
        val alone = 1f - exp(-max(0f, sinceBeat - 0.30f) / 0.35f)
        return sin(breath) * SWAY * alone * max(peak.pow(0.55f), 0.45f * drive)
    }

    /** Atualiza [peak] com o volume do grave nas últimas [span] amostras. */
    private fun listenLow(span: Int) {
        var top = 0f
        for (i in 1..span step 4) top = max(top, abs(low[WaveTrace.index(trace.end - i)]))
        peak = if (top > peak) top else max(top, peak * exp(-trace.fresh / (0.20f * AudioEngine.SAMPLE_RATE)))
    }

    /** Nas ondas, a câmera lenta percorre um ciclo do que se ouve. */
    private fun followWave(frame: SoundFrame, settings: StageSettings, dt: Float) {
        hiss = 0f
        toss = TOSS
        homing = HOMING
        beats = frame.beatCount
        var tones = 0
        for (i in 0 until frame.voiceCount) if (frame.voices[i].noise < 0.5f) tones++
        val x = heard(dt, tones > 1)
        val period = AudioEngine.SAMPLE_RATE / lockHz
        listenLow((period * 1.1).coerceIn(1200.0, 9000.0).toInt())
        val reach = if (peak > 1e-4f) x / peak * peak.pow(0.55f) else 0f
        val finger = settings.touchForce * 0.030f
        val calm = if (settings.reduced) 0.35f else 1f
        val wanted = reach * THROW * calm - finger
        // Inércia do cone: a borda de uma onda quadrada é rápida, mas não instantânea.
        speed = (wanted - push) * (1f - exp(-dt / 0.016f)) / dt
        val follows = (1f / sqrt(1f + (lockHz / CUTOFF).pow(2).toFloat()))
        shiver += (drive * (1f - follows) - shiver) * (1f - exp(-dt / 0.08f))
    }

    /** Valor da onda filtrada no ponto do ciclo em que a câmera lenta está. */
    private fun heard(dt: Float, chord: Boolean): Float {
        // Abaixo disso o próprio movimento já é lento o bastante para o olho.
        if (lockHz < SLOW_HZ) return low[WaveTrace.index(trace.end - 1)]
        cycle = (cycle + dt * (1.15 + 0.35 * min(1.0, lockHz / 120.0))) % 1.0
        val period = AudioEngine.SAMPLE_RATE / lockHz
        val start = trace.cycleStart(low, lockHz, period + 16)
        if (!chord) return trace.at(low, start + cycle * period, 1.0)
        // Um acorde não se repete a cada ciclo da nota grave: pular de um para outro daria trancos no cone. A média de vários se repete.
        val turns = ceil(0.05 * AudioEngine.SAMPLE_RATE / period).toInt().coerceIn(2, 24)
        var sum = 0f
        for (k in 0 until turns) sum += low[WaveTrace.index((start + (cycle - k) * period).toLong())]
        return sum / turns
    }

    private fun step(s: StageSettings, dt: Float, reset: Boolean) {
        frameIndex++
        simulate.use()
        simulate.set("uFrame", frameIndex)
        simulate.set("uReset", if (reset) 1 else 0)
        simulate.set("uDt", dt)
        simulate.set("uPush", push, speed)
        simulate.set("uShiver", (shiver + hiss) * if (s.reduced) 0.5f else 1f)
        simulate.set("uShares", shares[0], shares[1], shares[2], shares[3])
        simulate.set("uRings", rings[0], rings[1], rings[2], rings[3])
        simulate.set("uToss", toss)
        simulate.set("uHoming", homing)
        simulate.set("uEnergy", energy)
        simulate.set("uTidy", if (quiet > TIDY_AFTER) 1f else 0f)
        simulate.set("uTilt", cos(tilt), sin(tilt))
        simulate.set("uFit", fit)
        simulate.set("uOpens", if (opens) 1 else 0)
        simulate.set("uTiltBefore", cos(tiltBefore), sin(tiltBefore))
        simulate.set("uFitBefore", fitBefore)
        simulate.set("uCoveredCount", change.count)
        simulate.set("uCoveredBefore", change.countBefore)
        simulate.set4("uCovered", StageSettings.COVERS * 2, change.covered)
        simulate.set("uTouch", space.x(s.touchX) / fit, space.y(s.touchY) / fit / cos(tilt), s.touchForce)
        gl.bindBufferBase(Gl.SHADER_STORAGE_BUFFER, 0, grainBuffer)
        gl.dispatchCompute(GRAINS / GROUP, 1, 1)
        gl.memoryBarrier(Gl.SHADER_STORAGE_BARRIER_BIT)
    }

    private fun sized(width: Int, height: Int): Multisampled {
        smooth?.let { if (it.width == width && it.height == height) return it else it.delete() }
        return Multisampled(gl, width, height).also { smooth = it }
    }

    private fun drawBody(s: StageSettings, target: Multisampled, scale: Float) {
        gl.disable(Gl.BLEND)
        gl.enable(Gl.DEPTH_TEST)
        gl.depthMask(true)
        gl.depthFunc(Gl.LEQUAL)
        gl.clearColor(0f, 0f, 0f, 0f)
        body.use()
        body.set("uPush", push)
        body.set("uTilt", cos(tilt), sin(tilt))
        body.set("uZoom", scale / (target.width / 2f), scale / (target.height / 2f))
        body.set("uPixel", 1f / scale)
        body.set("uDark", if (s.theme.isDark) 1f else 0f)
        body.set("uTint", tint.color)
        body.set("uDrive", drive)
        body.set("uShiver", shiver + hiss * if (s.reduced) 0.5f else 1f)
        body.set("uRings", rings[0])
        gl.bindVertexArray(meshArray)
        target.draw { from ->
            body.set("uFrom", 0f, from.toFloat())
            gl.drawElements(Gl.TRIANGLES, indexCount, Gl.UNSIGNED_INT, 0)
        }
        gl.bindVertexArray(0)
        gl.disable(Gl.DEPTH_TEST)
    }

    private fun drawGrains(s: StageSettings, scale: Float) {
        grains.use()
        grains.set("uSize", width.toFloat(), height.toFloat())
        grains.set("uCenter", space.centerX, space.centerY)
        grains.set("uScale", scale)
        grains.set("uTilt", cos(tilt), sin(tilt))
        grains.set("uPush", push)
        grains.set("uGrain", s.density * (if (s.theme.isDark) 0.56f else 0.42f) * sqrt(fit / FIT))
        grains.set("uDark", if (s.theme.isDark) 1f else 0f)
        grains.set("uResting", s.theme.grainRestingColor)
        grains.set("uAwake", s.theme.grainColor)
        grains.set("uShares", shares[0], shares[1], shares[2], shares[3])
        grains.set4("uNotes", GROUPS * NoteTint.LAYERS, notes)
        grains.set("uEnergy", energy)
        grains.set("uFit", fit)
        grains.set("uCoveredCount", space.coveredCount)
        grains.set4("uCovered", StageSettings.COVERS, space.covered)
        gl.bindVertexArray(grainArray)
        val used = (GRAINS * max(0.4f, s.quality)).toInt()
        grains.set("uShadow", 1f)
        gl.drawArrays(Gl.POINTS, used)
        grains.set("uShadow", 0f)
        gl.drawArrays(Gl.POINTS, used)
        gl.bindVertexArray(0)
    }

    override fun destroy() {
        listOf(simulate, body, paste, grains).forEach { it.delete() }
        plate.delete()
        screen.delete()
        smooth?.delete()
        intArrayOf(meshBuffer, indexBuffer, grainBuffer).forEach(gl::deleteBuffer)
        gl.deleteVertexArray(meshArray)
        gl.deleteVertexArray(grainArray)
    }

    /**
     * Desenho com quatro amostras por ponto, para as bordas dos anéis saírem lisas. As amostras e a profundidade delas pesam oito vezes
     * mais que a imagem pronta, e em tela cheia passariam de 100 MB: o corpo sai em faixas, e só uma fica na memória por vez.
     */
    private class Multisampled(private val gl: Gl, val width: Int, val height: Int) {
        val resolved = RenderTexture(gl, width, height, Gl.RGBA8)
        private val rows = min(height, BAND)
        private val rough = gl.genFramebuffer()
        private val color = gl.genRenderbuffer()
        private val depth = gl.genRenderbuffer()
        private val smooth = gl.genFramebuffer()
        private val smoothColor = gl.genRenderbuffer()

        init {
            gl.bindFramebuffer(Gl.FRAMEBUFFER, rough)
            gl.bindRenderbuffer(Gl.RENDERBUFFER, color)
            gl.renderbufferStorageMultisample(Gl.RENDERBUFFER, 4, Gl.RGBA8, width, rows)
            gl.framebufferRenderbuffer(Gl.FRAMEBUFFER, Gl.COLOR_ATTACHMENT0, Gl.RENDERBUFFER, color)
            gl.bindRenderbuffer(Gl.RENDERBUFFER, depth)
            gl.renderbufferStorageMultisample(Gl.RENDERBUFFER, 4, Gl.DEPTH_COMPONENT24, width, rows)
            gl.framebufferRenderbuffer(Gl.FRAMEBUFFER, Gl.DEPTH_ATTACHMENT, Gl.RENDERBUFFER, depth)
            check(gl.framebufferComplete(Gl.FRAMEBUFFER)) { "este aparelho não desenha com quatro amostras" }
            gl.bindFramebuffer(Gl.FRAMEBUFFER, smooth)
            gl.bindRenderbuffer(Gl.RENDERBUFFER, smoothColor)
            gl.renderbufferStorage(Gl.RENDERBUFFER, Gl.RGBA8, width, rows)
            gl.framebufferRenderbuffer(Gl.FRAMEBUFFER, Gl.COLOR_ATTACHMENT0, Gl.RENDERBUFFER, smoothColor)
            check(gl.framebufferComplete(Gl.FRAMEBUFFER)) { "este aparelho não junta as quatro amostras" }
        }

        /** Chama [body] uma vez por faixa, com a linha da imagem em que ela começa. */
        inline fun draw(body: (from: Int) -> Unit) {
            for (from in 0 until height step rows) {
                val high = min(rows, height - from)
                gl.bindFramebuffer(Gl.FRAMEBUFFER, rough)
                gl.viewport(0, -from, width, height)
                gl.clear(Gl.COLOR_BUFFER_BIT or Gl.DEPTH_BUFFER_BIT)
                body(from)
                // O OpenGL ES só junta amostras no mesmo lugar em que elas estão. Levar a faixa até a linha dela é outra cópia.
                copy(rough, smooth, 0, high)
                gl.invalidateFramebuffer(Gl.READ_FRAMEBUFFER, Gl.DEPTH_ATTACHMENT)
                gl.invalidateFramebuffer(Gl.READ_FRAMEBUFFER, Gl.COLOR_ATTACHMENT0)
                copy(smooth, resolved.framebuffer, from, high)
            }
        }

        private fun copy(source: Int, target: Int, at: Int, high: Int) {
            gl.bindFramebuffer(Gl.READ_FRAMEBUFFER, source)
            gl.bindFramebuffer(Gl.DRAW_FRAMEBUFFER, target)
            gl.blitFramebuffer(0, 0, width, high, 0, at, width, at + high, Gl.COLOR_BUFFER_BIT, Gl.NEAREST)
        }

        fun delete() {
            resolved.delete()
            gl.deleteFramebuffer(rough)
            gl.deleteFramebuffer(smooth)
            gl.deleteRenderbuffer(color)
            gl.deleteRenderbuffer(depth)
            gl.deleteRenderbuffer(smoothColor)
        }

        private companion object {
            /** Altura da faixa. Par, para cada quadra de pontos do sombreador continuar a mesma. */
            const val BAND = 256
        }
    }

    private companion object {
        const val RINGS = 150
        const val SPOKES = 180
        const val GRAINS = 28_672
        const val GRAIN_BYTES = 32

        /** O alto-falante cabe inteiro na área livre, com uma folga para a sombra. */
        const val FIT = 0.97f
        const val TILT = 0.60f

        /** Quanto a mais o alto-falante cresce em uma tela alta e livre. */
        const val CLOSER = 0.44f
        const val THROW = 0.115f
        const val SWAY = 0.075f
        const val SLOW_HZ = 6.0
        const val GROUPS = 4
        const val TOSS = 0.62f
        private const val HOMING = 26f

        /** Balanço do cone depois da batida: quatro vezes e meia por segundo. */
        const val SPRING = 28f
        const val STEPS_PER_SECOND = 120

        /** Acima desta frequência o cone, pesado, já não acompanha a onda inteira. */
        const val CUTOFF = 95.0
        val FILTER = (1.0 - exp(-2 * PI * CUTOFF / AudioEngine.SAMPLE_RATE)).toFloat()

        /** O corte do alto-falante, do centro para a borda. Medidas em raios; altura zero é a face da placa. */
        const val PROFILE = """
const float CAP = 0.255;     // fim da calota de alumínio
const float CONE = 0.700;    // fim do papel
const float ROLL = 0.852;    // fim da borracha
const float RIM = 0.985;     // fim do aro de metal
const float FLOOR = -0.250;  // fundo do cone

// Quanto cada ponto acompanha o cone: tudo dentro do papel, nada no aro, a borracha no meio.
float follows(float r) { return 1.0 - smoothstep(CONE, ROLL - 0.012, r); }

float profile(float r) {
  if (r < CAP) {
    float t = r / CAP;
    return FLOOR + 0.020 + 0.120 * sqrt(max(0.0, 1.0 - 0.93 * t * t)) - 0.0317;
  }
  if (r < CONE) {
    float t = (r - CAP) / (CONE - CAP);
    float ribs = 0.0032 * (cos((t - 0.42) * 62.0)) * smoothstep(0.30, 0.42, t) * (1.0 - smoothstep(0.72, 0.84, t));
    return mix(FLOOR, -0.012, pow(t, 0.82)) + ribs;
  }
  if (r < ROLL) {
    float t = (r - CONE) / (ROLL - CONE) * 2.0 - 1.0;
    float flat_ = 1.0 - smoothstep(0.86, 1.0, abs(t));
    return -0.012 + 0.062 * sqrt(max(0.0, 1.0 - t * t / 0.74)) * flat_;
  }
  if (r < RIM) {
    float t = (r - ROLL) / (RIM - ROLL);
    float inner = smoothstep(0.0, 0.16, t), outer = 1.0 - smoothstep(0.84, 1.0, t);
    return t < 0.5 ? mix(-0.012, 0.040, inner) : 0.040 * outer;
  }
  return 0.0;
}
float surface(float r, float push) { return profile(r) + push * follows(r); }
float slopeOf(float r, float push) {
  float inner = max(r - 0.0015, 0.0);
  return (surface(r + 0.0015, push) - surface(inner, push)) / (r + 0.0015 - inner);
}

// Câmera inclinada: de frente para a placa, um pouco abaixo. Devolve x e y de tela, em raios, e a proximidade.
vec3 project(vec3 p, vec2 tilt) {
  float y = p.y * tilt.x - p.z * tilt.y;
  float near = p.y * tilt.y + p.z * tilt.x;
  float k = 1.0 / (1.0 - near * 0.17);
  return vec3(p.x * k, y * k, near);
}
"""

        /** Segundos de silêncio até a areia voltar para os anéis do repouso: em uma pausa entre duas notas ela não sai do lugar. */
        const val TIDY_AFTER = 0.45f

        const val SIMULATE = """
struct Grain { vec4 place; vec4 speed; };  // x, y, z, no ar há quanto tempo | vx, vy, vz, agitação
layout(std430, binding = 0) buffer Grains { Grain grains[]; };
uniform int uFrame, uReset, uCoveredCount, uCoveredBefore, uOpens;
uniform float uDt, uShiver, uEnergy, uFit, uFitBefore, uToss, uHoming, uTidy;
uniform vec4 uRings, uShares;
uniform vec2 uPush, uTilt, uTiltBefore;
uniform vec4 uCovered[${StageSettings.COVERS * 2}];  // as de agora e, depois delas, as do passo anterior
uniform vec3 uTouch;
const float G = 2.7;

// Onde o grão descansa: os dois anéis que uma nota média deixa no papel, e poucos fora deles.
float restingAt(uint i) {
  uint own = pcg(i * 4211u + 17u);
  float nature = rand(own);
  float bell = strays(rand(own)) * cos(6.2831853 * rand(own));
  float far = nature < 0.74 ? mix(CAP, CONE, 0.21) + 0.021 * bell : mix(CAP, CONE, 0.87) + 0.007 * bell;
  if (nature > 0.980) far = mix(CAP, CONE, sqrt(rand(own)));
  far = max(far, CAP + 0.012);
  return nature > 0.994 ? CAP * (0.17 + 0.05 * bell) : far;
}

// Atrás de um texto, agora ou, com [then] 1, no passo anterior.
bool hidden(vec3 at, int then) {
  vec2 seen = then == 0 ? project(at, uTilt).xy * uFit : project(at, uTiltBefore).xy * uFitBefore, outward;
  int first = then * ${StageSettings.COVERS}, count = then == 0 ? uCoveredCount : uCoveredBefore;
  for (int n = first; n < first + count; ++n) if (buried(seen, uCovered[n], outward) > 0.0) return true;
  return false;
}

// Os ângulos deste grão, sempre os mesmos e na mesma ordem: ele mora no primeiro que não fica atrás de um texto.
uint homes(uint i) { return pcg(i * 6133u + 41u); }

vec2 facing(inout uint s) {
  float turn = rand(s) * 6.2831853;
  return vec2(cos(turn), sin(turn));
}

// O grão atrás de um texto passa para outro ponto do mesmo anel. Quando o texto sai, voltam só os que moravam ali: sem isso, o anel ficaria
// com uma falha até alguma areia passar por ela.
void goAround(uint i, inout vec4 g, inout vec4 v) {
  bool behind = hidden(g.xyz, 0);
  if (!behind && uOpens == 0) return;
  uint s = homes(i);
  for (int n = 0; n < 4; ++n) {
    vec3 at = vec3(facing(s) * length(g.xy), g.z);
    if (!behind && !hidden(at, 1)) return;
    if (hidden(at, 0)) continue;
    g.xy = at.xy;
    v.xy = vec2(0.0);
    return;
  }
}

void main() {
  uint i = gl_GlobalInvocationID.x;
  uint s = pcg(i * 1973u + uint(uFrame) * 26699u);
  uint own = pcg(i * 7919u + 13u);
  float nature = rand(own), nature2 = rand(own), pick = rand(own);
  float circles = pick < uShares.x ? uRings.x : pick < uShares.y ? uRings.y : pick < uShares.z ? uRings.z : uRings.w;
  if (uReset == 1) {
    uint first = homes(i);
    vec2 at = facing(first) * restingAt(i);
    grains[i].place = vec4(at, surface(length(at), uPush.x), 0.0);
    grains[i].speed = vec4(0.0);
    return;
  }
  vec4 g = grains[i].place, v = grains[i].speed;
  float r = length(g.xy) + 1e-5;
  vec2 away = g.xy / r;
  float ground = surface(r, uPush.x), lift = uPush.y * follows(r);

  v.z -= G * uDt;
  g.xyz += v.xyz * uDt;
  r = length(g.xy) + 1e-5;
  ground = surface(r, uPush.x);
  bool landed = g.z <= ground + 1e-4;
  if (landed) {
    g.z = ground;
    float hit = lift - v.z;  // positivo quando a superfície vem de encontro ao grão
    float slope = slopeOf(r, uPush.x);
    if (hit > 0.12 && uTidy < 0.5) {
      // O papel não é liso: parte do choque vira movimento de lado.
      float turn = rand(s) * 6.2831853;
      hit = min(hit, 1.2);
      v.xy += vec2(cos(turn), sin(turn)) * hit * 0.32 * uToss * rand(s);
      // O grão não sai mais rápido que isto, senão uma onda quadrada esvaziaria o cone.
      v.z = min(lift, uToss) + hit * (0.04 + 0.20 * nature * rand(s));
    } else {
      v.z = lift;
    }
    // Escorrega para o fundo só onde é íngreme demais para ficar parado, e menos do que a física pediria: a areia tem que durar.
    // Parada, a areia se segura mais do que tremendo: sem isso ela escorreria devagar para sempre.
    float steep = abs(slope) - mix(0.82, 0.62, smoothstep(0.0, 0.4, uEnergy));
    // No sulco em volta da calota as duas paredes descem: quem chegou lá parou, em vez de ficar indo de uma para a outra.
    steep *= smoothstep(0.004, 0.016, abs(r - CAP));
    if (steep > 0.0) v.xy -= away * sign(slope) * steep * G * 0.55 * uDt;
    v.xy *= exp(-uDt * mix(9.0, 20.0, nature2));

    // Agudo: o papel treme em anéis e a areia corre para os círculos que não se movem.
    if (uShiver > 0.02 && r < ROLL) {
      float k = 3.14159265 * circles / (CONE - CAP);
      float u = cos((r - CAP) * k + 0.6);
      float shake = abs(u) * uShiver;
      float grip = mix(0.02, 0.09, nature * nature);
      if (shake > grip && rand(s) < uDt * 60.0) {
        float turn = rand(s) * 6.2831853, kick = sqrt(shake - grip);
        v.xy += vec2(cos(turn), sin(turn)) * kick * rand(s) * min(0.20, 0.55 / k);
        v.z += kick * (0.15 + 0.35 * rand(s)) * min(1.0, 6.0 / k + 0.25);
      }
      float du = -sin((r - CAP) * k + 0.6) * k;
      float home = clamp(-u / (abs(du) + 0.3 * k) * sign(du), -1.0, 1.0);
      if (shake > grip) v.xy += away * home * uDt * uHoming;
    }
  }
  // O som acabou: em saltos curtos, cada grão volta para o anel em que descansa. Onde caísse ele ficaria, e o cone pareceria sujo.
  if (uTidy > 0.5 && landed) {
    float far = restingAt(i);
    v.xy = vec2(0.0);  // escorregando, ele passaria do anel em que acabou de cair
    if (abs(far - r) > 0.006 && rand(s) < uDt * 9.0) {
      // O papel é curvo, e a calota e a borracha são altas: um arco baixo bateria nelas, e o grão pararia fora do lugar.
      float over = min(r, far) < CAP + 0.02 ? 0.14 : r > CONE ? 0.26 : 0.0;
      float time = 0.10 + 0.10 * rand(s) + 0.40 * min(abs(far - r), 0.6) + over;
      v.xy = away * (far - r) / time;
      v.z = (surface(far, uPush.x) - ground) / time + 0.5 * G * time;
      g.z += 2e-4;
    }
  }
  vec2 d = g.xy - uTouch.xy;
  float near = exp(-dot(d, d) / 0.018) * uTouch.z;
  // Cada grão tem o seu atrito: a clareira aberta pelo dedo fica com a borda solta, e não recortada.
  if (near > mix(0.02, 0.75, nature * nature2)) {
    v.xy += normalize(d + 1e-4) * near * uDt * 14.0;
    if (landed && rand(s) < uDt * 50.0 * near) v.z += near * rand(s) * 0.5;
  }

  // Quem foi parar fora do cone volta aos poucos; no silêncio, tudo fica onde caiu.
  bool lost = landed && r > CONE + 0.05 && nature > 0.05 && rand(s) < uDt * uEnergy * 1.8;
  // No fundo do cone a areia se amontoa: um pouco dela volta para o alto do papel.
  if (landed && uEnergy > 0.5 && r < CAP + 0.06 && r > CAP - 0.02 && rand(s) < uDt * 0.5) lost = true;
  if (lost) {
    float far = mix(CAP + 0.05, CONE + 0.08, sqrt(rand(s)));
    g.xy = facing(s) * far;
    g.z = surface(far, uPush.x);
    v = vec4(0.0, 0.0, lift, 0.0);
  }
  goAround(i, g, v);
  float stir = clamp(length(v.xy) * 2.0 + (g.z - ground) * 9.0, 0.0, 1.0);
  v.w += (stir - v.w) * (1.0 - exp(-uDt * (stir > v.w ? 18.0 : 3.0)));
  grains[i].place = g;
  grains[i].speed = v;
}
"""

        const val BODY_VERTEX = """
layout(location = 0) in vec2 aSpot;  // raio de 0 a 1 e ângulo
uniform float uPush;
uniform vec2 uTilt, uZoom;
out vec3 vAt;
void main() {
  // Mais anéis onde o perfil dobra.
  float t = aSpot.x;
  float r = t < 0.20 ? t / 0.20 * CAP : t < 0.50 ? mix(CAP, CONE, (t - 0.20) / 0.30)
          : t < 0.80 ? mix(CONE, ROLL, (t - 0.50) / 0.30) : mix(ROLL, RIM, (t - 0.80) / 0.20);
  vec3 p = vec3(cos(aSpot.y) * r, sin(aSpot.y) * r, surface(r, uPush));
  vAt = p;
  vec3 q = project(p, uTilt);
  gl_Position = vec4(q.x * uZoom.x, -q.y * uZoom.y, -q.z * 0.4, 1.0);
}
"""

        const val BODY_FRAGMENT = """
in vec3 vAt;
out vec4 oColor;
uniform float uPush, uPixel, uDark, uDrive, uShiver, uRings;
uniform vec2 uTilt, uFrom;
uniform vec3 uTint;
const vec3 LAMP = vec3(-0.40, -0.62, 0.675);

float fibers(vec2 p) {
  // Polpa de papel prensada: fios curtos em todas as direções.
  float n = 0.0;
  for (int i = 0; i < 4; ++i) {
    float a = float(i) * 0.83 + 0.3;
    vec2 q = mat2(cos(a), sin(a), -sin(a), cos(a)) * p + float(i) * 7.3;
    n += noise2(q * vec2(34.0, 230.0));
  }
  return n * 0.25;
}
float softbox(vec3 d) {
  // O estúdio que o metal reflete: uma janela larga no alto à esquerda e um rebatedor fraco do outro lado.
  float big = smoothstep(0.20, 0.95, dot(d, normalize(vec3(-0.45, -0.70, 0.62))));
  float low = smoothstep(0.55, 1.0, dot(d, normalize(vec3(0.62, 0.55, 0.56))));
  return big * big + 0.16 * low;
}
// Metal torneado: os riscos em círculo espalham o brilho em raios.
float turned(vec3 n, vec3 view, vec2 round_, float power) {
  vec3 h = normalize(LAMP + view);
  vec3 t = normalize(vec3(round_, 1e-5));
  float across = dot(t, h);
  return pow(sqrt(max(0.0, 1.0 - across * across)), power) * smoothstep(-0.1, 0.5, dot(n, LAMP));
}

void main() {
  float r = length(vAt.xy);
  vec2 out_ = vAt.xy / max(r, 1e-4), round_ = vec2(-out_.y, out_.x);
  float slope = slopeOf(r, uPush);
  vec3 n = normalize(vec3(-out_ * slope, 1.0));
  vec3 view = normalize(vec3(0.0, uTilt.y, uTilt.x));
  bool dark = uDark > 0.5;

  // Sombra do aro dentro do cone e da calota no papel: contas exatas com círculo e esfera.
  vec2 over = vAt.xy + LAMP.xy / LAMP.z * (0.040 - vAt.z);
  float lit = r < ROLL + 0.02 ? 1.0 - smoothstep(ROLL - 0.030, ROLL + 0.055, length(over)) : 1.0;
  vec3 heart = vec3(0.0, 0.0, FLOOR + 0.108 + uPush - 0.330) - vAt;
  float ahead = dot(heart, LAMP), wide = sqrt(max(0.0, dot(heart, heart) - ahead * ahead));
  if (r > CAP) lit *= mix(1.0, smoothstep(0.285, 0.365, wide), step(0.0, ahead));
  float sun = max(dot(n, LAMP), 0.0);
  // Quanto do céu o ponto enxerga: menos no fundo do cone e nas dobras.
  float open_ = mix(0.42, 1.0, smoothstep(-0.27, 0.02, vAt.z - uPush * 0.6));
  open_ *= 1.0 - 0.55 * exp(-abs(r - CAP) / 0.018) - 0.45 * exp(-abs(r - CONE) / 0.012) - 0.50 * exp(-abs(r - ROLL) / 0.010);

  vec3 c;
  if (r < CAP) {
    float groove = noise2(vec2(r * 900.0, 3.0)) * 0.6 + noise2(vec2(r * 260.0, 9.0)) * 0.4;
    float streak = turned(n, view, round_, 26.0) * (0.72 + 0.56 * groove);
    vec3 mirror = reflect(-view, n);
    float base = dark ? 0.050 : 0.36;
    c = vec3(0.97, 0.985, 1.0) * (base * (0.35 + 0.65 * open_) * (0.55 + 0.75 * sun * lit) * (0.92 + 0.16 * groove)
        + (dark ? 0.24 : 0.46) * streak * (0.35 + 0.65 * lit) + (dark ? 0.055 : 0.16) * softbox(mirror));
    float lip = smoothstep(CAP - 0.016, CAP - 0.004, r);
    c *= 1.0 - 0.45 * lip;
  } else if (r < CONE) {
    float pulp = fibers(vAt.xy), blotch = noise2(vAt.xy * 9.0) * 0.6 + noise2(vAt.xy * 23.0) * 0.4;
    float speck = smoothstep(0.86, 0.99, hash21(floor(vAt.xy * 420.0)));
    // No agudo o papel treme em anéis finos, que a luz rasante mostra.
    float k = 3.14159265 * uRings / (CONE - CAP);
    float wave = sin((r - CAP) * k + 0.6) * uShiver;
    vec3 m = normalize(n + vec3(out_ * wave * 0.10, 0.0) + vec3((pulp - 0.5) * 0.30, (blotch - 0.5) * 0.16, 0.0));
    sun = max(dot(m, LAMP), 0.0);
    vec3 paper = dark ? vec3(0.036, 0.0345, 0.032) : vec3(0.50, 0.49, 0.465);
    paper *= 0.70 + 0.62 * pulp + 0.16 * (blotch - 0.5);
    paper += (dark ? 0.020 : -0.10) * speck;
    c = paper * (sun * lit * 1.55 + open_ * 0.50);
    c += paper * uTint * uDrive * (dark ? 0.75 : 0.22) * open_;
    float graze = 1.0 - max(dot(m, view), 0.0);
    c += graze * graze * graze * (dark ? 0.018 : 0.06) * lit;
    // Cola escura onde o papel encontra a calota e a borracha.
    c *= 1.0 - 0.55 * (1.0 - smoothstep(CAP + 0.004, CAP + 0.020, r)) - 0.35 * smoothstep(CONE - 0.014, CONE - 0.003, r);
  } else if (r < ROLL) {
    float skin = noise2(vAt.xy * 260.0) - 0.5;
    vec3 m = normalize(n + vec3(skin * 0.05, -skin * 0.05, 0.0));
    vec3 h = normalize(LAMP + view);
    float sheen = pow(max(dot(m, h), 0.0), 26.0) * lit;
    vec3 mirror = reflect(-view, m);
    vec3 rubber = dark ? vec3(0.0105, 0.0108, 0.0115) : vec3(0.030, 0.031, 0.034);
    c = rubber * (0.45 * open_ + 1.1 * sun * lit) + (dark ? 0.060 : 0.105) * sheen + (dark ? 0.018 : 0.040) * softbox(mirror) * open_;
  } else {
    float groove = noise2(vec2(r * 760.0, 5.0)) * 0.6 + noise2(vec2(r * 210.0, 2.0)) * 0.4;
    float streak = turned(n, view, round_, 34.0) * (0.70 + 0.60 * groove);
    vec3 mirror = reflect(-view, n);
    float base = dark ? 0.016 : 0.36;
    c = vec3(0.97, 0.985, 1.0) * (base * (0.45 + 0.75 * sun) * (0.90 + 0.20 * groove) + (dark ? 0.15 : 0.40) * streak * streak
        + (dark ? 0.060 : 0.18) * softbox(mirror)) * mix(0.55, 1.0, open_);
    // Oito parafusos sextavados.
    float slice = 6.2831853 / 8.0;
    float turn = heading(vAt.xy) + slice * 0.5;
    float which = floor(turn / slice);
    float mid = (which + 0.5) * slice - slice * 0.5;
    vec2 q = vAt.xy - vec2(cos(mid), sin(mid)) * (ROLL + RIM) * 0.5;
    float d = length(q), aa = uPixel * 1.2;
    float head = 1.0 - smoothstep(0.030 - aa, 0.030 + aa, d);
    float well = 1.0 - smoothstep(0.0, 0.010, d - 0.031);
    c *= 1.0 - 0.60 * well * (1.0 - head);
    float spin = which * 1.7 + 0.4;
    vec2 e = abs(mat2(cos(spin), sin(spin), -sin(spin), cos(spin)) * q);
    float hex = max(e.x * 0.866 + e.y * 0.5, e.y) - 0.0145;
    vec2 bev = q / max(d, 1e-4) * smoothstep(0.018, 0.030, d);
    float face = 0.55 + 0.75 * max(dot(normalize(vec3(bev, 1.0)), LAMP), 0.0);
    vec3 steel = vec3(dark ? 0.060 : 0.46) * face * (0.85 + 0.3 * noise2(vec2(d * 1500.0, which)));
    steel += (dark ? 0.10 : 0.25) * pow(max(dot(normalize(vec3(bev, 1.0)), normalize(LAMP + view)), 0.0), 40.0);
    float hole = 1.0 - smoothstep(-aa, aa, hex);
    steel *= mix(1.0, 0.16 + 0.30 * smoothstep(-0.004, 0.012, dot(q, vec2(0.5, 0.8))), hole);
    c = mix(c, steel, head);
  }
  oColor = vec4(toScreen(c, gl_FragCoord.xy + uFrom), 1.0);
}
"""

        /** Cola o alto-falante na placa, com a sombra que o aro faz nela. */
        const val PASTE_FRAGMENT = """
in vec2 vUv;
out vec4 oColor;
uniform sampler2D uBody;
uniform float uDark, uFlat;
uniform vec2 uSpan;
void main() {
  vec4 body = texture(uBody, vUv);
  vec2 q = (vec2(vUv.x, 1.0 - vUv.y) * 2.0 - 1.0) * uSpan;
  vec2 d = (q - vec2(0.012, 0.028)) / vec2(0.985, 0.985 * uFlat);
  float shade = (1.0 - smoothstep(0.965, 1.055, length(d))) * (uDark > 0.5 ? 0.80 : 0.42);
  oColor = vec4(body.rgb, body.a + (1.0 - body.a) * shade);
}
"""

        const val NOTES = "uniform vec4 uNotes[16];\n"

        const val GRAIN_VERTEX = """
layout(location = 0) in vec4 aPlace;
layout(location = 1) in vec4 aSpeed;
uniform vec2 uSize, uCenter, uTilt;
uniform vec3 uResting, uAwake;
uniform vec4 uShares;
uniform float uScale, uPush, uGrain, uDark, uEnergy, uFit;
uniform int uCoveredCount;
uniform vec4 uCovered[${StageSettings.COVERS}];
out vec3 vColor;
out float vAlpha;

void main() {
  uint s = pcg(uint(gl_VertexID) * 9781u + 77u);
  float r1 = rand(s), r2 = rand(s), r3 = rand(s), r4 = rand(s);
  float size = uGrain * mix(0.70, 1.80, r1 * r1 * r1);
  float stretch = uDark > 0.5 ? mix(1.0, 1.4, r2) : mix(2.0, 5.0, r2 * r2);
  float r = length(aPlace.xy);
  float ground = surface(r, uPush), up = max(0.0, aPlace.z - ground);
  vec3 p = aPlace.xyz;
  if (uShadow > 0.5) {
    // A sombra cai longe do grão tanto quanto ele está alto.
    p.xy += vec2(0.40, 0.62) / 0.675 * up;
    p.z = surface(length(p.xy), uPush);
    vColor = vec3(0.0);
    vAlpha = (uDark > 0.5 ? 0.65 : 0.30) / (1.0 + up * 22.0);
    size *= 1.0 + up * 5.0;
  } else {
    float shade = mix(1.0, 0.52, (1.0 - smoothstep(-0.25, 0.0, ground - uPush)) * step(r, CONE) * (1.0 - min(1.0, up * 6.0)));
    uint own = pcg(uint(gl_VertexID) * 7919u + 13u);
    rand(own); rand(own);
    float pick = rand(own);
    int group = pick < uShares.x ? 0 : pick < uShares.y ? 1 : pick < uShares.z ? 2 : 3;
    vec3 tint = noteOf(group, turnAt((r - CAP) / (ROLL - CAP), rand(s)));
    vec3 awake = mix(uAwake, tint, 0.64 + 0.32 * aSpeed.w);
    vColor = mix(uResting, awake, uEnergy * (0.74 + 0.26 * aSpeed.w)) * mix(0.62, 1.16, r4) * mix(1.0, shade, uDark > 0.5 ? 1.0 : 0.3);
    vAlpha = 1.0;
  }
  vec3 q = project(p, uTilt);
  size *= 1.0 + q.z * 0.35;
  vec2 px = uCenter + q.xy * uScale;
  if (uShadow > 0.5) {
    px += vec2(0.35, 0.75) * uGrain * 0.55;
    for (int n = 0; n < uCoveredCount; ++n) {
      vec2 outward;
      vAlpha *= 1.0 - smoothstep(-0.03, 0.02, buried(q.xy * uFit, uCovered[n], outward));
    }
  }
  putGrain(px, uSize, size, stretch, r3 * 6.2831853, r2 * 6.2831853);
}
"""
    }
}
