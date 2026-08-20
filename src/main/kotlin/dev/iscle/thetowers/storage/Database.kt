package dev.iscle.thetowers.storage

import com.zaxxer.hikari.HikariConfig
import com.zaxxer.hikari.HikariDataSource
import java.io.File
import java.sql.Connection
import java.util.concurrent.Executors
import java.util.concurrent.LinkedBlockingQueue
import java.util.concurrent.ThreadPoolExecutor
import java.util.concurrent.TimeUnit
import java.util.logging.Logger

/**
 * SQLite-backed persistence.
 *
 * SQLite tolerates exactly one writer, so the pool is capped at a single
 * connection and every write is funnelled through [io], a dedicated
 * single-thread executor. Nothing here ever runs on the server main thread.
 */
class Database(
    private val dataFolder: File,
    private val fileName: String,
    private val logger: Logger,
) {
    private var dataSource: HikariDataSource? = null

    /**
     * Guards every access. Bukkit async tasks outlive a plugin disable, so
     * "the pool is gone" has to be a normal, non-throwing outcome rather than
     * an `UninitializedPropertyAccessException` in someone else's thread.
     */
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
        // Force the driver to load through *our* classloader; relocated shading
        // otherwise hides it from the DriverManager service lookup.
        Class.forName("org.sqlite.JDBC")
        val hikari = HikariConfig().apply {
            jdbcUrl = "jdbc:sqlite:${file.absolutePath}"
            driverClassName = "org.sqlite.JDBC"
            // WAL allows several readers alongside the single writer thread,
            // so stats lookups never queue behind a journal flush.
            maximumPoolSize = 4
            poolName = "TheTowers-Pool"
            connectionTestQuery = "SELECT 1"
            addDataSourceProperty("journal_mode", "WAL")
            addDataSourceProperty("synchronous", "NORMAL")
            addDataSourceProperty("busy_timeout", "5000")
        }
        dataSource = HikariDataSource(hikari)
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
        // Stop accepting work first, then drain, then tear the pool down, so
        // an in-flight task can never see a half-closed pool.
        open = false
        io.shutdown()
        if (!io.awaitTermination(10, TimeUnit.SECONDS)) {
            logger.warning("Database writer did not drain in time; ${io.queue.size} task(s) dropped")
            io.shutdownNow()
        }
        dataSource?.close()
        dataSource = null
    }

    /**
     * Runs [block] with a pooled connection, or returns null if the database
     * is not available. Caller must already be off the main thread.
     */
    fun <T> withConnectionOrNull(block: (Connection) -> T): T? {
        val source = dataSource?.takeIf { open } ?: return null
        return source.connection.use(block)
    }

    /** Runs [block] with a pooled connection. Caller must already be off-main. */
    fun <T> withConnection(block: (Connection) -> T): T {
        val source = dataSource?.takeIf { open }
            ?: error("The Towers database is not open")
        return source.connection.use(block)
    }

    /**
     * Runs [block] inside a transaction on the database thread.
     *
     * HikariCP would reset a dirty connection on return anyway, but doing it
     * explicitly means a half-applied batch is never visible to a reader that
     * grabs another pooled connection first.
     */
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

    /** Queues [block] on the database thread. Silently dropped once closed. */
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

    /** Blocks until every queued write has been applied. */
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
            // Crash-safety journal: the pre-match state of every block a match
            // touched. Replayed on startup if `matches.rolled_back` is 0.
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
            // Pristine container contents, captured once and reused by every reset.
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
