package app.ressoa.sound.ui

import android.util.Log
import app.ressoa.data.UserTimbre
import app.ressoa.data.UserTimbres
import app.ressoa.engine.LiveNotes
import app.ressoa.engine.SoundBank
import app.ressoa.playback.SoundHub
import app.ressoa.theory.Drum
import app.ressoa.theory.Role
import app.ressoa.theory.Song
import app.ressoa.theory.Track
import app.ressoa.theory.mix.TimbreLevels
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/**
 * Leva os timbres da pessoa do disco para o banco de sons, e só ele faz isso. Uma música escolhe os instrumentos quando entra no motor: se
 * o timbre dela ainda não chegou ao banco, porque o app acabou de abrir ou a música veio de um arquivo, ela tocaria inteira com o som
 * neutro.
 */
class UserSounds(private val timbres: UserTimbres, private val bank: SoundBank) {
    /** O que já foi para o banco: trocar um som igual jogaria fora o que está pronto. */
    private val known = ConcurrentHashMap<String, UserTimbre>()
    private val measured = ConcurrentHashMap<String, UserTimbre>()
    private val teaching = Mutex()

    /** Chame antes de preparar [song] para tocar. Pode ser de qualquer thread. */
    suspend fun bring(song: Song) = song.tracks.mapTo(HashSet()) { it.timbre }.forEach { bring(it) }

    /** O mesmo para um timbre só. Um que vem com o app, ou que foi apagado, não muda nada. */
    suspend fun bring(id: String) {
        if (id.startsWith(UserTimbre.ID_PREFIX)) timbres.get(id)?.let { bring(it) }
    }

    /** O mesmo para um timbre que acabou de ser lido. Um estragado fica de fora, sem levar os outros junto, e toca com o som neutro. */
    suspend fun bring(saved: UserTimbre) = teaching.withLock {
        val before = known[saved.id]
        if (before?.json == saved.json && before.kind == saved.kind) return@withLock
        withContext(Dispatchers.Default) {
            try {
                bank.put(saved.id, saved.kind, saved.json)
            } catch (e: RuntimeException) {
                Log.w("UserSounds", "timbre ${saved.id} não abriu", e)
            }
        }
        known[saved.id] = saved
    }

    /** Chame antes de calcular o volume de [song]: contado como um som comum, um timbre da pessoa a deixaria fraca ou forte demais. */
    suspend fun measure(song: Song) = song.tracks.mapTo(HashSet()) { it.timbre }.forEach { measure(it) }

    /**
     * O mesmo para um timbre só, para a troca por ele, ou dele por outro, não mudar o volume da faixa. Só a primeira vez demora. Um que
     * vem com o app já tem medida, e aí nem há espera.
     */
    suspend fun measure(id: String) {
        if (!id.startsWith(UserTimbre.ID_PREFIX)) return
        bring(id)
        val now = known[id] ?: return
        if (measured[id] == now) return
        TimbreLevels[id] = withContext(Dispatchers.Default) { bank.sound(id).level() }
        measured[id] = now
    }
}

/** Deixa ouvir um timbre antes de ele ir para uma faixa: com até três notas dela, que é onde ele vai soar. */
class TimbreTaste(private val hub: SoundHub, private val sounds: UserSounds, private val scope: CoroutineScope) {
    private var playing: Job? = null

    /** Começa pelas notas depois de [from], em tiques. [shift] acompanha o tom em que a música está tocando. */
    fun play(track: Track, timbre: String, from: Int = 0, shift: Int = 0) {
        stop()
        playing = scope.launch {
            sounds.bring(timbre)
            // Quem prova um timbre costuma ficar com ele: a medida já se faz enquanto ele toca.
            scope.launch { sounds.measure(timbre) }
            withContext(Dispatchers.IO) { hub.bank.prepare(timbre) { isActive } }
            hub.bank.assign(hub.engine, LiveNotes.FIRST_CHANNEL, track.role, timbre)
            val move = if (track.role == Role.DRUMS) 0 else shift
            for (pitch in notes(track, from)) {
                val sounding = hub.note((pitch + move).toFloat())
                try {
                    delay(NOTE_MILLIS)
                } finally {
                    hub.engine.live.release(sounding)
                }
            }
        }
    }

    fun stop() {
        playing?.cancel()
    }

    internal companion object {
        const val NOTE_MILLIS = 240L
        private val CHORD = listOf(60, 64, 67)
        private val DRUMS = listOf(Drum.KICK.midi, Drum.SNARE.midi, Drum.HAT_CLOSED.midi)

        /** Uma nota por ataque e sem repetir a altura: três vezes a mesma diria pouco do timbre. */
        fun notes(track: Track, from: Int): List<Int> {
            val near = track.notes.filter { it.start >= from }.ifEmpty { track.notes }
            val own = near.distinctBy { it.start }.map { it.pitch }.distinct().take(3)
            return own.ifEmpty { if (track.role == Role.DRUMS) DRUMS else CHORD }
        }
    }
}
