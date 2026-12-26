package com.mottube.watch.store

import androidx.compose.runtime.Immutable
import com.mottube.watch.model.WatchVideo
import com.mottube.watch.source.WatchSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.async
import kotlinx.coroutines.awaitAll
import kotlinx.coroutines.coroutineScope
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.combine
import kotlinx.coroutines.sync.Semaphore
import kotlinx.coroutines.sync.withPermit
import kotlin.time.Clock
import kotlin.time.Duration.Companion.minutes

enum class ShelfKind { CONTINUE, FOLLOWED, ACCOUNT, RELATED }

/** A video on a shelf, with where it stopped or when it came out if that is known. */
@Immutable
data class WatchShelfEntry(
    val video: WatchVideo,
    val watchedFraction: Float? = null,
    val publishedAt: Long? = null,
)

@Immutable
data class WatchShelf(
    val kind: ShelfKind,
    val entries: List<WatchShelfEntry>,
)

/**
 * Puts the watch home page together. The first two shelves come from this device, so they are there at once and without a
 * network. The others are asked for by [refresh].
 */
class WatchHome(
    private val source: WatchSource,
    private val store: WatchStore,
    private val clock: Clock = Clock.System,
) {
    private val online = MutableStateFlow(OnlineShelves())

    private data class OnlineShelves(
        val account: List<WatchVideo> = emptyList(),
        val related: List<WatchVideo> = emptyList(),
    )

    fun shelves(): Flow<List<WatchShelf>> =
        combine(store.unfinished(CONTINUE_LIMIT), store.followedFeed(FOLLOWED_LIMIT), online) { unfinished, followed, online ->
            val shown = mutableSetOf<String>()

            fun shelf(
                kind: ShelfKind,
                entries: List<WatchShelfEntry>,
            ) = WatchShelf(kind, entries.filter { shown.add(it.video.id) })
            listOf(
                shelf(
                    ShelfKind.CONTINUE,
                    unfinished.map { WatchShelfEntry(it.video, watchedFraction = it.positionMs.toFloat() / it.durationMs) },
                ),
                shelf(ShelfKind.FOLLOWED, followed.map { WatchShelfEntry(it.video, publishedAt = it.publishedAt) }),
                shelf(ShelfKind.ACCOUNT, online.account.map(::WatchShelfEntry)),
                shelf(ShelfKind.RELATED, online.related.map(::WatchShelfEntry)),
            ).filter { it.entries.isNotEmpty() }
        }

    /**
     * Loads everything new and returns whether at least part of it worked. [force] also asks channels again that were
     * checked a moment ago.
     */
    suspend fun refresh(force: Boolean = false): Boolean =
        coroutineScope {
            val now = clock.now()
            val limit = Semaphore(PARALLEL_REQUESTS)

            suspend fun <T> attempt(block: suspend () -> T): T? =
                limit.withPermit {
                    try {
                        block()
                    } catch (error: CancellationException) {
                        throw error
                    } catch (_: Exception) {
                        null
                    }
                }

            val checkedBefore = if (force) Long.MAX_VALUE else (now - CHECK_INTERVAL).toEpochMilliseconds()
            val uploads =
                store.channelsToCheck(checkedBefore).map { channel ->
                    async {
                        attempt { source.latest(channel.id) }
                            ?.let { store.saveLatest(channel.id, it, now.toEpochMilliseconds()) }
                    }
                }
            val related =
                store.recentlyWatched(RELATED_SEEDS).map { seed ->
                    async { attempt { source.details(seed.id).related.items.filterIsInstance<WatchVideo>() } }
                }
            val account =
                if (source.usesAccount) {
                    async { attempt { source.accountHome().items.filterIsInstance<WatchVideo>() } }
                } else {
                    null
                }

            val checked = uploads.awaitAll()
            val relatedPages = related.awaitAll()
            val accountVideos = account?.await()
            val before = online.value
            online.value =
                OnlineShelves(
                    account = if (account == null) emptyList() else accountVideos ?: before.account,
                    related =
                        if (relatedPages.isNotEmpty() && relatedPages.all { it == null }) {
                            before.related
                        } else {
                            interleave(relatedPages.filterNotNull()).filterNot { it.membersOnly }.take(RELATED_LIMIT)
                        },
                )
            val answers = checked + relatedPages + if (account == null) emptyList() else listOf(accountVideos)
            answers.isEmpty() || answers.any { it != null }
        }

    companion object {
        private const val CONTINUE_LIMIT = 10
        private const val FOLLOWED_LIMIT = 40
        private const val RELATED_LIMIT = 40
        private const val RELATED_SEEDS = 5
        private const val PARALLEL_REQUESTS = 4
        private val CHECK_INTERVAL = 15.minutes

        /** Takes one from each list in turn, so the video watched last does not crowd out the others. */
        internal fun interleave(lists: List<List<WatchVideo>>): List<WatchVideo> =
            buildList {
                for (index in 0 until (lists.maxOfOrNull { it.size } ?: 0)) {
                    lists.forEach { list -> list.getOrNull(index)?.let(::add) }
                }
            }.distinctBy { it.id }
    }
}
