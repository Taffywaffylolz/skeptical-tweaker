package com.skeptical.auth

import com.skeptical.db.Database
import com.skeptical.models.AuthOutcome
import com.skeptical.models.AuthResult
import com.skeptical.models.User
import com.skeptical.util.AppLogger
import com.skeptical.util.AppPaths
import java.nio.file.Files
import java.nio.file.StandardOpenOption
import java.sql.ResultSet
import java.time.OffsetDateTime
import java.time.Duration

/**
 * Local account backend for Skeptical. Passwords are stored only as PBKDF2-HMAC-SHA256
 * hashes with per-user salts. Session tokens are random 256-bit values; only their
 * SHA-256 hashes are stored in SQLite.
 */
class AuthService(private val db: Database) {
    private var currentToken: String? = null

    companion object {
        private val EMAIL_REGEX = Regex("^[A-Za-z0-9._%+\\-]+@[A-Za-z0-9.\\-]+\\.[A-Za-z]{2,}$")
        private const val SESSION_DAYS = 30L
        private const val RESET_MINUTES = 15L
        private const val MAX_RESET_ATTEMPTS = 5
    }

    fun validateEmail(email: String): String? {
        val normalized = email.trim().lowercase()
        return when {
            normalized.isEmpty() -> "Enter an email address."
            normalized.length > 254 || !EMAIL_REGEX.matches(normalized) -> "Enter a valid email address, for example name@example.com."
            else -> null
        }
    }

    fun validatePassword(password: String): String? = when {
        password.length < 8 -> "Use at least 8 characters."
        password.length > 128 -> "Use no more than 128 characters."
        password.none { it.isLetter() } || password.none { it.isDigit() } -> "Include at least one letter and one number."
        else -> null
    }

    fun validateDisplayName(name: String): String? {
        val trimmed = name.trim()
        return when {
            trimmed.length < 2 -> "Enter a display name with at least 2 characters."
            trimmed.length > 40 -> "Use a display name with 40 characters or fewer."
            else -> null
        }
    }

    fun register(email: String, displayName: String, password: String): AuthOutcome {
        val emailError = validateEmail(email)
        if (emailError != null) return AuthOutcome(AuthResult.INVALID_EMAIL, emailError)
        val nameError = validateDisplayName(displayName)
        if (nameError != null) return AuthOutcome(AuthResult.INVALID_EMAIL, nameError)
        val passwordError = validatePassword(password)
        if (passwordError != null) return AuthOutcome(AuthResult.WEAK_PASSWORD, passwordError)
        val normalizedEmail = email.trim().lowercase()
        val normalizedName = displayName.trim()
        return try {
            val existing = db.queryOne("SELECT id FROM users WHERE email = ? COLLATE NOCASE", normalizedEmail) { it.getLong(1) }
            if (existing != null) return AuthOutcome(AuthResult.EMAIL_TAKEN, "An account with this email already exists.")
            val hashed = PasswordHasher.hash(password)
            val now = OffsetDateTime.now().toString()
            val userId = db.insert(
                "INSERT INTO users(email, display_name, password_hash, password_salt, iterations, created_at) VALUES(?,?,?,?,?,?)",
                normalizedEmail, normalizedName, hashed.hash, hashed.salt, hashed.iterations, now
            )
            val user = User(userId, normalizedEmail, normalizedName, now)
            val token = createSession(userId)
            AppLogger.success("Account created for $normalizedEmail")
            addActivity(userId, "account", "Account created", "Welcome to Skeptical, $normalizedName.", true)
            AuthOutcome(AuthResult.SUCCESS, "Account created.", user).also { currentToken = token }
        } catch (t: Throwable) {
            AppLogger.error("Registration failed", t)
            AuthOutcome(AuthResult.ERROR, "Could not create the account. Please try again.")
        }
    }

    fun login(email: String, password: String): AuthOutcome {
        val emailError = validateEmail(email)
        if (emailError != null) return AuthOutcome(AuthResult.INVALID_EMAIL, emailError)
        if (password.isEmpty()) return AuthOutcome(AuthResult.WEAK_PASSWORD, "Enter your password.")
        val normalizedEmail = email.trim().lowercase()
        return try {
            val row = db.queryOne(
                "SELECT id, email, display_name, created_at, password_hash, password_salt, iterations FROM users WHERE email = ? COLLATE NOCASE",
                normalizedEmail
            ) { rs ->
                UserRow(
                    User(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4)),
                    rs.getString(5), rs.getString(6), rs.getInt(7)
                )
            } ?: return AuthOutcome(AuthResult.INVALID_CREDENTIALS, "Email or password is incorrect.")
            if (!PasswordHasher.verify(password, row.hash, row.salt, row.iterations)) {
                return AuthOutcome(AuthResult.INVALID_CREDENTIALS, "Email or password is incorrect.")
            }
            currentToken = createSession(row.user.id)
            addActivity(row.user.id, "account", "Signed in", "Session started on this device.", true)
            AppLogger.info("User signed in: ${row.user.email}")
            AuthOutcome(AuthResult.SUCCESS, "Signed in.", row.user)
        } catch (t: Throwable) {
            AppLogger.error("Login failed", t)
            AuthOutcome(AuthResult.ERROR, "Could not sign in. Please try again.")
        }
    }

    fun restoreSession(): User? {
        return try {
            val file = AppPaths.sessionFile
            if (!Files.exists(file)) return null
            val token = Files.readString(file).trim()
            if (token.isEmpty()) return null
            val hash = PasswordHasher.sha256(token)
            val now = OffsetDateTime.now()
            val row = db.queryOne(
                """SELECT u.id, u.email, u.display_name, u.created_at, s.expires_at
                   FROM sessions s JOIN users u ON u.id = s.user_id WHERE s.token_hash = ?""",
                hash
            ) { rs ->
                val expires = OffsetDateTime.parse(rs.getString(5))
                if (expires.isBefore(now)) null else User(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4))
            } ?: return null
            currentToken = token
            db.update("UPDATE sessions SET expires_at = ? WHERE token_hash = ?", now.plusDays(SESSION_DAYS).toString(), hash)
            row
        } catch (t: Throwable) {
            AppLogger.warn("Could not restore session", t)
            null
        }
    }

    fun logout() {
        try {
            currentToken?.let { token ->
                db.update("DELETE FROM sessions WHERE token_hash = ?", PasswordHasher.sha256(token))
            }
        } catch (t: Throwable) {
            AppLogger.warn("Logout cleanup failed", t)
        }
        currentToken = null
        try { Files.deleteIfExists(AppPaths.sessionFile) } catch (_: Throwable) { }
    }

    /** Returns a one-time reset code. In a hosted deployment this value is delivered by email. */
    fun requestPasswordReset(email: String): AuthOutcome {
        val normalized = email.trim().lowercase()
        val emailError = validateEmail(normalized)
        if (emailError != null) return AuthOutcome(AuthResult.INVALID_EMAIL, emailError)
        return try {
            val userExists = db.queryOne("SELECT id FROM users WHERE email = ? COLLATE NOCASE", normalized) { it.getLong(1) } != null
            if (!userExists) return AuthOutcome(AuthResult.INVALID_CREDENTIALS, "No account uses this email address.")
            val code = PasswordHasher.randomNumericCode(6)
            // Use the hasher's own standard-base64 salt so resetPassword can decode and verify it.
            val hashedCode = PasswordHasher.hash(code)
            val expires = OffsetDateTime.now().plusMinutes(RESET_MINUTES).toString()
            db.update(
                """INSERT INTO reset_codes(email, code_hash, salt, expires_at, attempts) VALUES(?,?,?,?,0)
                   ON CONFLICT(email) DO UPDATE SET code_hash=excluded.code_hash, salt=excluded.salt, expires_at=excluded.expires_at, attempts=0""",
                normalized, hashedCode.hash, hashedCode.salt, expires
            )
            AppLogger.info("Password reset code issued for $normalized")
            AuthOutcome(
                AuthResult.SUCCESS,
                "Reset code created. It expires in $RESET_MINUTES minutes. Enter it below to set a new password.",
                resetCode = code
            )
        } catch (t: Throwable) {
            AppLogger.error("Password reset request failed", t)
            AuthOutcome(AuthResult.ERROR, "Could not start password reset. Please try again.")
        }
    }

    fun resetPassword(email: String, code: String, newPassword: String): AuthOutcome {
        val normalized = email.trim().lowercase()
        val emailError = validateEmail(normalized)
        if (emailError != null) return AuthOutcome(AuthResult.INVALID_EMAIL, emailError)
        val passwordError = validatePassword(newPassword)
        if (passwordError != null) return AuthOutcome(AuthResult.WEAK_PASSWORD, passwordError)
        val cleanCode = code.trim()
        if (cleanCode.length != 6 || cleanCode.any { !it.isDigit() }) {
            return AuthOutcome(AuthResult.INVALID_CODE, "Enter the 6-digit reset code.")
        }
        return try {
            val row = db.queryOne("SELECT code_hash, salt, expires_at, attempts FROM reset_codes WHERE email = ? COLLATE NOCASE", normalized) { rs ->
                ResetRow(rs.getString(1), rs.getString(2), rs.getString(3), rs.getInt(4))
            } ?: return AuthOutcome(AuthResult.INVALID_CODE, "Request a new reset code first.")
            if (row.attempts >= MAX_RESET_ATTEMPTS) return AuthOutcome(AuthResult.TOO_MANY_ATTEMPTS, "Too many attempts. Request a new code.")
            if (OffsetDateTime.parse(row.expiresAt).isBefore(OffsetDateTime.now())) {
                db.update("DELETE FROM reset_codes WHERE email = ? COLLATE NOCASE", normalized)
                return AuthOutcome(AuthResult.EXPIRED_CODE, "This reset code has expired. Request a new one.")
            }
            val expectedHash = PasswordHasher.hash(cleanCode, java.util.Base64.getDecoder().decode(row.salt), PasswordHasher.ITERATIONS).hash
            if (!java.security.MessageDigest.isEqual(expectedHash.toByteArray(), row.codeHash.toByteArray())) {
                db.update("UPDATE reset_codes SET attempts = attempts + 1 WHERE email = ? COLLATE NOCASE", normalized)
                return AuthOutcome(AuthResult.INVALID_CODE, "The reset code is incorrect.")
            }
            val hashed = PasswordHasher.hash(newPassword)
            db.transaction {
                db.update("UPDATE users SET password_hash=?, password_salt=?, iterations=? WHERE email = ? COLLATE NOCASE", hashed.hash, hashed.salt, hashed.iterations, normalized)
                val userId = db.queryOne("SELECT id FROM users WHERE email = ? COLLATE NOCASE", normalized) { it.getLong(1) }
                if (userId != null) {
                    db.update("DELETE FROM sessions WHERE user_id = ?", userId)
                    addActivity(userId, "account", "Password reset", "The account password was changed with a reset code.", true)
                }
                db.update("DELETE FROM reset_codes WHERE email = ? COLLATE NOCASE", normalized)
            }
            AppLogger.success("Password reset completed for $normalized")
            AuthOutcome(AuthResult.SUCCESS, "Password changed. Sign in with your new password.")
        } catch (t: Throwable) {
            AppLogger.error("Password reset failed", t)
            AuthOutcome(AuthResult.ERROR, "Could not reset the password. Please try again.")
        }
    }

    fun changePassword(userId: Long, currentPassword: String, newPassword: String): AuthOutcome {
        val passwordError = validatePassword(newPassword)
        if (passwordError != null) return AuthOutcome(AuthResult.WEAK_PASSWORD, passwordError)
        return try {
            val row = db.queryOne("SELECT id, email, display_name, created_at, password_hash, password_salt, iterations FROM users WHERE id = ?", userId) { rs ->
                ChangeRow(
                    User(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4)),
                    rs.getString(5), rs.getString(6), rs.getInt(7)
                )
            } ?: return AuthOutcome(AuthResult.ERROR, "Account not found.")
            if (!PasswordHasher.verify(currentPassword, row.hash, row.salt, row.iterations)) {
                return AuthOutcome(AuthResult.INVALID_CREDENTIALS, "Current password is incorrect.")
            }
            val hashed = PasswordHasher.hash(newPassword)
            db.update("UPDATE users SET password_hash=?, password_salt=?, iterations=? WHERE id = ?", hashed.hash, hashed.salt, hashed.iterations, userId)
            addActivity(userId, "account", "Password changed", "The account password was changed.", true)
            AuthOutcome(AuthResult.SUCCESS, "Password changed.", row.user)
        } catch (t: Throwable) {
            AppLogger.error("Password change failed", t)
            AuthOutcome(AuthResult.ERROR, "Could not change the password. Please try again.")
        }
    }

    fun updateDisplayName(userId: Long, newName: String): AuthOutcome {
        val error = validateDisplayName(newName)
        if (error != null) return AuthOutcome(AuthResult.INVALID_EMAIL, error)
        val trimmed = newName.trim()
        return try {
            db.update("UPDATE users SET display_name = ? WHERE id = ?", trimmed, userId)
            val user = db.queryOne("SELECT id, email, display_name, created_at FROM users WHERE id = ?", userId) { rs ->
                User(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4))
            }
            if (user != null) AuthOutcome(AuthResult.SUCCESS, "Profile updated.", user)
            else AuthOutcome(AuthResult.ERROR, "Account not found.")
        } catch (t: Throwable) {
            AppLogger.error("Display name update failed", t)
            AuthOutcome(AuthResult.ERROR, "Could not update the profile.")
        }
    }

    /**
     * Signs in (or creates) the local profile that belongs to an account already verified by
     * the hosted auth server. The local password is random and unusable; real credentials stay on the server.
     */
    fun signInMirrored(email: String, displayName: String): AuthOutcome {
        val normalizedEmail = email.trim().lowercase()
        val normalizedName = displayName.trim().ifEmpty { normalizedEmail.substringBefore("@") }
        return try {
            val existing = db.queryOne(
                "SELECT id, email, display_name, created_at FROM users WHERE email = ? COLLATE NOCASE",
                normalizedEmail
            ) { rs -> User(rs.getLong(1), rs.getString(2), rs.getString(3), rs.getString(4)) }
            val user = if (existing != null) {
                if (existing.displayName != normalizedName) {
                    db.update("UPDATE users SET display_name=? WHERE id=?", normalizedName, existing.id)
                    existing.copy(displayName = normalizedName)
                } else existing
            } else {
                val hashed = PasswordHasher.hash(PasswordHasher.randomToken(24))
                val now = OffsetDateTime.now().toString()
                val id = db.insert(
                    "INSERT INTO users(email, display_name, password_hash, password_salt, iterations, created_at) VALUES(?,?,?,?,?,?)",
                    normalizedEmail, normalizedName, hashed.hash, hashed.salt, hashed.iterations, now
                )
                addActivity(id, "account", "Account created", "Welcome to Skeptical, $normalizedName.", true)
                User(id, normalizedEmail, normalizedName, now)
            }
            currentToken = createSession(user.id)
            AuthOutcome(AuthResult.SUCCESS, "Signed in.", user)
        } catch (t: Throwable) {
            AppLogger.error("Cloud profile sign-in failed", t)
            AuthOutcome(AuthResult.ERROR, "Could not open the local profile for this account.")
        }
    }

    private fun createSession(userId: Long): String {
        val token = PasswordHasher.randomToken(32)
        val now = OffsetDateTime.now()
        val expires = now.plusDays(SESSION_DAYS)
        db.update("DELETE FROM sessions WHERE expires_at < ?", now.toString())
        db.update("INSERT INTO sessions(token_hash, user_id, created_at, expires_at) VALUES(?,?,?,?)", PasswordHasher.sha256(token), userId, now.toString(), expires.toString())
        try {
            Files.writeString(AppPaths.sessionFile, token, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING)
            try {
                Files.setPosixFilePermissions(AppPaths.sessionFile, java.nio.file.attribute.PosixFilePermissions.fromString("rw-------"))
            } catch (_: Throwable) { }
        } catch (t: Throwable) {
            AppLogger.warn("Could not persist session token", t)
        }
        return token
    }

    private fun addActivity(userId: Long, kind: String, title: String, detail: String, success: Boolean) {
        try {
            db.update("INSERT INTO activity(user_id, kind, title, detail, success, created_at) VALUES(?,?,?,?,?,?)", userId, kind, title, detail, success, OffsetDateTime.now().toString())
        } catch (t: Throwable) {
            AppLogger.warn("Could not write activity", t)
        }
    }

    private data class UserRow(val user: User, val hash: String, val salt: String, val iterations: Int)
    private data class ChangeRow(val user: User, val hash: String, val salt: String, val iterations: Int)
    private data class ResetRow(val codeHash: String, val salt: String, val expiresAt: String, val attempts: Int)
}
