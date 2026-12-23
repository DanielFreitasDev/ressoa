package app.ressoa.songs

import android.content.res.AssetManager
import app.ressoa.theory.Song
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import java.io.InputStream

/** Para que serve um toque, e onde o Android o oferece. */
@Serializable
enum class ToneKind {
    @SerialName("chamada") CALL,
    @SerialName("alarme") ALARM,
    @SerialName("aviso") ALERT,
    ;

    /** Repete sem emenda até alguém atender. O aviso soa uma vez, e a cauda dele já acabou no fim do arquivo. */
    val loops: Boolean get() = this != ALERT
}

/** Uma linha do catálogo de toques: o que a lista mostra sem abrir a partitura. */
@Serializable
data class CatalogTone(
    val id: String,
    val title: Words,
    val kind: ToneKind,
    /** Duração do arquivo de som ou, nos que repetem, de uma volta. */
    val seconds: Double,
    /** Desenho da melodia: início, duração e altura de cada nota, em centésimos de segundo. */
    val outline: List<Int>,
)

/** Lê os toques que vêm no app. O catálogo é lido uma vez; cada toque, só na hora de tocar. */
class ToneCatalog(private val open: (path: String) -> InputStream) {
    constructor(assets: AssetManager) : this({ assets.open(it) })

    @Volatile
    private var read: List<CatalogTone>? = null

    suspend fun tones(): List<CatalogTone> = read ?: withContext(Dispatchers.IO) {
        Song.json.decodeFromString(ListSerializer(CatalogTone.serializer()), text("$FOLDER/$LIST")).also { read = it }
    }

    suspend fun load(id: String): Song = withContext(Dispatchers.IO) { Song.decode(text("$FOLDER/$id.json")) }

    private fun text(path: String) = open(path).bufferedReader().use { it.readText() }

    private companion object {
        const val FOLDER = "tones"
        const val LIST = "toques.json"
    }
}
