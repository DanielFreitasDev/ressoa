package app.ressoa.visual

import app.ressoa.theory.Chord
import app.ressoa.theory.Pitch
import app.ressoa.theory.Role
import app.ressoa.theory.SectionKind
import app.ressoa.visual.gl.FullScreen
import app.ressoa.visual.gl.Gl
import app.ressoa.visual.gl.GlPlate
import app.ressoa.visual.gl.GlProgram
import app.ressoa.visual.gl.Glsl
import app.ressoa.visual.gl.GrainArt
import java.nio.ByteBuffer
import java.nio.ByteOrder
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * Aurora: véus de areia que caem diante da placa, um para cada nota do acorde.
 *
 * Cada véu é uma folha dobrada em três dimensões, com os grãos espalhados por igual nela. Onde a folha vira de lado para quem olha, os
 * grãos se juntam na tela: é daí que vêm as dobras claras, como na aurora de verdade, e não de um brilho desenhado. Acorde em repouso
 * deixa a folha lisa; a tensão a dobra e agita. Quando o som para, a areia que estava no ar termina de cair, e no chão ficam os quatro
 * cordões de onde os véus voltam a subir.
 */
class AuroraEffect : GlEffect {
    override val id = EffectId.AURORA

    /** Um véu: a cor que ele tem, a que está chegando e até onde ela já correu. */
    private class Veil {
        var pitch = -1
        var before = LinearColor(1f, 1f, 1f)
        var color = LinearColor(1f, 1f, 1f)
        var front = 1f
        var from = 0f
        var amount = 0f
        var wanted = 0f
        var light = 0f
        var sway = 0f
        var swaySpeed = 0f
    }

    private lateinit var gl: Gl
    private lateinit var screen: FullScreen
    private lateinit var plate: GlPlate
    private lateinit var sheet: GlProgram
    private lateinit var grains: GlProgram
    private var sheetArray = 0
    private var sheetIndex = 0
    private var sheetCount = 0
    private var grainArray = 0
    private var width = 0
    private var height = 0
    private var fresh = true

    private val space = StageSpace()
    private val guard = FlashGuard()
    private val veils = Array(VEILS) { Veil() }
    private val tones = IntArray(VEILS)
    private val classes = FloatArray(12)

    /** Trechos acesos pelas notas: lugar, força, e a cor. */
    private val rays = FloatArray(RAYS * 4)
    private val rayTints = FloatArray(RAYS * 4)
    private val rayIds = IntArray(RAYS)

    /** Quanto a areia sobe em cada altura do som: a barra do véu acompanha o espectro, do grave à esquerda ao agudo à direita. */
    private val tall = FloatArray(SoundFrame.BANDS)

    private var chord: Chord? = null
    private var transpose = 0
    private var tension = 0f
    private var stir = 0f
    private var fall = 0f
    private var head = 0f
    private var tail = 0f
    private var energy = 0f
    private var quiet = 0f
    private var glow = 0f
    private var gust = 0f
    private var lift = 0f

    /** O drop: os véus crescem de uma vez e voltam devagar. */
    private var swell = 0f
    private var beats = -1
    private var sections = -1
    private var pile = 0.7f
    private var seeded = false

    override val resting: Boolean get() = !fresh && quiet > 4f && (head <= 0f || tail >= 1f)

    override fun create(gl: Gl) {
        this.gl = gl
        screen = FullScreen(gl)
        plate = GlPlate(gl, screen)
        sheet = GlProgram.draw(gl, FOLDS + SHEET_VERTEX, Glsl.RANDOM + Glsl.OUTPUT + CLEAR + SHEET_FRAGMENT)
        grains = GlProgram.draw(gl, Glsl.RANDOM + GrainArt.PUT + FOLDS + CLEAR + GRAIN_VERTEX, Glsl.OUTPUT + GrainArt.FRAGMENT)
        sheetCount = ACROSS * DOWN * 6
        val indices = ByteBuffer.allocateDirect(sheetCount * 4).order(ByteOrder.nativeOrder()).asIntBuffer()
        for (y in 0 until DOWN) for (x in 0 until ACROSS) {
            val i = y * (ACROSS + 1) + x
            val j = i + ACROSS + 1
            indices.put(i).put(j).put(i + 1).put(i + 1).put(j).put(j + 1)
        }
        indices.flip()
        sheetArray = gl.genVertexArray()
        gl.bindVertexArray(sheetArray)
        sheetIndex = gl.genBuffer()
        gl.bindBuffer(Gl.ELEMENT_ARRAY_BUFFER, sheetIndex)
        gl.bufferDataInt(Gl.ELEMENT_ARRAY_BUFFER, indices, Gl.STATIC_DRAW)
        gl.bindVertexArray(0)
        grainArray = gl.genVertexArray()
    }

    override fun resize(width: Int, height: Int) {
        if (width == this.width && height == this.height) return
        this.width = width
        this.height = height
        fresh = true
    }

    override fun draw(frame: SoundFrame, settings: StageSettings, framebuffer: Int) {
        val dt = frame.delta.coerceIn(0.001f, 0.05f)
        space.fit(settings, width, height, bleeds = true)
        follow(frame, settings, dt)
        fresh = false
        plate.draw(settings, space, veils[0].color, glow * 0.9f, framebuffer)
        gl.enable(Gl.BLEND)
        gl.blendFunc(Gl.ONE, Gl.ONE_MINUS_SRC_ALPHA)
        // Do fundo para a frente.
        for (k in VEILS - 1 downTo 0) {
            if (veils[k].amount > 0.01f) drawSheet(k, settings)
            drawGrains(k, settings)
        }
        gl.disable(Gl.BLEND)
    }

    private fun follow(frame: SoundFrame, settings: StageSettings, dt: Float) {
        val loud = frame.level > 0.01f
        val calm = if (settings.reduced) 0.35f else 1f
        if (!seeded) {
            // Cada música tem as dobras dela, e o cordão já nasce nelas: mudar depois seria um salto.
            seeded = true
            stir = ((frame.score?.song?.id?.hashCode() ?: (frame.leadMidi * 64).roundToInt()) * 0x9E3779B1.toInt() ushr 20) * 0.02f
        }
        energy += ((if (loud) 1f else 0f) - energy) * (1f - exp(-dt / if (loud) 0.18f else 0.9f))
        quiet = if (loud || settings.touchForce > 0f) 0f else quiet + dt
        hearNotes(frame, settings, dt)
        chooseTones(frame, settings)
        stretch(frame, dt)
        dress(frame, dt)

        val harsh = if (frame.chord != null) frame.tension else clash()
        tension += (harsh - tension) * (1f - exp(-dt / 0.35f))
        if (beats >= 0 && frame.beatCount != beats && loud) gust = min(1.3f, gust + 0.7f + 0.3f * frame.beat)
        beats = frame.beatCount
        if (sections >= 0 && frame.sectionCount != sections && frame.section == SectionKind.DROP) {
            gust = 2f
            swell = 1f
        }
        sections = frame.sectionCount
        gust *= exp(-dt / 0.28f)
        swell *= exp(-dt / 1.3f)
        lift += (frame.build - lift) * (1f - exp(-dt / if (frame.build > lift) 0.5f else 0.12f))
        val heard = frame.level.pow(0.5f)
        // O tempo do véu só anda com som. A tensão e as batidas o apressam.
        stir += dt * energy * calm * (0.10f + 0.95f * tension + 0.55f * gust + 0.5f * lift) * min(1f, heard * 2f)
        // Os grãos caem enquanto existe algum no ar.
        val falling = head > 0f && tail < 1f
        if (falling) fall = (fall + dt * 0.36f) % 64f
        if (loud) {
            head = min(1f, head + dt * 1.5f)
            tail = max(0f, tail - dt * 3f)
            pile = min(1f, pile + dt * 0.12f)
        } else if (head > 0f) {
            tail += dt * 0.85f
            if (tail >= 1f) {
                tail = 1f
                head = 0f
            }
        } else {
            tail = 0f
        }
        glow = guard.limit(energy * (0.30f + 0.45f * heard + 0.25f * frame.beat * min(1f, frame.bass * 2f)), dt, settings.reduced)
        for ((k, v) in veils.withIndex()) {
            // Cada véu balança como um pano: a batida empurra, a mola traz de volta.
            val push = gust * (if (k % 2 == 0) 1f else -0.8f) * calm
            v.swaySpeed += (push * 5.5f - v.sway * 34f - v.swaySpeed * 4.2f) * dt
            v.sway += v.swaySpeed * dt
        }
    }

    /** Cada nota acende o trecho do véu na altura dela: grave à esquerda, agudo à direita. */
    private fun hearNotes(frame: SoundFrame, settings: StageSettings, dt: Float) {
        for (c in 0 until 12) classes[c] *= exp(-dt / 0.25f)
        for (r in 0 until RAYS) rays[r * 4 + 1] *= exp(-dt / 0.30f)
        for (i in 0 until frame.voiceCount) {
            val v = frame.voices[i]
            if (v.noise > 0.5f || v.role == Role.DRUMS || v.level < 0.02f) continue
            val midi = Pitch.hzToMidi(v.hz)
            val c = midi.roundToInt().mod(12)
            classes[c] = max(classes[c], v.level)
            var slot = -1
            for (r in 0 until RAYS) if (rayIds[r] == v.id && rays[r * 4 + 1] > 0f) slot = r
            if (slot < 0) {
                slot = 0
                for (r in 1 until RAYS) if (rays[r * 4 + 1] < rays[slot * 4 + 1]) slot = r
                if (rays[slot * 4 + 1] > v.level) continue
            }
            rayIds[slot] = v.id
            val solo = if (v.role == Role.MELODY || v.role == Role.COUNTER) 1f else 0.5f
            rays[slot * 4] = ((midi - 64.0) / 24.0).toFloat().coerceIn(-1.2f, 1.2f)
            rays[slot * 4 + 1] = max(rays[slot * 4 + 1], v.level * solo)
            rays[slot * 4 + 2] = 0.09f + 0.12f * ((76.0 - midi) / 40.0).toFloat().coerceIn(0f, 1f)
            val color = settings.theme.note(midi)
            rayTints[slot * 4] = color.r
            rayTints[slot * 4 + 1] = color.g
            rayTints[slot * 4 + 2] = color.b
        }
    }

    /** As notas dos véus: as do acorde da partitura ou, sem ele, as mais fortes que se ouvem. */
    private fun chooseTones(frame: SoundFrame, settings: StageSettings) {
        tones.fill(-1)
        val now = frame.chord
        if (now != null) {
            if (now !== chord || frame.transpose != transpose) {
                chord = now
                transpose = frame.transpose
                val intervals = now.quality.intervals
                for (k in 0 until min(VEILS, intervals.size)) aim(k, (now.root + intervals[k] + frame.transpose).mod(12), settings)
                for (k in intervals.size until VEILS) veils[k].wanted = 0f
            }
            for (k in 0 until min(VEILS, now.quality.intervals.size)) veils[k].wanted = 1f
            return
        }
        chord = null
        // Em pausa o acorde some, e os véus continuam os mesmos: a areia deles só termina de cair.
        if (frame.level < 0.01f || frame.voiceCount == 0 || frame.score != null && !frame.phase.sounds) return
        for (k in 0 until VEILS) {
            var best = -1
            for (c in 0 until 12) if (classes[c] > 0.05f && c !in tones && (best < 0 || classes[c] > classes[best])) best = c
            tones[k] = best
        }
        // Quem já tem uma das notas fica com ela: trocar de véu a cada nota seria um pisca-pisca.
        for (v in veils) {
            val at = tones.indexOf(v.pitch)
            if (v.pitch >= 0 && at >= 0) tones[at] = -1 else v.wanted = 0f
        }
        for (k in 0 until VEILS) if (veils[k].wanted == 0f) {
            val next = tones.firstOrNull { it >= 0 } ?: continue
            tones[tones.indexOf(next)] = -1
            aim(k, next, settings)
            veils[k].wanted = 1f
        }
    }

    private fun stretch(frame: SoundFrame, dt: Float) {
        val top = max(0.2f, frame.bands.max())
        for (b in tall.indices) {
            var sum = 0f
            for (d in -3..3) sum += frame.bands[(b + d).coerceIn(0, tall.size - 1)] * SMOOTH[abs(d)]
            val wanted = if (frame.level > 0.01f) (sum / top).pow(1.3f) else 0f
            tall[b] += (wanted - tall[b]) * (1f - exp(-dt / if (wanted > tall[b]) 0.07f else 0.45f))
        }
    }

    private fun aim(k: Int, pitch: Int, settings: StageSettings) {
        val v = veils[k]
        if (v.pitch == pitch && v.front >= 1f) return
        v.before = if (v.pitch < 0 || v.amount < 0.05f) settings.theme.note(60.0 + pitch) else v.color
        v.color = settings.theme.note(60.0 + pitch)
        v.pitch = pitch
        v.front = 0f
        v.from = -0.7f + 0.47f * k
    }

    private fun dress(frame: SoundFrame, dt: Float) {
        for (v in veils) {
            v.front = min(1f, v.front + dt / 0.7f)
            v.amount += (v.wanted - v.amount) * (1f - exp(-dt / 0.4f))
            val sounding = if (v.pitch >= 0) classes[v.pitch] else 0f
            v.light += (0.42f + 0.58f * sounding.pow(0.6f) - v.light) * (1f - exp(-dt / 0.10f))
        }
    }

    /** Sem acorde escrito, a tensão sai dos intervalos que se ouvem: segundas e trítonos brigam, quintas e terças não. */
    private fun clash(): Float {
        var worst = 0f
        for (a in 0 until 12) for (d in 1..6) {
            val b = (a + d) % 12
            worst = max(worst, min(classes[a], classes[b]) * ROUGHNESS[d])
        }
        return min(1f, worst * 2.2f)
    }

    private fun setFolds(p: GlProgram, k: Int, s: StageSettings) {
        val v = veils[k]
        // Os véus ficam um atrás do outro, e o chão de cada um aparece por cima do véu da frente.
        val room = (space.bottom - space.top) / space.unit
        val floor = space.y(space.top) + room * (0.90f - 0.21f * k - 0.04f * lift)
        val rise = min(room * 0.60f, 1.5f) * (1f - 0.06f * k) * (1f + 0.25f * lift + 0.55f * swell)
        p.set("uSize", width.toFloat(), height.toFloat())
        p.set("uStage", space.centerX, space.centerY, space.unit)
        p.set("uVeil", k)
        // A folha passa das beiras da tela na medida em que as dobras a puxam para dentro.
        val seenLeft = space.x(0f)
        val seenRight = space.x(width.toFloat())
        val left = seenLeft - outside(seenLeft)
        val right = seenRight + outside(seenRight)
        p.set("uEdges", rise, floor, right, left)
        p.set("uSpan", (seenLeft + seenRight - left - right) / (right - left), (seenRight - seenLeft) / (right - left))
        p.set4("uTall", tall.size / 4, tall)
        p.set("uStir", stir)
        val fold = 0.135f + 0.17f * tension * (if (s.reduced) 0.5f else 1f) + 0.05f * lift
        p.set("uFold", fold, tension, v.sway, pleat(fold, tension))
        p.set("uFall", fall)
        p.set("uCut", head, tail)
        p.set("uBefore", v.before)
        p.set("uTint", v.color)
        p.set("uFront", v.front * 3.2f, v.from)
        p.set("uLight", v.light)
        p.set("uAmount", v.amount)
        p.set("uEnergy", energy)
        p.set("uDark", if (s.theme.isDark) 1f else 0f)
        p.set4("uRays", RAYS, rays)
        p.set4("uRayTints", RAYS, rayTints)
        p.set("uCoveredCount", space.coveredCount)
        p.set4("uCovered", StageSettings.COVERS, space.covered)
        // O véu só acaba do lado em que o palco acaba antes da tela, como no painel do telefone deitado.
        val leftEnd = if (space.left > 1f) space.x(space.left) else -99f
        val rightEnd = if (space.right < width - 1f) space.x(space.right) else 99f
        p.set("uEnds", leftEnd, rightEnd)
        p.set("uTouch", space.x(s.touchX), space.y(s.touchY), s.touchForce)
    }

    /** Quanto a folha passa da beira. A distância encolhe os véus de trás para o meio, e a falta cresce em uma tela larga. */
    private fun outside(edge: Float) = OUTSIDE + 0.45f * max(0f, abs(edge) - 1f)

    private fun drawSheet(k: Int, s: StageSettings) {
        sheet.use()
        setFolds(sheet, k, s)
        gl.bindVertexArray(sheetArray)
        gl.drawElements(Gl.TRIANGLES, sheetCount, Gl.UNSIGNED_INT, 0)
        gl.bindVertexArray(0)
    }

    private fun drawGrains(k: Int, s: StageSettings) {
        grains.use()
        setFolds(grains, k, s)
        grains.set("uGrain", s.density * if (s.theme.isDark) 0.36f else 0.32f)
        grains.set("uResting", s.theme.grainRestingColor)
        grains.set("uPile", pile)
        grains.set("uShadow", 0f)
        gl.bindVertexArray(grainArray)
        gl.drawArrays(Gl.POINTS, if (veils[k].amount > 0.01f) (GRAINS * max(0.3f, s.quality)).toInt() else SETTLED)
        gl.bindVertexArray(0)
    }

    override fun destroy() {
        sheet.delete()
        grains.delete()
        plate.delete()
        screen.delete()
        gl.deleteBuffer(sheetIndex)
        gl.deleteVertexArray(sheetArray)
        gl.deleteVertexArray(grainArray)
    }

    internal companion object {
        /**
         * Até onde a dobra [fold] pode puxar a folha de lado. Mais que isso ela viraria de costas, e a parte virada aparece na tela como um
         * triângulo duro. A dobra que sobra continua para a frente e para trás, no balanço da barra e na luz.
         */
        fun pleat(fold: Float, tension: Float) = min(fold, 0.88f / steepest(tension))

        /** O máximo que a soma das três ondas de `sheetAt` muda de lado por unidade de folha. */
        fun steepest(tension: Float) = 0.95f * 2.6f + 0.62f * 5.9f + 0.34f * tension * 0.7f * 12.5f

        const val VEILS = 4
        const val RAYS = 8
        const val ACROSS = 256
        const val DOWN = 14
        const val GRAINS = 75_000

        /** Quantos deles formam o cordão no chão: são os primeiros, e o shader conta com este número. */
        const val SETTLED = 7_500

        /** Folga para a dobra mais larga, no véu do fundo: menos que isso, com muita tensão, o véu acaba dentro da tela. */
        const val OUTSIDE = 1.2f
        val SMOOTH = floatArrayOf(0.24f, 0.19f, 0.12f, 0.07f)

        /** Aspereza de cada intervalo, em semitons. */
        val ROUGHNESS = floatArrayOf(0f, 1f, 0.45f, 0.05f, 0f, 0f, 0.75f)

        const val FOLDS = """
uniform vec2 uSize;
uniform vec3 uStage;
uniform int uVeil;
uniform vec4 uEdges;   // altura, chão, beira direita, beira esquerda
uniform vec2 uSpan;    // meio e metade do trecho da folha que fica à vista
uniform vec4 uTall[18];
uniform float uStir, uFall, uLight, uAmount, uEnergy;
uniform vec4 uFold;    // tamanho da dobra, tensão, balanço, e quanto ela pode puxar a folha de lado
uniform vec2 uCut;     // até onde a areia já caiu, e de onde ela parou de sair
uniform vec3 uBefore, uTint;
uniform vec2 uFront;
uniform vec4 uRays[8];
uniform vec4 uRayTints[8];
uniform vec3 uTouch;

float tallAt(float along) {
  float k = clamp((along - uSpan.x) / uSpan.y * 0.5 + 0.5, 0.0, 1.0) * 70.99;
  int i = int(k);
  return mix(uTall[i >> 2][i & 3], uTall[(i + 1) >> 2][(i + 1) & 3], smoothstep(0.0, 1.0, k - float(i)));
}
// O ponto da folha em `along` (de -1 a 1) e `up` (0 no chão, 1 no alto), já na tela. Devolve também o quanto ele está de frente para a
// luz e quanta areia se junta ali: onde a folha vira de lado, a mesma areia cabe em menos tela.
vec3 sheetAt(float along, float up, out vec2 facing) {
  float k = float(uVeil);
  float s = mix(uEdges.w, uEdges.z, along * 0.5 + 0.5);
  float hang = mix(1.0, 0.55, up);  // presa no alto, solta embaixo
  float size = uFold.x * hang, side = uFold.w * hang;
  float a = s * 2.6 + k * 2.1 + uStir * (1.0 + 0.2 * k);
  float b = s * 5.9 - uStir * 1.5 + k * 4.0 + up * 0.8;
  float c = s * 12.5 + uStir * 2.6 + k + up * 1.6;
  float fine = 0.34 * uFold.y;
  float push = uFold.z * 0.10 * sin(s * 1.7 + k * 1.3 + up * 2.0) * hang;
  float x = s + side * (0.95 * sin(a + 1.2) + 0.62 * sin(b + 0.7) + fine * 0.7 * sin(c)) + push;
  float z = size * 1.5 * (sin(a) + 0.55 * sin(b) + fine * sin(c + 1.0)) + k * 0.34;
  float dx = 1.0 + side * (0.95 * 2.6 * cos(a + 1.2) + 0.62 * 5.9 * cos(b + 0.7) + fine * 0.7 * 12.5 * cos(c));
  float dz = size * 1.5 * (2.6 * cos(a) + 0.55 * 5.9 * cos(b) + fine * 12.5 * cos(c + 1.0));
  vec2 n = vec2(-dz, dx) / max(length(vec2(dx, dz)), 1e-3);
  n *= n.y < 0.0 ? -1.0 : 1.0;
  facing = vec2(clamp(0.42 + 0.62 * dot(n, normalize(vec2(0.85, 0.5))), 0.0, 1.0), clamp(1.0 / max(abs(dx), 0.22), 0.6, 3.2));
  float near = 1.0 / (1.0 + k * 0.34 * 0.22);
  float y = uEdges.y - up * uEdges.x * (0.30 + 0.70 * tallAt(along)) - (z - k * 0.34) * 0.36;
  vec2 at = vec2(x * near, y);
  // O dedo abre a cortina: a folha estica no meio da abertura, e a mesma areia fica rala ali.
  float aside = at.x - uTouch.x, bend = sqrt(aside * aside + 0.0006);
  float part = exp(-aside * aside / 0.0484) * uTouch.z * smoothstep(-0.6, 0.1, at.y - uTouch.y + 0.3) * 0.16;
  at.x += aside / bend * part;
  facing.y /= 1.0 + part * 0.0006 / (bend * bend * bend);
  return vec3(at, z);
}
// A cor nova corre pela folha a partir do ponto em que o acorde mudou.
vec3 tintAt(float along) {
  float seen = (along - uSpan.x) / uSpan.y * 0.645;
  float reached = smoothstep(0.0, 0.35, uFront.x - abs(seen - uFront.y));
  return mix(uBefore, uTint, reached);
}
// Notas acesas perto daqui: cor e força.
vec4 raysAt(float along, float up) {
  vec4 sum = vec4(0.0);
  for (int i = 0; i < 8; ++i) {
    float d = ((along - uSpan.x) / uSpan.y - uRays[i].x) / max(uRays[i].z, 0.01);
    float w = uRays[i].y * exp(-d * d) * (1.0 - 0.55 * up);
    sum += vec4(uRayTints[i].rgb * w, w);
  }
  return sum;
}
vec4 onScreen(vec2 at) {
  vec2 px = uStage.xy + at * uStage.z;
  return vec4(px.x / uSize.x * 2.0 - 1.0, 1.0 - px.y / uSize.y * 2.0, 0.0, 1.0);
}
"""

        /** Quanto do véu se vê em `at`: ele se desfaz a `high` do texto de cima; do painel, embaixo, o chão pode chegar perto. */
        const val CLEAR = """
uniform int uCoveredCount;
uniform vec4 uCovered[${StageSettings.COVERS}];
uniform vec2 uEnds;
float clearAt(vec2 at, float high) {
  float room = smoothstep(0.0, 0.34, min(at.x - uEnds.x, uEnds.y - at.x));
  for (int n = 0; n < uCoveredCount; ++n) {
    vec2 d = at - (uCovered[n].xy + uCovered[n].zw) * 0.5, q = abs(d) - (uCovered[n].zw - uCovered[n].xy) * 0.5;
    room = min(room, smoothstep(0.0, 1.0, max(q.x / 0.34, q.y / (d.y > 0.0 ? high : 0.05))));
  }
  return room;
}
"""

        const val SHEET_VERTEX = """
out vec2 vPlace;
out float vAlong, vUp;
out vec2 vFacing;
out vec3 vTint;
out float vLit;
void main() {
  int column = gl_VertexID % 257, row = gl_VertexID / 257;
  vAlong = float(column) / 256.0 * 2.0 - 1.0;
  vUp = float(row) / 14.0;
  vec3 at = sheetAt(vAlong, vUp, vFacing);
  vec4 ray = raysAt(vAlong, vUp);
  vTint = mix(tintAt(vAlong), ray.rgb / max(ray.a, 1e-4), clamp(ray.a * 1.3, 0.0, 0.85));
  vLit = uLight + ray.a * 0.9;
  vPlace = at.xy;
  gl_Position = onScreen(at.xy);
}
"""

        /** O pó mais fino, que o olho não separa em grãos: riscos verticais, claros junto do chão. */
        const val SHEET_FRAGMENT = """
in float vAlong, vUp;
in vec2 vFacing, vPlace;
in vec3 vTint;
in float vLit;
out vec4 oColor;
uniform float uStir, uFall, uAmount, uEnergy, uDark;
uniform vec2 uCut;
uniform vec4 uEdges;
uniform int uVeil;
void main() {
  float down = 1.0 - vUp;
  float body = smoothstep(uCut.y - 0.10, uCut.y + 0.12, down) * (1.0 - smoothstep(uCut.x - 0.12, uCut.x, down * 0.999));
  float s = vAlong * (uEdges.z - uEdges.w) * 0.5;
  float seed = float(uVeil) * 17.0;
  float streak = 0.45 * noise2(vec2(s * 26.0 + seed, vUp * 0.7 + uFall * 0.9));
  streak += 0.35 * noise2(vec2(s * 84.0 + seed, vUp * 1.3 + uFall * 2.0));
  streak += 0.30 * noise2(vec2(s * 210.0 - seed, vUp * 2.0 + uFall * 3.0));
  float shape = exp(-vUp * 2.4) * smoothstep(0.0, 0.012, vUp) * (1.0 - smoothstep(0.55, 1.0, vUp));
  float light = body * shape * uAmount * uEnergy * (0.35 + 0.65 * vLit) * vFacing.y * (0.35 + 1.5 * streak * streak);
  light *= clearAt(vPlace, 0.46);
  if (uDark > 0.5) {
    float a = clamp(light * 0.95, 0.0, 0.93);
    oColor = vec4(toScreen(vTint * mix(0.16, 0.95, vFacing.x) * (0.5 + 0.5 * vLit), gl_FragCoord.xy) * a, a);
  } else {
    float a = clamp(light * 0.95, 0.0, 0.90);
    oColor = vec4(toScreen(vTint * mix(0.45, 1.25, vFacing.x), gl_FragCoord.xy) * a, a);
  }
}
"""

        const val GRAIN_VERTEX = """
uniform vec3 uResting;
uniform float uGrain, uDark, uPile;
out vec3 vColor;
out float vAlpha;
void hide() { gl_Position = vec4(3.0); gl_PointSize = 1.0; vColor = vec3(0.0); vAlpha = 0.0; vShape = vec4(0.0, 1.0, 1.0, 0.0); }
void main() {
  uint s = pcg(uint(gl_VertexID) * 9781u + uint(uVeil) * 7717u);
  float along = rand(s) * 2.0 - 1.0, start = rand(s), haste = rand(s), r1 = rand(s), r2 = rand(s), r3 = rand(s), r4 = rand(s), r5 = rand(s);
  vec2 facing;
  if (gl_VertexID < $SETTLED) {
    // A areia que já caiu fica no chão, em um cordão baixo embaixo do véu, e continua ali quando ele se desfaz.
    if (r3 > uPile) { hide(); return; }
    vec3 at = sheetAt(along, 0.0, facing);
    if (haste > clearAt(at.xy, 0.14)) { hide(); return; }
    float off = (r1 + r2 + start - 1.5);
    vec2 px = uStage.xy + (at.xy + vec2(off * 0.02, 0.006 + off * off * sign(off) * 0.045)) * uStage.z;
    float size = uGrain * mix(0.85, 1.7, haste * haste);
    vec3 tint = mix(uResting, tintAt(along), uEnergy * uAmount * 0.75);
    vColor = tint * mix(0.45, 1.0, start) * (uDark > 0.5 ? 0.85 : 1.0);
    vAlpha = 1.0;
    putGrain(px, uSize, size, uDark > 0.5 ? mix(1.0, 1.4, r2) : mix(1.8, 4.0, r2), haste * 6.2831853, r2 * 6.2831853);
    return;
  }
  if (r5 > uAmount) { hide(); return; }
  // Cada grão cai sempre pelo mesmo fio, e o ritmo da queda é o da gravidade: devagar no alto, depressa embaixo.
  float turn = start + uFall * mix(0.75, 1.25, haste);
  float t = fract(turn);
  uint again = pcg(uint(gl_VertexID) + uint(floor(turn)) * 65537u);
  float down = t * (0.45 + 0.55 * t);
  if (down < uCut.y || down > uCut.x) { hide(); return; }
  float up = 1.0 - down;
  along = clamp(along + (rand(again) - 0.5) * 0.021, -1.0, 1.0);
  vec3 at = sheetAt(along, up, facing);
  at.x += (r1 - 0.5) * 0.016 * (0.4 + down);
  if (r4 > clearAt(at.xy, 0.46)) { hide(); return; }
  vec4 ray = raysAt(along, up);
  float seed = float(uVeil) * 17.0;
  float s0 = along * (uEdges.z - uEdges.w) * 0.5;
  // Raios: faixas em que a areia sai mais grossa, sempre no mesmo lugar da folha.
  float band = noise2(vec2(s0 * 26.0 + seed, uStir * 0.6)) * 0.6 + noise2(vec2(s0 * 84.0 + seed, 3.0)) * 0.5;
  float bright = (uLight + ray.a) * mix(0.30, 1.0, smoothstep(0.30, 0.85, band)) * mix(0.10, 1.0, exp(-up * 2.2));
  if (r2 > 0.05 + bright) { hide(); return; }
  vec3 tint = mix(tintAt(along), ray.rgb / max(ray.a, 1e-4), clamp(ray.a * 1.3, 0.0, 0.85));
  float size = uGrain * mix(0.60, 1.45, r3 * r3) * (1.0 + 0.25 * ray.a) / (1.0 + at.z * 0.18);
  vec2 px = uStage.xy + at.xy * uStage.z;
  vColor = tint * mix(0.42, 1.12, facing.x) * mix(0.62, 1.15, r4) * (0.55 + 0.6 * bright);
  if (uDark < 0.5) vColor = tint * mix(0.45, 1.0, facing.x) * mix(0.55, 1.05, r4);
  vAlpha = smoothstep(0.0, 0.06, down) * (uDark > 0.5 ? 0.95 : 0.90);
  // Quem cai depressa risca: o grão se alonga para baixo. A limalha cai em pé, como agulha.
  float stretch = uDark > 0.5 ? 1.0 + 1.6 * down : 2.4 + 2.6 * down;
  putGrain(px, uSize, size, stretch, 1.5707963 + (r1 - 0.5) * 0.12, r2 * 6.2831853);
}
"""
    }
}
