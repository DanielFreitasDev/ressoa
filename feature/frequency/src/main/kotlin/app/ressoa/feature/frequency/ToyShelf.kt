package app.ressoa.feature.frequency

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.selection.selectableGroup
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.produceState
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.draw.drawWithCache
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.geometry.Size
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.PointMode
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.ressoa.design.PlateSheet
import app.ressoa.design.Ressoa
import app.ressoa.design.RessoaIcons
import app.ressoa.design.RessoaType
import app.ressoa.design.StripCell
import app.ressoa.design.sideEdges
import app.ressoa.design.softEdges
import app.ressoa.engine.toys.Toy
import app.ressoa.engine.toys.ToyGroup
import app.ressoa.engine.toys.ToyPortrait
import app.ressoa.engine.toys.Toys
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.util.concurrent.ConcurrentHashMap

/** Os retratos dos sons, feitos uma vez cada um e longe da thread da tela. */
internal object Portraits {
    private val made = ConcurrentHashMap<String, ToyPortrait>()
    private val studio = Dispatchers.Default.limitedParallelism(2)

    fun ready(toy: Toy): ToyPortrait? = made[toy.id]

    suspend fun of(toy: Toy): ToyPortrait = made[toy.id] ?: withContext(studio) { made.getOrPut(toy.id) { ToyPortrait.of(toy) } }
}

@Composable
internal fun rememberPortrait(toy: Toy?): ToyPortrait? {
    val portrait by produceState(toy?.let(Portraits::ready), toy) { value = toy?.let { Portraits.of(it) } }
    return portrait
}

/** As brincadeiras em uma faixa só, com um risco entre uma prateleira e outra. A casa do começo abre todas de uma vez. */
@Composable
internal fun ToyStrip(state: FrequencyState, accent: State<Color>, onAll: () -> Unit) {
    val m = Ressoa.material
    val group = stringResource(R.string.freq_toys)
    val spoken = stringResource(R.string.toys_all_spoken)
    val list = rememberLazyListState(placeOf(state.toy))
    LaunchedEffect(state.toy) {
        val toy = state.toy ?: return@LaunchedEffect
        if (list.layoutInfo.visibleItemsInfo.none { it.key == toy.id }) list.animateScrollToItem(placeOf(toy))
    }
    Row(Modifier.fillMaxSize().padding(start = 8.dp)) {
        // Fora da rolagem: a faixa anda sozinha até a que está tocando, e o caminho para as outras sumiria com ela.
        StripCell(stringResource(R.string.toys_all), false, onAll, Modifier.semantics { contentDescription = spoken }, 64.dp, Role.Button) {
            // Ocupa a altura do retrato das vizinhas, para os nomes ficarem na mesma linha.
            Icon(RessoaIcons.List, null, Modifier.height(28.dp).width(26.dp), tint = m.resting)
        }
        Divider()
        LazyRow(
            Modifier.weight(1f).fillMaxHeight().sideEdges(list).selectableGroup().semantics { contentDescription = group },
            list, PaddingValues(end = 8.dp),
        ) {
            for (shelf in ToyGroup.entries) {
                if (shelf.ordinal > 0) item(shelf.name, "risco") { Divider() }
                items(Toys.of(shelf), { it.id }, { "brincadeira" }) { ToyCell(state, it, accent) }
            }
        }
    }
}

/** A casa logo antes de [toy] na faixa: quem abre a aba vê a que está tocando e a vizinha dela. */
private fun placeOf(toy: Toy?): Int = if (toy == null) 0 else (Toys.all.indexOf(toy) + toy.group.ordinal - 1).coerceAtLeast(0)

@Composable
private fun ToyCell(state: FrequencyState, toy: Toy, accent: State<Color>, modifier: Modifier = Modifier) {
    val m = Ressoa.material
    val english = Ressoa.english
    val on = toy == state.toy
    val name = if (english) toy.en else toy.pt
    val spoken = "$name. ${if (english) toy.spokenEn else toy.spokenPt}"
    StripCell(name, on, { state.play(toy) }, modifier.semantics { contentDescription = spoken }, 80.dp) {
        ToyGlyph(toy, { if (on) accent.value else m.resting }, Modifier.size(60.dp, 28.dp))
    }
}

@Composable
private fun Divider() {
    val m = Ressoa.material
    Spacer(
        Modifier.width(13.dp).fillMaxHeight().padding(vertical = 10.dp)
            .drawBehind { drawLine(m.outline, Offset(size.width / 2, 0f), Offset(size.width / 2, size.height), 1.dp.toPx()) },
    )
}

/** Todas as brincadeiras, por prateleira. Tocar em uma não fecha a gaveta: dá para ouvir várias antes de escolher. */
@Composable
internal fun ToysSheet(state: FrequencyState, accent: State<Color>, visible: Boolean, onDismiss: () -> Unit) {
    val english = Ressoa.english
    val cell = 50.dp + 14.dp * LocalDensity.current.fontScale
    PlateSheet(visible, stringResource(R.string.freq_toys), onDismiss, share = 0.66f) {
        val grid = rememberLazyGridState()
        LazyVerticalGrid(GridCells.Adaptive(84.dp), Modifier.fillMaxWidth().padding(horizontal = 12.dp).softEdges(grid), grid) {
            for (shelf in ToyGroup.entries) {
                item(shelf.name, { GridItemSpan(maxLineSpan) }, "nome") {
                    Text(
                        if (english) shelf.en else shelf.pt,
                        Modifier.padding(start = 8.dp, top = 10.dp, bottom = 4.dp).semantics { heading() },
                        style = RessoaType.material.titleSmall, color = Ressoa.material.resting,
                    )
                }
                items(Toys.of(shelf), { it.id }, contentType = { "brincadeira" }) { ToyCell(state, it, accent, Modifier.height(cell)) }
            }
        }
    }
}

/** O som em grãos: o tempo corre para a direita e a altura sobe do grave ao agudo. Quanto mais forte, maior o grão. */
@Composable
private fun ToyGlyph(toy: Toy, color: () -> Color, modifier: Modifier) {
    val portrait = rememberPortrait(toy)
    Box(
        modifier.drawWithCache {
            val sand = portrait?.let { Sand(it, size) }
            onDrawBehind {
                val ink = color()
                sand?.grains?.forEachIndexed { i, points ->
                    drawPoints(points, PointMode.Points, ink.copy(alpha = ink.alpha * ALPHA[i]), sand.cell * WIDTH[i], StrokeCap.Round)
                }
            }
        },
    )
}

/**
 * Os grãos separados em fraco, médio e forte. O que está abaixo disso é fundo, e desenhado viraria uma névoa. A figura se enquadra
 * na altura do próprio som: na régua inteira, do terremoto ao apito, um passarinho seria um risco no alto.
 */
private class Sand(portrait: ToyPortrait, size: Size) {
    val grains = List(ALPHA.size) { ArrayList<Offset>() }
    val cell: Float

    init {
        val heard = (0 until ToyPortrait.BANDS).filter { b -> (0 until ToyPortrait.COLUMNS).any { portrait[it, b] >= LEVEL[0] } }
        val low = heard.firstOrNull() ?: 0
        val high = heard.lastOrNull() ?: 0
        val rows = maxOf(high - low + 1, ROWS)
        val base = (low + high + 1 - rows) / 2f
        val step = size.width / ToyPortrait.COLUMNS
        cell = minOf(step, size.height / rows)
        for (c in 0 until ToyPortrait.COLUMNS) for (b in heard) {
            val level = LEVEL.indexOfLast { portrait[c, b] >= it }
            if (level >= 0) grains[level] += Offset((c + 0.5f) * step, size.height * (1 - (b + 0.5f - base) / rows))
        }
    }
}

/** Menos faixas que isto e um som de uma nota só viraria uma parede de grãos. */
private const val ROWS = 11
private val LEVEL = floatArrayOf(0.42f, 0.62f, 0.8f)
private val ALPHA = floatArrayOf(0.4f, 0.75f, 1f)
private val WIDTH = floatArrayOf(0.9f, 1.25f, 1.7f)
