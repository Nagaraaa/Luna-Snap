# Crédits et licences

Luna Snap 0.1.0 est un fork indépendant de [SE Extended](https://git.seextended.org/bocajthomas/SE-Extended), issu de [SnapEnhance](https://github.com/rhunk/SnapEnhance). Le projet n’est pas affilié à Snap Inc.

Le 13 décembre 2026, Nagaraaa a adapté les sources de [Hellman6669/SE-Extended du 12 avril 2025](https://github.com/Hellman6669/SE-Extended/tree/692e17bea37a8040496dfdb7a4c293fc427cf28e). Les auteurs et contributeurs d’origine conservent leurs droits sur les éléments repris.

## Modifications de Luna Snap

| Composant | Changements |
| --- | --- |
| Application | Interface Horizons, Galerie Luna, profils, diagnostic des réglages, maintenance et éditeur de scripts. Autorisation par empreinte et contrôle des copies de médias. |
| Core | Luna Dock, menus intégrés, préférences par conversation et contrôle des actions sur les amis. |
| Common | Validation des réglages et des en-têtes de scripts. Gestion du clavier dans les menus de choix. |
| Manager | Vérification hors ligne des certificats avec Android apksig, en remplacement de l’installation d’APK. |
| Compilation | Android Gradle Plugin 8.7.3, Kotlin et compilateur Compose 2.1.21, SDK 35 et tests JVM. |

### Différences avec SE Extended

Luna Snap utilise son propre espace de stockage et ne reprend pas les données de SE Extended. Le moteur natif, son chargement distant et Composer ont été retirés. Certaines options liées à ce moteur restent visibles mais inactives.

Cette édition exclut le reconditionnement d’APK, le transfert de comptes, le suivi d’activité des contacts, l’enregistrement d’appels et le contournement du verrou privé.

Les clés, les procédures de publication, les captures, la police embarquée et les binaires de reconditionnement du projet d’origine restent hors du dépôt.

## Licences

- Luna Snap est distribué sous [GPL v3](LICENSE).
- Les fichiers Android Open Source Project conservent leur [licence d’origine](LICENSE.google-aosp).
- [rawinflate.js](core/src/main/assets/web/rawinflate.js) conserve les mentions de Masanao Izumo dans son en-tête.

Les bibliothèques du [catalogue Gradle](gradle/libs.versions.toml) conservent leurs licences respectives. Le projet utilise la [version communautaire de FFmpegKit](https://github.com/ffmpegkit-maintained/ffmpeg) depuis l’arrêt du [projet d’origine](https://github.com/arthenica/ffmpeg-kit). L’API Xposed intervient à la compilation.

Le [wrapper Gradle](gradle/wrapper/gradle-wrapper.properties) vérifie le téléchargement à partir de l’[empreinte officielle](https://gradle.org/release-checksums/).
