package com.skeptical.engine

import com.skeptical.models.Tweak
import com.skeptical.models.TweakStatus
import kotlinx.serialization.Serializable

enum class ExecutionAction { APPLY, REVERT, VERIFY }

enum class ExecutionStatus(val label: String) {
    SUCCESS("Success"),
    FAILED("Failed"),
    UNAVAILABLE("Unavailable"),
    NEEDS_ADMIN("Administrator required"),
    CONFLICT("Conflict"),
    NO_BACKUP("No backup"),
    SKIPPED("Skipped"),
    CANCELLED("Cancelled"),
}

data class ExecutionResult(
    val tweakId: String,
    val tweakName: String,
    val action: ExecutionAction,
    val status: ExecutionStatus,
    val message: String,
    val detail: String = "",
    val backupId: Long? = null,
    val timestamp: Long = System.currentTimeMillis(),
) {
    val ok: Boolean get() = status == ExecutionStatus.SUCCESS
}

/** Serializable backup payload stored in the backups table. */
@Serializable
data class BackupPayload(
    val text: String = "",
    val file: String? = null,
    val note: String = "",
)

/** Low-level outcome returned by a spec handler. Never reports success unless verified. */
data class OpResult(
    val ok: Boolean,
    val message: String,
    val detail: String = "",
    val unavailable: Boolean = false,
    val needsAdmin: Boolean = false,
)

data class ApplyOutcome(
    val result: OpResult,
    val backup: BackupPayload? = null,
    val after: String = "",
)

/** Runtime check for one tweak: availability plus current state. */
data class RuntimeCheck(
    val status: TweakStatus,
    val detail: String = "",
    val currentValue: String = "",
)

interface SpecHandler {
    suspend fun apply(tweak: Tweak, admin: Boolean): ApplyOutcome
    suspend fun revert(tweak: Tweak, backup: BackupPayload, admin: Boolean): OpResult
    suspend fun verify(tweak: Tweak, admin: Boolean): RuntimeCheck
}
