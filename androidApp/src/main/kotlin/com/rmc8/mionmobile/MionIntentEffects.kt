package com.rmc8.mionmobile

import android.content.ClipboardManager
import android.content.Context
import android.content.Intent
import androidx.compose.material3.SnackbarDuration
import androidx.compose.material3.SnackbarHostState
import androidx.compose.material3.SnackbarResult
import androidx.compose.runtime.Composable
import androidx.compose.runtime.DisposableEffect
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.lifecycle.Lifecycle
import androidx.lifecycle.LifecycleEventObserver
import androidx.lifecycle.compose.LocalLifecycleOwner
import androidx.navigation3.runtime.NavBackStack
import androidx.navigation3.runtime.NavKey
import com.rmc8.mionmobile.shared.Podcast
import kotlinx.coroutines.launch

private val URL_REGEX = Regex("""https?://\S+""")
private val FEED_HINTS = listOf(".xml", "/rss", "/feed", "youtube.com", "youtu.be", "podcasts.apple.com")

internal fun extractFirstUrl(text: String): String? =
    URL_REGEX.find(text)?.value?.trimEnd('.', ',', '。', '、')

internal fun looksLikeFeedUrl(url: String): Boolean =
    FEED_HINTS.any { url.contains(it, ignoreCase = true) }

@Composable
internal fun MionIncomingIntentEffect(
    intent: Intent?,
    viewModel: MainViewModel,
    backStack: NavBackStack<NavKey>,
    onSelectTopLevel: (NavKey) -> Unit,
    onConsumed: () -> Unit,
) {
    LaunchedEffect(intent) {
        val current = intent ?: return@LaunchedEffect
        when (current.action) {
            Intent.ACTION_SEND -> {
                val text = current.getStringExtra(Intent.EXTRA_TEXT)?.trim().orEmpty()
                val url = extractFirstUrl(text)
                if (!url.isNullOrBlank()) {
                    viewModel.addPodcast(url)
                }
            }

            Intent.ACTION_VIEW -> {
                val uri = current.data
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

                        "new" -> onSelectTopLevel(NewEpisodesRoute)
                        "queue" -> onSelectTopLevel(QueueRoute)
                        "search" -> backStack.add(SemanticSearchRoute)
                    }
                }
            }
        }
        onConsumed()
    }
}

@Composable
internal fun MionClipboardSubscriptionEffect(
    context: Context,
    podcasts: List<Podcast>,
    viewModel: MainViewModel,
    snackbarHostState: SnackbarHostState,
) {
    val lifecycleOwner = LocalLifecycleOwner.current
    val scope = rememberCoroutineScope()
    var lastClipboardUrl by remember { mutableStateOf<String?>(null) }
    DisposableEffect(lifecycleOwner) {
        val observer = LifecycleEventObserver { _, event ->
            if (event == Lifecycle.Event.ON_RESUME) {
                val clipboard = context.getSystemService(ClipboardManager::class.java)
                val clipText = runCatching {
                    val clip = clipboard?.primaryClip
                    if (clip != null && clip.itemCount > 0) {
                        clip.getItemAt(0).coerceToText(context).toString()
                    } else {
                        null
                    }
                }.getOrNull()
                val url = clipText?.let(::extractFirstUrl)
                val looksLikeFeed = url != null && looksLikeFeedUrl(url)
                if (looksLikeFeed && url != lastClipboardUrl && podcasts.none { it.feedUrl == url }) {
                    lastClipboardUrl = url
                    scope.launch {
                        val result = snackbarHostState.showSnackbar(
                            message = context.getString(R.string.clipboard_subscribe_prompt, url),
                            actionLabel = context.getString(R.string.common_subscribe),
                            duration = SnackbarDuration.Long,
                        )
                        if (result == SnackbarResult.ActionPerformed) {
                            viewModel.addPodcast(url)
                        }
                    }
                }
            }
        }
        lifecycleOwner.lifecycle.addObserver(observer)
        onDispose { lifecycleOwner.lifecycle.removeObserver(observer) }
    }
}
