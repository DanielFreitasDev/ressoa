package app.ressoa.feature.speaker

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.ColumnScope
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.RowScope
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.ressoa.design.HzNumber
import app.ressoa.design.PlateKey
import app.ressoa.design.PlateSizes
import app.ressoa.design.RepeatKey
import app.ressoa.design.Ressoa
import app.ressoa.design.RessoaIcons
import app.ressoa.design.RessoaType
import app.ressoa.design.plateScroll
import app.ressoa.design.readFrom

/** O que uma caixinha pode dizer que alcança. */
private val LIMITS = 20.0..300.0

/** Um número inteiro de Hz digitado em teclas da própria placa, com até três algarismos. [extra] é uma saída a mais: nome e ação. */
@Composable
internal fun ColumnScope.HzPad(
    current: Double?, sizes: PlateSizes, hint: String, onCancel: () -> Unit, onDone: (Double) -> Unit, extra: Pair<String, () -> Unit>?,
) {
    val m = Ressoa.material
    val locale = LocalConfiguration.current.locales[0]
    var typed by rememberSaveable { mutableStateOf("") }
    val value = typed.toDoubleOrNull()
    val valid = value != null && value in LIMITS
    // Enquanto nada foi digitado, o valor de agora aparece apagado: digitar começa do zero.
    val shown = typed.ifEmpty { current?.let { plainHz(it, locale) } ?: "0" }
    val ink = remember(typed.isEmpty(), m) { mutableStateOf(if (typed.isEmpty()) m.resting else m.grain) }
    BackHandler(onBack = onCancel)
    val done: () -> Unit = { if (valid) onDone(value!!) else if (typed.isEmpty()) onCancel() }
    val number: @Composable (Modifier) -> Unit = { place ->
        HzNumber(
            { shown }, { value?.coerceIn(LIMITS) ?: current ?: 60.0 }, ink, m.resting,
            place.readFrom().semantics {
                contentDescription = "$shown Hz"
                liveRegion = LiveRegionMode.Polite
            },
            if (sizes.low) 48.dp else sizes.number,
        )
    }
    val hinted: @Composable (Modifier) -> Unit = { place ->
        Text(
            hint, place.fillMaxWidth(), style = RessoaType.material.bodyMedium,
            color = if (typed.length < 2 || valid) m.resting else m.warning,
        )
    }
    val erase: @Composable (Modifier) -> Unit = { place ->
        RepeatKey("", stringResource(R.string.pad_clear), { typed = typed.dropLast(1) }, place, icon = RessoaIcons.Backspace)
    }
    // Em uma tira, Apagar e Pronto sobem para o lado do número, e a explicação desce para depois das teclas.
    if (sizes.low) {
        Row(Modifier.widthIn(max = 460.dp).fillMaxWidth().padding(horizontal = 16.dp), Arrangement.spacedBy(8.dp)) {
            number(Modifier.weight(1f))
            erase(Modifier.width(52.dp).height(48.dp))
            PlateKey(stringResource(R.string.pad_done), done, Modifier.height(48.dp))
        }
    } else {
        number(Modifier.padding(horizontal = 20.dp))
        hinted(Modifier.padding(horizontal = 20.dp, vertical = 4.dp))
    }
    val gap = if (sizes.low) 6.dp else 8.dp
    Column(
        Modifier.weight(1f, fill = false).plateScroll().widthIn(max = 460.dp).padding(horizontal = 16.dp, vertical = gap),
        verticalArrangement = Arrangement.spacedBy(gap),
    ) {
        fun press(c: Char) {
            if (typed.length < 3 && !(typed.isEmpty() && c == '0')) typed += c
        }
        // Deitado, os algarismos cabem em duas fileiras.
        val rows = if (sizes.short) listOf("12345", "67890") else listOf("123", "456", "789")
        rows.forEach { row -> KeyRow { row.forEach { c -> Digit(c, Modifier.weight(1f).heightIn(min = 48.dp), ::press) } } }
        if (sizes.low) hinted(Modifier.padding(horizontal = 4.dp)) else KeyRow {
            val each = Modifier.weight(1f).heightIn(min = 48.dp)
            erase(each)
            if (!sizes.short) Digit('0', each, ::press)
            PlateKey(stringResource(R.string.pad_done), done, each)
        }
        if (extra != null) PlateKey(extra.first, extra.second, Modifier.fillMaxWidth().heightIn(min = 48.dp))
    }
}

@Composable
private fun KeyRow(content: @Composable RowScope.() -> Unit) =
    Row(Modifier.fillMaxWidth(), horizontalArrangement = Arrangement.spacedBy(8.dp), content = content)

@Composable
private fun Digit(c: Char, modifier: Modifier, onPress: (Char) -> Unit) =
    RepeatKey(c.toString(), c.toString(), { onPress(c) }, modifier, RessoaType.material.titleLarge)
