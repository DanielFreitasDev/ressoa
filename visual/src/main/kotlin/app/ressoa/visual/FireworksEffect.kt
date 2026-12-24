package app.ressoa.visual

import app.ressoa.engine.SongScore
import app.ressoa.engine.SoundShape
import app.ressoa.theory.Pitch
import app.ressoa.theory.Role
import app.ressoa.theory.SectionKind
import app.ressoa.theory.Song
import app.ressoa.visual.gl.FullScreen
import app.ressoa.visual.gl.Gl
import app.ressoa.visual.gl.GlPlate
import app.ressoa.visual.gl.GlProgram
import app.ressoa.visual.gl.Glsl
import app.ressoa.visual.gl.GrainArt
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.ceil
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Fogos: cada nota é um punhado de areia que sobe do monte, abre na cor dela e cai de volta.
 *
 * Com partitura, o punhado sai antes e abre exatamente quando a nota soa; sem ela, abre na hora em que a nota chega. Cada grão tem o
 * caminho inteiro em uma conta só (arrancada, freio do ar e queda), então nada precisa ser guardado na placa de vídeo. O que cai
 * engrossa o monte, e o bumbo o sacode por baixo.
 */
class FireworksEffect : GlEffect {
    private class Burst {
        var kind = Kind.NONE

        /** Segundos desde a abertura; negativo é quanto falta para ela. */
        var age = 0f
        var flight = 0f

        /** Número da nota na partitura enquanto ela não soa; -1 quando já abriu ou veio de fora dela. */
        var note = -1

        /** Quanto da subida já foi feito quando a música parou, ou 1. */
        var stop = 1f
        var x = 0f
        var y = 0f
        var fromX = 0f
        var fromY = 0f
        var reach = 0f
        var drag = 1f
        var fall = 0f
        var life = 0f
        var hold = 0f
        var depth = 0f
        var seed = 0f
        var grains = 0
        var stars = 0
        var tinted = 1f
        var tint = LinearColor(1f, 1f, 1f)
        val shape = FloatArray(4)
    }

    private enum class Kind { NONE, SHELL, MINE, PUFF }

    /** Uma flor da figura de um compasso do drop: onde começa, quanto anda no compasso, as alturas que usa e o tamanho. */
    private class Spot(val x: Float, val along: Float, val low: Float, val span: Float, val size: Float)

    override val id = EffectId.FIREWORKS

    private lateinit var gl: Gl
    private lateinit var screen: FullScreen
    private lateinit var plate: GlPlate
    private lateinit var shells: GlProgram
    private lateinit var heap: GlProgram
    private lateinit var loose: GlProgram
    private lateinit var glow: GlProgram
    private var empty = 0
    private var width = 0
    private var height = 0

    private val space = StageSpace()
    private val bursts = Array(BURSTS) { Burst() }
    private val seen = IntArray(64)
    private var seenAt = 0
    private val scratch = SoundVoice()
    private var forms = FloatArray(0)
    private var score: SongScore? = null
    private var cursor = 0
    private var tick = 0.0
    private var lowest = 60
    private var highest = 72
    private var beats = -1
    private var sections = -1
    private var luck = 7
    private var spacing = 0f
    private var toneClock = 0f

    /** Quanto o céu está cheio, de 0 a 1: com muitas notas, cada flor é menor e a cinza dela some antes. */
    private var busy = 0f

    /** O monte de areia: altura e cor em cada coluna, da esquerda para a direita. */
    private val dune = FloatArray(COLUMNS)
    private val stain = FloatArray(STAINS * 4)
    private var left = -1f
    private var right = 1f
    private var floor = 1f
    private var ceiling = -1f
    private var scale = 1f

    /** Os dois últimos chacoalhões do monte: idade e força. Dois, para o novo não derrubar no ar os grãos do anterior. */
    private val kicks = floatArrayOf(9f, 0f, 9f, 0f)
    private var turn = 0

    /** Areia que a subida mantém no ar, e o estouro dela no drop. */
    private var veil = 0f
    private var blastAge = 9f
    private var clock = 0f
    private var blast = 0f

    private val guard = FlashGuard()
    private var light = 0f
    private var energy = 0f
    private var quiet = 0f
    private var settling = 0f
    private var tremble = 0f
    private var tint = LinearColor(1f, 1f, 1f)
    private var tinted = false
    private var fresh = true

    override val resting: Boolean get() = !fresh && quiet > 1.5f && settling <= 0f

    override fun create(gl: Gl) {
        this.gl = gl
        screen = FullScreen(gl)
        plate = GlPlate(gl, screen)
        shells = GlProgram.draw(gl, Glsl.RANDOM + GrainArt.PUT + HEAP + SHELL_VERTEX, Glsl.OUTPUT + GrainArt.FRAGMENT)
        loose = GlProgram.draw(gl, Glsl.RANDOM + GrainArt.PUT + HEAP + LOOSE_VERTEX, Glsl.OUTPUT + GrainArt.FRAGMENT)
        heap = GlProgram.draw(gl, HEAP + HEAP_VERTEX, Glsl.RANDOM + Glsl.OUTPUT + HEAP_FRAGMENT)
        glow = GlProgram.draw(gl, GLOW_VERTEX, GLOW_FRAGMENT)
        empty = gl.genVertexArray()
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
        measure(settings)
        if (fresh) {
            for (i in 0 until COLUMNS) dune[i] = shapeOf(i)
            fresh = false
        }
        follow(frame, settings, dt)
        if (frame.score != null) followScore(frame, settings) else followVoices(frame, settings, dt)
        age(frame, settings, dt)
        pile(settings, dt)

        plate.draw(settings, space, tint, energy * 0.35f, framebuffer)
        gl.enable(Gl.BLEND)
        gl.bindVertexArray(empty)
        drawGlow(settings)
        gl.blendFunc(Gl.ONE, Gl.ONE_MINUS_SRC_ALPHA)
        if (settings.quality > 0.45f) drawShells(settings, shadow = true)
        drawHeap(settings)
        drawLoose(settings)
        drawShells(settings, shadow = false)
        gl.bindVertexArray(0)
        gl.disable(Gl.BLEND)
    }

    // ---- palco ----

    private fun measure(settings: StageSettings) {
        left = space.x(space.left)
        right = space.x(space.right)
        if (space.left <= 2f) left = space.x(0f)
        if (space.right >= width - 2f) right = space.x(width.toFloat())
        ceiling = space.y(space.top)
        // Embaixo há controles ou o fim da tela: o monte se apoia no fim da área livre.
        floor = space.y(space.bottom) - if (space.bottom < height - 2f) 0.02f else 0f
        scale = ((floor - ceiling) / 1.86f).coerceIn(0.8f, 1.45f)
    }

    private fun shapeOf(i: Int): Float {
        val t = i / (COLUMNS - 1f)
        val wave = sin(t * 5.1f + 0.6f) * 0.32f + sin(t * 13f) * 0.13f + sin(t * 29f + 2f) * 0.05f
        return BASE * scale * (0.80f + wave) * taper(t)
    }

    /** Do lado em que há controles, o monte acaba antes deles em vez de ser cortado. */
    private fun taper(t: Float): Float {
        var k = 1f
        if (space.left > 2f) k = min(k, smooth(t / 0.22f))
        if (space.right < width - 2f) k = min(k, smooth((1f - t) / 0.22f))
        return k
    }

    private fun smooth(t: Float): Float {
        val x = t.coerceIn(0f, 1f)
        return x * x * (3f - 2f * x)
    }

    private fun groundAt(x: Float): Float {
        val i = ((x - left) / (right - left) * (COLUMNS - 1)).toInt().coerceIn(0, COLUMNS - 1)
        return floor - dune[i]
    }

    // ---- som ----

    private fun follow(frame: SoundFrame, settings: StageSettings, dt: Float) {
        val loud = frame.isHeard
        energy += ((if (loud) 1f else 0f) - energy) * (1f - exp(-dt / if (loud) 0.18f else 0.9f))
        quiet = if (loud || settings.touchForce > 0f) 0f else quiet + dt
        tremble += ((if (loud) frame.bass else 0f) - tremble) * (1f - exp(-dt / 0.06f))
        if (loud) {
            val wanted = settings.theme.note(frame.leadMidi)
            tint = if (tinted) tint.mix(wanted, 1f - exp(-dt / 0.15f)) else wanted
            tinted = true
        }
        kicks[0] += dt
        kicks[2] += dt
        blastAge += dt
        // Uma volta inteira das duas ondas do véu: o relógio recomeça sem salto.
        clock = (clock + dt) % (40f * PI.toFloat())
        val dropping = loud && frame.section == SectionKind.DROP
        if (beats >= 0 && frame.beatCount != beats) {
            shake((0.35f + 0.65f * frame.beat) * if (dropping) 1.7f else 1f, settings)
            if (dropping) fountains(frame, settings)
        }
        beats = frame.beatCount

        val lift = if (settings.reduced) 0f else frame.build
        veil += (lift - veil) * (1f - exp(-dt / 0.12f))
        if (sections >= 0 && frame.sectionCount != sections && frame.section == SectionKind.DROP) drop(settings)
        sections = frame.sectionCount
    }

    private fun shake(force: Float, settings: StageSettings) {
        turn = 1 - turn
        kicks[turn * 2] = 0f
        kicks[turn * 2 + 1] = force * if (settings.reduced) 0.35f else 1f
    }

    /** No drop, o que a subida ergueu estoura, e a areia salta do monte inteiro. */
    private fun drop(settings: StageSettings) {
        blast = max(veil, 0.5f) * if (settings.reduced) 0.3f else 1f
        blastAge = 0f
        veil = 0f
        if (settings.reduced) return
        for (i in 0 until 5) {
            val b = take() ?: return
            val x = left + (right - left) * (i + 0.5f) / 5f
            start(b, Kind.MINE, x, groundAt(x) + 0.02f, 0.9f - 0.12f * abs(i - 2), 40, settings)
            b.tinted = 0.35f
            b.tint = tint
        }
    }

    /** No drop, cada bumbo lança a areia do monte bem alto, dos dois lados: uma batida perto do meio, a outra perto das pontas. */
    private fun fountains(frame: SoundFrame, settings: StageSettings) {
        if (settings.reduced) return
        val out = if (frame.beatCount % 2 == 0) 0.30f else 0.78f
        for (side in -1..1 step 2) {
            val b = take() ?: return
            val x = (left + right) / 2f + side * out * (right - left) / 2f
            start(b, Kind.MINE, x, groundAt(x) + 0.02f, (0.72f + 0.38f * frame.beat) * scale, 30, settings)
            b.tinted = 0.30f
            b.tint = tint
        }
    }

    /** O lugar mais livre perto de [x]: uma flor em cima da outra não deixa contar as notas. */
    private fun clear(b: Burst, x: Float, y: Float, reach: Float): Float {
        // Do lado dos controles, a flor inteira cabe na área livre; na beira da tela ela pode passar um pouco.
        val from = left + reach * if (space.left > 2f) 1f else 0.4f
        val to = max(from, right - reach * if (space.right < width - 2f) 1f else 0.4f)
        var best = x.coerceIn(from, to)
        var least = Float.MAX_VALUE
        for (step in STEPS) {
            val spot = (x + step * (right - left)).coerceIn(from, to)
            var cost = 0.9f * abs(spot - x)
            for (other in bursts) {
                if (other === b || other.kind != Kind.SHELL || other.age > 0.9f) continue
                cost += max(0f, 1f - hypot(other.x - spot, other.y - y) / (0.85f * (reach + other.reach)))
            }
            if (cost >= least) continue
            least = cost
            best = spot
        }
        return best
    }

    /** Acompanha a partitura: solta cada nota um pouco antes, para ela abrir na hora. */
    private fun followScore(frame: SoundFrame, settings: StageSettings) {
        val s = frame.score!!
        if (s !== score) {
            score = s
            readScore(s)
            cursor = s.firstFrom(frame.tick)
            tick = frame.tick
        }
        val perTick = if (frame.bpm > 0) 60.0 / frame.bpm / Song.PPQ else 0.0
        val running = frame.phase.sounds && perTick > 0
        val jump = (frame.tick - tick) * perTick
        if (jump < -0.02 || jump > 0.5) {
            // O usuário pulou para outro ponto: o que ainda subia não vai mais abrir.
            for (b in bursts) if (b.kind != Kind.NONE && b.note >= 0) abort(b)
            cursor = s.firstFrom(frame.tick)
        }
        tick = frame.tick
        for (b in bursts) {
            if (b.kind == Kind.NONE || b.note < 0) continue
            val muted = frame.mutedTracks ushr s.track[b.note] and 1 == 1
            if (!running || muted) {
                abort(b)
                continue
            }
            b.age = ((frame.tick - s.start[b.note]) * perTick).toFloat()
            if (b.age >= 0f) b.note = -1
        }
        if (!running) {
            cursor = s.firstFrom(frame.tick)
            return
        }
        val ahead = frame.tick + FLIGHT / perTick
        while (cursor < s.size && s.start[cursor] < ahead) {
            if (frame.mutedTracks ushr s.track[cursor] and 1 == 0) launch(s, cursor, frame, perTick, settings)
            cursor++
        }
    }

    private fun readScore(s: SongScore) {
        lowest = 127
        highest = 0
        for (n in s.melody) {
            lowest = min(lowest, s.pitch[n])
            highest = max(highest, s.pitch[n])
        }
        if (highest - lowest < 7) highest = lowest + 7
        forms = FloatArray(s.roles.size * 4)
        for (t in s.roles.indices) {
            scratch.hz = 220.0
            VoiceForms.describe(scratch, SoundShape.of(s.song.tracks[t].timbre))
            putShape(scratch, forms, t * 4)
        }
    }

    private fun putShape(v: SoundVoice, to: FloatArray, at: Int) {
        to[at] = v.sine
        to[at + 1] = v.triangle
        to[at + 2] = v.square
        to[at + 3] = v.saw
    }

    private fun launch(s: SongScore, n: Int, frame: SoundFrame, perTick: Double, settings: StageSettings) {
        val ahead = ((s.start[n] - frame.tick) * perTick).toFloat()
        val role = s.role(n)
        val force = s.velocity[n]
        if (role == Role.DRUMS) {
            drum(s.pitch[n], force, ahead, n, settings)
            return
        }
        if (role == Role.EFFECTS) return
        val midi = s.pitch[n] + frame.transpose
        val hold = ((s.end[n] - s.start[n]) * perTick).toFloat()
        val b = take() ?: return
        val height = ((s.pitch[n] - lowest) / (highest - lowest).toFloat()).coerceIn(0f, 1f)
        val at = s.sectionAt(s.start[n].toDouble())
        val dropping = !settings.reduced && at >= 0 && s.sectionKind(at) == SectionKind.DROP
        when (role) {
            Role.MELODY, Role.COUNTER -> if (dropping) {
                // No drop a frase toma o céu inteiro, e cada compasso tem a sua figura: par, flor única, leque e escada.
                val bars = s.start[n] / (Song.PPQ * 4.0)
                val figure = FIGURES[(bars.toInt() + if (role == Role.COUNTER) 2 else 0) % FIGURES.size]
                for ((i, spot) in figure.withIndex()) {
                    val one = (if (i == 0) b else take()) ?: break
                    val x = spot.x + spot.along * (bars % 1.0).toFloat()
                    note(one, x, skyAt(spot.low + spot.span * height), midi, force, hold, spot.size, settings)
                    if (i > 0) prepare(one, s, n, ahead)
                }
            } else {
                // A frase anda de um lado ao outro em dois compassos e volta: o céu guarda o desenho dela por um instante.
                val lap = (s.start[n] / (Song.PPQ * 8.0) % 2.0).toFloat()
                val across = if (lap < 1f) lap else 2f - lap
                val x = (across * 2f - 1f) * 0.74f * if (role == Role.COUNTER) -0.8f else 1f
                note(b, x, skyAt(height), midi, force, hold, 1f, settings)
            }
            Role.BASS, Role.SUB -> bass(b, midi, force, hold, settings)
            else -> {
                // Cada altura tem o seu lugar no fundo: o mesmo acorde acende sempre os mesmos pontos.
                val x = (Pitch.pitchClass(midi) * 7 % 12 / 11f * 2f - 1f) * 0.86f
                val y = skyAt(((midi - 48) / 36f).coerceIn(0f, 1f)) - 0.08f
                val size = (if (role == Role.ARPEGGIO) 0.46f else 0.62f) * if (dropping) 1.3f else 1f
                note(b, x, y, midi, force, hold, size, settings)
            }
        }
        prepare(b, s, n, ahead)
    }

    /** Liga o punhado à nota [n]: até ela soar, ele sobe. */
    private fun prepare(b: Burst, s: SongScore, n: Int, ahead: Float) {
        forms.copyInto(b.shape, 0, s.track[n] * 4, s.track[n] * 4 + 4)
        b.note = n
        b.age = -ahead
        b.flight = if (b.kind == Kind.MINE) 0f else ahead.coerceAtLeast(0.05f)
    }

    private fun skyAt(height: Float): Float {
        // Em uma tela alta, as notas graves também sobem: senão, metade do céu ficaria vazia.
        val room = floor - ceiling
        val low = floor - 0.62f * scale - 0.45f * max(0f, room - 2.2f)
        val high = ceiling + 0.22f * scale
        return low + (high - low) * height
    }

    private fun note(b: Burst, x: Float, y: Float, midi: Int, force: Float, hold: Float, size: Float, settings: StageSettings) {
        // Grave é grande e lento; agudo é pequeno e rápido. Nota curta abre menos: numa corrida, uma não cobre a outra.
        val low = (1f - (midi - 40) / 52f).coerceIn(0f, 1f)
        val room = (hold / 0.45f).coerceIn(if (size > 1f) 0.60f else 0.30f, 1f)
        val reach = (0.42f + 0.36f * low) * size * (0.72f + 0.38f * force) * sqrt(room) * scale * (1f - 0.28f * busy)
        val stars = (44 + 150 * reach / 0.5f).toInt()
        val high = y + 0.05f * signed()
        val at = clear(b, (left + right) / 2f + x * min(1.3f, (right - left) / 2f), high, reach)
        start(b, Kind.SHELL, at, high, reach, stars, settings)
        b.drag = 4.4f - 1.9f * low
        b.life = ((1.7f + 1.3f * low) * (0.72f + 0.28f * room) + min(hold, 2f) * 0.35f) * (1f - 0.35f * busy)
        b.hold = hold
        b.depth = 1f - min(size, WIDE)
        b.tint = settings.theme.note(midi.toDouble())
        b.fromX = b.x * 0.86f + 0.10f * signed()
        b.fromY = groundAt(b.fromX)
    }

    /** O baixo é uma boca de fogo no chão: abre para cima e larga, e não uma flor no céu. */
    private fun bass(b: Burst, midi: Int, force: Float, hold: Float, settings: StageSettings) {
        val side = Pitch.pitchClass(midi) * 7 % 12 / 11f * 2f - 1f
        val x = side * 0.70f * (right - left) / 2f + (left + right) / 2f
        start(b, Kind.MINE, x, groundAt(x) + 0.02f, (0.52f + 0.30f * force) * (hold / 0.5f).coerceIn(0.5f, 1f), 34, settings)
        b.hold = hold
        b.tint = settings.theme.note(midi.toDouble())
    }

    /** A bateria não tem altura, e por isso não tem cor: é areia que salta. O bumbo já sacode o monte em [shake]. */
    private fun drum(pitch: Int, force: Float, ahead: Float, note: Int, settings: StageSettings) {
        if (pitch in 35..36) return
        val b = take() ?: return
        val snare = pitch in 37..40
        val crash = pitch in CRASHES
        when {
            crash -> start(b, Kind.SHELL, 0.5f * signed(), skyAt(0.75f), 0.62f * force, 90, settings)
            snare -> {
                val x = (if (note % 2 == 0) -0.80f else 0.80f) * (right - left) / 2f + (right + left) / 2f
                start(b, Kind.MINE, x, groundAt(x) + 0.02f, 0.34f * force + 0.12f, 16, settings)
            }
            else -> {
                val x = left + (right - left) * random()
                start(b, Kind.PUFF, x, groundAt(x), 0.09f + 0.10f * force, 8, settings)
            }
        }
        b.tinted = 0f
        b.tint = settings.theme.grainColor
        b.shape[0] = 1f
        b.note = note
        b.age = -ahead
        b.flight = 0f
        if (!crash) b.life *= 0.6f
    }

    /** Sem partitura: cada nota abre no instante em que chega. */
    private fun followVoices(frame: SoundFrame, settings: StageSettings, dt: Float) {
        score = null
        spacing -= dt
        var tone = 0
        for (i in 0 until frame.voiceCount) {
            val v = frame.voices[i]
            if (v.tone) {
                tone++
                continue
            }
            if (v.releasing || v.age > 0.25f || !isNew(v.id)) continue
            hear(v, frame, settings)
        }
        toneClock -= dt
        if (tone == 0) {
            toneClock = 0f
        } else if (toneClock <= 0f) {
            // Uma onda contínua não tem começo: enquanto ela soa, os fogos se repetem, mais depressa no agudo.
            var hz = 0.0
            for (i in 0 until frame.voiceCount) {
                val v = frame.voices[i]
                if (!v.tone || v.level < 0.02f) continue
                hear(v, frame, settings)
                hz = max(hz, v.hz)
            }
            if (hz > 0.0) toneClock = (1.15f - 0.10f * (Pitch.hzToMidi(hz.coerceAtLeast(20.0)) - 24).toFloat() / 12f).coerceIn(0.4f, 1.2f)
        }
    }

    private fun hear(v: SoundVoice, frame: SoundFrame, settings: StageSettings) {
        val midi = Pitch.hzToMidi(v.hz).toFloat()
        val across = ((midi - 40f) / 48f).coerceIn(0f, 1f) * 2f - 1f
        if (v.noise > 0.5f || v.role == Role.DRUMS) {
            if (v.hz < 130.0) return
            val b = take() ?: return
            val x = left + (right - left) * random()
            val y = if (v.tone) skyAt(0.5f) else groundAt(x)
            start(b, if (v.tone) Kind.SHELL else Kind.PUFF, x * 0.8f, y, 0.12f + 0.2f * v.level, 16, settings)
            b.tinted = 0f
            b.tint = settings.theme.grainColor
            b.shape[0] = 1f
            return
        }
        // O espectro de um arquivo entrega notas demais: as fracas e as coladas na anterior ficam de fora.
        if (frame.fromFile && (v.level < 0.4f || spacing > 0f)) return
        spacing = 0.075f
        val b = take() ?: return
        if (v.role == Role.BASS && !v.tone) {
            bass(b, midi.toInt(), v.velocity, 0.5f, settings)
            b.tint = settings.theme.frequency(v.hz)
        } else {
            val size = if (v.role == Role.MELODY || v.tone) 1f else 0.6f
            val y = skyAt((0.25f + 0.55f * v.velocity + (if (v.tone) 0.45f else 0.25f) * signed()).coerceIn(0f, 1f))
            // As ondas repetem a mesma altura sem parar: espalhadas, uma flor não nasce em cima da outra.
            val x = if (v.tone) across * 0.35f + 0.42f * signed() else across * 0.78f
            note(b, x + v.pan * 0.15f, y, midi.toInt(), v.velocity, 0.45f, size, settings)
            b.tint = settings.theme.frequency(v.hz)
            // O rastro da subida já está caindo quando a nota abre: ela não esperou por ele.
            b.flight = 0.22f
        }
        putShape(v, b.shape, 0)
    }

    private fun isNew(id: Int): Boolean {
        for (known in seen) if (known == id) return false
        seen[seenAt] = id
        seenAt = (seenAt + 1) % seen.size
        return true
    }

    // ---- areia ----

    /** Um lugar para mais um punhado. Sem vaga, sai o que está mais perto de sumir. */
    private fun take(): Burst? {
        var best: Burst? = null
        var worn = 0.55f
        for (b in bursts) {
            if (b.kind == Kind.NONE) return b
            val spent = b.age / b.life
            if (spent > worn) {
                worn = spent
                best = b
            }
        }
        return best
    }

    private fun start(b: Burst, kind: Kind, x: Float, y: Float, reach: Float, stars: Int, settings: StageSettings) {
        b.kind = kind
        b.x = x
        b.y = y
        b.fromX = x
        b.fromY = y
        b.reach = reach * if (settings.reduced) 0.85f else 1f
        b.stars = stars
        val thin = if (settings.reduced) 0.7f else 1f
        val per = if (kind == Kind.PUFF) 9 else 24
        // Com o céu cheio, cada flor nova leva menos areia: ela some no meio das outras, e o quadro não atrasa.
        var burning = 0
        for (other in bursts) if (other !== b && other.kind != Kind.NONE) burning += other.grains
        val share = (1.30f - burning / 75_000f).coerceIn(0.35f, 1f)
        b.grains = (stars * per * thin * share * (0.35f + 0.65f * settings.quality)).toInt()
        b.drag = if (kind == Kind.SHELL) 3f else 1.9f
        b.fall = if (kind == Kind.SHELL) 0.34f else 1.15f
        b.life = when (kind) {
            Kind.SHELL -> 2.4f
            Kind.MINE -> 1.7f
            else -> 0.7f
        }
        b.age = 0f
        b.flight = 0f
        b.note = -1
        b.stop = 1f
        b.hold = 0f
        b.depth = 0f
        b.tinted = 1f
        b.seed = random()
        b.shape.fill(0f)
        b.shape[0] = 1f
    }

    /** A nota não vai mais soar: o que já subiu cai de onde está. */
    private fun abort(b: Burst) {
        b.note = -1
        if (b.flight <= 0f || b.age <= -b.flight) {
            b.kind = Kind.NONE
        } else {
            b.stop = (1f + b.age / b.flight).coerceIn(0f, 1f)
            b.life = 0f
        }
    }

    private fun age(frame: SoundFrame, settings: StageSettings, dt: Float) {
        var flash = 0f
        var longest = 0f
        var shells = 0
        for (b in bursts) {
            if (b.kind == Kind.NONE) continue
            if (b.note < 0) b.age += dt
            if (b.age > max(b.life, 0f) + if (b.flight > 0f) TRAIL - min(b.life, TRAIL) else 0f) {
                b.kind = Kind.NONE
                continue
            }
            longest = 1f
            if (b.kind == Kind.SHELL && b.age < 1.2f) shells++
            // A cinza cede o céu às notas novas.
            if (b.kind == Kind.SHELL && b.age > 0.5f) b.life -= dt * busy
            if (b.age >= 0f && b.stop >= 1f) flash = max(flash, b.reach * exp(-b.age / 0.22f) * 1.3f)
        }
        busy += (((shells - 4) / 9f).coerceIn(0f, 1f) - busy) * (1f - exp(-dt / 0.3f))
        settling = if (longest > 0f || kicks[1] > 0f && kicks[0] < 1f || kicks[3] > 0f && kicks[2] < 1f || blastAge < 2.5f) 1f else 0f
        light = guard.limit(flash, dt, settings.reduced)
    }

    /** O que cai engrossa o monte, a ladeira íngreme escorre e, com som, ele volta aos poucos ao tamanho de sempre. */
    private fun pile(settings: StageSettings, dt: Float) {
        val step = (right - left) / (COLUMNS - 1)
        val keep = 1f - exp(-dt * 1.6f)
        for (b in bursts) {
            if (b.kind == Kind.NONE || b.stop < 1f || b.age < 0.35f * b.life) continue
            val wide = b.reach * if (b.kind == Kind.MINE) 0.75f else 1f
            val from = ((b.x - wide - left) / step).toInt().coerceIn(0, COLUMNS - 1)
            val to = ((b.x + wide - left) / step).toInt().coerceIn(0, COLUMNS - 1)
            val gain = b.grains * 1.1e-6f * dt / wide
            for (i in from..to) {
                val d = (left + i * step - b.x) / wide
                dune[i] += gain * (1f - d * d) * taper(i / (COLUMNS - 1f))
                val c = i * STAINS / COLUMNS * 4
                val k = keep * (1f - d * d) * 0.10f * b.tinted
                stain[c] += (b.tint.r - stain[c]) * k
                stain[c + 1] += (b.tint.g - stain[c + 1]) * k
                stain[c + 2] += (b.tint.b - stain[c + 2]) * k
                stain[c + 3] += (1f - stain[c + 3]) * k
            }
        }
        val home = (1f - exp(-dt / 6f)) * energy
        val forget = exp(-dt / if (energy > 0.5f) 5f else 1.2f)
        for (i in 0 until COLUMNS) dune[i] += (shapeOf(i) - dune[i]) * home
        for (i in 0 until STAINS) stain[i * 4 + 3] *= forget
        // Do lado dos controles a ladeira termina na placa: a areia que passaria dali sai de cena.
        if (space.left > 2f) dune[0] = 0f
        if (space.right < width - 2f) dune[COLUMNS - 1] = 0f
        repeat(4) {
            for (i in 0 until COLUMNS - 1) {
                val over = abs(dune[i + 1] - dune[i]) - STEEPEST * step
                if (over <= 0f) continue
                val move = over * 0.25f * if (dune[i + 1] > dune[i]) 1f else -1f
                dune[i] += move
                dune[i + 1] -= move
            }
        }
    }

    // ---- desenho ----

    private fun setStage(p: GlProgram, s: StageSettings) {
        p.set("uSize", width.toFloat(), height.toFloat())
        p.set("uStage", space.centerX, space.centerY, space.unit)
        p.set("uDark", if (s.theme.isDark) 1f else 0f)
        p.set4("uDune", COLUMNS / 4, dune)
        p.set("uSpan", left, right, floor)
    }

    private fun grainSize(s: StageSettings) = s.density * if (s.theme.isDark) 0.50f else 0.38f

    private fun drawGlow(s: StageSettings) {
        glow.use()
        glow.set("uSize", width.toFloat(), height.toFloat())
        glow.set("uStage", space.centerX, space.centerY, space.unit)
        glow.set("uDark", if (s.theme.isDark) 1f else 0f)
        gl.activeTexture(Gl.TEXTURE0)
        gl.bindTexture(Gl.TEXTURE_2D, plate.brushedTexture)
        glow.set("uBrushed", 0)
        if (s.theme.isDark) gl.blendFunc(Gl.ONE, Gl.ONE) else gl.blendFunc(Gl.DST_COLOR, Gl.ZERO)
        for (b in bursts) {
            if (b.kind != Kind.SHELL && b.kind != Kind.MINE || b.age < 0f || b.stop < 1f) continue
            // O resto fraco não se vê e custaria um quarto da tela por flor.
            val now = min(b.reach * 1.3f * exp(-b.age / 0.22f), light) - 0.10f
            if (now <= 0f) continue
            glow.set("uAt", b.x, b.y, b.reach * 1.9f + 0.25f)
            glow.set("uTint", b.tint.r, b.tint.g, b.tint.b, now * (1f - 0.5f * b.depth))
            gl.drawArrays(Gl.TRIANGLE_STRIP, 0, 4)
        }
    }

    /** Quanto da cor ainda resta: ela dura enquanto a nota soa e esfria depois. */
    private fun heat(b: Burst): Float {
        if (b.age < 0f) return 1f
        val held = min(b.hold, b.life * 0.55f)
        return if (b.age < held) 1f else exp(-(b.age - held) / 0.75f)
    }

    private fun drawShells(s: StageSettings, shadow: Boolean) {
        shells.use()
        setStage(shells, s)
        shells.set("uShadow", if (shadow) 1f else 0f)
        shells.set("uGrain", grainSize(s))
        shells.set("uResting", s.theme.grainRestingColor)
        shells.set("uAwake", s.theme.grainColor)
        shells.set("uCoveredCount", space.coveredCount)
        shells.set4("uCovered", 4, space.covered)
        shells.set("uTouch", space.x(s.touchX), space.y(s.touchY), s.touchForce)
        for (b in bursts) {
            if (b.kind == Kind.NONE) continue
            shells.set("uAt", b.x, b.y, b.age, b.seed)
            shells.set("uTint", b.tint.r, b.tint.g, b.tint.b, b.tinted)
            shells.set("uRise", b.fromX, b.fromY, b.flight, b.stop)
            if (b.flight > 0f && b.age < TRAIL) {
                shells.set("uLook", 3f, 1f, TRAIL, b.depth)
                gl.drawArrays(Gl.POINTS, 0, (170 * (0.4f + 0.6f * s.quality) * (1f - 0.6f * b.depth)).toInt())
            }
            if (b.age < 0f || b.stop < 1f || b.age > b.life) continue
            shells.set("uForce", b.reach, b.drag, b.fall, b.stars.toFloat())
            shells.set("uShape", b.shape[0], b.shape[1], b.shape[2], b.shape[3])
            shells.set("uLook", if (b.kind == Kind.SHELL) 0f else if (b.kind == Kind.MINE) 1f else 2f, heat(b), b.life, b.depth)
            // A sombra é um borrão largo: metade dos grãos, um pouco mais escuros, dá a mesma mancha.
            gl.drawArrays(Gl.POINTS, 0, if (shadow) b.grains / 2 else b.grains)
        }
    }

    private fun drawHeap(s: StageSettings) {
        heap.use()
        setStage(heap, s)
        heap.set("uGrain", grainSize(s))
        heap.set("uResting", s.theme.grainRestingColor)
        heap.set("uAwake", s.theme.grainColor)
        heap.set("uEnergy", energy)
        heap.set4("uStain", STAINS, stain)
        gl.drawArrays(Gl.TRIANGLE_STRIP, 0, COLUMNS * 2)
    }

    private fun drawLoose(s: StageSettings) {
        loose.use()
        setStage(loose, s)
        loose.set("uGrain", grainSize(s))
        loose.set("uResting", s.theme.grainRestingColor)
        loose.set("uAwake", s.theme.grainColor)
        loose.set("uEnergy", energy)
        loose.set4("uStain", STAINS, stain)
        loose.set("uKicks", kicks[0], kicks[1], kicks[2], kicks[3])
        loose.set("uLift", veil, blastAge, blast, tremble * if (s.reduced) 0.3f else 1f)
        loose.set("uRoom", floor - ceiling)
        loose.set("uClock", clock)
        loose.set("uShadow", 0f)
        gl.drawArrays(Gl.POINTS, 0, (LOOSE * (0.35f + 0.65f * s.quality)).toInt())
    }

    override fun destroy() {
        listOf(shells, heap, loose, glow).forEach { it.delete() }
        plate.delete()
        screen.delete()
        gl.deleteVertexArray(empty)
    }

    private fun random(): Float {
        luck = luck * 1664525 + 1013904223
        return (luck ushr 8) / 16777216f
    }

    private fun signed() = random() * 2f - 1f

    private companion object {
        const val BURSTS = 72
        const val COLUMNS = 256
        const val STAINS = 64
        const val LOOSE = 22_000

        /** Quanto tempo antes da nota o punhado sai do monte, e quanto o rastro dele ainda dura depois. */
        const val FLIGHT = 0.85f
        const val TRAIL = 0.9f

        /** Tamanho das flores do drop, perto do das outras, e a figura de cada compasso dele. */
        const val WIDE = 1.30f
        val FIGURES = arrayOf(
            arrayOf(Spot(0.24f, 0.50f, 0.25f, 0.60f, WIDE), Spot(-0.24f, -0.50f, 0.25f, 0.60f, WIDE)),
            arrayOf(Spot(-0.45f, 0.90f, 0.55f, 0.45f, 1.65f)),
            arrayOf(Spot(0f, 0f, 0.65f, 0.35f, 1.05f), Spot(-0.70f, 0.15f, 0.05f, 0.45f, 0.85f), Spot(0.70f, -0.15f, 0.05f, 0.45f, 0.85f)),
            arrayOf(Spot(-0.70f, 0.40f, 0.05f, 0.50f, WIDE), Spot(0.70f, -0.40f, 0.60f, 0.40f, 1f)),
        )

        /** Até onde uma flor sai do lugar dela para não cobrir outra, em larguras da área livre. */
        val STEPS = floatArrayOf(0f, 0.14f, -0.14f, 0.28f, -0.28f, 0.42f, -0.42f)

        const val BASE = 0.105f
        const val STEEPEST = 0.42f

        /** Só os pratos de ataque abrem no céu: condução e pandeiro batem sem parar, e cobririam as notas de cinza. */
        val CRASHES = setOf(49, 52, 55, 57)

        /** O chão, igual no monte, nos grãos soltos e nos que caem. */
        const val HEAP = """
uniform vec4 uDune[64];
uniform vec3 uSpan;  // esquerda, direita e base do monte
float pileAt(float x) {
  float f = clamp((x - uSpan.x) / (uSpan.y - uSpan.x), 0.0, 1.0) * 255.0;
  int i = min(int(f), 254);
  float a = uDune[i >> 2][i & 3], b = uDune[(i + 1) >> 2][(i + 1) & 3];
  return mix(a, b, f - float(i));
}
"""

        const val SHELL_VERTEX = """
uniform vec2 uSize;
uniform vec3 uStage, uResting, uAwake, uTouch;
uniform vec4 uAt;     // x, y, idade, semente
uniform vec4 uForce;  // alcance, freio do ar, peso, quantas brasas
uniform vec4 uShape;  // seno, triângulo, quadrada, serra
uniform vec4 uLook;   // tipo, calor da cor, vida, distância
uniform vec4 uRise;   // de onde saiu, tempo de voo, até onde subiu
uniform vec4 uTint;
uniform vec4 uCovered[4];
uniform int uCoveredCount;
uniform float uGrain, uDark;
out vec3 vColor;
out float vAlpha;
const float TAU = 6.2831853;

// A silhueta do timbre, a mesma das teclas e do disco: três pontas suaves, quatro cantos, nove lâminas.
float outline(float turn) {
  float third = mod(turn + TAU * 0.25, TAU / 3.0) - TAU / 6.0;
  float three = mix(0.5 / max(cos(third), 0.5), 0.72, 0.16) * 1.12;
  vec2 q = abs(vec2(cos(turn), sin(turn)));
  float four = min(0.83 / max(q.x, q.y), 1.12);
  float tooth = fract(turn / TAU * 9.0);
  float blade = mix(0.72, 1.06, tooth);
  return uShape.x + uShape.y * three + uShape.z * four + uShape.w * blade;
}

// Arrancada que o ar freia e queda que ele segura: o caminho de uma brasa em uma conta só.
vec3 ember(vec3 way, float t) {
  float gone = 1.0 - exp(-uForce.y * t);
  return way * uForce.x * gone + vec3(0.0, uForce.z / uForce.y * (t - gone / uForce.y), 0.0);
}
vec3 emberSpeed(vec3 way, float t) {
  float left = exp(-uForce.y * t);
  return way * uForce.x * uForce.y * left + vec3(0.0, uForce.z / uForce.y * (1.0 - left), 0.0);
}

void main() {
  uint s = pcg(uint(gl_VertexID) * 9781u + uint(uAt.w * 65536.0) * 977u + 77u);
  float r1 = rand(s), r2 = rand(s), r3 = rand(s), r4 = rand(s), r5 = rand(s), r6 = rand(s), r7 = rand(s);
  vec3 fuzz = vec3(r5 + r6 - 1.0, r6 + r7 - 1.0, r7 + r5 - 1.0);
  float age = uAt.z, size = 1.0, warm = uLook.y, hot = 0.0, pale = 0.0;
  vec3 at, speed;
  if (uLook.x > 2.5) {
    // A subida: grãos largados no caminho, cada um caindo desde o ponto em que ficou.
    float clock = age + uRise.z, climbed = clamp(clock / uRise.z, 0.0, uRise.w);
    float born = r1 < 0.07 ? 1.0 : r2;
    bool rides = born >= climbed;
    float u = min(born, climbed);
    float since = rides ? max(0.0, clock - uRise.z * uRise.w) : max(0.0, clock - u * uRise.z);
    float left = 1.0 - u;
    vec2 way = uAt.xy - uRise.xy;
    vec2 p = uRise.xy + vec2(way.x * u, way.y * (1.0 - left * left));
    p.x += sin(u * 9.0 + uAt.w * 40.0) * 0.012 * left;
    speed = vec3(way.x, way.y * 2.0 * left, 0.0) / uRise.z;
    at = vec3(p, 0.0) + fuzz * (rides ? 0.003 : 0.010 + 0.035 * since);
    at.y += 0.10 * since + 0.55 * since * since;
    float life = mix(0.25, 0.85, r3 * r3);
    size = (rides ? 1.25 : 0.95) * (1.0 - smoothstep(life * 0.5, life, since));
    if (rides && age > 0.0 && uRise.w >= 1.0) size = 0.0;
    if (rides) at.xy -= normalize(speed.xy + 1e-5) * r4 * 0.045;
    warm = exp(-since * 2.6);
    if (!rides) speed = vec3(0.0, 0.25, 0.0);
  } else {
    float n = floor(r1 * uForce.w);
    uint own = pcg(uint(n) * 7919u + uint(uAt.w * 65536.0));
    float o1 = rand(own), o2 = rand(own), o3 = rand(own);
    vec3 way;
    bool heart = false;
    if (uLook.x < 0.5) {
      // Brasas igualmente espalhadas em uma esfera; o timbre puxa a borda dela para a própria silhueta.
      float z = 1.0 - 2.0 * (n + 0.5) / uForce.w, turn = n * 2.3999632 + uAt.w * TAU;
      vec2 round_ = vec2(cos(turn), sin(turn));
      float flat_ = clamp(1.0 - uShape.x, 0.0, 1.0);
      float rim = sqrt(max(0.0, 1.0 - z * z));
      way = vec3(round_ * mix(rim, mix(0.82, 1.0, o1), flat_) * outline(turn), z * mix(1.0, 0.35, flat_));
      if (uShape.w > 0.3) way.xy += vec2(-way.y, way.x) * 0.30 * uShape.w;
      heart = o2 < 0.24;
      way *= heart ? 0.45 : mix(0.95, 1.04, o3);
    } else if (uLook.x < 1.5) {
      float lean = (n + 0.5) / uForce.w * 2.0 - 1.0;
      lean = lean * 0.62 + (o1 - 0.5) * 0.12;
      way = vec3(sin(lean), -cos(lean), (o2 - 0.5) * 0.5) * mix(0.45, 1.0, o3) * (1.0 - 0.28 * abs(lean));
      way *= 1.5;
    } else {
      float lean = (o1 - 0.5) * 2.4;
      way = vec3(sin(lean), -cos(lean), o2 - 0.5) * mix(0.3, 1.0, o3) * 1.5;
    }
    way += fuzz * 0.006;
    float still = uLook.x > 1.5 ? 0.45 : 0.07;
    bool rides = r2 < still;
    // Os grãos se espalham por igual no comprimento do risco, e não no tempo: no fim a brasa quase parou.
    // Cada brasa larga grãos pelo caminho. Eles nascem com um resto da velocidade dela e caem mais devagar.
    float born = rides ? age : -log(1.0 - mix(0.10, 0.955, r3)) / uForce.y;
    at = ember(way, min(age, born));
    speed = emberSpeed(way, min(age, born));
    float since = max(0.0, age - born);
    if (since > 0.0) {
      float slow = (1.0 - exp(-5.0 * since)) / 5.0;
      at += speed * 0.10 * slow + fuzz * (0.0022 + 0.030 * since * since);
      float late = max(0.0, since - 0.25 - 0.7 * r4);
      at.y += 0.035 * since + 0.34 * late * late;
      // Enquanto o risco está vivo, o grão aponta para onde a brasa ia.
      speed = speed * exp(-3.0 * since) + vec3(0.0, 0.03 + 0.68 * late, 0.0);
      size = mix(0.62, 1.0, r3);
    } else {
      at += fuzz * 0.003 - normalize(speed + 1e-5) * r4 * 0.016 * exp(-age * 2.0);
      size = 1.35;
      hot = 1.0;
    }
    float life = uLook.z * mix(0.55, 1.0, r4) * (uLook.x > 1.5 ? 1.0 : mix(1.0, 0.82, r3));
    size *= 1.0 - smoothstep(life * 0.72, life, age);
    size *= smoothstep(-0.02, 0.05, age + 0.02 * r5);
    // No claro, a areia sem cor é preta: misturada na flor, ela a deixaria marrom.
    pale = max(heart ? 0.35 : 0.0, exp(-age * 7.0) * 0.55) * (uDark > 0.5 ? 1.0 : 0.25);
    at.xy += uAt.xy;
    warm *= mix(0.72, 1.0, r7);
  }

  // Quem chega ao monte fica nele.
  float ground = uSpan.z - pileAt(at.x);
  if (at.y > ground && uLook.x < 2.5) {
    at.y = ground + r5 * 0.012;
    speed = vec3(0.0);
    warm *= 0.6;
  }
  // O foguete sai de trás do monte.
  if (at.y > ground - 0.01 && uLook.x > 2.5) size = 0.0;
  vec2 d = at.xy - uTouch.xy;
  float near = exp(-dot(d, d) / 0.045) * uTouch.z;
  at.xy += normalize(d + 1e-4) * near * (0.10 + 0.12 * r4);

  float grain = uGrain * mix(0.70, 1.75, r4 * r4 * r4) * size * (1.0 + 0.35 * at.z);
  // Longe, o grão encolhe um pouco. A flor maior do que as outras, do drop, abre em área: sem grão maior, ficaria rala.
  grain *= 1.0 - (uLook.w > 0.0 ? 0.18 : 1.35) * uLook.w;
  // Perto do texto a areia rareia.
  for (int k = 0; k < uCoveredCount; ++k) {
    vec2 q = abs(at.xy - (uCovered[k].xy + uCovered[k].zw) * 0.5) - (uCovered[k].zw - uCovered[k].xy) * 0.5;
    grain *= smoothstep(-0.01, 0.07, max(q.x, q.y) + 0.05 * (r6 - 0.5));
  }
  if (grain < 0.12) {
    gl_Position = vec4(2.0, 2.0, 0.0, 1.0);
    gl_PointSize = 1.0;
    return;
  }
  // No voo o grão se deita no caminho, como um risco; a limalha, que já é comprida, mais ainda.
  float fast = length(speed.xy);
  float rest_ = uDark > 0.5 ? mix(1.0, 1.4, r2) : mix(1.8, 4.2, r2 * r2);
  float stretch = min(rest_ + fast * 1.5, uDark > 0.5 ? 4.0 : 6.5);
  float angle = fast > 0.02 ? heading(speed.xy) + (r3 - 0.5) * 1.6 * exp(-fast * 3.0) : r3 * TAU;
  vec2 px = uStage.xy + at.xy * uStage.z;
  float lift = 0.20 + at.z;
  if (uShadow > 0.5) {
    px += vec2(0.30, 0.62) * max(lift, 0.02) * uStage.z * 0.42;
    vColor = vec3(0.0);
    // Ainda juntos, os grãos somariam uma mancha preta.
    vAlpha = (uDark > 0.5 ? 0.40 : 0.060) * (0.45 + 0.55 * warm);
    vAlpha *= uLook.x > 2.5 ? (uDark > 0.5 ? 0.35 : 0.16) : mix(uDark > 0.5 ? 0.30 : 0.0, 1.0, smoothstep(0.0, 0.5, age));
    // Sobre o monte não há placa onde a sombra caia.
    vAlpha *= smoothstep(0.02, 0.16, ground - at.y);
    grain *= 1.5;
  } else {
    vec3 body = mix(uAwake, uTint.rgb, uTint.a * (1.0 - pale) * 0.94);
    // A brasa apagada guarda um resto da cor: sem isso, ela viraria só pó cinza.
    vec3 cold = mix(uResting * (uDark > 0.5 ? 0.62 : 1.0), uTint.rgb * (uDark > 0.5 ? 0.72 : 1.0), uTint.a * (uDark > 0.5 ? 0.62 : 0.94));
    vColor = mix(cold, body, clamp(warm * (0.80 + 0.35 * hot), 0.0, 1.0));
    vColor *= mix(0.62, 1.14, r6) * (1.0 + 0.45 * clamp(at.z, -0.8, 0.8)) * (1.0 - 0.30 * max(uLook.w, 0.0) * uDark);
    vAlpha = 1.0;
  }
  putGrain(px, uSize, grain, stretch, angle, r2 * TAU);
}
"""

        /** Os grãos da superfície do monte: tremem com o grave, saltam no bumbo e sobem com a música antes do drop. */
        const val LOOSE_VERTEX = """
uniform vec2 uSize;
uniform vec3 uStage, uResting, uAwake;
uniform vec4 uStain[64];
uniform vec4 uKicks;  // idade e força dos dois últimos bumbos
uniform vec4 uLift;   // quanto a subida ergue, idade e força do estouro, tremor do grave
uniform float uGrain, uDark, uEnergy, uRoom, uClock;
out vec3 vColor;
out float vAlpha;
void main() {
  uint s = pcg(uint(gl_VertexID) * 6007u + 311u);
  float r1 = rand(s), r2 = rand(s), r3 = rand(s), r4 = rand(s), r5 = rand(s), r6 = rand(s);
  float x = mix(uSpan.x - 0.02, uSpan.y + 0.02, r1);
  float pile = pileAt(x), up = 0.0, side = 0.0, rush = 0.0;
  vec2 kick = (gl_VertexID & 1) == 0 ? uKicks.xy : uKicks.zw;
  float leap = kick.y * (0.10 + 1.15 * r2 * r2 * r2);
  float hop = leap * kick.x - 1.9 * kick.x * kick.x;
  if (hop > 0.0) {
    up += hop;
    side += (r3 - 0.5) * leap * kick.x * 0.7;
    rush = leap - 3.8 * kick.x;
  }
  up += uLift.w * r4 * r4 * 0.012;
  // A subida ergue a areia em colunas que ondulam, cheias embaixo e ralas no alto.
  float wave = 0.5 + 0.5 * sin(x * 7.0 + 2.2 * sin(x * 2.7 + uClock * 0.5) + uClock * 0.9);
  float hang = -log(1.0 - 0.96 * r5) * uRoom * (0.05 + 0.20 * wave * wave) * smoothstep(0.0, 0.05, pile);
  if (r6 < 0.62) up += uLift.x * uLift.x * hang;
  float t = uLift.y;
  if (r6 < 0.62 && t < 2.5) {
    float throw_ = uLift.z * (0.5 + 1.9 * r2);
    float fly = uLift.z * uLift.z * hang + throw_ * t - 1.9 * t * t;
    if (fly > 0.0) {
      up += fly;
      side += (r3 - 0.5) * throw_ * t * 0.9;
      rush = throw_ - 3.8 * t;
    }
  }
  // Do lado dos controles o grão que saltaria para eles volta para dentro. Quanto mais alto, mais cedo volta: a cortina
  // rareia até sumir, em vez de acabar em linha reta.
  vec2 shut = vec2(step(2.0, uStage.x + uSpan.x * uStage.z), step(uStage.x + uSpan.y * uStage.z, uSize.x - 2.0));
  vec2 wall = uSpan.xy + vec2(1.0, -1.0) * shut * 0.22 * r4 * smoothstep(0.0, 0.25, up);
  side = wall.y - abs(wall.y - x - side) - x;
  side = wall.x + abs(x + side - wall.x) - x;
  float deep = r3 * r3 * min(pile, 0.030);
  vec2 at = vec2(x + side, uSpan.z - pileAt(x + side) + deep - up);
  float grain = uGrain * mix(0.75, 1.9, r4 * r4 * r4) * smoothstep(0.002, 0.012, pile);
  if (grain < 0.12) {
    gl_Position = vec4(2.0, 2.0, 0.0, 1.0);
    gl_PointSize = 1.0;
    return;
  }
  int c = clamp(int((x - uSpan.x) / (uSpan.y - uSpan.x) * 64.0), 0, 63);
  vec3 dyed = mix(uAwake, uStain[c].rgb, 0.75 * uStain[c].a);
  float stir = clamp(up * 5.0, 0.0, 1.0);
  vColor = mix(uResting, dyed, uEnergy * (0.55 + 0.45 * stir)) * mix(0.60, 1.18, r6);
  // No claro, a limalha preta que salta esconderia as notas: longe do monte ela é mais miúda e mais clara.
  if (uDark < 0.5) {
    vColor = mix(vColor, uResting * 1.8, 0.45 * stir * (1.0 - uLift.x));
    grain *= 1.0 - 0.42 * stir * (1.0 - uLift.x);
  }
  vAlpha = 1.0;
  float stretch = uDark > 0.5 ? mix(1.0, 1.4, r2) : mix(1.8, 4.5, r2 * r2);
  float angle = r5 * 6.2831853;
  if (abs(rush) > 0.15 && up > 0.0) {
    angle = 1.5708 + side * 0.8;
    stretch += min(abs(rush), 1.5);
  }
  putGrain(uStage.xy + at * uStage.z, uSize, grain, stretch, angle, r2 * 6.2831853);
}
"""

        const val HEAP_VERTEX = """
uniform vec2 uSize;
uniform vec3 uStage;
out vec3 vAt;  // x, altura do monte ali e quanto falta para a superfície, em unidades do palco
out float vSlope;
void main() {
  float t = float(gl_VertexID >> 1) / 255.0;
  float x = mix(uSpan.x, uSpan.y, t), pile = pileAt(x);
  float y = (gl_VertexID & 1) == 0 ? uSpan.z - pile : uSpan.z + 0.03;
  vAt = vec3(x, pile, y - (uSpan.z - pile));
  float near = (uSpan.y - uSpan.x) * 0.012;
  vSlope = (pileAt(x + near) - pileAt(x - near)) / (2.0 * near);
  vec2 px = uStage.xy + vec2(x, y) * uStage.z;
  gl_Position = vec4(px.x / uSize.x * 2.0 - 1.0, 1.0 - px.y / uSize.y * 2.0, 0.0, 1.0);
}
"""

        /** O corpo do monte, grão ao lado de grão, com a luz que vem do alto à esquerda. */
        const val HEAP_FRAGMENT = """
in vec3 vAt;
out vec4 oColor;
uniform vec2 uSize;
uniform vec3 uStage, uSpan, uResting, uAwake;
uniform vec4 uStain[64];
uniform float uGrain, uDark, uEnergy;
in float vSlope;

// Luz, quanto cobre e a sorte de cada grão.
vec4 layer(vec2 px, float side, float salt) {
  vec2 q = px / side, cell = floor(q);
  float a = hash21(cell + salt), b = hash21(cell + salt + 31.0), c = hash21(cell + salt + 77.0);
  vec2 d = q - cell - mix(vec2(0.36), vec2(0.64), vec2(a, b));
  float turn = 6.2831853 * fract(a * 17.0 + c);
  d = vec2(cos(turn) * d.x + sin(turn) * d.y, cos(turn) * d.y - sin(turn) * d.x) * (uDark > 0.5 ? vec2(0.94, 1.06) : vec2(0.70, 1.40));
  float r = length(d) / mix(0.40, 0.60, c);
  float soft = 1.6 / side;
  float light = 0.70 + 0.55 * clamp(-d.y - d.x * 0.5, -0.5, 0.6) * 1.6;
  return vec4(light * mix(0.62, 1.12, b), 1.0 - smoothstep(1.0 - soft, 1.0 + soft, r), fract(b * 7.0 + c * 3.0), 0.0);
}

void main() {
  vec2 px = vec2(gl_FragCoord.x, uSize.y - gl_FragCoord.y);
  float side = uGrain * 2.9;
  // A ladeira virada para a luz clareia; o miolo, embaixo de tanta areia, escurece.
  float lit = mix(0.74, clamp(0.80 - vSlope * 0.7, 0.52, 1.12), exp(-max(vAt.z, 0.0) * 9.0));
  lit *= mix(1.0, uDark > 0.5 ? 0.42 : 0.80, smoothstep(0.0, 0.10, vAt.z));
  vec4 under = layer(px, side, 0.0), over = layer(mat2(0.82, 0.57, -0.57, 0.82) * px, side * 1.25, 400.0);
  int c = clamp(int((vAt.x - uSpan.x) / (uSpan.y - uSpan.x) * 64.0), 0, 63);
  vec3 dyed = mix(uAwake, uStain[c].rgb, 0.75 * uStain[c].a * exp(-vAt.z * 22.0));
  vec3 sand = mix(uResting, dyed, uEnergy * 0.62 * exp(-vAt.z * 9.0));
  vec3 col = sand * 0.30;
  // A base e o alto se desfazem grão por grão: ali não há miolo, só os que sobraram.
  float foot = clamp((vAt.y - vAt.z) / 0.045 + 0.55, 0.0, 1.0);
  under.y *= step(under.z, foot);
  over.y *= step(over.z, foot);
  col = mix(col, sand * under.x, under.y);
  col = mix(col, sand * over.x, over.y);
  float solid = smoothstep(0.75, 1.0, foot) * smoothstep(2.0, 6.0, vAt.z * uStage.z);
  float alpha = max(solid, max(under.y, over.y)) * smoothstep(0.002, 0.012, vAt.y) * clamp(vAt.z * uStage.z * 0.6, 0.0, 1.0);
  oColor = vec4(toScreen(col * lit, gl_FragCoord.xy) * alpha, alpha);
}
"""

        const val GLOW_VERTEX = """
uniform vec2 uSize;
uniform vec3 uStage, uAt;
out vec2 vAt;
void main() {
  vAt = vec2(float(gl_VertexID & 1), float(gl_VertexID >> 1)) * 2.0 - 1.0;
  vec2 px = uStage.xy + (uAt.xy + vAt * uAt.z) * uStage.z;
  gl_Position = vec4(px.x / uSize.x * 2.0 - 1.0, 1.0 - px.y / uSize.y * 2.0, 0.0, 1.0);
}
"""

        /** A luz do punhado na placa: aparece nos riscos do metal, e não como um halo no ar. */
        const val GLOW_FRAGMENT = """
in vec2 vAt;
out vec4 oColor;
uniform sampler2D uBrushed;
uniform vec2 uSize;
uniform vec4 uTint;
uniform float uDark;
void main() {
  float r = dot(vAt, vAt);
  float fade = max(0.0, 1.0 - r);
  float metal = texture(uBrushed, gl_FragCoord.xy / uSize).r;
  // Sem corte duro: com ele, meia dúzia de riscos atravessava a tela. No claro, só um sopro: vários clarões juntos sujariam a placa.
  float a = fade * fade * uTint.a;
  if (uDark > 0.5) oColor = vec4(sqrt(uTint.rgb) * a * 0.055 * mix(0.35, 1.0, smoothstep(0.15, 0.95, metal)), 0.0);
  else oColor = vec4(mix(vec3(1.0), 0.45 + 0.55 * sqrt(uTint.rgb), a * 0.10 * mix(0.40, 1.0, metal)), 1.0);
}
"""
    }
}
