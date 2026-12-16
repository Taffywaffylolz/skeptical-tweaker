package com.skeptical.util

import java.io.File
import java.nio.charset.StandardCharsets
import java.nio.file.Files
import java.util.Base64
import java.util.concurrent.TimeUnit

data class CmdResult(
    val exitCode: Int,
    val output: String,
    val timedOut: Boolean = false,
    val launchError: String? = null,
) {
    val ok: Boolean get() = exitCode == 0 && !timedOut && launchError == null
}

object ProcessRunner {
    fun run(args: List<String>, timeoutSeconds: Long = 90, workDir: File? = null): CmdResult {
        return try {
            val pb = ProcessBuilder(args)
            pb.redirectErrorStream(true)
            if (workDir != null) pb.directory(workDir)
            val process = pb.start()
            try { process.outputStream.close() } catch (_: Throwable) { }
            val outputFuture = java.util.concurrent.CompletableFuture.supplyAsync {
                try { process.inputStream.readBytes().toString(StandardCharsets.UTF_8) } catch (_: Throwable) { "" }
            }
            val finished = process.waitFor(timeoutSeconds, TimeUnit.SECONDS)
            if (!finished) {
                // Kill child processes as well so a timed-out Windows tool cannot keep locks or pipes open.
                try { process.toHandle().descendants().forEach { it.destroyForcibly() } } catch (_: Throwable) { }
                process.destroyForcibly()
                CmdResult(-1, outputFuture.get(2, TimeUnit.SECONDS).trim(), timedOut = true)
            } else {
                CmdResult(process.exitValue(), outputFuture.get(5, TimeUnit.SECONDS).trim())
            }
        } catch (t: Throwable) {
            CmdResult(-1, "", launchError = t.message ?: t.javaClass.simpleName)
        }
    }
}

object PowerShell {
    fun quote(value: String): String = "'" + value.replace("'", "''") + "'"

    fun run(script: String, timeoutSeconds: Long = 120): CmdResult {
        val full = "[Console]::OutputEncoding=[System.Text.Encoding]::UTF8; \$OutputEncoding=[System.Text.Encoding]::UTF8; \$ProgressPreference='SilentlyContinue'; \$ErrorActionPreference='SilentlyContinue'; " + script
        return if (full.length <= 1400) {
            val encoded = Base64.getEncoder().encodeToString(full.toByteArray(StandardCharsets.UTF_16LE))
            ProcessRunner.run(
                listOf("powershell.exe", "-NoProfile", "-NonInteractive", "-ExecutionPolicy", "Bypass", "-EncodedCommand", encoded),
                timeoutSeconds
            )
        } else {
            val file = AppPaths.tempFile("sk_", ".ps1")
            try {
                val bom = byteArrayOf(0xEF.toByte(), 0xBB.toByte(), 0xBF.toByte())
                Files.write(file, bom + full.toByteArray(StandardCharsets.UTF_8))
                ProcessRunner.run(
                    listOf("powershell.exe", "-NoProfile", "-NonInteractive", "-ExecutionPolicy", "Bypass", "-File", file.toAbsolutePath().toString()),
                    timeoutSeconds
                )
            } finally {
                try { Files.deleteIfExists(file) } catch (_: Throwable) { }
            }
        }
    }
}

object JsonPs {
    /** Wraps a PowerShell expression so it always serializes as a JSON array. */
    fun array(expression: String): String = "@($expression) | ConvertTo-Json -Depth 6 -Compress"
    fun obj(expression: String): String = "($expression) | ConvertTo-Json -Depth 6 -Compress"
}
