package app.ressoa.share

import android.content.ContentProvider
import android.content.ContentUris
import android.content.ContentValues
import android.content.pm.ProviderInfo
import android.database.Cursor
import android.database.MatrixCursor
import android.net.Uri
import android.os.ParcelFileDescriptor
import android.provider.MediaStore
import org.robolectric.shadows.ShadowContentResolver
import java.io.File

/** A biblioteca de mídia do Android, que o Robolectric não traz: guarda os arquivos de verdade em uma pasta. */
internal class FakeMedia : ContentProvider() {
    private val folder = File(app.ressoa.share.context.filesDir, "midia").apply { mkdirs() }
    private var last = 100L
    val rows = sortedMapOf<Long, ContentValues>()

    /** Chamada no meio da entrega, na thread que a faz. */
    var onOpen: () -> Unit = {}
    var onPublish: () -> Unit = {}

    fun file(id: Long) = File(folder, "$id")
    fun delete(uri: Uri) = delete(uri, null, null)

    override fun onCreate() = true
    override fun getType(uri: Uri): String? = null

    override fun insert(uri: Uri, values: ContentValues?): Uri {
        rows[++last] = ContentValues(values)
        return ContentUris.withAppendedId(uri, last)
    }

    override fun openFile(uri: Uri, mode: String): ParcelFileDescriptor {
        onOpen()
        return ParcelFileDescriptor.open(file(ContentUris.parseId(uri)), ParcelFileDescriptor.parseMode("rwt"))
    }

    override fun update(uri: Uri, values: ContentValues?, selection: String?, args: Array<out String>?): Int {
        rows.getValue(ContentUris.parseId(uri)).putAll(values)
        onPublish()
        return 1
    }

    override fun delete(uri: Uri, selection: String?, args: Array<out String>?): Int {
        file(ContentUris.parseId(uri)).delete()
        return if (rows.remove(ContentUris.parseId(uri)) != null) 1 else 0
    }

    override fun query(uri: Uri, columns: Array<out String>?, selection: String?, args: Array<out String>?, order: String?): Cursor {
        val id = uri.lastPathSegment?.toLongOrNull()
        return MatrixCursor(arrayOf(MediaStore.MediaColumns.SIZE)).apply { if (id in rows) addRow(arrayOf(file(id!!).length())) }
    }

    companion object {
        fun install() = FakeMedia().also {
            it.attachInfo(app.ressoa.share.context, ProviderInfo().apply { authority = MediaStore.AUTHORITY })
            ShadowContentResolver.registerProviderInternal(MediaStore.AUTHORITY, it)
        }
    }
}
