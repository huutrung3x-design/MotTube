package com.mottube.watch.playback

import com.metrolist.shared.model.SongItem
import com.metrolist.shared.settings.Settings
import io.ktor.http.Url

private const val MIN_RESUME_MS = 30_000L

/** Where a video continues. One that was barely started or nearly finished starts over. */
fun resumePositionMs(
    savedMs: Long?,
    durationMs: Long,
): Long {
    val at = savedMs ?: return 0L
    if (at < MIN_RESUME_MS || durationMs <= 0L) return 0L
    return if (at >= durationMs * 95 / 100) 0L else at
}

/** Whether listening may switch to the matching song. A plain video always keeps its own sound. */
fun mayUseSongInstead(song: SongItem): Boolean = !song.isWatchVideo

/** Plain videos stay out of Last.fm and the song statistics. */
fun countsAsMusic(song: SongItem): Boolean = !song.isWatchVideo

/** Music and plain videos each remember whether the picture is on, so neither changes how the other one opens. */
fun pictureWanted(
    song: SongItem?,
    musicPicture: Boolean,
    watchPicture: Boolean,
): Boolean = if (song?.isWatchVideo == true) watchPicture else musicPicture

fun Settings.pictureWantedFor(song: SongItem?): Boolean = pictureWanted(song, videoViewerVisible, watchPictureVisible)

fun Settings.rememberPicture(
    song: SongItem?,
    visible: Boolean,
) {
    if (song?.isWatchVideo == true) watchPictureVisible = visible else videoViewerVisible = visible
}

/** Links to youtube.com and youtu.be open as videos. YouTube Music links stay music. */
fun isPlainYouTubeLink(value: String): Boolean {
    val text = value.trim()
    val url = runCatching { Url(if ("://" in text) text else "https://$text") }.getOrNull() ?: return false
    if (url.protocol.name != "http" && url.protocol.name != "https") return false
    val host = url.host.lowercase().removeSuffix(".")
    return host == "youtu.be" || host == "youtube.com" || (host.endsWith(".youtube.com") && host != "music.youtube.com")
}
