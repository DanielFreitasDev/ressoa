package app.ressoa

import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Intent
import android.content.pm.ServiceInfo
import androidx.annotation.OptIn
import androidx.core.app.NotificationCompat
import androidx.core.app.ServiceCompat
import androidx.media3.common.util.UnstableApi
import androidx.media3.session.DefaultMediaNotificationProvider
import androidx.media3.session.MediaSession
import androidx.media3.session.MediaSessionService

/**
 * Mantém o som com a tela apagada e mostra os controles na tela bloqueada. Só existe enquanto algo toca ou acabou de pausar: quem
 * manda no som é o [app.ressoa.playback.SoundHub], que vive no processo inteiro.
 */
@OptIn(UnstableApi::class)
class SoundService : MediaSessionService() {
    private var session: MediaSession? = null
    private val container get() = (application as RessoaApp).container

    override fun onCreate() {
        super.onCreate()
        // O Media3 usa o canal que já existir: criado aqui, ele aparece nos ajustes do Android com um nome que se entende.
        val channel = NotificationChannel(CHANNEL, getString(R.string.channel_playing), NotificationManager.IMPORTANCE_LOW)
        getSystemService(NotificationManager::class.java).createNotificationChannel(channel)
        val open = PendingIntent.getActivity(
            this, 0, Intent(this, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
        )
        // O serviço nasce por um pedido do próprio app, e não por um controle de fora: sem addSession, a notificação não viria.
        session = MediaSession.Builder(this, container.sessionPlayer).setSessionActivity(open).build().also(::addSession)
    }

    override fun onGetSession(controllerInfo: MediaSession.ControllerInfo): MediaSession? = session

    override fun onStartCommand(intent: Intent?, flags: Int, startId: Int): Int {
        if (intent?.action == ACTION_FAVORITE) {
            // Quem chama de fora do app dá poucos segundos para a notificação aparecer. O Media3 troca esta pela dele em seguida.
            if (foregroundServiceType == ServiceInfo.FOREGROUND_SERVICE_TYPE_NONE) {
                val notification = NotificationCompat.Builder(this, CHANNEL)
                    .setSmallIcon(androidx.media3.session.R.drawable.media3_notification_small_icon)
                    .setContentTitle(getString(R.string.app_name)).build()
                ServiceCompat.startForeground(
                    this, DefaultMediaNotificationProvider.DEFAULT_NOTIFICATION_ID, notification, ServiceInfo.FOREGROUND_SERVICE_TYPE_MEDIA_PLAYBACK,
                )
            }
            container.toggleFavorite { playing -> if (!playing) leave() }
        }
        return super.onStartCommand(intent, flags, startId)
    }

    /** Nada ficou tocando, como quando uma ligação está com o som. */
    private fun leave() {
        ServiceCompat.stopForeground(this, ServiceCompat.STOP_FOREGROUND_REMOVE)
        stopSelf()
    }

    override fun onDestroy() {
        session?.release()
        session = null
        super.onDestroy()
    }

    companion object {
        /** Toca ou para a frequência favorita, a pedido do widget ou do botão das Configurações rápidas. */
        const val ACTION_FAVORITE = "app.ressoa.FAVORITE"
        private const val CHANNEL = DefaultMediaNotificationProvider.DEFAULT_CHANNEL_ID
    }
}
