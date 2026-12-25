package app.ressoa.feature.speaker

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.foundation.clickable
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.interaction.collectIsPressedAsState
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ExperimentalLayoutApi
import androidx.compose.foundation.layout.FlowRow
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.semantics.stateDescription
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.ressoa.data.Speaker
import app.ressoa.design.PlateField
import app.ressoa.design.QuietAction
import app.ressoa.design.Ressoa
import app.ressoa.design.RessoaIcons
import app.ressoa.design.RessoaType
import app.ressoa.design.engravedLine
import app.ressoa.design.readFrom
import app.ressoa.design.rememberReadBack
import app.ressoa.playback.SpeakerCatalog
import kotlin.math.abs

/** As caixinhas guardadas. Tocar em uma abre o que dá para fazer com ela. */
@Composable
internal fun SavedSpeakers(state: SpeakerState, connected: String) {
    val m = Ressoa.material
    val saved by state.saved.collectAsStateWithLifecycle()
    var open by rememberSaveable { mutableStateOf<String?>(null) }
    var naming by rememberSaveable { mutableStateOf<String?>(null) }
    val forgotten = state.forgotten
    // O disco leva um instante para apagar: sem isto, o aviso diria que ela saiu com a linha ainda na lista.
    val all = saved.filter { it.deviceKey != forgotten?.deviceKey }
    Column(Modifier.widthIn(max = 640.dp).fillMaxWidth().navigationBarsPadding().padding(bottom = 24.dp)) {
        if (all.isEmpty() && forgotten == null) {
            Text(
                stringResource(R.string.saved_none), Modifier.fillMaxWidth().padding(20.dp), style = RessoaType.material.bodyLarge,
                color = m.resting,
            )
        }
        if (forgotten != null) {
            Row(
                Modifier.fillMaxWidth().drawBehind { engravedLine(m, size.height - 1.dp.toPx()) }.heightIn(min = 60.dp)
                    .padding(start = 20.dp, top = 8.dp, end = 12.dp, bottom = 8.dp),
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    stringResource(R.string.saved_forgotten, forgotten.name),
                    Modifier.weight(1f).semantics { liveRegion = LiveRegionMode.Polite },
                    style = RessoaType.material.bodyLarge, color = m.resting,
                )
                QuietAction(stringResource(R.string.saved_undo), RessoaIcons.Undo, state::undoForget)
            }
        }
        // A que está ligada vem primeiro.
        all.sortedBy { it.deviceKey != connected }.forEach { speaker ->
            val id = speaker.deviceKey
            key(id) {
                SavedRow(
                    state, speaker, connected = id == connected, open = open == id, naming = naming == id,
                    onOpen = {
                        open = if (open == id) null else id
                        naming = null
                    },
                    onName = { naming = if (it) id else null },
                )
            }
        }
    }
}

@OptIn(ExperimentalLayoutApi::class)
@Composable
private fun SavedRow(
    state: SpeakerState, speaker: Speaker, connected: Boolean, open: Boolean, naming: Boolean, onOpen: () -> Unit,
    onName: (Boolean) -> Unit,
) {
    val m = Ressoa.material
    val touch = remember { MutableInteractionSource() }
    val down by touch.collectIsPressedAsState()
    val spoken = stringResource(if (open) R.string.saved_open else R.string.saved_closed)
    val named = rememberReadBack(naming)
    Column(
        Modifier.fillMaxWidth().drawBehind {
            if (down) drawRect(m.raised.copy(alpha = 0.6f))
            engravedLine(m, size.height - 1.dp.toPx())
        },
    ) {
        Row(
            Modifier
                .fillMaxWidth()
                .readFrom(named)
                .clickable(touch, indication = null, enabled = !naming, role = Role.Button, onClick = onOpen)
                .semantics { stateDescription = spoken }
                .heightIn(min = 72.dp)
                .padding(horizontal = 20.dp, vertical = 10.dp),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            Column(Modifier.weight(1f).padding(end = 14.dp)) {
                if (naming) {
                    var name by remember { mutableStateOf(speaker.name) }
                    val done = {
                        state.rename(speaker, name)
                        onName(false)
                    }
                    PlateField(speaker.name, stringResource(R.string.saved_name), { name = it }, done, Modifier.fillMaxWidth())
                } else {
                    Text(speaker.name, style = RessoaType.material.titleMedium, color = m.grain)
                }
                Text(facts(speaker, connected), style = RessoaType.material.bodyMedium, color = m.resting)
            }
            TinyRelief(speaker.curve, speaker.shakeHz, Modifier.size(84.dp, 40.dp))
        }
        AnimatedVisibility(open && !naming) {
            FlowRow(
                Modifier.fillMaxWidth().padding(start = 12.dp, end = 12.dp, bottom = 10.dp),
                horizontalArrangement = Arrangement.spacedBy(14.dp),
            ) {
                val each = Modifier.heightIn(min = 48.dp)
                QuietAction(stringResource(R.string.saved_rename), RessoaIcons.Draw, { onName(true) }, each)
                if (connected) QuietAction(stringResource(R.string.saved_again), RessoaIcons.Speaker, state::measureAgain, each)
                QuietAction(stringResource(R.string.saved_forget), RessoaIcons.Delete, { state.forget(speaker) }, each)
            }
        }
    }
}

/** O que se sabe dela, em uma linha: só o que existe aparece. */
@Composable
private fun facts(speaker: Speaker, connected: Boolean): String {
    val locale = LocalConfiguration.current.locales[0]
    // O nome do Bluetooth continua na chave, mesmo que a pessoa tenha dado outro.
    val low = speaker.bassLimitHz?.toDouble() ?: SpeakerCatalog.match(speaker.deviceKey.substringAfter(':'))?.lowHz
    return listOfNotNull(
        if (connected) stringResource(R.string.fact_connected) else null,
        speaker.shakeHz?.let { stringResource(R.string.fact_spot, plainHz(it.toDouble(), locale)) },
        low?.let { stringResource(R.string.fact_reach, plainHz(it, locale)) },
        speaker.syncOffsetMs.takeIf { it != 0 }?.let { stringResource(R.string.fact_sync, (if (it < 0) "\u2212" else "+") + abs(it)) },
        // Cada fato fica inteiro na sua linha: a quebra só acontece entre um e outro.
    ).joinToString(" · ") { it.replace(' ', '\u00A0') }.replaceFirstChar { it.uppercase(locale) }
}
