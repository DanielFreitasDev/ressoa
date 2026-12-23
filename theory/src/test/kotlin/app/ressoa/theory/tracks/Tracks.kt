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
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import kotlin.math.roundToInt

/** As faixas eletrônicas do catálogo, na ordem do pedido. */
object Tracks {
    /** Onde os arquivos moram, a partir da raiz do projeto. */
    const val FOLDER = "songs/src/main/assets/songs"
    const val CATALOG = "eletronica.json"

    val all: List<Score> =
        (HouseScores.all + TechnoScores.all + HardScores.all + StreetScores.all + WorldScores.all).sortedBy { it.number }

    /** A pasta das músicas, procurada para cima: o Gradle roda os testes de dentro do módulo. */
    val folder: File by lazy {
        generateSequence(File("").absoluteFile) { it.parentFile }.map { File(it, FOLDER) }.first { it.isDirectory }
    }

    private val pretty = Json { prettyPrint = true }

    /** O que o catálogo diz de uma faixa. A versão herda autor, país, ano e partitura da ficha da música de origem, [origin]. */
    class Entry(
        val number: Int, val id: String, val pt: String, val en: String, val factPt: String, val factEn: String, val style: String,
        val bpm: Int, val song: Song, val origin: JsonObject? = null,
    )

    val entries: List<Entry> by lazy {
        all.map { Entry(it.number, it.id, it.pt, it.en, it.factPt, it.factEn, it.style.id, it.bpm, it.finished()) } + versions()
    }

    fun versions(picked: List<Version> = Versions.all): List<Entry> {
        val origins = Json.parseToJsonElement(File(folder, "catalogo.json").readText()).jsonArray.map { it.jsonObject }
        return picked.map { v ->
            val origin = origins.first { it.getValue("id").jsonPrimitive.content == v.from }
            Entry(v.number, v.id, v.pt, v.en, v.factPt, v.factEn, v.genre, v.bpm, v.song(), origin)
        }
    }

    /** Conteúdo de cada arquivo do catálogo, por nome. */
    fun files(): Map<String, String> = entries.associate { "${it.id}.json" to it.song.encode() + "\n" } +
        (CATALOG to pretty.encodeToString(JsonArray.serializer(), catalog(entries)) + "\n")

    fun seconds(song: Song): Double = TempoMap(song).seconds(song.lengthTicks)

    /** Um objeto por faixa, com os mesmos campos do `catalogo.json`: o app lê os dois com a mesma classe. */
    private fun catalog(entries: List<Entry>): JsonArray = buildJsonArray {
        entries.forEach { entry ->
            val song = entry.song
            add(
                buildJsonObject {
                    put("numero", JsonPrimitive(entry.number))
                    put("id", JsonPrimitive(entry.id))
                    put("title", both(entry.pt, entry.en))
                    put("composer", entry.origin?.get("composer") ?: JsonPrimitive(song.composer))
                    entry.origin?.get("country")?.let { put("country", it) }
                    put("year", JsonPrimitive(song.year))
                    put("category", JsonPrimitive("eletronica"))
                    put("curiosity", both(entry.factPt, entry.factEn))
                    // Composição própria: não há partitura de origem para creditar.
                    for (field in listOf("source", "sourceLicense")) put(field, entry.origin?.get(field) ?: JsonPrimitive(""))
                    put("seconds", JsonPrimitive(seconds(song).roundToInt()))
                    put(
                        "key",
                        buildJsonObject {
                            put("tonic", JsonPrimitive(song.key.tonic))
                            put("minor", JsonPrimitive(song.key.minor))
                        },
                    )
                    put("style", JsonPrimitive(entry.style))
                    put("bpm", JsonPrimitive(entry.bpm))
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
 * drop, as regras e as medidas dos drops das faixas 3 e 5; `ver` sozinho dá o resumo de todas.
 */
fun main(args: Array<String>) {
    if (args.firstOrNull() == "gravar") {
        val folder = File(args[1], Tracks.FOLDER).apply { mkdirs() }
        Tracks.files().forEach { (name, text) -> File(folder, name).writeText(text) }
        println("${Tracks.entries.size} faixas em $folder")
        return
    }
    val picked = args.drop(1).map { it.toInt() }
    val makers = Tracks.all.map { Triple(it.number, it.id, it::finished) } + Versions.all.map { Triple(it.number, it.id, it::song) }
    makers.filter { picked.isEmpty() || it.first in picked }.forEach { (_, id, make) ->
        val song = try {
            make()
        } catch (e: IllegalArgumentException) {
            println("$id: ${e.message}")
            return@forEach
        }
        val size = song.encode().length / 1024
        val time = "%.0f s".format(Tracks.seconds(song))
        println("$id | ${song.key.label()} | ${song.tempos.first().bpm} | $time | ${song.tracks.size} faixas | $size KB")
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
        // Nas versões de clássicos o gancho do drop é o tema, que já se ouviu antes.
        if (Tracks.all.any { it.id == id }) Drops(song).run {
            println("  drop: já ouvido %.0f%%, repetido no último %.0f%%, notas x%.2f, novas %s, baixo na fundamental %.0f%%"
                .format(100 * heard, 100 * repeated, growth, newcomers, 100 * rooted))
            problems().forEach { println("  NÃO DROP: $it") }
        }
    }
}
