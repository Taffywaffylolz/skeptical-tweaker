package com.skeptical.db

import com.skeptical.util.AppLogger
import com.skeptical.util.AppPaths
import java.nio.file.Files
import java.sql.Connection
import java.sql.DriverManager
import java.sql.PreparedStatement
import java.sql.ResultSet
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

/**
 * Small SQLite access layer. A single pooled connection is guarded by a lock; all
 * callers run on IO dispatchers and never on the UI thread.
 */
class Database(private val dbPath: String = AppPaths.databaseFile.toAbsolutePath().toString()) : AutoCloseable {
    private val lock = ReentrantLock()
    private var connection: Connection? = null

    init {
        try {
            Files.createDirectories(java.nio.file.Paths.get(dbPath).parent)
        } catch (_: Throwable) { }
        connect()
        migrate()
    }

    private fun connect() {
        if (connection?.isClosed == false) return
        Class.forName("org.sqlite.JDBC")
        val conn = DriverManager.getConnection("jdbc:sqlite:$dbPath")
        conn.createStatement().use { st ->
            st.execute("PRAGMA journal_mode=WAL")
            st.execute("PRAGMA synchronous=NORMAL")
            st.execute("PRAGMA foreign_keys=ON")
            st.execute("PRAGMA busy_timeout=5000")
        }
        connection = conn
    }

    private fun migrate() {
        transaction {
            exec("""CREATE TABLE IF NOT EXISTS users (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                email TEXT NOT NULL UNIQUE COLLATE NOCASE,
                display_name TEXT NOT NULL,
                password_hash TEXT NOT NULL,
                password_salt TEXT NOT NULL,
                iterations INTEGER NOT NULL,
                created_at TEXT NOT NULL
            )""")
            exec("""CREATE TABLE IF NOT EXISTS sessions (
                token_hash TEXT PRIMARY KEY,
                user_id INTEGER NOT NULL,
                created_at TEXT NOT NULL,
                expires_at TEXT NOT NULL,
                FOREIGN KEY(user_id) REFERENCES users(id) ON DELETE CASCADE
            )""")
            exec("""CREATE TABLE IF NOT EXISTS reset_codes (
                email TEXT PRIMARY KEY COLLATE NOCASE,
                code_hash TEXT NOT NULL,
                salt TEXT NOT NULL,
                expires_at TEXT NOT NULL,
                attempts INTEGER NOT NULL DEFAULT 0
            )""")
            exec("""CREATE TABLE IF NOT EXISTS favorites (
                user_id INTEGER NOT NULL,
                tweak_id TEXT NOT NULL,
                created_at TEXT NOT NULL,
                PRIMARY KEY(user_id, tweak_id),
                FOREIGN KEY(user_id) REFERENCES users(id) ON DELETE CASCADE
            )""")
            exec("""CREATE TABLE IF NOT EXISTS recent (
                user_id INTEGER NOT NULL,
                tweak_id TEXT NOT NULL,
                used_at TEXT NOT NULL,
                PRIMARY KEY(user_id, tweak_id),
                FOREIGN KEY(user_id) REFERENCES users(id) ON DELETE CASCADE
            )""")
            exec("""CREATE TABLE IF NOT EXISTS applied (
                user_id INTEGER NOT NULL,
                tweak_id TEXT NOT NULL,
                applied_at TEXT NOT NULL,
                backup_id INTEGER,
                PRIMARY KEY(user_id, tweak_id),
                FOREIGN KEY(user_id) REFERENCES users(id) ON DELETE CASCADE
            )""")
            exec("""CREATE TABLE IF NOT EXISTS backups (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                user_id INTEGER NOT NULL,
                tweak_id TEXT NOT NULL,
                tweak_name TEXT NOT NULL,
                batch_id TEXT NOT NULL,
                action TEXT NOT NULL,
                before_state TEXT NOT NULL,
                after_state TEXT NOT NULL,
                source TEXT NOT NULL,
                description TEXT NOT NULL,
                created_at TEXT NOT NULL,
                reverted_at TEXT,
                status TEXT NOT NULL
            )""")
            exec("""CREATE TABLE IF NOT EXISTS activity (
                id INTEGER PRIMARY KEY AUTOINCREMENT,
                user_id INTEGER NOT NULL,
                kind TEXT NOT NULL,
                title TEXT NOT NULL,
                detail TEXT NOT NULL,
                success INTEGER NOT NULL,
                created_at TEXT NOT NULL
            )""")
            exec("""CREATE TABLE IF NOT EXISTS settings (
                user_id INTEGER NOT NULL,
                key TEXT NOT NULL,
                value TEXT NOT NULL,
                PRIMARY KEY(user_id, key),
                FOREIGN KEY(user_id) REFERENCES users(id) ON DELETE CASCADE
            )""")
            exec("CREATE INDEX IF NOT EXISTS idx_backups_user_created ON backups(user_id, created_at DESC)")
            exec("CREATE INDEX IF NOT EXISTS idx_activity_user_created ON activity(user_id, created_at DESC)")
            exec("CREATE INDEX IF NOT EXISTS idx_activity_user_kind ON activity(user_id, kind)")
        }
    }

    fun <T> transaction(block: () -> T): T = lock.withLock {
        val conn = ensureConnection()
        val previous = conn.autoCommit
        conn.autoCommit = false
        try {
            val result = block()
            conn.commit()
            conn.autoCommit = previous
            result
        } catch (t: Throwable) {
            try { conn.rollback() } catch (_: Throwable) { }
            try { conn.autoCommit = previous } catch (_: Throwable) { }
            throw t
        }
    }

    fun <T> read(block: (Connection) -> T): T = lock.withLock {
        block(ensureConnection())
    }

    private fun ensureConnection(): Connection {
        val conn = connection
        if (conn == null || conn.isClosed) connect()
        return connection!!
    }

    fun exec(sql: String) {
        ensureConnection().createStatement().use { it.execute(sql) }
    }

    fun <T> query(sql: String, vararg args: Any?, map: (ResultSet) -> T): List<T> = read { conn ->
        conn.prepareStatement(sql).use { ps ->
            bind(ps, args)
            ps.executeQuery().use { rs ->
                val out = ArrayList<T>()
                while (rs.next()) out.add(map(rs))
                out
            }
        }
    }

    fun <T> queryOne(sql: String, vararg args: Any?, map: (ResultSet) -> T): T? = query(sql, *args, map = map).firstOrNull()

    fun update(sql: String, vararg args: Any?): Int = lock.withLock {
        ensureConnection().prepareStatement(sql).use { ps ->
            bind(ps, args)
            ps.executeUpdate()
        }
    }

    fun insert(sql: String, vararg args: Any?): Long = lock.withLock {
        val conn = ensureConnection()
        conn.prepareStatement(sql, PreparedStatement.RETURN_GENERATED_KEYS).use { ps ->
            bind(ps, args)
            ps.executeUpdate()
            ps.generatedKeys.use { rs -> if (rs.next()) rs.getLong(1) else -1L }
        }
    }

    private fun bind(ps: PreparedStatement, args: Array<out Any?>) {
        args.forEachIndexed { index, value ->
            when (value) {
                null -> ps.setObject(index + 1, null)
                is Int -> ps.setInt(index + 1, value)
                is Long -> ps.setLong(index + 1, value)
                is Boolean -> ps.setInt(index + 1, if (value) 1 else 0)
                is Double -> ps.setDouble(index + 1, value)
                else -> ps.setString(index + 1, value.toString())
            }
        }
    }

    override fun close() {
        lock.withLock {
            try { connection?.close() } catch (t: Throwable) { AppLogger.warn("Database close failed", t) }
            connection = null
        }
    }
}
