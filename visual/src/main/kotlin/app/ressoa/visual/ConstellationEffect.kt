package app.ressoa.visual

import app.ressoa.engine.SongPhase
import app.ressoa.engine.SongScore
import app.ressoa.theory.Pitch
import app.ressoa.theory.Role
import app.ressoa.theory.SectionKind
import app.ressoa.theory.Song
import app.ressoa.visual.gl.Gl
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.exp
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * Constelação: a melodia liga estrelas de areia sobre um mapa celeste gravado na placa.
 *
 * Cada nota corre por um fio até a estrela dela e a acende; quando a frase volta, volta pelo mesmo caminho ([StarMap]). O baixo e a
 * harmonia deixam a via láctea. No fim sobra o retrato, que só aquela música tem. Quem chega no meio vê o que já passou se desenhar
 * depressa, e segue dali. Sem partitura, o caminho se faz na hora, e as estrelas velhas se apagam devagar.
 */
class ConstellationEffect : GlEffect {
    override val id = EffectId.CONSTELLATION

    private lateinit var gl: Gl
    private lateinit var sky: StarSky
    private var width = 0
    private var height = 0
    private var fresh = true
    private val space = StageSpace()

    private var score: SongScore? = null
    private var map: StarMap? = null
    private var walk: Walk? = null
    private var shown = 0f
    private var sounding = -1

    // Com que cara o céu está na placa de vídeo. Mudou alguma coisa, ele é montado de novo.
    private var loaded: StageTheme? = null
    private var loadedUnit = 0f
    private var loadedQuality = 1f
    private var loadedTranspose = 0

    private var energy = 0f
    private var warmth = 0f
    private var quiet = 0f
    private var hop = 0f
    private var swell = 0f
    private var beats = -1
    private var sections = -1

    override val resting: Boolean get() = !fresh && quiet > 4f

    override fun create(gl: Gl) {
        this.gl = gl
        sky = StarSky(gl)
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
        val loud = frame.level > 0.01f
        energy += ((if (loud) 1f else 0f) - energy) * (1f - exp(-dt / if (loud) 0.18f else 0.9f))
        if (beats >= 0 && frame.beatCount != beats && loud) hop = min(1f, 0.55f + 0.45f * frame.bass)
        beats = frame.beatCount
        hop *= exp(-dt / 0.10f)
        // No drop o céu inteiro salta de uma vez e chove de volta no lugar.
        if (sections >= 0 && frame.sectionCount != sections && frame.section == SectionKind.DROP) swell = 1f
        sections = frame.sectionCount
        swell *= exp(-dt / 0.45f)

        val song = frame.score
        sky.step(dt)
        val moving = if (song != null) followSong(frame, song, settings, dt) else followPlaying(frame, settings, dt)
        quiet = if (loud || moving || settings.touchForce > 0f) 0f else quiet + dt
        fresh = false
        val jump = (hop + 2.2f * swell) * if (settings.reduced) 0.2f else 1f
        sky.draw(settings, space, warmth, jump, frame.mutedTracks, framebuffer)
    }

    private fun followSong(frame: SoundFrame, song: SongScore, settings: StageSettings, dt: Float): Boolean {
        if (song !== score || walk != null) {
            score = song
            map = StarMap(song)
            walk = null
            shown = 0f
            sounding = -1
            loaded = null
        }
        val stars = map!!
        if (changed(settings) || loadedTranspose != frame.transpose) {
            remember(settings)
            loadedTranspose = frame.transpose
            sky.zoom = fitting(space, stars)
            sky.load(stars, song, settings.theme, space.unit / settings.density * sky.zoom, frame.transpose)
        }
        sky.zoom = fitting(space, stars)
        val length = max(1, song.lengthTicks).toFloat()
        val over = frame.phase == SongPhase.ENDING || frame.phase == SongPhase.ENDED
        var now = if (over) 1f + AFTER else (frame.tick / length).toFloat()
        // Com a melodia calada o céu para onde está; quando ela volta, o que faltou se desenha de uma vez.
        val last = noteAt(song, stars, frame.tick)
        val next = min(stars.note.size - 1, last + 1)
        if (!over && next >= 0 && isMuted(frame, song.track[stars.note[next]])) now = min(now, shown)
        // O que já passou se desenha em uns dois segundos; dali em diante a linha anda junto com a música.
        val behind = now - shown
        val step = max(dt * 0.02f, abs(behind) * (1f - exp(-dt / 0.55f)))
        val beat = (frame.bpm / 60.0 * Song.PPQ / length).toFloat().coerceIn(1e-5f, 0.2f)
        shown = if (abs(behind) < beat * 0.06f) now else shown + step.coerceAtMost(abs(behind)) * if (behind < 0) -1f else 1f
        sky.progress = shown
        sky.soft = max(beat * 0.35f, min(0.05f, abs(behind) * 0.35f))
        sky.fades = 0f
        // Terminada, a figura guarda a luz: é o retrato. Em pausa ela esfria.
        val wanted = if (over || now >= 0.999f) 1f else 0.35f + 0.65f * energy
        warmth += (wanted - warmth) * (1f - exp(-dt / 0.5f))
        if (last >= 0 && frame.phase.sounds && !isMuted(frame, song.track[stars.note[last]])) light(frame, song, stars, last, settings)
        return abs(behind) > 1e-4f || abs(wanted - warmth) > 0.01f
    }

    /** Acende a estrela da nota [last] da melodia na medida em que ela soa, e manda o grão para a próxima. */
    private fun light(frame: SoundFrame, song: SongScore, stars: StarMap, last: Int, settings: StageSettings) {
        val s = stars.star[last]
        val midi = stars.pitch[s] + frame.transpose
        var level = 0f
        for (i in 0 until frame.voiceCount) {
            val v = frame.voices[i]
            if (v.role != Role.DRUMS && abs(Pitch.hzToMidi(v.hz) - midi) < 0.6) level = max(level, v.level)
        }
        if (level > 0.01f) sky.shine(s, level)
        if (sounding == last) return
        // Depois de um salto na música, o fio não atravessa o céu: ele só liga notas vizinhas.
        val follows = last == sounding + 1
        sounding = last
        sky.touch(stars.x[s] * sky.zoom, stars.y[s] * sky.zoom, song.velocity[stars.note[last]])
        if (!follows || last + 1 >= stars.note.size) return
        val t = stars.star[last + 1]
        if (t == s) return
        val seconds = (song.start[stars.note[last + 1]] - song.start[stars.note[last]]) / (frame.bpm / 60.0 * Song.PPQ)
        sky.run(stars.x[s], stars.y[s], stars.x[t], stars.y[t], seconds.toFloat(), settings.theme.note(midi.toDouble()))
    }

    private fun isMuted(frame: SoundFrame, track: Int) = frame.mutedTracks ushr track and 1 == 1

    /** A última nota da melodia que já começou em [tick], ou -1. */
    private fun noteAt(song: SongScore, stars: StarMap, tick: Double): Int {
        var low = 0
        var high = stars.note.size
        while (low < high) {
            val mid = (low + high) ushr 1
            if (song.start[stars.note[mid]] <= tick) low = mid + 1 else high = mid
        }
        return low - 1
    }

    private fun changed(s: StageSettings) =
        loaded != s.theme || abs(loadedUnit - space.unit) > 1f || abs(loadedQuality - s.quality) > 0.09f

    private fun remember(s: StageSettings) {
        loaded = s.theme
        loadedUnit = space.unit
        loadedQuality = s.quality
        // Com menos qualidade, menos grãos, e cada um maior.
        sky.detail = 0.25f + 0.75f * s.quality.coerceIn(0f, 1f)
    }

    private fun followPlaying(frame: SoundFrame, settings: StageSettings, dt: Float): Boolean {
        if (changed(settings)) walk = null
        val path = walk ?: Walk().also {
            walk = it
            score = null
            map = null
            remember(settings)
            sky.clear(settings.theme)
        }
        warmth += (0.35f + 0.65f * energy - warmth) * (1f - exp(-dt / 0.5f))
        path.step(frame, settings, dt)
        sky.progress = path.now
        sky.soft = 0.22f
        sky.fades = 1f / path.life
        sky.zoom = 1f
        return false
    }

    /**
     * Sem partitura: o caminho se faz na hora. A altura da nota escolhe a direção, e a estrela procura o lugar livre mais perto dela:
     * o céu nunca sai do palco nem se embola.
     */
    private inner class Walk {
        var now = 0f

        /** Em quantos segundos uma estrela se apaga: menos quando chegam muitas notas. */
        var life = FORGET
        private val field = StarField(StarSky.SLOTS)
        private val inside = PlaceCost { x, y ->
            val wide = abs(x) / ((space.right - space.left) / 2f / space.unit)
            val high = abs(y) / ((space.bottom - space.top) / 2f / space.unit)
            // O meio atrai de leve, e a beira é parede.
            0.5f * (wide * wide + high * high) + 60f * (max(0f, wide - MARGIN) + max(0f, high - MARGIN))
        }
        private var middle = 62f
        private var lastAt = -10f
        private var pouredAt = -10f
        private var poured = 0
        private var count = 0
        private val ids = IntArray(StarSky.SLOTS)
        private val midis = FloatArray(StarSky.SLOTS)
        private val times = FloatArray(StarSky.SLOTS)

        fun step(frame: SoundFrame, settings: StageSettings, dt: Float) {
            if (frame.playing) now += dt
            var low: SoundVoice? = null
            for (i in 0 until frame.voiceCount) {
                val v = frame.voices[i]
                if (v.role == Role.DRUMS || v.noise > 0.5f || v.releasing || v.level < 0.04f) continue
                if (low == null || v.hz < low.hz) low = v
                if (frame.fromFile && v.role != Role.MELODY) continue
                val midi = Pitch.hzToMidi(v.hz).toFloat()
                var at = -1
                for (k in 0 until StarSky.SLOTS) if (ids[k] == v.id + 1 && abs(midis[k] - midi) < 0.7f) at = k
                if (at < 0) {
                    if (now - lastAt < 0.09f || !v.tone && v.age > 0.4f) continue
                    at = place(v, midi, settings)
                }
                sky.shine(at, v.level)
            }
            // A nota mais grave que soa vai deixando pó na via láctea.
            if (low != null && now - pouredAt > POUR_EVERY) {
                pouredAt = now
                sky.pour(poured++ % StarSky.POURS, Pitch.hzToMidi(low.hz).toFloat(), low.level, settings.theme.frequency(low.hz), now)
            }
            val wanted = if (count > SEEN) min(FORGET, now - times[(count - SEEN) % StarSky.SLOTS]) else FORGET
            life += (wanted - life) * (1f - exp(-dt / 0.8f))
        }

        private fun place(v: SoundVoice, midi: Float, settings: StageSettings): Int {
            middle += (midi - middle) * 0.08f
            val before = (count - 1).mod(StarSky.SLOTS)
            val slot = count % StarSky.SLOTS
            if (count >= SEEN) field.alive[(count - SEEN) % StarSky.SLOTS] = false
            if (count == 0) {
                field.put(slot, -1, 0f, 0f)
            } else {
                val heading = ((midi - middle) * 24f + count * 11f) * (PI / 180).toFloat()
                field.grow(slot, before, heading, 0.24f + 0.16f * (now - lastAt).coerceIn(0f, 1.2f), ROOM, inside)
            }
            ids[slot] = v.id + 1
            midis[slot] = midi
            times[slot] = now
            // Nota forte e nota grave fazem estrela maior.
            val light = (v.velocity.pow(1.5f) * 0.7f + 0.45f * ((72f - midi) / 40f).coerceIn(-0.3f, 1f)).coerceIn(0.08f, 1f)
            val linked = count > 0 && now - lastAt < life * 0.6f
            val color = settings.theme.frequency(v.hz)
            val dp = space.unit / settings.density
            sky.write(slot, field.x[slot], field.y[slot], field.x[before], field.y[before], linked, light, now, color, dp)
            sky.touch(field.x[slot], field.y[slot], v.velocity)
            if (linked) sky.run(field.x[before], field.y[before], field.x[slot], field.y[slot], 0.20f, color)
            lastAt = now
            count++
            return slot
        }
    }

    override fun destroy() = sky.delete()

    companion object {
        private const val FIT = 0.90f

        /** Unidades do palco por unidade do mapa: a figura cresce até encostar na margem mais próxima. */
        private fun fitting(space: StageSpace, stars: StarMap): Float {
            val wide = (space.right - space.left) / 2f / space.unit
            val high = (space.bottom - space.top) / 2f / space.unit
            return FIT * min(wide / stars.halfWidth, high / stars.halfHeight)
        }

        /** Folga depois do fim, para o último grão assentar. */
        private const val AFTER = 0.25f

        /** Sem partitura: quantas estrelas ficam acesas, em quantos segundos cada uma se apaga e a folga que ela pede em volta. */
        private const val SEEN = 24
        private const val FORGET = 26f
        private const val ROOM = 0.27f
        private const val MARGIN = 0.86f
        private const val POUR_EVERY = 0.12f

        /**
         * O retrato inteiro de [score], sem som nenhum, em [framebuffer] e em qualquer tamanho. É ele que vira papel de parede.
         *
         * Precisa de um contexto do OpenGL ES 3.1 aberto na thread de quem chama. [density] são os pontos por dp da tela em que a
         * imagem vai aparecer: é ela que dá o tamanho do grão. A mesma música dá sempre a mesma imagem.
         */
        fun portrait(gl: Gl, score: SongScore, theme: StageTheme, width: Int, height: Int, density: Float, framebuffer: Int) {
            val settings = StageSettings().also {
                it.theme = theme
                it.density = density
            }
            val space = StageSpace().apply { fit(settings, width, height, bleeds = false) }
            val stars = StarMap(score)
            val sky = StarSky(gl)
            sky.zoom = fitting(space, stars)
            sky.load(stars, score, theme, space.unit / density * sky.zoom, transpose = 0)
            sky.progress = 1f + AFTER
            sky.draw(settings, space, warmth = 1f, hop = 0f, mutedTracks = 0, framebuffer)
            sky.delete()
        }
    }
}
