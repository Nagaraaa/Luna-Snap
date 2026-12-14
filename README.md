<p align="center">
  <img src="docs/luna.svg" width="100%" alt="Luna Snap, un fork indépendant de SE Extended">
</p>

<p align="center">
  <strong>Module Xposed pour Snapchat</strong><br>
  Android 9+ · ARM64 · <a href="LICENSE">GPL v3</a>
</p>

<p align="center">
  <a href="docs/screenshots/accueil.png"><img src="docs/screenshots/accueil.png" width="31%" alt="Accueil de Luna Snap"></a>&nbsp;
  <a href="docs/screenshots/fonctions.png"><img src="docs/screenshots/fonctions.png" width="31%" alt="Recherche, filtres et favoris"></a>&nbsp;
  <a href="docs/screenshots/maintenance.png"><img src="docs/screenshots/maintenance.png" width="31%" alt="Stockage, récupération et sauvegardes"></a>
</p>

## 🌙 Dans Luna Snap

- **Fonctions** · Recherche, favoris et historique des réglages.
- **Profils** · Compare les changements avant de les appliquer.
- **Scripts** · Éditeur JavaScript, console et autorisation par version.
- **Maintenance** · Trois sauvegardes locales et un mode de récupération sans scripts.

> ⚠️ Version expérimentale. Compatibilité avec Snapchat non vérifiée. [Risque de blocage du compte](https://help.snapchat.com/hc/fr-fr/articles/7012343686932-Puis-je-utiliser-des-applications-et-modules-tiers-avec-Snapchat)

## 🛠️ Compilation

JDK 21 · SDK Android 35 · [Guide de compilation et tests](docs/BUILD.md)

```sh
./gradlew :app:assembleArmv8Debug
./gradlew :manager:assembleDebug
```

[Sécurité](SECURITY.md) · [Crédits et licences](NOTICE.md)
