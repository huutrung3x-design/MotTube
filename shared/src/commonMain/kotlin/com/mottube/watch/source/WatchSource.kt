package com.mottube.watch.source

import com.mottube.watch.model.ChannelSection
import com.mottube.watch.model.PublishedVideo
import com.mottube.watch.model.WatchChannelPage
import com.mottube.watch.model.WatchDetails
import com.mottube.watch.model.WatchFeed
import com.mottube.watch.model.WatchFilter
import com.mottube.watch.model.WatchPlaylistPage

/** The only door to YouTube for the watch screens. Failures are thrown, as the music repository does. */
interface WatchSource {
    /** Whether the watch screens act as the signed-in Google account. */
    val usesAccount: Boolean

    /** The account's recommendations and subscriptions. Both are empty without [usesAccount]. */
    suspend fun accountHome(): WatchFeed

    suspend fun accountSubscriptions(): WatchFeed

    /** Continues the account feeds, a channel and a playlist. */
    suspend fun moreFeed(next: String): WatchFeed

    suspend fun suggestions(query: String): List<String>

    suspend fun search(
        query: String,
        filter: WatchFilter,
    ): WatchFeed

    suspend fun moreSearch(next: String): WatchFeed

    suspend fun details(videoId: String): WatchDetails

    suspend fun moreRelated(next: String): WatchFeed

    suspend fun channel(
        channelId: String,
        section: ChannelSection,
    ): WatchChannelPage

    suspend fun playlist(playlistId: String): WatchPlaylistPage

    /** A channel's new videos with the time they were published, newest first and without Shorts. */
    suspend fun latest(channelId: String): List<PublishedVideo>
}
