package app.ressoa.feature.frequency

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.State
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.input.key.Key
import androidx.compose.ui.input.key.KeyEventType
import androidx.compose.ui.input.key.key
import androidx.compose.ui.input.key.onKeyEvent
import androidx.compose.ui.input.key.type
import androidx.compose.ui.input.key.utf16CodePoint
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import app.ressoa.design.HzNumber
import app.ressoa.design.RepeatKey
import app.ressoa.design.Ressoa
import app.ressoa.design.RessoaIcons
import app.ressoa.design.RessoaType
import app.ressoa.engine.ToneSettings
import java.text.DecimalFormatSymbols

/** Digitação direta, com até duas casas. As teclas ficam onde estavam a roda e o botão, ao alcance do polegar. */
@Composable
internal fun NumberPad(current: Double, accent: State<Color>, onCancel: () -> Unit, onDone: (Double) -> Unit) {
    val m = Ressoa.material
    val locale = LocalConfiguration.current.locales[0]
    val comma = remember(locale) { DecimalFormatSymbols.getInstance(locale).decimalSeparator }
    var typed by rememberSaveable { mutableStateOf("") }
    val value = typed.replace(comma, '.').toDoubleOrNull()
    val valid = value != null && value in ToneSettings.MIN_HZ..ToneSettings.MAX_HZ
    val focus = remember { FocusRequester() }

    fun press(c: Char) {
        val next = when {
            c == comma -> if (comma in typed) return else typed.ifEmpty { "0" } + comma
            typed.substringAfter(comma, "").length >= 2 && comma in typed -> return
            typed == "0" -> c.toString()
            else -> typed + c
        }
        if ((next.replace(comma, '.').toDoubleOrNull() ?: 0.0) <= ToneSettings.MAX_HZ) typed = next
    }

    fun done() {
        if (valid) onDone(value) else if (typed.isEmpty()) onCancel()
    }

    BackHandler(onBack = onCancel)
    LaunchedEffect(Unit) { focus.requestFocus() }
    Column(
        Modifier
            .focusRequester(focus)
            .focusable()
            .onKeyEvent { event ->
                if (event.type != KeyEventType.KeyDown) return@onKeyEvent false
                val c = event.utf16CodePoint.toChar()
                when {
                    c.isDigit() -> press(c)
                    c == '.' || c == ',' -> press(comma)
                    event.key == Key.Backspace -> typed = typed.dropLast(1)
                    event.key == Key.Enter || event.key == Key.NumPadEnter -> done()
                    event.key == Key.Escape -> onCancel()
                    else -> return@onKeyEvent false
                }
                true
            },
    ) {
        val shown = typed.ifEmpty { formatHz(current, locale) }
        Column(Modifier.padding(horizontal = 20.dp).semantics { liveRegion = LiveRegionMode.Polite; contentDescription = "$shown Hz" }) {
            // Enquanto nada foi digitado, o valor atual aparece apagado: digitar começa do zero.
            val ink = remember(typed.isEmpty(), m) { mutableStateOf(m.resting) }
            HzNumber({ shown }, { value?.coerceIn(ToneSettings.MIN_HZ, ToneSettings.MAX_HZ) ?: current }, if (typed.isEmpty()) ink else accent, m.resting, height = 82.dp)
            Text(stringResource(R.string.freq_type_title), style = RessoaType.readout, color = if (typed.isEmpty() || valid) m.resting else m.warning)
        }
        val rows = listOf("123", "456", "789")
        Column(Modifier.padding(16.dp, 14.dp, 16.dp, 12.dp), verticalArrangement = Arrangement.spacedBy(8.dp)) {
            rows.forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                    row.forEach { c -> PadKey(c.toString(), Modifier.weight(1f)) { press(c) } }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                PadKey(comma.toString(), Modifier.weight(1f)) { press(comma) }
                PadKey("0", Modifier.weight(1f)) { press('0') }
                RepeatKey(
                    "", stringResource(R.string.freq_type_clear), { typed = typed.dropLast(1) }, Modifier.weight(1f).height(50.dp), icon = RessoaIcons.Backspace,
                )
            }
            RepeatKey(stringResource(R.string.freq_type_done), stringResource(R.string.freq_type_done), ::done, Modifier.fillMaxWidth().height(50.dp))
        }
    }
}

@Composable
private fun PadKey(label: String, modifier: Modifier, onPress: () -> Unit) =
    RepeatKey(label, label, onPress, modifier.height(50.dp), RessoaType.material.titleLarge)
