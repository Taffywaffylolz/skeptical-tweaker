package com.skeptical.services

import com.skeptical.util.ProcessRunner
import com.skeptical.winapi.PowerCfg
import com.skeptical.winapi.PowerSettingDef
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class PowerPlan(
    val guid: String,
    val name: String,
    val active: Boolean,
    val isDefault: Boolean = false,
)

/** Reads and switches Windows power plans and exposes the active plan's settings. */
class PowerPlanService(private val onPlanChanged: () -> Unit = {}) {
    private fun parseList(output: String): List<PowerPlan> {
        val out = ArrayList<PowerPlan>()
        for (line in output.lines()) {
            val m = Regex("([0-9a-fA-F]{8}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{4}-[0-9a-fA-F]{12})").find(line) ?: continue
            val guid = m.groupValues[1].lowercase()
            val name = Regex("\\(([^)]*)\\)").find(line.substringAfter(guid))?.groupValues?.get(1)?.trim().orEmpty()
            val active = line.trim().startsWith("*")
            out.add(PowerPlan(guid, name.ifBlank { "Power plan" }, active, isDefault = name.contains("Balanced", true)))
        }
        return out.distinctBy { it.guid }
    }

    suspend fun listPlans(): List<PowerPlan> = withContext(Dispatchers.IO) {
        val res = ProcessRunner.run(listOf("powercfg", "/list"), 10)
        if (!res.ok) emptyList() else parseList(res.output)
    }

    suspend fun setActive(guid: String): ActionResult = withContext(Dispatchers.IO) {
        val plans = listPlans()
        val plan = plans.firstOrNull { it.guid.equals(guid, true) }
            ?: return@withContext ActionResult(false, "That power plan no longer exists.", "Refresh the list and try again.")
        if (plan.active) return@withContext ActionResult(true, "'${plan.name}' is already the active power plan.")
        val res = ProcessRunner.run(listOf("powercfg", "/setactive", plan.guid), 10)
        if (!res.ok) {
            return@withContext ActionResult(false, "Windows could not switch to '${plan.name}'.", res.output.ifBlank { "powercfg exit code ${res.exitCode}" })
        }
        val after = listPlans()
        val current = after.firstOrNull { it.active }
        return@withContext if (current != null && current.guid.equals(plan.guid, true)) {
            onPlanChanged()
            ActionResult(true, "Active power plan changed to '${plan.name}'.", "powercfg /setactive succeeded and the change was verified.")
        } else {
            ActionResult(false, "Windows did not switch the active power plan.", "Active plan is now '${current?.name ?: "unknown"}'.")
        }
    }

    suspend fun activeSettings(): List<PowerSettingDef> = withContext(Dispatchers.IO) { PowerCfg.queryAll() }
}
