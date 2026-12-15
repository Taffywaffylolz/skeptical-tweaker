package com.skeptical.winapi

import com.sun.jna.Library
import com.sun.jna.Native
import com.sun.jna.Platform
import com.sun.jna.platform.win32.WinDef.HWND
import com.sun.jna.platform.win32.WinDef.LPARAM
import com.sun.jna.platform.win32.WinDef.LRESULT
import com.sun.jna.platform.win32.WinDef.WPARAM

private interface User32ResizeApi : Library {
    fun GetForegroundWindow(): HWND?
    fun ReleaseCapture(): Boolean
    fun SendMessageW(hWnd: HWND?, msg: Int, wParam: WPARAM?, lParam: LPARAM?): LRESULT?
}

/** Hands a border press to the Windows native resize loop for custom undecorated windows. */
object WindowResize {
    const val HIT_CAPTION = 2
    const val HIT_LEFT = 10
    const val HIT_RIGHT = 11
    const val HIT_TOP = 12
    const val HIT_TOPLEFT = 13
    const val HIT_TOPRIGHT = 14
    const val HIT_BOTTOM = 15
    const val HIT_BOTTOMLEFT = 16
    const val HIT_BOTTOMRIGHT = 17

    private const val WM_NCLBUTTONDOWN = 0x00A1

    private val api: User32ResizeApi? by lazy {
        try {
            if (Platform.isWindows()) Native.load("user32", User32ResizeApi::class.java) else null
        } catch (_: Throwable) {
            null
        }
    }

    fun beginDrag(): Boolean = beginResize(HIT_CAPTION)

    fun beginResize(hitTest: Int): Boolean {
        val api = api ?: return false
        return try {
            val hwnd = api.GetForegroundWindow() ?: return false
            api.ReleaseCapture()
            api.SendMessageW(hwnd, WM_NCLBUTTONDOWN, WPARAM(hitTest.toLong()), LPARAM(0))
            true
        } catch (_: Throwable) {
            false
        }
    }
}
