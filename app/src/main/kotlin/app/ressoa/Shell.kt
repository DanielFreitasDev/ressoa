package app.ressoa

import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.ContentTransform
import androidx.compose.animation.core.tween
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.togetherWith
import androidx.compose.foundation.background
import androidx.compose.foundation.gestures.detectTapGestures
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.dp
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import app.ressoa.data.Settings
import app.ressoa.design.AreaBar
import app.ressoa.design.AreaTab
import app.ressoa.design.Ressoa
import app.ressoa.design.RessoaIcons
import app.ressoa.design.RessoaTheme
import app.ressoa.design.RessoaType
import app.ressoa.design.ThemeChoice
import app.ressoa.feature.frequency.FrequencyScreen
import app.ressoa.feature.frequency.rememberFrequencyGlow
import app.ressoa.feature.frequency.stageTouch
import app.ressoa.feature.settings.SettingsLinks
import app.ressoa.feature.settings.SettingsScreen
import app.ressoa.visual.android.LocalStage
import app.ressoa.visual.android.Stage
import app.ressoa.visual.android.StageEdge
import app.ressoa.visual.android.stageClear
import app.ressoa.visual.android.stageFocus
import kotlinx.serialization.Serializable

@Serializable data object FrequencyKey : NavKey
@Serializable data object NotesKey : NavKey
@Serializable data object CreateKey : NavKey
@Serializable data object SongsKey : NavKey

/** Telas que se abrem por cima das áreas, sem o alto e a barra de baixo. */
@Serializable data object SettingsKey : NavKey

private val areas = listOf<NavKey>(FrequencyKey, NotesKey, CreateKey, SongsKey)

/** O app inteiro: o palco atrás e, por cima, a área escolhida. */
@Composable
fun RessoaRoot(container: AppContainer) {
    val settings = container.settings.collectAsStateWithLifecycle().value ?: return
    RessoaTheme(ThemeChoice.valueOf(settings.theme.name), settings.reduceEffects || androidReducesMotion()) {
        CompositionLocalProvider(LocalStage provides container.stage) {
            val m = Ressoa.material
            Box(Modifier.fillMaxSize().background(m.plate)) {
                Stage(container.stage, m.stage, Ressoa.reduced, Modifier.fillMaxSize())
                Shell(container, settings)
            }
        }
    }
}

/** "Remover animações", nas opções de acessibilidade do Android. */
@Composable
private fun androidReducesMotion(): Boolean {
    val resolver = LocalContext.current.contentResolver
    return remember { android.provider.Settings.Global.getFloat(resolver, android.provider.Settings.Global.ANIMATOR_DURATION_SCALE, 1f) == 0f }
}

@Composable
private fun Shell(container: AppContainer, settings: Settings) {
    val backStack = rememberNavBackStack(FrequencyKey)
    var full by rememberSaveable { mutableStateOf(false) }
    val glow = rememberFrequencyGlow(container.frequency)
    val area = areas.indexOf(backStack.lastOrNull { it in areas }).coerceAtLeast(0)
    val inArea = backStack.last() in areas
    val tabs = listOf(
        AreaTab(stringResource(R.string.area_frequency), RessoaIcons.Frequency),
        AreaTab(stringResource(R.string.area_notes), RessoaIcons.Notes),
        AreaTab(stringResource(R.string.area_create), RessoaIcons.Create),
        AreaTab(stringResource(R.string.area_songs), RessoaIcons.Songs),
    )

    fun open(index: Int) {
        // Frequência é a base: voltar de qualquer área cai nela, e dela sai do app.
        val key = areas[index]
        while (backStack.size > 1) backStack.removeAt(backStack.lastIndex)
        if (key != FrequencyKey) backStack.add(key)
    }

    FullScreenBars(full)
    AnimatedVisibility(!full, enter = fadeIn(tween(220)), exit = fadeOut(tween(160))) {
        // O teclado do Android fica de fora da conta: ele cobre os controles, e a tela não se espreme ao escrever um nome.
        BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout))) {
            val vertical = maxWidth > maxHeight && maxHeight < 560.dp || maxWidth >= 840.dp
            val screen: @Composable (Modifier) -> Unit = { modifier ->
                NavDisplay(
                    backStack = backStack,
                    modifier = modifier,
                    onBack = { backStack.removeLastOrNull() },
                    transitionSpec = { crossfade() },
                    popTransitionSpec = { crossfade() },
                    predictivePopTransitionSpec = { crossfade() },
                    entryProvider = entryProvider {
                        entry<FrequencyKey> { FrequencyScreen(container.frequency, glow, onFullScreen = { full = true }, onToNote = {}) }
                        entry<NotesKey> { Spacer(Modifier.fillMaxSize()) }
                        entry<CreateKey> { Spacer(Modifier.fillMaxSize()) }
                        entry<SongsKey> { Spacer(Modifier.fillMaxSize()) }
                        entry<SettingsKey> { SettingsEntry(container, settings, onBack = { backStack.removeLastOrNull() }) }
                    },
                )
            }
            if (vertical) {
                Row(Modifier.fillMaxSize()) {
                    if (inArea) AreaBar(tabs, area, ::open, glow.color, vertical = true)
                    Column(Modifier.weight(1f)) {
                        if (inArea) TopBar { backStack.add(it) }
                        screen(Modifier.weight(1f).fillMaxWidth())
                    }
                }
            } else {
                Column(Modifier.fillMaxSize()) {
                    if (inArea) TopBar { backStack.add(it) }
                    screen(Modifier.weight(1f).fillMaxWidth())
                    if (inArea) AreaBar(tabs, area, ::open, glow.color)
                }
            }
        }
    }
    if (full) FullStage { full = false }
}

private fun crossfade(): ContentTransform = fadeIn(tween(200)) togetherWith fadeOut(tween(120))

@Composable
private fun SettingsEntry(container: AppContainer, settings: Settings, onBack: () -> Unit) {
    val context = LocalContext.current
    val speakers by remember { container.data.speakers.observe() }.collectAsStateWithLifecycle(emptyList())
    val links = SettingsLinks(
        back = onBack, speaker = {}, credits = {},
        language = {
            context.startActivity(Intent(android.provider.Settings.ACTION_APP_LOCALE_SETTINGS, Uri.fromParts("package", context.packageName, null)))
        },
    )
    SettingsScreen(settings, container::change, speakers.size, BuildConfig.VERSION_NAME, links, Modifier.background(Ressoa.material.plate))
}

@Composable
private fun TopBar(onOpen: (NavKey) -> Unit) {
    val m = Ressoa.material
    Row(Modifier.fillMaxWidth().height(52.dp).padding(start = 20.dp, end = 8.dp), verticalAlignment = Alignment.CenterVertically) {
        // A areia desvia do nome e dos botões até a borda de cima, para nada passar por baixo deles.
        Text("Ressoa", Modifier.stageClear(LocalStage.current, StageEdge.TOP, StageEdge.START), style = RessoaType.wordmark, color = m.grain)
        Spacer(Modifier.weight(1f))
        Row(Modifier.stageClear(LocalStage.current, StageEdge.TOP, StageEdge.END)) {
            TopButton(RessoaIcons.Speaker, stringResource(R.string.open_speaker)) {}
            TopButton(RessoaIcons.Kids, stringResource(R.string.open_kids)) {}
            TopButton(RessoaIcons.Settings, stringResource(R.string.open_settings)) { onOpen(SettingsKey) }
        }
    }
}

@Composable
private fun TopButton(icon: ImageVector, description: String, onClick: () -> Unit) {
    IconButton(onClick) { Icon(icon, description, Modifier.size(26.dp), tint = Ressoa.material.grain) }
}

/** Só o palco. Toque duplo ou o gesto de voltar devolve os controles. */
@Composable
private fun FullStage(onExit: () -> Unit) {
    val exit = stringResource(R.string.full_exit)
    BackHandler(onBack = onExit)
    Box(
        Modifier
            .fillMaxSize()
            .stageFocus(LocalStage.current)
            .semantics { contentDescription = exit }
            .stageTouch()
            .pointerInput(Unit) { detectTapGestures(onDoubleTap = { onExit() }) },
    )
}

@Composable
private fun FullScreenBars(full: Boolean) {
    val view = LocalView.current
    DisposableEffect(full) {
        val window = (view.context as? Activity)?.window
        if (window == null || !full) return@DisposableEffect onDispose {}
        val bars = WindowCompat.getInsetsController(window, view)
        bars.systemBarsBehavior = WindowInsetsControllerCompat.BEHAVIOR_SHOW_TRANSIENT_BARS_BY_SWIPE
        bars.hide(WindowInsetsCompat.Type.systemBars())
        onDispose { bars.show(WindowInsetsCompat.Type.systemBars()) }
    }
}
