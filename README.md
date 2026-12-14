<p align="center">
  <img src="docs/luna.svg" width="100%" alt="Luna Snap, un fork indépendant de SE Extended">
</p>

<p align="center">
  <strong>Module Xposed pour Snapchat</strong><br>
  Android 9+ · ARM64 · <a href="LICENSE">GPL v3</a>
</p>

<p align="center">
  <a href="docs/screenshots/accueil.png"><img src="docs/screenshots/accueil.png" width="31%" alt="Accueil de Luna Snap en mode Clair de lune"></a>&nbsp;
  <a href="docs/screenshots/galerie-luna.png"><img src="docs/screenshots/galerie-luna.png" width="31%" alt="Galerie Luna, recadrage 9:16 sur une sélection de quatre médias"></a>&nbsp;
  <a href="docs/screenshots/menu-envoi.png"><img src="docs/screenshots/menu-envoi.png" width="31%" alt="Aperçu du menu d’envoi avec les modes Chat, Snap et Vocal"></a>
</p>

## 🌙 Dans Luna Snap

- **Galerie Luna** · Recadre tes photos et vidéos MP4 en 9:16, puis partage-les en lot via Android.
- **Menus intégrés** · Choisis entre Chat, Snap et Vocal. Pour un Snap, règle la durée ou autorise l’enregistrement.
- **[Fonctions](docs/screenshots/fonctions.png) et profils** · Épingle tes favoris, consulte l’historique et compare tes réglages.
- **Scripts** · Éditeur JavaScript, console et autorisation par version.
- **[Maintenance](docs/screenshots/maintenance.png)** · Trois sauvegardes locales et un mode de récupération sans scripts.

<details>
<summary>📷 Sélection, format vidéo et actions du chat</summary>

<p align="center">
  <a href="docs/screenshots/galerie-selection.png"><img src="docs/screenshots/galerie-selection.png" width="31%" alt="Aperçu au format original dans Galerie Luna"></a>&nbsp;
  <a href="docs/screenshots/menu-video.png"><img src="docs/screenshots/menu-video.png" width="31%" alt="Choix entre vidéo avec son et audio seul"></a>&nbsp;
  <a href="docs/screenshots/menu-message.png"><img src="docs/screenshots/menu-message.png" width="31%" alt="Actions sur un message et historique des modifications"></a>
</p>

</details>

> ⚠️ Menus testés sur émulateur. Compatibilité avec Snapchat non vérifiée. [Risque de blocage du compte](https://help.snapchat.com/hc/fr-fr/articles/7012343686932-Puis-je-utiliser-des-applications-et-modules-tiers-avec-Snapchat)

## 🛠️ Compilation

JDK 21 · SDK Android 35 · [Guide de compilation et tests](docs/BUILD.md)

```sh
./gradlew :app:assembleArmv8Debug
./gradlew :manager:assembleDebug
```

[Sécurité](SECURITY.md) · [Crédits et licences](NOTICE.md)
