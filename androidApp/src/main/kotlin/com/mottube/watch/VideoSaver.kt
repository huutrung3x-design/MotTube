package com.mottube.watch

import android.content.ContentValues
import android.content.Context
import android.media.MediaCodec
import android.media.MediaExtractor
import android.media.MediaFormat
import android.media.MediaMuxer
import android.os.Build
import android.os.Environment
import android.provider.MediaStore
import android.widget.Toast
import androidx.core.app.NotificationChannelCompat
import androidx.core.app.NotificationCompat
import androidx.core.app.NotificationManagerCompat
import com.metrolist.innertubex.extraction.AudioQuality
import com.metrolist.shared.generated.resources.Res
import com.metrolist.shared.generated.resources.video_save_done
import com.metrolist.shared.generated.resources.video_save_failed
import com.metrolist.shared.generated.resources.video_save_started
import com.metrolist.shared.generated.resources.video_save_unsupported
import com.metrolist.shared.model.SongItem
import com.metrolist.shared.youtube.extraction.models.toContentHints
import com.metrolist.shared.youtube.playback.StreamResolver
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import okhttp3.OkHttpClient
import okhttp3.Request
import org.jetbrains.compose.resources.getString
import org.koin.mp.KoinPlatform
import timber.log.Timber
import java.io.File
import java.nio.ByteBuffer
import java.util.concurrent.ConcurrentHashMap

/** Saves a YouTube video, picture and sound in one MP4 file, to the phone's Movies/MotTube folder. */
object VideoSaver {
    private const val CHANNEL_ID = "mottube_video_save"
    private const val CHUNK_BYTES = 4L * 1024 * 1024
    private const val MAX_HEIGHT = 1080

    private val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val running = ConcurrentHashMap.newKeySet<String>()
    private val client by lazy { OkHttpClient() }

    fun save(
        context: Context,
        song: SongItem,
    ) {
        val app = context.applicationContext
        scope.launch {
            if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) {
                toast(app, getString(Res.string.video_save_unsupported))
                return@launch
            }
            if (!running.add(song.id)) return@launch
            val notificationId = song.id.hashCode()
            val directory = File(app.cacheDir, "video_save/${song.id}")
            try {
                val started = getString(Res.string.video_save_started)
                toast(app, started)
                notify(app, notificationId, song.title, started, ongoing = true)
                withContext(Dispatchers.IO) {
                    download(app, song, directory) { percent ->
                        notify(app, notificationId, song.title, "$percent%", ongoing = true, percent = percent)
                    }
                }
                val done = getString(Res.string.video_save_done)
                toast(app, done)
                notify(app, notificationId, song.title, done, ongoing = false)
            } catch (error: CancellationException) {
                throw error
            } catch (error: Exception) {
                Timber.tag("VideoSaver").w(error, "Could not save video ${song.id}")
                val failed = getString(Res.string.video_save_failed)
                toast(app, failed)
                notify(app, notificationId, song.title, failed, ongoing = false)
            } finally {
                directory.deleteRecursively()
                running.remove(song.id)
            }
        }
    }

    private suspend fun download(
        context: Context,
        song: SongItem,
        directory: File,
        onProgress: (Int) -> Unit,
    ) {
        // MP4 picture and AAC sound only: those are what Android can join into one file.
        val hints =
            song
                .toContentHints(wantVideo = true)
                .copy(maxVideoHeight = MAX_HEIGHT, sabrFirst = false)
                .withStreamCapabilities(allowHls = false, allowSabr = false, allowBoundedRange = true, allowWebmVideo = false)
        val resource =
            KoinPlatform
                .getKoin()
                .get<StreamResolver>()
                .resolveRemote(song.id, hints, AudioQuality.MP4, song)
        val videoUrl = resource.videoUrl
        check(!resource.isSabr && resource.hasDirectVideo && videoUrl != null) { "No downloadable video stream" }

        directory.mkdirs()
        val video = File(directory, "video.mp4")
        val audio = File(directory, "audio.m4a")
        val joined = File(directory, "joined.mp4")
        fetch(videoUrl, resource.videoHeaders ?: resource.headers, video) { onProgress(it * 85 / 100) }
        fetch(resource.url, resource.headers, audio) { onProgress(85 + it * 10 / 100) }
        join(video, audio, joined)
        publish(context, joined, fileName(song))
    }

    /** Reads the stream in ranges, which is what YouTube's servers expect. */
    private fun fetch(
        url: String,
        headers: Map<String, String>,
        target: File,
        onProgress: (Int) -> Unit,
    ) {
        var position = 0L
        var total = -1L
        var lastPercent = -1
        target.outputStream().use { output ->
            while (total < 0 || position < total) {
                val request =
                    Request
                        .Builder()
                        .url(url)
                        .apply { headers.forEach { (name, value) -> header(name, value) } }
                        .header("Range", "bytes=$position-${position + CHUNK_BYTES - 1}")
                        .build()
                client.newCall(request).execute().use { response ->
                    check(response.isSuccessful) { "HTTP ${response.code}" }
                    val received = response.body.byteStream().copyTo(output)
                    check(received > 0) { "Empty response" }
                    total =
                        if (response.code == 206) {
                            response.header("Content-Range")?.substringAfterLast('/')?.toLongOrNull()
                                ?: error("Missing stream length")
                        } else {
                            check(position == 0L) { "Range ignored" }
                            received
                        }
                    position += received
                }
                val percent = (position * 100 / total).toInt().coerceIn(0, 100)
                if (percent != lastPercent) {
                    lastPercent = percent
                    onProgress(percent)
                }
            }
        }
    }

    private fun join(
        video: File,
        audio: File,
        target: File,
    ) {
        val inputs = listOf(video to "video/", audio to "audio/")
        val extractors = inputs.map { MediaExtractor() }
        var muxer: MediaMuxer? = null
        try {
            val output = MediaMuxer(target.path, MediaMuxer.OutputFormat.MUXER_OUTPUT_MPEG_4).also { muxer = it }
            var bufferSize = 4 * 1024 * 1024
            val tracks =
                inputs.mapIndexed { index, (file, prefix) ->
                    val extractor = extractors[index]
                    extractor.setDataSource(file.path)
                    val track =
                        (0 until extractor.trackCount).first {
                            extractor.getTrackFormat(it).getString(MediaFormat.KEY_MIME)?.startsWith(prefix) == true
                        }
                    extractor.selectTrack(track)
                    val format = extractor.getTrackFormat(track)
                    if (format.containsKey(MediaFormat.KEY_MAX_INPUT_SIZE)) {
                        bufferSize = maxOf(bufferSize, format.getInteger(MediaFormat.KEY_MAX_INPUT_SIZE))
                    }
                    output.addTrack(format)
                }
            output.start()
            val buffer = ByteBuffer.allocate(bufferSize)
            val info = MediaCodec.BufferInfo()
            while (true) {
                // Write whichever stream is behind, so picture and sound stay interleaved.
                val index =
                    extractors.indices
                        .filter { extractors[it].sampleTime >= 0 }
                        .minByOrNull { extractors[it].sampleTime }
                        ?: break
                val extractor = extractors[index]
                val size = extractor.readSampleData(buffer, 0)
                if (size >= 0) {
                    val keyFrame = extractor.sampleFlags and MediaExtractor.SAMPLE_FLAG_SYNC != 0
                    info.set(0, size, extractor.sampleTime, if (keyFrame) MediaCodec.BUFFER_FLAG_KEY_FRAME else 0)
                    output.writeSampleData(tracks[index], buffer, info)
                }
                extractor.advance()
            }
            output.stop()
        } finally {
            muxer?.release()
            extractors.forEach(MediaExtractor::release)
        }
    }

    private fun publish(
        context: Context,
        source: File,
        fileName: String,
    ) {
        if (Build.VERSION.SDK_INT < Build.VERSION_CODES.Q) error("Unsupported Android version")
        val resolver = context.contentResolver
        val values =
            ContentValues().apply {
                put(MediaStore.Video.Media.DISPLAY_NAME, fileName)
                put(MediaStore.Video.Media.MIME_TYPE, "video/mp4")
                put(MediaStore.Video.Media.RELATIVE_PATH, "${Environment.DIRECTORY_MOVIES}/MotTube")
                put(MediaStore.Video.Media.IS_PENDING, 1)
            }
        val uri = resolver.insert(MediaStore.Video.Media.EXTERNAL_CONTENT_URI, values) ?: error("Could not create video file")
        try {
            resolver.openOutputStream(uri, "w")?.use { output -> source.inputStream().use { it.copyTo(output) } }
                ?: error("Could not open video file")
            resolver.update(uri, ContentValues().apply { put(MediaStore.Video.Media.IS_PENDING, 0) }, null, null)
        } catch (error: Exception) {
            resolver.delete(uri, null, null)
            throw error
        }
    }

    private fun fileName(song: SongItem): String {
        val title = song.title.replace(Regex("""[\\/:*?"<>|\p{Cntrl}]"""), " ").trim().take(80)
        return "${title.ifEmpty { "video" }} [${song.id}].mp4"
    }

    private fun toast(
        context: Context,
        text: String,
    ) = Toast.makeText(context, text, Toast.LENGTH_LONG).show()

    private fun notify(
        context: Context,
        id: Int,
        title: String,
        text: String,
        ongoing: Boolean,
        percent: Int? = null,
    ) {
        val manager = NotificationManagerCompat.from(context)
        manager.createNotificationChannel(
            NotificationChannelCompat
                .Builder(CHANNEL_ID, NotificationManagerCompat.IMPORTANCE_LOW)
                .setName("MotTube")
                .build(),
        )
        val notification =
            NotificationCompat
                .Builder(context, CHANNEL_ID)
                .setSmallIcon(if (ongoing) android.R.drawable.stat_sys_download else android.R.drawable.stat_sys_download_done)
                .setContentTitle(title)
                .setContentText(text)
                .setOngoing(ongoing)
                .setOnlyAlertOnce(true)
                .apply { if (percent != null) setProgress(100, percent, false) }
                .build()
        try {
            manager.notify(id, notification)
        } catch (_: SecurityException) {
            // Without the notification permission the toasts still report the result.
        }
    }
}
