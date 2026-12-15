package com.skeptical.tweaks

import com.skeptical.models.GameInfo
import com.skeptical.models.GameProfileSpec
import com.skeptical.models.ImpactLevel
import com.skeptical.models.RiskLevel
import com.skeptical.models.Tweak
import com.skeptical.models.TweakCategory
import com.skeptical.models.TweakSource

object GameCatalog {
    val games: List<GameInfo> = listOf(
        GameInfo("fortnite", "Fortnite", listOf("FortniteClient-Win64-Shipping.exe"), listOf("Epic Games\\Fortnite", "FortniteGame\\Binaries\\Win64"), "Battle Royale"),
        GameInfo("valorant", "Valorant", listOf("VALORANT-Win64-Shipping.exe"), listOf("Riot Games\\VALORANT", "VALORANT\\live"), "Tactical Shooter"),
        GameInfo("cs2", "Counter-Strike 2", listOf("cs2.exe"), listOf("Counter-Strike Global Offensive\\game\\bin\\win64", "steamapps\\common\\Counter-Strike Global Offensive"), "Tactical Shooter"),
        GameInfo("roblox", "Roblox", listOf("RobloxPlayerBeta.exe"), listOf("Roblox\\Versions"), "Sandbox"),
        GameInfo("minecraft", "Minecraft", listOf("MinecraftLauncher.exe", "Minecraft.Windows.exe"), listOf(".minecraft", "Minecraft Launcher", "Minecraft for Windows"), "Sandbox"),
        GameInfo("apex", "Apex Legends", listOf("r5apex.exe"), listOf("Apex Legends", "EA Games\\Apex"), "Battle Royale"),
        GameInfo("cod", "Call of Duty", listOf("cod.exe", "ModernWarfare.exe", "BlackOps6.exe", "MW2.exe"), listOf("Call of Duty", "Battle.net\\Call of Duty", "steamapps\\common\\Call of Duty"), "First-Person Shooter"),
        GameInfo("overwatch2", "Overwatch 2", listOf("Overwatch.exe"), listOf("Overwatch", "Battle.net\\Overwatch"), "Hero Shooter"),
        GameInfo("rocketleague", "Rocket League", listOf("RocketLeague.exe"), listOf("Rocket League", "Epic Games\\RocketLeague"), "Sports"),
    )
}

object GameTweaks {
    fun tweaks(): List<Tweak> {
        val out = ArrayList<Tweak>()
        for (game in GameCatalog.games) {
            for (exe in game.executables.take(if (game.id == "minecraft") 1 else 2)) {
                out += gpuPreference(game, exe)
                out += fullscreenOptimizations(game, exe)
                out += highDpi(game, exe)
            }
        }
        return out
    }

    private fun highDpi(game: GameInfo, exe: String): Tweak = Tweak(
        id = "game.${game.id}.dpi.${StaticTweakFactory.safeId(exe, 30)}",
        name = "Disable display scaling for ${game.name}",
        description = "Add the HIGHDPIAWARE compatibility flag for ${game.name} ($exe).",
        category = TweakCategory.GAMING_PERFORMANCE,
        explanation = "Adds '~ HIGHDPIAWARE' for ${game.name} ($exe) under HKCU\\\\Software\\\\Microsoft\\\\Windows NT\\\\CurrentVersion\\\\AppCompatFlags\\\\Layers. " +
            "On displays scaled above 100% in Windows Settings, this tells Windows that the game handles high-DPI displays itself instead of bitmap-stretching the image, which can remove blur in menus or rendering. " +
            "UI elements may appear smaller on a high-resolution screen with high scaling. On a 100% scaled display the flag usually has no effect. Monitor output sharpness is unchanged. " +
            "No game files or anti-cheat software are touched. Revert removes the flag or restores the previous value.",
        benefits = listOf("Avoids blurry DPI stretching on scaled displays", "Per-game setting that only affects the selected executable", "Revert restores the previous compatibility flags"),
        requirements = listOf("Detected game executable", "Display scaling above 100% for a visible effect"),
        risk = RiskLevel.LOW,
        requiresAdmin = false,
        spec = GameProfileSpec(game.id, game.name, exe, "high_dpi", stringValue = "~ HIGHDPIAWARE"),
        source = TweakSource.GAME,
        impact = ImpactLevel.NONE,
        recommended = false,
        defaultConfig = "Windows display scaling behaviour (no HIGHDPIAWARE flag)",
        tags = listOf("game", "display", "dpi", "scaling", game.id, exe.lowercase()),
    )

    private fun gpuPreference(game: GameInfo, exe: String): Tweak = Tweak(
        id = "game.${game.id}.gpu.${StaticTweakFactory.safeId(exe, 30)}",
        name = "Prefer high-performance GPU for ${game.name}",
        description = "Set the Windows graphics preference for ${game.name} to High performance.",
        category = TweakCategory.GAMING_PERFORMANCE,
        explanation = "Adds a per-app GPU preference for ${game.name} ($exe) in HKCU\\Software\\Microsoft\\DirectX\\UserGpuPreferences with GpuPreference=2 (High performance). " +
            "On laptops and desktops with two GPUs, Windows will ask the discrete GPU to render the game. On a system with one GPU this setting has no effect. " +
            "Skeptical never changes anti-cheat software, game files or game security settings. The tweak is available only when the game executable is detected. Revert removes the preference (or restores the earlier value).",
        benefits = listOf("Requests the discrete GPU on hybrid-graphics systems", "Uses a documented Windows graphics preference", "No game files or anti-cheat software are touched"),
        requirements = listOf("Detected game executable", "Windows 10 2004 or newer for full effect"),
        risk = RiskLevel.LOW,
        requiresAdmin = false,
        spec = GameProfileSpec(game.id, game.name, exe, "gpu_preference", stringValue = "GpuPreference=2;"),
        source = TweakSource.GAME,
        impact = ImpactLevel.MEDIUM,
        recommended = true,
        defaultConfig = "Let Windows decide (usually the power-saving GPU on hybrid systems)",
        tags = listOf("game", "gpu", game.id, exe.lowercase()),
    )

    private fun fullscreenOptimizations(game: GameInfo, exe: String): Tweak = Tweak(
        id = "game.${game.id}.fso.${StaticTweakFactory.safeId(exe, 30)}",
        name = "Disable fullscreen optimizations for ${game.name}",
        description = "Ask Windows to bypass fullscreen optimizations for ${game.name} ($exe).",
        category = TweakCategory.GAMING_PERFORMANCE,
        explanation = "Adds the DISABLEDXMAXIMIZEDWINDOWEDMODE compatibility flag for the ${game.name} executable ($exe) under HKCU\\Software\\Microsoft\\Windows NT\\CurrentVersion\\AppCompatFlags\\Layers. " +
            "This asks Windows to let the game use exclusive fullscreen instead of the fullscreen-optimization path. Results vary by game and driver: some games gain smoother frame pacing, others show no change or worse alt-tab behaviour. " +
            "No anti-cheat or game-protection software is modified. Revert removes the flag or restores the previous value.",
        benefits = listOf("Lets the game request exclusive fullscreen", "Can improve frame pacing in some titles", "Easily reversible; no game files are edited"),
        requirements = listOf("Detected game executable"),
        risk = RiskLevel.LOW,
        requiresAdmin = false,
        spec = GameProfileSpec(game.id, game.name, exe, "disable_fso", stringValue = "~ DISABLEDXMAXIMIZEDWINDOWEDMODE"),
        source = TweakSource.GAME,
        impact = ImpactLevel.LOW,
        recommended = false,
        defaultConfig = "Fullscreen optimizations enabled by Windows",
        tags = listOf("game", "fullscreen", game.id, exe.lowercase()),
    )
}
