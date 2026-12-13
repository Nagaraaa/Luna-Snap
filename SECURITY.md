# Sécurité de Luna Snap

## Scripts locaux

Un script est du code exécutable. N'autorise qu'un fichier que tu as lu et dont tu connais la provenance. Les permissions déclarées dans l'en-tête sont informatives. Elles ne constituent pas une sandbox.

La lecture des métadonnées n'évalue pas le JavaScript. Le choix du fichier local et l'approbation de son empreinte sont distincts. Les scripts sont limités à 1 Mio. Le chargement relit le fichier en mémoire, vérifie son empreinte puis transmet les mêmes octets au moteur. Un changement du fichier invalide le prochain chargement. Cela ne peut pas annuler les effets d'un code déjà exécuté.

L'import de JavaScript par URL et la mise à jour automatique de code natif ont été écartés. Le moteur JavaScript est [Rhino 1.7.15.1](https://github.com/mozilla/rhino/security/advisories/GHSA-3w8q-xq97-5j7x). Ce correctif ciblé ne garantit pas l'absence d'autres défauts dans les dépendances.

## Fichiers et réseau

La sauvegarde Android est désactivée. Le partage de prévisualisations passe par un sous-dossier privé du cache et une autorisation temporaire de lecture. L'application interdit le trafic HTTP en clair vers l'extérieur dans sa configuration réseau Android. L'unique exception déclarée concerne la boucle locale IPv4 pour le traitement des médias. Le processus d'une application hôte peut avoir ses propres règles réseau.

Le gestionnaire séparé ne demande ni Internet, ni installation, ni suppression de paquets. Une signature mathématiquement valide ne prouve pas l'identité de l'éditeur. Compare l'empreinte du certificat à une référence indépendante. La première version du gestionnaire accepte un seul signataire et un fichier de 256 Mio maximum.

## Signaler un problème

Ne publie ni données personnelles, ni journaux complets, ni clés, ni fichiers d'installation. Utilise le canal privé de signalement de sécurité du dépôt s'il est disponible. Un rapport utile précise la version, le composant et l'impact observé en utilisant des données fictives.
