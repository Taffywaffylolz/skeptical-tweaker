package com.skeptical.services

import com.skeptical.util.AppJson
import com.skeptical.util.PowerShell
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.longOrNull

/** Runs a PowerShell expression that returns objects and parses the JSON output as a list. */
internal fun psJsonObjects(expression: String, timeoutSeconds: Long = 20): List<JsonObject> {
    val script = "\$ProgressPreference='SilentlyContinue'; \$ErrorActionPreference='SilentlyContinue'; " +
        "try { @($expression) | ConvertTo-Json -Depth 5 -Compress } catch { }"
    val res = PowerShell.run(script, timeoutSeconds)
    if (res.output.isBlank()) return emptyList()
    val line = res.output.lines().firstOrNull { it.trim().startsWith("[") || it.trim().startsWith("{") } ?: return emptyList()
    return try {
        when (val el = AppJson.parseToJsonElement(line.trim())) {
            is JsonArray -> el.mapNotNull { it as? JsonObject }
            is JsonObject -> listOf(el)
            else -> emptyList()
        }
    } catch (_: Throwable) {
        emptyList()
    }
}

internal fun JsonObject.text(name: String): String = when (val v = this[name]) {
    null, is JsonNull -> ""
    is JsonPrimitive -> v.contentOrNull ?: ""
    else -> v.toString()
}

internal fun JsonObject.number(name: String): Long = when (val v = this[name]) {
    null, is JsonNull -> 0L
    is JsonPrimitive -> v.longOrNull ?: v.contentOrNull?.trim()?.toDoubleOrNull()?.toLong() ?: 0L
    else -> 0L
}

internal fun JsonObject.flag(name: String): Boolean = when (val v = this[name]) {
    null, is JsonNull -> false
    is JsonPrimitive -> v.booleanOrNull ?: (v.contentOrNull?.lowercase() in listOf("true", "1", "yes"))
    else -> false
}

internal fun parsePsDate(text: String): String {
    if (text.isBlank()) return ""
    // PowerShell serializes dates as "/Date(1700000000000)/"
    val regex = Regex("/Date\\((-?\\d+)")
    val match = regex.find(text)
    if (match != null) {
        val millis = match.groupValues[1].toLongOrNull() ?: return text.take(10)
        return com.skeptical.util.Format.dateTime(millis).substringBefore(",")
    }
    return text.take(10)
}

internal fun JsonElement?.primitiveText(): String = when (this) {
    null, is JsonNull -> ""
    is JsonPrimitive -> this.contentOrNull ?: ""
    else -> this.toString()
}
