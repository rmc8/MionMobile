package com.rmc8.mionmobile

import android.content.Intent
import android.os.Build
import android.os.Bundle
import androidx.activity.compose.LocalActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.isSystemInDarkTheme
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.safeDrawing
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DrawerValue
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalDrawerSheet
import androidx.compose.material3.ModalNavigationDrawer
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.TopAppBar
import androidx.compose.material3.TopAppBarDefaults
import androidx.compose.material3.rememberDrawerState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.rememberNavBackStack
import com.rmc8.mionmobile.ui.DrawerContent
import com.rmc8.mionmobile.ui.MionBottomBar
import com.rmc8.mionmobile.ui.PlayerBar
import com.rmc8.mionmobile.ui.PlayerSheet
import com.rmc8.mionmobile.ui.ThemeMode
import com.rmc8.mionmobile.ui.theme.MionMobileTheme
import kotlinx.coroutines.launch

class MainActivity : FragmentActivity() {
    private var pendingIntent by mutableStateOf<Intent?>(null)

    override fun onNewIntent(intent: Intent) {
        super.onNewIntent(intent)
        setIntent(intent)
        pendingIntent = intent
    }

    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        super.onCreate(savedInstanceState)
        pendingIntent = intent
        setContent {
            val viewModel: MainViewModel = viewModel()
            val themeMode by viewModel.themeMode.collectAsStateWithLifecycle()
            val accentColor by viewModel.accentColor.collectAsStateWithLifecycle()
            val biometricLockEnabled by viewModel.biometricLockEnabled.collectAsStateWithLifecycle()
            val darkTheme = when (themeMode) {
                ThemeMode.SYSTEM -> isSystemInDarkTheme()
                ThemeMode.LIGHT -> false
                ThemeMode.DARK -> true
            }
            MionMobileTheme(darkTheme = darkTheme, accentColor = accentColor) {
                BiometricLockGate(
                    activity = this@MainActivity,
                    lockEnabled = biometricLockEnabled,
                ) {
                    MionMobileApp(
                        viewModel = viewModel,
                        incomingIntent = pendingIntent,
                        onConsumedIntent = { pendingIntent = null },
                    )
                }
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MionMobileApp(
    viewModel: MainViewModel = viewModel(),
    incomingIntent: Intent? = null,
    onConsumedIntent: () -> Unit = {},
) {
    val podcasts by viewModel.podcasts.collectAsStateWithLifecycle()
    val optimisticPodcasts by viewModel.optimisticPodcasts.collectAsStateWithLifecycle()
    val optimisticUnsubscribedIds by viewModel.optimisticUnsubscribedIds.collectAsStateWithLifecycle()
    val selectedEpisode by viewModel.selectedEpisode.collectAsStateWithLifecycle()
    val currentEpisodeView by viewModel.currentEpisodeView.collectAsStateWithLifecycle()
    val episodeBookmarks by viewModel.episodeBookmarks.collectAsStateWithLifecycle()
    val episodeChapters by viewModel.episodeChapters.collectAsStateWithLifecycle()
    val playbackSettings by viewModel.playbackSettings.collectAsStateWithLifecycle()
    val stats by viewModel.stats.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val queueItems by viewModel.queue.collectAsStateWithLifecycle()
    val autoPlay by viewModel.autoPlay.collectAsStateWithLifecycle()
    val playlists by viewModel.playlists.collectAsStateWithLifecycle()
    val mionServerUrl by viewModel.mionServerUrl.collectAsStateWithLifecycle()
    val mionSyncing by viewModel.mionSyncing.collectAsStateWithLifecycle()

    val visiblePodcasts = remember(podcasts, optimisticPodcasts, optimisticUnsubscribedIds) {
        val realFiltered = podcasts.filter { it.id !in optimisticUnsubscribedIds }
        val realUrls = realFiltered.mapTo(mutableSetOf()) { it.feedUrl }
        val pending = optimisticPodcasts.values.filter { it.feedUrl !in realUrls }
        (realFiltered + pending).sortedBy { it.title.lowercase() }
    }
    val selectedPodcast = remember(selectedEpisode, visiblePodcasts) {
        selectedEpisode?.let { ep -> visiblePodcasts.firstOrNull { it.id == ep.podcastId } }
    }

    val context = LocalContext.current
    val lifecycleOwner = LocalLifecycleOwner.current
    DisposableEffect(lifecycleOwner, viewModel) {
        val observer = LifecycleEventObserver { _, event ->
            when (event) {
                Lifecycle.Event.ON_START -> viewModel.startMionEventStream()
                Lifecycle.Event.ON_STOP -> viewModel.stopMionEventStream()
                else -> Unit
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose {
            lifecycleOwner.lifecycle.removeObserver(observer)
            viewModel.stopMionEventStream()
        }
    }
    val player = rememberPlayerController(viewModel, selectedEpisode, podcasts, playbackSettings)
    LaunchedEffect(selectedEpisode?.id) { viewModel.loadEpisodeChapters(selectedEpisode) }
    var playerSheetOpen by remember { mutableStateOf(false) }
    val launchers = rememberMionFileLaunchers(viewModel)

    fun togglePlayPause() {
        if (selectedEpisode == null || player.mediaController == null) {
            playerSheetOpen = true
            return
        }
        player.togglePlayPause()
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

    MionIncomingIntentEffect(
        intent = incomingIntent,
        viewModel = viewModel,
        backStack = backStack,
        onSelectTopLevel = ::selectTopLevel,
        onConsumed = onConsumedIntent,
    )
    MionClipboardSubscriptionEffect(
        context = context,
        podcasts = podcasts,
        viewModel = viewModel,
        snackbarHostState = snackbarHostState,
    )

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
                                    is TranscriptRoute -> stringResource(R.string.transcript_title)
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
                            isPlaying = player.isPlaying,
                            positionMs = player.positionMs,
                            durationMs = player.durationMs,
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
                            isPlaying = player.isPlaying,
                            hasActiveEpisode = selectedEpisode != null,
                            onSelect = ::selectTopLevel,
                            onTogglePlay = ::togglePlayPause,
                            onOpenPlayer = { playerSheetOpen = true },
                        )
                    }
                }
            },
        ) { innerPadding ->
            MionNavHost(
                viewModel = viewModel,
                backStack = backStack,
                podcasts = podcasts,
                visiblePodcasts = visiblePodcasts,
                player = player,
                launchers = launchers,
                onSelectTopLevel = ::selectTopLevel,
                contentPadding = innerPadding,
            )
        }
    }

    val pipActivity = LocalActivity.current
    if (playerSheetOpen) {
        LaunchedEffect(selectedEpisode?.id) {
            selectedEpisode?.id?.let(viewModel::loadEpisodeDetail)
        }
        PlayerSheet(
            episode = selectedEpisode,
            podcastTitle = selectedPodcast?.title,
            podcastImageUrl = selectedPodcast?.imageUrl,
            isPlaying = player.isPlaying,
            positionMs = player.positionMs,
            durationMs = player.durationMs,
            playbackSpeed = player.playbackSpeed,
            skipBackSeconds = playbackSettings.skipBackSeconds,
            skipForwardSeconds = playbackSettings.skipForwardSeconds,
            autoPlay = autoPlay,
            queueItems = queueItems,
            bookmarks = episodeBookmarks,
            chapters = episodeChapters,
            sleepTimerRemainingSeconds = player.sleepTimerRemainingSeconds,
            sleepAtEpisodeEnd = player.sleepAtEpisodeEnd,
            onDismiss = { playerSheetOpen = false },
            onTogglePlay = ::togglePlayPause,
            onSeekTo = player::seekTo,
            onSkipBy = player::skipBy,
            onSkipPrevious = { player.seekTo(0L) },
            onSkipNext = {
                val next = queueItems.firstOrNull { it.episode.id != selectedEpisode?.id }
                    ?: queueItems.firstOrNull()
                if (next != null) {
                    viewModel.playEpisodeAt(next.episode)
                    viewModel.removeFromQueue(next.episode.id, showMessage = false)
                }
            },
            onToggleAutoPlay = viewModel::toggleAutoPlay,
            onPlayQueueItem = viewModel::playEpisodeAt,
            onPlayQueueItemFromStart = { ep -> viewModel.playEpisodeAt(ep, startPositionMs = 0L) },
            onMoveQueueItem = viewModel::moveQueueItem,
            onRemoveQueueItem = { id -> viewModel.removeFromQueue(id) },
            onDeleteBookmark = { bmId ->
                selectedEpisode?.id?.let { epId -> viewModel.deleteBookmark(epId, bmId) }
            },
            onSetSpeed = player::setSpeed,
            onSetSleepTimerMinutes = player::setSleepTimerMinutes,
            onSetSleepAtEpisodeEnd = { player.toggleSleepAtEpisodeEnd() },
            onQuickBookmark = {
                selectedEpisode?.let { ep ->
                    viewModel.addBookmark(ep.id, player.positionMs / 1000L, "")
                }
            },
            onOpenNewEpisodes = { selectTopLevel(NewEpisodesRoute) },
            onOpenEpisode = { epId -> backStack.add(EpisodeRoute(epId)) },
            onOpenPodcast = { podId -> backStack.add(PodcastRoute(podId)) },
            mediaController = player.mediaController,
            onEnterPip = {
                if (pipActivity != null && android.os.Build.VERSION.SDK_INT >= android.os.Build.VERSION_CODES.O) {
                    runCatching { pipActivity.enterPictureInPictureMode(pipParams()) }
                }
            },
        )
    }
}

internal fun pipParams(): android.app.PictureInPictureParams =
    android.app.PictureInPictureParams.Builder()
        .setAspectRatio(android.util.Rational(16, 9))
        .build()
