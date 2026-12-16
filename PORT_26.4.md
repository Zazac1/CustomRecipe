# Custom Recipe — Fabric 26.4

Port local créé le 16 décembre 2026 à partir des sources de travail actuelles de `Fabric_26.3`, incluant ses changements non encore committés. Branche locale : `fabric/26.4`. Version du mod : `1.5.7+26.4`.

## Dépendances

- Minecraft **26.4**, Java **25**.
- Fabric Loader **0.20.1** minimum ; compilation/test avec **0.20.1**.
- Fabric API **0.169.4+26.4**, obligatoire.
- Mod Menu facultatif ; API de compilation **22.0.0-rc.1** (bêta).
- Loom **1.19.7**, Gradle **9.8.0**.

## Adaptations

- Extraction des menus avec `GuiGraphicsExtractor` : coordonnées et temps lus dans l'extracteur, pipelines `GuiPipeline`, décorations conservées dans la liste ordonnée de l'écran.
- Popup de sauvegarde : extraction de l'arrière-plan sans souris via l'API native `extractWithoutMouse`.
- Icônes de mondes chargées avec des fournisseurs de textures relisibles depuis le fichier local.
- Commandes serveur : arguments natifs sérialisables et contrôles de permission natifs 26.4. Accès solo conservé ; édition dédiée réservée aux opérateurs.
- Export datapack 26.4 ajouté : format **129.0**, schéma moderne, crédits et licence conservés ; la version du client reste la cible par défaut.
- Retrait du déploiement automatique de l'ancienne branche vers le profil Modrinth 26.3. Les tests emploient leurs propres profils.

## Validation

Depuis la racine de CustomRecipies :

```powershell
$env:GRADLE_USER_HOME = Join-Path $env:USERPROFILE '.gradle'
./test-all.ps1 -Version Fabric_26.4
```

Les tests de serveur utilisent un joueur simulé dans un vrai serveur Fabric. Ils ne constituent pas une connexion d'un client externe sans le mod ni un test de tous les modpacks. Voir le rapport final et les preuves dans `../validation/port-26.4-2026-12-16`.

Résultat final : **26 PASS, 0 FAIL, 0 WARN** en Full, dont 25 assertions serveur. Les compléments de monde solo connecté et des dix-huit menus avec Mod Menu RC passent aussi. Le JAR normal ne contient aucune classe de validation ; ses 118 classes correspondent aux classes compilées testées. SHA-256 : `5458d8124e9590dadfa55229b6ac701f375bdcab0d80d262a12fbbcbf3499b54`.

Publication autorisée ensuite par Isaac : [Modrinth](https://modrinth.com/mod/custom-recipes-mod/version/Ni9IRlj3) publiée et téléchargement vérifié ; envoi [CurseForge](https://www.curseforge.com/minecraft/mc-mods/custom-recipes-mod/files/10359025) accepté, statut `upload-accepted; not-publicly-listed-yet`. Sources de la version publiée sur la branche `fabric/26.4`. La variante NeoForge n'est pas créée tant que seules des versions bêta 26.4 sont disponibles.
