package app.ressoa.sound.ui

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.derivedStateOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.onClick
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.ressoa.data.UserTimbre
import app.ressoa.design.PlateKey
import app.ressoa.design.PlateSheet
import app.ressoa.design.PlateTabs
import app.ressoa.design.Ressoa
import app.ressoa.design.RessoaIcons
import app.ressoa.design.RessoaType
import app.ressoa.design.StripCell
import app.ressoa.design.softEdges
import app.ressoa.theory.Kit
import app.ressoa.theory.TimbreFamily
import app.ressoa.theory.Timbres
import kotlinx.coroutines.launch

/** O nome de um timbre do app, de uma bateria ou de um dos que a pessoa criou. Vazio enquanto [mine], ainda nulo, não veio do disco. */
fun timbreName(id: String, mine: List<UserTimbre>?, english: Boolean): String {
    Timbres[id]?.let { return if (english) it.en else it.pt }
    Kit.byId(id)?.let { return if (english) it.en else it.pt }
    if (mine == null) return ""
    return mine.firstOrNull { it.id == id }?.name ?: if (english) "Deleted sound" else "Timbre apagado"
}

private class Shelf(val name: String, val ids: List<String>)

/**
 * A gaveta de timbres. O primeiro toque em um deles o deixa ouvir ([onHear]); o segundo, ou a tecla "Usar", o escolhe ([onPick]). Assim
 * dá para provar vários sem perder o de agora. As abas pulam para cada família.
 *
 * @param mine os timbres da pessoa, que vêm primeiro.
 * @param onFactory abre a Fábrica; sem ela, a casa "Criar timbre" não aparece.
 * @param kits mostra as baterias no lugar dos timbres.
 */
@Composable
fun TimbreSheet(
    visible: Boolean,
    current: String,
    mine: List<UserTimbre>,
    accent: () -> Color,
    onHear: (String) -> Unit,
    onPick: (String) -> Unit,
    onDismiss: () -> Unit,
    modifier: Modifier = Modifier,
    onFactory: (() -> Unit)? = null,
    kits: Boolean = false,
) {
    val english = Ressoa.english
    var tried by remember { mutableStateOf<String?>(null) }
    LaunchedEffect(visible) { if (!visible) tried = null }
    val pick = { id: String -> onPick(id); onDismiss() }
    PlateSheet(
        visible, stringResource(if (kits) R.string.timbres_kits else R.string.timbres_title), onDismiss, modifier, share = 0.68f,
        actions = {
            tried?.takeIf { it != current }?.let { id ->
                PlateKey(
                    stringResource(R.string.timbres_use), { pick(id) }, Modifier.height(40.dp),
                    description = stringResource(R.string.timbres_use_this, timbreName(id, mine, english)),
                    accent = accent, selected = true,
                )
            }
        },
    ) {
        val yours = stringResource(R.string.timbres_mine)
        val shelves = remember(kits, mine, english, yours, onFactory == null) {
            if (kits) {
                listOf(Shelf("", Kit.entries.map { it.id }))
            } else {
                val own = if (mine.isEmpty() && onFactory == null) emptyList() else listOf(Shelf(yours, mine.map { it.id }))
                own + TimbreFamily.entries.map { family ->
                    Shelf(if (english) family.en else family.pt, Timbres.all.filter { it.family == family }.map { it.id })
                }.filter { it.ids.isNotEmpty() }
            }
        }
        // Onde começa cada prateleira na grade: o nome dela, a casa da Fábrica e os timbres.
        val starts = remember(shelves) {
            var at = 0
            shelves.mapIndexed { i, shelf -> at.also { at += 1 + shelf.ids.size + if (i == 0 && !kits && onFactory != null) 1 else 0 } }
        }
        val here = remember(shelves) { shelves.indexOfFirst { current in it.ids }.coerceAtLeast(0) }
        val grid = rememberLazyGridState(if (kits) 0 else starts[here])
        val scope = rememberCoroutineScope()
        if (!kits) {
            var asked by remember(shelves) { mutableStateOf<Int?>(null) }
            val seen by remember(starts) {
                derivedStateOf {
                    if (grid.canScrollForward) starts.indexOfLast { it <= grid.firstVisibleItemIndex }.coerceAtLeast(0) else null
                }
            }
            // As últimas famílias cabem juntas na tela: ali vale a que foi pedida, e não a primeira à vista.
            PlateTabs(
                shelves.map { it.name }, seen ?: asked ?: starts.lastIndex,
                { asked = it; scope.launch { grid.animateScrollToItem(starts[it]) } },
                accent, height = 40.dp,
            )
        }
        val cell = 50.dp + 14.dp * LocalDensity.current.fontScale
        // Com a letra grande, casas mais largas: o nome comprido não vira o menor da fileira. As baterias são poucas e de nome comprido.
        val column = (if (kits) 112.dp else 84.dp) * LocalDensity.current.fontScale.coerceIn(1f, 1.34f)
        LazyVerticalGrid(
            GridCells.Adaptive(column), Modifier.fillMaxWidth().padding(horizontal = 12.dp).softEdges(grid), grid,
            contentPadding = PaddingValues(bottom = 12.dp),
        ) {
            shelves.forEachIndexed { i, shelf ->
                if (!kits) item("nome ${shelf.name}", { GridItemSpan(maxLineSpan) }, "nome") {
                    Text(
                        shelf.name, Modifier.padding(start = 8.dp, top = 10.dp, bottom = 4.dp).semantics { heading() },
                        style = RessoaType.material.titleSmall, color = Ressoa.material.resting,
                    )
                }
                if (i == 0 && !kits && onFactory != null) item("fabrica", contentType = "fabrica") {
                    StripCell(stringResource(R.string.timbres_make), false, onFactory, Modifier.height(cell), 80.dp, Role.Button) {
                        Icon(RessoaIcons.Add, null, Modifier.size(26.dp), tint = Ressoa.material.resting)
                    }
                }
                items(shelf.ids, { it }, contentType = { "timbre" }) { id ->
                    TimbreCell(id, mine, id == (tried ?: current), accent, Modifier.height(cell)) {
                        if (id == tried) pick(id) else { tried = id; onHear(id) }
                    }
                }
            }
        }
    }
}

@Composable
private fun TimbreCell(id: String, mine: List<UserTimbre>, on: Boolean, accent: () -> Color, modifier: Modifier, onClick: () -> Unit) {
    val m = Ressoa.material
    val own = mine.firstOrNull { it.id == id }
    val print = rememberSoundPrint(id, own)
    val hear = stringResource(R.string.timbres_hear)
    StripCell(
        timbreName(id, mine, Ressoa.english), on, onClick, modifier.semantics { onClick(hear) { onClick(); true } }, 80.dp,
    ) {
        val color = { if (on) accent() else m.resting }
        // Um timbre feito na Frequência não traz um ciclo só: fica a forma dele.
        if (own != null && print == null) {
            TimbreGlyph(id, color, Modifier.size(28.dp))
        } else {
            SoundPrintGlyph(print, color, Modifier.size(64.dp, 28.dp), on)
        }
    }
}
