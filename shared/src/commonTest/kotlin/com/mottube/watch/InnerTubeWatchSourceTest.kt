package com.mottube.watch.source

import com.metrolist.innertubex.InnerTube
import com.metrolist.innertubex.models.YouTubeLocale
import com.mottube.watch.model.WatchFilter
import com.mottube.watch.model.WatchVideo
import io.ktor.client.HttpClient
import io.ktor.client.engine.mock.MockEngine
import io.ktor.client.engine.mock.respond
import io.ktor.client.plugins.contentnegotiation.ContentNegotiation
import io.ktor.client.request.HttpRequestData
import io.ktor.http.HttpHeaders
import io.ktor.http.HttpStatusCode
import io.ktor.http.headersOf
import io.ktor.serialization.kotlinx.json.json
import kotlinx.coroutines.test.runTest
import kotlin.test.Test
import kotlin.test.assertEquals
import kotlin.test.assertFalse
import kotlin.test.assertNotNull
import kotlin.test.assertNull
import kotlin.test.assertTrue
import kotlin.time.Clock
import kotlin.time.Duration.Companion.hours
import kotlin.time.Instant

class InnerTubeWatchSourceTest {
    private val requests = mutableListOf<HttpRequestData>()
    private var accountAllowed = false
    private val now = Instant.parse("2026-12-26T12:00:00Z")

    private fun source(
        uploadsStatus: HttpStatusCode = HttpStatusCode.OK,
        uploads: String = "",
    ): InnerTubeWatchSource {
        val http =
            HttpClient(
                MockEngine { request ->
                    requests += request
                    if ("feeds/videos.xml" in request.url.toString()) {
                        respond(uploads, uploadsStatus, headersOf(HttpHeaders.ContentType, "text/xml"))
                    } else {
                        respond(LIST_PAGE, HttpStatusCode.OK, headersOf(HttpHeaders.ContentType, "application/json"))
                    }
                },
            ) { install(ContentNegotiation) { json() } }
        val innerTube = InnerTube(http, retryDelay = {})
        innerTube.locale = YouTubeLocale(gl = "VN", hl = "vi")
        innerTube.replaceSession(
            cookie = "SAPISID=secret; SID=sid",
            visitorData = "visitor",
            dataSyncId = null,
            authUser = "0",
            useLoginForBrowse = true,
            delegatedSessionId = null,
        )
        return InnerTubeWatchSource(
            innerTube,
            accountAllowed = { accountAllowed },
            clock =
                object : Clock {
                    override fun now() = now
                },
        )
    }

    @Test
    fun searchLeavesTheAccountOutUntilItIsAllowed() =
        runTest {
            val source = source()

            val feed = source.search("phở", WatchFilter.VIDEOS)

            assertFalse(source.usesAccount)
            assertNull(requests.last().headers[HttpHeaders.Cookie])
            assertNull(requests.last().headers[HttpHeaders.Authorization])
            assertEquals("Phở bò", (feed.items.single() as WatchVideo).title)
            assertTrue(source.accountHome().items.isEmpty())
            assertEquals(1, requests.size)

            accountAllowed = true
            source.search("phở", WatchFilter.VIDEOS)

            assertTrue(source.usesAccount)
            assertNotNull(requests.last().headers[HttpHeaders.Authorization])
        }

    @Test
    fun latestFallsBackToTheChannelPage() =
        runTest {
            val latest = source(uploadsStatus = HttpStatusCode.NotFound).latest("UC1").single()

            assertEquals("abcdefghijk", latest.video.id)
            assertEquals((now - 3.hours).toEpochMilliseconds(), latest.publishedAt)
            assertEquals(2, requests.size)
        }

    @Test
    fun latestPrefersExactTimes() =
        runTest {
            val entry =
                "<entry><yt:videoId>new</yt:videoId><title>Mới</title><published>2026-12-26T10:00:00+00:00</published></entry>"

            val latest = source(uploads = "<feed>$entry</feed>").latest("UC1").single()

            assertEquals("new", latest.video.id)
            assertEquals((now - 2.hours).toEpochMilliseconds(), latest.publishedAt)
            assertNull(requests.single().headers[HttpHeaders.Cookie])
        }

    private companion object {
        const val LIST_PAGE =
            """{"contents":[{"videoRenderer":{"videoId":"abcdefghijk","title":{"runs":[{"text":"Phở bò"}]},
            "publishedTimeText":{"simpleText":"3 giờ trước"},"lengthText":{"simpleText":"10:00"},
            "thumbnail":{"thumbnails":[{"url":"https://i.ytimg.com/vi/abcdefghijk/hq.jpg","width":480,"height":270}]}}}]}"""
    }
}
