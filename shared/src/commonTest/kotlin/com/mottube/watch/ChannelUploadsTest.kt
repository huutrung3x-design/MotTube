package com.mottube.watch.source

import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertNull
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Instant

class ChannelUploadsTest {
    private fun entry(
        id: String,
        title: String,
        published: String,
        path: String = "watch?v=",
    ) = """
        <entry>
          <id>yt:video:$id</id>
          <yt:videoId>$id</yt:videoId>
          <title>$title</title>
          <link rel="alternate" href="https://www.youtube.com/$path$id"/>
          <author><name>Bếp &amp; Vườn</name></author>
          <published>$published</published>
        </entry>
        """

    @Test
    fun readsNewestFirstWithoutShorts() {
        val xml =
            "<feed><title>Bếp</title><published>2015-01-01T00:00:00+00:00</published>" +
                entry("old", "Cũ", "2026-12-20T08:00:00+00:00") +
                entry("short", "Ngắn", "2026-12-25T08:00:00+00:00", path = "shorts/") +
                entry("new", "Phở &quot;gà&quot; &#x1F35C; &#273;", "2026-12-24T08:00:00+07:00") +
                entry("broken", "Hỏng", "yesterday") + "</feed>"

        val videos = ChannelUploads.parse(xml, "UC1")

        assertEquals(listOf("new", "old"), videos.map { it.video.id })
        val newest = videos.first()
        assertEquals("Phở \"gà\" \uD83C\uDF5C đ", newest.video.title)
        assertEquals("Bếp & Vườn", newest.video.channelName)
        assertEquals("UC1", newest.video.channelId)
        assertEquals(Instant.parse("2026-12-24T01:00:00Z").toEpochMilliseconds(), newest.publishedAt)
    }

    @Test
    fun anythingElseIsEmpty() {
        assertEquals(emptyList(), ChannelUploads.parse("<html>404</html>", "UC1"))
    }

    @Test
    fun estimatesAges() {
        assertEquals(3.hours, estimatedAge("1,2 N lượt xem · 3 giờ trước"))
        assertEquals(1.days, estimatedAge("12K views · 1 day ago"))
        assertEquals(14.days, estimatedAge("Streamed 2 weeks ago"))
        assertEquals(5.minutes, estimatedAge("5 phút trước"))
        assertEquals(7.hours, estimatedAge("20K · Streamed 7h ago"))
        assertEquals(60.days, estimatedAge("8.8M · 2mo ago"))
        assertEquals(2.minutes, estimatedAge("1 · 2m ago"))
        assertNull(estimatedAge("12K views"))
        assertNull(estimatedAge(null))
    }
}
