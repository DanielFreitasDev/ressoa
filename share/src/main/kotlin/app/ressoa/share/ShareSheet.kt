package app.ressoa.share

import android.Manifest
import android.content.Context
import android.text.format.Formatter
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.result.contract.ActivityResultContracts
import androidx.annotation.StringRes
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.BoxWithConstraints
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.asPaddingValues
import androidx.compose.foundation.layout.displayCutout
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.heightIn
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.systemBars
import androidx.compose.foundation.layout.union
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.CompositionLocalProvider
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.drawBehind
import androidx.compose.ui.geometry.Offset
import androidx.compose.ui.graphics.StrokeCap
import androidx.compose.ui.layout.Layout
import androidx.compose.ui.layout.onSizeChanged
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.platform.LocalDensity
import androidx.compose.ui.platform.LocalResources
import androidx.compose.ui.platform.LocalWindowInfo
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.LiveRegionMode
import androidx.compose.ui.semantics.ProgressBarRangeInfo
import androidx.compose.ui.semantics.clearAndSetSemantics
import androidx.compose.ui.semantics.heading
import androidx.compose.ui.semantics.liveRegion
import androidx.compose.ui.semantics.progressBarRangeInfo
import androidx.compose.ui.semantics.semantics
import androidx.compose.ui.text.rememberTextMeasurer
import androidx.compose.ui.unit.Constraints
import androidx.compose.ui.unit.Density
import androidx.compose.ui.text.TextStyle
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.withResumed
import app.ressoa.data.RessoaFileError
import app.ressoa.design.Contour
import app.ressoa.design.KeyGroup
import app.ressoa.design.Outline
import app.ressoa.design.PlateKey
import app.ressoa.design.PlateSheet
import app.ressoa.design.Ressoa
import app.ressoa.design.RessoaIcons
import app.ressoa.design.RessoaType
import app.ressoa.design.StripCell
import app.ressoa.design.choiceRow
import app.ressoa.design.engravedLine
import app.ressoa.design.plateScroll
import app.ressoa.playback.Changes
import app.ressoa.theory.Song
import app.ressoa.visual.StarMap
import kotlin.math.roundToInt

/** A escolha do formato e do destino de [song]. Nula, a folha está fechada. */
@Composable
fun ShareSheet(state: ShareState, song: Song?, onDismiss: () -> Unit, modifier: Modifier = Modifier) {
    // Ao fechar, a música some antes de a gaveta terminar de descer.
    var last by remember { mutableStateOf(song) }
    if (song != null) last = song
    val shown = last ?: return
    LaunchedEffect(song == null) { if (song == null) state.close(shown) }
    // No celular deitado a gaveta é baixa: a melodia só aparece quando é ela que mostra o andamento.
    val window = LocalWindowInfo.current.containerDpSize
    val short = window.height < 560.dp
    val lying = short && window.width >= 560.dp
    PlateSheet(
        song != null, shown.title, onDismiss,
        modifier.windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout).only(TOP_AND_SIDES)),
        share = 0.72f,
    ) {
        val job = state.of(shown)
        Offer(state, job, song != null)
        AfterPermission(state, shown)
        LaunchedEffect(shown) { state.arrange(shown) }
        val shapes = remember(shown) { SongShapes(shown) }
        val stars = state.starsOf(shown)
        val density = LocalDensity.current
        // A altura das escolhas. O preparo guarda a mesma: mais baixa, a gaveta deixava à vista meio título da tela que está atrás.
        var tall by remember(window) { mutableStateOf(CHOICES) }
        val foot = @Composable {
            Spacer(Modifier.height(if (lying) 8.dp else 12.dp))
            Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
        }
        if (job?.active == true) {
            val room = Modifier.heightIn(min = tall).plateScroll().padding(horizontal = 20.dp)
            Preparing(state, shown, job, if (short) 66.dp else 120.dp, room, foot)
        } else {
            val room = Modifier.onSizeChanged { tall = with(density) { it.height.toDp() } }
            Column(room.plateScroll().padding(horizontal = 20.dp)) {
                if (state.format == ShareFormat.PICTURE) {
                    val height = if (lying) lyingPortrait(window.height, state.changes == Changes()) else if (short) 84.dp else 112.dp
                    Portraits(stars, state.portrait ?: Ressoa.material.stage, height, beside = lying) { state.portrait = it }
                } else if (!short) {
                    Melody(shown, null, Modifier.height(64.dp))
                }
                Formats(state, shapes, stars, lying)
                // Uma batida sem melodia nenhuma não tem o que desenhar no céu.
                LaunchedEffect(stars) { if (stars.isBare && state.format == ShareFormat.PICTURE) state.format = ShareFormat.AUDIO }
                Actions(state, shown, job, short, lying)
                foot()
            }
        }
    }
}

/** Quanto as escolhas ocupam em um celular em pé, para a gaveta que já abre com um arquivo sendo feito. */
private val CHOICES = 376.dp

private val TOP_AND_SIDES = WindowInsetsSides.Top + WindowInsetsSides.Horizontal

/** Deitado, o retrato fica com a altura que sobra das escolhas e das teclas: são elas que não podem sair da vista. */
@Composable
private fun lyingPortrait(window: Dp, plain: Boolean): Dp {
    val bars = WindowInsets.systemBars.asPaddingValues()
    val left = window - bars.calculateTopPadding() - bars.calculateBottomPadding() - if (plain) 276.dp else 320.dp
    return left.coerceIn(52.dp, 108.dp)
}

/** Abre a lista de aplicativos ou a do papel de parede assim que o arquivo fica pronto; com o app fora da tela, espera a pessoa voltar. */
@Composable
private fun Offer(state: ShareState, job: ShareJob?, open: Boolean) {
    val context = LocalContext.current
    val lifecycle = LocalLifecycleOwner.current.lifecycle
    val phase = job?.phase
    LaunchedEffect(job, phase, open) {
        if (open && job != null && phase is Phase.Ready && job.leaves && !job.offered) {
            lifecycle.withResumed { send(context, state, job) }
        }
    }
}

private fun send(context: Context, state: ShareState, job: ShareJob) {
    val ready = job.phase as? Phase.Ready ?: return
    job.offered = true
    val delivery = state.delivery
    val send = job.goal == Goal.Send
    context.startActivity(if (send) delivery.sendIntent(ready.uri, job.format, job.song.title) else delivery.wallpaperIntent(ready.uri))
}

/** Na volta da tela de permissão, o toque pedido segue sozinho. */
@Composable
private fun AfterPermission(state: ShareState, song: Song) = LifecycleResumeEffect(song) {
    state.asking?.let { if (state.delivery.canSetRingtone) state.start(song, ShareFormat.WAV, Goal.Ringtone(it, use = true)) }
    onPauseOrDispose {}
}

/** O arquivo sendo feito. A melodia toma também o lugar da escolha, que já passou, e nunca fica com menos de [least]. */
@Composable
private fun Preparing(state: ShareState, song: Song, job: ShareJob, least: Dp, modifier: Modifier, foot: @Composable () -> Unit) = Layout({
    Melody(song, job)
    Column {
        Working(state, job)
        foot()
    }
}, modifier) { (melody, words), room ->
    val below = words.measure(room.copy(minHeight = 0))
    val height = maxOf(least.roundToPx(), room.minHeight - below.height)
    val above = melody.measure(Constraints.fixed(room.maxWidth, height))
    layout(room.maxWidth, height + below.height) {
        above.place(0, 0)
        below.place(0, height)
    }
}

/** A melodia, que se acende nota a nota enquanto o arquivo é feito. */
@Composable
private fun Melody(song: Song, job: ShareJob?, modifier: Modifier = Modifier) {
    val outline = remember(song) { Outline.of(song, bars = 16) }
    Contour(outline, modifier.fillMaxWidth().padding(vertical = 6.dp).clearAndSetSemantics {}, lit = {
        if (job?.phase == Phase.Working) job.progress else 0f
    })
}

@Composable
private fun Formats(
    state: ShareState, shapes: SongShapes, stars: StarMap?, lying: Boolean,
) = BoxWithConstraints(Modifier.padding(top = if (lying) 2.dp else 6.dp)) {
    val formats = if (stars.isBare) ShareFormat.entries - ShareFormat.PICTURE else ShareFormat.entries
    val each = maxWidth / formats.size
    val labels = formats.map { stringResource(it.label) }
    val density = LocalDensity.current
    val measurer = rememberTextMeasurer()
    // A letra grande só cresce até o nome mais comprido caber: com um corpo em cada nome, os desenhos sairiam do prumo.
    val scale = remember(labels, each, density) {
        val widest = labels.maxOf { measurer.measure(it, RessoaType.tiny, maxLines = 1, density = Density(density.density)).size.width }
        minOf(density.fontScale, with(density) { (each - 11.dp).toPx() } / widest)
    }
    CompositionLocalProvider(LocalDensity provides Density(density.density, scale)) {
        Row(Modifier.choiceRow()) {
            formats.forEachIndexed { i, format ->
                val on = state.format == format
                StripCell(
                    labels[i], on,
                    onClick = {
                        state.format = format
                        state.asking = null
                    },
                    Modifier.weight(1f).heightIn(min = if (lying) 62.dp else 76.dp).mark(on), width = each,
                ) { FormatDrawing(format, shapes, stars, on, if (lying) Modifier.size(38.dp, 34.dp) else Modifier.size(44.dp, 40.dp)) }
            }
        }
    }
}

/** O risco da escolha, como nas abas: a cor do desenho não pode ser a única pista. */
@Composable
private fun Modifier.mark(on: Boolean): Modifier {
    val ink = Ressoa.material.grain
    return drawBehind {
        if (on) drawLine(ink, Offset(size.width * 0.3f, size.height), Offset(size.width * 0.7f, size.height), 3.dp.toPx(), StrokeCap.Round)
    }
}

@Composable
private fun Actions(state: ShareState, song: Song, job: ShareJob?, short: Boolean, lying: Boolean) {
    val context = LocalContext.current
    val clips = state.clips(song, state.format)
    // Com letra grande, texto e teclas não cabem lado a lado, e a gaveta rola.
    val tight = lying && LocalDensity.current.fontScale <= 1.4f
    when {
        state.asking != null -> Permission(state, song)
        else -> {
            val cuts = state.format == ShareFormat.VIDEO && remember(song) { canClip(song) }
            if (cuts && tight) {
                Row(Modifier.padding(top = 6.dp), Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
                    Lengths(state, Modifier.weight(1.3f))
                    About(state, song, job, clips, Modifier.weight(1f), RessoaType.detailCuts[1])
                }
                Unlike(state, Modifier.padding(top = 3.dp), RessoaType.detailCuts[0])
                Spacer(Modifier.height(6.dp))
            } else {
                if (cuts) Lengths(state, Modifier.fillMaxWidth().padding(top = 12.dp))
                Column(
                    Modifier.fillMaxWidth().padding(vertical = if (short) 8.dp else 12.dp), Arrangement.spacedBy(lineGap()),
                ) {
                    About(state, song, job, clips)
                    Unlike(state)
                }
            }
            val done = job?.takeIf {
                it.phase is Phase.Ready && it.format == state.format && it.clip == clips && it.song == song &&
                    it.theme == state.theme(state.format)
            }
            val least = if (tight) 48.dp else 52.dp
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val key = Modifier.weight(1f).heightIn(min = least)
                PlateKey(stringResource(R.string.send), {
                    if (done?.goal == Goal.Send) send(context, state, done) else state.start(song, state.format, Goal.Send)
                }, key, icon = RessoaIcons.Share)
                val kept = done?.goal == Goal.Keep
                PlateKey(
                    stringResource(if (kept) R.string.keep_done else R.string.keep), { state.start(song, state.format, Goal.Keep) }, key,
                    icon = if (kept) RessoaIcons.Check else RessoaIcons.Save,
                )
                if (state.format == ShareFormat.PICTURE && tight) Wallpaper(state, song, Modifier.weight(1.6f).heightIn(min = least), true)
            }
            if (state.format != ShareFormat.PICTURE) {
                Ringtones(short, tight) { state.ringtone(song, it) }
            } else if (!tight) {
                Wallpaper(state, song, Modifier.fillMaxWidth().padding(top = 10.dp).heightIn(min = least), false)
            }
        }
    }
}

/** Uma imagem não vira toque: no lugar dele fica o uso que ela tem no celular. Em [brief], a tecla divide a fileira com outras. */
@Composable
private fun Wallpaper(state: ShareState, song: Song, modifier: Modifier, brief: Boolean) {
    val whole = stringResource(R.string.wallpaper)
    val label = if (brief) stringResource(R.string.wallpaper_brief) else whole
    PlateKey(label, { state.start(song, state.format, Goal.Wallpaper) }, modifier, whole)
}

/** Quanto da música vai no vídeo. */
@Composable
private fun Lengths(state: ShareState, modifier: Modifier) = Row(
    modifier.choiceRow(), horizontalArrangement = Arrangement.spacedBy(8.dp),
) {
    val key = Modifier.weight(1f).heightIn(min = 48.dp)
    PlateKey(stringResource(R.string.clip_short), { state.clip = true }, key, selected = state.clip)
    PlateKey(stringResource(R.string.clip_whole), { state.clip = false }, key, selected = !state.clip)
}

/** Entre um texto e o que o completa. Acompanha a letra: em letra grande, um espaço fixo cola os dois. */
@Composable
private fun lineGap(): Dp = with(LocalDensity.current) { 4.sp.toDp() }

/** O que o formato é ou, depois de um pedido, o que aconteceu com ele. */
@Composable
private fun About(
    state: ShareState, song: Song, job: ShareJob?, clips: Boolean, modifier: Modifier = Modifier,
    style: TextStyle = RessoaType.material.bodyMedium,
) {
    val m = Ressoa.material
    val format = state.format
    val failed = job?.phase as? Phase.Failed
    val news = job?.news(LocalResources.current)
    val about = stringResource(format.about)
    val size = format.size(remember(song, clips) { if (clips) Excerpt.best(song).seconds(song) else song.seconds })
    val measured = size?.let { Formatter.formatShortFileSize(LocalContext.current, it) }
    val text = news ?: if (measured == null) about else stringResource(R.string.about_size, about, measured)
    Text(
        text, modifier.semantics { if (news != null) liveRegion = LiveRegionMode.Polite },
        style = style, color = if (failed != null) m.warning else if (news != null) m.grain else m.resting,
    )
}

/** O que vai diferente da música original. */
@Composable
private fun Unlike(state: ShareState, modifier: Modifier = Modifier, style: TextStyle = RessoaType.material.bodyMedium) {
    val line = state.changes.line(LocalResources.current) ?: return
    Text(line, modifier, style = style, color = Ressoa.material.grain)
}

@Composable
private fun Ringtones(short: Boolean, tight: Boolean, onPick: (RingtoneKind) -> Unit) {
    val m = Ressoa.material
    val title = @Composable { modifier: Modifier ->
        Text(
            stringResource(R.string.ringtone_title), modifier.semantics { heading() }, style = RessoaType.material.titleSmall,
            color = m.resting,
        )
    }
    val keys = @Composable { modifier: Modifier ->
        for (kind in RingtoneKind.entries) PlateKey(stringResource(kind.label), { onPick(kind) }, modifier)
    }
    if (tight) {
        // Na gaveta baixa, o título ao lado das teclas deixa tudo à vista.
        KeyGroup(R.string.ringtone_call, R.string.ringtone_notification, R.string.ringtone_alarm) {
            Row(
                Modifier.fillMaxWidth().padding(top = 6.dp).drawBehind { engravedLine(m, 0f) }.padding(top = 8.dp),
                Arrangement.spacedBy(8.dp), Alignment.CenterVertically,
            ) {
                title(Modifier.width(76.dp * LocalDensity.current.fontScale))
                keys(Modifier.weight(1f).heightIn(min = 48.dp))
            }
        }
        return
    }
    title(
        Modifier.fillMaxWidth().padding(top = if (short) 12.dp else 18.dp).drawBehind { engravedLine(m, 0f) }
            .padding(top = if (short) 8.dp else 12.dp, bottom = 8.dp),
    )
    // Três palavras compridas não cabem lado a lado em letra grande, e encolher uma delas é tirar o que a pessoa pediu.
    if (LocalDensity.current.fontScale > 1.4f) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) { keys(Modifier.fillMaxWidth().heightIn(min = 52.dp)) }
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) { keys(Modifier.weight(1f).heightIn(min = 48.dp)) }
    }
}

@Composable
private fun Permission(state: ShareState, song: Song) {
    val context = LocalContext.current
    Text(
        stringResource(R.string.ringtone_ask),
        Modifier.fillMaxWidth().padding(vertical = 12.dp).semantics { liveRegion = LiveRegionMode.Polite },
        style = RessoaType.material.bodyLarge, color = Ressoa.material.grain,
    )
    Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
        val key = Modifier.weight(1f).heightIn(min = 52.dp)
        PlateKey(stringResource(R.string.ringtone_settings), { context.startActivity(state.delivery.permissionScreen()) }, key)
        PlateKey(stringResource(R.string.ringtone_list), {
            state.asking?.let { state.start(song, ShareFormat.WAV, Goal.Ringtone(it, use = false)) }
        }, key)
    }
}

@Composable
private fun Working(state: ShareState, job: ShareJob) {
    val m = Ressoa.material
    val waiting = job.phase == Phase.Waiting
    val percent = (job.progress * 100).roundToInt()
    Row(
        Modifier.fillMaxWidth().padding(top = 12.dp).semantics(mergeDescendants = true) {
            progressBarRangeInfo = if (waiting) ProgressBarRangeInfo.Indeterminate else ProgressBarRangeInfo(job.progress, 0f..1f)
        },
        verticalAlignment = Alignment.CenterVertically,
    ) {
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(lineGap())) {
            val doing = when {
                job.goal is Goal.Ringtone -> R.string.working_ringtone
                job.format == ShareFormat.VIDEO -> R.string.working_video
                else -> R.string.working
            }
            Text(stringResource(if (waiting) R.string.waiting else doing), style = RessoaType.material.titleMedium, color = m.grain)
            Text(stringResource(R.string.working_leave), style = RessoaType.material.bodyMedium, color = m.resting)
        }
        if (!waiting) Text("$percent%", style = RessoaType.material.headlineMedium, color = m.grain)
    }
    val wide = Modifier.fillMaxWidth().padding(top = 16.dp).heightIn(min = 52.dp)
    PlateKey(stringResource(R.string.export_cancel), { state.cancel(job) }, wide)
    if (job.slow && state.alerts.unasked) AskAlerts(state.alerts)
}

/** Oferece o aviso do Android na primeira vez em que há o que esperar. Quem não quiser ignora: o arquivo sai do mesmo jeito. */
@Composable
private fun AskAlerts(alerts: Alerts) {
    val m = Ressoa.material
    val ask = rememberLauncherForActivityResult(ActivityResultContracts.RequestPermission()) { alerts.answer() }
    val onAsk = { ask.launch(Manifest.permission.POST_NOTIFICATIONS) }
    val frame = Modifier.fillMaxWidth().padding(top = 16.dp).drawBehind { engravedLine(m, 0f) }.padding(top = 12.dp)
    val question = @Composable { modifier: Modifier ->
        Text(stringResource(R.string.alerts_ask), modifier, style = RessoaType.material.bodyMedium, color = m.grain)
    }
    val key = Modifier.heightIn(min = 48.dp)
    if (LocalDensity.current.fontScale > 1.4f) {
        Column(frame, verticalArrangement = Arrangement.spacedBy(8.dp)) {
            question(Modifier)
            PlateKey(stringResource(R.string.alerts_allow), onAsk, key.fillMaxWidth())
        }
    } else {
        Row(frame, Arrangement.spacedBy(12.dp), Alignment.CenterVertically) {
            question(Modifier.weight(1f))
            PlateKey(stringResource(R.string.alerts_allow), onAsk, key)
        }
    }
}

/** O fim de um arquivo aberto de fora: a música guardada segue para [onSong]; o que não abriu diz por quê. */
@Composable
fun ArrivalSheet(state: ShareState, onSong: (songId: String) -> Unit, modifier: Modifier = Modifier) {
    val arrival = state.arrival
    LaunchedEffect(arrival) {
        if (arrival !is Arrival.Opened) return@LaunchedEffect
        state.announced()
        onSong(arrival.songId)
    }
    var last by remember { mutableStateOf<Arrival.Refused?>(null) }
    if (arrival is Arrival.Refused) last = arrival
    val refused = last ?: return
    PlateSheet(
        arrival is Arrival.Refused, stringResource(R.string.refused_title), state::announced,
        modifier.windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout).only(TOP_AND_SIDES)),
    ) {
        Text(
            stringResource(refused.error.reason), Modifier.fillMaxWidth().padding(start = 20.dp, end = 20.dp, top = 4.dp, bottom = 24.dp),
            style = RessoaType.material.bodyLarge, color = Ressoa.material.grain,
        )
        Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
    }
}

private val ShareFormat.label: Int
    @StringRes get() = when (this) {
        ShareFormat.AUDIO -> R.string.format_audio
        ShareFormat.VIDEO -> R.string.format_video
        ShareFormat.PICTURE -> R.string.format_picture
        ShareFormat.WAV -> R.string.format_wav
        ShareFormat.MIDI -> R.string.format_midi
        ShareFormat.RESSOA -> R.string.format_ressoa
    }

private val ShareFormat.about: Int
    @StringRes get() = when (this) {
        ShareFormat.AUDIO -> R.string.about_audio
        ShareFormat.VIDEO -> R.string.about_video
        ShareFormat.PICTURE -> R.string.about_picture
        ShareFormat.WAV -> R.string.about_wav
        ShareFormat.MIDI -> R.string.about_midi
        ShareFormat.RESSOA -> R.string.about_ressoa
    }

private val RingtoneKind.label: Int
    @StringRes get() = when (this) {
        RingtoneKind.CALL -> R.string.ringtone_call
        RingtoneKind.NOTIFICATION -> R.string.ringtone_notification
        RingtoneKind.ALARM -> R.string.ringtone_alarm
    }

private val RessoaFileError?.reason: Int
    @StringRes get() = when (this) {
        null -> R.string.refused_read
        RessoaFileError.NOT_RESSOA -> R.string.refused_not_ressoa
        RessoaFileError.DAMAGED -> R.string.refused_damaged
        RessoaFileError.NEWER_VERSION -> R.string.refused_newer
        RessoaFileError.TOO_LARGE, RessoaFileError.OUT_OF_LIMITS -> R.string.refused_limits
    }
