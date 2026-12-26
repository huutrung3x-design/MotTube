package com.mottube.watch.model

import androidx.compose.runtime.Immutable

/** What the watch screens may see. No InnerTubeX type leaks through here. */
@Immutable
sealed interface WatchItem {
    val key: String
}

@Immutable
data class WatchVideo(
    val id: String,
    val title: String,
    val channelId: String?,
    val channelName: String?,
    val thumbnail: String,
    /** Views and age, worded by YouTube. */
    val details: String?,
    val durationSeconds: Int?,
    val isLive: Boolean = false,
    val membersOnly: Boolean = false,
) : WatchItem {
    override val key get() = "video:$id"
}

@Immutable
data class WatchChannel(
    val id: String,
    val name: String,
    val avatar: String?,
    val details: String? = null,
) : WatchItem {
    override val key get() = "channel:$id"
}

@Immutable
data class WatchPlaylist(
    val id: String,
    val title: String,
    val thumbnail: String?,
    val countText: String?,
) : WatchItem {
    override val key get() = "playlist:$id"
}

@Immutable
data class WatchFeed(
    val items: List<WatchItem>,
    val next: String? = null,
)

/** [publishedAt] is in epoch milliseconds. */
@Immutable
data class PublishedVideo(
    val video: WatchVideo,
    val publishedAt: Long,
)

@Immutable
data class WatchChapter(
    val title: String,
    val startMs: Long,
)

@Immutable
data class WatchDetails(
    val video: WatchVideo,
    val channel: WatchChannel?,
    val description: String,
    val chapters: List<WatchChapter>,
    val related: WatchFeed,
    val autoplayVideoId: String?,
)

@Immutable
data class WatchChannelPage(
    val channel: WatchChannel,
    val feed: WatchFeed,
    val sections: List<ChannelSection> = ChannelSection.entries,
)

@Immutable
data class WatchPlaylistPage(
    val title: String,
    val details: String?,
    val feed: WatchFeed,
)

enum class WatchFilter { ALL, VIDEOS, CHANNELS, PLAYLISTS }

enum class ChannelSection { VIDEOS, LIVE, PLAYLISTS }

fun watchThumbnail(videoId: String): String = "https://i.ytimg.com/vi/$videoId/hqdefault.jpg"
