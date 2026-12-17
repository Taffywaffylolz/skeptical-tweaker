package com.skeptical

import com.skeptical.auth.AuthService
import com.skeptical.auth.CloudAuthClient
import com.skeptical.db.BackupRepository
import com.skeptical.db.Database
import com.skeptical.db.SettingsRepository
import com.skeptical.db.TweakStateRepository
import com.skeptical.engine.TweakEngine
import com.skeptical.models.HostDiscovery
import com.skeptical.models.Tweak
import com.skeptical.services.GameService
import com.skeptical.services.MaintenanceService
import com.skeptical.services.NetworkDiagnosticsService
import com.skeptical.services.PowerPlanService
import com.skeptical.services.SystemInfoService
import com.skeptical.services.SystemMonitorService
import com.skeptical.tweaks.CatalogAssembler
import com.skeptical.tweaks.CatalogSnapshot
import com.skeptical.tweaks.RemoteCatalog
import com.skeptical.tweaks.RemoteCatalogClient
import com.skeptical.util.AppLogger
import com.skeptical.winapi.AdminUtils
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

/** Simple manual dependency container for the whole application. */
class AppContainer {
    val database: Database by lazy { Database() }
    val authService: AuthService by lazy { AuthService(database) }
    /** Hosted login/register client; disabled (local auth) when no server URL is configured. */
    val cloudAuth: CloudAuthClient by lazy { CloudAuthClient.fromConfig() }
    /** Hosted live tweak catalog client (same service as auth by default). */
    val catalogApi: RemoteCatalogClient by lazy { RemoteCatalogClient.fromConfig() }
    val settingsRepo: SettingsRepository by lazy { SettingsRepository(database) }
    val stateRepo: TweakStateRepository by lazy { TweakStateRepository(database) }
    val backupRepo: BackupRepository by lazy { BackupRepository(database) }

    private val catalogLock = Any()
    @Volatile var catalogSnapshot: CatalogSnapshot? = null
        private set
    @Volatile var catalogById: Map<String, Tweak> = emptyMap()
        private set

    val isAdmin: Boolean = AdminUtils.isAdmin()

    val engine: TweakEngine by lazy {
        TweakEngine(
            stateRepo = stateRepo,
            backupRepo = backupRepo,
            adminProvider = { AdminUtils.isAdmin() },
            catalogLookup = { id -> catalogById[id] },
        )
    }

    val monitor: SystemMonitorService by lazy {
        SystemMonitorService { catalogSnapshot?.discovery ?: HostDiscovery() }
    }
    val systemInfo: SystemInfoService by lazy { SystemInfoService(monitor) }
    val networkDiagnostics: NetworkDiagnosticsService by lazy { NetworkDiagnosticsService() }
    val maintenance: MaintenanceService by lazy { MaintenanceService() }
    val powerPlans: PowerPlanService by lazy { PowerPlanService { monitor.invalidatePowerPlan() } }
    val games: GameService by lazy { GameService() }

    fun loadCatalog(force: Boolean = false): CatalogSnapshot {
        synchronized(catalogLock) {
            if (!force) catalogSnapshot?.let { return it }
            val remote = RemoteCatalog.ensureCacheLoaded()
            val snapshot = CatalogAssembler.buildFromLiveDiscovery(remote)
            catalogById = snapshot.tweaks.associateBy { it.id }
            catalogSnapshot = snapshot
            val live = remote?.let { " + live catalog v${it.version}" }.orEmpty()
            AppLogger.info("Catalog loaded: ${snapshot.total} tweaks (${snapshot.duplicatesRemoved} duplicates removed)$live")
            return snapshot
        }
    }

    suspend fun loadCatalogAsync(force: Boolean = false): CatalogSnapshot = withContext(Dispatchers.IO) {
        loadCatalog(force)
    }

    /** Downloads the live catalog if it changed. Never throws; network errors are returned. */
    suspend fun refreshCatalogFromApi(): RemoteCatalogClient.FetchResult = withContext(Dispatchers.IO) {
        RemoteCatalog.ensureCacheLoaded()
        catalogApi.fetch()
    }
}
