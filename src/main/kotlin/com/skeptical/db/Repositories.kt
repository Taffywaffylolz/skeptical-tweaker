package com.skeptical.db

import com.skeptical.models.ActivityEntry
import com.skeptical.models.AppSettings
import com.skeptical.models.BackupRecord
import com.skeptical.util.AppJson
import com.skeptical.util.Format
import java.sql.ResultSet

class SettingsRepository(private val db: Database) {
    fun load(userId: Long): AppSettings {
        return try {
            val json = db.queryOne("SELECT value FROM settings WHERE user_id = ? AND key = 'app_settings'", userId) { it.getString(1) }
            if (json == null) AppSettings() else AppJson.decodeFromString(AppSettings.serializer(), json)
        } catch (t: Throwable) {
            // Keep the unreadable settings under a backup key so nothing is lost, log the problem,
            // and continue with validated defaults instead of crashing or blocking startup.
            com.skeptical.util.AppLogger.warn("Settings JSON was unreadable; defaults restored", t)
            try {
                val raw = db.queryOne("SELECT value FROM settings WHERE user_id = ? AND key = 'app_settings'", userId) { it.getString(1) }
                if (raw != null) {
                    db.update(
                        "INSERT INTO settings(user_id, key, value) VALUES(?,?,?) ON CONFLICT(user_id, key) DO UPDATE SET value = excluded.value",
                        userId, "app_settings_corrupt_backup", raw
                    )
                }
            } catch (_: Throwable) { }
            AppSettings()
        }
    }

    fun save(userId: Long, settings: AppSettings) {
        val json = AppJson.encodeToString(AppSettings.serializer(), settings)
        db.update(
            "INSERT INTO settings(user_id, key, value) VALUES(?,?,?) ON CONFLICT(user_id, key) DO UPDATE SET value = excluded.value",
            userId, "app_settings", json
        )
    }
}

data class AppliedRecord(val tweakId: String, val appliedAt: String, val backupId: Long?)

class TweakStateRepository(private val db: Database) {
    fun favorites(userId: Long): Set<String> =
        db.query("SELECT tweak_id FROM favorites WHERE user_id = ?", userId) { it.getString(1) }.toSet()

    fun toggleFavorite(userId: Long, tweakId: String): Boolean {
        val exists = db.queryOne("SELECT 1 FROM favorites WHERE user_id = ? AND tweak_id = ?", userId, tweakId) { it.getInt(1) } != null
        if (exists) {
            db.update("DELETE FROM favorites WHERE user_id = ? AND tweak_id = ?", userId, tweakId)
            return false
        }
        db.update("INSERT INTO favorites(user_id, tweak_id, created_at) VALUES(?,?,?)", userId, tweakId, Format.isoNow())
        return true
    }

    fun removeFavorite(userId: Long, tweakId: String) {
        db.update("DELETE FROM favorites WHERE user_id = ? AND tweak_id = ?", userId, tweakId)
    }

    fun recordRecent(userId: Long, tweakId: String) {
        db.update(
            "INSERT INTO recent(user_id, tweak_id, used_at) VALUES(?,?,?) ON CONFLICT(user_id, tweak_id) DO UPDATE SET used_at = excluded.used_at",
            userId, tweakId, Format.isoNow()
        )
    }

    fun recent(userId: Long, limit: Int = 40): List<String> =
        db.query("SELECT tweak_id FROM recent WHERE user_id = ? ORDER BY used_at DESC LIMIT ?", userId, limit) { it.getString(1) }

    fun applied(userId: Long): List<AppliedRecord> =
        db.query("SELECT tweak_id, applied_at, backup_id FROM applied WHERE user_id = ? ORDER BY applied_at DESC", userId) { rs ->
            AppliedRecord(rs.getString(1), rs.getString(2), rs.getLong(3).let { if (rs.wasNull()) null else it })
        }

    fun markApplied(userId: Long, tweakId: String, backupId: Long?) {
        db.update(
            "INSERT INTO applied(user_id, tweak_id, applied_at, backup_id) VALUES(?,?,?,?) ON CONFLICT(user_id, tweak_id) DO UPDATE SET applied_at = excluded.applied_at, backup_id = excluded.backup_id",
            userId, tweakId, Format.isoNow(), backupId
        )
    }

    fun clearApplied(userId: Long, tweakId: String) {
        db.update("DELETE FROM applied WHERE user_id = ? AND tweak_id = ?", userId, tweakId)
    }

    fun activity(userId: Long, limit: Int = 40): List<ActivityEntry> =
        db.query("SELECT id, kind, title, detail, success, created_at FROM activity WHERE user_id = ? ORDER BY id DESC LIMIT ?", userId, limit) { rs ->
            ActivityEntry(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4), rs.getInt(5) != 0, rs.getString(6))
        }

    fun addActivity(userId: Long, kind: String, title: String, detail: String, success: Boolean = true) {
        try {
            db.update("INSERT INTO activity(user_id, kind, title, detail, success, created_at) VALUES(?,?,?,?,?,?)", userId, kind, title, detail, success, Format.isoNow())
        } catch (_: Throwable) { }
    }
}

class BackupRepository(private val db: Database) {
    fun insert(
        userId: Long, tweakId: String, tweakName: String, batchId: String, action: String,
        beforeState: String, afterState: String, source: String, description: String, status: String = "applied"
    ): Long = db.insert(
        """INSERT INTO backups(user_id, tweak_id, tweak_name, batch_id, action, before_state, after_state, source, description, created_at, status)
           VALUES(?,?,?,?,?,?,?,?,?,?,?)""",
        userId, tweakId, tweakName, batchId, action, beforeState, afterState, source, description, Format.isoNow(), status
    )

    fun get(id: Long): BackupRecord? = db.queryOne("SELECT $COLUMNS FROM backups WHERE id = ?", id) { map(it) }

    fun list(userId: Long, limit: Int = 150): List<BackupRecord> =
        db.query("SELECT $COLUMNS FROM backups WHERE user_id = ? ORDER BY id DESC LIMIT ?", userId, limit) { map(it) }

    fun latestAppliedForTweak(userId: Long, tweakId: String): BackupRecord? =
        db.queryOne("SELECT $COLUMNS FROM backups WHERE user_id = ? AND tweak_id = ? AND status = 'applied' AND reverted_at IS NULL ORDER BY id DESC LIMIT 1", userId, tweakId) { map(it) }

    fun latestApplied(userId: Long): List<BackupRecord> =
        db.query("SELECT $COLUMNS FROM backups WHERE user_id = ? AND status = 'applied' AND reverted_at IS NULL ORDER BY id DESC", userId) { map(it) }

    fun markReverted(id: Long) {
        db.update("UPDATE backups SET reverted_at = ?, status = 'reverted' WHERE id = ?", Format.isoNow(), id)
    }

    fun markFailed(id: Long, status: String = "failed") {
        db.update("UPDATE backups SET status = ? WHERE id = ?", status, id)
    }

    fun countApplied(userId: Long): Int =
        db.queryOne("SELECT COUNT(*) FROM backups WHERE user_id = ? AND status = 'applied' AND reverted_at IS NULL", userId) { it.getInt(1) } ?: 0

    private fun map(rs: ResultSet) = BackupRecord(
        rs.getLong(1), rs.getLong(2), rs.getString(3), rs.getString(4), rs.getString(5), rs.getString(6),
        rs.getString(7), rs.getString(8), rs.getString(9), rs.getString(10), rs.getString(11), rs.getString(12), rs.getString(13)
    )

    companion object {
        private const val COLUMNS = "id, user_id, tweak_id, tweak_name, batch_id, action, before_state, after_state, source, description, created_at, reverted_at, status"
    }
}
