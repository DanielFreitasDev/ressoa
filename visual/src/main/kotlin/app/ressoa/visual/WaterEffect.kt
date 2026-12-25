package app.ressoa.visual

import app.ressoa.theory.Pitch
import app.ressoa.theory.Role
import app.ressoa.theory.SectionKind
import kotlin.math.PI
import kotlin.math.abs
import kotlin.math.cos
import kotlin.math.exp
import kotlin.math.hypot
import kotlin.math.ln
import kotlin.math.max
import kotlin.math.min
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.math.sin

/**
 * Água: uma lâmina de água sobre a placa. Cada onda do som é uma fonte de anéis; onde eles se cruzam, as alturas se somam.
 *
 * O shader soma as ondas circulares ponto a ponto e tira da soma a inclinação (que reflete a luz e leva o pó) e a
 * curvatura (que junta ou espalha a luz, como na sombra de uma piscina). Aqui ficam as fontes: onde estão, até onde os anéis já chegaram
 * e em que fase vão. A água não guarda memória entre quadros; as fontes guardam.
 *
 * Quando o som para, a água fica lisa, e o pó que boiava descansa em anéis, onde a última onda o largou.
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
        var wantedSecond = 0f
        var wantedThird = 0f
        var color = LinearColor(1f, 1f, 1f)
        var tinted = 1f

        var note = 0
        var speed = 1f

        /** Some logo, para dar a vaga: apagar de uma vez cortaria os anéis no meio da tela. */
        var hurried = false

        /** Quanto a mais os anéis se apagam com a distância. */
        var loss = 0f
    }

    override val id = EffectId.WATER
    override val source = SOURCE
    override val bleeds = true

    private val sources = Array(SOURCES + 1) { Source() }

    /**
     * A vaga do chimbal de um arquivo do celular, só dele. Em um trecho cheio as ondas do bumbo ocupam quase todas as outras, e
     * disputando com elas ele nunca pingaria.
     */
    private val splash = sources.last()
    private val places = FloatArray(sources.size * 4)
    private val waves = FloatArray(sources.size * 4)
    private val shapes = FloatArray(sources.size * 4)
    private val colors = FloatArray(sources.size * 4)
    private val rings = FloatArray(4)
    private var energy = 0f
    private var quiet = 0f
    private var dropsOwed = 0f
    private var luck = 1
    private var beats = 0
    private var cymbals = 0
    private var crowd = 0

    /** A nota mais forte dos últimos segundos: a música tem trechos baixinhos, e a água os mostra também. */
    private var loudest = 0.05f
    private val lead = MusicLead()
    private val deep = DeepVoice()

    /** A nota mais grave que soa agora, ou 0. */
    private var lowest = 0.0
    private var wave: Source? = null
    private var sinceStone = 9f
    private var sinceSong = 9f

    /** Quanto a fonte mais forte de cada ponto abafa as outras ali: 0 é a soma da física. */
    private var order = 0f

    /** O resto do arranjo, de 0 a 1, e até onde o encrespado dele já andou. */
    private var ruffle = 0f
    private var rufflePhase = 0f
    private var touching = false
    private var touchX = 0f
    private var touchY = 0f

    /** Os anéis de pó da água parada: centro, número de onda, o que ele procura, e a frequência de repouso que já foi vista. */
    private var ringsX = 0f
    private var ringsY = 0f
    private var ringsNumber = 0f
    private var wantedRings = 0f
    private var idleHz = 0.0

    /** Quanto os lugares se achatam em um palco baixo. Sem isto a melodia pingaria na borda dele, embaixo do título. */
    private var depth = 1f

    override val resting: Boolean get() = quiet > 3.5f

    override fun update(frame: SoundFrame, settings: StageSettings, space: StageSpace, uniforms: Uniforms) {
        val dt = settings.pace(frame)
        depth = min(1f, (space.bottom - space.top) / space.unit / TALL)
        var tones = 0
        for (i in 0 until frame.voiceCount) if (frame.voices[i].tone) tones++
        for (s in sources) s.fed = false
        crowd = 0
        lead.update(frame, dt)
        ruffle *= exp(-dt / 0.35f)
        if (lead.active) followMusic(frame, dt, settings, space) else followVoices(frame, tones, dt, settings, space)
        // Muitas ondas do mesmo tamanho por toda parte viram escamas: cada uma passa a mandar perto de onde nasceu.
        val rule = if (lead.active) 2.2f else if (frame.voiceCount > 2) 0.8f else 0f
        order += (rule - order) * (1f - exp(-dt / 0.25f))
        rufflePhase = (rufflePhase + dt * (0.5f + 2.2f * ruffle) * ruffle) % 256f
        touch(settings, space)
        move(dt)

        val loud = frame.level > 0.01f
        energy += ((if (loud) 1f else 0f) - energy) * (1f - exp(-dt / if (loud) 0.18f else 0.9f))
        quiet = if (loud || settings.touchForce > 0f || sources.any { it.used }) 0f else quiet + dt
        leaveRings(frame, loud, dt)
        send(uniforms, settings)
    }

    /**
     * A música inteira não cabe na água: vinte notas dariam um mar picado. Fica o que o ouvido separa, cada um no seu lugar: o baixo
     * solta anéis largos embaixo, sem parar; quem canta pinga em cima, no lugar da altura da nota; o bumbo é um anel que atravessa a
     * tela. O resto do arranjo só encrespa a superfície.
     */
    private fun followMusic(frame: SoundFrame, dt: Float, settings: StageSettings, space: StageSpace) {
        var top = 0f
        var backing = 0f
        lowest = 0.0
        for (i in 0 until frame.voiceCount) {
            val v = frame.voices[i]
            if (v.noise > 0.5f) backing = max(backing, 0.7f * v.level)
            if (v.noise > 0.5f || v.role == Role.DRUMS) continue
            top = max(top, v.level)
            if (!v.releasing && (lowest == 0.0 || v.hz < lowest)) lowest = v.hz
            if (v.role == Role.HARMONY || v.role == Role.PAD || v.role == Role.ARPEGGIO) backing = max(backing, v.level)
        }
        loudest = max(max(top, 0.02f), loudest * exp(-dt / 8f))
        ruffle = max((backing / max(loudest, 0.2f)).coerceAtMost(1f), ruffle)
        deep.update(frame, dt)
        if (lead.dropped) {
            // A onda do drop varre os anéis antigos. Com efeitos reduzidos eles se apagam no passo deles: sumir juntos seria um clarão.
            if (!settings.reduced) for (s in sources) {
                s.key = 0L
                s.hurried = true
            }
            thump(1f, settings, true)
        }
        feedBass(frame, settings)
        sinceStone += dt
        val singer = if (frame.fromFile) null else singer(frame)
        sinceSong = if (singer != null) 0f else sinceSong + dt
        // Sem melodia, ou de um arquivo, em que as notas ouvidas piscam, pinga a nota que manda.
        if (singer != null) feedSinger(singer, settings) else if (sinceSong > 1.5f) feedLead(settings, (top / loudest).pow(0.5f))
        if (frame.beatCount != beats && lead.sinceDrop > 0.15f) thump(frame.beat, settings, false)
        beats = frame.beatCount
        // Um chimbal colado no anterior espera: cortar o pingo no meio daria um salto na água.
        if (frame.cymbalCount != cymbals && (!splash.used || splash.age > 0.2f)) {
            drip(splash, frame.cymbal, space)
            splash.loss = 5f
        }
        cymbals = frame.cymbalCount
    }

    /** De todas as notas da melodia que soam, a que acabou de entrar; num acorde, a de cima. */
    private fun singer(frame: SoundFrame): SoundVoice? {
        var best: SoundVoice? = null
        for (i in 0 until frame.voiceCount) {
            val v = frame.voices[i]
            if (v.releasing || v.noise > 0.5f || v.role != Role.MELODY && v.role != Role.COUNTER) continue
            val b = best
            best = when {
                b == null -> v
                b.role != v.role -> if (v.role == Role.MELODY) v else b
                abs(v.age - b.age) < 0.03f -> if (v.hz > b.hz) v else b
                else -> if (v.age < b.age) v else b
            }
        }
        return best
    }

    private fun feedBass(frame: SoundFrame, settings: StageSettings) {
        if (deep.level <= 0f) return
        var s = find(BASS)
        // Nota nova nasce no centro, atrás dos anéis da anterior, que seguem viagem: nada muda de uma vez na tela inteira.
        if (s != null && (s.note != deep.note || s.tail > 0f)) {
            s.key = 0L
            s = null
        }
        if (s == null) {
            s = start(BASS, waveNumber(deep.hz)) ?: return
            s.note = deep.note
            s.x = 0f
            s.y = BASS_Y
            s.wantedX = s.x
            s.wantedY = s.y
            s.color = settings.theme.frequency(deep.hz)
            s.tinted = 1f
            // O baixo do drop entra uns milésimos depois da onda dele, e os dois têm a mesma cor.
            if (lead.sinceDrop < 0.3f) wave?.color = s.color
        }
        s.fed = true
        val strength = (deep.level / loudest).coerceAtMost(1f).pow(0.5f) * (0.75f + 0.45f * frame.beat)
        s.wantedSteep = (if (frame.section == SectionKind.DROP) 0.66f else 0.50f) * strength
        shape(s, deep.triangle, deep.square, deep.saw)
    }

    private fun feedSinger(v: SoundVoice, settings: StageSettings) {
        val key = 1000L + v.id
        var s = find(key)
        if (s == null) {
            // Em uma passagem rápida o olho não segue cada nota: a pedra seguinte espera a anterior abrir o primeiro anel.
            if (v.age > 0.25f || sinceStone < STONE_GAP) return
            s = stone(key, v.hz, settings) ?: return
        }
        // Outra nota já tomou a vez dela, e os anéis foram embora: voltar a soltá-los deixaria um buraco no meio.
        if (s.tail > 0f) return
        s.fed = true
        s.wantedNumber = waveNumber(v.hz)
        s.wantedSteep = 0.80f * (v.level / loudest).coerceIn(0f, 1f).pow(0.6f)
        shape(s, v.triangle, v.square, v.saw)
    }

    private fun feedLead(settings: StageSettings, strength: Float) {
        if (lead.hz <= 0.0 || strength <= 0f || deep.level > 0f && lead.hz.approx(deep.hz)) return
        val note = lead.midi.toInt()
        var s = find(LEAD)
        if (s != null && (s.note != note || s.tail > 0f)) {
            s.key = 0L
            s = null
        }
        if (s == null) s = stone(LEAD, lead.hz, settings) ?: return
        s.note = note
        s.fed = true
        s.wantedSteep = 0.75f * strength
        shape(s, lead.triangle, lead.square, lead.saw)
    }

    /** Uma pedra cai sempre no mesmo lugar para a mesma nota: grave à esquerda, agudo à direita. */
    private fun stone(key: Long, hz: Double, settings: StageSettings): Source? {
        val s = start(key, waveNumber(hz)) ?: return null
        val height = ((Pitch.hzToMidi(hz) - 67.0) / 22.0).toFloat().coerceIn(-1f, 1f)
        s.x = 0.74f * height
        s.y = -0.50f + 0.20f * height * height
        s.wantedX = s.x
        s.wantedY = s.y
        s.color = settings.theme.frequency(hz)
        s.tinted = 1f
        s.loss = 0.62f
        sinceStone = 0f
        return s
    }

    private fun Double.approx(other: Double) = other > 0 && abs(this / other - 1) < 0.03

    private fun thump(force: Float, settings: StageSettings, drop: Boolean) {
        // Sem baixo, a batida é a mão esquerda de um piano ou de um violão: o anel é da nota mais grave dela.
        val hz = if (deep.level > 0f) deep.hz else lowest
        val s = start(DROP, if (drop) 9f else 13f) ?: return
        s.key = 0L
        s.x = 0f
        s.y = BASS_Y
        s.wantedX = s.x
        s.wantedY = s.y
        s.steep = (if (drop) 1.1f else 0.52f) * force
        // A onda do drop já nasce aberta e corre: ela é a cena nova chegando.
        if (drop) {
            wave = s
            s.front = 0.45f
            s.speed = 2f
        }
        s.wantedSteep = s.steep
        s.color = if (hz > 0) settings.theme.frequency(hz) else settings.theme.grainColor
        s.tinted = 0.85f
        s.loss = if (drop) 0f else 0.25f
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
            if (v.tone) feedTone(v, tone++, tones, settings) else feedNote(v, settings)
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
        describe(s, v, number, settings, if (count < 3) 0.62f / max(1f, count.toFloat()).pow(0.6f) else 0.95f)
        // Cada onda manda perto dela, e o encontro fica no meio: três do mesmo tamanho em toda parte dariam só manchas.
        s.loss = if (count < 3) 0f else 1.1f
        crowd = count
    }

    private fun feedNote(v: SoundVoice, settings: StageSettings) {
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
        val weight = when (v.role) {
            Role.DRUMS -> 0.75f
            Role.MELODY, Role.BASS -> 0.45f
            else -> 0.24f
        }
        describe(s, v, waveNumber(v.hz), settings, weight)
        s.loss = 0.22f
    }

    private fun describe(s: Source, v: SoundVoice, number: Float, settings: StageSettings, weight: Float) {
        s.fed = true
        s.wantedNumber = number
        s.wantedSteep = weight * v.level.coerceIn(0f, 1f).pow(0.6f)
        shape(s, v.triangle, v.square, v.saw)
        s.color = settings.theme.frequency(v.hz)
        s.tinted = 1f
    }

    /** Forma é timbre: os harmônicos deixam a crista fina (triângulo), dobrada (quadrada) ou tombada (serra). */
    private fun shape(s: Source, triangle: Float, square: Float, saw: Float) {
        s.wantedSecond = saw * 0.36f
        s.wantedThird = saw * 0.20f + square * 0.33f - triangle * 0.11f
        // A primeira forma chega inteira; as outras passam, porque um timbre trocado de uma vez pisca na tela inteira.
        if (s.age == 0f) {
            s.second = s.wantedSecond
            s.third = s.wantedThird
        }
    }

    private fun find(key: Long): Source? = sources.firstOrNull { it.used && it.key == key }

    /** Uma vaga livre, ou nulo: quem precisa dela tenta de novo no quadro seguinte. [makeRoom] mantém algumas sempre livres. */
    private fun start(key: Long, number: Float): Source? {
        val s = sources.firstOrNull { !it.used && it !== splash } ?: return null
        begin(s, key, number)
        return s
    }

    private fun begin(s: Source, key: Long, number: Float) {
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
        s.hurried = false
        s.speed = 1f
        s.second = 0f
        s.third = 0f
        s.wantedSecond = 0f
        s.wantedThird = 0f
        if (key < 1000L) {
            s.x = Float.NaN
        }
    }

    /** Com poucas vagas, a fonte mais fraca que já soltou a nota se apaga mais depressa. */
    private fun makeRoom() {
        var free = 0
        var weakest: Source? = null
        for (s in sources) {
            if (s === splash) continue
            if (!s.used || s.hurried) free++ else if (!s.fed && (weakest == null || s.steep < weakest.steep)) weakest = s
        }
        if (free < SPARE) weakest?.hurried = true
    }

    /** Ruído não tem altura nem centro: cai como chuva. */
    private fun rain(level: Float, perSecond: Float, dt: Float, space: StageSpace) {
        if (level < 0.02f) return
        dropsOwed = min(2f, dropsOwed + dt * perSecond)
        while (dropsOwed >= 1f) {
            dropsOwed -= 1f
            drip(sources.firstOrNull { !it.used && it !== splash } ?: return, level, space)
        }
    }

    /** Um pingo em qualquer lugar. */
    private fun drip(s: Source, level: Float, space: StageSpace) {
        begin(s, DROP, 34f + 40f * random())
        s.key = 0L
        s.x = space.x(space.left + (space.right - space.left) * random())
        s.y = space.y(space.top + (space.bottom - space.top) * random()) / depth
        s.wantedX = s.x
        s.wantedY = s.y
        s.steep = 0.55f * level.pow(0.5f)
        s.wantedSteep = s.steep
        s.tinted = 0f
    }

    private fun touch(settings: StageSettings, space: StageSpace) {
        if (settings.touchForce <= 0f) {
            touching = false
            return
        }
        val x = space.x(settings.touchX)
        val y = space.y(settings.touchY) / depth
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
        s.tinted = 0f
    }

    private fun move(dt: Float) {
        makeRoom()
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
            val change = 1f - exp(-dt / 0.12f)
            s.second += (s.wantedSecond - s.second) * change
            s.third += (s.wantedThird - s.third) * change
            s.front += dt * FRONT_SPEED * s.speed
            // Câmera lenta: os anéis andam devagar o bastante para o olho seguir cada um, mesmo a 22 kHz.
            s.phase = (s.phase + dt * 2f * PI.toFloat() * turns(s.waveNumber)) % (2f * PI.toFloat())
            if (s.fed) {
                s.steep += (s.wantedSteep - s.steep) * (1f - exp(-dt / 0.07f))
            } else {
                val packet = 2f * PI.toFloat() / s.waveNumber * 1.6f
                if (s.key != 0L || s.front > packet) s.tail += dt * FRONT_SPEED * s.speed
                s.steep *= exp(-dt / if (s.hurried) 0.05f else 0.75f)
                if (s.tail > REACH || s.steep * exp(-s.tail * s.loss) < if (s.hurried) 0.02f else 0.004f) s.used = false
            }
        }
    }

    /** Os anéis ficam em volta da fonte mais forte do fim do som; em silêncio, seguem a frequência escolhida. */
    private fun leaveRings(frame: SoundFrame, loud: Boolean, dt: Float) {
        if (loud) {
            var last: Source? = null
            for (s in sources) if (s.used && s.fed && s.steep > (last?.steep ?: 0f)) last = s
            if (last != null) {
                ringsX = last.x
                ringsY = last.y
                wantedRings = min(FINEST_RINGS, last.waveNumber)
                ringsNumber = wantedRings
            }
            idleHz = frame.idleHz
        } else if (frame.idleHz != idleHz || wantedRings == 0f) {
            idleHz = frame.idleHz
            ringsX = 0f
            ringsY = 0f
            wantedRings = min(FINEST_RINGS, waveNumber(if (idleHz > 0) idleHz else 60.0))
        }
        ringsNumber += (wantedRings - ringsNumber) * if (ringsNumber == 0f) 1f else 1f - exp(-dt / 0.15f)
    }

    private fun send(uniforms: Uniforms, settings: StageSettings) {
        var n = 0
        val calm = if (settings.reduced) 0.40f else 1f
        for (s in sources) {
            if (!s.used) continue
            put(places, n, s.x, s.y * depth, s.waveNumber, s.phase)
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
        uniforms.set("uOrder", order)
        uniforms.set("uRuffle", ruffle * calm, rufflePhase)
        val rest = 1f - energy
        rings[0] = ringsX
        rings[1] = ringsY * depth
        rings[2] = ringsNumber
        rings[3] = rest * rest
        uniforms.set("uRings", 4, rings)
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

        /** Vagas que ficam livres para quem chega. */
        private const val SPARE = 3
        private const val STONE_GAP = 0.16f

        /** O baixo mora embaixo do centro, e a melodia pinga em cima dele. */
        private const val BASS_Y = 0.24f

        /** A altura do palco para a qual os lugares foram escolhidos. */
        private const val TALL = 1.74f
        private const val FRONT_SPEED = 1.5f

        /** Anéis de pó mais juntos que isso virariam uma mancha. */
        private const val FINEST_RINGS = 40f
        private const val REACH = 4.2f

        /**
         * Radianos por unidade do palco. O comprimento de onda cai menos que na física: assim 20 Hz e
         * 22 kHz cabem na mesma tela, o primeiro com poucos anéis largos e o último com anéis ainda separados.
         */
        fun waveNumber(hz: Double): Float = (2 * PI / (0.55 * (20.0 / hz.coerceIn(5.0, 24_000.0)).pow(0.415))).toFloat()

        private fun turns(waveNumber: Float) = 0.85f + 0.50f * ln(waveNumber / 11f).coerceAtLeast(0f)

        private const val SOURCE = """
const int SOURCES = ${SOURCES + 1};
uniform float uSources;
uniform vec4 uPlace[SOURCES];   // x, y, número de onda, fase
uniform vec4 uWave[SOURCES];    // inclinação, primeiro anel, último anel, perda por distância
uniform vec4 uShape[SOURCES];   // segundo e terceiro harmônicos, quanto da cor da nota aparece
uniform vec4 uColor[SOURCES];
uniform float uEnergy, uShine, uOrder;
uniform vec2 uRuffle;      // quanto encrespa e até onde já andou
uniform vec4 uRings;       // os anéis de pó da água parada: centro, número de onda, quanto aparecem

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
  float mixed = 1e-14;
  float height = 0.0;
  float swell = 0.0;
  float hollow = 0.0;
  float pile = 0.0;
  float broad = 0.0;
  float most = 0.0;
  float whole = 1e-4;
  float tight = 0.0;
  float gone = 0.0;
  float top = 1e-6;
  float rules = 1e-6;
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
    // Quem é mais forte neste ponto manda nele: a soma inteira de tantas ondas viraria escamas.
    float rule = pow(fall + 1e-3, uOrder);
    most = max(most, fall);
    whole += fall;
    tight += k * rule;
    gone += r * rule;
    top = max(top, rule);
    rules += rule;
    float own = fall * fall * rule;
    fall *= rule;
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
    broad += fall * fall * (0.12 + 0.88 * (1.0 - smoothstep(28.0, 75.0, k)));
    // O grave é onda larga: além do fio de luz na crista, o dorso inteiro dela pega luz.
    float crest = 0.5 + 0.5 * s;
    crest *= crest;
    float wide = fall * (1.0 - smoothstep(14.0, 50.0, k));
    swell += wide * crest;
    hollow += wide * (0.5 - 0.5 * s);
    stir += fall;
    // A frente do primeiro anel varre o pó e o leva amontoado na borda.
    float edge = (r - wave.y) / 0.035;
    pile += 0.6 * exp(-edge * edge) * min(wave.x * exp(-r * wave.w) * 1.6, 0.8) * step(wave.y, 3.0);
    // Cada crista tem a cor da fonte dela. Misturadas por igual, duas notas distantes dariam cinza.
    own *= 0.06 + crest;
    tint += mix(uGrain, uColor[i].rgb, shape.z) * own;
    mixed += own;
  }
  slope *= still / top;
  shift *= still / top;
  bend /= top;
  height /= top;
  swell /= top;
  hollow /= top;
  stir /= top;
  broad /= top * top;
  force = sqrt(force) / top;
  // O resto do arranjo encrespa a água, como um sopro: três correntes que se cruzam e não têm centro. Elas mexem com o brilho das ondas,
  // e não fazem as próprias.
  vec2 smooth_ = slope;
  float wobble = 0.0;
  if (uRuffle.x > 0.01) {
    vec2 q = at * 8.0;
    float a = noise2(q + vec2(uRuffle.y, 0.0));
    float b = noise2(q + vec2(-0.5, 0.86) * uRuffle.y + 31.0);
    float e = noise2(q + vec2(-0.5, -0.86) * uRuffle.y + 57.0);
    slope += vec2(a - b, b - e) * (0.02 + 0.55 * force) * uRuffle.x * still;
    wobble = 0.16 * (a - e) * uRuffle.x;
  }
  // A cor é a das fontes que mais mexem neste ponto.
  vec3 hue = tint / mixed;
  float painted = uEnergy * clamp(stir * 22.0, 0.0, 1.0);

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
  // Onde duas ondas disputam o mesmo ponto o brilho se partiria em lascas: ele fica com quem manda sozinha.
  float alone = mix(1.0, smoothstep(0.50, 0.95, top / rules), min(uOrder, 1.0));
  float thread = clamp((gather - 1.0) / 8.0, 0.0, 1.0) * mix(0.45, 1.0, alone);
  float shade_ = clamp(1.0 - gather, 0.0, 1.0);
  float brushed = brushedMetal(below, uStage.w) - 0.5;
  vec3 c = plateSurface(uPlate, hue, uDark, 0.0, toLight(below), brushed, 0.0);

  float free_ = smoothstep(0.0, 0.16, freeSpace(at) + 0.10 * (noise2(at * 4.0) - 0.5));
  // O pó boia: a água o leva das cristas para os vales e o larga onde as ondas se anulam. Quem o empurra dá a cor.
  float valley = smoothstep(0.35, 1.15, -height / (force + 0.004));
  float moved = force / (0.05 + force) * still;
  float veil = 0.035 + 0.075 * noise2(toStage(below) * 3.0 + 27.0);
  float amount = veil * (1.0 - 0.85 * moved) + moved * valley * 0.75 * broad / (force * force + 1e-6) + pile;
  if (uRings.w > 0.0) {
    float away = length(at - uRings.xy);
    float ring = 0.5 - 0.5 * cos(uRings.z * away);
    ring *= ring;
    ring *= ring;
    amount += uRings.w * ring * ring * exp(-away * 0.40) * (0.75 + 0.45 * noise2(at * 2.3 + 40.0));
  }
  amount *= free_;

  // Reflexo: um céu largo no alto à esquerda. A face virada para ele clareia e a outra escurece.
  vec2 lamp = vec2(-0.45, -0.89);
  float up = dot(slope, lamp);
  float tilt = up / (0.16 + abs(up)) * mix(0.35, 1.0, still);
  float face = max(tilt, 0.0);
  float back = max(-tilt, 0.0);
  float power = force / (0.06 + force) * still;
  // A luminária é um fio: acende no meio da encosta, onde ela é mais íngreme, e afina até sumir conforme o anel vira de lado.
  float toward = smoothstep(0.45, 1.0, dot(smooth_, lamp) / (length(smooth_) + 1e-4) + 0.5 * wobble);
  // Onde outra onda chega o fio some aos poucos, antes de ela mandar no ponto: apagado só na divisa, ele acabaria em um corte.
  float sole = smoothstep(0.55, 0.92, most / whole);
  // Em onda larga a mesma parte da encosta é muito mais água: o fio tem um limite de largura na tela. No centro da onda não há encosta.
  float band = min(0.01 + 0.21 * toward * toward * sole, 0.0055 * tight / rules);
  sole *= smoothstep(0.03, 0.10, gone / rules);
  float glint = (1.0 - smoothstep(band * 0.25, band, abs(height) / (force + 0.004))) * toward * power * still * uShine * sole;

  if (uDark > 0.5) {
    vec3 light = mix(uGrainResting, mix(uGrain, hue, 0.86), painted);
    c *= 1.05 * (1.0 - 0.45 * back) * (1.0 - 0.30 * shade_);
    // O fio de luz bate no metal: os riscos da placa aparecem dentro dele, e longe do foco quase não há halo.
    float metal = clamp(0.75 + 2.6 * brushed, 0.25, 1.5);
    float core = thread * thread * thread;
    c += light * 0.52 * min(swell, 0.5) * still * (0.7 + 0.6 * brushed);
    // A crista acende pela forma da onda, e não só pela altura: em música calma os anéis são baixos, e no metal escuro eles sumiriam.
    float ridge = clamp(height / (force + 0.004), 0.0, 1.0);
    // No alto dela corre um fio mais claro, com poucos pontos de largura em qualquer onda; do lado da luz ele brilha mais.
    float wire = 1.0 - smoothstep(0.0, clamp(0.022 * tight / rules, 0.10, 0.75), sqrt(2.0 * (1.0 - ridge)));
    ridge *= ridge;
    ridge *= ridge;
    float lamplit = 0.5 + 0.5 * dot(smooth_, lamp) / (length(smooth_) + 0.03);
    ridge = ridge * (0.22 + 0.16 * tilt) * (0.85 + 0.9 * brushed)
        + wire * (0.28 + 0.85 * lamplit) * clamp(0.9 + 2.0 * brushed, 0.4, 1.4) * sole;
    // A onda forte já tem o brilho dela: somados, os dois virariam neon.
    c += light * ridge * force / (0.02 + force) * still * mix(0.35, 1.0, alone) * (1.30 - 0.85 * smoothstep(0.12, 0.45, force));
    c += light * (0.090 * face * face + 0.120 * thread * metal) + mix(light, uGrain, 0.45) * 0.36 * core * metal;
    // Juntos demais os grãos mostrariam a malha dos sorteios: eles ganham presença no brilho, e não no número.
    float glow = 1.60 + 0.45 * thread - 0.25 * shade_ * power;
    vec4 grains = bedLayer(below, uStage.w * 2.3, min(amount * 1.15, 0.55), hue, glow);
    c = mix(c, grains.rgb, grains.a);
    grains = bedLayer(mat2(0.82, 0.57, -0.57, 0.82) * below, uStage.w * 3.1, min(amount, 0.45), hue, glow);
    c = mix(c, grains.rgb, grains.a);
    c = mix(c, light * 1.15 + 0.10, 0.80 * glint);
  } else {
    // A tinta se soma ao branco da placa: a mesma cor do escuro sairia lavada, e por isso ela entra mais viva.
    vec3 vivid = max(hue + (hue - dot(hue, vec3(0.3333))) * 0.55, 0.0);
    vec3 ink = mix(vec3(1.0), 0.06 + 0.92 * vivid, 0.95 * painted);
    // Como corante de verdade, o fundo do vale absorve por espessura: onde é raso a cor fica clara, e não acinzentada.
    c *= pow(ink, vec3(clamp(0.16 * power + 1.05 * shade_ + 0.60 * back + 1.10 * min(hollow, 0.50) * still, 0.0, 1.1)));
    c *= 1.0 - 0.20 * back;
    c += (1.0 - c) * 0.45 * face * face;
    // O fio de luz guarda um pouco da cor da nota: branco puro em tanta água pareceria cromo.
    c = mix(c, mix(vec3(1.0), ink, 0.13), clamp(1.5 * thread, 0.0, 0.95));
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

/**
 * O baixo que a água desenha. Baixo e subgrave costumam tocar juntos, e o mais forte dos dois muda a cada quadro: quem está fica até outra
 * nota vencer com folga ou ele se calar. Uma oitava de distância é a mesma nota, com a mesma cor.
 */
internal class DeepVoice {
    /** Altura escolhida, em número MIDI inteiro. */
    var note = -1
        private set
    var hz = 0.0
        private set

    /** Volume dela, ou 0 sem nada grave soando. */
    var level = 0f
        private set
    var triangle = 0f
        private set
    var square = 0f
        private set
    var saw = 0f
        private set
    private var age = 0f
    private var silence = 0f
    private var beaten = 0f

    fun update(frame: SoundFrame, dt: Float = frame.delta) {
        age += dt
        var mine: SoundVoice? = null
        var rival: SoundVoice? = null
        for (i in 0 until frame.voiceCount) {
            val v = frame.voices[i]
            if (v.noise > 0.5f || v.role == Role.DRUMS || v.hz >= DEEP_HZ) continue
            if (note >= 0 && (midi(v) - note).mod(12) == 0) {
                if (mine == null || v.level > mine.level) mine = v
            } else if (rival == null || v.level > rival.level) {
                rival = v
            }
        }
        val gone = mine == null || mine.releasing || mine.level < 0.02f
        beaten = if (rival != null && (gone || rival.level > (mine?.level ?: 0f) * 1.5f)) beaten + dt else 0f
        if (rival != null && (note < 0 || silence > 0.1f || beaten > 0.03f && age > HOLD)) {
            note = midi(rival)
            hz = Pitch.midiToHz(note.toDouble())
            age = 0f
            beaten = 0f
            mine = rival
        }
        val heard = mine ?: rival
        silence = if (heard == null || heard.level < 0.02f) silence + dt else 0f
        level = if (heard == null || silence > 0.1f) 0f else heard.level
        if (mine != null) {
            triangle = mine.triangle
            square = mine.square
            saw = mine.saw
        }
    }

    private fun midi(v: SoundVoice) = Pitch.hzToMidi(v.hz).roundToInt()

    companion object {
        private const val DEEP_HZ = 170.0

        /** O menor tempo de uma nota, em segundos: menos que isso não abre nem um anel. */
        const val HOLD = 0.4f
    }
}
