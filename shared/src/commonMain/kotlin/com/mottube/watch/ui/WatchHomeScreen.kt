package com.mottube.watch.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.LazyVerticalGrid
import androidx.compose.foundation.lazy.grid.items
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.SegmentedButton
import androidx.compose.material3.SegmentedButtonDefaults
import androidx.compose.material3.SingleChoiceSegmentedButtonRow
import androidx.compose.material3.Text
import androidx.compose.material3.pulltorefresh.PullToRefreshBox
import androidx.compose.material3.pulltorefresh.PullToRefreshDefaults
import androidx.compose.material3.pulltorefresh.rememberPullToRefreshState
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.text.style.TextAlign
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.metrolist.shared.generated.resources.Res
import com.metrolist.shared.generated.resources.watch_find_videos
import com.metrolist.shared.generated.resources.watch_home_empty
import com.metrolist.shared.generated.resources.watch_mode_listen
import com.metrolist.shared.generated.resources.watch_mode_watch
import com.metrolist.shared.generated.resources.watch_shelf_account
import com.metrolist.shared.generated.resources.watch_shelf_continue
import com.metrolist.shared.generated.resources.watch_shelf_followed
import com.metrolist.shared.generated.resources.watch_shelf_related
import com.mottube.watch.store.ShelfKind
import kotlinx.coroutines.flow.Flow
import org.jetbrains.compose.resources.stringResource

/** Switches the home page between videos and music. */
@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WatchModeSwitch(
    watching: Boolean,
    onChange: (Boolean) -> Unit,
    modifier: Modifier = Modifier,
) {
    SingleChoiceSegmentedButtonRow(modifier) {
        listOf(true to Res.string.watch_mode_watch, false to Res.string.watch_mode_listen).forEachIndexed { index, (value, label) ->
            SegmentedButton(
                selected = watching == value,
                onClick = { onChange(value) },
                shape = SegmentedButtonDefaults.itemShape(index, 2),
                icon = {},
            ) { Text(stringResource(label), maxLines = 1) }
        }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
fun WatchHomeScreen(
    state: WatchHomeState,
    actions: WatchActions,
    onSearch: () -> Unit,
    topPadding: Dp,
    bottomPadding: Dp,
    scrollToTopEvents: Flow<Long>,
    modifier: Modifier = Modifier,
) {
    val ui by state.ui.collectAsState()
    val shelves by state.shelves.collectAsState()
    val gridState = rememberLazyGridState()
    LaunchedEffect(state) { state.refresh() }
    LaunchedEffect(scrollToTopEvents) {
        var newest = Long.MIN_VALUE
        var replayed = false
        // The flow repeats its last event to every new listener, which is not a request to scroll now.
        scrollToTopEvents.collect { event ->
            if (replayed && event > newest) gridState.animateScrollToItem(0)
            replayed = true
            newest = event
        }
    }
    val pullState = rememberPullToRefreshState()
    PullToRefreshBox(
        isRefreshing = ui.isRefreshing,
        onRefresh = { state.refresh(force = true) },
        modifier = modifier.fillMaxSize(),
        state = pullState,
        indicator = {
            PullToRefreshDefaults.Indicator(
                state = pullState,
                isRefreshing = ui.isRefreshing,
                modifier = Modifier.align(Alignment.TopCenter).padding(top = topPadding),
            )
        },
    ) {
        LazyVerticalGrid(
            columns = WatchGridCells,
            modifier = Modifier.fillMaxSize(),
            state = gridState,
            contentPadding = PaddingValues(start = 16.dp, top = topPadding, end = 16.dp, bottom = bottomPadding + 16.dp),
            horizontalArrangement = Arrangement.spacedBy(16.dp),
            verticalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            shelves.orEmpty().forEach { shelf ->
                item(key = "title:${shelf.kind}", span = { GridItemSpan(maxLineSpan) }) {
                    Text(
                        shelf.kind.title(),
                        Modifier.padding(top = 12.dp, bottom = 4.dp),
                        style = MaterialTheme.typography.titleMedium,
                    )
                }
                if (shelf.kind == ShelfKind.CONTINUE) {
                    item(key = "row:${shelf.kind}", span = { GridItemSpan(maxLineSpan) }) {
                        LazyRow(horizontalArrangement = Arrangement.spacedBy(12.dp)) {
                            items(shelf.entries, key = { it.video.id }) { entry ->
                                WatchVideoCard(
                                    entry.video,
                                    onClick = { actions.play(entry.video) },
                                    actions = actions,
                                    modifier = Modifier.width(240.dp),
                                    watchedFraction = entry.watchedFraction,
                                    onRemove = { state.forget(entry.video.id) },
                                )
                            }
                        }
                    }
                } else {
                    items(shelf.entries, key = { "${shelf.kind}:${it.video.id}" }, contentType = { "video" }) { entry ->
                        WatchVideoCard(
                            entry.video,
                            onClick = { actions.play(entry.video) },
                            actions = actions,
                            publishedAt = entry.publishedAt,
                        )
                    }
                }
            }
            if (ui.failed) {
                messageItem { state.refresh(force = true) }
            } else if (shelves?.isEmpty() == true && !ui.isRefreshing) {
                item(key = "empty", span = { GridItemSpan(maxLineSpan) }) {
                    Column(
                        Modifier.fillMaxWidth().padding(horizontal = 16.dp, vertical = 64.dp),
                        horizontalAlignment = Alignment.CenterHorizontally,
                        verticalArrangement = Arrangement.spacedBy(16.dp),
                    ) {
                        Text(stringResource(Res.string.watch_home_empty), textAlign = TextAlign.Center)
                        Button(onClick = onSearch) { Text(stringResource(Res.string.watch_find_videos)) }
                    }
                }
            }
        }
    }
}

@Composable
private fun ShelfKind.title(): String =
    stringResource(
        when (this) {
            ShelfKind.CONTINUE -> Res.string.watch_shelf_continue
            ShelfKind.FOLLOWED -> Res.string.watch_shelf_followed
            ShelfKind.ACCOUNT -> Res.string.watch_shelf_account
            ShelfKind.RELATED -> Res.string.watch_shelf_related
        },
    )
