# Compiler Luna Snap

[← Retour au projet](../README.md)

## Prérequis

- JDK 21
- SDK Android 35 et Build Tools 34.0.0
- `ANDROID_HOME` ou `sdk.dir` dans `local.properties` à la racine du dépôt

Le projet fournit Gradle 8.10. La première compilation télécharge les dépendances.

## APK de développement

Ouvre PowerShell à la racine du dépôt et lance la compilation.

```powershell
.\gradlew.bat :app:assembleArmv8Debug :manager:assembleDebug
```

Sous Linux et macOS, remplace `.\gradlew.bat` par `./gradlew`.

| Application | Dossier de sortie |
| --- | --- |
| Luna Snap · ARM64 | `app/build/outputs/apk/armv8/debug/` |
| Luna Snap Manager | `manager/build/outputs/apk/debug/` |

## Tests et analyse statique

```powershell
.\gradlew.bat :app:testArmv8DebugUnitTest :core:testDebugUnitTest :manager:testDebugUnitTest :common:testDebugUnitTest :mapper:testDebugUnitTest
.\gradlew.bat :app:lintArmv8Debug :core:lintDebug :common:lintDebug :mapper:lintDebug :manager:lintDebug
```

Les tests couvrent les profils, les scripts, les sauvegardes, les médias et les préférences par conversation. La compatibilité avec Snapchat reste à vérifier sur chaque version.

## Captures de la documentation

Utilise uniquement l’émulateur avec des données fictives. Vérifie la barre d’état, les noms et les métadonnées avant publication. Aucune capture d’un téléphone personnel ne doit entrer dans le dépôt.

## Modules

| Sources | Rôle |
| --- | --- |
| [app](../app/) | Interface, réglages et stockage local |
| [core](../core/) | Module Xposed |
| [common](../common/) | Configuration, modèles et interfaces partagés |
| [mapper](../mapper/) | Correspondance des classes de Snapchat |
| [manager](../manager/) | Vérification locale des signatures d’APK |

Les identifiants Android sont `io.github.nagaraaa.lunasnap` et `io.github.nagaraaa.lunasnap.manager`.
