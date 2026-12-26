package com.rmc8.mionmobile.ui

import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.ui.semantics.SemanticsActions
import androidx.compose.ui.test.assertIsDisplayed
import androidx.compose.ui.test.hasClickAction
import androidx.compose.ui.test.hasContentDescription
import androidx.compose.ui.test.hasSetTextAction
import androidx.compose.ui.test.hasText
import androidx.compose.ui.test.junit4.createComposeRule
import androidx.compose.ui.test.onNodeWithContentDescription
import androidx.compose.ui.test.onNodeWithText
import androidx.compose.ui.test.performClick
import androidx.compose.ui.test.performSemanticsAction
import androidx.compose.ui.test.performTextInput
import androidx.compose.ui.test.performTouchInput
import androidx.compose.ui.test.swipeLeft
import androidx.compose.ui.test.swipeRight
import androidx.compose.ui.unit.dp
import com.rmc8.mionmobile.shared.Episode
import com.rmc8.mionmobile.shared.EpisodeChapter
import com.rmc8.mionmobile.shared.RecentEpisode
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
class NewEpisodesUiTest {
    @get:Rule
    val composeRule = createComposeRule()

    private val sampleItem = RecentEpisode(
        episode = Episode(
            id = 1L,
            podcastId = 1L,
            guid = "guid-1",
            title = "Episode 1",
            audioUrl = "https://example.com/1.mp3",
            durationSeconds = 60L,
            publishedAt = 1L,
            description = null,
        ),
        podcastTitle = "Podcast",
        podcastImageUrl = null,
    )

    @Test
    fun refreshFilterAndSearchInvokeCallbacks() {
        var refreshCalls = 0
        var unplayed: Boolean? = null
        var favorites: Boolean? = null
        var query = ""

        composeRule.setContent {
            NewEpisodesScreen(
                items = listOf(sampleItem),
                loading = false,
                loadingMore = false,
                refreshingAll = false,
                onRefreshAll = { refreshCalls++ },
                unplayedOnly = false,
                favoritesOnly = false,
                query = query,
                onToggleUnplayed = { unplayed = it },
                onToggleFavorites = { favorites = it },
                onQueryChange = { query = it },
                hasMore = false,
                selectedEpisodeId = null,
                contentPadding = PaddingValues(0.dp),
                onLoadMore = {},
                onPlayEpisode = {},
                onEnqueue = {},
                onPlayNext = {},
                onToggleFavorite = {},
                onToggleCompleted = {},
                onAddToPlaylist = {},
                onOpenEpisode = {},
                onOpenPodcast = {},
                onOpenDiscover = {},
            )
        }

        composeRule.onNodeWithText("Episode 1").assertIsDisplayed()
        composeRule.onNode(hasSetTextAction() and hasContentDescription("Search episodes…")).assertExists()
        composeRule.onNodeWithContentDescription("Play: Episode 1").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("More actions for Episode 1").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Open show: Podcast — Episode 1").assertIsDisplayed()
        composeRule.onNodeWithContentDescription("Refresh").performClick()
        assertEquals(1, refreshCalls)

        composeRule.onNodeWithText("Unplayed").performClick()
        assertEquals(true, unplayed)
        composeRule.onNodeWithText("Favorites").performClick()
        assertEquals(true, favorites)

        composeRule.onNode(hasSetTextAction()).performTextInput("news")
        assertEquals("news", query)
    }

    @Test
    fun swipeActionsTriggerQueueAndMarkPlayedOnce() {
        var queued = 0
        var completed = 0

        composeRule.setContent {
            NewEpisodesScreen(
                items = listOf(sampleItem),
                loading = false,
                loadingMore = false,
                refreshingAll = false,
                onRefreshAll = {},
                unplayedOnly = false,
                favoritesOnly = false,
                query = "",
                onToggleUnplayed = {},
                onToggleFavorites = {},
                onQueryChange = {},
                hasMore = false,
                selectedEpisodeId = null,
                contentPadding = PaddingValues(0.dp),
                onLoadMore = {},
                onPlayEpisode = {},
                onEnqueue = { queued++ },
                onPlayNext = {},
                onToggleFavorite = {},
                onToggleCompleted = { completed++ },
                onAddToPlaylist = {},
                onOpenEpisode = {},
                onOpenPodcast = {},
                onOpenDiscover = {},
            )
        }

        composeRule.onNodeWithText("Episode 1").performTouchInput { swipeRight(startX = left + 10f, endX = right - 10f) }
        composeRule.waitUntil(5_000) { queued == 1 }
        assertEquals(1, queued)
        assertEquals(0, completed)

        composeRule.waitForIdle()
        composeRule.onNodeWithText("Episode 1").performTouchInput { swipeLeft(startX = right - 10f, endX = left + 10f) }
        composeRule.waitUntil(5_000) { completed == 1 }
        assertEquals(1, queued)
        assertEquals(1, completed)
    }

    @Test
    fun emptyStateShowsDiscoverAction() {
        var discoverCalls = 0
        composeRule.setContent {
            NewEpisodesScreen(
                items = emptyList(),
                loading = false,
                loadingMore = false,
                refreshingAll = false,
                onRefreshAll = {},
                unplayedOnly = false,
                favoritesOnly = false,
                query = "",
                onToggleUnplayed = {},
                onToggleFavorites = {},
                onQueryChange = {},
                hasMore = false,
                selectedEpisodeId = null,
                contentPadding = PaddingValues(0.dp),
                onLoadMore = {},
                onPlayEpisode = {},
                onEnqueue = {},
                onPlayNext = {},
                onToggleFavorite = {},
                onToggleCompleted = {},
                onAddToPlaylist = {},
                onOpenEpisode = {},
                onOpenPodcast = {},
                onOpenDiscover = { discoverCalls++ },
            )
        }

        composeRule.onNodeWithText("No new episodes yet").assertIsDisplayed()
        composeRule.onNodeWithText("Discover shows").performClick()
        assertEquals(1, discoverCalls)
    }

    @Test
    fun chapterListSeeksToTappedAndAdjacentChapters() {
        val seeks = mutableListOf<Long>()
        val chapters = listOf(
            EpisodeChapter(0L, "Intro"),
            EpisodeChapter(60_000L, "Middle"),
            EpisodeChapter(120_000L, "End"),
        )
        composeRule.setContent {
            PlayerChaptersTab(
                chapters = chapters,
                positionMs = 70_000L,
                onSeekTo = { seeks += it },
            )
        }

        composeRule.onNode(hasText("Middle") and hasClickAction())
            .performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(60_000L, seeks.last())

        composeRule.onNode(hasText("Next") and hasClickAction())
            .performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(120_000L, seeks.last())

        composeRule.onNode(hasText("Prev") and hasClickAction())
            .performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(0L, seeks.last())

        composeRule.onNode(hasText("Intro") and hasClickAction())
            .performSemanticsAction(SemanticsActions.OnClick)
        assertEquals(0L, seeks.last())
    }
}
