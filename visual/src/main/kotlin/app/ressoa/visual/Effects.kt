package app.ressoa.visual

/** Partes do app que têm palco. */
enum class StageArea { FREQUENCY, NOTES, CREATE, MUSIC, PLAY }

/** Um efeito na lista: como nasce e em quais áreas pode ser escolhido. */
class EffectEntry(
    val id: EffectId,
    val areas: Set<StageArea>,
    /** Só um dos dois é preenchido. */
    val gl: (() -> GlEffect)? = null,
    val shader: (() -> ShaderEffect)? = null,
)

/**
 * A lista única dos 12 efeitos. Para um efeito novo aparecer no app e no laboratório, basta preencher `gl` ou `shader` aqui.
 */
object Effects {
    private val everywhere = StageArea.entries.toSet()
    private val withNotes = setOf(StageArea.NOTES, StageArea.CREATE, StageArea.MUSIC, StageArea.PLAY)
    private val withSongs = setOf(StageArea.CREATE, StageArea.MUSIC)

    val all = listOf(
        EffectEntry(EffectId.PLATE, everywhere, gl = ::PlateEffect),
        EffectEntry(EffectId.SCOPE, everywhere, gl = ::ScopeEffect),
        EffectEntry(EffectId.WATER, everywhere, shader = ::WaterEffect),
        EffectEntry(EffectId.SPEAKER, everywhere, gl = ::SpeakerEffect),
        EffectEntry(EffectId.LISSAJOUS, withNotes, gl = ::LissajousEffect),
        EffectEntry(EffectId.STRINGS, withNotes, gl = ::StringsEffect),
        EffectEntry(EffectId.SHAPES, withNotes, gl = ::ShapesEffect),
        EffectEntry(EffectId.RIVER, withSongs, gl = ::RiverEffect),
        EffectEntry(EffectId.AURORA, withSongs, gl = ::AuroraEffect),
        EffectEntry(EffectId.DUNES, withSongs, gl = ::DunesEffect),
        EffectEntry(EffectId.CONSTELLATION, withSongs, gl = ::ConstellationEffect),
        EffectEntry(EffectId.FIREWORKS, withNotes, gl = ::FireworksEffect),
    )

    private val byId = all.associateBy { it.id }

    fun entry(id: EffectId): EffectEntry = byId.getValue(id)

    fun isShader(id: EffectId): Boolean = entry(id).shader != null

    /** Os que cabem em [area], na ordem da lista. */
    fun forArea(area: StageArea): List<EffectId> = all.filter { area in it.areas }.map { it.id }

    fun createGl(id: EffectId): GlEffect = checkNotNull(entry(id).gl) { "$id não é um efeito em OpenGL" }()

    fun createShader(id: EffectId): ShaderEffect = checkNotNull(entry(id).shader) { "$id não é um efeito em AGSL" }()
}
