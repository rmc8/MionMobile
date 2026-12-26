package com.rmc8.mionmobile

import android.content.Context
import android.content.pm.PackageManager
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.isToggleable
import androidx.compose.ui.test.junit4.createEmptyComposeRule
import androidx.compose.ui.test.onAllNodesWithText
import androidx.compose.ui.test.onFirst
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performScrollTo
import androidx.test.core.app.ActivityScenario
import androidx.test.core.app.ApplicationProvider
import androidx.test.ext.junit.runners.AndroidJUnit4
import com.rmc8.mionmobile.shared.LibraryRepository
import com.rmc8.mionmobile.shared.ParsedFeed
import com.rmc8.mionmobile.shared.RssFetcher
import com.rmc8.mionmobile.shared.createPlatformStore
import kotlinx.coroutines.runBlocking
import org.junit.Assert.assertTrue
import org.junit.Before
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import java.io.File

@RunWith(AndroidJUnit4::class)
class MainActivityDeviceTest {
    @get:Rule
    val composeRule = createEmptyComposeRule()

    private val context: Context get() = ApplicationProvider.getApplicationContext()

    @Before
    fun ensureBiometricLockDisabled() {
        context.getSharedPreferences("mion_prefs", Context.MODE_PRIVATE)
            .edit()
            .putBoolean("mion-biometric-lock", false)
            .commit()
    }

    private fun waitForText(text: String, timeoutMs: Long = 15_000) {
        composeRule.waitUntil(timeoutMs) {
            runCatching {
                composeRule.onAllNodesWithText(text).fetchSemanticsNodes().isNotEmpty()
            }.getOrDefault(false)
        }
    }

    @Test
    fun launchesShowsTabsAndOpensSettingsFromDrawer() {
        ActivityScenario.launch(MainActivity::class.java).use {
            val newTab = context.getString(R.string.nav_new)
            waitForText(newTab)
            composeRule.onAllNodesWithText(newTab).onFirst().assertIsDisplayed()

            composeRule.onNodeWithContentDescription(context.getString(R.string.nav_profile_menu)).performClick()
            val settings = context.getString(R.string.nav_settings)
            waitForText(settings)
            composeRule.onAllNodesWithText(settings).onFirst().performClick()

            val appearance = context.getString(R.string.settings_appearance)
            waitForText(appearance)
            composeRule.onAllNodesWithText(appearance).onFirst().assertExists()
        }
    }

    @Test
    fun seededEpisodeAppearsInNewAndQueueTabs() {
        val title = "Device UI Episode ${System.nanoTime()}"
        val repository = LibraryRepository(
            createPlatformStore(File(context.filesDir, "mionmobile.db").absolutePath),
            object : RssFetcher {
                override suspend fun fetch(url: String): ParsedFeed = error("unused")
            },
        )
        runBlocking {
            val episode = repository.importLocalAudio(
                podcastTitle = "Device UI Show",
                title = title,
                uri = "file:///tmp/device-ui-audio.mp3",
                durationSeconds = 90,
                publishedAt = System.currentTimeMillis() + 86_400_000L,
            )
            repository.enqueue(episode.id, playNext = true)
        }

        ActivityScenario.launch(MainActivity::class.java).use {
            waitForText(title)
            composeRule.onAllNodesWithText(title).onFirst().assertIsDisplayed()

            val queueTab = context.getString(R.string.nav_queue)
            composeRule.onAllNodesWithText(queueTab).onFirst().performClick()
            waitForText(title)
            composeRule.onAllNodesWithText(title).onFirst().assertIsDisplayed()
        }
    }

    @Test
    fun settingsTabsNavigateAndPersistToggles() {
        val prefs = context.getSharedPreferences("mion_prefs", Context.MODE_PRIVATE)
        val initialAutoPlay = prefs.getBoolean("mion-queue-autoplay", true)
        val initialAutoDelete = prefs.getBoolean("mion-auto-delete-played", false)
        try {
            ActivityScenario.launch(MainActivity::class.java).use {
                composeRule.onNodeWithContentDescription(context.getString(R.string.nav_profile_menu)).performClick()
                val settings = context.getString(R.string.nav_settings)
                waitForText(settings)
                composeRule.onAllNodesWithText(settings).onFirst().performClick()
                waitForText(context.getString(R.string.settings_appearance))

                val playbackTab = context.getString(R.string.settings_tab_playback)
                composeRule.onAllNodesWithText(playbackTab).onFirst().performClick()
                val autoPlayLabel = context.getString(R.string.player_auto_play)
                waitForText(autoPlayLabel)
                composeRule.onAllNodes(isToggleable()).onFirst().performScrollTo().performClick()
                waitUntil(5_000) { prefs.getBoolean("mion-queue-autoplay", true) == !initialAutoPlay }

                val dataTab = context.getString(R.string.settings_tab_data)
                composeRule.onAllNodesWithText(dataTab).onFirst().performClick()
                val autoDeleteLabel = context.getString(R.string.settings_auto_delete_played)
                waitForText(autoDeleteLabel)
                composeRule.onAllNodes(isToggleable())[2].performScrollTo().performClick()
                waitUntil(5_000) { prefs.getBoolean("mion-auto-delete-played", false) == !initialAutoDelete }
            }
        } finally {
            prefs.edit()
                .putBoolean("mion-queue-autoplay", initialAutoPlay)
                .putBoolean("mion-auto-delete-played", initialAutoDelete)
                .commit()
        }
    }

    private fun waitUntil(timeoutMs: Long, condition: () -> Boolean) {
        val deadline = System.currentTimeMillis() + timeoutMs
        while (!condition()) {
            if (System.currentTimeMillis() > deadline) throw AssertionError("Timed out waiting for condition")
            Thread.sleep(20)
        }
    }

    @Test
    fun entersPictureInPictureMode() {
        val scenario = ActivityScenario.launch(MainActivity::class.java)
        try {
            var supported = false
            scenario.onActivity { activity ->
                supported = activity.packageManager.hasSystemFeature(PackageManager.FEATURE_PICTURE_IN_PICTURE)
                if (supported) {
                    activity.enterPictureInPictureMode(pipParams())
                }
            }
            if (!supported) return

            var inPip = false
            val deadline = System.currentTimeMillis() + 5_000
            while (!inPip && System.currentTimeMillis() < deadline) {
                scenario.onActivity { activity ->
                    inPip = activity.isInPictureInPictureMode
                }
                if (!inPip) Thread.sleep(100)
            }
            assertTrue("MainActivity should enter PiP mode", inPip)
        } finally {
            scenario.close()
        }
    }
}
