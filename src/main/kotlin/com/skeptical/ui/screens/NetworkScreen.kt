package com.skeptical.ui.screens

import com.skeptical.ui.components.ChipButton
import androidx.compose.foundation.background
import androidx.compose.foundation.layout.Arrangement
import androidx.compose.foundation.layout.Box
import androidx.compose.foundation.layout.Column
import androidx.compose.foundation.layout.PaddingValues
import androidx.compose.foundation.layout.Row
import androidx.compose.foundation.layout.Spacer
import androidx.compose.foundation.layout.fillMaxSize
import androidx.compose.foundation.layout.fillMaxWidth
import androidx.compose.foundation.layout.height
import androidx.compose.foundation.layout.padding
import androidx.compose.foundation.layout.size
import androidx.compose.foundation.layout.width
import androidx.compose.foundation.rememberScrollState
import androidx.compose.foundation.shape.CircleShape
import androidx.compose.foundation.shape.RoundedCornerShape
import androidx.compose.foundation.verticalScroll
import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.CheckCircle
import androidx.compose.material.icons.rounded.Dns
import androidx.compose.material.icons.rounded.Error
import androidx.compose.material.icons.rounded.NetworkCheck
import androidx.compose.material.icons.rounded.OpenInNew
import androidx.compose.material.icons.rounded.PlayArrow
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.material3.Icon
import androidx.compose.material3.Text
import androidx.compose.runtime.Composable
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateListOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.remember
import androidx.compose.runtime.rememberCoroutineScope
import androidx.compose.runtime.setValue
import androidx.compose.ui.Alignment
import androidx.compose.ui.Modifier
import androidx.compose.ui.draw.clip
import androidx.compose.ui.graphics.Color
import androidx.compose.ui.text.font.FontWeight
import androidx.compose.ui.text.input.ImeAction
import androidx.compose.ui.text.style.TextOverflow
import androidx.compose.ui.unit.dp
import androidx.compose.ui.unit.sp
import com.skeptical.models.TweakCategory
import com.skeptical.models.TweakSource
import com.skeptical.services.ActionResult
import com.skeptical.services.ConnectivityCheck
import com.skeptical.services.DnsLookupResult
import com.skeptical.services.PingResult
import com.skeptical.services.SystemActionsService
import com.skeptical.ui.AppPage
import com.skeptical.ui.AppState
import com.skeptical.ui.ToastKind
import com.skeptical.ui.components.Badge
import com.skeptical.ui.components.LineChart
import com.skeptical.ui.components.PageHeader
import com.skeptical.ui.components.SectionTitle
import com.skeptical.ui.components.SkButton
import com.skeptical.ui.components.SkButtonStyle
import com.skeptical.ui.components.SkCard
import com.skeptical.ui.components.SkTextField
import com.skeptical.ui.components.TweakBrowser
import com.skeptical.ui.theme.LocalAccent
import com.skeptical.ui.theme.SkColors
import com.skeptical.util.Format
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext

private val networkCategories = setOf(TweakCategory.NETWORK, TweakCategory.DNS, TweakCategory.TCP_IP)
private val networkSources = setOf(
    TweakSource.DNS, TweakSource.TCP_GLOBAL, TweakSource.TCP_TEMPLATE, TweakSource.IP_INTERFACE,
    TweakSource.NET_ADAPTER, TweakSource.NET_BINDING, TweakSource.FIREWALL, TweakSource.NET_POWER,
)

@Composable
fun NetworkScreen(state: AppState) {
    val accent = LocalAccent.current
    val scope = rememberCoroutineScope()
    val diag = state.container.networkDiagnostics
    val d = state.dashboard
    val adapters = state.catalogSnapshot?.discovery?.adapters ?: emptyList()

    var pingTarget by remember { mutableStateOf("1.1.1.1") }
    var pingResult by remember { mutableStateOf<PingResult?>(null) }
    var pinging by remember { mutableStateOf(false) }
    val latencySamples = remember { mutableStateListOf<Float>() }
    var checks by remember { mutableStateOf<List<ConnectivityCheck>?>(null) }
    var checking by remember { mutableStateOf(false) }
    var dnsHost by remember { mutableStateOf("www.microsoft.com") }
    var dnsResult by remember { mutableStateOf<DnsLookupResult?>(null) }
    var dnsBusy by remember { mutableStateOf(false) }
    var actionBusy by remember { mutableStateOf<String?>(null) }

    fun runAction(label: String, block: suspend () -> ActionResult) {
        if (actionBusy != null) return
        actionBusy = label
        scope.launch {
            val r = try { withContext(Dispatchers.IO) { block() } } catch (t: Throwable) { ActionResult(false, "Action failed", t.message ?: "") }
            actionBusy = null
            state.toast(r.message, r.detail, if (r.ok) ToastKind.SUCCESS else ToastKind.WARNING)
            if (r.ok) state.container.monitor.invalidateNetwork()
        }
    }

    fun confirmAction(title: String, message: String, label: String, block: () -> Unit) {
        state.askConfirm(com.skeptical.ui.ConfirmRequest(title = title, message = message, confirmLabel = label, danger = true, onConfirm = { block() }))
    }

    val networkTweaks = state.filteredTweaks(preset = { it.category in networkCategories || it.source in networkSources })

    var tab by remember { mutableStateOf("Overview") }
    Column(Modifier.fillMaxSize().padding(horizontal = 28.dp, vertical = 22.dp)) {
        PageHeader(
            title = "Network",
            subtitle = "Adapters, DNS, TCP/IP, latency tests and firewall rules on this PC. DNS or TCP changes do not automatically lower ping.",
            actions = {
                SkButton("Network connections", { SystemActionsService.openAdaptersFolder() }, icon = Icons.Rounded.OpenInNew, style = SkButtonStyle.SECONDARY, compact = true)
                SkButton("Flush DNS", {
                    runAction("flush") { diag.flushDns() }
                }, icon = Icons.Rounded.Dns, style = SkButtonStyle.SECONDARY, compact = true, loading = actionBusy == "flush")
            },
        )
        Spacer(Modifier.height(18.dp))

        Row(
            modifier = Modifier.fillMaxWidth(),
            horizontalArrangement = Arrangement.spacedBy(8.dp, Alignment.CenterHorizontally),
            verticalAlignment = Alignment.CenterVertically,
        ) {
            ChipButton("Overview", tab == "Overview", { tab = "Overview" })
            ChipButton("Tweaks", tab == "Tweaks", { tab = "Tweaks" }, count = networkTweaks.size)
        }
        Spacer(Modifier.height(18.dp))

        if (tab == "Overview") {
        Row(Modifier.fillMaxWidth().weight(1f), horizontalArrangement = Arrangement.spacedBy(16.dp)) {
            // Adapters
            SkCard(Modifier.weight(1.1f).fillMaxSize(), padding = PaddingValues(15.dp)) {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    SectionTitle("Active connection", "${d?.network?.adapterName ?: "Detecting…"}")
                    Spacer(Modifier.height(8.dp))
                    if (d != null) {
                        val net = d.network
                        NetRow("Status", net.status.ifBlank { "—" }, if (net.status.equals("up", true)) SkColors.Success else SkColors.TextSecondary)
                        NetRow("IPv4", net.ipv4.ifBlank { "No IPv4 address" })
                        NetRow("Gateway", net.gateway.ifBlank { "—" })
                        NetRow("Link speed", net.linkSpeed.ifBlank { "—" })
                        NetRow("MAC", net.macAddress.ifBlank { "—" })
                        NetRow("Throughput", "↓ ${Format.bytesPerSec(net.receivedBytesPerSec)}  ↑ ${Format.bytesPerSec(net.sentBytesPerSec)}")
                    } else {
                        Text("Collecting adapter data…", color = SkColors.TextMuted, fontSize = 12.sp)
                    }
                    Spacer(Modifier.height(10.dp))
                    Text("Detected adapters (${adapters.size})", color = SkColors.TextSecondary, fontSize = 11.sp, fontWeight = FontWeight.SemiBold)
                    Spacer(Modifier.height(5.dp))
                    adapters.forEach { a ->
                        Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
                            Box(Modifier.size(6.dp).clip(CircleShape).background(if (a.status.equals("Up", true)) SkColors.Success else SkColors.TextMuted))
                            Spacer(Modifier.width(7.dp))
                            Column(Modifier.weight(1f)) {
                                Text(a.name, color = SkColors.TextPrimary, fontSize = 11.5.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis)
                                Text("${a.description.take(48)} • ${a.linkSpeed}", color = SkColors.TextMuted, fontSize = 10.sp, maxLines = 1, overflow = TextOverflow.Ellipsis)
                            }
                            Badge(if (a.status.isBlank()) "Unknown" else a.status, if (a.status.equals("Up", true)) SkColors.Success else SkColors.TextMuted)
                        }
                    }
                }
            }

            // Ping / latency monitoring
            SkCard(Modifier.weight(1f).fillMaxSize(), padding = PaddingValues(15.dp)) {
                Column(Modifier.fillMaxSize()) {
                    SectionTitle("Latency monitoring", "ICMP echo via .NET Ping")
                    Spacer(Modifier.height(8.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(7.dp)) {
                        SkTextField(pingTarget, { pingTarget = it }, Modifier.weight(1f), placeholder = "Host or IP (e.g. 1.1.1.1)", imeAction = ImeAction.Go, onSubmit = {
                            if (!pinging) {
                                pinging = true
                                scope.launch {
                                    val r = withContext(Dispatchers.IO) { diag.ping(pingTarget, 4) }
                                    pingResult = r
                                    r.avgMs?.let { avg -> latencySamples.add(avg.toFloat()); while (latencySamples.size > 40) latencySamples.removeAt(0) }
                                    pinging = false
                                }
                            }
                        })
                        SkButton("Ping", {
                            if (!pinging) {
                                pinging = true
                                scope.launch {
                                    val r = withContext(Dispatchers.IO) { diag.ping(pingTarget, 4) }
                                    pingResult = r
                                    r.avgMs?.let { avg -> latencySamples.add(avg.toFloat()); while (latencySamples.size > 40) latencySamples.removeAt(0) }
                                    pinging = false
                                }
                            }
                        }, icon = Icons.Rounded.PlayArrow, compact = true, loading = pinging)
                    }
                    Spacer(Modifier.height(8.dp))
                    val pr = pingResult
                    if (pr != null) {
                        if (pr.error != null && pr.received == 0) {
                            Text(pr.error, color = SkColors.Warning, fontSize = 11.5.sp, lineHeight = 16.sp)
                        } else {
                            Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                                Badge("avg ${Format.num1(pr.avgMs)} ms", accent)
                                Badge("min ${Format.num1(pr.minMs)}", SkColors.TextSecondary)
                                Badge("max ${Format.num1(pr.maxMs)}", SkColors.TextSecondary)
                                Badge("loss ${Format.num1(pr.lossPercent)}%", if (pr.lossPercent > 0) SkColors.Warning else SkColors.Success)
                            }
                        }
                        Spacer(Modifier.height(6.dp))
                    }
                    if (latencySamples.size >= 2) {
                        LineChart(latencySamples.toList(), Modifier.fillMaxWidth().weight(1f), color = accent, showGrid = true)
                    } else {
                        Box(Modifier.fillMaxWidth().weight(1f).clip(RoundedCornerShape(8.dp)).background(SkColors.SurfaceHigh.copy(alpha = 0.6f)), contentAlignment = Alignment.Center) {
                            Text("Run a ping to plot average latency over time", color = SkColors.TextMuted, fontSize = 11.sp)
                        }
                    }
                    Spacer(Modifier.height(5.dp))
                    Text("Latency depends on your route, Wi-Fi/Ethernet quality and the remote server. Skeptical only measures it and does not promise lower ping.", color = SkColors.TextMuted, fontSize = 10.sp, lineHeight = 14.sp)
                }
            }

            // Diagnostics, DNS lookup & resets
            SkCard(Modifier.weight(1f).fillMaxSize(), padding = PaddingValues(15.dp)) {
                Column(Modifier.fillMaxSize().verticalScroll(rememberScrollState())) {
                    SectionTitle("Diagnostics & reset", trailing = {
                        SkButton("Test", {
                            if (!checking) {
                                checking = true
                                scope.launch {
                                    checks = withContext(Dispatchers.IO) { diag.connectivitySuite() }
                                    checking = false
                                }
                            }
                        }, icon = Icons.Rounded.NetworkCheck, compact = true, style = SkButtonStyle.SECONDARY, loading = checking)
                    })
                    Spacer(Modifier.height(7.dp))
                    val cs = checks
                    if (cs == null) {
                        Text("Run connectivity tests: DNS resolution and TCP reachability to 1.1.1.1:443 and 8.8.8.8:53.", color = SkColors.TextMuted, fontSize = 11.sp, lineHeight = 16.sp)
                    } else {
                        cs.forEach { c ->
                            Row(Modifier.fillMaxWidth().padding(vertical = 2.5.dp), verticalAlignment = Alignment.Top) {
                                Icon(if (c.ok) Icons.Rounded.CheckCircle else Icons.Rounded.Error, null, tint = if (c.ok) SkColors.Success else SkColors.Danger, modifier = Modifier.padding(top = 1.dp).size(13.dp))
                                Spacer(Modifier.width(6.dp))
                                Column(Modifier.weight(1f)) {
                                    Text(c.name, color = SkColors.TextPrimary, fontSize = 11.sp, fontWeight = FontWeight.Medium, maxLines = 1)
                                    Text(c.detail, color = SkColors.TextMuted, fontSize = 10.sp, lineHeight = 14.sp)
                                }
                            }
                        }
                    }
                    Spacer(Modifier.height(9.dp))
                    Row(verticalAlignment = Alignment.CenterVertically, horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        SkTextField(dnsHost, { dnsHost = it }, Modifier.weight(1f), placeholder = "Host to resolve", imeAction = ImeAction.Go, onSubmit = {
                            if (!dnsBusy) {
                                dnsBusy = true
                                scope.launch { dnsResult = withContext(Dispatchers.IO) { diag.resolveDns(dnsHost) }; dnsBusy = false }
                            }
                        })
                        SkButton("Lookup", {
                            if (!dnsBusy) {
                                dnsBusy = true
                                scope.launch { dnsResult = withContext(Dispatchers.IO) { diag.resolveDns(dnsHost) }; dnsBusy = false }
                            }
                        }, compact = true, loading = dnsBusy)
                    }
                    dnsResult?.let { r ->
                        Spacer(Modifier.height(5.dp))
                        Text(
                            if (r.error != null) "${r.host}: ${r.error} (${r.elapsedMs} ms)" else "${r.host} → ${r.addresses.take(3).joinToString(", ")} (${r.elapsedMs} ms)",
                            color = if (r.error != null) SkColors.Warning else SkColors.TextSecondary, fontSize = 10.5.sp, lineHeight = 14.sp,
                        )
                    }
                    Spacer(Modifier.height(9.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        SkButton("Flush DNS", { runAction("flush") { diag.flushDns() } }, compact = true, style = SkButtonStyle.SECONDARY, loading = actionBusy == "flush")
                        SkButton("Renew info", { state.container.monitor.invalidateNetwork() }, compact = true, style = SkButtonStyle.GHOST)
                    }
                    Spacer(Modifier.height(7.dp))
                    Row(horizontalArrangement = Arrangement.spacedBy(6.dp)) {
                        SkButton("Reset Winsock", {
                            confirmAction("Reset Winsock catalog?", "This runs 'netsh winsock reset'. Network programs may need a Windows restart afterwards. Only do this to repair a broken network stack.", "Reset Winsock") {
                                runAction("winsock") { diag.resetWinsock() }
                            }
                        }, compact = true, style = SkButtonStyle.DANGER, loading = actionBusy == "winsock")
                        SkButton("Reset TCP/IP", {
                            confirmAction("Reset TCP/IP stack?", "This runs 'netsh int ip reset' and requires a restart. Static IP or DNS configuration may need to be entered again.", "Reset TCP/IP") {
                                runAction("tcpip") { diag.resetTcpIp() }
                            }
                        }, compact = true, style = SkButtonStyle.DANGER, loading = actionBusy == "tcpip")
                        SkButton("Clear ARP", {
                            confirmAction("Clear ARP cache?", "This runs 'netsh interface ip delete arpcache'. It is safe and only removes cached local MAC addresses.", "Clear ARP") {
                                runAction("arp") { diag.clearArpCache() }
                            }
                        }, compact = true, style = SkButtonStyle.SECONDARY, loading = actionBusy == "arp")
                    }
                }
            }
        }
        Spacer(Modifier.height(14.dp))

        } else {
        TweakBrowser(
            state = state,
            tweaks = networkTweaks,
            modifier = Modifier.fillMaxWidth().weight(1f),
            topContent = {
                SectionTitle("Network tweaks on this PC", "${networkTweaks.size} DNS, TCP/IP, adapter, binding, firewall and power settings matched")
            },
            emptyTitle = "No network tweaks match",
            emptyMessage = "Clear the search or filters to see DNS providers, adapter properties, TCP/IP settings, bindings and firewall rules detected on this PC.",
        )
        }
    }
}

@Composable
private fun NetRow(label: String, value: String, valueColor: Color = SkColors.TextPrimary) {
    Row(Modifier.fillMaxWidth().padding(vertical = 3.dp), verticalAlignment = Alignment.CenterVertically) {
        Text(label, color = SkColors.TextMuted, fontSize = 11.sp, modifier = Modifier.width(82.dp))
        Text(value, color = valueColor, fontSize = 11.5.sp, fontWeight = FontWeight.Medium, maxLines = 1, overflow = TextOverflow.Ellipsis, modifier = Modifier.weight(1f))
    }
}
