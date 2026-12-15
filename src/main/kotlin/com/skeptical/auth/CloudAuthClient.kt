package com.skeptical.auth

import com.skeptical.models.AuthResult
import com.skeptical.util.AppLogger
import com.skeptical.util.AppPaths
import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.buildJsonObject
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.jsonObject
import kotlinx.serialization.json.jsonPrimitive
import kotlinx.serialization.json.put
import java.net.URI
import java.net.http.HttpClient
import java.net.http.HttpRequest
import java.net.http.HttpResponse
import java.nio.file.Files
import java.nio.file.StandardOpenOption
import java.time.Duration

/**
 * Client for the hosted Skeptical account API (Node + PostgreSQL, deployed from the
 * `server/` folder to Render). Registration and sign-in happen on the server; this PC
 * only keeps the session token and a local profile that owns tweak history and backups.
 */
class CloudAuthClient(val baseUrl: String) {
    val enabled: Boolean get() = baseUrl.startsWith("http")
    private val base = baseUrl.trim().trimEnd('/')
    private val json = Json { ignoreUnknownKeys = true }
    private val http: HttpClient by lazy {
        HttpClient.newBuilder().connectTimeout(Duration.ofSeconds(15)).followRedirects(HttpClient.Redirect.NORMAL).build()
    }

    data class Resp(
        val ok: Boolean,
        val result: AuthResult,
        val message: String,
        val token: String? = null,
        val email: String? = null,
        val displayName: String? = null,
        val unauthorized: Boolean = false,
    )

    // ------------------------------------------------------------------ public API

    fun register(email: String, displayName: String, password: String): Resp {
        val body = buildJsonObject {
            put("email", email)
            put("displayName", displayName)
            put("password", password)
        }.toString()
        return authCall("POST", "/api/auth/register", body, fallback = "Could not create the account.")
    }

    fun login(email: String, password: String): Resp {
        val body = buildJsonObject {
            put("email", email)
            put("password", password)
        }.toString()
        return authCall("POST", "/api/auth/login", body, fallback = "Could not sign in.")
    }

    /** Checks the saved token with the server. */
    fun me(): Resp {
        val token = readToken()
            ?: return Resp(false, AuthResult.INVALID_CREDENTIALS, "Not signed in.", unauthorized = true)
        return try {
            val (status, text) = send("GET", "/api/auth/me", null, token)
            if (status == 200) {
                val obj = parseObject(text)
                val user = obj?.get("user")?.let { runCatching { it.jsonObject }.getOrNull() }
                val email = user?.str("email")
                val name = user?.str("displayName")
                if (email != null) {
                    Resp(true, AuthResult.SUCCESS, "Session valid.", token = token, email = email, displayName = name)
                } else Resp(false, AuthResult.ERROR, "The account server sent an unexpected reply.")
            } else {
                val err = parseError(status, text, "Your session has expired. Please sign in again.")
                err.copy(unauthorized = status == 401, token = null)
            }
        } catch (t: Throwable) {
            AppLogger.warn("Cloud session check failed", t)
            Resp(false, AuthResult.ERROR, OFFLINE_MESSAGE)
        }
    }

    fun logout() {
        val token = readToken() ?: return
        try {
            send("POST", "/api/auth/logout", null, token)
        } catch (_: Throwable) {
            // Best effort: the local session and token are cleared even when offline.
        }
        clearToken()
    }

    fun updateProfile(displayName: String): Resp {
        val token = readToken() ?: return Resp(false, AuthResult.ERROR, "Not signed in.", unauthorized = true)
        val body = buildJsonObject { put("displayName", displayName) }.toString()
        return try {
            val (status, text) = send("PATCH", "/api/auth/profile", body, token)
            if (status == 200) {
                val user = parseObject(text)?.get("user")?.let { runCatching { it.jsonObject }.getOrNull() }
                Resp(true, AuthResult.SUCCESS, "Profile updated.", token = token, email = user?.str("email"), displayName = user?.str("displayName") ?: displayName)
            } else parseError(status, text, "Could not update the profile.")
        } catch (t: Throwable) {
            AppLogger.warn("Cloud profile update failed", t)
            Resp(false, AuthResult.ERROR, OFFLINE_MESSAGE)
        }
    }

    fun changePassword(currentPassword: String, newPassword: String): Resp {
        val token = readToken() ?: return Resp(false, AuthResult.ERROR, "Not signed in.", unauthorized = true)
        val body = buildJsonObject {
            put("currentPassword", currentPassword)
            put("newPassword", newPassword)
        }.toString()
        return try {
            val (status, text) = send("POST", "/api/auth/change-password", body, token)
            if (status == 200) {
                // The server revokes every session after a password change.
                clearToken()
                Resp(true, AuthResult.SUCCESS, "Password changed. Sign in again with your new password.")
            } else parseError(status, text, "Could not change the password.")
        } catch (t: Throwable) {
            AppLogger.warn("Cloud password change failed", t)
            Resp(false, AuthResult.ERROR, OFFLINE_MESSAGE)
        }
    }

    // ------------------------------------------------------------------ internals

    private fun authCall(method: String, path: String, body: String, fallback: String): Resp {
        return try {
            val (status, text) = send(method, path, body, null)
            if (status == 200 || status == 201) {
                val obj = parseObject(text)
                val token = obj?.str("token")
                val user = obj?.get("user")?.let { runCatching { it.jsonObject }.getOrNull() }
                val email = user?.str("email")
                val name = user?.str("displayName")
                if (token != null && email != null) {
                    saveToken(token)
                    Resp(true, AuthResult.SUCCESS, "Signed in.", token = token, email = email, displayName = name)
                } else Resp(false, AuthResult.ERROR, "The account server sent an unexpected reply.")
            } else parseError(status, text, fallback)
        } catch (t: Throwable) {
            AppLogger.warn("Cloud auth request failed: $path", t)
            Resp(false, AuthResult.ERROR, OFFLINE_MESSAGE)
        }
    }

    private fun send(method: String, path: String, body: String?, token: String?): Pair<Int, String> {
        val builder = HttpRequest.newBuilder(URI.create(base + path))
            .timeout(Duration.ofSeconds(45))
            .header("Accept", "application/json")
        if (body != null) {
            builder.header("Content-Type", "application/json")
            builder.method(method, HttpRequest.BodyPublishers.ofString(body, Charsets.UTF_8))
        } else {
            builder.method(method, HttpRequest.BodyPublishers.noBody())
        }
        if (token != null) builder.header("Authorization", "Bearer $token")
        val res = http.send(builder.build(), HttpResponse.BodyHandlers.ofString(Charsets.UTF_8))
        return res.statusCode() to res.body()
    }

    private fun parseObject(text: String): JsonObject? =
        runCatching { json.parseToJsonElement(text).jsonObject }.getOrNull()

    private fun JsonObject.str(key: String): String? =
        runCatching { this[key]?.jsonPrimitive?.contentOrNull }.getOrNull()

    private fun parseError(status: Int, text: String, fallback: String): Resp {
        val obj = parseObject(text)
        val code = obj?.str("code")
        val message = obj?.str("error") ?: fallback
        val result = when (code) {
            "EMAIL_TAKEN" -> AuthResult.EMAIL_TAKEN
            "INVALID_CREDENTIALS" -> AuthResult.INVALID_CREDENTIALS
            "INVALID_EMAIL", "INVALID_DISPLAY_NAME" -> AuthResult.INVALID_EMAIL
            "WEAK_PASSWORD" -> AuthResult.WEAK_PASSWORD
            "UNAUTHORIZED" -> AuthResult.INVALID_CREDENTIALS
            else -> AuthResult.ERROR
        }
        val friendly = if (status >= 500 && message.isBlank()) "The account server is busy. Try again in a moment." else message
        return Resp(false, result, friendly, unauthorized = status == 401)
    }

    private fun readToken(): String? = try {
        val file = AppPaths.cloudSessionFile
        if (!Files.exists(file)) null else Files.readString(file).trim().takeIf { it.isNotEmpty() }
    } catch (_: Throwable) {
        null
    }

    private fun saveToken(token: String) {
        try {
            Files.createDirectories(AppPaths.cloudSessionFile.parent)
            Files.writeString(AppPaths.cloudSessionFile, token, StandardOpenOption.CREATE, StandardOpenOption.TRUNCATE_EXISTING)
        } catch (t: Throwable) {
            AppLogger.warn("Could not persist cloud session token", t)
        }
    }

    private fun clearToken() {
        try {
            Files.deleteIfExists(AppPaths.cloudSessionFile)
        } catch (_: Throwable) { }
    }

    companion object {
        private const val OFFLINE_MESSAGE = "Could not reach the account server. Check your internet connection and try again."

        /**
         * The deployed auth server address. It can be set with:
         *  1. the SKEPTICAL_AUTH_URL environment variable,
         *  2. a line in <app data>/auth-server.txt,
         *  3. DEFAULT_BASE_URL below.
         */
        fun fromConfig(): CloudAuthClient {
            val env = System.getenv("SKEPTICAL_AUTH_URL")?.trim().orEmpty()
            if (env.startsWith("http")) return CloudAuthClient(env)
            val fromFile = try {
                val file = AppPaths.dataDir.resolve("auth-server.txt")
                if (Files.exists(file)) Files.readAllLines(file).firstOrNull { it.isNotBlank() && !it.trim().startsWith("#") }?.trim().orEmpty() else ""
            } catch (_: Throwable) {
                ""
            }
            if (fromFile.startsWith("http")) return CloudAuthClient(fromFile)
            return CloudAuthClient(DEFAULT_BASE_URL)
        }

        /** Filled with the Render Web Service URL (https://<name>.onrender.com) after deployment. */
        const val DEFAULT_BASE_URL: String = "https://skeptical-login.onrender.com"
    }
}
