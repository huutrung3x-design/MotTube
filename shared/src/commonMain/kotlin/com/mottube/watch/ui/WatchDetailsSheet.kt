package com.mottube.watch.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.items
import androidx.compose.foundation.lazy.itemsIndexed
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.compositionLocalOf
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.runtime.staticCompositionLocalOf
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.metrolist.shared.generated.resources.Res
import com.metrolist.shared.generated.resources.description
import com.metrolist.shared.generated.resources.error
import com.metrolist.shared.generated.resources.retry
import com.metrolist.shared.generated.resources.watch_chapters
import com.metrolist.shared.generated.resources.watch_related
import com.metrolist.shared.ui.components.ModalBottomSheet
import com.metrolist.shared.utils.formatDuration
import com.mottube.watch.model.WatchVideo
import org.jetbrains.compose.resources.stringResource

/** Lets the player reach the watch screens without knowing about navigation. */
val LocalWatchActions = staticCompositionLocalOf<WatchActions?> { null }

/** True while a video plays: it has a description and chapters where a song has lyrics. */
val LocalPlayerShowsWatchVideo = compositionLocalOf { false }

private const val SHORT_DESCRIPTION_LINES = 4

/** Description, chapters and related videos of the video that is playing. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WatchDetailsSheet(
    title: String,
    state: WatchDetailsState,
    actions: WatchActions,
    onSeek: (positionMs: Long) -> Unit,
    onDismiss: () -> Unit,
) {
    val details by state.details.collectAsState()
    val followed by state.isFollowed.collectAsState()
    val related by state.related.list.collectAsState()
    var wholeDescription by remember(state) { mutableStateOf(false) }
    LaunchedEffect(state) { if (state.details.value == null) state.load() }
    ModalBottomSheet(onDismissRequest = onDismiss) {
        LazyColumn(
            contentPadding = PaddingValues(start = 16.dp, end = 16.dp, bottom = 24.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            item(key = "title") {
                Column(verticalArrangement = Arrangement.spacedBy(4.dp)) {
                    Text(details?.video?.title ?: title, style = MaterialTheme.typography.titleLarge)
                    details?.video?.details?.let {
                        Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodyMedium)
                    }
                }
            }
            details?.channel?.let { channel ->
                item(key = "channel") {
                    WatchChannelRow(
                        channel,
                        onClick = {
                            onDismiss()
                            actions.openChannel(channel.id)
                        },
                    ) { FollowButton(followed, state::setFollowed) }
                }
            }
            details?.description?.takeIf(String::isNotBlank)?.let { description ->
                item(key = "description") {
                    Column(
                        Modifier.fillMaxWidth().clickable { wholeDescription = !wholeDescription },
                        verticalArrangement = Arrangement.spacedBy(4.dp),
                    ) {
                        SheetTitle(stringResource(Res.string.description))
                        Text(
                            description,
                            style = MaterialTheme.typography.bodyMedium,
                            maxLines = if (wholeDescription) Int.MAX_VALUE else SHORT_DESCRIPTION_LINES,
                            overflow = TextOverflow.Ellipsis,
                        )
                    }
                }
            }
            details?.chapters?.takeIf { it.isNotEmpty() }?.let { chapters ->
                item(key = "chapters") { SheetTitle(stringResource(Res.string.watch_chapters)) }
                itemsIndexed(chapters, key = { index, _ -> "chapter:$index" }) { _, chapter ->
                    Row(
                        Modifier.fillMaxWidth().clickable { onSeek(chapter.startMs) }.padding(vertical = 8.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Text(formatDuration(chapter.startMs), color = MaterialTheme.colorScheme.primary)
                        Text(chapter.title, Modifier.weight(1f))
                    }
                }
            }
            val videos = related.items.filterIsInstance<WatchVideo>()
            if (videos.isNotEmpty()) {
                item(key = "related") { SheetTitle(stringResource(Res.string.watch_related)) }
                items(videos, key = WatchVideo::key) { video ->
                    WatchVideoRow(
                        video,
                        onClick = {
                            onDismiss()
                            actions.play(video)
                        },
                        actions = actions,
                    )
                }
            }
            when {
                related.isLoading || related.isLoadingMore -> {
                    item(key = "loading") {
                        Column(Modifier.fillMaxWidth().padding(24.dp), horizontalAlignment = Alignment.CenterHorizontally) {
                            CircularProgressIndicator()
                        }
                    }
                }

                related.failed || related.moreFailed -> {
                    item(key = "failed") {
                        Row(
                            Modifier.fillMaxWidth(),
                            horizontalArrangement = Arrangement.spacedBy(16.dp),
                            verticalAlignment = Alignment.CenterVertically,
                        ) {
                            Text(stringResource(Res.string.error), Modifier.weight(1f))
                            Button(onClick = if (related.failed) state::load else state.related::loadMore) {
                                Text(stringResource(Res.string.retry))
                            }
                        }
                    }
                }

                related.hasMore -> {
                    // Composed only once the end of the list comes into view.
                    item(key = "more") { LaunchedEffect(related.items.size) { state.related.loadMore() } }
                }
            }
        }
    }
}

@Composable
private fun SheetTitle(text: String) {
    Text(text, Modifier.padding(top = 8.dp), style = MaterialTheme.typography.titleMedium)
}
