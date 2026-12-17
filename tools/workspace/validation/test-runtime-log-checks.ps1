[CmdletBinding()]
param()

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'
. (Join-Path $PSScriptRoot 'runtime-log-checks.ps1')

$cases = @(
    @{ Name = 'Ordinary initialization'; Text = '[Server thread/INFO]: Done (1.0s)!'; Reject = $false },
    @{ Name = 'Expected validation refusal'; Text = '[Server thread/WARN]: Invalid configuration refused'; Reject = $false },
    @{ Name = 'Fatal Mixin followed by passing test'; Text = "[Server thread/FATAL] [mixin/]: Mixin apply failed customrecipe.mixins.json:SynchronizeRecipesPacketMixin`n[BASIC TEST] PASS`n[BASIC TEST] FINISHED: 21 PASS"; Reject = $true },
    @{ Name = 'Implicit variable exception'; Text = 'org.spongepowered.asm.mixin.injection.throwables.InvalidInjectionException: Implicit variable modifier injection failed'; Reject = $true },
    @{ Name = 'Invalid Mixin'; Text = 'org.spongepowered.asm.mixin.transformer.throwables.InvalidMixinException: invalid target'; Reject = $true },
    @{ Name = 'Mixin apply error'; Text = 'org.spongepowered.asm.mixin.throwables.MixinApplyError: failed'; Reject = $true },
    @{ Name = 'Fatal launcher'; Text = '[FATAL] launcher failed'; Reject = $true }
)
$results = foreach ($case in $cases) {
    $rejected = $false
    try { Assert-MinecraftRuntimeLogClean -Text $case.Text -Context $case.Name } catch { $rejected = $true }
    if ($rejected -ne $case.Reject) { throw "Contrôle incorrect : $($case.Name)" }
    [pscustomobject]@{ test = $case.Name; status = 'PASS'; rejected = $rejected }
}
$path = Join-Path $PSScriptRoot 'results/runtime-log-checks.json'
New-Item -ItemType Directory -Force -Path (Split-Path -Parent $path) | Out-Null
$results | ConvertTo-Json | Set-Content -LiteralPath $path -Encoding utf8
Write-Host "$($results.Count) contrôles du détecteur de journaux réussis."
