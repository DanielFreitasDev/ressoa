package app.ressoa

import android.animation.ValueAnimator
import android.app.Activity
import android.content.Intent
import android.net.Uri
import androidx.activity.compose.BackHandler
import androidx.compose.animation.AnimatedVisibility
import androidx.compose.animation.core.animateFloatAsState
import androidx.compose.animation.core.tween
import androidx.compose.animation.expandVertically
import androidx.compose.animation.fadeIn
import androidx.compose.animation.fadeOut
import androidx.compose.animation.shrinkVertically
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
import androidx.compose.foundation.layout.widthIn
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.input.pointer.pointerInput
import androidx.compose.ui.layout.layout
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalView
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.contentDescription
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.dp
import androidx.compose.ui.zIndex
import androidx.core.view.WindowCompat
import androidx.core.view.WindowInsetsCompat
import androidx.core.view.WindowInsetsControllerCompat
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import app.ressoa.data.AppArea
import app.ressoa.data.Settings
import app.ressoa.data.UserTimbre
import app.ressoa.design.AreaBar
import app.ressoa.design.AreaTab
import app.ressoa.design.LocalSheetHeader
import app.ressoa.design.Ressoa
import app.ressoa.design.RessoaIcons
import app.ressoa.design.RessoaTheme
import app.ressoa.design.RessoaType
import app.ressoa.design.ShellSizes
import app.ressoa.design.ThemeChoice
import app.ressoa.design.isWide
import app.ressoa.design.stageTouch
import app.ressoa.engine.toys.ToyGroup
import app.ressoa.feature.create.CreateMini
import app.ressoa.feature.create.CreateScreen
import app.ressoa.feature.editor.EditorScreen
import app.ressoa.feature.factory.FactoryScreen
import app.ressoa.feature.factory.rememberToNote
import app.ressoa.feature.frequency.FrequencyScreen
import app.ressoa.feature.frequency.rememberFrequencyGlow
import app.ressoa.feature.notes.NotesScreen
import app.ressoa.feature.notes.NotesTab
import app.ressoa.feature.notes.rememberNotesGlow
import app.ressoa.feature.play.PlayScreen
import app.ressoa.feature.settings.CreditsScreen
import app.ressoa.feature.settings.SettingsLinks
import app.ressoa.feature.settings.SettingsScreen
import app.ressoa.feature.songs.MiniPlayer
import app.ressoa.feature.songs.SongsScreen
import app.ressoa.feature.songs.rememberSongGlow
import app.ressoa.feature.speaker.SpeakerScreen
import app.ressoa.playback.Changes
import app.ressoa.playback.Heard
import app.ressoa.playback.heard
import app.ressoa.share.ArrivalSheet
import app.ressoa.share.RingtoneKind
import app.ressoa.share.ShareSheet
import app.ressoa.songs.ToneKind
import app.ressoa.sound.ui.rememberDeckGlow
import app.ressoa.theory.Song
import app.ressoa.visual.EffectId
import app.ressoa.visual.StillSound
import app.ressoa.visual.android.LocalStage
import app.ressoa.visual.android.Stage
import app.ressoa.visual.android.StageEdge
import app.ressoa.visual.android.stageClear
import app.ressoa.visual.android.stageFocus
import kotlinx.coroutines.delay
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable

@Serializable data object FrequencyKey : NavKey
@Serializable data object NotesKey : NavKey
@Serializable data object CreateKey : NavKey
@Serializable data object SongsKey : NavKey

/** Telas que se abrem por cima das áreas, sem o alto e a barra de baixo. */
@Serializable data object SettingsKey : NavKey
@Serializable data object CreditsKey : NavKey
@Serializable data object SpeakerKey : NavKey
@Serializable data class EditorKey(val songId: String) : NavKey
@Serializable data class FactoryKey(val timbreId: String? = null) : NavKey

/** A área da criança: tela cheia, sem nada do resto do app. */
@Serializable data object PlayKey : NavKey

private val areas = listOf<NavKey>(FrequencyKey, NotesKey, CreateKey, SongsKey)
private val appAreas = listOf(AppArea.FREQUENCY, AppArea.NOTES, AppArea.CREATE, AppArea.SONGS)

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

/** "Remover animações", nas opções de acessibilidade do Android. Lida de novo a cada volta ao app, que é quando pode ter mudado. */
@Composable
private fun androidReducesMotion(): Boolean {
    var still by remember { mutableStateOf(!ValueAnimator.areAnimatorsEnabled()) }
    LifecycleResumeEffect(Unit) {
        still = !ValueAnimator.areAnimatorsEnabled()
        onPauseOrDispose {}
    }
    return still
}

@Composable
private fun Shell(container: AppContainer, settings: Settings) {
    val backStack = rememberNavBackStack(FrequencyKey)
    var full by rememberSaveable { mutableStateOf(false) }
    val share = container.share
    val scope = rememberCoroutineScope()
    fun shareLeveled(heard: Heard) {
        scope.launch { share.show(container.leveled(heard)) }
    }
    val shareSong: (Song) -> Unit = { song ->
        val heard = container.songs.deck.heard(song)
        if (heard.changes.silent.isEmpty()) share.show(heard) else shareLeveled(heard)
    }
    val songs = container.songs
    val create = container.create
    val toneGlow = rememberFrequencyGlow(container.frequency)
    val notesGlow = rememberNotesGlow(container.notes)
    val createGlow = rememberDeckGlow(create.deck)
    val songGlow = rememberSongGlow(songs) { container.stage.fileNote }
    val source by container.hub.current.collectAsStateWithLifecycle()
    val songIsOn = songs.owns(source)
    val createIsOn = create.owns(source)
    val here = backStack.last()
    val inArea = here in areas
    // A área à vista ou, com outra tela por cima, a que aparece quando ela sai.
    val shown = backStack.last { it in areas }
    val area = areas.indexOf(shown)
    // A barra acende com a nota do que está soando, seja qual for a área aberta.
    val glow = if (shown == NotesKey) notesGlow else if (songIsOn) songGlow else if (createIsOn) createGlow else toneGlow.color
    val tabs = listOf(
        AreaTab(stringResource(R.string.area_frequency), RessoaIcons.Frequency),
        AreaTab(stringResource(R.string.area_notes), RessoaIcons.Notes),
        AreaTab(stringResource(R.string.area_create), RessoaIcons.Create),
        AreaTab(stringResource(R.string.area_songs), RessoaIcons.Songs),
    )

    fun open(index: Int) {
        val key = areas[index]
        // Tocar na área em que já se está leva ao começo dela. A área é lida agora: para o Compose, `::open` nunca muda.
        if (key == SongsKey && backStack.last() == SongsKey) songs.open = false
        // Frequência é a base: voltar de qualquer área cai nela, e dela sai do app.
        while (backStack.size > 1) backStack.removeAt(backStack.lastIndex)
        if (key != FrequencyKey) backStack.add(key)
    }

    /** Dois toques no mesmo quadro não tiram a base da pilha. */
    fun leave() {
        if (backStack.size > 1) backStack.removeAt(backStack.lastIndex)
    }

    /** Abre por cima do que está à vista. Dois toques seguidos na mesma tecla abrem uma tela só. */
    fun push(key: NavKey) {
        if (backStack.last() != key) backStack.add(key)
    }

    val appArea = appAreas[area]
    val locked = settings.effects[appArea]
    // Enquanto a pessoa desenha a onda, a prancheta toma o lugar do palco: por trás do risco, qualquer efeito atrapalha.
    val plain = shown == SongsKey && !songs.open || shown == FrequencyKey && container.frequency.drawing
    val hidden = !inArea || plain
    // Em meia tela dividida os controles tomam tudo, e o palco só aparece em tela cheia.
    val covered = hidden || container.stage.crowded
    StageDirection(container, appArea, locked, covered)
    var picking by rememberSaveable { mutableStateOf(false) }
    if (hidden) picking = false
    var introducing by rememberSaveable { mutableStateOf(false) }
    // A música que soa em outra tela.
    val songAside = songIsOn && !(shown == SongsKey && songs.open)
    val createAside = createIsOn && shown != CreateKey
    val mini: @Composable (Boolean) -> Unit = { onTop ->
        MiniSlot(songAside, onTop) {
            MiniPlayer(
                songs, songGlow, onTop = onTop,
                onOpen = {
                    open(areas.indexOf(SongsKey))
                    songs.open = true
                },
            )
        }
        MiniSlot(createAside, onTop) { CreateMini(create, createGlow, onOpen = { open(areas.indexOf(CreateKey)) }, onTop = onTop) }
    }
    val top: @Composable (Boolean) -> Unit = { hosts ->
        TopBar(
            container.stage.effect.takeUnless { plain }, onEffect = { picking = true },
            onOpen = { key -> if (key == PlayKey && !settings.kidsIntroSeen) introducing = true else push(key) },
            busy = hosts && (songAside || createAside),
        ) { if (hosts) mini(true) }
    }

    val plate = Ressoa.material.plate
    // Em uma tela de texto a placa cobre o palco inteiro, até atrás das barras do sistema, onde o conteúdo não chega.
    PlateCover(covered)
    FullScreenBars(full)
    AnimatedVisibility(!full, enter = fadeIn(tween(220)), exit = fadeOut(tween(160))) {
        // O teclado do Android fica de fora da conta: ele cobre os controles, e a tela não se espreme ao escrever um nome.
        // Brincar ocupa a tela até as bordas e desvia sozinho do recorte da câmera.
        val bars = WindowInsets.systemBars.union(WindowInsets.displayCutout)
        BoxWithConstraints(Modifier.fillMaxSize().windowInsetsPadding(if (here == PlayKey) WindowInsets() else bars)) {
            val vertical = isWide(maxWidth, maxHeight)
            // Um esqueleto só para os dois lados: com dois, girar o celular recriaria a tela e apagaria o que se digitava.
            val frame: @Composable (Boolean, @Composable (Modifier) -> Unit) -> Unit = { dressed, content ->
                Row(Modifier.fillMaxSize()) {
                    if (dressed && vertical) AreaBar(tabs, area, ::open, glow, vertical = true)
                    Column(Modifier.weight(1f)) {
                        if (dressed) top(vertical)
                        // Por cima da barra: a tela que sai a descobre aos poucos, em vez de ter as palavras dela por cima das suas.
                        content(Modifier.weight(1f).fillMaxWidth().zIndex(1f))
                        if (dressed && !vertical) {
                            mini(false)
                            AreaBar(tabs, area, ::open, glow)
                        }
                    }
                }
            }
            // O alto e a barra ficam parados quando se troca de área. Coberta por outra tela, como no meio do gesto de voltar, a área leva
            // os seus, e nada salta quando ela volta.
            val areaPage: @Composable (@Composable () -> Unit) -> Unit = { content ->
                // O alto do app fica por cima da área, e as gavetas dela podem ir até ele.
                CompositionLocalProvider(LocalSheetHeader provides 0.dp) {
                    Box(Modifier.windowInsetsPadding(bars)) { frame(!inArea) { Box(it) { content() } } }
                }
            }
            val cover = (if (inArea) Modifier.over(constraints, vertical) else Modifier).background(plate)
            val screen: @Composable (Modifier) -> Unit = { modifier ->
                Screens(
                    backStack, ::leave, modifier,
                    entryProvider {
                        entry<FrequencyKey> {
                            areaPage {
                                val toNote = rememberToNote(container.factory) { id ->
                                    // Gravar uma brincadeira leva um instante: quem já saiu daqui não é puxado de volta.
                                    if (backStack.last() == FrequencyKey) {
                                        container.notes.welcome(id)
                                        open(areas.indexOf(NotesKey))
                                    }
                                }
                                FrequencyScreen(
                                    container.frequency, toneGlow, onFullScreen = { full = true },
                                    onToNote = { toNote(container.frequency.tone, container.frequency.toyNote) },
                                )
                            }
                        }
                        entry<NotesKey> {
                            areaPage {
                                NotesScreen(
                                    container.notes, notesGlow, onFullScreen = { full = true },
                                    onToCreate = {
                                        create.play(it)
                                        open(areas.indexOf(CreateKey))
                                    },
                                    onFactory = {
                                        push(FactoryKey(container.notes.current.takeIf { it.startsWith(UserTimbre.ID_PREFIX) }))
                                    },
                                )
                            }
                        }
                        entry<CreateKey> {
                            areaPage {
                                CreateScreen(
                                    create, createGlow, onFullScreen = { full = true }, onEdit = { push(EditorKey(it)) },
                                    onShare = { shareLeveled(create.deck.heard(it)) },
                                )
                            }
                        }
                        entry<SongsKey> {
                            areaPage {
                                SongsScreen(
                                    songs, songGlow, onFullScreen = { full = true }, onShare = shareSong,
                                    onRingtone = { song, kind -> share.ringtone(song, kind.ringtone) },
                                )
                            }
                        }
                        entry<SettingsKey> { SettingsEntry(container, settings, onOpen = ::push, onBack = ::leave, cover) }
                        entry<CreditsKey> { CreditsScreen(::leave, cover) }
                        entry<SpeakerKey> { SpeakerScreen(container.speaker, ::leave, cover) }
                        entry<EditorKey> {
                            EditorScreen(
                                container.editor, it.songId, ::leave, onShare = { song -> shareLeveled(Heard(song, Changes())) }, cover,
                            )
                        }
                        entry<FactoryKey> { FactoryScreen(container.factory, it.timbreId, ::leave, cover) }
                        entry<PlayKey> {
                            PlayScreen(container.play, ::leave, if (inArea) Modifier.over(constraints, vertical, bars) else Modifier)
                        }
                    },
                )
            }
            frame(inArea) { screen(it) }
        }
    }
    if (full) FullStage { full = false }
    EffectSheet(
        picking && !full, appArea, locked, container.stage.effect,
        onLock = { effect ->
            container.change { it.copy(effects = if (effect == null) it.effects - appArea else it.effects + (appArea to effect)) }
        },
        onDismiss = { picking = false },
        refused = container.stage.refused,
    )
    KidsSheet(
        introducing,
        onStart = {
            introducing = false
            container.change { it.copy(kidsIntroSeen = true) }
            push(PlayKey)
        },
        onDismiss = { introducing = false },
    )
    ShareSheet(share, share.open, onDismiss = share::hide)
    ArrivalSheet(share, onSong = { push(EditorKey(it)) })
}

/**
 * O lugar de uma tela que cobre o alto e a barra das áreas, enquanto ela some: os dois já voltaram, e entre eles ela encolheria. [whole] é
 * o espaço com tudo, e [edges], o que falta dele até a borda da janela, para uma tela que vai até lá.
 */
private fun Modifier.over(whole: Constraints, vertical: Boolean, edges: WindowInsets = WindowInsets()) = layout { measurable, between ->
    val left = edges.getLeft(this, layoutDirection)
    val top = edges.getTop(this)
    val width = whole.maxWidth + left + edges.getRight(this, layoutDirection)
    val page = measurable.measure(Constraints.fixed(width, whole.maxHeight + top + edges.getBottom(this)))
    layout(between.maxWidth, between.maxHeight) {
        page.place(-left - if (vertical) ShellSizes.side.roundToPx() else 0, -top - ShellSizes.top.roundToPx())
    }
}

/** Diz ao palco quem deve estar em cena na área aberta e o deixa descansar quando outra tela o cobre. */
@Composable
private fun StageDirection(container: AppContainer, area: AppArea, locked: EffectId?, hidden: Boolean) {
    val stage = container.stage
    val rest = when (area) {
        AppArea.FREQUENCY -> container.frequency.toy?.group.effect
        AppArea.NOTES -> container.notes.tab.effect
        else -> EffectId.PLATE
    }
    LaunchedEffect(stage, area, locked, rest) { stage.choose(locked, rest, area.followsSong) }
    val still = stillSound(container, area)
    LaunchedEffect(stage, still) { stage.update { it.copy(still = still) } }
    LaunchedEffect(stage, hidden) {
        // A tela nova ainda está entrando, e o palco aparece por trás dela.
        if (hidden) delay(400)
        stage.update { it.copy(paused = hidden) }
    }
}

/** O som parado que o palco pode mostrar em cada área. O retrato de uma música que está em outra tela sairia com o nome errado embaixo. */
@Composable
private fun stillSound(container: AppContainer, area: AppArea): StillSound {
    val owner by container.hub.engine.song.owner.collectAsStateWithLifecycle()
    val create = container.create
    val songs = container.songs
    return when {
        !area.followsSong -> StillSound.LAST
        area == AppArea.SONGS && songs.front === songs.files -> StillSound.FILE
        owner === if (area == AppArea.SONGS) songs.deck else create.deck -> StillSound.SONG
        // Com a gaveta aberta, a que se mostra é a parecida que a pessoa ouve.
        area == AppArea.CREATE && create.similar != null && owner === create.preview -> StillSound.SONG
        else -> StillSound.NONE
    }
}

/** O efeito que combina com cada família de brincadeira. Uma onda pura fica na placa. */
private val ToyGroup?.effect: EffectId
    get() = when (this) {
        ToyGroup.RUMBLE -> EffectId.SPEAKER
        ToyGroup.NATURE, ToyGroup.MAGIC -> EffectId.WATER
        ToyGroup.ANIMALS, ToyGroup.HOME, ToyGroup.SILLY -> EffectId.SCOPE
        ToyGroup.SPACE, null -> EffectId.PLATE
    }

/** Cada jeito de tocar mostra melhor uma coisa: harmônicos, intervalos, a onda que o dedo muda e a batida. */
private val NotesTab.effect: EffectId
    get() = when (this) {
        NotesTab.KEYS -> EffectId.STRINGS
        NotesTab.GRID -> EffectId.LISSAJOUS
        NotesTab.THEREMIN -> EffectId.SCOPE
        NotesTab.DRUMS -> EffectId.SHAPES
    }

private val ToneKind.ringtone: RingtoneKind
    get() = when (this) {
        ToneKind.CALL -> RingtoneKind.CALL
        ToneKind.ALARM -> RingtoneKind.ALARM
        ToneKind.ALERT -> RingtoneKind.NOTIFICATION
    }

/** Embaixo, o tocador pequeno abre espaço ao chegar. No alto o espaço dele já existe. */
@Composable
private fun MiniSlot(visible: Boolean, onTop: Boolean, content: @Composable () -> Unit) {
    AnimatedVisibility(
        visible, enter = if (onTop) fadeIn(tween(220)) else expandVertically(tween(220)) + fadeIn(tween(220)),
        exit = if (onTop) fadeOut(tween(120)) else shrinkVertically(tween(180)) + fadeOut(tween(120)),
    ) { content() }
}

@Composable
private fun PlateCover(on: Boolean) {
    val m = Ressoa.material
    val cover = animateFloatAsState(if (on) 1f else 0f, tween(200), label = "placa sobre o palco")
    Spacer(Modifier.fillMaxSize().drawBehind { if (cover.value > 0f) drawRect(m.plate, alpha = cover.value) })
}

@Composable
private fun SettingsEntry(
    container: AppContainer, settings: Settings, onOpen: (NavKey) -> Unit, onBack: () -> Unit, modifier: Modifier,
) {
    val context = LocalContext.current
    val speakers by remember { container.data.speakers.observe() }.collectAsStateWithLifecycle(emptyList())
    val links = SettingsLinks(
        back = onBack, speaker = { onOpen(SpeakerKey) }, credits = { onOpen(CreditsKey) },
        language = {
            context.startActivity(
                Intent(android.provider.Settings.ACTION_APP_LOCALE_SETTINGS, Uri.fromParts("package", context.packageName, null)),
            )
        },
    )
    SettingsScreen(settings, container::change, speakers.size, BuildConfig.VERSION_NAME, links, modifier)
}

/**
 * Sem [effect] a área não mostra o palco agora, e o botão do efeito não aparece. No meio cabe o tocador pequeno ([middle]); com ele à
 * vista ([busy]), a faixa inteira fica limpa de areia, e em uma janela estreita o nome do app dá lugar ao da música.
 */
@Composable
private fun TopBar(
    effect: EffectId?, onEffect: () -> Unit, onOpen: (NavKey) -> Unit, busy: Boolean, middle: @Composable () -> Unit,
) = BoxWithConstraints {
    val stage = LocalStage.current
    val named = !busy || maxWidth >= 640.dp
    Row(
        Modifier
            .then(if (busy) Modifier.stageClear(stage, StageEdge.TOP, StageEdge.START, StageEdge.END) else Modifier)
            .fillMaxWidth()
            .height(ShellSizes.top)
            .padding(start = 20.dp, end = 8.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        // A areia desvia do nome e dos botões até a borda de cima, para nada passar por baixo deles.
        if (named) Text(
            "Ressoa", Modifier.stageClear(stage, StageEdge.TOP, StageEdge.START), Ressoa.material.grain, style = RessoaType.wordmark,
        )
        Box(Modifier.weight(1f).padding(start = if (named) 16.dp else 0.dp, end = 16.dp), Alignment.CenterStart) {
            Box(Modifier.widthIn(max = 460.dp)) { middle() }
        }
        Row(Modifier.stageClear(stage, StageEdge.TOP, StageEdge.END)) {
            if (effect != null) EffectButton(effect, onEffect)
            TopButton(RessoaIcons.Speaker, stringResource(R.string.open_speaker)) { onOpen(SpeakerKey) }
            TopButton(RessoaIcons.Kids, stringResource(R.string.open_kids)) { onOpen(PlayKey) }
            TopButton(RessoaIcons.Settings, stringResource(R.string.open_settings)) { onOpen(SettingsKey) }
        }
    }
}

@Composable
private fun TopButton(icon: ImageVector, description: String, onClick: () -> Unit) {
    IconButton(onClick) { Icon(icon, description, Modifier.size(26.dp), tint = Ressoa.material.grain) }
}

/** O desenho do botão é o do efeito em cena, e muda com ele. */
@Composable
private fun EffectButton(effect: EffectId, onClick: () -> Unit) {
    val description = stringResource(R.string.effect_button, effect.name(Ressoa.english))
    IconButton(onClick, Modifier.semantics { contentDescription = description }) {
        EffectGlyph(effect, Ressoa.material.grain, Modifier.size(24.dp))
    }
}

/** Só o palco. Toque duplo ou o gesto de voltar devolve os controles. */
@Composable
private fun FullStage(onExit: () -> Unit) {
    val exit = stringResource(R.string.full_exit)
    BackHandler(onBack = onExit)
    Box(
        Modifier
            .fillMaxSize()
            .stageFocus(LocalStage.current, bare = true)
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
