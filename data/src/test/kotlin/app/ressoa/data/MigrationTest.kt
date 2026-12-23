package app.ressoa.data

import android.database.sqlite.SQLiteDatabase
import app.ressoa.theory.compose.Mood
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.runBlocking
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.jsonArray
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import java.io.File
import kotlin.test.assertEquals
import kotlin.test.assertNull

@RunWith(RobolectricTestRunner::class)
class MigrationTest {
    /** Monta o banco como a versão [version] do app o deixava, a partir do esquema guardado no repositório. */
    private fun install(version: Int, insert: (SQLiteDatabase) -> Unit) {
        val schema = Json.parseToJsonElement(File("schemas/app.ressoa.data.RessoaDatabase/$version.json").readText())
            .jsonObject.getValue("database").jsonObject
        val file = context.getDatabasePath(RessoaDatabase.NAME).also { it.parentFile!!.mkdirs() }
        SQLiteDatabase.openOrCreateDatabase(file, null).use { db ->
            for (entity in schema.getValue("entities").jsonArray) {
                val table = entity.jsonObject.getValue("tableName").jsonPrimitive.content
                db.execSQL(entity.jsonObject.getValue("createSql").jsonPrimitive.content.replace("\${TABLE_NAME}", table))
            }
            for (query in schema.getValue("setupQueries").jsonArray) db.execSQL(query.jsonPrimitive.content)
            insert(db)
            db.version = version
        }
    }

    @Test
    fun songsFromVersion1SurviveAndStartWithoutARecipe() = runBlocking {
        val song = fullSong()
        // O conteúdo comprimido sai do próprio app, para o teste não repetir o formato.
        val maker = Session()
        maker.data.songs.save(song, SongOrigin.COMPOSED)
        maker.close()
        val file = context.getDatabasePath(RessoaDatabase.NAME)
        val row = SQLiteDatabase.openDatabase(file.path, null, SQLiteDatabase.OPEN_READONLY).use { db ->
            db.rawQuery("SELECT * FROM songs", null).use { c ->
                c.moveToFirst()
                android.content.ContentValues().also { values ->
                    for (i in 0 until c.columnCount) if (c.getColumnName(i) != "recipe") {
                        when (c.getType(i)) {
                            android.database.Cursor.FIELD_TYPE_BLOB -> values.put(c.getColumnName(i), c.getBlob(i))
                            android.database.Cursor.FIELD_TYPE_NULL -> values.putNull(c.getColumnName(i))
                            else -> values.put(c.getColumnName(i), c.getString(i))
                        }
                    }
                }
            }
        }
        context.deleteDatabase(RessoaDatabase.NAME)
        install(1) { it.insertOrThrow("songs", null, row) }

        val session = Session()
        assertEquals(song, session.data.songs.load(song.id))
        assertEquals(song.title, session.data.songs.observeSongs().first().single().title)
        assertNull(session.data.songs.recipe(song.id))
        val recipe = Recipe("samba", Mood.SAD, 60, 5)
        session.data.songs.save(song, recipe = recipe)
        assertEquals(recipe, session.data.songs.recipe(song.id))
        session.close()
    }
}
