package app.ressoa.songs

import android.content.res.AssetManager
import app.ressoa.theory.Key
import app.ressoa.theory.Song
import app.ressoa.theory.skins.Skin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import java.io.InputStream

/** Texto nas duas línguas do app. */
@Serializable
data class Words(val pt: String, val en: String) {
    fun get(english: Boolean): String = if (english) en else pt
}

/** As abas de Músicas, na ordem em que aparecem. */
@Serializable
enum class SongCategory {
    @SerialName("classicos") CLASSICAL,
    @SerialName("natal") CHRISTMAS,
    @SerialName("brasil-infantil") CHILDREN,
    @SerialName("brasil") BRAZIL,
    @SerialName("mundo-infantil") WORLD_CHILDREN,
    @SerialName("mundo") WORLD,
    @SerialName("eletronica") ELECTRONIC,
}

/** Uma linha do catálogo: tudo o que a lista e a ficha mostram sem abrir a música. */
@Serializable
data class CatalogSong(
    @SerialName("numero") val number: Int,
    val id: String,
    val title: Words,
    val composer: String,
    val year: String,
    val category: SongCategory,
    val curiosity: Words,
    val source: String = "",
    val sourceLicense: String = "",
    val seconds: Int,
    val key: Key,
    /** Estilo e andamento, só nas eletrônicas. */
    val style: String = "",
    val bpm: Int = 0,
    /** Começo do tema para o desenho da lista: início, duração e altura de cada nota, em semicolcheias. */
    val outline: List<Int> = emptyList(),
) {
    /** Os nomes da partitura e da fonte que a conferiu, sem os endereços, que ficam em `docs/MUSICAS.md`. */
    val sources: List<String> get() = source.split(CHECKED).map { it.replace(ADDRESS, "").trim() }.filter { it.isNotEmpty() }
}

private const val CHECKED = "; conferida com "
private val ADDRESS = Regex("""\s*\(https?://[^)]*\)""")

/** Lê as músicas que vêm no app. O catálogo é lido uma vez; cada música, só na hora de tocar. */
class SongCatalog(private val open: (path: String) -> InputStream) {
    constructor(assets: AssetManager) : this({ assets.open(it) })

    @Volatile
    private var read: List<CatalogSong>? = null

    @Volatile
    private var levels: Map<String, List<Float>>? = null

    suspend fun songs(): List<CatalogSong> = read ?: withContext(Dispatchers.IO) {
        LISTS.flatMap { list -> Song.json.decodeFromString(ListSerializer(CatalogSong.serializer()), text("$FOLDER/$list.json")) }.also { read = it }
    }

    /** A música já vem no volume medido com os instrumentos dela: assim ela sai igual do tocador, do editor e de um arquivo exportado. */
    suspend fun load(id: String): Song = withContext(Dispatchers.IO) {
        val song = Song.decode(text("$FOLDER/$id.json"))
        song.copy(master = song.master.copy(gainDb = level(id, Skin.INSTRUMENTS) ?: song.master.gainDb))
    }

    /** Quantos dB somar à música [id] para ela soar tão forte quanto as outras nesta roupagem. Medido por `tools/estudio.sh volumes`. */
    suspend fun level(id: String, skin: Skin): Float? {
        val all = levels ?: withContext(Dispatchers.IO) {
            Song.json.decodeFromString(MapSerializer(String.serializer(), ListSerializer(Float.serializer())), text("$FOLDER/volumes.json"))
        }.also { levels = it }
        return all[id]?.getOrNull(skin.ordinal)
    }

    private fun text(path: String) = open(path).bufferedReader().use { it.readText() }

    private companion object {
        const val FOLDER = "songs"
        val LISTS = listOf("catalogo", "eletronica")
    }
}
