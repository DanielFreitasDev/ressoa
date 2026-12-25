package app.ressoa

import androidx.annotation.StringRes
import androidx.compose.foundation.background
import androidx.compose.foundation.interaction.MutableInteractionSource
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.alpha
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.unit.dp
import app.ressoa.data.AppArea
import app.ressoa.design.FitText
import app.ressoa.design.PlateSheet
import app.ressoa.design.PlateToggle
import app.ressoa.design.Ressoa
import app.ressoa.design.RessoaType
import app.ressoa.design.choiceAt
import app.ressoa.design.choiceGrid
import app.ressoa.design.plateScroll
import app.ressoa.visual.EffectId

/**
 * A escolha do efeito de uma área: o app decide, ou a pessoa trava um. A gaveta deixa o palco à vista e troca na hora, para ver cada um
 * antes de fechar.
 */
@Composable
internal fun EffectSheet(
    visible: Boolean,
    area: AppArea,
    /** O travado nesta área; nulo é automático. */
    locked: EffectId?,
    /** O que está em cena agora. */
    playing: EffectId,
    onLock: (EffectId?) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    /** Os que a placa de vídeo do aparelho não consegue desenhar. */
    refused: Set<EffectId> = emptySet(),
) {
    val on = locked?.takeUnless { it in refused } ?: playing
    PlateSheet(
        visible, stringResource(area.effectTitle), onDismiss,
        modifier.windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout).only(TOP_AND_SIDES)), share = 0.58f,
    ) {
        Column(Modifier.plateScroll()) {
            PlateToggle(
                stringResource(R.string.effect_auto), locked == null, { onLock(if (it) null else playing) },
                detail = stringResource(if (area.followsSong) R.string.effect_auto_song else R.string.effect_auto_area),
            )
            EffectGrid(on, refused, onLock)
            val said = Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 2.dp, bottom = 16.dp)
            Text(stringResource(on.about), said, style = RessoaType.material.bodyMedium, color = Ressoa.material.resting, minLines = 2)
            if (refused.isNotEmpty()) {
                val names = refused.sorted().map { it.name(Ressoa.english) }.joinToString()
                Text(
                    stringResource(R.string.effects_refused, names), said,
                    style = RessoaType.material.bodyMedium, color = Ressoa.material.resting,
                )
            }
            Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
        }
    }
}

private val TOP_AND_SIDES = WindowInsetsSides.Top + WindowInsetsSides.Horizontal

@Composable
private fun EffectGrid(selected: EffectId, refused: Set<EffectId>, onPick: (EffectId) -> Unit) {
    val font = LocalDensity.current.fontScale
    BoxWithConstraints(Modifier.fillMaxWidth().padding(horizontal = 8.dp, vertical = 8.dp)) {
        // Com letra grande, cada nome precisa de mais espaço. Só entram contas que fecham os 12, sem uma fileira pela metade.
        val fit = (maxWidth / (84.dp * (0.6f + 0.4f * font))).toInt()
        val columns = listOf(6, 4, 3).firstOrNull { it <= fit } ?: 2
        Column(Modifier.choiceGrid(EffectId.entries.size)) {
            for (row in EffectId.entries.chunked(columns)) Row {
                for (effect in row) {
                    val cell = Modifier.weight(1f).choiceAt(effect.ordinal)
                    EffectCell(effect, effect == selected, effect !in refused, { onPick(effect) }, cell)
                }
            }
        }
    }
}

@Composable
private fun EffectCell(effect: EffectId, selected: Boolean, enabled: Boolean, onClick: () -> Unit, modifier: Modifier) {
    val m = Ressoa.material
    val ink = if (selected) m.grain else m.resting
    val name = effect.name(Ressoa.english)
    val spoken = "$name. ${stringResource(effect.about)}"
    Column(
        modifier
            .heightIn(min = 84.dp)
            .selectable(selected, remember { MutableInteractionSource() }, null, enabled, Role.RadioButton, onClick)
            .alpha(if (enabled) 1f else 0.4f)
            .clearAndSetSemantics { contentDescription = spoken }
            .padding(vertical = 8.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.Center,
    ) {
        EffectGlyph(effect, ink, Modifier.size(42.dp))
        FitText(name, RessoaType.tiny, ink, Modifier.padding(top = 7.dp, start = 3.dp, end = 3.dp))
        Spacer(Modifier.padding(top = 3.dp).size(18.dp, 2.dp).background(if (selected) m.grain else Color.Transparent, CircleShape))
    }
}

internal fun EffectId.name(english: Boolean) = if (english) en else pt

private val AppArea.effectTitle: Int
    @StringRes get() = when (this) {
        AppArea.FREQUENCY -> R.string.effect_in_frequency
        AppArea.NOTES -> R.string.effect_in_notes
        AppArea.CREATE -> R.string.effect_in_create
        AppArea.SONGS, AppArea.PLAY -> R.string.effect_in_songs
    }

/** Nestas áreas toca uma música, e ela troca a cena. */
internal val AppArea.followsSong get() = this == AppArea.CREATE || this == AppArea.SONGS

private val EffectId.about: Int
    @StringRes get() = when (this) {
        EffectId.PLATE -> R.string.about_plate
        EffectId.SCOPE -> R.string.about_scope
        EffectId.WATER -> R.string.about_water
        EffectId.SPEAKER -> R.string.about_speaker
        EffectId.LISSAJOUS -> R.string.about_lissajous
        EffectId.STRINGS -> R.string.about_strings
        EffectId.SHAPES -> R.string.about_shapes
        EffectId.RIVER -> R.string.about_river
        EffectId.AURORA -> R.string.about_aurora
        EffectId.DUNES -> R.string.about_dunes
        EffectId.CONSTELLATION -> R.string.about_constellation
        EffectId.FIREWORKS -> R.string.about_fireworks
    }
