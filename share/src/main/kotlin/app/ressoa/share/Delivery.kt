package app.ressoa.share

import android.app.WallpaperManager
import android.content.ClipData
import android.content.ContentValues
import android.content.Context
import android.content.Intent
import android.media.RingtoneManager
import android.net.Uri
import android.os.Environment
import android.provider.MediaStore
import android.provider.Settings
import androidx.core.content.FileProvider
import app.ressoa.theory.Song
import java.io.File
import java.io.IOException

/** Os três toques do Android, cada um na pasta em que ele procura. */
enum class RingtoneKind(internal val type: Int, internal val folder: String, internal val mark: String) {
    CALL(RingtoneManager.TYPE_RINGTONE, Environment.DIRECTORY_RINGTONES, MediaStore.Audio.Media.IS_RINGTONE),
    NOTIFICATION(RingtoneManager.TYPE_NOTIFICATION, Environment.DIRECTORY_NOTIFICATIONS, MediaStore.Audio.Media.IS_NOTIFICATION),
    ALARM(RingtoneManager.TYPE_ALARM, Environment.DIRECTORY_ALARMS, MediaStore.Audio.Media.IS_ALARM),
    ;

    /** Repete até alguém atender. A notificação soa uma vez. */
    internal val loops: Boolean get() = this != NOTIFICATION
}

/** Algo entregue ao Android que ainda dá para desfazer. */
internal class Delivered(val uri: Uri, val undo: () -> Unit)

/** Entrega um arquivo pronto ao Android: a outro aplicativo, às pastas da pessoa ou aos toques. */
class Delivery(private val context: Context) {
    /** Falso até a pessoa liberar "Alterar ajustes do sistema" para o Ressoa. */
    val canSetRingtone: Boolean get() = Settings.System.canWrite(context)

    /** A tela do Android em que essa permissão é dada. */
    fun permissionScreen() = Intent(Settings.ACTION_MANAGE_WRITE_SETTINGS, Uri.fromParts("package", context.packageName, null))

    fun address(file: File): Uri = FileProvider.getUriForFile(context, "${context.packageName}.share", file)

    /** A escolha de para quem mandar. Só quem a pessoa escolher pode ler o arquivo. */
    fun sendIntent(uri: Uri, format: ShareFormat, title: String): Intent {
        val send = Intent(Intent.ACTION_SEND).setType(format.mime)
            .putExtra(Intent.EXTRA_STREAM, uri).putExtra(Intent.EXTRA_TITLE, title)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        send.clipData = ClipData.newRawUri(title, uri)
        return Intent.createChooser(send, null).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    /** A tela do Android que mostra como a imagem fica de fundo, antes de a pessoa trocar. */
    fun wallpaperIntent(uri: Uri): Intent = try {
        WallpaperManager.getInstance(context).getCropAndSetWallpaperIntent(uri)
    } catch (_: IllegalArgumentException) {
        // Sem essa tela, sobra a lista de onde usar uma imagem, que inclui o fundo.
        val use = Intent(Intent.ACTION_ATTACH_DATA).setDataAndType(uri, ShareFormat.PICTURE.mime)
            .addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
        Intent.createChooser(use, null).addFlags(Intent.FLAG_GRANT_READ_URI_PERMISSION)
    }

    /**
     * Copia para `Music/Ressoa`, `Movies/Ressoa`, `Pictures/Ressoa` ou, no que não é som nem imagem, `Download/Ressoa`. [check] é chamada
     * durante a cópia: o que ela lançar interrompe tudo, sem deixar arquivo.
     */
    internal fun keep(file: File, song: Song, format: ShareFormat, check: () -> Unit): Delivered = when (format) {
        ShareFormat.VIDEO -> store(file, MediaStore.Video.Media.getContentUri(VOLUME), format.mime, Environment.DIRECTORY_MOVIES, check) {}
        ShareFormat.PICTURE ->
            store(file, MediaStore.Images.Media.getContentUri(VOLUME), format.mime, Environment.DIRECTORY_PICTURES, check) {}
        ShareFormat.RESSOA ->
            store(file, MediaStore.Downloads.getContentUri(VOLUME), format.mime, Environment.DIRECTORY_DOWNLOADS, check) {}
        else -> store(file, MediaStore.Audio.Media.getContentUri(VOLUME), format.mime, Environment.DIRECTORY_MUSIC, check) {
            describe(song)
            put(MediaStore.Audio.Media.IS_MUSIC, true)
        }
    }

    /** Guarda na lista de toques. */
    internal fun ringtone(file: File, song: Song, kind: RingtoneKind, check: () -> Unit): Delivered =
        store(file, MediaStore.Audio.Media.getContentUri(VOLUME), ShareFormat.WAV.mime, kind.folder, check) {
            describe(song)
            put(MediaStore.Audio.Media.IS_MUSIC, false)
            RingtoneKind.entries.forEach { put(it.mark, it == kind) }
        }

    /** Põe para tocar um toque que já está na lista. */
    internal fun use(uri: Uri, kind: RingtoneKind): Delivered {
        val before = RingtoneManager.getActualDefaultRingtoneUri(context, kind.type)
        RingtoneManager.setActualDefaultRingtoneUri(context, kind.type, uri)
        return Delivered(uri) { RingtoneManager.setActualDefaultRingtoneUri(context, kind.type, before) }
    }

    private fun ContentValues.describe(song: Song) {
        put(MediaStore.Audio.Media.TITLE, song.title)
        put(MediaStore.Audio.Media.ARTIST, song.composer.ifBlank { "Ressoa" })
    }

    /** Enquanto a cópia não termina, o arquivo fica invisível aos outros aplicativos. */
    private fun store(
        file: File, collection: Uri, mime: String, folder: String, check: () -> Unit, more: ContentValues.() -> Unit,
    ): Delivered {
        val resolver = context.contentResolver
        val values = ContentValues().apply {
            put(MediaStore.MediaColumns.DISPLAY_NAME, file.name)
            put(MediaStore.MediaColumns.MIME_TYPE, mime)
            put(MediaStore.MediaColumns.RELATIVE_PATH, "$folder/Ressoa")
            put(MediaStore.MediaColumns.IS_PENDING, 1)
            more()
        }
        val uri = resolver.insert(collection, values) ?: throw IOException("o Android não abriu a pasta $folder")
        try {
            val out = resolver.openOutputStream(uri) ?: throw IOException("o Android não abriu o arquivo novo")
            out.use { to ->
                file.inputStream().use { from ->
                    val block = ByteArray(1 shl 18)
                    while (true) {
                        check()
                        val count = from.read(block)
                        if (count < 0) break
                        to.write(block, 0, count)
                    }
                }
            }
            check()
            resolver.update(uri, ContentValues().apply { put(MediaStore.MediaColumns.IS_PENDING, 0) }, null, null)
        } catch (e: Exception) {
            resolver.delete(uri, null, null)
            throw e
        }
        return Delivered(uri) { resolver.delete(uri, null, null) }
    }

    private companion object {
        const val VOLUME = MediaStore.VOLUME_EXTERNAL_PRIMARY
    }
}
