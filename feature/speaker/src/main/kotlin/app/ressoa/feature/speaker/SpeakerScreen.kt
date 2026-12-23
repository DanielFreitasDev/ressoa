package app.ressoa.feature.speaker

import android.content.ActivityNotFoundException
import android.content.Intent
import android.provider.Settings
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.widthIn
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalConfiguration
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.text.style.LineBreak
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.LifecycleStartEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import app.ressoa.data.Speaker
import app.ressoa.design.PlateHeader
import app.ressoa.design.PlateKey
import app.ressoa.design.PlateTabs
import app.ressoa.design.Ressoa
import app.ressoa.design.RessoaIcons
import app.ressoa.design.RessoaType
import app.ressoa.design.isLow
import app.ressoa.design.isWide
import app.ressoa.design.plateScroll
import app.ressoa.playback.OutputRoute
import app.ressoa.visual.android.LocalStage
import app.ressoa.design.R as DesignR
import java.util.Locale

/** Achar o ponto, treme-caixa, proteção e sincronia da caixinha em uso, e o que se guardou das outras. */
@Composable
fun SpeakerScreen(state: SpeakerState, onBack: () -> Unit, modifier: Modifier = Modifier) {
    val m = Ressoa.material
    val route by state.route.collectAsStateWithLifecycle()
    val here by state.here.collectAsStateWithLifecycle()
    val sounding by state.sounding.collectAsStateWithLifecycle()
    LifecycleStartEffect(state) {
        state.enter()
        onStopOrDispose { state.leave() }
    }
    KeepAwake(state.measuring)
    // Esta tela cobre o palco: o que ela arruma não pode mexer na areia de trás.
    CompositionLocalProvider(LocalStage provides null) {
        BoxWithConstraints(modifier.fillMaxSize()) {
            // Em uma tira de tela dividida, o nome da caixinha dá o lugar dele ao que a pessoa lê e aperta.
            val low = !isWide(maxWidth, maxHeight) && isLow(maxHeight, LocalDensity.current.fontScale)
            if (!route.isSpeaker) {
                Column {
                    PlateHeader(stringResource(R.string.speaker_title), onBack)
                    NoSpeaker(state, route, low)
                }
                return@BoxWithConstraints
            }
            val names = listOf(
                stringResource(R.string.tab_spot), stringResource(R.string.tab_shake), stringResource(R.string.tab_guard),
                stringResource(R.string.tab_sync), stringResource(R.string.tab_saved),
            )
            val accent = { if (sounding) m.frequency(state.shownHz(here)) else m.grain }
            val tabs: @Composable (Modifier) -> Unit = { place ->
                PlateTabs(names, state.tab.ordinal, { state.open(SpeakerTab.entries[it]) }, accent, place)
            }
            Column(Modifier.fillMaxSize()) {
                if (low) {
                    Row(Modifier.fillMaxWidth().height(48.dp), verticalAlignment = Alignment.CenterVertically) {
                        IconButton(onBack) {
                            Icon(RessoaIcons.Back, stringResource(DesignR.string.go_back), Modifier.size(24.dp), tint = m.grain)
                        }
                        tabs(Modifier.weight(1f))
                    }
                } else {
                    PlateHeader(here?.name ?: route.name, onBack)
                    tabs(Modifier)
                }
                when (state.tab) {
                    SpeakerTab.SPOT, SpeakerTab.SHAKE, SpeakerTab.GUARD -> Bench(state, route, here, sounding)
                    SpeakerTab.SYNC -> SyncBench(state, here)
                    SpeakerTab.SAVED -> Column(
                        Modifier.fillMaxWidth().plateScroll(), horizontalAlignment = Alignment.CenterHorizontally,
                    ) { SavedSpeakers(state, route.key) }
                }
            }
        }
    }
}

/** O celular fica deitado e sem ninguém tocar nele: a tela não pode apagar no meio da medida. */
@Composable
private fun KeepAwake(on: Boolean) {
    val view = LocalView.current
    DisposableEffect(on) {
        view.keepScreenOn = on
        onDispose { view.keepScreenOn = false }
    }
}

/** Sem caixinha: uma frase diz o que fazer, e as guardadas continuam à mão. */
@Composable
private fun NoSpeaker(state: SpeakerState, route: OutputRoute, low: Boolean) {
    val context = LocalContext.current
    Column(Modifier.fillMaxSize().plateScroll(), horizontalAlignment = Alignment.CenterHorizontally) {
        // Deitado, um desenho menor deixa ver que há mais coisa embaixo.
        val tall = LocalConfiguration.current.screenHeightDp >= 500
        if (!low) PhoneOnSpeaker(Modifier.fillMaxWidth().height(if (tall) 190.dp else 104.dp), phone = false)
        Statement(stringResource(R.string.none_title), stringResource(R.string.none_text))
        PlateKey(
            stringResource(R.string.none_bluetooth),
            {
                try {
                    context.startActivity(Intent(Settings.ACTION_BLUETOOTH_SETTINGS))
                } catch (_: ActivityNotFoundException) {
                    // Aparelho sem essa tela, como uma TV: a frase acima já diz o que fazer.
                }
            },
            Modifier.padding(top = 18.dp, bottom = 26.dp).widthIn(min = 220.dp).heightIn(min = 52.dp), icon = RessoaIcons.Speaker,
        )
        SavedSpeakers(state, route.key)
    }
}

/** Assunto em letra grande e uma frase de apoio. Com [low], o assunto é menor, para a frase também aparecer. */
@Composable
internal fun Statement(title: String, text: String, modifier: Modifier = Modifier, low: Boolean = false) {
    val m = Ressoa.material
    Column(modifier.widthIn(max = 520.dp).fillMaxWidth().padding(horizontal = 24.dp)) {
        Text(
            title, Modifier.fillMaxWidth().semantics { heading() }, color = m.grain, textAlign = TextAlign.Center,
            style = (if (low) RessoaType.material.titleLarge else RessoaType.material.headlineMedium).balanced(),
        )
        Text(
            text, Modifier.fillMaxWidth().padding(top = if (low) 2.dp else 8.dp), color = m.resting,
            style = RessoaType.material.bodyLarge.balanced(),
            textAlign = TextAlign.Center,
        )
    }
}

/** Linhas centradas de tamanho parecido: nenhuma palavra sobra sozinha embaixo. */
internal fun TextStyle.balanced(): TextStyle = copy(lineBreak = LineBreak.Heading)

/** A frequência no ar, ou a que vai soar. */
internal fun SpeakerState.shownHz(here: Speaker?): Double = if (measuring) sweep.hz(elapsed) else shakeHz(here)

internal fun oneDecimal(hz: Double, locale: Locale): String = String.format(locale, "%.1f", hz)

/** 60, 53,5: sem casa decimal quando ela não diz nada. */
internal fun plainHz(hz: Double, locale: Locale): String =
    oneDecimal(hz, locale).let { if (SpeakerState.tenth(hz) % 1.0 == 0.0) it.dropLast(2) else it }
