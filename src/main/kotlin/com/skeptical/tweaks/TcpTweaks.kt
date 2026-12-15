package com.skeptical.tweaks

import com.skeptical.models.ImpactLevel
import com.skeptical.models.RiskLevel
import com.skeptical.models.TcpGlobalSpec
import com.skeptical.models.TcpTemplateSpec
import com.skeptical.models.Tweak
import com.skeptical.models.TweakCategory
import com.skeptical.models.TweakSource

object TcpTweaks {
    fun tweaks(): List<Tweak> {
        val out = ArrayList<Tweak>()
        out += global(
            "tcp.global.ecn", "Enable ECN capability",
            "Allow Explicit Congestion Notification on TCP connections.",
            "ecncapability", "enabled", "ECN Capability", "Enabled",
            RiskLevel.MEDIUM, false,
            "Enables Explicit Congestion Notification (ECN) negotiation in TCP. ECN can reduce retransmissions when routers and servers support it, which may help on congested links. " +
                "Some older routers, firewalls and VPNs handle ECN poorly and connections may stall. If you see network problems, revert this tweak. " +
                "It does not lower ping by itself.",
            "ECN disabled",
        )
        out += global(
            "tcp.global.syn_retrans_2", "Set maximum SYN retransmissions to 2",
            "Reduce the number of SYN retransmissions before a connection attempt fails.",
            "maxsynretransmissions", "2", "Max SYN Retransmissions", "2",
            RiskLevel.LOW, false,
            "Reduces how many times Windows retransmits an unanswered TCP SYN before reporting that a server is unreachable. " +
                "This makes failed or filtered connection attempts fail faster, which can help some games and apps reconnect more quickly. " +
                "It does not speed up successful connections and may cause failures on very lossy links. Revert restores the default value (4).",
            "4 retransmissions",
        )
        out += global(
            "tcp.global.rsc_off", "Disable Receive Segment Coalescing (RSC)",
            "Turn off Receive Segment Coalescing so the network stack handles packets in smaller units.",
            "rsc", "disabled", "Receive Segment Coalescing State", "Disabled",
            RiskLevel.LOW, false,
            "Disables Receive Segment Coalescing, which merges incoming packets into larger segments before the network stack processes them. Disabling it can slightly reduce per-packet latency and driver-related stutter on some adapters, but it usually increases CPU use and can lower maximum throughput. Results depend on the adapter and traffic. Use the Windows default (enabled) unless you are diagnosing a specific problem. Revert restores the previous state.",
            "Enabled",
        )
        out += global(
            "tcp.global.rss_on", "Enable Receive-Side Scaling",
            "Enable RSS so network processing can spread across processor cores.",
            "rss", "enabled", "Receive-Side Scaling State", "Enabled",
            RiskLevel.LOW, true,
            "Enables Receive-Side Scaling, which lets the network driver spread receive processing across multiple CPU cores. " +
                "This is the Windows default and is important for high-throughput adapters. Apply only if RSS was disabled earlier.",
            "Enabled",
        )

        for (template in listOf("InternetCustom", "DatacenterCustom")) {
            val prefix = if (template == "InternetCustom") "internet" else "datacenter"
            val cx = if (template == "InternetCustom") "CTCP" else "DCTCP"
            out += templateTweak(
                id = "tcp.template.$prefix.cwnd_restart",
                name = "Enable CwndRestart for $template",
                description = "Enable congestion window restart for the $template TCP template.",
                template = template, property = "CwndRestart", value = "True", displayProperty = "CwndRestart", displayValue = "True",
                risk = RiskLevel.LOW, recommended = true,
                explanation = "Enables CwndRestart in the $template TCP settings. After an idle period, TCP can restart from the previously learned congestion window instead of slowly ramping up again. " +
                    "This can help sustained transfers that pause and resume. It only affects connections that use this template (usually the active Internet template when custom settings are enabled). " +
                    "Revert restores the previous template value.",
                defaultConfig = "False",
            )
            out += templateTweak(
                id = "tcp.template.$prefix.ecn",
                name = "Enable ECN for $template",
                description = "Enable ECN capability on the $template TCP template.",
                template = template, property = "EcnCapability", value = "Enabled", displayProperty = "EcnCapability", displayValue = "Enabled",
                risk = RiskLevel.MEDIUM, recommended = false,
                explanation = "Enables ECN negotiation for TCP connections using the $template template. ECN can reduce packet loss on congested paths when both endpoints and network devices support it. " +
                    "Compatibility with older equipment varies. It does not reduce ping by itself. Revert restores the previous template value.",
                defaultConfig = "Disabled",
            )
            out += templateTweak(
                id = "tcp.template.$prefix.congestion",
                name = "Use $cx congestion control for $template",
                description = "Set the congestion provider for $template to $cx.",
                template = template, property = "CongestionProvider", value = cx, displayProperty = "CongestionProvider", displayValue = cx,
                risk = RiskLevel.MEDIUM, recommended = false,
                explanation = "Selects $cx as the congestion control provider for the $template TCP template. " +
                    (if (template == "InternetCustom") "CTCP can improve throughput on long-distance or lossy links compared with classic algorithms, but results depend heavily on the path and server support. It can be unfair to other traffic; the effect is not guaranteed."
                     else "DCTCP is designed for data-centre networks that mark congestion with ECN. On a home PC without ECN-aware switches it gives no benefit and can behave differently from CUBIC.") +
                    " Revert restores the previous provider.",
                defaultConfig = "CUBIC",
            )
            out += templateTweak(
                id = "tcp.template.$prefix.syn_retrans",
                name = "Limit SYN retransmissions for $template",
                description = "Set MaxSynRetransmissions to 2 on the $template TCP template.",
                template = template, property = "MaxSynRetransmissions", value = "2", displayProperty = "MaxSynRetransmissions", displayValue = "2",
                risk = RiskLevel.LOW, recommended = false,
                explanation = "Limits unanswered SYN retransmissions to 2 for connections using the $template template, so unreachable servers are reported sooner. " +
                    "Successful connections are not faster. Very lossy connections may fail more often. Revert restores the previous value.",
                defaultConfig = "4",
            )
        }
        return out
    }

    private fun global(
        id: String, name: String, description: String, setting: String, value: String, displaySetting: String, displayValue: String,
        risk: RiskLevel, recommended: Boolean, explanation: String, defaultConfig: String,
    ): Tweak = Tweak(
        id = id, name = name, description = description, category = TweakCategory.TCP_IP, explanation = explanation,
        benefits = listOf("Uses the built-in Windows TCP/IP stack", "No third-party driver or tool is installed", "Revert restores the previous value"),
        requirements = listOf("Administrator privileges", "Windows TCP/IP stack"),
        risk = risk, requiresAdmin = true, spec = TcpGlobalSpec(setting, value, displaySetting, displayValue),
        source = TweakSource.TCP_GLOBAL, impact = ImpactLevel.LOW, recommended = recommended,
        defaultConfig = defaultConfig, tags = listOf("tcp", "network", "netsh"),
    )

    private fun templateTweak(
        id: String, name: String, description: String, template: String, property: String, value: String,
        displayProperty: String, displayValue: String, risk: RiskLevel, recommended: Boolean, explanation: String, defaultConfig: String,
    ): Tweak = Tweak(
        id = id, name = name, description = description, category = TweakCategory.TCP_IP, explanation = explanation,
        benefits = listOf("Changes a documented TCP template setting", "Revert restores the previous template value"),
        requirements = listOf("Administrator privileges", "Windows TCP template: $template"),
        risk = risk, requiresAdmin = true,
        spec = TcpTemplateSpec(template, property, value, displayProperty, displayValue),
        source = TweakSource.TCP_TEMPLATE, impact = ImpactLevel.LOW, recommended = recommended,
        defaultConfig = defaultConfig, tags = listOf("tcp", "template", template.lowercase(), "network"),
    )
}
