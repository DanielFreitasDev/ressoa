package app.ressoa.visual

import app.ressoa.theory.Pitch
import app.ressoa.visual.gl.BrushedMetal
import app.ressoa.visual.gl.FullScreen
import app.ressoa.visual.gl.Gl
import app.ressoa.visual.gl.GlProgram
import app.ressoa.visual.gl.GlProgram.Companion.GROUP
import app.ressoa.visual.gl.Glsl
import app.ressoa.visual.gl.GrainArt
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
    private lateinit var brushed: BrushedMetal
    private var buffer = 0
    private var vao = 0
    private var width = 0
    private var height = 0
    private var count = 0
    private var frameIndex = 0
    private var phase = 0f
    private val modes = PlateModes()
    private val space = StageSpace()

    private var drive = 0f
    private var energy = 0f
    private var noise = 0f
    private val color = NoteTint()
    private val notes = FloatArray(NoteTint.LAYERS * 4)
    private var colorReady = false

    /** Quanto a areia no ar ainda corre para a figura do drop que acabou de cair, de 0 a 1. */
    private var rush = 0f

    /** Verdade só no quadro em que o drop joga a areia toda para o alto. */
    private var launch = false

    /** Segundos sem som. A placa nasce em silêncio, sem nenhum grão no ar. */
    private var silence = STILL_AFTER

    /** Segundos sem nada mexer na areia: nem o som, nem o dedo. */
    private var quietSeconds = 0f
    private var beats = 0

    /** Por onde a nota nova já passou, de 0 a 1. Ela se espalha do centro, e cada grão salta para a figura dela ao trocar de cor. */
    private var front = 1f

    /** Até onde cada grão pode saltar: mais ou menos a distância entre duas linhas da figura que sai. */
    private var reach = 0f

    private val change = StageChange()

    /** O palco mudou, e nenhum passo da areia contou isso ainda. */
    private var opens = false

    /** Quantos grãos já estavam na conta no passo anterior. Os que entram agora vão direto para o lugar deles. */
    private var settled = 0

    /** A areia não está no lugar dela: a superfície é nova, ou a área livre mudou e a chapa não tremeu o bastante para arrumá-la. */
    private var astray = true
    private var fresh = true
    private var shaken = 0f

    /** Em silêncio a areia se arruma aos poucos: por qual parte dela a arrumação anda, e quanto falta para passar por todas. */
    private var laid = 0f
    private var toLay = 0f

    /** Cada grão já foi, ou está indo, direto para onde descansa, e nada tremeu desde então: não há o que juntar na linha. */
    private var neat = false

    /** Parte da areia que está na chapa, e a que cabe na área livre. A da tela inteira, em um canto, cobriria a figura. */
    private var sand = 1f
    private var fitting = 1f

    /** Quanto o último som era ruído. O ruído não deixa figura, e a areia arrumada depois dele também não a mostra. */
    private var lastNoise = 0f

    /** Parte dos grãos que a batida joga para o alto neste quadro. */
    private var jolt = 0f
    private var cymbals = 0
    private var sinceBeat = 9f

    // Depois que a chapa para, os grãos ainda levam um instante para cair e perder a cor.
    override val resting: Boolean get() = !fresh && !astray && quietSeconds > 5f

    override fun create(gl: Gl) {
        this.gl = gl
        simulate = GlProgram.compute(gl, FIELD + Glsl.RANDOM + Glsl.PAIR + GrainArt.BURIED + NoteTint.TURN + ARRIVAL + SIMULATE)
        val vertex = Glsl.RANDOM + Glsl.PAIR + GrainArt.PUT + NOTES + NoteTint.SHADER + ARRIVAL + GRAIN_VERTEX
        grains = GlProgram.draw(gl, vertex, Glsl.OUTPUT + GrainArt.FRAGMENT)
        plate = GlProgram.draw(gl, FullScreen.VERTEX, Glsl.RANDOM + Glsl.OUTPUT + Shading.PLATE + PLATE_FRAGMENT)
        fieldPass = GlProgram.draw(gl, FullScreen.VERTEX, FIELD + FIELD_FRAGMENT)
        screen = FullScreen(gl)
        brushed = BrushedMetal(gl, screen)
    }

    override fun resize(width: Int, height: Int) {
        if (width == this.width && height == this.height) return
        this.width = width
        this.height = height
        field?.delete()
        // O brilho da chapa muda devagar no espaço: um mapa pequeno, lido com suavização, basta.
        val shrink = max(1f, min(width, height) / 220f)
        field = RenderTexture(gl, (width / shrink).toInt(), (height / shrink).toInt(), Gl.RGBA16F)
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
        fresh = true
        settled = 0
    }

    override fun draw(frame: SoundFrame, settings: StageSettings, framebuffer: Int) {
        val dt = settings.pace(frame)
        modes.update(frame, dt)
        follow(frame, settings, dt)

        space.fit(settings, width, height, bleeds = true)
        val unit = space.unit
        val cx = space.centerX
        val cy = space.centerY

        watch(dt)
        val used = (count * max(settings.quality * sand, MIN_GRAINS.toFloat() / count)).toInt().coerceAtMost(count) / GROUP * GROUP
        // Em um corte, a areia que já estava e a que chega precisam ser iguais. A nova, mais arrumada, mostrava onde a tela acabava.
        if (fresh || modes.changedAtRest || settings.reduced && change.jumped) {
            fresh = false
            astray = false
            neat = true
            step(settings, unit, cx, cy, dt, count, lay = 1f)
        } else if (astray && silence > STILL_AFTER) {
            // As linhas são cheias: os primeiros grãos que chegam já as desenham quase inteiras. Por isso a arrumação começa devagar.
            val share = dt / LAYING * max(0.2f, 2f * (1f - toLay))
            neat = true
            step(settings, unit, cx, cy, dt, count, share)
            laid = (laid + share) % 1f
            toLay -= share
            if (toLay <= 0f) astray = false
        } else {
            val steps = if (dt > 0.012f) 2 else 1
            repeat(steps) {
                step(settings, unit, cx, cy, dt / steps, used, lay = 0f)
                jolt = 0f
                launch = false
                opens = false
            }
        }
        gl.memoryBarrier(Gl.VERTEX_ATTRIB_ARRAY_BARRIER_BIT)

        brushed.bake(width, height, settings.density)
        drawField(unit, cx, cy)
        drawPlate(settings, unit, cx, cy, framebuffer)
        if (!modes.blank) drawGrains(settings, unit, cx, cy, used)
    }

    /** Uma mudança da área livre tira a areia do lugar; a chapa tremendo por um tempo a arruma sozinha. */
    private fun watch(dt: Float) {
        opens = change.read(space)
        if (opens) {
            astray = true
            shaken = 0f
            toLay = 1f
            fitting = min(1f, space.open() / USUAL)
        }
        sand = if (fresh) fitting else sand + (fitting - sand) * (1f - exp(-dt / 0.3f))
        if (drive > 0.08f) shaken += dt
        if (shaken > 1.5f) astray = false
    }

    private fun follow(frame: SoundFrame, settings: StageSettings, dt: Float) {
        val loud = sqrt(frame.level.coerceIn(0f, 1f))
        val music = modes.lead.active
        // Na música quem treme a chapa é a batida: entre uma e outra ela quase para, e a areia assenta na linha.
        // Figura recém-trocada treme mais, para os grãos chegarem logo ao lugar novo.
        val hurry = 0.9f * exp(-modes.figureAge / 0.22f)
        sinceBeat = if (frame.beatCount != beats) 0f else sinceBeat + dt
        // Sem batida por perto não há o que esperar: a nota sozinha treme a chapa.
        val still = if (sinceBeat < 0.9f) 0.05f else 0.42f
        if (modes.changed) {
            // No drop a areia toda já sobe de uma vez.
            front = if (modes.lead.sinceDrop > 0.3f) NoteTint.WAIT else 1f
            reach = (0.8f * modes.halfWave).coerceIn(0.05f, 0.30f)
        }
        val shake = if (music) min(1f, loud * (still + 0.80f * frame.beat * frame.beat + 0.30f * frame.build + hurry)) else loud
        jolt = when {
            !music -> 0f
            frame.beatCount != beats -> 0.10f + 0.22f * frame.beat
            // O chimbal é leve: poucos grãos saltam, e baixo.
            frame.cymbalCount != cymbals -> 0.04f + 0.08f * frame.cymbal
            else -> 0f
        }
        cymbals = frame.cymbalCount
        launch = modes.lead.dropped
        rush = when {
            !music -> 0f
            modes.lead.sinceDrop < 0.6f -> exp(-modes.lead.sinceDrop / 0.5f)
            else -> 0f
        }
        beats = frame.beatCount
        val rise = 1f - exp(-dt / 0.05f)
        val fall = 1f - exp(-dt / if (music) 0.05f else 0.22f)
        drive += (shake - drive) * if (shake > drive) rise else fall
        energy += ((if (loud > 0.01f) 1f else 0f) - energy) * (1f - exp(-dt / if (loud > 0.01f) 0.18f else 0.9f))
        var noisy = 0f
        var total = 1e-6f
        for (i in 0 until frame.voiceCount) {
            noisy += frame.voices[i].noise * frame.voices[i].level
            total += frame.voices[i].level
        }
        // O chiado dos pratos não pode apagar a figura da música.
        if (music) noisy = 0f
        noise += ((noisy / total).coerceIn(0f, 1f) - noise) * rise
        if (loud > 0.01f) lastNoise = noise
        silence = if (loud > 0.01f) 0f else silence + dt
        quietSeconds = if (settings.touchForce > 0f) 0f else min(quietSeconds + dt, silence)
        if (quietSeconds == 0f) neat = false
        if (frame.voiceCount > 0 && loud > 0.01f) {
            // Na música a cor é a da figura: as duas mudam juntas.
            val wanted = settings.theme.note(if (music && modes.figureHz > 0) modes.figureMidi else frame.leadMidi)
            color.follow(wanted, dt, if (music && modes.lead.sinceDrop < 0.3f && !settings.reduced) NoteTint.SLAM else tintTime(settings))
            colorReady = true
        } else if (!colorReady) {
            color.follow(settings.theme.note(Pitch.hzToMidi(60.0)), dt)
        }
        // Câmera lenta: a chapa ondula devagar, mais depressa no agudo, sem nunca piscar.
        phase = (phase + dt * (1.1f + 1.6f * (1f - modes.halfWave)) * 2f * PI.toFloat()) % (2f * PI.toFloat())
    }

    private fun grainSize(s: StageSettings) = s.density * if (s.theme.isDark) 0.50f else 0.36f

    /** Quanto a figura nova leva para varrer a chapa. */
    private fun tintTime(s: StageSettings) = NoteTint.CHANGE * if (s.reduced) 4f else 1f

    private fun setModes(p: GlProgram) {
        p.set("uModeCount", modes.count)
        p.set("uNextCount", modes.nextCount)
        p.set4("uModes", PlateModes.SELECTED * 2, modes.selected)
    }

    /** Um passo da simulação. A parte [lay] dos grãos, de 0 a 1, vai direto para o lugar em que descansa. */
    private fun step(s: StageSettings, unit: Float, cx: Float, cy: Float, dt: Float, used: Int, lay: Float) {
        frameIndex++
        simulate.use()
        setModes(simulate)
        simulate.set("uCount", used)
        simulate.set("uSettled", settled)
        settled = used
        simulate.set("uFrame", frameIndex)
        simulate.set("uLay", laid, lay)
        simulate.set("uDt", dt)
        simulate.set("uDrive", drive * if (s.reduced) 0.6f else 1f)
        // O sopro de uma flauta não desmancha a figura: só o ruído que passa da metade do som.
        val figured = lastNoise < 0.5f
        simulate.set("uNoise", if (lay == 0f) noise else if (figured) 0f else lastNoise)
        simulate.set("uJolt", jolt * if (s.reduced) 0.3f else 1f)
        simulate.set("uRush", rush * if (s.reduced) 0.4f else 1f)
        simulate.set("uLaunch", if (launch) (if (s.reduced) 0.35f else 1f) else 0f)
        simulate.set("uHalfWave", modes.halfWave)
        simulate.set("uNextHalf", modes.nextHalfWave)
        val from = front
        front = min(1f, front + dt / tintTime(s))
        simulate.set("uHop", from, front, reach)
        val quiet = quietSeconds > TIDY_AFTER && figured
        simulate.set("uTidy", if (quiet && !neat) 1f else 0f)
        simulate.set("uStick", if (quiet || modes.lead.active) 0.3f else 1f)
        simulate.set("uUnit", unit)
        simulate.set("uGrain", grainSize(s))
        simulate.set("uOpens", if (opens) 1 else 0)
        simulate.set4("uScreen", 2, change.screen)
        simulate.set("uCoveredCount", change.count)
        simulate.set("uCoveredBefore", change.countBefore)
        simulate.set4("uCovered", StageSettings.COVERS * 2, change.covered)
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

    private fun drawPlate(s: StageSettings, unit: Float, cx: Float, cy: Float, framebuffer: Int) {
        gl.bindFramebuffer(Gl.FRAMEBUFFER, framebuffer)
        gl.viewport(0, 0, width, height)
        plate.use()
        gl.activeTexture(Gl.TEXTURE0)
        gl.bindTexture(Gl.TEXTURE_2D, field!!.texture)
        plate.set("uField", 0)
        gl.activeTexture(Gl.TEXTURE0 + 1)
        gl.bindTexture(Gl.TEXTURE_2D, brushed.texture)
        plate.set("uBrushed", 1)
        plate.set("uSize", width.toFloat(), height.toFloat())
        plate.set("uCenter", cx, cy)
        plate.set("uUnit", unit)
        plate.set("uLight", space.light)
        plate.set("uCalm", space.calm[0], space.calm[1], space.calm[2], space.calm[3])
        plate.set("uPlate", LinearColor.fromArgb(s.theme.plate))
        plate.set("uTint", color.color)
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
        color.put(notes, 0)
        grains.set4("uNotes", NoteTint.LAYERS, notes)
        grains.set("uEnergy", energy)
        // No claro, a limalha que voa perde nitidez, como em uma foto. Inteiras, ela e a sombra escureceriam a tela toda a cada nota.
        // No drop é essa pancada que se quer.
        grains.set("uBlur", if (s.theme.isDark) 0f else 1.8f * (1f - rush) * if (s.reduced) 0.5f else 1f)
        gl.bindVertexArray(vao)
        if (s.quality > 0.35f) {
            grains.set("uShadow", 1f)
            gl.drawArrays(Gl.POINTS, used)
        }
        grains.set("uShadow", 0f)
        gl.drawArrays(Gl.POINTS, used)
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
        brushed.delete()
        gl.deleteBuffer(buffer)
        gl.deleteVertexArray(vao)
    }

    private companion object {
        const val GRAIN_BYTES = 32
        const val MIN_GRAINS = 32_768
        const val MAX_GRAINS = 196_608

        /** Parte da tela livre em Frequência, com o celular em pé. A quantidade de areia foi escolhida ali. */
        const val USUAL = 0.40f

        /** Segundos de silêncio até os últimos grãos caírem. */
        const val STILL_AFTER = 0.6f

        /** A pressa com que a areia parada passa para a figura de uma área livre nova: leva 0,4 segundo. Em um quadro só, piscaria. */
        const val LAYING = 0.25f

        /** Segundos de silêncio até os grãos que ficaram fora do lugar irem para a linha. */
        const val TIDY_AFTER = 0.25f

        const val FIELD = """
#define PI 3.14159265
uniform int uModeCount, uNextCount;
uniform vec4 uModes[20];
int figure = 0;  // 0: a de agora; 10: a que está chegando
// Deslocamento da chapa e para que lado ele cresce.
float field(vec2 p, out vec2 slope) {
  float u = 0.0;
  slope = vec2(0.0);
  int count = figure == 0 ? uModeCount : uNextCount;
  for (int k = 0; k < count; ++k) {
    vec4 m = uModes[figure + k];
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
struct Grain { vec4 place; vec4 speed; };  // x, y, altura, luz e ângulo empacotados | vx, vy, vz, agitação
layout(std430, binding = 0) buffer Grains { Grain grains[]; };
uniform int uCount, uSettled, uFrame, uCoveredCount, uCoveredBefore, uOpens;
uniform vec2 uLay;  // de onde e quantos grãos vão direto para o lugar em que descansam, em partes do todo
uniform float uDt, uDrive, uJolt, uRush, uLaunch, uNoise, uHalfWave, uNextHalf, uUnit, uGrain, uTidy, uStick;
uniform vec3 uHop;  // por onde a nota nova passa neste passo, de quanto até quanto, e até onde os grãos saltam
// A tela e as áreas com texto, em unidades do palco: primeiro as de agora e depois as do passo anterior.
uniform vec4 uScreen[2], uCovered[${StageSettings.COVERS * 2}];
uniform vec3 uTouch;

// Quanto o grão ainda precisa andar para sair de perto do texto. Cada um tem a sua distância: a linha que chega ali vai perdendo grãos até
// sumir, em vez de acabar em um corte. A faixa rala fica do lado de fora: para dentro ela só entra na margem do texto.
float swept(vec2 at, vec4 area, vec4 screen, float stubborn, out vec2 outward) {
  float inside = buried(at, area, outward);
  // A área do título continua para fora da tela: contada inteira, a faixa dela seria larga como a de um painel.
  vec2 size = min(area.zw, screen.zw) - max(area.xy, screen.xy);
  float soft = clamp(min(size.x, size.y) * 0.45, 0.0, 0.30);
  if (inside < -0.85 * soft) return inside;
  return inside + soft * (0.80 * stubborn + 0.20 * noise2(at * 3.7 + 9.0) - 0.15);
}

bool onPlate(vec2 at, vec4 screen) { return all(greaterThan(at, screen.xy - 0.04)) && all(lessThan(at, screen.zw + 0.04)); }

// À vista e longe dos textos, agora ou, com [then] 1, no passo anterior.
bool clear(vec2 at, float stubborn, int then) {
  if (!onPlate(at, uScreen[then])) return false;
  vec2 ignore;
  int first = then * ${StageSettings.COVERS}, count = then == 0 ? uCoveredCount : uCoveredBefore;
  for (int k = first; k < first + count; ++k) if (swept(at, uCovered[k], uScreen[then], stubborn, ignore) > 0.0) return false;
  return true;
}

bool clear(vec2 at, float stubborn) { return clear(at, stubborn, 0); }

// Um ponto da tela por sorteio, preso à chapa: quando a figura desliza, só muda o que saiu da tela, e ele entra pelo outro lado.
vec2 anywhere(inout uint s) {
  vec2 size = uScreen[0].zw - uScreen[0].xy;
  return uScreen[0].xy + mod(vec2(rand(s), rand(s)) * size - uScreen[0].xy, size);
}

const int TRIES = 4;

// Um lugar qualquer da área livre. Se ela é pequena, nem todos acham: melhor sumir com a sobra do que amontoá-la.
bool openSpot(inout uint s, float stubborn, out vec2 at) {
  for (int n = 0; n < TRIES; ++n) {
    at = anywhere(s);
    if (clear(at, stubborn)) return true;
  }
  return false;
}

// Os lugares deste grão, sempre os mesmos e na mesma ordem: ele mora no primeiro que está livre.
uint homes(uint i) { return pcg(i * 6133u + 41u); }

// Um lugar deste grão acaba de se abrir, e vem antes daquele em que ele morava. Assim a areia que enche o pedaço novo sai da chapa toda por
// igual, e no resto dela nada se mexe.
bool opened(uint i, float stubborn) {
  uint s = homes(i);
  for (int n = 0; n < TRIES; ++n) {
    vec2 at = anywhere(s);
    if (clear(at, stubborn, 1)) return false;
    if (clear(at, stubborn, 0)) return true;
  }
  return false;
}

// Desce o morro até perto da linha que não se move.
vec2 toLine(vec2 p, float aim, float wave) {
  for (int n = 0; n < 7; ++n) {
    vec2 slope;
    float u = field(p, slope) - aim, steep = length(slope);
    p -= sign(u) * slope / max(steep, 1e-4) * min(abs(u) / max(steep, 0.4 / wave), wave * 0.5) * 0.8;
  }
  return p;
}

// Perto do texto a linha se desfia: cada grão para a uma distância dela, sempre do mesmo lado, e a ponta se abre em poeira. Só a que vai
// de encontro ao texto: aberta, a que corre ao lado dele viraria uma faixa borrada.
float frayed(vec2 at, vec2 slope, float side) {
  float open_ = 0.0;
  vec2 outward;
  for (int k = 0; k < uCoveredCount; ++k) {
    float near = clamp(1.0 + buried(at, uCovered[k], outward) / 0.28, 0.0, 1.0);
    if (near <= 0.0) continue;
    float along = dot(slope, outward) / max(length(slope), 1e-4);
    open_ = max(open_, near * near * (1.0 - along * along));
  }
  return open_ * side * min(0.07, 0.30 * uHalfWave);
}

// O ponto da linha em que este grão descansa.
vec2 toPlace(vec2 p, float aim, float wave, float side) {
  p = toLine(p, aim, wave);
  vec2 slope;
  field(p, slope);
  return p + slope / max(length(slope), 1e-4) * frayed(p, slope, side);
}

// Um ponto qualquer das linhas na área livre: quem perdeu o lugar não cai como poeira no meio da figura.
bool openLine(inout uint s, float grip, float stubborn, float side, out vec2 at) {
  if (!openSpot(s, stubborn, at)) return false;
  if (uModeCount == 0 || rand(s) < uNoise) return true;
  vec2 line = toPlace(at, (rand(s) * 2.0 - 1.0) * grip * 0.45, uHalfWave, side);
  if (clear(line, stubborn)) at = line;
  return true;
}

// Em volta da linha fica um pó: uns poucos grãos param soltos, cada um a uma distância dela. O resto encosta.
float looseness(uint i) {
  uint own = pcg(i * 3571u + 29u);
  return rand(own) < 0.90 ? 0.0 : rand(own);
}

float slack(float loose) { return 0.012 + 0.22 * uHalfWave * loose; }

// O lugar em que o grão descansa, sempre o mesmo para a mesma figura e a mesma área livre: onde ele pararia depois de um som de verdade.
// Quando um painel abre ou fecha em silêncio, só se mudam os que precisam: nada dança, e a areia não se amontoa na borda dele.
bool rest(uint i, float grip, float stubborn, float side, out vec2 at) {
  uint s = pcg(i * 1973u + 7u);
  float aim = (rand(s) * 2.0 - 1.0) * grip * 0.45;
  float stray = rand(s) < 0.88 ? 0.0 : mix(0.04, 0.55, pow(rand(s), 1.6)), loose = looseness(i);
  bool lost = uModeCount == 0 || rand(s) < uNoise;
  uint places = homes(i);
  for (int n = 0; n < 3; ++n) {
    if (!openSpot(places, stubborn, at)) return false;
    if (!lost) {
      vec2 line = toPlace(at, aim, uHalfWave, side), off = (at - line) * stray;
      at = line + off * (length(off) < slack(loose) ? 1.0 : 0.3 * loose);
    }
    if (clear(at, stubborn)) return true;
  }
  return false;
}

// Joga o grão em um arco que cai em [to]: ele viaja com o peso dele, e chega.
void toss(inout vec4 g, inout vec4 v, vec2 to, float time) {
  v.xy = (to - g.xy) * 1.2 / (1.0 - exp(-1.2 * time));
  v.z = 2.6 * time;
  g.z = max(g.z, 0.001);
}

// A figura trocou. Correndo só para a linha mais próxima, os grãos chegariam amontoados onde a figura antiga os deixou, e a nova seria
// feita de traços soltos: cada um sorteia um ponto em volta de si e salta para a linha de lá, e ela fica cheia por igual.
void hop(inout vec4 g, inout vec4 v, inout uint s, float grip, float stubborn, float side) {
  vec2 spot;
  bool found = false;
  for (int n = 0; n < 4 && !found; ++n) {
    float turn = rand(s) * 2.0 * PI;
    spot = g.xy + vec2(cos(turn), sin(turn)) * uHop.z * strays(rand(s));
    found = clear(spot, stubborn);
  }
  if (!found) return;
  // Procurar a linha é a conta cara: uma vez por grão.
  figure = 10;
  vec2 to = toPlace(spot, (rand(s) * 2.0 - 1.0) * grip * 0.45, uNextHalf, side);
  figure = 0;
  if (clear(to, stubborn)) toss(g, v, to, mix(0.09, 0.17, rand(s)));
}

// O som acabou. Quem ficou longe da linha dá um último salto até ela; uns poucos param no caminho, como no repouso de antes do som.
void tidy(inout vec4 g, inout vec4 v, inout uint s, float away, float grip, float side, uint i) {
  float loose = looseness(i);
  if (away < slack(loose) || rand(s) > uDt * 5.0) return;
  vec2 to = toPlace(g.xy, (rand(s) * 2.0 - 1.0) * grip * 0.45, uHalfWave, side);
  toss(g, v, mix(to, g.xy, 0.3 * loose), mix(0.12, 0.24, rand(s)));
}

// Um instante do grão na chapa que treme. Aonde a nota nova ainda não chegou, [still], a figura antiga espera por ela inteira.
void tremble(inout vec4 g, inout vec4 v, inout uint s, float u, vec2 slope, float grip, float stubborn, float side, bool still) {
  float steep = max(length(slope), 0.4 / uHalfWave);
  float shake = still ? 0.0 : abs(u) * uDrive;
  // Com ruído não existe linha parada: a chapa inteira treme sem ordem.
  shake = mix(shake, uDrive * (0.35 + 0.5 * rand(s)), uNoise * 0.85);

  // Morro abaixo, até a linha que não se move, e quanto falta para chegar nela.
  vec2 home = -sign(u) * slope / max(length(slope), 1e-4);
  float away = min(abs(u) / steep, uHalfWave);
  // No drop a chapa inteira leva um tranco, e a areia toda sobe já na direção da figura nova.
  if (uLaunch > 0.0) {
    float turn = rand(s) * 2.0 * PI;
    v.xy = home * away * (2.0 + 2.0 * rand(s)) + vec2(cos(turn), sin(turn)) * rand(s) * 0.42;
    v.z = mix(0.75, 1.75, rand(s)) * uLaunch;
    g.z = max(g.z, 0.001);
  }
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
      v.xy += home * away * uDt * 40.0 * (0.4 + uDrive) * (1.0 - uNoise);
    }
    v.xy *= exp(-uDt * (shake > grip ? 6.5 : 26.0));
    // A batida bate na chapa por baixo: parte da areia salta quase reto e volta para a mesma linha.
    if (uJolt > 0.0 && rand(s) < uJolt) {
      float turn = rand(s) * 2.0 * PI;
      v.xy += vec2(cos(turn), sin(turn)) * rand(s) * 0.16 * min(1.0, 3.0 * uHalfWave);
      v.z = max(v.z, (0.25 + 0.75 * rand(s)) * (0.30 + 0.45 * uJolt));
    }
  } else {
    v.z -= 5.2 * uDt;
    v.xy *= exp(-uDt * 1.2);
    // Uns correm para a linha, outros só caem: chegando todos juntos, a areia pareceria um desenho mudando de forma.
    v.xy += (home * away * 8.0 - v.xy) * (1.0 - exp(-uDt * 16.0 * uRush * mix(0.15, 1.0, stubborn)));
  }

  for (int k = 0; k < uCoveredCount; ++k) {
    vec2 outward;
    float inside = swept(g.xy, uCovered[k], uScreen[0], stubborn, outward);
    if (inside <= 0.0) continue;
    // Empurrados, os grãos se amontoariam em uma faixa ao longo da borda. Quase todos caem em outro lugar da placa.
    v.xy += outward * (0.10 + 3.0 * inside) * uDt * 9.0;
    if (g.z <= 0.0 && uDrive > 0.02 && rand(s) < uDt * 8.0 && openLine(s, grip, stubborn, side, g.xy)) {
      g.z = 0.1 + 0.3 * rand(s);
      v = vec4(0.0, 0.0, 0.0, v.w);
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
    v.xy *= uStick;
    v.z = -v.z * 0.28;
    if (v.z < 0.10) v.z = 0.0;
  }
  // Quem sai por uma borda volta por outra parte da placa, para a areia nunca acabar.
  if (!onPlate(g.xy, uScreen[0])) {
    g.z = openLine(s, grip, stubborn, side, g.xy) ? 0.0 : -1.0;
    v = vec4(0.0);
  }
}

void main() {
  uint i = gl_GlobalInvocationID.x;
  if (i >= uint(uCount)) return;
  uint s = pcg(i * 1973u + uint(uFrame) * 26699u);
  vec4 g = grains[i].place, v = grains[i].speed;
  uint own = pcg(i * 7919u + 13u);
  float nature = rand(own), nature2 = rand(own);
  float grip = mix(0.010, 0.060, nature * nature);  // cada grão tem o próprio atrito
  float side = strays(rand(own)) * cos(6.2831853 * rand(own));
  bool lay = i >= uint(uSettled) || uLay.y > 0.0 && fract(rand(own) - uLay.x) < uLay.y;
  // Se o palco muda, a areia vai junto: ninguém espera em cima de um texto, nem deixa vazio um lugar que se abriu.
  if (!lay && (uLay.y > 0.0 || uOpens == 1)) lay = g.z >= 0.0 && !clear(g.xy, nature2) || uOpens == 1 && opened(i, nature2);
  if (lay) {
    v = vec4(0.0);
    g.z = rest(i, grip, nature2, side, g.xy) ? 0.0 : -1.0;
  } else if (g.z < 0.0 && uDrive > 0.02 && rand(s) < uDt * 4.0 && openLine(s, grip, nature2, side, g.xy)) {
    // Quem tinha sumido por falta de lugar volta a cair quando a chapa treme.
    g.z = 0.1 + 0.4 * rand(s);
    v = vec4(0.0);
  }

  vec2 slope;
  float u = field(g.xy, slope);
  if (!lay && g.z >= 0.0) {
    float turn = arrival(i, g.xy);
    if (turn >= uHop.x && turn < uHop.y) hop(g, v, s, grip, nature2, side);
    float off = u - frayed(g.xy, slope, side) * length(slope);
    if (uTidy > 0.5 && g.z <= 0.0) tidy(g, v, s, min(abs(off) / max(length(slope), 0.4 / uHalfWave), uHalfWave), grip, side, i);
    tremble(g, v, s, off, slope, grip, nature2, side, turn >= uHop.y);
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
    look.y = heading(vec2(-slope.y, slope.x)) / PI;
  }
  g.w = pair(look);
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

        const val PLATE_FRAGMENT = """
in vec2 vUv;
out vec4 oColor;
uniform highp sampler2D uField;
uniform sampler2D uBrushed;
uniform vec2 uSize, uCenter;
uniform vec3 uPlate, uTint;
uniform vec4 uCalm;
uniform float uUnit, uLight, uDark, uDrive, uPhase, uHalfWave;

void main() {
  vec2 px = vec2(vUv.x, 1.0 - vUv.y) * uSize;
  vec3 f = texture(uField, vUv).xyz;
  float sway = cos(uPhase);
  // A chapa ondula: a inclinação muda por onde a luz passa.
  vec2 tilt = f.yz * uHalfWave * uDrive * sway;
  vec2 at = (px - uCenter) / uLight;
  float grain = texture(uBrushed, vUv).r - 0.5;

  float ripple = dot(tilt, vec2(0.45, 0.9)) * calmness(px, uCalm, uUnit);
  vec3 c = plateSurface(uPlate, uTint, uDark, uDrive, at, grain, ripple);
  oColor = vec4(toScreen(c, gl_FragCoord.xy), 1.0);
}
"""

        const val NOTES = "uniform vec4 uNotes[4];\n"

        /** Uma conta só para a simulação e o desenho: o grão troca de cor e de figura no mesmo instante. */
        const val ARRIVAL = """
float arrival(uint i, vec2 at) {
  uint own = pcg(i * 5449u + 31u);
  return turnAt(length(at) / 1.3, rand(own));
}
"""

        const val GRAIN_VERTEX = """
layout(location = 0) in vec4 aPlace;
layout(location = 1) in vec4 aSpeed;
uniform vec2 uSize, uCenter;
uniform vec3 uResting, uAwake;
uniform float uUnit, uGrain, uDark, uEnergy, uBlur;
out vec3 vColor;
out float vAlpha;

void main() {
  vec2 look = unpair(aPlace.w);
  uint s = pcg(uint(gl_VertexID) * 9781u + 77u);
  float r1 = rand(s), r2 = rand(s), r3 = rand(s), r4 = rand(s);
  if (aPlace.z < 0.0) {  // sem lugar na área livre: fora da tela
    putGrain(vec2(-9.0) * uSize, uSize, 1.0, 1.0, 0.0, 0.0);
    vColor = vec3(0.0);
    vAlpha = 0.0;
    return;
  }
  float up = aPlace.z;
  float size = uGrain * mix(0.70, 1.75, r1 * r1 * r1) * (1.0 + up * 1.5);
  vec2 px = uCenter + aPlace.xy * uUnit;
  float stretch = uDark > 0.5 ? mix(1.0, 1.4, r2) : mix(2.2, 6.0, r2 * r2);
  float angle = r3 * 6.2831853;

  float ridge = 1.0 + look.x * 0.55;
  if (uDark < 0.5 && look.y != 0.0) angle = mix(angle, look.y * 3.14159265 + (r3 - 0.5) * 1.1, (1.0 - aSpeed.w) * 0.85);
  ridge = max(ridge, 0.35);
  float sharp = 1.0 / (1.0 + uBlur * length(aSpeed.xyz));

  if (uShadow > 0.5) {
    px += (vec2(0.35, 0.75) * uGrain * 0.55 + vec2(0.30, 0.62) * up * uUnit * 0.42);
    size *= 1.0 + up * 3.0;
    vColor = vec3(0.0);
    vAlpha = (uDark > 0.5 ? 0.60 : 0.22) * sharp / (1.0 + up * 26.0);
  } else {
    px.y -= up * uUnit * 0.34;  // a câmera olha um pouco de lado, então o pulo aparece
    float tone = mix(0.60, 1.18, r4) * (uDark > 0.5 ? ridge : mix(1.0, ridge, 0.6));
    vec3 awake = mix(uAwake, noteOf(0, arrival(uint(gl_VertexID), aPlace.xy)), 0.62 + 0.34 * aSpeed.w);
    vec3 c = mix(uResting, awake, uEnergy * (0.72 + 0.28 * aSpeed.w));
    vColor = c * tone;
    vAlpha = sharp;
  }
  putGrain(px, uSize, size, stretch, angle, r2 * 6.2831853);
}
"""
    }
}
