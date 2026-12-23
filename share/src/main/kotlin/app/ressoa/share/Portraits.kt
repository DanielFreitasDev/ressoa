package app.ressoa.share

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.runtime.Composable
import androidx.compose.runtime.State
import androidx.compose.runtime.produceState
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.CornerRadius
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Rect
import androidx.compose.ui.geometry.RoundRect
import androidx.compose.ui.graphics.Brush
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.Path
import androidx.compose.ui.graphics.drawscope.Stroke
import androidx.compose.ui.graphics.drawscope.clipPath
import androidx.compose.ui.graphics.lerp
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import app.ressoa.design.FitText
import app.ressoa.design.Material
import app.ressoa.design.Ressoa
import app.ressoa.design.RessoaType
import app.ressoa.design.upTo
import app.ressoa.engine.SongCompiler
import app.ressoa.theory.Song
import app.ressoa.visual.StageTheme
import app.ressoa.visual.StarMap
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** O céu de [song], que leva alguns milésimos para se arrumar. Nulo enquanto isso. */
@Composable
internal fun rememberStars(song: Song): State<StarMap?> = produceState<StarMap?>(null, song) {
    value = null
    value = withContext(Dispatchers.Default) { StarMap(SongCompiler.compile(song).score) }
}

/** Já se sabe que a música não tem melodia para desenhar. */
internal val StarMap?.isBare: Boolean get() = this != null && size < 2

/** O retrato nos dois temas, para escolher olhando. */
@Composable
internal fun Portraits(stars: StarMap?, chosen: StageTheme, height: Dp, onChoose: (StageTheme) -> Unit) = Row(
    Modifier.fillMaxWidth().padding(vertical = 6.dp).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(12.dp),
) {
    val names =
        mapOf(StageTheme.DARK to stringResource(R.string.portrait_dark), StageTheme.LIGHT to stringResource(R.string.portrait_light))
    for ((theme, name) in names) {
        val on = theme == chosen
        Column(
            Modifier.weight(1f).selectable(on, role = Role.RadioButton) { onChoose(theme) },
            horizontalAlignment = Alignment.CenterHorizontally,
        ) {
            Portrait(stars, theme, on, Modifier.fillMaxWidth().height(height))
            FitText(
                name, RessoaType.material.labelLarge.upTo(22.dp), if (on) Ressoa.material.grain else Ressoa.material.resting,
                Modifier.padding(top = 6.dp),
            )
        }
    }
}

@Composable
private fun Portrait(stars: StarMap?, theme: StageTheme, selected: Boolean, modifier: Modifier) {
    val here = Ressoa.material
    Spacer(
        modifier.drawWithCache {
            val m = Material(theme)
            val shape = Path().apply { addRoundRect(RoundRect(Rect(Offset.Zero, size), CornerRadius(7.dp.toPx()))) }
            onDrawBehind {
                clipPath(shape) {
                    drawRect(Brush.verticalGradient(listOf(lerp(m.plate, Color.White, if (m.isDark) 0.05f else 0.35f), m.plate)))
                    // Como no palco, só as estrelas maiores mostram a cor da nota.
                    if (stars != null && !stars.isBare) {
                        sky(stars, m.grain, 1.1.dp.toPx(), 0.8.dp.toPx()) { lerp(m.grain, m.note(stars.pitch[it]), stars.light[it]) }
                    }
                }
                drawPath(shape, if (selected) here.grain else here.outline, style = Stroke(if (selected) 2.5.dp.toPx() else 1.dp.toPx()))
            }
        },
    )
}
