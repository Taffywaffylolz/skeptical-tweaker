package com.skeptical.services

import com.skeptical.util.AppLogger
import com.skeptical.util.AppPaths

/** Opens built-in Windows tools and Skeptical folders on request. Nothing runs automatically. */
object SystemActionsService {
    private fun openUri(uri: String): ActionResult {
        return try {
            ProcessBuilder("cmd.exe", "/c", "start", "", uri).start()
            ActionResult(true, "Opened $uri")
        } catch (t: Throwable) {
            AppLogger.warn("Could not open $uri", t)
            ActionResult(false, "Could not open $uri.", t.message ?: t.javaClass.simpleName)
        }
    }

    fun openTaskManager(): ActionResult = openUri("taskmgr.exe")
    fun openDeviceManager(): ActionResult = openUri("devmgmt.msc")
    fun openServices(): ActionResult = openUri("services.msc")
    fun openControlPanel(): ActionResult = openUri("control.exe")
    fun openWindowsUpdate(): ActionResult = openUri("ms-settings:windowsupdate")
    fun openDisplaySettings(): ActionResult = openUri("ms-settings:display")
    fun openGraphicsSettings(): ActionResult = openUri("ms-settings:display-advancedgraphics")
    fun openSoundSettings(): ActionResult = openUri("ms-settings:sound")
    fun openPowerSettings(): ActionResult = openUri("ms-settings:powersettings")
    fun openStartupSettings(): ActionResult = openUri("ms-settings:startupapps")
    fun openDiskManagement(): ActionResult = openUri("diskmgmt.msc")
    fun openSystemProtection(): ActionResult = openUri("SystemPropertiesProtection.exe")
    fun openSystemProperties(): ActionResult = openUri("SystemPropertiesAbout.exe")
    fun openOptionalFeatures(): ActionResult = openUri("optionalfeatures.exe")
    fun openInstalledApps(): ActionResult = openUri("ms-settings:appsfeatures")
    fun openSoundControlPanel(): ActionResult = openUri("mmsys.cpl")
    fun openMouseSettings(): ActionResult = openUri("main.cpl")
    fun openAdaptersFolder(): ActionResult = openUri("ncpa.cpl")

    fun openPath(path: java.nio.file.Path): ActionResult {
        return try {
            if (!java.nio.file.Files.exists(path)) java.nio.file.Files.createDirectories(path)
            ProcessBuilder("explorer.exe", path.toAbsolutePath().toString()).start()
            ActionResult(true, "Opened ${path.toAbsolutePath()}")
        } catch (t: Throwable) {
            ActionResult(false, "Could not open ${path.toAbsolutePath()}.", t.message ?: t.javaClass.simpleName)
        }
    }

    fun openLogFolder(): ActionResult = openPath(AppPaths.logDir)
    fun openBackupFolder(): ActionResult = openPath(AppPaths.backupDir)
    fun openDataFolder(): ActionResult = openPath(AppPaths.baseDir)

    fun openUrl(url: String): ActionResult = openUri(url)
}
