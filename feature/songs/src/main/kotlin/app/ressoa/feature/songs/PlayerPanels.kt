package app.ressoa.feature.songs

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.ressoa.design.Fader
import app.ressoa.design.Piano
import app.ressoa.design.PianoState
import app.ressoa.design.PlateKey
import app.ressoa.design.Ressoa
import app.ressoa.design.RessoaIcons
import app.ressoa.design.RessoaType
import app.ressoa.design.StripCell
import app.ressoa.design.TabMark
import app.ressoa.design.choiceRow
import app.ressoa.design.namedRow
import app.ressoa.design.noteName
import app.ressoa.design.plateScroll
import app.ressoa.design.readerIsOn
import app.ressoa.design.rememberPianoState
import app.ressoa.design.rememberStripScroll
import app.ressoa.design.stripPlace
import app.ressoa.design.stripScroll
import app.ressoa.design.tabMark
import app.ressoa.engine.OutputParam
import app.ressoa.playback.DeckState
import app.ressoa.playback.Layer
import app.ressoa.songs.CatalogSong
import app.ressoa.sound.ui.LayerGlyph
import app.ressoa.sound.ui.layerMarks
import app.ressoa.sound.ui.layerName
import app.ressoa.sound.ui.rememberMelody
import app.ressoa.sound.ui.ticksIn
import app.ressoa.theory.SectionKind
import app.ressoa.theory.Song
import app.ressoa.theory.TempoMap
import app.ressoa.theory.compose.Styles
import app.ressoa.theory.skins.Skin
import app.ressoa.theory.vary.ModeChange
import app.ressoa.theory.vary.Ornament
import app.ressoa.theory.vary.RhythmChange
import app.ressoa.theory.vary.Variation
import kotlin.math.log2
import kotlin.math.pow
import kotlin.math.roundToInt
import kotlin.random.Random

@Composable
internal fun SkinPanel(state: SongsState, deck: DeckState, accent: State<Color>) {
    val m = Ressoa.material
    val english = Ressoa.english
    val group = stringResource(R.string.panel_skin)
    val strip = rememberStripScroll(deck.skin)
    Row(Modifier.fillMaxSize().stripScroll(strip).choiceRow(group).padding(horizontal = 12.dp)) {
        Skin.entries.forEach { skin ->
            val on = skin == deck.skin
            StripCell(if (english) skin.en else skin.pt, on, { state.deck.setSkin(skin) }, Modifier.stripPlace(strip, skin), 80.dp) {
                SkinGlyph(skin, { if (on) accent.value else m.resting }, Modifier.size(56.dp, 26.dp), if (on) 2.6.dp else 1.6.dp)
            }
        }
    }
}

/** Outro ritmo, outro modo, enfeites: cada toque recria a música na hora, do mesmo ponto. Tocar de novo no marcado desfaz. */
@Composable
internal fun VaryPanel(state: SongsState, deck: DeckState, accent: State<Color>) {
    val m = Ressoa.material
    val now = deck.variation ?: Variation()
    val group = stringResource(R.string.panel_vary)
    val strip = rememberStripScroll(now.rhythm.takeIf { it != RhythmChange.KEEP } ?: now.ornaments.firstOrNull())
    val minor = deck.original?.key?.minor == true

    fun apply(next: Variation) = state.deck.setVariation(next.takeIf { it.copy(seed = 0) != Variation() })

    // O sorteio, o outro modo, os ritmos e os enfeites.
    val count = 1 + RhythmChange.entries.size + Ornament.entries.size
    Row(Modifier.fillMaxSize().stripScroll(strip).namedRow(group, count).padding(horizontal = 12.dp)) {
        StripCell(stringResource(R.string.vary_random), false, { apply(randomVariation(now, minor)) }, role = Role.Button) {
            Icon(RessoaIcons.Dice, null, Modifier.size(26.dp), tint = m.resting)
        }
        Divider()
        RhythmChange.entries.filter { it != RhythmChange.KEEP }.forEach { rhythm ->
            val on = now.rhythm == rhythm
            val pick = { apply(now.copy(rhythm = if (on) RhythmChange.KEEP else rhythm)) }
            StripCell(rhythmName(rhythm), on, pick, Modifier.stripPlace(strip, rhythm)) {
                DotGlyph(rhythm.dots, { if (on) accent.value else m.resting }, Modifier.size(48.dp, 24.dp))
            }
        }
        Divider()
        // Só o modo contrário: o da própria música não muda nada.
        val other = if (minor) ModeChange.MAJOR else ModeChange.MINOR
        val swapped = now.mode == other
        StripCell(
            stringResource(if (minor) R.string.vary_major else R.string.vary_minor), swapped,
            { apply(now.copy(mode = if (swapped) ModeChange.KEEP else other)) },
        ) {
            DotGlyph(modeDots(!minor), { if (swapped) accent.value else m.resting }, Modifier.size(48.dp, 26.dp))
        }
        Divider()
        Ornament.entries.forEach { ornament ->
            val on = ornament in now.ornaments
            val toggle = { apply(now.copy(ornaments = if (on) now.ornaments - ornament else now.ornaments + ornament)) }
            StripCell(ornamentName(ornament), on, toggle, Modifier.stripPlace(strip, ornament), role = Role.Checkbox) {
                DotGlyph(ornament.dots, { if (on) accent.value else m.resting }, Modifier.size(48.dp, 26.dp))
            }
        }
    }
}

/** Sorteia uma variação diferente da atual: sempre um ritmo ou o outro modo, e às vezes um ou dois enfeites. */
private fun randomVariation(now: Variation, minor: Boolean): Variation {
    val other = if (minor) ModeChange.MAJOR else ModeChange.MINOR
    while (true) {
        val next = Variation(
            rhythm = RhythmChange.entries.random(), mode = if (Random.nextInt(3) == 0) other else ModeChange.KEEP,
            ornaments = Ornament.entries.shuffled().take(Random.nextInt(3)).toSet(), seed = Random.nextLong(1, 1_000_000),
        )
        if ((next.rhythm != RhythmChange.KEEP || next.mode != ModeChange.KEEP) && next.copy(seed = 0) != now.copy(seed = 0)) return next
    }
}

@Composable
private fun Divider() {
    val m = Ressoa.material
    Spacer(
        Modifier.width(13.dp).fillMaxHeight().padding(vertical = 10.dp).drawBehind {
            drawLine(m.outline, Offset(size.width / 2, 0f), Offset(size.width / 2, size.height), 1.dp.toPx())
        },
    )
}

@Composable
internal fun LayersPanel(state: SongsState, deck: DeckState, playing: Boolean) {
    val m = Ressoa.material
    val song = deck.song ?: return
    val transport by state.deck.transport.collectAsStateWithLifecycle()
    val group = stringResource(R.string.panel_layers)
    val layers = remember(song) {
        Layer.entries.filter { it.isIn(song) }
            .map { layer -> layer to layerMarks(song, song.tracks.indices.filter { song.tracks[it].role in layer.roles }) }
    }
    val names = layers.map { layerName(it.first) }
    Row(Modifier.fillMaxSize().namedRow(group, layers.size).padding(horizontal = 12.dp)) {
        layers.forEachIndexed { i, (layer, marks) ->
            val on = layer !in deck.silent
            StripCell(names[i], on, { state.deck.setLayer(layer, !on) }, Modifier.weight(1f), role = Role.Switch, words = names) {
                // A bateria não tem altura: fica na cor do grão.
                LayerGlyph(
                    marks, on, layer == Layer.DRUMS,
                    { if (playing && layer != Layer.DRUMS) m.note(it + transport.transpose) else m.grain }, m.resting,
                    Modifier.size(56.dp, 26.dp),
                )
            }
        }
    }
}

/** Velocidade, tom e o trecho que se repete, marcado na fita. */
@Composable
internal fun TempoPanel(state: SongsState, deck: DeckState, accent: State<Color>) {
    val transport by state.deck.transport.collectAsStateWithLifecycle()
    Row(Modifier.fillMaxSize().padding(horizontal = 16.dp), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        // Cada metade do curso dobra: 50% à esquerda, 100% no meio, 200% à direita.
        Fader(
            { (log2(transport.speed).toFloat() + 1) / 2 }, { state.deck.setSpeed((2.0.pow(it * 2.0 - 1) * 100).roundToInt() / 100.0) },
            stringResource(R.string.tempo_speed), "${(transport.speed * 100).roundToInt()}%", { accent.value },
            Modifier.weight(1f), center = true,
        )
        Fader(
            { (transport.transpose + 12) / 24f }, { state.deck.setTranspose((it * 24).roundToInt() - 12) },
            stringResource(R.string.tempo_key), signed(transport.transpose), { accent.value }, Modifier.weight(1f), center = true,
        )
        val on = transport.loop != null
        PlateKey(
            stringResource(R.string.tempo_section), { if (on) state.deck.clearLoop() else loopHere(state, deck) }, Modifier.width(104.dp),
            stringResource(if (on) R.string.tempo_section_off else R.string.tempo_section_on), RessoaIcons.Section, on,
            accent = { accent.value },
        )
    }
}

/** O trecho começa valendo a seção que está tocando; as pontas depois se arrastam na fita. */
private fun loopHere(state: SongsState, deck: DeckState) {
    val song = deck.song ?: return
    val bars = TempoMap(song).barStarts(song.lengthTicks) + song.lengthTicks
    val tick = state.deck.place.value.tick
    val marks = song.sections.map { it.tick }.sorted() + song.lengthTicks
    val from = marks.lastOrNull { it <= tick } ?: 0
    val to = marks.firstOrNull { it > tick } ?: song.lengthTicks
    // Música sem seções, ou com uma só: quatro compassos a partir do atual.
    if (from == 0 && to == song.lengthTicks) {
        val bar = bars.indexOfLast { it <= tick }.coerceIn(0, bars.lastIndex - 1)
        state.deck.setLoop(bars[bar], bars[(bar + 4).coerceAtMost(bars.lastIndex)])
    } else {
        state.deck.setLoop(from, to)
    }
}

private fun signed(value: Int) = if (value > 0) "+$value" else if (value < 0) "−${-value}" else "0"

/** O piano com as teclas da melodia clareando um pouco antes da hora. */
@Composable
internal fun AlongPanel(state: SongsState, song: Song?) {
    val line = rememberMelody(state.deck)
    LaunchedEffect(song) { song?.let { state.keepKeysReady(it) } }
    val transport by state.deck.transport.collectAsStateWithLifecycle()
    val position = state.deck.place.collectAsStateWithLifecycle()
    val shift = transport.transpose
    val none = remember { FloatArray(128) }
    val lights by remember(line, shift, transport.playing) {
        derivedStateOf {
            if (transport.playing) line?.lights(position.value.tick, position.value.ticksIn(AHEAD_SECONDS), shift) ?: none else none
        }
    }
    val piano = rememberPianoState()
    // O teclado acompanha a melodia: quando a próxima nota cai fora da vista, ele anda até ela.
    LaunchedEffect(line, shift) { line?.let { piano.center(it.range.first + shift..it.range.last + shift) } }
    val next by remember(line, shift) { derivedStateOf { lights.indexOfFirst { it > 0.1f } } }
    val reader = readerIsOn()
    // Com o leitor de tela, quem anda pelas teclas é a pessoa: a tecla em que ela está não pode virar outra.
    LaunchedEffect(next, reader) { if (next >= 0 && !reader) piano.reveal(next) }
    val held = remember { HashMap<Pair<Long, Int>, Int>() }
    DisposableEffect(state) { onDispose { held.values.forEach(state::release) } }
    Piano(
        piano, { finger, midi, force -> held[finger to midi] = state.press(midi, force) },
        { finger, midi -> held.remove(finger to midi)?.let(state::release) },
        Modifier.fillMaxSize(), lit = { lights[it] }, names = true,
    )
}

private const val AHEAD_SECONDS = 0.8

/** Mostra o meio da melodia de saída, quando ela não cabe inteira. */
private fun PianoState.center(range: IntRange) = reveal((range.first + range.last) / 2)

@Composable
internal fun AboutPanel(song: CatalogSong) {
    val m = Ressoa.material
    val english = Ressoa.english
    Column(Modifier.fillMaxSize().plateScroll().padding(horizontal = 20.dp, vertical = 8.dp)) {
        Text(song.curiosity.get(english), style = RessoaType.material.bodyLarge, color = m.grain)
        val small = Modifier.padding(top = 6.dp)
        val key = stringResource(R.string.about_key, song.key.label(english))
        Text(noteName(key), small, style = RessoaType.material.bodyMedium, color = m.resting)
        val source = when (song.sources.size) {
            0 -> return@Column
            1 -> stringResource(R.string.about_source, song.sources[0])
            else -> stringResource(R.string.about_sources, song.sources[0], song.sources[1])
        }
        Text(source, small, style = RessoaType.material.bodyMedium, color = m.resting)
    }
}

/** Mesa de pista: grave, agudo e filtro, compassos que se repetem e o atalho para o drop. */
@Composable
internal fun LivePanel(state: SongsState, accent: State<Color>) {
    val transport by state.deck.transport.collectAsStateWithLifecycle()
    val color = { accent.value }
    Column(Modifier.fillMaxSize().padding(horizontal = 16.dp, vertical = 4.dp), Arrangement.spacedBy(8.dp)) {
        LiveFaders(state, color, Modifier.weight(1f))
        Row(Modifier.weight(1f).fillMaxWidth(), Arrangement.spacedBy(8.dp), Alignment.CenterVertically) {
            for (bars in listOf(1, 2, 4)) {
                val on = transport.repeatBars == bars
                PlateKey(
                    "$bars", { state.deck.repeat(if (on) 0 else bars) }, Modifier.width(58.dp).fillMaxHeight(),
                    pluralStringResource(R.plurals.live_repeat, bars, bars), RessoaIcons.Repeat, on, accent = color, style = RessoaType.key,
                )
            }
            val rising = transport.sectionKind == SectionKind.BUILD || transport.sectionKind == SectionKind.BREAK
            PlateKey(
                stringResource(R.string.live_drop), { state.deck.jumpToDrop() }, Modifier.weight(1f).fillMaxHeight(),
                icon = RessoaIcons.Down, accent = color,
                marked = rising,
            )
        }
    }
}

/** Um arquivo do celular não tem compassos nem seções: ficam os controles do som e o reforço do grave no ponto da caixinha. */
@Composable
internal fun FilePanel(state: SongsState, accent: State<Color>, modifier: Modifier) {
    val color = { accent.value }
    Column(modifier.padding(horizontal = 16.dp, vertical = 4.dp), Arrangement.spacedBy(8.dp)) {
        LiveFaders(state, color, Modifier.weight(1f))
        PlateKey(
            stringResource(R.string.phone_shake), { state.shake(!state.shaking) }, Modifier.weight(1f).fillMaxWidth(),
            icon = RessoaIcons.Speaker,
            selected = state.shaking, accent = color,
        )
    }
}

@Composable
private fun LiveFaders(state: SongsState, color: () -> Color, modifier: Modifier) {
    Row(modifier.fillMaxWidth(), Arrangement.spacedBy(14.dp), Alignment.CenterVertically) {
        LiveFader(state, OutputParam.BASS_DB, stringResource(R.string.live_bass), 12f, color, Modifier.weight(1f))
        LiveFader(state, OutputParam.TREBLE_DB, stringResource(R.string.live_treble), 12f, color, Modifier.weight(1f))
        LiveFader(state, OutputParam.DJ_FILTER, stringResource(R.string.live_filter), 1f, color, Modifier.weight(1f))
    }
}

@Composable
private fun LiveFader(state: SongsState, param: OutputParam, label: String, reach: Float, accent: () -> Color, modifier: Modifier) {
    val value = state.live(param)
    val shown = if (param == OutputParam.DJ_FILTER) "${signed((value * 100).roundToInt())}%" else "${signed(value.roundToInt())} dB"
    Fader({ value / reach / 2 + 0.5f }, { state.setLive(param, (it - 0.5f) * 2 * reach) }, label, shown, accent, modifier, center = true)
}

@Composable
internal fun panelName(panel: PlayerPanel): String = stringResource(
    when (panel) {
        PlayerPanel.LIVE -> R.string.panel_live
        PlayerPanel.SKIN -> R.string.panel_skin
        PlayerPanel.VARY -> R.string.panel_vary
        PlayerPanel.LAYERS -> R.string.panel_layers
        PlayerPanel.TEMPO -> R.string.panel_tempo
        PlayerPanel.ALONG -> R.string.panel_along
        PlayerPanel.ABOUT -> R.string.panel_about
    },
)

/** O que a pessoa mudou em cada aba do tocador, que continua soando com ela fechada. */
@Composable
internal fun panelMark(state: SongsState, deck: DeckState, panel: PlayerPanel): TabMark? {
    val transport = state.deck.transport.collectAsStateWithLifecycle()
    // O transporte muda a cada compasso, e daqui as abas só querem quantos ajustes há.
    val tempo by remember {
        derivedStateOf { with(transport.value) { listOf(speed != 1.0, transpose != 0, loop != null).count { it } } }
    }
    val repeating by remember { derivedStateOf { transport.value.repeatBars > 0 } }
    return when (panel) {
        PlayerPanel.LIVE -> tabMark(state.liveChanges + if (repeating) 1 else 0)
        PlayerPanel.SKIN -> deck.skin.takeIf { it != Skin.INSTRUMENTS }?.let { TabMark(1, if (Ressoa.english) it.en else it.pt) }
        PlayerPanel.VARY -> tabMark(deck.variation?.changes ?: 0)
        PlayerPanel.LAYERS -> tabMark(deck.song?.let { song -> deck.silent.count { it.isIn(song) } } ?: 0)
        PlayerPanel.TEMPO -> tabMark(tempo)
        PlayerPanel.ALONG, PlayerPanel.ABOUT -> null
    }
}

private val Variation.changes: Int
    get() = ornaments.size + listOf(rhythm != RhythmChange.KEEP, mode != ModeChange.KEEP).count { it }

@Composable
internal fun rhythmName(rhythm: RhythmChange): String = stringResource(
    when (rhythm) {
        RhythmChange.KEEP -> R.string.vary_original
        RhythmChange.COMMON_TIME -> R.string.vary_common
        RhythmChange.WALTZ -> R.string.vary_waltz
        RhythmChange.SAMBA -> R.string.vary_samba
        RhythmChange.BALLAD -> R.string.vary_ballad
        RhythmChange.SYNCOPATED -> R.string.vary_syncopated
    },
)

@Composable
private fun ornamentName(ornament: Ornament): String = stringResource(
    when (ornament) {
        Ornament.MORDENT -> R.string.vary_mordent
        Ornament.PASSING -> R.string.vary_passing
        Ornament.NEIGHBOR -> R.string.vary_neighbor
        Ornament.ARPEGGIO -> R.string.vary_arpeggio
    },
)

@Composable
internal fun styleName(id: String): String {
    val english = Ressoa.english
    return remember(id, english) { Styles.all.firstOrNull { it.id == id }?.let { if (english) it.en else it.pt } ?: id }
}
