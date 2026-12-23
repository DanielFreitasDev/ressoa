package app.ressoa.feature.songs

import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.itemsIndexed
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.ressoa.data.PhoneFile
import app.ressoa.design.QuietAction
import app.ressoa.design.Ressoa
import app.ressoa.design.RessoaIcons
import app.ressoa.design.RessoaType
import app.ressoa.sound.ui.clock

/** Os arquivos de áudio que a pessoa escolheu no celular. No lugar do contorno da melodia, o desenho do volume. */
@Composable
internal fun PhoneShelf(state: SongsState, glow: State<Color>) {
    val m = Ressoa.material
    val files by state.phone.collectAsStateWithLifecycle()
    val deck by state.files.state.collectAsStateWithLifecycle()
    val picker = rememberLauncherForActivityResult(ActivityResultContracts.OpenMultipleDocuments()) { if (it.isNotEmpty()) state.add(it) }
    // O tipo do OGG não começa por "audio" em todos os celulares.
    val choose = { picker.launch(arrayOf("audio/*", "application/ogg")) }
    val scroll = state.scroll.getValue(Shelf.PHONE)
    ListGrid(scroll) { columns ->
        item("escolher", { GridItemSpan(maxLineSpan) }) {
            Column(Modifier.padding(start = 20.dp, end = 16.dp, top = 12.dp, bottom = 8.dp), Arrangement.spacedBy(8.dp)) {
                if (files.isEmpty()) Text(stringResource(R.string.phone_empty), style = RessoaType.material.bodyMedium, color = m.resting)
                Row(Modifier.fillMaxWidth(), verticalAlignment = Alignment.CenterVertically) {
                    val refused = state.refused
                    if (refused > 0) {
                        Text(
                            pluralStringResource(R.plurals.phone_refused, refused, refused), Modifier.weight(1f),
                            style = RessoaType.material.bodySmall, color = m.warning,
                        )
                    } else {
                        Spacer(Modifier.weight(1f))
                    }
                    QuietAction(stringResource(R.string.phone_choose), RessoaIcons.Folder, choose)
                }
            }
        }
        itemsIndexed(files, { _, file -> file.uri }, contentType = { _, _ -> "arquivo" }) { i, file ->
            val current = deck.cue?.uri == file.uri
            val position = if (current) ({ progress(deck.seconds, file.durationMs / 1000.0) }) else NONE
            FileRow(state, file, current, i >= columns, position, { glow.value })
        }
    }
}

private val NONE = { 0f }

private fun progress(seconds: Double, total: Double) = if (total > 0) (seconds / total).toFloat().coerceIn(0f, 1f) else 0f

@Composable
private fun FileRow(state: SongsState, file: PhoneFile, current: Boolean, lined: Boolean, progress: () -> Float, accent: () -> Color) {
    val big = LocalDensity.current.fontScale > 1.4f
    val time = clock((file.durationMs / 1000).toInt())
    ListRow(current, lined, accent, onClick = { state.play(file) }) {
        TwoLines(
            file.title, if (file.artist.isEmpty()) time else stringResource(R.string.songs_detail, file.artist, time),
            Modifier.weight(1f).padding(start = 20.dp, end = 10.dp),
        )
        VolumeSketch(rememberVolume(state, file.uri), Modifier.size(if (big) 56.dp else 84.dp, 28.dp), progress, accent)
        IconButton({ state.remove(file) }) {
            Icon(RessoaIcons.Close, stringResource(R.string.phone_remove, file.title), Modifier.size(20.dp), tint = Ressoa.material.resting)
        }
    }
}

/** O desenho do volume de um arquivo, ou nulo enquanto ele está sendo medido. */
@Composable
internal fun rememberVolume(state: SongsState, uri: String?): FloatArray? = produceState<FloatArray?>(null, uri) {
    value = uri?.let { state.sketch(it)?.volume }
}.value

/** Uma barra a cada 3 dp, crescendo do meio para cima e para baixo. O que já tocou fica na cor do som. */
@Composable
private fun VolumeSketch(volume: FloatArray?, modifier: Modifier, progress: () -> Float, accent: () -> Color) {
    val m = Ressoa.material
    val shown = remember(volume) { volume ?: FloatArray(1) }
    Spacer(
        modifier.drawBehind {
            val step = 3.dp.toPx()
            val columns = (size.width / step).toInt()
            val played = progress()
            for (i in 0 until columns) {
                val part = (i + 0.5f) / columns
                val h = maxOf(shown[(part * shown.size).toInt()] * size.height, 1.5.dp.toPx()) / 2
                val x = (i + 0.5f) * step
                drawLine(
                    if (part < played) accent() else m.resting, Offset(x, center.y - h), Offset(x, center.y + h),
                    1.6.dp.toPx(), StrokeCap.Round,
                )
            }
        },
    )
}
