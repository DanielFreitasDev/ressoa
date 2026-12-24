package app.ressoa.visual

import app.ressoa.engine.SongScore
import app.ressoa.theory.Role
import app.ressoa.visual.gl.FullScreen
import app.ressoa.visual.gl.Gl
import app.ressoa.visual.gl.GlPlate
import app.ressoa.visual.gl.GlProgram
import app.ressoa.visual.gl.Glsl
import app.ressoa.visual.gl.GrainArt
import app.ressoa.visual.gl.floatBuffer
import app.ressoa.visual.gl.readGrains
import kotlin.math.PI
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/**
 * Desenha o céu da [ConstellationEffect]: o mapa gravado na placa, a via láctea, os fios e as estrelas.
 *
 * Cada grão tem lugar marcado e aparece quando a música chega na hora dele. Nada aqui se simula: pausar, voltar ou pedir só o retrato
 * dá sempre a mesma imagem.
 */
internal class StarSky(private val gl: Gl) {
    private val screen = FullScreen(gl)
    private val plate = GlPlate(gl, screen)
    private val chart = GlProgram.draw(gl, FullScreen.VERTEX, Glsl.RANDOM + Glsl.OUTPUT + CHART)
    private val grains = GlProgram.draw(gl, Glsl.RANDOM + GrainArt.PUT + VERTEX, Glsl.OUTPUT + GrainArt.FRAGMENT)
    private val buffer = gl.genBuffer()
    private val array = gl.genVertexArray()
    private val dustArray = gl.genVertexArray()
    private val data = floatBuffer(GRAINS * FLOATS)

    /** Os grãos começam pelo lugar dos fios, que muda de quantidade com o tamanho do céu sem empurrar os outros. */
    private var threads = 0

    /** Os primeiros grãos fazem sombra; os outros são pó fino demais para isso. */
    private var solid = 0
    private var count = 0
    private var luck = 1

    var progress = 0f
    var soft = 0.01f
    var zoom = 1f

    /** Quanto uma estrela perde de luz por segundo; zero quando o céu é de uma partitura. */
    var fades = 0f

    /** Parte dos grãos que se usa. Vale na próxima montagem. */
    var detail = 1f

    /** Quanto cada estrela soa agora; cai devagar, e assim a frase deixa um rastro. */
    private val glow = FloatArray(STARS)
    private val waves = FloatArray(WAVES * 4)
    private val waveTints = FloatArray(WAVES * 4)
    private var nextWave = 0

    /** Os fios que a batida pode percorrer: de que estrela a que estrela, a partir de que hora e com que comprimento. */
    private val linkFrom = IntArray(LINKS) { -1 }
    private val linkTo = IntArray(LINKS)
    private val linkAt = FloatArray(LINKS)
    private val linkLength = FloatArray(LINKS)

    /** Cada batida sai da estrela que canta e corre pelos fios: caminho já andado, força, e a que distância está cada estrela. */
    private val pulses = FloatArray(PULSES * 4)
    private val hops = FloatArray(PULSES * STARS)
    private var nextPulse = 0

    /** Rastros de estrela: raio, força, quanto a volta já girou e o comprimento do arco. O quarto número da cor é a altura, de 0 a 1. */
    val trails = FloatArray(TRAILS * 4)
    val trailTints = FloatArray(TRAILS * 4)

    /** Quanto os arcos de uma nota se afastam uns dos outros: uma nota sozinha toma o céu, um acorde a deixa na linha dela. */
    var fan = 0.05f

    /** O espectro ao longo da via láctea. */
    val bands = FloatArray(SoundFrame.BANDS)

    /** Tempo que só anda com som: é ele que faz o fio vibrar. */
    var clock = 0f

    /** Volume de agora, que clareia ou escurece o que já está desenhado. */
    var loud = 1f

    /** Tamanho do céu e quanto ele girou: a subida o recolhe, o drop o abre. */
    var spread = 1f
    var turn = 0f

    /** O anel do drop: raio e força. */
    var burst = 100f
    var burstForce = 0f

    /** O prato faz a poeira cintilar: qual sorteio, e quanto ele ainda brilha. */
    var twinkle = 0f
    var twinkleForce = 0f

    private val ways = FloatArray(RUNS * 4)
    private val runs = FloatArray(RUNS * 4)
    private val runTints = FloatArray(RUNS * 4)
    private val runSeconds = FloatArray(RUNS)
    private var nextRun = 0

    init {
        gl.bindBuffer(Gl.ARRAY_BUFFER, buffer)
        gl.bufferData(Gl.ARRAY_BUFFER, GRAINS * FLOATS * 4, Gl.DYNAMIC_DRAW)
        gl.readGrains(array, buffer, FLOATS / 4)
    }

    fun step(dt: Float) {
        for (i in glow.indices) glow[i] *= exp(-dt / 0.9f)
        for (i in 0 until WAVES) waves[i * 4 + 2] += dt
        for (i in 0 until PULSES) {
            pulses[i * 4] += dt * PULSE_SPEED
            pulses[i * 4 + 1] *= exp(-dt / 0.75f)
        }
        for (i in 0 until RUNS) {
            val t = runs[i * 4] + dt / runSeconds[i].coerceAtLeast(0.05f)
            runs[i * 4] = min(t, 1f)
            if (t >= 1f) runs[i * 4 + 1] *= exp(-dt / 0.7f)
        }
    }

    fun shine(star: Int, level: Float) {
        if (star < STARS) glow[star] = max(glow[star], min(1f, level.pow(0.6f)))
    }

    /**
     * Uma nota encosta na placa em ([x], [y]), em unidades do mapa: uma onda no pó em volta e um anel de areia da cor dela, que chega
     * até [reach].
     */
    fun touch(x: Float, y: Float, force: Float, c: LinearColor, reach: Float) {
        val i = nextWave * 4
        nextWave = (nextWave + 1) % WAVES
        waves[i] = x
        waves[i + 1] = y
        waves[i + 2] = 0f
        waves[i + 3] = force
        waveTints[i] = c.r
        waveTints[i + 1] = c.g
        waveTints[i + 2] = c.b
        waveTints[i + 3] = reach
    }

    /** Solta uma batida na estrela [origin]: ela corre pelos fios que já existem, para todos os lados. */
    fun beat(origin: Int, force: Float) {
        if (origin !in 0 until STARS) return
        val p = nextPulse
        nextPulse = (nextPulse + 1) % PULSES
        val base = p * STARS
        hops.fill(UNREACHED, base, base + STARS)
        hops[base + origin] = 0f
        // São poucas dezenas de fios: repetir até nada mudar é mais curto do que guardar uma fila.
        do {
            var changed = false
            for (k in 0 until LINKS) {
                if (linkFrom[k] < 0 || linkAt[k] > progress) continue
                val a = base + linkFrom[k]
                val b = base + linkTo[k]
                if (hops[a] + linkLength[k] < hops[b] - 1e-4f) { hops[b] = hops[a] + linkLength[k]; changed = true }
                if (hops[b] + linkLength[k] < hops[a] - 1e-4f) { hops[a] = hops[b] + linkLength[k]; changed = true }
            }
        } while (changed)
        pulses[p * 4] = 0f
        pulses[p * 4 + 1] = force
    }

    private fun tie(k: Int, a: Int, b: Int, at: Float, length: Float) {
        linkFrom[k] = a
        linkTo[k] = b
        linkAt[k] = at
        linkLength[k] = length
    }

    /** Um grão claro corre de uma estrela a outra em [seconds] e puxa o fio atrás dele. */
    fun run(x0: Float, y0: Float, x1: Float, y1: Float, seconds: Float, c: LinearColor) {
        val i = nextRun * 4
        runSeconds[nextRun] = seconds
        nextRun = (nextRun + 1) % RUNS
        ways[i] = x0
        ways[i + 1] = y0
        ways[i + 2] = x1
        ways[i + 3] = y1
        runs[i] = 0f
        runs[i + 1] = 1f
        runTints[i] = c.r
        runTints[i + 1] = c.g
        runTints[i + 2] = c.b
    }

    /** Outra música, ou nenhuma: nada do que soava antes vale para as estrelas de agora. */
    fun forget() {
        glow.fill(0f)
        for (i in 0 until WAVES) waves[i * 4 + 2] = 100f
        for (i in 0 until RUNS) runs[i * 4 + 1] = 0f
        for (i in 0 until PULSES) pulses[i * 4 + 1] = 0f
        linkFrom.fill(-1)
        burstForce = 0f
    }

    /**
     * Monta os grãos do céu inteiro. [dp] é quantos dp tem uma unidade do mapa, já enquadrado, e [most] é o mais que ela chega a ter nesta
     * tela: os fios ficam com lugar para isso.
     */
    fun load(stars: StarMap, score: SongScore, theme: StageTheme, dp: Float, most: Float, transpose: Int) {
        data.clear()
        links(stars, theme, dp, transpose)
        threads = stars.from.indices.sumOf { k ->
            val a = stars.from[k]
            val b = stars.to[k]
            along(hypot(stars.x[b] - stars.x[a], stars.y[b] - stars.y[a]) * most, core(stars.light[a]), core(stars.light[b]))
        }
        skipTo(threads)
        luck = 11
        for (s in 0 until stars.size) {
            star(stars.x[s], stars.y[s], stars.light[s], stars.time[s], s, theme.note((stars.pitch[s] + transpose).toDouble()))
        }
        dust(theme)
        solid = data.position() / FLOATS
        milk(stars, score, theme, transpose)
        runners()
        upload()
    }

    /** Refaz os fios para o céu do tamanho de agora. Nada mais depende dele, e os outros grãos nem se mexem. */
    fun relink(stars: StarMap, theme: StageTheme, dp: Float, transpose: Int) {
        data.clear()
        data.limit(threads * FLOATS)
        links(stars, theme, dp, transpose)
        replace(0)
    }

    private fun links(stars: StarMap, theme: StageTheme, dp: Float, transpose: Int) {
        luck = 7
        for (k in stars.from.indices) {
            val a = stars.from[k]
            val b = stars.to[k]
            link(
                stars.x[a], stars.y[a], stars.x[b], stars.y[b], stars.leaves[k], stars.arrives[k],
                core(stars.light[a]), core(stars.light[b]), dp, a, b,
                theme.note((stars.pitch[a] + transpose).toDouble()), theme.note((stars.pitch[b] + transpose).toDouble()),
            )
            tie(k, a, b, stars.arrives[k], hypot(stars.x[b] - stars.x[a], stars.y[b] - stars.y[a]))
        }
    }

    /** Um céu sem partitura: lugar para [SLOTS] estrelas e [POURS] punhados de pó. */
    fun clear(theme: StageTheme) {
        data.clear()
        luck = 7
        skipTo(SLOTS * SLOT_GRAINS)
        dust(theme)
        asleep(theme)
        solid = data.position() / FLOATS
        haze(theme, SLOPE, HAZE_ALONE)
        skipTo(POURS_AT + POURS * POUR_GRAINS)
        runners()
        upload()
    }

    private fun skipTo(grain: Int) {
        while (data.position() < grain * FLOATS) data.put(NOWHERE)
    }

    private fun upload() {
        count = data.position() / FLOATS
        data.flip()
        gl.bindBuffer(Gl.ARRAY_BUFFER, buffer)
        gl.bufferSubData(Gl.ARRAY_BUFFER, 0, data)
        gl.readGrains(dustArray, buffer, FLOATS / 4, first = solid)
    }

    /** O lugar [slot] vai para outra estrela: a que estava nele se apaga, e quem saía dela perde o fio. */
    fun free(slot: Int) {
        glow[slot] = 0f
        for (k in 0 until SLOTS) if (linkFrom[k] == slot) linkFrom[k] = -1
    }

    /** Escreve uma estrela e o fio que chega nela no lugar [slot]. Escrita de novo, ela sai com os mesmos grãos. */
    fun write(
        slot: Int, x: Float, y: Float, before: Int, fromX: Float, fromY: Float, light: Float, at: Float, color: LinearColor,
        fromColor: LinearColor, dp: Float,
    ) {
        tie(slot, before, slot, at, hypot(x - fromX, y - fromY))
        luck = 13 + slot * 40503
        data.clear()
        data.limit(SLOT_GRAINS * FLOATS)
        star(x, y, light, at, slot, color)
        if (before >= 0) link(fromX, fromY, x, y, at, at + 0.15f, core(light), core(light), dp, before, slot, fromColor, color)
        replace(slot * SLOT_GRAINS)
    }

    /** Deixa um punhado de pó na via láctea, na altura da nota [midi]. */
    fun pour(slot: Int, midi: Float, level: Float, color: LinearColor, at: Float) {
        luck = 17 + slot * 30011
        data.clear()
        data.limit(POUR_GRAINS * FLOATS)
        handful((POUR_GRAINS * detail * (0.3f + 0.7f * level)).toInt(), midi, at, 0f, color, SLOPE)
        replace(POURS_AT + slot * POUR_GRAINS)
    }

    private fun replace(grain: Int) {
        while (data.hasRemaining()) data.put(NOWHERE)
        data.flip()
        gl.bindBuffer(Gl.ARRAY_BUFFER, buffer)
        gl.bufferSubData(Gl.ARRAY_BUFFER, grain * FLOATS * 4, data)
    }

    /** Raio do miolo de uma estrela, em dp. */
    private fun core(light: Float) = CORE + CORE_GROWTH * light.pow(1.1f)

    /** Um montinho de areia fina: miolo cheio, e grãos soltos rareando em volta. */
    private fun star(x: Float, y: Float, light: Float, at: Float, index: Int, color: LinearColor) {
        val radius = core(light)
        val kind = STAR + light * 0.9f
        // Sorteio em sino nos dois eixos: a areia rareia para fora sem mostrar onde o monte acaba.
        repeat(((radius * radius * 24f + 6f) * detail).toInt()) {
            grain(x, y, bell() * radius * 0.52f, bell() * radius * 0.52f, at, kind, 0.44f + 0.30f * random(), index, color)
        }
        repeat(((14f + 420f * light) * detail).toInt()) {
            val r = radius * (0.6f + 5.4f * random().pow(2.3f))
            val a = random() * TURN
            grain(x, y, r * cos(a), r * sin(a), at, kind, 0.28f + 0.26f * random(), index, color)
        }
        // A coroa só se levanta enquanto a estrela canta. O tamanho negativo diz ao shader quem é dela.
        repeat((AURA * detail).toInt()) {
            val r = radius + 15f * random().pow(1.6f)
            val a = random() * TURN
            grain(x, y, r * cos(a), r * sin(a), at, kind, -0.34f - 0.26f * random(), index, color)
        }
    }

    /** Montinhos sem cor, espalhados: antes do primeiro som o céu já tem estrelas, todas dormindo. */
    private fun asleep(theme: StageTheme) = repeat(SLEEPERS) {
        // O ângulo de ouro espalha sem sorteio: nenhum canto fica vazio e nada se alinha.
        val a = it * 2.3999632f
        val r = 0.17f + 0.88f * ((it + 0.5f) / SLEEPERS).pow(0.62f) + 0.05f * bell()
        val radius = 1.0f + 2.3f * random().pow(2.5f)
        repeat(((radius * radius * 13f + 5f) * detail).toInt()) {
            grain(
                r * cos(a), r * sin(a), bell() * radius * 0.55f, bell() * radius * 0.55f, ALWAYS, SPECK, 0.44f + 0.30f * random(), 0,
                theme.grainRestingColor,
            )
        }
    }

    /** Quantos grãos pede um fio de [long] dp, entre estrelas de raios [r0] e [r1]. */
    private fun along(long: Float, r0: Float, r1: Float) = ((long - r0 - r1 - 2 * GAP) * 8.5f * detail).toInt().coerceAtLeast(0)

    /** Um fio de grãos, fino e sem falhas, que para um pouco antes de cada estrela, como nos atlas do céu. */
    private fun link(
        x0: Float, y0: Float, x1: Float, y1: Float, t0: Float, t1: Float, r0: Float, r1: Float, dp: Float, a: Int, b: Int,
        c0: LinearColor, c1: LinearColor,
    ) {
        val far = hypot(x1 - x0, y1 - y0)
        // Sem lugar para todos, o fio fica mais ralo: cortado, ele não chegaria à estrela.
        val n = min(along(far * dp, r0, r1), data.remaining() / FLOATS)
        if (n == 0) return
        val from = (r0 + GAP) / (far * dp)
        val to = 1f - (r1 + GAP) / (far * dp)
        val nx = -(y1 - y0) / far
        val ny = (x1 - x0) / far
        for (i in 0 until n) {
            // Um grão em cada trecho, e não um sorteio solto: sorteio deixa buracos.
            val t = from + (to - from) * (i + random()) / n
            // O desvio leva junto o lado do fio, para o shader saber para onde ele vibra.
            val off = SIDE + (random() + random() - 1f) * 0.85f
            val at = t0 + (t1 - t0) * t
            grain(
                x0 + (x1 - x0) * t, y0 + (y1 - y0) * t, nx * off, ny * off, at, THREAD + 0.9f * t, 0.48f + 0.18f * random(),
                a + 256 * b, c0.mix(c1, t), far,
            )
        }
    }

    /** Poeira que já estava na placa. */
    private fun dust(theme: StageTheme) = repeat((DUST * detail).toInt()) {
        grain(random() * 5f - 2.5f, random() * 6f - 3f, 0f, 0f, ALWAYS, SPECK, 0.26f + 0.62f * random().pow(7f), 0, theme.grainRestingColor)
    }

    /** O começo da via láctea, que já está lá antes do som. */
    private fun haze(theme: StageTheme, slope: Float, grains: Int) {
        val n = (grains * detail).toInt() / 24
        repeat(n) {
            val midi = 60f + 21f * bell()
            handful(24, midi, ALWAYS, 0f, theme.note(midi.toDouble()), slope)
        }
    }

    /** O que as outras camadas deixam: cada nota larga um punhado de pó, o grave em baixo e o agudo no alto da faixa. */
    private fun milk(stars: StarMap, score: SongScore, theme: StageTheme, transpose: Int) {
        // Cada música tem a faixa dela inclinada do seu jeito.
        val tilt = stars.pitch.sum().mod(7) / 6f
        val slope = (0.72f + 0.62f * tilt) * if (stars.size % 2 == 0) 1f else -1f
        haze(theme, slope, HAZE)
        if (stars.note.isEmpty()) return
        val lead = score.role(stars.note[0])
        var total = 0f
        for (i in 0 until score.size) total += share(score, i, lead)
        if (total <= 0f) return
        val length = max(1, score.lengthTicks).toFloat()
        for (i in 0 until score.size) {
            val n = (share(score, i, lead) / total * MILK * detail + random()).toInt()
            if (n == 0) continue
            val midi = score.pitch[i] + transpose
            handful(n, midi.toFloat(), score.start[i] / length, score.track[i].toFloat(), theme.note(midi.toDouble()), slope)
        }
    }

    private fun share(score: SongScore, note: Int, lead: Role): Float {
        val role = score.role(note)
        if (role == lead || role == Role.DRUMS) return 0f
        return min(score.end[note] - score.start[note], 1920).toFloat().pow(0.6f) * score.velocity[note]
    }

    private fun handful(n: Int, midi: Float, at: Float, track: Float, color: LinearColor, slope: Float) {
        // Punhados grandes se dividem: a faixa é feita de nuvens pequenas.
        var left = n
        while (left > 0) {
            val some = min(left, 40)
            left -= some
            val along = (midi - 60f) / 24f + bell() * 0.22f
            val across = bell() * 0.17f
            val wide = 0.05f + 0.10f * random()
            repeat(some) {
                val u = along + bell() * wide * 1.6f
                val v = across + bell() * wide
                val rift = v - 0.05f * sin(u * 4.3f + slope)
                if (random() > 0.80f * exp(-rift * rift / 0.0016f)) {
                    val side = v + 0.13f * sin(u * 1.6f + slope * 2f)
                    val c = cos(slope)
                    val s = sin(slope)
                    val size = 0.31f + 0.33f * random().pow(3f)
                    // O lugar ao longo da faixa é a altura do som: é por ele que o espectro a acende.
                    grain(u * c + side * s, -u * s + side * c, 24f * u + 60f, 0f, at, MILKY, size, track.toInt(), color)
                }
            }
        }
    }

    /** Os grãos que só existem enquanto algo soa. O lugar deles sai de [ways] e [runs], de [trails] e de [waves]. */
    private fun runners() {
        for (t in 0 until TRAILS) for (arc in 0 until ARCS) {
            val from = TURN * (arc + 0.7f * random()) / ARCS
            val beside = (arc + 0.5f) / ARCS * 2f - 1f
            repeat((ARC_GRAINS * detail).toInt()) {
                grain(from, random().pow(1.25f), beside * if (arc % 2 == 0) 1f else -1f, bell(), 0f, TRAIL, 0.45f, t, BLACK)
            }
        }
        for (w in 0 until WAVES) repeat((SPARKS * detail).toInt()) {
            grain(random() * TURN, bell(), 0f, 0f, 0f, SPARK, 0.45f, w, BLACK)
        }
        for (r in 0 until RUNS) repeat(RUN_GRAINS) {
            val head = it < RUN_HEAD
            val spread = if (head) 1.5f else 0.34f
            grain((it + random()) / RUN_GRAINS, if (head) 1f else 0f, bell() * spread, bell() * spread, 0f, RUNNER, 0.45f, r, BLACK)
        }
    }

    private fun grain(
        x: Float, y: Float, ox: Float, oy: Float, at: Float, kind: Float, size: Float, index: Int, c: LinearColor, last: Float = random(),
    ) {
        if (data.remaining() < FLOATS) return
        data.put(x).put(y).put(ox).put(oy).put(at).put(kind).put(size).put(index.toFloat()).put(c.r).put(c.g).put(c.b).put(last)
    }

    private fun random(): Float {
        luck = luck * 1664525 + 1013904223
        return (luck ushr 8) / 16777216f
    }

    /** Sorteio em sino, com desvio 1. */
    private fun bell() = (random() + random() + random() + random() - 2f) * 1.732f

    fun draw(s: StageSettings, space: StageSpace, warmth: Float, hop: Float, mutedTracks: Int, framebuffer: Int) {
        plate.draw(s, space, s.theme.grainColor, 0f, framebuffer)
        gl.enable(Gl.BLEND)
        gl.blendFunc(Gl.ONE, Gl.ONE_MINUS_SRC_ALPHA)
        val dark = if (s.theme.isDark) 1f else 0f
        chart.use()
        chart.set("uSize", space.width.toFloat(), space.height.toFloat())
        chart.set("uStage", space.centerX, space.centerY, space.unit)
        chart.set("uDensity", s.density)
        chart.set("uDark", dark)
        chart.set("uLine", s.theme.grainRestingColor)
        chart.set("uCoveredCount", space.coveredCount)
        chart.set4("uCovered", StageSettings.COVERS, space.covered)
        screen.draw()

        grains.use()
        grains.set("uSize", space.width.toFloat(), space.height.toFloat())
        grains.set("uStage", space.centerX, space.centerY, space.unit)
        grains.set("uZoom", zoom)
        grains.set("uDensity", s.density)
        grains.set("uGrain", s.density * (if (s.theme.isDark) 0.58f else 0.44f) / detail.pow(0.4f))
        grains.set("uDark", dark)
        grains.set("uResting", s.theme.grainRestingColor)
        grains.set("uAwake", s.theme.grainColor)
        grains.set("uProgress", progress)
        grains.set("uSoft", soft)
        grains.set("uFades", fades)
        grains.set("uWarmth", warmth)
        grains.set("uHop", hop)
        grains.set("uMuted", mutedTracks)
        grains.set4("uGlow", STARS / 4, glow)
        grains.set4("uWaves", WAVES, waves)
        grains.set4("uWaveTints", WAVES, waveTints)
        grains.set4("uPulses", PULSES, pulses)
        grains.set4("uHops", PULSES * STARS / 4, hops)
        grains.set4("uTrails", TRAILS, trails)
        grains.set4("uTrailTints", TRAILS, trailTints)
        grains.set4("uBands", SoundFrame.BANDS / 4, bands)
        grains.set("uFan", fan)
        grains.set("uClock", clock)
        grains.set("uLoud", loud)
        grains.set("uSpread", spread * cos(turn), spread * sin(turn))
        grains.set("uBurst", burst, burstForce)
        grains.set("uTwinkle", twinkle, twinkleForce)
        grains.set4("uWays", RUNS, ways)
        grains.set4("uRuns", RUNS, runs)
        grains.set4("uRunTints", RUNS, runTints)
        grains.set("uCoveredCount", space.coveredCount)
        grains.set4("uCovered", StageSettings.COVERS, space.covered)
        grains.set("uEdge", space.x(space.left), space.y(space.top), space.x(space.right), space.y(space.bottom))
        grains.set("uTouch", space.x(s.touchX), space.y(s.touchY), s.touchForce)
        gl.bindVertexArray(array)
        grains.set("uShadow", 1f)
        gl.drawArrays(Gl.POINTS, solid)
        grains.set("uShadow", 0f)
        // O pó vai por baixo das estrelas.
        gl.bindVertexArray(dustArray)
        gl.drawArrays(Gl.POINTS, count - solid)
        gl.bindVertexArray(array)
        gl.drawArrays(Gl.POINTS, solid)
        gl.bindVertexArray(0)
        gl.disable(Gl.BLEND)
    }

    fun delete() {
        grains.delete()
        chart.delete()
        plate.delete()
        screen.delete()
        gl.deleteBuffer(buffer)
        gl.deleteVertexArray(array)
        gl.deleteVertexArray(dustArray)
    }

    companion object {
        /** Sem partitura: quantas estrelas e quantos punhados de pó cabem na memória ao mesmo tempo. */
        const val SLOTS = 40
        const val POURS = 200

        /** Inclinação da via láctea quando não há partitura. */
        private const val SLOPE = 1.0f
        private const val TURN = 2f * PI.toFloat()
        private const val STARS = StarMap.STARS
        private const val WAVES = 6
        private const val PULSES = 4
        private const val LINKS = StarMap.LINKS

        /** Unidades do palco por segundo da batida que corre pelos fios. */
        private const val PULSE_SPEED = 1.9f
        private const val UNREACHED = 1e3f
        const val TRAILS = 8
        private const val ARCS = 6
        private const val ARC_GRAINS = 800
        private const val SPARKS = 700

        /** Raio da menor estrela e quanto a maior tem a mais, em dp. */
        private const val CORE = 1.2f
        private const val CORE_GROWTH = 4.8f

        /** Somado ao desvio de um grão de fio, para o sinal não se perder. */
        private const val SIDE = 4f
        private const val RUNS = 6
        private const val RUN_GRAINS = 420
        private const val RUN_HEAD = 26
        private const val FLOATS = 12
        private const val GRAINS = 290_000
        private const val DUST = 6000

        /** A via láctea antes do som: com partitura ela ainda vai receber o pó das notas; sem ela, precisa encher o céu sozinha. */
        private const val HAZE = 24_000
        private const val HAZE_ALONE = 56_000

        /** Grãos da coroa de uma estrela, e quantos montinhos dormem no céu sem partitura, com lugar para os grãos deles. */
        private const val AURA = 260
        private const val SLEEPERS = 54
        private const val SLEEPING = 3000
        private const val MILK = 90_000
        private const val SLOT_GRAINS = 2300
        private const val POUR_GRAINS = 400
        private const val POURS_AT = SLOTS * SLOT_GRAINS + DUST + SLEEPING + HAZE_ALONE

        /** Espaço entre a ponta do fio e a estrela, em dp. */
        private const val GAP = 3.2f
        private const val NOWHERE = 1e6f

        /** Hora de quem já está na placa antes da música. */
        private const val ALWAYS = -1e5f
        private val BLACK = LinearColor(0f, 0f, 0f)

        // Tipos de grão. Na estrela, a parte quebrada é o brilho dela.
        private const val SPECK = 0f
        private const val MILKY = 1f
        private const val THREAD = 2f
        private const val RUNNER = 3f
        private const val STAR = 4f
        private const val TRAIL = 5f
        private const val SPARK = 6f

        /** O mapa celeste gravado na placa: círculos com um meio, marcas de grau, e nada escrito. */
        private const val CHART = """
in vec2 vUv;
out vec4 oColor;
uniform vec2 uSize;
uniform vec3 uStage, uLine;
uniform float uDensity, uDark;
uniform int uCoveredCount;
uniform vec4 uCovered[${StageSettings.COVERS}];
// Um sulco de um terço de dp: a borda de baixo pega a luz.
vec2 groove(float d) {
  float w = 0.32 * uDensity;
  return vec2(1.0 - smoothstep(w * 0.4, w * 0.4 + 1.0, abs(d)), 1.0 - smoothstep(w * 0.4, w * 0.4 + 1.0, abs(d - w * 1.3)));
}
vec2 circle(vec2 at, float radius) { return groove((length(at) - radius) * uStage.z); }
// Marcas para dentro do círculo, de `every` em `every` graus.
vec2 marks(vec2 at, float radius, float every, float size) {
  float r = length(at), turn = heading(at) / radians(every);
  float d = (turn - round(turn)) * radians(every) * r * uStage.z;
  return groove(d) * step(radius - size, r) * step(r, radius);
}
void main() {
  vec2 px = vec2(vUv.x, 1.0 - vUv.y) * uSize;
  vec2 at = (px - uStage.xy) / uStage.z;
  vec2 cut = circle(at, 0.965) + circle(at, 0.62) * 0.8 + circle(at, 0.28) * 0.7;
  cut += marks(at, 0.965, 2.0, 0.018) * 0.8 + marks(at, 0.965, 10.0, 0.036);
  // O círculo maior só faz sentido com a tela inteira livre; com controles sobraria um pedaço em cada canto.
  if (uCoveredCount == 0) cut += circle(at, 1.62) * 0.8 + marks(at, 1.62, 1.0, 0.018) * 0.7 + marks(at, 1.62, 10.0, 0.036) * 0.8;
  cut = min(cut, 1.0);
  float room = 1.0;
  for (int n = 0; n < uCoveredCount; ++n) {
    vec2 q = abs(at - (uCovered[n].xy + uCovered[n].zw) * 0.5) - (uCovered[n].zw - uCovered[n].xy) * 0.5;
    room = min(room, smoothstep(0.0, 0.10, max(q.x, q.y)));
  }
  // A luz bate de cima: o anel some um pouco do lado de baixo, como um risco de verdade.
  float lamp = 0.65 + 0.35 * clamp(-at.y * 0.6 - at.x * 0.3 + 0.4, 0.0, 1.0);
  float shade = cut.x * (uDark > 0.5 ? 0.62 : 0.26) * room, shine = cut.y * (uDark > 0.5 ? 0.46 : 0.60) * lamp * room;
  vec3 bright = toScreen(uDark > 0.5 ? uLine * 0.8 : vec3(1.0), gl_FragCoord.xy);
  oColor = vec4(bright * shine, 1.0 - (1.0 - shade) * (1.0 - shine));
}
"""

        private const val VERTEX = """
layout(location = 0) in vec4 aPlace;  // lugar no mapa (no pó, no palco) | distância até ele, em dp
layout(location = 1) in vec4 aKind;   // hora | tipo; na estrela, mais o brilho; no fio, o ponto dele | tamanho | estrela, faixa ou corrida
layout(location = 2) in vec4 aTint;   // cor da nota | sorteio; no fio, o comprimento
uniform vec2 uSize;
uniform vec3 uStage, uResting, uAwake, uTouch;
uniform float uDensity, uGrain, uDark, uProgress, uSoft, uZoom, uFades, uWarmth, uHop, uClock, uLoud, uFan;
uniform int uMuted, uCoveredCount;
uniform vec2 uSpread, uBurst, uTwinkle;
uniform vec4 uGlow[${STARS / 4}];
uniform vec4 uWaves[6];  // lugar, idade, força
uniform vec4 uWaveTints[6];
uniform vec4 uPulses[4]; // caminho andado, força
uniform vec4 uHops[${PULSES * STARS / 4}];
uniform vec4 uTrails[8]; // raio, força, volta, comprimento
uniform vec4 uTrailTints[8];
uniform vec4 uBands[18];
uniform vec4 uWays[6];
uniform vec4 uRuns[6];   // quanto já correu, força
uniform vec4 uRunTints[6];
uniform vec4 uCovered[${StageSettings.COVERS}], uEdge;  // áreas com texto | esquerda, alto, direita e baixo do palco
out vec3 vColor;
out float vAlpha;
void hide() { gl_Position = vec4(3.0); gl_PointSize = 1.0; vColor = vec3(0.0); vAlpha = 0.0; vShape = vec4(0.0, 1.0, 1.0, 0.0); }
float glowOf(int star) { return uGlow[star >> 2][star & 3]; }
float hopsTo(int pulse, int star) { return uHops[pulse * ${STARS / 4} + (star >> 2)][star & 3]; }
float bandAt(float midi) {
  float k = clamp((midi - 21.0) * 0.65, 0.0, 70.99);
  int i = int(k);
  return mix(uBands[i >> 2][i & 3], uBands[(i + 1) >> 2][(i + 1) & 3], k - float(i));
}
void main() {
  if (aPlace.x > 1e5) { hide(); return; }
  uint s = pcg(uint(gl_VertexID) * 9781u + 77u);
  float r1 = rand(s), r2 = rand(s), r3 = rand(s), r4 = rand(s), r5 = rand(s);
  int kind = int(aKind.y), index = int(aKind.w);
  float luck = aTint.w;
  vec2 place = aPlace.xy, off = aPlace.zw;
  vec3 tint = aTint.rgb;
  float lit = 0.0, come = 1.0, since = (uProgress - aKind.x) / uSoft, big = 1.0, up = 0.0;
  bool runner = kind == 3, star = kind == 4, thread = kind == 2, trail = kind == 5, spark = kind == 6;

  if (runner) {
    vec4 way = uWays[index];
    vec2 run = uRuns[index].xy;
    vec2 far = (way.zw - way.xy) * uZoom * uStage.z / uDensity;
    float gap = 5.0 / max(length(far), 6.0);
    bool head = place.y > 0.5;
    float along = head ? run.x - 0.035 * r2 * r2 : place.x;
    if (run.y < 0.02 || along > run.x || along < gap || along > 1.0 - gap || (head && run.x >= 1.0)) { hide(); return; }
    place = mix(way.xy, way.zw, along);
    // O fio ainda solto balança atrás do grão que o puxa.
    float slack = sin(along / max(run.x, 0.05) * 3.1415927) * (1.0 - run.x) * 5.0;
    if (!head) off += normalize(vec2(-far.y, far.x) + 1e-4) * slack * sin(uClock * 21.0 + along * 5.0);
    tint = uRunTints[index].rgb;
    lit = head ? 1.0 : 0.85 * exp(-(run.x - along) * 1.6);
    come = head ? 1.0 : run.y;
  } else if (trail) {
    // Como em uma foto de longa exposição: enquanto a nota soa o céu gira, e ela risca arcos em volta do meio.
    vec4 t = uTrails[index];
    // As duas pontas se desfazem: cortada, a da frente pareceria a cabeça de uma seta.
    float ends = smoothstep(-0.02, 0.28, aPlace.y) * (1.0 - 0.6 * aPlace.y);
    if (luck > t.y * 1.25 || t.w < 0.01 || r5 > ends) { hide(); return; }
    float deep = 1.0 - uTrailTints[index].a;
    float turned = place.x + t.z - place.y * t.w, reach = t.x * (1.0 + off.x * uFan) + off.x * mix(0.010, 0.030, deep);
    place = vec2(cos(turned), sin(turned)) * reach;
    off = place / max(reach, 1e-3) * off.y * mix(0.55, 1.9, deep) * (1.0 + 1.2 * uHop);
    tint = uTrailTints[index].rgb;
    lit = ends;
    big = mix(0.85, 1.40, deep) * mix(0.75, 1.10, ends) * (uDark > 0.5 ? 1.0 : 1.2);
    come = t.y;
  } else if (spark) {
    // O anel que a nota levanta em volta da estrela: largo e lento no grave, curto no agudo.
    vec4 w = uWaves[index];
    float reach = uWaveTints[index].a, age = w.z * mix(1.7, 0.75, clamp(reach * 4.0, 0.0, 1.0));
    float gone = clamp(age / 0.85, 0.0, 1.0);
    if (luck > w.w * (1.0 - gone * gone) || gone >= 1.0) { hide(); return; }
    float open = 1.0 - exp(-age * 6.0);
    // A borda não é um círculo de compasso: a areia corre mais para uns lados que para outros.
    float rough = 1.0 + 0.030 * sin(aPlace.x * 3.0 + float(index) * 2.0) + 0.022 * sin(aPlace.x * 8.0 - float(index));
    off = vec2(cos(aPlace.x), sin(aPlace.x)) * reach * open * rough * (1.0 + aPlace.y * mix(0.05, 0.16, gone)) * uStage.z / uDensity;
    place = w.xy;
    tint = uWaveTints[index].rgb;
    up = 0.10 * reach * sin(min(age / 0.45, 1.0) * 3.1415927);
    lit = 1.0 - gone;
    big = mix(0.8, 1.45, clamp(reach * 4.0, 0.0, 1.0)) * (1.0 - 0.6 * gone);
  } else if (kind > 0) {
    // A estrela já está inteira quando se ouve a nota; o fio e o pó chegam com calma.
    come = clamp(star ? since * 4.0 - r5 : since - r5 * 0.6, 0.0, 1.0);
    come = 1.0 - pow(1.0 - come, 3.0);
    // Enquanto a melodia não chega, outra voz acende por um instante uma estrela que ainda é dela.
    if (star) come = max(come, clamp(glowOf(index) * 1.8 - 0.5 * r5, 0.0, 1.0));
    if (kind == 1 && ((uMuted >> index) & 1) == 1 && aKind.x > -1e4) { hide(); return; }
  }
  // Uma estrela que ainda não soou é só uma pitada de areia sem cor.
  bool seed = star && come <= 0.0 && luck < 0.30 && length(off) < 2.4 && aKind.z > 0.0;
  if (come <= 0.0 && !seed) { hide(); return; }
  float light = star ? fract(aKind.y) / 0.9 : 0.0, beat = 0.0;
  if (star || thread) {
    // A batida corre pelos fios, a partir da estrela que canta.
    int a = index & 255, b = index >> 8;
    float t = fract(aKind.y) / 0.9;
    for (int i = 0; i < 4; ++i) {
      if (uPulses[i].y < 0.02) continue;
      float d = star ? hopsTo(i, index) : min(hopsTo(i, a) + t * luck, hopsTo(i, b) + (1.0 - t) * luck);
      float x = d * uZoom - uPulses[i].x;
      x /= x > 0.0 ? 0.035 : 0.26;
      float here = uPulses[i].y * exp(-x * x);
      beat = max(beat, here);
    }
    beat *= come;
    if (star) {
      lit = glowOf(index) * come;
      if (aKind.z < 0.0 && luck > lit * lit * 1.3 + 0.3 * beat) { hide(); return; }
      off *= 1.0 + 1.0 * lit + 0.8 * beat;
    } else {
      // O fio é uma corda: vibra quando uma das pontas soa, e a cor passa de uma nota para a outra.
      float side = length(off) - 4.0, near = mix(glowOf(a), glowOf(b), t);
      vec2 across = normalize(off + 1e-4);
      lit = near * come * 0.85;
      float shake = sin(t * 3.1415927) * sin(uClock * 43.0 + float(index)) * min(near * near * 3.2 + beat * 1.6, 3.2);
      off = across * (side * (1.0 + 2.0 * beat + 0.8 * lit) + shake);
      luck = r2;
    }
    big += 0.75 * beat + 0.30 * lit;
    up += beat * r1 * 0.022;
  }
  if (kind == 2 && uDark < 0.5) off *= 0.7;
  if (kind == 1) {
    // A via láctea é o espectro: o grave acende em uma ponta, o agudo na outra.
    float midi = 60.0 + (aPlace.z - 60.0) * 1.4;
    lit = (0.5 * bandAt(midi) + 0.25 * (bandAt(midi - 2.0) + bandAt(midi + 2.0))) * smoothstep(0.0, 0.5, r5 + 0.15);
    off = vec2(0.0);
    big += 0.9 * lit;
    up += lit * r1 * 0.035;
  }
  if (kind < 2 && fract(luck * 91.7 + uTwinkle.x * 0.6180340) < 0.045) {
    lit = max(lit, uTwinkle.y);
    big += 1.4 * uTwinkle.y;
  }

  vec2 at = place * (kind < 2 || trail ? 1.0 : uZoom);
  // Na subida o céu se recolhe e gira; no drop ele se abre de uma vez.
  if (kind > 0) at = vec2(uSpread.x * at.x - uSpread.y * at.y, uSpread.y * at.x + uSpread.x * at.y);
  // Cada nota dá um empurrão no pó em volta: uma onda só, que abre e se perde.
  float wave = 0.0;
  if (kind < 2 || trail || (star && length(off) > 4.0)) for (int i = 0; i < 6; ++i) {
    vec2 heart = uWaves[i].xy * uZoom;
    heart = vec2(uSpread.x * heart.x - uSpread.y * heart.y, uSpread.y * heart.x + uSpread.x * heart.y);
    vec2 d = at - heart;
    float r = length(d), front = (r - uWaves[i].z * 0.42 - 0.02) / 0.055;
    float push = uWaves[i].w * exp(-front * front) * exp(-uWaves[i].z * 2.4);
    at += d / max(r, 1e-3) * push * 0.040;
    wave += push;
  }
  if (uBurst.y > 0.01) {
    // O drop: um anel que varre a placa do meio para fora.
    float r = length(at), front = (r - uBurst.x) / (r > uBurst.x ? 0.07 : 0.30);
    float push = uBurst.y * exp(-front * front);
    at += at / max(r, 1e-3) * push * 0.10 * (kind == 0 || kind == 1 ? 0.5 + r1 : 0.35);
    up += push * r1 * r1 * 0.10;
    wave += push * 1.5;
    lit = max(lit, push * (kind == 0 ? 0.35 : 0.9));
    big += 0.5 * push;
  }
  vec2 loose = vec2(cos(r3 * 6.2831853), sin(r3 * 6.2831853)) * (1.0 - come) * mix(1.0, 11.0, r1 * r1);
  loose *= seed || trail ? 0.0 : runner ? 0.3 : 1.0;
  // O bumbo faz a placa pular: cada grão sobe um pouco, e os soltos mais.
  up += uHop * r1 * r1 * (kind < 2 ? 0.050 : 0.014) + (seed || runner || trail || spark ? 0.0 : (1.0 - come) * 0.03);
  vec2 d = at + off * uDensity / uStage.z - uTouch.xy;
  float finger = exp(-dot(d, d) / 0.020) * uTouch.z;
  vec2 px = uStage.xy + at * uStage.z + (off + loose) * uDensity + normalize(d + 1e-4) * finger * uStage.z * 0.10;

  vec2 stage = (px - uStage.xy) / uStage.z;
  for (int n = 0; n < uCoveredCount; ++n) {
    vec2 q = abs(stage - (uCovered[n].xy + uCovered[n].zw) * 0.5) - (uCovered[n].zw - uCovered[n].xy) * 0.5;
    // O pó rareia bem antes do texto; cortado na linha, ele desenharia a caixa que devia sumir.
    if (max(q.x, q.y) < 0.02 + (kind < 2 ? 0.45 * r4 : 0.16 * r4 * r4)) { hide(); return; }
  }
  if (kind < 2) {
    vec2 q = min(stage - uEdge.xy, uEdge.zw - stage);
    if (min(q.x, q.y) < 0.38 * r4) { hide(); return; }
  }
  // O miolo não faz sombra nele mesmo: seriam furos pretos no meio da areia.
  // Um fio e o pó soltos na placa quase não fazem sombra; no alumínio ela os engrossaria.
  if (uShadow > 0.5 && (kind == 0 || (kind == 2 && uDark < 0.5))) { hide(); return; }
  if (uShadow > 0.5 && (seed || (star && (aKind.z < 0.0 || length(off) < 0.6 + 2.6 * light)))) { hide(); return; }

  float old = aKind.x < -1e4 || runner || trail || spark ? 0.0 : clamp(since * uSoft * uFades * (kind == 1 ? 0.6 : 1.0), 0.0, 1.0);
  if (old >= 1.0) { hide(); return; }
  float left = 1.0 - smoothstep(0.35, 1.0, old);
  float size = uGrain * abs(aKind.z) * mix(0.85, 1.35, r1 * r1 * r1) * (1.0 + up * 3.0) * mix(0.55, 1.0, left) * big;
  if (uShadow > 0.5) {
    px += vec2(0.35, 0.75) * uGrain * 0.55 + vec2(0.30, 0.62) * up * uStage.z * 0.42;
    size *= 1.0 + up * 6.0;
    vColor = vec3(0.0);
    vAlpha = (uDark > 0.5 ? 0.55 : star ? 0.09 : 0.16) * left * come / (1.0 + up * 26.0);
  } else {
    px.y -= up * uStage.z * 0.34;
    float tone = mix(0.72, 1.18, r4);
    if (kind == 0) {
      vColor = mix(uResting * (uDark > 0.5 ? 1.45 + wave : 1.0), uAwake, clamp(lit, 0.0, 1.0)) * tone;
      vAlpha = mix(uDark > 0.5 ? 0.95 : 0.60, 1.0, clamp(lit, 0.0, 1.0));
    } else if (kind == 1) {
      // Em silêncio a via láctea quase não tem cor: o olho percebe a mancha, e não o grão.
      vec3 calm = mix(uResting, tint, aKind.x < -1e4 ? 0.0 : 0.34 * uWarmth) * (uDark > 0.5 ? 1.35 + 0.15 * uWarmth + 0.8 * wave : 1.0);
      vColor = mix(calm, mix(uAwake, tint, uDark > 0.5 ? 0.78 : 0.60) * (uDark > 0.5 ? 1.15 : 1.0), clamp(lit * 1.1, 0.0, 1.0)) * tone;
      vAlpha = mix(uDark > 0.5 ? 0.85 : 0.56, 1.0, clamp(lit, 0.0, 1.0)) * left;
    } else if (trail) {
      vColor = mix(uAwake, tint, 0.85) * tone * (uDark > 0.5 ? mix(0.60, 1.45, lit) : 1.0);
      vAlpha = mix(0.25, uDark > 0.5 ? 0.95 : 0.85, lit) * smoothstep(0.0, 0.25, come);
    } else if (spark) {
      vColor = mix(uAwake, tint, 0.85) * tone * (uDark > 0.5 ? 1.15 : 1.0);
      vAlpha = smoothstep(0.0, 0.35, lit);
    } else if (kind == 2 || runner) {
      vec3 sand = mix(uAwake, tint, 0.60 * uWarmth);
      vColor = mix(sand * (uDark > 0.5 ? (0.80 + 0.35 * uWarmth) * uLoud : 1.0), mix(uAwake, tint, 0.85) * 1.15, lit);
      vColor = mix(vColor, mix(uAwake, tint, 0.80) * 1.35, clamp(beat * 1.2, 0.0, 1.0)) * tone;
      vAlpha = (uDark > 0.5 ? 0.95 : mix(0.80 * uLoud, 1.0, max(lit, min(beat, 1.0)))) * left * (runner ? come : 1.0);
      if (runner && aPlace.y > 0.5) { vColor = mix(uAwake, tint, uDark > 0.5 ? 0.45 : 0.8) * 1.25; size *= 1.8; }
    } else {
      // Em silêncio a estrela é da cor da areia; com som, o halo tem a cor da nota, e o miolo brilha mais do que ele.
      float middle = 1.0 - smoothstep(0.5, 1.6, length(aPlace.zw) / (1.2 + 4.8 * light));
      vec3 calm = mix(uAwake, tint, (uDark > 0.5 ? mix(0.85, 0.55, middle) : 0.68 + 0.20 * light) * mix(0.45, 1.0, uWarmth));
      calm *= (uDark > 0.5 ? mix(1.05, 1.55, middle) : 1.0) * mix(0.72, 1.0, uWarmth) * uLoud;
      // Quem canta agora se vê de relance: no escuro o miolo passa do claro da areia, no alumínio a cor fica pura.
      vColor = mix(calm, uDark > 0.5 ? mix(tint * 1.5, mix(uAwake, tint, 0.35) * 2.0, middle) : tint * 1.1, lit);
      vColor = mix(vColor, mix(uAwake, tint, 0.80) * 1.35, clamp(beat, 0.0, 1.0)) * tone;
      vAlpha = mix(uDark > 0.5 ? 0.90 : 0.70, 1.0, middle) * left;
      if (seed) {
        vColor = uResting * tone * (uDark > 0.5 ? 1.3 : 1.0);
        vAlpha = uDark > 0.5 ? 0.95 : 0.65;
      }
    }
  }
  float stretch = mix(1.0, uDark > 0.5 ? 1.35 : star ? 1.6 : 2.6, uDark > 0.5 ? r2 : r2 * r2);
  putGrain(px, uSize, size, stretch, r3 * 6.2831853, r2 * 6.2831853);
}
"""
    }
}
