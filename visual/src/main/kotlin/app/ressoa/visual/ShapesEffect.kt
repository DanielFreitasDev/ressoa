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
import app.ressoa.visual.gl.floatBuffer
import app.ressoa.visual.gl.readGrains
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Formas: cada nota é um sólido de areia, com a forma do timbre.
 *
 * No ataque, a areia da placa corre e se junta; enquanto a nota soa, o sólido fica no ar e ondas de duna correm por ele, mais juntas no
 * agudo; quando o volume cai, o vento o leva grão por grão, de um lado para o outro, e a areia volta para a placa, de onde sai a próxima
 * nota. Quanto do sólido está de pé é o próprio envelope: um piano se desmancha devagar, um órgão some de uma vez. A mesma nota tocada de
 * novo refaz o mesmo sólido, no mesmo lugar.
 *
 * O bumbo é um monte de areia sem cor que incha e empurra tudo. A subida junta a areia solta em uma bola só, que o drop estoura.
 *
 * Sem som, a areia desenha na placa um gabarito com as quatro silhuetas, uma por coluna, do grave grande embaixo ao agudo pequeno em cima.
 * É dali que a próxima nota se ergue.
 */
class ShapesEffect : GlEffect {
    private class Solid {
        var id = 0

        /** O que faz duas notas serem a mesma: a altura, ou [KICK], [LONER] e [TONE]. */
        var key = LONER
        var used = false
        var fed = false
        var midi = 60f
        var x = 0f
        var y = 0f
        var vx = 0f
        var vy = 0f
        var homeX = 0f
        var homeY = 0f

        /** Quanto o lugar foge da régua do grave ao agudo, para as notas não formarem fila. */
        var stray = 0f
        var wanted = 0.2f
        var radius = 0.2f

        /** Volume de agora perto do maior que a nota já teve: é o envelope, sem importar se ela é forte ou fraca. */
        var level = 0f
        var top = 0f
        var age = 0f

        /** Idade do corpo de areia: a nota que bate de novo recomeça [age], mas o sólido dela já está lá. */
        var formed = 0f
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

        /** Quanto a areia caída ainda guarda da cor da última nota. */
        var stained = 0f

        /** Qual dos desenhos do gabarito é o desta areia. */
        var nest = 0

        /** O corpo de [o] como está agora, sem a areia solta em volta. */
        fun body(o: Solid) {
            used = true
            tinted = o.tinted
            tint = o.tint
            hot = o.hot
            x = o.x
            y = o.y
            vx = o.vx
            vy = o.vy
            radius = o.radius
            level = o.level
            top = o.top
            gone = o.gone
            hit = o.hit
            waves = o.waves
            ripple = o.ripple
            o.form.copyInto(form)
            o.turn.copyInto(turn)
        }
    }

    /** Uma silhueta do gabarito: a coluna é o timbre, e a linha, a altura da nota. */
    private class Nest(val kind: Int, val row: Int) {
        var x = 0f
        var y = 0f
        var size = 0f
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
    /** Um por sólido, cada um apontado para a areia dele. */
    private val grainArrays = IntArray(SOLIDS)
    private var width = 0
    private var height = 0
    private var frameIndex = 0
    private var fresh = true

    private val space = StageSpace()
    private val solids = Array(SOLIDS) { Solid() }

    /** Os corpos de quem deu a vaga a outra nota: a areia já corre para ela, e o que se via termina de se desfazer. */
    private val parting = Array(PARTING) { Solid() }

    /** As últimas notas que ganharam um sólido. Cada uma tem um só: quem o cedeu e ainda soa o tomaria de volta no quadro seguinte. */
    private val served = IntArray(256) { NOBODY }
    private var servedAt = 0
    private val nests = Array(SOLIDS) { Nest(it % COLUMNS, it / COLUMNS) }
    private var across = 1f
    private var tall = 1f
    private var energy = 0f

    /** Quanto a areia assentada fica escondida. Dura até o repouso: entre duas frases a placa continua limpa. */
    private var swept = 0f
    private var drive = 0f
    private var quiet = 0f

    /** Há quanto tempo a areia está voltando ao gabarito; 0 enquanto há música. */
    private var rested = 0f

    /** Há quanto tempo o som voltou: a primeira nota sopra o gabarito inteiro. */
    private var woken = 9f
    private var jolt = 0f

    /** Quanto a música está no drop, de 0 a 1: os sólidos crescem e o bumbo empurra mais. */
    private var dropping = 0f

    /** A bola em que a subida junta a areia: quanto já se juntou, o giro dela e a força com que se abre. */
    private var gather = 0f
    private val ball = Solid()
    private var blast = 0f

    /** A onda do último bumbo na placa: de onde sai, há quanto tempo e com que força. */
    private val shock = floatArrayOf(0f, 0f, 9f, 0f)
    private var beats = -1

    /** A nota mais grave e a mais aguda ouvidas há pouco: é entre elas que a tela se divide. */
    private var lowest = 0f
    private var highest = 0f
    private var aroundX = 0f
    private var aroundY = 0f
    private var sections = -1
    private var luck = 5
    private var tint = LinearColor(1f, 1f, 1f)
    private var tinted = false

    override val resting: Boolean get() = !fresh && rested > HOMECOMING

    override fun create(gl: Gl) {
        this.gl = gl
        screen = FullScreen(gl)
        plate = GlPlate(gl, screen)
        simulate = GlProgram.compute(gl, Glsl.RANDOM + GrainArt.BURIED + SOLID + LEAVE + SIMULATE)
        body = GlProgram.draw(gl, SOLID + BODY_VERTEX, Glsl.RANDOM + Glsl.OUTPUT + LEAVE + BODY_FRAGMENT)
        shade = GlProgram.draw(gl, SOLID + SHADE_VERTEX, SOLID + SHADE_FRAGMENT)
        grains = GlProgram.draw(gl, Glsl.RANDOM + GrainArt.PUT + GRAIN_VERTEX, Glsl.OUTPUT + GrainArt.FRAGMENT)
        empty = gl.genVertexArray()
        buildMesh()
        grainBuffer = gl.genBuffer()
        gl.bindBuffer(Gl.SHADER_STORAGE_BUFFER, grainBuffer)
        gl.bufferData(Gl.SHADER_STORAGE_BUFFER, SOLIDS * GRAINS * GRAIN_BYTES, Gl.DYNAMIC_COPY)
        for (i in grainArrays.indices) {
            grainArrays[i] = gl.genVertexArray()
            gl.readGrains(grainArrays[i], grainBuffer, GRAIN_BYTES / 16, first = i * GRAINS)
        }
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
        layNests()
        if (fresh) heap()
        follow(frame, settings, dt)
        arrange(settings, dt)
        step(settings, dt, reset = fresh)
        fresh = false
        gl.memoryBarrier(Gl.VERTEX_ATTRIB_ARRAY_BARRIER_BIT)

        plate.draw(settings, space, tint, drive * 0.6f, framebuffer)
        gl.enable(Gl.BLEND)
        gl.blendFunc(Gl.ONE, Gl.ONE_MINUS_SRC_ALPHA)
        if (gather > 0.02f) drawShade(settings, ball, gather * gather)
        drawGrains(settings, flying = false)
        for (s in solids) if (s.used) {
            // A sombra espera a areia chegar. Na subida quase toda ela está na bola, e o pedrisco faria sombra sem ter corpo.
            val body = min(1f, s.formed / 0.15f) * if (s.tinted == 0f) 1f - 0.9f * gather else 1f
            drawShade(settings, s, (1f - s.gone).pow(0.7f) * body)
        }
        for (s in parting) if (s.used) drawShade(settings, s, (1f - s.gone).pow(0.7f))
        drawBodies(settings)
        drawGrains(settings, flying = true)
        gl.bindVertexArray(0)
        gl.disable(Gl.BLEND)
    }

    /** O gabarito ocupa a área livre: quatro colunas iguais, e linhas que encolhem para cima, com o vão entre elas. */
    private fun layNests() {
        val size = min(across * 0.92f / (COLUMNS + (COLUMNS - 1) * GAP), tall * 0.94f / (ROWS.sum() + (ROWS.size - 1) * GAP))
        var y = (ROWS.sum() + (ROWS.size - 1) * GAP) * size
        for (row in ROWS.indices) {
            y -= ROWS[row] * size
            for (n in nests) if (n.row == row) {
                n.x = (n.kind - (COLUMNS - 1) / 2f) * 2f * size * (1f + GAP)
                n.y = y
                n.size = size * ROWS[row]
            }
            y -= (ROWS[row] + 2f * GAP) * size
        }
    }

    /** Antes da primeira nota, a areia já espera nos desenhos. */
    private fun heap() {
        quiet = BETWEEN_PHRASES
        rested = 0.001f
        for (s in parting) s.used = false
        served.fill(NOBODY)
        for ((i, s) in solids.withIndex()) {
            s.used = false
            s.nest = i
            s.x = nests[i].x
            s.y = nests[i].y
        }
    }

    /** No silêncio, cada desenho chama a areia que ficou mais perto dele. */
    private fun settle() {
        for (s in solids) s.nest = -1
        for ((i, n) in nests.withIndex()) {
            val s = solids.filter { it.nest < 0 }.minBy { hypot(it.x - n.x, it.y - n.y) }
            s.nest = i
        }
        for (s in solids) {
            s.x = nests[s.nest].x
            s.y = nests[s.nest].y
        }
    }

    // ---- som ----

    private fun follow(frame: SoundFrame, settings: StageSettings, dt: Float) {
        val loud = frame.isHeard
        energy += ((if (loud) 1f else 0f) - energy) * (1f - exp(-dt / if (loud) 0.18f else 0.9f))
        drive += (frame.level.pow(0.5f) - drive) * (1f - exp(-dt / 0.10f))
        woken = if (loud && rested > 0f) 0f else woken + dt
        quiet = if (loud || settings.touchForce > 0f) 0f else quiet + dt
        val still = quiet >= if (frame.phase.sounds || frame.fromFile) BETWEEN_PHRASES else STILL_AFTER
        if (still && rested == 0f) {
            settle()
            served.fill(NOBODY)
        }
        rested = if (still) rested + dt else 0f
        if (loud) swept += (1f - swept) * (1f - exp(-dt / 0.18f)) else if (still) swept *= exp(-dt / 0.6f)
        jolt = max(if (loud) frame.beat else 0f, jolt * exp(-dt / 0.10f)) * if (settings.reduced) 0.4f else 1f
        if (loud) {
            val wanted = settings.theme.note(frame.leadMidi)
            tint = if (tinted) tint.mix(wanted, 1f - exp(-dt / 0.15f)) else wanted
            tinted = true
        }
        dropping += ((if (loud && frame.section == SectionKind.DROP) 1f else 0f) - dropping) * (1f - exp(-dt / 0.2f))
        blast *= exp(-dt / 0.30f)
        if (sections >= 0 && frame.sectionCount != sections && frame.section == SectionKind.DROP) burst(settings)
        sections = frame.sectionCount
        roll(frame, settings, dt)

        // Ligar um tom também conta como batida, mas ali não há bumbo que espalhe a areia.
        var music = false
        var kicks = frame.fromFile || frame.score?.hasKicks == true
        for (s in solids) s.fed = false
        for (i in 0 until frame.voiceCount) {
            val v = frame.voices[i]
            if (!shows(v)) continue
            music = music || !v.tone
            kicks = kicks || v.role == Role.DRUMS && v.noise <= 0.5f && v.age < 0.2f
            find(v.id)?.let { feed(it, v, settings) }
        }
        // As que chegam vêm depois de todas as que já têm sólido, na ordem que for: senão tomariam o de uma que ainda soa.
        for (i in 0 until frame.voiceCount) {
            val v = frame.voices[i]
            if (shows(v) && find(v.id) == null) raise(v, frame)?.let { feed(it, v, settings) }
        }
        shock[2] += dt
        if (beats >= 0 && frame.beatCount != beats && loud && music) {
            // Um piano não tem bumbo: a batida ouvida é uma nota mais forte, e os sólidos só incham. Não há monte de onde sair uma onda.
            if (kicks) thump(frame.beat, settings) else for (s in solids) if (s.used) s.hit = max(s.hit, 0.35f * frame.beat)
        }
        beats = frame.beatCount
    }

    /** A subida puxa a areia solta para uma bola que gira e se aperta; ela existe mesmo que só a bateria esteja tocando. */
    private fun roll(frame: SoundFrame, settings: StageSettings, dt: Float) {
        val wanted = frame.build.pow(0.6f) * if (settings.reduced) 0.7f else 1f
        gather += (wanted - gather) * (1f - exp(-dt / if (wanted > gather) 0.25f else 0.05f))
        val calm = if (settings.reduced) 0.3f else 1f
        ball.spin += dt * (0.5f + 2.2f * gather * gather) * calm
        ball.lean += dt * 0.7f * calm
        ball.radius = min(across, tall) * (0.74f - 0.20f * gather + 0.05f * jolt * calm)
        ball.level = 0.5f
        ball.gone = 0f
        pose(ball)
    }

    private fun shows(v: SoundVoice) = v.level >= 0.006f && v.role != Role.EFFECTS

    private fun find(id: Int): Solid? {
        for (s in solids) if (s.used && s.id == id) return s
        return null
    }

    /** O sólido de uma nota que chega, ou nulo se ela não ganha um. */
    private fun raise(v: SoundVoice, frame: SoundFrame): Solid? {
        val noisy = v.noise > 0.5f
        val kick = v.role == Role.DRUMS && !noisy
        // Nota que já ia embora quando o efeito entrou não nasce agora. Uma onda contínua tem sempre o mesmo número.
        if (v.releasing || kick && v.age > 0.12f || !v.tone && v.id in served) return null
        val midi = Pitch.hzToMidi(v.hz).toFloat()
        val key = if (kick) KICK else if (noisy) LONER else if (v.tone) TONE else midi.roundToInt()
        val s = again(key, frame) ?: start(v, key, midi) ?: return null
        served[servedAt] = v.id
        servedAt = (servedAt + 1) % served.size
        s.id = v.id
        s.age = 0f
        s.top = 0f
        s.hit = 0.5f + 0.5f * v.velocity
        return s
    }

    private fun feed(s: Solid, v: SoundVoice, settings: StageSettings) {
        val noisy = v.noise > 0.5f
        val kick = v.role == Role.DRUMS && !noisy
        val midi = Pitch.hzToMidi(v.hz).toFloat()
        s.fed = true
        // Uma onda contínua muda de volume no caminho, e o tamanho vai junto; uma nota guarda a força com que nasceu.
        s.top = if (v.tone) v.level else max(s.top, v.level)
        s.level = v.level
        s.midi = midi
        // Grave é grande, agudo é pequeno; forte é grande, fraco é pequeno; ruído é só uma pedrinha.
        val large = (0.45f * 2f.pow(-(midi - 36f) / 36f)).coerceIn(0.11f, 0.46f)
        s.wanted = when {
            noisy -> 0.07f + 0.07f * v.velocity
            kick -> 0.24f + 0.08f * v.velocity
            else -> large * (0.50f + 0.62f * s.top.pow(0.45f))
        }
        s.waves = if (kick || noisy) 3f else (2.5f + (midi - 30f) * 0.20f).coerceIn(2.5f, 16f)
        s.pace = 0.35f + (midi - 36f) * 0.011f
        s.tinted = if (noisy || kick) 0f else 1f
        s.tint = if (noisy || kick) settings.theme.grainColor else settings.theme.frequency(v.hz)
        s.form[0] = if (noisy || kick) 1f else v.sine
        s.form[1] = v.triangle
        s.form[2] = v.square
        s.form[3] = v.saw
        // Meio seno e meio serra daria uma abóbora: a parte com pontas manda na silhueta, e o seno só a arredonda.
        s.form[0] *= 0.35f
        var sum = 0f
        for (k in 0..3) sum += s.form[k]
        for (k in 0..3) s.form[k] = if (sum > 0f) s.form[k] / sum else if (k == 0) 1f else 0f
    }

    /** O sólido que a mesma nota deixou há pouco: tocada de novo, ela o refaz em vez de juntar outro. */
    private fun again(key: Int, frame: SoundFrame): Solid? {
        if (key == LONER || key == TONE) return null
        for (s in solids) if (s.used && s.key == key && (key == KICK || !held(s.id, frame))) return s
        return null
    }

    private fun held(id: Int, frame: SoundFrame): Boolean {
        for (i in 0 until frame.voiceCount) if (frame.voices[i].id == id) return !frame.voices[i].releasing
        return false
    }

    private fun start(v: SoundVoice, key: Int, midi: Float): Solid? {
        val noisy = v.noise > 0.5f
        if (noisy) {
            var pebbles = 0
            for (k in solids) if (k.used && k.key == LONER && k.tinted == 0f) pebbles++
            if (pebbles >= PEBBLES) return null
        }
        // O baixo embaixo e a melodia em cima; cada altura tem a sua linha, e a mesma nota volta ao mesmo lugar.
        val row = (midi.roundToInt() * 0.618034f).mod(1f) * 2f - 1f
        val stray = if (noisy) (if (random() < 0.5f) -0.80f else 0.80f) else 0.10f * row
        val homeY = when {
            key == KICK -> KICK_Y
            noisy -> 0.70f * signed()
            v.role == Role.MELODY && !v.tone -> -0.56f + 0.20f * row
            v.role == Role.BASS || v.role == Role.SUB -> 0.42f + 0.10f * row
            v.tone -> 0f
            else -> 0.02f + 0.34f * row
        }
        val homeX = if (key == KICK) KICK_X else if (noisy) stray else place(midi) + stray
        var best: Solid? = null
        // A areia mais perto é que se junta: a de longe atravessaria a tela.
        for (k in solids) if (!k.used && (best == null || far(k, homeX, homeY) < far(best, homeX, homeY))) best = k
        val s = best ?: yielded(noisy) ?: return null
        s.key = key
        s.used = true
        s.formed = 0f
        s.gone = 1f
        s.stray = stray
        s.homeX = homeX
        s.homeY = homeY
        s.x = goalX(s)
        s.y = goalY(s)
        s.vx = 0f
        s.vy = 0f
        s.radius = 0f
        s.spin = random() * 2f * PI.toFloat()
        s.lean = random() * 2f * PI.toFloat()
        return s
    }

    /** Com todas as vagas ocupadas, cede a sua o sólido mais apagado; entre iguais, o mais velho. Uma pedrinha não apaga uma nota. */
    private fun yielded(noisy: Boolean): Solid? {
        var s: Solid? = null
        for (k in solids) {
            if (k.key == KICK || k.key == TONE || noisy && k.fed) continue
            if (s == null || faded(k) > faded(s)) s = k
        }
        if (s != null && s.gone < 0.9f) (parting.firstOrNull { !it.used } ?: parting.maxBy { it.gone }).body(s)
        return s
    }

    private fun faded(s: Solid) = (if (s.fed) 0f else 10f) + s.gone + 0.002f * min(s.age, 60f)

    /** Do grave à esquerda ao agudo à direita, como no teclado, dentro do que a música está usando. */
    private fun place(midi: Float): Float {
        if (highest <= 0f) return 0f
        val middle = (lowest + highest) / 2f
        return ((midi - middle) / max(9f, (highest - lowest) / 2f)).coerceIn(-1f, 1f) * 0.74f
    }

    private fun listenRange(dt: Float) {
        var low = 200f
        var high = 0f
        for (s in solids) {
            if (!s.used || !s.fed || s.tinted == 0f) continue
            low = min(low, s.midi)
            high = max(high, s.midi)
        }
        if (high == 0f) return
        if (highest <= 0f) {
            lowest = low
            highest = high
        }
        val open = 1f - exp(-dt / 0.15f)
        val close = 1f - exp(-dt / 5f)
        lowest += (low - lowest) * if (low < lowest) open else close
        highest += (high - highest) * if (high > highest) open else close
    }

    /** O dedo empurra o sólido para o lado e o faz inchar por um instante. */
    private fun press(s: Solid, settings: StageSettings, dt: Float) {
        val dx = s.x - space.x(settings.touchX)
        val dy = s.y - space.y(settings.touchY) + 0.01f
        val d = max(0.01f, hypot(dx, dy))
        val near = exp(-(d / (s.radius + 0.12f)).pow(2)) * settings.touchForce
        s.vx += dx / d * near * 13f * dt
        s.vy += dy / d * near * 13f * dt
        s.hit = max(s.hit, 0.6f * near)
    }

    /** O conjunto de notas se centra no palco; o monte do bumbo fica sempre no mesmo ponto. */
    private fun goalX(s: Solid) = (s.homeX - if (s.key == KICK) 0f else aroundX) * across
    private fun goalY(s: Solid) = (s.homeY - if (s.key == KICK) 0f else aroundY) * tall

    private fun far(s: Solid, homeX: Float, homeY: Float) = hypot(s.x - (homeX - aroundX) * across, s.y - (homeY - aroundY) * tall)

    /** O bumbo: uma onda corre pela placa, a areia salta quando ela passa, e os sólidos são empurrados para longe. */
    private fun thump(beat: Float, settings: StageSettings) {
        val force = beat * (0.55f + 0.45f * dropping) * if (settings.reduced) 0.35f else 1f
        shock[0] = KICK_X * across
        shock[1] = KICK_Y * tall
        shock[2] = 0f
        shock[3] = force
        for (s in solids) {
            if (!s.used || s.key == KICK) continue
            val dx = s.x - shock[0]
            val dy = s.y - shock[1]
            val d = max(0.05f, hypot(dx, dy))
            s.vx += dx / d * force * 0.85f
            s.vy += dy / d * force * 0.85f
            s.hit = max(s.hit, 0.75f * force)
        }
    }

    /** No drop, a bola que a subida apertou estoura e leva junto o que estiver por perto. */
    private fun burst(settings: StageSettings) {
        val force = if (settings.reduced) 0.5f else 2.6f
        for (s in solids) {
            if (!s.used || s.key == KICK) continue
            val d = max(0.05f, hypot(s.x, s.y))
            s.vx += s.x / d * force
            s.vy += s.y / d * force
            s.hit = 1f
        }
        blast = if (settings.reduced) 0.3f else 1f
        gather = 0f
        jolt = 1f
    }

    /** Os sólidos procuram o lugar da nota e se empurram para não se cobrirem. */
    private fun arrange(settings: StageSettings, dt: Float) {
        listenRange(dt)
        var area = 0f
        var weight = 0f
        var middleX = 0f
        var middleY = 0f
        for (s in solids) {
            if (!s.used) continue
            if (s.key >= 0) s.homeX += (place(s.midi) + s.stray - s.homeX) * (1f - exp(-dt / 0.30f))
            area += s.wanted * s.wanted * 4f
            weight += s.wanted
            middleX += s.homeX * s.wanted
            middleY += s.homeY * s.wanted
        }
        // O conjunto fica no meio do palco; dentro dele, cada nota guarda o seu lado.
        val shift = 1f - exp(-dt / 0.5f)
        aroundX += (middleX / max(weight, 0.01f) * 0.6f - aroundX) * shift
        aroundY += (middleY / max(weight, 0.01f) * 0.6f - aroundY) * shift
        // No drop os sólidos tomam a tela, mesmo que as notas sejam poucas e agudas.
        val fit = min(1.25f + 0.45f * dropping, sqrt(across * tall * 4f * (0.46f + 0.10f * dropping) / max(area, 0.01f)))
        val calm = if (settings.reduced) 0.45f else 1f
        for (s in solids) {
            // Sem nota, a cor da areia caída se perde quando ela volta ao gabarito ou vai para a bola da subida, que é de uma cor só.
            val fades = max(4f * gather, if (rested > 0f) 3.3f else 0f)
            s.stained = if (s.used) s.tinted else s.stained * exp(-dt * fades)
            if (!s.used) continue
            if (!s.fed) s.level *= exp(-dt / 0.10f)
            s.age += dt
            s.formed += dt
            // Meio volume ainda é um sólido quase inteiro; ele só se abre de verdade no fim da nota. E a nota mais curta dura o bastante
            // para ser vista: sem isso, no drop a areia mal se junta e já caiu.
            val left = (s.level / max(s.top, 1e-4f)).coerceIn(0f, 1f)
            val pebble = s.tinted == 0f && s.key == LONER
            val gone = if (s.age < if (pebble) 0.18f else if (s.key == KICK) 1.5f * SEEN else SEEN) 0f else 1f - left.pow(0.42f)
            s.gone += (gone - s.gone) * (1f - exp(-dt / if (gone < s.gone) 0.055f else 0.16f))
            s.hot += ((if (gone < 0.9f) 1f else 0f) - s.hot) * (1f - exp(-dt / if (gone < 0.9f) 0.03f else 0.45f))
            s.hit *= exp(-dt / 0.16f)
            val pump = if (s.key == KICK) 0.45f else 0.14f
            val goal = min(s.wanted * if (pebble) 1f else fit, LARGEST) * (1f + pump * s.hit)
            s.radius += (goal - s.radius) * (1f - exp(-dt / if (s.hit > 0.5f) 0.035f else 0.08f))
            s.ripple = (s.ripple + dt * s.pace * 2f * PI.toFloat()) % (2f * PI.toFloat())
            s.spin += dt * (0.25f + 0.5f * left) * calm * if (s.id % 2 == 0) 1f else -1f
            s.lean += dt * 0.7f * calm
            s.vx += (goalX(s) - s.x) * 14f * dt
            s.vy += (goalY(s) - s.y) * 14f * dt
            if (settings.touchForce > 0f) press(s, settings, dt)
            val keep = exp(-dt * 5.5f)
            s.vx *= keep
            s.vy *= keep
            s.x += s.vx * dt
            s.y += s.vy * dt
            if (s.gone > 0.985f && !s.fed) s.used = false
            pose(s)
        }
        repeat(3) { spread() }
        for (s in parting) if (s.used) {
            s.gone += (1.05f - s.gone) * (1f - exp(-dt / 0.10f))
            s.x += s.vx * dt
            s.y += s.vy * dt
            s.used = s.gone < 0.97f
        }
    }

    /** O monte do bumbo não sai do lugar: é ele que empurra os outros. */
    private fun mass(s: Solid) = s.radius * s.radius * if (s.key == KICK) 40f else 1f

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
                val share = mass(b) / (mass(a) + mass(b) + 1e-6f)
                val push = over * 0.35f / d
                a.x -= dx * push * share
                a.y -= dy * push * share
                b.x += dx * push * (1f - share)
                b.y += dy * push * (1f - share)
            }
            val roomX = max(0f, across - a.radius * 1.16f - 0.04f)
            val roomY = max(0f, tall - a.radius * 1.16f - 0.04f)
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

    private fun lift(s: Solid) = s.radius * 1.05f + 0.06f + 0.10f * s.top.pow(0.5f) + 0.10f * jolt * (1f - 0.5f * s.radius)

    private fun setSolid(p: GlProgram, s: Solid) {
        p.set("uSpot", s.x, s.y, lift(s), s.radius)
        p.set4("uTurn", 3, s.turn)
        p.set("uForm", s.form[0], s.form[1], s.form[2], s.form[3])
        p.set("uWave", s.waves, s.ripple, 0.020f * min(1f, s.level * 1.6f) * (1f - s.gone) + 0.04f * s.hit, s.gone)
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
        simulate.set("uJolt", jolt * if (s.reduced) 0.5f else 1f)
        simulate.set("uShock", shock[0], shock[1], shock[2], shock[3])
        simulate.set("uBall", ball.radius, gather, blast, if (s.reduced) 0.2f else 1f)
        simulate.set4("uBallTurn", 3, ball.turn)
        simulate.set("uRoom", across, tall)
        // O gabarito soprado se desfaz em um véu; uma nuvem cheia pareceria fuligem na placa clara.
        simulate.set("uBare", if (woken > 1f) 1f else if (s.theme.isDark) 0.30f else 0.12f)
        // Na placa clara a limalha contrasta mais: o pó de muitas notas juntas viraria uma mancha.
        simulate.set("uFade", if (s.theme.isDark) 1.3f else 4.2f)
        simulate.set("uGust", if (woken < 0.25f) (if (s.reduced) 0.5f else 1f) else 0f)
        simulate.set("uCoveredCount", space.coveredCount)
        simulate.set4("uCovered", StageSettings.COVERS, space.covered)
        simulate.set("uTouch", space.x(s.touchX), space.y(s.touchY), s.touchForce)
        gl.bindBufferBase(Gl.SHADER_STORAGE_BUFFER, 0, grainBuffer)
        for ((i, k) in solids.withIndex()) {
            setSolid(simulate, k)
            simulate.set("uFirst", i * GRAINS)
            simulate.set("uAlive", if (k.used) 1 else 0)
            simulate.set("uHit", k.hit)
            // Todo sólido tem a mesma areia, e a silhueta pequena precisa de menos: a sobra dela engrossa a grande da mesma coluna.
            val nest = nests[k.nest]
            val other = nests[nest.kind + COLUMNS * if (nest.row == 3) 0 else 1]
            simulate.set("uNest", nest.x, nest.y, nest.size, if (rested > 0f) 1f else 0f)
            simulate.set("uOther", other.x, other.y, other.size, SPARE[nest.row])
            simulate.set("uNestKind", nest.kind)
            gl.dispatchCompute(if (reset) GRAINS / GROUP else (shown(s) + GROUP - 1) / GROUP, 1, 1)
        }
        gl.memoryBarrier(Gl.SHADER_STORAGE_BARRIER_BIT)
    }

    /** Quantos grãos de cada sólido a qualidade de agora deixa ver. */
    private fun shown(s: StageSettings) = (GRAINS * (0.2f + 0.8f * s.quality)).toInt()

    private fun drawShade(s: StageSettings, k: Solid, depth: Float) {
        shade.use()
        setStage(shade, s)
        setSolid(shade, k)
        shade.set("uDepth", (if (s.theme.isDark) 0.85f else 0.42f) * depth)
        gl.bindVertexArray(empty)
        gl.drawArrays(Gl.TRIANGLE_STRIP, 4)
    }

    private fun drawBodies(s: StageSettings) {
        body.use()
        setStage(body, s)
        body.set("uAwake", s.theme.grainColor)
        body.set("uResting", s.theme.grainRestingColor)
        body.set("uGrain", s.density * if (s.theme.isDark) 0.52f else 0.42f)
        // A segunda camada de grãos e o avesso são o que mais pesa: na qualidade baixa ficam de fora.
        val fine = s.quality > 0.5f
        body.set("uFine", if (fine) 1f else 0f)
        gl.bindVertexArray(meshArray)
        for (k in parting) drawBody(k, fine)
        for (k in solids) drawBody(k, fine)
    }

    private fun drawBody(k: Solid, fine: Boolean) {
        if (!k.used || k.gone > 0.97f) return
        setSolid(body, k)
        body.set("uTint", k.tint.r, k.tint.g, k.tint.b, k.tinted * k.hot)
        // Pelos buracos vê-se o lado de dentro: primeiro as costas, depois a frente.
        if (fine && k.gone > 0.02f) {
            body.set("uFront", 0f)
            gl.drawElements(Gl.TRIANGLES, indexCount, Gl.UNSIGNED_INT, 0)
        }
        body.set("uFront", 1f)
        gl.drawElements(Gl.TRIANGLES, indexCount, Gl.UNSIGNED_INT, 0)
    }

    private fun drawGrains(s: StageSettings, flying: Boolean) {
        grains.use()
        setStage(grains, s)
        grains.set("uGrain", s.density * if (s.theme.isDark) 0.54f else 0.42f)
        grains.set("uResting", s.theme.grainRestingColor)
        grains.set("uAwake", s.theme.grainColor)
        grains.set("uEnergy", energy)
        grains.set("uSwept", swept)
        grains.set("uFlying", if (flying) 1f else 0f)
        val used = shown(s)
        for (shadow in 1 downTo 0) {
            grains.set("uShadow", shadow.toFloat())
            for ((i, k) in solids.withIndex()) {
                grains.set("uTint", k.tint.r, k.tint.g, k.tint.b, k.tinted * k.hot)
                grains.set("uStained", k.stained)
                grains.set("uSpot", k.x, k.y, lift(k), k.radius)
                grains.set("uFirst", i * GRAINS)
                gl.bindVertexArray(grainArrays[i])
                gl.drawArrays(Gl.POINTS, used)
            }
        }
    }

    override fun destroy() {
        listOf(simulate, body, shade, grains).forEach { it.delete() }
        plate.delete()
        screen.delete()
        intArrayOf(meshBuffer, indexBuffer, grainBuffer).forEach(gl::deleteBuffer)
        (grainArrays + meshArray + empty).forEach(gl::deleteVertexArray)
    }

    private companion object {
        const val SOLIDS = 16
        const val PARTING = 6
        const val PEBBLES = 3

        /** Nenhuma nota tem este número. */
        const val NOBODY = Int.MIN_VALUE
        const val LARGEST = 0.50f
        const val KICK_X = 0.50f
        const val KICK_Y = 0.56f
        const val KICK = -1
        const val LONER = -2
        const val TONE = -3

        /** O gabarito: seno, triângulo, quadrada e serra, o tamanho de cada linha, a areia que sobra nela e o vão entre as silhuetas. */
        const val COLUMNS = 4
        const val GAP = 0.30f
        val ROWS = floatArrayOf(1f, 0.76f, 0.58f, 0.44f)
        val SPARE = floatArrayOf(0f, 0f, 0.17f, 0.37f)

        /** Quanto silêncio até a areia voltar ao gabarito, em segundos: com a música parada e com ela só entre duas frases. */
        const val STILL_AFTER = 0.4f
        const val BETWEEN_PHRASES = 2.5f

        /** Quanto o último grão leva para cair e atravessar a tela até o desenho dele, em segundos. */
        const val HOMECOMING = 4.3f

        /** Quanto a nota mais curta fica inteira, em segundos. */
        const val SEEN = 0.38f
        const val RINGS = 44

        /** Divide por 3 e por 4, e as lâminas são medidas nela: pontas e cantos caem em cima de um meridiano. */
        const val SPOKES = 144
        const val GRAINS = 2048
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
// Onde começa cada lâmina da serra, em 144 avos de volta, e até onde ela vai: nenhuma é igual à outra.
const float BLADE[13] = float[13](0.0, 9.0, 24.0, 35.0, 49.0, 57.0, 70.0, 86.0, 96.0, 108.0, 122.0, 131.0, 144.0);
const float TIP[12] = float[12](0.94, 1.16, 0.88, 1.08, 0.82, 1.12, 0.98, 1.18, 0.86, 1.04, 1.14, 0.90);
float blade(float a) {
  float x = fract(a / TAU + 0.00001) * 144.0;
  int k = 0;
  for (int i = 1; i < 12; ++i) if (x >= BLADE[i]) k = i;
  float t = clamp((x - BLADE[k]) / (BLADE[k + 1] - BLADE[k] - 1.0), 0.0, 1.0);
  return mix(0.46, TIP[k], pow(t, 1.7));
}
float bulge(float x, float e) { return sign(x) * pow(abs(x), e); }
// Ponto da superfície para uma latitude e uma longitude.
vec3 solid(float lat, float lon) {
  float c = cos(lat), s = sin(lat);
  vec2 way = vec2(cos(lon), sin(lon));
  vec3 p = uForm.x * vec3(way * c, s);
  if (uForm.y > 0.0) p += uForm.y * vec3(way * three(lon) * 1.12 * bulge(c, 0.42), 0.56 * bulge(s, 0.62));
  if (uForm.z > 0.0) p += uForm.z * vec3(way * four(lon) * bulge(c, 0.24), 0.78 * bulge(s, 0.24));
  if (uForm.w > 0.0) {
    // Como uma rosa do deserto: grossa no meio, fina na ponta, e as lâminas se curvam para o mesmo lado.
    float far = blade(lon) * bulge(c, 0.62), bend = 0.62 * far;
    p += uForm.w * vec3(mat2(cos(bend), sin(bend), -sin(bend), cos(bend)) * way * far, 0.50 * bulge(s, 0.85));
  }
  // O som corre pela superfície em anéis: poucos e largos no grave, muitos e finos no agudo.
  float ring = sin(lat * uWave.x - uWave.y) * uWave.z;
  return p * (1.0 + ring) * (1.0 - 0.12 * uWave.w);
}
mat3 turned() { return mat3(uTurn[0].xyz, uTurn[1].xyz, uTurn[2].xyz); }
"""

        /** Quem sai primeiro quando o sólido se desfaz: o vento começa por um lado e leva a areia para o outro. */
        const val LEAVE = """
const vec3 WIND = vec3(0.62, 0.70, -0.35);
// `side` é a direção do ponto a partir do centro, na tela; `at`, o ponto no sólido.
float leaving(vec3 side, vec3 at, float chance) {
  float patch_ = noise2(at.xy * 3.4 + at.z * 2.3 + 5.0);
  return 0.46 * (0.5 + 0.5 * dot(side, WIND)) + 0.18 * patch_ + 0.36 * chance;
}
"""

        const val SIMULATE = """
// x, y, altura, luz (negativa: do outro lado do sólido) ou, fora dele, o quanto acabou de cair: 1 no ar, 0 quando assenta
// velocidade e onde está: na bola da subida (2), preso ao sólido (1), no ar (0) ou no chão (-1)
struct Grain { vec4 place; vec4 speed; };
layout(std430, binding = 0) buffer Grains { Grain grains[]; };
uniform int uFrame, uReset, uFirst, uAlive, uCoveredCount;
uniform float uDt, uJolt, uHit, uGust, uBare, uFade;
uniform vec2 uRoom;         // meia largura e meia altura da área livre
uniform vec4 uCovered[${StageSettings.COVERS}];
uniform vec4 uShock;        // de onde o bumbo saiu, há quanto tempo, força
uniform vec4 uBall;         // raio, quanto já se juntou, estouro, quanto treme
uniform vec4 uBallTurn[3];
uniform vec3 uTouch;
uniform vec4 uNest;         // a silhueta em que esta areia descansa: x, y, tamanho, e 1 quando é hora de voltar a ela
uniform vec4 uOther;        // a que recebe a sobra: x, y, tamanho, quanto sobra
uniform int uNestKind;
const vec3 LAMP = vec3(-0.40, -0.62, 0.675);

vec2 outline(float a) {
  vec2 way = vec2(cos(a), sin(a));
  if (uNestKind == 1) return way * three(a) * 1.12;
  if (uNestKind == 2) return way * four(a);
  // A onda dente de serra enrolada em um círculo.
  if (uNestKind == 3) return way * mix(0.74, 1.10, fract(a / TAU * 9.0));
  return way;
}

// O lugar de um grão no gabarito, sempre o mesmo. Entre seis ângulos, vale mais o que anda mais no contorno: a linha sai por igual.
vec2 nest(uint own) {
  vec4 at = rand(own) < uOther.w ? uOther : uNest;
  float sum = 0.0;
  vec2 from = vec2(0.0), to = from;
  for (int k = 0; k < 6; ++k) {
    float a = rand(own) * TAU;
    vec2 p = outline(a - 0.015), q = outline(a + 0.015);
    float walk = distance(p, q);
    sum += walk;
    if (rand(own) * sum <= walk) { from = p; to = q; }
  }
  // O traço tem a mesma espessura em todas, de alguns grãos, e uns poucos caíram ao lado.
  float r = 0.0065 * strays(rand(own)) + 0.12 * pow(rand(own), 16.0), way = rand(own) * TAU;
  return at.xy + at.z * mix(from, to, rand(own)) + r * vec2(cos(way), sin(way));
}

void main() {
  uint i = gl_GlobalInvocationID.x + uint(uFirst);
  uint s = pcg(i * 1973u + uint(uFrame) * 26699u);
  uint own = pcg(i * 7919u + 13u);
  float nature = rand(own), nature2 = rand(own), nature3 = rand(own), order = rand(own), turnIn = rand(own);
  vec4 g = grains[i].place, v = grains[i].speed;
  if (uReset == 1) {
    g = vec4(nest(own), 0.0, 0.0);
    v = vec4(0.0, 0.0, 0.0, -1.0);
  }
  float lat = asin(clamp(nature * 2.0 - 1.0, -1.0, 1.0)), lon = nature2 * TAU;
  bool holds = uAlive == 1;
  vec3 at = vec3(0.0), p = vec3(0.0);
  if (holds) {
    at = solid(lat, lon);
    p = turned() * at;
    holds = leaving(normalize(p), at, order) > uWave.w * 1.04;
  }
  if (holds) {
    float e = 0.02, high = clamp(lat, -1.55, 1.55);
    vec3 n = cross(solid(high, lon + e) - solid(high, lon - e), solid(high + e, lon) - solid(high - e, lon));
    n = normalize(turned() * n + p * 1e-5);
    // A maioria fica encaixada e uns poucos sobram para fora; no ataque, a pancada os solta por um instante.
    float out_ = 0.004 + 0.045 * pow(nature3, 6.0) + uHit * (0.012 + 0.16 * pow(turnIn, 5.0));
    vec3 home = vec3(uSpot.xy, uSpot.z) + p * uSpot.w + n * out_;
    vec3 before = g.xyz;
    float chase = v.w > 0.5 && v.w < 1.5 ? 60.0 : mix(14.0, 40.0, nature3);
    g.xyz += (home - g.xyz) * (1.0 - exp(-uDt * chase));
    v.xyz = (g.xyz - before) / uDt;
    if (distance(g.xyz, home) < 0.02) v.w = 1.0;
    else if (v.w != 1.0) v.w = 0.0;
    g.w = v.w == 1.0 ? (0.02 + max(dot(n, LAMP), 0.0)) * (n.z < -0.05 ? -1.0 : 1.0) : 1.0;
  } else if (order < uBall.y * 1.02) {
    // A subida: a areia solta sobe em espiral e forma uma bola, larga e rala no começo, apertada no fim.
    float loose = 1.0 - uBall.y;
    vec3 way = mat3(uBallTurn[0].xyz, uBallTurn[1].xyz, uBallTurn[2].xyz) * vec3(cos(lat) * cos(lon), cos(lat) * sin(lon), sin(lat));
    float ring = sin(lat * 9.0 - float(uFrame) * uDt * 7.0) * 0.022 * uBall.y * uBall.w;
    float r = uBall.x * (1.0 + ring + loose * 0.9 * (turnIn - 0.35)) + (rand(s) - 0.5) * 0.035 * uBall.y * uBall.y * uBall.w;
    vec3 home = way * r + vec3(0.0, 0.0, uBall.x * 0.9);
    vec3 before = g.xyz;
    g.xyz += (home - g.xyz) * (1.0 - exp(-uDt * mix(2.0, 9.0, nature3) * (0.6 + uBall.y)));
    v = vec4(clamp((g.xyz - before) / uDt, -3.0, 3.0), 2.0);
    g.w = (0.02 + max(dot(way, LAMP), 0.0)) * (way.z < -0.05 ? -1.0 : 1.0);
  } else {
    if (v.w > 0.5) g.w = 1.0;
    if (v.w > 1.5) {
      vec3 way = normalize(g.xyz - vec3(0.0, 0.0, uBall.x * 0.9) + 1e-4);
      v = vec4(way * uBall.z * (0.9 + 3.4 * rand(s) * nature3) + vec3(0.0, 0.0, 0.7 * uBall.z), 0.0);
    } else if (v.w > 0.5) {
      // O vento o leva: sai com um resto do giro e cai um pouco adiante.
      vec3 out_ = normalize(g.xyz - uSpot.xyz + 1e-4);
      v.xyz = clamp(v.xyz * 0.25, -0.4, 0.4) + out_ * (0.04 + 0.36 * rand(s)) + (vec3(rand(s), rand(s), rand(s)) - 0.5) * 0.36;
      // Perto da beira direita o vento vira, para a areia não ir parar fora da tela.
      v.xy += WIND.xy * vec2(uSpot.x > uRoom.x * 0.30 ? -1.0 : 1.0, uSpot.y > uRoom.y * 0.45 ? -0.5 : 1.0) * (0.10 + 0.60 * rand(s));
      v.w = 0.0;
    }
    // Quem ainda corria para o sólido quando ele se desfez não pode sair da tela como um tiro.
    float fast = length(v.xyz), most = 0.9 + 3.5 * uBall.z;
    if (fast > most) v.xyz *= most / fast;
    if (g.z > 0.0) {
      // Quem só pula no lugar mal aparece: senão, cada batida acenderia o leito inteiro.
      g.w = max(abs(g.w) * exp(-uDt * mix(0.5, 1.5, nature) * (uFade - 1.0)), clamp(g.z * 5.0, 0.0, 1.0) * uBare);
      v.z -= 2.6 * uDt;
      v.xy *= exp(-uDt * 1.2);
      v.w = 0.0;
    } else {
      v.xy *= exp(-uDt * 11.0);
      v.w = -1.0;
      g.w = abs(g.w) * exp(-uDt * mix(2.0, 5.5, nature) * uFade);
      if (rand(s) < uGust * uDt * 14.0) v.xyz = vec3((vec2(rand(s), rand(s)) - 0.5) * 1.5, 0.35 + 0.65 * rand(s));
      if (uNest.w > 0.0) g.xy += (nest(own) - g.xy) * (1.0 - exp(-uDt * mix(2.2, 5.0, nature3)));
      if (uJolt > 0.5 && rand(s) < uDt * 12.0) v.z = uJolt * (0.10 + 0.50 * rand(s) * nature3);
      // A onda do bumbo passa e joga a areia para o alto e para fora.
      vec2 away = g.xy - uShock.xy;
      float dist = length(away), wave = abs(dist - uShock.z * 3.0);
      if (wave < 0.10 && uShock.z < 0.6 && rand(s) < uDt * 34.0) {
        // Ela para no anel mais perto: de bumbo em bumbo, a areia espalhada vira ondas em volta do monte, como em uma placa que vibra.
        float up = max(0.10, uShock.w * exp(-dist * 0.5) * (0.25 + 0.75 * nature3)), ring = (floor(dist / 0.19) + 0.5) * 0.19;
        float shift = ring - dist + (rand(s) + rand(s) - 1.0) * 0.045;
        v.xyz = vec3(away / max(dist, 0.02) * clamp(shift * 1.5 / up, -0.9, 0.9), up);
      }
    }
    vec2 d = g.xy - uTouch.xy;
    float near = exp(-dot(d, d) / 0.022) * uTouch.z;
    if (near > mix(0.02, 0.75, nature * nature2)) v.xy += normalize(d + 1e-4) * near * uDt * 16.0;
    // O gabarito já fica na área livre: ali ninguém precisa sair do lugar.
    for (int n = 0; n < uCoveredCount && uNest.w == 0.0; ++n) {
      vec2 outward;
      float inside = buried(g.xy, uCovered[n], outward);
      if (inside > -0.02 - 0.34 * nature3 * nature3) v.xy += outward * (0.35 + 7.0 * max(inside, 0.0)) * uDt * 9.0;
    }
    // Nada fica cortado pela beira da tela: quem cai perto dela escorre para dentro.
    vec2 past = max(abs(g.xy) - uRoom + 0.03 + 0.26 * nature3 * nature3, 0.0);
    if (uNest.w == 0.0) v.xy -= sign(g.xy) * min(past, 0.3) * uDt * (g.z > 0.0 ? 30.0 : 90.0);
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
  float a = heading(q);
  // Longe da placa, a penumbra arredonda as pontas da sombra.
  float edge = 0.40 + 0.56 * (uForm.x + uForm.y * three(a) * 1.12 + uForm.z * four(a) + uForm.w * 0.90);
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
out vec3 vSide;    // do centro para o ponto, na tela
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
  vSide = t * p;
  vAt = p;
  vec2 px = uStage.xy + (uSpot.xy + (t * p).xy * uSpot.w) * uStage.z;
  px.y -= uSpot.z * uStage.z * 0.10;
  gl_Position = vec4(px.x / uSize.x * 2.0 - 1.0, 1.0 - px.y / uSize.y * 2.0, 0.0, 1.0);
}
"""

        /** Areia pousada em areia: cada grão tem a sua luz, a sua inclinação e a sua dose da cor da nota; entre eles há sombra. */
        const val BODY_FRAGMENT = """
in vec3 vAt;
in vec3 vFace;
in vec3 vNormal;
in vec3 vSide;
out vec4 oColor;
uniform vec3 uStage, uResting, uAwake;
uniform vec4 uSpot, uWave, uTint;
uniform float uDark, uGrain, uFront, uFine;
const vec3 LAMP = vec3(-0.40, -0.62, 0.675);

// Quanto o grão cobre, a luz no lombo dele e duas sortes.
vec4 grainAt(vec2 p, float side, float salt) {
  vec2 q = p / side, cell = floor(q);
  float a = hash21(cell + salt), b = hash21(cell + salt + 31.0), c = hash21(cell + salt + 77.0);
  vec2 d = q - cell - mix(vec2(0.30), vec2(0.70), vec2(a, b));
  float turn = 6.2831853 * fract(a * 17.0 + c);
  d = vec2(cos(turn) * d.x + sin(turn) * d.y, cos(turn) * d.y - sin(turn) * d.x) * (uDark > 0.5 ? vec2(0.90, 1.14) : vec2(0.62, 1.60));
  float r = length(d) / mix(0.34, 0.56, c);
  float soft = 1.6 / (side * uSpot.w * uStage.z);
  float back = 0.80 + 0.9 * clamp(-d.y - d.x * 0.6, -0.5, 0.5);
  return vec4(1.0 - smoothstep(1.0 - soft, 1.0 + soft, r), back, b, fract(b * 7.0 + c * 3.0));
}

// A cor de um grão sob a lâmpada: o tombo de cada um muda a luz dele, e só uns brilham.
vec3 lit(vec3 n, vec4 grain) {
  vec3 tip = vec3(fract(grain.w * 5.3), fract(grain.z * 9.1), 0.5) - 0.5;
  vec3 m = normalize(n + tip * 0.95);
  float sun = max(dot(m, LAMP), 0.0), sky = 0.5 + 0.5 * dot(n, vec3(-0.1, -0.55, 0.8));
  float shine = pow(max(dot(m, normalize(LAMP + vec3(0.0, 0.0, 1.0))), 0.0), 24.0);
  float dose = uTint.a * mix(0.42, 1.0, smoothstep(0.05, 0.55, grain.w));
  vec3 sand = mix(uAwake, uTint.rgb, dose);
  if (uDark > 0.5) return sand * grain.y * mix(0.62, 1.18, grain.z) * (0.020 + 0.085 * sky + 0.98 * sun * sqrt(sun)) + sand * shine * 0.16;
  // Limalha é metal: a face virada para a lâmpada devolve a luz, e uma ou outra cintila.
  sand = mix(uResting, uTint.rgb * 1.15, dose);
  return sand * grain.y * mix(0.55, 1.25, grain.z) * (0.16 + 0.34 * sky + 1.75 * sun * sun)
    + vec3(0.95, 0.97, 1.0) * (0.03 * sun + shine * 0.55 * step(0.50, grain.z));
}

void main() {
  bool front = gl_FrontFacing;
  if (front != (uFront > 0.5)) discard;
  vec3 n = normalize(vNormal);
  if (n.z < 0.0) n = -n;
  // Cada grão mora em uma face do cubo mais perto dele, para não esticar.
  vec3 w = abs(vFace);
  vec2 p = w.z > max(w.x, w.y) ? vAt.xy : w.x > w.y ? vAt.yz + 9.0 : vAt.xz + 21.0;
  float side = uGrain * 3.3 / (uSpot.w * uStage.z);
  vec4 low = grainAt(p, side, 0.0), high = vec4(0.0);
  if (uFine > 0.5) high = grainAt(mat2(0.82, 0.57, -0.57, 0.82) * p, side * 1.25, 400.0);
  float gone = uWave.w * 1.04;
  vec3 toward = normalize(vSide);
  // Na beirada não há miolo: a silhueta é feita dos grãos que sobraram, e não de uma linha.
  float rim = front ? smoothstep(0.02, 0.42, n.z) : 1.0;
  low.x *= step(gone, leaving(toward, vAt, low.w)) * step(low.z, rim * 1.6);
  high.x *= step(gone, leaving(toward, vAt, high.w)) * step(high.z, rim * 1.3 + 0.12);
  float firm = step(gone, leaving(toward, vAt, 0.0)) * smoothstep(0.55, 0.75, rim);
  float alpha = max(firm, max(low.x, high.x));
  if (alpha < 0.01) discard;
  // Entre um grão e outro se vê a sombra de dentro.
  vec4 deep = vec4(1.0, 0.55, 0.2, 0.4);
  vec3 c = lit(n, deep) * (uDark > 0.5 ? 0.42 : 0.80);
  c = mix(c, lit(n, low) * 0.86, low.x);
  if (high.x > 0.0) c = mix(c, lit(n, high), high.x);
  if (!front) c *= 0.22;
  oColor = vec4(toScreen(c, gl_FragCoord.xy) * alpha, alpha);
}
"""

        const val GRAIN_VERTEX = """
layout(location = 0) in vec4 aPlace;
layout(location = 1) in vec4 aSpeed;
uniform vec2 uSize;
uniform vec3 uStage, uResting, uAwake;
uniform vec4 uTint, uSpot;
uniform float uGrain, uDark, uEnergy, uSwept, uFlying, uStained;
uniform int uFirst;
out vec3 vColor;
out float vAlpha;
void main() {
  // A bola da subida fica por trás dos sólidos, junto com o chão. Quem está do outro lado de alguma coisa não aparece.
  bool gathers = aSpeed.w > 1.5, flies = aSpeed.w > -0.5 && !gathers;
  // Quem pula rente à placa passa por baixo dos sólidos.
  bool above = flies && (aSpeed.w > 0.5 || aPlace.z > 0.22);
  if (above != (uFlying > 0.5) || (gathers || aSpeed.w > 0.5) && aPlace.w < 0.0) {
    gl_Position = vec4(2.0, 2.0, 0.0, 1.0);
    gl_PointSize = 1.0;
    return;
  }
  uint s = pcg(uint(uFirst + gl_VertexID) * 9781u + 77u);
  float r1 = rand(s), r2 = rand(s), r3 = rand(s), r4 = rand(s);
  bool rides = aSpeed.w > 0.5 && !gathers;
  float up = aPlace.z, fast = length(aSpeed.xy);
  float size = uGrain * mix(0.72, 1.75, r1 * r1 * r1) * (1.0 + up * 0.25);
  float stretch = uDark > 0.5 ? mix(1.0, 1.4, r2) : mix(2.0, 4.6, r2 * r2);
  float angle = r3 * 6.2831853;
  // Com som, a areia que assenta some quase toda na placa: fica um leito ralo, e quem aparece é o sólido. No repouso, ela volta.
  float bed = uDark > 0.5 ? 0.26 : 0.05, settled = rides || gathers ? 0.0 : uSwept * (1.0 - smoothstep(0.0, 0.35, aPlace.w));
  size *= 1.0 - settled * (fract(r4 * 13.0) < bed ? 0.25 : 1.0);
  if (size < 0.12) {
    gl_Position = vec4(2.0, 2.0, 0.0, 1.0);
    gl_PointSize = 1.0;
    return;
  }
  if (rides && uDark < 0.5) {
    // Limalha em ímã: em pé na superfície, ela aponta para fora na beirada.
    vec2 away = (aPlace.xy - uSpot.xy) / max(uSpot.w, 0.02);
    float edge = smoothstep(0.55, 0.95, length(away));
    angle = mix(angle, heading(away) + (r3 - 0.5) * 1.2, step(0.5, edge));
  }
  if (!rides && fast > 0.3) {
    angle = heading(aSpeed.xy);
    stretch = min(stretch + fast * 0.5, 5.0);
  }
  vec2 px = uStage.xy + aPlace.xy * uStage.z;
  if (uShadow > 0.5) {
    px += vec2(0.35, 0.75) * uGrain * 0.55 + vec2(0.40, 0.62) * up * uStage.z * 0.52;
    size *= 1.0 + up * 2.5;
    vColor = vec3(0.0);
    vAlpha = rides || gathers ? 0.0 : (uDark > 0.5 ? 0.60 : 0.22) / (1.0 + up * 12.0);
  } else {
    px.y -= up * uStage.z * 0.10;
    // Quem cai guarda a cor da nota até assentar: cinza, ela pareceria mofo na placa clara.
    float worn = gathers ? 0.0 : flies ? 1.0 : smoothstep(0.0, 0.30, aPlace.w);
    vec3 awake = mix(uAwake, uTint.rgb, rides ? uTint.a * mix(0.42, 1.0, smoothstep(0.05, 0.55, r2)) : 0.90 * uStained * worn);
    float light = 0.95;
    float dose = gathers ? 0.0 : uTint.a * mix(0.42, 1.0, smoothstep(0.05, 0.55, r2));
    if (uDark < 0.5 && (rides || gathers)) awake = mix(uResting, uTint.rgb * 1.15, dose);
    if (gathers) light = uDark > 0.5 ? 0.05 + 1.05 * aPlace.w : 0.22 + 1.5 * aPlace.w * aPlace.w;
    else if (!flies) light = mix(0.95, uDark > 0.5 ? 0.62 : 1.35, uEnergy);
    else if (rides) light = uDark > 0.5 ? 0.08 + 1.05 * aPlace.w : 0.30 + 1.6 * aPlace.w * aPlace.w;
    vColor = mix(uResting, awake, uEnergy) * mix(0.64, 1.14, r4) * light;
    vAlpha = 1.0;
  }
  putGrain(px, uSize, size, stretch, angle, r2 * 6.2831853);
}
"""
    }
}
