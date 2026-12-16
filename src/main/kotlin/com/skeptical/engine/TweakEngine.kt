package com.skeptical.engine

import com.skeptical.db.BackupRepository
import com.skeptical.db.TweakStateRepository
import com.skeptical.models.BackupRecord
import com.skeptical.models.Tweak
import com.skeptical.models.TweakRules
import com.skeptical.models.TweakStatus
import com.skeptical.util.AppLogger
import com.skeptical.winapi.AdminUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.isActive
import kotlinx.coroutines.sync.Mutex
import kotlinx.coroutines.sync.withLock
import kotlinx.coroutines.withContext
import java.util.UUID

/**
 * Central tweak execution engine. Every mutation goes through a SpecHandler that writes the
 * change, reads it back and reports success only when the read-back matches. Backups are stored
 * before a tweak is marked applied. All engine operations are serialized so two tweaks that
 * touch the same Windows resource cannot race each other.
 */
class TweakEngine(
    private val stateRepo: TweakStateRepository,
    private val backupRepo: BackupRepository,
    private val adminProvider: () -> Boolean = { AdminUtils.isAdmin() },
    private val catalogLookup: (String) -> Tweak? = { null },
    /** Test mode: when SKEPTICAL_DRY_RUN=1 no Windows setting is changed; apply and revert report SKIPPED. */
    private val dryRun: Boolean = System.getenv("SKEPTICAL_DRY_RUN") == "1",
) {
    private val mutex = Mutex()

    private fun logExecution(tweak: Tweak, action: ExecutionAction, status: ExecutionStatus, message: String, detail: String, backupId: Long?) {
        val safeMessage = message.replace('\n', ' ').take(300)
        val safeDetail = detail.replace('\n', ' ').take(600)
        AppLogger.info(
            "EXEC time=${com.skeptical.util.Format.isoNow()} tweak=${tweak.id} name=\"${tweak.name.replace('\"', '\'')}\" " +
                "method=${tweak.source.name}:${tweak.spec::class.simpleName} action=$action status=${status.name} " +
                "result=\"$safeMessage\" detail=\"$safeDetail\" backup=${backupId ?: "-"}"
        )
    }

    fun isAdmin(): Boolean = adminProvider()

    suspend fun verify(tweak: Tweak, admin: Boolean = adminProvider()): RuntimeCheck = withContext(Dispatchers.IO) {
        try {
            HandlerRegistry.handlerFor(tweak.spec).verify(tweak, admin)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            AppLogger.warn("Verification failed for ${tweak.id}: ${t.message}")
            RuntimeCheck(TweakStatus.ERROR, "Verification failed: ${ErrorTranslator.explain(t.message ?: t.javaClass.simpleName)}", "Error")
        }
    }

    /** Applies one tweak. Never reports SUCCESS unless the handler verified the new state. */
    suspend fun apply(userId: Long, tweak: Tweak, batchId: String = UUID.randomUUID().toString(), admin: Boolean = adminProvider()): ExecutionResult =
        withContext(Dispatchers.IO) {
            mutex.withLock {
                runApply(userId, tweak, batchId, admin)
            }
        }

    private suspend fun runApply(userId: Long, tweak: Tweak, batchId: String, admin: Boolean): ExecutionResult {
        fun result(status: ExecutionStatus, message: String, detail: String = "", backupId: Long? = null): ExecutionResult {
            val (safeMessage, safeDetail) = if (status == ExecutionStatus.FAILED) ErrorTranslator.explainFailure(message, detail) else message to detail
            logExecution(tweak, ExecutionAction.APPLY, status, safeMessage, safeDetail, backupId)
            return ExecutionResult(tweak.id, tweak.name, ExecutionAction.APPLY, status, safeMessage, safeDetail, backupId)
        }

        if (tweak.requiresAdmin && !admin) {
            return result(
                ExecutionStatus.NEEDS_ADMIN,
                "Administrator privileges are required for this tweak.",
                "Restart Skeptical as administrator (button in the top bar or Settings) and try again. No change was made.",
            )
        }
        if (dryRun) {
            return result(
                ExecutionStatus.SKIPPED,
                "Test mode is on (SKEPTICAL_DRY_RUN=1). No Windows setting was changed.",
                "The tweak definition was loaded and the admin check passed. Unset SKEPTICAL_DRY_RUN to apply changes.",
            )
        }
        val handler = HandlerRegistry.handlerFor(tweak.spec)

        // 1. Runtime check: availability and whether the target state already exists.
        val check = try {
            handler.verify(tweak, admin)
        } catch (t: Throwable) {
            return result(ExecutionStatus.FAILED, "Could not check the current state before applying.", t.message ?: t.javaClass.simpleName)
        }
        when (check.status) {
            TweakStatus.UNAVAILABLE -> return result(ExecutionStatus.UNAVAILABLE, check.detail.ifBlank { "This tweak is not available on this PC." }, check.currentValue)
            TweakStatus.ERROR -> return result(ExecutionStatus.FAILED, check.detail.ifBlank { "The current state could not be read." }, check.currentValue)
            TweakStatus.APPLIED -> {
                stateRepo.recordRecent(userId, tweak.id)
                return result(ExecutionStatus.SUCCESS, "This setting is already in the requested state on this system; no change was needed.", check.detail)
            }
            else -> Unit
        }

        // 2. Conflict check against other tweaks applied through Skeptical.
        val resource = TweakRules.resourceKey(tweak.spec)
        val signature = TweakRules.targetSignature(tweak.spec)
        val conflict = findConflict(userId, tweak.id, resource, signature)
        if (conflict != null) {
            return result(
                ExecutionStatus.CONFLICT,
                "This tweak conflicts with another applied tweak: '${conflict.tweakName}'.",
                "Both tweaks change the same Windows resource with different targets. Revert '${conflict.tweakName}' first.",
            )
        }

        // 3. Apply through the handler.
        val outcome = try {
            handler.apply(tweak, admin)
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            AppLogger.warn("Apply failed for ${tweak.id}: ${t.message}")
            val r = result(ExecutionStatus.FAILED, "The tweak could not be applied.", t.message ?: t.javaClass.simpleName)
            stateRepo.addActivity(userId, "apply", tweak.name, listOf(r.message, r.detail).filter { it.isNotBlank() }.joinToString(" "), false)
            return r
        }
        if (!outcome.result.ok) {
            val status = when {
                outcome.result.unavailable -> ExecutionStatus.UNAVAILABLE
                outcome.result.needsAdmin -> ExecutionStatus.NEEDS_ADMIN
                else -> ExecutionStatus.FAILED
            }
            val r = result(status, outcome.result.message, outcome.result.detail)
            stateRepo.addActivity(userId, "apply", tweak.name, "${status.label}: ${listOf(r.message, r.detail).filter { it.isNotBlank() }.joinToString(" ")}", false)
            return r
        }
        val payload = outcome.backup
        if (payload == null) {
            // A handler that cannot produce a backup payload cannot guarantee revert; treat as failure.
            val r = result(ExecutionStatus.FAILED, "The change was made but no backup was returned, so it was not recorded. Revert manually if needed.", outcome.result.detail)
            stateRepo.addActivity(userId, "apply", tweak.name, r.message, false)
            return r
        }

        // 4. Store backup and mark applied.
        val backupId = try {
            backupRepo.insert(
                userId = userId,
                tweakId = tweak.id,
                tweakName = tweak.name,
                batchId = batchId,
                action = "apply",
                beforeState = encodePayload(payload),
                afterState = outcome.after.takeIf { it.isNotBlank() } ?: outcome.result.detail,
                source = tweak.source.name,
                description = "Apply ${tweak.name}",
                status = "applied",
            )
        } catch (t: Throwable) {
            AppLogger.error("Failed to store backup for ${tweak.id}", t)
            val r = result(ExecutionStatus.FAILED, "The change was verified but the backup record could not be saved. Use the tweak's revert manually after restarting Skeptical.", t.message ?: t.javaClass.simpleName)
            stateRepo.addActivity(userId, "apply", tweak.name, r.message, false)
            return r
        }
        stateRepo.markApplied(userId, tweak.id, backupId)
        stateRepo.recordRecent(userId, tweak.id)
        stateRepo.addActivity(userId, "apply", tweak.name, outcome.result.message, true)
        AppLogger.info("Applied ${tweak.id}: ${outcome.result.message}")
        return result(ExecutionStatus.SUCCESS, outcome.result.message, outcome.result.detail + " Verification: passed (read-back matched the requested state).", backupId)
    }

    private fun findConflict(userId: Long, tweakId: String, resource: String, signature: String): BackupRecord? {
        val applied = backupRepo.latestApplied(userId)
        for (b in applied) {
            if (b.tweakId == tweakId) continue
            val other = catalogLookup(b.tweakId) ?: continue
            if (TweakRules.resourceKey(other.spec) != resource) continue
            if (TweakRules.targetSignature(other.spec) != signature) return b
        }
        return null
    }

    /**
     * Reverts one tweak using its latest applied backup (or the explicit record when restoring a
     * specific backup from the Restore page).
     */
    suspend fun revert(
        userId: Long,
        tweak: Tweak?,
        tweakId: String,
        backupRecord: BackupRecord? = null,
        admin: Boolean = adminProvider(),
    ): ExecutionResult = withContext(Dispatchers.IO) {
        mutex.withLock {
            val name = tweak?.name ?: backupRecord?.tweakName ?: tweakId
            fun result(status: ExecutionStatus, message: String, detail: String = "", backupId: Long? = null): ExecutionResult {
                val (safeMessage, safeDetail) = if (status == ExecutionStatus.FAILED) ErrorTranslator.explainFailure(message, detail) else message to detail
                if (tweak != null) logExecution(tweak, ExecutionAction.REVERT, status, safeMessage, safeDetail, backupId)
                else AppLogger.info("EXEC time=${com.skeptical.util.Format.isoNow()} tweak=$tweakId action=REVERT status=${status.name} result=\"$safeMessage\"")
                return ExecutionResult(tweakId, name, ExecutionAction.REVERT, status, safeMessage, safeDetail, backupId)
            }

            if (tweak == null) {
                return@withLock result(ExecutionStatus.FAILED, "This tweak no longer exists in the catalog, so its revert logic is not available.", "The tweak may belong to hardware, a network adapter or an app that was removed.")
            }
            if (tweak.requiresAdmin && !admin) {
                return@withLock result(ExecutionStatus.NEEDS_ADMIN, "Administrator privileges are required to revert this tweak.", "Restart Skeptical as administrator and try again. No change was made.")
            }
            val record = backupRecord ?: backupRepo.latestAppliedForTweak(userId, tweakId)
                ?: return@withLock result(ExecutionStatus.NO_BACKUP, "No applied backup exists for this tweak.", "Skeptical only reverts changes that it applied and backed up. If the setting was changed elsewhere, change it back manually or apply the tweak first.")
            if (record.status != "applied" || record.revertedAt != null) {
                return@withLock result(ExecutionStatus.NO_BACKUP, "This backup has already been reverted.", "Reverted at ${record.revertedAt ?: "unknown"}")
            }
            val payload = decodePayload(record.beforeState)
                ?: return@withLock result(ExecutionStatus.FAILED, "The stored backup data is unreadable, so the previous state cannot be restored.", "Backup #${record.id}")

            if (dryRun) {
                return@withLock result(ExecutionStatus.SKIPPED, "Test mode is on (SKEPTICAL_DRY_RUN=1). No Windows setting was changed.", "Unset SKEPTICAL_DRY_RUN to revert changes.")
            }
            val res = try {
                HandlerRegistry.handlerFor(tweak.spec).revert(tweak, payload, admin)
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                AppLogger.warn("Revert failed for ${tweak.id}: ${t.message}")
                OpResult(false, "The revert operation failed unexpectedly.", t.message ?: t.javaClass.simpleName)
            }
            if (!res.ok) {
                val status = when {
                    res.needsAdmin -> ExecutionStatus.NEEDS_ADMIN
                    res.unavailable -> ExecutionStatus.UNAVAILABLE
                    else -> ExecutionStatus.FAILED
                }
                stateRepo.addActivity(userId, "revert", name, "${status.label}: ${res.message}", false)
                return@withLock result(status, res.message, res.detail, record.id)
            }
            backupRepo.markReverted(record.id)
            stateRepo.clearApplied(userId, tweakId)
            stateRepo.recordRecent(userId, tweakId)
            stateRepo.addActivity(userId, "revert", name, res.message, true)
            AppLogger.info("Reverted ${tweak.id}: ${res.message}")
            result(ExecutionStatus.SUCCESS, res.message, res.detail + " Verification: passed (previous state restored and read back).", record.id)
        }
    }

    /** Applies a batch sequentially; stops early items as CANCELLED if the coroutine is cancelled. */
    suspend fun applyBatch(
        userId: Long,
        tweaks: List<Tweak>,
        onProgress: (done: Int, total: Int, result: ExecutionResult) -> Unit = { _, _, _ -> },
    ): List<ExecutionResult> {
        if (tweaks.isEmpty()) return emptyList()
        val batchId = UUID.randomUUID().toString()
        val results = ArrayList<ExecutionResult>(tweaks.size)
        for ((index, tweak) in tweaks.withIndex()) {
            if (!currentCoroutineContext().isActive) {
                val cancelled = ExecutionResult(tweak.id, tweak.name, ExecutionAction.APPLY, ExecutionStatus.CANCELLED, "Cancelled before this tweak was processed.")
                results.add(cancelled)
                onProgress(index + 1, tweaks.size, cancelled)
                continue
            }
            val r = apply(userId, tweak, batchId)
            results.add(r)
            onProgress(index + 1, tweaks.size, r)
        }
        return results
    }

    suspend fun revertBatch(
        userId: Long,
        tweaks: List<Tweak>,
        onProgress: (done: Int, total: Int, result: ExecutionResult) -> Unit = { _, _, _ -> },
    ): List<ExecutionResult> {
        if (tweaks.isEmpty()) return emptyList()
        val results = ArrayList<ExecutionResult>(tweaks.size)
        for ((index, tweak) in tweaks.withIndex()) {
            if (!currentCoroutineContext().isActive) {
                val cancelled = ExecutionResult(tweak.id, tweak.name, ExecutionAction.REVERT, ExecutionStatus.CANCELLED, "Cancelled before this tweak was processed.")
                results.add(cancelled)
                onProgress(index + 1, tweaks.size, cancelled)
                continue
            }
            val r = revert(userId, tweak, tweak.id)
            results.add(r)
            onProgress(index + 1, tweaks.size, r)
        }
        return results
    }

    /** Reverts every currently applied backup for this user, newest first. */
    suspend fun revertAllApplied(
        userId: Long,
        onProgress: (done: Int, total: Int, result: ExecutionResult) -> Unit = { _, _, _ -> },
    ): List<ExecutionResult> = withContext(Dispatchers.IO) {
        val backups = backupRepo.latestApplied(userId)
        val results = ArrayList<ExecutionResult>(backups.size)
        backups.forEachIndexed { index, b ->
            val r = revert(userId, catalogLookup(b.tweakId), b.tweakId, backupRecord = if (b.status == "applied") b else null)
            results.add(r)
            onProgress(index + 1, backups.size, r)
        }
        results
    }

    fun appliedBackups(userId: Long): List<BackupRecord> = backupRepo.latestApplied(userId)

    fun latestBackupForTweak(userId: Long, tweakId: String): BackupRecord? = backupRepo.latestAppliedForTweak(userId, tweakId)

    /** Used by the UI after an external restore action to refresh state without a new operation. */
    fun refreshRecent(userId: Long, tweakId: String) = stateRepo.recordRecent(userId, tweakId)
}
