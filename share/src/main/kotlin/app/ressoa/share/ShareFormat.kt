package app.ressoa.share

import app.ressoa.data.RessoaFile
import app.ressoa.theory.Song
import java.text.Normalizer

/** Os arquivos que uma música pode virar, na ordem da tela. */
enum class ShareFormat(val extension: String, val mime: String) {
    AUDIO("m4a", "audio/mp4"),
    VIDEO("mp4", "video/mp4"),

    /** A constelação da melodia, do tamanho da tela do celular. */
    PICTURE("png", "image/png"),
    WAV("wav", "audio/x-wav"),
    MIDI("mid", "audio/midi"),

    /** Sem tipo próprio no Android: os aplicativos de mensagem só levam os tipos que conhecem. */
    RESSOA(RessoaFile.EXTENSION, "application/octet-stream"),
    ;

    /** Tamanho provável do arquivo, em bytes. Nulo para os que são sempre pequenos. */
    fun size(seconds: Double): Long? = when (this) {
        AUDIO -> (seconds * AUDIO_BITS / 8).toLong()
        VIDEO -> (seconds * (AUDIO_BITS + VIDEO_BITS) / 8).toLong()
        WAV -> (seconds * 48_000 * 2 * 3).toLong()
        PICTURE, MIDI, RESSOA -> null
    }

    companion object {
        const val AUDIO_BITS = 256_000

        /** A areia é ruído fino, o pior caso para um codificador: a 12 milhões os grãos já viram mancha. */
        const val VIDEO_BITS = 16_000_000
    }
}

/** Nome que a pessoa reconhece na conversa e que qualquer sistema aceita. */
fun fileName(title: String, extension: String): String {
    val clean = Normalizer.normalize(title, Normalizer.Form.NFC)
        .replace(Regex("""[\\/:*?"<>|\p{Cntrl}\p{Cf}]"""), " ")
        .replace(Regex("\\s+"), " ")
        .trim { it == ' ' || it == '.' }
    var end = minOf(clean.length, MAX_NAME)
    if (end in 1..<clean.length && clean[end - 1].isHighSurrogate()) end--
    return clean.substring(0, end).trimEnd(' ', '.').ifEmpty { "Ressoa" } + "." + extension
}

private const val MAX_NAME = 80

/** O nome e o autor que vão dentro do arquivo. Sem autor, a música nasceu aqui. */
internal fun Song.tags(cover: ByteArray?) = Tags(title, composer.ifBlank { "Ressoa" }, year, cover)
