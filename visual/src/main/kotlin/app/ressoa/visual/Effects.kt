package app.ressoa.visual

/** Partes do app que têm palco. */
enum class StageArea { FREQUENCY, NOTES, CREATE, MUSIC, PLAY }

/** Um efeito na lista: como nasce e em quais áreas pode ser escolhido. */
class EffectEntry(
    val id: EffectId,
    val areas: Set<StageArea>,
    /** Só um dos dois é preenchido; nenhum quer dizer que o efeito ainda não existe. */
    val gl: (() -> GlEffect)? = null,
    val shader: (() -> ShaderEffect)? = null,
) {
    val exists: Boolean get() = gl != null || shader != null
}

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

    /** O efeito que de fato aparece: o que ainda não existe cai na Placa. */
    fun shown(id: EffectId): EffectId = if (entry(id).exists) id else EffectId.PLATE

    fun isShader(id: EffectId): Boolean = entry(shown(id)).shader != null

    /** Os que já existem e cabem em [area], na ordem da lista. */
    fun forArea(area: StageArea): List<EffectId> = all.filter { area in it.areas && it.exists }.map { it.id }

    fun createGl(id: EffectId): GlEffect = checkNotNull(entry(shown(id)).gl) { "$id não é um efeito em OpenGL" }()

    fun createShader(id: EffectId): ShaderEffect = checkNotNull(entry(shown(id)).shader) { "$id não é um efeito em AGSL" }()
}
