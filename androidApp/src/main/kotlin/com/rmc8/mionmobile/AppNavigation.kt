package com.rmc8.mionmobile

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.navigation3.runtime.NavKey
import com.rmc8.mionmobile.ui.BottomTab
import com.rmc8.mionmobile.ui.DrawerItem
import kotlinx.serialization.Serializable

@Serializable
internal data object NewEpisodesRoute : NavKey

@Serializable
internal data object SubscriptionsRoute : NavKey

@Serializable
internal data object DiscoverRoute : NavKey

@Serializable
internal data object HistoryRoute : NavKey

@Serializable
internal data object QueueRoute : NavKey

@Serializable
internal data object StatsRoute : NavKey

@Serializable
internal data object HostsRoute : NavKey

@Serializable
internal data object BookmarksRoute : NavKey

@Serializable
internal data object PlaylistsRoute : NavKey

@Serializable
internal data object SemanticSearchRoute : NavKey

@Serializable
internal data object LocalSearchRoute : NavKey

@Serializable
internal data class TranscriptRoute(val episodeId: Long) : NavKey

@Serializable
internal data class PlaylistRoute(val playlistId: Long) : NavKey

@Serializable
internal data object SettingsRoute : NavKey

@Serializable
internal data class PodcastRoute(val podcastId: Long) : NavKey

@Serializable
internal data class EpisodeRoute(val episodeId: Long) : NavKey

internal val leftBottomTabs = listOf(
    BottomTab(NewEpisodesRoute, R.string.nav_new, icon = Icons.Default.Home),
    BottomTab(SubscriptionsRoute, R.string.nav_podcasts, iconRes = R.drawable.ic_library),
)

internal val rightBottomTabs = listOf(
    BottomTab(DiscoverRoute, R.string.nav_discover, icon = Icons.Default.Search),
    BottomTab(QueueRoute, R.string.nav_queue, iconRes = R.drawable.ic_queue),
)

internal val topLevelRoutes: Set<NavKey> = (leftBottomTabs + rightBottomTabs).map { it.route }.toSet()

internal val drawerItems = listOf(
    DrawerItem(StatsRoute, R.string.nav_stats, iconRes = R.drawable.ic_bar_chart),
    DrawerItem(HistoryRoute, R.string.nav_history, iconRes = R.drawable.ic_history),
    DrawerItem(HostsRoute, R.string.nav_hosts, iconRes = R.drawable.ic_users),
    DrawerItem(BookmarksRoute, R.string.nav_bookmarks, iconRes = R.drawable.ic_bookmark),
    DrawerItem(PlaylistsRoute, R.string.nav_playlists, iconRes = R.drawable.ic_playlist),
    DrawerItem(SemanticSearchRoute, R.string.nav_semantic_search, icon = Icons.Default.Search),
    DrawerItem(LocalSearchRoute, R.string.nav_local_search, icon = Icons.Default.Search),
    DrawerItem(SettingsRoute, R.string.nav_settings, icon = Icons.Default.Settings),
)

internal fun topLevelTitleRes(route: NavKey): Int? = when (route) {
    NewEpisodesRoute -> R.string.nav_new
    SubscriptionsRoute -> R.string.nav_podcasts
    DiscoverRoute -> R.string.nav_discover
    QueueRoute -> R.string.nav_queue
    StatsRoute -> R.string.nav_stats
    HistoryRoute -> R.string.nav_history
    HostsRoute -> R.string.nav_hosts
    BookmarksRoute -> R.string.nav_bookmarks
    PlaylistsRoute -> R.string.nav_playlists
    SemanticSearchRoute -> R.string.nav_semantic_search
    LocalSearchRoute -> R.string.nav_local_search
    SettingsRoute -> R.string.nav_settings
    else -> null
}
