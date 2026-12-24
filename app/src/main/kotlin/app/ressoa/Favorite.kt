package app.ressoa

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.graphics.Bitmap
import android.graphics.Canvas
import android.graphics.Color
import android.graphics.Paint
import android.os.Bundle
import android.service.quicksettings.Tile
import android.service.quicksettings.TileService
import android.util.SizeF
import android.widget.RemoteViews
import app.ressoa.design.inEnglish
import app.ressoa.engine.ToneSettings
import app.ressoa.feature.frequency.shortHz
import app.ressoa.theory.Pitch
import app.ressoa.visual.StageTheme
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import kotlin.math.ceil

/** A frequência favorita fora do app: o que o widget e o botão das Configurações rápidas mostram e tocam. */
private class Favorite(val tone: ToneSettings, val playing: Boolean, context: Context) {
    private val locale = context.resources.configuration.locales[0]
    val hz = "${shortHz(tone.main.hz, locale)} Hz"
    val note = Pitch.nearest(tone.main.hz).label(context.inEnglish)

    companion object {
        /** A de agora e cada mudança dela. A última frequência usada faz as vezes de favorita enquanto não há uma. */
        fun watch(app: RessoaApp): Flow<Favorite> =
            combine(app.data.preferences.settings, app.tonePlaying) { saved, on -> (saved.favoriteTone?.tone ?: saved.lastTone) to on }
                .distinctUntilChanged()
                .map { (tone, on) -> Favorite(tone, on, app) }

        fun toggle(context: Context): Intent = Intent(context, SoundService::class.java).setAction(SoundService.ACTION_FAVORITE)
    }
}

/** Manda o widget e o botão se redesenharem. */
fun refreshFavorite(context: Context) {
    val manager = AppWidgetManager.getInstance(context)
    val ids = manager.getAppWidgetIds(ComponentName(context, FavoriteWidget::class.java))
    if (ids.isNotEmpty()) {
        context.sendBroadcast(
            Intent(context, FavoriteWidget::class.java)
                .setAction(AppWidgetManager.ACTION_APPWIDGET_UPDATE)
                .putExtra(AppWidgetManager.EXTRA_APPWIDGET_IDS, ids),
        )
    }
    TileService.requestListeningState(context, ComponentName(context, FavoriteTile::class.java))
}

/**
 * Um pedaço da placa na tela inicial, com a figura da frequência favorita. Tocar nele liga e desliga o som sem abrir o app, e a
 * figura acende na cor da nota enquanto ela soa.
 */
class FavoriteWidget : AppWidgetProvider() {
    override fun onUpdate(context: Context, manager: AppWidgetManager, ids: IntArray) = draw(context, manager, ids)

    override fun onAppWidgetOptionsChanged(context: Context, manager: AppWidgetManager, id: Int, options: Bundle) =
        draw(context, manager, intArrayOf(id))

    private fun draw(context: Context, manager: AppWidgetManager, ids: IntArray) {
        val app = context.applicationContext as RessoaApp
        val finish = goAsync()
        app.scope.launch {
            try {
                val favorite = Favorite.watch(app).first()
                for (id in ids) {
                    val views = withContext(Dispatchers.Default) { views(context, favorite, manager.getAppWidgetOptions(id)) }
                    manager.updateAppWidget(id, views)
                }
            } finally {
                finish.finish()
            }
        }
    }

    private fun views(context: Context, favorite: Favorite, options: Bundle): RemoteViews {
        @Suppress("DEPRECATION")
        val sizes = options.getParcelableArrayList<SizeF>(AppWidgetManager.OPTION_APPWIDGET_SIZES)
            .orEmpty()
            .ifEmpty { listOf(SizeF(160f, 160f)) }
        return if (sizes.size == 1) {
            views(context, favorite, sizes.single())
        } else {
            RemoteViews(sizes.associateWith { views(context, favorite, it) })
        }
    }

    private fun views(context: Context, favorite: Favorite, size: SizeF): RemoteViews {
        val density = context.resources.displayMetrics.density
        val views = RemoteViews(context.packageName, R.layout.widget_favorite)
        fun paint(id: Int, light: Int, dark: Int) = views.setColorInt(id, "setColorFilter", light, dark)
        val hz = favorite.tone.main.hz
        val (light, dark) = listOf(StageTheme.LIGHT, StageTheme.DARK).map { if (favorite.playing) it.frequency(hz).toArgb() else it.grain }

        // A figura ocupa a placa toda; a memória de um widget é pouca, então ela sai em meia resolução e só com a força de cada grão.
        val scale = density * 0.75f
        views.setImageViewBitmap(
            R.id.widget_figure,
            SandPicture.mask(favorite.tone, (size.width * scale).toInt(), (size.height * scale).toInt()),
        )
        paint(R.id.widget_figure, light, dark)
        views.setImageViewBitmap(R.id.widget_hz, words(context, favorite.hz, 22f, "'wght' 720, 'wdth' 125, 'opsz' 30"))
        paint(R.id.widget_hz, StageTheme.LIGHT.grain, StageTheme.DARK.grain)
        views.setImageViewResource(R.id.widget_glyph, if (favorite.playing) R.drawable.ic_pause else R.drawable.ic_play)
        paint(R.id.widget_glyph, light, dark)

        val action = context.getString(if (favorite.playing) R.string.favorite_stop else R.string.favorite_play, favorite.hz, favorite.note)
        views.setContentDescription(android.R.id.background, action)
        views.setOnClickPendingIntent(
            android.R.id.background,
            PendingIntent.getForegroundService(
                context, 1, Favorite.toggle(context), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            ),
        )
        return views
    }

    /** O número com a letra do app. Um widget é desenhado pelo lançador, que não carrega a nossa fonte: por isso vai como imagem. */
    private fun words(context: Context, text: String, sp: Float, axes: String): Bitmap {
        val metrics = context.resources.displayMetrics
        val paint = Paint(Paint.ANTI_ALIAS_FLAG).apply {
            typeface = context.resources.getFont(app.ressoa.design.R.font.roboto_flex)
            fontVariationSettings = axes
            textSize = sp * metrics.density * context.resources.configuration.fontScale.coerceAtMost(1.5f)
            color = Color.BLACK
        }
        val height = paint.fontMetrics.run { descent - ascent }
        val bitmap = Bitmap.createBitmap(ceil(paint.measureText(text)).toInt() + 2, ceil(height).toInt(), Bitmap.Config.ALPHA_8)
        Canvas(bitmap).drawText(text, 1f, -paint.fontMetrics.ascent, paint)
        return bitmap
    }
}

/** O botão das Configurações rápidas. */
class FavoriteTile : TileService() {
    private var watching: Job? = null

    /** Com o painel aberto, o Android só pergunta uma vez: daí até ele fechar, é o botão que acompanha o som e se redesenha. */
    override fun onStartListening() {
        val app = applicationContext as RessoaApp
        watching?.cancel()
        watching = app.scope.launch { Favorite.watch(app).collect(::show) }
    }

    private fun show(favorite: Favorite) {
        // Nulo quando o painel já se fechou.
        val tile = qsTile ?: return
        tile.state = if (favorite.playing) Tile.STATE_ACTIVE else Tile.STATE_INACTIVE
        tile.label = favorite.hz
        tile.subtitle = favorite.note
        tile.contentDescription =
            getString(if (favorite.playing) R.string.favorite_stop else R.string.favorite_play, favorite.hz, favorite.note)
        tile.updateTile()
    }

    override fun onStopListening() {
        watching?.cancel()
    }

    override fun onDestroy() {
        watching?.cancel()
        super.onDestroy()
    }

    override fun onClick() {
        startForegroundService(Favorite.toggle(this))
    }
}
