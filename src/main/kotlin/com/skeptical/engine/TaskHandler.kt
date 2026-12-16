package com.skeptical.engine

import com.skeptical.models.ScheduledTaskSpec
import com.skeptical.models.TaskAction
import com.skeptical.models.Tweak
import com.skeptical.models.TweakStatus
import com.skeptical.tweaks.StaticTweakFactory
import com.skeptical.util.AppPaths
import java.nio.file.Files
import java.nio.file.Path

/** Disables or removes scheduled tasks. Removal always exports the task XML first. */
object TaskHandler : SpecHandler {
    private fun normPath(path: String): String {
        val base = path.ifBlank { "\\" }
        return if (base.endsWith("\\")) base else "$base\\"
    }

    private fun stateScript(path: String, name: String): PsResult =
        runPs("\$t = Get-ScheduledTask -TaskPath ${q(path)} -TaskName ${q(name)} -ErrorAction Stop; Write-Output (\$t.State.ToString())", 30)

    private fun notFound(ps: PsResult): Boolean =
        !ps.ok && (ps.error.contains("not found", true) || ps.error.contains("No MSFT_ScheduledTask", true) || ps.error.contains("not exist", true))

    private fun taskExists(path: String, name: String): Boolean = stateScript(path, name).ok

    override suspend fun verify(tweak: Tweak, admin: Boolean): RuntimeCheck {
        val spec = tweak.spec as ScheduledTaskSpec
        val path = normPath(spec.taskPath)
        val ps = stateScript(path, spec.taskName)
        if (!ps.ok) {
            return if (notFound(ps)) {
                RuntimeCheck(
                    TweakStatus.UNAVAILABLE,
                    if (spec.action == TaskAction.DELETE) "The task is not registered on this PC (not present or already removed)." else "The scheduled task does not exist on this PC.",
                    "Not found",
                )
            } else RuntimeCheck(TweakStatus.ERROR, "Could not query the task: ${firstErrorLine(ps.error)}", "Unreadable")
        }
        val state = ps.output.lines().lastOrNull { it.isNotBlank() }?.trim().orEmpty()
        return when (spec.action) {
            TaskAction.DISABLE -> if (state.equals("Disabled", true)) {
                RuntimeCheck(TweakStatus.APPLIED, "Task state is Disabled.", state)
            } else RuntimeCheck(TweakStatus.NOT_APPLIED, "Task state is $state.", state)
            TaskAction.DELETE -> RuntimeCheck(TweakStatus.NOT_APPLIED, "Task is still registered (state $state).", state)
        }
    }

    override suspend fun apply(tweak: Tweak, admin: Boolean): ApplyOutcome {
        val spec = tweak.spec as ScheduledTaskSpec
        val path = normPath(spec.taskPath)
        val state = stateScript(path, spec.taskName)
        if (!state.ok) {
            return ApplyOutcome(OpResult(false, "The scheduled task ${path}${spec.taskName} was not found on this PC.", firstErrorLine(state.error), unavailable = true))
        }
        val current = state.output.lines().lastOrNull { it.isNotBlank() }?.trim().orEmpty()
        return when (spec.action) {
            TaskAction.DISABLE -> {
                val payload = BackupPayload(text = current, note = "task state ${path}${spec.taskName}")
                val ps = runPs("Disable-ScheduledTask -TaskPath ${q(path)} -TaskName ${q(spec.taskName)} -ErrorAction Stop | Out-Null; Write-Output 'OK'", 40)
                if (!ps.ok) return ApplyOutcome(OpResult(false, "Could not disable the task.", firstErrorLine(ps.error)), payload)
                val after = stateScript(path, spec.taskName)
                val newState = after.output.lines().lastOrNull { it.isNotBlank() }?.trim().orEmpty()
                if (!after.ok || !newState.equals("Disabled", true)) {
                    return ApplyOutcome(OpResult(false, "Windows did not keep the task disabled.", "Task state after change: ${newState.ifBlank { "unknown" }}."), payload)
                }
                ApplyOutcome(OpResult(true, "Task disabled and verified.", "Task state changed from $current to Disabled."), payload, "Disabled")
            }
            TaskAction.DELETE -> {
                val dir = AppPaths.backupDir.resolve("tasks")
                Files.createDirectories(dir)
                val file = dir.resolve("${StaticTweakFactory.safeId(tweak.id, 40)}_${System.currentTimeMillis()}.xml")
                val export = runPs(
                    "\$xml = Export-ScheduledTask -TaskPath ${q(path)} -TaskName ${q(spec.taskName)} -ErrorAction Stop; " +
                        "if (-not \$xml) { throw 'Task export returned no XML.' }; " +
                        "Set-Content -LiteralPath ${q(file.toAbsolutePath().toString())} -Value \$xml -Encoding UTF8; Write-Output 'OK'",
                    40,
                )
                if (!export.ok || !Files.exists(file) || Files.size(file) < 20) {
                    try { Files.deleteIfExists(file) } catch (_: Throwable) { }
                    return ApplyOutcome(OpResult(false, "The task XML backup could not be created, so the task was not removed.", firstErrorLine(export.error)))
                }
                val payload = BackupPayload(text = "delete", file = file.toAbsolutePath().toString(), note = "task XML backup for ${path}${spec.taskName}")
                val remove = runPs("Unregister-ScheduledTask -TaskPath ${q(path)} -TaskName ${q(spec.taskName)} -Confirm:\$false -ErrorAction Stop; Write-Output 'OK'", 40)
                if (!remove.ok) {
                    try { Files.deleteIfExists(file) } catch (_: Throwable) { }
                    return ApplyOutcome(OpResult(false, "Could not remove the task.", firstErrorLine(remove.error)))
                }
                if (taskExists(path, spec.taskName)) {
                    return ApplyOutcome(OpResult(false, "The task still appears in Task Scheduler after removal.", "Re-check Task Scheduler; the backup XML is kept at $file."), payload)
                }
                ApplyOutcome(OpResult(true, "Task removed and verified.", "XML backup saved to ${file.fileName}."), payload, "Removed (XML backup saved)")
            }
        }
    }

    override suspend fun revert(tweak: Tweak, backup: BackupPayload, admin: Boolean): OpResult {
        val spec = tweak.spec as ScheduledTaskSpec
        val path = normPath(spec.taskPath)
        return when (spec.action) {
            TaskAction.DISABLE -> {
                val ps = runPs("Enable-ScheduledTask -TaskPath ${q(path)} -TaskName ${q(spec.taskName)} -ErrorAction Stop | Out-Null; Write-Output 'OK'", 40)
                if (!ps.ok) return OpResult(false, "Could not re-enable the task.", firstErrorLine(ps.error))
                val after = stateScript(path, spec.taskName)
                val state = after.output.lines().lastOrNull { it.isNotBlank() }?.trim().orEmpty()
                if (!after.ok) return OpResult(false, "Could not verify the task after re-enabling it.", firstErrorLine(after.error))
                val originalDisabled = backup.text.equals("Disabled", true)
                if (originalDisabled) {
                    // The task was already disabled before Skeptical touched it; put it back to Disabled.
                    val back = runPs("Disable-ScheduledTask -TaskPath ${q(path)} -TaskName ${q(spec.taskName)} -ErrorAction Stop | Out-Null; Write-Output 'OK'", 40)
                    if (!back.ok) return OpResult(false, "Could not restore the task to its original Disabled state.", firstErrorLine(back.error))
                    val check = stateScript(path, spec.taskName)
                    val checkState = check.output.lines().lastOrNull { it.isNotBlank() }?.trim().orEmpty()
                    return if (check.ok && checkState.equals("Disabled", true)) OpResult(true, "Task was already disabled before applying; it is back in the Disabled state.")
                    else OpResult(false, "The task did not return to its original Disabled state.", "Task state after change: ${checkState.ifBlank { "unknown" }}.")
                }
                return if (!state.equals("Disabled", true)) OpResult(true, "Task re-enabled and verified.", "Task state is $state.")
                else OpResult(false, "The task is still disabled after the revert command.")
            }
            TaskAction.DELETE -> {
                val file = backup.file
                if (file.isNullOrBlank() || !Files.exists(Path.of(file))) {
                    return OpResult(false, "The saved XML backup file for this task is missing, so it cannot be restored automatically.", "Expected file: ${file ?: "(none)"}")
                }
                val ps = runPs(
                    "\$xml = Get-Content -LiteralPath ${q(file)} -Raw -ErrorAction Stop; " +
                        "Register-ScheduledTask -TaskPath ${q(path)} -TaskName ${q(spec.taskName)} -Xml \$xml -Force -ErrorAction Stop | Out-Null; Write-Output 'OK'",
                    45,
                )
                if (!ps.ok) return OpResult(false, "Could not restore the task from its XML backup.", firstErrorLine(ps.error))
                if (!taskExists(path, spec.taskName)) return OpResult(false, "The task is not listed after restoring it from XML.")
                OpResult(true, "Task restored from its XML backup and verified.")
            }
        }
    }
}
