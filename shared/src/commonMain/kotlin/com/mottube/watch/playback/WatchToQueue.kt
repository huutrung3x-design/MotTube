package com.mottube.watch.playback

import com.metrolist.shared.model.ArtistTiny
import com.metrolist.shared.model.MusicVideoType
import com.metrolist.shared.model.SongItem
import com.metrolist.shared.model.isLive
import com.metrolist.shared.model.isPodcast
import com.metrolist.shared.model.parseMusicVideoType
import com.mottube.watch.model.WatchVideo
import com.mottube.watch.model.watchThumbnail

/**
 * Marks a plain YouTube video in the queue. The word VIDEO makes the existing code treat it as a video, and YouTube
 * Music never sends this value, so it cannot be mistaken for a music video.
 */
const val WATCH_VIDEO_TYPE = "MUSIC_VIDEO_TYPE_WATCH_VIDEO"

/** The same mark for a stream that is on air: the stream resolver recognizes those by the word LIVE. */
const val WATCH_LIVE_TYPE = "MUSIC_VIDEO_TYPE_WATCH_LIVE"

val SongItem.isWatchVideo: Boolean get() = musicVideoType == WATCH_VIDEO_TYPE || musicVideoType == WATCH_LIVE_TYPE

/** The only way from the watch screens into the queue and the player. */
fun WatchVideo.toSongItem(): SongItem =
    SongItem(
        id = id,
        title = title,
        thumbnail = thumbnail,
        artists = listOfNotNull(channelName?.let { ArtistTiny(channelId, it) }),
        album = null,
        duration = durationSeconds?.toLong()?.takeUnless { isLive },
        musicVideoType = if (isLive) WATCH_LIVE_TYPE else WATCH_VIDEO_TYPE,
    )

fun SongItem.toWatchVideo(): WatchVideo =
    WatchVideo(
        id = id,
        title = title,
        channelId = artists.firstOrNull()?.id,
        channelName = artists.firstOrNull()?.name,
        thumbnail = thumbnail ?: watchThumbnail(id),
        details = null,
        durationSeconds = duration?.toInt(),
        isLive = isLive,
    )

/**
 * An item opened from a youtube.com or youtu.be link. Songs with a still picture, podcasts and the user's own files stay
 * what they are, everything else is something to watch.
 */
fun SongItem.openedFromYouTubeLink(): SongItem {
    if (isPodcast || isLocal || isUploaded || parseMusicVideoType(musicVideoType) == MusicVideoType.ATV) return this
    return copy(musicVideoType = if (isLive) WATCH_LIVE_TYPE else WATCH_VIDEO_TYPE)
}
