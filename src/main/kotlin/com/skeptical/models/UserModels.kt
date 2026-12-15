package com.skeptical.models

import kotlinx.serialization.Serializable

data class User(
    val id: Long,
    val email: String,
    val displayName: String,
    val createdAt: String,
)

data class ActivityEntry(
    val id: Long,
    val kind: String,
    val title: String,
    val detail: String,
    val success: Boolean,
    val createdAt: String,
)

data class BackupRecord(
    val id: Long,
    val userId: Long,
    val tweakId: String,
    val tweakName: String,
    val batchId: String,
    val action: String,
    val beforeState: String,
    val afterState: String,
    val source: String,
    val description: String,
    val createdAt: String,
    val revertedAt: String?,
    val status: String,
)

@Serializable
data class AppSettings(
    val accentColor: String = "#A855F7",
    val themeName: String = "Obsidian Purple",
    val startPage: String = "DASHBOARD",
    val rememberLastPage: Boolean = true,
    val autoBackup: Boolean = true,
    val confirmHighRisk: Boolean = true,
    val autoRestorePoint: Boolean = false,
    val notifications: Boolean = true,
    val detailedLogging: Boolean = true,
    val checkUpdates: Boolean = true,
    val compactCards: Boolean = false,
    val lastPage: String = "DASHBOARD",
)

data class GameInfo(
    val id: String,
    val name: String,
    val executables: List<String>,
    val installMarkers: List<String>,
    val category: String,
)

enum class AuthResult { SUCCESS, INVALID_CREDENTIALS, EMAIL_TAKEN, INVALID_EMAIL, WEAK_PASSWORD, INVALID_CODE, EXPIRED_CODE, TOO_MANY_ATTEMPTS, ERROR }

data class AuthOutcome(val result: AuthResult, val message: String, val user: User? = null, val resetCode: String? = null)
