package app.ressoa.feature.songs

import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.snap
import androidx.compose.animation.core.spring
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.staggeredgrid.LazyVerticalStaggeredGrid
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridCells
import androidx.compose.foundation.lazy.staggeredgrid.StaggeredGridItemSpan
import androidx.compose.foundation.lazy.staggeredgrid.itemsIndexed
import androidx.compose.foundation.relocation.BringIntoViewRequester
import androidx.compose.foundation.relocation.bringIntoViewRequester
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.IntSize
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.ressoa.design.Contour
import app.ressoa.design.PlateKey
import app.ressoa.design.Ressoa
import app.ressoa.design.RessoaIcons
import app.ressoa.design.RessoaType
import app.ressoa.design.softEdges
import app.ressoa.songs.CatalogTone
import app.ressoa.songs.ToneKind
import app.ressoa.sound.ui.rememberDeckGlow
import app.ressoa.sound.ui.rememberDeckProgress
import app.ressoa.theory.Song
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import java.text.NumberFormat

/** Os toques de celular que vêm no app. Tocar em um deles o faz soar ali mesmo e mostra para que ele pode servir. */
@Composable
internal fun ToneShelf(state: SongsState, onRingtone: (Song, ToneKind) -> Unit) {
    val english = Ressoa.english
    val scope = rememberCoroutineScope()
    val deck by state.toneDeck.state.collectAsStateWithLifecycle()
    val playing by state.toneDeck.playing.collectAsStateWithLifecycle()
    val glow = rememberDeckGlow(state.toneDeck)
    val progress = rememberDeckProgress(state.toneDeck)
    val scroll = state.toneScroll
    BoxWithConstraints(Modifier.fillMaxSize()) {
        val columns = columnsIn(maxWidth)
        // Cada coluna corre sozinha: abrir as teclas de um toque não deixa um buraco ao lado dele.
        LazyVerticalStaggeredGrid(StaggeredGridCells.Fixed(columns), Modifier.fillMaxSize().softEdges(scroll), scroll) {
            for ((kind, tones) in state.tones.groupBy { it.kind }) {
                item(kind, span = StaggeredGridItemSpan.FullLine) { Heading(stringResource(kind.group)) }
                itemsIndexed(tones, { _, tone -> tone.id }, contentType = { _, _ -> "toque" }) { i, tone ->
                    val current = deck.cue?.id == tone.id
                    ToneRow(
                        tone, english, current, current && playing, lined = i >= columns, if (current) progress else NOWHERE,
                        { glow.value },
                        onHear = { state.hear(tone, english) },
                    ) {
                        scope.launch { onRingtone(state.load(tone, english), it) }
                    }
                }
            }
        }
    }
}

@Composable
private fun ToneRow(
    tone: CatalogTone, english: Boolean, current: Boolean, playing: Boolean, lined: Boolean, progress: () -> Float, accent: () -> Color,
    onHear: () -> Unit, onUse: (ToneKind) -> Unit,
) {
    val big = LocalDensity.current.fontScale > 1.4f
    val view = remember { BringIntoViewRequester() }
    LaunchedEffect(current) {
        if (!current) return@LaunchedEffect
        // As teclas acabam de se abrir, talvez para baixo da beirada.
        delay(OPENING_MS)
        view.bringIntoView()
    }
    Column(Modifier.bringIntoViewRequester(view)) {
        ListRow(current, lined, accent, onHear) {
            TwoLines(tone.title.get(english), seconds(tone), Modifier.weight(1f).padding(start = 20.dp, end = 10.dp))
            Contour(remember(tone) { contour(tone.outline) }, Modifier.size(if (big) 56.dp else 84.dp, 28.dp), 2.2.dp, progress)
            Icon(
                if (playing) RessoaIcons.Pause else RessoaIcons.Play,
                stringResource(if (playing) R.string.player_pause else R.string.player_play),
                Modifier.padding(horizontal = 14.dp).size(20.dp), tint = if (current) Ressoa.material.grain else Ressoa.material.resting,
            )
        }
        val resize = if (Ressoa.reduced) snap() else spring<IntSize>(dampingRatio = 0.86f, stiffness = 600f)
        AnimatedVisibility(
            current, enter = expandVertically(resize) + fadeIn(tween(180)), exit = shrinkVertically(resize) + fadeOut(tween(90)),
        ) {
            Uses(big, onUse)
        }
    }
}

private const val OPENING_MS = 260L

/** Qualquer toque serve para as três coisas: o grupo dele é só para o que ele foi feito. */
@Composable
private fun Uses(big: Boolean, onUse: (ToneKind) -> Unit) {
    Column(Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 10.dp, bottom = 16.dp)) {
        Text(
            stringResource(R.string.tone_use), Modifier.padding(bottom = 8.dp), style = RessoaType.material.titleSmall,
            color = Ressoa.material.resting,
        )
        if (big) {
            Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                for (kind in USES) PlateKey(stringResource(kind.use), { onUse(kind) }, Modifier.fillMaxWidth().heightIn(min = 52.dp))
            }
        } else {
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                for (kind in USES) PlateKey(stringResource(kind.use), { onUse(kind) }, Modifier.weight(1f).heightIn(min = 48.dp))
            }
        }
    }
}

/** A mesma ordem da folha de compartilhar. */
private val USES = listOf(ToneKind.CALL, ToneKind.ALERT, ToneKind.ALARM)

private val ToneKind.group: Int
    get() = when (this) {
        ToneKind.CALL -> R.string.tones_call
        ToneKind.ALARM -> R.string.tones_alarm
        ToneKind.ALERT -> R.string.tones_alert
    }

private val ToneKind.use: Int
    get() = when (this) {
        ToneKind.CALL -> R.string.tone_call
        ToneKind.ALARM -> R.string.tone_alarm
        ToneKind.ALERT -> R.string.tone_alert
    }

/** Os avisos duram menos de dois segundos: ali o décimo faz diferença. */
@Composable
private fun seconds(tone: CatalogTone): String {
    val locale = LocalConfiguration.current.locales[0]
    val number = remember(tone, locale) {
        NumberFormat.getInstance(locale).apply { maximumFractionDigits = if (tone.kind.loops) 0 else 1 }.format(tone.seconds)
    }
    return stringResource(R.string.tone_seconds, number)
}
