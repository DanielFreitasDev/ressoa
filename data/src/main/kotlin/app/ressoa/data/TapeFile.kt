package app.ressoa.data

import android.util.AtomicFile
import android.util.Log
import app.ressoa.theory.Role
import app.ressoa.theory.record.Groove
import app.ressoa.theory.record.Take
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import kotlinx.serialization.Serializable
import kotlinx.serialization.json.Json
import java.io.File
import java.io.IOException

/** A gravação da fita de Notas como a mão a tocou. A música pronta já perdeu os tempos exatos, e sem eles o andamento não se ajusta. */
@Serializable
data class Tape(val song: String, val parts: List<Part>, val groove: Groove, val strength: Float) {
    @Serializable
    data class Part(val role: Role, val timbre: String, val take: Take)
}

/** Guarda uma fita só, em um arquivo próprio: uma gravação longa pesaria nas preferências, relidas inteiras a cada ajuste do app. */
class TapeFile internal constructor(folder: File) {
    private val file = AtomicFile(File(folder, "tape.json"))

    // Presa antes de trocar de thread: as gravações chegam ao disco na ordem em que foram pedidas.
    private val turn = Mutex()

    suspend fun load(): Tape? = turn.withLock {
        withContext(Dispatchers.IO) {
            if (!file.baseFile.exists()) return@withContext null
            try {
                Json.decodeFromString<Tape>(file.readFully().decodeToString())
            } catch (e: IOException) {
                unreadable(e)
            } catch (e: IllegalArgumentException) {
                // SerializationException é uma IllegalArgumentException.
                unreadable(e)
            }
        }
    }

    /** Sem os tempos, a fita ainda toca e vai para Criar. */
    private fun unreadable(e: Exception): Tape? {
        Log.w(TAG, "os tempos da fita estão ilegíveis", e)
        return null
    }

    /** Nulo apaga a que estava guardada. */
    suspend fun save(tape: Tape?): Unit = turn.withLock {
        withContext(Dispatchers.IO) {
            if (tape == null) return@withContext file.delete()
            try {
                val out = file.startWrite()
                try {
                    out.write(Json.encodeToString(tape).encodeToByteArray())
                    file.finishWrite(out)
                } catch (e: IOException) {
                    file.failWrite(out)
                    throw e
                }
            } catch (e: IOException) {
                // Disco cheio, por exemplo. A gravação segue na tela, e a próxima mudança tenta de novo.
                Log.w(TAG, "os tempos da fita não foram guardados", e)
            }
        }
    }

    private companion object {
        const val TAG = "TapeFile"
    }
}
