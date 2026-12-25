package app.finansia.imports

import android.content.ContentValues
import android.content.Context
import android.database.Cursor
import android.database.sqlite.SQLiteDatabase
import android.database.sqlite.SQLiteOpenHelper
import app.finansia.core.imports.BankNotification
import app.finansia.core.imports.NotificationIdentity

enum class OutboxState { PENDING, SENT, REFUSED }

data class OutboxEntry(
    val id: Long,
    val app: String,
    val state: OutboxState,
    val postedAt: Long,
    val sentAt: Long?,
    val lastError: String?,
)

data class PendingNotification(val id: Long, val notification: BankNotification)

/**
 * Notifications waiting to be sent, on disk so that no connection, a restart or
 * Samsung closing the app can't lose a purchase. The text is erased the moment
 * Finansia has it; what stays is only which app, when, and how it went.
 */
class Outbox(context: Context) : SQLiteOpenHelper(context, "outbox.db", null, 1) {

    override fun onCreate(db: SQLiteDatabase) {
        db.execSQL(
            """
            CREATE TABLE outbox (
              id INTEGER PRIMARY KEY AUTOINCREMENT,
              posting_key TEXT NOT NULL UNIQUE,
              fingerprint TEXT NOT NULL,
              app TEXT NOT NULL,
              title TEXT,
              text TEXT,
              posted_at INTEGER NOT NULL,
              state TEXT NOT NULL,
              sent_at INTEGER,
              last_error TEXT
            )
            """.trimIndent(),
        )
        db.execSQL("CREATE INDEX idx_outbox_state ON outbox (state, posted_at)")
        db.execSQL("CREATE INDEX idx_outbox_fingerprint ON outbox (fingerprint, posted_at)")
    }

    override fun onUpgrade(db: SQLiteDatabase, oldVersion: Int, newVersion: Int) = Unit

    /** False when this notification, or the same content minutes apart, is already here. */
    @Synchronized
    fun add(postingKey: String, fingerprint: String, notification: BankNotification): Boolean {
        val db = writableDatabase
        val window = NotificationIdentity.REPEAT_WINDOW_MS
        val known = db.rawQuery(
            "SELECT 1 FROM outbox WHERE posting_key = ? OR (fingerprint = ? AND posted_at BETWEEN ? AND ?) LIMIT 1",
            arrayOf(
                postingKey,
                fingerprint,
                (notification.postedAt - window).toString(),
                (notification.postedAt + window).toString(),
            ),
        ).use { it.moveToFirst() }
        if (known) return false

        return db.insert(
            "outbox",
            null,
            ContentValues().apply {
                put("posting_key", postingKey)
                put("fingerprint", fingerprint)
                put("app", notification.app)
                put("title", notification.title)
                put("text", notification.text)
                put("posted_at", notification.postedAt)
                put("state", OutboxState.PENDING.name)
            },
        ) != -1L
    }

    /** Oldest first, so movements reach Finansia in the order they happened. */
    fun nextPending(): PendingNotification? =
        readableDatabase.rawQuery(
            "SELECT id, app, title, text, posted_at FROM outbox WHERE state = 'PENDING' ORDER BY posted_at, id LIMIT 1",
            null,
        ).use { row ->
            if (!row.moveToFirst()) return null
            PendingNotification(
                id = row.getLong(0),
                notification = BankNotification(
                    app = row.getString(1),
                    title = row.getString(2).orEmpty(),
                    text = row.getString(3).orEmpty(),
                    postedAt = row.getLong(4),
                ),
            )
        }

    fun pendingCount(): Int =
        readableDatabase.rawQuery("SELECT COUNT(*) FROM outbox WHERE state = 'PENDING'", null)
            .use { if (it.moveToFirst()) it.getInt(0) else 0 }

    fun finish(id: Long, state: OutboxState, error: String? = null) {
        update(
            id,
            ContentValues().apply {
                put("state", state.name)
                put("sent_at", System.currentTimeMillis())
                put("last_error", error)
                putNull("title")
                putNull("text")
            },
        )
    }

    fun noteError(id: Long, error: String) {
        update(id, ContentValues().apply { put("last_error", error) })
    }

    fun recent(limit: Int = 30): List<OutboxEntry> =
        readableDatabase.rawQuery(
            "SELECT id, app, state, posted_at, sent_at, last_error FROM outbox ORDER BY posted_at DESC, id DESC LIMIT $limit",
            null,
        ).use { row ->
            buildList {
                while (row.moveToNext()) add(row.toEntry())
            }
        }

    /** Old rows only served to recognise repeats. Pending ones are never dropped. */
    fun prune(olderThan: Long) {
        writableDatabase.delete(
            "outbox",
            "state != 'PENDING' AND posted_at < ?",
            arrayOf(olderThan.toString()),
        )
    }

    private fun update(id: Long, values: ContentValues) {
        writableDatabase.update("outbox", values, "id = ?", arrayOf(id.toString()))
    }

    private fun Cursor.toEntry() = OutboxEntry(
        id = getLong(0),
        app = getString(1),
        state = OutboxState.valueOf(getString(2)),
        postedAt = getLong(3),
        sentAt = if (isNull(4)) null else getLong(4),
        lastError = getString(5),
    )
}
