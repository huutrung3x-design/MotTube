package com.mottube.watch

import com.mottube.watch.model.ChannelSection
import com.mottube.watch.model.PublishedVideo
import com.mottube.watch.model.WatchChannel
import com.mottube.watch.model.WatchChannelPage
import com.mottube.watch.model.WatchDetails
import com.mottube.watch.model.WatchFeed
import com.mottube.watch.model.WatchFilter
import com.mottube.watch.model.WatchPlaylistPage
import com.mottube.watch.model.WatchVideo
import com.mottube.watch.source.WatchSource
import com.mottube.watch.store.ShelfKind
import com.mottube.watch.store.WatchHome
import com.mottube.watch.store.WatchProgress
import com.mottube.watch.store.WatchStore
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.first
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class WatchHomeTest {
    private val store = FakeStore()
    private val source = FakeSource()
    private val home = WatchHome(source, store)

    private suspend fun ids() = home.shelves().first().map { shelf -> shelf.kind to shelf.entries.map { it.video.id } }

    @Test
    fun aVideoStandsOnOneShelfOnly() =
        runTest {
            store.progress.value = listOf(WatchProgress(video("started"), 30_000, 120_000, 1))
            store.recent = listOf(video("one"), video("two"))
            store.uploads.value = listOf(PublishedVideo(video("started"), 2), PublishedVideo(video("new"), 1))
            source.related = mapOf("one" to listOf(video("new"), video("a"), video("b")), "two" to listOf(video("c")))

            assertTrue(home.refresh())
            assertEquals(
                listOf(
                    ShelfKind.CONTINUE to listOf("started"),
                    ShelfKind.FOLLOWED to listOf("new"),
                    ShelfKind.RELATED to listOf("c", "a", "b"),
                ),
                ids(),
            )
            assertEquals(0.25f, home.shelves().first().first().entries.single().watchedFraction)
        }

    @Test
    fun savedShelvesStayWhenTheNetworkIsGone() =
        runTest {
            store.uploads.value = listOf(PublishedVideo(video("new"), 1))
            store.recent = listOf(video("one"))
            store.channels = listOf(WatchChannel("UC1", "Channel", null))

            assertFalse(home.refresh())
            assertEquals(listOf(ShelfKind.FOLLOWED to listOf("new")), ids())
        }

    @Test
    fun anEmptyHomeIsNotAFailure() =
        runTest {
            assertTrue(home.refresh())
            assertEquals(emptyList(), ids())
        }

    private fun video(id: String) = WatchVideo(id, id, "UC1", "Channel", "", null, 120)

    /** Fails for everything that is not in [related], like a phone without a network. */
    private inner class FakeSource : WatchSource {
        var related = emptyMap<String, List<WatchVideo>>()
        override val usesAccount = false

        override suspend fun accountHome() = WatchFeed(emptyList())

        override suspend fun accountSubscriptions() = WatchFeed(emptyList())

        override suspend fun moreFeed(next: String) = WatchFeed(emptyList())

        override suspend fun suggestions(query: String) = emptyList<String>()

        override suspend fun search(
            query: String,
            filter: WatchFilter,
        ) = WatchFeed(emptyList())

        override suspend fun moreSearch(next: String) = WatchFeed(emptyList())

        override suspend fun details(videoId: String) =
            WatchDetails(video(videoId), null, "", emptyList(), WatchFeed(related.getValue(videoId)), null)

        override suspend fun moreRelated(next: String) = WatchFeed(emptyList())

        override suspend fun channel(
            channelId: String,
            section: ChannelSection,
        ): WatchChannelPage = error("offline")

        override suspend fun playlist(playlistId: String): WatchPlaylistPage = error("offline")

        override suspend fun latest(channelId: String): List<PublishedVideo> = error("offline")
    }

    private class FakeStore : WatchStore {
        val progress = MutableStateFlow(emptyList<WatchProgress>())
        val uploads = MutableStateFlow(emptyList<PublishedVideo>())
        var recent = emptyList<WatchVideo>()
        var channels = emptyList<WatchChannel>()

        override fun unfinished(limit: Int): Flow<List<WatchProgress>> = progress

        override fun followed(): Flow<List<WatchChannel>> = MutableStateFlow(channels)

        override fun isFollowed(channelId: String): Flow<Boolean> = followed().map { all -> all.any { it.id == channelId } }

        override fun followedFeed(limit: Int): Flow<List<PublishedVideo>> = uploads

        override suspend fun recentlyWatched(limit: Int) = recent

        override suspend fun video(id: String): WatchVideo? = null

        override suspend fun progress(videoId: String): WatchProgress? = null

        override suspend fun saveProgress(
            video: WatchVideo,
            positionMs: Long,
            durationMs: Long,
        ) = Unit

        override suspend fun forgetProgress(videoId: String) = Unit

        override suspend fun setFollowed(
            channel: WatchChannel,
            followed: Boolean,
        ) = Unit

        override suspend fun channelsToCheck(checkedBefore: Long) = channels

        override suspend fun saveLatest(
            channelId: String,
            videos: List<PublishedVideo>,
            checkedAt: Long,
        ) = Unit
    }
}
