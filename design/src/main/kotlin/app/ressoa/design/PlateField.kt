package app.ressoa.design

import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.text.BasicTextField
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.focus.focusRequester
import androidx.compose.ui.graphics.SolidColor
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextRange
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.input.KeyboardCapitalization
import androidx.compose.ui.text.input.TextFieldValue
import androidx.compose.ui.unit.dp
import kotlinx.coroutines.delay

/**
 * Nome de uma linha, escrito direto na placa sobre um risco. Abre com o teclado e com [initial] marcado: aceitar é um toque, e
 * digitar troca tudo. Um nome que já veio com mais de [limit] letras não cresce, mas se encurta à vontade.
 */
@Composable
fun PlateField(
    initial: String,
    label: String,
    onChange: (String) -> Unit,
    onDone: () -> Unit,
    modifier: Modifier = Modifier,
    limit: Int = 40,
) {
    val m = Ressoa.material
    val focus = remember { FocusRequester() }
    val opening = TextRange(minOf(1, initial.length))
    var text by rememberSaveable(stateSaver = TextFieldValue.Saver) { mutableStateOf(TextFieldValue(initial, opening)) }
    val reader = readerIsOn()
    LaunchedEffect(Unit) {
        if (reader) delay(KNOWN)
        focus.requestFocus()
        // Em um campo estreito aparece a ponta da seleção que se moveu. Saindo da primeira letra, quem se move é o começo, e é por ele
        // que se reconhece o nome.
        if (text.selection == opening && text.text == initial) text = text.copy(selection = TextRange(0, initial.length))
    }
    BasicTextField(
        text,
        { next ->
            if (next.text.length <= maxOf(limit, text.text.length)) {
                text = next
                onChange(next.text)
            }
        },
        modifier.heightIn(min = 44.dp).focusRequester(focus).semantics { contentDescription = label },
        textStyle = RessoaType.material.titleMedium.copy(color = m.grain),
        singleLine = true,
        cursorBrush = SolidColor(m.grain),
        keyboardOptions = KeyboardOptions(capitalization = KeyboardCapitalization.Sentences, imeAction = ImeAction.Done),
        keyboardActions = KeyboardActions(onDone = { onDone() }),
        decorationBox = { field ->
            Box(Modifier.drawBehind { engravedLine(m, size.height - 3.dp.toPx()) }, contentAlignment = Alignment.CenterStart) {
                if (text.text.isEmpty()) Text(label, style = RessoaType.material.titleMedium, color = m.resting, maxLines = 1)
                field()
            }
        },
    )
}
