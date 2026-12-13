# Provenance de Luna Snap 0.1.0

**Sources adaptées le 13 décembre 2026 pour Luna Snap par Nagaraaa.**

Les auteurs de SnapEnhance, de SE Extended et des contributions ultérieures conservent leurs droits sur les éléments repris. La référence du fork est [Hellman6669/SE-Extended, révision 692e17bea37a8040496dfdb7a4c293fc427cf28e](https://github.com/Hellman6669/SE-Extended/tree/692e17bea37a8040496dfdb7a4c293fc427cf28e). Ce dépôt contient une copie indépendante des sources retenues. Il ne reprend pas les clés, les procédures de publication, les captures, la police embarquée ou les binaires de reconditionnement de l'amont.

## Changements par composant

| Composant | Changements de cette édition |
| --- | --- |
| Application | Nouvel identifiant, icône, accueil, palette, libellés, approbation des scripts et restrictions de partage. |
| Core | Sélections contrôlées avant confirmation, retrait de services et fonctions sensibles, arrêt du chargement de code natif distant, écoute média limitée à la boucle locale. |
| Common | Filtrage des options non prises en charge, validation des en-têtes de script et mise à jour des interfaces partagées. |
| Manager | Remplacement du gestionnaire d'installation par une vérification hors ligne via Android apksig. |
| Construction | Android Gradle Plugin 8.7.3, Kotlin et compilateur Compose 2.1.21, SDK 35, versions fixées dans le catalogue et tests JVM locaux. |

Le [catalogue](gradle/libs.versions.toml) répertorie les dépendances. Le projet utilise la [distribution communautaire de FFmpegKit](https://github.com/ffmpegkit-maintained/ffmpeg) à la place du [projet d'origine arrêté](https://github.com/arthenica/ffmpeg-kit). L'API Xposed est une dépendance de compilation. L'archive du wrapper Gradle est conservée pour amorcer la compilation et correspond à [l'empreinte officielle](https://gradle.org/release-checksums/).

Les fichiers issus d'Android Open Source Project conservent leur licence. Les mentions d'origine de l'utilitaire de décompression JavaScript restent dans son en-tête. Les dépendances tierces restent soumises à leurs licences respectives. Aucune distribution d'APK n'accompagne ce dépôt.
