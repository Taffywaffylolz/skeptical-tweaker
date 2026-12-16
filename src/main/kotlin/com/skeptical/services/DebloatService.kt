package com.skeptical.services

import com.skeptical.models.AppxSpec
import com.skeptical.models.FeatureSpec
import com.skeptical.models.ScheduledTaskSpec
import com.skeptical.models.ServiceSpec
import com.skeptical.models.ServiceStartMode
import com.skeptical.models.TaskAction
import com.skeptical.models.Tweak
import com.skeptical.models.TweakSource
import com.skeptical.tweaks.CatalogSnapshot
import com.skeptical.util.Format
import com.skeptical.util.truncateSafe

/** One debloat operation found on this PC. Shared by the Debloat list and Debloat Everything. */
data class DebloatCandidate(
    val key: String,
    val kind: BloatKind,
    val title: String,
    val subtitle: String,
    val description: String,
    val note: String,
    val extra: String,
    val safety: SafetyRating,
    val defName: String,
    val tweak: Tweak?,
    val target: RemovalTarget?,
) {
    val reversible: Boolean get() = tweak != null
    val assessment: SafetyAssessment get() = SafetyAssessment(safety, note.ifBlank { description })
}

data class DebloatOutcome(
    val key: String,
    val title: String,
    val kind: BloatKind,
    val status: String,
    val message: String,
    val detail: String = "",
    val tweakId: String? = null,
    val ok: Boolean = false,
    val reversible: Boolean = false,
)

data class DebloatReport(
    val outcomes: List<DebloatOutcome>,
    val restorePointNote: String = "",
) {
    val succeeded: Int get() = outcomes.count { it.status == DebloatService.STATUS_SUCCESS }
    val skipped: Int get() = outcomes.count { it.status == DebloatService.STATUS_SKIPPED }
    val failed: Int get() = outcomes.count { it.status == DebloatService.STATUS_FAILED }
    val revertableTweakIds: List<String> get() = outcomes.filter { it.ok && it.reversible && it.tweakId != null }.mapNotNull { it.tweakId }
    val failures: List<DebloatOutcome> get() = outcomes.filter { it.status == DebloatService.STATUS_FAILED }
}

/**
 * Scans the live catalog snapshot and the installed programs list for curated bloat items.
 * This is read-only: it changes nothing on the PC. All destructive or changing work is done
 * by the normal tweak engine or by an explicit user-confirmed RemovalService call.
 */
object DebloatService {
    const val STATUS_SUCCESS = "Success"
    const val STATUS_SKIPPED = "Skipped"
    const val STATUS_FAILED = "Failed"
    const val STATUS_CANCELLED = "Cancelled"

    fun scan(snapshot: CatalogSnapshot?, programs: List<InstalledProgram>?, removedIds: Set<String>): List<DebloatCandidate> {
        if (snapshot == null) return emptyList()
        val out = ArrayList<DebloatCandidate>()
        out += scanAppx(snapshot, removedIds)
        out += scanPrograms(programs, removedIds)
        out += scanServices(snapshot)
        out += scanTasks(snapshot)
        out += scanFeatures(snapshot)
        return out
    }

    /** Default selection for Debloat Everything: safe or usually-safe items that Skeptical can reverse. */
    fun defaultSelection(candidates: List<DebloatCandidate>): Set<String> =
        candidates.filter { it.reversible && (it.safety == SafetyRating.SAFE || it.safety == SafetyRating.USUALLY_SAFE) }
            .map { it.key }.toSet()

    private fun scanAppx(snapshot: CatalogSnapshot, removed: Set<String>): List<DebloatCandidate> {
        return snapshot.discovery.appx
            .filter { !it.isFramework }
            .distinctBy { it.name.lowercase() }
            .mapNotNull { a ->
                val def = DebloatCatalog.appPackageDef(a.name) ?: return@mapNotNull null
                val target = RemovalTarget.AppPackage(a.name, a.packageFullName)
                if (target.id in removed) return@mapNotNull null
                val tweak = snapshot.tweaks.firstOrNull {
                    it.source == TweakSource.APPX && (it.spec as? AppxSpec)?.packageName?.equals(a.name, true) == true
                }
                DebloatCandidate(
                    key = "appx:${a.name.lowercase()}",
                    kind = BloatKind.APP_PACKAGE,
                    title = def.name,
                    subtitle = "Package: ${a.name}" + (if (a.packageFullName.isNotBlank()) " • ${truncateSafe(a.packageFullName, 90)}" else ""),
                    description = def.description,
                    note = def.note,
                    extra = if (a.installLocation.isNotBlank() && tweak == null) "Location: ${truncateSafe(a.installLocation, 120)}" else "",
                    safety = def.safety,
                    defName = def.name,
                    tweak = tweak,
                    target = if (tweak == null) target else null,
                )
            }
            .sortedBy { it.defName.lowercase() }
    }

    private fun scanPrograms(programs: List<InstalledProgram>?, removed: Set<String>): List<DebloatCandidate> {
        return (programs ?: emptyList()).mapNotNull { p ->
            val def = DebloatCatalog.programDef(p.displayName) ?: return@mapNotNull null
            val target = RemovalTarget.Program(p)
            if (target.id in removed) return@mapNotNull null
            val info = listOf(
                p.publisher.takeIf { it.isNotBlank() },
                p.version.takeIf { it.isNotBlank() }?.let { "v$it" },
                p.sizeBytes.takeIf { it > 0L }?.let { Format.bytes(it, 0) },
            ).filterNotNull().joinToString(" • ").ifBlank { "No publisher or version information" }
            DebloatCandidate(
                key = target.id,
                kind = BloatKind.PROGRAM,
                title = p.displayName,
                subtitle = info,
                description = def.description,
                note = def.note,
                extra = if (p.installLocation.isNotBlank()) "Location: ${truncateSafe(p.installLocation, 120)}" else "Uninstall entry: ${truncateSafe(p.registryKey, 110)}",
                safety = def.safety,
                defName = def.name,
                tweak = null,
                target = target,
            )
        }.sortedBy { it.defName.lowercase() }
    }

    private fun scanServices(snapshot: CatalogSnapshot): List<DebloatCandidate> {
        val disableByService = snapshot.tweaks
            .filter { it.source == TweakSource.SERVICE }
            .mapNotNull { t ->
                val s = t.spec as? ServiceSpec ?: return@mapNotNull null
                if (s.targetMode == ServiceStartMode.DISABLED) s.serviceName.lowercase() to t else null
            }
            .toMap()
        return snapshot.discovery.services.mapNotNull { svc ->
            val def = DebloatCatalog.serviceDef(svc.name) ?: return@mapNotNull null
            val tweak = disableByService[svc.name.lowercase()] ?: return@mapNotNull null
            DebloatCandidate(
                key = "service:${svc.name.lowercase()}",
                kind = BloatKind.SERVICE,
                title = def.name,
                subtitle = "Service: ${svc.name} • Start: ${svc.startMode.ifBlank { "Unknown" }} • State: ${svc.state.ifBlank { "Unknown" }}",
                description = def.description,
                note = def.note,
                extra = "Set to Disabled with the Windows service control manager. Revert restores the earlier startup type; the service is never deleted.",
                safety = def.safety,
                defName = def.name,
                tweak = tweak,
                target = null,
            )
        }.sortedBy { it.defName.lowercase() }
    }

    private fun scanTasks(snapshot: CatalogSnapshot): List<DebloatCandidate> {
        val disableByTask = snapshot.tweaks
            .filter { it.source == TweakSource.SCHEDULED_TASK }
            .mapNotNull { t ->
                val s = t.spec as? ScheduledTaskSpec ?: return@mapNotNull null
                if (s.action == TaskAction.DISABLE) (s.taskPath + s.taskName).lowercase() to t else null
            }
            .toMap()
        return snapshot.discovery.tasks.mapNotNull { task ->
            val path = task.taskPath.ifBlank { "\\" }.let { if (it.endsWith("\\")) it else "$it\\" }
            val def = DebloatCatalog.taskDef(path, task.taskName) ?: return@mapNotNull null
            val tweak = disableByTask[(path + task.taskName).lowercase()] ?: return@mapNotNull null
            DebloatCandidate(
                key = "task:${(path + task.taskName).lowercase()}",
                kind = BloatKind.TASK,
                title = def.name,
                subtitle = "Task: ${truncateSafe(path + task.taskName, 110)}",
                description = def.description,
                note = def.note,
                extra = "Sets the scheduled task to Disabled. Revert enables it again; the task is not deleted.",
                safety = def.safety,
                defName = def.name,
                tweak = tweak,
                target = null,
            )
        }.sortedBy { it.defName.lowercase() }
    }

    private fun scanFeatures(snapshot: CatalogSnapshot): List<DebloatCandidate> {
        val disableByFeature = snapshot.tweaks
            .filter { it.source == TweakSource.FEATURE }
            .mapNotNull { t ->
                val s = t.spec as? FeatureSpec ?: return@mapNotNull null
                if (!s.targetEnabled) s.featureName.lowercase() to t else null
            }
            .toMap()
        return snapshot.discovery.features
            .filter { it.installState == 1 }
            .distinctBy { it.name.lowercase() }
            .mapNotNull { f ->
                val def = DebloatCatalog.featureDef(f.name) ?: return@mapNotNull null
                val tweak = disableByFeature[f.name.lowercase()] ?: return@mapNotNull null
                DebloatCandidate(
                    key = "feature:${f.name.lowercase()}",
                    kind = BloatKind.FEATURE,
                    title = def.name,
                    subtitle = "Windows optional feature: ${f.name}",
                    description = def.description,
                    note = def.note,
                    extra = "Disabled and removed with DISM. Revert enables the feature again; a restart may be needed.",
                    safety = def.safety,
                    defName = def.name,
                    tweak = tweak,
                    target = null,
                )
            }
            .sortedBy { it.defName.lowercase() }
    }
}
