package com.mottube.watch.ui

import androidx.compose.foundation.background
import androidx.compose.foundation.clickable
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.aspectRatio
import androidx.compose.foundation.layout.fillMaxHeight
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.material3.DropdownMenu
import androidx.compose.material3.DropdownMenuItem
import androidx.compose.material3.Icon
import androidx.compose.material3.IconButton
import androidx.compose.material3.MaterialTheme
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.Stable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import com.metrolist.shared.generated.resources.Res
import com.metrolist.shared.generated.resources.menu_add_to_queue
import com.metrolist.shared.generated.resources.menu_play_next
import com.metrolist.shared.generated.resources.more_options
import com.metrolist.shared.generated.resources.save_video_to_device
import com.metrolist.shared.generated.resources.share
import com.metrolist.shared.generated.resources.watch_days_ago
import com.metrolist.shared.generated.resources.watch_go_to_channel
import com.metrolist.shared.generated.resources.watch_hours_ago
import com.metrolist.shared.generated.resources.watch_just_now
import com.metrolist.shared.generated.resources.watch_live_badge
import com.metrolist.shared.generated.resources.watch_members_only
import com.metrolist.shared.generated.resources.watch_minutes_ago
import com.metrolist.shared.generated.resources.watch_remove_from_continue
import com.metrolist.shared.generated.resources.watch_weeks_ago
import com.metrolist.shared.ui.components.images.AsyncImage
import com.metrolist.shared.ui.icons.MetrolistIcons
import com.metrolist.shared.utils.formatDuration
import com.mottube.watch.model.WatchChannel
import com.mottube.watch.model.WatchPlaylist
import com.mottube.watch.model.WatchVideo
import org.jetbrains.compose.resources.stringResource
import kotlin.time.Clock
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

/** Everything the watch screens ask the app to do. */
@Stable
interface WatchActions {
    /** Plays [video], followed by the rest of [queue] when it is part of a list. */
    fun play(
        video: WatchVideo,
        queue: List<WatchVideo> = emptyList(),
    )

    fun playNext(video: WatchVideo)

    fun addToQueue(video: WatchVideo)

    fun share(video: WatchVideo)

    fun saveToDevice(video: WatchVideo)

    fun openChannel(id: String)

    fun openPlaylist(id: String)
}

private val ThumbnailShape = RoundedCornerShape(12.dp)
private val BadgeShape = RoundedCornerShape(4.dp)

@Composable
internal fun WatchVideoCard(
    video: WatchVideo,
    onClick: () -> Unit,
    actions: WatchActions,
    modifier: Modifier = Modifier,
    watchedFraction: Float? = null,
    publishedAt: Long? = null,
    onRemove: (() -> Unit)? = null,
) {
    Column(modifier.clip(ThumbnailShape).clickable(onClick = onClick)) {
        WatchThumbnail(video, watchedFraction, Modifier.fillMaxWidth())
        Row(Modifier.padding(start = 4.dp, top = 8.dp, bottom = 8.dp)) {
            VideoText(video, publishedAt, Modifier.weight(1f).padding(top = 2.dp))
            VideoMenu(video, actions, onRemove)
        }
    }
}

@Composable
internal fun WatchVideoRow(
    video: WatchVideo,
    onClick: () -> Unit,
    actions: WatchActions,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier.fillMaxWidth().clip(ThumbnailShape).clickable(onClick = onClick).padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
    ) {
        WatchThumbnail(video, null, Modifier.width(152.dp))
        VideoText(video, null, Modifier.weight(1f))
        VideoMenu(video, actions, null)
    }
}

@Composable
private fun WatchThumbnail(
    video: WatchVideo,
    watchedFraction: Float?,
    modifier: Modifier,
) {
    Box(modifier.aspectRatio(16f / 9f).clip(ThumbnailShape)) {
        AsyncImage(url = video.thumbnail, modifier = Modifier.matchParentSize())
        val badge =
            when {
                video.isLive -> stringResource(Res.string.watch_live_badge)
                else -> video.durationSeconds?.takeIf { it > 0 }?.let { formatDuration(it * 1_000L) }
            }
        if (badge != null) {
            Text(
                badge,
                Modifier
                    .align(Alignment.BottomEnd)
                    .padding(6.dp)
                    .background(if (video.isLive) MaterialTheme.colorScheme.error else Color.Black.copy(alpha = 0.75f), BadgeShape)
                    .padding(horizontal = 5.dp, vertical = 1.dp),
                color = if (video.isLive) MaterialTheme.colorScheme.onError else Color.White,
                style = MaterialTheme.typography.labelSmall,
            )
        }
        if (watchedFraction != null) {
            Box(
                Modifier
                    .align(Alignment.BottomStart)
                    .fillMaxWidth()
                    .height(4.dp)
                    .background(Color.White.copy(alpha = 0.35f)),
            ) {
                Box(Modifier.fillMaxWidth(watchedFraction.coerceIn(0f, 1f)).fillMaxHeight().background(MaterialTheme.colorScheme.primary))
            }
        }
    }
}

@Composable
private fun VideoText(
    video: WatchVideo,
    publishedAt: Long?,
    modifier: Modifier,
) {
    Column(modifier, verticalArrangement = Arrangement.spacedBy(2.dp)) {
        Text(video.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
        val age = publishedAt?.let { ageText(Clock.System.now() - Instant.fromEpochMilliseconds(it)) }
        val line = listOfNotNull(video.channelName, video.details ?: age).joinToString(" · ")
        if (line.isNotEmpty()) {
            Text(
                line,
                color = MaterialTheme.colorScheme.onSurfaceVariant,
                style = MaterialTheme.typography.bodySmall,
                maxLines = 2,
                overflow = TextOverflow.Ellipsis,
            )
        }
        if (video.membersOnly) {
            Text(
                stringResource(Res.string.watch_members_only),
                color = MaterialTheme.colorScheme.tertiary,
                style = MaterialTheme.typography.labelMedium,
            )
        }
    }
}

@Composable
private fun ageText(age: Duration): String =
    when {
        age < 1.minutes -> stringResource(Res.string.watch_just_now)
        age < 1.hours -> stringResource(Res.string.watch_minutes_ago, age.inWholeMinutes.toString())
        age < 1.days -> stringResource(Res.string.watch_hours_ago, age.inWholeHours.toString())
        age < 14.days -> stringResource(Res.string.watch_days_ago, age.inWholeDays.toString())
        else -> stringResource(Res.string.watch_weeks_ago, (age.inWholeDays / 7).toString())
    }

@Composable
private fun VideoMenu(
    video: WatchVideo,
    actions: WatchActions,
    onRemove: (() -> Unit)?,
) {
    var expanded by remember { mutableStateOf(false) }

    @Composable
    fun MenuItem(
        text: String,
        onClick: () -> Unit,
    ) {
        DropdownMenuItem(
            text = { Text(text) },
            onClick = {
                expanded = false
                onClick()
            },
        )
    }
    Box {
        IconButton(onClick = { expanded = true }) {
            Icon(MetrolistIcons.Filled.MoreVert, stringResource(Res.string.more_options))
        }
        DropdownMenu(expanded = expanded, onDismissRequest = { expanded = false }) {
            if (!video.membersOnly) {
                MenuItem(stringResource(Res.string.menu_play_next)) { actions.playNext(video) }
                MenuItem(stringResource(Res.string.menu_add_to_queue)) { actions.addToQueue(video) }
            }
            video.channelId?.let { id -> MenuItem(stringResource(Res.string.watch_go_to_channel)) { actions.openChannel(id) } }
            MenuItem(stringResource(Res.string.share)) { actions.share(video) }
            if (!video.membersOnly && !video.isLive) {
                MenuItem(stringResource(Res.string.save_video_to_device)) { actions.saveToDevice(video) }
            }
            if (onRemove != null) MenuItem(stringResource(Res.string.watch_remove_from_continue), onRemove)
        }
    }
}

@Composable
internal fun WatchChannelRow(
    channel: WatchChannel,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
    trailing: @Composable () -> Unit = {},
) {
    Row(
        modifier.fillMaxWidth().clip(ThumbnailShape).clickable(onClick = onClick).padding(vertical = 8.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AsyncImage(url = channel.avatar, modifier = Modifier.size(56.dp).clip(CircleShape))
        Column(Modifier.weight(1f)) {
            Text(channel.name, style = MaterialTheme.typography.titleSmall, maxLines = 1, overflow = TextOverflow.Ellipsis)
            channel.details?.let {
                Text(
                    it,
                    color = MaterialTheme.colorScheme.onSurfaceVariant,
                    style = MaterialTheme.typography.bodySmall,
                    maxLines = 1,
                    overflow = TextOverflow.Ellipsis,
                )
            }
        }
        trailing()
    }
}

@Composable
internal fun WatchPlaylistRow(
    playlist: WatchPlaylist,
    onClick: () -> Unit,
    modifier: Modifier = Modifier,
) {
    Row(
        modifier.fillMaxWidth().clip(ThumbnailShape).clickable(onClick = onClick).padding(vertical = 4.dp),
        horizontalArrangement = Arrangement.spacedBy(12.dp),
        verticalAlignment = Alignment.CenterVertically,
    ) {
        AsyncImage(url = playlist.thumbnail, modifier = Modifier.width(152.dp).aspectRatio(16f / 9f).clip(ThumbnailShape))
        Column(Modifier.weight(1f), verticalArrangement = Arrangement.spacedBy(2.dp)) {
            Text(playlist.title, style = MaterialTheme.typography.titleSmall, maxLines = 2, overflow = TextOverflow.Ellipsis)
            playlist.countText?.let {
                Text(it, color = MaterialTheme.colorScheme.onSurfaceVariant, style = MaterialTheme.typography.bodySmall)
            }
        }
    }
}
