package app.ressoa.feature.notes

import androidx.compose.foundation.clickable
import androidx.compose.foundation.gestures.detectHorizontalDragGestures
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.defaultMinSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.ressoa.design.Fader
import app.ressoa.design.KeyGroup
import app.ressoa.design.PlateKey
import app.ressoa.design.PlayDisc
import app.ressoa.design.Ressoa
import app.ressoa.design.RessoaIcons
import app.ressoa.design.RessoaType
import app.ressoa.design.TimbreShape
import app.ressoa.design.movingPlace
import app.ressoa.design.upTo
import app.ressoa.sound.ui.placeOf
import app.ressoa.sound.ui.rememberDeckProgress
import app.ressoa.sound.ui.timbreWave
import app.ressoa.theory.Role as Part
import app.ressoa.theory.Song
import kotlin.math.abs
import kotlin.math.roundToInt
import kotlin.math.withSign

/** A fita com o que foi tocado e o que fazer com ela. */
@Composable
internal fun DraftPanel(
    state: NotesState, draft: Draft, glow: State<Color>, disc: Dp, onTempo: () -> Unit, onToCreate: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    val playing by state.deck.playing.collectAsStateWithLifecycle()
    BoxWithConstraints(modifier.padding(horizontal = 16.dp)) {
        // Meia tela dividida ou letra grande: as teclas cedem para os nomes caberem inteiros.
        val big = LocalDensity.current.fontScale > 1.3f
        val slim = big || maxWidth < 320.dp
        Column {
            val groove = draft.groove
            val progress = rememberDeckProgress(state.deck)
            NoteTape(draft.song, progress, { state.deck.seek(it * draft.song.seconds) }, Modifier.weight(1f).fillMaxWidth())
            if (groove != null) {
                val side = Modifier.width(if (big) 74.dp else if (slim) 56.dp else 68.dp)
                Row(Modifier.fillMaxWidth().padding(top = 6.dp), Arrangement.spacedBy(6.dp), Alignment.CenterVertically) {
                    Fader(
                        { draft.strength }, state::tighten,
                        stringResource(if (slim) R.string.notes_tighten_short else R.string.notes_tighten),
                        "${(draft.strength * 100).roundToInt()}%", { glow.value },
                        Modifier.weight(1f),
                    )
                    KeyGroup(R.string.notes_half, R.string.notes_double) {
                        PlateKey(
                            stringResource(R.string.notes_half), state::halfTime, side,
                            description = stringResource(R.string.notes_half_spoken), enabled = groove.bpm > 50 && groove.grid % 2 == 0,
                        )
                        // Entre "Metade" e "Dobro", o número que os dois mudam. Ele abre o resto dos acertos.
                        TempoNumber(groove.bpm.roundToInt(), onTempo)
                        PlateKey(
                            stringResource(R.string.notes_double), state::doubleTime, side,
                            description = stringResource(R.string.notes_double_spoken), enabled = groove.bpm < 200,
                        )
                    }
                }
            }
            Row(Modifier.fillMaxWidth().padding(vertical = 6.dp), verticalAlignment = Alignment.CenterVertically) {
                // Só para teclas da mesma largura: na estreita, "Descartar" encolheria até a frase da outra caber ali.
                val words = if (slim) intArrayOf() else intArrayOf(R.string.notes_discard, R.string.notes_to_create)
                KeyGroup(*words) {
                    PlateKey(stringResource(R.string.notes_discard), state::discard, Modifier.weight(if (slim) 0.75f else 1f).height(48.dp))
                    PlayDisc(
                        playing, TimbreShape.of(timbreWave(draft.song.tracks.first().timbre)), glow,
                        stringResource(if (playing) R.string.notes_pause else R.string.notes_play), state.deck::toggle,
                        Modifier.padding(horizontal = if (slim) 6.dp else 10.dp), disc,
                    )
                    PlateKey(
                        stringResource(R.string.notes_to_create), { state.send(onToCreate) },
                        Modifier.weight(if (slim) 1.25f else 1f).height(48.dp),
                        selected = true, accent = { glow.value },
                    )
                }
            }
        }
    }
}

@Composable
private fun TempoNumber(bpm: Int, onOpen: () -> Unit) {
    val m = Ressoa.material
    val spoken = stringResource(R.string.notes_bpm, bpm) + ". " + stringResource(R.string.notes_tempo_open)
    Row(
        Modifier.clickable(role = Role.Button, onClick = onOpen).clearAndSetSemantics {
            contentDescription = spoken
            role = Role.Button
            onClick { onOpen(); true }
        }.defaultMinSize(48.dp, 48.dp),
        Arrangement.Center, Alignment.CenterVertically,
    ) {
        Text(bpm.toString(), color = m.grain, style = RessoaType.narrow.upTo(20.dp), maxLines = 1)
        Icon(RessoaIcons.Down, null, Modifier.size(14.dp), tint = m.resting)
    }
}

/** As notas na cor delas, com os compassos riscados: dá para ver cada uma ir para o lugar quando o tempo é acertado. */
@Composable
internal fun NoteTape(song: Song, progress: () -> Float, onSeek: (Float) -> Unit, modifier: Modifier) {
    val m = Ressoa.material
    val resources = LocalResources.current
    val total = remember(song) { song.seconds }
    val pitched = remember(song) { song.tracks.filter { it.role != Part.DRUMS }.flatMap { it.notes } }
    val drums = remember(song) { song.tracks.filter { it.role == Part.DRUMS }.flatMap { it.notes } }
    Spacer(
        modifier
            .movingPlace(stringResource(R.string.notes_tape), progress, { resources.placeOf(it * total, total) }) { from, by ->
                // Em uma gravação curta, o passo do leitor não mudaria nem o segundo que ele diz.
                val second = (1 / total).toFloat()
                (from + if (abs(by) < second) second.withSign(by) else by).coerceIn(0f, 1f).also(onSeek)
            }
            .pointerInput(onSeek) { detectTapGestures { onSeek((it.x / size.width).coerceIn(0f, 1f)) } }
            .pointerInput(onSeek) {
                detectHorizontalDragGestures { change, _ ->
                    change.consume()
                    onSeek((change.position.x / size.width).coerceIn(0f, 1f))
                }
            }
            .drawWithCache {
                val low = pitched.minOfOrNull { it.pitch } ?: 60
                val spread = maxOf((pitched.maxOfOrNull { it.pitch } ?: 72) - low, 11)
                // A bateria fica em uma linha por peça, embaixo da melodia.
                val rows = drums.map { it.pitch }.distinct().sorted()
                val share = if (pitched.isEmpty()) 1f else if (rows.isEmpty()) 0f else 0.34f
                val floor = size.height * (1 - share)
                val beat = Song.PPQ * size.width / song.lengthTicks
                val bar = song.meters.first().beats
                onDrawBehind {
                    drawRoundRect(m.groove, cornerRadius = CornerRadius(4.dp.toPx()))
                    for (i in 1 until (song.lengthTicks / Song.PPQ)) {
                        val strong = i % bar == 0
                        if (!strong && beat < 5.dp.toPx()) continue
                        val line = (if (strong) m.resting else m.outline).copy(alpha = 0.7f)
                        drawLine(line, Offset(i * beat, 0f), Offset(i * beat, size.height), (if (strong) 1.4.dp else 0.8.dp).toPx())
                    }
                    val margin = 6.dp.toPx()
                    val step = (floor - margin * 2) / (spread + 1)
                    val thick = step.coerceIn(3.dp.toPx(), 9.dp.toPx())
                    pitched.forEach {
                        val x = it.start * size.width / song.lengthTicks
                        val wide = (it.length * size.width / song.lengthTicks - 1.dp.toPx()).coerceAtLeast(3.dp.toPx())
                        val y = floor - margin - (it.pitch - low + 0.5f) * step
                        val alpha = 0.55f + 0.45f * it.velocity / 127f
                        drawRoundRect(m.note(it.pitch), Offset(x, y - thick / 2), Size(wide, thick), CornerRadius(thick / 3), alpha = alpha)
                    }
                    val row = (size.height - floor - margin) / rows.size.coerceAtLeast(1)
                    drums.forEach {
                        val x = it.start * size.width / song.lengthTicks
                        val y = size.height - margin / 2 - (rows.indexOf(it.pitch) + 0.5f) * row
                        val reach = minOf(row * 0.42f, 4.dp.toPx()) * (0.6f + 0.4f * it.velocity / 127f)
                        drawCircle(m.note(it.pitch), reach, Offset(x.coerceAtLeast(3.dp.toPx()), y))
                    }
                    val at = progress() * size.width
                    drawLine(m.grain, Offset(at, 0f), Offset(at, size.height), 2.dp.toPx(), StrokeCap.Round)
                }
            },
    )
}
