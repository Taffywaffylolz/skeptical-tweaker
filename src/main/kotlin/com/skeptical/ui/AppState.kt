package com.skeptical.ui

import androidx.compose.material.icons.Icons
import androidx.compose.material.icons.rounded.Apps
import androidx.compose.material.icons.rounded.Backup
import androidx.compose.material.icons.rounded.Bolt
import androidx.compose.material.icons.rounded.Build
import androidx.compose.material.icons.rounded.Dashboard
import androidx.compose.material.icons.rounded.DeleteSweep
import androidx.compose.material.icons.rounded.DeveloperBoard
import androidx.compose.material.icons.rounded.FolderOpen
import androidx.compose.material.icons.rounded.History
import androidx.compose.material.icons.rounded.Info
import androidx.compose.material.icons.rounded.Memory
import androidx.compose.material.icons.rounded.RocketLaunch
import androidx.compose.material.icons.rounded.Settings
import androidx.compose.material.icons.rounded.SettingsEthernet
import androidx.compose.material.icons.rounded.Shield
import androidx.compose.material.icons.rounded.Speed
import androidx.compose.material.icons.rounded.SportsEsports
import androidx.compose.material.icons.rounded.Storage
import androidx.compose.material.icons.rounded.Tune
import androidx.compose.material.icons.rounded.Wifi
import androidx.compose.runtime.getValue
import androidx.compose.runtime.mutableStateMapOf
import androidx.compose.runtime.mutableStateOf
import androidx.compose.runtime.setValue
import androidx.compose.ui.graphics.vector.ImageVector
import com.skeptical.AppContainer
import com.skeptical.db.AppliedRecord
import com.skeptical.engine.ExecutionAction
import com.skeptical.engine.ExecutionResult
import com.skeptical.engine.ExecutionStatus
import com.skeptical.models.ActivityEntry
import com.skeptical.models.AuthOutcome
import com.skeptical.models.AuthResult
import com.skeptical.models.AppSettings
import com.skeptical.models.BackupRecord
import com.skeptical.models.RiskLevel
import com.skeptical.models.Tweak
import com.skeptical.models.TweakCategory
import com.skeptical.models.TweakRuntimeState
import com.skeptical.models.TweakSource
import com.skeptical.models.TweakStatus
import com.skeptical.models.User
import com.skeptical.engine.ErrorTranslator
import com.skeptical.services.ActionResult
import com.skeptical.services.BloatKind
import com.skeptical.services.DebloatCandidate
import com.skeptical.services.DebloatOutcome
import com.skeptical.services.DebloatReport
import com.skeptical.services.DebloatService
import com.skeptical.services.InstalledProgram
import com.skeptical.services.LiveSample
import com.skeptical.services.RemovalService
import com.skeptical.services.RemovalTarget
import com.skeptical.tweaks.CatalogSnapshot
import com.skeptical.tweaks.RemoteCatalog
import com.skeptical.tweaks.RemoteCatalogClient
import com.skeptical.tweaks.RemoteCatalogDto
import com.skeptical.util.AppLogger
import com.skeptical.util.AppPaths
import com.skeptical.util.Format
import com.skeptical.winapi.AdminUtils
import kotlinx.coroutines.CancellationException
import kotlinx.coroutines.CoroutineScope
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.Job
import kotlinx.coroutines.SupervisorJob
import kotlinx.coroutines.cancel
import kotlinx.coroutines.channels.Channel
import kotlinx.coroutines.currentCoroutineContext
import kotlinx.coroutines.delay
import kotlinx.coroutines.isActive
import kotlinx.coroutines.launch
import kotlinx.coroutines.withContext
import java.nio.file.Files
import java.util.concurrent.ConcurrentHashMap

enum class AppPage(
    val title: String,
    val subtitle: String,
    val icon: ImageVector,
    val group: String,
) {
    DASHBOARD("Dashboard", "Live overview of this PC", Icons.Rounded.Dashboard, "Overview"),
    TWEAKS("Tweaks", "Complete optimization library", Icons.Rounded.Tune, "Overview"),
    GAMING("Gaming", "Game profiles and gaming settings", Icons.Rounded.SportsEsports, "Optimize"),
    WINDOWS_OPTIMIZATION("Windows Optimization", "Performance and maintenance", Icons.Rounded.Speed, "Optimize"),
    PRIVACY("Privacy", "Telemetry, diagnostics and privacy", Icons.Rounded.Shield, "Optimize"),
    DEBLOAT("Debloat", "Remove preinstalled bloat and extras", Icons.Rounded.DeleteSweep, "Optimize"),
    NETWORK("Network", "Adapters, DNS, TCP/IP and diagnostics", Icons.Rounded.Wifi, "Optimize"),
    CPU("CPU", "Processor information and power settings", Icons.Rounded.Memory, "Hardware"),
    GPU("GPU", "Graphics adapters and preferences", Icons.Rounded.DeveloperBoard, "Hardware"),
    MEMORY("Memory", "RAM usage, modules and diagnostics", Icons.Rounded.Storage, "Hardware"),
    STORAGE("Storage", "Drives, health and temporary files", Icons.Rounded.FolderOpen, "Hardware"),
    SYSTEM_INFO("System Information", "Hardware and Windows inventory", Icons.Rounded.Info, "Hardware"),
    DRIVERS("Drivers", "Installed drivers and versions", Icons.Rounded.SettingsEthernet, "Hardware"),
    SERVICES("Services", "Windows services and startup types", Icons.Rounded.Build, "System"),
    STARTUP("Startup Manager", "Programs and shortcuts that start with Windows", Icons.Rounded.RocketLaunch, "System"),
    APPLICATIONS("Applications", "Installed apps and background packages", Icons.Rounded.Apps, "System"),
    POWER_PLANS("Power Plans", "Power schemes and active settings", Icons.Rounded.Bolt, "System"),
    RESTORE("Restore & Backups", "Backups, rollback and restore points", Icons.Rounded.Backup, "Safety"),
    ACTIVITY("Activity & Logs", "Execution history, errors and exports", Icons.Rounded.History, "Safety"),
    SETTINGS("Settings", "Appearance, safety, account and app", Icons.Rounded.Settings, "Safety");

    companion object {
        fun fromNameOrNull(name: String?): AppPage? = entries.firstOrNull { it.name == name }
    }
}

enum class TweakScope(val label: String) {
    ALL("All"),
    RECOMMENDED("Recommended"),
    FAVORITES("Favorites"),
    RECENT("Recent"),
    APPLIED("Applied"),
}

enum class CompatFilter(val label: String) {
    ALL("Any compatibility"),
    AVAILABLE("Available here"),
    NO_ADMIN("No admin needed"),
    NEEDS_ADMIN("Admin needed"),
    UNAVAILABLE("Unavailable here"),
}

enum class TweakSort(val label: String) {
    RECOMMENDED("Recommended first"),
    NAME("Name A–Z"),
    RISK("Risk: low to high"),
    CATEGORY("Category"),
    SOURCE("Source"),
    IMPACT("Impact: high to low"),
}

enum class ToastKind { SUCCESS, ERROR, INFO, WARNING }

data class ToastMessage(val id: Long, val message: String, val detail: String = "", val kind: ToastKind = ToastKind.INFO)

data class ConfirmRequest(
    val title: String,
    val message: String,
    val confirmLabel: String = "Confirm",
    val danger: Boolean = false,
    val showRestorePointOption: Boolean = false,
    val restorePointDefault: Boolean = false,
    val onConfirm: (Boolean) -> Unit,
)

data class BatchSummary(val title: String, val results: List<ExecutionResult>) {
    val succeeded: Int get() = results.count { it.status == ExecutionStatus.SUCCESS }
    val failed: Int get() = results.count { it.status == ExecutionStatus.FAILED || it.status == ExecutionStatus.CONFLICT }
    val unavailable: Int get() = results.count { it.status == ExecutionStatus.UNAVAILABLE || it.status == ExecutionStatus.NO_BACKUP || it.status == ExecutionStatus.SKIPPED }
    val needsAdmin: Int get() = results.count { it.status == ExecutionStatus.NEEDS_ADMIN }
    val cancelled: Int get() = results.count { it.status == ExecutionStatus.CANCELLED }
    val failures: List<ExecutionResult> get() = results.filter { it.status == ExecutionStatus.FAILED || it.status == ExecutionStatus.CONFLICT || it.status == ExecutionStatus.NEEDS_ADMIN || it.status == ExecutionStatus.UNAVAILABLE }
}

private data class UserBundle(
    val settings: AppSettings,
    val favorites: Set<String>,
    val recent: List<String>,
    val applied: Map<String, AppliedRecord>,
    val activity: List<ActivityEntry>,
    val backups: List<BackupRecord>,
)

/**
 * Single state holder for the desktop app: authentication, catalog, filters, verification cache,
 * engine operations, dashboard polling and user feedback. All long operations suspend on IO.
 */
class AppState(val container: AppContainer) {
    val scope = CoroutineScope(SupervisorJob() + Dispatchers.Main.immediate)
    private val io = Dispatchers.IO

    // ---------------------------------------------------------------- auth / boot
    var booting by mutableStateOf(true); private set
    var user by mutableStateOf<User?>(null); private set
    var authBusy by mutableStateOf(false); private set
    var authError by mutableStateOf<String?>(null)
    var authInfo by mutableStateOf<String?>(null)
    var resetCode by mutableStateOf<String?>(null)
    var authSuggestLogin by mutableStateOf(false); private set

    // ---------------------------------------------------------------- navigation / settings
    var page by mutableStateOf(AppPage.DASHBOARD)
    var settings by mutableStateOf(AppSettings())
        private set

    // ---------------------------------------------------------------- catalog / dashboard
    var catalogSnapshot by mutableStateOf<CatalogSnapshot?>(null); private set
    var catalogLoading by mutableStateOf(false); private set
    var catalogError by mutableStateOf<String?>(null); private set
    var remoteCatalog by mutableStateOf<RemoteCatalogDto?>(null); private set
    var catalogSyncBusy by mutableStateOf(false); private set
    var catalogSyncMessage by mutableStateOf<String?>(null); private set
    private var lastCatalogSyncAt = 0L
    val liveCatalogLabel: String
        get() = remoteCatalog?.let { "Live catalog v${it.version}" } ?: "Built-in library"
    var dashboard by mutableStateOf<LiveSample?>(null); private set
    var dashboardUpdatedAt by mutableStateOf(0L); private set
    val isAdmin: Boolean = container.isAdmin

    /** True when a hosted account server (Render) is configured. */
    val cloudAuthEnabled: Boolean get() = container.cloudAuth.enabled
    private var searchIndex: Map<String, String> = emptyMap()

    // ---------------------------------------------------------------- user tweak data
    var favoriteIds by mutableStateOf<Set<String>>(emptySet()); private set
    var recentIds by mutableStateOf<List<String>>(emptyList()); private set
    var appliedRecords by mutableStateOf<Map<String, AppliedRecord>>(emptyMap()); private set
    var activity by mutableStateOf<List<ActivityEntry>>(emptyList()); private set
    var backups by mutableStateOf<List<BackupRecord>>(emptyList()); private set

    // ---------------------------------------------------------------- filters
    var query by mutableStateOf("")
    var filterCategory by mutableStateOf<TweakCategory?>(null)
    var filterRisk by mutableStateOf<RiskLevel?>(null)
    var filterCompat by mutableStateOf(CompatFilter.ALL)
    var filterSource by mutableStateOf<TweakSource?>(null)
    var sort by mutableStateOf(TweakSort.RECOMMENDED)
    var scopeFilter by mutableStateOf(TweakScope.ALL)
    var selectedIds by mutableStateOf<Set<String>>(emptySet())

    // ---------------------------------------------------------------- runtime verification
    val runtimeStates = mutableStateMapOf<String, TweakRuntimeState>()
    val executingIds = mutableStateMapOf<String, ExecutionAction>()
    private val verifyChannel = Channel<Tweak>(Channel.UNLIMITED)
    private val verifyQueued = ConcurrentHashMap.newKeySet<String>()
    private val verifyWorkersStarted = java.util.concurrent.atomic.AtomicBoolean(false)

    // ---------------------------------------------------------------- dialogs / feedback
    var toasts by mutableStateOf<List<ToastMessage>>(emptyList()); private set
    private var nextToastId = 1L
    var confirmRequest by mutableStateOf<ConfirmRequest?>(null); private set
    var detailTweakId by mutableStateOf<String?>(null); private set
    var batchRunning by mutableStateOf(false); private set
    var batchTitle by mutableStateOf(""); private set
    var batchProgress by mutableStateOf<Pair<Int, Int>?>(null); private set
    var batchSummary by mutableStateOf<BatchSummary?>(null)
    private var batchJob: Job? = null
    var accountMessage by mutableStateOf<String?>(null)
    var accountError by mutableStateOf<String?>(null)

    // ---------------------------------------------------------------- debloat everything
    var debloatWizardOpen by mutableStateOf(false); private set
    var debloatProgressText by mutableStateOf(""); private set
    var debloatReport by mutableStateOf<DebloatReport?>(null); private set

    // ---------------------------------------------------------------- force delete (programs / apps / features / capabilities)
    var installedPrograms by mutableStateOf<List<InstalledProgram>?>(null); private set
    var installedProgramsError by mutableStateOf<String?>(null); private set
    var programsLoading by mutableStateOf(false); private set
    /** Targets removed during this session and hidden until the refreshed discovery replaces them. */
    var forceDeletedIds by mutableStateOf<Set<String>>(emptySet()); private set
    val forceDeleting = mutableStateMapOf<String, Boolean>()
    private var programsLoadedAt = 0L

    init {
        restoreSessionOnStart()
        scope.launch { loadCatalog() }
        startVerificationWorkers()
        startDashboardPolling()
    }

    fun dispose() { scope.cancel() }

    // ================================================================ boot / catalog

    private fun restoreSessionOnStart() {
        scope.launch {
            val restored = withContext(io) {
                try {
                    val cloud = container.cloudAuth
                    val u = if (cloud.enabled) {
                        val check = cloud.me()
                        when {
                            check.ok && check.email != null -> {
                                val mirror = container.authService.signInMirrored(check.email!!, check.displayName ?: "")
                                mirror.user ?: container.authService.restoreSession()
                            }
                            check.unauthorized -> {
                                container.authService.logout()
                                null
                            }
                            // Server unreachable: keep working offline from the local session.
                            else -> container.authService.restoreSession()
                        }
                    } else container.authService.restoreSession()
                    if (u != null) u to loadBundle(u.id) else null
                } catch (t: Throwable) {
                    AppLogger.warn("Session restore failed", t)
                    null
                }
            }
            if (restored != null) completeSignIn(restored.first, restored.second) else booting = false
        }
    }

    private fun loadBundle(userId: Long): UserBundle {
        val s = container.settingsRepo.load(userId)
        return UserBundle(
            settings = s,
            favorites = container.stateRepo.favorites(userId),
            recent = container.stateRepo.recent(userId),
            applied = container.stateRepo.applied(userId).associateBy { it.tweakId },
            activity = container.stateRepo.activity(userId, 60),
            backups = container.backupRepo.list(userId, 250),
        )
    }

    private suspend fun loadCatalog(force: Boolean = false) {
        if (catalogLoading) return
        catalogLoading = true
        catalogError = null
        try {
            val snap = withContext(io) { container.loadCatalog(force) }
            searchIndex = snap.tweaks.associate { t ->
                t.id to buildString {
                    append(t.name.lowercase()).append(' ')
                    append(t.description.lowercase()).append(' ')
                    append(t.category.title.lowercase()).append(' ')
                    append(t.source.label.lowercase()).append(' ')
                    append(t.tags.joinToString(" ").lowercase()).append(' ')
                    append(t.id.lowercase())
                }
            }
            catalogSnapshot = snap
            remoteCatalog = RemoteCatalog.current
            forceDeletedIds = emptySet()
        } catch (t: Throwable) {
            AppLogger.error("Catalog load failed", t)
            catalogError = t.message ?: "Catalog could not be loaded."
        } finally {
            catalogLoading = false
        }
    }

    fun reloadCatalog() {
        if (catalogLoading) return
        scope.launch { loadCatalog(force = true) }
    }

    /** Manual "Check now" from Settings: always contacts the catalog API. */
    fun syncCatalogNow() {
        scope.launch { syncCatalog(manual = true) }
    }

    private suspend fun syncCatalog(manual: Boolean) {
        if (catalogSyncBusy) return
        if (!manual && !settings.checkUpdates) return
        val now = System.currentTimeMillis()
        if (!manual && lastCatalogSyncAt > 0 && now - lastCatalogSyncAt < 10 * 60_000L) return
        lastCatalogSyncAt = now
        catalogSyncBusy = true
        try {
            when (val result = container.refreshCatalogFromApi()) {
                is RemoteCatalogClient.FetchResult.Updated -> {
                    remoteCatalog = result.catalog
                    val before = catalogSnapshot?.total
                    while (catalogLoading) delay(100)
                    loadCatalog(force = true)
                    val after = catalogSnapshot?.total
                    val delta = if (before != null && after != null) after - before else 0
                    val sign = if (delta > 0) "+" else ""
                    val msg = "Live catalog v${result.catalog.version} loaded" + (if (before != null && after != null) " ($sign$delta tweaks)" else "")
                    catalogSyncMessage = msg
                    if (manual) {
                        val detail = "${result.catalog.policyCount} policy entries and ${result.catalog.logCount} event-log entries from the API."
                        toast(msg, detail, ToastKind.SUCCESS)
                    }
                }
                is RemoteCatalogClient.FetchResult.UpToDate -> {
                    remoteCatalog = result.catalog
                    catalogSyncMessage = result.catalog?.let { "Up to date with live catalog v${it.version}" } ?: "Up to date"
                    if (manual) toast("Tweak library is up to date", result.catalog?.let { "Live catalog v${it.version}." } ?: "You already have the latest catalog.", ToastKind.INFO)
                }
                RemoteCatalogClient.FetchResult.NoCatalog -> {
                    catalogSyncMessage = "The API has no published catalog yet. Using the built-in library."
                    if (manual) toast("No live catalog yet", "The built-in tweak library is in use.", ToastKind.INFO)
                }
                is RemoteCatalogClient.FetchResult.Failed -> {
                    catalogSyncMessage = "Catalog check failed: ${result.message}"
                    AppLogger.warn("Catalog sync failed: ${result.message}")
                    if (manual) toast("Could not update tweak library", result.message, ToastKind.WARNING)
                }
            }
        } catch (ce: CancellationException) {
            throw ce
        } catch (t: Throwable) {
            catalogSyncMessage = "Catalog check failed: ${t.message ?: t.javaClass.simpleName}"
            AppLogger.warn("Catalog sync error", t)
            if (manual) toast("Could not update tweak library", t.message ?: t.javaClass.simpleName, ToastKind.ERROR)
        } finally {
            catalogSyncBusy = false
        }
    }

    // ================================================================ force delete

    /** Loads the classic Windows "Apps & features" list (uninstall registry). Read-only. */
    fun refreshPrograms(force: Boolean = false) {
        if (programsLoading) return
        if (!force && installedPrograms != null && System.currentTimeMillis() - programsLoadedAt < 60_000L) return
        programsLoading = true
        scope.launch {
            try {
                val list = withContext(io) { RemovalService.listInstalledPrograms() }
                installedPrograms = list
                installedProgramsError = null
                programsLoadedAt = System.currentTimeMillis()
            } catch (t: Throwable) {
                installedProgramsError = t.message ?: "Could not read installed programs."
            } finally {
                programsLoading = false
            }
        }
    }

    /** Asks for confirmation, then force deletes exactly one item. */
    fun requestForceDelete(target: RemovalTarget) {
        if (forceDeleting.containsKey(target.id) || batchRunning) return
        if (target is RemovalTarget.Program && target.program.requiresAdmin && !isAdmin) {
            toast("Administrator privileges required", "Restart Skeptical as administrator to force delete a machine-wide program.", ToastKind.WARNING)
            return
        }
        if ((target is RemovalTarget.Feature || target is RemovalTarget.Capability) && !isAdmin) {
            toast("Administrator privileges required", "Restart Skeptical as administrator to force delete Windows features or capabilities.", ToastKind.WARNING)
            return
        }
        val warning = when (target) {
            is RemovalTarget.Program -> "This runs the program's uninstaller silently, stops its processes, deletes its uninstall entry and removes its install folder. Skeptical cannot undo this."
            is RemovalTarget.AppPackage -> "This removes the app package for the current user and, with administrator rights, for all users and from the Windows image. Reinstalling needs Microsoft Store or the original installer."
            is RemovalTarget.Feature -> "This disables the Windows feature and removes its files with DISM. Windows may need a restart. Turning the feature back on later needs Windows Update or install media."
            is RemovalTarget.Capability -> "This removes the Windows capability with DISM. Adding it back later needs Windows Update or install media."
        }
        askConfirm(
            ConfirmRequest(
                title = "Force delete ${target.kindLabel}: ${target.title}?",
                message = "$warning\n\nOnly this item is removed. If Windows protects it, Skeptical shows the error and changes nothing.",
                confirmLabel = "Force delete",
                danger = true,
                showRestorePointOption = isAdmin && target !is RemovalTarget.AppPackage,
                restorePointDefault = settings.autoRestorePoint,
                onConfirm = { rp -> performForceDelete(target, rp) },
            )
        )
    }

    private fun performForceDelete(target: RemovalTarget, createRestorePoint: Boolean) {
        if (forceDeleting.containsKey(target.id)) return
        forceDeleting[target.id] = true
        scope.launch {
            try {
                if (createRestorePoint) {
                    val rp = withContext(io) { container.maintenance.createRestorePoint("Skeptical: before removing ${target.title.take(40)}") }
                    if (!rp.ok) toast("Restore point was not created", rp.detail, ToastKind.WARNING)
                }
                val res = withContext(io) { RemovalService.forceDelete(target) }
                if (res.ok) {
                    forceDeletedIds = forceDeletedIds + target.id
                    if (target is RemovalTarget.Program) installedPrograms = installedPrograms?.filterNot { it.id == target.program.id }
                    toast("Force deleted: ${target.title}", listOf(res.message, res.detail).filter { it.isNotBlank() }.joinToString(" "), ToastKind.SUCCESS)
                    reloadCatalog()
                } else if (res.needsAdmin) {
                    toast("Administrator privileges required", listOf(res.message, res.detail).filter { it.isNotBlank() }.joinToString(" "), ToastKind.WARNING)
                } else {
                    toast("Could not force delete: ${target.title}", listOf(res.message, res.detail).filter { it.isNotBlank() }.joinToString(" "), ToastKind.ERROR)
                }
            } catch (ce: CancellationException) {
                throw ce
            } catch (t: Throwable) {
                toast("Could not force delete: ${target.title}", t.message ?: t.javaClass.simpleName, ToastKind.ERROR)
            } finally {
                forceDeleting.remove(target.id)
            }
        }
    }

    private fun startDashboardPolling() {
        scope.launch {
            while (isActive) {
                if (user != null) {
                    try {
                        val sample = withContext(io) { container.monitor.sample() }
                        dashboard = sample
                        dashboardUpdatedAt = System.currentTimeMillis()
                    } catch (t: Throwable) {
                        AppLogger.warn("Dashboard poll failed", t)
                    }
                }
                delay(2000)
            }
        }
    }

    // ================================================================ auth

    private suspend fun completeSignIn(u: User, bundle: UserBundle) {
        user = u
        settings = bundle.settings
        AppLogger.configure(bundle.settings.detailedLogging)
        favoriteIds = bundle.favorites
        recentIds = bundle.recent
        appliedRecords = bundle.applied
        activity = bundle.activity
        backups = bundle.backups
        selectedIds = emptySet()
        query = ""
        filterCategory = null
        filterRisk = null
        filterCompat = CompatFilter.ALL
        filterSource = null
        sort = TweakSort.RECOMMENDED
        scopeFilter = TweakScope.ALL
        runtimeStates.clear()
        val last = AppPage.fromNameOrNull(bundle.settings.lastPage) ?: AppPage.DASHBOARD
        val start = AppPage.fromNameOrNull(bundle.settings.startPage) ?: AppPage.DASHBOARD
        page = if (bundle.settings.rememberLastPage) last else start
        authError = null
        authInfo = null
        resetCode = null
        booting = false
        container.monitor.invalidatePowerPlan()
        // Background live-catalog check; never blocks sign-in or fails when offline.
        scope.launch { syncCatalog(manual = false) }
    }

    fun login(email: String, password: String) {
        if (authBusy) return
        authBusy = true
        authError = null
        authInfo = null
        scope.launch {
            try {
                val outcome = withContext(io) {
                    val cloud = container.cloudAuth
                    if (cloud.enabled) {
                        val r = cloud.login(email, password)
                        if (r.ok && r.email != null) {
                            container.authService.signInMirrored(r.email!!, r.displayName ?: r.email!!.substringBefore("@"))
                        } else AuthOutcome(r.result, r.message)
                    } else container.authService.login(email, password)
                }
                if (outcome.user != null) {
                    val u = outcome.user
                    val bundle = withContext(io) { loadBundle(u.id) }
                    completeSignIn(u, bundle)
                } else {
                    authError = outcome.message
                }
            } catch (t: Throwable) {
                authError = "Could not sign in: ${t.message ?: t.javaClass.simpleName}"
            } finally {
                authBusy = false
            }
        }
    }

    fun register(email: String, displayName: String, password: String, confirmPassword: String) {
        if (authBusy) return
        authError = null
        authInfo = null
        if (password != confirmPassword) {
            authError = "The two passwords do not match."
            return
        }
        authBusy = true
        scope.launch {
            try {
                val outcome = withContext(io) {
                    val cloud = container.cloudAuth
                    if (cloud.enabled) {
                        val r = cloud.register(email, displayName, password)
                        if (r.ok && r.email != null) {
                            container.authService.signInMirrored(r.email!!, r.displayName ?: displayName)
                        } else AuthOutcome(r.result, r.message)
                    } else container.authService.register(email, displayName, password)
                }
                if (outcome.user != null) {
                    val u = outcome.user
                    val bundle = withContext(io) { loadBundle(u.id) }
                    completeSignIn(u, bundle)
                } else {
                    authError = outcome.message
                }
            } catch (t: Throwable) {
                authError = "Could not create the account: ${t.message ?: t.javaClass.simpleName}"
            } finally {
                authBusy = false
            }
        }
    }

    fun requestPasswordReset(email: String) {
        if (authBusy) return
        authBusy = true
        authError = null
        authInfo = null
        resetCode = null
        if (container.cloudAuth.enabled) {
            authError = "Reset codes are not available for cloud accounts. Sign in, then change your password in Settings."
            authBusy = false
            return
        }
        scope.launch {
            try {
                val outcome = withContext(io) { container.authService.requestPasswordReset(email) }
                if (outcome.resetCode != null) {
                    resetCode = outcome.resetCode
                    authInfo = outcome.message
                } else {
                    authError = outcome.message
                }
            } catch (t: Throwable) {
                authError = "Could not start password reset: ${t.message ?: t.javaClass.simpleName}"
            } finally {
                authBusy = false
            }
        }
    }

    fun resetPassword(email: String, code: String, newPassword: String, confirmPassword: String) {
        if (authBusy) return
        authError = null
        authInfo = null
        if (container.cloudAuth.enabled) {
            authError = "Reset codes are not available for cloud accounts. Sign in, then change your password in Settings."
            return
        }
        if (newPassword != confirmPassword) {
            authError = "The two passwords do not match."
            return
        }
        authBusy = true
        scope.launch {
            try {
                val outcome = withContext(io) { container.authService.resetPassword(email, code, newPassword) }
                if (outcome.message.startsWith("Password changed")) {
                    authInfo = outcome.message
                    resetCode = null
                    authSuggestLogin = true
                } else {
                    authError = outcome.message
                }
            } catch (t: Throwable) {
                authError = "Could not reset the password: ${t.message ?: t.javaClass.simpleName}"
            } finally {
                authBusy = false
            }
        }
    }

    fun clearAuthSuggestLogin() { authSuggestLogin = false }

    fun clearAuthMessages() {
        authError = null
        authInfo = null
        resetCode = null
    }

    fun logout() {
        scope.launch {
            withContext(io) {
                try { container.cloudAuth.logout() } catch (_: Throwable) { }
                try { container.authService.logout() } catch (_: Throwable) { }
            }
            user = null
            dashboard = null
            appliedRecords = emptyMap()
            favoriteIds = emptySet()
            recentIds = emptyList()
            backups = emptyList()
            activity = emptyList()
            runtimeStates.clear()
            selectedIds = emptySet()
            detailTweakId = null
            batchSummary = null
            page = AppPage.DASHBOARD
            authError = null
            authInfo = null
            resetCode = null
        }
    }

    fun updateProfile(displayName: String) {
        val u = user ?: return
        accountMessage = null
        accountError = null
        scope.launch {
            val out = withContext(io) {
                val cloud = container.cloudAuth
                if (cloud.enabled) {
                    val r = cloud.updateProfile(displayName)
                    if (r.ok) container.authService.updateDisplayName(u.id, r.displayName ?: displayName).copy(message = "Profile updated.")
                    else AuthOutcome(r.result, r.message)
                } else container.authService.updateDisplayName(u.id, displayName)
            }
            if (out.user != null) {
                user = out.user
                accountMessage = out.message
                reloadUserData()
            } else accountError = out.message
        }
    }

    fun changePassword(current: String, newPassword: String, confirmPassword: String) {
        val u = user ?: return
        accountMessage = null
        accountError = null
        if (newPassword != confirmPassword) {
            accountError = "The two passwords do not match."
            return
        }
        scope.launch {
            val cloud = container.cloudAuth
            val out = withContext(io) {
                if (cloud.enabled) {
                    val r = cloud.changePassword(current, newPassword)
                    if (r.ok) {
                        // The server revokes every session after a password change.
                        container.authService.logout()
                        AuthOutcome(AuthResult.SUCCESS, r.message)
                    } else AuthOutcome(r.result, r.message)
                } else container.authService.changePassword(u.id, current, newPassword)
            }
            if (out.result == AuthResult.SUCCESS) {
                if (cloud.enabled) {
                    toast("Password changed", "Sign in again with your new password.", ToastKind.INFO)
                    logout()
                } else accountMessage = out.message
            } else accountError = out.message
        }
    }

    // ================================================================ settings / navigation

    fun updateSettings(new: AppSettings) {
        settings = new
        AppLogger.configure(new.detailedLogging)
        val uid = user?.id ?: return
        scope.launch {
            try { withContext(io) { container.settingsRepo.save(uid, new) } } catch (t: Throwable) { AppLogger.warn("Settings save failed", t) }
        }
    }

    fun toggleFavorite(t: Tweak) {
        val uid = user?.id ?: return
        val wasFav = t.id in favoriteIds
        favoriteIds = if (wasFav) favoriteIds - t.id else favoriteIds + t.id
        scope.launch {
            try {
                val result = withContext(io) { container.stateRepo.toggleFavorite(uid, t.id) }
                val current = t.id in favoriteIds
                if (result != current) favoriteIds = if (result) favoriteIds + t.id else favoriteIds - t.id
            } catch (tb: Throwable) {
                favoriteIds = if (wasFav) favoriteIds + t.id else favoriteIds - t.id
                toast("Could not update favorites", tb.message ?: "", ToastKind.ERROR)
            }
        }
    }

    fun navigate(target: AppPage, resetFilters: Boolean = true) {
        page = target
        if (resetFilters) {
            query = ""
            filterCategory = null
            filterRisk = null
            filterCompat = CompatFilter.ALL
            filterSource = null
            sort = TweakSort.RECOMMENDED
            scopeFilter = TweakScope.ALL
            selectedIds = emptySet()
        }
        if (settings.rememberLastPage && settings.lastPage != target.name) {
            updateSettings(settings.copy(lastPage = target.name))
        }
        if (target == AppPage.NETWORK) container.monitor.invalidateNetwork()
    }

    fun navigateToSearch(text: String) {
        navigate(AppPage.TWEAKS)
        query = text.trim()
        scopeFilter = TweakScope.ALL
        filterCategory = null
        filterRisk = null
        filterCompat = CompatFilter.ALL
        filterSource = null
    }

    fun clearFilters() {
        query = ""
        filterCategory = null
        filterRisk = null
        filterCompat = CompatFilter.ALL
        filterSource = null
        sort = TweakSort.RECOMMENDED
        selectedIds = emptySet()
    }

    fun applyPreset(category: TweakCategory?, source: TweakSource? = null, risk: RiskLevel? = null) {
        query = ""
        filterCategory = category
        filterSource = source
        filterRisk = risk
        filterCompat = CompatFilter.ALL
        scopeFilter = TweakScope.ALL
        selectedIds = emptySet()
    }

    fun tweakById(id: String): Tweak? = container.catalogById[id]

    // ================================================================ toasts / dialogs

    fun toast(message: String, detail: String = "", kind: ToastKind = ToastKind.INFO) {
        if (!settings.notifications && kind != ToastKind.ERROR && kind != ToastKind.WARNING) return
        val t = ToastMessage(nextToastId++, message, detail, kind)
        toasts = (toasts + t).takeLast(3)
        scope.launch {
            delay(if (kind == ToastKind.ERROR) 7000 else 4500)
            toasts = toasts.filterNot { it.id == t.id }
        }
    }

    fun dismissToast(id: Long) { toasts = toasts.filterNot { it.id == id } }

    fun askConfirm(request: ConfirmRequest) { confirmRequest = request }

    fun resolveConfirm(createRestorePoint: Boolean = false) {
        val c = confirmRequest
        confirmRequest = null
        c?.onConfirm?.invoke(createRestorePoint)
    }

    fun dismissConfirm() { confirmRequest = null }

    fun openDetail(t: Tweak) {
        detailTweakId = t.id
        ensureVerified(t)
    }

    fun closeDetail() { detailTweakId = null }

    // ================================================================ verification cache

    private fun startVerificationWorkers() {
        if (!verifyWorkersStarted.compareAndSet(false, true)) return
        repeat(3) {
            scope.launch {
                for (tweak in verifyChannel) {
                    try {
                        val check = container.engine.verify(tweak, isAdmin)
                        runtimeStates[tweak.id] = TweakRuntimeState(check.status, check.detail, check.currentValue, System.currentTimeMillis())
                    } catch (ce: CancellationException) {
                        throw ce
                    } catch (t: Throwable) {
                        runtimeStates[tweak.id] = TweakRuntimeState(TweakStatus.ERROR, "Verification failed: ${t.message ?: t.javaClass.simpleName}", "Error", System.currentTimeMillis())
                    } finally {
                        verifyQueued.remove(tweak.id)
                    }
                }
            }
        }
    }

    fun ensureVerified(t: Tweak) {
        val existing = runtimeStates[t.id]
        if (existing != null && existing.status != TweakStatus.UNKNOWN && System.currentTimeMillis() - existing.lastChecked < 120_000L) return
        if (!verifyQueued.add(t.id)) return
        if (existing == null) runtimeStates[t.id] = TweakRuntimeState(TweakStatus.UNKNOWN, "Checking current state…")
        verifyChannel.trySend(t)
    }

    fun refreshTweakVerification(t: Tweak) {
        scope.launch {
            runtimeStates[t.id] = TweakRuntimeState(TweakStatus.UNKNOWN, "Checking current state…")
            val check = container.engine.verify(t, isAdmin)
            runtimeStates[t.id] = TweakRuntimeState(check.status, check.detail, check.currentValue, System.currentTimeMillis())
        }
    }

    /** Live status shown on cards: combines the verification cache with Skeptical's applied backups. */
    fun statusFor(t: Tweak): TweakRuntimeState {
        val rt = runtimeStates[t.id] ?: TweakRuntimeState(TweakStatus.UNKNOWN, "Checking current state…")
        val applied = appliedRecords.containsKey(t.id)
        if (applied && (rt.status == TweakStatus.UNKNOWN || rt.status == TweakStatus.UNAVAILABLE)) {
            return TweakRuntimeState(
                TweakStatus.APPLIED,
                if (rt.status == TweakStatus.UNAVAILABLE && rt.detail.isNotBlank()) rt.detail else "Applied by Skeptical and backed up.",
                rt.currentValue.ifBlank { "Applied" },
                rt.lastChecked,
            )
        }
        return rt
    }

    // ================================================================ filtering

    // Memoized base filter result so recompositions reuse the sorted list instead of re-scanning 5,000+ tweaks.
    private var cacheSnapshot: CatalogSnapshot? = null
    private var cacheQuery: String = ""
    private var cacheCategory: TweakCategory? = null
    private var cacheRisk: RiskLevel? = null
    private var cacheCompat: CompatFilter? = null
    private var cacheSource: TweakSource? = null
    private var cacheSort: TweakSort? = null
    private var cacheScope: TweakScope? = null
    private var cacheExtra: Set<TweakCategory>? = null
    private var cacheFavorites: Set<String> = emptySet()
    private var cacheRecent: List<String> = emptyList()
    private var cacheApplied: Map<String, AppliedRecord> = emptyMap()
    private var cacheResult: List<Tweak> = emptyList()

    fun filteredTweaks(
        preset: ((Tweak) -> Boolean)? = null,
        scopeOverride: TweakScope? = null,
        extraCategories: Set<TweakCategory>? = null,
    ): List<Tweak> {
        val snap = catalogSnapshot ?: return emptyList()
        val effectiveScope = scopeOverride ?: scopeFilter
        val q = query.trim().lowercase()
        val compat = filterCompat
        val cat = filterCategory
        val risk = filterRisk
        val src = filterSource
        val favs = favoriteIds
        val recent = recentIds
        val applied = appliedRecords
        val srt = sort
        // Verification-dependent compat filters change as background checks finish, so they bypass the cache.
        val cacheable = compat != CompatFilter.AVAILABLE && compat != CompatFilter.UNAVAILABLE
        val hit = cacheable && cacheSnapshot === snap && cacheQuery == q && cacheCategory == cat && cacheRisk == risk &&
            cacheCompat == compat && cacheSource == src && cacheSort == srt && cacheScope == effectiveScope &&
            cacheExtra == extraCategories && cacheFavorites === favs && cacheRecent === recent && cacheApplied === applied
        val base: List<Tweak> = if (hit) cacheResult else {
            val terms = if (q.isEmpty()) emptyList() else q.split(Regex("\\s+")).filter { it.isNotEmpty() }
            val list = ArrayList<Tweak>(if (terms.isEmpty() && cat == null && risk == null && src == null && effectiveScope == TweakScope.ALL && extraCategories == null) snap.tweaks.size else 256)
            for (t in snap.tweaks) {
                if (extraCategories != null && t.category !in extraCategories) continue
                when (effectiveScope) {
                    TweakScope.ALL -> Unit
                    TweakScope.RECOMMENDED -> if (!t.recommended) continue
                    TweakScope.FAVORITES -> if (t.id !in favs) continue
                    TweakScope.RECENT -> if (t.id !in recent) continue
                    TweakScope.APPLIED -> if (t.id !in applied) continue
                }
                if (cat != null && t.category != cat) continue
                if (risk != null && t.risk != risk) continue
                if (src != null && t.source != src) continue
                when (compat) {
                    CompatFilter.ALL -> Unit
                    CompatFilter.NO_ADMIN -> if (t.requiresAdmin) continue
                    CompatFilter.NEEDS_ADMIN -> if (!(t.requiresAdmin && !isAdmin)) continue
                    CompatFilter.AVAILABLE -> if (runtimeStates[t.id]?.status == TweakStatus.UNAVAILABLE) continue
                    CompatFilter.UNAVAILABLE -> if (runtimeStates[t.id]?.status != TweakStatus.UNAVAILABLE) continue
                }
                if (terms.isNotEmpty()) {
                    val hay = searchIndex[t.id] ?: t.name.lowercase()
                    var all = true
                    for (term in terms) { if (!hay.contains(term)) { all = false; break } }
                    if (!all) continue
                }
                list.add(t)
            }
            when (srt) {
                TweakSort.RECOMMENDED -> list.sortWith(compareByDescending<Tweak> { it.recommended }.thenBy { it.risk.order }.thenBy { it.name.lowercase() })
                TweakSort.NAME -> list.sortBy { it.name.lowercase() }
                TweakSort.RISK -> list.sortWith(compareBy<Tweak> { it.risk.order }.thenBy { it.name.lowercase() })
                TweakSort.CATEGORY -> list.sortWith(compareBy<Tweak> { it.category.title }.thenBy { it.name.lowercase() })
                TweakSort.SOURCE -> list.sortWith(compareBy<Tweak> { it.source.ordinal }.thenBy { it.name.lowercase() })
                TweakSort.IMPACT -> list.sortWith(compareByDescending<Tweak> { it.impact.order }.thenBy { it.risk.order }.thenBy { it.name.lowercase() })
            }
            if (cacheable) {
                cacheSnapshot = snap
                cacheQuery = q
                cacheCategory = cat
                cacheRisk = risk
                cacheCompat = compat
                cacheSource = src
                cacheSort = srt
                cacheScope = effectiveScope
                cacheExtra = extraCategories
                cacheFavorites = favs
                cacheRecent = recent
                cacheApplied = applied
                cacheResult = list
            }
            list
        }
        return if (preset == null) base else base.filter(preset)
    }

    fun toggleSelected(id: String) {
        selectedIds = if (id in selectedIds) selectedIds - id else selectedIds + id
    }

    fun selectAll(tweaks: List<Tweak>) { selectedIds = selectedIds + tweaks.map { it.id } }

    fun clearSelection() { selectedIds = emptySet() }

    fun selectOnly(tweaks: List<Tweak>) { selectedIds = tweaks.map { it.id }.toSet() }

    // ================================================================ engine operations

    private fun reloadUserData() {
        val uid = user?.id ?: return
        scope.launch {
            try {
                val bundle = withContext(io) { loadBundle(uid) }
                favoriteIds = bundle.favorites
                recentIds = bundle.recent
                appliedRecords = bundle.applied
                activity = bundle.activity
                backups = bundle.backups
            } catch (t: Throwable) {
                AppLogger.warn("Could not reload user data", t)
            }
        }
    }

    fun createRestorePointNow(description: String) {
        scope.launch {
            val res = withContext(io) { container.maintenance.createRestorePoint(description) }
            toast(res.message, res.detail, if (res.ok) ToastKind.SUCCESS else ToastKind.ERROR)
        }
    }

    fun requestApply(t: Tweak) {
        if (t.requiresAdmin && !isAdmin) {
            toast("Administrator privileges required", "Restart Skeptical as administrator to apply this tweak.", ToastKind.WARNING)
            return
        }
        if (executingIds.containsKey(t.id) || batchRunning) return
        if (settings.confirmHighRisk && (t.risk == RiskLevel.HIGH || t.risk == RiskLevel.EXPERIMENTAL)) {
            askConfirm(
                ConfirmRequest(
                    title = "Apply ${t.risk.label.lowercase()} tweak?",
                    message = "\"${t.name}\" is classified as ${t.risk.label} risk.\n\n${t.description}\n\nA backup is always saved so you can revert it from Restore & Backups.",
                    confirmLabel = "Apply tweak",
                    danger = true,
                    showRestorePointOption = isAdmin,
                    restorePointDefault = settings.autoRestorePoint,
                    onConfirm = { rp -> performApply(t, rp) },
                )
            )
        } else {
            performApply(t, false)
        }
    }

    private fun performApply(t: Tweak, createRestorePoint: Boolean) {
        val uid = user?.id ?: return
        if (executingIds.containsKey(t.id)) return
        executingIds[t.id] = ExecutionAction.APPLY
        scope.launch {
            try {
                if (createRestorePoint) {
                    val rp = withContext(io) { container.maintenance.createRestorePoint("Skeptical: before ${t.name.take(40)}") }
                    if (!rp.ok) toast("Restore point was not created", rp.detail, ToastKind.WARNING)
                }
                val res = container.engine.apply(uid, t)
                handleSingleResult(t, res)
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Throwable) {
                toast("Could not apply: ${t.name}", e.message ?: e.javaClass.simpleName, ToastKind.ERROR)
            } finally {
                executingIds.remove(t.id)
            }
        }
    }

    private fun handleSingleResult(t: Tweak, res: ExecutionResult) {
        when (res.status) {
            ExecutionStatus.SUCCESS -> {
                appliedRecords = appliedRecords + (t.id to AppliedRecord(t.id, Format.isoNow(), res.backupId))
                runtimeStates[t.id] = TweakRuntimeState(TweakStatus.APPLIED, res.message.ifBlank { res.detail }.ifBlank { "Applied and verified." }, res.detail, System.currentTimeMillis())
                toast("Applied: ${t.name}", res.message, ToastKind.SUCCESS)
            }
            ExecutionStatus.CONFLICT, ExecutionStatus.FAILED -> {
                toast("Could not apply: ${t.name}", listOf(res.message, res.detail).filter { it.isNotBlank() }.joinToString(" "), ToastKind.ERROR)
            }
            ExecutionStatus.NEEDS_ADMIN -> {
                toast("Administrator privileges required", listOf(res.message, res.detail).filter { it.isNotBlank() }.joinToString(" "), ToastKind.WARNING)
            }
            ExecutionStatus.UNAVAILABLE -> {
                runtimeStates[t.id] = TweakRuntimeState(TweakStatus.UNAVAILABLE, res.message.ifBlank { "Not available on this PC." }, res.detail.ifBlank { "Unavailable" }, System.currentTimeMillis())
                toast("Not available: ${t.name}", listOf(res.message, res.detail).filter { it.isNotBlank() }.joinToString(" "), ToastKind.WARNING)
            }
            else -> toast("Not applied: ${t.name}", res.message, ToastKind.WARNING)
        }
        reloadUserData()
    }

    fun requestRevert(t: Tweak) {
        if (t.requiresAdmin && !isAdmin) {
            toast("Administrator privileges required", "Restart Skeptical as administrator to revert this tweak.", ToastKind.WARNING)
            return
        }
        if (executingIds.containsKey(t.id) || batchRunning) return
        performRevert(t)
    }

    private fun performRevert(t: Tweak) {
        val uid = user?.id ?: return
        executingIds[t.id] = ExecutionAction.REVERT
        scope.launch {
            try {
                val res = container.engine.revert(uid, t, t.id)
                handleRevertResult(t, t.id, res)
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Throwable) {
                toast("Could not revert: ${t.name}", e.message ?: e.javaClass.simpleName, ToastKind.ERROR)
            } finally {
                executingIds.remove(t.id)
            }
        }
    }

    private fun handleRevertResult(t: Tweak?, tweakId: String, res: ExecutionResult, resumeTweaks: List<Tweak> = emptyList()) {
        val name = t?.name ?: res.tweakName
        when (res.status) {
            ExecutionStatus.SUCCESS -> {
                appliedRecords = appliedRecords - tweakId
                runtimeStates[tweakId] = TweakRuntimeState(TweakStatus.UNKNOWN, "Refreshing current state…")
                toast("Reverted: $name", res.message, ToastKind.SUCCESS)
                if (t != null) scope.launch { delay(350); refreshTweakVerification(t) }
            }
            ExecutionStatus.NO_BACKUP -> toast("No backup to revert: $name", listOf(res.message, res.detail).filter { it.isNotBlank() }.joinToString(" "), ToastKind.WARNING)
            ExecutionStatus.NEEDS_ADMIN -> toast("Administrator privileges required", res.message, ToastKind.WARNING)
            else -> toast("Could not revert: $name", listOf(res.message, res.detail).filter { it.isNotBlank() }.joinToString(" "), ToastKind.ERROR)
        }
        reloadUserData()
    }

    fun openDetailById(id: String) {
        val t = tweakById(id) ?: return
        openDetail(t)
    }

    fun revertBackup(record: BackupRecord) {
        val uid = user?.id ?: return
        if (batchRunning) return
        val t = tweakById(record.tweakId)
        if (t == null) {
            toast("Tweak no longer available", "The tweak definition for '${record.tweakName}' is not in the current catalog (the device, adapter or app may have been removed).", ToastKind.WARNING)
            return
        }
        if (t.requiresAdmin && !isAdmin) {
            toast("Administrator privileges required", "Restart Skeptical as administrator to revert this backup.", ToastKind.WARNING)
            return
        }
        batchRunning = true
        batchTitle = "Reverting ${record.tweakName}"
        batchProgress = 0 to 1
        batchJob = scope.launch {
            try {
                val res = container.engine.revert(uid, t, record.tweakId, backupRecord = record)
                handleRevertResult(t, record.tweakId, res)
            } catch (ce: CancellationException) {
                throw ce
            } catch (e: Throwable) {
                toast("Could not revert backup", e.message ?: e.javaClass.simpleName, ToastKind.ERROR)
            } finally {
                batchRunning = false
                batchProgress = null
                reloadUserData()
            }
        }
    }

    // ================================================================ batch operations

    fun requestBulkApply(tweaks: List<Tweak>, title: String? = null) {
        if (tweaks.isEmpty() || batchRunning) return
        val adminCount = tweaks.count { it.requiresAdmin && !isAdmin }
        val highCount = tweaks.count { it.risk == RiskLevel.HIGH || it.risk == RiskLevel.EXPERIMENTAL }
        val label = title ?: "Apply ${tweaks.size} tweaks?"
        val msg = buildString {
            append("Skeptical will apply ${tweaks.size} tweak${if (tweaks.size == 1) "" else "s"} one by one, saving a backup before each change.")
            if (adminCount > 0) append("\n\n$adminCount need administrator privileges and will be skipped because Skeptical is not elevated.")
            if (highCount > 0) append("\n\n$highCount are classified High or Experimental risk. Read their details first.")
        }
        if (tweaks.size == 1 && highCount == 0 && adminCount == 0) {
            performApply(tweaks.first(), false)
            return
        }
        askConfirm(
            ConfirmRequest(
                title = label,
                message = msg,
                confirmLabel = "Apply ${tweaks.size} tweaks",
                danger = highCount > 0,
                showRestorePointOption = isAdmin && highCount > 0,
                restorePointDefault = settings.autoRestorePoint,
                onConfirm = { rp -> beginBatchApply(tweaks, title ?: "Bulk apply", rp) },
            )
        )
    }

    private fun beginBatchApply(tweaks: List<Tweak>, title: String, createRestorePoint: Boolean) {
        val uid = user?.id ?: return
        if (batchRunning) return
        batchRunning = true
        batchTitle = title
        batchProgress = 0 to tweaks.size
        batchJob = scope.launch {
            val results = ArrayList<ExecutionResult>()
            try {
                if (createRestorePoint) {
                    val rp = withContext(io) { container.maintenance.createRestorePoint("Skeptical: $title".take(60)) }
                    if (!rp.ok) toast("Restore point was not created", rp.detail, ToastKind.WARNING)
                }
                val collected = container.engine.applyBatch(uid, tweaks) { done, total, _ ->
                    batchProgress = done to total
                }
                results += collected
            } catch (ce: CancellationException) {
                toast("Batch cancelled", "Processed items stay applied and backed up; remaining items were not processed.", ToastKind.INFO)
            } catch (e: Throwable) {
                toast("Batch failed", e.message ?: e.javaClass.simpleName, ToastKind.ERROR)
            } finally {
                batchRunning = false
                batchProgress = null
                if (results.isNotEmpty()) batchSummary = BatchSummary(title, results)
                reloadUserData()
            }
        }
    }

    fun requestBulkRevert(tweaks: List<Tweak>, title: String? = null) {
        if (tweaks.isEmpty() || batchRunning) return
        val withBackup = tweaks.filter { appliedRecords.containsKey(it.id) }
        if (withBackup.isEmpty()) {
            toast("Nothing to revert", "None of the selected tweaks has an applied backup.", ToastKind.INFO)
            return
        }
        val missing = tweaks.size - withBackup.size
        askConfirm(
            ConfirmRequest(
                title = title ?: "Revert ${withBackup.size} tweak${if (withBackup.size == 1) "" else "s"}?",
                message = "Skeptical will restore the previous state saved for ${withBackup.size} tweak${if (withBackup.size == 1) "" else "s"}." +
                    if (missing > 0) " $missing selected tweak${if (missing == 1) " has" else "s have"} no backup and will be skipped." else "",
                confirmLabel = "Revert ${withBackup.size}",
                danger = true,
                onConfirm = { beginBatchRevert(withBackup, title ?: "Bulk revert") },
            )
        )
    }

    private fun beginBatchRevert(tweaks: List<Tweak>, title: String) {
        val uid = user?.id ?: return
        if (batchRunning) return
        batchRunning = true
        batchTitle = title
        batchProgress = 0 to tweaks.size
        batchJob = scope.launch {
            val results = ArrayList<ExecutionResult>()
            try {
                val collected = container.engine.revertBatch(uid, tweaks) { done, total, _ ->
                    batchProgress = done to total
                }
                results += collected
            } catch (ce: CancellationException) {
                toast("Batch cancelled", "Processed items were reverted; remaining items were not processed.", ToastKind.INFO)
            } catch (e: Throwable) {
                toast("Batch failed", e.message ?: e.javaClass.simpleName, ToastKind.ERROR)
            } finally {
                batchRunning = false
                batchProgress = null
                if (results.isNotEmpty()) batchSummary = BatchSummary(title, results)
                reloadUserData()
            }
        }
    }

    fun cancelBatch() {
        batchJob?.cancel()
    }

    fun applySelected() {
        val list = selectedIds.mapNotNull { container.catalogById[it] }
        selectedIds = emptySet()
        requestBulkApply(list)
    }

    fun revertSelected() {
        val list = selectedIds.mapNotNull { container.catalogById[it] }
        selectedIds = emptySet()
        requestBulkRevert(list)
    }

    fun requestRevertAllApplied() {
        val count = appliedRecords.size
        if (count == 0 || batchRunning) {
            if (count == 0) toast("Nothing to restore", "No tweaks are currently applied through Skeptical.", ToastKind.INFO)
            return
        }
        askConfirm(
            ConfirmRequest(
                title = "Revert all applied tweaks?",
                message = "This restores the saved previous state for all $count tweak${if (count == 1) "" else "s"} currently applied by this account. It is the full application restore.",
                confirmLabel = "Revert all ($count)",
                danger = true,
                onConfirm = { beginRevertAll() },
            )
        )
    }

    private fun beginRevertAll() {
        val uid = user?.id ?: return
        val total = appliedRecords.size
        if (total == 0 || batchRunning) return
        batchRunning = true
        batchTitle = "Full restore"
        batchProgress = 0 to total
        batchJob = scope.launch {
            val results = ArrayList<ExecutionResult>()
            try {
                val collected = container.engine.revertAllApplied(uid) { done, all, _ ->
                    batchProgress = done to all
                }
                results += collected
            } catch (ce: CancellationException) {
                toast("Full restore cancelled", "Processed tweaks were reverted; remaining tweaks stay applied.", ToastKind.INFO)
            } catch (e: Throwable) {
                toast("Full restore failed", e.message ?: e.javaClass.simpleName, ToastKind.ERROR)
            } finally {
                batchRunning = false
                batchProgress = null
                if (results.isNotEmpty()) batchSummary = BatchSummary("Full restore", results)
                reloadUserData()
            }
        }
    }

    fun dismissBatchSummary() { batchSummary = null }

    // ================================================================ debloat everything

    fun openDebloatEverything() {
        if (batchRunning) return
        refreshPrograms()
        debloatWizardOpen = true
    }

    fun closeDebloatEverything() { debloatWizardOpen = false }

    fun dismissDebloatReport() { debloatReport = null }

    /** Runs the confirmed Debloat Everything selection one item at a time with verification. */
    fun startDebloatEverything(selected: List<DebloatCandidate>, createRestorePoint: Boolean) {
        val uid = user?.id ?: return
        if (batchRunning || selected.isEmpty()) return
        debloatWizardOpen = false
        batchRunning = true
        batchTitle = "Debloat Everything"
        batchProgress = 0 to selected.size
        debloatProgressText = "Preparing the selected operations…"
        batchJob = scope.launch {
            val outcomes = ArrayList<DebloatOutcome>(selected.size)
            var restoreNote = ""
            try {
                if (createRestorePoint) {
                    if (isAdmin) {
                        val rp = withContext(io) { container.maintenance.createRestorePoint("Skeptical: Debloat Everything") }
                        restoreNote = if (rp.ok) "Windows restore point created." else "Restore point was not created: ${listOf(rp.message, rp.detail).filter { it.isNotBlank() }.joinToString(" ")}"
                        if (!rp.ok) toast("Restore point was not created", rp.detail.ifBlank { rp.message }, ToastKind.WARNING)
                    } else {
                        restoreNote = "Windows restore point skipped: Skeptical is not running as administrator."
                    }
                }
                for ((index, c) in selected.withIndex()) {
                    if (!currentCoroutineContext().isActive) {
                        for (rest in selected.drop(index)) {
                            outcomes += DebloatOutcome(rest.key, rest.title, rest.kind, DebloatService.STATUS_CANCELLED, "Cancelled before this item was processed.")
                        }
                        break
                    }
                    debloatProgressText = "Processing ${index + 1} of ${selected.size}: ${c.title}"
                    try {
                        if (c.tweak != null) {
                            val res = container.engine.apply(uid, c.tweak)
                            val status = when (res.status) {
                                ExecutionStatus.SUCCESS -> DebloatService.STATUS_SUCCESS
                                ExecutionStatus.UNAVAILABLE, ExecutionStatus.NEEDS_ADMIN, ExecutionStatus.SKIPPED -> DebloatService.STATUS_SKIPPED
                                else -> DebloatService.STATUS_FAILED
                            }
                            val ok = res.status == ExecutionStatus.SUCCESS
                            val message = if (ok && res.backupId == null) "Already in the requested state. No change was needed." else res.message
                            outcomes += DebloatOutcome(c.key, c.title, c.kind, status, message, res.detail, c.tweak.id, ok, ok && res.backupId != null)
                        } else if (c.target != null) {
                            val res = withContext(io) { RemovalService.forceDelete(c.target) }
                            val status = when {
                                res.ok -> DebloatService.STATUS_SUCCESS
                                res.needsAdmin -> DebloatService.STATUS_SKIPPED
                                else -> DebloatService.STATUS_FAILED
                            }
                            outcomes += DebloatOutcome(c.key, c.title, c.kind, status, res.message, res.detail, null, res.ok, false)
                        }
                    } catch (ce: CancellationException) {
                        outcomes += DebloatOutcome(c.key, c.title, c.kind, DebloatService.STATUS_CANCELLED, "Cancelled before this item finished.")
                        for (rest in selected.drop(index + 1)) {
                            outcomes += DebloatOutcome(rest.key, rest.title, rest.kind, DebloatService.STATUS_CANCELLED, "Cancelled before this item was processed.")
                        }
                        throw ce
                    } catch (t: Throwable) {
                        val why = ErrorTranslator.explain(t.message ?: t.javaClass.simpleName)
                        outcomes += DebloatOutcome(c.key, c.title, c.kind, DebloatService.STATUS_FAILED, "The operation failed unexpectedly: $why")
                    } finally {
                        batchProgress = (index + 1) to selected.size
                    }
                }
            } catch (ce: CancellationException) {
                toast("Debloat Everything cancelled", "Items already processed stay as they are. The remaining items were skipped.", ToastKind.INFO)
            } catch (e: Throwable) {
                toast("Debloat Everything failed", ErrorTranslator.explain(e.message ?: e.javaClass.simpleName), ToastKind.ERROR)
            } finally {
                batchRunning = false
                batchProgress = null
                debloatProgressText = ""
                if (outcomes.isNotEmpty()) debloatReport = DebloatReport(outcomes, restoreNote)
                if (outcomes.any { it.ok && it.kind != BloatKind.PROGRAM }) {
                    forceDeletedIds = forceDeletedIds + outcomes.filter { it.ok && it.kind == BloatKind.PROGRAM }.map { it.key }
                    reloadCatalog()
                }
                reloadUserData()
            }
        }
    }

    /** Reverts every reversible change made by the last Debloat Everything run. */
    fun revertDebloatApplied(report: DebloatReport) {
        val tweaks = report.revertableTweakIds.mapNotNull { container.catalogById[it] }
        debloatReport = null
        if (tweaks.isEmpty()) {
            toast("Nothing to revert", "No item in this Debloat Everything run has a reversible backup.", ToastKind.INFO)
            return
        }
        requestBulkRevert(tweaks, "Revert Debloat Everything")
    }

    /** Writes activity, recent application log lines and backup metadata to a text file. */
    fun exportLogs() {
        scope.launch {
            val file = withContext(io) {
                try {
                    val target = AppPaths.dataDir.resolve("skeptical-log-export-${System.currentTimeMillis()}.txt")
                    val sb = StringBuilder()
                    sb.appendLine("Skeptical activity and log export")
                    sb.appendLine("Generated: ${Format.isoNow()}")
                    sb.appendLine("Account: ${user?.email ?: "not signed in"}")
                    sb.appendLine("App version: 1.0.0")
                    sb.appendLine()
                    sb.appendLine("== Activity (${activity.size} recent entries) ==")
                    activity.forEach { a ->
                        sb.appendLine("${a.createdAt} | ${a.kind} | ${if (a.success) "OK" else "FAILED"} | ${a.title} | ${a.detail}")
                    }
                    sb.appendLine()
                    sb.appendLine("== Backups (${backups.size}) ==")
                    backups.forEach { b ->
                        sb.appendLine("#${b.id} | ${b.createdAt} | ${b.status} | ${b.action} | ${b.tweakId} | ${b.tweakName} | ${b.description}")
                    }
                    sb.appendLine()
                    sb.appendLine("== Application log (${AppLogger.recent().size} recent lines) ==")
                    AppLogger.recent().forEach { line -> sb.appendLine("${line.time} [${line.level.label}] ${line.message}") }
                    Files.writeString(target, sb.toString())
                    target.toAbsolutePath().toString()
                } catch (t: Throwable) {
                    AppLogger.warn("Log export failed", t)
                    null
                }
            }
            if (file != null) toast("Logs exported", file, ToastKind.SUCCESS)
            else toast("Log export failed", "Could not write the export file. Check free disk space in the Skeptical data folder.", ToastKind.ERROR)
        }
    }
}
