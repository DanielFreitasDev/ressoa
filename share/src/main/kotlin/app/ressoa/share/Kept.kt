package app.ressoa.share

import android.content.Context
import android.net.Uri
import android.provider.MediaStore
import androidx.core.content.edit
import androidx.core.net.toUri
import app.ressoa.data.RessoaFile
import java.security.MessageDigest

/** Lembra onde está cada arquivo que o app já guardou, para o mesmo pedido não encher a pasta e a lista de toques de cópias. */
internal class Kept(private val context: Context) {
    private val notes by lazy { context.getSharedPreferences("guardados", Context.MODE_PRIVATE) }

    /** O arquivo guardado com [key], se ele ainda está lá, do mesmo tamanho. */
    fun find(key: String): Uri? {
        val (size, address) = notes.getString(key, null)?.split(' ', limit = 2) ?: return null
        val uri = address.toUri()
        if (sizeOf(uri) == size.toLongOrNull()) return uri
        notes.edit { remove(key) }
        return null
    }

    fun remember(key: String, uri: Uri, size: Long) = notes.edit { putString(key, "$size $uri") }

    private fun sizeOf(uri: Uri): Long? = try {
        context.contentResolver.query(uri, arrayOf(MediaStore.MediaColumns.SIZE), null, null, null)?.use {
            if (it.moveToFirst()) it.getLong(0) else null
        }
    } catch (_: SecurityException) {
        // Apagado e refeito por outro aplicativo: já não é nosso.
        null
    }

    companion object {
        /**
         * O mesmo conteúdo no mesmo destino dá a mesma chave. O id da música fica de fora: ele muda a cada vez que ela é aberta ou
         * copiada. A versão do app entra, porque uma nova pode soar diferente.
         */
        fun key(file: RessoaFile, vararg destination: Any): String {
            val digest = MessageDigest.getInstance("SHA-256")
            digest.update(file.copy(song = file.song.copy(id = "")).toBytes())
            digest.update(destination.joinToString("|", prefix = "|").toByteArray())
            return digest.digest().joinToString("") { "%02x".format(it) }
        }
    }
}
