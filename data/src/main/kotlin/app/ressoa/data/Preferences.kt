package app.ressoa.data

import androidx.datastore.core.DataStore
import androidx.datastore.preferences.core.MutablePreferences
import androidx.datastore.preferences.core.booleanPreferencesKey
import androidx.datastore.preferences.core.edit
import androidx.datastore.preferences.core.emptyPreferences
import androidx.datastore.preferences.core.floatPreferencesKey
import androidx.datastore.preferences.core.stringPreferencesKey
import app.ressoa.engine.ToneSettings
import app.ressoa.theory.Scale
import app.ressoa.theory.ScaleKind
import app.ressoa.theory.compose.Mood
import app.ressoa.theory.skins.Skin
import app.ressoa.visual.EffectId
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.retryWhen
import kotlinx.serialization.KSerializer
import kotlinx.serialization.Serializable
import kotlinx.serialization.builtins.MapSerializer
import kotlinx.serialization.builtins.serializer
import kotlinx.serialization.json.Json
import java.io.IOException
import androidx.datastore.preferences.core.Preferences as Stored

enum class ThemeSetting { SYSTEM, LIGHT, DARK }

enum class AppArea { FREQUENCY, NOTES, CREATE, SONGS, PLAY }

/** A frequência que o widget e o botão das Configurações rápidas tocam. */
@Serializable
data class FavoriteTone(val name: String, val tone: ToneSettings)

/** A mesa da área Criar: o que está aberto, o caminho de volta e o que está escolhido para a próxima música. */
@Serializable
data class Bench(
    /** Ids das músicas por onde a pessoa passou, da mais antiga à mais nova. */
    val trail: List<String> = emptyList(),
    /** Qual delas está aberta. */
    val at: Int = -1,
    val style: String = "ciranda",
    val mood: Mood = Mood.HAPPY,
    val seconds: Int = 90,
    /** Camadas caladas e travadas na música aberta, pelo nome. */
    val silent: Set<String> = emptySet(),
    val locked: Set<String> = emptySet(),
)

/** A área Frequência como a pessoa deixou. As ondas ficam em [Settings.lastTone], porque o widget também as usa. */
@Serializable
data class FrequencyStand(
    /** O nome da aba. */
    val panel: String = "WAVE",
    /** Id da brincadeira que estava no lugar das ondas. */
    val toy: String? = null,
    val toyHz: Double = 0.0,
)

/** A área Notas como a pessoa deixou. O timbre e a escala ficam em [Settings], porque outras áreas também usam. */
@Serializable
data class NoteStand(
    /** O nome da aba. */
    val tab: String = "KEYS",
    /** O teremim tem um timbre só dele: o do piano some logo, e ali a nota precisa durar. */
    val theremin: String = "theremin",
    /** De 0, livre, a 1, colado nas notas da escala. */
    val snap: Float = 0.4f,
    val kit: String = "kit-acoustic",
    val bpm: Int = 110,
    /** Batidas da rajada em cada tempo. */
    val roll: Int = 4,
    /** Id da gravação que está na fita e ainda não foi para Criar. */
    val tape: String? = null,
)

/** A música que estava aberta em Músicas e como ela tocava. Na próxima abertura ela volta parada, no mesmo ponto. */
@Serializable
data class SongStand(
    /** O nome da aba de onde a fila saiu. */
    val shelf: String = "CLASSICAL",
    /** O id no catálogo ou, na aba do celular, o endereço do arquivo. */
    val song: String? = null,
    /** Em tiques, na música em notas; em segundos, no arquivo. */
    val place: Double = 0.0,
    /** O nome da ordem da fila. */
    val order: String = "LIST",
    val skin: Skin = Skin.INSTRUMENTS,
    val speed: Double = 1.0,
    val transpose: Int = 0,
)

data class Settings(
    val theme: ThemeSetting = ThemeSetting.SYSTEM,
    val reduceEffects: Boolean = false,
    val lastTone: ToneSettings = ToneSettings(),
    val favoriteTone: FavoriteTone? = null,
    /** Área sem entrada usa o efeito automático. */
    val effects: Map<AppArea, EffectId> = emptyMap(),
    val lastTimbre: String = "piano",
    val lastScale: Scale = Scale(0, ScaleKind.MAJOR),
    val kidsMaxVolume: Float = 0.5f,
    /** A pessoa já leu como se sai de Brincar. */
    val kidsIntroSeen: Boolean = false,
    val speakerProtection: Boolean = true,
    /** O Treme-caixa das músicas usa o ponto medido em cada caixinha. */
    val songsUseSpot: Boolean = true,
    /** O grave que a caixinha não alcança vira harmônicos que ela alcança. */
    val bassHarmonics: Boolean = true,
    val bassVibration: Boolean = true,
    val lastArea: AppArea = AppArea.FREQUENCY,
    val frequencyStand: FrequencyStand = FrequencyStand(),
    val bench: Bench = Bench(),
    val noteStand: NoteStand = NoteStand(),
    val songStand: SongStand = SongStand(),
)

class Preferences internal constructor(private val store: DataStore<Stored>) {
    val settings: Flow<Settings> = store.data
        .retryWhen { e, attempt ->
            if (e !is IOException) return@retryWhen false
            // O app abre com o padrão e segue tentando: desistir deixaria os ajustes surdos até ele reabrir.
            if (attempt == 0L) emit(emptyPreferences())
            delay(RETRY_MILLIS)
            true
        }
        .map(::read)
        .distinctUntilChanged()

    suspend fun update(transform: (Settings) -> Settings) {
        store.edit { write(it, transform(read(it))) }
    }

    /** Cada campo é lido sozinho: um valor estragado volta ao padrão sem levar os outros junto. */
    private fun read(stored: Stored): Settings {
        // A leitura por chave tipada estoura se o tipo gravado for outro.
        val raw = stored.asMap().mapKeys { it.key.name }
        fun text(key: Stored.Key<String>) = raw[key.name] as? String
        fun flag(key: Stored.Key<Boolean>, default: Boolean) = raw[key.name] as? Boolean ?: default
        fun <T> decode(key: Stored.Key<String>, serializer: KSerializer<T>): T? =
            text(key)?.let { runCatching { json.decodeFromString(serializer, it) }.getOrNull() }

        val default = Settings()
        return Settings(
            theme = enumOrNull<ThemeSetting>(text(THEME)) ?: default.theme,
            reduceEffects = flag(REDUCE_EFFECTS, default.reduceEffects),
            lastTone = decode(LAST_TONE, ToneSettings.serializer())?.takeIf { it.playable() } ?: default.lastTone,
            favoriteTone = decode(FAVORITE_TONE, FavoriteTone.serializer())?.takeIf { it.tone.playable() },
            effects = decode(EFFECTS, effectsSerializer).orEmpty().mapNotNull { (area, effect) ->
                val knownArea = enumOrNull<AppArea>(area) ?: return@mapNotNull null
                val knownEffect = enumOrNull<EffectId>(effect) ?: return@mapNotNull null
                knownArea to knownEffect
            }.toMap(),
            lastTimbre = text(LAST_TIMBRE)?.takeIf { it.isNotBlank() } ?: default.lastTimbre,
            lastScale = decode(LAST_SCALE, Scale.serializer())?.takeIf { it.tonic in 0..11 } ?: default.lastScale,
            kidsMaxVolume = (raw[KIDS_VOLUME.name] as? Float)?.takeIf { it in 0f..1f } ?: default.kidsMaxVolume,
            kidsIntroSeen = flag(KIDS_INTRO_SEEN, default.kidsIntroSeen),
            speakerProtection = flag(SPEAKER_PROTECTION, default.speakerProtection),
            songsUseSpot = flag(SONGS_USE_SPOT, default.songsUseSpot),
            bassHarmonics = flag(BASS_HARMONICS, default.bassHarmonics),
            bassVibration = flag(BASS_VIBRATION, default.bassVibration),
            lastArea = enumOrNull<AppArea>(text(LAST_AREA)) ?: default.lastArea,
            frequencyStand = decode(FREQUENCY_STAND, FrequencyStand.serializer()) ?: default.frequencyStand,
            bench = decode(BENCH, Bench.serializer()) ?: default.bench,
            noteStand = decode(NOTE_STAND, NoteStand.serializer())?.takeIf { it.snap in 0f..1f && it.bpm in 40..240 && it.roll in 1..12 }
                ?: default.noteStand,
            songStand = decode(SONG_STAND, SongStand.serializer())
                ?.takeIf { it.place >= 0 && it.speed in 0.5..2.0 && it.transpose in -12..12 } ?: default.songStand,
        )
    }

    private fun write(out: MutablePreferences, value: Settings) {
        out[THEME] = value.theme.name
        out[REDUCE_EFFECTS] = value.reduceEffects
        out[LAST_TONE] = json.encodeToString(ToneSettings.serializer(), value.lastTone)
        val favorite = value.favoriteTone
        if (favorite == null) out.remove(FAVORITE_TONE) else out[FAVORITE_TONE] = json.encodeToString(FavoriteTone.serializer(), favorite)
        out[EFFECTS] = json.encodeToString(effectsSerializer, value.effects.entries.associate { it.key.name to it.value.name })
        out[LAST_TIMBRE] = value.lastTimbre
        out[LAST_SCALE] = json.encodeToString(Scale.serializer(), value.lastScale)
        out[KIDS_VOLUME] = value.kidsMaxVolume
        out[KIDS_INTRO_SEEN] = value.kidsIntroSeen
        out[SPEAKER_PROTECTION] = value.speakerProtection
        out[SONGS_USE_SPOT] = value.songsUseSpot
        out[BASS_HARMONICS] = value.bassHarmonics
        out[BASS_VIBRATION] = value.bassVibration
        out[LAST_AREA] = value.lastArea.name
        out[FREQUENCY_STAND] = json.encodeToString(FrequencyStand.serializer(), value.frequencyStand)
        out[BENCH] = json.encodeToString(Bench.serializer(), value.bench)
        out[NOTE_STAND] = json.encodeToString(NoteStand.serializer(), value.noteStand)
        out[SONG_STAND] = json.encodeToString(SongStand.serializer(), value.songStand)
    }

    private fun ToneSettings.playable(): Boolean = voices.size in 1..ToneSettings.MAX_VOICES &&
        voices.all { it.hz in ToneSettings.MIN_HZ..ToneSettings.MAX_HZ && it.gain in 0f..1f && it.pan in -1f..1f }

    private inline fun <reified E : Enum<E>> enumOrNull(name: String?): E? = enumValues<E>().firstOrNull { it.name == name }

    private companion object {
        const val RETRY_MILLIS = 1_000L
        val json = Json { ignoreUnknownKeys = true }
        val effectsSerializer = MapSerializer(String.serializer(), String.serializer())

        val THEME = stringPreferencesKey("theme")
        val REDUCE_EFFECTS = booleanPreferencesKey("reduce_effects")
        val LAST_TONE = stringPreferencesKey("last_tone")
        val FAVORITE_TONE = stringPreferencesKey("favorite_tone")
        val EFFECTS = stringPreferencesKey("effects")
        val LAST_TIMBRE = stringPreferencesKey("last_timbre")
        val LAST_SCALE = stringPreferencesKey("last_scale")
        val KIDS_VOLUME = floatPreferencesKey("kids_max_volume")
        val KIDS_INTRO_SEEN = booleanPreferencesKey("kids_intro_seen")
        val SPEAKER_PROTECTION = booleanPreferencesKey("speaker_protection")
        val SONGS_USE_SPOT = booleanPreferencesKey("songs_use_spot")
        val BASS_HARMONICS = booleanPreferencesKey("bass_harmonics")
        val BASS_VIBRATION = booleanPreferencesKey("bass_vibration")
        val LAST_AREA = stringPreferencesKey("last_area")
        val FREQUENCY_STAND = stringPreferencesKey("frequency_stand")
        val BENCH = stringPreferencesKey("bench")
        val NOTE_STAND = stringPreferencesKey("note_stand")
        val SONG_STAND = stringPreferencesKey("song_stand")
    }
}
