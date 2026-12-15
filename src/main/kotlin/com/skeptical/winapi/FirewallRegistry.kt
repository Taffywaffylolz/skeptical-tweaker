package com.skeptical.winapi

import com.skeptical.models.FirewallRuleInfo
import com.skeptical.util.AppLogger
import com.sun.jna.Library
import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.WString

private interface ShlwapiLib : Library {
    fun SHLoadIndirectString(pszSource: WString, pszOutBuf: Memory, cchOutBuf: Int, ppvReserved: Memory?): Int
}

/**
 * Reads the Windows Firewall rule store directly from the registry. The firewall rule key is
 * readable without administrator rights, so the catalog can list inbound and outbound allow
 * rules before the app is elevated. Changing a rule still requires administrator rights.
 */
object FirewallRegistry {
    private const val KEY = """SYSTEM\CurrentControlSet\Services\SharedAccess\Parameters\FirewallPolicy\FirewallRules"""

    private val shlwapi: ShlwapiLib? by lazy {
        try { Native.load("shlwapi", ShlwapiLib::class.java) } catch (_: Throwable) { null }
    }

    private fun resolveDisplay(raw: String): String {
        if (raw.isBlank()) return ""
        if (raw.startsWith("@") || raw.startsWith("ms-resource:", true)) {
            val lib = shlwapi
            if (lib != null) {
                try {
                    val buf = Memory(4096L) // 2048 WCHARs
                    val hr = lib.SHLoadIndirectString(WString(raw), buf, 2048, null)
                    if (hr == 0) {
                        val bytes = buf.getByteArray(0, 4096)
                        var end = 0
                        while (end + 1 < bytes.size && !(bytes[end].toInt() == 0 && bytes[end + 1].toInt() == 0)) end += 2
                        val text = String(bytes, 0, end, Charsets.UTF_16LE).trim()
                        if (text.isNotBlank()) return text
                    }
                } catch (_: Throwable) {
                }
            }
        }
        return raw.trim().removePrefix("@")
    }

    fun enabledAllowRules(): List<FirewallRuleInfo> {
        val names = try {
            WinRegistry.enumValueNames("HKLM", KEY)
        } catch (t: Throwable) {
            AppLogger.warn("Could not enumerate firewall rules: ${t.message}")
            return emptyList()
        }
        val out = ArrayList<FirewallRuleInfo>()
        val seenDisplay = HashMap<String, Int>()
        val rows = ArrayList<Array<String>>() // ruleName, rawName, direction, app, profile
        for (ruleName in names) {
            if (ruleName.endsWith("-NoScope", ignoreCase = true)) continue
            val value = WinRegistry.readString("HKLM", KEY, ruleName) ?: continue
            val fields = HashMap<String, String>()
            for (part in value.split('|')) {
                val eq = part.indexOf('=')
                if (eq > 0) fields[part.substring(0, eq)] = part.substring(eq + 1)
            }
            if (!fields["Active"].equals("TRUE", ignoreCase = true)) continue
            if (!fields["Action"].equals("Allow", ignoreCase = true)) continue
            val dir = fields["Dir"] ?: continue
            if (dir != "In" && dir != "Out") continue
            rows.add(arrayOf(ruleName, fields["Name"].orEmpty(), dir, fields["App"].orEmpty(), fields["Profile"].orEmpty()))
        }
        for (row in rows) {
            val ruleName = row[0]
            val rawName = row[1]
            val dir = row[2]
            val app = row[3]
            val profile = row[4]
            var display = resolveDisplay(rawName).ifBlank { ruleName }
            if (display.startsWith("ms-resource:", true) || display.startsWith("@{", true)) {
                val appName = app.substringAfterLast('\\').substringAfterLast('/')
                display = if (appName.isNotBlank() && !appName.equals("System", true)) "$appName firewall rule" else ruleName
            }
            out.add(
                FirewallRuleInfo(
                    name = ruleName,
                    displayName = display,
                    enabled = true,
                    direction = if (dir == "In") "Inbound" else "Outbound",
                    action = "Allow",
                    profile = profile,
                    appPath = app,
                )
            )
        }
        // Disambiguate identical display names so each tweak is clearly identifiable.
        for (r in out) {
            val key = r.displayName.lowercase() + "|" + r.direction
            val n = (seenDisplay[key] ?: 0) + 1
            seenDisplay[key] = n
        }
        val counts = seenDisplay
        return out.map { r ->
            val key = r.displayName.lowercase() + "|" + r.direction
            val total = counts[key] ?: 1
            if (total <= 1) r else {
                val exe = r.appPath.substringAfterLast('\\').substringAfterLast('/')
                if (exe.isNotBlank() && !exe.equals("System", true)) r.copy(displayName = "${r.displayName} ($exe)")
                else r.copy(displayName = "${r.displayName} [${r.name.take(18)}]")
            }
        }
    }
}
