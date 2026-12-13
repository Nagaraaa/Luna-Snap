<p align="center">
  <img src="docs/luna.svg" width="100%" alt="Luna Snap, un fork indépendant de SE Extended">
</p>

<p align="center">
  <strong>Module Xposed pour Snapchat</strong><br>
  Android 9+ · ARM64 · <a href="LICENSE">GPL v3</a>
</p>

<p align="center">
  <a href="docs/screenshots/accueil.png"><img src="docs/screenshots/accueil.png" width="31%" alt="Accueil de Luna Snap sous une aurore boréale, avec la recherche et les raccourcis"></a>&nbsp;
  <a href="docs/screenshots/fonctions.png"><img src="docs/screenshots/fonctions.png" width="31%" alt="Fonctions classées par catégorie, dont la messagerie et la caméra"></a>&nbsp;
  <a href="docs/screenshots/paysages.png"><img src="docs/screenshots/paysages.png" width="31%" alt="Choix du paysage Clair de lune et réglage des animations"></a>
  <br>
  <sub>Horizons · Interface en développement</sub>
</p>

## 🌙 Fonctionnalités

- Choisis tes **raccourcis** sur l’accueil et recherche un réglage par son nom.
- Vérifie la **liste des amis** avant de confirmer une action groupée.
- Gère tes **scripts locaux**. Chaque modification demande ton accord.
- Contrôle la **signature d’un APK** hors ligne avec Luna Snap Manager.

> ⚠️ **Version 0.1.0 expérimentale.** Compatibilité avec Snapchat non vérifiée. [Risque de blocage du compte](https://help.snapchat.com/hc/fr-fr/articles/7012343686932-Puis-je-utiliser-des-applications-et-modules-tiers-avec-Snapchat)

## 🛠️ Compilation

JDK 21 · SDK Android 35 · [Guide de compilation et tests](docs/BUILD.md)

```sh
./gradlew :app:assembleArmv8Debug :manager:assembleDebug
```

[Signaler une faille](SECURITY.md) · [Crédits et licences](NOTICE.md)
