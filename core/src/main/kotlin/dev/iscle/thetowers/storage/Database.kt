package dev.iscle.thetowers.storage

import java.io.File
import java.sql.DriverManager
import java.sql.Connection
import java.util.concurrent.Executors
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.logging.Logger

/** SQLite storage. Writes are queued on a single background thread. */
class Database(
    private val dataFolder: File,
    private val fileName: String,
    private val logger: Logger,
) {
    private var connection: Connection? = null

    @Volatile
    private var open = false

    val isOpen: Boolean get() = open

    private val io: ThreadPoolExecutor = ThreadPoolExecutor(
        1, 1, 0L, TimeUnit.MILLISECONDS, LinkedBlockingQueue(),
    ) { runnable -> Executors.defaultThreadFactory().newThread(runnable).apply {
        name = "TheTowers-DB"
        isDaemon = true
    } }

    fun open() {
        dataFolder.mkdirs()
        val file = File(dataFolder, fileName)
        // DriverManager doesn't find drivers bundled in a plugin on its own.
        Class.forName("org.sqlite.JDBC")
        val conn = DriverManager.getConnection("jdbc:sqlite:${file.absolutePath}")
        conn.createStatement().use { st ->
            st.execute("PRAGMA journal_mode=WAL")
            st.execute("PRAGMA synchronous=NORMAL")
            st.execute("PRAGMA busy_timeout=5000")
        }
        connection = conn
        open = true
        try {
            migrate()
        } catch (t: Throwable) {
            close()
            throw t
        }
    }

    fun close() {
        if (!open) return
        open = false
        io.shutdown()
        if (!io.awaitTermination(10, TimeUnit.SECONDS)) {
            logger.warning("Database writer did not drain in time; ${io.queue.size} task(s) dropped")
            io.shutdownNow()
        }
        runCatching { connection?.close() }
        connection = null
    }

    fun <T> withConnectionOrNull(block: (Connection) -> T): T? {
        val conn = connection?.takeIf { open } ?: return null
        return synchronized(conn) { block(conn) }
    }

    /** Blocking. Synchronized because a JDBC connection isn't thread-safe. */
    fun <T> withConnection(block: (Connection) -> T): T {
        val conn = connection?.takeIf { open } ?: error("The Towers database is not open")
        return synchronized(conn) { block(conn) }
    }

    fun submitTransaction(block: (Connection) -> Unit) = submit { conn ->
        val previousAutoCommit = conn.autoCommit
        conn.autoCommit = false
        try {
            block(conn)
            conn.commit()
        } catch (t: Throwable) {
            runCatching { conn.rollback() }
            throw t
        } finally {
            runCatching { conn.autoCommit = previousAutoCommit }
        }
    }

    fun submit(block: (Connection) -> Unit) {
        if (!open) return
        io.execute {
            if (!open) return@execute
            try {
                withConnection(block)
            } catch (t: Throwable) {
                logger.severe("Database task failed: ${t.message}")
                t.printStackTrace()
            }
        }
    }

    fun flush(timeoutSeconds: Long = 10) {
        if (!open) return
        val latch = java.util.concurrent.CountDownLatch(1)
        runCatching { io.execute { latch.countDown() } }.onFailure { return }
        latch.await(timeoutSeconds, TimeUnit.SECONDS)
    }

    private fun migrate(): Unit = withConnection { conn ->
        conn.createStatement().use { st ->
            st.executeUpdate(
                """
                CREATE TABLE IF NOT EXISTS matches (
                    id          INTEGER PRIMARY KEY,
                    started_at  INTEGER NOT NULL,
                    ended_at    INTEGER,
                    winner      TEXT,
                    red_points  INTEGER NOT NULL DEFAULT 0,
                    blue_points INTEGER NOT NULL DEFAULT 0,
                    rolled_back INTEGER NOT NULL DEFAULT 0
                )
                """.trimIndent(),
            )
            st.executeUpdate(
                """
                CREATE TABLE IF NOT EXISTS match_participants (
                    match_id INTEGER NOT NULL,
                    uuid     TEXT    NOT NULL,
                    name     TEXT    NOT NULL,
                    team     TEXT    NOT NULL,
                    points   INTEGER NOT NULL,
                    kills    INTEGER NOT NULL,
                    deaths   INTEGER NOT NULL,
                    PRIMARY KEY (match_id, uuid)
                )
                """.trimIndent(),
            )
            st.executeUpdate(
                """
                CREATE TABLE IF NOT EXISTS player_stats (
                    uuid          TEXT PRIMARY KEY,
                    name          TEXT NOT NULL,
                    matches       INTEGER NOT NULL DEFAULT 0,
                    wins          INTEGER NOT NULL DEFAULT 0,
                    points        INTEGER NOT NULL DEFAULT 0,
                    kills         INTEGER NOT NULL DEFAULT 0,
                    deaths        INTEGER NOT NULL DEFAULT 0,
                    last_seen     INTEGER NOT NULL DEFAULT 0
                )
                """.trimIndent(),
            )
            st.executeUpdate(
                """
                CREATE TABLE IF NOT EXISTS block_journal (
                    match_id  INTEGER NOT NULL,
                    packed    INTEGER NOT NULL,
                    block_data TEXT   NOT NULL,
                    PRIMARY KEY (match_id, packed)
                )
                """.trimIndent(),
            )
            st.executeUpdate(
                """
                CREATE TABLE IF NOT EXISTS container_baseline (
                    packed   INTEGER PRIMARY KEY,
                    contents BLOB NOT NULL
                )
                """.trimIndent(),
            )
            st.executeUpdate("CREATE INDEX IF NOT EXISTS idx_journal_match ON block_journal(match_id)")
        }
    }
}
