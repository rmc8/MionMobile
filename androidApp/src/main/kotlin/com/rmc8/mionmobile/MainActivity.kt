package com.rmc8.mionmobile

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import android.os.Build
import android.os.Bundle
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
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.fragment.app.FragmentActivity
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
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
import com.rmc8.mionmobile.ui.SemanticSearchScreen
import com.rmc8.mionmobile.ui.SettingsScreen
import com.rmc8.mionmobile.ui.StatsScreen
import com.rmc8.mionmobile.ui.TranscriptScreen
import com.rmc8.mionmobile.ui.ThemeMode
import com.rmc8.mionmobile.ui.theme.MionMobileTheme
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.filter
import kotlinx.coroutines.launch
import com.rmc8.mionmobile.ui.AccentColor
import com.rmc8.mionmobile.ui.AppLanguage
import com.rmc8.mionmobile.ui.DrawerContent
import com.rmc8.mionmobile.ui.HostsScreen
import com.rmc8.mionmobile.ui.MionBottomBar
import com.rmc8.mionmobile.ui.NewEpisodesScreen
import com.rmc8.mionmobile.ui.PlayerBar
import com.rmc8.mionmobile.ui.PlaylistDetailScreen
import com.rmc8.mionmobile.ui.SubscriptionsScreen
import com.rmc8.mionmobile.ui.formatDurationMs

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
    val gpodderServerUrl by viewModel.gpodderServerUrl.collectAsStateWithLifecycle()
    val gpodderUsername by viewModel.gpodderUsername.collectAsStateWithLifecycle()
    val gpodderSecret by viewModel.gpodderSecret.collectAsStateWithLifecycle()
    val gpodderDeviceId by viewModel.gpodderDeviceId.collectAsStateWithLifecycle()
    val gpodderSyncing by viewModel.gpodderSyncing.collectAsStateWithLifecycle()
    val gpodderStatus by viewModel.gpodderStatus.collectAsStateWithLifecycle()
    val biometricLockEnabled by viewModel.biometricLockEnabled.collectAsStateWithLifecycle()
    val backgroundSyncEnabled by viewModel.backgroundSyncEnabled.collectAsStateWithLifecycle()
    val wifiOnlySync by viewModel.wifiOnlySync.collectAsStateWithLifecycle()
    val connectionSettings by viewModel.connectionSettings.collectAsStateWithLifecycle()
    val transcriptLoading by viewModel.transcriptLoading.collectAsStateWithLifecycle()
    val transcript by viewModel.transcript.collectAsStateWithLifecycle()
    val transcriptError by viewModel.transcriptError.collectAsStateWithLifecycle()
    val semanticResults by viewModel.semanticResults.collectAsStateWithLifecycle()
    val semanticAnswer by viewModel.semanticAnswer.collectAsStateWithLifecycle()
    val semanticLoading by viewModel.semanticLoading.collectAsStateWithLifecycle()
    val semanticError by viewModel.semanticError.collectAsStateWithLifecycle()
    val mionStats by viewModel.mionStats.collectAsStateWithLifecycle()
    val mionStatsLoading by viewModel.mionStatsLoading.collectAsStateWithLifecycle()
    val mionStatsError by viewModel.mionStatsError.collectAsStateWithLifecycle()
    val podcastSettings by viewModel.podcastSettings.collectAsStateWithLifecycle()
    val autoDownloadEnabled by viewModel.autoDownloadEnabled.collectAsStateWithLifecycle()
    val autoDownloadWifiOnly by viewModel.autoDownloadWifiOnly.collectAsStateWithLifecycle()
    val autoDeletePlayed by viewModel.autoDeletePlayed.collectAsStateWithLifecycle()
    val autoBackupEnabled by viewModel.autoBackupEnabled.collectAsStateWithLifecycle()
    val pausedDownloadIds by viewModel.pausedDownloadIds.collectAsStateWithLifecycle()
    val downloadLimitCount by viewModel.downloadLimitCount.collectAsStateWithLifecycle()
    val downloadLimitMb by viewModel.downloadLimitMb.collectAsStateWithLifecycle()
    val yearReview by viewModel.yearReview.collectAsStateWithLifecycle()
    val podcastTags by viewModel.podcastTags.collectAsStateWithLifecycle()
    val podcastFolder by viewModel.podcastFolder.collectAsStateWithLifecycle()
    val folders by viewModel.folders.collectAsStateWithLifecycle()
    val newEpisodeNotify by viewModel.newEpisodeNotify.collectAsStateWithLifecycle()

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
    val player = rememberPlayerController(viewModel, selectedEpisode, podcasts, playbackSettings)
    var playerSheetOpen by remember { mutableStateOf(false) }
    var playlistPickerEpisodeId by remember { mutableStateOf<Long?>(null) }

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

    val exportMionBackupLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.CreateDocument("application/octet-stream"),
    ) { uri ->
        if (uri != null) {
            viewModel.downloadMionBackup { result ->
                result.onSuccess { bytes ->
                    val ok = runCatching {
                        context.contentResolver.openOutputStream(uri)?.use { out -> out.write(bytes) } != null
                    }.getOrDefault(false)
                    viewModel.notifyMionBackup(ok)
                }.onFailure {
                    viewModel.notifyMionBackup(false)
                }
            }
        }
    }

    val importLocalAudioLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenMultipleDocuments(),
    ) { uris ->
        if (uris.isNotEmpty()) {
            uris.forEach { uri ->
                runCatching {
                    context.contentResolver.takePersistableUriPermission(
                        uri,
                        Intent.FLAG_GRANT_READ_URI_PERMISSION,
                    )
                }
            }
            viewModel.importLocalAudio(uris)
        }
    }

    val restoreSqliteLauncher = rememberLauncherForActivityResult(
        contract = ActivityResultContracts.OpenDocument(),
    ) { uri ->
        if (uri != null) {
            runCatching {
                context.contentResolver.openInputStream(uri)?.use { it.readBytes() }
            }.onSuccess { bytes ->
                if (bytes != null && bytes.isNotEmpty()) {
                    viewModel.restoreSqliteBackup(bytes)
                } else {
                    viewModel.notifySqliteRestoreFailed()
                }
            }.onFailure {
                viewModel.notifySqliteRestoreFailed()
            }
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

    LaunchedEffect(incomingIntent) {
        val intent = incomingIntent ?: return@LaunchedEffect
        when (intent.action) {
            Intent.ACTION_SEND -> {
                val text = intent.getStringExtra(Intent.EXTRA_TEXT)?.trim().orEmpty()
                val url = Regex("""https?://\S+""").find(text)?.value?.trimEnd('.', ',', '。', '、')
                if (!url.isNullOrBlank()) {
                    viewModel.addPodcast(url)
                }
            }

            Intent.ACTION_VIEW -> {
                val uri = intent.data
                if (uri != null && uri.scheme == "mionmobile") {
                    val id = uri.lastPathSegment?.toLongOrNull()
                    when (uri.host) {
                        "episode" -> if (id != null) {
                            viewModel.loadEpisodeDetail(id)
                            backStack.add(EpisodeRoute(id))
                        }

                        "podcast" -> if (id != null) {
                            backStack.add(PodcastRoute(id))
                        }

                        "new" -> selectTopLevel(NewEpisodesRoute)
                        "queue" -> selectTopLevel(QueueRoute)
                        "search" -> backStack.add(SemanticSearchRoute)
                    }
                }
            }
        }
        onConsumedIntent()
    }

    val lifecycleOwner = androidx.lifecycle.compose.LocalLifecycleOwner.current
    var lastClipboardUrl by remember { mutableStateOf<String?>(null) }
    DisposableEffect(lifecycleOwner) {
        val observer = androidx.lifecycle.LifecycleEventObserver { _, event ->
            if (event == androidx.lifecycle.Lifecycle.Event.ON_RESUME) {
                val clipboard = context.getSystemService(ClipboardManager::class.java)
                val clipText = runCatching {
                    val clip = clipboard?.primaryClip
                    if (clip != null && clip.itemCount > 0) {
                        clip.getItemAt(0).coerceToText(context).toString()
                    } else {
                        null
                    }
                }.getOrNull()
                val url = clipText?.let { text ->
                    Regex("""https?://\S+""").find(text)?.value?.trimEnd('.', ',', '。', '、')
                }
                val looksLikeFeed = url != null && listOf(".xml", "/rss", "/feed", "youtube.com", "youtu.be", "podcasts.apple.com")
                    .any { url.contains(it, ignoreCase = true) }
                if (looksLikeFeed && url != lastClipboardUrl && podcasts.none { it.feedUrl == url }) {
                    lastClipboardUrl = url
                    scope.launch {
                        val result = snackbarHostState.showSnackbar(
                            message = context.getString(R.string.clipboard_subscribe_prompt, url),
                            actionLabel = context.getString(R.string.common_subscribe),
                            duration = androidx.compose.material3.SnackbarDuration.Long,
                        )
                        if (result == androidx.compose.material3.SnackbarResult.ActionPerformed) {
                            viewModel.addPodcast(url)
                        }
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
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
                            playbackSpeed = player.playbackSpeed,
                            selectedEpisodeId = selectedEpisode?.id,
                            contentPadding = innerPadding,
                            onPlay = viewModel::selectEpisode,
                            onMove = viewModel::moveQueueItem,
                            onShuffle = viewModel::shuffleQueue,
                            onToggleAutoPlay = viewModel::toggleAutoPlay,
                            onRemove = { id -> viewModel.removeFromQueue(id) },
                            onClear = viewModel::clearQueue,
                            onOpenNewEpisodes = { selectTopLevel(NewEpisodesRoute) },
                            onSortTitle = viewModel::sortQueueByTitle,
                            onSortDuration = viewModel::sortQueueByDuration,
                        )
                    }
                    entry<StatsRoute> {
                        LaunchedEffect(Unit) {
                            viewModel.refreshStats()
                            viewModel.refreshMionStats()
                        }
                        StatsScreen(
                            libraryStats = stats,
                            listeningStats = listeningStats,
                            mionStats = mionStats,
                            mionStatsLoading = mionStatsLoading,
                            mionStatsError = mionStatsError,
                            yearReview = yearReview,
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
                            gpodderServerUrl = gpodderServerUrl,
                            gpodderUsername = gpodderUsername,
                            gpodderSecret = gpodderSecret,
                            gpodderDeviceId = gpodderDeviceId,
                            gpodderSyncing = gpodderSyncing,
                            gpodderStatus = gpodderStatus,
                            biometricLockEnabled = biometricLockEnabled,
                            backgroundSyncEnabled = backgroundSyncEnabled,
                            wifiOnlySync = wifiOnlySync,
                            connectionSettings = connectionSettings,
                            autoDownloadEnabled = autoDownloadEnabled,
                            autoDownloadWifiOnly = autoDownloadWifiOnly,
                            autoDeletePlayed = autoDeletePlayed,
                            autoBackupEnabled = autoBackupEnabled,
                            downloadLimitCount = downloadLimitCount,
                            downloadLimitMb = downloadLimitMb,
                            newEpisodeNotify = newEpisodeNotify,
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
                                player.setSpeed(next.defaultSpeed)
                            },
                            onToggleAutoPlay = viewModel::toggleAutoPlay,
                            onClearDownloads = viewModel::clearAllDownloads,
                            onExportOpml = { exportOpmlLauncher.launch("mion-subscriptions.opml") },
                            onImportOpml = { importOpmlLauncher.launch(arrayOf("*/*")) },
                            onExportSqliteBackup = { exportSqliteLauncher.launch("mion-backup.db") },
                            onTestMionConnection = viewModel::saveAndTestMionServer,
                            onSyncMionSubscriptions = viewModel::syncSubscriptionsFromMion,
                            onDownloadMionBackup = { exportMionBackupLauncher.launch("mion-backup.sqlite") },
                            onSyncGpodder = viewModel::syncGpodder,
                            onToggleBiometricLock = viewModel::setBiometricLockEnabled,
                            onToggleBackgroundSync = viewModel::setBackgroundSyncEnabled,
                            onToggleWifiOnly = viewModel::setWifiOnlySync,
                            onUpdateConnectionSettings = viewModel::updateConnectionSettings,
                            onToggleAutoDownload = viewModel::setAutoDownloadEnabled,
                            onToggleAutoDownloadWifi = viewModel::setAutoDownloadWifiOnly,
                            onRestoreSqliteBackup = { restoreSqliteLauncher.launch(arrayOf("*/*")) },
                            onToggleAutoDeletePlayed = viewModel::setAutoDeletePlayed,
                            onToggleAutoBackup = viewModel::setAutoBackupEnabled,
                            onSelectDownloadLimitCount = viewModel::setDownloadLimitCount,
                            onSelectDownloadLimitMb = viewModel::setDownloadLimitMb,
                            onImportLocalAudio = { importLocalAudioLauncher.launch(arrayOf("audio/*")) },
                            onToggleNewEpisodeNotify = viewModel::setNewEpisodeNotify,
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
                        LaunchedEffect(route.podcastId) {
                            viewModel.loadEpisodeViews(route.podcastId)
                            viewModel.loadPodcastSettings(route.podcastId)
                            viewModel.loadPodcastMeta(route.podcastId)
                        }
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
                            podcastSettings = podcastSettings,
                            onSavePodcastSettings = viewModel::savePodcastSettings,
                            podcastTags = podcastTags,
                            podcastFolder = podcastFolder,
                            folders = folders,
                            onSavePodcastMeta = { tags, folderName ->
                                viewModel.savePodcastMeta(route.podcastId, tags, folderName)
                            },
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
                            isDownloadPaused = route.episodeId in pausedDownloadIds,
                            currentPositionMs = player.positionMs,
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
                            onOpenTranscript = { backStack.add(TranscriptRoute(route.episodeId)) },
                        )
                    }
                    entry<TranscriptRoute> { route ->
                        LaunchedEffect(route.episodeId) { viewModel.loadTranscript(route.episodeId) }
                        TranscriptScreen(
                            loading = transcriptLoading,
                            transcript = transcript,
                            error = transcriptError,
                            contentPadding = innerPadding,
                        )
                    }
                    entry<SemanticSearchRoute> {
                        SemanticSearchScreen(
                            results = semanticResults,
                            answer = semanticAnswer,
                            loading = semanticLoading,
                            error = semanticError,
                            contentPadding = innerPadding,
                            onSearch = viewModel::runSemanticSearch,
                            onAsk = viewModel::askLibrary,
                            onOpenEpisode = { remoteId ->
                                scope.launch {
                                    val localId = viewModel.resolveLocalEpisodeId(remoteId)
                                    if (localId != null) {
                                        viewModel.loadEpisodeDetail(localId)
                                        backStack.add(EpisodeRoute(localId))
                                    }
                                }
                            },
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

    val pipActivity = LocalContext.current as? android.app.Activity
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
                    val params = android.app.PictureInPictureParams.Builder()
                        .setAspectRatio(android.util.Rational(16, 9))
                        .build()
                    runCatching { pipActivity.enterPictureInPictureMode(params) }
                }
            },
        )
    }
}

