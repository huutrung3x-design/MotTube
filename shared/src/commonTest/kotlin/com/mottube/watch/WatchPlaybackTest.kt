package com.mottube.watch

import com.metrolist.shared.model.ArtistTiny
import com.metrolist.shared.model.MUSIC_VIDEO_TYPE_LIVE
import com.metrolist.shared.model.MUSIC_VIDEO_TYPE_OMV
import com.metrolist.shared.model.SongItem
import com.metrolist.shared.model.canSwitchToAudioTrack
import com.metrolist.shared.model.canSwitchToMusicVideo
import com.metrolist.shared.model.isLive
import com.metrolist.shared.model.isOfficialMusicVideo
import com.metrolist.shared.model.isPodcast
import com.metrolist.shared.model.isVideoSong
import com.mottube.watch.model.WatchDetails
import com.mottube.watch.model.WatchFeed
import com.mottube.watch.model.WatchPlaylist
import com.mottube.watch.model.WatchVideo
import com.mottube.watch.playback.WATCH_LIVE_TYPE
import com.mottube.watch.playback.WATCH_VIDEO_TYPE
import com.mottube.watch.playback.WatchRelatedQueue
import com.mottube.watch.playback.countsAsMusic
import com.mottube.watch.playback.isPlainYouTubeLink
import com.mottube.watch.playback.isWatchVideo
import com.mottube.watch.playback.openedFromYouTubeLink
import com.mottube.watch.playback.pictureWanted
import com.mottube.watch.playback.resumePositionMs
import com.mottube.watch.playback.toSongItem
import com.mottube.watch.playback.toWatchVideo
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNull
import kotlin.test.assertTrue

class WatchPlaybackTest {
    private fun video(
        id: String = "a",
        live: Boolean = false,
        membersOnly: Boolean = false,
    ) = WatchVideo(id, "Title $id", "UC1", "Channel", "https://i.ytimg.com/vi/$id/hqdefault.jpg", null, 90, live, membersOnly)

    private fun song(type: String?) = SongItem("s", "Song", null, listOf(ArtistTiny("UC2", "Artist")), null, 200, musicVideoType = type)

    @Test
    fun plainVideoIsTreatedAsVideoButKeepsItsOwnSound() {
        val item = video().toSongItem()
        assertTrue(item.isWatchVideo)
        assertTrue(item.isVideoSong)
        assertFalse(item.canSwitchToAudioTrack)
        assertFalse(item.canSwitchToMusicVideo)
        assertFalse(item.isOfficialMusicVideo)
        assertFalse(item.isPodcast)
        assertFalse(item.isLive)
        assertFalse(countsAsMusic(item))
        assertEquals("Channel", item.artists.single().name)
    }

    @Test
    fun liveVideoIsRecognizedAsLive() {
        val item = video(live = true).toSongItem()
        assertEquals(WATCH_LIVE_TYPE, item.musicVideoType)
        assertTrue(item.isWatchVideo)
        assertTrue(item.isVideoSong)
        assertTrue(item.isLive)
        assertNull(item.duration)
        assertTrue(item.toWatchVideo().isLive)
    }

    @Test
    fun musicVideosStillSwitchToTheirSong() {
        val item = song(MUSIC_VIDEO_TYPE_OMV)
        assertFalse(item.isWatchVideo)
        assertTrue(item.canSwitchToAudioTrack)
        assertTrue(countsAsMusic(item))
    }

    @Test
    fun youTubeLinksOpenAsVideosExceptForSongs() {
        assertEquals(WATCH_VIDEO_TYPE, song(null).openedFromYouTubeLink().musicVideoType)
        assertEquals(WATCH_VIDEO_TYPE, song(MUSIC_VIDEO_TYPE_OMV).openedFromYouTubeLink().musicVideoType)
        val live = song(MUSIC_VIDEO_TYPE_LIVE).copy(duration = null)
        assertEquals(WATCH_LIVE_TYPE, live.openedFromYouTubeLink().musicVideoType)
        for (type in listOf("MUSIC_VIDEO_TYPE_ATV", "MUSIC_VIDEO_TYPE_PODCAST_EPISODE", "MUSIC_VIDEO_TYPE_PRIVATELY_OWNED_TRACK")) {
            assertEquals(type, song(type).openedFromYouTubeLink().musicVideoType)
        }
        val local = song(null).copy(isLocal = true)
        assertEquals(local, local.openedFromYouTubeLink())
    }

    @Test
    fun onlyPlainYouTubeHostsCountAsVideoLinks() {
        for (link in listOf(
            "https://www.youtube.com/watch?v=abc",
            "https://youtu.be/abc?t=30",
            "youtube.com/live/abc",
            " https://m.youtube.com/watch?v=abc ",
        )) {
            assertTrue(isPlainYouTubeLink(link), link)
        }
        for (link in listOf(
            "https://music.youtube.com/watch?v=abc",
            "https://metrolist.cc/watch?v=abc",
            "metrolist://watch?v=abc",
            "https://youtube.com.example.org/watch?v=abc",
            "https://notyoutube.com/watch?v=abc",
            "",
        )) {
            assertFalse(isPlainYouTubeLink(link), link)
        }
    }

    @Test
    fun musicAndVideosRememberThePictureSeparately() {
        val plain = video().toSongItem()
        assertTrue(pictureWanted(plain, musicPicture = false, watchPicture = true))
        assertFalse(pictureWanted(plain, musicPicture = true, watchPicture = false))
        assertFalse(pictureWanted(song(MUSIC_VIDEO_TYPE_OMV), musicPicture = false, watchPicture = true))
        assertTrue(pictureWanted(null, musicPicture = true, watchPicture = false))
    }

    @Test
    fun resumesOnlyInTheMiddle() {
        val duration = 600_000L
        assertEquals(0L, resumePositionMs(null, duration))
        assertEquals(0L, resumePositionMs(29_999, duration))
        assertEquals(30_000L, resumePositionMs(30_000, duration))
        assertEquals(569_999L, resumePositionMs(569_999, duration))
        assertEquals(0L, resumePositionMs(570_000, duration))
        assertEquals(0L, resumePositionMs(300_000, 0))
    }

    @Test
    fun queueContinuesWithRelatedVideos() =
        runTest {
            val related =
                WatchFeed(
                    listOf(
                        video("b"),
                        WatchPlaylist("PL", "List", null, null),
                        video("live", live = true),
                        video("paid", membersOnly = true),
                        video("a"),
                        video("next"),
                    ),
                    next = "token",
                )
            val asked = mutableListOf<String>()
            val queue =
                WatchRelatedQueue(
                    details = { id -> WatchDetails(video(id), null, "", emptyList(), related, autoplayVideoId = "next") },
                    moreRelated = { token ->
                        asked += token
                        WatchFeed(listOf(video("c")))
                    },
                )

            val first = queue.start("a")
            assertEquals(listOf("next", "b"), first.songs.map { it.id })
            assertTrue(first.songs.all { it.isWatchVideo })
            val continuation = checkNotNull(first.continuation)
            assertTrue(WatchRelatedQueue.owns(continuation))
            assertFalse(WatchRelatedQueue.owns("token"))

            val second = queue.more(continuation)
            assertEquals(listOf("token"), asked)
            assertEquals(listOf("c"), second.songs.map { it.id })
            assertNull(second.continuation)
        }
}
