package app.ressoa.visual

import app.ressoa.theory.Pitch
import app.ressoa.theory.Role
import app.ressoa.theory.SectionKind
import kotlin.math.exp
import kotlin.math.pow
import kotlin.math.roundToInt

/**
 * A nota que manda na figura enquanto toca uma música ou um arquivo.
 *
 * Com dez faixas soando, desenhar todas as notas não desenha nenhuma. Aqui cada altura acumula o tempo que soou há pouco, a melodia com
 * mais peso, e a vencedora fica pelo menos [hold] segundos: é o tempo de a matéria se juntar e de o olho reconhecer. Bateria não escolhe.
 */
class MusicLead(private val hold: Float = 0.8f) {
    private val heard = FloatArray(128)
    private var note = -1
    private var age = 0f
    private var sections = 0

    /** Falso nas ondas e nas notas ao vivo, em que cada efeito desenha tudo que soa. */
    var active = false
        private set

    /** Altura da nota que manda, ou 0 enquanto nenhuma soou. */
    var hz = 0.0
        private set
    val midi: Double get() = note.toDouble()

    /** Verdade só no quadro em que a música caiu em um drop. */
    var dropped = false
        private set

    /** Segundos desde o último drop. */
    var sinceDrop = 99f
        private set

    /** Timbre de quem manda, como em [SoundVoice]. */
    var triangle = 0f
        private set
    var square = 0f
        private set
    var saw = 0f
        private set

    /** [dt] é quanto a matéria anda: em câmera lenta, a nota que manda também fica mais tempo. */
    fun update(frame: SoundFrame, dt: Float = frame.delta) {
        active = isMusic(frame)
        dropped = false
        if (!active) {
            heard.fill(0f)
            note = -1
            hz = 0.0
            sections = frame.sectionCount
            return
        }
        age += dt
        sinceDrop += dt
        if (frame.sectionCount != sections) {
            sections = frame.sectionCount
            // Seção nova, assunto novo: o que veio antes não segura a figura.
            heard.fill(0f)
            age = hold
            dropped = frame.section == SectionKind.DROP
            if (dropped) sinceDrop = 0f
        }
        listen(frame, dt)
        choose()
    }

    private fun listen(frame: SoundFrame, dt: Float) {
        val fall = exp(-dt / MEMORY)
        for (n in heard.indices) heard[n] *= fall
        for (i in 0 until frame.voiceCount) {
            val v = frame.voices[i]
            if (v.noise > 0.5f || v.releasing) continue
            val n = Pitch.hzToMidi(v.hz).roundToInt()
            if (n in heard.indices) heard[n] += weight(v.role) * v.level.pow(0.5f) * dt
        }
        for (i in 0 until frame.voiceCount) {
            val v = frame.voices[i]
            if (v.role == Role.DRUMS || Pitch.hzToMidi(v.hz).roundToInt() != note) continue
            triangle = v.triangle
            square = v.square
            saw = v.saw
        }
    }

    private fun choose() {
        var best = -1
        for (n in heard.indices) if (heard[n] > 1e-4f && (best < 0 || heard[n] > heard[best])) best = n
        if (best < 0 || best == note) return
        // Quase empatadas, fica a que já mandava: trocar sem motivo é o que embaralha a figura.
        if (note >= 0 && (age < hold || heard[best] < heard[note] * 1.25f)) return
        note = best
        hz = Pitch.midiToHz(best.toDouble())
        age = 0f
    }

    private fun weight(role: Role): Float = when (role) {
        Role.MELODY -> 1f
        Role.COUNTER -> 0.5f
        Role.BASS -> 0.45f
        Role.SUB, Role.HARMONY, Role.ARPEGGIO -> 0.3f
        Role.PAD -> 0.2f
        Role.DRUMS, Role.EFFECTS -> 0f
    }

    companion object {
        private const val MEMORY = 0.7f

        /** Música com partitura ou arquivo do celular. As ondas da Frequência nunca contam, mesmo com uma música aberta. */
        fun isMusic(frame: SoundFrame): Boolean {
            if (frame.score == null && !frame.fromFile) return false
            for (i in 0 until frame.voiceCount) if (frame.voices[i].tone) return false
            return true
        }
    }
}
