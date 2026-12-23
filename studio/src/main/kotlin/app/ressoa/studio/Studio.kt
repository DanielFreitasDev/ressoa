package app.ressoa.studio

import app.ressoa.engine.SoundBank
import app.ressoa.theory.Song
import app.ressoa.theory.compose.ComposeRequest
import app.ressoa.theory.compose.Composer
import app.ressoa.theory.compose.Mood
import app.ressoa.theory.compose.Styles
import app.ressoa.theory.skins.Skin
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import java.io.File
import java.util.concurrent.Executors
import java.util.concurrent.atomic.AtomicInteger

/** As músicas e os sons do app, lidos das pastas do projeto. */
class Studio(val root: File) {
    val songs = File(root, "songs/src/main/assets/songs")

    /** Quanto somar a cada música, nas seis roupagens. */
    val levels = File(songs, "volumes.json")

    /** O volume de cada faixa, por música e nome da faixa. */
    val mix = File(root, "tools/musicas/mistura.json")

    /** Com espaço para todas as gravações: medir 162 músicas não pode abrir o mesmo piano 162 vezes. */
    val bank = SoundBank({ File(root, "samples/src/main/assets/samples/$it").inputStream().buffered() }, maxBytes = 3L shl 30)

    /** Uma música do catálogo (`fur-elise`), vestida (`fur-elise@CHIPTUNE`) ou composta na hora (`compor:samba:7`). */
    fun song(name: String): Song {
        val parts = name.split(':')
        if (parts.size > 1) {
            val style = Styles.all.first { it.id == parts[1] }
            return Composer.compose(ComposeRequest(style, Mood.entries[parts[2].toInt() % Mood.entries.size], 90, parts[2].toLong()))
        }
        val id = name.substringBefore('@')
        val skin = name.substringAfter('@', Skin.INSTRUMENTS.name)
        return Skin.valueOf(skin).dress(Song.decode(File(songs, "$id.json").readText()))
    }

    private val lists: Map<String, List<String>> by lazy {
        listOf("catalogo", "eletronica").associateWith { list ->
            Json.parseToJsonElement(File(songs, "$list.json").readText()).jsonArray
                .map { it.jsonObject.getValue("id").jsonPrimitive.content }
        }
    }

    /** Todos os ids, na ordem das listas. */
    val ids: List<String> get() = lists.values.flatten()

    /** Os ids pedidos, um a um ou pelo nome da lista, ou todos quando não pediram nenhum. */
    fun pick(wanted: List<String>): List<String> {
        val picked = wanted.flatMap { lists[it] ?: listOf(it) }
        val unknown = picked.filter { ':' !in it && it.substringBefore('@') !in ids }
        require(unknown.isEmpty()) { "não estão no catálogo: $unknown" }
        return picked.ifEmpty { ids }
    }
}

/** Faz [work] em cada item, vários ao mesmo tempo, e devolve na mesma ordem. O primeiro erro interrompe tudo. */
fun <T, R> List<T>.together(threads: Int = THREADS, work: (T) -> R): List<R> {
    val pool = Executors.newFixedThreadPool(threads)
    val done = AtomicInteger()
    try {
        val results = map { item ->
            pool.submit<R> { work(item).also { if (done.incrementAndGet() % 20 == 0) System.err.println("  $done de $size") } }
        }
        return results.map { it.get() }
    } finally {
        pool.shutdownNow()
    }
}

/** Metade da máquina, para o resto dela continuar respondendo. */
val THREADS: Int = System.getProperty("ressoa.threads")?.toInt() ?: (Runtime.getRuntime().availableProcessors() / 2)
