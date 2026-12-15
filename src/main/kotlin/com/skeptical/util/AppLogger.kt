package com.skeptical.util

import java.io.PrintWriter
import java.io.StringWriter
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.nio.file.StandardOpenOption
import java.time.LocalDateTime
import java.time.format.DateTimeFormatter
import java.util.ArrayDeque
import java.util.concurrent.locks.ReentrantLock
import kotlin.concurrent.withLock

enum class LogLevel(val label: String) { DEBUG("DEBUG"), INFO("INFO"), SUCCESS("OK"), WARN("WARN"), ERROR("ERROR") }

data class LogLine(val time: String, val level: LogLevel, val message: String)

object AppLogger {
    private val lock = ReentrantLock()
    private val lines = ArrayDeque<LogLine>()
    private val timeFmt = DateTimeFormatter.ofPattern("HH:mm:ss")
    private val stampFmt = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss.SSS")
    private var verbose: Boolean = true
    private var totalWritten = 0L
    private const val MAX_RECENT = 400

    fun configure(detailed: Boolean = true) {
        verbose = detailed
    }

    fun debug(message: String) { if (verbose) write(LogLevel.DEBUG, message) }
    fun info(message: String) = write(LogLevel.INFO, message)
    fun success(message: String) = write(LogLevel.SUCCESS, message)
    fun warn(message: String, error: Throwable? = null) = write(LogLevel.WARN, message, error)
    fun error(message: String, error: Throwable? = null) = write(LogLevel.ERROR, message, error)

    private fun write(level: LogLevel, message: String, error: Throwable? = null) {
        val now = LocalDateTime.now()
        val full = if (error != null) "$message\n${stackTrace(error)}" else message
        val line = LogLine(now.format(timeFmt), level, full)
        lock.withLock {
            lines.addLast(line)
            while (lines.size > MAX_RECENT) lines.removeFirst()
            try {
                val file = AppPaths.logFile
                if (Files.exists(file) && Files.size(file) > 5L * 1024 * 1024) {
                    val rotated = file.resolveSibling("skeptical.previous.log")
                    Files.deleteIfExists(rotated)
                    Files.move(file, rotated)
                }
                val text = "${now.format(stampFmt)} [${level.label}] $full\n"
                Files.writeString(file, text, StandardCharsets.UTF_8, StandardOpenOption.CREATE, StandardOpenOption.APPEND)
                totalWritten++
            } catch (_: Throwable) {
                // Logging must never crash the application.
            }
        }
    }

    fun recent(): List<LogLine> = lock.withLock { lines.toList() }

    fun logFileSize(): Long = try { Files.size(AppPaths.logFile) } catch (_: Throwable) { 0L }

    fun clearLogFile() {
        lock.withLock {
            try { Files.deleteIfExists(AppPaths.logFile) } catch (_: Throwable) { }
        }
    }

    private fun stackTrace(error: Throwable): String {
        val sw = StringWriter()
        error.printStackTrace(PrintWriter(sw))
        return sw.toString().trim()
    }
}
