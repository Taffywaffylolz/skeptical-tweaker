$ErrorActionPreference = 'SilentlyContinue'
$o = [ordered]@{}
$isAdmin = $false
try {
  $id = [Security.Principal.WindowsIdentity]::GetCurrent()
  $p = New-Object Security.Principal.WindowsPrincipal($id)
  $isAdmin = $p.IsInRole([Security.Principal.WindowsBuiltInRole]::Administrator)
} catch { }
$o.isAdmin = [bool]$isAdmin

$o.services = @(Get-CimInstance Win32_Service | Select-Object Name, DisplayName, StartMode, State, PathName)
$o.tasks = @(Get-ScheduledTask | Select-Object TaskPath, TaskName, @{n='State';e={ "$($_.State)" }})
$o.logs = @(Get-WinEvent -ListLog * | Where-Object { $_.IsEnabled } | Select-Object LogName, LogType, MaximumSizeInBytes, IsEnabled)
$o.features = @(Get-CimInstance Win32_OptionalFeature | Select-Object Name, InstallState)
$o.capabilities = @(Get-WindowsCapability -Online | Select-Object Name, @{n='State';e={ "$($_.State)" }})
$o.appx = @(Get-AppxPackage | Select-Object Name, PackageFullName, PackageFamilyName, InstallLocation, IsFramework)
$o.adapters = @(Get-NetAdapter | Select-Object Name, InterfaceGuid, InterfaceIndex, InterfaceDescription, Status, LinkSpeed, MacAddress)
$rawNet = @(Get-NetAdapterAdvancedProperty | Select-Object Name, DisplayName, RegistryKeyword, DisplayValue, ValidDisplayValues, ValidRegistryValues, DefaultValue, RegistryValue)
$o.netProps = @($rawNet | Select-Object Name, DisplayName, RegistryKeyword, DisplayValue, ValidDisplayValues, ValidRegistryValues, DefaultValue)
$o.netPropState = @($rawNet | Select-Object Name, RegistryKeyword, DisplayValue, RegistryValue)
$o.ipInterfaces = @(Get-NetIPInterface | Select-Object InterfaceAlias, InterfaceIndex, AddressFamily, Dhcp, InterfaceMetric, WeakHostSend, WeakHostReceive, Forwarding, IgnoreDefaultRoutes, RouterDiscovery, ManagedAddressConfiguration, AdvertiseDefaultRoute, NlMtu)
$o.bindings = @(Get-NetAdapterBinding | Select-Object Name, DisplayName, ComponentID, Enabled)
$o.firewall = @(Get-NetFirewallRule | Select-Object Name, DisplayName, Enabled, Direction, Action, Profile)
$o.devices = @(Get-PnpDevice -PresentOnly | Select-Object FriendlyName, InstanceId, Class, Status, Problem)
$o.devicePower = @(Get-CimInstance -Namespace root/wmi -ClassName MSPower_DeviceEnable | Select-Object InstanceName, Enable)

$startup = @()
$runPairs = @(
  @('HKCU_RUN', 'HKCU', 'Software\Microsoft\Windows\CurrentVersion\Run', 'HKCU:\Software\Microsoft\Windows\CurrentVersion\Run'),
  @('HKLM_RUN', 'HKLM', 'Software\Microsoft\Windows\CurrentVersion\Run', 'HKLM:\Software\Microsoft\Windows\CurrentVersion\Run'),
  @('HKLM_RUN32', 'HKLM', 'Software\WOW6432Node\Microsoft\Windows\CurrentVersion\Run', 'HKLM:\Software\WOW6432Node\Microsoft\Windows\CurrentVersion\Run')
)
foreach ($rp in $runPairs) {
  $props = Get-ItemProperty -Path $rp[3] -ErrorAction SilentlyContinue
  if ($null -ne $props) {
    $props.PSObject.Properties | Where-Object { $_.Name -notlike 'PS*' } | ForEach-Object {
      $startup += [pscustomobject]@{ sourceType = $rp[0]; name = $_.Name; command = "$($_.Value)"; location = "$($rp[1])\$($rp[2])"; registryHive = $rp[1]; registryKey = $rp[2] }
    }
  }
}
$folderPairs = @(
  @('STARTUP_USER', [Environment]::GetFolderPath('Startup')),
  @('STARTUP_COMMON', [Environment]::GetFolderPath('CommonStartup'))
)
foreach ($fp in $folderPairs) {
  if ($fp[1] -and (Test-Path -LiteralPath $fp[1])) {
    Get-ChildItem -LiteralPath $fp[1] -File -ErrorAction SilentlyContinue | Where-Object { $_.Name -ne 'desktop.ini' } | ForEach-Object {
      $startup += [pscustomobject]@{ sourceType = $fp[0]; name = $_.Name; command = $_.FullName; location = $fp[1]; registryHive = ''; registryKey = '' }
    }
  }
}
$o.startup = @($startup)

$planLine = (powercfg /getactivescheme | Out-String).Trim()
if ($planLine -match '\((.+)\)') { $o.powerPlan = $Matches[1] } else { $o.powerPlan = $planLine }
$o.powerRaw = (powercfg /q SCHEME_CURRENT | Out-String)

$o | ConvertTo-Json -Depth 6 -Compress
