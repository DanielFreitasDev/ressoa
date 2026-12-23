package app.ressoa.playback

import android.os.Looper
import androidx.annotation.OptIn
import androidx.media3.common.C
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.PlaybackParameters
import androidx.media3.common.Player
import androidx.media3.common.SimpleBasePlayer
import androidx.media3.common.util.UnstableApi
import com.google.common.util.concurrent.Futures
import com.google.common.util.concurrent.ListenableFuture
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.launch

/** O que a tela bloqueada, a notificação e os botões da caixinha enxergam e comandam: o [SoundSource] atual do [SoundHub]. */
@OptIn(UnstableApi::class)
class SessionPlayer(private val hub: SoundHub, scope: CoroutineScope) : SimpleBasePlayer(Looper.getMainLooper()) {
    init {
        scope.launch {
            @kotlin.OptIn(ExperimentalCoroutinesApi::class)
            hub.current.flatMapLatest { source ->
                if (source == null) flowOf(Unit) else combine(source.playing, source.now, source.speed, hub.waiting) { _, _, _, _ -> }
            }.collect { invalidateState() }
        }
    }

    override fun getState(): State {
        val source = hub.current.value
        val now = source?.now?.value ?: return State.Builder().setAvailableCommands(BASE).setPlaybackState(STATE_IDLE).build()
        // Em uma ligação o som só está suspenso. Contar como pausa faria o Android tirar o serviço do ar depois de dez minutos, e a volta
        // sairia muda.
        val waiting = hub.waiting.value
        val seconds = now.seconds
        val metadata = MediaMetadata.Builder().setTitle(now.title).setArtist(now.artist)
        now.cover?.let { metadata.setArtworkData(it, MediaMetadata.PICTURE_TYPE_FRONT_COVER) }
        val item = MediaItemData.Builder(now.title + now.artist)
            .setMediaItem(MediaItem.Builder().setMediaId(now.title).setMediaMetadata(metadata.build()).build())
            .setDurationUs(if (seconds == null) C.TIME_UNSET else (seconds * 1_000_000).toLong())
            .setIsSeekable(seconds != null)
            .build()
        val commands = BASE.buildUpon()
            .addIf(Player.COMMAND_SEEK_IN_CURRENT_MEDIA_ITEM, seconds != null)
            .addIf(Player.COMMAND_SEEK_TO_PREVIOUS, seconds != null)
            .addIf(Player.COMMAND_SEEK_TO_NEXT, now.canSkip)
            .build()
        return State.Builder()
            .setAvailableCommands(commands)
            .setPlaylist(listOf(item))
            .setCurrentMediaItemIndex(0)
            .setPlaybackState(STATE_READY)
            .setPlayWhenReady(source.playing.value || waiting, PLAY_WHEN_READY_CHANGE_REASON_USER_REQUEST)
            .setPlaybackSuppressionReason(
                if (waiting) PLAYBACK_SUPPRESSION_REASON_TRANSIENT_AUDIO_FOCUS_LOSS else PLAYBACK_SUPPRESSION_REASON_NONE,
            )
            .setPlaybackParameters(PlaybackParameters(source.speed.value.toFloat()))
            .setContentPositionMs { (source.position() * 1000).toLong() }
            .build()
    }

    override fun handleSetPlayWhenReady(playWhenReady: Boolean): ListenableFuture<*> = done {
        hub.current.value?.let { if (playWhenReady) hub.play(it) else hub.pause(it) }
    }

    override fun handleStop(): ListenableFuture<*> = done { hub.current.value?.let(hub::pause) }

    override fun handlePrepare(): ListenableFuture<*> = done {}

    override fun handleRelease(): ListenableFuture<*> = done {}

    override fun handleSeek(mediaItemIndex: Int, positionMs: Long, seekCommand: Int): ListenableFuture<*> = done {
        val source = hub.current.value ?: return@done
        when (seekCommand) {
            Player.COMMAND_SEEK_TO_NEXT, Player.COMMAND_SEEK_TO_NEXT_MEDIA_ITEM -> source.next()
            Player.COMMAND_SEEK_TO_PREVIOUS, Player.COMMAND_SEEK_TO_PREVIOUS_MEDIA_ITEM -> source.previous()
            else -> source.seek(if (positionMs == C.TIME_UNSET) 0.0 else positionMs / 1000.0)
        }
    }

    private inline fun done(action: () -> Unit): ListenableFuture<*> {
        action()
        return Futures.immediateVoidFuture()
    }

    private companion object {
        val BASE: Player.Commands = Player.Commands.Builder()
            .addAll(Player.COMMAND_PLAY_PAUSE, Player.COMMAND_STOP, Player.COMMAND_PREPARE, Player.COMMAND_RELEASE)
            .addAll(Player.COMMAND_GET_CURRENT_MEDIA_ITEM, Player.COMMAND_GET_TIMELINE, Player.COMMAND_GET_METADATA)
            .build()
    }
}
