package com.skeptical.winapi

import com.skeptical.util.AppLogger
import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.Platform
import com.sun.jna.WString
private interface ShellExecuteApi : Library {
    fun IsUserAnAdmin(): Int
    fun ShellExecuteW(hwnd: com.sun.jna.Pointer?, lpOperation: WString, lpFile: WString, lpParameters: WString?, lpDirectory: WString?, nShowCmd: Int): com.sun.jna.Pointer?
}

private val shellApi: ShellExecuteApi by lazy { Native.load("shell32", ShellExecuteApi::class.java) }

object AdminUtils {
    val isWindows: Boolean get() = Platform.isWindows()

    fun isAdmin(): Boolean {
        if (!isWindows) return false
        return try {
            shellApi.IsUserAnAdmin() != 0
        } catch (t: Throwable) {
            AppLogger.warn("Administrator check failed", t)
            false
        }
    }

    fun currentProcessCommand(): List<String> {
        val info = ProcessHandle.current().info()
        val cmd = info.command().orElse(null) ?: return emptyList()
        val args = info.arguments().orElse(null)?.toList() ?: emptyList()
        return listOf(cmd) + args
    }

    /** Relaunches the current process with a UAC elevation prompt. */
    fun relaunchAsAdmin(): Boolean {
        if (!isWindows) return false
        return try {
            val cmd = currentProcessCommand()
            if (cmd.isEmpty()) return false
            val exe = cmd.first()
            val args = cmd.drop(1).joinToString(" ") { arg ->
                if (arg.isBlank() || arg.any { it.isWhitespace() || it == '"' }) "\"" + arg.replace("\"", "\\\"") + "\"" else arg
            }
            val result = shellApi.ShellExecuteW(null, WString("runas"), WString(exe), if (args.isBlank()) null else WString(args), null, 1)
            val code = com.sun.jna.Pointer.nativeValue(result)
            AppLogger.info("Elevation launch requested, result=$code")
            code > 32
        } catch (t: Throwable) {
            AppLogger.warn("Could not relaunch as administrator", t)
            false
        }
    }
}
