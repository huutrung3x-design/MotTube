package com.mottube.watch

import androidx.lifecycle.ViewModel
import androidx.lifecycle.viewModelScope
import com.mottube.watch.source.WatchSource
import com.mottube.watch.store.WatchFollowing
import com.mottube.watch.store.WatchHome
import com.mottube.watch.store.WatchStore
import com.mottube.watch.ui.WatchChannelState
import com.mottube.watch.ui.WatchDetailsState
import com.mottube.watch.ui.WatchHomeState
import com.mottube.watch.ui.WatchPlaylistState
import com.mottube.watch.ui.WatchSearchState

class WatchHomeViewModel(
    home: WatchHome,
    store: WatchStore,
) : ViewModel() {
    val state = WatchHomeState(viewModelScope, home, store)
}

class WatchSearchViewModel(
    source: WatchSource,
) : ViewModel() {
    val state = WatchSearchState(viewModelScope, source)
}

class WatchChannelViewModel(
    channelId: String,
    source: WatchSource,
    following: WatchFollowing,
) : ViewModel() {
    val state = WatchChannelState(channelId, viewModelScope, source, following)
}

class WatchPlaylistViewModel(
    playlistId: String,
    source: WatchSource,
) : ViewModel() {
    val state = WatchPlaylistState(playlistId, viewModelScope, source)
}

class WatchDetailsViewModel(
    videoId: String,
    source: WatchSource,
    following: WatchFollowing,
) : ViewModel() {
    val state = WatchDetailsState(videoId, viewModelScope, source, following)
}
