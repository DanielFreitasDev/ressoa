package app.ressoa.visual

import app.ressoa.theory.Pitch
import app.ressoa.theory.Role
import app.ressoa.theory.Song
import kotlin.math.abs
import kotlin.math.roundToInt

/**
 * Verdade para a voz de uma faixa que o usuário calou. O motor não começa notas novas nela, mas a que já soava segue até o fim, muda, e
 * a voz não diz de que faixa é: aqui ela é achada na partitura pela altura, pelo papel e pela hora em que começou.
 */
internal fun SoundFrame.isMuted(v: SoundVoice): Boolean {
    val s = score ?: return false
    if (mutedTracks == 0 || v.tone || v.role == Role.DRUMS || bpm <= 0) return false
    val perSecond = bpm / 60 * Song.PPQ
    val pitch = Pitch.hzToMidi(v.hz).roundToInt() - transpose
    val born = tick - v.age * perSecond
    var found = false
    var n = s.firstFrom(tick - s.longest)
    while (n < s.size && s.start[n] <= tick) {
        if (abs(s.pitch[n] - pitch) <= 1 && s.role(n) == v.role && (v.releasing || abs(s.start[n] - born) < SLACK * perSecond)) {
            if (mutedTracks ushr s.track[n] and 1 == 0) return false
            found = true
        }
        n++
    }
    return found
}

private const val SLACK = 0.08
