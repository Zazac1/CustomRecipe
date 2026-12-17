# Custom Recipe game tests

The game branches share one Windows test runner. This folder contains the workspace files used by the 18 branches in the [version table](../../README.md#source-branches). Use a new directory for the tests. The scripts write temporary configurations and worlds, replace test data under `validation/runtime` and start Minecraft windows. Keep personal profiles outside this directory.

## Set up one branch

Use PowerShell 7, Git and the JDKs listed on the target branch. The client needs a graphical desktop. From a new, empty directory, for example for Fabric 26.4:

```powershell
git clone --branch fabric/26.4 --single-branch https://github.com/Zazac1/CustomRecipe.git Fabric_26.4
Copy-Item -LiteralPath .\Fabric_26.4\tools\workspace\test-all.ps1 -Destination .
Copy-Item -LiteralPath .\Fabric_26.4\tools\workspace\validation -Destination . -Recurse
$env:GRADLE_USER_HOME = Join-Path $env:USERPROFILE '.gradle'
.\validation\test-runtime-log-checks.ps1
.\test-all.ps1 -Mode Quick -Version Fabric_26.4
```

For another branch, keep the same shared files and clone the target as a sibling, for example `git clone --branch forge/1.20.1 --single-branch https://github.com/Zazac1/CustomRecipe.git Forge_1.20.1`. The folder name uses the loader's capitalization, an underscore and the exact version suffix. Pass the folder name to `-Version`. Keep the two checkouts separate.

## Full validation

Quick runs source checks only. Full builds the mod, checks the JAR, opens the title shortcut and captures 18 menus on each selected client. Selected branches also run server, recipe synchronization or visual tests. Server tests use local disposable profiles and write `eula=true`. Read the [Minecraft EULA](https://aka.ms/MinecraftEULA) and supply `-AcceptMinecraftEula` only if you agree.

```powershell
.\test-all.ps1 -Version Fabric_26.4 -AcceptMinecraftEula
Get-Content .\validation\results\latest.md
```

To test the whole matrix, check out every game branch in the indicated folder layout and omit `-Version`. Install JDKs 8, 17, 21 and 25 as required. The Windows runner searches `JAVA_HOME`, Eclipse Adoptium and Java under Program Files. A failure blocks a release. Review all warnings. Logs, screenshots, worlds and generated JARs stay local.

The shared suite covers the normal game profiles. Compatibility probes using third-party mods and extra development profiles are separate maintainer tests.
