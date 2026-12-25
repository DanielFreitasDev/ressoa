package app.ressoa.feature.editor

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.ressoa.design.Fader
import app.ressoa.design.PlateKey
import app.ressoa.design.PlateSheet
import app.ressoa.design.PlateTabs
import app.ressoa.design.RepeatKey
import app.ressoa.design.Ressoa
import app.ressoa.design.RessoaIcons
import app.ressoa.design.SheetColumn
import app.ressoa.design.StripCell
import app.ressoa.design.choiceRow
import app.ressoa.design.engravedLine
import app.ressoa.design.rememberStripScroll
import app.ressoa.design.stripPlace
import app.ressoa.design.stripScroll
import app.ressoa.theory.Pitch
import app.ressoa.theory.Song
import kotlin.math.ln
import kotlin.math.pow
import kotlin.math.roundToInt

/** O que vale para a música inteira: andamento, tom, suingue e para onde ela vai. */
@Composable
internal fun SongSheet(state: EditorState, visible: Boolean, glow: State<Color>, onShare: (Song) -> Unit, onDismiss: () -> Unit) {
    val song = state.song ?: return
    PlateSheet(visible, stringResource(R.string.song_title), onDismiss, share = 0.66f) {
        SheetColumn(Modifier.fillMaxWidth()) {
            Tempo(state, song, glow)
            Key(state, song, glow)
            Fader(
                { song.swing }, state::setSwing, stringResource(R.string.swing), "${(song.swing * 100).roundToInt()}%", { glow.value },
                Modifier.fillMaxWidth().padding(horizontal = 20.dp, vertical = 10.dp), height = 54.dp, large = true,
                onDone = state::endDrag,
            )
            PlateKey(
                stringResource(R.string.edit_share), { onDismiss(); onShare(song) },
                Modifier.fillMaxWidth().padding(start = 20.dp, top = 4.dp, end = 20.dp, bottom = 16.dp).heightIn(min = 52.dp),
                icon = RessoaIcons.Share,
            )
        }
    }
}

private const val SLOWEST = 40.0
private const val FASTEST = 220.0

/** O trilho corre em proporção, e não em batidas: do lento ao rápido, cada pedaço igual muda igual ao ouvido. */
@Composable
private fun Tempo(state: EditorState, song: Song, glow: State<Color>) {
    val m = Ressoa.material
    val resources = LocalResources.current
    val bpm = song.tempos.firstOrNull()?.bpm ?: 120.0
    val whole = bpm.roundToInt()
    val key = Modifier.width(56.dp).height(48.dp)
    val now = { resources.getString(R.string.tempo_value, state.song?.tempos?.firstOrNull()?.bpm?.roundToInt() ?: whole) }
    Row(
        Modifier.fillMaxWidth().drawBehind { engravedLine(m, size.height - 1.dp.toPx()) }.padding(horizontal = 20.dp, vertical = 12.dp),
        Arrangement.spacedBy(12.dp), Alignment.CenterVertically,
    ) {
        RepeatKey("−1", stringResource(R.string.tempo_slower), { state.nudgeTempo(-1) }, key, result = now)
        Fader(
            { (ln(bpm / SLOWEST) / ln(FASTEST / SLOWEST)).toFloat().coerceIn(0f, 1f) },
            { state.setTempo((SLOWEST * (FASTEST / SLOWEST).pow(it.toDouble())).roundToInt().toDouble()) },
            stringResource(R.string.tempo), stringResource(R.string.tempo_value, whole), { glow.value }, Modifier.weight(1f),
            height = 54.dp, large = true, onDone = state::endDrag,
        )
        RepeatKey("+1", stringResource(R.string.tempo_faster), { state.nudgeTempo(1) }, key, result = now)
    }
}

private fun EditorState.nudgeTempo(by: Int) {
    val now = song?.tempos?.firstOrNull()?.bpm ?: return
    setTempo((now.roundToInt() + by).toDouble())
}

/** As doze notas em que a música pode morar, cada uma na cor dela, e o modo. Trocar leva todas as notas junto. */
@Composable
private fun Key(state: EditorState, song: Song, glow: State<Color>) {
    val m = Ressoa.material
    val english = Ressoa.english
    val key = song.key
    val tonic = key.tonic.mod(12)
    val strip = rememberStripScroll(tonic)
    val group = stringResource(R.string.key)
    val font = LocalDensity.current.fontScale
    Column(Modifier.fillMaxWidth().drawBehind { engravedLine(m, size.height - 1.dp.toPx()) }.padding(vertical = 4.dp)) {
        val modes = listOf(stringResource(R.string.key_major), stringResource(R.string.key_minor))
        PlateTabs(modes, if (key.minor) 1 else 0, { state.setKey(key.copy(minor = it == 1)) }, { glow.value })
        Row(
            Modifier.fillMaxWidth().height(34.dp + 18.dp * font).stripScroll(strip).choiceRow(group).padding(horizontal = 12.dp),
        ) {
            for (note in 0..11) {
                val on = note == tonic
                val name = Pitch.className(note, english, key.prefersFlats)
                StripCell(name, on, { if (!on) state.setKey(key.copy(tonic = note)) }, Modifier.stripPlace(strip, note), 50.dp) {
                    Spacer(
                        Modifier.size(20.dp).drawBehind {
                            val color = m.note(60 + note)
                            val radius = size.minDimension / 2
                            if (on) drawCircle(color, radius) else drawCircle(color, radius - 2.dp.toPx(), style = Stroke(1.8.dp.toPx()))
                        },
                    )
                }
            }
        }
    }
}
