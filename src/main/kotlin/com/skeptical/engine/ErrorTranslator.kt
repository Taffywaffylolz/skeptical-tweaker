package com.skeptical.engine

/**
 * Turns raw Windows error text (Win32 codes, HRESULTs and PowerShell messages) into a short
 * explanation a normal user can act on. The original text is kept in parentheses so support
 * and logs still show the exact cause. Nothing is hidden or suppressed: an error is still an
 * error, it is just easier to read.
 */
object ErrorTranslator {
    data class Explanation(val code: String?, val text: String, val known: Boolean)

    private data class Rule(
        val code: String,
        val pattern: Regex,
        val explanation: String,
    )

    private val rules = listOf(
        Rule(
            "87",
            Regex("""(?i)(?:error[\s:_-]*87\b|win32[\s:_-]*87\b|\b0x80070057\b|the parameter is incorrect|invalid_parameter|invalid parameter|invalid parameters)"""),
            "Windows rejected a value or argument (Error 87, invalid parameter). This setting or value is not supported by this Windows version, driver or hardware. Skeptical made no accepted change.",
        ),
        Rule(
            "5",
            Regex("""(?i)(?:error[\s:_-]*5\b|\b0x80070005\b|access is denied|access denied|requires elevation|requested operation requires elevation|\b740\b)"""),
            "Windows denied access (Error 5, access denied). Run Skeptical as administrator, or the setting may be locked by policy, security software or the driver. No change was made.",
        ),
        Rule(
            "1060",
            Regex("""(?i)(?:error[\s:_-]*1060\b|specified service does not exist|service does not exist)"""),
            "The Windows service is not installed on this PC. This tweak only applies to PCs that have that service.",
        ),
        Rule(
            "1058",
            Regex("""(?i)(?:error[\s:_-]*1058\b|service cannot be started|cannot be started either because it is disabled|\b0x80070422\b)"""),
            "The Windows service is disabled or cannot start. Set the service back to Manual or Automatic first, then try again.",
        ),
        Rule(
            "32",
            Regex("""(?i)(?:error[\s:_-]*32\b|being used by another process|sharing violation)"""),
            "Another program or Windows itself is using this item. Close the program or restart Windows, then try again.",
        ),
        Rule(
            "2",
            Regex("""(?i)(?:error[\s:_-]*2\b|cannot find the file specified|cannot find the path specified|file not found)"""),
            "Windows could not find the file, task, shortcut or registry key. It may have been removed or moved. No change was made.",
        ),
        Rule(
            "0x80073D02",
            Regex("""(?i)(?:0x80073D02|app.*currently in use|package.*in use)"""),
            "The app is still running, so Windows cannot change it. Close the app (and its background tasks), then try again.",
        ),
        Rule(
            "0x80073CF6",
            Regex("""(?i)(?:0x80073CF6|0x80073CF9|deployment failed|could not register the package)"""),
            "Windows could not register or remove the app package. Restart Windows and try again; some system packages are protected.",
        ),
        Rule(
            "0x800F",
            Regex("""(?i)(?:0x800F0[0-9A-F]{3}|dism.*failed|optional feature.*(?:not found|cannot)|capability.*(?:not found|cannot))"""),
            "Windows servicing (DISM) refused the change. The feature or capability may not be present on this edition, may need Windows Update files, or may need a restart first.",
        ),
        Rule(
            "1722",
            Regex("""(?i)(?:\b1722\b|rpc server is unavailable|rpc server unavailable)"""),
            "A Windows management service is not responding (RPC unavailable). Restart the related Windows service or restart Windows, then try again.",
        ),
        Rule(
            "timeout",
            Regex("""(?i)(?:timed out|timeout|took too long)"""),
            "The Windows tool did not finish in time. It may be waiting for a busy system service or Windows Update. Try again, or restart Windows first.",
        ),
        Rule(
            "notsupported",
            Regex("""(?i)(?:not supported|unsupported|not available on this (?:windows|pc)|not recognized|is not recognized)"""),
            "This setting is not supported on this Windows version, edition or hardware. No change was made.",
        ),
        Rule(
            "bcd",
            Regex("""(?i)(?:bcdedit|boot configuration).*(?:denied|failed|error)"""),
            "Windows rejected the boot configuration change. Check that Secure Boot, BitLocker or device encryption is not blocking unattended bcdedit changes, and run as administrator.",
        ),
        Rule(
            "ps",
            Regex("""(?i)(?:cannot find a parameter|parameter cannot be found|ambiguous parameter|a parameter cannot be found that matches parameter name)"""),
            "The installed Windows PowerShell module does not support this parameter. The cmdlet on this Windows version is older or different from the one Skeptical expected. No change was made.",
        ),
    )

    private val hexCode = Regex("""0x[0-9a-fA-F]{8}""")
        private val winCode = Regex("""(?i)\b(?:error|win32|code)[^0-9\n]{0,30}(\d{1,5})\b""")

    fun translate(raw: String): Explanation {
        val text = raw.trim()
        if (text.isEmpty()) return Explanation(null, "", false)
        for (rule in rules) {
            if (rule.pattern.containsMatchIn(text)) {
                val code = when (rule.code) {
                    "87" -> "87"
                    "timeout", "notsupported", "bcd", "ps" -> detectedCode(text)
                    else -> detectedCode(text) ?: rule.code
                }
                return Explanation(code, "${rule.explanation} Details: $text", true)
            }
        }
        val code = detectedCode(text)
        return if (code != null) {
            Explanation(code, "Windows returned error $code. Details: $text", false)
        } else Explanation(null, text, false)
    }

    /** Translates free text and appends the translated explanation if it adds new information. */
    fun explain(raw: String): String {
        val e = translate(raw)
        return if (e.known) e.text else raw
    }

    /** Combines a user-facing message and a technical detail, translating both when possible. */
    fun explainFailure(message: String, detail: String): Pair<String, String> {
        val m = if (message.isBlank()) message else explain(message)
        val d = if (detail.isBlank()) detail else explain(detail)
        return m to d
    }

    fun detectedCode(raw: String): String? {
        val hex = hexCode.find(raw)?.value ?: return null
        return hex
    }

    /** Extracts a numeric Windows error code when the text contains one. */
    fun numericCode(raw: String): Int? {
        winCode.find(raw)?.groupValues?.getOrNull(1)?.toIntOrNull()?.let { return it }
        val hex = hexCode.find(raw)?.value?.removePrefix("0x")?.toLongOrNull(16) ?: return null
        return (hex and 0xFFFFL).toInt()
    }

    fun isError87(raw: String): Boolean = translate(raw).code == "87"
}
