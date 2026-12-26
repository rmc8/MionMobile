package com.rmc8.mionmobile

import android.app.PendingIntent
import android.appwidget.AppWidgetManager
import android.appwidget.AppWidgetProvider
import android.content.ComponentName
import android.content.Context
import android.content.Intent
import android.view.View
import android.widget.RemoteViews
import com.rmc8.mionmobile.shared.createPlatformStore
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.io.File

object PlaybackStateHolder {
    @Volatile
    var title: String = ""

    @Volatile
    var artist: String? = null

    @Volatile
    var isPlaying: Boolean = false

    fun displayText(context: Context): String {
        val currentTitle = title.trim()
        if (currentTitle.isEmpty()) return context.getString(R.string.player_empty_title)
        val currentArtist = artist?.trim().orEmpty()
        return if (currentArtist.isEmpty()) currentTitle else "$currentTitle · $currentArtist"
    }
}

class MionWidgetProvider : AppWidgetProvider() {
    override fun onUpdate(context: Context, appWidgetManager: AppWidgetManager, appWidgetIds: IntArray) {
        updateAll(context)
    }

    companion object {
        fun updateAll(context: Context) {
            val manager = AppWidgetManager.getInstance(context) ?: return
            val ids = manager.getAppWidgetIds(ComponentName(context, MionWidgetProvider::class.java))
            if (ids.isEmpty()) return
            for (widgetId in ids) {
                manager.updateAppWidget(widgetId, buildViews(context, unplayedCount = null))
            }
            CoroutineScope(Dispatchers.IO).launch {
                val count = runCatching {
                    val store = createPlatformStore(File(context.filesDir, "mionmobile.db").absolutePath)
                    store.listRecentEpisodes(limit = 500, offset = 0, unplayedOnly = true).size
                }.getOrNull() ?: return@launch
                withContext(Dispatchers.Main) {
                    for (widgetId in ids) {
                        manager.updateAppWidget(widgetId, buildViews(context, unplayedCount = count))
                    }
                }
            }
        }

        fun buildViews(context: Context, unplayedCount: Int?): RemoteViews {
            val views = RemoteViews(context.packageName, R.layout.widget_mion)
            views.setTextViewText(R.id.widget_now_playing, PlaybackStateHolder.displayText(context))
            views.setTextViewText(
                R.id.widget_toggle,
                context.getString(if (PlaybackStateHolder.isPlaying) R.string.common_pause else R.string.common_play),
            )
            if (unplayedCount != null) {
                views.setViewVisibility(R.id.widget_new_count, View.VISIBLE)
                views.setTextViewText(R.id.widget_new_count, "${context.getString(R.string.nav_new)}: $unplayedCount")
            } else {
                views.setViewVisibility(R.id.widget_new_count, View.GONE)
            }
            val toggleIntent = Intent(context, PlaybackService::class.java)
                .setAction(PlaybackService.ACTION_TOGGLE_PLAY)
            val togglePending = PendingIntent.getService(
                context,
                1,
                toggleIntent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            views.setOnClickPendingIntent(R.id.widget_toggle, togglePending)

            val openIntent = Intent(context, MainActivity::class.java).apply {
                action = Intent.ACTION_MAIN
                addCategory(Intent.CATEGORY_LAUNCHER)
            }
            val openPending = PendingIntent.getActivity(
                context,
                2,
                openIntent,
                PendingIntent.FLAG_IMMUTABLE or PendingIntent.FLAG_UPDATE_CURRENT,
            )
            views.setOnClickPendingIntent(R.id.widget_open, openPending)
            return views
        }
    }
}
