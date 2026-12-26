package com.mottube.watch.playback

import com.metrolist.shared.model.RadioQueuePage
import com.mottube.watch.model.WatchDetails
import com.mottube.watch.model.WatchFeed
import com.mottube.watch.model.WatchVideo

/** Continues the queue after a plain video with its related videos, where music continues with a radio. */
class WatchRelatedQueue(
    private val details: suspend (videoId: String) -> WatchDetails,
    private val moreRelated: suspend (next: String) -> WatchFeed,
) {
    suspend fun start(videoId: String): RadioQueuePage {
        val page = details(videoId)
        // YouTube's own next video comes first, the rest keeps its order.
        val (next, others) = page.related.items.partition { it is WatchVideo && it.id == page.autoplayVideoId }
        return page.related.copy(items = next + others).toQueuePage(exceptId = videoId)
    }

    suspend fun more(continuation: String): RadioQueuePage = moreRelated(continuation.removePrefix(PREFIX)).toQueuePage()

    private fun WatchFeed.toQueuePage(exceptId: String? = null): RadioQueuePage =
        RadioQueuePage(
            songs =
                items
                    .filterIsInstance<WatchVideo>()
                    // A stream never ends, so the queue would stop there, and members-only videos do not play at all.
                    .filterNot { it.isLive || it.membersOnly || it.id == exceptId }
                    .map(WatchVideo::toSongItem),
            chips = emptyList(),
            continuation = next?.let { PREFIX + it },
        )

    companion object {
        private const val PREFIX = "mottube-related:"

        /** Tells this queue's continuations from the ones of a music radio. */
        fun owns(continuation: String): Boolean = continuation.startsWith(PREFIX)
    }
}
