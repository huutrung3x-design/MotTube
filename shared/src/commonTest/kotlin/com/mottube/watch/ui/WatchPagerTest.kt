package com.mottube.watch.ui

import com.mottube.watch.model.WatchFeed
import com.mottube.watch.model.WatchVideo
import kotlinx.coroutines.test.runCurrent
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertTrue

class WatchPagerTest {
    private fun feed(
        vararg ids: String,
        next: String? = null,
    ) = WatchFeed(ids.map { WatchVideo(it, it, null, null, "", null, null) }, next)

    private fun WatchPager.ids() = list.value.items.map { (it as WatchVideo).id }

    @Test
    fun skipsEmptyPagesAndRepeatedVideos() =
        runTest {
            val pages = mapOf("1" to feed(next = "2"), "2" to feed("a", "b"))
            val pager = WatchPager(this, first = { feed("a", next = "1") }, more = pages::getValue)
            pager.load()
            runCurrent()
            assertTrue(pager.list.value.hasMore)
            pager.loadMore()
            runCurrent()
            assertEquals(listOf("a", "b"), pager.ids())
            assertFalse(pager.list.value.hasMore)
        }

    @Test
    fun stopsWhenAPageLeadsBackToItself() =
        runTest {
            var requests = 0
            val pager =
                WatchPager(this, first = { feed("a", next = "1") }, more = {
                    requests++
                    feed(next = "1")
                })
            pager.load()
            runCurrent()
            pager.loadMore()
            runCurrent()
            assertEquals(1, requests)
            assertFalse(pager.list.value.hasMore)
        }

    @Test
    fun aFailedPageCanBeAskedForAgain() =
        runTest {
            var online = false
            val pager =
                WatchPager(this, first = { feed("a", next = "1") }, more = {
                    check(online)
                    feed("b")
                })
            pager.load()
            runCurrent()
            pager.loadMore()
            runCurrent()
            assertTrue(pager.list.value.moreFailed)
            online = true
            pager.loadMore()
            runCurrent()
            assertEquals(listOf("a", "b"), pager.ids())
            assertFalse(pager.list.value.moreFailed)
        }
}
