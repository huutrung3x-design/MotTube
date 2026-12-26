package com.mottube.watch.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.lazy.grid.GridCells
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyGridScope
import androidx.compose.foundation.lazy.grid.LazyGridState
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.Button
import androidx.compose.material3.CircularProgressIndicator
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.getValue
import androidx.compose.runtime.rememberUpdatedState
import androidx.compose.runtime.snapshotFlow
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.dp
import com.metrolist.shared.generated.resources.Res
import com.metrolist.shared.generated.resources.error
import com.metrolist.shared.generated.resources.nothing_to_show
import com.metrolist.shared.generated.resources.retry
import com.mottube.watch.model.WatchChannel
import com.mottube.watch.model.WatchItem
import com.mottube.watch.model.WatchPlaylist
import com.mottube.watch.model.WatchVideo
import org.jetbrains.compose.resources.stringResource

/** How many items before the end the next page is asked for. */
private const val LOAD_AHEAD = 6

/** One column of wide cards on a phone, as many as fit on anything larger. */
internal val WatchGridCells = GridCells.Adaptive(300.dp)

/**
 * A list of videos, channels and playlists that loads on as it is scrolled. With [playAsQueue] a video is followed by the
 * ones after it, otherwise by its related videos.
 */
@Composable
internal fun WatchGrid(
    list: WatchList,
    actions: WatchActions,
    onRetry: () -> Unit,
    onLoadMore: () -> Unit,
    contentPadding: PaddingValues,
    modifier: Modifier = Modifier,
    state: LazyGridState = rememberLazyGridState(),
    playAsQueue: Boolean = false,
    header: LazyGridScope.() -> Unit = {},
) {
    LoadMoreNearEnd(state, enabled = list.hasMore && !list.isLoadingMore && !list.moreFailed, itemCount = list.items.size, onLoadMore)
    LazyVerticalGrid(
        columns = WatchGridCells,
        modifier = modifier,
        state = state,
        contentPadding = contentPadding,
        horizontalArrangement = Arrangement.spacedBy(16.dp),
        verticalArrangement = Arrangement.spacedBy(8.dp),
    ) {
        header()
        items(
            list.items,
            key = WatchItem::key,
            span = { if (it is WatchVideo) GridItemSpan(1) else GridItemSpan(maxLineSpan) },
            contentType = { it::class },
        ) { item ->
            when (item) {
                is WatchVideo -> {
                    val queue = if (playAsQueue) list.items.filterIsInstance<WatchVideo>() else emptyList()
                    WatchVideoCard(item, onClick = { actions.play(item, queue) }, actions = actions)
                }

                is WatchChannel -> {
                    WatchChannelRow(item, onClick = { actions.openChannel(item.id) })
                }

                is WatchPlaylist -> {
                    WatchPlaylistRow(item, onClick = { actions.openPlaylist(item.id) })
                }
            }
        }
        when {
            list.isLoading || list.isLoadingMore -> loadingItem()
            list.failed -> messageItem(onRetry)
            list.moreFailed -> messageItem(onLoadMore)
            list.items.isEmpty() -> messageItem(onRetry = null)
        }
    }
}

@Composable
private fun LoadMoreNearEnd(
    state: LazyGridState,
    enabled: Boolean,
    itemCount: Int,
    onLoadMore: () -> Unit,
) {
    val load by rememberUpdatedState(onLoadMore)
    // The item count restarts the check, so a page too short to fill the screen is followed by another one.
    LaunchedEffect(state, enabled, itemCount) {
        if (!enabled) return@LaunchedEffect
        snapshotFlow {
            val layout = state.layoutInfo
            (layout.visibleItemsInfo.lastOrNull()?.index ?: 0) >= layout.totalItemsCount - LOAD_AHEAD
        }.collect { nearEnd -> if (nearEnd) load() }
    }
}

internal fun LazyGridScope.loadingItem() {
    item(key = "loading", span = { GridItemSpan(maxLineSpan) }) {
        Box(Modifier.fillMaxWidth().padding(24.dp), contentAlignment = Alignment.Center) { CircularProgressIndicator() }
    }
}

/** Tells that there is nothing here, or that loading failed when there is something to [onRetry]. */
internal fun LazyGridScope.messageItem(onRetry: (() -> Unit)?) {
    item(key = "message", span = { GridItemSpan(maxLineSpan) }) {
        Column(
            Modifier.fillMaxWidth().padding(24.dp),
            horizontalAlignment = Alignment.CenterHorizontally,
            verticalArrangement = Arrangement.spacedBy(12.dp),
        ) {
            Text(
                stringResource(if (onRetry == null) Res.string.nothing_to_show else Res.string.error),
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                textAlign = TextAlign.Center,
            )
            if (onRetry != null) Button(onClick = onRetry) { Text(stringResource(Res.string.retry)) }
        }
    }
}
