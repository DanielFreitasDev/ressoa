package app.ressoa.share

import android.Manifest
import android.app.ActivityManager
import android.app.NotificationChannel
import android.app.NotificationManager
import android.app.PendingIntent
import android.content.Context
import android.content.pm.PackageManager
import android.content.res.Resources
import androidx.compose.runtime.mutableStateOf
import androidx.core.app.NotificationCompat
import androidx.core.content.edit

/** Os avisos do Android: a licença para mostrá-los, pedida uma vez só, e o que diz que um arquivo ficou pronto. */
class Alerts(private val context: Context) {
    private val notes by lazy { context.getSharedPreferences("avisos", Context.MODE_PRIVATE) }
    private val manager = context.getSystemService(NotificationManager::class.java)
    private val answered by lazy { mutableStateOf(notes.getBoolean(ANSWERED, false)) }

    /** Vale a pena perguntar: a pessoa ainda não respondeu, e sem a licença nenhum aviso apareceria. */
    internal val unasked: Boolean
        get() = !answered.value && context.checkSelfPermission(Manifest.permission.POST_NOTIFICATIONS) != PackageManager.PERMISSION_GRANTED

    internal fun answer() {
        answered.value = true
        notes.edit { putBoolean(ANSWERED, true) }
    }

    /** Abre o app já na folha de [job]. */
    internal fun screen(job: ShareJob?): PendingIntent? {
        val intent = context.packageManager.getLaunchIntentForPackage(context.packageName) ?: return null
        if (job != null) intent.setAction(ACTION_OPEN).putExtra(EXTRA_JOB, job.folder)
        val flags = PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT
        return PendingIntent.getActivity(context, job?.folder.hashCode(), intent, flags)
    }

    /** Diz como [job] terminou a quem saiu do app. */
    internal fun show(job: ShareJob) {
        val name = context.getString(R.string.channel_ready)
        manager.createNotificationChannel(NotificationChannel(CHANNEL, name, NotificationManager.IMPORTANCE_DEFAULT))
        val ready = job.phase is Phase.Ready
        val notification = NotificationCompat.Builder(context, CHANNEL)
            .setSmallIcon(R.drawable.ic_export)
            .setContentTitle(if (ready) context.getString(R.string.ready_title, job.song.title) else job.song.title)
            .setContentText(job.news(context.resources) ?: context.getString(R.string.ready_send))
            .setContentIntent(screen(job))
            .setAutoCancel(true)
            .build()
        manager.notify(job.folder, READY, notification)
    }

    internal fun clear(job: ShareJob) = manager.cancel(job.folder, READY)

    internal companion object {
        const val ACTION_OPEN = "app.ressoa.share.OPEN"
        const val EXTRA_JOB = "pedido"
        private const val CHANNEL = "pronto"
        private const val READY = 42
        private const val ANSWERED = "respondido"
    }
}

/** Nenhuma tela do app à vista. Um serviço em andamento, como o do som, não conta como tela. */
internal fun outOfSight(): Boolean = ActivityManager.RunningAppProcessInfo().also(ActivityManager::getMyMemoryState).importance >
    ActivityManager.RunningAppProcessInfo.IMPORTANCE_FOREGROUND

/** O que dizer de um pedido terminado. No que deu certo e abre outra tela, como a lista de aplicativos, não há o que dizer. */
internal fun ShareJob.news(words: Resources): String? = when (val end = phase) {
    is Phase.Failed -> words.getString(if (end.noRoom) R.string.failed_room else R.string.export_failed)
    is Phase.Ready -> when (goal) {
        Goal.Send, Goal.Wallpaper -> null
        Goal.Keep -> words.getString(R.string.kept, format.folder)
        is Goal.Ringtone -> words.getString(if (goal.use) goal.kind.done else R.string.ringtone_listed)
    }
    else -> null
}

/** Como o Android mostra a pasta no gerenciador de arquivos. */
private val ShareFormat.folder: String
    get() = when (this) {
        ShareFormat.VIDEO -> "Movies/Ressoa"
        ShareFormat.PICTURE -> "Pictures/Ressoa"
        ShareFormat.RESSOA -> "Download/Ressoa"
        else -> "Music/Ressoa"
    }

private val RingtoneKind.done: Int
    get() = when (this) {
        RingtoneKind.CALL -> R.string.ringtone_set_call
        RingtoneKind.NOTIFICATION -> R.string.ringtone_set_notification
        RingtoneKind.ALARM -> R.string.ringtone_set_alarm
    }
