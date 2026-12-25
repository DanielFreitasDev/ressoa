package app.ressoa.feature.create

import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.selected
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.ressoa.design.Contour
import app.ressoa.design.Outline
import app.ressoa.design.PlateKey
import app.ressoa.design.PlateSheet
import app.ressoa.design.Ressoa
import app.ressoa.design.RessoaIcons
import app.ressoa.design.RessoaType
import app.ressoa.design.UNREAD
import app.ressoa.design.engravedLine
import app.ressoa.design.plateScroll
import app.ressoa.sound.ui.rememberDeckGlow
import app.ressoa.sound.ui.rememberDeckProgress

/** As parecidas: um toque na linha faz ouvir, a tecla do lado fica com ela. */
@Composable
internal fun SimilarSheet(state: CreateState) {
    val now = state.similar
    // Enquanto a gaveta desce, ela ainda mostra o que mostrava.
    val last = remember { arrayOfNulls<Similar>(1) }
    if (now != null) last[0] = now
    val shown = last[0]
    PlateSheet(now != null, stringResource(R.string.similar), state::closeSimilar, share = 0.66f) {
        if (shown == null) return@PlateSheet
        Column(Modifier.fillMaxWidth().plateScroll().padding(bottom = 8.dp)) {
            if (shown.missing.all { it }) {
                Text(
                    stringResource(R.string.similar_none), Modifier.padding(20.dp), style = RessoaType.material.bodyLarge,
                    color = Ressoa.material.resting,
                )
            } else {
                shown.options.indices.filter { !shown.missing[it] }.forEach { SimilarRow(state, shown, it) }
            }
        }
    }
}

@Composable
private fun SimilarRow(state: CreateState, similar: Similar, index: Int) {
    val m = Ressoa.material
    val song = similar.options[index]
    val heard by state.preview.state.collectAsStateWithLifecycle()
    val playing by state.preview.playing.collectAsStateWithLifecycle()
    val glow = rememberDeckGlow(state.preview)
    val progress = rememberDeckProgress(state.preview)
    val current = song != null && heard.cue?.id == song.id
    val outline = remember(song) { song?.let { Outline.of(it) } }
    val name = stringResource(R.string.similar_option, index + 1)
    val composing = stringResource(R.string.composing)
    Row(
        Modifier
            .fillMaxWidth()
            .drawBehind {
                engravedLine(m, size.height - 1.dp.toPx())
                if (current) currentMark(glow.value)
            }
            .clickable(
                remember { MutableInteractionSource() }, indication = null, enabled = song != null, role = Role.Button,
            ) { song?.let(state::hear) }
            .semantics {
                contentDescription = name
                selected = current
                if (song == null) stateDescription = composing
            }
            .heightIn(min = 68.dp)
            .padding(start = 16.dp, end = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Icon(
            if (current && playing) RessoaIcons.Pause else RessoaIcons.Play, null, Modifier.size(22.dp),
            tint = if (song != null) m.grain else m.outline,
        )
        Box(Modifier.weight(1f).height(40.dp).padding(horizontal = 14.dp)) {
            if (outline != null) {
                Contour(outline, Modifier.fillMaxSize(), 2.6.dp, if (current) progress else NOWHERE)
            } else {
                Text(composing, Modifier.align(Alignment.CenterStart).then(UNREAD), m.resting, style = RessoaType.material.bodyMedium)
            }
        }
        if (song != null) {
            PlateKey(stringResource(R.string.similar_use), { state.take(song) }, Modifier.height(48.dp), icon = RessoaIcons.Check)
        }
    }
}

private val NOWHERE = { 0f }
