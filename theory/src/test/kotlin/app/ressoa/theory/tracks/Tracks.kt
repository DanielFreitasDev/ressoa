package app.ressoa.theory.tracks

import app.ressoa.theory.Song
import app.ressoa.theory.TempoMap
import app.ressoa.theory.compose.Critic
import app.ressoa.theory.compose.Sheet
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.buildJsonArray
import kotlinx.serialization.json.buildJsonObject
import java.io.File
import kotlin.math.roundToInt

/** As faixas eletrônicas do catálogo, na ordem do pedido. */
object Tracks {
    /** Onde os arquivos moram, a partir da raiz do projeto. */
    const val FOLDER = "songs/src/main/assets/songs"
    const val CATALOG = "eletronica.json"

    val all: List<Score> =
        (HouseScores.all + TechnoScores.all + HardScores.all + StreetScores.all + WorldScores.all).sortedBy { it.number }

    private val pretty = Json { prettyPrint = true }

    /** Conteúdo de cada arquivo do catálogo, por nome. */
    fun files(): Map<String, String> {
        val songs = all.associateWith { it.song() }
        return songs.entries.associate { (score, song) -> "${score.id}.json" to song.encode() + "\n" } +
            (CATALOG to pretty.encodeToString(JsonArray.serializer(), catalog(songs)) + "\n")
    }

    fun seconds(song: Song): Double = TempoMap(song).seconds(song.lengthTicks)

    /** Um objeto por faixa, com os mesmos campos do `catalogo.json`: o app lê os dois com a mesma classe. */
    private fun catalog(songs: Map<Score, Song>): JsonArray = buildJsonArray {
        songs.forEach { (score, song) ->
            add(
                buildJsonObject {
                    put("numero", JsonPrimitive(score.number))
                    put("id", JsonPrimitive(score.id))
                    put("title", both(score.pt, score.en))
                    put("composer", JsonPrimitive(song.composer))
                    put("year", JsonPrimitive(song.year))
                    put("category", JsonPrimitive("eletronica"))
                    put("curiosity", both(score.factPt, score.factEn))
                    // Composição própria: não há partitura de origem para creditar.
                    put("source", JsonPrimitive(""))
                    put("sourceLicense", JsonPrimitive(""))
                    put("seconds", JsonPrimitive(seconds(song).roundToInt()))
                    put(
                        "key",
                        buildJsonObject {
                            put("tonic", JsonPrimitive(song.key.tonic))
                            put("minor", JsonPrimitive(song.key.minor))
                        },
                    )
                    put("style", JsonPrimitive(score.style.id))
                    put("bpm", JsonPrimitive(score.bpm))
                },
            )
        }
    }

    private fun both(pt: String, en: String): JsonObject = buildJsonObject {
        put("pt", JsonPrimitive(pt))
        put("en", JsonPrimitive(en))
    }
}

/**
 * `gravar <raiz do projeto>` escreve os arquivos do catálogo. `ver 3 5` imprime partitura, mapa de camadas, um compasso do segundo
 * drop e as regras das faixas 3 e 5; `ver` sozinho dá o resumo de todas.
 */
fun main(args: Array<String>) {
    if (args.firstOrNull() == "gravar") {
        val folder = File(args[1], Tracks.FOLDER).apply { mkdirs() }
        Tracks.files().forEach { (name, text) -> File(folder, name).writeText(text) }
        println("${Tracks.all.size} faixas em $folder")
        return
    }
    val picked = args.drop(1).map { it.toInt() }
    Tracks.all.filter { picked.isEmpty() || it.number in picked }.forEach { score ->
        val song = try {
            score.song()
        } catch (e: IllegalArgumentException) {
            println("${score.id}: ${e.message}")
            return@forEach
        }
        val size = song.encode().length / 1024
        val time = "%.0f s".format(Tracks.seconds(song))
        println("${score.id} | ${song.key.label()} | ${score.bpm} | $time | ${song.tracks.size} faixas | ${song.noteCount} notas | $size KB")
        if (picked.isNotEmpty()) {
            println(Sheet.print(song))
            println(Sheet.layers(song))
            // Dois compassos do último drop, onde o arranjo está cheio.
            val drop = song.sections.last { it.kind.name == "DROP" }.tick / 1920
            println(Sheet.bar(song, drop + 1))
            println(Sheet.bar(song, drop + 2))
        }
        (if (picked.isEmpty()) Critic.failures(song) else Critic.review(song)).forEach {
            println((if (it.passed) "  ok  " else "  NÃO ") + it.rule + ": " + it.detail.take(400))
        }
    }
}
