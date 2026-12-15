package com.skeptical.services

/** Result of a standalone service action (diagnostics, cleanup, power plan switch, opening a tool). */
data class ActionResult(
    val ok: Boolean,
    val message: String,
    val detail: String = "",
    val unavailable: Boolean = false,
    val needsAdmin: Boolean = false,
)
