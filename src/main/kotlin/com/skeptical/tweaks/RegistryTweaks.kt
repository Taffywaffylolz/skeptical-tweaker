package com.skeptical.tweaks

import com.skeptical.models.Tweak

/** Aggregates every curated registry tweak group. */
object RegistryTweaks {
    val all: List<Tweak> by lazy {
        RegistryTweaksPrivacy.tweaks() +
            RegistryTweaksPerformance.tweaks() +
            RegistryTweaksInterface.tweaks() +
            RegistryTweaksGaming.tweaks() +
            RegistryTweaksHardware.tweaks() +
            RegistryTweaksNetworkSecurity.tweaks() +
            RegistryTweaksApps.tweaks() +
            RegistryTweaksExtra.tweaks() +
            RegistryTweaksExtra2.tweaks() +
            RegistryTweaksPolicies.tweaks() +
            RegistryTweaksUniversalBrowsers.tweaks() +
            RegistryTweaksUniversalSystem.tweaks() +
            RegistryTweaksUniversalMore.tweaks()
    }
}
