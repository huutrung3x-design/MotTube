package com.mottube.watch.ui

import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.WindowInsets
import androidx.compose.foundation.layout.calculateEndPadding
import androidx.compose.foundation.layout.calculateStartPadding
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.lazy.grid.GridItemSpan
import androidx.compose.foundation.lazy.grid.rememberLazyGridState
import androidx.compose.material3.Button
import androidx.compose.material3.ExperimentalMaterial3Api
import androidx.compose.material3.FilterChip
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.OutlinedButton
import androidx.compose.material3.Scaffold
import androidx.compose.material3.Text
import androidx.compose.material3.TopAppBar
import androidx.compose.runtime.Composable
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import androidx.compose.runtime.key
import androidx.compose.ui.Modifier
import androidx.compose.ui.platform.LocalLayoutDirection
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.Dp
import androidx.compose.ui.unit.dp
import com.metrolist.shared.generated.resources.Res
import com.metrolist.shared.generated.resources.back
import com.metrolist.shared.generated.resources.watch_filter_playlists
import com.metrolist.shared.generated.resources.watch_filter_videos
import com.metrolist.shared.generated.resources.watch_follow
import com.metrolist.shared.generated.resources.watch_following
import com.metrolist.shared.generated.resources.watch_play_all
import com.metrolist.shared.generated.resources.watch_section_live
import com.metrolist.shared.ui.icons.MetrolistIcons
import com.mottube.watch.model.ChannelSection
import com.mottube.watch.model.WatchVideo
import org.jetbrains.compose.resources.stringResource

@Composable
fun WatchChannelScreen(
    state: WatchChannelState,
    actions: WatchActions,
    onBack: () -> Unit,
    bottomPadding: Dp,
    modifier: Modifier = Modifier,
) {
    val ui by state.ui.collectAsState()
    val followed by state.isFollowed.collectAsState()
    WatchPage(title = ui.channel?.name.orEmpty(), onBack = onBack, bottomPadding = bottomPadding, modifier = modifier) { padding ->
        // Each section remembers its own list and place.
        key(ui.section) {
            val pager = state.pager(ui.section)
            val list by pager.list.collectAsState()
            WatchGrid(
                list = list,
                actions = actions,
                onRetry = pager::load,
                onLoadMore = pager::loadMore,
                contentPadding = padding,
                modifier = Modifier.fillMaxSize(),
                state = rememberLazyGridState(),
            ) {
                item(key = "header", span = { GridItemSpan(maxLineSpan) }) {
                    Column {
                        ui.channel?.let { channel ->
                            WatchChannelRow(channel, onClick = {}) { FollowButton(followed, state::setFollowed) }
                        }
                        Row(horizontalArrangement = Arrangement.spacedBy(8.dp)) {
                            ui.sections.forEach { section ->
                                FilterChip(
                                    selected = section == ui.section,
                                    onClick = { state.select(section) },
                                    label = { Text(section.label()) },
                                )
                            }
                        }
                    }
                }
            }
        }
    }
}

@Composable
fun WatchPlaylistScreen(
    state: WatchPlaylistState,
    actions: WatchActions,
    onBack: () -> Unit,
    bottomPadding: Dp,
    modifier: Modifier = Modifier,
) {
    val ui by state.ui.collectAsState()
    val list by state.pager.list.collectAsState()
    WatchPage(title = ui.title.orEmpty(), onBack = onBack, bottomPadding = bottomPadding, modifier = modifier) { padding ->
        WatchGrid(
            list = list,
            actions = actions,
            onRetry = state.pager::load,
            onLoadMore = state.pager::loadMore,
            contentPadding = padding,
            modifier = Modifier.fillMaxSize(),
            playAsQueue = true,
        ) {
            val videos = list.items.filterIsInstance<WatchVideo>().filterNot { it.membersOnly }
            if (videos.isNotEmpty()) {
                item(key = "header", span = { GridItemSpan(maxLineSpan) }) {
                    Column(verticalArrangement = Arrangement.spacedBy(8.dp)) {
                        ui.details?.let { Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant) }
                        Button(onClick = { actions.play(videos.first(), videos) }) { Text(stringResource(Res.string.watch_play_all)) }
                    }
                }
            }
        }
    }
}

@Composable
internal fun FollowButton(
    followed: Boolean,
    onChange: (Boolean) -> Unit,
) {
    if (followed) {
        OutlinedButton(onClick = { onChange(false) }) { Text(stringResource(Res.string.watch_following)) }
    } else {
        Button(onClick = { onChange(true) }) { Text(stringResource(Res.string.watch_follow)) }
    }
}

@OptIn(ExperimentalMaterial3Api::class)
@Composable
private fun WatchPage(
    title: String,
    onBack: () -> Unit,
    bottomPadding: Dp,
    modifier: Modifier,
    content: @Composable (PaddingValues) -> Unit,
) {
    Scaffold(
        modifier = modifier,
        contentWindowInsets = WindowInsets(0),
        topBar = {
            TopAppBar(
                title = { Text(title, maxLines = 1, overflow = TextOverflow.Ellipsis) },
                navigationIcon = {
                    IconButton(onClick = onBack) {
                        Icon(MetrolistIcons.AutoMirrored.Filled.ArrowBack, stringResource(Res.string.back))
                    }
                },
            )
        },
    ) { padding ->
        val direction = LocalLayoutDirection.current
        content(
            PaddingValues(
                start = padding.calculateStartPadding(direction) + 16.dp,
                top = padding.calculateTopPadding(),
                end = padding.calculateEndPadding(direction) + 16.dp,
                bottom = bottomPadding + 16.dp,
            ),
        )
    }
}

@Composable
private fun ChannelSection.label(): String =
    stringResource(
        when (this) {
            ChannelSection.VIDEOS -> Res.string.watch_filter_videos
            ChannelSection.LIVE -> Res.string.watch_section_live
            ChannelSection.PLAYLISTS -> Res.string.watch_filter_playlists
        },
    )
