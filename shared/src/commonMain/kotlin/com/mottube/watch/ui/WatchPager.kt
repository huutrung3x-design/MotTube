package com.mottube.watch.ui

import androidx.compose.runtime.Immutable
import com.mottube.watch.model.WatchFeed
import com.mottube.watch.model.WatchItem
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Job
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.StateFlow
import kotlinx.coroutines.flow.asStateFlow
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.launch

@Immutable
data class WatchList(
    val items: List<WatchItem> = emptyList(),
    val isLoading: Boolean = false,
    val failed: Boolean = false,
    val isLoadingMore: Boolean = false,
    val moreFailed: Boolean = false,
    val hasMore: Boolean = false,
)

/** Loads a list page by page. All calls belong on the main thread. */
class WatchPager(
    private val scope: CoroutineScope,
    private val first: suspend () -> WatchFeed,
    private val more: suspend (next: String) -> WatchFeed,
) {
    private val state = MutableStateFlow(WatchList())
    val list: StateFlow<WatchList> = state.asStateFlow()

    private var job: Job? = null
    private var next: String? = null
    private val seenTokens = mutableSetOf<String>()

    /** Starts over, forgetting what was loaded before. */
    fun load() {
        job?.cancel()
        next = null
        seenTokens.clear()
        state.value = WatchList(isLoading = true)
        job =
            scope.launch {
                val page = attempt(first)
                next = page?.next
                state.value =
                    WatchList(
                        items = page?.items.orEmpty(),
                        failed = page == null,
                        hasMore = next != null,
                    )
            }
    }

    fun loadMore() {
        if (next == null || job?.isActive == true) return
        state.update { it.copy(isLoadingMore = true, moreFailed = false) }
        job =
            scope.launch {
                var failed = false
                val known = state.value.items.mapTo(mutableSetOf(), WatchItem::key)
                var added = emptyList<WatchItem>()
                var pages = 0
                // A page can consist of Shorts alone, which are left out, so ask on until something shows up.
                while (added.isEmpty() && pages++ < MAX_EMPTY_PAGES) {
                    val token = next ?: break
                    val page = attempt { more(token) }
                    if (page == null) {
                        failed = true
                        break
                    }
                    seenTokens += token
                    next = page.next?.takeUnless { it in seenTokens }
                    added = page.items.filter { known.add(it.key) }
                }
                state.update {
                    it.copy(items = it.items + added, isLoadingMore = false, moreFailed = failed, hasMore = next != null)
                }
            }
    }

    fun clear() {
        job?.cancel()
        next = null
        state.value = WatchList()
    }

    private suspend fun attempt(request: suspend () -> WatchFeed): WatchFeed? =
        try {
            request()
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            null
        }

    private companion object {
        const val MAX_EMPTY_PAGES = 4
    }
}
