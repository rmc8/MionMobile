package com.rmc8.mionmobile.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material3.Button
import androidx.compose.material3.HorizontalDivider
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.OutlinedTextField
import androidx.compose.material3.OutlinedTextFieldDefaults
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.saveable.rememberSaveable
import androidx.compose.runtime.setValue
import androidx.compose.ui.Modifier
import androidx.compose.ui.res.stringResource
import androidx.compose.ui.unit.dp
import com.rmc8.mionmobile.R
import com.rmc8.mionmobile.shared.MionAskAnswer
import com.rmc8.mionmobile.shared.MionSearchResult

@Composable
fun SemanticSearchScreen(
    results: List<MionSearchResult>,
    answer: MionAskAnswer?,
    loading: Boolean,
    error: String?,
    contentPadding: PaddingValues,
    onSearch: (String) -> Unit,
    onAsk: (String) -> Unit,
    onOpenEpisode: (Long) -> Unit,
) {
    var query by rememberSaveable { mutableStateOf("") }

    Column(
        modifier = Modifier
            .fillMaxSize()
            .verticalScroll(rememberScrollState())
            .padding(
                top = contentPadding.calculateTopPadding() + 12.dp,
                bottom = contentPadding.calculateBottomPadding() + 24.dp,
                start = 16.dp,
                end = 16.dp,
            ),
        verticalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        OutlinedTextField(
            value = query,
            onValueChange = { query = it },
            placeholder = { Text(stringResource(R.string.semantic_search_placeholder)) },
            singleLine = true,
            shape = RoundedCornerShape(10.dp),
            colors = OutlinedTextFieldDefaults.colors(
                focusedBorderColor = MaterialTheme.colorScheme.onSurfaceVariant,
                unfocusedBorderColor = MaterialTheme.colorScheme.outline,
            ),
            modifier = Modifier.fillMaxWidth(),
        )
        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
            Button(
                onClick = { onSearch(query) },
                enabled = !loading && query.isNotBlank(),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.height(36.dp),
            ) {
                Text(stringResource(R.string.semantic_search_action))
            }
            OutlinedButton(
                onClick = { onAsk(query) },
                enabled = !loading && query.isNotBlank(),
                shape = RoundedCornerShape(10.dp),
                modifier = Modifier.height(36.dp),
            ) {
                Text(stringResource(R.string.semantic_ask_action))
            }
        }

        if (error != null) {
            Text(
                text = error,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        answer?.let { answerData ->
            if (answerData.answer.isNotBlank()) {
                Text(
                    text = stringResource(R.string.semantic_answer_title),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                )
                Text(
                    text = answerData.answer,
                    style = MaterialTheme.typography.bodyMedium,
                )
            }
            if (answerData.citations.isNotEmpty()) {
                Text(
                    text = stringResource(R.string.semantic_citations),
                    style = MaterialTheme.typography.labelMedium,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    modifier = Modifier.padding(top = 4.dp),
                )
                answerData.citations.forEach { citation ->
                    SearchResultRow(citation, onOpenEpisode)
                }
            }
        }

        if (!loading && answer == null && error == null && results.isEmpty() && query.isBlank()) {
            // idle state: nothing to show
        } else if (!loading && answer == null && error == null && results.isEmpty()) {
            Text(
                text = stringResource(R.string.semantic_empty),
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
            )
        }

        results.forEach { result ->
            SearchResultRow(result, onOpenEpisode)
        }
    }
}

@Composable
private fun SearchResultRow(
    result: MionSearchResult,
    onOpenEpisode: (Long) -> Unit,
) {
    Column(
        modifier = Modifier
            .fillMaxWidth()
            .clickable { onOpenEpisode(result.episodeId) }
            .padding(vertical = 8.dp),
        verticalArrangement = Arrangement.spacedBy(2.dp),
    ) {
        Text(
            text = result.episodeTitle,
            style = MaterialTheme.typography.bodyMedium,
            maxLines = 2,
        )
        Text(
            text = "${result.podcastTitle} · ${formatDurationSeconds(result.startTimeSeconds.toLong())}",
            style = MaterialTheme.typography.labelSmall.copy(fontFeatureSettings = "tnum"),
            color = MaterialTheme.colorScheme.onSurfaceVariant,
        )
        if (result.snippet.isNotBlank()) {
            Text(
                text = result.snippet,
                style = MaterialTheme.typography.bodySmall,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                maxLines = 3,
            )
        }
    }
    HorizontalDivider(color = MaterialTheme.colorScheme.outline)
}
