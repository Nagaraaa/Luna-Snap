<p align="center">
  <img src="docs/luna.svg" width="100%" alt="Luna Snap, un fork indépendant de SE Extended">
</p>

<p align="center">
  <strong>Module Xposed pour Snapchat</strong><br>
  Android 9+ · ARM64 · <a href="LICENSE">GPL v3</a>
</p>

<p align="center">
  <a href="docs/screenshots/accueil.png"><img src="docs/screenshots/accueil.png" width="31%" alt="Accueil de Luna Snap sous le thème Clair de lune"></a>&nbsp;
  <a href="docs/screenshots/luna-dock.png"><img src="docs/screenshots/luna-dock.png" width="31%" alt="Luna Dock et ses raccourcis dans une conversation"></a>&nbsp;
  <a href="docs/screenshots/menu-envoi.png"><img src="docs/screenshots/menu-envoi.png" width="31%" alt="Mode Snap et durée de 5 s mémorisés pour un chat fictif"></a>
</p>

## 🌙 Ce que Luna ajoute à SE Extended

La [version de SE Extended du 12 avril 2025](https://github.com/Hellman6669/SE-Extended/tree/692e17bea37a8040496dfdb7a4c293fc427cf28e) proposait déjà **Chat, Snap et Vocal**.

- **Luna Dock** · Déplace le croissant dans Snapchat et épingle ton raccourci préféré.
- **Envoi par conversation** · Mémorise tes choix par chat. Règle la durée au curseur ou en un geste (3 s, 5 s, 10 s, ∞).
- **Galerie Luna** · Recadre tes photos et vidéos MP4 en 9:16, puis partage la sélection via Android.
- **Réglages** · Épingle tes favoris, compare tes profils et consulte l’historique.
- **Diagnostic** · Repère les réglages incompatibles et vérifie le mode d’envoi actif.
- **Scripts et récupération** · Approuve chaque version d’un script et garde trois sauvegardes de tes réglages.
- **Protection des amis** · Par défaut, Luna bloque les ajouts et retraits lancés depuis le module.

**Activer le Dock** · Fonctions → Interface utilisateur → Luna Dock, puis relance Snapchat.

<details>
<summary>📷 Galerie, réglages et menus</summary>

<p align="center">
  <a href="docs/screenshots/galerie-luna.png"><img src="docs/screenshots/galerie-luna.png" width="31%" alt="Recadrage 9:16 dans Galerie Luna"></a>&nbsp;
  <a href="docs/screenshots/fonctions.png"><img src="docs/screenshots/fonctions.png" width="31%" alt="Recherche, favoris et historique des réglages"></a>&nbsp;
  <a href="docs/screenshots/maintenance.png"><img src="docs/screenshots/maintenance.png" width="31%" alt="Sauvegardes et récupération"></a>
</p>

<p align="center">
  <a href="docs/screenshots/galerie-selection.png"><img src="docs/screenshots/galerie-selection.png" width="31%" alt="Sélection de quatre médias au format original"></a>&nbsp;
  <a href="docs/screenshots/menu-video.png"><img src="docs/screenshots/menu-video.png" width="31%" alt="Choix entre vidéo avec son et audio seul"></a>&nbsp;
  <a href="docs/screenshots/menu-message.png"><img src="docs/screenshots/menu-message.png" width="31%" alt="Menu des actions sur un message fictif"></a>
</p>

</details>

_Captures sur émulateur avec des données fictives._

> ⚠️ L’utilisation du module peut entraîner un [blocage du compte Snapchat](https://help.snapchat.com/hc/fr-fr/articles/7012343686932-Puis-je-utiliser-des-applications-et-modules-tiers-avec-Snapchat).

## 🛠️ Compilation

JDK 21 · SDK Android 35 · [Guide de compilation et tests](docs/BUILD.md)

```sh
./gradlew :app:assembleArmv8Debug
./gradlew :manager:assembleDebug
```

[Sécurité](SECURITY.md) · [Crédits et licences](NOTICE.md)
