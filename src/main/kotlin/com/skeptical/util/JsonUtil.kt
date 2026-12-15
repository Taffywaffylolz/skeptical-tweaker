package com.skeptical.util

import kotlinx.serialization.json.Json
import kotlinx.serialization.json.JsonArray
import kotlinx.serialization.json.JsonElement
import kotlinx.serialization.json.JsonNull
import kotlinx.serialization.json.JsonObject
import kotlinx.serialization.json.JsonPrimitive
import kotlinx.serialization.json.booleanOrNull
import kotlinx.serialization.json.contentOrNull
import kotlinx.serialization.json.doubleOrNull
import kotlinx.serialization.json.intOrNull
import kotlinx.serialization.json.longOrNull

val AppJson = Json {
    ignoreUnknownKeys = true
    isLenient = true
    coerceInputValues = true
    encodeDefaults = true
    prettyPrint = false
}

fun JsonElement?.asArray(): List<JsonElement> = when (this) {
    null, is JsonNull -> emptyList()
    is JsonArray -> this.toList()
    is JsonObject -> listOf(this)
    else -> emptyList()
}

fun JsonElement?.obj(): JsonObject? = this as? JsonObject

fun JsonObject.str(name: String): String = this[name].stringOrEmpty()

fun JsonElement?.stringOrEmpty(): String = when (this) {
    null, is JsonNull -> ""
    is JsonPrimitive -> contentOrNull ?: ""
    else -> toString()
}

fun JsonObject.int(name: String, default: Int = 0): Int = when (val v = this[name]) {
    null, is JsonNull -> default
    is JsonPrimitive -> v.intOrNull ?: v.doubleOrNull?.toInt() ?: v.booleanOrNull?.let { if (it) 1 else 0 } ?: default
    else -> default
}

fun JsonObject.long(name: String, default: Long = 0L): Long = when (val v = this[name]) {
    null, is JsonNull -> default
    is JsonPrimitive -> v.longOrNull ?: v.doubleOrNull?.toLong() ?: v.booleanOrNull?.let { if (it) 1L else 0L } ?: default
    else -> default
}

fun JsonObject.bool(name: String, default: Boolean = false): Boolean = when (val v = this[name]) {
    null, is JsonNull -> default
    is JsonPrimitive -> v.booleanOrNull ?: when (v.contentOrNull?.lowercase()) {
        "true", "yes", "1" -> true
        "false", "no", "0" -> false
        else -> default
    }
    else -> default
}

fun JsonObject.stringList(name: String): List<String> = when (val v = this[name]) {
    null, is JsonNull -> emptyList()
    is JsonArray -> v.mapNotNull { it.stringOrEmpty().takeIf { s -> s.isNotEmpty() } }
    is JsonPrimitive -> listOfNotNull(v.contentOrNull)
    else -> emptyList()
}
