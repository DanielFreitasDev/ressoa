package app.ressoa.data

import android.util.Log
import androidx.room3.AutoMigration
import androidx.room3.ColumnTypeConverter
import androidx.room3.ColumnTypeConverters
import androidx.room3.Dao
import androidx.room3.Database
import androidx.room3.Entity
import androidx.room3.Insert
import androidx.room3.OnConflictStrategy
import androidx.room3.PrimaryKey
import androidx.room3.Query
import androidx.room3.RoomDatabase
import androidx.room3.Upsert
import kotlinx.coroutines.flow.Flow
import kotlinx.serialization.KSerializer
import kotlinx.serialization.builtins.ListSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json

@Database(
    entities = [SongRow::class, Drawing::class, UserTimbre::class, CatalogMark::class, PhoneFile::class, Speaker::class],
    version = 2,
    exportSchema = true,
    // 2: a receita guardada com cada música.
    autoMigrations = [AutoMigration(from = 1, to = 2)],
)
@ColumnTypeConverters(Converters::class)
internal abstract class RessoaDatabase : RoomDatabase() {
    abstract fun songs(): SongDao
    abstract fun drawings(): DrawingDao
    abstract fun timbres(): TimbreDao
    abstract fun marks(): CatalogMarkDao
    abstract fun phoneFiles(): PhoneFileDao
    abstract fun speakers(): SpeakerDao

    companion object {
        const val NAME = "ressoa.db"
    }
}

internal class Converters {
    // Tipos escritos por extenso: o KSP do Room não enxerga o que o plugin de serialização gera.
    private val floats: KSerializer<List<Float>> = ListSerializer(Float.serializer())
    private val curve: KSerializer<List<CurvePoint>> = ListSerializer(CurvePoint.serializer())

    @ColumnTypeConverter
    fun floatsToText(value: List<Float>): String = Json.encodeToString(floats, value)

    @ColumnTypeConverter
    fun textToFloats(value: String): List<Float> = orElse(emptyList()) { Json.decodeFromString(floats, value) }

    @ColumnTypeConverter
    fun curveToText(value: List<CurvePoint>): String = Json.encodeToString(curve, value)

    @ColumnTypeConverter
    fun textToCurve(value: String): List<CurvePoint> = orElse(emptyList()) { Json.decodeFromString(curve, value) }

    @ColumnTypeConverter
    fun recipeToText(value: Recipe?): String? = value?.let { Json.encodeToString(Recipe.serializer(), it) }

    /** Uma receita que não dá mais para ler, como a de um clima que saiu do app, não pode levar a música junto. */
    @ColumnTypeConverter
    fun textToRecipe(value: String?): Recipe? = value?.let { orElse(null) { Json.decodeFromString(Recipe.serializer(), it) } }

    /** Uma linha ilegível não pode derrubar a consulta, que leva junto todas as outras. */
    private fun <T> orElse(other: T, read: () -> T): T = try {
        read()
    } catch (e: IllegalArgumentException) {
        Log.w("RessoaDatabase", "valor ilegível no banco", e)
        other
    }
}

@Entity(tableName = "songs")
internal data class SongRow(
    @PrimaryKey val id: String,
    val title: String,
    val origin: SongOrigin,
    val style: String?,
    val durationSeconds: Int,
    val favorite: Boolean,
    val liked: Boolean,
    val sourceId: String?,
    val createdAt: Long,
    val updatedAt: Long,
    val deletedAt: Long?,
    val draft: Boolean,
    val recipe: Recipe?,
    // Fica por último: o SQLite não precisa atravessar um texto grande para ler as colunas da lista.
    val json: String,
)

private const val LIST_COLUMNS = "id, title, origin, style, durationSeconds, favorite, liked, sourceId, createdAt, updatedAt"

@Dao
internal interface SongDao {
    @Query("SELECT $LIST_COLUMNS FROM songs WHERE deletedAt IS NULL AND draft = :draft ORDER BY updatedAt DESC, createdAt DESC, id")
    fun observe(draft: Boolean): Flow<List<SongInfo>>

    @Query("SELECT * FROM songs WHERE id = :id")
    suspend fun find(id: String): SongRow?

    @Query("SELECT COUNT(*) FROM songs WHERE deletedAt IS NULL AND NOT draft AND instr(json, :text) > 0")
    suspend fun countContaining(text: String): Int

    @Upsert
    suspend fun put(row: SongRow)

    @Query("UPDATE songs SET favorite = :value WHERE id = :id")
    suspend fun setFavorite(id: String, value: Boolean)

    @Query("UPDATE songs SET liked = :value WHERE id = :id")
    suspend fun setLiked(id: String, value: Boolean)

    @Query("UPDATE songs SET deletedAt = :at WHERE id = :id")
    suspend fun setDeletedAt(id: String, at: Long?)

    @Query("DELETE FROM songs WHERE id = :id AND deletedAt IS NOT NULL")
    suspend fun purge(id: String)

    @Query("DELETE FROM songs WHERE id = :id AND draft = 1")
    suspend fun discardDraft(id: String)

    @Query("DELETE FROM songs WHERE deletedAt <= :limit")
    suspend fun purgeDeletedUntil(limit: Long)
}

@Dao
internal interface DrawingDao {
    @Query("SELECT * FROM drawings ORDER BY createdAt DESC, id")
    fun observe(): Flow<List<Drawing>>

    @Query("SELECT * FROM drawings WHERE id = :id")
    suspend fun find(id: String): Drawing?

    @Upsert
    suspend fun put(drawing: Drawing)

    @Query("DELETE FROM drawings WHERE id = :id")
    suspend fun delete(id: String)
}

@Dao
internal interface TimbreDao {
    @Query("SELECT * FROM timbres ORDER BY createdAt DESC, id")
    fun observe(): Flow<List<UserTimbre>>

    @Query("SELECT * FROM timbres WHERE id = :id")
    suspend fun find(id: String): UserTimbre?

    @Upsert
    suspend fun put(timbre: UserTimbre)

    @Query("DELETE FROM timbres WHERE id = :id")
    suspend fun delete(id: String)
}

@Dao
internal interface CatalogMarkDao {
    @Query("SELECT * FROM catalog_marks")
    fun observe(): Flow<List<CatalogMark>>

    @Query("SELECT * FROM catalog_marks WHERE songId = :songId")
    suspend fun find(songId: String): CatalogMark?

    @Upsert
    suspend fun put(mark: CatalogMark)
}

@Dao
internal interface PhoneFileDao {
    @Query("SELECT * FROM phone_files ORDER BY addedAt DESC, title, uri")
    fun observe(): Flow<List<PhoneFile>>

    // Incluir de novo o mesmo arquivo não muda o lugar dele na lista.
    @Insert(onConflict = OnConflictStrategy.IGNORE)
    suspend fun add(file: PhoneFile)

    @Query("DELETE FROM phone_files WHERE uri = :uri")
    suspend fun delete(uri: String)
}

@Dao
internal interface SpeakerDao {
    @Query("SELECT * FROM speakers ORDER BY name, deviceKey")
    fun observe(): Flow<List<Speaker>>

    @Query("SELECT * FROM speakers WHERE deviceKey = :deviceKey")
    fun observe(deviceKey: String): Flow<Speaker?>

    @Query("SELECT * FROM speakers WHERE deviceKey = :deviceKey")
    suspend fun find(deviceKey: String): Speaker?

    @Upsert
    suspend fun put(speaker: Speaker)

    @Query("DELETE FROM speakers WHERE deviceKey = :deviceKey")
    suspend fun delete(deviceKey: String)
}
