package app.ressoa

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import app.ressoa.design.PlateKey
import app.ressoa.design.PlateSheet
import app.ressoa.design.Ressoa
import app.ressoa.design.RessoaType
import app.ressoa.design.plateScroll

/** O que o adulto precisa saber antes da primeira vez em Brincar: lá dentro não há texto para dizer como se sai. */
@Composable
internal fun KidsSheet(visible: Boolean, onStart: () -> Unit, onDismiss: () -> Unit, modifier: Modifier = Modifier) = PlateSheet(
    visible, stringResource(R.string.open_kids), onDismiss,
    modifier.windowInsetsPadding(
        WindowInsets.systemBars.union(WindowInsets.displayCutout).only(WindowInsetsSides.Top + WindowInsetsSides.Horizontal),
    ),
) {
    Column(Modifier.plateScroll().padding(horizontal = 20.dp)) {
        Text(
            stringResource(R.string.kids_intro), Modifier.fillMaxWidth().padding(top = 4.dp, bottom = 20.dp),
            style = RessoaType.material.bodyLarge, color = Ressoa.material.grain,
        )
        PlateKey(stringResource(R.string.kids_start), onStart, Modifier.fillMaxWidth().padding(bottom = 16.dp).heightIn(min = 52.dp))
        Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
    }
}
