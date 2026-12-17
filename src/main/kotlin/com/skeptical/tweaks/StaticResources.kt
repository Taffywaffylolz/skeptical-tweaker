package com.skeptical.tweaks

import com.skeptical.util.AppJson
import kotlinx.serialization.Serializable

object StaticResources {
    @Serializable
    data class ServiceDto(
        val name: String,
        val displayName: String,
        val defaultStart: String = "Manual",
        val description: String = "",
        val onHost: Boolean = false,
    )

    @Serializable
    data class TaskDto(val taskPath: String, val taskName: String)

    @Serializable
    data class LogDto(val logName: String, val logType: String = "", val maxSizeBytes: Long = 0, val isEnabled: Boolean = true)

    @Serializable
    data class FeatureDto(val featureName: String, val state: String = "Disabled")

    @Serializable
    data class CapabilityDto(val capabilityName: String, val state: String = "NotPresent", val installed: Boolean = false)

    @Serializable
    data class AppxDto(val packageName: String, val packageFullName: String = "", val allUsers: Boolean = false)

    val services: List<ServiceDto> by lazy {
        merge(
            load("catalog/services.json", kotlinx.serialization.builtins.ListSerializer(ServiceDto.serializer())),
            UniversalCatalog.services,
        ) { it.name.lowercase() }
    }
    val tasks: List<TaskDto> by lazy {
        merge(
            load("catalog/tasks.json", kotlinx.serialization.builtins.ListSerializer(TaskDto.serializer())),
            UniversalCatalog.tasks,
        ) { (it.taskPath + it.taskName).lowercase() }
    }
    val logs: List<LogDto> by lazy {
        val base = load("catalog/logs.json", kotlinx.serialization.builtins.ListSerializer(LogDto.serializer()))
        val universal = load("catalog/logs-universal.json", kotlinx.serialization.builtins.ListSerializer(LogDto.serializer()))
        merge(merge(base, universal) { it.logName.lowercase() }, UniversalCatalog.logs) { it.logName.lowercase() }
    }
    val features: List<FeatureDto> by lazy {
        merge(
            load("catalog/features.json", kotlinx.serialization.builtins.ListSerializer(FeatureDto.serializer())),
            UniversalCatalog.features,
        ) { it.featureName.lowercase() }
    }
    val capabilities: List<CapabilityDto> by lazy { load("catalog/capabilities.json", kotlinx.serialization.builtins.ListSerializer(CapabilityDto.serializer())) }
    val appx: List<AppxDto> by lazy { load("catalog/appx.json", kotlinx.serialization.builtins.ListSerializer(AppxDto.serializer())) }

    private fun <T> merge(base: List<T>, extra: List<T>, key: (T) -> String): List<T> {
        val seen = HashSet<String>()
        val out = ArrayList<T>(base.size + extra.size)
        for (item in base) if (seen.add(key(item))) out.add(item)
        for (item in extra) if (seen.add(key(item))) out.add(item)
        return out
    }

    fun readText(path: String): String? {
        return try {
            StaticResources::class.java.classLoader.getResourceAsStream(path)?.bufferedReader(Charsets.UTF_8)?.use { it.readText() }
        } catch (_: Throwable) {
            null
        }
    }

    private fun <T> load(path: String, serializer: kotlinx.serialization.KSerializer<T>): T {
        val text = readText(path) ?: return emptyList<T>() as T
        return try {
            AppJson.decodeFromString(serializer, text)
        } catch (_: Throwable) {
            @Suppress("UNCHECKED_CAST")
            emptyList<T>() as T
        }
    }
}
