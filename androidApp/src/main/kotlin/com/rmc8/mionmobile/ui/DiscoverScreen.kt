package com.rmc8.mionmobile.ui

import androidx.compose.foundation.BorderStroke
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.ButtonDefaults
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.Surface
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.TextButton
import androidx.compose.material3.rememberModalBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.rmc8.mionmobile.R
import com.rmc8.mionmobile.shared.DirectoryPodcast
import com.rmc8.mionmobile.shared.ParsedFeed
import java.text.SimpleDateFormat
import java.util.Date
import java.util.Locale

private enum class DiscoverTab(val labelRes: Int) {
    SEARCH(R.string.discover_tab_search),
    CHARTS(R.string.discover_tab_charts),
    RSS(R.string.discover_tab_rss),
}

private data class ResSelectOption(val value: String, val labelRes: Int)
private data class LiteralSelectOption(val value: String, val label: String)

private val COUNTRY_OPTIONS = listOf(
    ResSelectOption("JP", R.string.country_jp),
    ResSelectOption("US", R.string.country_us),
    ResSelectOption("GB", R.string.country_gb),
    ResSelectOption("KR", R.string.country_kr),
    ResSelectOption("TW", R.string.country_tw),
    ResSelectOption("DE", R.string.country_de),
    ResSelectOption("FR", R.string.country_fr),
    ResSelectOption("ES", R.string.country_es),
    ResSelectOption("IT", R.string.country_it),
    ResSelectOption("BR", R.string.country_br),
    ResSelectOption("CN", R.string.country_cn),
)

private val LANG_OPTIONS = listOf(
    LiteralSelectOption("ja_jp", "日本語"),
    LiteralSelectOption("en_us", "English (US)"),
    LiteralSelectOption("en_gb", "English (UK)"),
    LiteralSelectOption("ko_kr", "한국어"),
    LiteralSelectOption("zh_tw", "繁體中文"),
    LiteralSelectOption("zh_cn", "简体中文"),
    LiteralSelectOption("de_de", "Deutsch"),
    LiteralSelectOption("fr_fr", "Français"),
    LiteralSelectOption("es_es", "Español"),
    LiteralSelectOption("it_it", "Italiano"),
    LiteralSelectOption("pt_br", "Português (BR)"),
)

private val CHART_GENRES = listOf(
    ResSelectOption("all", R.string.discover_all_genres),
    ResSelectOption("1301", R.string.genre_1301),
    ResSelectOption("1321", R.string.genre_1321),
    ResSelectOption("1303", R.string.genre_1303),
    ResSelectOption("1304", R.string.genre_1304),
    ResSelectOption("1483", R.string.genre_1483),
    ResSelectOption("1511", R.string.genre_1511),
    ResSelectOption("1512", R.string.genre_1512),
    ResSelectOption("1487", R.string.genre_1487),
    ResSelectOption("1305", R.string.genre_1305),
    ResSelectOption("1302", R.string.genre_1302),
    ResSelectOption("1310", R.string.genre_1310),
    ResSelectOption("1489", R.string.genre_1489),
    ResSelectOption("1314", R.string.genre_1314),
    ResSelectOption("1533", R.string.genre_1533),
    ResSelectOption("1324", R.string.genre_1324),
    ResSelectOption("1545", R.string.genre_1545),
    ResSelectOption("1318", R.string.genre_1318),
    ResSelectOption("1488", R.string.genre_1488),
    ResSelectOption("1309", R.string.genre_1309),
)

private val CHART_LIMITS = listOf(
    LiteralSelectOption("20", "Top 20"),
    LiteralSelectOption("50", "Top 50"),
    LiteralSelectOption("100", "Top 100"),
)

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun DiscoverScreen(
    subscribedByUrl: Map<String, Long>,
    subscribingUrls: Set<String>,
    searchResults: List<DirectoryPodcast>,
    searching: Boolean,
    hasSearched: Boolean,
    searchPage: Int,
    searchHasMore: Boolean,
    searchError: String?,
    charts: List<DirectoryPodcast>,
    chartsLoading: Boolean,
    chartsError: String?,
    previewSeed: DirectoryPodcast?,
    previewFeed: ParsedFeed?,
    previewLoading: Boolean,
    previewError: String?,
    addingRss: Boolean,
    contentPadding: PaddingValues,
    onSearch: (query: String, country: String, lang: String, page: Int) -> Unit,
    onLoadCharts: (country: String, genreId: String?, limit: Int, force: Boolean) -> Unit,
    onOpenPreview: (DirectoryPodcast) -> Unit,
    onClosePreview: () -> Unit,
    onSubscribe: (String, DirectoryPodcast?) -> Unit,
    onUnsubscribe: (podcastId: Long, title: String, rssUrl: String?) -> Unit,
    onOpenPodcast: (Long) -> Unit,
) {
    var selectedTab by rememberSaveable { mutableStateOf(DiscoverTab.SEARCH) }
    var searchQuery by rememberSaveable { mutableStateOf("") }
    var country by rememberSaveable { mutableStateOf("JP") }
    var lang by rememberSaveable { mutableStateOf("ja_jp") }
    var chartGenre by rememberSaveable { mutableStateOf("all") }
    var chartLimit by rememberSaveable { mutableStateOf("20") }
    var rssUrl by rememberSaveable { mutableStateOf("") }

    val countryOptions = COUNTRY_OPTIONS.map { LiteralSelectOption(it.value, stringResource(it.labelRes)) }
    val genreOptions = CHART_GENRES.map { LiteralSelectOption(it.value, stringResource(it.labelRes)) }

    LaunchedEffect(selectedTab, country, chartGenre, chartLimit) {
        if (selectedTab == DiscoverTab.CHARTS) {
            onLoadCharts(
                country,
                chartGenre.takeIf { it != "all" },
                chartLimit.toIntOrNull() ?: 20,
                false,
            )
        }
    }

    val submitSearch: (Int) -> Unit = { targetPage ->
        if (searchQuery.isNotBlank()) {
            onSearch(searchQuery, country, lang, targetPage)
        }
    }

    val submitRss = {
        if (rssUrl.isNotBlank()) {
            onSubscribe(rssUrl, null)
            rssUrl = ""
        }
    }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .padding(top = contentPadding.calculateTopPadding()),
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
                    text = { Text(stringResource(tab.labelRes), maxLines = 1) },
                    selectedContentColor = MaterialTheme.colorScheme.onBackground,
                    unselectedContentColor = MaterialTheme.colorScheme.onSurfaceVariant,
                )
            }
        }

        when (selectedTab) {
            DiscoverTab.SEARCH -> {
                Column(modifier = Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(10.dp),
                    ) {
                        Row(
                            horizontalArrangement = Arrangement.spacedBy(8.dp),
                            verticalAlignment = Alignment.CenterVertically,
                            modifier = Modifier.fillMaxWidth(),
                        ) {
                            OutlinedTextField(
                                value = searchQuery,
                                onValueChange = { searchQuery = it },
                                placeholder = { Text(stringResource(R.string.discover_search_placeholder)) },
                                singleLine = true,
                                leadingIcon = {
                                    Icon(
                                        imageVector = Icons.Default.Search,
                                        contentDescription = null,
                                        tint = MaterialTheme.colorScheme.onSurfaceVariant,
                                        modifier = Modifier.size(18.dp),
                                    )
                                },
                                shape = RoundedCornerShape(10.dp),
                                colors = mionTextFieldColors(),
                                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Search),
                                keyboardActions = KeyboardActions(onSearch = { submitSearch(1) }),
                                modifier = Modifier.weight(1f),
                            )
                            Button(
                                onClick = { submitSearch(1) },
                                enabled = searchQuery.isNotBlank() && !searching,
                                shape = RoundedCornerShape(10.dp),
                                modifier = Modifier.height(56.dp),
                            ) {
                                Text(
                                    stringResource(
                                        if (searching) R.string.common_searching else R.string.common_search,
                                    ),
                                )
                            }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CompactSelect(
                                selectedValue = country,
                                options = countryOptions,
                                onSelect = { country = it },
                                modifier = Modifier.weight(1f),
                            )
                            CompactSelect(
                                selectedValue = lang,
                                options = LANG_OPTIONS,
                                onSelect = { lang = it },
                                modifier = Modifier.weight(1f),
                            )
                        }
                    }

                    searchError?.let {
                        Text(
                            text = it,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                    }

                    when {
                        searching -> LoadingBlock()
                        hasSearched && searchResults.isEmpty() && searchError == null -> {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                            Text(
                                text = stringResource(R.string.discover_search_empty),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 24.dp),
                            )
                        }

                        searchResults.isNotEmpty() -> {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding()),
                            ) {
                                item { HorizontalDivider(color = MaterialTheme.colorScheme.outline) }
                                itemsIndexed(searchResults, key = { _, item -> item.id + (item.rssUrl ?: "") }) { index, item ->
                                    DirectoryPodcastRow(
                                        item = item,
                                        showRank = false,
                                        subscribedId = item.rssUrl?.let { subscribedByUrl[it] },
                                        busy = item.rssUrl != null && item.rssUrl in subscribingUrls,
                                        onPreview = { onOpenPreview(item) },
                                        onSubscribe = { item.rssUrl?.let { onSubscribe(it, item) } },
                                        onUnsubscribe = { id -> onUnsubscribe(id, item.title, item.rssUrl) },
                                    )
                                    if (index < searchResults.lastIndex) {
                                        HorizontalDivider(
                                            color = MaterialTheme.colorScheme.outline,
                                            modifier = Modifier.padding(horizontal = 16.dp),
                                        )
                                    }
                                }
                                item {
                                    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                                    Row(
                                        modifier = Modifier
                                            .fillMaxWidth()
                                            .padding(horizontal = 16.dp, vertical = 14.dp),
                                        horizontalArrangement = Arrangement.Center,
                                        verticalAlignment = Alignment.CenterVertically,
                                    ) {
                                        OutlinedButton(
                                            onClick = { submitSearch((searchPage - 1).coerceAtLeast(1)) },
                                            enabled = searchPage > 1 && !searching,
                                            shape = RoundedCornerShape(10.dp),
                                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                                            modifier = Modifier.height(36.dp),
                                        ) {
                                            Text(stringResource(R.string.common_prev))
                                        }
                                        Text(
                                            text = searchPage.toString(),
                                            style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                                            textAlign = TextAlign.Center,
                                            modifier = Modifier.width(40.dp),
                                        )
                                        OutlinedButton(
                                            onClick = { submitSearch(searchPage + 1) },
                                            enabled = searchHasMore && !searching,
                                            shape = RoundedCornerShape(10.dp),
                                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                                            modifier = Modifier.height(36.dp),
                                        ) {
                                            Text(stringResource(R.string.common_next))
                                        }
                                    }
                                }
                            }
                        }

                        !hasSearched -> {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                            Text(
                                text = stringResource(R.string.discover_search_hint),
                                style = MaterialTheme.typography.bodySmall,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 20.dp),
                            )
                        }
                    }
                }
            }

            DiscoverTab.CHARTS -> {
                Column(modifier = Modifier.fillMaxSize()) {
                    Column(
                        modifier = Modifier
                            .fillMaxWidth()
                            .padding(horizontal = 16.dp, vertical = 14.dp),
                        verticalArrangement = Arrangement.spacedBy(8.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.discover_charts_subtitle),
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            CompactSelect(
                                selectedValue = country,
                                options = countryOptions,
                                onSelect = { country = it },
                                modifier = Modifier.weight(1.1f),
                            )
                            CompactSelect(
                                selectedValue = chartGenre,
                                options = genreOptions,
                                onSelect = { chartGenre = it },
                                modifier = Modifier.weight(1.2f),
                            )
                            CompactSelect(
                                selectedValue = chartLimit,
                                options = CHART_LIMITS,
                                onSelect = { chartLimit = it },
                                modifier = Modifier.weight(0.9f),
                            )
                        }
                    }

                    chartsError?.let {
                        Text(
                            text = it,
                            style = MaterialTheme.typography.bodySmall,
                            color = MaterialTheme.colorScheme.error,
                            modifier = Modifier.padding(horizontal = 16.dp, vertical = 8.dp),
                        )
                    }

                    when {
                        chartsLoading -> LoadingBlock()
                        charts.isEmpty() && chartsError == null -> {
                            HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                            Text(
                                text = stringResource(R.string.discover_charts_empty),
                                style = MaterialTheme.typography.bodyMedium,
                                color = MaterialTheme.colorScheme.onSurfaceVariant,
                                modifier = Modifier.padding(horizontal = 16.dp, vertical = 24.dp),
                            )
                        }

                        charts.isNotEmpty() -> {
                            LazyColumn(
                                modifier = Modifier.fillMaxSize(),
                                contentPadding = PaddingValues(bottom = contentPadding.calculateBottomPadding()),
                            ) {
                                item { HorizontalDivider(color = MaterialTheme.colorScheme.outline) }
                                itemsIndexed(charts, key = { _, item -> item.id }) { index, item ->
                                    DirectoryPodcastRow(
                                        item = item,
                                        showRank = true,
                                        subscribedId = item.rssUrl?.let { subscribedByUrl[it] },
                                        busy = item.rssUrl != null && item.rssUrl in subscribingUrls,
                                        onPreview = { onOpenPreview(item) },
                                        onSubscribe = { item.rssUrl?.let { onSubscribe(it, item) } },
                                        onUnsubscribe = { id -> onUnsubscribe(id, item.title, item.rssUrl) },
                                    )
                                    if (index < charts.lastIndex) {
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
                }
            }

            DiscoverTab.RSS -> {
                Column(
                    modifier = Modifier
                        .fillMaxWidth()
                        .padding(
                            start = 16.dp,
                            end = 16.dp,
                            top = 20.dp,
                            bottom = contentPadding.calculateBottomPadding(),
                        ),
                    verticalArrangement = Arrangement.spacedBy(12.dp),
                ) {
                    Row(
                        horizontalArrangement = Arrangement.spacedBy(8.dp),
                        verticalAlignment = Alignment.CenterVertically,
                        modifier = Modifier.fillMaxWidth(),
                    ) {
                        OutlinedTextField(
                            value = rssUrl,
                            onValueChange = { rssUrl = it },
                            placeholder = { Text("https://example.com/feed.xml") },
                            singleLine = true,
                            shape = RoundedCornerShape(10.dp),
                            colors = mionTextFieldColors(),
                            keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                            keyboardActions = KeyboardActions(onDone = { submitRss() }),
                            modifier = Modifier.weight(1f),
                        )
                        Button(
                            onClick = submitRss,
                            enabled = rssUrl.isNotBlank() && !addingRss,
                            shape = RoundedCornerShape(10.dp),
                            modifier = Modifier.height(56.dp),
                        ) {
                            Text(
                                stringResource(
                                    if (addingRss) R.string.common_subscribing else R.string.common_subscribe,
                                ),
                            )
                        }
                    }
                    Text(
                        text = stringResource(R.string.discover_rss_hint),
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
            }
        }
    }

    if (previewSeed != null) {
        val previewRssUrl = previewSeed.rssUrl
        val subscribedId = previewRssUrl?.let { subscribedByUrl[it] }
        val isBusy = previewRssUrl != null && previewRssUrl in subscribingUrls
        ModalBottomSheet(
            onDismissRequest = onClosePreview,
            sheetState = rememberModalBottomSheetState(skipPartiallyExpanded = true),
            containerColor = MaterialTheme.colorScheme.surface,
            contentColor = MaterialTheme.colorScheme.onSurface,
        ) {
            PreviewSheetContent(
                seed = previewSeed,
                feed = previewFeed,
                loading = previewLoading,
                error = previewError,
                subscribedId = subscribedId,
                busy = isBusy,
                onSubscribe = { previewRssUrl?.let { onSubscribe(it, previewSeed) } },
                onUnsubscribe = { id -> onUnsubscribe(id, previewFeed?.title ?: previewSeed.title, previewRssUrl) },
                onOpenPodcast = { id ->
                    onClosePreview()
                    onOpenPodcast(id)
                },
            )
        }
    }
}

@Composable
private fun DirectoryPodcastRow(
    item: DirectoryPodcast,
    showRank: Boolean,
    subscribedId: Long?,
    busy: Boolean,
    onPreview: () -> Unit,
    onSubscribe: () -> Unit,
    onUnsubscribe: (Long) -> Unit,
) {
    val hasRss = !item.rssUrl.isNullOrBlank()
    Row(
        modifier = Modifier
            .fillMaxWidth()
            .clickable(enabled = hasRss, onClick = onPreview)
            .padding(horizontal = 16.dp, vertical = 12.dp),
        verticalAlignment = Alignment.CenterVertically,
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        if (showRank) {
            Text(
                text = (item.rank ?: 0).toString(),
                style = MaterialTheme.typography.bodySmall.copy(fontFeatureSettings = "tnum"),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.End,
                modifier = Modifier.width(22.dp),
            )
        }
        PodcastArtwork(
            url = item.imageUrl,
            contentDescription = null,
            modifier = Modifier.size(48.dp),
        )
        Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(
                text = item.title,
                style = MaterialTheme.typography.titleSmall,
                maxLines = 1,
                overflow = TextOverflow.Ellipsis,
            )
            val meta = buildString {
                append(item.author ?: item.rssUrl.orEmpty())
                if (!item.genre.isNullOrBlank()) {
                    if (isNotEmpty()) append(" · ")
                    append(item.genre)
                }
            }
            if (meta.isNotEmpty()) {
                Text(
                    text = meta,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        when {
            !hasRss -> {
                Surface(
                    shape = RoundedCornerShape(10.dp),
                    color = MaterialTheme.colorScheme.surface,
                    border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
                    modifier = Modifier.height(36.dp),
                ) {
                    Box(
                        contentAlignment = Alignment.Center,
                        modifier = Modifier.padding(horizontal = 10.dp),
                    ) {
                        Text(
                            text = stringResource(R.string.discover_no_rss),
                            style = MaterialTheme.typography.labelSmall,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                    }
                }
            }

            subscribedId != null -> {
                Button(
                    onClick = { onUnsubscribe(subscribedId) },
                    shape = RoundedCornerShape(10.dp),
                    colors = ButtonDefaults.buttonColors(
                        containerColor = MaterialTheme.colorScheme.secondary,
                        contentColor = MaterialTheme.colorScheme.onSecondary,
                    ),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                    modifier = Modifier.height(36.dp),
                ) {
                    Text(
                        text = stringResource(R.string.common_unsubscribe),
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }

            else -> {
                OutlinedButton(
                    onClick = onSubscribe,
                    enabled = !busy,
                    shape = RoundedCornerShape(10.dp),
                    contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                    modifier = Modifier.height(36.dp),
                ) {
                    Text(
                        text = stringResource(if (busy) R.string.common_subscribing else R.string.common_subscribe),
                        style = MaterialTheme.typography.labelMedium,
                    )
                }
            }
        }
    }
}

@Composable
private fun PreviewSheetContent(
    seed: DirectoryPodcast,
    feed: ParsedFeed?,
    loading: Boolean,
    error: String?,
    subscribedId: Long?,
    busy: Boolean,
    onSubscribe: () -> Unit,
    onUnsubscribe: (Long) -> Unit,
    onOpenPodcast: (Long) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .verticalScroll(rememberScrollState())
            .padding(start = 16.dp, end = 16.dp, bottom = 32.dp),
        verticalArrangement = Arrangement.spacedBy(16.dp),
    ) {
        Row(
            horizontalArrangement = Arrangement.spacedBy(14.dp),
            verticalAlignment = Alignment.Top,
        ) {
            PodcastArtwork(
                url = feed?.imageUrl ?: seed.imageUrl,
                contentDescription = null,
                modifier = Modifier.size(80.dp),
            )
            Column(modifier = Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(4.dp)) {
                Text(
                    text = feed?.title?.ifBlank { seed.title } ?: seed.title,
                    style = MaterialTheme.typography.titleMedium,
                )
                val episodeCountText = feed?.let { stringResource(R.string.common_episode_count, it.episodes.size) }
                val subtitle = buildString {
                    val author = feed?.author ?: seed.author
                    if (!author.isNullOrBlank()) append(author)
                    if (!episodeCountText.isNullOrBlank()) {
                        if (isNotEmpty()) append(" · ")
                        append(episodeCountText)
                    }
                }
                if (subtitle.isNotEmpty()) {
                    Text(
                        text = subtitle,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                    )
                }
                Row(
                    horizontalArrangement = Arrangement.spacedBy(8.dp),
                    verticalAlignment = Alignment.CenterVertically,
                    modifier = Modifier.padding(top = 4.dp),
                ) {
                    if (subscribedId != null) {
                        Button(
                            onClick = { onOpenPodcast(subscribedId) },
                            enabled = subscribedId > 0L,
                            shape = RoundedCornerShape(10.dp),
                            colors = ButtonDefaults.buttonColors(
                                containerColor = MaterialTheme.colorScheme.secondary,
                                contentColor = MaterialTheme.colorScheme.onSecondary,
                            ),
                            contentPadding = PaddingValues(horizontal = 14.dp, vertical = 0.dp),
                            modifier = Modifier.height(36.dp),
                        ) {
                            Text(
                                text = stringResource(
                                    if (subscribedId > 0L) R.string.discover_open_show else R.string.common_subscribing,
                                ),
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                        TextButton(
                            onClick = { onUnsubscribe(subscribedId) },
                            contentPadding = PaddingValues(horizontal = 12.dp, vertical = 0.dp),
                            modifier = Modifier.height(36.dp),
                        ) {
                            Text(
                                text = stringResource(R.string.common_unsubscribe),
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    } else if (!seed.rssUrl.isNullOrBlank()) {
                        Button(
                            onClick = onSubscribe,
                            enabled = !busy,
                            shape = RoundedCornerShape(10.dp),
                            contentPadding = PaddingValues(horizontal = 16.dp, vertical = 0.dp),
                            modifier = Modifier.height(36.dp),
                        ) {
                            Text(
                                text = stringResource(
                                    if (busy) R.string.common_subscribing else R.string.common_subscribe,
                                ),
                                style = MaterialTheme.typography.labelMedium,
                            )
                        }
                    }
                }
            }
        }

        when {
            loading -> LoadingBlock()
            error != null -> {
                Text(
                    text = error,
                    style = MaterialTheme.typography.bodySmall,
                    color = MaterialTheme.colorScheme.error,
                )
            }

            feed != null -> {
                feed.description?.takeIf { it.isNotBlank() }?.let { desc ->
                    Text(
                        text = desc,
                        style = MaterialTheme.typography.bodySmall,
                        color = MaterialTheme.colorScheme.onSurfaceVariant,
                        maxLines = 8,
                        overflow = TextOverflow.Ellipsis,
                    )
                }
                if (feed.episodes.isNotEmpty()) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        Text(
                            text = stringResource(R.string.discover_preview_recent),
                            style = MaterialTheme.typography.labelMedium,
                            color = MaterialTheme.colorScheme.onSurfaceVariant,
                        )
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                        feed.episodes.take(15).forEachIndexed { index, ep ->
                            Row(
                                modifier = Modifier
                                    .fillMaxWidth()
                                    .padding(vertical = 10.dp),
                                horizontalArrangement = Arrangement.spacedBy(12.dp),
                                verticalAlignment = Alignment.CenterVertically,
                            ) {
                                Text(
                                    text = ep.title,
                                    style = MaterialTheme.typography.bodySmall,
                                    maxLines = 2,
                                    overflow = TextOverflow.Ellipsis,
                                    modifier = Modifier.weight(1f),
                                )
                                val date = formatPreviewDate(ep.publishedAt)
                                val dur = formatPreviewDuration(ep.durationSeconds)
                                val meta = if (date != null) "$date · $dur" else dur
                                Text(
                                    text = meta,
                                    style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
                                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                                    softWrap = false,
                                )
                            }
                            if (index < minOf(feed.episodes.size, 15) - 1) {
                                HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                            }
                        }
                        HorizontalDivider(color = MaterialTheme.colorScheme.outline)
                    }
                }
            }
        }
        Spacer(Modifier.height(4.dp))
    }
}

@Composable
private fun CompactSelect(
    selectedValue: String,
    options: List<LiteralSelectOption>,
    onSelect: (String) -> Unit,
    modifier: Modifier = Modifier,
) {
    var expanded by remember { mutableStateOf(false) }
    val selectedLabel = options.firstOrNull { it.value == selectedValue }?.label ?: selectedValue
    Box(modifier = modifier) {
        Surface(
            onClick = { expanded = true },
            shape = RoundedCornerShape(10.dp),
            color = MaterialTheme.colorScheme.background,
            border = BorderStroke(1.dp, MaterialTheme.colorScheme.outline),
            modifier = Modifier.fillMaxWidth().height(38.dp),
        ) {
            Box(
                contentAlignment = Alignment.CenterStart,
                modifier = Modifier.padding(horizontal = 10.dp),
            ) {
                Text(
                    text = selectedLabel,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        DropdownMenu(
            expanded = expanded,
            onDismissRequest = { expanded = false },
            containerColor = MaterialTheme.colorScheme.surface,
        ) {
            options.forEach { opt ->
                DropdownMenuItem(
                    text = { Text(opt.label, style = MaterialTheme.typography.bodySmall) },
                    onClick = {
                        expanded = false
                        onSelect(opt.value)
                    },
                )
            }
        }
    }
}

@Composable
private fun LoadingBlock() {
    Box(
        modifier = Modifier
            .fillMaxWidth()
            .padding(vertical = 32.dp),
        contentAlignment = Alignment.Center,
    ) {
        CircularProgressIndicator(
            modifier = Modifier.size(22.dp),
            strokeWidth = 2.dp,
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
    }
}

@Composable
private fun mionTextFieldColors() = OutlinedTextFieldDefaults.colors(
    focusedBorderColor = MaterialTheme.colorScheme.onSurfaceVariant,
    unfocusedBorderColor = MaterialTheme.colorScheme.outline,
    focusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
    unfocusedLabelColor = MaterialTheme.colorScheme.onSurfaceVariant,
    cursorColor = MaterialTheme.colorScheme.onBackground,
    focusedTextColor = MaterialTheme.colorScheme.onSurface,
    unfocusedTextColor = MaterialTheme.colorScheme.onSurface,
    focusedContainerColor = MaterialTheme.colorScheme.background,
    unfocusedContainerColor = MaterialTheme.colorScheme.background,
)

private fun formatPreviewDate(epochMs: Long): String? {
    if (epochMs <= 0) return null
    return SimpleDateFormat("yyyy/MM/dd", Locale.getDefault()).format(Date(epochMs))
}

private fun formatPreviewDuration(seconds: Long): String {
    val safe = seconds.coerceAtLeast(0)
    val hours = safe / 3600
    val minutes = (safe % 3600) / 60
    val secs = safe % 60
    return if (hours > 0) "%d:%02d:%02d".format(hours, minutes, secs) else "%d:%02d".format(minutes, secs)
}
