package app.ressoa.feature.editor

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import app.ressoa.design.PlateHeader

/** Notas em rolo, bateria em passos e faixas da música [songId]. */
@Composable
fun EditorScreen(state: EditorState, songId: String, onBack: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize()) { PlateHeader(stringResource(R.string.editor_title), onBack) }
}
