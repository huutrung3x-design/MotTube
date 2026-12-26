package com.mottube.watch.source

import com.metrolist.innertubex.InnerTube
import com.metrolist.innertubex.youtube.ChannelItem
import com.metrolist.innertubex.youtube.ChannelTab
import com.metrolist.innertubex.youtube.FeedHeader
import com.metrolist.innertubex.youtube.FeedItem
import com.metrolist.innertubex.youtube.FeedPage
import com.metrolist.innertubex.youtube.PlaylistItem
import com.metrolist.innertubex.youtube.PostItem
import com.metrolist.innertubex.youtube.Shelf
import com.metrolist.innertubex.youtube.VideoItem
import com.metrolist.innertubex.youtube.YouTubePages
import com.metrolist.innertubex.youtube.YouTubeSearchFilter
import com.metrolist.shared.network.bodyAsTextLimited
import com.mottube.watch.model.ChannelSection
import com.mottube.watch.model.PublishedVideo
import com.mottube.watch.model.WatchChannel
import com.mottube.watch.model.WatchChannelPage
import com.mottube.watch.model.WatchChapter
import com.mottube.watch.model.WatchDetails
import com.mottube.watch.model.WatchFeed
import com.mottube.watch.model.WatchFilter
import com.mottube.watch.model.WatchItem
import com.mottube.watch.model.WatchPlaylist
import com.mottube.watch.model.WatchPlaylistPage
import com.mottube.watch.model.WatchVideo
import com.mottube.watch.model.watchThumbnail
import io.ktor.client.request.prepareGet
import io.ktor.http.isSuccess
import kotlinx.coroutines.CancellationException
import kotlin.time.Clock

private const val MAX_UPLOADS_FEED_BYTES = 512 * 1024

/**
 * [WatchSource] on top of InnerTubeX. While [accountAllowed] is false every request leaves the Google account out, so
 * searching and browsing here never reach the account the music side is signed in to.
 */
class InnerTubeWatchSource(
    private val innerTube: InnerTube,
    private val accountAllowed: () -> Boolean,
    private val clock: Clock = Clock.System,
) : WatchSource {
    private val accountPages = YouTubePages(innerTube)
    private val anonymousTube by lazy { innerTube.createIsolatedSession(includeAccount = false) }
    private val anonymousPages by lazy { YouTubePages(anonymousTube) }

    override val usesAccount: Boolean get() = accountAllowed() && accountPages.isSignedIn

    private val pages: YouTubePages
        get() =
            if (usesAccount) {
                accountPages
            } else {
                // The language and region can change in the settings while the app runs.
                anonymousPages.also { anonymousTube.locale = innerTube.locale }
            }

    override suspend fun accountHome(): WatchFeed = if (usesAccount) pages.home().toWatchFeed() else WatchFeed(emptyList())

    override suspend fun accountSubscriptions(): WatchFeed =
        if (usesAccount) pages.subscriptions().toWatchFeed() else WatchFeed(emptyList())

    override suspend fun moreFeed(next: String): WatchFeed = pages.moreFeed(next).toWatchFeed()

    override suspend fun suggestions(query: String): List<String> = pages.suggestions(query)

    override suspend fun search(
        query: String,
        filter: WatchFilter,
    ): WatchFeed =
        pages
            .search(
                query,
                when (filter) {
                    WatchFilter.ALL -> YouTubeSearchFilter.ALL
                    WatchFilter.VIDEOS -> YouTubeSearchFilter.VIDEOS
                    WatchFilter.CHANNELS -> YouTubeSearchFilter.CHANNELS
                    WatchFilter.PLAYLISTS -> YouTubeSearchFilter.PLAYLISTS
                },
            ).toWatchFeed()

    override suspend fun moreSearch(next: String): WatchFeed = pages.moreSearch(next).toWatchFeed()

    override suspend fun details(videoId: String): WatchDetails {
        val page = pages.watch(videoId)
        return WatchDetails(
            video =
                WatchVideo(
                    id = videoId,
                    title = page.title,
                    channelId = page.channelId,
                    channelName = page.channelName,
                    thumbnail = watchThumbnail(videoId),
                    details = listOfNotNull(page.viewsText, page.dateText).joinToString(" · ").ifEmpty { null },
                    durationSeconds = null,
                ),
            channel =
                page.channelId?.let { id ->
                    WatchChannel(id, page.channelName.orEmpty(), page.channelAvatar, page.subscribersText)
                },
            description = page.description?.text.orEmpty(),
            chapters = page.chapters.map { WatchChapter(it.title, it.startMs) },
            related = page.related.toWatchFeed(),
            autoplayVideoId = page.autoplayVideoId,
        )
    }

    override suspend fun moreRelated(next: String): WatchFeed = pages.moreRelated(next).toWatchFeed()

    override suspend fun channel(
        channelId: String,
        section: ChannelSection,
    ): WatchChannelPage {
        val page = pages.channel(channelId, section.tab)
        return WatchChannelPage(
            channel = WatchChannel(page.id, page.name, page.avatar, page.details),
            // Videos on a channel's own page leave out whose they are.
            feed = page.feed.toWatchFeed(ownerName = page.name),
            sections = ChannelSection.entries.filter { it.tab in page.tabs || it == section },
        )
    }

    override suspend fun playlist(playlistId: String): WatchPlaylistPage {
        val page = pages.playlist(playlistId)
        return WatchPlaylistPage(page.title, page.details, page.feed.toWatchFeed())
    }

    override suspend fun latest(channelId: String): List<PublishedVideo> {
        val uploads =
            try {
                innerTube.httpClient.prepareGet(ChannelUploads.url(channelId)).execute { response ->
                    if (response.status.isSuccess()) response.bodyAsTextLimited(MAX_UPLOADS_FEED_BYTES) else null
                }
            } catch (error: CancellationException) {
                throw error
            } catch (_: Exception) {
                null
            }?.let { ChannelUploads.parse(it, channelId) }
        if (!uploads.isNullOrEmpty()) return uploads

        // The feed is down now and then. The channel page still lists the videos, only with rounded ages.
        val now = clock.now()
        return channel(channelId, ChannelSection.VIDEOS)
            .feed.items
            .filterIsInstance<WatchVideo>()
            .mapNotNull { video ->
                estimatedAge(video.details)?.let { age -> PublishedVideo(video, (now - age).toEpochMilliseconds()) }
            }
    }
}

private val ChannelSection.tab: ChannelTab
    get() =
        when (this) {
            ChannelSection.VIDEOS -> ChannelTab.VIDEOS
            ChannelSection.LIVE -> ChannelTab.LIVE
            ChannelSection.PLAYLISTS -> ChannelTab.PLAYLISTS
        }

internal fun FeedPage.toWatchFeed(ownerName: String? = null): WatchFeed =
    WatchFeed(items.flatMap { it.toWatchItems(ownerName) }.distinctBy(WatchItem::key), continuation)

private fun FeedItem.toWatchItems(ownerName: String?): List<WatchItem> =
    when (this) {
        is VideoItem -> {
            listOf(
                WatchVideo(
                    id = id,
                    title = title,
                    channelId = channelId,
                    channelName = channelName ?: ownerName,
                    thumbnail = thumbnail,
                    details = details,
                    durationSeconds = durationSeconds,
                    isLive = isLive,
                    membersOnly = membersOnly,
                ),
            )
        }

        is ChannelItem -> {
            listOf(WatchChannel(id, name, avatar, details))
        }

        // Generated mixes have no page to open.
        is PlaylistItem -> {
            if (isMix) emptyList() else listOf(WatchPlaylist(id, title, thumbnail, countText))
        }

        is Shelf -> {
            items.flatMap { it.toWatchItems(ownerName) }
        }

        is FeedHeader, is PostItem -> {
            emptyList()
        }
    }
