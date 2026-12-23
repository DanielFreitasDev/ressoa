package app.ressoa.feature.factory

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.runtime.Composable
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import app.ressoa.design.PlateHeader

/** A Fábrica de timbres. [timbreId] é o timbre guardado que se abre; nulo continua no que estava na bancada. */
@Composable
fun FactoryScreen(state: FactoryState, timbreId: String?, onBack: () -> Unit, modifier: Modifier = Modifier) {
    Column(modifier.fillMaxSize()) { PlateHeader(stringResource(R.string.factory_title), onBack) }
}
