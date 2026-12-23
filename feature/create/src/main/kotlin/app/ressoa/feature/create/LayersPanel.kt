package app.ressoa.feature.create

import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.toggleable
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Icon
import androidx.compose.material3.ripple
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.ressoa.design.Fader
import app.ressoa.design.PlateSizes
import app.ressoa.design.QuietAction
import app.ressoa.design.Ressoa
import app.ressoa.design.RessoaIcons
import app.ressoa.design.StripCell
import app.ressoa.design.engravedLine
import app.ressoa.playback.Layer
import app.ressoa.sound.ui.LayerGlyph
import app.ressoa.sound.ui.layerMarks
import app.ressoa.theory.Kit
import app.ressoa.theory.Song
import app.ressoa.theory.Timbres
import kotlin.math.roundToInt

internal fun layerRow(sizes: PlateSizes): Dp = maxOf(48.dp, sizes.strip * 0.9f)

/** Uma linha por camada: travar, ligar (o desenho das notas é a tecla) e o volume. [onPickTimbre] espera o seletor de timbres. */
@Composable
internal fun LayersPanel(state: CreateState, sizes: PlateSizes, onPickTimbre: ((Layer) -> Unit)? = null) {
    val m = Ressoa.material
    val english = Ressoa.english
    val deck by state.deck.state.collectAsStateWithLifecycle()
    val playing by state.deck.playing.collectAsStateWithLifecycle()
    val song = deck.song ?: return
    // Mexer no volume troca a música, mas não as notas.
    val layers = remember(deck.compiled) {
        Layer.entries.filter { it.isIn(song) }.map { layer ->
            layer to layerMarks(song, song.tracks.indices.filter { song.tracks[it].role in layer.roles })
        }
    }
    Column(Modifier.verticalScroll(rememberScrollState())) {
        layers.forEachIndexed { i, (layer, marks) ->
            val name = layerName(layer)
            val on = layer !in deck.silent
            Row(
                Modifier.fillMaxWidth().height(layerRow(sizes)).drawBehind { if (i > 0) engravedLine(m, 0f) }
                    .padding(start = 8.dp, end = 20.dp),
                Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
            ) {
                LockKey(layer in state.locked, stringResource(R.string.layer_lock, name)) { state.lock(layer, it) }
                StripCell(name, on, { state.setLayer(layer, !on) }, Modifier.width(76.dp).fillMaxHeight(), role = Role.Switch) {
                    val drums = layer == Layer.DRUMS
                    LayerGlyph(marks, on, drums, { if (playing && !drums) m.note(it) else m.grain }, m.resting, Modifier.size(62.dp, 20.dp))
                }
                val timbre = song.timbreName(layer, english)
                val place = ((song.gain(layer) - GAIN.start) / GAIN_SPAN).coerceIn(0f, 1f)
                Fader(
                    { place }, { state.setGain(layer, GAIN.start + it * GAIN_SPAN) }, timbre, "${(place * 100).roundToInt()}%",
                    { if (on) m.grain else m.outline },
                    Modifier.weight(1f).semantics { contentDescription = "$name, $timbre" }, height = 40.dp,
                    onDone = { state.gainDone(layer) },
                )
                if (onPickTimbre != null) {
                    QuietAction(stringResource(R.string.layer_timbre, name), RessoaIcons.Forward, { onPickTimbre(layer) }, bare = true)
                }
            }
        }
    }
}

/** Do quase mudo ao bem alto. */
private val GAIN = -30f..6f
private const val GAIN_SPAN = 36f

@Composable
private fun LockKey(on: Boolean, description: String, onChange: (Boolean) -> Unit) {
    val m = Ressoa.material
    Icon(
        if (on) RessoaIcons.Lock else RessoaIcons.Unlock, null,
        Modifier
            .toggleable(
                on, remember { MutableInteractionSource() }, ripple(bounded = false, radius = 24.dp), role = Role.Checkbox,
                onValueChange = onChange,
            )
            .semantics { contentDescription = description }
            .padding(13.dp)
            .size(22.dp),
        tint = if (on) m.grain else m.resting,
    )
}

private fun Song.timbreName(layer: Layer, english: Boolean): String {
    val id = tracks.first { it.role in layer.roles }.timbre
    return Timbres[id]?.let { if (english) it.en else it.pt } ?: Kit.byId(id)?.let { if (english) it.en else it.pt } ?: ""
}

@Composable
internal fun layerName(layer: Layer): String = stringResource(
    when (layer) {
        Layer.MELODY -> R.string.layer_melody
        Layer.CHORDS -> R.string.layer_chords
        Layer.BASS -> R.string.layer_bass
        Layer.DRUMS -> R.string.layer_drums
        Layer.EXTRAS -> R.string.layer_extras
    },
)
