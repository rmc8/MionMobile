package com.rmc8.mionmobile.ui

import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.padding
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.ModalBottomSheet
import androidx.compose.material3.PrimaryTabRow
import androidx.compose.material3.SheetValue
import androidx.compose.material3.Tab
import androidx.compose.material3.Text
import androidx.compose.material3.rememberBottomSheetState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import com.rmc8.mionmobile.R
import com.rmc8.mionmobile.shared.DirectoryPodcast
import com.rmc8.mionmobile.shared.ParsedFeed

private enum class DiscoverTab(val labelRes: Int) {
    SEARCH(R.string.discover_tab_search),
    CHARTS(R.string.discover_tab_charts),
    RSS(R.string.discover_tab_rss),
}

internal data class ResSelectOption(val value: String, val labelRes: Int)
internal data class LiteralSelectOption(val value: String, val label: String)

internal val COUNTRY_OPTIONS = listOf(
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

internal val LANG_OPTIONS = listOf(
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

internal val CHART_GENRES = listOf(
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

internal val CHART_LIMITS = listOf(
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
            DiscoverTab.SEARCH -> DiscoverSearchTab(
                searchQuery = searchQuery,
                onSearchQueryChange = { searchQuery = it },
                country = country,
                onCountryChange = { country = it },
                lang = lang,
                onLangChange = { lang = it },
                searching = searching,
                hasSearched = hasSearched,
                searchResults = searchResults,
                searchPage = searchPage,
                searchHasMore = searchHasMore,
                searchError = searchError,
                subscribedByUrl = subscribedByUrl,
                subscribingUrls = subscribingUrls,
                contentPadding = contentPadding,
                onSearch = onSearch,
                onOpenPreview = onOpenPreview,
                onSubscribe = onSubscribe,
                onUnsubscribe = onUnsubscribe,
            )

            DiscoverTab.CHARTS -> DiscoverChartsTab(
                country = country,
                onCountryChange = { country = it },
                chartGenre = chartGenre,
                onChartGenreChange = { chartGenre = it },
                chartLimit = chartLimit,
                onChartLimitChange = { chartLimit = it },
                charts = charts,
                chartsLoading = chartsLoading,
                chartsError = chartsError,
                subscribedByUrl = subscribedByUrl,
                subscribingUrls = subscribingUrls,
                contentPadding = contentPadding,
                onOpenPreview = onOpenPreview,
                onSubscribe = onSubscribe,
                onUnsubscribe = onUnsubscribe,
            )

            DiscoverTab.RSS -> DiscoverRssTab(
                rssUrl = rssUrl,
                onRssUrlChange = { rssUrl = it },
                addingRss = addingRss,
                contentPadding = contentPadding,
                onSubmit = submitRss,
            )
        }
    }

    if (previewSeed != null) {
        val previewRssUrl = previewSeed.rssUrl
        val subscribedId = previewRssUrl?.let { subscribedByUrl[it] }
        val isBusy = previewRssUrl != null && previewRssUrl in subscribingUrls
        ModalBottomSheet(
            onDismissRequest = onClosePreview,
            sheetState = rememberBottomSheetState(
                initialValue = SheetValue.Hidden,
                enabledValues = setOf(SheetValue.Hidden, SheetValue.Expanded),
            ),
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
