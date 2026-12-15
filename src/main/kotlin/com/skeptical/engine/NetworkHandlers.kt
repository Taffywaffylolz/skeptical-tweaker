package com.skeptical.engine

import com.skeptical.models.DnsSpec
import com.skeptical.models.FirewallSpec
import com.skeptical.models.IpInterfaceSpec
import com.skeptical.models.NetAdapterPropSpec
import com.skeptical.models.NetBindingSpec
import com.skeptical.models.NetPowerSpec
import com.skeptical.models.TcpGlobalSpec
import com.skeptical.models.TcpTemplateSpec
import com.skeptical.models.Tweak
import com.skeptical.models.TweakStatus
import com.skeptical.util.AppJson
import com.skeptical.util.ProcessRunner
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.jsonPrimitive

private fun normBool(value: String): Boolean? = when (value.trim().lowercase()) {
    "true", "enabled", "yes", "1" -> true
    "false", "disabled", "no", "0" -> false
    else -> null
}

private fun boolLabel(value: Boolean) = if (value) "Enabled" else "Disabled"

/** Netsh global TCP parameter. */
object TcpGlobalHandler : SpecHandler {
    private fun show(spec: TcpGlobalSpec): Pair<String?, String> {
        val res = ProcessRunner.run(listOf("netsh", "int", "tcp", "show", "global"), 25)
        if (!res.ok) return null to "netsh failed: ${firstErrorLine(res.output)}"
        val target = spec.displaySetting.lowercase()
        val line = res.output.lines().firstOrNull { it.substringBefore(':').trim().lowercase() == target }
            ?: return null to "Setting '${spec.displaySetting}' is not listed by this Windows version."
        return line.substringAfter(':').trim() to ""
    }

    private fun norm(value: String) = value.trim().lowercase()

    private fun set(spec: TcpGlobalSpec, value: String): CmdResultSimple {
        val res = ProcessRunner.run(listOf("netsh", "int", "tcp", "set", "global", "${spec.setting}=$value"), 25)
        if (!res.ok) return CmdResultSimple(false, res.output.ifBlank { "netsh exited with code ${res.exitCode}" })
        return CmdResultSimple(true, res.output)
    }

    private data class CmdResultSimple(val ok: Boolean, val message: String)

    override suspend fun verify(tweak: Tweak, admin: Boolean): RuntimeCheck {
        val spec = tweak.spec as TcpGlobalSpec
        val (raw, err) = show(spec)
        if (raw == null) return RuntimeCheck(TweakStatus.UNAVAILABLE, err, "Unavailable")
        return if (norm(raw) == norm(spec.displayValue)) {
            RuntimeCheck(TweakStatus.APPLIED, "Current value: ${raw.trim()}.", raw.trim())
        } else {
            RuntimeCheck(TweakStatus.NOT_APPLIED, "Current value: ${raw.trim()}. Target: ${spec.displayValue}.", raw.trim())
        }
    }

    override suspend fun apply(tweak: Tweak, admin: Boolean): ApplyOutcome {
        val spec = tweak.spec as TcpGlobalSpec
        val (raw, err) = show(spec)
        if (raw == null) return ApplyOutcome(OpResult(false, "The TCP setting '${spec.displaySetting}' is not available on this Windows version.", err, unavailable = true))
        val payload = BackupPayload(text = raw.trim(), note = "netsh int tcp global ${spec.setting}")
        val res = set(spec, spec.value)
        if (!res.ok) return ApplyOutcome(OpResult(false, "netsh did not accept the new TCP setting.", firstErrorLine(res.message)), payload)
        val (after, aerr) = show(spec)
        if (after == null) return ApplyOutcome(OpResult(false, "Could not verify the TCP setting after applying it.", aerr), payload)
        return if (norm(after) == norm(spec.displayValue)) {
            ApplyOutcome(OpResult(true, "TCP setting set to ${after.trim()} and verified."), payload, after.trim())
        } else {
            ApplyOutcome(OpResult(false, "The TCP setting did not change to the requested value.", "Requested ${spec.displayValue}, found ${after.trim()}."), payload)
        }
    }

    override suspend fun revert(tweak: Tweak, backup: BackupPayload, admin: Boolean): OpResult {
        val spec = tweak.spec as TcpGlobalSpec
        val old = backup.text.trim()
        if (old.isEmpty()) return OpResult(false, "The TCP setting backup is empty.")
        val res = set(spec, old)
        if (!res.ok) return OpResult(false, "Could not restore the TCP setting.", firstErrorLine(res.message))
        val (after, err) = show(spec)
        if (after == null) return OpResult(false, "Could not verify the TCP setting after restoring it.", err)
        return if (norm(after) == norm(old)) OpResult(true, "TCP setting restored to ${after.trim()}.")
        else OpResult(false, "The TCP setting did not return to its previous value.", "Expected $old, found ${after.trim()}.")
    }
}

/** Per-template TCP settings managed with Set-NetTCPSetting / Get-NetTCPSetting. */
object TcpTemplateHandler : SpecHandler {
    private fun current(template: String, property: String): Pair<String?, String> {
        val ps = runPs("Write-Output ((Get-NetTCPSetting -SettingName ${q(template)} -ErrorAction Stop | Select-Object -ExpandProperty ${q(property)}).ToString())", 25)
        if (!ps.ok) return null to firstErrorLine(ps.error)
        val out = ps.output.lines().lastOrNull { it.isNotBlank() }?.trim()
        return (out ?: "") to ""
    }

    private fun valueArg(value: String): String = if (value.trim().toLongOrNull() != null) value.trim() else q(value.trim())

    private fun set(template: String, property: String, value: String): PsResult =
        runPs("Set-NetTCPSetting -SettingName ${q(template)} -${property} ${valueArg(value)} -ErrorAction Stop | Out-Null; Write-Output 'OK'", 30)

    override suspend fun verify(tweak: Tweak, admin: Boolean): RuntimeCheck {
        val spec = tweak.spec as TcpTemplateSpec
        val (cur, err) = current(spec.templateName, spec.property)
        if (cur == null) return RuntimeCheck(TweakStatus.UNAVAILABLE, "TCP template '${spec.templateName}' or property '${spec.property}' is not available on this PC ($err).", "Unavailable")
        return if (cur.equals(spec.value, true)) RuntimeCheck(TweakStatus.APPLIED, "Current value: $cur.", cur)
        else RuntimeCheck(TweakStatus.NOT_APPLIED, "Current value: $cur. Target: ${spec.value}.", cur)
    }

    override suspend fun apply(tweak: Tweak, admin: Boolean): ApplyOutcome {
        val spec = tweak.spec as TcpTemplateSpec
        val (old, err) = current(spec.templateName, spec.property)
        if (old == null) return ApplyOutcome(OpResult(false, "TCP template '${spec.templateName}' is not available on this PC.", err, unavailable = true))
        val payload = BackupPayload(text = old, note = "tcp template ${spec.templateName}.${spec.property}")
        val res = set(spec.templateName, spec.property, spec.value)
        if (!res.ok) return ApplyOutcome(OpResult(false, "Could not update TCP template ${spec.templateName}.", firstErrorLine(res.error)), payload)
        val (after, aerr) = current(spec.templateName, spec.property)
        if (after == null) return ApplyOutcome(OpResult(false, "Could not verify TCP template ${spec.templateName}.", aerr), payload)
        return if (after.equals(spec.value, true)) ApplyOutcome(OpResult(true, "TCP template ${spec.templateName}: ${spec.property} = $after (verified)."), payload, after)
        else ApplyOutcome(OpResult(false, "The TCP template property did not change.", "Requested ${spec.value}, found $after."), payload)
    }

    override suspend fun revert(tweak: Tweak, backup: BackupPayload, admin: Boolean): OpResult {
        val spec = tweak.spec as TcpTemplateSpec
        val old = backup.text.trim()
        if (old.isEmpty()) return OpResult(false, "The TCP template backup is empty.")
        val res = set(spec.templateName, spec.property, old)
        if (!res.ok) return OpResult(false, "Could not restore TCP template ${spec.templateName}.", firstErrorLine(res.error))
        val (after, err) = current(spec.templateName, spec.property)
        if (after == null) return OpResult(false, "Could not verify TCP template ${spec.templateName}.", err)
        return if (after.equals(old, true)) OpResult(true, "TCP template property restored to $after.")
        else OpResult(false, "The TCP template property did not return to its previous value.", "Expected $old, found $after.")
    }
}

/** Advanced properties of a specific network adapter. */
object NetAdapterPropHandler : SpecHandler {
    private data class PropState(val display: String, val reg: String)

    private fun query(adapter: String, keyword: String): Pair<PropState?, String> {
        val ps = runPs(
            "\$p = Get-NetAdapterAdvancedProperty -Name ${q(adapter)} -RegistryKeyword ${q(keyword)} -ErrorAction Stop | Select-Object -First 1; " +
                "if (-not \$p) { throw 'Property not found' }; " +
                "Write-Output (@{d=[string]\$p.DisplayValue; r=[string]\$p.RegistryValue} | ConvertTo-Json -Compress)",
            30,
        )
        if (!ps.ok) return null to firstErrorLine(ps.error)
        return try {
            val obj = AppJson.parseToJsonElement(ps.output.lines().last { it.trim().startsWith("{") }).let { it as JsonObject }
            val d = obj["d"]?.let { if (it is JsonNull) "" else it.jsonPrimitive.content } ?: ""
            val r = obj["r"]?.let { if (it is JsonNull) "" else it.jsonPrimitive.content } ?: ""
            PropState(d, r) to ""
        } catch (t: Throwable) {
            null to "Could not read the adapter property output."
        }
    }

    private fun matches(state: PropState, display: String, reg: String): Boolean =
        state.display.trim().equals(display.trim(), true) || (reg.isNotBlank() && state.reg.trim().equals(reg.trim(), true))

    private fun applyValue(adapter: String, keyword: String, display: String, reg: String): PsResult {
        val body =
            "try { Set-NetAdapterAdvancedProperty -Name ${q(adapter)} -RegistryKeyword ${q(keyword)} -RegistryValue ${q(reg)} -NoRestart -ErrorAction Stop } " +
                "catch { Set-NetAdapterAdvancedProperty -Name ${q(adapter)} -RegistryKeyword ${q(keyword)} -DisplayValue ${q(display)} -NoRestart -ErrorAction Stop }; Write-Output 'OK'"
        return runPs(body, 40)
    }

    override suspend fun verify(tweak: Tweak, admin: Boolean): RuntimeCheck {
        val spec = tweak.spec as NetAdapterPropSpec
        val (state, err) = query(spec.adapterName, spec.keyword)
        if (state == null) return RuntimeCheck(TweakStatus.UNAVAILABLE, "Adapter '${spec.adapterName}' or property '${spec.displayName}' is not available on this PC ($err).", "Unavailable")
        val cur = "${state.display} (raw ${state.reg})"
        return if (matches(state, spec.targetDisplayValue, spec.targetRegistryValue)) {
            RuntimeCheck(TweakStatus.APPLIED, "Current value: ${state.display}.", cur)
        } else RuntimeCheck(TweakStatus.NOT_APPLIED, "Current value: ${state.display}. Target: ${spec.targetDisplayValue}.", cur)
    }

    override suspend fun apply(tweak: Tweak, admin: Boolean): ApplyOutcome {
        val spec = tweak.spec as NetAdapterPropSpec
        val (old, err) = query(spec.adapterName, spec.keyword)
        if (old == null) return ApplyOutcome(OpResult(false, "The adapter property is not available on this PC.", err, unavailable = true))
        val payload = BackupPayload(text = old.display + "\u0002" + old.reg, note = "adapter ${spec.adapterName} ${spec.keyword}")
        val res = applyValue(spec.adapterName, spec.keyword, spec.targetDisplayValue, spec.targetRegistryValue)
        if (!res.ok) return ApplyOutcome(OpResult(false, "The adapter driver rejected the new value for '${spec.displayName}'.", firstErrorLine(res.error)), payload)
        val (after, aerr) = query(spec.adapterName, spec.keyword)
        if (after == null) return ApplyOutcome(OpResult(false, "Could not verify the adapter property after applying it.", aerr), payload)
        return if (matches(after, spec.targetDisplayValue, spec.targetRegistryValue)) {
            ApplyOutcome(OpResult(true, "'${spec.displayName}' set to ${after.display} and verified."), payload, after.display)
        } else {
            ApplyOutcome(OpResult(false, "The adapter property did not keep the requested value.", "Requested ${spec.targetDisplayValue}, found ${after.display}."), payload)
        }
    }

    override suspend fun revert(tweak: Tweak, backup: BackupPayload, admin: Boolean): OpResult {
        val spec = tweak.spec as NetAdapterPropSpec
        val parts = backup.text.split('\u0002')
        val oldDisplay = parts.getOrNull(0).orEmpty()
        val oldReg = parts.getOrNull(1).orEmpty()
        if (oldDisplay.isBlank() && oldReg.isBlank()) return OpResult(false, "The adapter property backup is invalid.")
        val res = applyValue(spec.adapterName, spec.keyword, oldDisplay, oldReg.ifBlank { oldDisplay })
        if (!res.ok) return OpResult(false, "Could not restore the previous adapter property value.", firstErrorLine(res.error))
        val (after, err) = query(spec.adapterName, spec.keyword)
        if (after == null) return OpResult(false, "Could not verify the adapter property after restoring it.", err)
        return if (matches(after, oldDisplay, oldReg)) OpResult(true, "Adapter property restored to ${after.display}.")
        else OpResult(false, "The adapter property did not return to its previous value.", "Expected $oldDisplay, found ${after.display}.")
    }
}

/** IPv4 DNS server addresses for one adapter. */
object DnsHandler : SpecHandler {
    private fun servers(index: Int): Pair<List<String>?, String> {
        val ps = runPs(
            "\$r = Get-DnsClientServerAddress -InterfaceIndex $index -AddressFamily IPv4 -ErrorAction Stop; " +
                "Write-Output (@(\$r.ServerAddresses) -join ',')",
            30,
        )
        if (!ps.ok) return null to firstErrorLine(ps.error)
        val line = ps.output.lines().lastOrNull { it.isNotBlank() && !it.contains("SKERR") }?.trim().orEmpty()
        val list = if (line.isBlank()) emptyList() else line.split(',').map { it.trim() }.filter { it.isNotEmpty() }
        return list to ""
    }

    private fun setServers(index: Int, servers: List<String>): PsResult {
        val body = if (servers.isEmpty()) {
            "Set-DnsClientServerAddress -InterfaceIndex $index -ResetServerAddresses -ErrorAction Stop; Write-Output 'OK'"
        } else {
            val arr = servers.joinToString(",") { q(it) }
            "Set-DnsClientServerAddress -InterfaceIndex $index -ServerAddresses @($arr) -ErrorAction Stop; Write-Output 'OK'"
        }
        return runPs(body, 30)
    }

    override suspend fun verify(tweak: Tweak, admin: Boolean): RuntimeCheck {
        val spec = tweak.spec as DnsSpec
        val (cur, err) = servers(spec.interfaceIndex)
        if (cur == null) return RuntimeCheck(TweakStatus.UNAVAILABLE, "Adapter '${spec.adapterName}' is not available ($err).", "Unavailable")
        val curLabel = if (cur.isEmpty()) "Automatic (DHCP)" else cur.joinToString(", ")
        return if (cur.toSet() == spec.serversV4.toSet()) {
            RuntimeCheck(TweakStatus.APPLIED, "DNS servers: $curLabel.", curLabel)
        } else RuntimeCheck(TweakStatus.NOT_APPLIED, "Current DNS servers: $curLabel.", curLabel)
    }

    override suspend fun apply(tweak: Tweak, admin: Boolean): ApplyOutcome {
        val spec = tweak.spec as DnsSpec
        val (old, err) = servers(spec.interfaceIndex)
        if (old == null) return ApplyOutcome(OpResult(false, "Adapter '${spec.adapterName}' is not available.", err, unavailable = true))
        val payload = BackupPayload(text = old.joinToString(","), note = "dns ${spec.adapterName} ${spec.providerName}")
        val res = setServers(spec.interfaceIndex, spec.serversV4)
        if (!res.ok) return ApplyOutcome(OpResult(false, "Could not set DNS servers on ${spec.adapterName}.", firstErrorLine(res.error)), payload)
        val (after, aerr) = servers(spec.interfaceIndex)
        if (after == null) return ApplyOutcome(OpResult(false, "Could not verify DNS settings on ${spec.adapterName}.", aerr), payload)
        return if (after.toSet() == spec.serversV4.toSet()) {
            ApplyOutcome(OpResult(true, "DNS servers set to ${after.joinToString(", ")} and verified."), payload, after.joinToString(", "))
        } else {
            ApplyOutcome(OpResult(false, "Windows did not keep the requested DNS servers.", "Requested ${spec.serversV4.joinToString(", ")}, found ${after.joinToString(", ").ifBlank { "automatic" }}."), payload)
        }
    }

    override suspend fun revert(tweak: Tweak, backup: BackupPayload, admin: Boolean): OpResult {
        val spec = tweak.spec as DnsSpec
        val old = backup.text.split(',').map { it.trim() }.filter { it.isNotEmpty() }
        val res = setServers(spec.interfaceIndex, old)
        if (!res.ok) return OpResult(false, "Could not restore DNS servers on ${spec.adapterName}.", firstErrorLine(res.error))
        val (after, err) = servers(spec.interfaceIndex)
        if (after == null) return OpResult(false, "Could not verify DNS settings after restoring them.", err)
        return if (after.toSet() == old.toSet()) {
            OpResult(true, "DNS configuration restored to ${if (old.isEmpty()) "automatic" else old.joinToString(", ")}.")
        } else {
            OpResult(false, "DNS servers did not return to their previous values.", "Expected ${if (old.isEmpty()) "automatic" else old.joinToString(", ")}, found ${after.joinToString(", ").ifBlank { "automatic" }}.")
        }
    }
}

/** Per-interface IP properties (router discovery, managed address configuration, interface metric). */
object IpInterfaceHandler : SpecHandler {
    private fun familyName(family: Int) = if (family == 23) "IPv6" else "IPv4"

    private data class IpState(val value: String, val autoMetric: String? = null)

    private fun query(spec: IpInterfaceSpec): Pair<IpState?, String> {
        val fam = familyName(spec.addressFamily)
        val extra = if (spec.property == "InterfaceMetric") "; Write-Output ('AUTO=' + [string]\$i.AutomaticMetric)" else ""
        val ps = runPs(
            "\$i = Get-NetIPInterface -InterfaceIndex ${spec.interfaceIndex} -AddressFamily $fam -ErrorAction Stop; " +
                "Write-Output ('VAL=' + [string]\$i.${spec.property})$extra",
            25,
        )
        if (!ps.ok) return null to firstErrorLine(ps.error)
        val lines = ps.output.lines().map { it.trim() }
        val valLine = lines.firstOrNull { it.startsWith("VAL=") }?.removePrefix("VAL=") ?: return null to "Empty interface query output."
        val auto = lines.firstOrNull { it.startsWith("AUTO=") }?.removePrefix("AUTO=")
        return IpState(valLine, auto) to ""
    }

    private fun equalsTarget(raw: String, target: String): Boolean {
        raw.trim().toLongOrNull()?.let { a -> target.trim().toLongOrNull()?.let { b -> return a == b } }
        val a = normBool(raw)
        val b = normBool(target)
        if (a != null && b != null) return a == b
        return raw.trim().equals(target.trim(), true)
    }

    private fun setValue(spec: IpInterfaceSpec, value: String, autoMetric: String? = null): PsResult {
        val fam = familyName(spec.addressFamily)
        val arg = if (spec.property == "InterfaceMetric") value.trim() else if (normBool(value) != null) boolLabel(normBool(value)!!) else value.trim()
        val metricExtra = if (spec.property == "InterfaceMetric" && autoMetric == null) " -AutomaticMetric Disabled" else ""
        val body = if (spec.property == "InterfaceMetric" && autoMetric != null) {
            "Set-NetIPInterface -InterfaceIndex ${spec.interfaceIndex} -AddressFamily $fam -AutomaticMetric $autoMetric -ErrorAction Stop; Write-Output 'OK'"
        } else {
            "Set-NetIPInterface -InterfaceIndex ${spec.interfaceIndex} -AddressFamily $fam -${spec.property} $arg$metricExtra -ErrorAction Stop; Write-Output 'OK'"
        }
        return runPs(body, 25)
    }

    override suspend fun verify(tweak: Tweak, admin: Boolean): RuntimeCheck {
        val spec = tweak.spec as IpInterfaceSpec
        val (state, err) = query(spec)
        if (state == null) return RuntimeCheck(TweakStatus.UNAVAILABLE, "Interface '${spec.interfaceAlias}' (${familyName(spec.addressFamily)}) is not available ($err).", "Unavailable")
        val cur = state.value.trim()
        return if (equalsTarget(cur, spec.value)) RuntimeCheck(TweakStatus.APPLIED, "Current value: $cur.", cur)
        else RuntimeCheck(TweakStatus.NOT_APPLIED, "Current value: $cur. Target: $spec.displayValue.", cur)
    }

    override suspend fun apply(tweak: Tweak, admin: Boolean): ApplyOutcome {
        val spec = tweak.spec as IpInterfaceSpec
        val (old, err) = query(spec)
        if (old == null) return ApplyOutcome(OpResult(false, "Interface '${spec.interfaceAlias}' is not available.", err, unavailable = true))
        val backupText = if (spec.property == "InterfaceMetric") "${old.value.trim()};${old.autoMetric ?: "Enabled"}" else old.value.trim()
        val payload = BackupPayload(text = backupText, note = "ip interface ${spec.interfaceAlias} ${spec.property}")
        val res = setValue(spec, spec.value)
        if (!res.ok) return ApplyOutcome(OpResult(false, "Could not change $spec.property on ${spec.interfaceAlias}.", firstErrorLine(res.error)), payload)
        val (after, aerr) = query(spec)
        if (after == null) return ApplyOutcome(OpResult(false, "Could not verify $spec.property on ${spec.interfaceAlias}.", aerr), payload)
        val metricOk = spec.property != "InterfaceMetric" || after.autoMetric.equals("Disabled", true)
        return if (equalsTarget(after.value, spec.value) && metricOk) {
            ApplyOutcome(OpResult(true, "$spec.property set to ${after.value.trim()} on ${spec.interfaceAlias} and verified."), payload, after.value.trim())
        } else {
            ApplyOutcome(OpResult(false, "Windows did not keep the requested interface setting.", "Requested ${spec.displayValue}, found ${after.value.trim()}."), payload)
        }
    }

    override suspend fun revert(tweak: Tweak, backup: BackupPayload, admin: Boolean): OpResult {
        val spec = tweak.spec as IpInterfaceSpec
        if (spec.property == "InterfaceMetric") {
            val parts = backup.text.split(';')
            val oldMetric = parts.getOrNull(0)?.trim().orEmpty()
            val oldAuto = parts.getOrNull(1)?.trim().orEmpty().ifBlank { "Enabled" }
            val res = if (oldAuto.equals("Enabled", true)) setValue(spec, oldMetric, autoMetric = "Enabled") else setValue(spec, oldMetric)
            if (!res.ok) return OpResult(false, "Could not restore the interface metric.", firstErrorLine(res.error))
            val (after, err) = query(spec)
            if (after == null) return OpResult(false, "Could not verify the interface metric after restoring it.", err)
            return if (oldAuto.equals("Enabled", true)) {
                if (after.autoMetric.equals("Enabled", true)) OpResult(true, "Automatic interface metric restored.")
                else OpResult(false, "Automatic interface metric was not restored.", "AutomaticMetric is ${after.autoMetric ?: "unknown"}.")
            } else if (equalsTarget(after.value, oldMetric)) OpResult(true, "Interface metric restored to ${after.value.trim()}.")
            else OpResult(false, "Interface metric was not restored.", "Expected $oldMetric, found ${after.value.trim()}.")
        }
        val old = backup.text.trim()
        if (old.isEmpty()) return OpResult(false, "The interface backup is empty.")
        val res = setValue(spec, old)
        if (!res.ok) return OpResult(false, "Could not restore $spec.property on ${spec.interfaceAlias}.", firstErrorLine(res.error))
        val (after, err) = query(spec)
        if (after == null) return OpResult(false, "Could not verify $spec.property after restoring it.", err)
        return if (equalsTarget(after.value, old)) OpResult(true, "$spec.property restored to ${after.value.trim()}.")
        else OpResult(false, "$spec.property did not return to its previous value.", "Expected $old, found ${after.value.trim()}.")
    }
}

/** Enable or disable a protocol binding on one adapter. */
object NetBindingHandler : SpecHandler {
    private fun current(adapter: String, componentId: String): Pair<Boolean?, String> {
        val ps = runPs(
            "\$b = Get-NetAdapterBinding -Name ${q(adapter)} -ComponentID ${q(componentId)} -ErrorAction Stop; Write-Output ([string]\$b.Enabled)",
            25,
        )
        if (!ps.ok) return null to firstErrorLine(ps.error)
        val line = ps.output.lines().lastOrNull { it.isNotBlank() }?.trim().orEmpty()
        return normBool(line) to ""
    }

    private fun set(adapter: String, componentId: String, enabled: Boolean): PsResult {
        val cmd = if (enabled) "Enable-NetAdapterBinding" else "Disable-NetAdapterBinding"
        return runPs("$cmd -Name ${q(adapter)} -ComponentID ${q(componentId)} -ErrorAction Stop | Out-Null; Write-Output 'OK'", 30)
    }

    override suspend fun verify(tweak: Tweak, admin: Boolean): RuntimeCheck {
        val spec = tweak.spec as NetBindingSpec
        val (cur, err) = current(spec.adapterName, spec.componentId)
        if (cur == null) return RuntimeCheck(TweakStatus.UNAVAILABLE, "Binding '${spec.displayName}' on '${spec.adapterName}' is not available ($err).", "Unavailable")
        return if (cur == spec.targetEnabled) RuntimeCheck(TweakStatus.APPLIED, "Binding is ${if (cur) "enabled" else "disabled"}.", boolLabel(cur))
        else RuntimeCheck(TweakStatus.NOT_APPLIED, "Binding is ${if (cur) "enabled" else "disabled"}.", boolLabel(cur))
    }

    override suspend fun apply(tweak: Tweak, admin: Boolean): ApplyOutcome {
        val spec = tweak.spec as NetBindingSpec
        val (old, err) = current(spec.adapterName, spec.componentId)
        if (old == null) return ApplyOutcome(OpResult(false, "The protocol binding is not available on this PC.", err, unavailable = true))
        val payload = BackupPayload(text = if (old) "1" else "0", note = "binding ${spec.adapterName} ${spec.componentId}")
        val res = set(spec.adapterName, spec.componentId, spec.targetEnabled)
        if (!res.ok) return ApplyOutcome(OpResult(false, "Could not change the binding on ${spec.adapterName}.", firstErrorLine(res.error)), payload)
        val (after, aerr) = current(spec.adapterName, spec.componentId)
        if (after == null) return ApplyOutcome(OpResult(false, "Could not verify the binding after changing it.", aerr), payload)
        return if (after == spec.targetEnabled) {
            ApplyOutcome(OpResult(true, "Binding ${spec.displayName} is now ${if (after) "enabled" else "disabled"} on ${spec.adapterName}."), payload, boolLabel(after))
        } else ApplyOutcome(OpResult(false, "Windows did not keep the requested binding state."), payload)
    }

    override suspend fun revert(tweak: Tweak, backup: BackupPayload, admin: Boolean): OpResult {
        val spec = tweak.spec as NetBindingSpec
        if (backup.text.isBlank()) return OpResult(false, "The binding backup is invalid.")
        val old = backup.text.trim() == "1"
        val res = set(spec.adapterName, spec.componentId, old)
        if (!res.ok) return OpResult(false, "Could not restore the binding state.", firstErrorLine(res.error))
        val (after, err) = current(spec.adapterName, spec.componentId)
        if (after == null) return OpResult(false, "Could not verify the binding after restoring it.", err)
        return if (after == old) OpResult(true, "Binding restored to ${boolLabel(old)}.")
        else OpResult(false, "The binding did not return to its previous state.")
    }
}

/** Enables or disables one Windows Firewall rule. */
object FirewallHandler : SpecHandler {
    private fun current(ruleName: String): Pair<String?, String> {
        val ps = runPs(
            "\$r = Get-NetFirewallRule -Name ${q(ruleName)} -ErrorAction Stop; Write-Output ([string]\$r.Enabled)",
            25,
        )
        if (!ps.ok) return null to firstErrorLine(ps.error)
        return ps.output.lines().lastOrNull { it.isNotBlank() }?.trim().orEmpty() to ""
    }

    private fun enabledValue(raw: String): Boolean = when (raw.trim().lowercase()) {
        "true", "1" -> true
        "false", "0" -> false
        else -> true // "NotConfigured" means the rule is not enabled
    }

    private fun set(ruleName: String, enabled: Boolean): PsResult =
        runPs("Set-NetFirewallRule -Name ${q(ruleName)} -Enabled ${if (enabled) "True" else "False"} -ErrorAction Stop; Write-Output 'OK'", 30)

    override suspend fun verify(tweak: Tweak, admin: Boolean): RuntimeCheck {
        val spec = tweak.spec as FirewallSpec
        val (cur, err) = current(spec.ruleName)
        if (cur == null) return RuntimeCheck(TweakStatus.UNAVAILABLE, "Firewall rule '${spec.displayName}' is no longer present ($err).", "Unavailable")
        val enabled = enabledValue(cur)
        return if (!enabled) RuntimeCheck(TweakStatus.APPLIED, "Rule is disabled.", "Disabled")
        else RuntimeCheck(TweakStatus.NOT_APPLIED, "Rule is enabled.", "Enabled")
    }

    override suspend fun apply(tweak: Tweak, admin: Boolean): ApplyOutcome {
        val spec = tweak.spec as FirewallSpec
        val (old, err) = current(spec.ruleName)
        if (old == null) return ApplyOutcome(OpResult(false, "Firewall rule '${spec.displayName}' is not present on this PC.", err, unavailable = true))
        val payload = BackupPayload(text = if (enabledValue(old)) "1" else "0", note = "firewall rule ${spec.ruleName}")
        val res = set(spec.ruleName, false)
        if (!res.ok) return ApplyOutcome(OpResult(false, "Could not disable the firewall rule.", firstErrorLine(res.error)), payload)
        val (after, aerr) = current(spec.ruleName)
        if (after == null) return ApplyOutcome(OpResult(false, "Could not verify the firewall rule after disabling it.", aerr), payload)
        return if (!enabledValue(after)) ApplyOutcome(OpResult(true, "Firewall rule '${spec.displayName}' disabled and verified."), payload, "Disabled")
        else ApplyOutcome(OpResult(false, "The firewall rule is still enabled after the change."), payload)
    }

    override suspend fun revert(tweak: Tweak, backup: BackupPayload, admin: Boolean): OpResult {
        val spec = tweak.spec as FirewallSpec
        if (backup.text.isBlank()) return OpResult(false, "The firewall rule backup is invalid.")
        val old = backup.text.trim() != "0"
        val res = set(spec.ruleName, old)
        if (!res.ok) return OpResult(false, "Could not restore the firewall rule.", firstErrorLine(res.error))
        val (after, err) = current(spec.ruleName)
        if (after == null) return OpResult(false, "Could not verify the firewall rule after restoring it.", err)
        return if (enabledValue(after) == old) OpResult(true, "Firewall rule restored to ${if (old) "enabled" else "disabled"}.")
        else OpResult(false, "The firewall rule did not return to its previous state.")
    }
}

/** Adapter power management is not discovered through NetAdapterPowerManagement on all systems; kept explicit. */
object NetPowerHandler : SpecHandler {
    private val unavailable = RuntimeCheck(TweakStatus.UNAVAILABLE, "Adapter power management is not available on this PC.", "Unavailable")
    override suspend fun verify(tweak: Tweak, admin: Boolean): RuntimeCheck = unavailable
    override suspend fun apply(tweak: Tweak, admin: Boolean): ApplyOutcome =
        ApplyOutcome(OpResult(false, "Adapter power management is not available on this PC.", unavailable = true))
    override suspend fun revert(tweak: Tweak, backup: BackupPayload, admin: Boolean): OpResult =
        OpResult(false, "Adapter power management is not available on this PC.", unavailable = true)
}
