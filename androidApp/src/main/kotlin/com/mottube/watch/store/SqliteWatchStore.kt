package com.mottube.watch.store

import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import com.mottube.watch.model.PublishedVideo
import com.mottube.watch.model.WatchChannel
import com.mottube.watch.model.WatchVideo
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.flow.Flow
import kotlinx.coroutines.flow.MutableStateFlow
import kotlinx.coroutines.flow.distinctUntilChanged
import kotlinx.coroutines.flow.flowOn
import kotlinx.coroutines.flow.map
import kotlinx.coroutines.flow.update
import kotlinx.coroutines.withContext

const val WATCH_DATABASE_NAME = "mottube_watch.db"

private const val VERSION = 1
private const val MAX_PROGRESS_ROWS = 1_000
private const val MAX_FEED_ROWS_PER_CHANNEL = 30

/** [WatchStore] in the SQLite file [WATCH_DATABASE_NAME], apart from the Room database of the music library. */
class SqliteWatchStore(
    context: Context,
    private val now: () -> Long = System::currentTimeMillis,
) : WatchStore {
    private val helper =
        object : SQLiteOpenHelper(context, WATCH_DATABASE_NAME, null, VERSION) {
            override fun onCreate(db: SQLiteDatabase) = SCHEMA.forEach(db::execSQL)

            override fun onUpgrade(
                db: SQLiteDatabase,
                oldVersion: Int,
                newVersion: Int,
            ) = Unit
        }
    private val revision = MutableStateFlow(0L)

    override fun unfinished(limit: Int): Flow<List<WatchProgress>> =
        watch {
            list(
                "SELECT $VIDEO_COLUMNS, p.positionMs, p.durationMs, p.updatedAt FROM watch_progress p " +
                    "JOIN watch_video v ON v.id = p.videoId " +
                    // The same limits as resumePositionMs, so everything listed here really continues.
                    "WHERE p.durationMs > 0 AND p.positionMs >= 30000 AND p.positionMs < p.durationMs * 95 / 100 " +
                    "ORDER BY p.updatedAt DESC LIMIT ?",
                limit.toString(),
            ) { progress() }
        }

    override fun followed(): Flow<List<WatchChannel>> =
        watch { list("$SELECT_CHANNEL WHERE followedAt IS NOT NULL ORDER BY name COLLATE NOCASE") { channel() } }

    override fun isFollowed(channelId: String): Flow<Boolean> =
        watch { list("$SELECT_CHANNEL WHERE id = ? AND followedAt IS NOT NULL", channelId) { channel() }.isNotEmpty() }

    override fun followedFeed(limit: Int): Flow<List<PublishedVideo>> =
        watch {
            list(
                "SELECT $VIDEO_COLUMNS, f.publishedAt FROM watch_feed f " +
                    "JOIN watch_video v ON v.id = f.videoId JOIN watch_channel c ON c.id = f.channelId " +
                    "WHERE c.followedAt IS NOT NULL ORDER BY f.publishedAt DESC LIMIT ?",
                limit.toString(),
            ) { PublishedVideo(video(), getLong(VIDEO_COLUMN_COUNT)) }
        }

    override suspend fun recentlyWatched(limit: Int): List<WatchVideo> =
        read {
            list(
                "SELECT $VIDEO_COLUMNS FROM watch_progress p JOIN watch_video v ON v.id = p.videoId ORDER BY p.updatedAt DESC LIMIT ?",
                limit.toString(),
            ) { video() }
        }

    override suspend fun video(id: String): WatchVideo? =
        read { list("SELECT $VIDEO_COLUMNS FROM watch_video v WHERE v.id = ?", id) { video() }.firstOrNull() }

    override suspend fun progress(videoId: String): WatchProgress? =
        read {
            list(
                "SELECT $VIDEO_COLUMNS, p.positionMs, p.durationMs, p.updatedAt FROM watch_progress p " +
                    "JOIN watch_video v ON v.id = p.videoId WHERE p.videoId = ?",
                videoId,
            ) { progress() }.firstOrNull()
        }

    override suspend fun saveProgress(
        video: WatchVideo,
        positionMs: Long,
        durationMs: Long,
    ) = write {
        // A stream on air has no place to return to.
        if (video.isLive) return@write
        save(video, durationMs.takeIf { it > 0L })
        execSQL(
            "INSERT OR REPLACE INTO watch_progress (videoId, positionMs, durationMs, updatedAt) VALUES (?, ?, ?, ?)",
            arrayOf<Any?>(video.id, positionMs, durationMs, now()),
        )
        execSQL(
            "DELETE FROM watch_progress WHERE videoId IN " +
                "(SELECT videoId FROM watch_progress ORDER BY updatedAt DESC LIMIT -1 OFFSET $MAX_PROGRESS_ROWS)",
        )
    }

    override suspend fun forgetProgress(videoId: String) =
        write { execSQL("DELETE FROM watch_progress WHERE videoId = ?", arrayOf<Any?>(videoId)) }

    override suspend fun setFollowed(
        channel: WatchChannel,
        followed: Boolean,
    ) = write {
        execSQL("INSERT OR IGNORE INTO watch_channel (id, name, avatar) VALUES (?, ?, ?)", arrayOf<Any?>(channel.id, channel.name, channel.avatar))
        execSQL(
            "UPDATE watch_channel SET name = ?, avatar = COALESCE(?, avatar), followedAt = ?, checkedAt = NULL WHERE id = ?",
            arrayOf<Any?>(channel.name, channel.avatar, now().takeIf { followed }, channel.id),
        )
        if (!followed) execSQL("DELETE FROM watch_feed WHERE channelId = ?", arrayOf<Any?>(channel.id))
    }

    override suspend fun channelsToCheck(checkedBefore: Long): List<WatchChannel> =
        read {
            list(
                "$SELECT_CHANNEL WHERE followedAt IS NOT NULL AND (checkedAt IS NULL OR checkedAt < ?) ORDER BY checkedAt",
                checkedBefore.toString(),
            ) { channel() }
        }

    override suspend fun saveLatest(
        channelId: String,
        videos: List<PublishedVideo>,
        checkedAt: Long,
    ) = write {
        videos.forEach { (video, publishedAt) ->
            save(video, null)
            execSQL(
                "INSERT OR REPLACE INTO watch_feed (channelId, videoId, publishedAt) VALUES (?, ?, ?)",
                arrayOf<Any?>(channelId, video.id, publishedAt),
            )
        }
        execSQL(
            "DELETE FROM watch_feed WHERE channelId = ? AND videoId NOT IN " +
                "(SELECT videoId FROM watch_feed WHERE channelId = ? ORDER BY publishedAt DESC LIMIT $MAX_FEED_ROWS_PER_CHANNEL)",
            arrayOf<Any?>(channelId, channelId),
        )
        execSQL("UPDATE watch_channel SET checkedAt = ? WHERE id = ?", arrayOf<Any?>(checkedAt, channelId))
        execSQL(
            "DELETE FROM watch_video WHERE id NOT IN (SELECT videoId FROM watch_progress) AND id NOT IN (SELECT videoId FROM watch_feed)",
        )
    }

    /** Copies everything still in the write-ahead log into the file, so a backup of the file is complete. */
    fun checkpoint() {
        helper.writableDatabase.rawQuery("PRAGMA wal_checkpoint(TRUNCATE)", null).use(Cursor::moveToFirst)
    }

    fun close() = helper.close()

    /** Later sources know less about a video than earlier ones, so they never erase what is already there. */
    private fun SQLiteDatabase.save(
        video: WatchVideo,
        durationMs: Long?,
    ) {
        val duration = durationMs ?: video.durationSeconds?.times(1_000L)
        execSQL("INSERT OR IGNORE INTO watch_video (id, title, thumbnail, updatedAt) VALUES (?, ?, ?, 0)", arrayOf<Any?>(video.id, video.title, video.thumbnail))
        execSQL(
            "UPDATE watch_video SET title = ?, channelId = COALESCE(?, channelId), channelName = COALESCE(?, channelName), " +
                "thumbnail = ?, durationMs = COALESCE(?, durationMs), updatedAt = ? WHERE id = ?",
            arrayOf<Any?>(video.title, video.channelId, video.channelName, video.thumbnail, duration, now(), video.id),
        )
    }

    private fun <T> watch(query: SQLiteDatabase.() -> T): Flow<T> =
        revision.map { helper.readableDatabase.query() }.flowOn(Dispatchers.IO).distinctUntilChanged()

    private suspend fun <T> read(query: SQLiteDatabase.() -> T): T = withContext(Dispatchers.IO) { helper.readableDatabase.query() }

    private suspend fun write(change: SQLiteDatabase.() -> Unit) {
        withContext(Dispatchers.IO) {
            val db = helper.writableDatabase
            db.beginTransaction()
            try {
                db.change()
                db.setTransactionSuccessful()
            } finally {
                db.endTransaction()
            }
        }
        revision.update { it + 1 }
    }

    private fun <T> SQLiteDatabase.list(
        sql: String,
        vararg args: String,
        row: Cursor.() -> T,
    ): List<T> =
        rawQuery(sql, args).use { cursor ->
            buildList { while (cursor.moveToNext()) add(cursor.row()) }
        }

    private fun Cursor.text(column: Int): String? = if (isNull(column)) null else getString(column)

    private fun Cursor.video() =
        WatchVideo(
            id = getString(0),
            title = getString(1),
            channelId = text(2),
            channelName = text(3),
            thumbnail = getString(4),
            details = null,
            durationSeconds = if (isNull(5)) null else (getLong(5) / 1_000L).toInt(),
        )

    private fun Cursor.progress() =
        WatchProgress(video(), getLong(VIDEO_COLUMN_COUNT), getLong(VIDEO_COLUMN_COUNT + 1), getLong(VIDEO_COLUMN_COUNT + 2))

    private fun Cursor.channel() = WatchChannel(id = getString(0), name = getString(1), avatar = text(2))

    private companion object {
        const val VIDEO_COLUMNS = "v.id, v.title, v.channelId, v.channelName, v.thumbnail, v.durationMs"
        const val VIDEO_COLUMN_COUNT = 6
        const val SELECT_CHANNEL = "SELECT id, name, avatar FROM watch_channel"

        val SCHEMA =
            listOf(
                "CREATE TABLE watch_channel (id TEXT NOT NULL PRIMARY KEY, name TEXT NOT NULL, avatar TEXT, " +
                    "followedAt INTEGER, checkedAt INTEGER)",
                "CREATE TABLE watch_video (id TEXT NOT NULL PRIMARY KEY, title TEXT NOT NULL, channelId TEXT, channelName TEXT, " +
                    "thumbnail TEXT NOT NULL, durationMs INTEGER, updatedAt INTEGER NOT NULL)",
                "CREATE TABLE watch_progress (videoId TEXT NOT NULL PRIMARY KEY, positionMs INTEGER NOT NULL, " +
                    "durationMs INTEGER NOT NULL, updatedAt INTEGER NOT NULL)",
                "CREATE TABLE watch_feed (channelId TEXT NOT NULL, videoId TEXT NOT NULL, publishedAt INTEGER NOT NULL, " +
                    "PRIMARY KEY (channelId, videoId))",
                "CREATE INDEX watch_feed_published ON watch_feed (publishedAt)",
                "CREATE INDEX watch_progress_updated ON watch_progress (updatedAt)",
            )
    }
}
