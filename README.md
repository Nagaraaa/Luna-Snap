![Luna Snap, un fork indépendant de SE Extended](docs/luna.svg)

# Luna Snap

**Version 0.1.0 · Android ARM64 · Projet expérimental**

Luna Snap reprend l'application et le module de SE Extended. L'interface adopte un thème bleu nuit, lilas et turquoise. Le gestionnaire séparé permet de contrôler la signature d'un APK local.

> [Snapchat classe SnapEnhance et SE Extended parmi les modules non autorisés](https://help.snapchat.com/hc/fr-fr/articles/7012343686932-Puis-je-utiliser-des-applications-et-modules-tiers-avec-Snapchat). L'utilisation d'un fork peut entraîner un blocage du compte. Aucun comportement dans Snapchat n'a été validé pour cette version.

## Changements visibles

- **Accueil** · Un croissant de lune, une palette sombre et des raccourcis vers les fonctions et les thèmes.
- **Galerie** · Le choix du type d'envoi de SE Extended reste présent dans le module. Sa présence dans le code ne garantit pas la compatibilité avec une version donnée de Snapchat.
- **Sélection d'amis** · La confirmation affiche les noms. Une sélection masquée par la recherche bloque l'action. Un changement de sélection invalide la confirmation précédente.
- **Scripts locaux** · Le lecteur examine l'en-tête. Une approbation explicite porte sur le contenu exact du fichier. Toute modification exige une nouvelle approbation. La section [sécurité](SECURITY.md) explique les limites de cette protection.
- **Luna Snap Manager** · Le gestionnaire vérifie la signature d'un APK choisi localement et affiche l'empreinte SHA-256 du certificat. Il n'installe et ne désinstalle aucune application.

## Périmètre du fork

La distribution conserve cinq modules Gradle. Les espaces de noms Kotlin historiques facilitent la lecture des changements par rapport à l'amont. Les identifiants des applications Luna sont distincts.

| Module | Rôle |
| --- | --- |
| `app` | Interface et gestion des réglages · `io.github.nagaraaa.lunasnap` |
| `core` | Module Android et interactions avec l'interface |
| `common` | Modèles, configuration, interfaces et thème |
| `mapper` | Correspondance des classes de l'application hôte |
| `manager` | Vérification locale des certificats · `io.github.nagaraaa.lunasnap.manager` |

La version 0.1.0 écarte le chargement natif distant, le moteur natif et Composer de l'amont, le reconditionnement et l'installation d'APK, le transfert de comptes, le suivi d'activité des contacts, l'enregistrement d'appels et les fonctions de contournement de verrou privé. Les options qui nécessitaient le transport natif, dont le chiffrement expérimental, sont désactivées. Les réglages et données d'une installation précédente ne sont pas migrés.

## Construire sur PC

Utiliser un JDK 21, le SDK Android 35 et les Build Tools 34.0.0. Renseigner `ANDROID_HOME` ou `sdk.dir` dans un fichier local non suivi. La première résolution des dépendances nécessite une connexion. Le wrapper utilise Gradle 8.10 avec contrôle SHA-256.

Depuis PowerShell à la racine du dépôt, ces commandes compilent les variantes de développement et lancent les tests JVM et les analyses statiques.

```powershell
.\gradlew.bat :app:assembleArmv8Debug :manager:assembleDebug
.\gradlew.bat :app:testArmv8DebugUnitTest :core:testDebugUnitTest :manager:testDebugUnitTest
.\gradlew.bat :app:lintArmv8Debug :core:lintDebug :common:lintDebug :mapper:lintDebug :manager:lintDebug
```

Sous Linux ou macOS, remplacer `.\gradlew.bat` par `./gradlew`. Ces tâches n'exigent aucun téléphone. Les APK de développement restent dans les dossiers de compilation locaux. Ils ne constituent pas une version de production.

## Origine et licence

Luna Snap est un dérivé indépendant du [fork Hellman6669/SE-Extended au 12 avril 2025](https://github.com/Hellman6669/SE-Extended/tree/692e17bea37a8040496dfdb7a4c293fc427cf28e), issu de [SE Extended de bocajthomas](https://github.com/bocajthomas/SE-Extended) et de [SnapEnhance de rhunk](https://github.com/rhunk/SnapEnhance). L'historique de cette distribution commence avec les sources sélectionnées et modifiées pour Luna Snap.

Les modifications de cette édition sont datées du **13 décembre 2026**. Voir [les changements et crédits](NOTICE.md), la [licence GPL v3](LICENSE) et la [licence des composants AOSP](LICENSE.google-aosp). Ce projet indépendant n'est pas affilié à Snap Inc.
