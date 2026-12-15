package com.skeptical.util

import java.nio.file.Files
import java.nio.file.Path
import java.nio.file.Paths

object AppPaths {
    private val baseOverride: Path? = System.getenv("SKEPTICAL_HOME")?.takeIf { it.isNotBlank() }?.let { Paths.get(it) }

    val baseDir: Path by lazy {
        val root = baseOverride ?: run {
            val local = System.getenv("LOCALAPPDATA")?.takeIf { it.isNotBlank() }
            if (local != null) Paths.get(local).resolve("Skeptical")
            else Paths.get(System.getProperty("user.home"), ".skeptical")
        }
        Files.createDirectories(root)
        root
    }

    val dataDir: Path get() = dir("data")
    val backupDir: Path get() = dir("backups")
    val logDir: Path get() = dir("logs")
    val cacheDir: Path get() = dir("cache")

    val databaseFile: Path get() = dataDir.resolve("skeptical.db")
    val logFile: Path get() = logDir.resolve("skeptical.log")
    val sessionFile: Path get() = dataDir.resolve("session.token")
    val cloudSessionFile: Path get() = dataDir.resolve("cloud-session.token")

    private fun dir(name: String): Path {
        val p = baseDir.resolve(name)
        Files.createDirectories(p)
        return p
    }

    fun tempFile(prefix: String, suffix: String): Path = Files.createTempFile(cacheDir, prefix, suffix)
}
