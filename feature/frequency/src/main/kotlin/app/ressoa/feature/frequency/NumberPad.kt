package app.ressoa.feature.frequency

import androidx.activity.compose.BackHandler
import androidx.compose.foundation.focusable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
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
import androidx.compose.ui.unit.min
import app.ressoa.design.HzNumber
import app.ressoa.design.PlateSizes
import app.ressoa.design.RepeatKey
import app.ressoa.design.Ressoa
import app.ressoa.design.RessoaIcons
import app.ressoa.design.RessoaType
import app.ressoa.design.readFrom
import app.ressoa.design.upTo
import app.ressoa.engine.ToneSettings
import app.ressoa.visual.android.rememberStageIsland
import app.ressoa.visual.android.stageIsland
import java.text.DecimalFormatSymbols

/** Digitação direta, com até duas casas. As teclas ficam onde estavam a roda e o botão, ao alcance do polegar. */
@Composable
internal fun NumberPad(
    current: Double,
    accent: State<Color>,
    sizes: PlateSizes,
    panel: Modifier,
    onCancel: () -> Unit,
    onDone: (Double) -> Unit,
) {
    val m = Ressoa.material
    val locale = LocalConfiguration.current.locales[0]
    val comma = remember(locale) { DecimalFormatSymbols.getInstance(locale).decimalSeparator }
    var typed by rememberSaveable { mutableStateOf("") }
    val heard = ToneSettings.MIN_HZ..ToneSettings.MAX_HZ
    fun read() = typed.replace(comma, '.').toDoubleOrNull()
    val value = read()
    val valid = value != null && value in heard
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

    // Lê de novo o que foi digitado: para o Compose, `::done` nunca muda, e a tecla fica com a de quando a tela abriu.
    fun done() {
        val hz = read()
        if (hz != null && hz in heard) onDone(hz) else if (typed.isEmpty()) onCancel()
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
        // Enquanto nada foi digitado, o valor atual aparece apagado: digitar começa do zero.
        val wrong = typed.isNotEmpty() && !valid
        val ink = remember(wrong, m) { mutableStateOf(if (wrong) m.warning else m.resting) }
        val island = rememberStageIsland()
        HzNumber(
            { shown }, { value?.coerceIn(ToneSettings.MIN_HZ, ToneSettings.MAX_HZ) ?: current },
            if (typed.isEmpty() || wrong && sizes.low) ink else accent, m.resting,
            Modifier.padding(horizontal = 20.dp).stageIsland(island).readFrom()
                .semantics { liveRegion = LiveRegionMode.Polite; contentDescription = "$shown Hz" },
            if (sizes.low) 44.dp else if (sizes.short) 60.dp else 82.dp, island::resize,
        )
        BoxWithConstraints(panel) {
            // Na tira mais baixa da tela dividida, o aviso dá lugar às teclas.
            val hint = !sizes.low || maxHeight >= LOW_KEYS + 29.dp
            Column {
                if (hint) {
                    Text(
                        // A vírgula do número grande desce abaixo da linha dele.
                        stringResource(R.string.freq_type_title),
                        Modifier.padding(start = 20.dp, end = 20.dp, top = if (sizes.low) 3.dp else 6.dp),
                        style = if (sizes.low) RessoaType.readout.upTo(17.dp) else RessoaType.readout,
                        color = if (typed.isEmpty() || valid) m.resting else m.warning, maxLines = if (sizes.low) 1 else Int.MAX_VALUE,
                    )
                }
                if (sizes.short) LowKeys(comma, ::press, onDelete = { typed = typed.dropLast(1) }, ::done)
                else Keys(comma, ::press, onDelete = { typed = typed.dropLast(1) }, ::done)
            }
        }
    }
}

@Composable
private fun Keys(comma: Char, onPress: (Char) -> Unit, onDelete: () -> Unit, onDone: () -> Unit) {
    // As cinco fileiras dividem a altura que houver.
    BoxWithConstraints(Modifier.padding(16.dp, 14.dp, 16.dp, 12.dp)) {
        val key = Modifier.height(if (constraints.hasBoundedHeight) min(50.dp, (maxHeight - GAP * 4) / 5) else 50.dp)
        Column(verticalArrangement = Arrangement.spacedBy(GAP)) {
            listOf("123", "456", "789").forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(GAP)) {
                    row.forEach { c -> PadKey(c.toString(), key.weight(1f)) { onPress(c) } }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(GAP)) {
                PadKey(comma.toString(), key.weight(1f)) { onPress(comma) }
                PadKey("0", key.weight(1f)) { onPress('0') }
                RepeatKey("", stringResource(R.string.freq_type_clear), onDelete, key.weight(1f), icon = RessoaIcons.Backspace)
            }
            RepeatKey(stringResource(R.string.freq_type_done), stringResource(R.string.freq_type_done), onDone, key.fillMaxWidth())
        }
    }
}

/** Os algarismos em duas fileiras, como na linha de cima de um teclado: três no total, para caber deitado e na tela dividida. */
@Composable
private fun LowKeys(comma: Char, onPress: (Char) -> Unit, onDelete: () -> Unit, onDone: () -> Unit) {
    BoxWithConstraints(Modifier.padding(horizontal = 12.dp, vertical = 4.dp)) {
        val key = Modifier.height(min(48.dp, (maxHeight - LOW_GAP * 2) / 3))
        Column(verticalArrangement = Arrangement.spacedBy(LOW_GAP)) {
            listOf("12345", "67890").forEach { row ->
                Row(horizontalArrangement = Arrangement.spacedBy(LOW_GAP)) {
                    row.forEach { c -> PadKey(c.toString(), key.weight(1f)) { onPress(c) } }
                }
            }
            Row(horizontalArrangement = Arrangement.spacedBy(LOW_GAP)) {
                PadKey(comma.toString(), key.weight(1f)) { onPress(comma) }
                RepeatKey("", stringResource(R.string.freq_type_clear), onDelete, key.weight(1f), icon = RessoaIcons.Backspace)
                RepeatKey(stringResource(R.string.freq_type_done), stringResource(R.string.freq_type_done), onDone, key.weight(3f))
            }
        }
    }
}

private val LOW_GAP = 4.dp

/** Três fileiras em que o dedo acerta, com os vãos. */
private val LOW_KEYS = 48.dp * 3 + LOW_GAP * 4

@Composable
private fun PadKey(label: String, modifier: Modifier, onPress: () -> Unit) =
    RepeatKey(label, label, onPress, modifier, RessoaType.material.titleLarge)

private val GAP = 8.dp
