package com.mottube.watch.ui

import androidx.compose.runtime.Immutable
import com.mottube.watch.model.ChannelSection
import com.mottube.watch.model.WatchChannel
import com.mottube.watch.model.WatchDetails
import com.mottube.watch.model.WatchFilter
import com.mottube.watch.source.WatchSource
import com.mottube.watch.store.WatchFollowing
import com.mottube.watch.store.WatchHome
import com.mottube.watch.store.WatchShelf
import com.mottube.watch.store.WatchStore
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.ExperimentalCoroutinesApi
import kotlinx.coroutines.Job
import kotlinx.coroutines.delay
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.SharingStarted
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.flatMapLatest
import kotlinx.coroutines.flow.flowOf
import kotlinx.coroutines.flow.stateIn
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch
import kotlin.time.Duration.Companion.milliseconds

private const val KEEP_FLOWS_MS = 5_000L

/** [submitted] is the query the results belong to, null while the user is still looking for words. */
@Immutable
data class WatchSearchUi(
    val query: String = "",
    val submitted: String? = null,
    val filter: WatchFilter = WatchFilter.ALL,
    val suggestions: List<String> = emptyList(),
)

class WatchSearchState(
    private val scope: CoroutineScope,
    private val source: WatchSource,
) {
    private val state = MutableStateFlow(WatchSearchUi())
    val ui: StateFlow<WatchSearchUi> = state.asStateFlow()

    private val pager =
        WatchPager(
            scope,
            first = { source.search(state.value.submitted.orEmpty(), state.value.filter) },
            more = source::moreSearch,
        )
    val results: StateFlow<WatchList> = pager.list
    private var suggestionJob: Job? = null

    fun onQueryChange(query: String) {
        if (query == state.value.query) return
        state.update { it.copy(query = query, submitted = null) }
        pager.clear()
        suggestionJob?.cancel()
        if (query.isBlank()) {
            state.update { it.copy(suggestions = emptyList()) }
            return
        }
        suggestionJob =
            scope.launch {
                delay(SUGGESTION_DELAY)
                val suggestions =
                    try {
                        source.suggestions(query)
                    } catch (error: CancellationException) {
                        throw error
                    } catch (_: Exception) {
                        // Suggestions are a convenience, the search itself reports errors.
                        emptyList()
                    }
                state.update { it.copy(suggestions = suggestions) }
            }
    }

    fun submit(query: String) {
        val text = query.trim()
        if (text.isEmpty()) return
        suggestionJob?.cancel()
        state.update { it.copy(query = text, submitted = text, suggestions = emptyList()) }
        pager.load()
    }

    fun selectFilter(filter: WatchFilter) {
        if (filter == state.value.filter) return
        state.update { it.copy(filter = filter) }
        if (state.value.submitted != null) pager.load()
    }

    /** Leaves the results and keeps the words, so they can be corrected. */
    fun backToQuery() {
        state.update { it.copy(submitted = null) }
        pager.clear()
    }

    fun retry() = pager.load()

    fun loadMore() = pager.loadMore()

    private companion object {
        val SUGGESTION_DELAY = 200.milliseconds
    }
}

@Immutable
data class WatchChannelUi(
    val channel: WatchChannel? = null,
    val section: ChannelSection = ChannelSection.VIDEOS,
    val sections: List<ChannelSection> = listOf(ChannelSection.VIDEOS),
)

class WatchChannelState(
    private val channelId: String,
    private val scope: CoroutineScope,
    private val source: WatchSource,
    private val following: WatchFollowing,
) {
    private val state = MutableStateFlow(WatchChannelUi())
    val ui: StateFlow<WatchChannelUi> = state.asStateFlow()
    val isFollowed: StateFlow<Boolean> =
        following.isFollowed(channelId).stateIn(scope, SharingStarted.WhileSubscribed(KEEP_FLOWS_MS), false)

    private val pagers = mutableMapOf<ChannelSection, WatchPager>()

    init {
        pager(ChannelSection.VIDEOS)
    }

    /** Each section keeps its own list, so switching back does not load it again. */
    fun pager(section: ChannelSection): WatchPager =
        pagers.getOrPut(section) {
            WatchPager(
                scope,
                first = {
                    val page = source.channel(channelId, section)
                    state.update { it.copy(channel = page.channel, sections = page.sections) }
                    page.feed
                },
                more = source::moreFeed,
            ).also(WatchPager::load)
        }

    fun select(section: ChannelSection) {
        state.update { it.copy(section = section) }
    }

    fun setFollowed(followed: Boolean) {
        val channel = state.value.channel ?: return
        scope.launch { following.setFollowed(channel, followed) }
    }
}

@Immutable
data class WatchPlaylistUi(
    val title: String? = null,
    val details: String? = null,
)

class WatchPlaylistState(
    playlistId: String,
    scope: CoroutineScope,
    source: WatchSource,
) {
    private val state = MutableStateFlow(WatchPlaylistUi())
    val ui: StateFlow<WatchPlaylistUi> = state.asStateFlow()
    val pager =
        WatchPager(
            scope,
            first = {
                val page = source.playlist(playlistId)
                state.value = WatchPlaylistUi(page.title, page.details)
                page.feed
            },
            more = source::moreFeed,
        ).also(WatchPager::load)
}

@Immutable
data class WatchHomeUi(
    val isRefreshing: Boolean = false,
    val failed: Boolean = false,
)

class WatchHomeState(
    private val scope: CoroutineScope,
    private val home: WatchHome,
    private val store: WatchStore,
) {
    /** Null until the shelves saved on this device have been read. */
    val shelves: StateFlow<List<WatchShelf>?> =
        home.shelves().stateIn(scope, SharingStarted.WhileSubscribed(KEEP_FLOWS_MS), null)
    private val state = MutableStateFlow(WatchHomeUi())
    val ui: StateFlow<WatchHomeUi> = state.asStateFlow()

    private var job: Job? = null

    fun refresh(force: Boolean = false) {
        if (job?.isActive == true) return
        state.value = WatchHomeUi(isRefreshing = true)
        job =
            scope.launch {
                val worked = home.refresh(force)
                state.value = WatchHomeUi(failed = !worked)
            }
    }

    fun forget(videoId: String) {
        scope.launch { store.forgetProgress(videoId) }
    }
}

/** What the sheet in the player shows about the video that is playing. */
class WatchDetailsState(
    videoId: String,
    private val scope: CoroutineScope,
    private val source: WatchSource,
    private val following: WatchFollowing,
) {
    private val state = MutableStateFlow<WatchDetails?>(null)
    val details: StateFlow<WatchDetails?> = state.asStateFlow()

    @OptIn(ExperimentalCoroutinesApi::class)
    val isFollowed: StateFlow<Boolean> =
        state
            .flatMapLatest { details -> details?.channel?.let { following.isFollowed(it.id) } ?: flowOf(false) }
            .stateIn(scope, SharingStarted.WhileSubscribed(KEEP_FLOWS_MS), false)

    val related =
        WatchPager(
            scope,
            first = {
                val details = source.details(videoId)
                state.value = details
                details.related
            },
            more = source::moreRelated,
        )

    fun load() = related.load()

    fun setFollowed(followed: Boolean) {
        val channel = state.value?.channel ?: return
        scope.launch { following.setFollowed(channel, followed) }
    }
}
