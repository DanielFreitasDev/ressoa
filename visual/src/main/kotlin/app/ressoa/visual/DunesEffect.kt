package app.ressoa.visual

import app.ressoa.theory.Role
import app.ressoa.theory.SectionKind
import app.ressoa.visual.gl.Clearing
import app.ressoa.visual.gl.FullScreen
import app.ressoa.visual.gl.Gl
import app.ressoa.visual.gl.GlPlate
import app.ressoa.visual.gl.GlProgram
import app.ressoa.visual.gl.GlProgram.Companion.GROUP
import app.ressoa.visual.gl.Glsl
import app.ressoa.visual.gl.GrainArt
import app.ressoa.visual.gl.RenderTexture
import app.ressoa.visual.gl.SandSkin
import app.ressoa.visual.gl.floatBuffer
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/**
 * Dunas: o espectro ergue dunas de areia, e o ritmo é o vento que as leva.
 *
 * Do grave, à esquerda, ao agudo, à direita, cada duna sobe onde o som é forte. Ela tem o corte de uma duna de verdade: a subida mansa do
 * lado do vento e, do outro, a areia caindo no ângulo em que ela para de escorregar. A parte alta anda mais devagar que a baixa, e por isso
 * a crista se curva em volta de cada nota. Uma duna nasce no alto enquanto o som soa, guarda a forma e a cor daquele instante e desce a
 * placa a cada batida. Depois do silêncio a areia dormida acorda em onda, do alto para baixo: cada duna copia o som de um instante.
 */
class DunesEffect : GlEffect {
    override val id = EffectId.DUNES

    private lateinit var gl: Gl
    private lateinit var screen: FullScreen
    private lateinit var plate: GlPlate
    private lateinit var raise: GlProgram
    private lateinit var light: GlProgram
    private lateinit var sand: GlProgram
    private lateinit var blow: GlProgram
    private lateinit var grains: GlProgram
    private lateinit var line: GlProgram
    private lateinit var ridge: RenderTexture
    private var relief: RenderTexture? = null
    private var lit: RenderTexture? = null
    private var profile = 0
    private var meshArray = 0
    private var meshBuffer = 0
    private var indexBuffer = 0
    private var indexCount = 0
    private var grainArray = 0
    private var grainBuffer = 0
    private var width = 0
    private var height = 0
    private var frameIndex = 0
    private var fresh = true

    private val space = StageSpace()

    /** Altura e cor de cada duna em cada coluna: é a memória do espectro. Ela passa das duas bordas da tela, como a areia. */
    private val crest = FloatArray(DUNES * COLUMNS)
    private val shade = FloatArray(DUNES * COLUMNS * 3)
    private val texels = floatBuffer(DUNES * COLUMNS * 4)

    /** A crista mais alta de agora: dela para cima nada faz sombra. */
    private var tallest = 0f

    /** Quem já acordou desde o último silêncio, e há quanto tempo o som voltou. */
    private val awake = BooleanArray(DUNES)
    private var soundFor = 0f

    /** O que soa agora, por coluna, já sem os degraus das faixas. */
    private val live = FloatArray(COLUMNS)
    private val rough = FloatArray(COLUMNS)
    private val wide = FloatArray(COLUMNS)
    private val hue = FloatArray(COLUMNS * 3)
    private val weight = FloatArray(COLUMNS)
    private var loudest = 0.2f
    private var strongest = FAINTEST

    /** Onde está a duna de cada linha da textura, em distância já soprada, e o sorteio da curva dela. */
    private val born = FloatArray(DUNES)
    private val places = FloatArray(DUNES * 4)
    private var newest = 0
    private var count = 0
    private var travel = 0f
    private var sinceBirth = 0f

    private val wrinkles = Wrinkles()

    private var wind = 0f
    private var gust = 0f
    private var beats = -1
    private var sections = -1
    private var swell = 0f
    private var energy = 0f
    private var quiet = 0f

    override val resting: Boolean get() = !fresh && quiet > 6f

    override fun create(gl: Gl) {
        this.gl = gl
        screen = FullScreen(gl)
        plate = GlPlate(gl, screen)
        line = GlProgram.draw(gl, FullScreen.VERTEX, Glsl.RANDOM + CREST + RIDGE_FRAGMENT)
        ridge = RenderTexture(gl, RIDGE_POINTS, DUNES, Gl.RGBA16F)
        raise = GlProgram.draw(gl, FullScreen.VERTEX, Glsl.RANDOM + GrainArt.BURIED + Clearing.GLSL + VIEW + CREST + RAISE_FRAGMENT)
        light = GlProgram.draw(gl, FullScreen.VERTEX, GrainArt.BURIED + Clearing.GLSL + VIEW + LIGHT_FRAGMENT)
        sand = GlProgram.draw(
            gl, Glsl.RANDOM + VIEW + SAND_VERTEX,
            Glsl.RANDOM + Glsl.OUTPUT + GrainArt.BURIED + Clearing.GLSL + SandSkin.GLSL + VIEW + SAND_FRAGMENT,
        )
        blow = GlProgram.compute(gl, Glsl.RANDOM + GrainArt.BURIED + Clearing.GLSL + VIEW + CREST + BLOW)
        grains = GlProgram.draw(gl, Glsl.RANDOM + GrainArt.PUT + VIEW + GRAIN_VERTEX, Glsl.OUTPUT + GrainArt.FRAGMENT)
        profile = gl.genTexture()
        gl.bindTexture(Gl.TEXTURE_2D, profile)
        gl.texStorage2D(Gl.TEXTURE_2D, 1, Gl.RGBA16F, COLUMNS, DUNES)
        gl.texParameteri(Gl.TEXTURE_2D, Gl.TEXTURE_MIN_FILTER, Gl.LINEAR)
        gl.texParameteri(Gl.TEXTURE_2D, Gl.TEXTURE_MAG_FILTER, Gl.LINEAR)
        gl.texParameteri(Gl.TEXTURE_2D, Gl.TEXTURE_WRAP_S, Gl.CLAMP_TO_EDGE)
        gl.texParameteri(Gl.TEXTURE_2D, Gl.TEXTURE_WRAP_T, Gl.CLAMP_TO_EDGE)
        buildMesh()
        grainBuffer = gl.genBuffer()
        gl.bindBuffer(Gl.SHADER_STORAGE_BUFFER, grainBuffer)
        gl.bufferData(Gl.SHADER_STORAGE_BUFFER, GRAINS * GRAIN_BYTES, Gl.DYNAMIC_COPY)
        grainArray = gl.genVertexArray()
        gl.bindVertexArray(grainArray)
        gl.bindBuffer(Gl.ARRAY_BUFFER, grainBuffer)
        for (i in 0 until 3) {
            gl.enableVertexAttribArray(i)
            gl.vertexAttribPointer(i, 4, Gl.FLOAT, false, GRAIN_BYTES, i * 16)
        }
        gl.bindVertexArray(0)
    }

    /** As linhas da malha vão do fundo para a frente: a duna da frente cobre a de trás sem precisar de profundidade. */
    private fun buildMesh() {
        val vertices = floatBuffer((ACROSS + 1) * (DEEP + 1) * 2)
        for (y in 0..DEEP) for (x in 0..ACROSS) vertices.put(x.toFloat() / ACROSS).put(y.toFloat() / DEEP)
        vertices.flip()
        indexCount = ACROSS * DEEP * 6
        val indices = ByteBuffer.allocateDirect(indexCount * 4).order(ByteOrder.nativeOrder()).asIntBuffer()
        for (y in 0 until DEEP) for (x in 0 until ACROSS) {
            val i = y * (ACROSS + 1) + x
            val j = i + ACROSS + 1
            indices.put(i).put(i + 1).put(j).put(i + 1).put(j + 1).put(j)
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
        relief?.delete()
        lit?.delete()
        // O relevo é liso: um ponto a cada três da tela basta, e a areia fina entra depois, na cor.
        val w = (width / 3).coerceAtLeast(64)
        val h = (height / 3).coerceAtLeast(64)
        relief = RenderTexture(gl, w, h, Gl.RGBA16F)
        lit = RenderTexture(gl, w, h, Gl.RGBA16F)
        fresh = true
    }

    override fun draw(frame: SoundFrame, settings: StageSettings, framebuffer: Int) {
        val dt = settings.pace(frame)
        space.fit(settings, width, height, bleeds = true)
        if (fresh) settle(settings)
        listen(frame, settings, dt)
        blowWind(frame, settings, dt)
        wrinkles.follow(frame, settings.reduced, dt)
        shape(settings, dt)
        upload()
        val first = fresh
        fresh = false

        gl.disable(Gl.BLEND)
        gl.disable(Gl.DEPTH_TEST)
        drawRidges()
        drawRelief(settings)
        drawLight(settings)
        fly(settings, dt, first)
        plate.draw(settings, space, settings.theme.grainColor, 0f, framebuffer)
        gl.enable(Gl.BLEND)
        gl.blendFunc(Gl.ONE, Gl.ONE_MINUS_SRC_ALPHA)
        drawSand(settings)
        drawGrains(settings)
        gl.disable(Gl.BLEND)
    }

    /** Antes do primeiro som a placa já tem areia, em ondas baixas e sem cor. */
    private fun settle(settings: StageSettings) {
        travel = 0f
        newest = 0
        sinceBirth = 0f
        for (age in 0 until DUNES) {
            val k = (DUNES - age) % DUNES
            born[k] = -age * SPACING
            places[k * 4 + 2] = (k * 53 % 97).toFloat()
            for (c in 0 until COLUMNS) crest[k * COLUMNS + c] = asleep(k, c)
        }
        val g = settings.theme.grainRestingColor
        for (i in 0 until DUNES * COLUMNS) {
            shade[i * 3] = g.r
            shade[i * 3 + 1] = g.g
            shade[i * 3 + 2] = g.b
        }
    }

    private fun asleep(dune: Int, column: Int): Float {
        val x = (column - PAD).toFloat() / PITCHES
        return 0.20f + 0.09f * sin(x * 5.1f + dune * 2.4f) + 0.06f * sin(x * 11.7f - dune * 1.3f)
    }

    /** Altura e cor de agora em cada coluna. */
    private fun listen(frame: SoundFrame, settings: StageSettings, dt: Float) {
        val loud = frame.level > 0.01f
        energy += ((if (loud) 1f else 0f) - energy) * (1f - exp(-dt / if (loud) 0.18f else 0.9f))
        quiet = if (loud || settings.touchForce > 0f) 0f else quiet + dt
        var top = 0f
        for (b in frame.bands) top = max(top, b)
        loudest = max(max(top, 0.25f), loudest * exp(-dt / 3f))
        for (c in 0 until COLUMNS) {
            // Fora da tela o relevo é o espelho do de dentro: assim ele chega à borda sem dobra.
            val pitch = c - PAD
            val inside = if (pitch < 0) -1 - pitch else if (pitch >= PITCHES) 2 * PITCHES - 1 - pitch else pitch
            val at = (inside + 0.5f) * SoundFrame.BANDS / PITCHES - 0.5f
            val b = at.toInt().coerceIn(0, SoundFrame.BANDS - 2)
            val v = frame.bands[b] + (frame.bands[b + 1] - frame.bands[b]) * (at - b).coerceIn(0f, 1f)
            // O contraste separa as notas do fundo: sem ele o espectro inteiro viraria um platô.
            rough[c] = if (loud) (v / loudest).pow(2.4f) * min(1f, 0.45f + loudest * 0.7f) else 0f
        }
        // Alisado, o espectro vira morro, e não degrau.
        for (c in 0 until COLUMNS) {
            var sum = 0f
            var total = 0f
            for (d in -BLUR..BLUR) {
                val k = (c + d).coerceIn(0, COLUMNS - 1)
                val w = exp(-d * d / 130f)
                sum += rough[k] * w
                total += w
            }
            // O morro largo guarda menos altura que o pico de onde ele saiu.
            wide[c] = min(1f, sum / total * 2.0f)
        }
        // De lado a areia também escorrega: nenhum morro fica mais íngreme do que ela consegue parar.
        for (c in 1 until COLUMNS) wide[c] = max(wide[c], wide[c - 1] - STEEPEST)
        for (c in COLUMNS - 2 downTo 0) wide[c] = max(wide[c], wide[c + 1] - STEEPEST)
        for (c in 0 until COLUMNS) {
            val v = wide[c]
            live[c] += (v - live[c]) * (1f - exp(-dt / if (v > live[c]) 0.045f else 0.22f))
        }
        colorize(frame, settings, dt)
    }

    /** Cada nota tinge a areia na altura dela; onde nenhuma soa, a areia fica da cor da areia. */
    private fun colorize(frame: SoundFrame, settings: StageSettings, dt: Float) {
        weight.fill(0f)
        rough.fill(0f)
        // No claro o grão com som é quase preto, e uma duna inteira dele pesa mais que as notas: ali a areia segue no tom do silêncio.
        val sand = if (settings.theme.isDark) settings.theme.grainColor else settings.theme.grainRestingColor
        val a = 1f - exp(-dt / 0.09f)
        for (c in 0 until COLUMNS) for (i in 0 until 3) hue[c * 3 + i] *= 1f - a
        // A nota mais forte de agora sempre pinta: em trecho calmo a cor seria a primeira coisa a sumir.
        strongest = max(FAINTEST, strongest * exp(-dt / 1.5f))
        for (i in 0 until frame.voiceCount) if (paints(frame.voices[i])) strongest = max(strongest, frame.voices[i].level)
        // A areia não tem cor e lava a das notas: ela pesa pouco na mistura.
        val plain = 0.03f
        for (c in 0 until COLUMNS) weight[c] = plain
        for (i in 0 until frame.voiceCount) {
            val v = frame.voices[i]
            if (!paints(v)) continue
            val at = columnOf(v.hz)
            for (c in max(0, (at - 2 * REACH).toInt())..min(COLUMNS - 1, (at + 3 * REACH).toInt())) weight[c] += tintOf(v, c - at)
        }
        for (c in 0 until COLUMNS) add(c, sand, a * plain / weight[c])
        for (i in 0 until frame.voiceCount) {
            val v = frame.voices[i]
            if (!paints(v)) continue
            val at = columnOf(v.hz)
            val color = settings.theme.frequency(v.hz)
            for (c in max(0, (at - 2 * REACH).toInt())..min(COLUMNS - 1, (at + 3 * REACH).toInt())) {
                add(c, color, a * tintOf(v, c - at) / weight[c])
            }
        }
    }

    private fun add(column: Int, c: LinearColor, k: Float) {
        hue[column * 3] += c.r * k
        hue[column * 3 + 1] += c.g * k
        hue[column * 3 + 2] += c.b * k
    }

    /** A nota pinta forte em volta dela e, mais fraco, para o lado do agudo, onde estão os harmônicos. */
    private fun tintOf(v: SoundVoice, away: Float): Float {
        val spread = if (away < 0f) REACH * 0.7f else REACH * 1.2f
        return v.level / strongest * exp(-(away / spread).pow(2))
    }

    /** O vento sopra com o volume e dá uma rajada em cada batida. Uma duna nova nasce quando a última já andou o bastante. */
    private fun blowWind(frame: SoundFrame, settings: StageSettings, dt: Float) {
        if (beats >= 0 && frame.beatCount != beats && frame.playing) gust = min(1.6f, gust + 0.75f + 0.25f * frame.beat)
        beats = frame.beatCount
        if (sections >= 0 && frame.sectionCount != sections && frame.section == SectionKind.DROP) swell = 1f
        sections = frame.sectionCount
        gust *= exp(-dt / 0.20f)
        swell *= exp(-dt / 1.6f)
        val calm = if (settings.reduced) 0.45f else 1f
        // Na subida o vento cresce e a areia corre; no drop ele empurra tudo de uma vez.
        val wanted = energy * frame.level.pow(0.5f) * (0.22f + 0.34f * frame.build) + gust * (0.95f + 0.7f * swell)
        wind += (wanted * calm - wind) * (1f - exp(-dt / 0.035f))
        travel += wind * dt
        sinceBirth += wind * dt
        if (sinceBirth >= SPACING) {
            sinceBirth -= SPACING
            newest = (newest + 1) % DUNES
            born[newest] = travel - sinceBirth
            places[newest * 4 + 2] = (++count * 37 % 101).toFloat()
            awake[newest] = true
            for (c in 0 until COLUMNS) crest[newest * COLUMNS + c] = 0f
        }
        if (travel > WRAP) {
            travel -= WRAP
            for (k in 0 until DUNES) born[k] -= WRAP
        }
    }

    private fun shape(settings: StageSettings, dt: Float) {
        val rise = 1f - exp(-dt / 0.055f)
        val sink = 1f - exp(-dt / 1.1f)
        val fade = 1f - exp(-dt / 1.4f)
        val sleep = settings.theme.grainRestingColor
        if (energy > 0.2f) soundFor += dt
        if (energy < 0.1f) {
            soundFor = 0f
            awake.fill(false)
        }
        for (k in 0 until DUNES) {
            val age = (travel - born[k]) / SPACING
            val waking = !awake[k] && soundFor > age * WAKE_EACH
            if (soundFor > age * WAKE_EACH + WAKE) awake[k] = true
            // A duna nova copia o som; as que já foram levadas guardam o que tinham, e ainda respiram um pouco com ele.
            val open = if (waking) 1f else (1f - (age - 1.1f) / 0.9f).coerceIn(0f, 1f)
            for (c in 0 until COLUMNS) {
                val i = k * COLUMNS + c
                val low = asleep(k, c) * 0.55f
                val wanted = max(low, live[c] * (0.60f + 0.40f * open))
                val now = crest[i]
                crest[i] = now + if (wanted > now) {
                    (wanted - now) * rise * max(open, 0.10f)
                } else {
                    (max(low, wanted) - now) * sink * max(1f - energy, 0.25f + 0.75f * open)
                }
                val paint = rise * open * max(min(1f, live[c] * 3f), if (waking) 0.5f else 0f)
                for (j in 0 until 3) {
                    val s = i * 3 + j
                    shade[s] += (hue[c * 3 + j] - shade[s]) * paint
                    if (energy < 0.5f) shade[s] += (component(sleep, j) - shade[s]) * fade
                }
            }
            // Onde a crista está na placa; quem passa do fim volta como duna nova.
            places[k * 4] = born[k]
            places[k * 4 + 1] = travel - born[k]
            places[k * 4 + 3] = (age / 0.7f).coerceIn(0f, 1f)
        }
    }

    private fun component(c: LinearColor, i: Int) = if (i == 0) c.r else if (i == 1) c.g else c.b

    private fun upload() {
        texels.clear()
        tallest = 0f
        for (i in 0 until DUNES * COLUMNS) {
            tallest = max(tallest, crest[i] * TALLEST)
            texels.put(crest[i] * TALLEST).put(shade[i * 3]).put(shade[i * 3 + 1]).put(shade[i * 3 + 2])
        }
        texels.flip()
        gl.bindTexture(Gl.TEXTURE_2D, profile)
        gl.texSubImage2D(Gl.TEXTURE_2D, 0, 0, 0, COLUMNS, DUNES, Gl.RGBA, Gl.FLOAT, texels)
    }

    private fun setView(p: GlProgram) {
        val half = max(space.centerY, height - space.centerY) / space.unit
        p.set("uTilt", cos(TILT), sin(TILT), PERSPECTIVE / (half * sin(TILT)))
        p.set("uSize", width.toFloat(), height.toFloat())
        p.set("uStage", space.centerX, space.centerY, space.unit)
    }

    private fun setCrests(p: GlProgram) {
        p.set4("uDunes", DUNES, places)
        p.set("uTop", space.y(0f) / cos(TILT))
        val left = space.x(space.left)
        val right = space.x(space.right)
        val pad = (right - left) * PAD / PITCHES
        p.set("uPitch", left - pad, right + pad)
        p.set("uNewest", newest)
        gl.activeTexture(Gl.TEXTURE0)
        gl.bindTexture(Gl.TEXTURE_2D, profile)
        p.set("uProfile", 0)
    }

    private fun bindRidges(p: GlProgram) {
        gl.activeTexture(Gl.TEXTURE0 + 1)
        gl.bindTexture(Gl.TEXTURE_2D, ridge.texture)
        p.set("uRidge", 1)
    }

    /** A linha de cada crista só depende da coluna: calculada uma vez por coluna, ela não se repete em cada ponto do relevo. */
    private fun drawRidges() {
        ridge.bind()
        line.use()
        setCrests(line)
        screen.draw()
    }

    private fun drawRelief(s: StageSettings) {
        relief!!.bind()
        raise.use()
        setView(raise)
        setCrests(raise)
        bindRidges(raise)
        raise.set("uCoveredCount", space.coveredCount)
        raise.set4("uCovered", StageSettings.COVERS, space.covered)
        raise.set4("uWrinkles", WRINKLES, wrinkles.places)
        raise.set("uTouch", space.x(s.touchX), space.y(s.touchY), s.touchForce)
        screen.draw()
    }

    private fun drawLight(s: StageSettings) {
        lit!!.bind()
        light.use()
        setView(light)
        gl.activeTexture(Gl.TEXTURE0)
        gl.bindTexture(Gl.TEXTURE_2D, relief!!.texture)
        light.set("uRelief", 0)
        light.set("uPeak", tallest + 0.06f)
        light.set("uCoveredCount", space.coveredCount)
        light.set4("uCovered", StageSettings.COVERS, space.covered)
        // Com menos passos, passos maiores: a sombra alcança o mesmo lugar e só a borda dela fica menos fina.
        if (s.quality > 0.6f) light.set("uMarch", 26f, 1.17f, 0.004f) else light.set("uMarch", 11f, 1.45f, 0.010f)
        screen.draw()
    }

    private fun drawSand(s: StageSettings) {
        sand.use()
        setView(sand)
        gl.activeTexture(Gl.TEXTURE0)
        gl.bindTexture(Gl.TEXTURE_2D, relief!!.texture)
        gl.activeTexture(Gl.TEXTURE0 + 1)
        gl.bindTexture(Gl.TEXTURE_2D, lit!!.texture)
        sand.set("uRelief", 0)
        sand.set("uLit", 1)
        sand.set("uDark", if (s.theme.isDark) 1f else 0f)
        sand.set("uDensity", s.density)
        sand.set("uTravel", travel)
        sand.set("uCoveredCount", space.coveredCount)
        sand.set4("uCovered", StageSettings.COVERS, space.covered)
        sand.set("uLayers", if (s.quality > 0.6f) 3 else 2)
        gl.bindVertexArray(meshArray)
        gl.drawElements(Gl.TRIANGLES, indexCount, Gl.UNSIGNED_INT, 0)
        gl.bindVertexArray(0)
    }

    private fun fly(s: StageSettings, dt: Float, reset: Boolean) {
        frameIndex++
        blow.use()
        setView(blow)
        setCrests(blow)
        blow.set("uFrame", frameIndex)
        blow.set("uReset", if (reset) 1 else 0)
        blow.set("uDt", dt)
        blow.set("uWind", wind)
        blow.set("uGust", gust * if (s.reduced) 0.3f else 1f)
        blow.set("uCoveredCount", space.coveredCount)
        blow.set4("uCovered", StageSettings.COVERS, space.covered)
        bindRidges(blow)
        gl.activeTexture(Gl.TEXTURE0 + 2)
        gl.bindTexture(Gl.TEXTURE_2D, relief!!.texture)
        blow.set("uRelief", 2)
        gl.bindBufferBase(Gl.SHADER_STORAGE_BUFFER, 0, grainBuffer)
        gl.dispatchCompute(used(s) / GROUP, 1, 1)
        gl.memoryBarrier(Gl.VERTEX_ATTRIB_ARRAY_BARRIER_BIT)
    }

    private fun used(s: StageSettings) = (GRAINS / GROUP * max(0.3f, s.quality)).toInt() * GROUP

    private fun drawGrains(s: StageSettings) {
        grains.use()
        setView(grains)
        grains.set("uGrain", s.density * if (s.theme.isDark) 0.50f else 0.36f)
        grains.set("uDark", if (s.theme.isDark) 1f else 0f)
        gl.activeTexture(Gl.TEXTURE0)
        gl.bindTexture(Gl.TEXTURE_2D, lit!!.texture)
        grains.set("uLit", 0)
        gl.bindVertexArray(grainArray)
        val used = used(s)
        grains.set("uShadow", 1f)
        gl.drawArrays(Gl.POINTS, used)
        grains.set("uShadow", 0f)
        gl.drawArrays(Gl.POINTS, used)
        gl.bindVertexArray(0)
    }

    override fun destroy() {
        listOf(line, raise, light, sand, blow, grains).forEach { it.delete() }
        ridge.delete()
        plate.delete()
        screen.delete()
        relief?.delete()
        lit?.delete()
        gl.deleteTexture(profile)
        intArrayOf(meshBuffer, indexBuffer, grainBuffer).forEach(gl::deleteBuffer)
        gl.deleteVertexArray(meshArray)
        gl.deleteVertexArray(grainArray)
    }

    /**
     * A duna muda com o que soa junto, e notas repetidas depressa a deixariam parada: cada toque solta uma ruga fina, que nasce no alto da
     * altura dela e corre pela areia.
     */
    internal class Wrinkles {
        /** De cada ruga: lugar de lado, quanto já andou, altura de agora e força com que nasceu. */
        val places = FloatArray(WRINKLES * 4)
        private val notes = IntArray(WRINKLES) { -1 }
        private var last = 0
        private var since = 1f

        fun follow(frame: SoundFrame, reduced: Boolean, dt: Float) {
            since += dt
            for (k in 0 until WRINKLES) {
                val gone = min(1f, places[k * 4 + 1] / WRINKLE_REACH)
                places[k * 4 + 1] += dt * WRINKLE_REACH / WRINKLE_LIFE
                places[k * 4 + 2] = places[k * 4 + 3] * (1f - gone)
            }
            for (i in 0 until frame.voiceCount) {
                val v = frame.voices[i]
                // As notas de um acorde saem na mesma ruga.
                if (since < WRINKLE_LIFE / WRINKLES) return
                if (v.tone || v.releasing || v.age > 0.06f || !paints(v) || v.id in notes) continue
                last = (last + 1) % WRINKLES
                notes[last] = v.id
                places[last * 4] = (columnOf(v.hz) - PAD + 0.5f) / PITCHES
                places[last * 4 + 1] = 0f
                places[last * 4 + 2] = 0f
                // Em notas corridas elas saem mais baixas: altas, uma atrás da outra, a duna inteira tremeria.
                places[last * 4 + 3] = (if (reduced) 0.35f else 1f) * min(1f, 0.5f + 2f * since)
                since = 0f
            }
        }
    }

    private companion object {
        fun paints(v: SoundVoice) = v.noise <= 0.5f && v.role != Role.DRUMS && v.level > 0.004f

        fun columnOf(hz: Double) =
            (PAD + (ln(hz / SoundFrame.BAND_LOW_HZ) / LN2 * 7.8 / SoundFrame.BANDS).coerceIn(0.0, 1.0) * PITCHES - 0.5).toFloat()

        const val DUNES = 14

        /** Colunas do espectro na tela, as que sobram de cada lado e o total. */
        const val PITCHES = 128
        const val PAD = 24
        const val COLUMNS = PITCHES + 2 * PAD

        /** Em quantos pontos se guarda a linha de uma crista. */
        const val RIDGE_POINTS = 512
        const val BLUR = 22
        const val STEEPEST = 0.034f

        /** Quanto tempo uma duna leva acordando, e quanto depois da vizinha de cima ela começa, em segundos. */
        const val WAKE = 0.35f
        const val WAKE_EACH = 0.06f
        const val REACH = 13f

        /** Abaixo deste volume a nota mais forte já não vale por uma cor inteira. */
        const val FAINTEST = 0.03f
        const val ACROSS = 240
        const val DEEP = 520
        const val GRAINS = 16_384
        const val GRAIN_BYTES = 48
        const val LN2 = 0.6931471805599453

        /** Distância entre duas cristas e a altura da duna mais alta, em unidades do palco. */
        const val SPACING = 0.50f
        const val TALLEST = 0.30f
        const val TILT = 0.66f

        /** Quantas rugas correm ao mesmo tempo, por quantos segundos e até onde. */
        const val WRINKLES = 18
        const val WRINKLE_LIFE = 1.5f
        const val WRINKLE_REACH = 3.4f
        const val PERSPECTIVE = 0.17f

        /** O caminho andado volta a zero a cada tantos minutos de música: sem isso a conta do shader perderia precisão. */
        const val WRAP = 256f

        /** A placa vista inclinada. O chão é o plano (x, y); z é a altura da areia. */
        const val VIEW = """
uniform vec3 uTilt, uStage;  // cosseno, seno e força da perspectiva | centro e unidade, em pixels
uniform vec2 uSize;
vec2 project(vec3 p) {
  float near = p.y * uTilt.y + p.z * uTilt.x;
  return vec2(p.x, p.y * uTilt.x - p.z * uTilt.y) / (1.0 - near * uTilt.z);
}
vec2 ground(vec2 at) {
  float y = at.y / (uTilt.x + at.y * uTilt.z * uTilt.y);
  return vec2(at.x * (1.0 - uTilt.z * y * uTilt.y), y);
}
// A textura do relevo tem um ponto para cada lugar do chão, na posição em que ele aparece na tela, com uma sobra embaixo.
const float SPARE = 1.12;
vec2 uvToGround(vec2 uv) { return ground((uv * vec2(1.0, SPARE) * uSize - uStage.xy) / uStage.z); }
vec2 groundToUv(vec2 g) { return (project(vec3(g, 0.0)) * uStage.z + uStage.xy) / uSize / vec2(1.0, SPARE); }
"""

        /** Onde passa a crista de cada duna. */
        const val CREST = """
const int DUNES = 14;
uniform highp sampler2D uProfile;
uniform vec4 uDunes[14];  // nascimento, caminho andado, sorteio, quanto já cresceu
uniform float uTop;
uniform vec2 uPitch;
uniform int uNewest;
float column(float x) { return (x - uPitch.x) / (uPitch.y - uPitch.x); }
float row(int k) { return (float(k) + 0.5) / float(DUNES); }
vec4 duneAt(int k, float x) {
  // Cada duna anda um pouco para o lado: os morros de uma nunca ficam bem na frente dos da outra.
  float aside = sin(uDunes[k].z * 1.7) * 0.09 + 0.05 * sin(uDunes[k].z * 0.9 + x * 2.3);
  vec4 p = textureLod(uProfile, vec2(column(x + aside), row(k)), 0.0);
  p.x *= uDunes[k].w;
  return p;
}
// Onde a crista estaria se fosse uma linha reta.
float lineOf(int k) { return uTop - 0.35 + uDunes[k].y; }
"""

        /** Uma linha por duna: quanto a crista se afasta da reta e a altura dela ali. */
        const val RIDGE_FRAGMENT = """
in vec2 vUv;
out vec4 oColor;
const float APART = 0.17;
void main() {
  float x = mix(uPitch.x, uPitch.y, vUv.x), front = 1e3, tall = 0.0, crest = 0.0;
  int wanted = int(vUv.y * float(DUNES)), k = 0;
  // Da mais velha, na frente, para a mais nova.
  for (int i = 1; i <= DUNES; ++i) {
    k = (uNewest + i) % DUNES;
    float seed = uDunes[k].z;
    tall = duneAt(k, x).x;
    float bend = (noise2(vec2(x * 1.15 + seed, seed)) - 0.5) * 0.62 + (noise2(vec2(x * 2.7 - seed, seed * 2.0)) - 0.5) * 0.20;
    // A parte alta tem mais areia para levar e fica para trás: as pontas baixas correm na frente, como nas dunas em meia-lua.
    crest = lineOf(k) + bend - tall * 1.15;
    // Nenhuma crista encosta na da frente: coladas, elas deixariam um fiapo claro no meio, como uma moeda.
    float push = max(APART - abs(front - APART - crest), 0.0);
    crest = min(crest, front - APART) - push * push / (4.0 * APART);
    front = crest;
    if (k == wanted) break;
  }
  oColor = vec4(crest - lineOf(k), tall, 0.0, 1.0);
}
"""

        const val RAISE_FRAGMENT = """
in vec2 vUv;
out vec4 oColor;
uniform highp sampler2D uRidge;
uniform vec3 uTouch;
uniform vec4 uWrinkles[18];  // lugar de lado, quanto já andou, altura
const float REPOSE = 0.95;  // a areia escorrega até esta inclinação
const float MEET = 0.09;   // o quanto a areia enche o canto entre duas dunas
// Quanto da altura cabe em `at`. De frente a duna acaba logo antes do texto; de lado ela precisa de mais chão, ou acabaria em um muro.
float roomFor(vec2 at) {
  float room = 1.0;
  for (int n = 0; n < uCoveredCount; ++n) {
    vec2 q = abs(at - (uCovered[n].xy + uCovered[n].zw) * 0.5) - (uCovered[n].zw - uCovered[n].xy) * 0.5;
    // Cada duna acaba em um lugar: todas na mesma linha ainda pareceriam um corte.
    float side = smoothstep(0.02, 1.70, q.x * mix(0.50, 2.10, noise2(vec2(at.y * 2.3, 7.0))));
    // Entre dois textos o menor dos dois faria uma quina no meio; o produto passa liso.
    room *= max(side * side, smoothstep(0.02, 0.42, q.y));
  }
  return room;
}
void main() {
  vec2 g = uvToGround(vUv), at = project(vec3(g, 0.0));
  float free_ = freeSpace(at);
  if (free_ < -0.35) { oColor = vec4(0.0); return; }
  float h = 0.0, total = 1e-4, climb = 0.0;
  vec3 tint = vec3(0.0);
  // Da mais velha, na frente, para a mais nova.
  for (int i = 1; i <= DUNES; ++i) {
    int k = (uNewest + i) % DUNES;
    vec2 line = textureLod(uRidge, vec2(column(g.x), row(k)), 0.0).xy;
    float tall = line.y, d = g.y - lineOf(k) - line.x;
    float foot = 0.30 + tall * 3.4;
    if (d < -foot || d * REPOSE > tall) continue;
    float t = 1.0 + d / foot;
    float here = d < 0.0 ? tall * mix(t * t * (3.0 - 2.0 * t), t * t, 0.45) : tall - d * REPOSE;
    float share = here / 0.4, w = share * share * share + 1e-5;
    // A cor segue a areia que o vento empurrou de lado, e não uma régua.
    float strayed = (noise2(vec2(d * 2.3 + uDunes[k].z, g.x * 0.9)) - 0.5) * 0.42;
    strayed += (noise2(vec2(d * 6.0, g.x * 3.0 + uDunes[k].z)) - 0.5) * 0.12;
    tint += duneAt(k, g.x + strayed).yzw * w;
    climb += smoothstep(0.02, 0.12, -d) * w;
    total += w;
    // Onde duas dunas se encontram a areia escorre e enche o canto: a troca seca de uma para a outra seria um vinco reto na luz.
    float soft = min(MEET, min(h, here)) + 1e-5, meet = max(soft - abs(h - here), 0.0);
    h = max(h, here) + meet * meet / (4.0 * soft);
  }
  float across = (column(g.x) * 176.0 - 24.0) / 128.0, wrinkle = 0.0;
  for (int i = 0; i < 18; ++i) {
    vec3 w = uWrinkles[i].xyz;
    if (w.z <= 0.0) continue;
    float aside = (across - w.x) / 0.30, behind = (g.y - uTop - w.y + aside * aside * 0.14) / 0.036;
    wrinkle += w.z * exp(-aside * aside - behind * behind);
  }
  // Só na subida da duna: passando pela crista, ela a deixaria com dentes.
  h += 0.080 * wrinkle * climb / total * smoothstep(0.03, 0.10, h);
  h *= roomFor(at + 0.10 * (noise2(at * 4.0) - 0.5));
  // O dedo afunda a areia e ela sobe em volta.
  vec2 d = g - ground(uTouch.xy);
  float near = dot(d, d) / 0.022;
  h = max(0.0, h - uTouch.z * (0.22 * exp(-near) - 0.05 * exp(-(near - 2.4) * (near - 2.4))) * smoothstep(0.0, 0.03, h));
  oColor = vec4(h, tint / total);
}
"""

        /** Inclinação e luz: a sombra anda pelo relevo até a lâmpada, baixa e à esquerda. */
        const val LIGHT_FRAGMENT = """
in vec2 vUv;
out vec4 oColor;
uniform highp sampler2D uRelief;
uniform vec3 uMarch;  // passos, quanto cada um cresce, e o mínimo que ele soma
uniform float uPeak;
float high(vec2 g) { return textureLod(uRelief, groundToUv(g), 0.0).r; }
void main() {
  vec2 g = uvToGround(vUv);
  float h = textureLod(uRelief, vUv, 0.0).r;
  // Bem debaixo do texto não há areia nem chega sombra.
  if (freeSpace(project(vec3(g, 0.0))) < -uPeak * 2.2 - 0.1) { oColor = vec4(0.0, 0.0, 1.0, 1.0); return; }
  float e = 2.2 / uStage.z * 1.5;
  vec2 slope = vec2(high(g + vec2(e, 0.0)) - high(g - vec2(e, 0.0)), high(g + vec2(0.0, e)) - high(g - vec2(0.0, e))) / (2.0 * e);
  vec2 way = normalize(vec2(-0.72, -0.55));
  float open = 1.0;
  float far = 0.010;
  for (int i = 0; i < int(uMarch.x); ++i) {
    float ray = h + 0.004 + far * 0.50, soft = 0.010 + far * 0.13;
    if (ray - soft * 0.5 > uPeak || open <= 0.0) break;
    float block = high(g + way * far) - ray;
    // Longe da crista a sombra amacia.
    open = min(open, 1.0 - clamp(0.5 + block / soft, 0.0, 1.0));
    far = far * uMarch.y + uMarch.z;
  }
  // Fundo entre duas dunas recebe menos céu.
  float around = (high(g + vec2(0.14, 0.0)) + high(g - vec2(0.14, 0.0)) + high(g + vec2(0.0, 0.14)) + high(g - vec2(0.0, 0.14))) * 0.25;
  float sky = clamp(1.0 - (around - h) * 3.2, 0.35, 1.15);
  oColor = vec4(slope, open, sky);
}
"""

        const val SAND_VERTEX = """
layout(location = 0) in vec2 aAt;
uniform highp sampler2D uRelief;
uniform float uTravel;
out vec2 vUv;
out vec2 vGround;
out vec3 vWind;  // onde corre cada marca de vento, a força dela, e as línguas de areia do outro lado
void main() {
  vUv = aAt;
  vGround = uvToGround(aAt);
  // Estes ruídos são bem mais largos que a malha: feitos aqui saem iguais, e em cada ponto da tela eram um quinto do quadro.
  vec2 r = vec2(vGround.x, vGround.y - uTravel);
  vWind.x = noise2(r * vec2(2.1, 2.6) + 40.0) * 1.7 + noise2(r * vec2(5.0, 4.0)) * 0.5;
  vWind.y = smoothstep(0.30, 0.75, noise2(r * vec2(1.7, 2.3) + 11.0));
  vWind.z = noise2(vec2(r.x * 17.0 + r.y * 3.0, r.y * 5.0)) - 0.5;
  float h = textureLod(uRelief, aAt, 0.0).r;
  vec2 px = project(vec3(vGround, h)) * uStage.z + uStage.xy;
  gl_Position = vec4(px.x / uSize.x * 2.0 - 1.0, 1.0 - px.y / uSize.y * 2.0, 0.0, 1.0);
}
"""

        const val SAND_FRAGMENT = """
in vec2 vUv;
in vec2 vGround;
in vec3 vWind;
out vec4 oColor;
uniform highp sampler2D uRelief, uLit;
uniform float uDark, uDensity, uTravel;
uniform int uLayers;
const float STRAY = 0.16;
void main() {
  vec4 land = texture(uRelief, vUv);
  vec4 lit = texture(uLit, vUv);
  float h = land.r;
  float open = lit.z, sky = lit.w;
  vec2 slope = lit.xy;
  vec3 tint = land.gba;

  float thick = smoothstep(0.003, 0.020, h);
  float full = max(thick, 0.020 * smoothstep(-0.05, 0.25, freeSpace(project(vec3(vGround, 0.0)))) + 0.85 * smoothstep(0.0, 0.012, h));
  float pitch = uStage.z / (uDensity * 0.92);
  vec2 q = vec2(vGround.x, vGround.y * uTilt.x * 1.2 - uTravel * uTilt.x * 1.2) * pitch;
  if (full < 1e-3 && open > 0.999) { oColor = vec4(0.0); return; }
  // Marcas de vento: cordões finos atravessados, só na subida da duna, que o vento varre.
  float swept = (1.0 - smoothstep(-0.02, 0.10, -slope.y)) * smoothstep(0.02, 0.10, h) * (1.0 - smoothstep(0.5, 0.75, abs(slope.y)));
  slope.y += sin((vGround.y - uTravel) * 128.0 + vWind.x * 17.0) * 0.15 * swept * vWind.y;
  // Do outro lado a areia desce em línguas.
  slope.x += vWind.z * 0.30 * smoothstep(0.35, 0.60, -slope.y) * smoothstep(0.01, 0.05, h);

  vec3 n = normalize(vec3(-slope, 1.0));
  vec3 lamp = normalize(vec3(-0.72, -0.55, 0.50));
  float face = max(dot(n, lamp), 0.0) * open;
  vec3 g = sandSkin(q, full, uDark > 0.5 ? 1.10 : 1.6, uLayers);
  // Cada grão traz a cor de um lugar ali perto: na divisa de duas notas a areia das duas se mistura.
  float from = fract(g.y * 37.0) + fract(g.y * 91.0) - 1.0;
  tint = mix(tint, texture(uRelief, vUv + vec2(from * STRAY * uStage.z / uSize.x, 0.0)).gba, g.x);

  vec3 c;
  if (uDark > 0.5) {
    // A luz fraca do escuro apaga a cor da areia; aqui ela volta, e a que já é forte não vira tinta.
    float gray = dot(tint, vec3(0.2126, 0.7152, 0.0722));
    float vivid = (max(tint.r, max(tint.g, tint.b)) - min(tint.r, min(tint.g, tint.b))) / (max(tint.r, max(tint.g, tint.b)) + 1e-3);
    tint = max(gray + (tint - gray) * mix(1.45, 0.92, smoothstep(0.35, 0.95, vivid)), 0.0);
    float light = 0.10 * sky + 1.20 * face;
    float bead = 0.62 + 0.38 * g.y + 0.42 * g.z;
    c = tint * light * mix(0.50, bead, g.x);
    // Um grão em cada tantos está virado para a lâmpada.
    float glint = step(0.955, g.y) * g.x * face;
    c += mix(vec3(1.0), tint, 0.5) * glint * 0.55;
  } else {
    float light = 0.60 * sky + 3.1 * face;
    float bead = 0.55 + 0.55 * g.y + 0.45 * g.z;
    c = tint * light * mix(0.42, bead, g.x);
    float shine = pow(max(dot(n, normalize(lamp + vec3(0.0, uTilt.y, uTilt.x))), 0.0), 22.0) * open;
    c += vec3(0.30, 0.31, 0.32) * shine * g.x * (0.3 + g.y);
  }
  float alpha = max(g.x * step(1e-3, full), thick);
  // Sombra da duna sobre o metal.
  float thrown = (1.0 - open) * (uDark > 0.5 ? 0.72 : 0.42) * (1.0 - alpha);
  oColor = vec4(toScreen(c, gl_FragCoord.xy) * alpha, max(alpha, thrown + alpha * (1.0 - thrown)));
}
"""

        const val BLOW = """
struct Grain { vec4 place; vec4 speed; vec4 tint; };  // x, y, z, vida | velocidade, tamanho | cor
layout(std430, binding = 0) buffer Grains { Grain grains[]; };
uniform highp sampler2D uRelief;
uniform highp sampler2D uRidge;
uniform int uFrame, uReset;
uniform float uDt, uWind, uGust;
void main() {
  uint i = gl_GlobalInvocationID.x;
  uint s = pcg(i * 1973u + uint(uFrame) * 26699u);
  vec4 g = grains[i].place, v = grains[i].speed, c = grains[i].tint;
  if (uReset == 1) { g = vec4(0.0, 0.0, 0.0, -1.0); v = vec4(0.0); c = vec4(0.0); }
  if (g.w < 0.0) {
    // O vento arranca areia da crista: mais onde ela é alta, e quase só nas rajadas.
    int k = int(rand(s) * float(DUNES));
    float x = (rand(s) * uSize.x - uStage.x) / uStage.z * 1.1;
    vec4 dune = duneAt(k, x);
    float y = lineOf(k) + textureLod(uRidge, vec2(column(x), row(k)), 0.0).x;
    float h = textureLod(uRelief, groundToUv(vec2(x, y)), 0.0).r;
    float chance = (uWind * 1.2 + uGust * 3.0) * smoothstep(0.10, 0.28, h) * uDt * 2.0;
    if (rand(s) < chance && h > dune.x * 0.6) {
      g = vec4(x, y - 0.02 * rand(s), h + 0.004, 0.0);
      float force = (0.25 + uGust) * (0.35 + 0.9 * rand(s));
      v = vec4((rand(s) - 0.5) * 0.35 * force, force * 0.95 + uWind, 0.18 + 0.55 * force * rand(s), mix(0.55, 1.25, rand(s)));
      c = vec4(dune.yzw, 1.0);
    }
  } else {
    float h = textureLod(uRelief, groundToUv(g.xy), 0.0).r;
    v.z -= 1.9 * uDt;
    v.xy *= exp(-uDt * 1.1);
    g.xyz += v.xyz * uDt;
    g.w += uDt;
    if (g.z < h) {
      // Caiu: escorrega um pouco com a areia e some nela.
      g.z = h;
      v.z = 0.0;
      v.xy *= exp(-uDt * 9.0);
      v.w -= uDt * 5.0;
    }
    // Em cima de um texto ele encolhe até sumir, sem esperar cair.
    if (freeSpace(project(g.xyz)) < 0.0) v.w -= uDt * 12.0;
    if (v.w <= 0.0 || g.w > 3.0) g.w = -1.0;
  }
  grains[i].place = g;
  grains[i].speed = v;
  grains[i].tint = c;
}
"""

        const val GRAIN_VERTEX = """
layout(location = 0) in vec4 aPlace;
layout(location = 1) in vec4 aSpeed;
layout(location = 2) in vec4 aTint;
uniform highp sampler2D uLit;
uniform float uGrain, uDark;
out vec3 vColor;
out float vAlpha;
void main() {
  if (aPlace.w < 0.0) {
    gl_Position = vec4(3.0);
    gl_PointSize = 1.0;
    vColor = vec3(0.0);
    vAlpha = 0.0;
    vShape = vec4(0.0, 1.0, 1.0, 0.0);
    return;
  }
  uint s = pcg(uint(gl_VertexID) * 9781u + 77u);
  float r1 = rand(s), r2 = rand(s), r3 = rand(s);
  float size = uGrain * mix(0.60, 1.25, r1 * r1) * clamp(aSpeed.w * 2.0, 0.0, 1.2);
  vec3 p = aPlace.xyz;
  if (uShadow > 0.5) p += vec3(0.55, 0.80, 0.0) * p.z * 0.6, p.z = 0.0;
  vec2 px = project(p) * uStage.z + uStage.xy;
  vColor = aTint.rgb * mix(0.75, 1.25, r2);
  vAlpha = uShadow > 0.5 ? 0.0 : 1.0;
  putGrain(px, uSize, size, uDark > 0.5 ? mix(1.0, 1.4, r2) : mix(1.8, 3.6, r2), r3 * 6.2831853, r2 * 6.2831853);
}
"""
    }
}
