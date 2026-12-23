package app.ressoa.playback

import android.content.Context
import android.content.Intent
import android.media.MediaMetadataRetriever
import android.net.Uri
import android.provider.OpenableColumns
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Os arquivos de áudio que a pessoa escolheu no seletor do Android: a permissão de ler, o que dizem de si e a medida do volume. */
class PhoneAudio(context: Context, scope: CoroutineScope) {
    private val app = context.applicationContext
    private val sketches = FileSketches(app, scope)

    /** O desenho do volume e o ganho de um arquivo. A primeira vez leva alguns segundos. Nulo se ele não abre. */
    suspend fun sketch(uri: String): FileSketch? = sketches.get(uri)

    /** Guarda a permissão de ler [uri] para depois que o app fechar e lê o nome dele. Nulo se não for um áudio que o Android toque. */
    suspend fun admit(uri: Uri): PhoneCue? = withContext(Dispatchers.IO) {
        val tags = MediaMetadataRetriever()
        try {
            tags.setDataSource(app, uri)
            if (tags.extractMetadata(MediaMetadataRetriever.METADATA_KEY_HAS_AUDIO) == null) return@withContext null
            fun tag(key: Int) = tags.extractMetadata(key)?.trim()?.ifEmpty { null }
            val artist = tag(MediaMetadataRetriever.METADATA_KEY_ARTIST) ?: tag(MediaMetadataRetriever.METADATA_KEY_ALBUMARTIST)
            val seconds = (tag(MediaMetadataRetriever.METADATA_KEY_DURATION)?.toLongOrNull() ?: 0) / 1000.0
            app.contentResolver.takePersistableUriPermission(uri, Intent.FLAG_GRANT_READ_URI_PERMISSION)
            PhoneCue(uri.toString(), tag(MediaMetadataRetriever.METADATA_KEY_TITLE) ?: fileName(uri), artist.orEmpty(), seconds)
        } catch (_: RuntimeException) {
            // É assim que o Android responde a um arquivo que não é áudio, está estragado ou não deixa guardar a permissão.
            null
        } finally {
            tags.release()
        }
    }

    /** Devolve a permissão: o Android limita quantas um app pode guardar. */
    fun drop(uri: String) {
        try {
            app.contentResolver.releasePersistableUriPermission(Uri.parse(uri), Intent.FLAG_GRANT_READ_URI_PERMISSION)
        } catch (_: SecurityException) {
            // Já não existia: o arquivo foi apagado do celular, por exemplo.
        }
        sketches.forget(uri)
    }

    private fun fileName(uri: Uri): String {
        val name = app.contentResolver.query(uri, arrayOf(OpenableColumns.DISPLAY_NAME), null, null, null)
            ?.use { if (it.moveToFirst()) it.getString(0) else null }
        return (name ?: uri.lastPathSegment.orEmpty()).substringBeforeLast('.')
    }
}
