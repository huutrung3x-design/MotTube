package com.mottube.watch.source

import com.mottube.watch.model.PublishedVideo
import com.mottube.watch.model.WatchVideo
import com.mottube.watch.model.watchThumbnail
import kotlin.time.Duration
import kotlin.time.Duration.Companion.days
import kotlin.time.Duration.Companion.hours
import kotlin.time.Duration.Companion.minutes
import kotlin.time.Duration.Companion.seconds
import kotlin.time.Instant

/** Reads the public feed of a channel's uploads, the only listing that carries exact publication times. */
internal object ChannelUploads {
    fun url(channelId: String): String = "https://www.youtube.com/feeds/videos.xml?channel_id=$channelId"

    fun parse(
        xml: String,
        channelId: String,
    ): List<PublishedVideo> =
        ENTRY
            .findAll(xml)
            .mapNotNull { match -> entry(match.groupValues[1], channelId) }
            .sortedByDescending(PublishedVideo::publishedAt)
            .toList()

    private fun entry(
        xml: String,
        channelId: String,
    ): PublishedVideo? {
        val id = xml.tag("yt:videoId") ?: return null
        if (SHORTS_LINK.containsMatchIn(xml)) return null
        val publishedAt = xml.tag("published")?.let { runCatching { Instant.parse(it) }.getOrNull() } ?: return null
        return PublishedVideo(
            video =
                WatchVideo(
                    id = id,
                    title = xml.tag("title") ?: return null,
                    channelId = channelId,
                    channelName = xml.tag("name"),
                    thumbnail = watchThumbnail(id),
                    details = null,
                    durationSeconds = null,
                ),
            publishedAt = publishedAt.toEpochMilliseconds(),
        )
    }

    private fun String.tag(name: String): String? =
        Regex("<$name>(.*?)</$name>", RegexOption.DOT_MATCHES_ALL)
            .find(this)
            ?.groupValues
            ?.get(1)
            ?.trim()
            ?.unescapeXml()
            ?.ifEmpty { null }

    private fun String.unescapeXml(): String =
        XML_ENTITY.replace(this) { match ->
            when (val name = match.groupValues[1]) {
                "amp" -> "&"
                "lt" -> "<"
                "gt" -> ">"
                "quot" -> "\""
                "apos" -> "'"
                else -> codePoint(name) ?: match.value
            }
        }

    private fun codePoint(name: String): String? {
        val code = if (name.startsWith("#x")) name.drop(2).toIntOrNull(16) else name.drop(1).toIntOrNull()
        return when (code) {
            null -> null
            in 1..0xD7FF, in 0xE000..0xFFFF -> code.toChar().toString()
            in 0x10000..0x10FFFF -> charArrayOf(((code - 0x10000) / 0x400 + 0xD800).toChar(), ((code - 0x10000) % 0x400 + 0xDC00).toChar()).concatToString()
            else -> null
        }
    }

    private val ENTRY = Regex("<entry>(.*?)</entry>", RegexOption.DOT_MATCHES_ALL)
    private val SHORTS_LINK = Regex("href=\"https://www\\.youtube\\.com/shorts/")
    private val XML_ENTITY = Regex("&(amp|lt|gt|quot|apos|#x[0-9A-Fa-f]{1,6}|#[0-9]{1,7});")
}

/** Reads ages such as "3 hours ago" and "3 giờ trước", for when the feed is unavailable. The result is only an estimate. */
internal fun estimatedAge(details: String?): Duration? {
    val text = details?.lowercase() ?: return null
    return AGE_UNITS.firstNotNullOfOrNull { (pattern, unit) ->
        pattern
            .find(text)
            ?.groupValues
            ?.get(1)
            ?.toIntOrNull()
            ?.let { unit * it }
    }
}

// YouTube shortens ages on some pages to "3h ago" and "2mo ago".
private val AGE_UNITS =
    listOf(
        "seconds?|s|giây" to 1.seconds,
        "minutes?|min|m|phút" to 1.minutes,
        "hours?|h|giờ" to 1.hours,
        "days?|d|ngày" to 1.days,
        "weeks?|w|tuần" to 7.days,
        "months?|mo|tháng" to 30.days,
        "years?|y|năm" to 365.days,
    ).map { (words, unit) -> Regex("(\\d+)\\s*(?:$words)\\s+(?:ago|trước)") to unit }
