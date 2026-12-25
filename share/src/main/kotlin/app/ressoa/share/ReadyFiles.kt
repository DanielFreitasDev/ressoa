package app.ressoa.share

import android.net.Uri
import androidx.core.content.FileProvider

/** Os arquivos prontos, para quem a pessoa escolher. Pela extensão, o Android diria a esse aplicativo que um M4A é MP3. */
class ReadyFiles : FileProvider() {
    override fun getType(uri: Uri): String? {
        val extension = uri.lastPathSegment?.substringAfterLast('.')
        return ShareFormat.entries.firstOrNull { it.extension == extension }?.mime ?: super.getType(uri)
    }
}
