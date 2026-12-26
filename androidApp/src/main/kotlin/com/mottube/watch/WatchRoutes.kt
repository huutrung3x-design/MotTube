package com.mottube.watch

import androidx.activity.compose.BackHandler
import androidx.compose.runtime.Composable
import androidx.compose.runtime.LaunchedEffect
import androidx.compose.runtime.collectAsState
import androidx.compose.runtime.getValue
import com.metrolist.android.LocalMiniPlayerBottomInset
import com.metrolist.android.ui.component.tabContentTopPadding
import com.mottube.watch.ui.LocalWatchActions
import com.mottube.watch.ui.WatchChannelScreen
import com.mottube.watch.ui.WatchHomeScreen
import com.mottube.watch.ui.WatchPlaylistScreen
import com.mottube.watch.ui.WatchSearchScreen
import kotlinx.coroutines.flow.Flow
import org.koin.compose.viewmodel.koinViewModel
import org.koin.core.parameter.parametersOf

@Composable
fun WatchHomeRoute(
    onSearch: () -> Unit,
    scrollToTopEvents: Flow<Long>,
) {
    val actions = LocalWatchActions.current ?: return
    WatchHomeScreen(
        state = koinViewModel<WatchHomeViewModel>().state,
        actions = actions,
        onSearch = onSearch,
        topPadding = tabContentTopPadding(),
        bottomPadding = LocalMiniPlayerBottomInset.current,
        scrollToTopEvents = scrollToTopEvents,
    )
}

@Composable
fun WatchSearchRoute(onResultsVisible: (Boolean) -> Unit) {
    val actions = LocalWatchActions.current ?: return
    val state = koinViewModel<WatchSearchViewModel>().state
    val ui by state.ui.collectAsState()
    val showsResults = ui.submitted != null
    LaunchedEffect(showsResults) { onResultsVisible(showsResults) }
    BackHandler(enabled = showsResults, onBack = state::backToQuery)
    WatchSearchScreen(state, actions, bottomPadding = LocalMiniPlayerBottomInset.current)
}

@Composable
fun WatchChannelRoute(
    channelId: String,
    onBack: () -> Unit,
) {
    val actions = LocalWatchActions.current ?: return
    val viewModel = koinViewModel<WatchChannelViewModel>(key = channelId) { parametersOf(channelId) }
    WatchChannelScreen(viewModel.state, actions, onBack, bottomPadding = LocalMiniPlayerBottomInset.current)
}

@Composable
fun WatchPlaylistRoute(
    playlistId: String,
    onBack: () -> Unit,
) {
    val actions = LocalWatchActions.current ?: return
    val viewModel = koinViewModel<WatchPlaylistViewModel>(key = playlistId) { parametersOf(playlistId) }
    WatchPlaylistScreen(viewModel.state, actions, onBack, bottomPadding = LocalMiniPlayerBottomInset.current)
}
