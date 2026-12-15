package com.skeptical.engine

import com.skeptical.models.AppxSpec
import com.skeptical.models.BcdSpec
import com.skeptical.models.CapabilitySpec
import com.skeptical.models.DevicePowerSpec
import com.skeptical.models.DeviceSpec
import com.skeptical.models.DnsSpec
import com.skeptical.models.EventLogSpec
import com.skeptical.models.FeatureSpec
import com.skeptical.models.FirewallSpec
import com.skeptical.models.FsutilSpec
import com.skeptical.models.GameProfileSpec
import com.skeptical.models.IpInterfaceSpec
import com.skeptical.models.NetAdapterPropSpec
import com.skeptical.models.NetBindingSpec
import com.skeptical.models.NetPowerSpec
import com.skeptical.models.PowerSpec
import com.skeptical.models.RegistrySpec
import com.skeptical.models.ScheduledTaskSpec
import com.skeptical.models.ServiceSpec
import com.skeptical.models.StartupSpec
import com.skeptical.models.TcpGlobalSpec
import com.skeptical.models.TcpTemplateSpec
import com.skeptical.models.TweakSpec

/** Maps each tweak specification type to the handler that can execute and verify it. */
object HandlerRegistry {
    fun handlerFor(spec: TweakSpec): SpecHandler = when (spec) {
        is RegistrySpec -> RegistryHandler
        is ServiceSpec -> ServiceHandler
        is ScheduledTaskSpec -> TaskHandler
        is EventLogSpec -> LogHandler
        is PowerSpec -> PowerHandler
        is TcpGlobalSpec -> TcpGlobalHandler
        is TcpTemplateSpec -> TcpTemplateHandler
        is NetAdapterPropSpec -> NetAdapterPropHandler
        is DnsSpec -> DnsHandler
        is IpInterfaceSpec -> IpInterfaceHandler
        is NetBindingSpec -> NetBindingHandler
        is NetPowerSpec -> NetPowerHandler
        is FirewallSpec -> FirewallHandler
        is StartupSpec -> StartupHandler
        is DeviceSpec -> DeviceHandler
        is DevicePowerSpec -> DevicePowerHandler
        is FeatureSpec -> FeatureHandler
        is CapabilitySpec -> CapabilityHandler
        is AppxSpec -> AppxHandler
        is BcdSpec -> BcdHandler
        is FsutilSpec -> FsutilHandler
        is GameProfileSpec -> GameProfileHandler
    }
}
