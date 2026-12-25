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
import kotlin.math.hypot
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow

/**
 * Constelação: a melodia liga estrelas de areia sobre um mapa celeste gravado na placa.
 *
 * Cada nota corre por um fio até a estrela dela e a acende; quando a frase volta, volta pelo mesmo caminho ([StarMap]). O baixo e a
 * harmonia deixam a via láctea. No fim sobra o retrato, que só aquela música tem. Quem chega no meio vê o que já passou se desenhar
 * depressa, e segue dali. Enquanto a melodia não entra, a voz mais aguda acende as estrelas que serão dela, sem deixar nada no retrato.
 * Sem partitura, o caminho se faz na hora, e as estrelas velhas se apagam devagar.
 *
 * Enquanto a música toca o céu inteiro responde: a nota levanta um anel de areia na estrela dela, a batida corre pelos fios a partir
 * dali, o que acompanha a melodia risca arcos em volta do meio ([StarTrails]) e o espectro acende a via láctea. Nada disso fica no
 * retrato.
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

    /** Quem canta no lugar da melodia, a estrela em que está e há quanto tempo chegou nela. */
    private var guest = -1
    private var guestId = -1
    private var guestMidi = 0f
    private var sinceGuest = 10f

    // Com que cara o céu está na placa de vídeo. Mudou alguma coisa, ele é montado de novo.
    private var loaded: StageTheme? = null
    private var loadedQuality = 1f
    private var loadedTranspose = 0
    private val threads = ThreadSize()

    private val guard = FlashGuard()
    private val arcs = StarTrails()

    /** A estrela que cantou por último: é dela que a batida sai. */
    private var singer = -1
    private var sinceBeat = 10f

    /** Quanto o céu está aberto, com a mola que o abre no drop. */
    private var spread = 1f
    private var spreadSpeed = 0f
    private var loudest = 0.25f
    private var hat = -1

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
        loaded = null
    }

    override fun draw(frame: SoundFrame, settings: StageSettings, framebuffer: Int) {
        val dt = settings.pace(frame)
        space.fit(settings, width, height, bleeds = false)
        val loud = frame.level > 0.01f
        energy += ((if (loud) 1f else 0f) - energy) * (1f - exp(-dt / if (loud) 0.18f else 0.9f))
        val song = frame.score
        sky.step(dt)
        val hit = beats >= 0 && frame.beatCount != beats && loud
        beats = frame.beatCount
        if (hit) hop = min(1f, 0.55f + 0.45f * frame.bass)
        hop *= exp(-dt / 0.10f)
        val calm = if (settings.reduced) 0.25f else 1f
        openSky(frame, settings, calm, dt)
        val moving = if (song != null) followSong(frame, song, settings, dt) else followPlaying(frame, settings, dt)
        sinceBeat += dt
        if (hit) {
            sinceBeat = 0f
            sky.beat(singer, (0.75f + 0.25f * frame.bass) * if (settings.reduced) 0.5f else 1f)
        }
        listen(frame, dt)
        arcs.follow(frame, settings, sky, dt)
        // O que já está no céu clareia no forte e se recolhe no fraco. Terminada a música, vale a luz do retrato.
        val wanted = if (loud) 0.62f + 0.55f * frame.level.pow(0.5f) else 1f
        sky.loud += (wanted - sky.loud) * (1f - exp(-dt / if (wanted > sky.loud) 0.06f else 0.35f))
        quiet = if (loud || moving || settings.touchForce > 0f) 0f else quiet + dt
        fresh = false
        sky.draw(settings, space, warmth, hop * calm, frame.mutedTracks, framebuffer)
    }

    /** A subida recolhe o céu e o faz girar; no drop a mola o abre, e um anel varre a placa do meio para fora. */
    private fun openSky(frame: SoundFrame, settings: StageSettings, calm: Float, dt: Float) {
        if (sections >= 0 && frame.sectionCount != sections && frame.section == SectionKind.DROP) {
            swell = 1f
            sky.burst = 0f
            spreadSpeed += 2.5f * calm
        }
        sections = frame.sectionCount
        swell *= exp(-dt / 0.55f)
        sky.burst += dt * 1.9f
        sky.burstForce = guard.limit(swell, dt, settings.reduced)
        val wanted = 1f - GATHER * frame.build.pow(1.4f) * calm
        spreadSpeed += ((wanted - spread) * 70f - spreadSpeed * 7f) * dt
        spread = (spread + spreadSpeed * dt).coerceIn(0.5f, 1.12f)
        sky.spread = spread
        sky.turn = (1f - spread) * 1.3f
    }

    /** O espectro que acende a via láctea, e o prato que faz a poeira cintilar. */
    private fun listen(frame: SoundFrame, dt: Float) {
        sky.clock = (sky.clock + dt * energy) % 600f
        val top = frame.bands.max()
        loudest = max(max(top, 0.25f), loudest * exp(-dt / 3f))
        val loud = frame.level > 0.01f
        for (b in sky.bands.indices) {
            val wanted = if (loud) (frame.bands[b] / loudest).pow(2.2f) * min(1f, 0.35f + loudest) else 0f
            sky.bands[b] += (wanted - sky.bands[b]) * (1f - exp(-dt / if (wanted > sky.bands[b]) 0.03f else 0.28f))
        }
        sky.twinkleForce *= exp(-dt / 0.09f)
        for (i in 0 until frame.voiceCount) {
            val v = frame.voices[i]
            if (v.role != Role.DRUMS || v.noise < 0.5f || v.id == hat || v.age > 0.05f) continue
            hat = v.id
            sky.twinkle = (sky.twinkle + 1f) % 512f
            sky.twinkleForce = max(sky.twinkleForce, 0.35f + 0.65f * v.velocity)
        }
    }

    /** A nota [midi] encosta na placa na estrela [star]: grave levanta um anel largo, agudo um anel curto. */
    private fun strike(star: Int, x: Float, y: Float, midi: Float, force: Float, color: LinearColor, settings: StageSettings) {
        singer = star
        val reach = 0.11f + 0.21f * ((84f - midi) / 48f).coerceIn(0f, 1f)
        sky.touch(x, y, (0.25f + 0.75f * force) * if (settings.reduced) 0.5f else 1f, color, reach)
        // Em música sem bateria é a própria nota que corre pelos fios.
        if (sinceBeat > 1f) sky.beat(star, 0.40f + 0.50f * force)
    }

    private fun followSong(frame: SoundFrame, song: SongScore, settings: StageSettings, dt: Float): Boolean {
        if (song !== score || walk != null) {
            score = song
            map = StarMap(song)
            walk = null
            shown = 0f
            sounding = -1
            singer = -1
            guest = -1
            loaded = null
            sky.forget()
        }
        val stars = map!!
        val size = scale(stars, space.right - space.left, space.bottom - space.top)
        val dp = size / settings.density
        sky.zoom = size / space.unit
        if (changed(settings) || loadedTranspose != frame.transpose) {
            remember(settings)
            loadedTranspose = frame.transpose
            val most = scale(stars, space.width.toFloat(), space.height.toFloat()) / settings.density
            sky.load(stars, song, settings.theme, dp, most, frame.transpose)
            threads.made(dp)
        } else if (threads.due(dp, dt)) {
            sky.relink(stars, settings.theme, dp, frame.transpose)
            threads.made(dp)
        }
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
        // Tempo de verdade: com efeitos reduzidos a cena anda na metade da velocidade, e a música não.
        sinceGuest += frame.delta
        val alone = last < 0 || frame.tick > song.end[stars.note[last]] + 2 * Song.PPQ
        if (alone && !over && frame.phase.sounds) lend(frame, stars, settings)
        return abs(behind) > 1e-4f || abs(wanted - warmth) > 0.01f || threads.waiting
    }

    /** Acende a estrela da nota [last] da melodia na medida em que ela soa, e manda o grão para a próxima. */
    private fun light(frame: SoundFrame, song: SongScore, stars: StarMap, last: Int, settings: StageSettings) {
        val s = stars.star[last]
        // Em um céu cheio, a estrela pode ser emprestada de outra altura. Quem soa é a nota.
        val midi = song.pitch[stars.note[last]] + frame.transpose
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
        strike(s, stars.x[s], stars.y[s], midi.toFloat(), song.velocity[stars.note[last]], settings.theme.note(midi.toDouble()), settings)
        if (!follows || last + 1 >= stars.note.size) return
        val t = stars.star[last + 1]
        if (t == s) return
        val seconds = (song.start[stars.note[last + 1]] - song.start[stars.note[last]]) / (frame.bpm / 60.0 * Song.PPQ)
        sky.run(stars.x[s], stars.y[s], stars.x[t], stars.y[t], seconds.toFloat(), settings.theme.note(midi.toDouble()))
    }

    /** Sem melodia, a voz mais aguda que soa passeia pelas estrelas da altura dela. */
    private fun lend(frame: SoundFrame, stars: StarMap, settings: StageSettings) {
        var high: SoundVoice? = null
        for (i in 0 until frame.voiceCount) {
            val v = frame.voices[i]
            if (v.role == Role.DRUMS || v.noise > 0.5f || v.releasing || v.level < 0.02f) continue
            if (high == null || v.hz > high.hz) high = v
        }
        if (high == null || stars.size == 0) return
        val midi = Pitch.hzToMidi(high.hz).toFloat()
        val same = guest >= 0 && high.id == guestId && abs(midi - guestMidi) < 0.7f
        if (!same && sinceGuest > 0.09f) {
            val before = guest
            guest = starFor(stars, midi - frame.transpose, before)
            guestId = high.id
            guestMidi = midi
            sinceGuest = 0f
            val color = settings.theme.frequency(high.hz)
            strike(guest, stars.x[guest], stars.y[guest], midi, high.velocity, color, settings)
            if (before >= 0) sky.run(stars.x[before], stars.y[before], stars.x[guest], stars.y[guest], 0.20f, color)
        }
        if (guest >= 0) sky.shine(guest, 0.45f + 0.55f * high.level)
    }

    /** A estrela que combina com [midi]: primeiro a mesma nota, em qualquer oitava; entre iguais, a mais perto de [before]. */
    private fun starFor(stars: StarMap, midi: Float, before: Int): Int {
        var best = 0
        var least = Float.MAX_VALUE
        for (s in 0 until stars.size) {
            if (s == before && stars.size > 1) continue
            val away = abs(stars.pitch[s] - midi)
            val fold = abs((away + 6f) % 12f - 6f)
            val far = if (before < 0) hypot(stars.x[s], stars.y[s]) else hypot(stars.x[s] - stars.x[before], stars.y[s] - stars.y[before])
            val cost = fold + 0.02f * away + 0.6f * far
            if (cost < least) { least = cost; best = s }
        }
        return best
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

    private fun changed(s: StageSettings) = loaded != s.theme || abs(loadedQuality - s.quality) > 0.09f

    private fun remember(s: StageSettings) {
        loaded = s.theme
        loadedQuality = s.quality
        // Com menos qualidade, menos grãos, e cada um maior.
        sky.detail = 0.25f + 0.75f * s.quality.coerceIn(0f, 1f)
    }

    private fun followPlaying(frame: SoundFrame, settings: StageSettings, dt: Float): Boolean {
        val path = walk ?: Walk().also {
            walk = it
            score = null
            map = null
            singer = -1
            loaded = null
            sky.forget()
        }
        path.gather(dt)
        val dp = space.unit * path.zoom / settings.density
        if (changed(settings)) {
            remember(settings)
            sky.clear(settings.theme)
            path.rewrite(settings, dp)
            path.pourAgain(settings)
            threads.made(dp)
        } else if (threads.due(dp, dt)) {
            path.rewrite(settings, dp)
            threads.made(dp)
        }
        warmth += (0.35f + 0.65f * energy - warmth) * (1f - exp(-dt / 0.5f))
        path.step(frame, settings, dt, dp)
        sky.progress = path.now
        sky.soft = 0.22f
        sky.fades = 1f / path.life
        sky.zoom = path.zoom
        return threads.waiting
    }

    /**
     * Sem partitura: o caminho se faz na hora. A altura da nota escolhe a direção, e a estrela procura o lugar livre mais perto dela:
     * o céu nunca sai do palco nem se embola.
     */
    private inner class Walk {
        var now = 0f

        /** Em quantos segundos uma estrela se apaga: menos quando chegam muitas notas. */
        var life = FORGET

        /** O palco mudou de forma e uma estrela ficou de fora: o céu encolhe até ela caber, e volta quando ela se apaga. */
        var zoom = 1f
            private set
        private val field = StarField(StarSky.SLOTS)
        private val inside = PlaceCost { x, y ->
            val wide = wideness(x)
            val high = highness(y)
            // O meio atrai de leve, e a beira é parede.
            0.5f * (wide * wide + high * high) + 60f * (max(0f, wide - MARGIN) + max(0f, high - MARGIN))
        }
        private var middle = 62f
        private var lastAt = -10f

        /** Segundos de verdade desde a última estrela. O tempo da cena, em [now], corre mais devagar com efeitos reduzidos. */
        private var sinceStar = 10f
        private var pouredAt = -10f
        private var poured = 0
        private var count = 0
        private val ids = IntArray(StarSky.SLOTS)
        private val midis = FloatArray(StarSky.SLOTS)
        private val times = FloatArray(StarSky.SLOTS)
        private val lights = FloatArray(StarSky.SLOTS)

        /** De que estrela vem o fio de cada uma, ou -1. */
        private val tied = IntArray(StarSky.SLOTS)

        /** Altura, força e hora de cada punhado de pó. */
        private val pours = FloatArray(StarSky.POURS * 3)

        /** Em metades da largura e da altura do palco: 1 é a beira. */
        private fun wideness(x: Float) = abs(x) / ((space.right - space.left) / 2f / space.unit)
        private fun highness(y: Float) = abs(y) / ((space.bottom - space.top) / 2f / space.unit)

        fun gather(dt: Float) {
            var far = 0f
            for (k in 0 until StarSky.SLOTS) if (field.alive[k]) far = max(far, max(wideness(field.x[k]), highness(field.y[k])))
            val wanted = min(1f, EDGE / max(far, 1e-3f))
            zoom += (wanted - zoom) * (1f - exp(-dt / if (wanted < zoom) 0.10f else 1.2f))
        }

        /** Escreve de novo as estrelas acesas: mudou a cor delas, a quantidade de grãos ou o tamanho do palco. */
        fun rewrite(settings: StageSettings, dp: Float) {
            for (n in max(0, count - SEEN) until count) write(n % StarSky.SLOTS, settings, dp)
        }

        fun pourAgain(settings: StageSettings) {
            for (n in max(0, poured - StarSky.POURS) until poured) pour(n % StarSky.POURS, settings)
        }

        private fun pour(slot: Int, settings: StageSettings) {
            val midi = pours[slot * 3]
            sky.pour(slot, midi, pours[slot * 3 + 1], settings.theme.note(midi.toDouble()), pours[slot * 3 + 2])
        }

        private fun write(slot: Int, settings: StageSettings, dp: Float) {
            val from = max(0, tied[slot])
            sky.write(
                slot, field.x[slot], field.y[slot], tied[slot], field.x[from], field.y[from], lights[slot], times[slot],
                settings.theme.note(midis[slot].toDouble()), settings.theme.note(midis[from].toDouble()), dp,
            )
        }

        fun step(frame: SoundFrame, settings: StageSettings, dt: Float, dp: Float) {
            if (frame.playing) now += dt
            sinceStar += frame.delta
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
                    if (sinceStar < 0.09f || !v.tone && v.age > 0.4f) continue
                    at = place(v, midi, settings, dp)
                }
                sky.shine(at, v.level)
            }
            // A nota mais grave que soa vai deixando pó na via láctea.
            if (low != null && now - pouredAt > POUR_EVERY) {
                pouredAt = now
                val slot = poured++ % StarSky.POURS
                pours[slot * 3] = Pitch.hzToMidi(low.hz).toFloat()
                pours[slot * 3 + 1] = low.level
                pours[slot * 3 + 2] = now
                pour(slot, settings)
            }
            val wanted = if (count > SEEN) min(FORGET, now - times[(count - SEEN) % StarSky.SLOTS]) else FORGET
            life += (wanted - life) * (1f - exp(-dt / 0.8f))
        }

        private fun place(v: SoundVoice, midi: Float, settings: StageSettings, dp: Float): Int {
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
            val strong = if (v.tone) max(0.6f, v.velocity) else v.velocity
            lights[slot] = (strong.pow(1.5f) * 0.7f + 0.45f * ((72f - midi) / 40f).coerceIn(-0.3f, 1f)).coerceIn(0.08f, 1f)
            val linked = count > 0 && now - lastAt < life * 0.6f
            tied[slot] = if (linked) before else -1
            sky.free(slot)
            write(slot, settings, dp)
            val color = settings.theme.frequency(v.hz)
            strike(slot, field.x[slot], field.y[slot], midi, v.velocity, color, settings)
            if (linked) sky.run(field.x[before], field.y[before], field.x[slot], field.y[slot], 0.20f, color)
            lastAt = now
            sinceStar = 0f
            count++
            return slot
        }
    }

    override fun destroy() = sky.delete()

    companion object {
        private const val FIT = 0.90f

        /** Quanto o céu encolhe no alto da subida. */
        private const val GATHER = 0.34f

        /** Pixels por unidade do mapa em uma área de [width] por [height]: a figura cresce até encostar na margem mais próxima. */
        private fun scale(stars: StarMap, width: Float, height: Float) =
            FIT * min(width / 2f / stars.halfWidth, height / 2f / stars.halfHeight)

        /** Folga depois do fim, para o último grão assentar. */
        private const val AFTER = 0.25f

        /** Sem partitura: quantas estrelas ficam acesas, em quantos segundos cada uma se apaga e a folga que ela pede em volta. */
        private const val SEEN = 24
        private const val FORGET = 26f
        private const val ROOM = 0.27f
        private const val MARGIN = 0.86f

        /** Até onde uma estrela acesa pode estar sem o céu encolher por ela, em metades do palco. */
        private const val EDGE = 0.95f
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
            val size = scale(stars, width.toFloat(), height.toFloat())
            sky.zoom = size / space.unit
            sky.load(stars, score, theme, size / density, most = size / density, transpose = 0)
            sky.progress = 1f + AFTER
            sky.draw(settings, space, warmth = 1f, hop = 0f, mutedTracks = 0, framebuffer)
            sky.delete()
        }
    }
}

/**
 * Um fio tem tantos grãos quantos o comprimento dele pede. A gaveta que sobe muda o tamanho do céu a cada quadro, e só vale refazer os
 * fios quando ela para: até lá os grãos deles ficam um pouco mais juntos, ou mais afastados.
 */
private class ThreadSize {
    private var made = 1f
    private var last = 1f
    private var still = 0f

    /** Os fios ainda não são os do tamanho de agora. */
    val waiting: Boolean get() = abs(last / made - 1f) > 0.08f

    /** Os fios acabam de ser feitos para [dp] por unidade do mapa. */
    fun made(dp: Float) {
        made = dp
        last = dp
        still = 0f
    }

    /** Verdadeiro na hora de refazer os fios para [dp]. */
    fun due(dp: Float, dt: Float): Boolean {
        still = if (abs(dp - last) > 0.002f * last) 0f else still + dt
        last = dp
        return waiting && still > 0.25f
    }
}

/**
 * Rastros de estrela, como em uma foto de longa exposição: cada nota que acompanha a melodia (ou qualquer nota, quando não há partitura)
 * gira em volta do meio do céu e risca arcos da cor dela. Grave corre por fora, em arcos largos e lentos; agudo, por dentro, em arcos
 * finos e rápidos. Quando ela para, o rastro se apaga.
 */
internal class StarTrails {
    private val midis = FloatArray(StarSky.TRAILS) { -99f }
    private var loudest = 0.1f

    fun follow(frame: SoundFrame, settings: StageSettings, sky: StarSky, dt: Float) {
        val lead = frame.score?.let { score -> score.melody.firstOrNull()?.let { score.role(it) } }
        val longest = if (lead == null) 1.7f else 1.0f
        var count = 0
        for (t in midis.indices) sky.trails[t * 4 + 1] *= exp(-frame.delta / 0.45f)
        loudest = max(0.1f, loudest * exp(-frame.delta / 4f))
        for (i in 0 until frame.voiceCount) if (frame.voices[i].role != Role.DRUMS) loudest = max(loudest, frame.voices[i].level)
        for (i in 0 until frame.voiceCount) {
            val v = frame.voices[i]
            if (v.role == Role.DRUMS || v.role == lead || v.noise > 0.5f || v.level < 0.02f) continue
            val midi = Pitch.hzToMidi(v.hz).toFloat()
            val level = (v.level / loudest).pow(0.6f) * (0.35f + 0.65f * min(1f, frame.level * 3f).pow(0.5f))
            count++
            val t = slotOf(midi, level, sky)
            if (t < 0) continue
            midis[t] = midi
            val high = ((midi - LOWEST) / (HIGHEST - LOWEST)).coerceIn(0f, 1f)
            val at = t * 4
            sky.trails[at] = OUTER + (INNER - OUTER) * high
            if (level > sky.trails[at + 1]) sky.trails[at + 1] += (level - sky.trails[at + 1]) * (1f - exp(-dt / 0.04f))
            val turned = dt * level * (0.45f + 0.90f * high) * (1f + 2.5f * frame.build)
            sky.trails[at + 2] = (sky.trails[at + 2] + turned) % TURN
            sky.trails[at + 3] = min(longest, sky.trails[at + 3] + turned * 1.6f)
            val c = settings.theme.frequency(v.hz)
            sky.trailTints[at] = c.r
            sky.trailTints[at + 1] = c.g
            sky.trailTints[at + 2] = c.b
            sky.trailTints[at + 3] = high
        }
        if (count > 0) sky.fan += (0.42f / (count * count) - sky.fan) * (1f - exp(-dt / 0.6f))
    }

    /** O rastro que já é desta altura ou o mais apagado, se ele for mais fraco do que [level]; senão, -1. */
    private fun slotOf(midi: Float, level: Float, sky: StarSky): Int {
        var weakest = 0
        for (t in midis.indices) {
            if (abs(midis[t] - midi) < 0.8f) return t
            if (sky.trails[t * 4 + 1] < sky.trails[weakest * 4 + 1]) weakest = t
        }
        if (sky.trails[weakest * 4 + 1] > level * 0.5f) return -1
        sky.trails[weakest * 4 + 1] = 0f
        sky.trails[weakest * 4 + 3] = 0.55f
        return weakest
    }

    private companion object {
        const val LOWEST = 31f
        const val HIGHEST = 96f
        const val OUTER = 0.93f
        const val INNER = 0.10f
        const val TURN = 6.2831855f
    }
}
