package app.ressoa.visual

import app.ressoa.theory.Pitch
import app.ressoa.theory.Role
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.sin

/**
 * Água: uma lâmina de água sobre a placa. Cada onda do som é uma fonte de anéis; onde eles se cruzam, as alturas se somam.
 *
 * O shader soma as ondas circulares ponto a ponto e tira da soma a inclinação (que reflete a luz e leva o pó) e a
 * curvatura (que junta ou espalha a luz, como na sombra de uma piscina). Aqui ficam as fontes: onde estão, até onde os anéis já chegaram
 * e em que fase vão. A água não guarda memória entre quadros; as fontes guardam.
 */
class WaterEffect : ShaderEffect {
    private class Source {
        var used = false
        var key = 0L
        var x = 0f
        var y = 0f
        var wantedX = 0f
        var wantedY = 0f
        var waveNumber = 1f
        var wantedNumber = 1f
        var phase = 0f
        var steep = 0f
        var wantedSteep = 0f

        /** Raio em que está o primeiro anel e raio de onde o último saiu: entre os dois há água em movimento. */
        var front = 0f
        var tail = 0f
        var fed = false
        var age = 0f
        var second = 0f
        var third = 0f
        var color = LinearColor(1f, 1f, 1f)
        var tinted = 1f

        /** Quanto a mais os anéis se apagam com a distância. */
        var loss = 0f
    }

    override val id = EffectId.WATER
    override val source = SOURCE
    override val bleeds = true

    private val sources = Array(SOURCES) { Source() }
    private val places = FloatArray(SOURCES * 4)
    private val waves = FloatArray(SOURCES * 4)
    private val shapes = FloatArray(SOURCES * 4)
    private val colors = FloatArray(SOURCES * 4)
    private var energy = 0f
    private var quiet = 0f
    private var dropsOwed = 0f
    private var luck = 1
    private var beats = 0
    private var crowd = 0

    /** A nota mais forte dos últimos segundos: a música tem trechos baixinhos, e a água os mostra também. */
    private var loudest = 0.05f
    private val lead = MusicLead()
    private var touching = false
    private var touchX = 0f
    private var touchY = 0f

    override val resting: Boolean get() = quiet > 1.5f

    override fun update(frame: SoundFrame, settings: StageSettings, space: StageSpace, uniforms: Uniforms) {
        val dt = frame.delta.coerceIn(0.001f, 0.05f)
        var tones = 0
        for (i in 0 until frame.voiceCount) if (frame.voices[i].tone) tones++
        for (s in sources) s.fed = false
        crowd = 0
        lead.update(frame)
        if (lead.active) followMusic(frame, dt, settings, space) else followVoices(frame, tones, dt, settings, space)
        touch(settings, space)
        move(dt, settings)

        val loud = frame.level > 0.01f
        energy += ((if (loud) 1f else 0f) - energy) * (1f - exp(-dt / if (loud) 0.18f else 0.9f))
        quiet = if (loud || settings.touchForce > 0f || sources.any { it.used }) 0f else quiet + dt
        send(uniforms, settings)
    }

    /**
     * A música inteira não cabe na água: vinte notas dariam um mar picado. Fica o que o ouvido separa: o baixo é uma fonte só, no centro,
     * que nunca para de soltar anéis largos; cada nota da melodia cai como uma pedra no lugar da altura dela; o bumbo é um anel que
     * atravessa a tela.
     */
    private fun followMusic(frame: SoundFrame, dt: Float, settings: StageSettings, space: StageSpace) {
        var top = 0f
        var bass: SoundVoice? = null
        var melody = false
        var hiss = 0f
        for (i in 0 until frame.voiceCount) {
            val v = frame.voices[i]
            if (v.noise > 0.5f || v.role == Role.DRUMS) {
                if (v.noise > 0.5f) hiss = max(hiss, v.level)
                continue
            }
            top = max(top, v.level)
            if (v.role == Role.MELODY) melody = true
            if (v.hz < DEEP_HZ && (bass == null || v.level > bass.level)) bass = v
        }
        loudest = max(max(top, 0.02f), loudest * exp(-dt / 3f))
        // De um arquivo, a nota que manda pode ser a própria nota grave: ela já tem a fonte dela.
        bass?.let { if (!frame.fromFile || !it.hz.approx(lead.hz)) feedBass(it, frame, settings) }
        for (i in 0 until frame.voiceCount) {
            val v = frame.voices[i]
            if (v.noise > 0.5f || v.role == Role.DRUMS || v === bass) continue
            val sings = v.role == Role.MELODY || v.role == Role.COUNTER
            // Sem melodia, o acompanhamento aparece, com a nota que manda na frente.
            if (frame.fromFile || melody && !sings) continue
            val share = if (sings || v.hz.approx(lead.hz)) 1f else 0.4f
            feedNote(v, settings, v.level / loudest * share, 0.62f)
        }
        if (frame.fromFile && lead.hz > 0 && top > 0f) feedLead(settings, (top / loudest).pow(0.5f))
        if (frame.beatCount != beats) thump(frame.beat)
        beats = frame.beatCount
        rain(hiss * 0.2f, 1.5f, dt, space)
    }

    private fun Double.approx(other: Double) = other > 0 && abs(this / other - 1) < 0.03

    private fun feedBass(v: SoundVoice, frame: SoundFrame, settings: StageSettings) {
        val number = waveNumber(v.hz)
        val s = find(BASS) ?: start(BASS, number) ?: return
        s.wantedX = 0f
        s.wantedY = 0f
        describe(s, v, number, settings, 1f)
        s.wantedSteep = 0.46f * (v.level / loudest).pow(0.5f) * (0.75f + 0.45f * frame.beat)
        s.loss = 0f
    }

    /** De um arquivo só se conhecem as notas ouvidas, que piscam: em vez de uma pedra por nota, a que manda pinga sem parar. */
    private fun feedLead(settings: StageSettings, strength: Float) {
        val number = waveNumber(lead.hz)
        var s = find(LEAD)
        if (s != null && abs(ln(number / s.wantedNumber)) > 0.015f) {
            s.key = 0L
            s = null
        }
        if (s == null) {
            s = start(LEAD, number) ?: return
            val height = ((lead.midi - 60.0) / 36.0).toFloat().coerceIn(-1f, 1f)
            val deep = lead.hz < DEEP_HZ
            s.wantedX = if (deep) 0f else 0.95f * height
            s.wantedY = if (deep) 0f else -0.25f - 0.55f * abs(height) + 0.5f * (random() - 0.5f)
        }
        s.fed = true
        s.wantedNumber = number
        s.wantedSteep = 0.60f * strength
        s.second = lead.saw * 0.36f
        s.third = lead.saw * 0.20f + lead.square * 0.33f - lead.triangle * 0.11f
        s.color = settings.theme.frequency(lead.hz)
        s.tinted = 1f
        s.loss = 0.22f
    }

    private fun thump(force: Float) {
        val s = start(DROP, 13f) ?: return
        s.key = 0L
        s.x = 0f
        s.y = 0f
        s.wantedX = 0f
        s.wantedY = 0f
        s.steep = (if (lead.dropped) 1.1f else 0.55f) * force
        s.wantedSteep = s.steep
        s.second = 0f
        s.third = 0f
        s.tinted = 0f
        s.loss = 0f
    }

    private fun followVoices(frame: SoundFrame, tones: Int, dt: Float, settings: StageSettings, space: StageSpace) {
        var noise = 0f
        var tone = 0
        for (i in 0 until frame.voiceCount) {
            val v = frame.voices[i]
            if (v.noise > 0.5f) {
                noise = max(noise, v.level)
                continue
            }
            if (v.tone) feedTone(v, tone++, tones, settings) else feedNote(v, settings, v.level, null)
        }
        rain(noise, 4f + 9f * noise, dt, space)
    }

    private fun feedTone(v: SoundVoice, index: Int, count: Int, settings: StageSettings) {
        val key = 1L + v.id
        val number = waveNumber(v.hz)
        var s = find(key)
        // Salto de frequência: os anéis antigos continuam o caminho deles e os novos nascem no centro, atrás.
        if (s != null && s.age > 0.2f && abs(ln(number / s.wantedNumber)) > 0.13f) {
            s.key = 0L
            s = null
        }
        if (s == null) s = start(key, number) ?: return
        val spread = when (count) {
            1 -> 0f
            2 -> 0.44f
            else -> 0.50f
        }
        // Duas ondas lado a lado; três em triângulo; quatro em losango.
        val turn = when (count) {
            2 -> PI * (1 - index)
            3 -> PI * (-0.5 + index * 2.0 / 3)
            else -> PI * (-0.75 + index * 0.5)
        }
        s.wantedX = (spread * cos(turn)).toFloat() + v.pan * 0.35f
        s.wantedY = (spread * sin(turn)).toFloat() * if (count == 2) 0f else 1f
        describe(s, v, number, settings, if (count < 3) 0.62f / max(1f, count.toFloat()).pow(0.6f) else 0.55f)
        // Cada onda manda perto dela, e o encontro fica no meio: três do mesmo tamanho em toda parte dariam só manchas.
        s.loss = if (count < 3) 0f else 1.5f
        crowd = count
    }

    /** [level] é o volume da nota, medido por quem chama; [strength], a altura das ondas dela, ou nulo para seguir o papel. */
    private fun feedNote(v: SoundVoice, settings: StageSettings, level: Float, strength: Float?) {
        val key = 1000L + v.id
        var s = find(key)
        if (s == null) {
            // Nota velha demais para nascer agora: ela já teve a vez dela.
            if (v.releasing || v.age > 0.25f) return
            s = start(key, waveNumber(v.hz)) ?: return
            val height = ((Pitch.hzToMidi(v.hz) - 60.0) / 36.0).toFloat().coerceIn(-1f, 1f)
            when (v.role) {
                Role.DRUMS, Role.SUB -> { s.x = 0f; s.y = 0.15f }
                Role.BASS -> { s.x = 0.5f * (random() - 0.5f); s.y = 0.62f }
                else -> { s.x = v.pan * 0.5f + 0.95f * height; s.y = -0.25f - 0.55f * abs(height) + 0.5f * (random() - 0.5f) }
            }
            s.wantedX = s.x
            s.wantedY = s.y
        }
        if (v.releasing) return
        val weight = strength ?: when (v.role) {
            Role.DRUMS -> 0.75f
            Role.MELODY, Role.BASS -> 0.45f
            else -> 0.24f
        }
        describe(s, v, waveNumber(v.hz), settings, weight)
        s.wantedSteep = weight * level.coerceIn(0f, 1f).pow(0.6f)
        s.loss = 0.22f
    }

    private fun describe(s: Source, v: SoundVoice, number: Float, settings: StageSettings, weight: Float) {
        s.fed = true
        s.wantedNumber = number
        s.wantedSteep = weight * v.level.coerceIn(0f, 1f).pow(0.6f)
        // Forma é timbre: os harmônicos deixam a crista fina (triângulo), dobrada (quadrada) ou tombada (serra).
        s.second = v.saw * 0.36f
        s.third = v.saw * 0.20f + v.square * 0.33f - v.triangle * 0.11f
        s.color = settings.theme.frequency(v.hz)
        s.tinted = 1f
    }

    private fun find(key: Long): Source? = sources.firstOrNull { it.used && it.key == key }

    private fun start(key: Long, number: Float): Source? {
        // Sem vaga, sai quem está mais fraco e já soltou a nota.
        var best: Source? = null
        for (s in sources) {
            if (!s.used) {
                best = s
                break
            }
            if (!s.fed && (best == null || s.steep < best.steep)) best = s
        }
        val s = best ?: return null
        s.used = true
        s.key = key
        s.waveNumber = number
        s.wantedNumber = number
        s.phase = 0f
        s.steep = 0f
        s.front = 0f
        s.tail = 0f
        s.age = 0f
        s.fed = true
        s.loss = 0f
        if (key < 1000L) {
            s.x = Float.NaN
        }
        return s
    }

    /** Ruído não tem altura nem centro: cai como chuva. */
    private fun rain(level: Float, perSecond: Float, dt: Float, space: StageSpace) {
        if (level < 0.02f) return
        dropsOwed = min(2f, dropsOwed + dt * perSecond)
        while (dropsOwed >= 1f) {
            dropsOwed -= 1f
            val s = start(DROP, 34f + 40f * random()) ?: return
            s.key = 0L
            s.x = space.x(space.left + (space.right - space.left) * random())
            s.y = space.y(space.top + (space.bottom - space.top) * random())
            s.wantedX = s.x
            s.wantedY = s.y
            s.steep = 0.55f * level.pow(0.5f)
            s.wantedSteep = s.steep
            s.second = 0f
            s.third = 0f
            s.tinted = 0f
        }
    }

    private fun touch(settings: StageSettings, space: StageSpace) {
        if (settings.touchForce <= 0f) {
            touching = false
            return
        }
        val x = space.x(settings.touchX)
        val y = space.y(settings.touchY)
        if (touching && hypot(x - touchX, y - touchY) < 0.16f) return
        touching = true
        touchX = x
        touchY = y
        val s = start(DROP, 46f) ?: return
        s.key = 0L
        s.x = x
        s.y = y
        s.wantedX = x
        s.wantedY = y
        s.steep = 0.85f * settings.touchForce
        s.wantedSteep = s.steep
        s.second = 0f
        s.third = 0f
        s.tinted = 0f
    }

    private fun move(dt: Float, settings: StageSettings) {
        val pace = if (settings.reduced) 0.5f else 1f
        for (s in sources) {
            if (!s.used) continue
            if (s.x.isNaN()) {
                s.x = s.wantedX
                s.y = s.wantedY
            }
            s.age += dt
            val slide = 1f - exp(-dt / 0.18f)
            s.x += (s.wantedX - s.x) * slide
            s.y += (s.wantedY - s.y) * slide
            s.waveNumber *= (s.wantedNumber / s.waveNumber).pow(1f - exp(-dt / 0.06f))
            s.front += dt * FRONT_SPEED * pace
            // Câmera lenta: os anéis andam devagar o bastante para o olho seguir cada um, mesmo a 22 kHz.
            s.phase = (s.phase + dt * pace * 2f * PI.toFloat() * turns(s.waveNumber)) % (2f * PI.toFloat())
            if (s.fed) {
                s.steep += (s.wantedSteep - s.steep) * (1f - exp(-dt / 0.07f))
            } else {
                val packet = 2f * PI.toFloat() / s.waveNumber * 1.6f
                if (s.key != 0L || s.front > packet) s.tail += dt * FRONT_SPEED * pace
                s.steep *= exp(-dt / 0.75f)
                if (s.tail > REACH || s.steep < 0.004f) s.used = false
            }
        }
    }

    private fun send(uniforms: Uniforms, settings: StageSettings) {
        var n = 0
        val calm = if (settings.reduced) 0.55f else 1f
        for (s in sources) {
            if (!s.used) continue
            put(places, n, s.x, s.y, s.waveNumber, s.phase)
            put(waves, n, s.steep * calm, s.front, s.tail, 0.08f + 0.0024f * s.waveNumber + s.loss)
            put(shapes, n, s.second, s.third, s.tinted, 0f)
            put(colors, n, s.color.r, s.color.g, s.color.b, 0f)
            n++
        }
        uniforms.set("uSources", n.toFloat())
        uniforms.set("uPlace", 4, places)
        uniforms.set("uWave", 4, waves)
        uniforms.set("uShape", 4, shapes)
        uniforms.set("uColor", 4, colors)
        uniforms.set("uEnergy", energy)
        // Com muitas fontes o brilho seco viraria placas brancas soltas.
        uniforms.set("uShine", if (lead.active || crowd > 2) 0.5f else 1f)
    }

    private fun put(to: FloatArray, i: Int, a: Float, b: Float, c: Float, d: Float) {
        to[i * 4] = a
        to[i * 4 + 1] = b
        to[i * 4 + 2] = c
        to[i * 4 + 3] = d
    }

    private fun random(): Float {
        luck = luck * 1664525 + 1013904223
        return (luck ushr 8) / 16777216f
    }

    companion object {
        private const val SOURCES = 12
        private const val DROP = 999L
        private const val BASS = 998L
        private const val LEAD = 997L
        private const val DEEP_HZ = 170.0
        private const val FRONT_SPEED = 1.5f
        private const val REACH = 4.2f

        /**
         * Radianos por unidade do palco. O comprimento de onda cai menos que na física: assim 20 Hz e
         * 22 kHz cabem na mesma tela, o primeiro com poucos anéis largos e o último com anéis ainda separados.
         */
        fun waveNumber(hz: Double): Float = (2 * PI / (0.55 * (20.0 / hz.coerceIn(5.0, 24_000.0)).pow(0.415))).toFloat()

        private fun turns(waveNumber: Float) = 0.85f + 0.50f * ln(waveNumber / 11f).coerceAtLeast(0f)

        private const val SOURCE = """
const int SOURCES = 12;
uniform float uSources;
uniform vec4 uPlace[12];   // x, y, número de onda, fase
uniform vec4 uWave[12];    // inclinação, primeiro anel, último anel, perda por distância
uniform vec4 uShape[12];   // segundo e terceiro harmônicos, quanto da cor da nota aparece
uniform vec4 uColor[12];
uniform float uEnergy, uShine;

// Uma camada de areia ou limalha boiando: cor e quanto cobre. Duas camadas giradas escondem a malha dos sorteios.
vec4 bedLayer(vec2 px, float side, float amount, vec3 tint, float light) {
  vec2 q = px / side;
  vec2 cell = floor(q);
  float a = hash21(cell);
  if (a > amount) return vec4(0.0);
  float b = hash21(cell + 31.0);
  float c = hash21(cell + 77.0);
  // O grão entra e sai crescendo, e não piscando.
  float size = mix(0.17, 0.34, c * c) * smoothstep(0.0, 0.10, amount - a) + 1e-3;
  vec2 d = q - cell - mix(vec2(0.32), vec2(0.68), vec2(b, fract(b * 17.0 + c * 9.0)));
  float turn = 6.2831853 * fract(b * 91.0 + c * 7.0);
  if (uDark < 0.5) {
    d = vec2(cos(turn) * d.x + sin(turn) * d.y, cos(turn) * d.y - sin(turn) * d.x) * vec2(0.55, 1.7);
  }
  float r = length(d) / size;
  float soft = uPixel / (size * side);
  float cover = 1.0 - smoothstep(1.0 - soft, 1.0 + soft, r);
  float lit = 0.72 + 0.60 * clamp(dot(d / size, vec2(-0.50, -0.80)), -0.6, 0.8);
  vec3 col = mix(uGrainResting, mix(uGrain, tint, 0.86), uEnergy) * lit * mix(0.62, 1.15, fract(b * 5.0));
  return vec4(col * light, cover);
}

vec3 paint(vec2 px) {
  vec2 at = toStage(px);
  vec2 slope = vec2(0.0);
  vec2 shift = vec2(0.0);
  vec3 bend = vec3(0.0);
  float force = 0.0;
  vec3 tint = vec3(0.0);
  float stir = 1e-4;
  float mixed = 1e-6;
  float height = 0.0;
  float swell = 0.0;
  float pile = 0.0;
  float broad = 0.0;
  // Perto do texto a água acalma: sobra só um resto da onda.
  float still = mix(0.10, 1.0, smoothstep(-0.10, 0.34, freeSpace(at)));
  for (int i = 0; i < SOURCES; ++i) {
    if (float(i) >= uSources) break;
    vec4 place = uPlace[i];
    vec4 wave = uWave[i];
    vec4 shape = uShape[i];
    vec2 d = at - place.xy;
    float r = length(d) + 1e-4;
    float k = place.z;
    float span = 6.2831853 / k;
    // Entre o primeiro e o último anel. A energia se espalha em círculos maiores e se perde no caminho.
    float reach = (1.0 - smoothstep(wave.y - span * 1.2, wave.y, r)) * smoothstep(wave.z - span * 0.8, wave.z + 0.02, r + 0.02);
    float fall = wave.x * reach * exp(-r * wave.w) / sqrt(1.0 + r / (0.20 + 0.50 * span));
    float turn = k * r - place.w;
    float s = sin(turn);
    float c = cos(turn);
    // Os harmônicos somem antes: a água amacia primeiro o que é fino.
    float far = exp(-r * (0.7 + 0.012 * k));
    float two = shape.x * far * smoothstep(3.0, 7.0, span * 0.5 * uStage.z / uPixel);
    float three = shape.y * far * smoothstep(3.0, 7.0, span * 0.333 * uStage.z / uPixel);
    float s2 = 2.0 * s * c;
    float c2 = 1.0 - 2.0 * s * s;
    float s3 = s2 * c + c2 * s;
    float c3 = c2 * c - s2 * s;
    vec2 lean = d / r * fall * smoothstep(0.0, span * 0.35, r) * (c + 2.0 * two * c2 + 3.0 * three * c3);
    slope += lean;
    shift += lean * min(0.040, span * 0.13);
    // Curvatura da superfície (xx, xy, yy): é ela que junta a luz.
    vec2 n = d / r;
    bend += fall * (s + 2.0 * two * s2 + 3.0 * three * s3) * vec3(n.x * n.x, n.x * n.y, n.y * n.y);
    force += fall * fall;
    height += fall * s;
    // Entre anéis finos quase não cabe pó: ali ele só sujaria as linhas.
    broad += fall * fall * (0.12 + 0.88 * smoothstep(75.0, 28.0, k));
    // O grave é onda larga: além do fio de luz na crista, o dorso inteiro dela pega luz.
    swell += fall * smoothstep(34.0, 12.0, k) * pow(0.5 + 0.5 * s, 2.0);
    stir += fall;
    // A frente do primeiro anel varre o pó e o leva amontoado na borda.
    float edge = (r - wave.y) / 0.035;
    pile += 0.9 * exp(-edge * edge) * min(wave.x * exp(-r * wave.w) * 1.6, 0.8) * step(wave.y, 3.0);
    // Cada crista tem a cor da fonte dela. Misturadas por igual, duas notas distantes dariam cinza.
    float own = fall * fall * (0.06 + pow(0.5 + 0.5 * s, 2.0));
    tint += mix(uGrain, uColor[i].rgb, shape.z) * own;
    mixed += own;
  }
  slope *= still;
  shift *= still;
  force = sqrt(force);
  // A cor é a das fontes que mais mexem neste ponto.
  vec3 hue = tint / mixed;
  float painted = uEnergy * clamp(stir * 9.0, 0.0, 1.0);

  // O dedo afunda a água em volta dele.
  vec2 finger = at - uTouch.xy;
  float press = uTouch.z * exp(-dot(finger, finger) / 0.010);
  slope += finger * 8.0 * press;
  bend -= vec3(0.9, 0.0, 0.9) * press;

  // O fundo aparece deslocado pela inclinação. A luz que a superfície dobra se junta em fios, como no fundo de uma piscina: ela fica
  // forte onde a conta de quanto cada pedaço de luz encolheu (o determinante) passa perto de zero.
  vec2 below = px - shift * uStage.z;
  bend *= 1.50 * still / (0.16 + force);
  float shrink = (1.0 - bend.x) * (1.0 - bend.z) - bend.y * bend.y;
  float gather = 1.09 / (0.09 + abs(shrink));
  float thread = clamp((gather - 1.0) / 8.0, 0.0, 1.0);
  float shade_ = clamp(1.0 - gather, 0.0, 1.0);
  float brushed = brushedMetal(below, uStage.w) - 0.5;
  vec3 c = plateSurface(uPlate, hue, uDark, 0.0, toStage(below), brushed, 0.0);

  float free_ = smoothstep(0.0, 0.16, freeSpace(at) + 0.10 * (noise2(at * 4.0) - 0.5));
  // O pó boia: a água o leva das cristas para os vales e o larga onde as ondas se anulam. Quem o empurra dá a cor.
  float valley = smoothstep(0.35, 1.15, -height / (force + 0.004));
  float moved = force / (0.05 + force) * still;
  float veil = 0.035 + 0.075 * noise2(toStage(below) * 3.0 + 27.0);
  float amount = (veil * (1.0 - 0.85 * moved) + moved * valley * 0.75 * broad / (force * force + 1e-6) + pile) * free_;

  // Reflexo: um céu largo no alto à esquerda. A face virada para ele clareia e a outra escurece; onde as ondas se somam, a face chega
  // à luminária e o brilho aparece inteiro, de borda seca. Onde se anulam, ele apaga.
  float up = dot(slope, vec2(-0.45, -0.89));
  float tilt = up / (0.16 + abs(up)) * mix(0.35, 1.0, still);
  float face = max(tilt, 0.0);
  float back = max(-tilt, 0.0);
  float full = up / (force * still + 0.015);
  float power = force / (0.06 + force) * still;
  float glint = smoothstep(0.84, 0.92, full) * power * (0.35 + 0.65 * smoothstep(0.86, 1.10, full)) * uShine;

  if (uDark > 0.5) {
    vec3 light = mix(uGrainResting, mix(uGrain, hue, 0.86), painted);
    c *= 1.05 * (1.0 - 0.45 * back) * (1.0 - 0.30 * shade_);
    // O fio de luz bate no metal: os riscos da placa aparecem dentro dele, e longe do foco quase não há halo.
    float metal = clamp(0.75 + 2.6 * brushed, 0.25, 1.5);
    float core = thread * thread * thread;
    c += light * 0.42 * min(swell, 0.5) * still * (0.7 + 0.6 * brushed);
    c += light * (0.090 * face * face + 0.120 * thread * metal) + mix(light, uGrain, 0.60) * 0.30 * core * metal;
    float glow = 0.52 + 0.75 * thread - 0.30 * shade_ * power;
    vec4 grains = bedLayer(below, uStage.w * 2.3, amount, hue, glow);
    c = mix(c, grains.rgb, grains.a);
    grains = bedLayer(mat2(0.82, 0.57, -0.57, 0.82) * below, uStage.w * 3.1, amount * 0.8, hue, glow);
    c = mix(c, grains.rgb, grains.a);
    c = mix(c, mix(light, vec3(0.92), 0.55), 0.62 * glint);
  } else {
    vec3 ink = mix(vec3(1.0), 0.06 + 0.92 * hue, 0.95 * painted);
    c *= mix(vec3(1.0), ink, clamp(0.16 * power + 1.05 * shade_ + 0.60 * back, 0.0, 1.0));
    c *= 1.0 - 0.12 * back;
    c = mix(c, vec3(1.0), clamp(1.5 * thread, 0.0, 0.95));
    float glow = clamp(0.85 + 0.35 * thread, 0.0, 1.4);
    vec4 grains = bedLayer(below, uStage.w * 2.3, amount * 0.7, hue, glow);
    c = mix(c, grains.rgb, grains.a);
    grains = bedLayer(mat2(0.82, 0.57, -0.57, 0.82) * below, uStage.w * 3.1, amount * 0.55, hue, glow);
    c = mix(c, grains.rgb, grains.a);
    c = mix(c, vec3(1.0), clamp(0.88 * glint, 0.0, 1.0));
  }
  return c;
}
"""
    }
}
