package com.mottube.watch.store

import androidx.compose.runtime.Immutable
import com.mottube.watch.model.PublishedVideo
import com.mottube.watch.model.WatchChannel
import com.mottube.watch.model.WatchVideo
import kotlinx.coroutines.flow.Flow

@Immutable
data class WatchProgress(
    val video: WatchVideo,
    val positionMs: Long,
    val durationMs: Long,
    val updatedAt: Long,
)

/**
 * What the watch screens remember on this device. It lives in a file of its own, so it never collides with a schema
 * change of the music library.
 */
interface WatchStore {
    /** Videos stopped midway, most recent first. */
    fun unfinished(limit: Int): Flow<List<WatchProgress>>

    fun followed(): Flow<List<WatchChannel>>

    fun isFollowed(channelId: String): Flow<Boolean>

    /** The saved uploads of the followed channels, newest first. */
    fun followedFeed(limit: Int): Flow<List<PublishedVideo>>

    /** The videos played last, finished ones included. */
    suspend fun recentlyWatched(limit: Int): List<WatchVideo>

    suspend fun video(id: String): WatchVideo?

    suspend fun progress(videoId: String): WatchProgress?

    suspend fun saveProgress(
        video: WatchVideo,
        positionMs: Long,
        durationMs: Long,
    )

    suspend fun forgetProgress(videoId: String)

    suspend fun setFollowed(
        channel: WatchChannel,
        followed: Boolean,
    )

    /** Followed channels whose uploads were last checked before [checkedBefore]. */
    suspend fun channelsToCheck(checkedBefore: Long): List<WatchChannel>

    suspend fun saveLatest(
        channelId: String,
        videos: List<PublishedVideo>,
        checkedAt: Long,
    )
}
