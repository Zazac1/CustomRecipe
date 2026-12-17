[CmdletBinding()]
param(
    [ValidateSet('Quick', 'Compile', 'ClientStartup', 'Full')]
    [string]$Mode = 'Full',

    [string[]]$Version,

    [switch]$RerunTasks,

    [switch]$AcceptMinecraftEula,

    [switch]$ResumeClientStartup,

    [ValidateRange(30, 600)]
    [int]$ClientStartupTimeoutSeconds = 480,

    [ValidateRange(60, 1800)]
    [int]$ClientPreparationTimeoutSeconds = 900
)

$runner = Join-Path $PSScriptRoot 'validation\run-all-tests.ps1'
& $runner @PSBoundParameters
exit $LASTEXITCODE
