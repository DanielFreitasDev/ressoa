package app.ressoa.visual

import app.ressoa.engine.SongScore
import app.ressoa.theory.Pitch
import app.ressoa.theory.Role
import app.ressoa.theory.SectionKind
import app.ressoa.theory.Song
import app.ressoa.visual.gl.Clearing
import app.ressoa.visual.gl.FullScreen
import app.ressoa.visual.gl.Gl
import app.ressoa.visual.gl.GlPlate
import app.ressoa.visual.gl.GlProgram
import app.ressoa.visual.gl.GlProgram.Companion.GROUP
import app.ressoa.visual.gl.Glsl
import app.ressoa.visual.gl.GrainArt
import app.ressoa.visual.gl.SandSkin
import app.ressoa.visual.gl.floatBuffer
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin
import kotlin.math.sqrt

/**
 * Rio de notas: as notas descem um rio de matéria até um fio esticado, que é o agora.
 *
 * Cada camada é um material: a melodia é um cordão de areia; a harmonia, cabo de aço trançado; o baixo, água; a bateria, rebites de metal
 * nas margens. O que ainda não soou não tem cor. Ao tocar o fio, a nota o empurra (ele é uma corda de verdade, e o tranco corre por ela),
 * ganha a cor da altura dela e se desfaz em grãos rio abaixo. Sem partitura não há o que chegar: o rio corre ao contrário, e o que soa
 * nasce no fio e vai embora.
 */
class RiverEffect : GlEffect {
    override val id = EffectId.RIVER

    private lateinit var gl: Gl
    private lateinit var screen: FullScreen
    private lateinit var plate: GlPlate
    private lateinit var strands: GlProgram
    private lateinit var cord: GlProgram
    private lateinit var pin: GlProgram
    private lateinit var spray: GlProgram
    private lateinit var grains: GlProgram
    private var strandArray = 0
    private var strandBuffer = 0
    private var cordArray = 0
    private var grainArray = 0
    private var grainBuffer = 0
    private var width = 0
    private var height = 0
    private var frameIndex = 0
    private var fresh = true

    private val space = StageSpace()
    private val strandData = floatBuffer(STRANDS * STRAND_FLOATS)
    private var drawn = 0
    private val firstOf = IntArray(MATERIALS + 1)

    private var timeline: Timeline? = null
    private val heard = Heard().apply { sleep() }

    /** Notas à vista neste quadro, por material: índices na partitura ou na lista do que se ouviu. */
    private val picked = Array(MATERIALS) { IntArray(STRANDS) }
    private val pickedCount = IntArray(MATERIALS)

    /** O fio do agora, preso nas bordas da tela ou, onde há controles ao lado, em um pino no fim do palco. */
    private val rope = Rope()
    private val ropeTint = FloatArray(Rope.POINTS * 4)

    /** De onde até onde o fio vai, em pixels. */
    private var wireFrom = 0f
    private var wireTo = 0f

    /** Onde as notas tocam o fio agora: x, força, sorteio do material, e a cor. */
    private val contacts = FloatArray(CONTACTS * 4)
    private val contactTints = FloatArray(CONTACTS * 4)
    private var contactCount = 0

    private var now = 0.0
    private var low = 48f
    private var high = 84f
    private var line = 0f

    /** Quanto o fio andou neste quadro, porque o palco mudou de tamanho. A areia que caiu perto dele vai junto. */
    private var moved = 0f

    /** O trecho das raias em uso por estes segundos e a largura das margens da bateria. */
    private var banks: Banks? = null
    private var bank = BANK
    private var energy = 0f
    private var quiet = 0f
    private var rush = 1f
    private var swell = 0f
    private var sections = -1
    private var clock = 0f
    private var upstream = true

    override val resting: Boolean get() = !fresh && quiet > 4f

    override fun create(gl: Gl) {
        this.gl = gl
        screen = FullScreen(gl)
        plate = GlPlate(gl, screen)
        strands = GlProgram.draw(
            gl, FLOW + STRAND_VERTEX,
            Glsl.RANDOM + Glsl.OUTPUT + Shading.PLATE + GrainArt.BURIED + Clearing.GLSL + SandSkin.GLSL + STRAND_FRAGMENT,
        )
        cord = GlProgram.draw(gl, FLOW + CORD_VERTEX, Glsl.OUTPUT + CORD_FRAGMENT)
        pin = GlProgram.draw(gl, FLOW + PIN_VERTEX, Glsl.OUTPUT + PIN_FRAGMENT)
        spray = GlProgram.compute(gl, Glsl.RANDOM + GrainArt.BURIED + Clearing.GLSL + FLOW + SPRAY)
        grains = GlProgram.draw(gl, Glsl.RANDOM + GrainArt.PUT + FLOW + GRAIN_VERTEX, Glsl.OUTPUT + GrainArt.FRAGMENT)

        strandBuffer = gl.genBuffer()
        strandArray = gl.genVertexArray()
        gl.bindVertexArray(strandArray)
        gl.bindBuffer(Gl.ARRAY_BUFFER, strandBuffer)
        gl.bufferData(Gl.ARRAY_BUFFER, STRANDS * STRAND_FLOATS * 4, Gl.DYNAMIC_DRAW)
        for (i in 0 until STRAND_FLOATS / 4) {
            gl.enableVertexAttribArray(i)
            gl.vertexAttribDivisor(i, 1)
        }
        cordArray = gl.genVertexArray()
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

    override fun resize(width: Int, height: Int) {
        if (width == this.width && height == this.height) return
        this.width = width
        this.height = height
        fresh = true
    }

    override fun draw(frame: SoundFrame, settings: StageSettings, framebuffer: Int) {
        val dt = settings.pace(frame)
        space.fit(settings, width, height, bleeds = true)
        follow(frame, settings, dt)
        contactCount = 0
        rope.push.fill(0f)
        val score = frame.score
        if (score != null) gather(frame, score, settings) else gatherHeard(frame, settings, dt)
        swing(settings, dt)
        write(frame, score, settings)
        val first = fresh
        fresh = false
        toss(settings, dt, first)

        plate.draw(settings, space, settings.theme.note(frame.leadMidi), energy * frame.level.pow(0.5f) * 0.6f, framebuffer)
        gl.enable(Gl.BLEND)
        gl.blendFunc(Gl.ONE, Gl.ONE_MINUS_SRC_ALPHA)
        drawStrands(settings)
        drawGrains(settings)
        drawCord(settings)
        gl.disable(Gl.BLEND)
    }

    private fun follow(frame: SoundFrame, settings: StageSettings, dt: Float) {
        val loud = frame.level > 0.01f
        energy += ((if (loud) 1f else 0f) - energy) * (1f - exp(-dt / if (loud) 0.18f else 0.9f))
        quiet = if (loud || settings.touchForce > 0f) 0f else quiet + dt
        if (loud) clock = (clock + dt) % 1000f
        if (sections >= 0 && frame.sectionCount != sections && frame.section == SectionKind.DROP) swell = 1f
        sections = frame.sectionCount
        swell *= exp(-dt / 1.2f)
        // Na subida a correnteza aperta: as notas chegam mais espaçadas e mais depressa. No drop ela solta.
        val wanted = if (settings.reduced) 0.8f else 1f + 0.55f * frame.build * frame.build + 0.25f * swell
        rush += (wanted - rush) * (1f - exp(-dt / 0.35f))
        val score = frame.score
        if (score != null && timeline?.score !== score) {
            timeline = Timeline(score)
            low = timeline!!.low
            high = timeline!!.high
            banks = Banks(timeline!!)
        }
        upstream = score != null
        // Sem bateria as margens não têm o que fazer.
        bank = if (score == null || Role.DRUMS in score.roles) BANK else BANK * 0.8f
        if (score != null) banks!!.follow(timeline!!.seconds(frame.tick), frame.mutedTracks, dt)
        val room = (space.bottom - space.top) / space.unit
        val to = space.y(space.top) + room * if (upstream) 0.70f else 0.80f
        val ease = 1f - exp(-dt / 0.3f)
        moved = if (fresh) 0f else (to - line) * ease
        line = if (fresh) to else line + moved
        stretch(settings, space.centerY + to * space.unit, if (fresh) 1f else ease)
    }

    /** O fio só atravessa o que está livre na altura [y]: um painel ao lado faz com que ele acabe antes. */
    private fun stretch(settings: StageSettings, y: Float, ease: Float) {
        var from = 0f
        var to = width.toFloat()
        for (i in 0 until settings.coveredCount) {
            val area = settings.covered[i]
            if (y < area[1] || y > area[3]) continue
            if (area[2] <= space.centerX) from = max(from, area[2]) else if (area[0] >= space.centerX) to = min(to, area[0])
        }
        wireFrom += (from - wireFrom) * ease
        wireTo += (to - wireTo) * ease
    }

    /** O ponto do fio que fica no pixel [x]. */
    private fun ropeIndex(x: Float) = (x - wireFrom) / (wireTo - wireFrom) * (Rope.POINTS - 1)

    private fun material(role: Role, hz: Double): Int = when (role) {
        Role.DRUMS -> METAL
        Role.BASS, Role.SUB -> WATER
        Role.HARMONY, Role.PAD, Role.ARPEGGIO -> WIRE
        else -> if (hz < 110.0) WATER else SAND
    }

    /** Lugar da nota de um lado ao outro do rio: grave à esquerda, como no piano. */
    private fun lane(midi: Float): Float {
        val t = ((midi - low) / max(1f, high - low)).coerceIn(-0.02f, 1.02f)
        return (t * 2f - 1f) * (reach() - bank)
    }

    /** Lugar de uma nota da partitura. */
    private fun lane(pitch: Int, role: Role): Float = banks!!.place(pitch, role) * (reach() - bank)

    private fun reach() = (space.right - space.left) / 2f / space.unit * 0.95f

    // ---- com partitura ----

    private fun gather(frame: SoundFrame, score: SongScore, settings: StageSettings) {
        val t = timeline!!
        now = t.seconds(frame.tick)
        pickedCount.fill(0)
        val ahead = (line - space.y(0f) + 0.2f) / (SPEED * rush)
        val behind = LIFE
        var i = score.firstFrom(t.tick(now - behind) - score.longest)
        while (i < score.size && t.start[i] - now < ahead) {
            val note = i++
            if (t.end[note] - now < -behind || frame.mutedTracks ushr score.track[note] and 1 == 1) continue
            val role = score.role(note)
            val m = material(role, 440.0)
            if (pickedCount[m] < STRANDS / MATERIALS) picked[m][pickedCount[m]++] = note
            if (t.start[note] <= now && now < t.end[note] + 0.02f && role != Role.DRUMS) {
                val midi = score.pitch[note] + frame.transpose
                val level = heardLevel(frame, midi.toFloat(), role)
                if (level > 0.01f) {
                    val force = score.velocity[note] * exp(-(now - t.start[note]).toFloat() / 0.09f)
                    touchCord(lane(score.pitch[note], role), level, m, settings.theme.note(midi.toDouble()), force)
                }
            }
        }
        readDrums(frame, settings)
    }

    /** Quanto a nota soa agora: a voz do motor com a mesma altura e o mesmo papel. */
    private fun heardLevel(frame: SoundFrame, midi: Float, role: Role): Float {
        var top = 0f
        for (i in 0 until frame.voiceCount) {
            val v = frame.voices[i]
            if (v.role == role && abs(Pitch.hzToMidi(v.hz) - midi) < 0.6) top = max(top, v.level)
        }
        return top
    }

    /** Bateria que acabou de soar: o tranco entra no fio pela margem. */
    private fun readDrums(frame: SoundFrame, settings: StageSettings) {
        for (i in 0 until frame.voiceCount) {
            val v = frame.voices[i]
            if (v.role != Role.DRUMS || v.age > 0.05f) continue
            val kick = v.noise < 0.5f
            val x = (reach() - BANK * 0.40f) * if (kick) -1f else 1f
            touchCord(x, v.level * if (kick) 1f else 0.4f, METAL, settings.theme.grainColor, v.velocity)
        }
    }

    private fun touchCord(x: Float, level: Float, material: Int, color: LinearColor, strike: Float) {
        val at = ropeIndex(space.centerX + x * space.unit)
        val weight = when (material) { WATER -> 1.5f; WIRE -> 0.6f; METAL -> 2.0f; else -> 1.0f }
        val spread = if (material == WATER) 5f else 2.6f
        for (k in max(1, (at - 12).toInt())..min(Rope.POINTS - 2, (at + 13).toInt())) {
            val near = exp(-((k - at) / spread).pow(2))
            rope.push[k] += near * weight * (0.35f * level + 2.6f * strike * level)
            val c = near * level
            if (material != METAL && c > 0.02f) {
                ropeTint[k * 4] += (color.r - ropeTint[k * 4]) * min(1f, c * 0.5f)
                ropeTint[k * 4 + 1] += (color.g - ropeTint[k * 4 + 1]) * min(1f, c * 0.5f)
                ropeTint[k * 4 + 2] += (color.b - ropeTint[k * 4 + 2]) * min(1f, c * 0.5f)
                ropeTint[k * 4 + 3] = max(ropeTint[k * 4 + 3], min(1f, c * 1.6f))
            }
        }
        if (contactCount == CONTACTS) return
        val i = contactCount++ * 4
        contacts[i] = x
        contacts[i + 1] = level * (0.30f + 1.1f * strike)
        contacts[i + 2] = material.toFloat()
        contacts[i + 3] = strike
        contactTints[i] = color.r
        contactTints[i + 1] = color.g
        contactTints[i + 2] = color.b
    }

    private fun swing(settings: StageSettings, dt: Float) {
        val gain = (if (settings.reduced) 0.35f else 1f) * if (upstream) 26f else -26f
        for (k in 0 until Rope.POINTS) rope.push[k] *= gain
        val finger = (space.y(settings.touchY) - line).coerceIn(-0.25f, 0.25f)
        rope.swing(dt, ropeIndex(settings.touchX), finger, settings.touchForce)
        val fade = exp(-dt / 0.35f)
        for (k in 0 until Rope.POINTS) ropeTint[k * 4 + 3] *= fade
    }

    // ---- sem partitura ----

    private fun gatherHeard(frame: SoundFrame, settings: StageSettings, dt: Float) {
        if (frame.playing) now += dt
        pickedCount.fill(0)
        heard.listen(frame, now)
        // Sem partitura não se sabe de antemão a região da música: a janela se abre devagar até caber o que soa.
        val ease = 1f - exp(-dt / 0.8f)
        if (heard.lowest < heard.highest + 0.1f) {
            val middle = (heard.lowest + heard.highest) / 2f
            val half = max(12f, (heard.highest - heard.lowest) / 2f + 3f)
            if (fresh) { low = middle - half; high = middle + half }
            low += (middle - half - low) * ease
            high += (middle + half - high) * ease
        }
        for (i in 0 until Heard.SIZE) {
            val n = heard.notes[i]
            if (n.id == 0 || now - n.end > HEARD_LIFE) continue
            val m = material(n.role, n.hz)
            if (pickedCount[m] < STRANDS / MATERIALS) picked[m][pickedCount[m]++] = i
            if (!n.sounding || n.role == Role.DRUMS) continue
            val strike = exp(-(now - n.start).toFloat() / 0.09f)
            val color = colorOf(n, settings)
            val parts = strandsOf(n, m)
            // A trança encosta no fio em três lugares: a areia que cai se espalha com eles.
            val share = n.level / sqrt(parts.toFloat())
            for (turn in 0 until parts) touchCord(lane(n.midi) + swingOf(n, m, turn), share, m, color, strike * n.level)
        }
        readDrums(frame, settings)
    }

    /** O que soou há pouco, com começo e fim: é a partitura que se escreve enquanto se ouve. */
    internal class Heard {
        class Note {
            var id = 0

            /** O número com que nasceu: em um arquivo, a nota que escorrega troca de número no caminho. */
            var first = 0
            var start = 0.0
            var end = 0.0
            var settled = 0.0
            var hz = 440.0
            var midi = 69f
            var level = 0f
            var force = 0f
            var role = Role.MELODY
            var noise = false
            var sounding = false

            /** Matéria que já estava no leito antes do primeiro som: não tem cor nem conta como nota. */
            var asleep = false

            fun slide(id: Int, hz: Double, midi: Float, settled: Double) {
                this.id = id
                this.hz = hz
                this.midi = midi
                this.settled = settled
            }
        }

        val notes = Array(SIZE) { Note() }
        var lowest = 200f
            private set
        var highest = 0f
            private set
        private var next = 0

        /** Deita no rio a matéria que dorme nele. O primeiro som a leva embora com a correnteza, sem nenhum salto. */
        fun sleep() {
            fun lay(role: Role, midi: Float, from: Double, to: Double, force: Float) = notes[next].let {
                next++
                it.id = -next
                it.asleep = true
                it.role = role
                it.midi = midi
                it.hz = Pitch.midiToHz(midi.toDouble())
                it.start = -from
                it.end = -to
                it.force = force
            }
            lay(Role.BASS, 51f, 4.9, 0.30, 0.8f)
            lay(Role.HARMONY, 57.5f, 5.3, 1.3, 0.6f)
            lay(Role.HARMONY, 59.5f, 5.3, 2.1, 0.6f)
            lay(Role.MELODY, 67f, 4.7, 0.45, 0.7f)
            lay(Role.PAD, 75.5f, 5.3, 0.9, 0.6f)
            lay(Role.PAD, 77.5f, 5.3, 1.7, 0.6f)
            lay(Role.PAD, 79.5f, 5.3, 2.5, 0.6f)
        }

        fun listen(frame: SoundFrame, now: Double) {
            for (n in notes) n.sounding = false
            lowest = 200f
            highest = 0f
            for (i in 0 until frame.voiceCount) {
                val v = frame.voices[i]
                if (v.level < 0.01f) continue
                val midi = Pitch.hzToMidi(v.hz).toFloat()
                val id = v.id
                var note: Note? = null
                for (n in notes) if (n.id == id && now - n.end < 0.3) note = n
                // Uma onda que muda de altura continua em outra raia: a antiga vai embora com a cor que tinha. Enquanto escorrega, porém,
                // é a mesma nota que desliza; uma nova a cada semitom faria uma pilha.
                if (note != null && v.role != Role.DRUMS) {
                    val moved = abs(note.midi - midi)
                    if (now - note.settled < 0.12) {
                        note.slide(id, v.hz, midi, if (moved > 0.2f) now else note.settled)
                    } else if (moved > 0.8f) {
                        note.id = -abs(note.id)
                        note = null
                    }
                }
                if (note == null && frame.fromFile && v.role != Role.DRUMS) {
                    if (notes.any { id >= it.first && id < it.id }) continue
                    note = slidingTo(midi, now)
                    note?.slide(id, v.hz, midi, now)
                }
                if (note == null) {
                    if (v.releasing || !v.tone && v.age > 0.3f) continue
                    note = notes[next]
                    next = (next + 1) % SIZE
                    note.id = id
                    note.asleep = false
                    note.first = note.id
                    note.start = now
                    note.settled = now
                    note.hz = v.hz
                    note.midi = midi
                    note.force = v.velocity
                    note.role = v.role
                    note.noise = v.noise > 0.5f
                }
                note.end = now
                note.level = v.level
                note.force = max(note.force, v.level)
                note.sounding = true
            }
            for (n in notes) if (n.id != 0 && !n.asleep && n.role != Role.DRUMS && now - n.end < 4.0) {
                lowest = min(lowest, n.midi)
                highest = max(highest, n.midi)
            }
        }

        /** Em um arquivo, um grave que escorrega chega como uma nota nova a cada semitom: esta é a que vinha logo ao lado, ou nula. */
        private fun slidingTo(midi: Float, now: Double): Note? {
            for (n in notes) {
                if (n.id > 0 && n.role != Role.DRUMS && now > n.settled && now - n.settled < 0.08 && abs(n.midi - midi) < 2.5f) return n
            }
            return null
        }

        companion object {
            const val SIZE = 200
        }
    }

    // ---- desenho ----

    private fun write(frame: SoundFrame, score: SongScore?, settings: StageSettings) {
        strandData.clear()
        drawn = 0
        for (m in 0 until MATERIALS) {
            firstOf[m] = drawn
            for (k in 0 until pickedCount[m]) {
                if (score != null) putNote(frame, score, picked[m][k], m, settings) else putHeard(picked[m][k], m, settings)
            }
        }
        firstOf[MATERIALS] = drawn
        strandData.flip()
    }

    private fun putNote(frame: SoundFrame, score: SongScore, i: Int, material: Int, settings: StageSettings) {
        val t = timeline!!
        val role = score.role(i)
        val velocity = score.velocity[i]
        val from = (t.start[i] - now).toFloat()
        val to = (t.end[i] - now).toFloat()
        if (material == METAL) {
            putDrum(score.pitch[i], velocity, from, settings)
            return
        }
        val midi = score.pitch[i] + frame.transpose
        val level = if (from <= 0f && to > 0f) heardLevel(frame, midi.toFloat(), role) else 0f
        val color = if (role == Role.EFFECTS) settings.theme.grainRestingColor else settings.theme.note(midi.toDouble())
        // Notas seguidas na mesma altura precisam de um respiro para se contarem.
        val joined = if (material == WATER) t.joined[i] else 0
        val until = if (joined and 2 != 0) (t.next[i] - now).toFloat() else max(from + 0.05f, to - min(0.05f, (to - from) * 0.25f))
        put(from, until, lane(score.pitch[i], role), thickness(role, velocity, midi), material, level, velocity, i, color, joined.toFloat())
    }

    private fun putHeard(i: Int, material: Int, settings: StageSettings) {
        val n = heard.notes[i]
        val from = (n.start - now).toFloat()
        if (material == METAL) {
            putDrum(if (n.noise) 42 else 36, n.force, from, settings)
            return
        }
        val color = colorOf(n, settings)
        val half = thickness(n.role, n.force, n.midi.toInt())
        val to = if (n.sounding) 0.02f else (n.end - now).toFloat()
        val level = if (n.sounding) n.level else 0f
        val pace = pace(n.midi, material)
        val parts = strandsOf(n, material)
        // O fio que balança é mais fino que o do baixo reto: grosso, ele não caberia nas próprias curvas.
        val thick = if (parts > 1) half * 0.62f else if (material == WATER && !n.asleep) half * 0.78f else half
        for (turn in 0 until parts) {
            // Quem dorme só segue o leito: o balanço é de quem canta.
            val shape = if (n.asleep) 0f else 100f * (turn + 1) + pace
            put(from, max(from + 0.05f, to), lane(n.midi), thick, material, level, n.force, i, color, shape)
        }
    }

    private fun colorOf(n: Heard.Note, s: StageSettings) =
        if (n.asleep) s.theme.grainRestingColor else if (n.noise) s.theme.grainColor else s.theme.frequency(n.hz)

    /** Uma nota que se sustenta vira uma trança de três fios; a água é um fio só. */
    private fun strandsOf(n: Heard.Note, material: Int) = if (material == SAND && !n.asleep && n.end - n.start > BRAID_AFTER) 3 else 1

    /** Quantos radianos por segundo a ponta do fio balança: devagar no grave, depressa no agudo. Inteiro, para a volta fechar. */
    private fun pace(midi: Float, material: Int) =
        if (material == WATER) WATER_PACE else (3f + (midi - 36f) / 8f).roundToInt().coerceIn(3, 9)

    /** Para que lado está a ponta que escreve o fio [turn] agora, em unidades do palco. O shader desenha com a mesma conta. */
    private fun swingOf(n: Heard.Note, material: Int, turn: Int): Float {
        val pace = pace(n.midi, material)
        val sway = if (material == WATER) WATER_SWAY else SWAY / pace
        val grown = ((now - n.start - BRAID_AFTER).toFloat() / 0.8f).coerceIn(0f, 1f)
        return sway * grown * grown * (3f - 2f * grown) * sin(pace * wrapped() + turn * 2.0943951f)
    }

    private fun wrapped() = (now % (2 * PI)).toFloat()

    /** Grave é grosso, agudo é fino; quem canta é mais grosso que quem acompanha. */
    private fun thickness(role: Role, velocity: Float, midi: Int): Float {
        val deep = 1f + (60 - midi).coerceIn(-24, 24) / 70f
        val base = when (role) {
            Role.MELODY -> 0.042f
            Role.COUNTER -> 0.028f
            Role.HARMONY, Role.PAD -> 0.022f
            Role.ARPEGGIO -> 0.016f
            Role.BASS, Role.SUB -> 0.070f
            else -> 0.014f
        }
        return base * deep * (0.75f + 0.45f * velocity)
    }

    /** Bumbo e tambores na margem esquerda, caixa e pratos na direita, maiores quanto mais graves. */
    private fun putDrum(piece: Int, velocity: Float, at: Float, settings: StageSettings) {
        val edge = reach()
        val x: Float
        val size: Float
        when (piece) {
            35, 36 -> { x = -edge + BANK * 0.40f; size = 0.066f }
            38, 39, 40, 37 -> { x = edge - BANK * 0.40f; size = 0.046f }
            41, 43, 45, 47, 48, 50 -> { x = -edge + BANK * (0.86f + (piece - 41) * 0.02f); size = 0.038f }
            42, 44, 46 -> { x = edge - 0.012f; size = if (piece == 46) 0.026f else 0.018f }
            49, 51, 52, 53, 55, 57, 59 -> { x = edge - BANK * 0.86f; size = 0.030f }
            else -> { x = edge - BANK * (0.75f + (piece % 4) * 0.10f); size = 0.020f }
        }
        val level = if (at <= 0f) velocity * exp(at / 0.12f) else 0f
        put(at, at, x, size * (0.75f + 0.4f * velocity), METAL, level, velocity, piece, settings.theme.grainColor, 0f)
    }

    private fun put(
        from: Float, to: Float, x: Float, half: Float, material: Int, level: Float, velocity: Float, seed: Int, c: LinearColor,
        shape: Float,
    ) {
        if (drawn == STRANDS) return
        drawn++
        strandData.put(from).put(to).put(x).put(half)
        strandData.put(material.toFloat()).put(level).put(velocity).put((seed * 37 % 1009).toFloat())
        strandData.put(c.r).put(c.g).put(c.b).put(shape)
    }

    private fun setFlow(p: GlProgram) {
        p.set("uSize", width.toFloat(), height.toFloat())
        p.set("uStage", space.centerX, space.centerY, space.unit)
        p.set("uLine", line)
        p.set("uSpeed", SPEED * rush * if (upstream) 1f else 0.62f)
        p.set("uWay", if (upstream) 1f else -1f)
        p.set("uReach", reach())
        p.set("uWire", wireFrom, wireTo)
        p.set4("uRope", Rope.POINTS / 4, rope.shape)
    }

    private fun drawStrands(s: StageSettings) {
        if (drawn == 0) return
        strands.use()
        setFlow(strands)
        strands.set("uDark", if (s.theme.isDark) 1f else 0f)
        strands.set("uDensity", s.density)
        strands.set("uLight", space.light)
        strands.set("uPlate", s.theme.plateColor)
        strands.set("uGrain", s.theme.grainColor)
        strands.set("uResting", s.theme.grainRestingColor)
        strands.set("uEnergy", energy)
        strands.set("uClock", clock)
        strands.set("uNow", wrapped())
        strands.set("uLayers", if (s.quality > 0.6f) 3 else 1)
        strands.set("uLife", if (upstream) LIFE else HEARD_LIFE)
        strands.set("uLine", line)
        strands.set("uCoveredCount", space.coveredCount)
        strands.set4("uCovered", StageSettings.COVERS, space.covered)
        gl.activeTexture(Gl.TEXTURE0)
        gl.bindTexture(Gl.TEXTURE_2D, plate.brushedTexture)
        strands.set("uBrushed", 0)
        gl.bindVertexArray(strandArray)
        gl.bindBuffer(Gl.ARRAY_BUFFER, strandBuffer)
        gl.bufferSubData(Gl.ARRAY_BUFFER, 0, strandData)
        for (m in ORDER) {
            val count = firstOf[m + 1] - firstOf[m]
            if (count == 0) continue
            for (i in 0 until STRAND_FLOATS / 4) {
                gl.vertexAttribPointer(i, 4, Gl.FLOAT, false, STRAND_FLOATS * 4, (firstOf[m] * STRAND_FLOATS + i * 4) * 4)
            }
            gl.drawArraysInstanced(Gl.TRIANGLE_STRIP, (SEGMENTS + 1) * 2, count)
        }
        gl.bindVertexArray(0)
    }

    private fun drawCord(s: StageSettings) {
        cord.use()
        setFlow(cord)
        cord.set("uDark", if (s.theme.isDark) 1f else 0f)
        cord.set("uDensity", s.density)
        cord.set("uEnergy", energy)
        cord.set4("uRopeTint", Rope.POINTS, ropeTint)
        gl.bindVertexArray(cordArray)
        gl.drawArrays(Gl.TRIANGLE_STRIP, CORD_POINTS * 2)
        pin.use()
        setFlow(pin)
        pin.set("uDark", if (s.theme.isDark) 1f else 0f)
        pin.set("uDensity", s.density)
        drawPin(wireFrom, wireFrom / s.density)
        drawPin(wireTo, (width - wireTo) / s.density)
        gl.bindVertexArray(0)
    }

    /** O pino em [x], que sai de vista ao chegar a [room] dp da borda: lá o fio está preso fora da tela. */
    private fun drawPin(x: Float, room: Float) {
        if (room <= 0f) return
        pin.set("uPin", x, min(1f, room / PIN_ROOM))
        gl.drawArrays(Gl.TRIANGLE_STRIP, 4)
    }

    private fun toss(s: StageSettings, dt: Float, reset: Boolean) {
        frameIndex++
        spray.use()
        setFlow(spray)
        spray.set("uFrame", frameIndex)
        spray.set("uReset", if (reset) 1 else 0)
        spray.set("uDt", dt)
        spray.set("uEnergy", energy)
        spray.set("uForce", (if (s.reduced) 0.35f else 1f) * (1f + swell))
        spray.set("uMoved", moved)
        spray.set("uContactCount", contactCount)
        spray.set4("uContacts", CONTACTS, contacts)
        spray.set4("uContactTints", CONTACTS, contactTints)
        spray.set("uCoveredCount", space.coveredCount)
        spray.set4("uCovered", StageSettings.COVERS, space.covered)
        spray.set("uTouch", space.x(s.touchX), space.y(s.touchY), s.touchForce)
        gl.bindBufferBase(Gl.SHADER_STORAGE_BUFFER, 0, grainBuffer)
        gl.dispatchCompute(used(s) / GROUP, 1, 1)
        gl.memoryBarrier(Gl.VERTEX_ATTRIB_ARRAY_BARRIER_BIT)
    }

    private fun used(s: StageSettings) = (GRAINS / GROUP * max(0.3f, s.quality)).toInt() * GROUP

    private fun drawGrains(s: StageSettings) {
        grains.use()
        setFlow(grains)
        grains.set("uGrain", s.density * if (s.theme.isDark) 0.50f else 0.37f)
        grains.set("uDark", if (s.theme.isDark) 1f else 0f)
        grains.set("uResting", s.theme.grainRestingColor)
        grains.set("uEnergy", energy)
        gl.bindVertexArray(grainArray)
        val used = used(s)
        if (s.quality > 0.6f) {
            grains.set("uShadow", 1f)
            gl.drawArrays(Gl.POINTS, used)
        }
        grains.set("uShadow", 0f)
        gl.drawArrays(Gl.POINTS, used)
        gl.bindVertexArray(0)
    }

    override fun destroy() {
        listOf(strands, cord, pin, spray, grains).forEach { it.delete() }
        plate.delete()
        screen.delete()
        gl.deleteBuffer(strandBuffer)
        gl.deleteBuffer(grainBuffer)
        gl.deleteVertexArray(strandArray)
        gl.deleteVertexArray(cordArray)
        gl.deleteVertexArray(grainArray)
    }

    /** Poucas notas também ocupam o rio inteiro: as raias se abrem devagar até as notas destes segundos tocarem as margens. */
    internal class Banks(private val t: Timeline) {
        private var left = -1f
        private var right = 1f
        private var last = Double.NaN

        fun follow(time: Double, muted: Int, dt: Float) {
            // Um salto na música é outro lugar do rio: não há de onde chegar devagar.
            val ease = if (abs(time - last) < 1.0) 1f - exp(-dt / 1.4f) else 1f
            last = time
            val score = t.score
            var from = 1f
            var to = -1f
            // A nota longa conta até ir embora: olhando só o começo dela, a margem a deixaria de fora ainda soando.
            var i = score.firstFrom(t.tick(time - LIFE) - score.longest)
            while (i < score.size && t.start[i] < time + AHEAD) {
                val note = i++
                val role = score.role(note)
                if (role == Role.DRUMS || t.end[note] < time - LIFE || muted ushr score.track[note] and 1 == 1) continue
                from = min(from, t.lane(score.pitch[note], role))
                to = max(to, t.lane(score.pitch[note], role))
            }
            if (from > to) return
            val middle = (from + to) / 2f
            val half = max(NARROWEST, (to - from) / 2f)
            left += (middle - half - left) * ease
            right += (middle + half - right) * ease
        }

        /** Lugar da nota entre as margens, de -1 a 1. */
        fun place(pitch: Int, role: Role): Float = (t.lane(pitch, role) - left) / (right - left) * 2f - 1f
    }

    /** A partitura em segundos: na tela a distância é tempo, e um andamento que muda não pode esticar as notas. */
    internal class Timeline(val score: SongScore) {
        private val ticks: IntArray
        private val at: DoubleArray
        private val pace: DoubleArray
        val start: DoubleArray
        val end: DoubleArray
        val low: Float
        val high: Float

        /** Começo da nota seguinte da mesma altura e, em bits, se esta nasce emendada na anterior (1) e se emenda na seguinte (2). */
        val next = DoubleArray(score.size)
        val joined = IntArray(score.size)

        init {
            val marks = score.song.tempos.sortedBy { it.tick }
            val count = max(1, marks.size)
            ticks = IntArray(count) { if (it == 0) 0 else marks[it].tick }
            pace = DoubleArray(count) { 60.0 / (marks.getOrNull(it)?.bpm ?: 120.0) / Song.PPQ }
            at = DoubleArray(count)
            for (i in 1 until count) at[i] = at[i - 1] + (ticks[i] - ticks[i - 1]) * pace[i - 1]
            start = DoubleArray(score.size) { seconds(score.start[it].toDouble()) }
            end = DoubleArray(score.size) { seconds(score.end[it].toDouble()) }
            joinRepeats()
            val pitches = (0 until score.size).filter { score.role(it) != Role.DRUMS }.map { score.pitch[it] }.sorted()
            // Uma ou outra nota perdida lá em cima não pode espremer a música inteira.
            val from = if (pitches.isEmpty()) 48f else pitches[pitches.size / 200].toFloat()
            val to = if (pitches.isEmpty()) 72f else pitches[pitches.size - 1 - pitches.size / 200].toFloat()
            val middle = (from + to) / 2f
            val half = max(12f, (to - from) / 2f + 1f)
            low = middle - half
            high = middle + half
        }

        /** Um baixo que repete a mesma nota é um fio de água só, com uma cintura em cada ataque, e não uma corrente de gotas. */
        private fun joinRepeats() {
            val last = HashMap<Int, Int>()
            for (i in 0 until score.size) {
                val before = last.put(score.track[i] * 128 + score.pitch[i], i) ?: continue
                if (start[i] - end[before] > REPEAT || start[i] <= start[before]) continue
                next[before] = start[i]
                joined[before] = joined[before] or 2
                joined[i] = joined[i] or 1
            }
        }

        /** Lugar de cada altura, de -1 a 1. */
        private val places = FloatArray(128)

        init {
            // Um terço pela altura, o resto por quantas alturas usadas há até ela: a região em que a música mora ganha mais largura no rio.
            val used = FloatArray(128)
            for (i in 0 until score.size) if (score.role(i) != Role.DRUMS) used[score.pitch[i]] = 1f
            val total = max(1f, used.sum())
            var before = 0f
            for (p in 0 until 128) {
                val even = ((p - low) / (high - low)).coerceIn(-0.02f, 1.02f)
                places[p] = 0.6f * even + 1.4f * (before + used[p] / 2f) / total - 1f
                before += used[p]
            }
        }

        /** O arpejo corre ao lado do acorde que ele desmancha, e não em cima. */
        fun lane(pitch: Int, role: Role) = places[pitch] - if (role == Role.ARPEGGIO) 0.045f else 0f

        private fun span(tick: Double): Int {
            var i = ticks.size - 1
            while (i > 0 && ticks[i] > tick) i--
            return i
        }

        fun seconds(tick: Double): Double = span(tick).let { at[it] + (tick - ticks[it]) * pace[it] }

        fun tick(seconds: Double): Double {
            var i = at.size - 1
            while (i > 0 && at[i] > seconds) i--
            return ticks[i] + (seconds - at[i]) / pace[i]
        }
    }

    private companion object {
        const val SAND = 0
        const val WIRE = 1
        const val WATER = 2
        const val METAL = 3
        const val MATERIALS = 4

        /** De baixo para cima: a água corre rente à placa, os cabos por cima dela e o cordão da melodia por último. */
        val ORDER = intArrayOf(WATER, WIRE, METAL, SAND)
        const val STRANDS = 640
        const val STRAND_FLOATS = 12
        const val SEGMENTS = 64
        const val CORD_POINTS = 256
        const val CONTACTS = 16
        const val GRAINS = 20_480
        const val GRAIN_BYTES = 48

        /** Unidades do palco por segundo de música. */
        const val SPEED = 0.46f

        /** Por quantos segundos o que já soou ainda se vê, com partitura e sem ela. */
        const val LIFE = 1.5f
        const val HEARD_LIFE = 5.5f
        const val BANK = 0.15f

        /** Silêncio, em segundos, que ainda deixa dois baixos iguais no mesmo fio de água. */
        const val REPEAT = 0.32

        /** Sem partitura: a partir de quando a nota que se sustenta balança, em segundos, e quanto. */
        const val BRAID_AFTER = 0.25
        const val SWAY = 0.72f

        /** O fio de água é largo: um balanço mais curto ou mais fundo do que este dobraria a beira sobre ela mesma, em cotovelos. */
        const val WATER_PACE = 2
        const val WATER_SWAY = 0.075f

        /** Quantos segundos à frente as raias olham para se abrir, e a menor metade que elas esticam. */
        const val AHEAD = 7f
        const val NARROWEST = 0.30f

        /** A quantos dp da borda da tela o pino do fio chega ao tamanho dele. */
        const val PIN_ROOM = 16f

        const val FLOW = """
uniform vec2 uSize;
uniform vec3 uStage;
uniform float uLine, uSpeed, uWay, uReach;
uniform vec2 uWire;
uniform vec4 uRope[32];
// O leito do rio: curvas paradas na placa, por onde a matéria passa. Na linha do agora ele corre reto, para a nota cair no lugar dela.
// Em cada curva só a margem de dentro avança: o rio se estreita, e quem está na outra margem não sai da tela.
float bend(float y, float lane) {
  float up = (uLine - y);
  float calm = 1.0 - exp(-up * up * 1.6);
  float b = calm * (0.200 * sin(up * 1.75 + 0.35) + 0.075 * sin(up * 3.9 + 1.7) + lane * 0.12 * sin(up * 1.30 + 0.9));
  float soft = sqrt(b * b + 0.0004) - 0.02, side = clamp(lane / uReach, -1.0, 1.0) * 0.5;
  return (b + soft) * 0.5 * (0.5 - side) + (b - soft) * 0.5 * (0.5 + side);
}
vec2 flowAt(float t, float lane) {
  float y = uLine - t * uSpeed;
  return vec2(lane + bend(y, lane) * step(y, uLine), y);
}
float ropeAt(float x) {
  float k = clamp((x * uStage.z + uStage.x - uWire.x) / (uWire.y - uWire.x), 0.0, 1.0) * 127.0;
  int i = int(min(k, 126.0));
  float f = k - float(i);
  float a = uRope[i >> 2][i & 3], b = uRope[(i + 1) >> 2][(i + 1) & 3];
  int h = max(i - 1, 0), j = min(i + 2, 127);
  float z = uRope[h >> 2][h & 3], c = uRope[j >> 2][j & 3];
  // Curva por quatro pontos: o fio é liso, e não uma linha quebrada.
  return 0.5 * (2.0 * a + (b - z) * f + (2.0 * z - 5.0 * a + 4.0 * b - c) * f * f + (3.0 * a - z - 3.0 * b + c) * f * f * f);
}
vec4 onScreen(vec2 at) {
  vec2 px = uStage.xy + at * uStage.z;
  return vec4(px.x / uSize.x * 2.0 - 1.0, 1.0 - px.y / uSize.y * 2.0, 0.0, 1.0);
}
"""

        const val STRAND_VERTEX = """
layout(location = 0) in vec4 aPlace;  // começo e fim, em segundos a partir de agora | raia | meia largura
layout(location = 1) in vec4 aKind;   // material, som agora, força, sorteio
layout(location = 2) in vec4 aTint;
uniform float uDensity, uLife, uClock, uNow;
out vec2 vAt;              // ao longo e através da nota, em unidades do palco
out vec2 vPlace;
out float vTime;
flat out vec4 vKind;
flat out vec4 vSize;       // comprimento, meia largura, começo, fim
flat out vec3 vTint;
flat out float vJoined;    // no baixo que se repete: 1 nasce emendado, 2 emenda no seguinte
// A ponta que escreve a nota sustentada balança com ela, e o rio leva a onda embora, como a pena de um sismógrafo.
float swayAt(float t) {
  if (aTint.w < 100.0) return 0.0;
  float pace = mod(aTint.w, 100.0), turn = floor(aTint.w / 100.0) - 1.0;
  // A água volta ao leito antes de se partir: em cima de uma curva cada gota sairia torta.
  float sway = aKind.x == 2.0 ? 0.075 * (1.0 - smoothstep(0.08, 0.38, -t / uLife)) : 0.72 / pace;
  return sway * smoothstep(0.0, 0.8, t - aPlace.x - 0.25) * sin(pace * (uNow + t) + turn * 2.0943951);
}
void main() {
  float part = float(gl_VertexID >> 1) / 64.0;
  float side = (gl_VertexID & 1) == 0 ? -1.0 : 1.0;
  float half_ = aPlace.w;
  float margin = 6.0 * uDensity / uStage.z;
  bool pin = aKind.x > 2.5;
  float from = aPlace.x, to = aPlace.y;
  float ring = pin && from < 0.0 ? half_ * 3.0 + min(-from, 0.6) * 0.55 : 0.0;
  float extra = (half_ + margin + ring) / uSpeed;
  float wayUp = uWay;
  // Só o pedaço à vista vira malha: uma nota de dez segundos não pode gastar os pontos fora da tela.
  float top = (uLine * uWay + uStage.y / uStage.z * 1.0) / uSpeed + 0.4;
  float seen0 = max(from, -uLife - 0.2), seen1 = min(to, (uLine + uStage.y / uStage.z) / uSpeed + 0.3);
  if (uWay < 0.0) seen1 = to;
  float t = mix(seen0 - extra, seen1 + extra, part);
  // Depois de soar, o rebite fica cravado onde bateu.
  float where_ = pin ? max(from, 0.0) + (t - from) : t;
  if (pin) t = where_;
  vec2 at = flowAt(uWay * t, aPlace.z) + vec2(swayAt(t), 0.0);
  vec2 ahead = flowAt(uWay * (t + 0.01), aPlace.z) + vec2(swayAt(t + 0.01), 0.0);
  vec2 along = normalize(ahead - at);
  if (pin) along = vec2(0.0, -1.0);
  vec2 across = vec2(-along.y, along.x);
  float reach = half_ + margin + ring;
  // O cabo que soa vibra de lado, preso no fio.
  if (aKind.x > 0.5 && aKind.x < 1.5) {
    float near = exp(-abs(t) * 2.2);
    at += across * sin(t * 34.0) * sin(uClock * 61.0 + aKind.w) * aKind.y * near * 0.012;
  }
  vPlace = at + across * side * reach;
  vAt = vec2((pin ? t - max(from, 0.0) : t - from) * uSpeed, side * reach);
  vTime = t;
  vKind = aKind;
  vSize = vec4((to - from) * uSpeed, half_, from, to);
  vTint = aTint.rgb;
  vJoined = aTint.w < 100.0 ? aTint.w : 0.0;
  gl_Position = onScreen(vPlace);
}
"""

        const val STRAND_FRAGMENT = """
in vec2 vAt;
in vec2 vPlace;
in float vTime;
flat in vec4 vKind;
flat in vec4 vSize;
flat in vec3 vTint;
flat in float vJoined;
out vec4 oColor;
uniform sampler2D uBrushed;
uniform vec2 uSize;
uniform vec3 uStage, uPlate, uGrain, uResting;
uniform float uDark, uDensity, uLight, uEnergy, uClock, uLife, uSpeed, uWay, uLine;
uniform int uLayers;

const vec3 LAMP = vec3(-0.42, -0.72, 0.62);

vec3 metalAt(vec2 at) {
  vec2 px = uStage.xy + at * uStage.z;
  float brushed = texture(uBrushed, vec2(px.x, uSize.y - px.y) / uSize).r - 0.5;
  return plateSurface(uPlate, uGrain, uDark, 0.0, at * uStage.z / uLight, brushed, 0.0);
}

void main() {
  float half_ = vSize.y, len = vSize.x;
  float dot_ = uDensity / uStage.z;
  float pixel = 1.0 / uStage.z;
  float along = vAt.x, across = vAt.y;
  // Distância até o contorno da nota: uma cápsula. A ponta da gota, larga, fica dentro da duração, para só encostar no fio com o som.
  float tip = vKind.x == 2.0 ? min(half_, len) : 0.0, tail = len;
  if (vJoined == 1.0 || vJoined == 3.0) tip = -1e3;
  if (vJoined > 1.5) tail = 1e3;
  float beyond = along - clamp(along, tip, tail);
  vec2 q = vec2(beyond, across);
  float edge = length(q) - half_;
  float past = max(-vTime, 0.0);
  float worn = clamp(past / uLife, 0.0, 1.0);
  // Rio acima a matéria surge aos poucos; cortada na linha do texto, cada nota apareceria de uma vez.
  float room = smoothstep(-0.02, vPlace.y < uLine ? 0.34 : 0.10, freeSpace(vPlace));
  if (room <= 0.0) discard;

  // A cor sobe pela nota a partir do fio, desde que ela começou a soar; o que já passou guarda a cor e vai perdendo.
  float since = max(-vSize.z, 0.0);
  float sounding = step(vSize.z, 0.0) * step(-0.03, vSize.w);
  float climbed = 1.0 - smoothstep(0.0, 0.10, vTime - since * 1.6);
  float glow = vTime > 0.0 ? sounding * climbed : 1.0 - 0.45 * worn;
  // Nenhuma cor antes do som.
  glow *= uEnergy * smoothstep(0.0, 0.02, -vSize.z);
  float awake = sounding * vKind.y * exp(-abs(vTime) * 3.0);
  float material = vKind.x;
  float below_ = half_;  // meia largura da sombra
  vec3 up = normalize(LAMP);
  vec3 c = vec3(0.0);
  float a = 0.0;
  vec2 fall = vec2(0.30, 0.62) * dot_ * 3.0;

  if (material < 0.5) {
    // Areia: um cordão alto no meio, com a borda solta, que se desfaz rio abaixo.
    float body = clamp(-edge / half_, 0.0, 1.0);
    float loose = worn * 1.25;
    float spread = half_ * (1.0 + 1.6 * worn);
    float edge2 = length(q) - spread;
    float full = 1.0 - smoothstep(-1.8 * dot_, 1.6 * dot_, edge2);
    full *= 1.0 - smoothstep(0.05, 1.0, loose + 0.30 * noise2(vAt / dot_ / 5.0));
    vec2 cells = vAt / (dot_ * 1.06);
    vec3 g = sandSkin(cells + vKind.w * 7.0, full, uDark > 0.5 ? 1.12 : 1.65, uLayers);
    float lean = clamp(across / spread, -1.0, 1.0);
    vec3 n = normalize(vec3(beyond / half_, lean, 0.35 + sqrt(max(0.0, 1.0 - lean * lean))));
    // A normal está nos eixos da nota: ao longo sobe na tela, através vai para a direita.
    float light = max(dot(vec3(n.y, -n.x, n.z), up), 0.0);
    float thick = (1.0 - smoothstep(-1.2 * dot_, 0.8 * dot_, edge)) * (1.0 - smoothstep(0.0, 0.22, worn));
    vec3 base = mix(uResting * (uDark > 0.5 ? 0.62 : 0.95), mix(uGrain, vTint, 0.92), glow);
    float bead = 0.58 + 0.50 * g.y + 0.38 * g.z;
    float shine = uDark > 0.5 ? 0.24 + 1.05 * light : 0.50 + 0.75 * light;
    c = base * shine * mix(0.42, bead, g.x) * (1.0 + 0.5 * awake);
    c += step(0.95, g.y) * g.x * light * (uDark > 0.5 ? 0.22 : 0.35) * mix(vec3(1.0), base, 0.4);
    a = max(g.x * step(1e-3, full), thick);
  } else if (material < 1.5) {
    // Cabo de aço: três fios torcidos, com o brilho correndo na torção.
    float w = max(half_ * (1.0 - 0.75 * worn), 1.1 * dot_);
    float inside = length(vec2(beyond, across)) - w;
    a = (1.0 - smoothstep(-pixel, pixel, inside)) * (1.0 - smoothstep(0.55, 1.0, worn));
    float lean = clamp(across / w, -1.0, 1.0);
    float turn = asin(lean) / 3.14159265;
    float lay = fract((along / w) * 0.19 + turn + vKind.w * 0.1);
    float strand = sin(lay * 3.14159265);
    float z = sqrt(max(0.0, 1.0 - lean * lean));
    vec3 n = normalize(vec3(lean + 0.55 * cos(lay * 3.14159265), 0.45 * cos(lay * 3.14159265), 0.3 + z));
    float light = max(dot(vec3(n.x, -n.y, n.z), up), 0.0);
    float spec = pow(max(dot(vec3(n.x, -n.y, n.z), normalize(up + vec3(0.0, 0.0, 1.0))), 0.0), 26.0);
    vec3 steel = uDark > 0.5 ? vec3(0.115, 0.118, 0.122) : vec3(0.27, 0.28, 0.30);
    vec3 base = mix(steel, uDark > 0.5 ? vTint * 0.95 : mix(vTint, vec3(0.05), 0.08), glow);
    c = base * (0.18 + 1.05 * light) * (0.40 + 0.60 * strand);
    c += spec * strand * mix(vec3(0.42), vTint + 0.25, 0.6 * glow) * (uDark > 0.5 ? 0.75 : 0.9);
    c *= 1.0 + 0.6 * awake;
  } else if (material < 2.5) {
    // Água: um fio largo que a tensão da superfície arredonda. Ela entorta os riscos do metal embaixo e junta a luz na beira.
    float swim = along * 9.0 + vKind.w;
    float ripple = 0.55 * (noise2(vec2(swim, uClock * 1.7)) - 0.5) * clamp(across / half_ * 2.0, -1.0, 1.0);
    ripple += 0.45 * (noise2(vec2(swim * 2.3, 9.0 - uClock * 2.6)) - 0.5);
    // Emendada, ela se estreita até a cintura, igual dos dois lados da emenda, e não passa dela.
    float waist = min(tip < 0.0 ? along : 1e3, tail > 1e2 ? len - along : 1e3);
    if (waist < 0.0) discard;
    float whole = smoothstep(0.0, 1.2 * half_, waist);
    float w = mix(0.036, half_ * (1.0 + ripple * (0.30 + awake * 1.1)), whole) * (1.0 - 0.55 * worn);
    // Ao ir embora o fio de água se estrangula e vira uma fila de gotas redondas, que encolhem até sumir.
    float bead = 0.5 + 0.5 * cos((along / max(half_, 0.02) * 0.30 + 0.35 * noise2(vec2(along * 5.0, vKind.w)) + vKind.w * 0.1) * 6.2831853);
    float drop = bead * 1.9 - 0.42 - 1.48 * smoothstep(0.50, 0.98, worn);
    float neck = sqrt(max(mix(1.0, drop, smoothstep(0.12, 0.52, worn)), 0.0));
    w *= neck;
    below_ = mix(0.036, half_, whole) * min(neck, 1.0);
    float inside = length(vec2(beyond, across)) - w;
    a = (1.0 - smoothstep(-pixel, pixel, inside)) * smoothstep(0.5, 2.0, w / pixel);
    float lean = clamp(length(q) / max(w, 1e-4), 0.0, 1.0);
    float rim = pow(lean, 3.0);
    vec2 way = q / max(length(q), 1e-5);
    // Riscos de luz que correm pela água, como no fundo de um riacho: finos onde duas ondas se cruzam.
    vec2 stream = vec2(across / max(w, 1e-4) * 1.5 + vKind.w, along * 7.0 + uClock * (0.5 + 2.4 * awake));
    vec2 bent = uLayers < 3 ? stream : stream + 0.7 * vec2(noise2(stream * 1.7 + uClock * 0.6), noise2(stream * 1.7 + 31.0 - uClock * 0.5));
    float vein = uLayers < 3 ? 0.0 : 1.0 - abs(2.0 * noise2(bent * vec2(1.6, 1.0)) - 1.0);
    vein = pow(vein, 5.0) * (1.0 - rim) * (0.45 + 0.8 * awake);
    float wave = (noise2(stream * vec2(1.0, 1.6)) - 0.5) * (0.35 + awake * 1.4) * (1.0 - rim);
    // Seção de um fio de água: rasa no meio, íngreme na beira. É a beira que tinge e brilha; no meio se vê o metal.
    vec3 n = normalize(vec3((way * pow(lean, 1.6) * 1.35 + vec2(wave, wave * 0.6)).yx * vec2(1.0, -1.0), 0.18 + sqrt(1.0 - lean * lean)));
    vec3 below = metalAt(vPlace - n.xy * 0.05);
    float gather = smoothstep(0.35, 1.0, dot(n.xy, vec2(0.50, 0.80)));
    // O reflexo da lâmpada é um risco ao longo do fio, que as ondas partem em pedaços.
    float spec = pow(max(dot(normalize(n.xz), vec2(-0.48, 0.877)), 0.0), 220.0);
    spec *= smoothstep(0.35, 0.75, noise2(stream * vec2(0.4, 1.3) + 5.0));
    spec += pow(max(dot(n, normalize(up + vec3(0.0, 0.0, 0.5))), 0.0), 60.0);
    float deep = uDark > 0.5 ? mix(0.07, 1.0, pow(lean, 3.0)) : mix(0.42, 1.0, pow(lean, 2.2));
    vein = pow(vein, 0.55) * vein;
    if (uDark > 0.5) {
      vec3 dye = mix(vec3(0.10, 0.105, 0.11), vTint, 0.92 * glow);
      c = below * mix(1.6, 0.7, rim) + dye * deep * (0.05 + 0.24 * glow);
      c += dye * (gather * (0.35 + 0.75 * glow) + vein * (0.06 + 0.12 * glow));
      c += mix(vec3(0.75), dye, 0.35) * spec * (0.55 + 0.45 * glow);
    } else {
      vec3 dye = mix(vec3(0.62, 0.66, 0.70), 0.04 + 0.84 * vTint / max(max(vTint.r, vTint.g), max(vTint.b, 0.02)), 0.92 * glow);
      c = below * mix(vec3(1.0), dye, deep * 0.95);
      c *= 1.0 - 0.30 * smoothstep(0.55, 0.95, lean) * (1.0 - gather);
      c += mix(vec3(0.6), vTint + 0.35, 0.7 * glow) * (gather * 0.40 + vein * 0.14);
      c = mix(c, vec3(1.0), clamp(spec * 1.3, 0.0, 0.95));
    }
  } else {
    // Rebite: uma cabeça redonda de metal escovado. Ao bater no fio ele crava e a placa treme em anel.
    vec2 at = vec2(across, -along);
    float r = length(at);
    float struck = max(-vSize.z, 0.0);
    float gone = smoothstep(0.10, 0.75, struck);
    float w = half_ * (1.0 - 0.10 * exp(-struck / 0.05) * step(1e-4, struck)) * (1.0 - 0.35 * gone);
    float inside = r - w;
    a = (1.0 - smoothstep(-pixel, pixel, inside)) * (1.0 - gone);
    float dome = clamp(r / w, 0.0, 1.0);
    float lip = smoothstep(0.80, 0.90, dome);
    vec3 n = normalize(vec3(at / max(w, 1e-4) * (0.75 + 1.3 * lip), 0.95));
    float light = max(dot(n, up), 0.0);
    float turn = heading(at);
    float groove = 0.5 + 0.5 * sin(r / dot_ * 2.6);
    // Metal torneado: o brilho forma dois leques, como no fundo de uma panela.
    float fan = pow(abs(cos(turn - 2.1)), 10.0) * smoothstep(0.05, 0.4, dome) * (1.0 - lip);
    float bare = uDark > 0.5 ? 0.115 : 0.52;
    float hit = exp(-struck / 0.10) * step(1e-4, struck) * vKind.z * uEnergy;
    c = vec3(bare, bare * 1.01, bare * 1.03) * (0.30 + 0.95 * light) * (0.90 + 0.14 * groove);
    c += vec3(uDark > 0.5 ? 0.16 : 0.34) * fan * (0.75 + 0.25 * groove);
    c = mix(c, uGrain * (0.45 + 0.75 * light), 0.55 * hit * (uDark > 0.5 ? 1.0 : 0.6));
    if (struck > 0.0) {
      float ring = half_ * 1.05 + struck * 0.55;
      float band = (r - ring) / (0.012 + struck * 0.03);
      float wave = exp(-band * band) * band * exp(-struck / 0.20) * vKind.z * uEnergy;
      float side = dot(at / max(r, 1e-4), vec2(-0.5, -0.86));
      float shine = wave * side * 1.6;
      vec3 light_ = uDark > 0.5 ? vec3(0.30) : vec3(1.0);
      float ra = clamp(abs(shine), 0.0, uDark > 0.5 ? 0.55 : 0.45) * (1.0 - a);
      c = mix(shine > 0.0 ? light_ : vec3(0.0), c, step(0.5, a));
      a = max(a, ra);
    }
  }
  // Sombra curta: a matéria está pousada na placa, e não pintada nela.
  vec2 lifted = vec2(beyond, across) + vec2(fall.y, -fall.x) * (material > 1.5 && material < 2.5 ? 0.6 : 1.0);
  float shadow = 0.0;
  if (material > 2.5) lifted = vec2(along, across) + vec2(fall.y, -fall.x) * 1.4;
  float dark_ = 1.0 - smoothstep(-1.5 * dot_, 3.5 * dot_, length(lifted) - below_ * (1.0 - 0.6 * worn));
  shadow = dark_ * (uDark > 0.5 ? 0.62 : 0.30) * (1.0 - smoothstep(0.0, 0.5, worn)) * (1.0 - a);
  if (material > 2.5) shadow *= 1.0 - smoothstep(0.0, 0.5, max(-vSize.z, 0.0));
  a *= room;
  oColor = vec4(toScreen(c, gl_FragCoord.xy) * a, a + shadow * room * (1.0 - a));
}
"""

        const val CORD_VERTEX = """
uniform float uDensity, uDark;
uniform vec4 uRopeTint[128];
out float vSide;
out vec4 vTint;
void main() {
  float part = float(gl_VertexID >> 1) / 255.0;
  float x = (mix(uWire.x, uWire.y, part) - uStage.x) / uStage.z;
  float y = uLine + ropeAt(x);
  float d = 0.004;
  vec2 along = normalize(vec2(2.0 * d, ropeAt(x + d) - ropeAt(x - d)));
  vSide = (gl_VertexID & 1) == 0 ? -1.0 : 1.0;
  int i = int(part * 127.0);
  vTint = uRopeTint[i];
  vec2 at = vec2(x, y) + vec2(-along.y, along.x) * vSide * 7.0 * uDensity / uStage.z;
  gl_Position = onScreen(at);
}
"""

        /** Fio de aço: uma beira clara, uma escura e a sombra embaixo. Onde uma nota encosta ele pega a cor dela. */
        const val CORD_FRAGMENT = """
in float vSide;
in vec4 vTint;
out vec4 oColor;
uniform float uDensity, uDark, uEnergy;
void main() {
  float d = vSide * 7.0;
  float w = 0.95 + 0.55 * vTint.a;
  float pixel = 1.0 / uDensity;
  float a = 1.0 - smoothstep(w - pixel * 0.6, w + pixel * 0.6, abs(d));
  float n = clamp(d / w, -1.0, 1.0);
  float light = clamp(0.62 - 0.75 * n, 0.0, 1.0);
  vec3 steel = uDark > 0.5 ? vec3(0.42, 0.42, 0.40) : vec3(0.16, 0.17, 0.18);
  vec3 c = steel * (0.25 + light) + pow(clamp(1.0 - abs(n + 0.35), 0.0, 1.0), 4.0) * (uDark > 0.5 ? 0.30 : 0.55);
  vec3 hot = vTint.rgb * (0.55 + 0.8 * light) + 0.10 * light;
  c = mix(c, hot, vTint.a * uEnergy);
  float shadow = (1.0 - smoothstep(0.4, 3.6, abs(d - 2.0))) * (uDark > 0.5 ? 0.65 : 0.28) * (1.0 - a);
  oColor = vec4(toScreen(c, gl_FragCoord.xy) * a, a + shadow);
}
"""

        const val PIN_VERTEX = """
uniform vec2 uPin;  // o lugar, em pixels, e o tamanho, de 0 a 1
uniform float uDensity;
out vec2 vAt;
void main() {
  vAt = (vec2(gl_VertexID & 1, gl_VertexID >> 1) * 2.0 - 1.0) * 14.0;
  gl_Position = onScreen(vec2((uPin.x - uStage.x) / uStage.z, uLine) + vAt * uDensity / uStage.z);
}
"""

        /** O pino de aço em que o fio está amarrado, visto de cima: a cabeça redonda, com a luz do alto à esquerda, e a sombra. */
        const val PIN_FRAGMENT = """
in vec2 vAt;
out vec4 oColor;
uniform vec2 uPin;
uniform float uDensity, uDark;
void main() {
  float size = 4.6 * uPin.y;
  float pixel = 1.0 / uDensity;
  vec2 n = vAt / size;
  float cover = 1.0 - smoothstep(size - pixel * 0.6, size + pixel * 0.6, length(vAt));
  float high = sqrt(max(0.0, 1.0 - dot(n, n)));
  float sun = max(dot(normalize(vec3(n * 0.85, high + 0.30)), normalize(vec3(-0.40, -0.62, 0.675))), 0.0);
  float base = uDark > 0.5 ? 0.14 : 0.42;
  float c = base * (0.12 + sun) + (uDark > 0.5 ? 0.34 : 0.55) * pow(sun, 24.0);
  float fall = 1.0 - smoothstep(size * 0.4, size + 4.5, length(vAt - vec2(1.5, 3.0) * uPin.y));
  float shadow = fall * (uDark > 0.5 ? 0.80 : 0.36) * uPin.y * (1.0 - cover);
  oColor = vec4(toScreen(vec3(0.97, 0.985, 1.0) * c, gl_FragCoord.xy) * cover, cover + shadow);
}
"""

        const val SPRAY = """
struct Grain { vec4 place; vec4 speed; vec4 tint; };  // x, y, altura, idade | velocidade, duração | cor, tamanho
layout(std430, binding = 0) buffer Grains { Grain grains[]; };
uniform int uFrame, uReset, uContactCount;
uniform float uDt, uEnergy, uForce, uMoved;
uniform vec4 uContacts[16];
uniform vec4 uContactTints[16];
uniform vec3 uTouch;
void main() {
  uint i = gl_GlobalInvocationID.x;
  uint s = pcg(i * 1973u + uint(uFrame) * 26699u);
  vec4 g = grains[i].place, v = grains[i].speed, c = grains[i].tint;
  if (uReset == 1) { g = vec4(0.0, 0.0, 0.0, -1.0); v = vec4(0.0); c = vec4(0.0); }
  if (g.w < 0.0) {
    if (uContactCount == 0) { grains[i].place = g; return; }
    int k = min(int(rand(s) * float(uContactCount)), uContactCount - 1);
    vec4 hit = uContacts[k];
    if (rand(s) < hit.y * uDt * 5.0 * float(uContactCount) / 3.0) {
      float metal = step(2.5, hit.z), water = step(1.5, hit.z) * (1.0 - metal);
      float wide = mix(0.030, 0.065, water);
      float x = hit.x + (rand(s) + rand(s) - 1.0) * wide;
      float push = (0.25 + 1.5 * hit.w) * uForce;
      float turn = (rand(s) - 0.5) * mix(1.5, 2.8, metal);
      g = vec4(x, uLine + ropeAt(x) + 0.004, 0.002, 0.0);
      // A maior parte segue rio abaixo; um pouco espirra para cima do fio.
      float down = rand(s) < 0.84 ? 1.0 : -0.6;
      float run = (0.16 + 0.55 * rand(s) * rand(s)) * (0.6 + push);
      v = vec4(sin(turn) * run, uSpeed * 0.55 + cos(turn) * run * down, (0.15 + 0.65 * rand(s)) * (0.4 + push), mix(0.5, 2.4, rand(s)));
      c = vec4(uContactTints[k].rgb, mix(1.0, 0.8, metal));
    }
  } else {
    g.y += uMoved;
    if (g.z > 0.0) { v.z -= 3.6 * uDt; } else { v.xy *= exp(-uDt * 4.2); }
    vec2 d = g.xy - uTouch.xy;
    float near = exp(-dot(d, d) / 0.020) * uTouch.z;
    if (near > 0.05) v.xy += normalize(d + 1e-4) * near * uDt * 14.0;
    vec2 outward;
    uint own = pcg(i * 7919u + 13u);
    // Cada grão para a uma distância do texto: todos na mesma, eles formariam um risco ao longo dele.
    float berth = 0.02 + 0.12 * rand(own);
    for (int n = 0; n < uCoveredCount; ++n) {
      float inside = buried(g.xy, uCovered[n], outward);
      if (inside > -berth) v.xy += outward * uDt * 6.0;
      // Embaixo de um texto que acabou de chegar, some logo.
      g.w += uDt * 60.0 * max(inside, 0.0);
    }
    g.xyz += v.xyz * uDt;
    if (g.z < 0.0) { g.z = 0.0; v.z = v.z < -0.2 ? -v.z * 0.3 : 0.0; }
    // Sem som o grão não envelhece: fica onde caiu.
    g.w += uDt * uEnergy;
    if (g.w > v.w) g.w = -1.0;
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
uniform vec3 uResting;
uniform float uGrain, uDark, uEnergy;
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
  float r1 = rand(s), r2 = rand(s), r3 = rand(s), r4 = rand(s);
  float up = aPlace.z, left = 1.0 - aPlace.w / aSpeed.w;
  float size = uGrain * mix(0.75, 1.7, r1 * r1 * r1) * (1.0 + up * 1.6) * smoothstep(0.0, 0.35, left) * aTint.w;
  vec2 px = uStage.xy + aPlace.xy * uStage.z;
  if (uShadow > 0.5) {
    px += vec2(0.35, 0.75) * uGrain * 0.55 + vec2(0.30, 0.62) * up * uStage.z * 0.42;
    size *= 1.0 + up * 3.0;
    vColor = vec3(0.0);
    vAlpha = (uDark > 0.5 ? 0.60 : 0.22) / (1.0 + up * 26.0);
  } else {
    px.y -= up * uStage.z * 0.34;
    vColor = mix(uResting, aTint.rgb, (0.35 + 0.65 * smoothstep(0.1, 0.6, left)) * uEnergy) * mix(0.70, 1.20, r4);
    vAlpha = 1.0;
  }
  putGrain(px, uSize, size, uDark > 0.5 ? mix(1.0, 1.4, r2) : mix(2.2, 5.0, r2 * r2), r3 * 6.2831853, r2 * 6.2831853);
}
"""
    }
}
