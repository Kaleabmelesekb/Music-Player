package dev.sonara.player.player

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.widget.RemoteViews
import dev.sonara.player.MainActivity
import dev.sonara.player.R
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch

/** The home-screen widget: cover, title, artist and the three transport buttons. */
class SonaraWidget : AppWidgetProvider() {

    override fun onUpdate(context: Context, manager: AppWidgetManager, appWidgetIds: IntArray) {
        update(context)
    }

    override fun onReceive(context: Context, intent: Intent) {
        when (intent.action) {
            ACTION_TOGGLE, ACTION_NEXT, ACTION_PREV -> {
                PlayerHub.init(context.applicationContext)
                if (PlayerHub.player.mediaItemCount == 0) {
                    // Nothing queued since the app was last closed: open it so the library can load.
                    context.startActivity(Intent(context, MainActivity::class.java).addFlags(Intent.FLAG_ACTIVITY_NEW_TASK))
                } else when (intent.action) {
                    ACTION_TOGGLE -> PlayerHub.toggle()
                    ACTION_NEXT -> PlayerHub.next()
                    else -> PlayerHub.previous()
                }
            }
            else -> super.onReceive(context, intent)
        }
    }

    companion object {
        private const val ACTION_TOGGLE = "dev.sonara.player.widget.TOGGLE"
        private const val ACTION_NEXT = "dev.sonara.player.widget.NEXT"
        private const val ACTION_PREV = "dev.sonara.player.widget.PREV"
        private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main)
        private var lastKey = ""

        private fun press(context: Context, action: String, code: Int): PendingIntent =
            PendingIntent.getBroadcast(
                context, code, Intent(context, SonaraWidget::class.java).setAction(action),
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )

        /** Redraws every widget on the home screen from what is playing now. */
        fun update(context: Context) {
            val app = context.applicationContext
            val mgr = AppWidgetManager.getInstance(app)
            val ids = mgr.getAppWidgetIds(ComponentName(app, SonaraWidget::class.java))
            if (ids.isEmpty()) return
            val ui = try {
                PlayerHub.ui.value
            } catch (_: Throwable) {
                PlayerUi()
            }
            val v = RemoteViews(app.packageName, R.layout.widget_player)
            v.setTextViewText(R.id.widget_title, ui.title.ifBlank { "Sonara" })
            v.setTextViewText(R.id.widget_artist, if (ui.hasTrack) ui.artist else "Tap to open")
            v.setImageViewResource(R.id.widget_play, if (ui.isPlaying) android.R.drawable.ic_media_pause else android.R.drawable.ic_media_play)
            val art = if (ui.hasTrack) ArtLoader.cached(ui.currentId, ui.albumId, 256) else null
            if (art != null) v.setImageViewBitmap(R.id.widget_art, art) else v.setImageViewResource(R.id.widget_art, R.mipmap.ic_launcher)
            v.setOnClickPendingIntent(R.id.widget_play, press(app, ACTION_TOGGLE, 1))
            v.setOnClickPendingIntent(R.id.widget_next, press(app, ACTION_NEXT, 2))
            v.setOnClickPendingIntent(R.id.widget_prev, press(app, ACTION_PREV, 3))
            v.setOnClickPendingIntent(
                R.id.widget_root,
                PendingIntent.getActivity(app, 4, Intent(app, MainActivity::class.java), PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT),
            )
            mgr.updateAppWidget(ids, v)

            // The cover may not be loaded yet; fetch it once and draw again.
            if (ui.hasTrack && art == null) {
                val key = "${ui.currentId}/${ui.albumId}"
                if (key != lastKey) {
                    lastKey = key
                    scope.launch {
                        if (ArtLoader.load(app, ui.currentId, ui.albumId, 256) != null) update(app)
                    }
                }
            }
        }
    }
}
