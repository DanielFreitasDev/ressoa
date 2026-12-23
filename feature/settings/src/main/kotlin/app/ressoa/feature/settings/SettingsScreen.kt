package app.ressoa.feature.settings

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBarsPadding
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.res.pluralStringResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.ressoa.data.Settings
import app.ressoa.data.ThemeSetting
import app.ressoa.design.Fader
import app.ressoa.design.FitText
import app.ressoa.design.PlateHeader
import app.ressoa.design.PlateRow
import app.ressoa.design.PlateToggle
import app.ressoa.design.Ressoa
import app.ressoa.design.RessoaType
import app.ressoa.design.engravedLine
import app.ressoa.design.plateScroll
import app.ressoa.design.upTo
import kotlin.math.roundToInt

/** Para onde as linhas de Ajustes levam. */
class SettingsLinks(val back: () -> Unit, val speaker: () -> Unit, val credits: () -> Unit, val language: () -> Unit)

@Composable
fun SettingsScreen(
    settings: Settings,
    change: ((Settings) -> Settings) -> Unit,
    speakers: Int,
    version: String,
    links: SettingsLinks,
    modifier: Modifier = Modifier,
) {
    val m = Ressoa.material
    Column(modifier.fillMaxSize(), horizontalAlignment = Alignment.CenterHorizontally) {
        PlateHeader(stringResource(R.string.settings_title), links.back)
        Column(Modifier.widthIn(max = 640.dp).plateScroll().navigationBarsPadding().padding(bottom = 24.dp)) {
            Themes(settings.theme) { theme -> change { it.copy(theme = theme) } }
            PlateToggle(
                stringResource(R.string.settings_reduce), settings.reduceEffects, { on -> change { it.copy(reduceEffects = on) } },
                detail = stringResource(R.string.settings_reduce_detail),
            )
            PlateToggle(
                stringResource(R.string.settings_vibrate), settings.bassVibration, { on -> change { it.copy(bassVibration = on) } },
                detail = stringResource(R.string.settings_vibrate_detail),
            )
            PlateToggle(
                stringResource(R.string.settings_protect), settings.speakerProtection, { on -> change { it.copy(speakerProtection = on) } },
                detail = stringResource(R.string.settings_protect_detail),
            )
            PlateRow(
                stringResource(R.string.settings_speakers), onClick = links.speaker,
                detail = if (speakers == 0) {
                    stringResource(R.string.settings_no_speakers)
                } else {
                    pluralStringResource(R.plurals.settings_speakers_saved, speakers, speakers)
                },
            )
            KidsVolume(settings.kidsMaxVolume) { v -> change { it.copy(kidsMaxVolume = v) } }
            PlateRow(
                stringResource(R.string.settings_language), detail = stringResource(R.string.settings_language_name),
                onClick = links.language,
            )
            PlateRow(
                stringResource(R.string.settings_credits), detail = stringResource(R.string.settings_credits_detail),
                onClick = links.credits,
            )
            PlateRow(stringResource(R.string.settings_version, version), detail = stringResource(R.string.settings_offline), last = true)
        }
    }
}

/** O disco só recebe o valor de quando o dedo sai. */
@Composable
private fun KidsVolume(saved: Float, onSave: (Float) -> Unit) {
    val m = Ressoa.material
    var volume by remember(saved) { mutableFloatStateOf(saved) }
    Column(
        Modifier.fillMaxWidth().drawBehind { engravedLine(m, size.height - 1.dp.toPx()) }.padding(horizontal = 20.dp, vertical = 14.dp),
    ) {
        Fader(
            { volume }, { volume = it }, stringResource(R.string.settings_kids_volume),
            stringResource(R.string.settings_percent, (volume * 100).roundToInt()), { m.grain }, Modifier.fillMaxWidth(),
            height = 66.dp, large = true, onDone = { onSave(volume) },
        )
        // A tela de Brincar não tem texto: é aqui que o adulto descobre a saída.
        Text(
            stringResource(R.string.settings_kids_exit), Modifier.padding(top = 8.dp),
            style = RessoaType.material.bodyMedium, color = m.resting,
        )
    }
}

/** O tema se escolhe pelo próprio material: três plaquinhas com areia de verdade em cima. */
@Composable
private fun Themes(selected: ThemeSetting, onSelect: (ThemeSetting) -> Unit) {
    val m = Ressoa.material
    val names = listOf(stringResource(R.string.theme_system), stringResource(R.string.theme_light), stringResource(R.string.theme_dark))
    Column(
        Modifier.fillMaxWidth().drawBehind { engravedLine(m, size.height - 1.dp.toPx()) }.padding(horizontal = 20.dp, vertical = 12.dp),
    ) {
        Text(
            stringResource(R.string.settings_theme), Modifier.semantics { heading() },
            style = RessoaType.material.titleMedium, color = m.grain,
        )
        Row(Modifier.fillMaxWidth().padding(top = 10.dp).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(12.dp)) {
            ThemeSetting.entries.forEach { theme ->
                val on = theme == selected
                Column(
                    Modifier.weight(1f).selectable(on, role = Role.RadioButton) { onSelect(theme) },
                    horizontalAlignment = Alignment.CenterHorizontally,
                ) {
                    SandPlate(theme, on, Modifier.fillMaxWidth().height(84.dp))
                    FitText(
                        names[theme.ordinal], RessoaType.material.labelLarge.upTo(22.dp), if (on) m.grain else m.resting,
                        Modifier.padding(top = 6.dp),
                    )
                }
            }
        }
    }
}
