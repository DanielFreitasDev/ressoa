package app.ressoa.feature.speaker

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import app.ressoa.design.PlateHeader

/** Achar o ponto, treme-caixa, proteção e sincronia da caixinha. */
@Composable
fun SpeakerScreen(state: SpeakerState, onBack: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize()) { PlateHeader(stringResource(R.string.speaker_title), onBack) }
}
