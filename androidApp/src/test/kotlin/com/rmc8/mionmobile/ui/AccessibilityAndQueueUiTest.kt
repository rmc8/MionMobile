package com.rmc8.mionmobile.ui

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.unit.dp
import com.rmc8.mionmobile.shared.Episode
import com.rmc8.mionmobile.shared.QueueItemView
import org.junit.Assert.assertEquals
import org.junit.Rule
import org.junit.Test
import org.junit.runner.RunWith
import org.robolectric.RobolectricTestRunner
import org.robolectric.annotation.Config
import org.robolectric.annotation.GraphicsMode

@RunWith(RobolectricTestRunner::class)
@Config(sdk = [35])
@GraphicsMode(GraphicsMode.Mode.NATIVE)
class AccessibilityAndQueueUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    @Test
    fun queueClearRequiresConfirmationAndCanCancel() {
        var clearCalls = 0
        val episode = Episode(
            id = 1L,
            podcastId = 1L,
            guid = "guid-1",
            title = "Episode 1",
            audioUrl = "https://example.com/1.mp3",
            durationSeconds = 120L,
            publishedAt = 1L,
            description = null,
        )
        composeRule.setContent {
            QueueScreen(
                items = listOf(
                    QueueItemView(
                        episode = episode,
                        podcastTitle = "Podcast",
                        podcastImageUrl = null,
                        positionMs = 0L,
                        remainingSeconds = 120L,
                    ),
                ),
                autoPlay = false,
                playbackSpeed = 1f,
                selectedEpisodeId = null,
                contentPadding = PaddingValues(0.dp),
                onPlay = {},
                onPlayFromStart = {},
                onMove = { _, _ -> },
                onShuffle = {},
                onToggleAutoPlay = {},
                onRemove = {},
                onClear = { clearCalls++ },
                onOpenNewEpisodes = {},
            )
        }

        composeRule.onNodeWithText("Clear").performClick()
        composeRule.onNodeWithText("Clear queue?").assertIsDisplayed()
        assertEquals(0, clearCalls)

        composeRule.onNodeWithText("Cancel").performClick()
        assertEquals(0, clearCalls)

        composeRule.onNodeWithText("Clear").performClick()
        composeRule.onNodeWithText("Clear queue").performClick()
        assertEquals(1, clearCalls)
    }

    @Test
    fun notesTabPreservesParagraphBreaks() {
        composeRule.setContent {
            PlayerNotesTab(description = "First paragraph.\n\nSecond paragraph.")
        }
        composeRule.onNodeWithText("First paragraph.\n\nSecond paragraph.").assertIsDisplayed()
    }

    @Test
    fun secureFieldExposesLabelAndUpdatesValue() {
        var value by mutableStateOf("")
        composeRule.setContent {
            MionSecureField(
                value = value,
                onValueChange = { value = it },
                label = "API key",
            )
        }
        val field = composeRule.onNode(hasSetTextAction() and hasContentDescription("API key"))
        field.assertIsDisplayed()
        field.performTextInput("secret")
        composeRule.waitUntil(5_000) { value == "secret" }
        assertEquals("secret", value)
    }
}
