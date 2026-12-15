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

    val services: List<ServiceDto> by lazy { load("catalog/services.json", kotlinx.serialization.builtins.ListSerializer(ServiceDto.serializer())) }
    val tasks: List<TaskDto> by lazy { load("catalog/tasks.json", kotlinx.serialization.builtins.ListSerializer(TaskDto.serializer())) }
    val logs: List<LogDto> by lazy { load("catalog/logs.json", kotlinx.serialization.builtins.ListSerializer(LogDto.serializer())) }
    val features: List<FeatureDto> by lazy { load("catalog/features.json", kotlinx.serialization.builtins.ListSerializer(FeatureDto.serializer())) }
    val capabilities: List<CapabilityDto> by lazy { load("catalog/capabilities.json", kotlinx.serialization.builtins.ListSerializer(CapabilityDto.serializer())) }
    val appx: List<AppxDto> by lazy { load("catalog/appx.json", kotlinx.serialization.builtins.ListSerializer(AppxDto.serializer())) }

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
