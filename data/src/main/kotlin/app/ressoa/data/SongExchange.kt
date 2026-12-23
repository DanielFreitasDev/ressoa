package app.ressoa.data

import androidx.room3.withWriteTransaction
import app.ressoa.theory.Song
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import java.util.UUID

/** Leva uma música da biblioteca para o arquivo `.ressoa` e traz de volta. */
class SongExchange internal constructor(private val db: Db, private val songs: SongLibrary, private val clock: () -> Long) {
    suspend fun export(songId: String): RessoaFile? {
        val song = songs.load(songId) ?: return null
        return db.io {
            val used = song.tracks.map { it.timbre }.distinct()
            val timbres = used.mapNotNull { timbres().find(it) }.map {
                FileTimbre(it.id, it.name, it.kind, Json.parseToJsonElement(it.json))
            }
            // Um desenho é usado direto por uma faixa ou citado dentro de um timbre.
            val drawingIds = (used + timbres.flatMap { it.data.strings() }).distinct().filter { it.startsWith(Drawing.ID_PREFIX) }
            val drawings = drawingIds.mapNotNull { drawings().find(it) }.map { FileDrawing(it.id, it.name, it.points) }
            RessoaFile(song, timbres, drawings)
        }
    }

    /**
     * Guarda o que veio no arquivo sem nunca escrever por cima do que a pessoa já tem: o que bate de id e difere
     * no conteúdo ganha id novo. Devolve o id da música guardada.
     */
    suspend fun import(file: RessoaFile): String {
        val newIds = mutableMapOf<String, String>()
        db.io {
            withWriteTransaction {
                for (drawing in file.drawings) {
                    val old = drawings().find(drawing.id)
                    if (old != null && old.name == drawing.name && old.points == drawing.points) continue
                    val id = if (old == null) drawing.id else Drawing.ID_PREFIX + UUID.randomUUID()
                    newIds[drawing.id] = id
                    drawings().put(Drawing(id, drawing.name, drawing.points, clock()))
                }
                for (timbre in file.timbres) {
                    val data = timbre.data.renamed(newIds)
                    val old = timbres().find(timbre.id)
                    if (old != null && old.name == timbre.name && old.kind == timbre.kind && Json.parseToJsonElement(old.json) == data) {
                        continue
                    }
                    val id = if (old == null) timbre.id else UserTimbre.ID_PREFIX + UUID.randomUUID()
                    newIds[timbre.id] = id
                    timbres().put(UserTimbre(id, timbre.name, timbre.kind, data.toString(), clock()))
                }
            }
        }
        val taken = songs.exists(file.song.id)
        val song: Song = file.song.copy(
            id = if (taken) UUID.randomUUID().toString() else file.song.id,
            tracks = file.song.tracks.map { it.copy(timbre = newIds[it.timbre] ?: it.timbre) },
        )
        songs.save(song, SongOrigin.IMPORTED, sourceId = file.song.id.takeIf { taken })
        return song.id
    }

    private fun JsonElement.strings(): List<String> = when (this) {
        is JsonObject -> values.flatMap { it.strings() }
        is JsonArray -> flatMap { it.strings() }
        is JsonPrimitive -> if (isString) listOf(content) else emptyList()
    }

    private fun JsonElement.renamed(ids: Map<String, String>): JsonElement = when (this) {
        is JsonObject -> JsonObject(mapValues { it.value.renamed(ids) })
        is JsonArray -> JsonArray(map { it.renamed(ids) })
        is JsonPrimitive -> if (isString) ids[content]?.let(::JsonPrimitive) ?: this else this
    }
}
