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
    private val data = floatBuffer(GRAINS * FLOATS)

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
    private var nextWave = 0
    private val ways = FloatArray(RUNS * 4)
    private val runs = FloatArray(RUNS * 4)
    private val runTints = FloatArray(RUNS * 4)
    private val runSeconds = FloatArray(RUNS)
    private var nextRun = 0

    init {
        gl.bindVertexArray(array)
        gl.bindBuffer(Gl.ARRAY_BUFFER, buffer)
        gl.bufferData(Gl.ARRAY_BUFFER, GRAINS * FLOATS * 4, Gl.DYNAMIC_DRAW)
        for (i in 0 until 3) {
            gl.enableVertexAttribArray(i)
            gl.vertexAttribPointer(i, 4, Gl.FLOAT, false, FLOATS * 4, i * 16)
        }
        gl.bindVertexArray(0)
    }

    fun step(dt: Float) {
        for (i in glow.indices) glow[i] *= exp(-dt / 0.9f)
        for (i in 0 until WAVES) waves[i * 4 + 2] += dt
        for (i in 0 until RUNS) {
            val t = runs[i * 4] + dt / runSeconds[i].coerceAtLeast(0.05f)
            runs[i * 4] = min(t, 1f)
            if (t >= 1f) runs[i * 4 + 1] *= exp(-dt / 0.7f)
        }
    }

    fun shine(star: Int, level: Float) {
        if (star < STARS) glow[star] = max(glow[star], min(1f, level.pow(0.6f)))
    }

    /** Uma nota encosta na placa em ([x], [y]), em unidades do palco: uma onda só, macia, no pó em volta. */
    fun touch(x: Float, y: Float, force: Float) {
        val i = nextWave * 4
        nextWave = (nextWave + 1) % WAVES
        waves[i] = x
        waves[i + 1] = y
        waves[i + 2] = 0f
        waves[i + 3] = force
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

    private fun forget() {
        glow.fill(0f)
        for (i in 0 until WAVES) waves[i * 4 + 2] = 100f
        for (i in 0 until RUNS) runs[i * 4 + 1] = 0f
    }

    /** Monta os grãos do céu inteiro. [dp] é quantos dp tem uma unidade do mapa, já enquadrado. */
    fun load(stars: StarMap, score: SongScore, theme: StageTheme, dp: Float, transpose: Int) {
        forget()
        data.clear()
        luck = 7
        for (k in stars.from.indices) {
            val a = stars.from[k]
            val b = stars.to[k]
            link(
                stars.x[a], stars.y[a], stars.x[b], stars.y[b], stars.leaves[k], stars.arrives[k],
                core(stars.light[a]), core(stars.light[b]), dp, b, theme.note((stars.pitch[b] + transpose).toDouble()),
            )
        }
        for (s in 0 until stars.size) {
            star(stars.x[s], stars.y[s], stars.light[s], stars.time[s], s, theme.note((stars.pitch[s] + transpose).toDouble()))
        }
        dust(theme)
        solid = data.position() / FLOATS
        milk(stars, score, theme, transpose)
        runners()
        upload()
    }

    /** Um céu sem partitura: lugar para [SLOTS] estrelas e [POURS] punhados de pó. */
    fun clear(theme: StageTheme) {
        forget()
        data.clear()
        luck = 7
        skipTo(SLOTS * SLOT_GRAINS)
        dust(theme)
        solid = data.position() / FLOATS
        haze(theme, SLOPE)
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
    }

    /** Escreve uma estrela e o fio que chega nela no lugar [slot], por cima da mais antiga. */
    fun write(
        slot: Int, x: Float, y: Float, fromX: Float, fromY: Float, linked: Boolean, light: Float, at: Float, color: LinearColor, dp: Float,
    ) {
        glow[slot] = 0f
        data.clear()
        data.limit(SLOT_GRAINS * FLOATS)
        star(x, y, light, at, slot, color)
        if (linked) link(fromX, fromY, x, y, at, at + 0.15f, core(light), core(light), dp, slot, color)
        replace(slot * SLOT_GRAINS)
    }

    /** Deixa um punhado de pó na via láctea, na altura da nota [midi]. */
    fun pour(slot: Int, midi: Float, level: Float, color: LinearColor, at: Float) {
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
    private fun core(light: Float) = 0.7f + 3.2f * light.pow(1.1f)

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
    }

    /** Um fio de grãos, fino e sem falhas, que para um pouco antes de cada estrela, como nos atlas do céu. */
    private fun link(
        x0: Float, y0: Float, x1: Float, y1: Float, t0: Float, t1: Float, r0: Float, r1: Float, dp: Float, index: Int, color: LinearColor,
    ) {
        val far = hypot(x1 - x0, y1 - y0)
        if (far < 1e-4f) return
        val from = (r0 + GAP) / (far * dp)
        val to = 1f - (r1 + GAP) / (far * dp)
        if (to <= from) return
        val nx = -(y1 - y0) / far
        val ny = (x1 - x0) / far
        val n = (far * dp * (to - from) * 3.6f * detail).toInt()
        for (i in 0 until n) {
            // Um grão em cada trecho, e não um sorteio solto: sorteio deixa buracos.
            val t = from + (to - from) * (i + random()) / n
            val off = (random() + random() - 1f) * 0.34f
            val at = t0 + (t1 - t0) * t
            grain(x0 + (x1 - x0) * t, y0 + (y1 - y0) * t, nx * off, ny * off, at, THREAD, 0.42f + 0.16f * random(), index, color)
        }
    }

    /** Poeira que já estava na placa. */
    private fun dust(theme: StageTheme) = repeat((DUST * detail).toInt()) {
        grain(random() * 5f - 2.5f, random() * 6f - 3f, 0f, 0f, ALWAYS, SPECK, 0.26f + 0.62f * random().pow(7f), 0, theme.grainRestingColor)
    }

    /** O começo da via láctea, que já está lá antes do som. */
    private fun haze(theme: StageTheme, slope: Float) {
        val c = theme.grainRestingColor
        val n = (HAZE * detail).toInt() / 24
        repeat(n) { handful(24, 60f + 46f * (random() * 2f - 1f), ALWAYS, 0f, c, slope) }
    }

    /** O que as outras camadas deixam: cada nota larga um punhado de pó, o grave em baixo e o agudo no alto da faixa. */
    private fun milk(stars: StarMap, score: SongScore, theme: StageTheme, transpose: Int) {
        // Cada música tem a faixa dela inclinada do seu jeito.
        val tilt = stars.pitch.sum().mod(7) / 6f
        val slope = (0.72f + 0.62f * tilt) * if (stars.size % 2 == 0) 1f else -1f
        haze(theme, slope)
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
                    grain(u * c + side * s, -u * s + side * c, 0f, 0f, at, MILKY, 0.27f + 0.33f * random().pow(3f), track.toInt(), color)
                }
            }
        }
    }

    /** Os grãos dos fios que só existem enquanto a nota soa. O lugar deles sai de [ways] e [runs]. */
    private fun runners() {
        for (r in 0 until RUNS) repeat(RUN_GRAINS) {
            val head = it < RUN_HEAD
            val spread = if (head) 1.5f else 0.34f
            grain((it + random()) / RUN_GRAINS, if (head) 1f else 0f, bell() * spread, bell() * spread, 0f, RUNNER, 0.45f, r, BLACK)
        }
    }

    private fun grain(x: Float, y: Float, ox: Float, oy: Float, at: Float, kind: Float, size: Float, index: Int, c: LinearColor) {
        if (data.remaining() < FLOATS) return
        data.put(x).put(y).put(ox).put(oy).put(at).put(kind).put(size).put(index.toFloat()).put(c.r).put(c.g).put(c.b).put(random())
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
        chart.set4("uCovered", 4, space.covered)
        screen.draw()

        grains.use()
        grains.set("uSize", space.width.toFloat(), space.height.toFloat())
        grains.set("uStage", space.centerX, space.centerY, space.unit)
        grains.set("uZoom", zoom)
        grains.set("uDensity", s.density)
        grains.set("uGrain", s.density * (if (s.theme.isDark) 0.50f else 0.44f) / detail.pow(0.4f))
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
        grains.set4("uWays", RUNS, ways)
        grains.set4("uRuns", RUNS, runs)
        grains.set4("uRunTints", RUNS, runTints)
        grains.set("uCoveredCount", space.coveredCount)
        grains.set4("uCovered", 4, space.covered)
        grains.set("uTouch", space.x(s.touchX), space.y(s.touchY), s.touchForce)
        gl.bindVertexArray(array)
        grains.set("uShadow", 1f)
        gl.drawArrays(Gl.POINTS, 0, solid)
        grains.set("uShadow", 0f)
        // O pó vai por baixo das estrelas.
        gl.drawArrays(Gl.POINTS, solid, count - solid)
        gl.drawArrays(Gl.POINTS, 0, solid)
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
    }

    companion object {
        /** Sem partitura: quantas estrelas e quantos punhados de pó cabem na memória ao mesmo tempo. */
        const val SLOTS = 40
        const val POURS = 200

        /** Inclinação da via láctea quando não há partitura. */
        private const val SLOPE = 1.0f
        private const val TURN = 2f * PI.toFloat()
        private const val STARS = 80
        private const val WAVES = 4
        private const val RUNS = 6
        private const val RUN_GRAINS = 420
        private const val RUN_HEAD = 26
        private const val FLOATS = 12
        private const val GRAINS = 230_000
        private const val DUST = 6000
        private const val HAZE = 24_000
        private const val MILK = 90_000
        private const val SLOT_GRAINS = 1500
        private const val POUR_GRAINS = 400
        private const val POURS_AT = SLOTS * SLOT_GRAINS + DUST + HAZE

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

        /** O mapa celeste gravado na placa: círculos com um meio, marcas de grau, e nada escrito. */
        private const val CHART = """
in vec2 vUv;
out vec4 oColor;
uniform vec2 uSize;
uniform vec3 uStage, uLine;
uniform float uDensity, uDark;
uniform int uCoveredCount;
uniform vec4 uCovered[4];
// Um sulco de um terço de dp: a borda de baixo pega a luz.
vec2 groove(float d) {
  float w = 0.32 * uDensity;
  return vec2(1.0 - smoothstep(w * 0.4, w * 0.4 + 1.0, abs(d)), 1.0 - smoothstep(w * 0.4, w * 0.4 + 1.0, abs(d - w * 1.3)));
}
vec2 circle(vec2 at, float radius) { return groove((length(at) - radius) * uStage.z); }
// Marcas para dentro do círculo, de `every` em `every` graus.
vec2 marks(vec2 at, float radius, float every, float size) {
  float r = length(at), turn = atan(at.y, at.x) / radians(every);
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
  float shade = cut.x * (uDark > 0.5 ? 0.55 : 0.20) * room, shine = cut.y * (uDark > 0.5 ? 0.36 : 0.55) * lamp * room;
  vec3 bright = toScreen(uDark > 0.5 ? uLine * 0.8 : vec3(1.0), gl_FragCoord.xy);
  oColor = vec4(bright * shine, 1.0 - (1.0 - shade) * (1.0 - shine));
}
"""

        private const val VERTEX = """
layout(location = 0) in vec4 aPlace;  // lugar no mapa (no pó, no palco) | distância até ele, em dp
layout(location = 1) in vec4 aKind;   // hora | tipo e, na estrela, brilho | tamanho | estrela, faixa ou corrida
layout(location = 2) in vec4 aTint;   // cor da nota | sorteio
uniform vec2 uSize;
uniform vec3 uStage, uResting, uAwake, uTouch;
uniform float uDensity, uGrain, uDark, uProgress, uSoft, uZoom, uFades, uWarmth, uHop;
uniform int uMuted, uCoveredCount;
uniform vec4 uGlow[20];
uniform vec4 uWaves[4];  // lugar, idade, força
uniform vec4 uWays[6];
uniform vec4 uRuns[6];   // quanto já correu, força
uniform vec4 uRunTints[6];
uniform vec4 uCovered[4];
out vec3 vColor;
out float vAlpha;
void hide() { gl_Position = vec4(3.0); gl_PointSize = 1.0; vColor = vec3(0.0); vAlpha = 0.0; vShape = vec4(0.0, 1.0, 1.0, 0.0); }
void main() {
  if (aPlace.x > 1e5) { hide(); return; }
  uint s = pcg(uint(gl_VertexID) * 9781u + 77u);
  float r1 = rand(s), r2 = rand(s), r3 = rand(s), r4 = rand(s), r5 = rand(s);
  int kind = int(aKind.y), index = int(aKind.w);
  float luck = aTint.w;
  vec2 place = aPlace.xy, off = aPlace.zw;
  vec3 tint = aTint.rgb;
  float lit = 0.0, come = 1.0, since = (uProgress - aKind.x) / uSoft;
  bool runner = kind == 3, star = kind == 4;

  if (runner) {
    vec4 way = uWays[index];
    vec2 run = uRuns[index].xy;
    vec2 far = (way.zw - way.xy) * uZoom * uStage.z / uDensity;
    float gap = 5.0 / max(length(far), 6.0);
    bool head = place.y > 0.5;
    float along = head ? run.x : place.x;
    if (run.y < 0.02 || along > run.x || along < gap || along > 1.0 - gap || (head && run.x >= 1.0)) { hide(); return; }
    place = mix(way.xy, way.zw, along);
    tint = uRunTints[index].rgb;
    lit = head ? 1.0 : 0.75 * exp(-(run.x - along) * 2.5);
    come = head ? 1.0 : run.y;
  } else if (kind > 0) {
    come = clamp(since - r5 * 0.6, 0.0, 1.0);
    come = 1.0 - pow(1.0 - come, 3.0);
    if (kind == 1 && ((uMuted >> index) & 1) == 1 && aKind.x > -1e4) { hide(); return; }
  }
  // Uma estrela que ainda não soou é só uma pitada de areia sem cor.
  bool seed = star && come <= 0.0 && luck < 0.16 && length(off) < 2.4;
  if (come <= 0.0 && !seed) { hide(); return; }
  float light = star ? fract(aKind.y) / 0.9 : 0.0;
  if (star || kind == 2) lit = uGlow[index >> 2][index & 3] * come * (star ? 1.0 : 0.7);
  if (star) off *= 1.0 + 0.90 * lit;
  if (kind == 2 && uDark < 0.5) off *= 0.6;

  vec2 at = place * (kind < 2 ? 1.0 : uZoom);
  // Cada nota dá um empurrão no pó em volta: uma onda só, que abre e se perde.
  float wave = 0.0;
  if (kind < 2 || (star && length(off) > 4.0)) for (int i = 0; i < 4; ++i) {
    vec2 d = at - uWaves[i].xy;
    float r = length(d), front = (r - uWaves[i].z * 0.42 - 0.02) / 0.055;
    float push = uWaves[i].w * exp(-front * front) * exp(-uWaves[i].z * 2.4);
    at += d / max(r, 1e-3) * push * 0.040;
    wave += push;
  }
  vec2 loose = vec2(cos(r3 * 6.2831853), sin(r3 * 6.2831853)) * (1.0 - come) * mix(1.0, 11.0, r1 * r1) * (seed ? 0.0 : runner ? 0.3 : 1.0);
  // O bumbo faz a placa pular: cada grão sobe um pouco, e os soltos mais.
  float up = uHop * r1 * r1 * (kind < 2 ? 0.050 : 0.014) + (seed || runner ? 0.0 : (1.0 - come) * 0.03);
  vec2 d = at + off * uDensity / uStage.z - uTouch.xy;
  float finger = exp(-dot(d, d) / 0.020) * uTouch.z;
  vec2 px = uStage.xy + at * uStage.z + (off + loose) * uDensity + normalize(d + 1e-4) * finger * uStage.z * 0.10;

  vec2 stage = (px - uStage.xy) / uStage.z;
  for (int n = 0; n < uCoveredCount; ++n) {
    vec2 q = abs(stage - (uCovered[n].xy + uCovered[n].zw) * 0.5) - (uCovered[n].zw - uCovered[n].xy) * 0.5;
    if (max(q.x, q.y) < 0.02 + 0.16 * r4 * r4) { hide(); return; }
  }
  // O miolo não faz sombra nele mesmo: seriam furos pretos no meio da areia.
  // Um fio e o pó soltos na placa quase não fazem sombra; no alumínio ela os engrossaria.
  if (uShadow > 0.5 && (kind == 0 || (kind == 2 && uDark < 0.5))) { hide(); return; }
  if (uShadow > 0.5 && (seed || (star && length(off) < 0.6 + 2.6 * light))) { hide(); return; }

  float old = aKind.x < -1e4 || runner ? 0.0 : clamp(since * uSoft * uFades * (kind == 1 ? 0.6 : 1.0), 0.0, 1.0);
  if (old >= 1.0) { hide(); return; }
  float left = 1.0 - smoothstep(0.35, 1.0, old);
  float size = uGrain * aKind.z * mix(0.85, 1.35, r1 * r1 * r1) * (1.0 + up * 3.0) * mix(0.55, 1.0, left);
  if (uShadow > 0.5) {
    px += vec2(0.35, 0.75) * uGrain * 0.55 + vec2(0.30, 0.62) * up * uStage.z * 0.42;
    size *= 1.0 + up * 6.0;
    vColor = vec3(0.0);
    vAlpha = (uDark > 0.5 ? 0.55 : 0.16) * left / (1.0 + up * 26.0);
  } else {
    px.y -= up * uStage.z * 0.34;
    float tone = mix(0.72, 1.18, r4);
    if (kind == 0) {
      vColor = uResting * tone * (uDark > 0.5 ? 1.0 + wave : 1.0);
      vAlpha = uDark > 0.5 ? 0.90 : 0.42;
    } else if (kind == 1) {
      // A via láctea quase não tem cor: o olho percebe a mancha, e não o grão.
      vColor = mix(uResting, tint, aKind.x < -1e4 ? 0.0 : 0.30) * tone * (uDark > 0.5 ? 0.80 + 0.35 * uWarmth + 0.8 * wave : 1.0);
      vAlpha = (uDark > 0.5 ? 0.80 : 0.44) * left;
    } else if (kind == 2 || runner) {
      vec3 sand = mix(uAwake, tint, 0.10);
      vColor = mix(sand * (uDark > 0.5 ? 0.58 + 0.20 * uWarmth : 1.0), mix(uAwake, tint, 0.55) * 1.1, lit) * tone;
      vAlpha = (uDark > 0.5 ? 0.92 : mix(0.55, 1.0, lit)) * left * (runner ? come : 1.0);
      if (runner && aPlace.y > 0.5) { vColor = mix(uAwake, tint, uDark > 0.5 ? 0.25 : 0.7) * 1.15; size *= 1.35; }
    } else {
      // A areia puxa de leve para a cor da nota, e só quem soa a mostra inteira.
      vec3 calm = mix(uAwake, tint, (uDark > 0.5 ? 0.20 : 0.34) + 0.26 * light);
      float middle = 1.0 - smoothstep(0.5, 1.6, length(off) / (0.7 + 3.2 * light));
      calm *= (uDark > 0.5 ? mix(0.80, 1.45, middle) : 1.0) * mix(0.72, 1.0, uWarmth);
      vColor = mix(calm, tint * (uDark > 0.5 ? 1.25 : 1.05), lit * 0.9) * tone;
      vAlpha = mix(uDark > 0.5 ? 0.85 : 0.70, 1.0, middle) * left;
      if (seed) {
        vColor = uResting * tone;
        vAlpha = uDark > 0.5 ? 0.80 : 0.45;
      }
    }
  }
  float stretch = mix(1.0, uDark > 0.5 ? 1.35 : star ? 1.6 : 2.6, uDark > 0.5 ? r2 : r2 * r2);
  putGrain(px, uSize, size, stretch, r3 * 6.2831853, r2 * 6.2831853);
}
"""
    }
}
