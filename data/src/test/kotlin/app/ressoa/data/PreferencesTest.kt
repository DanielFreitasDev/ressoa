package app.ressoa.data

import androidx.datastore.preferences.core.PreferenceDataStoreFactory
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.intPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import androidx.datastore.preferences.preferencesDataStoreFile
import app.ressoa.engine.ToneSettings
import app.ressoa.engine.ToneVoice
import app.ressoa.engine.WaveKind
import app.ressoa.theory.Scale
import app.ressoa.theory.ScaleKind
import app.ressoa.theory.compose.Mood
import app.ressoa.theory.skins.Skin
import app.ressoa.visual.EffectId
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.cancelAndJoin
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.launch
import kotlinx.coroutines.runBlocking
import kotlinx.coroutines.withTimeout
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import kotlin.test.assertEquals
import kotlin.test.assertTrue

@RunWith(RobolectricTestRunner::class)
class PreferencesTest {
    private suspend fun read(): Settings {
        val session = Session()
        return session.data.preferences.settings.first().also { session.close() }
    }

    @Test
    fun startsWithTheDefaults() = runBlocking {
        val settings = read()
        assertEquals(Settings(), settings)
        assertEquals(ThemeSetting.SYSTEM, settings.theme)
    }

    @Test
    fun everyFieldSurvivesARestart() = runBlocking {
        val tone = ToneSettings(listOf(ToneVoice(wave = WaveKind.DRAWN, hz = 45.5, drawing = listOf(0f, 1f, -1f))))
        val chosen = Settings(
            theme = ThemeSetting.DARK,
            reduceEffects = true,
            lastTone = tone,
            favoriteTone = FavoriteTone("Tremedeira", tone),
            effects = mapOf(AppArea.NOTES to EffectId.WATER, AppArea.SONGS to EffectId.AURORA),
            lastTimbre = "harp",
            lastScale = Scale(7, ScaleKind.BLUES),
            kidsMaxVolume = 0.3f,
            kidsIntroSeen = true,
            speakerProtection = false,
            songsUseSpot = false,
            bassHarmonics = false,
            bassVibration = false,
            lastArea = AppArea.CREATE,
            frequencyStand = FrequencyStand("TOYS", "robo", 330.5),
            bench = Bench(listOf("a", "b"), 0, "techno", Mood.SAD, 200, setOf("BASS"), setOf("DRUMS")),
            noteStand = NoteStand("THEREMIN", "violin", 0.9f, "kit-808", 96, 6, tape = "fita"),
            songStand = SongStand("BRAZIL", "asa-branca", 9_600.5, "SHUFFLE", Skin.MUSIC_BOX, 0.75, -3),
        )
        val session = Session()
        session.data.preferences.update { chosen }
        session.close()
        assertEquals(chosen, read())

        val again = Session()
        again.data.preferences.update { it.copy(favoriteTone = null) }
        again.close()
        assertEquals(chosen.copy(favoriteTone = null), read())
    }

    @Test
    fun damagedValuesFallBackOneByOne() = runBlocking {
        val job = Job()
        val store = PreferenceDataStoreFactory.create(scope = CoroutineScope(job)) { context.preferencesDataStoreFile("settings") }
        store.edit {
            it[stringPreferencesKey("theme")] = "ROXO"
            it[stringPreferencesKey("reduce_effects")] = "sim"
            it[stringPreferencesKey("last_tone")] = """{"voices":[]}"""
            it[stringPreferencesKey("favorite_tone")] = "{quebrado"
            it[stringPreferencesKey("effects")] = """{"NOTES":"WATER","SOTAO":"WATER","SONGS":"LAVA"}"""
            it[intPreferencesKey("last_timbre")] = 3
            it[stringPreferencesKey("last_scale")] = """{"tonic":40,"kind":"MAJOR"}"""
            it[floatPreferencesKey("kids_max_volume")] = 9f
            it[booleanPreferencesKey("speaker_protection")] = false
            it[stringPreferencesKey("last_area")] = "SONGS"
            it[stringPreferencesKey("song_stand")] = """{"song":"asa-branca","speed":40}"""
        }
        job.cancelAndJoin()

        assertEquals(
            Settings(effects = mapOf(AppArea.NOTES to EffectId.WATER), speakerProtection = false, lastArea = AppArea.SONGS),
            read(),
        )
    }

    @Test
    fun diskErrorShowsTheDefaultsAndKeepsTrying() = runBlocking {
        // Uma pasta no lugar do arquivo: existe, e ler dá erro.
        val file = context.preferencesDataStoreFile("settings")
        assertTrue(file.mkdirs())
        val session = Session()
        val seen = Channel<Settings>(Channel.UNLIMITED)
        val watching = launch { session.data.preferences.settings.collect(seen::send) }
        assertEquals(Settings(), withTimeout(20_000) { seen.receive() })
        assertTrue(file.delete())
        session.data.preferences.update { it.copy(reduceEffects = true) }
        assertEquals(true, withTimeout(20_000) { seen.receive() }.reduceEffects)
        watching.cancel()
        session.close()
    }

    @Test
    fun unreadableFileFallsBackToTheDefaultsAndAcceptsNewValues() = runBlocking {
        context.preferencesDataStoreFile("settings").apply { parentFile?.mkdirs() }.writeBytes(ByteArray(64) { -1 })
        assertEquals(Settings(), read())
        val session = Session()
        session.data.preferences.update { it.copy(reduceEffects = true) }
        session.close()
        assertEquals(true, read().reduceEffects)
    }
}
