package com.rmc8.mionmobile

import android.content.Context
import android.os.Build
import android.os.Bundle
import androidx.activity.ComponentActivity
import androidx.activity.compose.setContent
import androidx.activity.enableEdgeToEdge
import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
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
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.selection.selectable
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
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
import androidx.compose.material3.DrawerValue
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
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Scaffold
import androidx.compose.material3.SnackbarHost
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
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
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.graphics.vector.ImageVector
import androidx.compose.ui.platform.LocalContext
import androidx.compose.ui.res.painterResource
import androidx.compose.ui.semantics.Role
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.lifecycle.compose.collectAsStateWithLifecycle
import androidx.lifecycle.viewmodel.compose.viewModel
import androidx.media3.common.MediaItem
import androidx.media3.common.Player
import androidx.media3.exoplayer.ExoPlayer
import androidx.navigation3.runtime.NavKey
import androidx.navigation3.runtime.entryProvider
import androidx.navigation3.runtime.rememberNavBackStack
import androidx.navigation3.ui.NavDisplay
import com.rmc8.mionmobile.shared.Episode
import com.rmc8.mionmobile.shared.LibraryStats
import com.rmc8.mionmobile.shared.Podcast
import com.rmc8.mionmobile.ui.PodcastArtwork
import com.rmc8.mionmobile.ui.theme.MionMobileTheme
import kotlinx.coroutines.delay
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

private data class BottomTab(
    val route: NavKey,
    val label: String,
    val icon: ImageVector,
)

private val bottomTabs = listOf(
    BottomTab(NewEpisodesRoute, "新着", Icons.Default.Home),
    BottomTab(SubscriptionsRoute, "番組", Icons.AutoMirrored.Filled.List),
    BottomTab(DiscoverRoute, "探す", Icons.Default.Search),
    BottomTab(QueueRoute, "キュー", Icons.Default.PlayArrow),
    BottomTab(StatsRoute, "統計", Icons.Default.DateRange),
)

private val topLevelRoutes: Set<NavKey> = bottomTabs.map { it.route }.toSet()

private data class DrawerItem(
    val route: NavKey,
    val label: String,
    val icon: ImageVector,
)

private val drawerItems = listOf(
    DrawerItem(HistoryRoute, "履歴", Icons.Default.DateRange),
    DrawerItem(HostsRoute, "出演者", Icons.Default.Face),
    DrawerItem(BookmarksRoute, "ブックマーク", Icons.Default.Star),
    DrawerItem(PlaylistsRoute, "プレイリスト", Icons.AutoMirrored.Filled.List),
    DrawerItem(SettingsRoute, "設定", Icons.Default.Settings),
)

private fun topLevelTitle(route: NavKey): String = when (route) {
    NewEpisodesRoute -> "新着"
    SubscriptionsRoute -> "番組"
    DiscoverRoute -> "探す"
    QueueRoute -> "キュー"
    StatsRoute -> "統計"
    HistoryRoute -> "履歴"
    HostsRoute -> "出演者"
    BookmarksRoute -> "ブックマーク"
    PlaylistsRoute -> "プレイリスト"
    SettingsRoute -> "設定"
    else -> ""
}

class MainActivity : ComponentActivity() {
    override fun onCreate(savedInstanceState: Bundle?) {
        enableEdgeToEdge()
        if (Build.VERSION.SDK_INT >= Build.VERSION_CODES.Q) {
            window.isNavigationBarContrastEnforced = false
        }
        super.onCreate(savedInstanceState)
        setContent {
            MionMobileTheme {
                MionMobileApp()
            }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun MionMobileApp(viewModel: MainViewModel = viewModel()) {
    val podcasts by viewModel.podcasts.collectAsStateWithLifecycle()
    val episodes by viewModel.episodes.collectAsStateWithLifecycle()
    val selectedEpisode by viewModel.selectedEpisode.collectAsStateWithLifecycle()
    val message by viewModel.message.collectAsStateWithLifecycle()
    val adding by viewModel.adding.collectAsStateWithLifecycle()
    val stats by viewModel.stats.collectAsStateWithLifecycle()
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
                                    text = topLevelTitle(currentRoute),
                                    maxLines = 1,
                                    overflow = TextOverflow.Ellipsis,
                                )
                            }
                        } else {
                            Text(
                                text = when (currentRoute) {
                                    is PodcastRoute -> currentPodcast?.title ?: "番組"
                                    else -> topLevelTitle(currentRoute)
                                },
                                maxLines = 1,
                                overflow = TextOverflow.Ellipsis,
                            )
                        }
                    },
                    navigationIcon = {
                        if (!isTopLevel) {
                            TextButton(onClick = { backStack.removeLastOrNull() }) {
                                Text("戻る")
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
                                Icon(Icons.Default.Person, contentDescription = "プロフィール / メニュー")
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
                            applyBottomInset = !isTopLevel,
                            loadSavedPosition = viewModel::savedPositionMs,
                            onSaveProgress = { position, duration ->
                                viewModel.saveProgress(episode.id, position, duration)
                            },
                        )
                    }
                    if (isTopLevel) {
                        if (selectedEpisode == null) {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                        }
                        MionBottomBar(
                            currentRoute = currentRoute,
                            onSelect = ::selectTopLevel,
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
                        EmptyPage(
                            title = "新着エピソードはまだありません",
                            description = "番組を購読すると、ここに新しいエピソードが表示されます。",
                            contentPadding = innerPadding,
                        )
                    }
                    entry<SubscriptionsRoute> {
                        SubscriptionsScreen(
                            podcasts = podcasts,
                            contentPadding = innerPadding,
                            onOpenPodcast = { backStack.add(PodcastRoute(it.id)) },
                            onOpenDiscover = { selectTopLevel(DiscoverRoute) },
                        )
                    }
                    entry<DiscoverRoute> {
                        DiscoverScreen(
                            adding = adding,
                            contentPadding = innerPadding,
                            onAddPodcast = viewModel::addPodcast,
                        )
                    }
                    entry<HistoryRoute> {
                        EmptyPage(
                            title = "聴取履歴はまだありません",
                            description = "再生したエピソードがここに表示されます。",
                            contentPadding = innerPadding,
                        )
                    }
                    entry<HostsRoute> {
                        EmptyPage(
                            title = "出演者はまだありません",
                            description = "フォロー中の出演者や新着はここに表示されます。",
                            contentPadding = innerPadding,
                        )
                    }
                    entry<BookmarksRoute> {
                        EmptyPage(
                            title = "ブックマークはまだありません",
                            description = "保存したブックマークはここに表示されます。",
                            contentPadding = innerPadding,
                        )
                    }
                    entry<PlaylistsRoute> {
                        EmptyPage(
                            title = "プレイリストはまだありません",
                            description = "作成したプレイリストはここに表示されます。",
                            contentPadding = innerPadding,
                        )
                    }
                    entry<QueueRoute> {
                        EmptyPage(
                            title = "再生キューはまだありません",
                            description = "エピソードをキューに追加すると、ここに表示されます。",
                            contentPadding = innerPadding,
                        )
                    }
                    entry<StatsRoute> {
                        EmptyPage(
                            title = "聴取統計はまだありません",
                            description = "再生を続けると、ヒートマップや番組ランキングがここに表示されます。",
                            contentPadding = innerPadding,
                        )
                    }
                    entry<SettingsRoute> {
                        EmptyPage(
                            title = "プロフィール / 設定",
                            description = "Mion 連携やテーマ設定はここに追加されます。",
                            contentPadding = innerPadding,
                        )
                    }
                    entry<PodcastRoute> { route ->
                        LaunchedEffect(route.podcastId) { viewModel.loadEpisodes(route.podcastId) }
                        PodcastScreen(
                            episodes = episodes,
                            selectedEpisodeId = selectedEpisode?.id,
                            contentPadding = innerPadding,
                            onSelectEpisode = viewModel::selectEpisode,
                        )
                    }
                },
            )
        }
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
                    text = "ローカルライブラリ",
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
                    text = "統計",
                    style = MaterialTheme.typography.labelLarge,
                )
                Text(
                    text = "すべて見る",
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
            Spacer(Modifier.height(8.dp))
            Row(horizontalArrangement = Arrangement.spacedBy(24.dp)) {
                StatMetric("番組", stats.podcastCount)
                StatMetric("エピソード", stats.episodeCount)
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
                label = { Text(item.label) },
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

private enum class DiscoverTab(val label: String) {
    SEARCH("検索"),
    CHARTS("ランキング"),
    RSS("RSS URL"),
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
                text = "購読中のポッドキャスト",
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
            Row(verticalAlignment = Alignment.CenterVertically) {
                ViewModeButton(
                    iconRes = R.drawable.ic_view_list,
                    contentDescription = "リスト",
                    selected = viewMode == PodcastsViewMode.LIST,
                    onClick = { selectViewMode(PodcastsViewMode.LIST) },
                )
                ViewModeButton(
                    iconRes = R.drawable.ic_view_grid,
                    contentDescription = "タイル",
                    selected = viewMode == PodcastsViewMode.GRID,
                    onClick = { selectViewMode(PodcastsViewMode.GRID) },
                )
            }
        }
        HorizontalDivider(color = MaterialTheme.colorScheme.outline)

        if (podcasts.isEmpty()) {
            Column(
                modifier = Modifier
                    .fillMaxWidth()
                    .padding(horizontal = 16.dp, vertical = 32.dp),
                verticalArrangement = Arrangement.spacedBy(12.dp),
            ) {
                Text(
                    text = "購読中の番組はまだありません",
                    style = MaterialTheme.typography.bodyMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                OutlinedButton(
                    onClick = onOpenDiscover,
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Text("番組を探す")
                }
            }
        } else if (viewMode == PodcastsViewMode.LIST) {
            LazyColumn(
                modifier = Modifier.fillMaxSize(),
                contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding()),
            ) {
                itemsIndexed(podcasts, key = { _, podcast -> podcast.id }) { index, podcast ->
                    PodcastListRow(
                        podcast = podcast,
                        onClick = { onOpenPodcast(podcast) },
                    )
                    if (index < podcasts.lastIndex) {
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
                gridItems(podcasts, key = { it.id }) { podcast ->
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
            Text(
                text = podcast.title,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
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
            Text(
                text = podcast.title,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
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
private fun DiscoverScreen(
    adding: Boolean,
    contentPadding: PaddingValues,
    onAddPodcast: (String) -> Unit,
) {
    var selectedTab by rememberSaveable { mutableStateOf(DiscoverTab.RSS) }
    var rssUrl by rememberSaveable { mutableStateOf("") }
    val submitRss = {
        if (rssUrl.isNotBlank()) {
            onAddPodcast(rssUrl)
            rssUrl = ""
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(
                top = contentPadding.calculateTopPadding(),
                bottom = contentPadding.calculateBottomPadding(),
            ),
    ) {
        PrimaryTabRow(
            selectedTabIndex = selectedTab.ordinal,
            containerColor = MaterialTheme.colorScheme.background,
            contentColor = MaterialTheme.colorScheme.onBackground,
            divider = { HorizontalDivider(color = MaterialTheme.colorScheme.outline) },
        ) {
            DiscoverTab.entries.forEach { tab ->
                Tab(
                    selected = selectedTab == tab,
                    onClick = { selectedTab = tab },
                    text = { Text(tab.label, maxLines = 1) },
                    selectedContentColor = MaterialTheme.colorScheme.onBackground,
                    unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        when (selectedTab) {
            DiscoverTab.SEARCH -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("番組検索", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "Apple Podcasts / Podcast Index の検索はここに追加されます。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            DiscoverTab.CHARTS -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 24.dp),
                    verticalArrangement = Arrangement.spacedBy(8.dp),
                ) {
                    Text("ランキング", style = MaterialTheme.typography.titleMedium)
                    Text(
                        text = "国別・ジャンル別のトップ番組はここに追加されます。",
                        style = MaterialTheme.typography.bodyMedium,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }

            DiscoverTab.RSS -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(horizontal = 16.dp, vertical = 20.dp),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        OutlinedTextField(
                            value = rssUrl,
                            onValueChange = { rssUrl = it },
                            label = { Text("RSS URL") },
                            placeholder = { Text("https://example.com/feed.xml") },
                            singleLine = true,
                            shape = RoundedCornerShape(10.dp),
                            colors = OutlinedTextFieldDefaults.colors(
                                focusedBorderColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unfocusedBorderColor = MaterialTheme.colorScheme.outline,
                                focusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                unfocusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
                                cursorColor = MaterialTheme.colorScheme.onBackground,
                                focusedTextColor = MaterialTheme.colorScheme.onSurface,
                                unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
                                focusedContainerColor = MaterialTheme.colorScheme.background,
                                unfocusedContainerColor = MaterialTheme.colorScheme.background,
                            ),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { submitRss() }),
                            modifier = Modifier.weight(1f),
                        )
                        Button(
                            onClick = submitRss,
                            enabled = rssUrl.isNotBlank() && !adding,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.padding(top = 8.dp),
                        ) {
                            Text(if (adding) "追加中…" else "購読")
                        }
                    }
                    Text(
                        text = "ポッドキャストの RSS フィード URL を入力して購読できます。",
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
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
                    text = "エピソードがありません。",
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
        IconButton(onClick = onPlay) {
            Icon(
                imageVector = Icons.Default.PlayArrow,
                contentDescription = "再生",
                tint = MaterialTheme.colorScheme.onSurfaceVariant,
            )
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
    onSelect: (NavKey) -> Unit,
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
        bottomTabs.forEach { tab ->
            val selected = currentRoute == tab.route
            val tint = if (selected) {
                MaterialTheme.colorScheme.onBackground
            } else {
                MaterialTheme.colorScheme.onSurfaceVariant
            }
            Column(
                modifier = Modifier
                    .weight(1f)
                    .selectable(
                        selected = selected,
                        role = Role.Tab,
                        onClick = { onSelect(tab.route) },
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
                    Icon(
                        imageVector = tab.icon,
                        contentDescription = null,
                        tint = tint,
                        modifier = Modifier.size(22.dp),
                    )
                }
                Text(
                    text = tab.label,
                    style = MaterialTheme.typography.labelSmall,
                    color = tint,
                    maxLines = 1,
                )
            }
        }
    }
}

@Composable
private fun PlayerBar(
    episode: Episode,
    applyBottomInset: Boolean,
    loadSavedPosition: suspend (Long) -> Long,
    onSaveProgress: (Long, Long) -> Unit,
) {
    val context = LocalContext.current
    val player = remember { ExoPlayer.Builder(context).build() }
    var isPlaying by remember { mutableStateOf(false) }
    var positionMs by remember { mutableStateOf(0L) }
    var durationMs by remember { mutableStateOf(episode.durationSeconds * 1000) }

    DisposableEffect(player) {
        val listener = object : Player.Listener {
            override fun onIsPlayingChanged(playing: Boolean) {
                isPlaying = playing
            }
        }
        player.addListener(listener)
        onDispose {
            player.removeListener(listener)
            player.release()
        }
    }

    DisposableEffect(episode.id) {
        onDispose {
            onSaveProgress(player.currentPosition, player.duration.coerceAtLeast(0))
        }
    }

    LaunchedEffect(episode.id) {
        player.stop()
        player.clearMediaItems()
        val saved = loadSavedPosition(episode.id)
        player.setMediaItem(MediaItem.fromUri(episode.audioUrl))
        if (saved > 0) player.seekTo(saved)
        player.prepare()
        player.playWhenReady = true
    }

    LaunchedEffect(episode.id) {
        var ticks = 0
        while (isActive) {
            delay(1000)
            positionMs = player.currentPosition.coerceAtLeast(0)
            durationMs = player.duration.coerceAtLeast(0)
            if (durationMs <= 0) durationMs = episode.durationSeconds * 1000
            ticks++
            if (player.isPlaying && ticks % 5 == 0) {
                onSaveProgress(positionMs, durationMs)
            }
        }
    }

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
                    .padding(horizontal = 16.dp, vertical = 12.dp),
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
                Button(
                    onClick = {
                        player.playWhenReady = !player.playWhenReady
                        if (!player.playWhenReady) {
                            onSaveProgress(
                                player.currentPosition,
                                player.duration.coerceAtLeast(0),
                            )
                        }
                    },
                    shape = RoundedCornerShape(10.dp),
                ) {
                    Text(if (isPlaying) "一時停止" else "再生")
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
