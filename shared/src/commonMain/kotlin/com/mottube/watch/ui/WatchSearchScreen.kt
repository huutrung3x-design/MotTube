package com.mottube.watch.ui

import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.statusBars
import androidx.compose.foundation.layout.windowInsetsPadding
import androidx.compose.foundation.lazy.LazyColumn
import androidx.compose.foundation.lazy.LazyRow
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.foundation.lazy.items
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.runtime.remember
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.focus.FocusRequester
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.metrolist.shared.generated.resources.Res
import com.metrolist.shared.generated.resources.back
import com.metrolist.shared.generated.resources.clear
import com.metrolist.shared.generated.resources.filter_all
import com.metrolist.shared.generated.resources.watch_filter_channels
import com.metrolist.shared.generated.resources.watch_filter_playlists
import com.metrolist.shared.generated.resources.watch_filter_videos
import com.metrolist.shared.generated.resources.watch_search_hint
import com.metrolist.shared.ui.icons.MetrolistIcons
import com.metrolist.shared.ui.screens.SearchBar
import com.mottube.watch.model.WatchFilter
import org.jetbrains.compose.resources.stringResource

@Composable
fun WatchSearchScreen(
    state: WatchSearchState,
    actions: WatchActions,
    bottomPadding: Dp,
    modifier: Modifier = Modifier,
    focusRequester: FocusRequester = remember { FocusRequester() },
) {
    val ui by state.ui.collectAsState()
    val results by state.results.collectAsState()
    Column(modifier.fillMaxSize().windowInsetsPadding(WindowInsets.statusBars)) {
        SearchBar(
            query = ui.query,
            onQueryChange = state::onQueryChange,
            onSearch = state::submit,
            onClear = { state.onQueryChange("") },
            onBack = state::backToQuery,
            onMicrophoneClick = null,
            microphoneContentDescription = "",
            isQuerySubmitted = ui.submitted != null,
            focusRequester = focusRequester,
            placeholder = stringResource(Res.string.watch_search_hint),
            backLabel = stringResource(Res.string.back),
            clearLabel = stringResource(Res.string.clear),
        )
        LazyRow(
            contentPadding = PaddingValues(horizontal = 16.dp),
            horizontalArrangement = Arrangement.spacedBy(8.dp),
        ) {
            items(WatchFilter.entries) { filter ->
                FilterChip(
                    selected = filter == ui.filter,
                    onClick = { state.selectFilter(filter) },
                    label = { Text(filter.label()) },
                )
            }
        }
        if (ui.submitted == null) {
            LazyColumn(Modifier.weight(1f), contentPadding = PaddingValues(bottom = bottomPadding)) {
                items(ui.suggestions, key = { it }) { suggestion ->
                    Row(
                        Modifier
                            .fillMaxWidth()
                            .clickable { state.submit(suggestion) }
                            .padding(horizontal = 20.dp, vertical = 14.dp),
                        horizontalArrangement = Arrangement.spacedBy(16.dp),
                        verticalAlignment = Alignment.CenterVertically,
                    ) {
                        Icon(MetrolistIcons.Outlined.Search, null, tint = MaterialTheme.colorScheme.onSurfaceVariant)
                        Text(suggestion)
                    }
                }
            }
        } else {
            // Another search or filter starts at the top again.
            key(ui.submitted, ui.filter) {
                WatchGrid(
                    list = results,
                    actions = actions,
                    onRetry = state::retry,
                    onLoadMore = state::loadMore,
                    contentPadding = PaddingValues(start = 16.dp, top = 8.dp, end = 16.dp, bottom = bottomPadding),
                    modifier = Modifier.weight(1f),
                    state = rememberLazyGridState(),
                )
            }
        }
    }
}

@Composable
private fun WatchFilter.label(): String =
    stringResource(
        when (this) {
            WatchFilter.ALL -> Res.string.filter_all
            WatchFilter.VIDEOS -> Res.string.watch_filter_videos
            WatchFilter.CHANNELS -> Res.string.watch_filter_channels
            WatchFilter.PLAYLISTS -> Res.string.watch_filter_playlists
        },
    )
