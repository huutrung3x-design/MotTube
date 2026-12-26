package com.mottube.watch.store

import com.mottube.watch.model.WatchChannel
import com.mottube.watch.source.WatchSource
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.flow.Flow
import kotlin.time.Clock

/**
 * Which channels the user follows. Today that is a list on this device. Following with the Google account instead means
 * changing this class, the screens stay as they are.
 */
class WatchFollowing(
    private val source: WatchSource,
    private val store: WatchStore,
    private val clock: Clock = Clock.System,
) {
    fun isFollowed(channelId: String): Flow<Boolean> = store.isFollowed(channelId)

    suspend fun setFollowed(
        channel: WatchChannel,
        followed: Boolean,
    ) {
        store.setFollowed(channel, followed)
        if (!followed) return
        try {
            store.saveLatest(channel.id, source.latest(channel.id), clock.now().toEpochMilliseconds())
        } catch (error: CancellationException) {
            throw error
        } catch (_: Exception) {
            // The home page asks again the next time it opens.
        }
    }
}
