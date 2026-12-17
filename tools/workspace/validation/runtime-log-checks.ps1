function Assert-MinecraftRuntimeLogClean {
    [CmdletBinding()]
    param(
        [AllowEmptyString()][string]$Text,
        [string]$Context = 'journal Minecraft'
    )

    # Minecraft can log a failed transformation and continue running or exit 0.
    # Passing gameplay assertions therefore do not replace this runtime check.
    $pattern = '(?m)^.*(?:/FATAL\]|\[FATAL\]|Mixin apply failed|InvalidInjectionException|InvalidMixinException|MixinApplyError).*$'
    $failure = [regex]::Match($Text, $pattern)
    if ($failure.Success) {
        $line = ($Text.Substring(0, $failure.Index) -split "`n").Count
        throw "Erreur fatale ou Mixin dans $Context, ligne $line : $($failure.Value.Trim())"
    }
}
