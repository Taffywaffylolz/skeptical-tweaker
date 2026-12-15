package com.skeptical.winapi

import com.skeptical.models.RegData
import com.skeptical.models.RegType
import com.sun.jna.Library
import com.sun.jna.Memory
import com.sun.jna.Native
import com.sun.jna.Pointer
import com.sun.jna.platform.win32.WinReg
import com.sun.jna.platform.win32.WinReg.HKEY
import com.sun.jna.platform.win32.WinReg.HKEYByReference
import com.sun.jna.ptr.IntByReference
import com.sun.jna.WString
import com.skeptical.util.AppLogger

sealed interface RegRead {
    data class Present(val type: Int, val data: RegData) : RegRead
    data object Missing : RegRead
    data class Failure(val code: Int, val message: String) : RegRead
}

private interface Advapi32Reg : Library {
    fun RegOpenKeyExW(hKey: HKEY, lpSubKey: WString, ulOptions: Int, samDesired: Int, phkResult: HKEYByReference): Int
    fun RegCreateKeyExW(
        hKey: HKEY, lpSubKey: WString, reserved: Int, lpClass: WString?, dwOptions: Int, samDesired: Int,
        lpSecurityAttributes: Pointer?, phkResult: HKEYByReference, lpdwDisposition: IntByReference?,
    ): Int
    fun RegQueryValueExW(hKey: HKEY, lpValueName: WString, lpReserved: Int?, lpType: IntByReference, lpData: Pointer?, lpcbData: IntByReference): Int
    fun RegSetValueExW(hKey: HKEY, lpValueName: WString, reserved: Int, dwType: Int, lpData: Pointer?, cbData: Int): Int
    fun RegDeleteValueW(hKey: HKEY, lpValueName: WString): Int
    fun RegEnumValueW(
        hKey: HKEY, dwIndex: Int, lpValueName: Pointer, lpcchValueName: IntByReference, lpReserved: Pointer?,
        lpType: IntByReference?, lpData: Pointer?, lpcbData: IntByReference?,
    ): Int
    fun RegCloseKey(hKey: HKEY): Int
}

/**
 * Direct Windows Registry access through Advapi32. All application registry reads and
 * writes go through this class so 64-bit views, access rights and encoding stay consistent.
 */
object WinRegistry {
    private val api: Advapi32Reg = Native.load("advapi32", Advapi32Reg::class.java)

    private const val KEY_QUERY_VALUE = 0x0001
    private const val KEY_SET_VALUE = 0x0002
    private const val KEY_CREATE_SUB_KEY = 0x0004
    private const val KEY_READ = 0x20019
    private const val KEY_WRITE = 0x20006
    private const val KEY_WOW64_64KEY = 0x0100
    private const val ERROR_SUCCESS = 0
    private const val ERROR_FILE_NOT_FOUND = 2
    private const val ERROR_ACCESS_DENIED = 5
    private const val REG_NONE = 0
    private const val REG_SZ = 1
    private const val REG_EXPAND_SZ = 2
    private const val REG_BINARY = 3
    private const val REG_DWORD = 4
    private const val REG_MULTI_SZ = 7
    private const val REG_QWORD = 11

    fun hive(name: String): HKEY = when (name.uppercase()) {
        "HKLM", "HKEY_LOCAL_MACHINE" -> WinReg.HKEY_LOCAL_MACHINE
        "HKCU", "HKEY_CURRENT_USER" -> WinReg.HKEY_CURRENT_USER
        "HKCR", "HKEY_CLASSES_ROOT" -> WinReg.HKEY_CLASSES_ROOT
        "HKU", "HKEY_USERS" -> WinReg.HKEY_USERS
        "HKCC", "HKEY_CURRENT_CONFIG" -> WinReg.HKEY_CURRENT_CONFIG
        else -> throw IllegalArgumentException("Unknown registry hive: $name")
    }

    fun read(hiveName: String, key: String, valueName: String): RegRead {
        val hKeyRef = HKEYByReference()
        val openResult = try {
            api.RegOpenKeyExW(hive(hiveName), WString(key), 0, KEY_READ or KEY_WOW64_64KEY, hKeyRef)
        } catch (t: Throwable) {
            return RegRead.Failure(-1, t.message ?: "Registry call failed")
        }
        if (openResult != ERROR_SUCCESS) {
            return if (openResult == ERROR_FILE_NOT_FOUND) RegRead.Missing else RegRead.Failure(openResult, winError(openResult))
        }
        val hKey = hKeyRef.value
        try {
            val typeRef = IntByReference()
            val sizeRef = IntByReference(0)
            var result = api.RegQueryValueExW(hKey, WString(valueName), null, typeRef, null, sizeRef)
            if (result == ERROR_FILE_NOT_FOUND) return RegRead.Missing
            if (result != ERROR_SUCCESS) return RegRead.Failure(result, winError(result))
            val type = typeRef.value
            val size = sizeRef.value.coerceAtLeast(2)
            val memory = Memory(size.toLong() + 8)
            sizeRef.value = size + 8
            result = api.RegQueryValueExW(hKey, WString(valueName), null, typeRef, memory, sizeRef)
            if (result != ERROR_SUCCESS) return RegRead.Failure(result, winError(result))
            val actualSize = sizeRef.value
            return RegRead.Present(typeRef.value, decode(type, memory, actualSize))
        } catch (t: Throwable) {
            return RegRead.Failure(-1, t.message ?: "Registry read failed")
        } finally {
            try { api.RegCloseKey(hKey) } catch (_: Throwable) { }
        }
    }

    fun write(hiveName: String, key: String, valueName: String, valueType: RegType, data: RegData): RegRead {
        val hKeyRef = HKEYByReference()
        val access = KEY_SET_VALUE or KEY_QUERY_VALUE or KEY_CREATE_SUB_KEY or KEY_WOW64_64KEY
        val createResult = api.RegCreateKeyExW(hive(hiveName), WString(key), 0, null, 0, access, null, hKeyRef, null)
        if (createResult != ERROR_SUCCESS) return RegRead.Failure(createResult, winError(createResult))
        val hKey = hKeyRef.value
        try {
            val encoded = encode(data)
            val memory = Memory(encoded.size.toLong().coerceAtLeast(1))
            memory.write(0, encoded, 0, encoded.size)
            val result = api.RegSetValueExW(hKey, WString(valueName), 0, valueType.code, memory, encoded.size)
            return if (result == ERROR_SUCCESS) RegRead.Present(valueType.code, data) else RegRead.Failure(result, winError(result))
        } catch (t: Throwable) {
            return RegRead.Failure(-1, t.message ?: "Registry write failed")
        } finally {
            try { api.RegCloseKey(hKey) } catch (_: Throwable) { }
        }
    }

    fun deleteValue(hiveName: String, key: String, valueName: String): RegRead {
        val hKeyRef = HKEYByReference()
        val result = api.RegOpenKeyExW(hive(hiveName), WString(key), 0, KEY_SET_VALUE or KEY_QUERY_VALUE or KEY_WOW64_64KEY, hKeyRef)
        if (result == ERROR_FILE_NOT_FOUND) return RegRead.Missing
        if (result != ERROR_SUCCESS) return RegRead.Failure(result, winError(result))
        try {
            val del = api.RegDeleteValueW(hKeyRef.value, WString(valueName))
            return if (del == ERROR_SUCCESS || del == ERROR_FILE_NOT_FOUND) RegRead.Missing else RegRead.Failure(del, winError(del))
        } catch (t: Throwable) {
            return RegRead.Failure(-1, t.message ?: "Registry delete failed")
        } finally {
            try { api.RegCloseKey(hKeyRef.value) } catch (_: Throwable) { }
        }
    }

    fun exists(hiveName: String, key: String, valueName: String): Boolean = read(hiveName, key, valueName) is RegRead.Present

    /** Enumerates the names of all values under a key. Returns an empty list when the key is absent or cannot be read. */
    fun enumValueNames(hiveName: String, key: String): List<String> {
        val hKeyRef = HKEYByReference()
        val open = try {
            api.RegOpenKeyExW(hive(hiveName), WString(key), 0, KEY_READ or KEY_WOW64_64KEY, hKeyRef)
        } catch (_: Throwable) {
            return emptyList()
        }
        if (open != ERROR_SUCCESS) return emptyList()
        val hKey = hKeyRef.value
        val names = ArrayList<String>()
        try {
            val nameBuf = Memory(2048L) // 1024 WCHARs
            val dataBuf = Memory(131072L) // 128 KB maximum value size
            var index = 0
            while (index < 20000) {
                val nameLen = IntByReference(1024)
                val dataLen = IntByReference(131072)
                val res = api.RegEnumValueW(hKey, index, nameBuf, nameLen, null, null, dataBuf, dataLen)
                if (res == 259) break // ERROR_NO_MORE_ITEMS
                if (res != ERROR_SUCCESS) break
                val bytes = nameBuf.getByteArray(0, minOf(nameLen.value, 1023) * 2)
                val name = String(bytes, Charsets.UTF_16LE).trimEnd('\u0000')
                if (name.isNotEmpty()) names.add(name)
                index++
            }
        } catch (_: Throwable) {
        } finally {
            try { api.RegCloseKey(hKey) } catch (_: Throwable) { }
        }
        return names
    }

    /** Reads a REG_SZ or REG_EXPAND_SZ value as text, or null when absent. */
    fun readString(hiveName: String, key: String, valueName: String): String? {
        val r = read(hiveName, key, valueName)
        return (r as? RegRead.Present)?.data.let { data ->
            when (data) {
                is RegData.Text -> data.value
                else -> null
            }
        }
    }

    fun dataEquals(expected: RegData, expectedType: RegType, actualType: Int, actual: RegData): Boolean {
        if (expected is RegData.Dword || expected is RegData.Qword) {
            val a = when (actual) {
                is RegData.Dword -> actual.value
                is RegData.Qword -> actual.value
                else -> return false
            }
            val e = when (expected) {
                is RegData.Dword -> expected.value
                is RegData.Qword -> expected.value
                else -> 0L
            }
            return a == e && (actualType == REG_DWORD || actualType == REG_QWORD || actual is RegData.Dword || actual is RegData.Qword)
        }
        if (expected is RegData.Text) {
            val a = when (actual) {
                is RegData.Text -> actual.value
                else -> return false
            }
            return a == expected.value
        }
        if (expected is RegData.MultiText) {
            return actual is RegData.MultiText && actual.values == expected.values
        }
        if (expected is RegData.Binary) {
            return actual is RegData.Binary && actual.hex.equals(expected.hex, ignoreCase = true)
        }
        return false
    }

    private fun decode(type: Int, memory: Pointer, size: Int): RegData {
        return when (type) {
            REG_DWORD -> RegData.Dword(memory.getInt(0).toLong() and 0xFFFFFFFFL)
            REG_QWORD -> RegData.Qword(memory.getLong(0))
            REG_SZ, REG_EXPAND_SZ -> RegData.Text(decodeUtf16(memory, size).trimEnd('\u0000'))
            REG_MULTI_SZ -> {
                val raw = decodeUtf16(memory, size).trimEnd('\u0000')
                RegData.MultiText(if (raw.isEmpty()) emptyList() else raw.split('\u0000'))
            }
            REG_BINARY, REG_NONE -> {
                val bytes = memory.getByteArray(0, size)
                RegData.Binary(bytes.joinToString("") { "%02x".format(it) })
            }
            else -> RegData.Text(decodeUtf16(memory, size).trimEnd('\u0000'))
        }
    }

    private fun decodeUtf16(memory: Pointer, size: Int): String {
        if (size <= 0) return ""
        val bytes = memory.getByteArray(0, size)
        return String(bytes, Charsets.UTF_16LE)
    }

    private fun encode(data: RegData): ByteArray = when (data) {
        is RegData.Dword -> {
            val m = Memory(4); m.setInt(0, data.value.toInt()); m.getByteArray(0, 4)
        }
        is RegData.Qword -> {
            val m = Memory(8); m.setLong(0, data.value); m.getByteArray(0, 8)
        }
        is RegData.Text -> (data.value + "\u0000").toByteArray(Charsets.UTF_16LE)
        is RegData.MultiText -> {
            val text = if (data.values.isEmpty()) "\u0000" else data.values.joinToString("\u0000") + "\u0000\u0000"
            text.toByteArray(Charsets.UTF_16LE)
        }
        is RegData.Binary -> hexToBytes(data.hex)
    }

    private fun hexToBytes(hex: String): ByteArray {
        val clean = hex.replace(" ", "").replace("0x", "", true).trim()
        if (clean.isEmpty()) return ByteArray(0)
        val normalized = if (clean.length % 2 == 0) clean else "0$clean"
        return ByteArray(normalized.length / 2) { i -> normalized.substring(i * 2, i * 2 + 2).toInt(16).toByte() }
    }

    fun winError(code: Int): String = when (code) {
        ERROR_ACCESS_DENIED -> "Access is denied. Run Skeptical as administrator."
        ERROR_FILE_NOT_FOUND -> "The registry key or value does not exist."
        else -> "Windows error $code"
    }
}
