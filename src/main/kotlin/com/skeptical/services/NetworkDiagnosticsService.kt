package com.skeptical.services

import com.skeptical.util.AppJson
import com.skeptical.util.ProcessRunner
import com.skeptical.winapi.AdminUtils
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonObject
import java.net.InetAddress
import java.net.InetSocketAddress
import java.net.Socket
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class PingResult(
    val target: String,
    val sent: Int,
    val received: Int,
    val lossPercent: Double,
    val minMs: Double?,
    val avgMs: Double?,
    val maxMs: Double?,
    val error: String? = null,
)

data class ConnectivityCheck(
    val name: String,
    val target: String,
    val ok: Boolean,
    val latencyMs: Double?,
    val detail: String,
)

data class DnsLookupResult(
    val host: String,
    val addresses: List<String>,
    val elapsedMs: Long,
    val error: String? = null,
)

/** Real connectivity, latency, DNS and reset operations for the Network page. */
class NetworkDiagnosticsService {
    /** ICMP echo through the Windows networking stack (.NET Ping), independent of display language. */
    suspend fun ping(host: String, count: Int = 4, timeoutMs: Int = 1500): PingResult = withContext(Dispatchers.IO) {
        val clean = host.trim()
        if (clean.isEmpty()) return@withContext PingResult(host, 0, 0, 100.0, null, null, null, "Enter a host name or IP address.")
        val script =
            "\$p = New-Object System.Net.NetworkInformation.Ping; " +
                "1..$count | ForEach-Object { try { \$r = \$p.Send('" + clean.replace("'", "''") + "', $timeoutMs); " +
                "[pscustomobject]@{ s=[string]\$r.Status; t=[double]\$r.RoundtripTime } } catch { [pscustomobject]@{ s='Error'; t=-1.0 } } } | ConvertTo-Json -Compress"
        val res = ProcessRunner.run(
            listOf("powershell.exe", "-NoProfile", "-NonInteractive", "-Command",
                "[Console]::OutputEncoding=[System.Text.Encoding]::UTF8; " + script),
            15,
        )
        if (res.launchError != null || res.timedOut) {
            return@withContext PingResult(clean, count, 0, 100.0, null, null, null, res.launchError ?: "The ping test timed out.")
        }
        val line = res.output.lines().firstOrNull { it.trim().startsWith("[") || it.trim().startsWith("{") }
            ?: return@withContext PingResult(clean, count, 0, 100.0, null, null, null, "Could not resolve or reach '$clean'.")
        try {
            val el = AppJson.parseToJsonElement(line.trim())
            val items: List<JsonObject> = when (el) {
                is JsonArray -> el.mapNotNull { it as? JsonObject }
                is JsonObject -> listOf(el)
                else -> emptyList()
            }
            if (items.isEmpty()) return@withContext PingResult(clean, count, 0, 100.0, null, null, null, "No echo replies were received.")
            val times = items.filter { it.text("s").equals("Success", true) }.mapNotNull { it.text("t").toDoubleOrNull() }.filter { it >= 0 }
            val sent = items.size
            val received = times.size
            // A Success reply can carry a 0 ms round trip, so recalculate the received count from status.
            val receivedReal = items.count { it.text("s").equals("Success", true) }
            val loss = if (sent > 0) ((sent - receivedReal).toDouble() / sent * 100.0) else 100.0
            val err = if (receivedReal == 0) {
                val status = items.firstOrNull()?.text("s") ?: "Error"
                if (status.equals("TimedOut", true)) "Timed out. ICMP may be blocked or the host is offline." else "Echo failed: $status."
            } else null
            PingResult(
                target = clean,
                sent = sent,
                received = receivedReal,
                lossPercent = loss,
                minMs = times.minOrNull(),
                avgMs = if (times.isNotEmpty()) times.average() else null,
                maxMs = times.maxOrNull(),
                error = err,
            )
        } catch (t: Throwable) {
            PingResult(clean, count, 0, 100.0, null, null, null, "Could not parse the ping result.")
        }
    }

    suspend fun tcpConnect(host: String, port: Int, timeoutMs: Int = 2500): ConnectivityCheck = withContext(Dispatchers.IO) {
        val label = "$host:$port"
        val start = System.nanoTime()
        try {
            Socket().use { socket ->
                socket.connect(InetSocketAddress(host, port), timeoutMs)
                val ms = (System.nanoTime() - start) / 1_000_000.0
                ConnectivityCheck("TCP $label", label, true, ms, "Connected in ${"%.0f".format(ms)} ms")
            }
        } catch (t: Throwable) {
            ConnectivityCheck("TCP $label", label, false, null, t.message ?: "Connection failed")
        }
    }

    suspend fun resolveDns(host: String): DnsLookupResult = withContext(Dispatchers.IO) {
        val clean = host.trim()
        val start = System.nanoTime()
        try {
            val addrs = InetAddress.getAllByName(clean).map { it.hostAddress ?: it.toString() }.distinct()
            val ms = (System.nanoTime() - start) / 1_000_000
            DnsLookupResult(clean, addrs, ms, if (addrs.isEmpty()) "No addresses returned." else null)
        } catch (t: Throwable) {
            val ms = (System.nanoTime() - start) / 1_000_000
            DnsLookupResult(clean, emptyList(), ms, t.message ?: "Name could not be resolved.")
        }
    }

    suspend fun connectivitySuite(): List<ConnectivityCheck> = withContext(Dispatchers.IO) {
        val checks = ArrayList<ConnectivityCheck>()
        val dns = resolveDns("www.microsoft.com")
        checks += ConnectivityCheck(
            name = "DNS resolution",
            target = "www.microsoft.com",
            ok = dns.error == null && dns.addresses.isNotEmpty(),
            latencyMs = dns.elapsedMs.toDouble(),
            detail = if (dns.addresses.isNotEmpty()) "${dns.addresses.take(2).joinToString(", ")} in ${dns.elapsedMs} ms" else (dns.error ?: "Failed"),
        )
        checks += tcpConnect("1.1.1.1", 443, 2500).let { it.copy(name = "Internet (Cloudflare 1.1.1.1:443)") }
        checks += tcpConnect("8.8.8.8", 53, 2500).let { it.copy(name = "Internet (Google 8.8.8.8:53)") }
        checks
    }

    suspend fun flushDns(): ActionResult = withContext(Dispatchers.IO) {
        val res = ProcessRunner.run(listOf("ipconfig", "/flushdns"), 20)
        if (res.ok) ActionResult(true, "DNS resolver cache flushed.", "Windows will resolve names again with the configured DNS servers.")
        else ActionResult(false, "Windows could not flush the DNS cache.", res.output.ifBlank { "ipconfig exit code ${res.exitCode}" })
    }

    fun resetWinsock(): ActionResult {
        if (!AdminUtils.isAdmin()) return ActionResult(false, "Administrator privileges are required to reset Winsock.", "Restart Skeptical as administrator first.", needsAdmin = true)
        val res = ProcessRunner.run(listOf("netsh", "winsock", "reset"), 30)
        return if (res.ok) ActionResult(true, "Winsock catalog reset.", "A restart of Windows is required before the reset takes effect.")
        else ActionResult(false, "Winsock reset failed.", res.output.ifBlank { "netsh exit code ${res.exitCode}" })
    }

    fun resetTcpIp(): ActionResult {
        if (!AdminUtils.isAdmin()) return ActionResult(false, "Administrator privileges are required to reset TCP/IP.", "Restart Skeptical as administrator first.", needsAdmin = true)
        val res = ProcessRunner.run(listOf("netsh", "int", "ip", "reset"), 30)
        return if (res.ok) ActionResult(true, "TCP/IP stack reset requested.", "A restart of Windows is required. Static IP/DNS settings may need to be re-entered.")
        else ActionResult(false, "TCP/IP reset failed.", res.output.ifBlank { "netsh exit code ${res.exitCode}" })
    }

    fun clearArpCache(): ActionResult {
        if (!AdminUtils.isAdmin()) return ActionResult(false, "Administrator privileges are required to clear the ARP cache.", "Restart Skeptical as administrator first.", needsAdmin = true)
        val res = ProcessRunner.run(listOf("netsh", "interface", "ip", "delete", "arpcache"), 20)
        return if (res.ok) ActionResult(true, "ARP cache cleared.") else ActionResult(false, "Could not clear the ARP cache.", res.output.ifBlank { "netsh exit code ${res.exitCode}" })
    }
}
