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

Set-StrictMode -Version Latest
$ErrorActionPreference = 'Stop'

. (Join-Path $PSScriptRoot 'runtime-log-checks.ps1')

$workspaceRoot = Split-Path -Parent $PSScriptRoot
$reportDirectory = Join-Path $PSScriptRoot 'results'
$defaultReleaseVersion = '1.5.4'
$expectedVersions = @(
    [pscustomobject]@{ Name = 'Fabric_1.20.1';    Java = 21; Bytecode = 17; Builtins = 4; Loader = 'fabric'; Release = '1.5.4' },
    [pscustomobject]@{ Name = 'Fabric_1.21.1';    Java = 21; Builtins = 5; Loader = 'fabric'; InGame = $true },
    [pscustomobject]@{ Name = 'Fabric_1.21.8';    Java = 21; Builtins = 5; Loader = 'fabric' },
    [pscustomobject]@{ Name = 'Fabric_1.21.10';   Java = 21; Builtins = 5; Loader = 'fabric' },
    [pscustomobject]@{ Name = 'Fabric_1.21.11';   Java = 21; Builtins = 5; Loader = 'fabric'; Release = '1.5.4' },
    [pscustomobject]@{ Name = 'Fabric_26.1.x';    Java = 25; Builtins = 5; Loader = 'fabric'; Release = '1.5.4' },
    [pscustomobject]@{ Name = 'Fabric_26.2';      Java = 25; Builtins = 5; Loader = 'fabric'; Release = '1.5.4' },
    [pscustomobject]@{ Name = 'Fabric_26.3';      Java = 25; Builtins = 5; Loader = 'fabric'; Visual = $true; Release = '1.5.4' },
    [pscustomobject]@{ Name = 'Fabric_26.4';      Java = 25; Builtins = 5; Loader = 'fabric'; Visual = $true; InGame = $true; Release = '1.5.7' },
    [pscustomobject]@{ Name = 'Forge_1.20.1';     Java = 21; Bytecode = 17; Builtins = 4; Loader = 'forge'; Release = '1.5.7' },
    [pscustomobject]@{ Name = 'Forge_1.19.2';     Java = 17; Builtins = 4; Loader = 'forge'; InGame = $true; Release = '1.5.7' },
    [pscustomobject]@{ Name = 'Forge_1.18.2';     Java = 17; Builtins = 4; Loader = 'forge'; InGame = $true; Release = '1.5.7' },
    [pscustomobject]@{ Name = 'Forge_1.16.5';     Java = 17; Bytecode = 8; Builtins = 4; Loader = 'forge'; InGame = $true; Release = '1.5.7' },
    [pscustomobject]@{ Name = 'NeoForge_1.21.1';  Java = 21; Builtins = 5; Loader = 'neoforge'; Release = '1.5.6' },
    [pscustomobject]@{ Name = 'NeoForge_1.21.11'; Java = 21; Builtins = 5; Loader = 'neoforge' },
    [pscustomobject]@{ Name = 'NeoForge_26.3'; Java = 25; Builtins = 5; Loader = 'neoforge'; InGame = $true },
    [pscustomobject]@{ Name = 'NeoForge_26.1.2'; Java = 25; Builtins = 5; Loader = 'neoforge'; InGame = $true },
    [pscustomobject]@{ Name = 'NeoForge_26.2'; Java = 25; Builtins = 5; Loader = 'neoforge'; InGame = $true }
)

if ($Version) {
    $unknownVersions = @($Version | Where-Object { $_ -notin $expectedVersions.Name })
    if ($unknownVersions.Count -gt 0) {
        throw "Version inconnue : $($unknownVersions -join ', ')"
    }
    $expectedVersions = @($expectedVersions | Where-Object { $_.Name -in $Version })
}

$serverTests = @($expectedVersions | Where-Object {
    ($_.PSObject.Properties.Name -contains 'InGame' -and $_.InGame) -or
    $_.Name -in @('Fabric_1.21.11', 'Fabric_26.1.x', 'Fabric_26.2', 'Fabric_26.3')
})
if ($Mode -eq 'Full' -and $serverTests.Count -gt 0 -and -not $AcceptMinecraftEula) {
    throw 'The server tests write eula=true. Review https://aka.ms/MinecraftEULA and supply -AcceptMinecraftEula only if you agree.'
}

$results = [System.Collections.Generic.List[object]]::new()
$startedAt = Get-Date

if ($ResumeClientStartup -and $Mode -eq 'Full') {
    throw '-ResumeClientStartup est réservé aux relances de développement. La validation Full doit rejouer chaque client.'
}

function Add-Result {
    param(
        [string]$VersionName,
        [string]$Category,
        [string]$Test,
        [ValidateSet('PASS', 'FAIL', 'WARN')]
        [string]$Status,
        [string]$Details = ''
    )

    $script:results.Add([pscustomobject]@{
        version = $VersionName
        category = $Category
        test = $Test
        status = $Status
        details = $Details
    })

    $color = switch ($Status) {
        'PASS' { 'Green' }
        'WARN' { 'Yellow' }
        default { 'Red' }
    }
    Write-Host ("[{0}] {1} / {2}" -f $Status, $VersionName, $Test) -ForegroundColor $color
    if ($Details -and $Status -ne 'PASS') {
        Write-Host "       $Details"
    }
}

function Assert-Condition {
    param([bool]$Condition, [string]$Message)
    if (-not $Condition) { throw $Message }
}

function Invoke-Check {
    param(
        [string]$VersionName,
        [string]$Category,
        [string]$Test,
        [scriptblock]$Body,
        [switch]$WarningOnly
    )

    try {
        $details = & $Body
        Add-Result $VersionName $Category $Test 'PASS' ([string]$details)
    } catch {
        $status = if ($WarningOnly) { 'WARN' } else { 'FAIL' }
        Add-Result $VersionName $Category $Test $status $_.Exception.Message
    }
}

function Read-Text {
    param([string]$Path)
    Assert-Condition (Test-Path -LiteralPath $Path -PathType Leaf) "Fichier absent : $Path"
    return Get-Content -LiteralPath $Path -Raw
}

function Read-Properties {
    param([string]$Path)
    $properties = @{}
    foreach ($line in (Get-Content -LiteralPath $Path)) {
        $trimmed = $line.Trim()
        if (-not $trimmed -or $trimmed.StartsWith('#') -or -not $trimmed.Contains('=')) { continue }
        $parts = $trimmed.Split('=', 2)
        $properties[$parts[0].Trim()] = $parts[1].Trim()
    }
    return $properties
}

function Assert-ContainsAll {
    param([string]$Text, [string[]]$Fragments, [string]$Context)
    foreach ($fragment in $Fragments) {
        Assert-Condition ($Text.Contains($fragment)) "$Context ne contient pas : $fragment"
    }
}

function Get-JavaHomeForMajor {
    param([int]$Major)

    $candidates = [System.Collections.Generic.List[string]]::new()
    foreach ($candidate in @(
        $env:JAVA_HOME,
        [Environment]::GetEnvironmentVariable('JAVA_HOME', 'User'),
        [Environment]::GetEnvironmentVariable('JAVA_HOME', 'Machine')
    )) {
        if ($candidate) { $candidates.Add($candidate.TrimEnd('\')) }
    }

    foreach ($base in @('C:\Program Files\Eclipse Adoptium', 'C:\Program Files\Java')) {
        if (Test-Path -LiteralPath $base) {
            Get-ChildItem -LiteralPath $base -Directory -ErrorAction SilentlyContinue |
                ForEach-Object { $candidates.Add($_.FullName.TrimEnd('\')) }
        }
    }

    foreach ($candidate in ($candidates | Select-Object -Unique)) {
        $java = Join-Path $candidate 'bin\java.exe'
        if (-not (Test-Path -LiteralPath $java)) { continue }
        $versionLine = (& $java -version 2>&1 | Select-Object -First 1) -join ''
        if ($versionLine -match 'version "(?<major>\d+)') {
            $foundMajor = [int]$Matches.major
            if ($foundMajor -eq $Major) { return $candidate }
        }
    }
    throw "JDK $Major introuvable."
}

function Test-JsonResources {
    param([string]$ProjectRoot)
    $resourceRoot = Join-Path $ProjectRoot 'src\main\resources'
    $jsonFiles = @(Get-ChildItem -LiteralPath $resourceRoot -Recurse -File -Filter '*.json')
    Assert-Condition ($jsonFiles.Count -gt 0) 'Aucune ressource JSON trouvée.'
    foreach ($file in $jsonFiles) {
        try {
            $null = Get-Content -LiteralPath $file.FullName -Raw | ConvertFrom-Json
        } catch {
            throw "JSON invalide : $($file.FullName) — $($_.Exception.Message)"
        }
    }
    return "$($jsonFiles.Count) JSON valides"
}

function Test-MixinDeclarations {
    param([string]$ProjectRoot)
    $resourceRoot = Join-Path $ProjectRoot 'src\main\resources'
    $javaSourceRoot = Join-Path $ProjectRoot 'src\main\java'
    $javaFiles = @(Get-ChildItem -LiteralPath $javaSourceRoot -Recurse -File -Filter '*.java')
    $mixinFiles = @(Get-ChildItem -LiteralPath $resourceRoot -Recurse -File -Filter '*mixins*.json')
    Assert-Condition ($mixinFiles.Count -gt 0) 'Aucune configuration Mixin trouvée.'
    $checked = 0
    $missing = [System.Collections.Generic.List[string]]::new()
    foreach ($file in $mixinFiles) {
        $config = Get-Content -LiteralPath $file.FullName -Raw | ConvertFrom-Json
        if (-not $config.package) { continue }
        foreach ($section in @('mixins', 'client', 'server')) {
            if (-not ($config.PSObject.Properties.Name -contains $section)) { continue }
            foreach ($class in @($config.$section)) {
                if (-not $class) { continue }
                $qualifiedName = $config.package + '.' + $class
                $lastDot = $qualifiedName.LastIndexOf('.')
                $classPackage = $qualifiedName.Substring(0, $lastDot)
                $simpleName = $qualifiedName.Substring($lastDot + 1)
                $relative = ($qualifiedName -replace '\.', '\') + '.java'
                $source = Join-Path $javaSourceRoot $relative
                $found = Test-Path -LiteralPath $source
                if (-not $found) {
                    foreach ($candidate in $javaFiles) {
                        $candidateText = Get-Content -LiteralPath $candidate.FullName -Raw
                        if ($candidateText.Contains("package $classPackage;") -and
                            $candidateText -match ("(?m)\b(class|record)\s+" + [regex]::Escape($simpleName) + "\b")) {
                            $found = $true
                            break
                        }
                    }
                }
                if ($found) {
                    $checked++
                } else {
                    $missing.Add($qualifiedName)
                }
            }
        }
    }
    Assert-Condition -Condition ($missing.Count -eq 0) -Message "Mixins déclarés mais classes absentes : $($missing -join ', ')"
    return "$checked classes Mixin vérifiées"
}

function Test-TranslationParity {
    param([string]$ProjectRoot)
    $langRoot = Join-Path $ProjectRoot 'src\main\resources\assets\customrecipe\lang'
    $referencePath = Join-Path $langRoot 'en_us.json'
    $reference = Get-Content -LiteralPath $referencePath -Raw | ConvertFrom-Json
    $referenceKeys = @($reference.PSObject.Properties.Name | Sort-Object)
    $problems = [System.Collections.Generic.List[string]]::new()
    foreach ($file in (Get-ChildItem -LiteralPath $langRoot -File -Filter '*.json')) {
        $content = Get-Content -LiteralPath $file.FullName -Raw | ConvertFrom-Json
        $keys = @($content.PSObject.Properties.Name | Sort-Object)
        $missing = @($referenceKeys | Where-Object { $_ -notin $keys })
        $extra = @($keys | Where-Object { $_ -notin $referenceKeys })
        if ($missing.Count -gt 0) { $problems.Add("$($file.Name) manque $($missing -join ', ')") }
        if ($extra.Count -gt 0) { $problems.Add("$($file.Name) contient des clés supplémentaires : $($extra -join ', ')") }
    }
    Assert-Condition ($problems.Count -eq 0) ($problems -join ' ; ')
    return "$($referenceKeys.Count) clés alignées"
}

function Test-BuiltinTemplatesContract {
    param([string]$ProjectRoot, [int]$ExpectedCount)
    $javaRoot = Join-Path $ProjectRoot 'src\main\java\fr\zazac1\customrecipe'
    $templatePath = Join-Path $javaRoot 'BuiltinRecipeTemplates.java'
    $template = Read-Text $templatePath
    $ids = @([regex]::Matches($template, 'new Template\("([^"]+)"') | ForEach-Object { $_.Groups[1].Value })
    $expected = @('totem_of_undying', 'enchanted_golden_apple', 'elytra', 'experience_bottle')
    if ($ExpectedCount -eq 5) { $expected += 'heavy_core' }
    Assert-Condition ($ids.Count -eq $ExpectedCount) "Nombre de modèles incorrect : $($ids.Count), attendu : $ExpectedCount"
    $actualIds = ($ids | Sort-Object) -join '|'
    $expectedIds = ($expected | Sort-Object) -join '|'
    Assert-Condition -Condition ($actualIds -eq $expectedIds) -Message "Modèles inattendus : $($ids -join ', ')"
    Assert-ContainsAll $template @('UUID.randomUUID()', 'entry.enabled = Boolean.TRUE', 'RecipeIntegrity.rememberRequiredMods(entry)') 'BuiltinRecipeTemplates'

    $oldScreen = Join-Path $javaRoot 'client\BuiltinRecipesScreen.java'
    Assert-Condition (-not (Test-Path -LiteralPath $oldScreen)) 'BuiltinRecipesScreen existe encore.'
    $oldIds = Join-Path $javaRoot 'BuiltinRecipeIds.java'
    Assert-Condition (-not (Test-Path -LiteralPath $oldIds)) 'BuiltinRecipeIds existe encore.'

    $resources = Join-Path $ProjectRoot 'src\main\resources\data\customrecipe'
    $forbiddenNames = @('totem_of_undying.json', 'enchanted_golden_apple.json', 'elytra.json', 'experience_bottle.json', 'heavy_core.json')
    $bundled = @(if (Test-Path -LiteralPath $resources) {
        Get-ChildItem -LiteralPath $resources -Recurse -File | Where-Object { $_.Name -in $forbiddenNames }
    })
    $bundledNames = ($bundled | ForEach-Object { $_.Name }) -join ', '
    Assert-Condition ($bundled.Count -eq 0) "Recettes intégrées encore livrées comme datapack : $bundledNames"

    $quickAdd = Read-Text (Join-Path $javaRoot 'client\CustomRecipesScreen.java')
    Assert-Condition ($quickAdd.Contains('BuiltinRecipeTemplates')) "Quick Add n’utilise pas BuiltinRecipeTemplates."
    Assert-Condition (-not $quickAdd.Contains('BuiltinRecipesScreen')) 'Quick Add référence encore BuiltinRecipesScreen.'
    return "$ExpectedCount modèles Quick Add indépendants"
}

function Test-StagingContract {
    param([string]$ProjectRoot)
    $clientInit = Read-Text (Join-Path $ProjectRoot 'src\main\java\fr\zazac1\customrecipe\client\ClientInit.java')
    Assert-ContainsAll $clientInit @(
        'localConfig.custom_items',
        'referenceRemap',
        'localConfig.global_library.custom_recipes',
        'serverConfig.global_library.custom_recipes',
        'localConfig.custom_recipes',
        'activeTarget.custom_recipes',
        'ConfigLoader.sameRecipe',
        'copy.world_ids = null',
        'copy.world_names = null'
    ) 'ClientInit'
    $itemIndex = $clientInit.IndexOf('localConfig.custom_items')
    $recipeIndex = $clientInit.IndexOf('localConfig.global_library.custom_recipes')
    Assert-Condition ($itemIndex -ge 0 -and $itemIndex -lt $recipeIndex) 'Les objets personnalisés ne sont pas traités avant les recettes.'
    return 'bibliothèque moderne, migration historique, déduplication et remappage présents'
}

function Test-ServerSaveContract {
    param([string]$ProjectRoot)
    $base = Join-Path $ProjectRoot 'src\main\java\fr\zazac1\customrecipe'
    $loader = Read-Text (Join-Path $base 'ConfigLoader.java')
    Assert-Condition -Condition ($loader -match 'public\s+static\s+boolean\s+saveAndInvalidate\s*\(') -Message 'saveAndInvalidate ne renvoie pas boolean.'
    Assert-ContainsAll $loader @('boolean saved = save(config)', 'if (saved) invalidate()', 'return saved') 'ConfigLoader'

    $server = Read-Text (Join-Path $base 'ServerConfigNetworking.java')
    Assert-ContainsAll $server @(
        'if (!ConfigLoader.saveAndInvalidate(config))',
        'permission',
        'too large',
        'invalid',
        'validate',
        'write',
        'reload',
        'sendSaveResult(player, true'
    ) 'ServerConfigNetworking'
    Assert-Condition -Condition ($server -match '(?s)if\s*\(!ConfigLoader\.saveAndInvalidate\(config\)\).*?reload.*?sendSaveResult\(player,\s*true') -Message 'La confirmation positive ne suit pas clairement écriture puis rechargement.'

    $clientNetwork = Read-Text (Join-Path $base 'client\ClientServerConfigNetworking.java')
    Assert-ContainsAll $clientNetwork @('BiConsumer<Boolean, String>', 'pendingSave', 'completeSave', 'MAX_CONFIG_CHARS') 'ClientServerConfigNetworking'

    $screen = Read-Text (Join-Path $base 'client\ConfigScreen.java')
    Assert-ContainsAll $screen @('serverSavePending', 'saveServerAndReturn()', 'ClientServerConfigNetworking.save(currentConfig()', 'setScreen(parent)', 'setScreen(this)') 'ConfigScreen'
    Assert-Condition -Condition ($screen -match '(?s)if\s*\(saved\).*?setScreen\(parent\).*?else.*?setScreen\(this\)') -Message "L’écran ne distingue pas clairement réussite et échec."
    return 'écriture, rechargement et accusé client structurés dans le bon ordre'
}

function Test-CoreFeatureContract {
    param([string]$ProjectRoot)
    $base = Join-Path $ProjectRoot 'src\main\java\fr\zazac1\customrecipe'
    $requiredFiles = @(
        'CustomRecipeEntry.java',
        'CustomItemEntry.java',
        'CustomItemLibrary.java',
        'RecipeIntegrity.java',
        'WorldRecipeConfig.java',
        'WorldRecipeAssignments.java',
        'client\RecipeBuilderScreen.java',
        'client\VanillaRecipesScreen.java'
    )
    foreach ($relative in $requiredFiles) {
        Assert-Condition (Test-Path -LiteralPath (Join-Path $base $relative)) "Fonctionnalité principale absente : $relative"
    }
    $recipe = Read-Text (Join-Path $base 'CustomRecipeEntry.java')
    Assert-ContainsAll $recipe @('ingredient_counts', 'key_counts', 'known_by_default', 'quick_add', 'required_mods', 'corrupted', 'conflicting_recipes', 'same_shape_recipes') 'CustomRecipeEntry'
    $config = Read-Text (Join-Path $base 'ModConfig.java')
    Assert-ContainsAll $config @('global_library', 'custom_items', 'world_configs', 'editor_world_id') 'ModConfig'
    $configLoader = Read-Text (Join-Path $base 'ConfigLoader.java')
    Assert-ContainsAll $configLoader @('importFrom(', 'importLibraryFrom(', 'importLibraryInto(', 'sameRecipe(', 'recipeFingerprint(') 'ConfigLoader'
    return 'modèle de recette, objets, cibles, intégrité et import/export présents'
}

function Test-Version151ParityContract {
    param([string]$ProjectRoot)
    $client = Join-Path $ProjectRoot 'src\main\java\fr\zazac1\customrecipe\client'
    foreach ($relative in @('DatapackExporter.java', 'DatapackExportScreen.java', 'ExportFormatScreen.java')) {
        Assert-Condition (Test-Path -LiteralPath (Join-Path $client $relative)) "Export 1.5.1 absent : $relative"
    }

    $builder = Read-Text (Join-Path $client 'RecipeBuilderScreen.java')
    $builderMarkers = @(
        'VISIBLE_SHAPELESS_ROWS = 4',
        'maxVisibleSuggestions()',
        'ingredientCountLabelX()',
        'resultCountFieldX()',
        'heldAlternatives.size()',
        'UiText.tr("customrecipe.builder.alternative_count", row.alternativeCount())',
        'entry.alternativeCount())'
    )
    Assert-ContainsAll $builder $builderMarkers 'RecipeBuilderScreen 1.5.1'

    $sprites = Read-Text (Join-Path $client 'CustomRecipeSprites.java')
    $recipes = Read-Text (Join-Path $client 'CustomRecipesScreen.java')
    Assert-Condition -Condition ($sprites.Contains('drawToggle(') -and $recipes.Contains('CustomRecipeSprites.drawToggle(')) -Message "La surbrillance des bascules Shaped/Known by default n’est pas complète."

    $modal = Read-Text (Join-Path $client 'SaveChangesScreen.java')
    Assert-Condition ($modal.Contains('-10_000, -10_000') -or
        $modal.Contains('context.extractWithoutMouse(() -> returnTo.extractRenderState(context))')) `
        'Le menu derrière la confirmation peut encore réagir au survol.'

    $config = Read-Text (Join-Path $client 'ConfigScreen.java')
    $configMarkers = @(
        'new ExportFormatScreen(this)',
        'exportShareFile()',
        '-custom-recipes.json'
    )
    Assert-ContainsAll $config $configMarkers 'ConfigScreen export 1.5.1'

    $dialogs = Read-Text (Join-Path $client 'WindowsFileDialogs.java')
    $dialogMarkers = @(
        'saveZip(',
        'restoreMinecraftFocus()'
    )
    Assert-ContainsAll $dialogs $dialogMarkers 'Sélecteur de fichiers 1.5.1'

    $exporter = Read-Text (Join-Path $client 'DatapackExporter.java')
    $exporterMarkers = @(
        'pack.mcmeta',
        'CREDITS.txt',
        'LICENSE.txt',
        'EXPORT_REPORT.txt',
        '1.16.5',
        '1.21.1',
        '26.3',
        'hasCountedIngredients()',
        'hasDistinctIngredients()'
    )
    Assert-ContainsAll $exporter $exporterMarkers 'DatapackExporter'
    return 'éditeur et exports 1.5.1 alignés sur la référence Fabric 26.3'
}

function Test-DatapackVersionMatrixContract {
    param([string]$ProjectRoot)
    $exporter = Read-Text (Join-Path $ProjectRoot 'src\main\java\fr\zazac1\customrecipe\client\DatapackExporter.java')
    $screen = Read-Text (Join-Path $ProjectRoot 'src\main\java\fr\zazac1\customrecipe\client\DatapackExportScreen.java')
    $expected = [ordered]@{
        '1.16.5' = 6
        '1.18.2' = 9
        '1.19.2' = 10
        '1.20.1' = 15
        '1.21.1' = 48
        '1.21.8' = 81
        '1.21.10' = 88
        '1.21.11' = 94
        '26.1' = 101
        '26.2' = 107
        '26.3' = 121
    }
    if ((Split-Path -Leaf $ProjectRoot) -eq 'Fabric_26.4') { $expected['26.4'] = 129 }
    foreach ($entry in $expected.GetEnumerator()) {
        $pattern = 'add\(versions,\s*"' + [regex]::Escape($entry.Key) + '",\s*' + $entry.Value + '\s*,'
        Assert-Condition ([regex]::IsMatch($exporter, $pattern)) `
            "Matrice datapack incomplète : $($entry.Key) doit utiliser le format $($entry.Value)."
    }
    Assert-ContainsAll $exporter @(
        'spec.modernIngredients()',
        'spec.modernResult()',
        'spec.singularRecipeFolder()',
        'spec.modernPackMetadata()',
        'uniqueRecipeName(',
        'safeNamespace(',
        'EXPORT_REPORT.txt',
        'LICENSE.txt'
    ) "Matrice d’export datapack"
    Assert-Condition ($screen -match '(?s)(trimToWidth|plainSubstrByWidth)\s*\(\s*.*translatable\(\s*"customrecipe\.export\.datapack\.supported"\s*,\s*DatapackExporter\.supportedVersions\(\)\s*\)\.getString\(\)\s*,\s*panelWidth\s*-\s*60') `
        'Le libellé traduit des versions datapack doit être tronqué dans son ensemble, préfixe compris.'
    return "$($expected.Count) versions Minecraft, schémas de recette, noms uniques, rapport et licence vérifiés"
}

function Test-TranslationPlaceholderParity {
    param([string]$ProjectRoot)
    $langRoot = Join-Path $ProjectRoot 'src\main\resources\assets\customrecipe\lang'
    $englishPath = Join-Path $langRoot 'en_us.json'
    $english = Get-Content -LiteralPath $englishPath -Raw | ConvertFrom-Json -AsHashtable
    $files = @(Get-ChildItem -LiteralPath $langRoot -File -Filter '*.json')
    foreach ($file in $files) {
        $translation = Get-Content -LiteralPath $file.FullName -Raw | ConvertFrom-Json -AsHashtable
        foreach ($key in $english.Keys) {
            Assert-Condition ($translation.ContainsKey($key)) "$($file.Name) : traduction absente pour $key."
            Assert-Condition (-not [string]::IsNullOrWhiteSpace([string]$translation.Item($key))) "$($file.Name) : traduction vide pour $key."
            $englishValue = [string]$english.Item($key)
            $translatedValue = [string]$translation.Item($key)
            $expected = @([regex]::Matches($englishValue, '%s|%d') |
                ForEach-Object Value)
            $actual = @([regex]::Matches($translatedValue, '%s|%d') |
                ForEach-Object Value)
            $expectedText = $expected -join ' '
            $actualText = $actual -join ' '
            Assert-Condition (($expected -join ',') -eq ($actual -join ',')) `
                "$($file.Name) / $key : placeholders '$actualText' au lieu de '$expectedText'."
        }
    }
    $clientSources = Join-Path $ProjectRoot 'src\main\java\fr\zazac1\customrecipe\client'
    foreach ($source in (Get-ChildItem -LiteralPath $clientSources -File -Filter '*.java')) {
        $code = Get-Content -LiteralPath $source.FullName -Raw
        foreach ($reference in [regex]::Matches($code, '"(?<key>customrecipe\.[a-z0-9_]+(?:\.[a-z0-9_]+)*)"')) {
            $key = $reference.Groups['key'].Value
            Assert-Condition ($english.ContainsKey($key)) "$($source.Name) : clé de traduction inconnue $key."
        }
    }
    return "$($files.Count) langues complètes, placeholders alignés et références de l'interface résolues"
}

function Test-ServerOnlyCompatibilityContract {
    param([pscustomobject]$Definition, [string]$ProjectRoot)

    if ($Definition.Loader -eq 'fabric') {
        $metadata = Read-Text (Join-Path $ProjectRoot 'src\main\resources\fabric.mod.json') | ConvertFrom-Json
        if ($Definition.Name -eq 'Fabric_1.20.1') {
            $targetJava = [int]$Definition.Bytecode
            Assert-Condition ([string]$metadata.depends.java -ceq ">=$targetJava") "La métadonnée Fabric exige Java $($metadata.depends.java) au lieu de >=$targetJava."
            $mixinConfig = Read-Text (Join-Path $ProjectRoot 'src\main\resources\customrecipe.mixins.json') | ConvertFrom-Json
            Assert-Condition ([string]$mixinConfig.compatibilityLevel -ceq 'JAVA_17') 'Le niveau de compatibilité Mixin de Fabric 1.20.1 doit rester JAVA_17.'
        }
        Assert-Condition ('modmenu' -notin $metadata.depends.PSObject.Properties.Name) 'Mod Menu est encore une dépendance Fabric obligatoire.'
        Assert-Condition ('modmenu' -in $metadata.suggests.PSObject.Properties.Name) 'Mod Menu doit rester déclaré comme intégration facultative.'
        $buildScript = Read-Text (Join-Path $ProjectRoot 'build.gradle')
        Assert-Condition ($buildScript -match '(?m)^\s*(modCompileOnly|compileOnly)\s+"com\.terraformersmc:modmenu:') 'Mod Menu doit être présent uniquement à la compilation.'
        $serverNetworking = Read-Text (Join-Path $ProjectRoot 'src\main\java\fr\zazac1\customrecipe\ServerConfigNetworking.java')
        $sendCount = ([regex]::Matches($serverNetworking, 'ServerPlayNetworking\.send\(')).Count
        $guardCount = ([regex]::Matches($serverNetworking, 'ServerPlayNetworking\.canSend\(')).Count
        Assert-Condition ($guardCount -ge $sendCount) 'Tous les envois Fabric serveur-vers-client ne sont pas protégés par canSend.'
    } else {
        $networking = Read-Text (Join-Path $ProjectRoot 'src\main\java\fr\zazac1\customrecipe\ModNetworking.java')
        if ($Definition.Loader -eq 'forge') {
            Assert-Condition ($networking.Contains('NetworkRegistry.ABSENT')) 'Le canal Forge ne tolère pas un client sans le mod.'
            Assert-Condition ($networking.Contains('NetworkRegistry.ACCEPTVANILLA')) 'Le canal Forge ne tolère pas un client vanilla.'
            Assert-Condition ($networking.Contains('if (canSend(player))')) 'Les paquets Forge serveur-vers-client ne sont pas protégés par canSend.'
        } else {
            Assert-Condition ($networking.Contains('event.registrar("1").optional()')) 'Les payloads NeoForge ne sont pas facultatifs.'
            Assert-Condition ($networking.Contains('hasChannel(')) 'Les paquets NeoForge serveur-vers-client ne vérifient pas le canal distant.'
        }
    }

    $legacySyncVersions = @('Fabric_1.20.1', 'Forge_1.16.5', 'Forge_1.18.2', 'Forge_1.19.2', 'Forge_1.20.1', 'NeoForge_1.21.1')
    if ($Definition.Name -in $legacySyncVersions) {
        $mixins = Read-Text (Join-Path $ProjectRoot 'src\main\resources\customrecipe.mixins.json')
        $syncMixin = Read-Text (Join-Path $ProjectRoot 'src\main\java\fr\zazac1\customrecipe\mixin\SynchronizeRecipesPacketMixin.java')
        Assert-Condition ($mixins.Contains('SynchronizeRecipesPacketMixin')) "Le mixin de synchronisation des recettes n’est pas déclaré."
        Assert-Condition ($syncMixin.Contains('CustomItemCraftingRecipe')) 'Les recettes à composants ne sont pas déballées pour les clients sans mod.'
        Assert-Condition ($syncMixin.Contains('VariantFilteredCraftingRecipe')) 'Les filtres de variantes ne sont pas déballés pour les clients sans mod.'
        Assert-Condition ($syncMixin.Contains('DisabledCraftingRecipe')) 'Les recettes désactivées ne sont pas filtrées de la synchronisation.'
        if ($Definition.Name -eq 'Forge_1.16.5') {
            Assert-ContainsAll $syncMixin @('method = "<init>(Ljava/util/Collection;)V"', 'argsOnly = true', 'ordinal = 0') 'Constructeur du paquet de recettes Forge 1.16.5'
        }
    }

    $modernFabricSyncTargets = @{
        'Fabric_1.21.11' = 'RecipeSyncPayloadS2C$Entry'
        'Fabric_26.1.x' = 'ClientboundRecipeSyncPayload$Entry'
        'Fabric_26.2' = 'ClientboundRecipeSyncPayload$Entry'
        'Fabric_26.3' = 'ClientboundRecipeSyncPayload$Entry'
        'Fabric_26.4' = 'ClientboundRecipeSyncPayload$Entry'
    }
    if ($modernFabricSyncTargets.ContainsKey($Definition.Name)) {
        $mixins = Read-Text (Join-Path $ProjectRoot 'src\main\resources\customrecipe.mixins.json')
        $syncMixin = Read-Text (Join-Path $ProjectRoot 'src\main\java\fr\zazac1\customrecipe\mixin\FabricRecipeSyncEntryMixin.java')
        $customRecipe = Read-Text (Join-Path $ProjectRoot 'src\main\java\fr\zazac1\customrecipe\CustomItemCraftingRecipe.java')
        $entrypoint = Read-Text (Join-Path $ProjectRoot 'src\main\java\fr\zazac1\customrecipe\CustomRecipeMod.java')
        $buildScript = Read-Text (Join-Path $ProjectRoot 'build.gradle')
        Assert-Condition ($mixins.Contains('FabricRecipeSyncEntryMixin')) "Le mixin de synchronisation Fabric moderne n’est pas déclaré."
        Assert-Condition ($syncMixin.Contains($modernFabricSyncTargets[$Definition.Name])) "Le mixin ne vise pas le payload Fabric utilisé par cette version."
        Assert-Condition ($syncMixin.Contains('CustomItemCraftingRecipe')) "Les recettes avec quantité ne sont pas déballées avant l’encodage Fabric."
        Assert-Condition ($syncMixin.Contains('VariantFilteredCraftingRecipe')) "Les filtres de variantes ne sont pas déballés avant l’encodage Fabric."
        Assert-Condition ($syncMixin.Contains('DisabledCraftingRecipe')) "Les recettes désactivées ne sont pas filtrées avant l’encodage Fabric."
        Assert-Condition ($syncMixin.Contains('custom.delegate()')) "Le délégué vanilla de la recette avec quantité n’est pas synchronisé."
        $delegateSignature = 'public CraftingRecipe delegate' + [char]40 + [char]41
        Assert-Condition -Condition ($customRecipe.Contains($delegateSignature)) -Message 'CustomItemCraftingRecipe doit exposer son délégué vanilla.'
        Assert-Condition ($entrypoint.Contains('installRecipeSyncValidationIfRequested()')) "Le test de régression Fabric n’est pas activable au démarrage."
        Assert-Condition ($buildScript.Contains("project.hasProperty('recipeSyncValidation')")) "La source du test de régression Fabric n’est pas branchée par Gradle."
    }

    'canaux facultatifs, envois gardés et synchronisation vanilla sécurisée'
}

function Test-ClientScreensSingleBlurContract {
    param([string]$ProjectRoot)
    $clientRoot = Join-Path $ProjectRoot 'src\main\java\fr\zazac1\customrecipe\client'
    $clientSources = (Get-ChildItem -LiteralPath $clientRoot -Filter '*.java' -File |
        ForEach-Object { Read-Text $_.FullName }) -join "`n"
    Assert-Condition -Condition ($clientSources -notmatch 'extractBackground\s*\(') -Message "Un écran client redemande le fond flouté et peut provoquer 'Can only blur once per frame'."

    foreach ($relative in @('ConfigScreen.java', 'ModSettingsScreen.java')) {
        $screen = Read-Text (Join-Path $clientRoot $relative)
        Assert-Condition -Condition ($screen -match '(ctx|context)\.fillGradient\s*\(\s*0\s*,\s*0\s*,\s*width\s*,\s*height') -Message "$relative ne fournit plus son fond non flouté de remplacement."
    }
    return 'tous les écrans client utilisent un fond sombre local sans seconde demande de flou'
}

function Test-NeoForge12111SingleBlurContract {
    param([string]$ProjectRoot)
    $clientRoot = Join-Path $ProjectRoot 'src\main\java\fr\zazac1\customrecipe\client'
    $clientSources = (Get-ChildItem -LiteralPath $clientRoot -Filter '*.java' -File |
        ForEach-Object { Read-Text $_.FullName }) -join "`n"
    Assert-Condition -Condition ($clientSources -notmatch '(?m)^\s+renderBackground\s*\(') -Message "Un écran NeoForge 1.21.11 appelle renderBackground avant Screen#render et provoque 'Can only blur once per frame'."
    return "Screen#render reste l’unique propriétaire du flou NeoForge 1.21.11"
}

function Test-Fabric1218PlusSingleBlurContract {
    param([string]$ProjectRoot)
    $clientRoot = Join-Path $ProjectRoot 'src\main\java\fr\zazac1\customrecipe\client'
    $clientSources = (Get-ChildItem -LiteralPath $clientRoot -Filter '*.java' -File |
        ForEach-Object { Read-Text $_.FullName }) -join "`n"
    Assert-Condition -Condition ($clientSources -notmatch '(?m)^\s+renderBackground\s*\(') -Message "Un écran Fabric 1.21.8+ appelle renderBackground pendant Screen#render et provoque 'Can only blur once per frame'."

    foreach ($relative in @(
        'ConfigScreen.java', 'CustomItemsScreen.java', 'CustomRecipesScreen.java',
        'IngredientAlternativesScreen.java', 'ModSettingsScreen.java', 'RecipeBuilderScreen.java',
        'RecipeTargetSelectScreen.java', 'RecipeWorldsScreen.java', 'ServerJsonScreen.java',
        'VanillaRecipeDetailsScreen.java', 'VanillaRecipesScreen.java', 'WorldRecipesScreen.java'
    )) {
        $screen = Read-Text (Join-Path $clientRoot $relative)
        Assert-Condition -Condition ($screen -match '(ctx|context)\.fillGradient\s*\(\s*0\s*,\s*0\s*,\s*width\s*,\s*height') -Message "$relative ne fournit plus son fond sombre local sans flou."
    }
    return "Screen#render reste l’unique propriétaire du flou et les douze écrans gardent un fond sombre local"
}

function Test-LocalWorldDirectoryContract {
    param([string]$ProjectRoot)
    $clientInitPath = Join-Path $ProjectRoot 'src\main\java\fr\zazac1\customrecipe\client\ClientInit.java'
    $clientInit = Read-Text $clientInitPath
    if (-not $clientInit.Contains('currentLocalWorldDirectory(')) {
        return 'non applicable à cette branche historique'
    }
    Assert-ContainsAll $clientInit @(
        'Path serverDirectory =',
        '.toAbsolutePath().normalize()',
        'saves.equals(serverDirectory.getParent())',
        'return serverDirectory'
    ) 'ClientInit world identity'
    $serverPathIndex = $clientInit.IndexOf('Path serverDirectory =')
    $displayNameIndex = $clientInit.IndexOf('String levelName =', $serverPathIndex)
    Assert-Condition -Condition ($serverPathIndex -ge 0 -and $displayNameIndex -gt $serverPathIndex) `
        -Message 'Le nom affiché du monde est encore consulté avant le vrai dossier serveur.'
    return 'le dossier serveur réel est prioritaire sur les noms de monde dupliqués'
}

function Test-RecipeBuilderLayerContract {
    param([string]$ProjectRoot)
    $variant = Split-Path -Leaf $ProjectRoot
    $builderPath = Join-Path $ProjectRoot 'src\main\java\fr\zazac1\customrecipe\client\RecipeBuilderScreen.java'
    $builder = Read-Text $builderPath

    # Every supported GUI API must draw a slot item first and its count/alternative marker afterwards.
    Assert-Condition -Condition ($builder -match '(?s)(drawItem|renderItem|\.item)\(stack,.*?(drawItemInSlot|drawStackOverlay|renderItemDecorations|itemDecorations)\(') `
        -Message 'Les décorations de quantité/alternatives ne sont plus garanties après les objets placés.'

    # The erase cursor is rendered by the same held-item branch, so both the carried item and the cross
    # must enter an explicit layer above the slots instead of relying on renderer batching order.
    Assert-Condition -Condition ($builder -match '(?s)int ghostY\s*=.*?(HELD_ITEM_LAYER_Z|createNewRootLayer\(\)|nextStratum\(\)).*?if\s*\(heldItemId\.isEmpty\(\)\).*?CustomRecipeSprites\.REJECT.*?(drawItem|renderItem|\.item)\(heldItem') `
        -Message "L’objet porté ou la croix d’effacement n’utilise pas une couche supérieure explicite sur $variant."

    if ($variant -in @('Fabric_1.20.1', 'Fabric_1.21.1', 'Forge_1.16.5', 'Forge_1.18.2',
            'Forge_1.19.2', 'Forge_1.20.1', 'NeoForge_1.21.1')) {
        Assert-ContainsAll $builder @('HELD_ITEM_LAYER_Z', '500.0F', 'translate(0.0F, 0.0F, HELD_ITEM_LAYER_Z)') 'Couche Z du curseur'
    } elseif ($variant -in @('Fabric_1.21.8', 'Fabric_1.21.10', 'Fabric_1.21.11')) {
        Assert-Condition -Condition ($builder.Contains('ctx.createNewRootLayer();')) `
            -Message "$variant ne crée pas de couche racine pour l’objet tenu."
    } else {
        Assert-Condition -Condition ($builder.Contains('ctx.nextStratum();')) `
            -Message "$variant ne crée pas de stratum pour l’objet tenu."
    }

    return 'objets de slot < quantités/alternatives < objet ou croix porté par le curseur'
}

function Test-DistinctAlternativesContract {
    param([string]$ProjectRoot)
    $base = Join-Path $ProjectRoot 'src\main\java\fr\zazac1\customrecipe'

    $entry = Read-Text (Join-Path $base 'CustomRecipeEntry.java')
    Assert-ContainsAll $entry @('ingredient_distinct', 'key_distinct',
        'ingredientRequiresDistinct(', 'keyRequiresDistinct(', 'hasDistinctIngredients(') 'CustomRecipeEntry 1.5.0'

    $loader = Read-Text (Join-Path $base 'ConfigLoader.java')
    Assert-ContainsAll $loader @('ingredient_distinct', 'key_distinct') 'ConfigLoader 1.5.0'

    $recipe = Read-Text (Join-Path $base 'CustomItemCraftingRecipe.java')
    Assert-ContainsAll $recipe @('distinctGroup(', 'matchingToken(', 'keyRequiresDistinct(',
        'ingredientRequiresDistinct(') 'CustomItemCraftingRecipe 1.5.0'

    $mixin = Read-Text (Join-Path $base 'mixin\ServerRecipeManagerMixin.java')
    Assert-ContainsAll $mixin @('hasDistinctIngredients()') 'ServerRecipeManagerMixin 1.5.0'

    $builder = Read-Text (Join-Path $base 'client\RecipeBuilderScreen.java')
    Assert-ContainsAll $builder @('selectedIngredientRequiresDistinct(',
        'setSelectedIngredientRequiresDistinct(', 'ingredient_distinct', 'key_distinct',
        'selectPaletteGroup(') 'RecipeBuilderScreen 1.5.0'

    $alternatives = Read-Text (Join-Path $base 'client\IngredientAlternativesScreen.java')
    Assert-ContainsAll $alternatives @('customrecipe.alternatives.distinct',
        'setSelectedIngredientRequiresDistinct(') 'IngredientAlternativesScreen 1.5.0'

    $language = Read-Text (Join-Path $ProjectRoot 'src\main\resources\assets\customrecipe\lang\en_us.json')
    Assert-ContainsAll $language @('customrecipe.builder.group_use', 'customrecipe.builder.group_distinct',
        'customrecipe.alternatives.distinct_hint') 'Traductions 1.5.0'

    return 'alternatives distinctes, réutilisation des groupes, persistance et contrôle du craft présents'
}

function Test-GlobalDefaultRecipeContract {
    param([string]$ProjectRoot)
    $base = Join-Path $ProjectRoot 'src\main\java\fr\zazac1\customrecipe'
    $modConfig = Read-Text (Join-Path $base 'ModConfig.java')
    Assert-ContainsAll $modConfig @('global_disabled_recipes', 'global_disabled_recipe_variants') 'ModConfig 1.4.6'

    $worldConfig = Read-Text (Join-Path $base 'WorldRecipeConfig.java')
    Assert-ContainsAll $worldConfig @('enabled_recipes', 'enabled_recipe_variants') 'WorldRecipeConfig 1.4.6'

    $loader = Read-Text (Join-Path $base 'ConfigLoader.java')
    Assert-ContainsAll $loader @('effectiveDisabledRecipes(', 'effectiveDisabledRecipeVariants(', 'normalizeGlobalDefaultRecipeRules(') 'ConfigLoader 1.4.6'

    $configScreen = Read-Text (Join-Path $base 'client\ConfigScreen.java')
    Assert-ContainsAll $configScreen @('vanilla.active = true', 'toggleDefaultRecipe(', 'toggleDefaultRecipeVariant(', 'global_disabled_recipes') 'ConfigScreen 1.4.6'

    $vanillaScreen = Read-Text (Join-Path $base 'client\VanillaRecipesScreen.java')
    Assert-ContainsAll $vanillaScreen @('isDefaultRecipeDisabled(', 'toggleDefaultRecipe(', 'effectiveDisabledRecipes()') 'VanillaRecipesScreen 1.4.6'

    $mixinDirectory = Join-Path $base 'mixin'
    $mixinSources = (Get-ChildItem -LiteralPath $mixinDirectory -Filter '*.java' -File |
        ForEach-Object { Read-Text $_.FullName }) -join "`n"
    Assert-ContainsAll $mixinSources @('effectiveDisabledRecipes(', 'effectiveDisabledRecipeVariants(') 'Mixins 1.4.6'
    Assert-Condition -Condition ($mixinSources.Contains('DisabledCraftingRecipe') -or
        ($mixinSources.Contains('filterCachedFirst') -or $mixinSources.Contains('customrecipe$filterPreferred')) -or
        (($ProjectRoot -match 'Forge_1\.(16\.5|18\.2)$') -and $mixinSources.Contains('filterFirst'))) `
        -Message 'Aucun blocage de crafting couvrant la recherche préférée ou mise en cache.'

    return 'politique globale, exceptions monde, interface et blocage effectif présents'
}

function Test-AutomaticGlobalLibraryContract {
    param([string]$ProjectRoot)
    $base = Join-Path $ProjectRoot 'src\main\java\fr\zazac1\customrecipe'

    $recipe = Read-Text (Join-Path $base 'CustomRecipeEntry.java')
    Assert-ContainsAll $recipe @('global_auto_add', 'global_library_source_id') 'CustomRecipeEntry 1.4.7'

    $loader = Read-Text (Join-Path $base 'ConfigLoader.java')
    Assert-ContainsAll $loader @('ensureAutomaticLibraryRecipesForWorld(',
        'synchronizeAutomaticLibraryRecipes(', 'global_auto_add', 'global_library_source_id') 'ConfigLoader 1.4.7'

    $assignments = Read-Text (Join-Path $base 'WorldRecipeAssignments.java')
    Assert-ContainsAll $assignments @('ensureAutomaticLibraryRecipesForWorld(activeWorldId, activeWorldName)') 'WorldRecipeAssignments 1.4.7'

    $screen = Read-Text (Join-Path $base 'client\CustomRecipesScreen.java')
    Assert-ContainsAll $screen @('customrecipe.state.all_worlds',
        'recipe.global_auto_add = !Boolean.TRUE.equals(recipe.global_auto_add)') 'CustomRecipesScreen 1.4.7'

    $builder = Read-Text (Join-Path $base 'client\RecipeBuilderScreen.java')
    Assert-ContainsAll $builder @('editingEntry.global_auto_add', 'entry.global_library_source_id = null') 'RecipeBuilderScreen 1.4.7'

    $language = Read-Text (Join-Path $ProjectRoot 'src\main\resources\assets\customrecipe\lang\en_us.json')
    Assert-ContainsAll $language @('customrecipe.state.all_worlds') 'Traductions 1.4.7'

    return 'état All Worlds, synchronisation des mondes existants et initialisation des nouveaux mondes présents'
}

function Test-AllMenusSmokeContract {
    param([string]$ProjectRoot)

    $screenRoot = Join-Path $ProjectRoot 'src\main\java\fr\zazac1\customrecipe\client'
    $expectedScreens = @(
        'ConfigScreen', 'CustomItemsScreen', 'CustomRecipesScreen', 'DatapackExportScreen',
        'ExportFormatScreen', 'ImportConfigurationScreen', 'ImportGlobalLibraryScreen',
        'IngredientAlternativesScreen', 'ModSettingsScreen', 'RecipeBuilderScreen',
        'RecipeTargetSelectScreen', 'RecipeWorldsScreen', 'RenameCustomItemScreen',
        'SaveChangesScreen', 'ServerJsonScreen', 'VanillaRecipeDetailsScreen',
        'VanillaRecipesScreen', 'WorldRecipesScreen'
    )
    $missing = @($expectedScreens | Where-Object {
        -not (Test-Path -LiteralPath (Join-Path $screenRoot "$_.java") -PathType Leaf)
    })
    Assert-Condition ($missing.Count -eq 0) "Écrans absents : $($missing -join ', ')"

    $build = Read-Text (Join-Path $ProjectRoot 'build.gradle')
    Assert-ContainsAll $build @(
        "project.hasProperty('clientStartupValidation')",
        "sourceSets.main.java.srcDir '../validation/client-smoke/src/main/java'",
        "exclude 'fr/zazac1/customrecipe/validation/**'"
    ) 'Branchement du parcours client'

    $entrypoint = Read-Text (Join-Path $ProjectRoot 'src\main\java\fr\zazac1\customrecipe\CustomRecipeMod.java')
    Assert-ContainsAll $entrypoint @(
        'installClientStartupValidationIfRequested()',
        'fr.zazac1.customrecipe.validation.MenuSmokeValidation',
        '.getMethod("install").invoke(null)'
    ) 'Activation du parcours client'

    $sharedRunner = Read-Text (Join-Path $PSScriptRoot 'client-smoke\src\main\java\fr\zazac1\customrecipe\validation\MenuSmokeValidation.java')
    foreach ($screen in $expectedScreens) {
        Assert-Condition ($sharedRunner.Contains("fr.zazac1.customrecipe.client.$screen")) `
            "Le parcours partagé n'ouvre pas $screen."
    }
    Assert-ContainsAll $sharedRunner @(
        'simpleName.equals("TitleScreen")',
        'simpleName.equals("MainMenuScreen")',
        '"net.minecraft.util.ScreenShotHelper"'
    ) 'Compatibilité du menu principal moderne et 1.16.5'
    return "18 classes d’écran présentes, branchées, compatibles avec les menus principaux modernes et 1.16.5, et exclues des JAR de publication"
}

function Invoke-GradleBuild {
    param([pscustomobject]$Definition, [string]$ProjectRoot, [string]$Task)
    $javaHome = Get-JavaHomeForMajor $Definition.Java
    $previousJavaHome = $env:JAVA_HOME
    try {
        $env:JAVA_HOME = $javaHome
        if (-not $env:GRADLE_USER_HOME) {
            $env:GRADLE_USER_HOME = Join-Path $ProjectRoot '.gradle-user'
        }
        $arguments = @($Task, '--no-daemon', '--console=plain', '-PskipLocalDeployment=true')
        if ($RerunTasks) { $arguments += '--rerun-tasks' }
        Push-Location -LiteralPath $ProjectRoot
        try {
            $output = @(& '.\gradlew.bat' @arguments 2>&1)
            $exitCode = $LASTEXITCODE
        } finally {
            Pop-Location
        }
        if ($exitCode -ne 0) {
            $tail = ($output | Select-Object -Last 25) -join [Environment]::NewLine
            throw "Gradle $Task a échoué ($exitCode).`n$tail"
        }
        return "Gradle $Task réussi avec JDK $($Definition.Java)"
    } finally {
        $env:JAVA_HOME = $previousJavaHome
    }
}

function Read-RuntimeLog {
    param([string]$Path)
    if (-not (Test-Path -LiteralPath $Path -PathType Leaf)) { return '' }
    try { return [string](Get-Content -LiteralPath $Path -Raw -ErrorAction Stop) } catch { return '' }
}

function Get-ClientStartupFingerprint {
    param([string]$ProjectRoot)

    $files = [System.Collections.Generic.List[System.IO.FileInfo]]::new()
    foreach ($relativePath in @('build.gradle', 'gradle.properties', 'settings.gradle')) {
        $path = Join-Path $ProjectRoot $relativePath
        if (Test-Path -LiteralPath $path -PathType Leaf) { $files.Add((Get-Item -LiteralPath $path)) }
    }
    $sourceRoot = Join-Path $ProjectRoot 'src\main'
    if (Test-Path -LiteralPath $sourceRoot -PathType Container) {
        foreach ($file in Get-ChildItem -LiteralPath $sourceRoot -Recurse -File) { $files.Add($file) }
    }
    foreach ($sharedPath in @(
        (Join-Path $PSScriptRoot 'client-startup.init.gradle'),
        (Join-Path $PSScriptRoot 'run-all-tests.ps1'),
        (Join-Path $PSScriptRoot 'runtime-log-checks.ps1'),
        (Join-Path $PSScriptRoot 'client-smoke\src\main\java\fr\zazac1\customrecipe\validation\MenuSmokeValidation.java')
    )) {
        Assert-Condition (Test-Path -LiteralPath $sharedPath -PathType Leaf) "Fichier du test client absent : $sharedPath"
        $files.Add((Get-Item -LiteralPath $sharedPath))
    }

    $lines = foreach ($file in $files | Sort-Object FullName -Unique) {
        '{0}|{1}' -f $file.FullName, (Get-FileHash -LiteralPath $file.FullName -Algorithm SHA256).Hash
    }
    $sha = [System.Security.Cryptography.SHA256]::Create()
    try {
        $bytes = [System.Text.Encoding]::UTF8.GetBytes(($lines -join "`n"))
        return ([System.BitConverter]::ToString($sha.ComputeHash($bytes))).Replace('-', '').ToLowerInvariant()
    } finally {
        $sha.Dispose()
    }
}

function Read-ClientStartupEvidence {
    param([string]$Path)
    if (-not (Test-Path -LiteralPath $Path -PathType Leaf)) { return $null }
    try { return (Get-Content -LiteralPath $Path -Raw | ConvertFrom-Json) } catch { return $null }
}

function Wait-RuntimeMarker {
    param(
        [System.Diagnostics.Process]$Process,
        [string]$LogPath,
        [string]$Pattern,
        [int]$TimeoutSeconds,
        [int]$AfterIndex = 0,
        [string]$Description
    )

    $deadline = (Get-Date).AddSeconds($TimeoutSeconds)
    do {
        [string]$text = Read-RuntimeLog $LogPath
        Assert-MinecraftRuntimeLogClean -Text $text -Context $LogPath
        if ($text.Length -gt $AfterIndex) {
            $match = [regex]::Match($text.Substring($AfterIndex), $Pattern)
            if ($match.Success) { return $AfterIndex + $match.Index + $match.Length }
        }
        if ($Process.HasExited) {
            $tail = ($text -split "`r?`n" | Select-Object -Last 30) -join [Environment]::NewLine
            throw "Le processus Minecraft s'est arrêté avant $Description.`n$tail"
        }
        Start-Sleep -Milliseconds 500
    } while ((Get-Date) -lt $deadline)

    $tail = ((Read-RuntimeLog $LogPath) -split "`r?`n" | Select-Object -Last 30) -join [Environment]::NewLine
    throw "Délai dépassé pendant $Description ($TimeoutSeconds s).`n$tail"
}

function Invoke-ClientStartupValidation {
    param(
        [pscustomobject]$Definition,
        [string]$ProjectRoot,
        [int]$TimeoutSeconds,
        [int]$PreparationTimeoutSeconds
    )

    $fingerprint = Get-ClientStartupFingerprint $ProjectRoot
    $evidenceRoot = Join-Path $reportDirectory 'client-startup'
    $versionEvidenceRoot = Join-Path $evidenceRoot $Definition.Name
    $evidencePath = Join-Path $versionEvidenceRoot 'result.json'
    if ($ResumeClientStartup) {
        $cached = Read-ClientStartupEvidence $evidencePath
        $hasScreenshots = $cached -and ($cached.PSObject.Properties.Name -contains 'screenshots') -and
            @($cached.screenshots).Count -eq 18 -and
            @($cached.screenshots | Where-Object { -not (Test-Path -LiteralPath $_ -PathType Leaf) }).Count -eq 0
        if ($cached -and $cached.status -eq 'PASS' -and $cached.fingerprint -eq $fingerprint -and $hasScreenshots) {
            return "preuve identique réutilisée : 18 menus et 18 captures ($($cached.tested_at))"
        }
    }

    $javaHome = Get-JavaHomeForMajor $Definition.Java
    $runtimeRoot = [System.IO.Path]::GetFullPath((Join-Path $ProjectRoot 'validation\runtime\client-startup'))
    $validationRoot = [System.IO.Path]::GetFullPath((Join-Path $ProjectRoot 'validation'))
    Assert-Condition ($runtimeRoot.StartsWith($validationRoot + [System.IO.Path]::DirectorySeparatorChar,
            [System.StringComparison]::OrdinalIgnoreCase)) 'Dossier de démarrage client isolé invalide.'

    $clientLog = Join-Path $runtimeRoot 'logs\latest.log'
    $crashRoot = Join-Path $runtimeRoot 'crash-reports'
    $menuResultPath = Join-Path $runtimeRoot 'menu-smoke-result.json'
    # Reuse the validation build cache: the client is isolated by its working
    # directory, and duplicating Gradle caches per client wastes time and disk.
    $isolatedGradleHome = if ($env:GRADLE_USER_HOME) { $env:GRADLE_USER_HOME } else { Join-Path $ProjectRoot '.gradle-user' }
    New-Item -ItemType Directory -Force -Path $runtimeRoot | Out-Null
    if (Test-Path -LiteralPath $clientLog -PathType Leaf) { Remove-Item -LiteralPath $clientLog -Force }
    if (Test-Path -LiteralPath $menuResultPath -PathType Leaf) { Remove-Item -LiteralPath $menuResultPath -Force }

    $validationLanguage = if ($env:CUSTOMRECIPE_VALIDATION_LANGUAGE) { $env:CUSTOMRECIPE_VALIDATION_LANGUAGE } else {
        switch ($Definition.Name) {
            'Fabric_1.21.1' { 'es_es' }
            'Fabric_1.21.11' { 'en_gb' }
            'Forge_1.16.5' { 'fr_fr' }
            'Forge_1.20.1' { 'fr_fr' }
            'NeoForge_1.21.11' { 'fr_fr' }
            default { 'en_us' }
        }
    }
    @(
        'guiScale:3'
        'fullscreen:false'
        'onboardAccessibility:false'
        'narrator:0'
        "lang:$validationLanguage"
    ) | Set-Content -LiteralPath (Join-Path $runtimeRoot 'options.txt') -Encoding UTF8

    $initScript = [System.IO.Path]::GetFullPath((Join-Path $PSScriptRoot 'client-startup.init.gradle'))
    Assert-Condition (Test-Path -LiteralPath $initScript -PathType Leaf) "Script Gradle client absent : $initScript"

    # NeoForge's generated classpath is an ordinary build output, but Gradle may
    # still consider it up-to-date after GRADLE_USER_HOME changes. Regenerate
    # this small generated file for the active cache, including when a cached
    # path points at a different project's former validation cache. Otherwise
    # BootstrapLauncher is loaded from two different module/classpath locations.
    $neoFormRoot = Join-Path $ProjectRoot 'build\neoForm'
    if (Test-Path -LiteralPath $neoFormRoot -PathType Container) {
        foreach ($classpath in Get-ChildItem -LiteralPath $neoFormRoot -Filter 'classpath.txt' -File -Recurse |
            Where-Object { $_.Directory.Name -eq 'writeMinecraftClasspathClient' }) {
            Remove-Item -LiteralPath $classpath.FullName -Force
        }
    }

    $started = Get-Date
    $startInfo = [System.Diagnostics.ProcessStartInfo]::new()
    $startInfo.FileName = $env:ComSpec
    $startInfo.WorkingDirectory = $ProjectRoot
    $startInfo.UseShellExecute = $false
    $startInfo.CreateNoWindow = $true
    $startInfo.RedirectStandardOutput = $true
    $startInfo.RedirectStandardError = $true
    $startInfo.ArgumentList.Add('/d')
    $startInfo.ArgumentList.Add('/c')
    $startInfo.ArgumentList.Add('gradlew.bat runClient --no-daemon --console=plain -I ..\validation\client-startup.init.gradle -PclientStartupValidation -Pclient_run_dir=validation/runtime/client-startup -PskipLocalDeployment=true')
    $startInfo.Environment['JAVA_HOME'] = $javaHome
    $startInfo.Environment['GRADLE_USER_HOME'] = $isolatedGradleHome

    $process = [System.Diagnostics.Process]::new()
    $process.StartInfo = $startInfo
    $stdoutTask = $null
    $stderrTask = $null
    $failure = $null
    $copiedScreenshots = @()
    try {
        Assert-Condition ($process.Start()) 'Impossible de démarrer le client Minecraft de validation.'
        $stdoutTask = $process.StandardOutput.ReadToEndAsync()
        $stderrTask = $process.StandardError.ReadToEndAsync()

        $null = Wait-RuntimeMarker $process $clientLog '(?s).' $PreparationTimeoutSeconds 0 `
            "la préparation Gradle et la création du journal client"
        $deadline = (Get-Date).AddSeconds($TimeoutSeconds)

        $remaining = [Math]::Max(1, [int][Math]::Ceiling(($deadline - (Get-Date)).TotalSeconds))
        $null = Wait-RuntimeMarker $process $clientLog '(?i)\[CustomRecipe\].*initialized\.' $remaining 0 `
            "l'initialisation de Custom Recipe"
        $remaining = [Math]::Max(1, [int][Math]::Ceiling(($deadline - (Get-Date)).TotalSeconds))
        $null = Wait-RuntimeMarker $process $clientLog 'Backend library:\s*LWJGL version' $remaining 0 `
            "l'initialisation du moteur graphique"
        $remaining = [Math]::Max(1, [int][Math]::Ceiling(($deadline - (Get-Date)).TotalSeconds))
        $null = Wait-RuntimeMarker $process $clientLog '(OpenAL initialized|Reloading ResourceManager)' $remaining 0 `
            "le chargement des ressources du client"
        $remaining = [Math]::Max(1, [int][Math]::Ceiling(($deadline - (Get-Date)).TotalSeconds))
        $null = Wait-RuntimeMarker $process $clientLog '\[CustomRecipe\] \[MENU SMOKE\] (PASS|FAIL)' $remaining 0 `
            "l'ouverture et la capture des dix-huit menus"

        Assert-Condition (-not $process.HasExited) "Le client s'est fermé pendant le parcours des menus."
        Assert-Condition (Test-Path -LiteralPath $menuResultPath -PathType Leaf) `
            "Le parcours des menus n’a pas produit de résultat JSON."
        $menuResult = Get-Content -LiteralPath $menuResultPath -Raw | ConvertFrom-Json
        Assert-Condition ($menuResult.status -eq 'PASS') "Parcours des menus en échec : $($menuResult.details)"
        Assert-Condition ($menuResult.PSObject.Properties.Name -contains 'screenshots') `
            'Le résultat du parcours ne contient aucune liste de captures.'
        $runtimeScreenshots = @($menuResult.screenshots)
        Assert-Condition ($runtimeScreenshots.Count -eq 18) `
            "Nombre de captures incorrect : $($runtimeScreenshots.Count), attendu : 18."

        New-Item -ItemType Directory -Force -Path $versionEvidenceRoot | Out-Null
        foreach ($runtimeScreenshot in $runtimeScreenshots) {
            $resolvedScreenshot = [System.IO.Path]::GetFullPath([string]$runtimeScreenshot)
            Assert-Condition ($resolvedScreenshot.StartsWith($runtimeRoot + [System.IO.Path]::DirectorySeparatorChar,
                    [System.StringComparison]::OrdinalIgnoreCase)) `
                "Capture hors du runtime isolé : $resolvedScreenshot"
            Assert-Condition (Test-Path -LiteralPath $resolvedScreenshot -PathType Leaf) `
                "Capture absente : $resolvedScreenshot"
            $destination = Join-Path $versionEvidenceRoot ([System.IO.Path]::GetFileName($resolvedScreenshot))
            Copy-Item -LiteralPath $resolvedScreenshot -Destination $destination -Force
            $copiedScreenshots += [System.IO.Path]::GetFullPath($destination)
        }

        $newCrashReports = @()
        if (Test-Path -LiteralPath $crashRoot -PathType Container) {
            $newCrashReports = @(Get-ChildItem -LiteralPath $crashRoot -File -Filter '*.txt' |
                Where-Object LastWriteTime -ge $started)
        }
        $crashNames = ($newCrashReports | ForEach-Object { $_.Name }) -join ', '
        Assert-Condition ($newCrashReports.Count -eq 0) `
            "Rapport de crash créé pendant le parcours : $crashNames"
    } catch {
        $failure = $_.Exception.Message
    } finally {
        if ($process -and -not $process.HasExited) {
            $process.Kill($true)
            $process.WaitForExit()
        }
    }

    $stdout = if ($stdoutTask) { $stdoutTask.GetAwaiter().GetResult() } else { '' }
    $stderr = if ($stderrTask) { $stderrTask.GetAwaiter().GetResult() } else { '' }
    New-Item -ItemType Directory -Force -Path $versionEvidenceRoot | Out-Null
    if ($failure) {
        [pscustomobject]@{
            status = 'FAIL'
            fingerprint = $fingerprint
            tested_at = (Get-Date).ToString('o')
            details = $failure
            screenshots = @($copiedScreenshots)
        } | ConvertTo-Json -Depth 4 | Set-Content -LiteralPath $evidencePath -Encoding UTF8
        $launcherTail = (($stdout + [Environment]::NewLine + $stderr) -split "`r?`n" |
            Select-Object -Last 45) -join [Environment]::NewLine
        throw "$failure`n$launcherTail"
    }

    $elapsed = [Math]::Round(((Get-Date) - $started).TotalSeconds, 1)
    [pscustomobject]@{
        status = 'PASS'
        fingerprint = $fingerprint
        tested_at = (Get-Date).ToString('o')
        elapsed_seconds = $elapsed
        language = $validationLanguage
        screenshots = @($copiedScreenshots)
    } | ConvertTo-Json -Depth 4 | Set-Content -LiteralPath $evidencePath -Encoding UTF8
    return "18 menus ouverts et rendus en $validationLanguage, 18 captures conservées, aucun crash ($elapsed s)"
}

function Invoke-InGameValidation {
    param([pscustomobject]$Definition, [string]$ProjectRoot)

    $javaHome = Get-JavaHomeForMajor $Definition.Java
    $runtimeRoot = [System.IO.Path]::GetFullPath((Join-Path $ProjectRoot 'validation\runtime'))
    $runtimeServer = [System.IO.Path]::GetFullPath((Join-Path $runtimeRoot 'server'))
    $validationRoot = [System.IO.Path]::GetFullPath((Join-Path $ProjectRoot 'validation'))
    Assert-Condition ($runtimeServer.StartsWith($validationRoot + [System.IO.Path]::DirectorySeparatorChar,
            [System.StringComparison]::OrdinalIgnoreCase)) 'Dossier de test isolé invalide.'

    $resultRoot = Join-Path $validationRoot 'logs\basic'
    $resultPath = Join-Path $resultRoot 'results.json'
    $serverLog = Join-Path $runtimeServer 'logs\latest.log'
    New-Item -ItemType Directory -Force -Path $runtimeServer, $resultRoot | Out-Null

    foreach ($generated in @($resultPath, $serverLog, (Join-Path $runtimeServer 'config\customrecipe.json'))) {
        if (Test-Path -LiteralPath $generated -PathType Leaf) { Remove-Item -LiteralPath $generated -Force }
    }
    $temporaryConfig = Join-Path $runtimeServer 'config\customrecipe.json.tmp'
    if (Test-Path -LiteralPath $temporaryConfig) { Remove-Item -LiteralPath $temporaryConfig -Recurse -Force }

    Set-Content -LiteralPath (Join-Path $runtimeServer 'eula.txt') -Value 'eula=true' -Encoding ASCII
    @(
        'online-mode=false'
        'server-ip=127.0.0.1'
        'server-port=0'
        'motd=Custom Recipe automated validation'
        'enable-command-block=false'
        'spawn-protection=0'
    ) | Set-Content -LiteralPath (Join-Path $runtimeServer 'server.properties') -Encoding ASCII

    if ($Definition.Name -eq 'Fabric_26.4') {
        $export = Join-Path $ProjectRoot 'build\datapack-smoke\matrix-26.4.zip'
        $packs = Join-Path $runtimeServer 'world\datapacks'
        Assert-Condition (Test-Path -LiteralPath $export -PathType Leaf) 'Datapack 26.4 de test absent après le build.'
        New-Item -ItemType Directory -Force -Path $packs | Out-Null
        Copy-Item -LiteralPath $export -Destination (Join-Path $packs 'customrecipe-export-test.zip') -Force
    }

    $startInfo = [System.Diagnostics.ProcessStartInfo]::new()
    $startInfo.FileName = $env:ComSpec
    $startInfo.WorkingDirectory = $ProjectRoot
    $startInfo.UseShellExecute = $false
    $startInfo.CreateNoWindow = $true
    $startInfo.RedirectStandardInput = $true
    $startInfo.RedirectStandardOutput = $true
    $startInfo.RedirectStandardError = $true
    $startInfo.ArgumentList.Add('/d')
    $startInfo.ArgumentList.Add('/c')
    $startInfo.ArgumentList.Add('gradlew.bat runServer --no-daemon --console=plain -PbasicValidation -PskipLocalDeployment=true')
    $startInfo.Environment['JAVA_HOME'] = $javaHome
    $startInfo.Environment['GRADLE_USER_HOME'] = if ($env:GRADLE_USER_HOME) { $env:GRADLE_USER_HOME } else { Join-Path $ProjectRoot '.gradle-user' }

    $process = [System.Diagnostics.Process]::new()
    $process.StartInfo = $startInfo
    $failure = $null
    $stdoutTask = $null
    $stderrTask = $null
    try {
        Assert-Condition ($process.Start()) 'Impossible de démarrer le serveur Minecraft de validation.'
        $stdoutTask = $process.StandardOutput.ReadToEndAsync()
        $stderrTask = $process.StandardError.ReadToEndAsync()

        $ready = Wait-RuntimeMarker $process $serverLog 'Done \([^)]+\)!' 480 0 'le démarrage de Minecraft'
        $process.StandardInput.WriteLine('cr_basic_tests prepare')
        $process.StandardInput.Flush()
        $prepared = Wait-RuntimeMarker $process $serverLog '\[BASIC TEST\] Fixtures prepared' 120 $ready 'la préparation des recettes'

        # Forge blocks until /reload is done, while recent NeoForge returns and
        # finishes it asynchronously. In both cases the next console command is
        # queued on the server thread and cannot run before reload completion.
        $process.StandardInput.WriteLine('cr_basic_tests run')
        $process.StandardInput.Flush()
        $null = Wait-RuntimeMarker $process $serverLog '\[BASIC TEST\] FINISHED:' 240 $prepared 'les assertions en jeu'

        Assert-Condition (Test-Path -LiteralPath $resultPath -PathType Leaf) "Rapport en jeu absent : $resultPath"
        $runtimeResults = @(Get-Content -LiteralPath $resultPath -Raw | ConvertFrom-Json)
        Assert-Condition ($runtimeResults.Count -gt 0) 'Le rapport en jeu ne contient aucune assertion.'
        $failures = @($runtimeResults | Where-Object status -eq 'FAIL')
        if ($failures.Count -gt 0) {
            $details = ($failures | ForEach-Object { "$($_.test) — $($_.details)" }) -join ' ; '
            throw "$($failures.Count) assertion(s) en jeu en échec : $details"
        }
    } catch {
        $failure = $_.Exception.Message
    } finally {
        if ($process -and -not $process.HasExited) {
            try { $process.StandardInput.WriteLine('stop'); $process.StandardInput.Flush() } catch { }
            if (-not $process.WaitForExit(15000)) { $process.Kill($true); $process.WaitForExit() }
        }
        if ($process) { try { $process.StandardInput.Dispose() } catch { } }
    }

    $stdout = if ($stdoutTask) { $stdoutTask.GetAwaiter().GetResult() } else { '' }
    $stderr = if ($stderrTask) { $stderrTask.GetAwaiter().GetResult() } else { '' }
    if ($failure) {
        $launcherTail = (($stdout + [Environment]::NewLine + $stderr) -split "`r?`n" |
            Select-Object -Last 35) -join [Environment]::NewLine
        throw "$failure`n$launcherTail"
    }
    Assert-Condition ($process.ExitCode -eq 0) "Le lanceur Minecraft s'est terminé avec le code $($process.ExitCode)."
    Assert-MinecraftRuntimeLogClean -Text (Read-RuntimeLog $serverLog) -Context $serverLog
    return "$($runtimeResults.Count) assertions réussies dans un vrai serveur Minecraft isolé"
}

function Invoke-FabricRecipeSyncValidation {
    param([pscustomobject]$Definition, [string]$ProjectRoot)

    $javaHome = Get-JavaHomeForMajor $Definition.Java
    $runtimeRoot = [System.IO.Path]::GetFullPath((Join-Path $ProjectRoot 'validation\runtime\recipe-sync'))
    $validationRoot = [System.IO.Path]::GetFullPath((Join-Path $ProjectRoot 'validation'))
    Assert-Condition ($runtimeRoot.StartsWith($validationRoot + [System.IO.Path]::DirectorySeparatorChar,
            [System.StringComparison]::OrdinalIgnoreCase)) 'Dossier du test Fabric recipe sync invalide.'

    $serverLog = Join-Path $runtimeRoot 'logs\latest.log'
    New-Item -ItemType Directory -Force -Path $runtimeRoot | Out-Null
    if (Test-Path -LiteralPath $serverLog -PathType Leaf) { Remove-Item -LiteralPath $serverLog -Force }
    Set-Content -LiteralPath (Join-Path $runtimeRoot 'eula.txt') -Value 'eula=true' -Encoding ASCII
    @(
        'online-mode=false'
        'server-ip=127.0.0.1'
        'server-port=0'
        'motd=Custom Recipe Fabric sync validation'
        'enable-command-block=false'
        'spawn-protection=0'
    ) | Set-Content -LiteralPath (Join-Path $runtimeRoot 'server.properties') -Encoding ASCII

    $startInfo = [System.Diagnostics.ProcessStartInfo]::new()
    $startInfo.FileName = $env:ComSpec
    $startInfo.WorkingDirectory = $ProjectRoot
    $startInfo.UseShellExecute = $false
    $startInfo.CreateNoWindow = $true
    $startInfo.RedirectStandardInput = $true
    $startInfo.RedirectStandardOutput = $true
    $startInfo.RedirectStandardError = $true
    $startInfo.ArgumentList.Add('/d')
    $startInfo.ArgumentList.Add('/c')
    $startInfo.ArgumentList.Add('gradlew.bat runServer --no-daemon --console=plain -PrecipeSyncValidation -Pserver_run_dir=validation/runtime/recipe-sync -PskipLocalDeployment=true')
    $startInfo.Environment['JAVA_HOME'] = $javaHome
    $startInfo.Environment['GRADLE_USER_HOME'] = if ($env:GRADLE_USER_HOME) { $env:GRADLE_USER_HOME } else { Join-Path $ProjectRoot '.gradle-user' }
    $startInfo.Environment['JAVA_TOOL_OPTIONS'] = '-Dcustomrecipe.recipeSyncValidation=true'

    $process = [System.Diagnostics.Process]::new()
    $process.StartInfo = $startInfo
    $failure = $null
    $stdoutTask = $null
    $stderrTask = $null
    try {
        Assert-Condition ($process.Start()) 'Impossible de démarrer le serveur du test Fabric recipe sync.'
        $stdoutTask = $process.StandardOutput.ReadToEndAsync()
        $stderrTask = $process.StandardError.ReadToEndAsync()
        $null = Wait-RuntimeMarker $process $serverLog '\[CustomRecipe\] \[RECIPE SYNC TEST\] PASS:' 480 0 `
            'la vérification du payload Fabric activé par JEI'
    } catch {
        $failure = $_.Exception.Message
    } finally {
        if ($process -and -not $process.HasExited) {
            try { $process.StandardInput.WriteLine('stop'); $process.StandardInput.Flush() } catch { }
            if (-not $process.WaitForExit(15000)) { $process.Kill($true); $process.WaitForExit() }
        }
        if ($process) { try { $process.StandardInput.Dispose() } catch { } }
    }

    $stdout = if ($stdoutTask) { $stdoutTask.GetAwaiter().GetResult() } else { '' }
    $stderr = if ($stderrTask) { $stderrTask.GetAwaiter().GetResult() } else { '' }
    if ($failure) {
        $launcherTail = (($stdout + [Environment]::NewLine + $stderr) -split "`r?`n" |
            Select-Object -Last 45) -join [Environment]::NewLine
        throw "$failure`n$launcherTail"
    }
    Assert-Condition ($process.ExitCode -eq 0) "Le serveur du test Fabric recipe sync s’est terminé avec le code $($process.ExitCode)."
    return 'payload Fabric construit avec le délégué vanilla, comme avec JEI, sans ClassCastException'
}

function Test-ScreenshotImage {
    param([string]$Path)

    Assert-Condition (Test-Path -LiteralPath $Path -PathType Leaf) "Capture absente : $Path"
    $file = Get-Item -LiteralPath $Path
    Assert-Condition ($file.Length -gt 5000) "Capture anormalement petite : $($file.Name) ($($file.Length) octets)"

    Add-Type -AssemblyName System.Drawing
    $bitmap = [System.Drawing.Bitmap]::new($Path)
    try {
        Assert-Condition ($bitmap.Width -ge 1280 -and $bitmap.Height -ge 720) `
            "Résolution insuffisante pour $($file.Name) : $($bitmap.Width)x$($bitmap.Height)"
        $colors = [System.Collections.Generic.HashSet[int]]::new()
        $stepX = [Math]::Max(1, [int]($bitmap.Width / 32))
        $stepY = [Math]::Max(1, [int]($bitmap.Height / 18))
        for ($x = 0; $x -lt $bitmap.Width; $x += $stepX) {
            for ($y = 0; $y -lt $bitmap.Height; $y += $stepY) {
                $null = $colors.Add($bitmap.GetPixel($x, $y).ToArgb())
            }
        }
        Assert-Condition ($colors.Count -ge 20) `
            "Capture probablement vide ou uniforme : $($file.Name) ($($colors.Count) couleurs échantillonnées)"
        return "$($bitmap.Width)x$($bitmap.Height), $($colors.Count) couleurs échantillonnées"
    } finally {
        $bitmap.Dispose()
    }
}

function Invoke-VisualValidation {
    param([pscustomobject]$Definition, [string]$ProjectRoot)

    $expectedCaptures = @(
        '01-home-fr-scale-3',
        '02-recipes-list',
        '03-shaped-alternatives-held',
        '04-shapeless-nine-four-visible',
        '05-save-modal-no-background-hover',
        '06-export-format',
        '07-datapack-options',
        '08-auto-scale-from-4-to-3'
    )
    $javaHome = Get-JavaHomeForMajor $Definition.Java
    $runtimeRoot = [System.IO.Path]::GetFullPath((Join-Path $workspaceRoot "validation\runtime\$($Definition.Name)-client"))
    $validationRoot = [System.IO.Path]::GetFullPath((Join-Path $workspaceRoot 'validation'))
    Assert-Condition ($runtimeRoot.StartsWith($validationRoot + [System.IO.Path]::DirectorySeparatorChar,
            [System.StringComparison]::OrdinalIgnoreCase)) 'Dossier client de validation isolé invalide.'

    $screenshotRoot = Join-Path $runtimeRoot 'screenshots'
    $resultPath = Join-Path $runtimeRoot 'visual-validation-result.json'
    $evidenceRoot = Join-Path $reportDirectory "screenshots\$($Definition.Name)"
    New-Item -ItemType Directory -Force -Path $runtimeRoot, $screenshotRoot, $evidenceRoot | Out-Null
    if (Test-Path -LiteralPath $resultPath) { Remove-Item -LiteralPath $resultPath -Force }
    foreach ($name in $expectedCaptures) {
        foreach ($path in @((Join-Path $screenshotRoot "$name.png"), (Join-Path $evidenceRoot "$name.png"))) {
            if (Test-Path -LiteralPath $path -PathType Leaf) { Remove-Item -LiteralPath $path -Force }
        }
    }
    $obsoleteScaleCapture = Join-Path $evidenceRoot '08-shapeless-scale-4.png'
    if (Test-Path -LiteralPath $obsoleteScaleCapture -PathType Leaf) {
        Remove-Item -LiteralPath $obsoleteScaleCapture -Force
    }
    @(
        'lang:fr_fr'
        'guiScale:3'
        'fullscreen:false'
        'onboardAccessibility:false'
        'narrator:0'
    ) | Set-Content -LiteralPath (Join-Path $runtimeRoot 'options.txt') -Encoding UTF8

    $startInfo = [System.Diagnostics.ProcessStartInfo]::new()
    $startInfo.FileName = $env:ComSpec
    $startInfo.WorkingDirectory = $ProjectRoot
    $startInfo.UseShellExecute = $false
    $startInfo.CreateNoWindow = $true
    $startInfo.RedirectStandardOutput = $true
    $startInfo.RedirectStandardError = $true
    $startInfo.ArgumentList.Add('/d')
    $startInfo.ArgumentList.Add('/c')
    $startInfo.ArgumentList.Add('gradlew.bat runVisualValidationClient --no-daemon --console=plain -PvisualValidation -PskipLocalDeployment=true')
    $startInfo.Environment['JAVA_HOME'] = $javaHome
    $startInfo.Environment['GRADLE_USER_HOME'] = if ($env:GRADLE_USER_HOME) { $env:GRADLE_USER_HOME } else { Join-Path $ProjectRoot '.gradle-user' }

    $process = [System.Diagnostics.Process]::new()
    $process.StartInfo = $startInfo
    Assert-Condition ($process.Start()) 'Impossible de démarrer le client Minecraft de validation visuelle.'
    $stdoutTask = $process.StandardOutput.ReadToEndAsync()
    $stderrTask = $process.StandardError.ReadToEndAsync()
    if (-not $process.WaitForExit(720000)) {
        $process.Kill($true)
        $process.WaitForExit()
        throw 'Le client de validation visuelle a dépassé le délai de 12 minutes.'
    }
    $stdout = $stdoutTask.GetAwaiter().GetResult()
    $stderr = $stderrTask.GetAwaiter().GetResult()
    if ($process.ExitCode -ne 0) {
        $tail = (($stdout + [Environment]::NewLine + $stderr) -split "`r?`n" |
            Select-Object -Last 45) -join [Environment]::NewLine
        throw "Le client visuel s'est terminé avec le code $($process.ExitCode).`n$tail"
    }

    Assert-Condition (Test-Path -LiteralPath $resultPath -PathType Leaf) `
        "Rapport visuel absent : $resultPath"
    Copy-Item -LiteralPath $resultPath -Destination (Join-Path $evidenceRoot 'result.json') -Force
    $visualResult = Get-Content -LiteralPath $resultPath -Raw | ConvertFrom-Json
    $actualCaptures = @($visualResult.captures)
    Assert-Condition ($actualCaptures.Count -eq $expectedCaptures.Count) `
        "Nombre de captures incorrect : $($actualCaptures.Count)/$($expectedCaptures.Count)"

    $hashes = [System.Collections.Generic.HashSet[string]]::new([System.StringComparer]::OrdinalIgnoreCase)
    foreach ($name in $expectedCaptures) {
        Assert-Condition ($name -in $actualCaptures) "Capture non déclarée par le client : $name"
        $source = Join-Path $screenshotRoot "$name.png"
        $null = Test-ScreenshotImage $source
        $hash = (Get-FileHash -LiteralPath $source -Algorithm SHA256).Hash
        Assert-Condition ($hashes.Add($hash)) "Capture dupliquée pixel pour pixel : $name"
        Copy-Item -LiteralPath $source -Destination (Join-Path $evidenceRoot "$name.png") -Force
    }

    Assert-Condition ($visualResult.status -eq 'PASS') `
        "Parcours visuel en échec : $($visualResult.error). Captures conservées dans $evidenceRoot"

    return "$($expectedCaptures.Count) écrans réels capturés et contrôlés ; preuves : $evidenceRoot"
}

function Read-ZipEntryText {
    param([string]$JarPath, [string]$EntryName)
    Add-Type -AssemblyName System.IO.Compression.FileSystem
    $archive = [System.IO.Compression.ZipFile]::OpenRead($JarPath)
    try {
        $entry = $archive.GetEntry($EntryName)
        Assert-Condition ($null -ne $entry) "Entrée absente du JAR : $EntryName"
        $reader = [System.IO.StreamReader]::new($entry.Open())
        try { return $reader.ReadToEnd() } finally { $reader.Dispose() }
    } finally {
        $archive.Dispose()
    }
}

function Test-BuiltJar {
    param([pscustomobject]$Definition, [string]$ProjectRoot, [string]$ExpectedVersion)
    $jars = @(Get-ChildItem -LiteralPath (Join-Path $ProjectRoot 'build\libs') -File -Filter '*.jar' |
        Where-Object { $_.Name -notmatch '(sources|dev|shadow)' } |
        Sort-Object LastWriteTime -Descending)
    Assert-Condition ($jars.Count -gt 0) 'Aucun JAR principal généré.'
    $jar = $jars[0]
    Add-Type -AssemblyName System.IO.Compression.FileSystem
    $archive = [System.IO.Compression.ZipFile]::OpenRead($jar.FullName)
    try {
        $mainClass = $archive.GetEntry('fr/zazac1/customrecipe/BuiltinRecipeTemplates.class')
        Assert-Condition ($null -ne $mainClass) 'BuiltinRecipeTemplates.class absent du JAR.'
        $classStream = $mainClass.Open()
        try {
            $header = [byte[]]::new(8)
            Assert-Condition ($classStream.Read($header, 0, $header.Length) -eq $header.Length) 'En-tête de classe Java incomplet.'
            Assert-Condition ($header[0] -eq 0xCA -and $header[1] -eq 0xFE -and $header[2] -eq 0xBA -and $header[3] -eq 0xBE) 'En-tête de classe Java invalide.'
            $classMajor = ([int]$header[6] -shl 8) -bor [int]$header[7]
            $targetJava = if ($Definition.PSObject.Properties.Name -contains 'Bytecode') { [int]$Definition.Bytecode } else { [int]$Definition.Java }
            $expectedMajor = 44 + $targetJava
            Assert-Condition ($classMajor -eq $expectedMajor) "Bytecode Java $classMajor au lieu de $expectedMajor (Java $targetJava)."
        } finally {
            $classStream.Dispose()
        }
        Assert-Condition ($null -eq $archive.GetEntry('fr/zazac1/customrecipe/client/VisualValidationRunner.class')) `
            'Le lanceur de captures de validation a fuité dans le JAR distribué.'
        Assert-Condition ($null -eq $archive.GetEntry('fr/zazac1/customrecipe/validation/MenuSmokeValidation.class')) `
            'Le parcours partagé des menus a fuité dans le JAR distribué.'
        Assert-Condition ($null -eq $archive.GetEntry('fr/zazac1/customrecipe/validation/FabricRecipeSyncValidation.class')) `
            'Le test de synchronisation Fabric a fuité dans le JAR distribué.'
        $forbidden = @($archive.Entries | Where-Object {
            $_.FullName -match '^data/customrecipe/recipes?/(elytra|enchanted_golden_apple|experience_bottle|totem_of_undying|heavy_core)\.json$'
        })
        $forbiddenNames = ($forbidden | ForEach-Object { $_.FullName }) -join ', '
        Assert-Condition ($forbidden.Count -eq 0) "Le JAR contient encore des recettes intégrées actives : $forbiddenNames"
    } finally {
        $archive.Dispose()
    }

    if ($Definition.Loader -eq 'fabric') {
        $metadata = Read-ZipEntryText $jar.FullName 'fabric.mod.json' | ConvertFrom-Json
        Assert-Condition ($metadata.version -eq $ExpectedVersion) "Version interne $($metadata.version), attendue $ExpectedVersion"
    } else {
        $metadataPath = if ($Definition.Loader -eq 'forge') { 'META-INF/mods.toml' } else { 'META-INF/neoforge.mods.toml' }
        $metadata = Read-ZipEntryText $jar.FullName $metadataPath
        Assert-Condition -Condition ($metadata -match ('(?m)^version\s*=\s*"' + [regex]::Escape($ExpectedVersion) + '"')) -Message "Version interne différente de $ExpectedVersion dans $metadataPath"
    }
    return $jar.Name
}

Write-Host "Custom Recipe — validation $Mode sur $($expectedVersions.Count) variante(s)" -ForegroundColor Cyan

foreach ($definition in $expectedVersions) {
    $projectRoot = Join-Path $workspaceRoot $definition.Name
    Write-Host "`n=== $($definition.Name) ===" -ForegroundColor Cyan

    Invoke-Check $definition.Name 'structure' 'Projet et wrapper Gradle' {
        Assert-Condition (Test-Path -LiteralPath $projectRoot -PathType Container) 'Dossier de version absent.'
        Assert-Condition (Test-Path -LiteralPath (Join-Path $projectRoot 'gradlew.bat')) 'gradlew.bat absent.'
        'structure présente'
    }

    $propertiesPath = Join-Path $projectRoot 'gradle.properties'
    $properties = Read-Properties $propertiesPath
    $modVersion = if ($properties.ContainsKey('mod_version')) { $properties.mod_version } else { '' }
    $releaseVersion = if ($definition.PSObject.Properties.Name -contains 'Release') {
        $definition.Release
    } else {
        $defaultReleaseVersion
    }

    Invoke-Check $definition.Name 'release' "Version $releaseVersion cohérente" {
        Assert-Condition -Condition ($modVersion -match ('^' + [regex]::Escape($releaseVersion) + '\+')) -Message "mod_version incorrect : $modVersion"
        $suffix = $definition.Name -replace '^(Fabric|Forge|NeoForge)_', ''
        Assert-Condition ($modVersion -eq "$releaseVersion+$suffix") "Version attendue $releaseVersion+$suffix, trouvée $modVersion"
        $modVersion
    }

    Invoke-Check $definition.Name 'resources' 'Syntaxe de toutes les ressources JSON' {
        Test-JsonResources $projectRoot
    }

    Invoke-Check $definition.Name 'resources' 'Classes déclarées dans les configurations Mixin' {
        Test-MixinDeclarations $projectRoot
    }

    Invoke-Check $definition.Name 'quality' 'Diff Git sans erreur de whitespace' {
        $gitOutput = @(& git -C $projectRoot diff --check 2>&1)
        Assert-Condition -Condition ($LASTEXITCODE -eq 0) -Message (($gitOutput | Select-Object -Last 20) -join [Environment]::NewLine)
        'git diff --check réussi'
    }

    Invoke-Check $definition.Name 'quality' 'Parité des clés de traduction' -WarningOnly {
        Test-TranslationParity $projectRoot
    }

    Invoke-Check $definition.Name 'quality' 'Placeholders de traduction sans %s résiduel' {
        Test-TranslationPlaceholderParity $projectRoot
    }

    Invoke-Check $definition.Name 'regression' 'Fonctionnalités principales toujours présentes' {
        Test-CoreFeatureContract $projectRoot
    }

    Invoke-Check $definition.Name '1.5.1' 'Compatibilité serveur avec un client sans Custom Recipe' {
        Test-ServerOnlyCompatibilityContract $definition $projectRoot
    }

    Invoke-Check $definition.Name '1.5.1' 'Parité fonctionnelle avec Fabric 26.3' {
        Test-Version151ParityContract $projectRoot
    }

    Invoke-Check $definition.Name '1.5.1' 'Matrice complète des exports datapack' {
        Test-DatapackVersionMatrixContract $projectRoot
    }

    Invoke-Check $definition.Name '1.5.0' 'Alternatives distinctes et groupes réutilisables' {
        Test-DistinctAlternativesContract $projectRoot
    }

    if ($definition.Name -like '*_26.*') {
        Invoke-Check $definition.Name 'regression' 'Écran de configuration sans double flou' {
            Test-ClientScreensSingleBlurContract $projectRoot
        }
    }

    if ($definition.Name -eq 'NeoForge_1.21.11') {
        Invoke-Check $definition.Name 'regression' 'Écrans NeoForge 1.21.11 sans double flou' {
            Test-NeoForge12111SingleBlurContract $projectRoot
        }
    }

    if ($definition.Name -in @('Fabric_1.21.8', 'Fabric_1.21.10', 'Fabric_1.21.11')) {
        Invoke-Check $definition.Name 'regression' 'Écrans Fabric 1.21.8+ sans double flou' {
            Test-Fabric1218PlusSingleBlurContract $projectRoot
        }
    }

    Invoke-Check $definition.Name 'regression' 'Identité exacte des mondes aux noms dupliqués' {
        Test-LocalWorldDirectoryContract $projectRoot
    }

    Invoke-Check $definition.Name 'regression' "Ordre des couches dans l’éditeur de recette" {
        Test-RecipeBuilderLayerContract $projectRoot
    }

    Invoke-Check $definition.Name 'client-smoke' 'Couverture automatique de tous les menus' {
        Test-AllMenusSmokeContract $projectRoot
    }

    Invoke-Check $definition.Name '1.4.6' 'Désactivation globale avec réactivation par monde' {
        Test-GlobalDefaultRecipeContract $projectRoot
    }

    Invoke-Check $definition.Name '1.4.7' 'Recettes Global Library automatiques dans tous les mondes' {
        Test-AutomaticGlobalLibraryContract $projectRoot
    }

    Invoke-Check $definition.Name '1.4.5' 'Recettes intégrées uniquement comme modèles Quick Add' {
        Test-BuiltinTemplatesContract $projectRoot $definition.Builtins
    }

    Invoke-Check $definition.Name '1.4.5' 'Staging local vers serveur moderne' {
        Test-StagingContract $projectRoot
    }

    Invoke-Check $definition.Name '1.4.5' 'Sauvegarde serveur confirmée après écriture réelle' {
        Test-ServerSaveContract $projectRoot
    }

    if ($Mode -in @('Compile', 'Full')) {
        $task = if ($Mode -eq 'Full') { 'build' } else { 'compileJava' }
        Invoke-Check $definition.Name 'gradle' "Gradle $task" {
            Invoke-GradleBuild $definition $projectRoot $task
        }
    }

    if ($Mode -in @('ClientStartup', 'Full')) {
        Invoke-Check $definition.Name 'client-startup' "Ouverture réelle et capture des dix-huit menus" {
            Invoke-ClientStartupValidation $definition $projectRoot $ClientStartupTimeoutSeconds `
                $ClientPreparationTimeoutSeconds
        }
    }

    if ($Mode -eq 'Full') {
        Invoke-Check $definition.Name 'artifact' 'Contenu et version du JAR' {
            Test-BuiltJar $definition $projectRoot $modVersion
        }

        if ($definition.Name -in @('Fabric_1.21.11', 'Fabric_26.1.x', 'Fabric_26.2', 'Fabric_26.3')) {
            Invoke-Check $definition.Name 'in-game' 'Synchronisation des recettes avec quantité déclenchée par JEI' {
                Invoke-FabricRecipeSyncValidation $definition $projectRoot
            }
        }

        if (($definition.PSObject.Properties.Name -contains 'InGame') -and $definition.InGame) {
            Invoke-Check $definition.Name 'in-game' 'Craft, quantités, alternatives, sauvegarde et rechargement réels' {
                Invoke-InGameValidation $definition $projectRoot
            }
        }

        if (($definition.PSObject.Properties.Name -contains 'Visual') -and $definition.Visual) {
            Invoke-Check $definition.Name 'client-visual' 'Parcours réel des écrans et captures non vides' {
                Invoke-VisualValidation $definition $projectRoot
            }
        }
    }
}

$finishedAt = Get-Date
$passed = @($results | Where-Object status -eq 'PASS').Count
$failed = @($results | Where-Object status -eq 'FAIL').Count
$warnings = @($results | Where-Object status -eq 'WARN').Count

New-Item -ItemType Directory -Force -Path $reportDirectory | Out-Null
$jsonReport = [pscustomobject]@{
    started_at = $startedAt.ToString('o')
    finished_at = $finishedAt.ToString('o')
    mode = $Mode
    selected_versions = @($expectedVersions.Name)
    summary = [pscustomobject]@{ passed = $passed; failed = $failed; warnings = $warnings }
    results = @($results)
}
$jsonReport | ConvertTo-Json -Depth 8 | Set-Content -LiteralPath (Join-Path $reportDirectory 'latest.json') -Encoding UTF8

$markdown = [System.Collections.Generic.List[string]]::new()
$markdown.Add('# Résultat des tests Custom Recipe')
$markdown.Add('')
$markdown.Add("- Date : $($finishedAt.ToString('yyyy-MM-dd HH:mm:ss zzz'))")
$markdown.Add("- Mode : $Mode")
$markdown.Add("- Variantes : $($expectedVersions.Count)")
$markdown.Add("- Réussites : $passed")
$markdown.Add("- Échecs : $failed")
$markdown.Add("- Avertissements : $warnings")
$markdown.Add('')
$markdown.Add('| Version | Catégorie | Test | Résultat | Détails |')
$markdown.Add('|---|---|---|---|---|')
foreach ($result in $results) {
    $details = ([string]$result.details).Replace('|', '\|').Replace("`r", ' ').Replace("`n", '<br>')
    $markdown.Add("| $($result.version) | $($result.category) | $($result.test) | $($result.status) | $details |")
}
$markdown | Set-Content -LiteralPath (Join-Path $reportDirectory 'latest.md') -Encoding UTF8

Write-Host "`n=== Résultat global ===" -ForegroundColor Cyan
Write-Host "PASS: $passed  FAIL: $failed  WARN: $warnings"
Write-Host "Rapport : $(Join-Path $reportDirectory 'latest.md')"

if ($failed -gt 0) { exit 1 }
exit 0
