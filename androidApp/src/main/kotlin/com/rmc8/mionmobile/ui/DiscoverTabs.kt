package com.rmc8.mionmobile.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.text.KeyboardActions
import androidx.compose.foundation.text.KeyboardOptions
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.filled.Search
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.rmc8.mionmobile.R
import com.rmc8.mionmobile.shared.DirectoryPodcast

@Composable
internal fun DiscoverSearchTab(
    searchQuery: String,
    onSearchQueryChange: (String) -> Unit,
    country: String,
    onCountryChange: (String) -> Unit,
    lang: String,
    onLangChange: (String) -> Unit,
    searching: Boolean,
    hasSearched: Boolean,
    searchResults: List<DirectoryPodcast>,
    searchPage: Int,
    searchHasMore: Boolean,
    searchError: String?,
    subscribedByUrl: Map<String, Long>,
    subscribingUrls: Set<String>,
    contentPadding: PaddingValues,
    onSearch: (query: String, country: String, lang: String, page: Int) -> Unit,
    onOpenPreview: (DirectoryPodcast) -> Unit,
    onSubscribe: (String, DirectoryPodcast?) -> Unit,
    onUnsubscribe: (podcastId: Long, title: String, rssUrl: String?) -> Unit,
) {
    val countryOptions = COUNTRY_OPTIONS.map { it.value to stringResource(it.labelRes) }
    val langOptions = LANG_OPTIONS.map { it.value to it.label }
    val submitSearch: (Int) -> Unit = { targetPage ->
        if (searchQuery.isNotBlank()) {
            onSearch(searchQuery, country, lang, targetPage)
        }
    }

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
                    onValueChange = onSearchQueryChange,
                    placeholder = { Text(stringResource(R.string.discover_search_placeholder)) },
                    modifier = Modifier
                        .weight(1f)
                        .mionFieldLabel(R.string.discover_search_placeholder),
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
                MionSelect(
                    selectedValue = country,
                    options = countryOptions,
                    onSelect = onCountryChange,
                    modifier = Modifier.weight(1f),
                )
                MionSelect(
                    selectedValue = lang,
                    options = langOptions,
                    onSelect = onLangChange,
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
                    itemsIndexed(
                        items = searchResults,
                        key = { _, item -> item.id + (item.rssUrl ?: "") },
                        contentType = { _, _ -> "search_result" },
                    ) { index, item ->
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

@Composable
internal fun DiscoverChartsTab(
    country: String,
    onCountryChange: (String) -> Unit,
    chartGenre: String,
    onChartGenreChange: (String) -> Unit,
    chartLimit: String,
    onChartLimitChange: (String) -> Unit,
    charts: List<DirectoryPodcast>,
    chartsLoading: Boolean,
    chartsError: String?,
    subscribedByUrl: Map<String, Long>,
    subscribingUrls: Set<String>,
    contentPadding: PaddingValues,
    onOpenPreview: (DirectoryPodcast) -> Unit,
    onSubscribe: (String, DirectoryPodcast?) -> Unit,
    onUnsubscribe: (podcastId: Long, title: String, rssUrl: String?) -> Unit,
) {
    val countryOptions = COUNTRY_OPTIONS.map { it.value to stringResource(it.labelRes) }
    val genreOptions = CHART_GENRES.map { it.value to stringResource(it.labelRes) }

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
                MionSelect(
                    selectedValue = country,
                    options = countryOptions,
                    onSelect = onCountryChange,
                    modifier = Modifier.weight(1.1f),
                )
                MionSelect(
                    selectedValue = chartGenre,
                    options = genreOptions,
                    onSelect = onChartGenreChange,
                    modifier = Modifier.weight(1.2f),
                )
                MionSelect(
                    selectedValue = chartLimit,
                    options = CHART_LIMITS.map { it.value to it.label },
                    onSelect = onChartLimitChange,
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
                    itemsIndexed(
                        items = charts,
                        key = { _, item -> item.id },
                        contentType = { _, _ -> "chart_item" },
                    ) { index, item ->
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

@Composable
internal fun DiscoverRssTab(
    rssUrl: String,
    onRssUrlChange: (String) -> Unit,
    addingRss: Boolean,
    contentPadding: PaddingValues,
    onSubmit: () -> Unit,
) {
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
                onValueChange = onRssUrlChange,
                placeholder = { Text("https://example.com/feed.xml") },
                singleLine = true,
                shape = RoundedCornerShape(10.dp),
                colors = mionTextFieldColors(),
                keyboardOptions = KeyboardOptions(imeAction = ImeAction.Done),
                keyboardActions = KeyboardActions(onDone = { onSubmit() }),
                modifier = Modifier
                    .weight(1f)
                    .mionFieldLabel(R.string.discover_rss_label),
            )
            Button(
                onClick = onSubmit,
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
