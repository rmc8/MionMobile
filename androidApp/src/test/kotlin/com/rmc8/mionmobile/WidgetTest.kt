package com.rmc8.mionmobile

import android.content.Context
import android.widget.FrameLayout
import android.widget.TextView
import androidx.test.core.app.ApplicationProvider
import org.junit.After
import org.junit.Assert.assertEquals
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
class WidgetTest {
    @After
    fun resetPlaybackState() {
        PlaybackStateHolder.title = ""
        PlaybackStateHolder.artist = null
        PlaybackStateHolder.isPlaying = false
    }

    @Test
    fun playbackStateDisplayTextFallsBackAndJoinsArtist() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        assertEquals("Nothing playing", PlaybackStateHolder.displayText(context))

        PlaybackStateHolder.title = "Episode A"
        assertEquals("Episode A", PlaybackStateHolder.displayText(context))

        PlaybackStateHolder.artist = "Show B"
        assertEquals("Episode A · Show B", PlaybackStateHolder.displayText(context))
    }

    @Test
    fun widgetViewsShowNowPlayingPlaybackLabelAndUnplayedCount() {
        val context = ApplicationProvider.getApplicationContext<Context>()
        PlaybackStateHolder.title = "Episode A"
        PlaybackStateHolder.artist = "Show B"
        PlaybackStateHolder.isPlaying = true

        val views = MionWidgetProvider.buildViews(context, unplayedCount = 3)
        val root = views.apply(context, FrameLayout(context))

        assertEquals(
            "Episode A · Show B",
            root.findViewById<TextView>(R.id.widget_now_playing).text.toString(),
        )
        assertEquals("Pause", root.findViewById<TextView>(R.id.widget_toggle).text.toString())
        assertEquals("New: 3", root.findViewById<TextView>(R.id.widget_new_count).text.toString())
    }

    @Test
    fun widgetViewsHideUnplayedCountWhenUnknown() {
        val context = ApplicationProvider.getApplicationContext<Context>()

        val views = MionWidgetProvider.buildViews(context, unplayedCount = null)
        val root = views.apply(context, FrameLayout(context))

        assertEquals(android.view.View.GONE, root.findViewById<android.view.View>(R.id.widget_new_count).visibility)
        assertEquals("Play", root.findViewById<TextView>(R.id.widget_toggle).text.toString())
    }
}
