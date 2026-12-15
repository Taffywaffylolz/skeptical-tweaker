package com.skeptical.services

import com.skeptical.util.AppLogger
import com.skeptical.util.Format
import com.skeptical.util.PowerShell
import com.skeptical.winapi.AdminUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext
import java.io.IOException
import java.nio.file.FileVisitResult
import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.SimpleFileVisitor
import java.nio.file.attribute.BasicFileAttributes
import java.util.concurrent.atomic.AtomicLong

data class CleanTarget(
    val id: String,
    val name: String,
    val description: String,
    val paths: List<Path>,
    val requiresAdmin: Boolean,
    val note: String = "",
    val sizeBytes: Long = 0L,
    val fileCount: Int = 0,
    val exists: Boolean = true,
)

data class CleanOutcome(
    val freedBytes: Long,
    val deletedFiles: Int,
    val skippedFiles: Int,
    val perTarget: List<Pair<String, Long>>,
    val message: String,
)

/** Temporary-file analysis/cleanup and Windows restore-point creation. */
class MaintenanceService {
    private fun envPath(name: String): Path? = System.getenv(name)?.takeIf { it.isNotBlank() }?.let { Path.of(it) }
    private fun winDir(): Path = envPath("SystemRoot") ?: Path.of("C:\\Windows")

    private fun cleanupDefinitions(): List<CleanTarget> {
        val local = envPath("LOCALAPPDATA")
        val win = winDir()
        val targets = ArrayList<CleanTarget>()
        envPath("TEMP")?.let {
            targets += CleanTarget("user_temp", "User temporary files", "Files in your temporary folder (%TEMP%). Programs recreate these when needed; files in use are skipped.", listOf(it), requiresAdmin = false)
        }
        (envPath("LOCALAPPDATA")?.resolve("Temp"))?.takeIf { Files.isDirectory(it) }?.let { p ->
            if (targets.none { it.paths.contains(p) }) {
                targets += CleanTarget("local_temp", "Local AppData Temp", "Temporary files under %LOCALAPPDATA%\\Temp. Files in use are skipped.", listOf(p), requiresAdmin = false)
            }
        }
        targets += CleanTarget(
            "inet_cache", "Internet cache files", "Temporary internet files used by Windows and apps (%LOCALAPPDATA%\\Microsoft\\Windows\\INetCache).",
            listOfNotNull(local?.resolve("Microsoft\\Windows\\INetCache")), requiresAdmin = false, note = "You may need to sign in to some sites again.",
        )
        targets += CleanTarget(
            "d3d_cache", "DirectX shader caches", "Compiled graphics shader caches (%LOCALAPPDATA%\\D3DSCache). Games and apps rebuild them on next launch, which can cause brief stutter the first time.",
            listOfNotNull(local?.resolve("D3DSCache")), requiresAdmin = false, note = "Apps may stutter briefly while caches rebuild.",
        )
        targets += CleanTarget(
            "crash_dumps", "Application crash dumps", "Crash dump files written for the current user (%LOCALAPPDATA%\\CrashDumps). Delete only if you do not need them for troubleshooting.",
            listOfNotNull(local?.resolve("CrashDumps")), requiresAdmin = false, note = "Only delete if you do not need old crash dumps.",
        )
        targets += CleanTarget(
            "thumb_cache", "Explorer thumbnail cache", "Cached thumbnails used by File Explorer (%LOCALAPPDATA%\\Microsoft\\Windows\\Explorer\\thumbcache_*.db). Explorer rebuilds them; open windows may keep some files locked.",
            listOfNotNull(local?.resolve("Microsoft\\Windows\\Explorer")), requiresAdmin = false, note = "Only thumbcache_*.db and iconcache_*.db files are removed.",
        )
        targets += CleanTarget(
            "windows_temp", "Windows temporary files", "System-wide temporary folder (%SystemRoot%\\Temp). Clearing it needs administrator privileges; files in use are skipped.",
            listOf(win.resolve("Temp")), requiresAdmin = true,
        )
        targets += CleanTarget(
            "wu_download", "Windows Update download cache", "Downloaded Windows Update files (%SystemRoot%\\SoftwareDistribution\\Download). Needs administrator privileges; Windows re-downloads updates when needed.",
            listOf(win.resolve("SoftwareDistribution\\Download")), requiresAdmin = true, note = "Pending updates may be downloaded again.",
        )
        targets += CleanTarget(
            "delivery_opt", "Delivery Optimization cache", "Windows Update delivery cache (%SystemRoot%\\SoftwareDistribution\\DeliveryOptimization). Needs administrator privileges; Windows rebuilds it.",
            listOf(win.resolve("SoftwareDistribution\\DeliveryOptimization")), requiresAdmin = true,
        )
        return targets
    }

    private fun scanPath(root: Path, onlyPrefixes: List<String>? = null): Pair<Long, Int> {
        if (!Files.isDirectory(root)) return 0L to 0
        var size = 0L
        var count = 0
        val depthLimit = 12
        try {
            Files.walkFileTree(root, emptySet(), depthLimit, object : SimpleFileVisitor<Path>() {
                override fun visitFile(file: Path, attrs: BasicFileAttributes): FileVisitResult {
                    if (attrs.isRegularFile) {
                        if (onlyPrefixes == null || onlyPrefixes.any { file.fileName.toString().startsWith(it, true) }) {
                            size += attrs.size()
                            count++
                        }
                    }
                    return FileVisitResult.CONTINUE
                }
                override fun visitFileFailed(file: Path, exc: IOException): FileVisitResult = FileVisitResult.CONTINUE
            })
        } catch (_: Throwable) { }
        return size to count
    }

    private fun prefixesFor(id: String): List<String>? = if (id == "thumb_cache") listOf("thumbcache_", "iconcache_") else null

    suspend fun scan(): List<CleanTarget> = withContext(Dispatchers.IO) {
        cleanupDefinitions().map { t ->
            val existing = t.paths.filter { Files.exists(it) }
            var size = 0L
            var count = 0
            for (p in existing) {
                val (s, c) = scanPath(p, prefixesFor(t.id))
                size += s
                count += c
            }
            t.copy(sizeBytes = size, fileCount = count, exists = existing.isNotEmpty())
        }
    }

    suspend fun clean(targets: List<CleanTarget>): CleanOutcome = withContext(Dispatchers.IO) {
        val admin = AdminUtils.isAdmin()
        val freed = AtomicLong(0)
        val deleted = AtomicLong(0)
        val skipped = AtomicLong(0)
        val perTarget = ArrayList<Pair<String, Long>>()
        for (t in targets) {
            if (t.requiresAdmin && !admin) {
                perTarget.add(t.name to 0L)
                continue
            }
            val before = freed.get()
            val prefixes = prefixesFor(t.id)
            for (root in t.paths) {
                if (!Files.isDirectory(root)) continue
                // Delete directory contents, not the folder itself.
                try {
                    Files.walkFileTree(root, emptySet(), 12, object : SimpleFileVisitor<Path>() {
                        override fun visitFile(file: Path, attrs: BasicFileAttributes): FileVisitResult {
                            if (!attrs.isRegularFile && !attrs.isSymbolicLink) return FileVisitResult.CONTINUE
                            if (attrs.isSymbolicLink) return FileVisitResult.CONTINUE
                            if (prefixes != null && prefixes.none { file.fileName.toString().startsWith(it, true) }) return FileVisitResult.CONTINUE
                            val size = try { Files.size(file) } catch (_: Throwable) { attrs.size() }
                            return try {
                                Files.deleteIfExists(file)
                                freed.addAndGet(size)
                                deleted.incrementAndGet()
                                FileVisitResult.CONTINUE
                            } catch (_: Throwable) {
                                skipped.incrementAndGet()
                                FileVisitResult.CONTINUE
                            }
                        }
                        override fun postVisitDirectory(dir: Path, exc: IOException?): FileVisitResult {
                            if (dir != root) {
                                try { Files.deleteIfExists(dir) } catch (_: Throwable) { }
                            }
                            return FileVisitResult.CONTINUE
                        }
                        override fun visitFileFailed(file: Path, exc: IOException): FileVisitResult {
                            skipped.incrementAndGet()
                            return FileVisitResult.CONTINUE
                        }
                    })
                } catch (_: Throwable) { }
            }
            perTarget.add(t.name to (freed.get() - before))
        }
        val missingAdmin = targets.filter { it.requiresAdmin && !admin }.map { it.name }
        val msg = buildString {
            append("Freed ${Format.bytes(freed.get())} across ${deleted.get()} files.")
            if (skipped.get() > 0) append(" ${skipped.get()} files were in use or protected and were skipped.")
            if (missingAdmin.isNotEmpty()) append(" Administrator rights are required for: ${missingAdmin.joinToString(", ")}.")
        }
        CleanOutcome(freed.get(), deleted.get().toInt(), skipped.get().toInt(), perTarget, msg)
    }

    /** Creates a Windows System Restore point. Requires administrator rights and System Protection enabled. */
    suspend fun createRestorePoint(description: String): ActionResult = withContext(Dispatchers.IO) {
        if (!AdminUtils.isAdmin()) {
            return@withContext ActionResult(false, "Administrator privileges are required to create a restore point.", "Restart Skeptical as administrator and try again.", needsAdmin = true)
        }
        val safeDesc = description.trim().ifBlank { "Skeptical manual restore point" }.take(60).replace("'", "''")
        val script = "\$ErrorActionPreference='Stop'; try { Checkpoint-Computer -Description '$safeDesc' -RestorePointType 'MODIFY_SETTINGS'; Write-Output 'SKOK' } catch { Write-Output ('SKERR:' + \$_.Exception.Message) }"
        val res = PowerShell.run(script, 120)
        if (res.output.contains("SKOK")) {
            AppLogger.success("Restore point created: $safeDesc")
            ActionResult(true, "Restore point requested and created.", "Description: $safeDesc. Open Restore & Backups to see Skeptical's own backup list; Windows restore points are managed in System Protection.")
        } else {
            val err = res.output.lines().lastOrNull { it.trim().startsWith("SKERR:") }?.removePrefix("SKERR:")?.trim()
                ?: res.output.ifBlank { "Checkpoint-Computer failed (exit ${res.exitCode})." }
            ActionResult(
                false,
                "Windows could not create a restore point.",
                "$err — System Protection must be enabled for the system drive, and Windows limits how often restore points can be created.",
            )
        }
    }

    /** Opens the Windows Memory Diagnostic tool. It asks the user to restart to run the test. */
    fun launchMemoryDiagnostic(): ActionResult {
        return try {
            ProcessBuilder("mdsched.exe").start()
            ActionResult(true, "Windows Memory Diagnostic was opened.", "Choose 'Restart now' or 'Check for problems the next time I start my computer'. Skeptical does not restart Windows for you.")
        } catch (t: Throwable) {
            ActionResult(false, "Could not start Windows Memory Diagnostic.", t.message ?: t.javaClass.simpleName)
        }
    }
}
