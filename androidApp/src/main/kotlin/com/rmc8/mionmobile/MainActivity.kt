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
import com.google.mlkit.vision.barcode.common.Barcode
import com.google.mlkit.vision.codescanner.GmsBarcodeScannerOptions
import com.google.mlkit.vision.codescanner.GmsBarcodeScanning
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
import com.rmc8.mionmobile.ui.AccentColor
import com.rmc8.mionmobile.ui.AppLanguage
import com.rmc8.mionmobile.ui.BottomTab
import com.rmc8.mionmobile.ui.DrawerContent
import com.rmc8.mionmobile.ui.DrawerItem
import com.rmc8.mionmobile.ui.HostsScreen
import com.rmc8.mionmobile.ui.MionBottomBar
import com.rmc8.mionmobile.ui.NewEpisodesScreen
import com.rmc8.mionmobile.ui.PlayerBar
import com.rmc8.mionmobile.ui.PlaylistDetailScreen
import com.rmc8.mionmobile.ui.SubscriptionsScreen
import com.rmc8.mionmobile.ui.formatDurationMs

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
private data class PlaylistRoute(val playlistId: Long) : NavKey

@Serializable
private data object SettingsRoute : NavKey

@Serializable
private data class PodcastRoute(val podcastId: Long) : NavKey

@Serializable
private data class EpisodeRoute(val episodeId: Long) : NavKey

private val leftBottomTabs = listOf(
    BottomTab(NewEpisodesRoute, R.string.nav_new, icon = Icons.Default.Home),
    BottomTab(SubscriptionsRoute, R.string.nav_podcasts, iconRes = R.drawable.ic_library),
)

private val rightBottomTabs = listOf(
    BottomTab(DiscoverRoute, R.string.nav_discover, icon = Icons.Default.Search),
    BottomTab(QueueRoute, R.string.nav_queue, iconRes = R.drawable.ic_queue),
)

private val topLevelRoutes: Set<NavKey> = (leftBottomTabs + rightBottomTabs).map { it.route }.toSet()

private val drawerItems = listOf(
    DrawerItem(StatsRoute, R.string.nav_stats, iconRes = R.drawable.ic_bar_chart),
    DrawerItem(HistoryRoute, R.string.nav_history, iconRes = R.drawable.ic_history),
    DrawerItem(HostsRoute, R.string.nav_hosts, iconRes = R.drawable.ic_users),
    DrawerItem(BookmarksRoute, R.string.nav_bookmarks, iconRes = R.drawable.ic_bookmark),
    DrawerItem(PlaylistsRoute, R.string.nav_playlists, iconRes = R.drawable.ic_playlist),
    DrawerItem(SettingsRoute, R.string.nav_settings, icon = Icons.Default.Settings),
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
            val accentColor by viewModel.accentColor.collectAsStateWithLifecycle()
            val darkTheme = when (themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            MionMobileTheme(darkTheme = darkTheme, accentColor = accentColor) {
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
    val playlistEpisodes by viewModel.playlistEpisodes.collectAsStateWithLifecycle()
    val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
    val accentColor by viewModel.accentColor.collectAsStateWithLifecycle()
    val playbackSettings by viewModel.playbackSettings.collectAsStateWithLifecycle()
    val mionServerUrl by viewModel.mionServerUrl.collectAsStateWithLifecycle()
    val mionApiKey by viewModel.mionApiKey.collectAsStateWithLifecycle()
    val mionTesting by viewModel.mionTesting.collectAsStateWithLifecycle()
    val mionSyncing by viewModel.mionSyncing.collectAsStateWithLifecycle()
    val mionConnectionStatus by viewModel.mionConnectionStatus.collectAsStateWithLifecycle()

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
    var playlistPickerEpisodeId by remember { mutableStateOf<Long?>(null) }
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

    val exportSqliteLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri ->
        if (uri != null) {
            val ok = runCatching {
                context.contentResolver.openOutputStream(uri)?.use { out ->
                    viewModel.copyDatabaseTo(out)
                } ?: false
            }.getOrDefault(false)
            viewModel.notifySqliteExported(ok)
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
        val nextPlaying = !active.playWhenReady
        active.playWhenReady = nextPlaying
        isPlaying = nextPlaying
        if (!nextPlaying) {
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
                    statsRoute = StatsRoute,
                    items = drawerItems,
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
                                    is PlaylistRoute -> playlists.firstOrNull { it.id == currentRoute.playlistId }?.name ?: stringResource(R.string.nav_playlists)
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
                            if (mionServerUrl.isNotBlank()) {
                                IconButton(
                                    onClick = { backStack.add(SettingsRoute) },
                                ) {
                                    Icon(
                                        painter = painterResource(R.drawable.ic_cloud_check),
                                        contentDescription = stringResource(R.string.settings_mion_server),
                                        tint = if (mionSyncing) {
                                            MaterialTheme.colorScheme.primary
                                        } else {
                                            MaterialTheme.colorScheme.onSurfaceVariant
                                        },
                                        modifier = Modifier.size(20.dp),
                                    )
                                }
                            }
                            IconButton(
                                onClick = {
                                    viewModel.refreshStats()
                                    scope.launch { drawerState.open() }
                                },
                            ) {
                                Icon(
                                    painter = painterResource(R.drawable.ic_menu),
                                    contentDescription = stringResource(R.string.nav_profile_menu),
                                    modifier = Modifier.size(22.dp),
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
                            showPlayToggle = !isTopLevel,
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
                            leftTabs = leftBottomTabs,
                            rightTabs = rightBottomTabs,
                            isPlaying = isPlaying,
                            hasActiveEpisode = selectedEpisode != null,
                            onSelect = ::selectTopLevel,
                            onTogglePlay = ::togglePlayPause,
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
                            swipeRightAction = playbackSettings.swipeRightAction,
                            swipeLeftAction = playbackSettings.swipeLeftAction,
                            contentPadding = innerPadding,
                            onLoadMore = viewModel::loadMoreRecentEpisodes,
                            onPlayEpisode = viewModel::selectEpisode,
                            onEnqueue = { id -> viewModel.enqueueEpisode(id) },
                            onPlayNext = { id -> viewModel.enqueueEpisode(id, playNext = true) },
                            onToggleFavorite = { item ->
                                viewModel.toggleEpisodeFavorite(item.episode.id, item.episode.podcastId, item.isFavorited)
                            },
                            onToggleCompleted = { item -> viewModel.toggleRecentEpisodeCompleted(item) },
                            onAddToPlaylist = { epId ->
                                viewModel.refreshPlaylists()
                                playlistPickerEpisodeId = epId
                            },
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
                        HostsScreen(
                            podcasts = podcasts,
                            contentPadding = innerPadding,
                            onOpenPodcast = { podId -> backStack.add(PodcastRoute(podId)) },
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
                            onOpenPlaylist = { id -> backStack.add(PlaylistRoute(id)) },
                        )
                    }
                    entry<PlaylistRoute> { route ->
                        LaunchedEffect(route.playlistId) {
                            viewModel.refreshPlaylists()
                            viewModel.loadPlaylistEpisodes(route.playlistId)
                        }
                        PlaylistDetailScreen(
                            episodes = playlistEpisodes,
                            selectedEpisodeId = selectedEpisode?.id,
                            contentPadding = innerPadding,
                            onPlay = { ep -> viewModel.playEpisodeAt(ep) },
                            onOpenEpisode = { epId -> backStack.add(EpisodeRoute(epId)) },
                            onRemove = { epId -> viewModel.removeFromPlaylist(route.playlistId, epId) },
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
                        val currentLanguage = remember(context) {
                            if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                val lm = context.getSystemService(android.app.LocaleManager::class.java)
                                AppLanguage.fromTag(lm?.applicationLocales?.toLanguageTags()?.substringBefore(','))
                            } else {
                                AppLanguage.SYSTEM
                            }
                        }
                        SettingsScreen(
                            themeMode = themeMode,
                            accentColor = accentColor,
                            currentLanguage = currentLanguage,
                            playbackSettings = playbackSettings,
                            autoPlay = autoPlay,
                            downloadCount = downloads.size,
                            downloadBytes = downloads.values.sumOf { it.sizeBytes },
                            dbBytes = viewModel.databaseSizeBytes(),
                            podcastCount = podcasts.size,
                            episodeCount = stats.episodeCount,
                            mionServerUrl = mionServerUrl,
                            mionApiKey = mionApiKey,
                            mionTesting = mionTesting,
                            mionSyncing = mionSyncing,
                            mionConnectionStatus = mionConnectionStatus,
                            contentPadding = innerPadding,
                            onSelectTheme = viewModel::setThemeMode,
                            onSelectAccent = viewModel::setAccentColor,
                            onSelectLanguage = { lang ->
                                if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.TIRAMISU) {
                                    val lm = context.getSystemService(android.app.LocaleManager::class.java)
                                    lm?.applicationLocales = if (lang == AppLanguage.SYSTEM) {
                                        android.os.LocaleList.getEmptyLocaleList()
                                    } else {
                                        android.os.LocaleList.forLanguageTags(lang.tag)
                                    }
                                }
                            },
                            onUpdatePlaybackSettings = { next ->
                                viewModel.updatePlaybackSettings(next)
                                setSpeed(next.defaultSpeed)
                            },
                            onToggleAutoPlay = viewModel::toggleAutoPlay,
                            onClearDownloads = viewModel::clearAllDownloads,
                            onExportOpml = { exportOpmlLauncher.launch("mion-subscriptions.opml") },
                            onImportOpml = { importOpmlLauncher.launch(arrayOf("*/*")) },
                            onExportSqliteBackup = { exportSqliteLauncher.launch("mion-backup.db") },
                            onTestMionConnection = viewModel::saveAndTestMionServer,
                            onSyncMionSubscriptions = viewModel::syncSubscriptionsFromMion,
                            onScanMionQr = {
                                val options = GmsBarcodeScannerOptions.Builder()
                                    .setBarcodeFormats(Barcode.FORMAT_QR_CODE)
                                    .enableAutoZoom()
                                    .build()
                                GmsBarcodeScanning.getClient(context, options)
                                    .startScan()
                                    .addOnSuccessListener { barcode ->
                                        val raw = barcode.rawValue
                                        if (raw != null) {
                                            viewModel.applyMionQrPayload(raw)
                                        }
                                    }
                                    .addOnFailureListener {
                                        viewModel.notifyQrScanFailed()
                                    }
                            },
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
                            swipeRightAction = playbackSettings.swipeRightAction,
                            swipeLeftAction = playbackSettings.swipeLeftAction,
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
                            onAddToPlaylist = { epId ->
                                viewModel.refreshPlaylists()
                                playlistPickerEpisodeId = epId
                            },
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

    playlistPickerEpisodeId?.let { targetEpisodeId ->
        androidx.compose.material3.AlertDialog(
            onDismissRequest = { playlistPickerEpisodeId = null },
            containerColor = MaterialTheme.colorScheme.surface,
            title = { Text(stringResource(R.string.playlist_pick_title)) },
            text = {
                if (playlists.isEmpty()) {
                    Text(
                        text = stringResource(R.string.empty_playlists_desc),
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                } else {
                    Column {
                        playlists.forEach { playlist ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .clickable {
                                        viewModel.addToPlaylist(playlist.id, targetEpisodeId)
                                        playlistPickerEpisodeId = null
                                    }
                                    .padding(vertical = 12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                                horizontalArrangement = Arrangement.SpaceBetween,
                            ) {
                                Text(
                                    text = playlist.name,
                                    style = MaterialTheme.typography.bodyMedium,
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                Text(
                                    text = stringResource(R.string.common_episode_count, playlist.episodeCount),
                                    style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                )
                            }
                        }
                    }
                }
            },
            confirmButton = {
                TextButton(onClick = { playlistPickerEpisodeId = null }) {
                    Text(stringResource(R.string.common_close))
                }
            },
        )
    }

    if (playerSheetOpen) {
        LaunchedEffect(selectedEpisode?.id) {
            selectedEpisode?.id?.let(viewModel::loadEpisodeDetail)
        }
        PlayerSheet(
            episode = selectedEpisode,
            podcastTitle = selectedPodcast?.title,
            podcastImageUrl = selectedPodcast?.imageUrl,
            isPlaying = isPlaying,
            positionMs = positionMs,
            durationMs = durationMs,
            playbackSpeed = playbackSpeed,
            skipBackSeconds = playbackSettings.skipBackSeconds,
            skipForwardSeconds = playbackSettings.skipForwardSeconds,
            autoPlay = autoPlay,
            queueItems = queueItems,
            bookmarks = episodeBookmarks,
            sleepTimerRemainingSeconds = sleepTimerRemainingSeconds,
            sleepAtEpisodeEnd = sleepAtEpisodeEnd,
            onDismiss = { playerSheetOpen = false },
            onTogglePlay = ::togglePlayPause,
            onSeekTo = ::seekTo,
            onSkipBy = ::skipBy,
            onSkipPrevious = { seekTo(0L) },
            onSkipNext = {
                val next = queueItems.firstOrNull { it.episode.id != selectedEpisode?.id }
                    ?: queueItems.firstOrNull()
                if (next != null) {
                    viewModel.selectEpisode(next.episode)
                    viewModel.removeFromQueue(next.episode.id, showMessage = false)
                }
            },
            onToggleAutoPlay = viewModel::toggleAutoPlay,
            onPlayQueueItem = { ep -> viewModel.selectEpisode(ep) },
            onMoveQueueItem = viewModel::moveQueueItem,
            onRemoveQueueItem = { id -> viewModel.removeFromQueue(id) },
            onDeleteBookmark = { bmId ->
                selectedEpisode?.id?.let { epId -> viewModel.deleteBookmark(epId, bmId) }
            },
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
            onOpenEpisode = { epId -> backStack.add(EpisodeRoute(epId)) },
            onOpenPodcast = { podId -> backStack.add(PodcastRoute(podId)) },
        )
    }
}

