package app.ressoa

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.Intent
import android.content.pm.ServiceInfo
import android.os.Handler
import android.os.Looper
import androidx.annotation.OptIn
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaButtonReceiver
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService
import app.ressoa.design.inEnglish

/**
 * Mantém o som com a tela apagada e mostra os controles na tela bloqueada. Só existe enquanto algo toca ou acabou de pausar: quem
 * manda no som é o [app.ressoa.playback.SoundHub], que vive no processo inteiro.
 */
@OptIn(UnstableApi::class)
class SoundService : MediaSessionService() {
    private var session: MediaSession? = null
    private val handler = Handler(Looper.getMainLooper())
    private val container get() = (application as RessoaApp).container

    override fun onCreate() {
        super.onCreate()
        // O Media3 usa o canal que já existir: criado aqui, ele aparece nos ajustes do Android com um nome que se entende.
        val channel = NotificationChannel(CHANNEL, getString(R.string.channel_playing), NotificationManager.IMPORTANCE_LOW)
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        if (ressoaApp == null) return
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        // O serviço nasce por um pedido do próprio app, e não por um controle de fora: sem addSession, a notificação não viria.
        session = MediaSession.Builder(this, container.sessionPlayer).setSessionActivity(open).build().also(::addSession)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (ressoaApp == null) {
            // Sem a notificação, sair também derrubaria o processo.
            showAtOnce()
            stopSelfResult(startId)
            return START_NOT_STICKY
        }
        if (intent == null) {
            // O Android encerrou o app e recriou só o serviço. Ele redesenha o widget, que ainda diria "parar", e sai: com uma sessão sem
            // música, tomaria o botão da caixinha e não faria nada.
            refreshFavorite(this)
            stopSelfResult(startId)
        }
        val fromBox = intent?.action == Intent.ACTION_MEDIA_BUTTON
        if (fromBox || intent?.action == ACTION_FAVORITE) {
            if (foregroundServiceType == ServiceInfo.FOREGROUND_SERVICE_TYPE_NONE) showAtOnce()
            if (!fromBox) container.toggleFavorite { playing -> if (!playing) leaveIfSilent(startId, FADE_MILLIS) }
        }
        if (fromBox && container.hub.current.value == null) {
            container.songs.resume(application.inEnglish) { playing -> if (!playing) leaveIfSilent(startId, 0) }
            // O Media3 só sabe mandar no que já está aberto: chegando depois da música, o mesmo toque a pausaria.
            return super.onStartCommand(null, flags, startId)
        }
        // O botão da caixinha pode pedir para tocar quando o Android nega o som, como durante uma ligação.
        return super.onStartCommand(intent, flags, startId).also { if (fromBox) leaveIfSilent(startId, 2_000) }
    }

    /** Quem chama de fora do app dá poucos segundos para a notificação aparecer. O Media3 troca esta pela dele em seguida. */
    private fun showAtOnce() {
        val notification = NotificationCompat.Builder(this, CHANNEL)
            .setSmallIcon(androidx.media3.session.R.drawable.media3_notification_small_icon)
            .setContentTitle(getString(R.string.app_name)).build()
        ServiceCompat.startForeground(
            this, DefaultMediaNotificationProvider.DEFAULT_NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
        )
    }

    /**
     * Daqui a [millis], se nada ficou tocando, o serviço sai. Antes disso o Android cortaria o fim do som. Ele continua se chegou outro
     * pedido depois do [startId], ou se a música só espera uma ligação acabar.
     */
    private fun leaveIfSilent(startId: Int, millis: Long) {
        handler.postDelayed({
            val hub = container.hub
            if (session == null || hub.current.value?.playing?.value == true || hub.waiting.value) return@postDelayed
            if (stopSelfResult(startId)) ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        }, millis)
    }

    override fun onDestroy() {
        handler.removeCallbacksAndMessages(null)
        session?.release()
        session = null
        super.onDestroy()
    }

    companion object {
        /** Toca ou para a frequência favorita, a pedido do widget ou do botão das Configurações rápidas. */
        const val ACTION_FAVORITE = "app.ressoa.FAVORITE"

        /** O tom leva menos que isto para sumir. */
        private const val FADE_MILLIS = 700L
        private const val CHANNEL = DefaultMediaNotificationProvider.DEFAULT_CHANNEL_ID
    }
}

/**
 * O botão de tocar da caixinha depois de uma pausa longa. Passados dez minutos o Android encerra o serviço, e com ele a sessão que ouvia
 * o botão. O que estava aberto costuma continuar na memória; se o app inteiro foi encerrado, a música da última vez vem do disco.
 *
 * Um som que não se retoma, como o de uma tela que fechou, não acorda o serviço.
 */
@OptIn(UnstableApi::class)
class BoxButtonReceiver : MediaButtonReceiver() {
    override fun shouldStartForegroundService(context: Context, intent: Intent): Boolean {
        val app = context.ressoaApp ?: return false
        return !app.running || app.container.hub.current.value?.canPlay != false
    }
}
