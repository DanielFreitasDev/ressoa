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
import androidx.compose.foundation.layout.windowInsetsBottomHeight
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.selection.selectableGroup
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
import androidx.compose.ui.unit.Density
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import androidx.lifecycle.compose.LifecycleResumeEffect
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.withResumed
import app.ressoa.data.RessoaFileError
import app.ressoa.design.Contour
import app.ressoa.design.Outline
import app.ressoa.design.PlateKey
import app.ressoa.design.PlateSheet
import app.ressoa.design.Ressoa
import app.ressoa.design.RessoaIcons
import app.ressoa.design.RessoaType
import app.ressoa.design.StripCell
import app.ressoa.design.engravedLine
import app.ressoa.design.plateScroll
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
    val short = LocalWindowInfo.current.containerDpSize.height < 560.dp
    PlateSheet(
        song != null, shown.title, onDismiss,
        modifier.windowInsetsPadding(WindowInsets.systemBars.union(WindowInsets.displayCutout).only(TOP_AND_SIDES)),
        share = 0.72f,
    ) {
        val job = state.of(shown)
        Offer(state, job, song != null)
        AfterPermission(state, shown)
        Column(Modifier.plateScroll().padding(horizontal = 20.dp)) {
            val shapes = remember(shown) { SongShapes(shown) }
            val stars = state.starsOf(shown)
            LaunchedEffect(shown) { state.arrange(shown) }
            val working = job?.active == true
            if (state.format == ShareFormat.PICTURE && !working) {
                Portraits(stars, state.portrait ?: Ressoa.material.stage, if (short) 84.dp else 112.dp) { state.portrait = it }
            } else if (working || !short) {
                Melody(shown, job, if (!working) 64.dp else if (short) 66.dp else 154.dp)
            }
            if (!working) Formats(state, shapes, stars)
            // Uma batida sem melodia nenhuma não tem o que desenhar no céu.
            LaunchedEffect(stars) { if (stars.isBare && state.format == ShareFormat.PICTURE) state.format = ShareFormat.AUDIO }
            Actions(state, shown, job, short)
            Spacer(Modifier.height(12.dp))
            Spacer(Modifier.windowInsetsBottomHeight(WindowInsets.navigationBars))
        }
    }
}

private val TOP_AND_SIDES = WindowInsetsSides.Top + WindowInsetsSides.Horizontal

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

/** A melodia, que se acende nota a nota enquanto o arquivo é feito. Nessa hora ela toma também o lugar da escolha, que já passou. */
@Composable
private fun Melody(song: Song, job: ShareJob?, height: Dp) {
    val outline = remember(song) { Outline.of(song, bars = 16) }
    Contour(outline, Modifier.fillMaxWidth().height(height).padding(vertical = 6.dp).clearAndSetSemantics {}, lit = {
        if (job?.phase == Phase.Working) job.progress else 0f
    })
}

@Composable
private fun Formats(state: ShareState, shapes: SongShapes, stars: StarMap?) = BoxWithConstraints(Modifier.padding(top = 6.dp)) {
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
        Row(Modifier.selectableGroup()) {
            formats.forEachIndexed { i, format ->
                val on = state.format == format
                StripCell(
                    labels[i], on,
                    onClick = {
                        state.format = format
                        state.asking = null
                    },
                    Modifier.weight(1f).heightIn(min = 76.dp).mark(on), width = each,
                ) { FormatDrawing(format, shapes, stars, on, Modifier.size(44.dp, 40.dp)) }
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
private fun Actions(state: ShareState, song: Song, job: ShareJob?, short: Boolean) {
    val context = LocalContext.current
    val clips = state.clips(song, state.format)
    when {
        job?.active == true -> Working(state, job)
        state.asking != null -> Permission(state, song)
        else -> {
            if (state.format == ShareFormat.VIDEO && remember(song) { canClip(song) }) Lengths(state)
            Notice(state, song, job, clips, if (short) 8.dp else 12.dp)
            Row(horizontalArrangement = Arrangement.spacedBy(10.dp)) {
                val key = Modifier.weight(1f).heightIn(min = 52.dp)
                PlateKey(stringResource(R.string.send), {
                    val ready = job?.takeIf {
                        it.goal == Goal.Send && it.phase is Phase.Ready && it.format == state.format && it.clip == clips &&
                            it.song == song &&
                            it.theme == state.theme(state.format)
                    }
                    if (ready != null) send(context, state, ready) else state.start(song, state.format, Goal.Send)
                }, key, icon = RessoaIcons.Share)
                PlateKey(stringResource(R.string.keep), { state.start(song, state.format, Goal.Keep) }, key, icon = RessoaIcons.Save)
            }
            if (state.format == ShareFormat.PICTURE) {
                // Uma imagem não vira toque: no lugar dele fica o uso que ela tem no celular.
                PlateKey(
                    stringResource(R.string.wallpaper), { state.start(song, state.format, Goal.Wallpaper) },
                    Modifier.fillMaxWidth().padding(top = 10.dp).heightIn(min = 52.dp),
                )
            } else {
                Ringtones(short) { state.ringtone(song, it) }
            }
        }
    }
}

/** Quanto da música vai no vídeo. */
@Composable
private fun Lengths(state: ShareState) = Row(
    Modifier.fillMaxWidth().padding(top = 12.dp).selectableGroup(), horizontalArrangement = Arrangement.spacedBy(8.dp),
) {
    val key = Modifier.weight(1f).heightIn(min = 48.dp)
    PlateKey(stringResource(R.string.clip_short), { state.clip = true }, key, selected = state.clip)
    PlateKey(stringResource(R.string.clip_whole), { state.clip = false }, key, selected = !state.clip)
}

/** Entre um texto e o que o completa. Acompanha a letra: em letra grande, um espaço fixo cola os dois. */
@Composable
private fun lineGap(): Dp = with(LocalDensity.current) { 4.sp.toDp() }

/** O que o formato é ou, depois de um pedido, o que aconteceu com ele. Embaixo, o que vai diferente da música original. */
@Composable
private fun Notice(state: ShareState, song: Song, job: ShareJob?, clips: Boolean, room: Dp) {
    val m = Ressoa.material
    val format = state.format
    val words = LocalResources.current
    val failed = job?.phase as? Phase.Failed
    val news = job?.news(words)
    val about = stringResource(format.about)
    val size = format.size(remember(song, clips) { if (clips) Excerpt.best(song).seconds(song) else song.seconds })
    val measured = size?.let { Formatter.formatShortFileSize(LocalContext.current, it) }
    val text = news ?: if (measured == null) about else stringResource(R.string.about_size, about, measured)
    Column(Modifier.fillMaxWidth().padding(vertical = room), verticalArrangement = Arrangement.spacedBy(lineGap())) {
        Text(
            text, Modifier.semantics { if (news != null) liveRegion = LiveRegionMode.Polite },
            style = RessoaType.material.bodyMedium, color = if (failed != null) m.warning else if (news != null) m.grain else m.resting,
        )
        state.changes.line(words)?.let { Text(it, style = RessoaType.material.bodyMedium, color = m.grain) }
    }
}

@Composable
private fun Ringtones(short: Boolean, onPick: (RingtoneKind) -> Unit) {
    val m = Ressoa.material
    Text(
        stringResource(R.string.ringtone_title),
        Modifier.fillMaxWidth().padding(top = if (short) 12.dp else 18.dp).drawBehind { engravedLine(m, 0f) }
            .padding(top = if (short) 8.dp else 12.dp, bottom = 8.dp)
            .semantics { heading() },
        style = RessoaType.material.titleSmall, color = m.resting,
    )
    // Três palavras compridas não cabem lado a lado em letra grande, e encolher uma delas é tirar o que a pessoa pediu.
    if (LocalDensity.current.fontScale > 1.4f) {
        Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
            for (kind in RingtoneKind.entries) {
                PlateKey(stringResource(kind.label), { onPick(kind) }, Modifier.fillMaxWidth().heightIn(min = 52.dp))
            }
        }
    } else {
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            for (kind in RingtoneKind.entries) {
                PlateKey(stringResource(kind.label), { onPick(kind) }, Modifier.weight(1f).heightIn(min = 48.dp))
            }
        }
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
