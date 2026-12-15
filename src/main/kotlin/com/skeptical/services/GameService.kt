package com.skeptical.services

import com.skeptical.engine.GameLocator
import com.skeptical.models.GameInfo
import com.skeptical.models.Tweak
import com.skeptical.tweaks.GameCatalog
import com.skeptical.tweaks.GameTweaks
import kotlinx.coroutines.Dispatchers
import kotlinx.coroutines.withContext

data class DetectedGame(
    val game: GameInfo,
    val executable: String?,
    val executablePath: String?,
    val tweaks: List<Tweak>,
) {
    val installed: Boolean get() = executablePath != null
}

/** Detects installed games from their real install locations and links their per-game tweaks. */
class GameService {
    @Volatile private var cached: List<DetectedGame>? = null

    suspend fun detectGames(refresh: Boolean = false): List<DetectedGame> = withContext(Dispatchers.IO) {
        cached?.let { if (!refresh) return@withContext it }
        val allTweaks = GameTweaks.tweaks()
        val result = GameCatalog.games.map { game ->
            var foundExe: String? = null
            var foundPath: String? = null
            for (exe in game.executables) {
                val path = GameLocator.findExecutable(game.id, exe)
                if (path != null) {
                    foundExe = exe
                    foundPath = path
                    break
                }
            }
            val relevant = allTweaks.filter { t ->
                val spec = t.spec as com.skeptical.models.GameProfileSpec
                spec.gameId == game.id && (foundExe == null || spec.exeName.equals(foundExe, true))
            }
            DetectedGame(game, foundExe, foundPath, relevant)
        }
        cached = result
        result
    }

    fun clearCache() { cached = null }
}
