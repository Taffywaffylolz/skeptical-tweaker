package com.skeptical.tweaks

import com.skeptical.models.ImpactLevel
import com.skeptical.models.RiskLevel
import com.skeptical.models.TweakCategory.NETWORK
import com.skeptical.models.TweakCategory.SECURITY
import com.skeptical.tweaks.RegDsl.dword

internal object RegistryTweaksNetworkSecurity {
    private const val LANMAN_PARAMS = """SYSTEM\CurrentControlSet\Services\LanmanWorkstation\Parameters"""
    private const val LANMAN_SERVER_PARAMS = """SYSTEM\CurrentControlSet\Services\LanmanServer\Parameters"""

    fun tweaks() = listOf(
        dword("reg.network.delivery_optimization_http_only", "Restrict Delivery Optimization to HTTP only (no peer uploads)",
            "Set the Delivery Optimization policy DODownloadMode to 0.",
            NETWORK, "HKLM", """SOFTWARE\Policies\Microsoft\Windows\DeliveryOptimization""", "DODownloadMode", 0, null, RiskLevel.LOW, true,
            "Stops Windows Update and Microsoft Store from downloading updates from other PCs and from uploading pieces to peers. Updates come only from Microsoft over HTTP. This avoids background uploads on metered or limited connections; downloads may be slower when many PCs on the LAN usually share content. Revert removes the policy.",
            recommended = true, impact = ImpactLevel.LOW, tags = listOf("network", "delivery-optimization", "windows-update", "uploads", "policy")),
        dword("reg.network.llmnr_off", "Disable LLMNR (multicast name resolution)",
            "Set the DNS Client policy EnableMulticast to 0.",
            SECURITY, "HKLM", """SOFTWARE\Policies\Microsoft\Windows NT\DNSClient""", "EnableMulticast", 0, null, RiskLevel.LOW, true,
            "Disables Link-Local Multicast Name Resolution. LLMNR lets a PC resolve names by multicast when DNS fails; attackers on the same network can abuse it to capture credentials. Turning it off is a standard security hardening step. Name resolution still uses DNS and NetBIOS where configured. Revert removes the policy.",
            recommended = true, impact = ImpactLevel.NONE, tags = listOf("network", "security", "llmnr", "dns", "policy")),
        dword("reg.network.wpad_autodetect_off", "Disable automatic proxy detection (WPAD) for this user",
            "Set Internet Settings AutoDetect to 0.",
            NETWORK, "HKCU", """Software\Microsoft\Windows\CurrentVersion\Internet Settings""", "AutoDetect", 0, 1, RiskLevel.LOW, false,
            "Turns off 'Automatically detect settings' (WPAD) for WinINet apps such as Internet Explorer and many desktop programs. This can avoid slow proxy lookups on networks without a proxy and reduces WPAD spoofing exposure. Some corporate networks need WPAD, so check with your administrator. Revert re-enables automatic detection.",
            impact = ImpactLevel.NONE, tags = listOf("network", "proxy", "wpad", "privacy")),
        dword("reg.security.smb_client_signing", "Require SMB client signing",
            "Set LanmanWorkstation RequireSecuritySignature to 1.",
            SECURITY, "HKLM", LANMAN_PARAMS, "RequireSecuritySignature", 1, 0, RiskLevel.MEDIUM, true,
            "Requires packet signing for SMB connections made by this PC as a client. This protects file-sharing traffic from tampering and man-in-the-middle attacks. Very old NAS devices or SMB servers that do not support signing fail to connect. Revert restores the previous value.",
            recommended = false, impact = ImpactLevel.NONE, tags = listOf("network", "security", "smb", "signing")),
        dword("reg.security.smb_server_signing", "Require SMB server signing",
            "Set LanmanServer RequireSecuritySignature to 1.",
            SECURITY, "HKLM", LANMAN_SERVER_PARAMS, "RequireSecuritySignature", 1, 0, RiskLevel.MEDIUM, true,
            "Requires packet signing for files shared from this PC to other computers. It protects shared files from tampering in transit. Older clients that do not support SMB signing cannot connect. Revert restores the previous value.",
            recommended = false, impact = ImpactLevel.NONE, tags = listOf("network", "security", "smb", "signing")),
        dword("reg.security.smb_insecure_guest_off", "Disallow insecure SMB guest logons",
            "Set LanmanWorkstation AllowInsecureGuestAuth to 0.",
            SECURITY, "HKLM", LANMAN_PARAMS, "AllowInsecureGuestAuth", 0, null, RiskLevel.LOW, true,
            "Stops Windows from signing in to SMB shares as an unauthenticated guest when the server does not require a password. This blocks a common way to reach malware or ransomware on a shared network folder. A NAS or router share that only allows guest access stops working. Revert removes the restriction.",
            recommended = true, impact = ImpactLevel.NONE, tags = listOf("network", "security", "smb", "guest")),
        dword("reg.security.rdp_deny", "Disable Remote Desktop connections",
            "Set Terminal Server fDenyTSConnections to 1.",
            SECURITY, "HKLM", """SYSTEM\CurrentControlSet\Control\Terminal Server""", "fDenyTSConnections", 1, 0, RiskLevel.MEDIUM, true,
            "Blocks incoming Remote Desktop connections to this PC. Windows 10/11 Home cannot host Remote Desktop anyway; on Pro and Enterprise this closes an often-unused remote-access path. Remote Desktop Client can still connect out to other PCs. Revert restores the previous value.",
            recommended = true, impact = ImpactLevel.NONE, tags = listOf("network", "security", "rdp", "remote")),
        dword("reg.security.autoplay_off", "Disable AutoPlay for this user",
            "Set AutoplayHandlers DisableAutoplay to 1.",
            SECURITY, "HKCU", """Software\Microsoft\Windows\CurrentVersion\Explorer\AutoplayHandlers""", "DisableAutoplay", 1, 0, RiskLevel.LOW, false,
            "Stops Windows from asking what to do with removable drives, phones and media. AutoPlay handlers do not launch automatically. AutoRun execution is controlled separately by the NoDriveTypeAutoRun tweak. Revert turns AutoPlay prompts back on.",
            recommended = true, impact = ImpactLevel.NONE, tags = listOf("security", "autoplay", "removable")),
        dword("reg.security.autorum_all_off", "Disable AutoRun for all drive types",
            "Set Policies\\Explorer NoDriveTypeAutoRun to 255 (0xFF).",
            SECURITY, "HKLM", """SOFTWARE\Microsoft\Windows\CurrentVersion\Policies\Explorer""", "NoDriveTypeAutoRun", 255, 145, RiskLevel.LOW, true,
            "Disables AutoRun for every drive type, including USB drives and network locations. Programs and media no longer start automatically when a drive is connected, which blocks a common malware spreading method. Revert restores the Windows default value (145 = unknown and removable drive types restricted).",
            recommended = true, impact = ImpactLevel.NONE, tags = listOf("security", "autorun", "usb", "policy")),
        dword("reg.security.wsh_disabled", "Disable Windows Script Host",
            "Set Windows Script Host Settings Enabled to 0.",
            SECURITY, "HKLM", """SOFTWARE\Microsoft\Windows Script Host\Settings""", "Enabled", 0, 1, RiskLevel.MEDIUM, true,
            "Turns off the Windows Script Host (wscript.exe and cscript.exe). .vbs and .js script files no longer run, which blocks one of the most common ways malware droppers execute. Some installers, login scripts and legacy business tools use VBScript or JScript and fail while this is applied. Revert restores the previous value.",
            impact = ImpactLevel.NONE, tags = listOf("security", "script-host", "vbscript", "malware")),
    )
}
