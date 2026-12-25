package com.rmc8.mionmobile

import android.content.ComponentName
import android.content.Context
import android.net.Uri
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.rememberLauncherForActivityResult
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.activity.result.contract.ActivityResultContracts
import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.WindowInsetsSides
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.consumeWindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.navigationBars
import androidx.compose.foundation.layout.only
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items as gridItems
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.lazy.rememberLazyListState
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.automirrored.filled.List
import androidx.compose.material.icons.filled.DateRange
import androidx.compose.material.icons.filled.Face
import androidx.compose.material.icons.filled.Home
import androidx.compose.material.icons.filled.Person
import androidx.compose.material.icons.filled.PlayArrow
import androidx.compose.material.icons.filled.Search
import androidx.compose.material.icons.filled.Settings
import androidx.compose.material.icons.filled.Star
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.NavigationDrawerItem
import androidx.compose.material3.NavigationDrawerItemDefaults
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableFloatStateOf
import androidx.compose.runtime.mutableLongStateOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.setValue
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.core.content.ContextCompat
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.common.MediaItem
import androidx.media3.common.MediaMetadata
import androidx.media3.common.Player
import androidx.media3.session.MediaController
import androidx.media3.session.SessionToken
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import com.rmc8.mionmobile.shared.Episode
import com.rmc8.mionmobile.shared.LibraryStats
import com.rmc8.mionmobile.shared.Podcast
import com.rmc8.mionmobile.shared.RecentEpisode
import com.rmc8.mionmobile.ui.BookmarksScreen
import com.rmc8.mionmobile.ui.DiscoverScreen
import com.rmc8.mionmobile.ui.EpisodeDetailScreen
import com.rmc8.mionmobile.ui.HistoryScreen
import com.rmc8.mionmobile.ui.PlayerSheet
import com.rmc8.mionmobile.ui.PlaylistsScreen
import com.rmc8.mionmobile.ui.PodcastArtwork
import com.rmc8.mionmobile.ui.PodcastDetailScreen
import com.rmc8.mionmobile.ui.QueueScreen
import com.rmc8.mionmobile.ui.SettingsScreen
import com.rmc8.mionmobile.ui.StatsScreen
import com.rmc8.mionmobile.ui.ThemeMode
import com.rmc8.mionmobile.ui.theme.MionMobileTheme
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.serialization.Serializable
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

@Serializable
private data object NewEpisodesRoute : NavKey

@Serializable
private data object SubscriptionsRoute : NavKey

@Serializable
private data object DiscoverRoute : NavKey

@Serializable
private data object HistoryRoute : NavKey

@Serializable
private data object QueueRoute : NavKey

@Serializable
private data object StatsRoute : NavKey

@Serializable
private data object HostsRoute : NavKey

@Serializable
private data object BookmarksRoute : NavKey

@Serializable
private data object PlaylistsRoute : NavKey

@Serializable
private data object SettingsRoute : NavKey

@Serializable
private data class PodcastRoute(val podcastId: Long) : NavKey

@Serializable
private data class EpisodeRoute(val episodeId: Long) : NavKey

private data class BottomTab(
    val route: NavKey,
    val labelRes: Int,
    val icon: ImageVector? = null,
    val iconRes: Int? = null,
)

private val leftBottomTabs = listOf(
    BottomTab(NewEpisodesRoute, R.string.nav_new, icon = Icons.Default.Home),
    BottomTab(SubscriptionsRoute, R.string.nav_podcasts, icon = Icons.AutoMirrored.Filled.List),
)

private val rightBottomTabs = listOf(
    BottomTab(DiscoverRoute, R.string.nav_discover, icon = Icons.Default.Search),
    BottomTab(QueueRoute, R.string.nav_queue, iconRes = R.drawable.ic_queue),
)

private val topLevelRoutes: Set<NavKey> = (leftBottomTabs + rightBottomTabs).map { it.route }.toSet()

private data class DrawerItem(
    val route: NavKey,
    val labelRes: Int,
    val icon: ImageVector,
)

private val drawerItems = listOf(
    DrawerItem(StatsRoute, R.string.nav_stats, Icons.Default.DateRange),
    DrawerItem(HistoryRoute, R.string.nav_history, Icons.Default.DateRange),
    DrawerItem(HostsRoute, R.string.nav_hosts, Icons.Default.Face),
    DrawerItem(BookmarksRoute, R.string.nav_bookmarks, Icons.Default.Star),
    DrawerItem(PlaylistsRoute, R.string.nav_playlists, Icons.AutoMirrored.Filled.List),
    DrawerItem(SettingsRoute, R.string.nav_settings, Icons.Default.Settings),
)

private fun topLevelTitleRes(route: NavKey): Int? = when (route) {
    NewEpisodesRoute -> R.string.nav_new
    SubscriptionsRoute -> R.string.nav_podcasts
    DiscoverRoute -> R.string.nav_discover
    QueueRoute -> R.string.nav_queue
    StatsRoute -> R.string.nav_stats
    HistoryRoute -> R.string.nav_history
    HostsRoute -> R.string.nav_hosts
    BookmarksRoute -> R.string.nav_bookmarks
    PlaylistsRoute -> R.string.nav_playlists
    SettingsRoute -> R.string.nav_settings
    else -> null
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        super.onCreate(savedInstanceState)
        setContent {
            val viewModel: MainViewModel = viewModel()
            val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
            val darkTheme = when (themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            MionMobileTheme(darkTheme = darkTheme) {
                MionMobileApp(viewModel = viewModel)
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MionMobileApp(viewModel: MainViewModel = viewModel()) {
    val podcasts by viewModel.podcasts.collectAsStateWithLifecycle()
    val episodeViews by viewModel.episodeViews.collectAsStateWithLifecycle()
    val currentEpisodeView by viewModel.currentEpisodeView.collectAsStateWithLifecycle()
    val episodeBookmarks by viewModel.episodeBookmarks.collectAsStateWithLifecycle()
    val historyItems by viewModel.history.collectAsStateWithLifecycle()
    val listeningStats by viewModel.listeningStats.collectAsStateWithLifecycle()
    val refreshingPodcastId by viewModel.refreshingPodcastId.collectAsStateWithLifecycle()
    val recentEpisodes by viewModel.recentEpisodes.collectAsStateWithLifecycle()
    val recentLoading by viewModel.recentLoading.collectAsStateWithLifecycle()
    val recentLoadingMore by viewModel.recentLoadingMore.collectAsStateWithLifecycle()
    val recentHasMore by viewModel.recentHasMore.collectAsStateWithLifecycle()
    val selectedEpisode by viewModel.selectedEpisode.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val adding by viewModel.adding.collectAsStateWithLifecycle()
    val stats by viewModel.stats.collectAsStateWithLifecycle()
    val subscribingUrls by viewModel.subscribingUrls.collectAsStateWithLifecycle()
    val optimisticPodcasts by viewModel.optimisticPodcasts.collectAsStateWithLifecycle()
    val optimisticUnsubscribedIds by viewModel.optimisticUnsubscribedIds.collectAsStateWithLifecycle()
    val searchResults by viewModel.searchResults.collectAsStateWithLifecycle()
    val searching by viewModel.searching.collectAsStateWithLifecycle()
    val hasSearched by viewModel.hasSearched.collectAsStateWithLifecycle()
    val searchPage by viewModel.searchPage.collectAsStateWithLifecycle()
    val searchHasMore by viewModel.searchHasMore.collectAsStateWithLifecycle()
    val searchError by viewModel.searchError.collectAsStateWithLifecycle()
    val charts by viewModel.charts.collectAsStateWithLifecycle()
    val chartsLoading by viewModel.chartsLoading.collectAsStateWithLifecycle()
    val chartsError by viewModel.chartsError.collectAsStateWithLifecycle()
    val previewSeed by viewModel.previewSeed.collectAsStateWithLifecycle()
    val previewFeed by viewModel.previewFeed.collectAsStateWithLifecycle()
    val previewLoading by viewModel.previewLoading.collectAsStateWithLifecycle()
    val previewError by viewModel.previewError.collectAsStateWithLifecycle()
    val queueItems by viewModel.queue.collectAsStateWithLifecycle()
    val autoPlay by viewModel.autoPlay.collectAsStateWithLifecycle()
    val downloads by viewModel.downloads.collectAsStateWithLifecycle()
    val downloadingIds by viewModel.downloadingIds.collectAsStateWithLifecycle()
    val allBookmarks by viewModel.allBookmarks.collectAsStateWithLifecycle()
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()

    val visiblePodcasts = remember(podcasts, optimisticPodcasts, optimisticUnsubscribedIds) {
        val realFiltered = podcasts.filter { it.id !in optimisticUnsubscribedIds }
        val realUrls = realFiltered.mapTo(mutableSetOf()) { it.feedUrl }
        val pending = optimisticPodcasts.values.filter { it.feedUrl !in realUrls }
        (realFiltered + pending).sortedBy { it.title.lowercase() }
    }
    val subscribedByUrl = remember(visiblePodcasts) { visiblePodcasts.associate { it.feedUrl to it.id } }
    val selectedPodcast = remember(selectedEpisode, visiblePodcasts) {
        selectedEpisode?.let { ep -> visiblePodcasts.firstOrNull { it.id == ep.podcastId } }
    }

    val context = LocalContext.current
    var controller by remember { mutableStateOf<MediaController?>(null) }
    var isPlaying by remember { mutableStateOf(false) }
    var positionMs by remember { mutableLongStateOf(0L) }
    var durationMs by remember { mutableLongStateOf(0L) }
    var playbackSpeed by remember { mutableFloatStateOf(1.0f) }
    var playerSheetOpen by remember { mutableStateOf(false) }
    var sleepTimerRemainingSeconds by remember { mutableStateOf<Long?>(null) }
    var sleepAtEpisodeEnd by remember { mutableStateOf(false) }

    val latestEpisodeId by rememberUpdatedState(selectedEpisode?.id)
    val latestSleepAtEpisodeEnd by rememberUpdatedState(sleepAtEpisodeEnd)

    val exportOpmlLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("text/x-opml"),
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openOutputStream(uri)?.bufferedWriter(Charsets.UTF_8)?.use {
                    it.write(viewModel.exportOpmlText())
                }
            }.onSuccess { viewModel.notifyOpmlExported() }
        }
    }

    val importOpmlLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.bufferedReader(Charsets.UTF_8)?.use {
                    it.readText()
                }.orEmpty()
            }.onSuccess { xml ->
                viewModel.importOpmlText(xml)
            }.onFailure {
                viewModel.notifyOpmlImportFailed()
            }
        }
    }

    LaunchedEffect(sleepTimerRemainingSeconds) {
        val current = sleepTimerRemainingSeconds ?: return@LaunchedEffect
        if (current <= 0L) {
            controller?.playWhenReady = false
            sleepTimerRemainingSeconds = null
            return@LaunchedEffect
        }
        delay(1000)
        sleepTimerRemainingSeconds = (current - 1L).coerceAtLeast(0L)
    }

    DisposableEffect(context) {
        val token = SessionToken(context, ComponentName(context, PlaybackService::class.java))
        val future = MediaController.Builder(context, token).buildAsync()
        var activeController: MediaController? = null
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }

            override fun onPlaybackStateChanged(playbackState: Int) {
                if (playbackState == Player.STATE_ENDED) {
                    if (latestSleepAtEpisodeEnd) {
                        sleepAtEpisodeEnd = false
                        activeController?.playWhenReady = false
                        return
                    }
                    val finishedId = latestEpisodeId ?: return
                    viewModel.advanceQueueAfter(finishedId)
                }
            }
        }
        future.addListener(
            {
                runCatching { future.get() }.onSuccess { mc ->
                    activeController = mc
                    mc.addListener(listener)
                    isPlaying = mc.isPlaying
                    controller = mc
                }
            },
            ContextCompat.getMainExecutor(context),
        )
        onDispose {
            activeController?.removeListener(listener)
            MediaController.releaseFuture(future)
            controller = null
        }
    }

    DisposableEffect(selectedEpisode?.id, controller) {
        val episodeId = selectedEpisode?.id
        val active = controller
        onDispose {
            if (episodeId != null && active != null) {
                viewModel.saveProgress(episodeId, active.currentPosition, active.duration.coerceAtLeast(0))
            }
        }
    }

    LaunchedEffect(selectedEpisode?.id, controller) {
        val active = controller ?: return@LaunchedEffect
        val episode = selectedEpisode ?: run {
            active.stop()
            active.clearMediaItems()
            positionMs = 0L
            durationMs = 0L
            return@LaunchedEffect
        }
        val currentId = active.currentMediaItem?.mediaId
        val requestedSeek = viewModel.consumePendingSeekMs()
        if (currentId == episode.id.toString() && requestedSeek == null) {
            positionMs = active.currentPosition.coerceAtLeast(0)
            durationMs = active.duration.coerceAtLeast(0).takeIf { it > 0 } ?: (episode.durationSeconds * 1000)
            isPlaying = active.isPlaying
            return@LaunchedEffect
        }
        val startPos = requestedSeek ?: viewModel.savedPositionMs(episode.id)
        val podcast = podcasts.firstOrNull { it.id == episode.podcastId }
        val metadata = MediaMetadata.Builder()
            .setTitle(episode.title)
            .setArtist(podcast?.title)
            .apply {
                podcast?.imageUrl?.takeIf { it.isNotBlank() }?.let {
                    setArtworkUri(Uri.parse(it))
                }
            }
            .build()
        val localPath = viewModel.localAudioPath(episode.id)
        val audioUri = if (localPath != null) Uri.fromFile(java.io.File(localPath)) else Uri.parse(episode.audioUrl)
        val mediaItem = MediaItem.Builder()
            .setMediaId(episode.id.toString())
            .setUri(audioUri)
            .setMediaMetadata(metadata)
            .build()
        active.stop()
        active.clearMediaItems()
        active.setMediaItem(mediaItem)
        active.setPlaybackSpeed(playbackSpeed)
        if (startPos > 0) active.seekTo(startPos)
        active.prepare()
        active.playWhenReady = true
        durationMs = episode.durationSeconds * 1000
        positionMs = startPos
    }

    LaunchedEffect(selectedEpisode?.id, controller) {
        val active = controller ?: return@LaunchedEffect
        val episode = selectedEpisode ?: return@LaunchedEffect
        var ticks = 0
        var listenedAccum = 0L
        while (isActive) {
            delay(1000)
            positionMs = active.currentPosition.coerceAtLeast(0)
            durationMs = active.duration.coerceAtLeast(0).takeIf { it > 0 } ?: (episode.durationSeconds * 1000)
            ticks++
            if (active.isPlaying) {
                listenedAccum += 1L
                if (ticks % 5 == 0) {
                    viewModel.saveProgress(episode.id, positionMs, durationMs)
                }
                if (listenedAccum >= 10L) {
                    viewModel.recordListening(episode.id, episode.podcastId, listenedAccum)
                    listenedAccum = 0L
                }
            }
        }
    }

    fun togglePlayPause() {
        val active = controller
        if (selectedEpisode == null || active == null) {
            playerSheetOpen = true
            return
        }
        active.playWhenReady = !active.playWhenReady
        if (!active.playWhenReady) {
            selectedEpisode?.let { ep ->
                viewModel.saveProgress(ep.id, active.currentPosition, active.duration.coerceAtLeast(0))
            }
        }
    }

    fun seekTo(targetMs: Long) {
        val active = controller ?: return
        val clamped = targetMs.coerceIn(0L, durationMs.coerceAtLeast(0L))
        active.seekTo(clamped)
        positionMs = clamped
    }

    fun skipBy(deltaMs: Long) {
        val active = controller ?: return
        seekTo(active.currentPosition + deltaMs)
    }

    fun setSpeed(speed: Float) {
        playbackSpeed = speed
        controller?.setPlaybackSpeed(speed)
    }

    val snackbarHostState = remember { SnackbarHostState() }
    val drawerState = rememberDrawerState(DrawerValue.Closed)
    val scope = rememberCoroutineScope()
    val backStack = rememberNavBackStack(NewEpisodesRoute)
    val currentRoute = backStack.lastOrNull() ?: NewEpisodesRoute
    val isTopLevel = currentRoute in topLevelRoutes
    val currentPodcastId = (currentRoute as? PodcastRoute)?.podcastId
    val currentPodcast = currentPodcastId?.let { id -> podcasts.firstOrNull { it.id == id } }

    LaunchedEffect(message) {
        val text = message ?: return@LaunchedEffect
        snackbarHostState.showSnackbar(text)
        viewModel.clearMessage()
    }

    fun selectTopLevel(route: NavKey) {
        if (route == currentRoute) return
        backStack.clear()
        backStack.add(route)
    }

    ModalNavigationDrawer(
        drawerState = drawerState,
        drawerContent = {
            ModalDrawerSheet(
                drawerContainerColor = MaterialTheme.colorScheme.surface,
                drawerContentColor = MaterialTheme.colorScheme.onSurface,
                drawerShape = RoundedCornerShape(topEnd = 14.dp, bottomEnd = 14.dp),
            ) {
                DrawerContent(
                    currentRoute = currentRoute,
                    stats = stats,
                    onNavigate = { route ->
                        scope.launch { drawerState.close() }
                        if (route in topLevelRoutes) {
                            selectTopLevel(route)
                        } else if (currentRoute != route) {
                            backStack.add(route)
                        }
                    },
                )
            }
        },
    ) {
        Scaffold(
            containerColor = MaterialTheme.colorScheme.background,
            contentWindowInsets = WindowInsets.safeDrawing,
            topBar = {
                TopAppBar(
                    colors = TopAppBarDefaults.topAppBarColors(
                        containerColor = MaterialTheme.colorScheme.background,
                        scrolledContainerColor = MaterialTheme.colorScheme.background,
                        titleContentColor = MaterialTheme.colorScheme.onBackground,
                        navigationIconContentColor = MaterialTheme.colorScheme.onBackground,
                    ),
                    title = {
                        if (isTopLevel) {
                            Row(
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.spacedBy(8.dp),
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_mion_mark),
                                    contentDescription = null,
                                    modifier = Modifier.size(24.dp),
                                )
                                Text(
                                    text = topLevelTitleRes(currentRoute)?.let { stringResource(it) }.orEmpty(),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        } else {
                            Text(
                                text = when (currentRoute) {
                                    is PodcastRoute -> currentPodcast?.title ?: stringResource(R.string.nav_podcasts)
                                    is EpisodeRoute -> currentEpisodeView?.podcastTitle ?: stringResource(R.string.nav_podcasts)
                                    else -> topLevelTitleRes(currentRoute)?.let { stringResource(it) }.orEmpty()
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    },
                    navigationIcon = {
                        if (!isTopLevel) {
                            TextButton(onClick = { backStack.removeLastOrNull() }) {
                                Text(stringResource(R.string.common_back))
                            }
                        }
                    },
                    actions = {
                        if (isTopLevel) {
                            IconButton(
                                onClick = {
                                    viewModel.refreshStats()
                                    scope.launch { drawerState.open() }
                                },
                            ) {
                                Icon(
                                    Icons.Default.Person,
                                    contentDescription = stringResource(R.string.nav_profile_menu),
                                )
                            }
                        }
                    },
                )
            },
            snackbarHost = { SnackbarHost(snackbarHostState) },
            bottomBar = {
                Column(modifier = Modifier.fillMaxWidth()) {
                    selectedEpisode?.let { episode ->
                        PlayerBar(
                            episode = episode,
                            isPlaying = isPlaying,
                            positionMs = positionMs,
                            durationMs = durationMs,
                            applyBottomInset = !isTopLevel,
                            onTogglePlay = ::togglePlayPause,
                            onOpenSheet = { playerSheetOpen = true },
                        )
                    }
                    if (isTopLevel) {
                        if (selectedEpisode == null) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                        }
                        MionBottomBar(
                            currentRoute = currentRoute,
                            isPlaying = isPlaying,
                            hasActiveEpisode = selectedEpisode != null,
                            onSelect = ::selectTopLevel,
                            onOpenPlayer = { playerSheetOpen = true },
                        )
                    }
                }
            },
        ) { innerPadding ->
            NavDisplay(
                backStack = backStack,
                onBack = { backStack.removeLastOrNull() },
                modifier = Modifier.fillMaxSize().consumeWindowInsets(innerPadding),
                entryProvider = entryProvider {
                    entry<NewEpisodesRoute> {
                        NewEpisodesScreen(
                            items = recentEpisodes,
                            loading = recentLoading,
                            loadingMore = recentLoadingMore,
                            hasMore = recentHasMore,
                            selectedEpisodeId = selectedEpisode?.id,
                            contentPadding = innerPadding,
                            onLoadMore = viewModel::loadMoreRecentEpisodes,
                            onPlayEpisode = viewModel::selectEpisode,
                            onEnqueue = { id -> viewModel.enqueueEpisode(id) },
                            onPlayNext = { id -> viewModel.enqueueEpisode(id, playNext = true) },
                            onToggleFavorite = { item ->
                                viewModel.toggleEpisodeFavorite(item.episode.id, item.episode.podcastId, item.isFavorited)
                            },
                            onToggleCompleted = { item -> viewModel.toggleRecentEpisodeCompleted(item) },
                            onOpenEpisode = { epId -> backStack.add(EpisodeRoute(epId)) },
                            onOpenPodcast = { podcastId -> backStack.add(PodcastRoute(podcastId)) },
                            onOpenDiscover = { selectTopLevel(DiscoverRoute) },
                        )
                    }
                    entry<SubscriptionsRoute> {
                        SubscriptionsScreen(
                            podcasts = visiblePodcasts,
                            contentPadding = innerPadding,
                            onOpenPodcast = { podcast ->
                                if (podcast.id > 0L) backStack.add(PodcastRoute(podcast.id))
                            },
                            onOpenDiscover = { selectTopLevel(DiscoverRoute) },
                        )
                    }
                    entry<DiscoverRoute> {
                        DiscoverScreen(
                            subscribedByUrl = subscribedByUrl,
                            subscribingUrls = subscribingUrls,
                            searchResults = searchResults,
                            searching = searching,
                            hasSearched = hasSearched,
                            searchPage = searchPage,
                            searchHasMore = searchHasMore,
                            searchError = searchError,
                            charts = charts,
                            chartsLoading = chartsLoading,
                            chartsError = chartsError,
                            previewSeed = previewSeed,
                            previewFeed = previewFeed,
                            previewLoading = previewLoading,
                            previewError = previewError,
                            addingRss = adding,
                            contentPadding = innerPadding,
                            onSearch = viewModel::searchPodcasts,
                            onLoadCharts = viewModel::loadCharts,
                            onOpenPreview = viewModel::openPreview,
                            onClosePreview = viewModel::closePreview,
                            onSubscribe = { url, item -> viewModel.addPodcast(url, item) },
                            onUnsubscribe = viewModel::unsubscribePodcast,
                            onOpenPodcast = { id ->
                                if (id > 0L) backStack.add(PodcastRoute(id))
                            },
                        )
                    }
                    entry<HistoryRoute> {
                        LaunchedEffect(Unit) { viewModel.refreshHistory() }
                        HistoryScreen(
                            items = historyItems,
                            contentPadding = innerPadding,
                            onPlay = { ep -> viewModel.playEpisodeAt(ep) },
                            onOpenEpisode = { epId -> backStack.add(EpisodeRoute(epId)) },
                        )
                    }
                    entry<HostsRoute> {
                        EmptyPage(
                            title = stringResource(R.string.empty_hosts_title),
                            description = stringResource(R.string.empty_hosts_desc),
                            contentPadding = innerPadding,
                        )
                    }
                    entry<BookmarksRoute> {
                        LaunchedEffect(Unit) { viewModel.refreshAllBookmarks() }
                        BookmarksScreen(
                            items = allBookmarks,
                            contentPadding = innerPadding,
                            onOpenEpisode = { epId, posMs ->
                                if (posMs != null) {
                                    viewModel.loadEpisodeDetail(epId)
                                }
                                backStack.add(EpisodeRoute(epId))
                            },
                            onDeleteBookmark = { epId, bmId -> viewModel.deleteBookmark(epId, bmId) },
                        )
                    }
                    entry<PlaylistsRoute> {
                        LaunchedEffect(Unit) { viewModel.refreshPlaylists() }
                        PlaylistsScreen(
                            playlists = playlists,
                            contentPadding = innerPadding,
                            onCreatePlaylist = viewModel::createPlaylist,
                            onDeletePlaylist = viewModel::deletePlaylist,
                            onOpenPlaylist = { /* detail screen planned */ },
                        )
                    }
                    entry<QueueRoute> {
                        QueueScreen(
                            items = queueItems,
                            autoPlay = autoPlay,
                            playbackSpeed = playbackSpeed,
                            selectedEpisodeId = selectedEpisode?.id,
                            contentPadding = innerPadding,
                            onPlay = viewModel::selectEpisode,
                            onMove = viewModel::moveQueueItem,
                            onShuffle = viewModel::shuffleQueue,
                            onToggleAutoPlay = viewModel::toggleAutoPlay,
                            onRemove = { id -> viewModel.removeFromQueue(id) },
                            onClear = viewModel::clearQueue,
                            onOpenNewEpisodes = { selectTopLevel(NewEpisodesRoute) },
                        )
                    }
                    entry<StatsRoute> {
                        LaunchedEffect(Unit) { viewModel.refreshStats() }
                        StatsScreen(
                            libraryStats = stats,
                            listeningStats = listeningStats,
                            contentPadding = innerPadding,
                            onOpenPodcast = { podId -> backStack.add(PodcastRoute(podId)) },
                        )
                    }
                    entry<SettingsRoute> {
                        SettingsScreen(
                            themeMode = themeMode,
                            downloadCount = downloads.size,
                            downloadBytes = downloads.values.sumOf { it.sizeBytes },
                            podcastCount = podcasts.size,
                            contentPadding = innerPadding,
                            onSelectTheme = viewModel::setThemeMode,
                            onClearDownloads = viewModel::clearAllDownloads,
                            onExportOpml = { exportOpmlLauncher.launch("mion-subscriptions.opml") },
                            onImportOpml = { importOpmlLauncher.launch(arrayOf("*/*")) },
                        )
                    }
                    entry<PodcastRoute> { route ->
                        LaunchedEffect(route.podcastId) { viewModel.loadEpisodeViews(route.podcastId) }
                        val targetPodcast = podcasts.firstOrNull { it.id == route.podcastId }
                        PodcastDetailScreen(
                            podcast = targetPodcast,
                            episodes = episodeViews,
                            downloadedIds = downloads.keys,
                            refreshing = refreshingPodcastId == route.podcastId,
                            selectedEpisodeId = selectedEpisode?.id,
                            contentPadding = innerPadding,
                            onRefresh = { targetPodcast?.let(viewModel::refreshPodcast) },
                            onTogglePodcastFavorite = { targetPodcast?.let(viewModel::togglePodcastFavorite) },
                            onUnsubscribe = {
                                targetPodcast?.let {
                                    viewModel.unsubscribePodcast(it.id, it.title, it.feedUrl)
                                    backStack.removeLastOrNull()
                                }
                            },
                            onPlayEpisode = { ep -> viewModel.playEpisodeAt(ep) },
                            onEnqueue = { id -> viewModel.enqueueEpisode(id) },
                            onPlayNext = { id -> viewModel.enqueueEpisode(id, playNext = true) },
                            onToggleCompleted = viewModel::toggleEpisodeCompleted,
                            onToggleFavorite = { view ->
                                viewModel.toggleEpisodeFavorite(view.episode.id, view.episode.podcastId, view.isFavorited)
                            },
                            onToggleDownload = viewModel::toggleDownload,
                            onOpenEpisode = { epId -> backStack.add(EpisodeRoute(epId)) },
                        )
                    }
                    entry<EpisodeRoute> { route ->
                        LaunchedEffect(route.episodeId) { viewModel.loadEpisodeDetail(route.episodeId) }
                        EpisodeDetailScreen(
                            view = currentEpisodeView,
                            bookmarks = episodeBookmarks,
                            isDownloaded = route.episodeId in downloads,
                            isDownloading = route.episodeId in downloadingIds,
                            isCurrentPlayingEpisode = selectedEpisode?.id == route.episodeId,
                            currentPositionMs = positionMs,
                            contentPadding = innerPadding,
                            onPlay = { ep, seekMs -> viewModel.playEpisodeAt(ep, seekMs) },
                            onEnqueue = { id -> viewModel.enqueueEpisode(id) },
                            onToggleCompleted = viewModel::toggleEpisodeCompleted,
                            onToggleFavorite = { view ->
                                viewModel.toggleEpisodeFavorite(view.episode.id, view.episode.podcastId, view.isFavorited)
                            },
                            onToggleDownload = viewModel::toggleDownload,
                            onOpenPodcast = { podId -> backStack.add(PodcastRoute(podId)) },
                            onAddBookmark = { posSec, note -> viewModel.addBookmark(route.episodeId, posSec, note) },
                            onDeleteBookmark = { bmId -> viewModel.deleteBookmark(route.episodeId, bmId) },
                        )
                    }
                },
            )
        }
    }

    if (playerSheetOpen) {
        PlayerSheet(
            episode = selectedEpisode,
            podcastTitle = selectedPodcast?.title,
            podcastImageUrl = selectedPodcast?.imageUrl,
            isPlaying = isPlaying,
            positionMs = positionMs,
            durationMs = durationMs,
            playbackSpeed = playbackSpeed,
            sleepTimerRemainingSeconds = sleepTimerRemainingSeconds,
            sleepAtEpisodeEnd = sleepAtEpisodeEnd,
            onDismiss = { playerSheetOpen = false },
            onTogglePlay = ::togglePlayPause,
            onSeekTo = ::seekTo,
            onSkipBy = ::skipBy,
            onSetSpeed = ::setSpeed,
            onSetSleepTimerMinutes = { minutes ->
                sleepAtEpisodeEnd = false
                sleepTimerRemainingSeconds = minutes?.let { it * 60L }
            },
            onSetSleepAtEpisodeEnd = {
                sleepTimerRemainingSeconds = null
                sleepAtEpisodeEnd = !sleepAtEpisodeEnd
            },
            onQuickBookmark = {
                selectedEpisode?.let { ep ->
                    viewModel.addBookmark(ep.id, positionMs / 1000L, "")
                }
            },
            onOpenNewEpisodes = { selectTopLevel(NewEpisodesRoute) },
        )
    }
}

@Composable
private fun DrawerContent(
    currentRoute: NavKey,
    stats: LibraryStats,
    onNavigate: (NavKey) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(bottom = 16.dp),
    ) {
        Row(
            modifier = Modifier.padding(start = 20.dp, end = 20.dp, top = 24.dp, bottom = 16.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Icon(
                painter = painterResource(R.drawable.ic_mion_mark),
                contentDescription = null,
                modifier = Modifier.size(36.dp),
            )
            Column {
                Text("Mion", style = MaterialTheme.typography.titleLarge)
                Text(
                    text = stringResource(R.string.common_local_library),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }
        Column(
            modifier = Modifier
                .fillMaxWidth()
                .clickable { onNavigate(StatsRoute) }
                .padding(horizontal = 20.dp, vertical = 12.dp),
        ) {
            Row(
                modifier = Modifier.fillMaxWidth(),
                horizontalArrangement = Arrangement.SpaceBetween,
                verticalAlignment = Alignment.CenterVertically,
            ) {
                Text(
                    text = stringResource(R.string.nav_stats),
                    style = MaterialTheme.typography.labelLarge,
                )
                Text(
                    text = stringResource(R.string.common_see_all),
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                StatMetric(stringResource(R.string.common_podcasts_label), stats.podcastCount)
                StatMetric(stringResource(R.string.common_episodes_label), stats.episodeCount)
            }
        }
        Spacer(Modifier.height(8.dp))
        HorizontalDivider(
            color = MaterialTheme.colorScheme.outline,
            modifier = Modifier.padding(horizontal = 16.dp),
        )
        Spacer(Modifier.height(8.dp))
        drawerItems.forEach { item ->
            NavigationDrawerItem(
                label = { Text(stringResource(item.labelRes)) },
                icon = { Icon(item.icon, contentDescription = null) },
                selected = currentRoute == item.route,
                onClick = { onNavigate(item.route) },
                shape = RoundedCornerShape(10.dp),
                colors = NavigationDrawerItemDefaults.colors(
                    selectedContainerColor = MaterialTheme.colorScheme.surfaceVariant,
                    unselectedContainerColor = MaterialTheme.colorScheme.surface,
                    selectedIconColor = MaterialTheme.colorScheme.onBackground,
                    unselectedIconColor = MaterialTheme.colorScheme.onSurfaceVariant,
                    selectedTextColor = MaterialTheme.colorScheme.onBackground,
                    unselectedTextColor = MaterialTheme.colorScheme.onSurfaceVariant,
                ),
                modifier = Modifier.padding(horizontal = 12.dp, vertical = 2.dp),
            )
        }
    }
}

@Composable
private fun StatMetric(label: String, value: Int) {
    Column {
        Text(
            text = value.toString(),
            style = MaterialTheme.typography.titleMedium.copy(fontFeatureSettings = "tnum"),
        )
        Text(
            text = label,
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun EmptyPage(
    title: String,
    description: String,
    contentPadding: PaddingValues,
) {
    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(
                start = 16.dp,
                end = 16.dp,
                top = contentPadding.calculateTopPadding() + 24.dp,
                bottom = contentPadding.calculateBottomPadding(),
            ),
    ) {
        Text(title, style = MaterialTheme.typography.titleMedium)
        Spacer(Modifier.height(8.dp))
        Text(
            text = description,
            style = MaterialTheme.typography.bodyMedium,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun NewEpisodesScreen(
    items: List<RecentEpisode>,
    loading: Boolean,
    loadingMore: Boolean,
    hasMore: Boolean,
    selectedEpisodeId: Long?,
    contentPadding: PaddingValues,
    onLoadMore: () -> Unit,
    onPlayEpisode: (Episode) -> Unit,
    onEnqueue: (Long) -> Unit,
    onPlayNext: (Long) -> Unit,
    onToggleFavorite: (RecentEpisode) -> Unit,
    onToggleCompleted: (RecentEpisode) -> Unit,
    onOpenEpisode: (Long) -> Unit,
    onOpenPodcast: (Long) -> Unit,
    onOpenDiscover: () -> Unit,
) {
    val listState = rememberLazyListState()

    LaunchedEffect(listState, items.size, hasMore, loading, loadingMore) {
        if (!hasMore || loading || loadingMore || items.isEmpty()) return@LaunchedEffect
        snapshotFlow {
            val lastVisible = listState.layoutInfo.visibleItemsInfo.lastOrNull()?.index ?: -1
            lastVisible >= items.lastIndex - 6
        }
            .distinctUntilChanged()
            .filter { it }
            .collect { onLoadMore() }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = contentPadding.calculateTopPadding()),
    ) {
        Text(
            text = stringResource(R.string.recent_subtitle),
            style = MaterialTheme.typography.bodySmall,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
            modifier = Modifier
                .fillMaxWidth()
                .padding(horizontal = 16.dp, vertical = 12.dp),
        )
        HorizontalDivider(color = MaterialTheme.colorScheme.outline)

        when {
            loading && items.isEmpty() -> {
                Box(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(vertical = 32.dp),
                    contentAlignment = Alignment.Center,
                ) {
                    CircularProgressIndicator(
                        modifier = Modifier.size(24.dp),
                        strokeWidth = 2.dp,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            items.isEmpty() -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 32.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Text(
                        text = stringResource(R.string.recent_empty),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                    OutlinedButton(
                        onClick = onOpenDiscover,
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        Text(stringResource(R.string.recent_find_podcasts))
                    }
                }
            }

            else -> {
                LazyColumn(
                    state = listState,
                    modifier = Modifier.fillMaxSize(),
                    contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding()),
                ) {
                    itemsIndexed(items, key = { _, item -> item.episode.id }) { index, item ->
                        RecentEpisodeRow(
                            item = item,
                            isPlaying = item.episode.id == selectedEpisodeId,
                            onPlay = { onPlayEpisode(item.episode) },
                            onEnqueue = { onEnqueue(item.episode.id) },
                            onPlayNext = { onPlayNext(item.episode.id) },
                            onToggleFavorite = { onToggleFavorite(item) },
                            onToggleCompleted = { onToggleCompleted(item) },
                            onOpenDetail = { onOpenEpisode(item.episode.id) },
                            onOpenPodcast = { onOpenPodcast(item.episode.podcastId) },
                        )
                        if (index < items.lastIndex) {
                            HorizontalDivider(
                                color = MaterialTheme.colorScheme.outline,
                                modifier = Modifier.padding(horizontal = 16.dp),
                            )
                        }
                    }
                    item {
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                        Box(
                            modifier = Modifier
                                .fillMaxWidth()
                                .padding(vertical = 20.dp),
                            contentAlignment = Alignment.Center,
                        ) {
                            when {
                                loadingMore -> {
                                    CircularProgressIndicator(
                                        modifier = Modifier.size(20.dp),
                                        strokeWidth = 2.dp,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }

                                !hasMore -> {
                                    Text(
                                        text = stringResource(R.string.recent_end_of_list),
                                        style = MaterialTheme.typography.bodySmall,
                                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    )
                                }
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
private fun RecentEpisodeRow(
    item: RecentEpisode,
    isPlaying: Boolean,
    onPlay: () -> Unit,
    onEnqueue: () -> Unit,
    onPlayNext: () -> Unit,
    onToggleFavorite: () -> Unit,
    onToggleCompleted: () -> Unit,
    onOpenDetail: () -> Unit,
    onOpenPodcast: () -> Unit,
) {
    val episode = item.episode
    var menuOpen by remember { mutableStateOf(false) }
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onPlay)
            .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PodcastArtwork(
            url = item.podcastImageUrl,
            contentDescription = item.podcastTitle,
            modifier = Modifier
                .size(48.dp)
                .clickable(onClick = onOpenPodcast),
        )
        Column(
            modifier = Modifier.weight(1f),
            verticalArrangement = Arrangement.spacedBy(2.dp),
        ) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                if (isPlaying) {
                    Box(
                        modifier = Modifier
                            .size(8.dp)
                            .clip(CircleShape)
                            .background(MaterialTheme.colorScheme.primary),
                    )
                }
                Text(
                    text = episode.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 2,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (item.isFavorited) {
                    Icon(
                        painter = painterResource(R.drawable.ic_heart_filled),
                        contentDescription = stringResource(R.string.favorites_filter),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(12.dp),
                    )
                }
            }
            val date = formatDate(episode.publishedAt)
            val duration = formatDuration(episode.durationSeconds * 1000)
            val tail = if (date != null) " · $date · $duration" else " · $duration"
            Row(verticalAlignment = Alignment.CenterVertically) {
                Text(
                    text = item.podcastTitle,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                Text(
                    text = tail,
                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    softWrap = false,
                )
            }
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onPlay, modifier = Modifier.size(44.dp)) {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = stringResource(R.string.common_play),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(26.dp),
                )
            }
            Box {
                IconButton(onClick = { menuOpen = true }, modifier = Modifier.size(44.dp)) {
                    Icon(
                        painter = painterResource(R.drawable.ic_more_horizontal),
                        contentDescription = stringResource(R.string.action_more),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(22.dp),
                    )
                }
                DropdownMenu(
                    expanded = menuOpen,
                    onDismissRequest = { menuOpen = false },
                    shape = RoundedCornerShape(10.dp),
                    containerColor = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                ) {
                    DropdownMenuItem(
                        leadingIcon = { Icon(painterResource(R.drawable.ic_list_start), null, Modifier.size(18.dp)) },
                        text = { Text(stringResource(R.string.action_play_next), style = MaterialTheme.typography.bodySmall) },
                        onClick = { menuOpen = false; onPlayNext() },
                    )
                    DropdownMenuItem(
                        leadingIcon = { Icon(painterResource(R.drawable.ic_list_plus), null, Modifier.size(18.dp)) },
                        text = { Text(stringResource(R.string.queue_add), style = MaterialTheme.typography.bodySmall) },
                        onClick = { menuOpen = false; onEnqueue() },
                    )
                    DropdownMenuItem(
                        leadingIcon = {
                            Icon(
                                painterResource(if (item.isFavorited) R.drawable.ic_heart_filled else R.drawable.ic_heart),
                                null,
                                Modifier.size(18.dp),
                            )
                        },
                        text = {
                            Text(
                                stringResource(if (item.isFavorited) R.string.favorite_remove else R.string.favorite_add),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        },
                        onClick = { menuOpen = false; onToggleFavorite() },
                    )
                    DropdownMenuItem(
                        leadingIcon = { Icon(painterResource(R.drawable.ic_check), null, Modifier.size(18.dp)) },
                        text = {
                            Text(
                                stringResource(if (item.completed) R.string.episode_mark_unplayed else R.string.episode_mark_completed),
                                style = MaterialTheme.typography.bodySmall,
                            )
                        },
                        onClick = { menuOpen = false; onToggleCompleted() },
                    )
                    DropdownMenuItem(
                        text = { Text(stringResource(R.string.action_view_details), style = MaterialTheme.typography.bodySmall) },
                        onClick = { menuOpen = false; onOpenDetail() },
                    )
                }
            }
        }
    }
}

private const val PREFS_NAME = "mion_prefs"
private const val PODCASTS_VIEW_KEY = "mion-podcasts-view"

private enum class PodcastsViewMode(val storageValue: String) {
    LIST("list"),
    GRID("grid"),
    ;

    companion object {
        fun fromStorage(value: String?): PodcastsViewMode =
            entries.firstOrNull { it.storageValue == value } ?: LIST
    }
}

@Composable
private fun SubscriptionsScreen(
    podcasts: List<Podcast>,
    contentPadding: PaddingValues,
    onOpenPodcast: (Podcast) -> Unit,
    onOpenDiscover: () -> Unit,
) {
    val context = LocalContext.current
    val prefs = remember(context) { context.getSharedPreferences(PREFS_NAME, Context.MODE_PRIVATE) }
    var viewMode by remember {
        mutableStateOf(PodcastsViewMode.fromStorage(prefs.getString(PODCASTS_VIEW_KEY, null)))
    }
    var favoritesOnly by remember { mutableStateOf(false) }
    val displayedPodcasts = remember(podcasts, favoritesOnly) {
        if (favoritesOnly) podcasts.filter { it.isFavorited } else podcasts
    }

    fun selectViewMode(mode: PodcastsViewMode) {
        viewMode = mode
        prefs.edit().putString(PODCASTS_VIEW_KEY, mode.storageValue).apply()
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = contentPadding.calculateTopPadding()),
    ) {
        Row(
            modifier = Modifier
                .fillMaxWidth()
                .padding(start = 16.dp, end = 8.dp, top = 4.dp, bottom = 4.dp),
            verticalAlignment = Alignment.CenterVertically,
            horizontalArrangement = Arrangement.SpaceBetween,
        ) {
            Text(
                text = stringResource(R.string.subscriptions_subtitle),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                modifier = Modifier.weight(1f),
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Surface(
                    onClick = { favoritesOnly = !favoritesOnly },
                    shape = RoundedCornerShape(8.dp),
                    color = if (favoritesOnly) MaterialTheme.colorScheme.secondary else Color.Transparent,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.height(36.dp),
                ) {
                    Row(
                        modifier = Modifier.padding(horizontal = 10.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        horizontalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        Icon(
                            painter = painterResource(
                                if (favoritesOnly) R.drawable.ic_heart_filled else R.drawable.ic_heart,
                            ),
                            contentDescription = null,
                            tint = if (favoritesOnly) {
                                MaterialTheme.colorScheme.onBackground
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            modifier = Modifier.size(14.dp),
                        )
                        Text(
                            text = stringResource(R.string.favorites_filter),
                            style = MaterialTheme.typography.labelMedium,
                            color = if (favoritesOnly) {
                                MaterialTheme.colorScheme.onBackground
                            } else {
                                MaterialTheme.colorScheme.onSurfaceVariant
                            },
                            maxLines = 1,
                        )
                    }
                }
                ViewModeButton(
                    iconRes = R.drawable.ic_view_list,
                    contentDescription = stringResource(R.string.subscriptions_view_list),
                    selected = viewMode == PodcastsViewMode.LIST,
                    onClick = { selectViewMode(PodcastsViewMode.LIST) },
                )
                ViewModeButton(
                    iconRes = R.drawable.ic_view_grid,
                    contentDescription = stringResource(R.string.subscriptions_view_grid),
                    selected = viewMode == PodcastsViewMode.GRID,
                    onClick = { selectViewMode(PodcastsViewMode.GRID) },
                )
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outline)

        if (displayedPodcasts.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 32.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = stringResource(
                        if (favoritesOnly) R.string.favorites_empty_podcasts else R.string.subscriptions_empty,
                    ),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                if (!favoritesOnly) {
                    OutlinedButton(
                        onClick = onOpenDiscover,
                        shape = RoundedCornerShape(10.dp),
                    ) {
                        Text(stringResource(R.string.recent_find_podcasts))
                    }
                }
            }
        } else if (viewMode == PodcastsViewMode.LIST) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding()),
            ) {
                itemsIndexed(displayedPodcasts, key = { _, podcast -> podcast.id }) { index, podcast ->
                    PodcastListRow(
                        podcast = podcast,
                        onClick = { onOpenPodcast(podcast) },
                    )
                    if (index < displayedPodcasts.lastIndex) {
                        HorizontalDivider(
                            color = MaterialTheme.colorScheme.outline,
                            modifier = Modifier.padding(horizontal = 16.dp),
                        )
                    }
                }
                item { HorizontalDivider(color = MaterialTheme.colorScheme.outline) }
            }
        } else {
            LazyVerticalGrid(
                columns = GridCells.Adaptive(minSize = 148.dp),
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(
                    start = 16.dp,
                    end = 16.dp,
                    top = 16.dp,
                    bottom = 16.dp + contentPadding.calculateBottomPadding(),
                ),
                horizontalArrangement = Arrangement.spacedBy(16.dp),
                verticalArrangement = Arrangement.spacedBy(20.dp),
            ) {
                gridItems(displayedPodcasts, key = { it.id }) { podcast ->
                    PodcastGridTile(
                        podcast = podcast,
                        onClick = { onOpenPodcast(podcast) },
                    )
                }
            }
        }
    }
}

@Composable
private fun ViewModeButton(
    iconRes: Int,
    contentDescription: String,
    selected: Boolean,
    onClick: () -> Unit,
) {
    IconButton(onClick = onClick) {
        Box(
            modifier = Modifier
                .size(32.dp)
                .clip(RoundedCornerShape(6.dp))
                .background(if (selected) MaterialTheme.colorScheme.secondary else Color.Transparent),
            contentAlignment = Alignment.Center,
        ) {
            Icon(
                painter = painterResource(iconRes),
                contentDescription = contentDescription,
                tint = if (selected) {
                    MaterialTheme.colorScheme.onBackground
                } else {
                    MaterialTheme.colorScheme.onSurfaceVariant
                },
                modifier = Modifier.size(18.dp),
            )
        }
    }
}

@Composable
private fun PodcastListRow(
    podcast: Podcast,
    onClick: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick)
            .padding(horizontal = 16.dp, vertical = 14.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        PodcastArtwork(
            url = podcast.imageUrl,
            contentDescription = null,
            modifier = Modifier.size(48.dp),
        )
        Column(modifier = Modifier.weight(1f)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(6.dp),
            ) {
                Text(
                    text = podcast.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (podcast.isFavorited) {
                    Icon(
                        painter = painterResource(R.drawable.ic_heart_filled),
                        contentDescription = stringResource(R.string.favorites_filter),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(12.dp),
                    )
                }
            }
            podcast.author?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun PodcastGridTile(
    podcast: Podcast,
    onClick: () -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onClick),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        PodcastArtwork(
            url = podcast.imageUrl,
            contentDescription = null,
            modifier = Modifier
                .fillMaxWidth()
                .aspectRatio(1f),
        )
        Column(verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Row(
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(4.dp),
            ) {
                Text(
                    text = podcast.title,
                    style = MaterialTheme.typography.titleSmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                    modifier = Modifier.weight(1f, fill = false),
                )
                if (podcast.isFavorited) {
                    Icon(
                        painter = painterResource(R.drawable.ic_heart_filled),
                        contentDescription = stringResource(R.string.favorites_filter),
                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                        modifier = Modifier.size(12.dp),
                    )
                }
            }
            podcast.author?.let {
                Text(
                    text = it,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
    }
}

@Composable
private fun PodcastScreen(
    episodes: List<Episode>,
    selectedEpisodeId: Long?,
    contentPadding: PaddingValues,
    onSelectEpisode: (Episode) -> Unit,
    onEnqueue: (Long) -> Unit,
) {
    LazyColumn(
        modifier = Modifier.fillMaxSize(),
        contentPadding = PaddingValues(
            top = contentPadding.calculateTopPadding(),
            bottom = contentPadding.calculateBottomPadding(),
        ),
    ) {
        if (episodes.isEmpty()) {
            item {
                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                Text(
                    text = stringResource(R.string.common_no_episodes),
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(16.dp),
                )
            }
        } else {
            item { HorizontalDivider(color = MaterialTheme.colorScheme.outline) }
            itemsIndexed(episodes, key = { _, episode -> episode.id }) { index, episode ->
                EpisodeRow(
                    episode = episode,
                    isPlaying = episode.id == selectedEpisodeId,
                    onPlay = { onSelectEpisode(episode) },
                    onEnqueue = { onEnqueue(episode.id) },
                )
                if (index < episodes.lastIndex) {
                    HorizontalDivider(
                        color = MaterialTheme.colorScheme.outline,
                        modifier = Modifier.padding(horizontal = 16.dp),
                    )
                }
            }
            item { HorizontalDivider(color = MaterialTheme.colorScheme.outline) }
        }
    }
}

@Composable
private fun EpisodeRow(
    episode: Episode,
    isPlaying: Boolean,
    onPlay: () -> Unit,
    onEnqueue: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(onClick = onPlay)
            .padding(start = 16.dp, end = 8.dp, top = 12.dp, bottom = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        Box(
            modifier = Modifier
                .size(8.dp)
                .clip(CircleShape)
                .background(if (isPlaying) MaterialTheme.colorScheme.primary else Color.Transparent),
        )
        Column(modifier = Modifier.weight(1f)) {
            Text(
                text = episode.title,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
            val date = formatDate(episode.publishedAt)
            val duration = formatDuration(episode.durationSeconds * 1000)
            val meta = if (date != null) "$date · $duration" else duration
            Text(
                text = meta,
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }
        Row(verticalAlignment = Alignment.CenterVertically) {
            IconButton(onClick = onPlay, modifier = Modifier.size(44.dp)) {
                Icon(
                    imageVector = Icons.Default.PlayArrow,
                    contentDescription = stringResource(R.string.common_play),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(26.dp),
                )
            }
            IconButton(onClick = onEnqueue, modifier = Modifier.size(44.dp)) {
                Icon(
                    painter = painterResource(R.drawable.ic_list_plus),
                    contentDescription = stringResource(R.string.queue_add),
                    tint = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.size(22.dp),
                )
            }
        }
    }
}

private fun formatDate(epochMs: Long): String? {
    if (epochMs <= 0) return null
    return SimpleDateFormat("yyyy/MM/dd", Locale.getDefault()).format(Date(epochMs))
}

@Composable
private fun MionBottomBar(
    currentRoute: NavKey,
    isPlaying: Boolean,
    hasActiveEpisode: Boolean,
    onSelect: (NavKey) -> Unit,
    onOpenPlayer: () -> Unit,
) {
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .background(MaterialTheme.colorScheme.background)
            .windowInsetsPadding(
                WindowInsets.navigationBars.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom),
            )
            .padding(top = 6.dp, bottom = 4.dp),
        horizontalArrangement = Arrangement.SpaceEvenly,
        verticalAlignment = Alignment.CenterVertically,
    ) {
        leftBottomTabs.forEach { tab ->
            BottomTabItem(
                tab = tab,
                selected = currentRoute == tab.route,
                onClick = { onSelect(tab.route) },
                modifier = Modifier.weight(1f),
            )
        }
        Box(
            modifier = Modifier.weight(1f),
            contentAlignment = Alignment.Center,
        ) {
            Box(
                modifier = Modifier
                    .size(44.dp)
                    .clip(CircleShape)
                    .background(
                        if (hasActiveEpisode) {
                            MaterialTheme.colorScheme.primary
                        } else {
                            MaterialTheme.colorScheme.surfaceVariant
                        },
                    )
                    .clickable(onClick = onOpenPlayer),
                contentAlignment = Alignment.Center,
            ) {
                if (isPlaying) {
                    Icon(
                        painter = painterResource(R.drawable.ic_pause),
                        contentDescription = stringResource(R.string.nav_open_player_playing),
                        tint = MaterialTheme.colorScheme.onPrimary,
                        modifier = Modifier.size(22.dp),
                    )
                } else {
                    Icon(
                        imageVector = Icons.Default.PlayArrow,
                        contentDescription = stringResource(R.string.nav_open_player),
                        tint = if (hasActiveEpisode) {
                            MaterialTheme.colorScheme.onPrimary
                        } else {
                            MaterialTheme.colorScheme.onBackground
                        },
                        modifier = Modifier.size(26.dp),
                    )
                }
            }
        }
        rightBottomTabs.forEach { tab ->
            BottomTabItem(
                tab = tab,
                selected = currentRoute == tab.route,
                onClick = { onSelect(tab.route) },
                modifier = Modifier.weight(1f),
            )
        }
    }
}

@Composable
private fun BottomTabItem(
    tab: BottomTab,
    selected: Boolean,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    val tint = if (selected) {
        MaterialTheme.colorScheme.onBackground
    } else {
        MaterialTheme.colorScheme.onSurfaceVariant
    }
    Column(
        modifier = modifier
            .selectable(
                selected = selected,
                role = Role.Tab,
                onClick = onClick,
            )
            .padding(vertical = 2.dp),
        horizontalAlignment = Alignment.CenterHorizontally,
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Box(
            modifier = Modifier
                .width(48.dp)
                .height(28.dp)
                .clip(RoundedCornerShape(14.dp))
                .background(
                    if (selected) MaterialTheme.colorScheme.surfaceVariant else Color.Transparent,
                ),
            contentAlignment = Alignment.Center,
        ) {
            when {
                tab.icon != null -> Icon(
                    imageVector = tab.icon,
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(22.dp),
                )

                tab.iconRes != null -> Icon(
                    painter = painterResource(tab.iconRes),
                    contentDescription = null,
                    tint = tint,
                    modifier = Modifier.size(20.dp),
                )
            }
        }
        Text(
            text = stringResource(tab.labelRes),
            style = MaterialTheme.typography.labelSmall,
            color = tint,
            maxLines = 1,
        )
    }
}

@Composable
private fun PlayerBar(
    episode: Episode,
    isPlaying: Boolean,
    positionMs: Long,
    durationMs: Long,
    applyBottomInset: Boolean,
    onTogglePlay: () -> Unit,
    onOpenSheet: () -> Unit,
) {
    Surface(
        color = MaterialTheme.colorScheme.surface,
        contentColor = MaterialTheme.colorScheme.onSurface,
        modifier = Modifier.fillMaxWidth(),
    ) {
        Column(
            modifier = if (applyBottomInset) {
                Modifier.windowInsetsPadding(
                    WindowInsets.navigationBars.only(WindowInsetsSides.Horizontal + WindowInsetsSides.Bottom),
                )
            } else {
                Modifier
            },
        ) {
            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
            Row(
                modifier = Modifier
                    .fillMaxWidth()
                    .clickable(onClick = onOpenSheet)
                    .padding(start = 16.dp, end = 8.dp, top = 10.dp, bottom = 10.dp),
                verticalAlignment = Alignment.CenterVertically,
                horizontalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Column(modifier = Modifier.weight(1f)) {
                    Text(
                        text = episode.title,
                        maxLines = 1,
                        overflow = TextOverflow.Ellipsis,
                        style = MaterialTheme.typography.bodyMedium,
                    )
                    Text(
                        text = "${formatDuration(positionMs)} / ${formatDuration(durationMs)}",
                        style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                IconButton(onClick = onTogglePlay) {
                    if (isPlaying) {
                        Icon(
                            painter = painterResource(R.drawable.ic_pause),
                            contentDescription = stringResource(R.string.common_pause),
                            modifier = Modifier.size(22.dp),
                        )
                    } else {
                        Icon(
                            imageVector = Icons.Default.PlayArrow,
                            contentDescription = stringResource(R.string.common_play),
                            modifier = Modifier.size(26.dp),
                        )
                    }
                }
            }
        }
    }
}

private fun formatDuration(ms: Long): String {
    val totalSeconds = ms.coerceAtLeast(0) / 1000
    val hours = totalSeconds / 3600
    val minutes = (totalSeconds % 3600) / 60
    val seconds = totalSeconds % 60
    return if (hours > 0) "%d:%02d:%02d".format(hours, minutes, seconds) else "%d:%02d".format(minutes, seconds)
}
