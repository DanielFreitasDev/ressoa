package app.ressoa.songs

import android.content.res.AssetManager
import app.ressoa.theory.Key
import app.ressoa.theory.Song
import app.ressoa.theory.skins.Skin
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import kotlinx.serialization.ExperimentalSerializationApi
import kotlinx.serialization.KeepGeneratedSerializer
import kotlinx.serialization.SerialName
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.JsonTransformingSerializer
import java.io.InputStream

/** Texto nas duas línguas do app. No arquivo, o que é igual nas duas (um nome, um ano) vem como texto simples. */
@OptIn(ExperimentalSerializationApi::class)
@KeepGeneratedSerializer
@Serializable(with = WordsSerializer::class)
data class Words(val pt: String, val en: String) {
    constructor(both: String) : this(both, both)

    fun get(english: Boolean): String = if (english) en else pt
}

internal object WordsSerializer : JsonTransformingSerializer<Words>(Words.generatedSerializer()) {
    override fun transformDeserialize(element: JsonElement): JsonElement =
        if (element is JsonPrimitive) JsonObject(mapOf("pt" to element, "en" to element)) else element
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
    /** Só quem compôs a música: um ou dois nomes, ou "Tradicional". Letra e arranjo ficam na curiosidade. */
    val composer: Words,
    /** Vazio quando ninguém sabe a data. */
    val year: Words = Words(""),
    /** De onde vem a música sem autor conhecido. */
    val country: Words? = null,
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

    /** Autor, país e ano, o que houver: "Edvard Grieg, 1875" ou "Tradicional, Brasil". */
    fun credit(english: Boolean): String =
        listOfNotNull(composer, country, year).map { it.get(english) }.filter { it.isNotEmpty() }.joinToString(", ")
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
        LISTS.flatMap { list -> Song.json.decodeFromString(ListSerializer(CatalogSong.serializer()), text("$FOLDER/$list.json")) }
            .also { read = it }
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
