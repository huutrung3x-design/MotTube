package com.mottube.watch

import android.content.Context
import android.widget.Toast
import com.metrolist.android.playback.PlayerConnection
import com.metrolist.android.utils.shareText
import com.metrolist.shared.generated.resources.Res
import com.metrolist.shared.generated.resources.watch_members_only_message
import com.metrolist.shared.ui.navigation.Navigator
import com.metrolist.shared.ui.navigation.Screen
import com.mottube.watch.model.WatchVideo
import com.mottube.watch.playback.toSongItem
import com.mottube.watch.ui.WatchActions
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.launch
import org.jetbrains.compose.resources.getString

class AndroidWatchActions(
    private val context: Context,
    private val scope: CoroutineScope,
    private val navigator: Navigator,
    private val playerConnection: PlayerConnection,
) : WatchActions {
    /** Shows the full player, so a video starts with its picture in view. */
    var onOpenPlayer: () -> Unit = {}

    /** Folds the player away when the user leaves it for one of the pages. */
    var onLeavePlayer: () -> Unit = {}

    override fun play(
        video: WatchVideo,
        queue: List<WatchVideo>,
    ) {
        if (video.membersOnly) {
            scope.launch {
                Toast.makeText(context, getString(Res.string.watch_members_only_message), Toast.LENGTH_LONG).show()
            }
            return
        }
        val playable = queue.filterNot { it.membersOnly }
        val index = playable.indexOfFirst { it.id == video.id }
        if (index >= 0 && playable.size > 1) {
            playerConnection.playQueue(playable.map(WatchVideo::toSongItem), index, finite = true, startVideo = true)
        } else {
            playerConnection.playSong(video.toSongItem(), "", startVideo = true)
        }
        onOpenPlayer()
    }

    override fun playNext(video: WatchVideo) = playerConnection.addToQueue(video.toSongItem(), playNext = true)

    override fun addToQueue(video: WatchVideo) = playerConnection.addToQueue(video.toSongItem(), playNext = false)

    override fun share(video: WatchVideo) = context.shareText("https://www.youtube.com/watch?v=${video.id}")

    override fun saveToDevice(video: WatchVideo) = VideoSaver.save(context, video.toSongItem())

    override fun openChannel(id: String) {
        onLeavePlayer()
        navigator.navigate(Screen.WatchChannel(id))
    }

    override fun openPlaylist(id: String) {
        onLeavePlayer()
        navigator.navigate(Screen.WatchPlaylist(id))
    }
}
