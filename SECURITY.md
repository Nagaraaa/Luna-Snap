# Sécurité

## Signaler une faille

Utilise le signalement privé de GitHub s’il est disponible dans l’onglet **Security**. Indique la version de Luna Snap, le composant touché, l’impact et les étapes pour reproduire le problème avec des données fictives.

Évite les tickets publics pour les failles. Ne joins ni clés, ni données personnelles, ni journaux complets, ni APK.

## Compte Snapchat

[Snapchat classe les émulateurs, SnapEnhance et SE Extended parmi les outils non autorisés](https://help.snapchat.com/hc/fr-fr/articles/7012343686932-Puis-je-utiliser-des-applications-et-modules-tiers-avec-Snapchat). Un compte peut être bloqué, même s’il sert uniquement aux tests.

## Actions sur les amis

**Protéger mes amis** est activé par défaut dans **Fonctions → Général**. Ce réglage bloque les ajouts et retraits lancés par Luna et conserve les confirmations de retrait et de blocage. Les boutons natifs de Snapchat restent disponibles. Importer des réglages ne peut pas désactiver cette protection.

Luna vérifie le compte avant une action. Si un filtre masque un ami sélectionné ou si la sélection change, la confirmation précédente devient invalide.

## Préférences d’envoi

**Retenir pour ce chat** mémorise le mode et la durée dans le stockage privé de l’application hôte. La clé est une empreinte du compte et de la conversation. Le préréglage ne contient ni nom, ni message, ni média.

Le choix reste manuel. Les envois à plusieurs conversations ne reprennent aucun préréglage. Pour oublier un choix, décoche l’option dans **Luna Dock → Réglage du chat**, puis valide.

## Scripts locaux

**Un script peut accéder aux données de l’application et au réseau.** Les permissions de son en-tête sont indicatives. Lis le code avant de l’autoriser.

Luna Snap lit l’en-tête sans exécuter le script. À chaque chargement, elle vérifie l’empreinte SHA-256 du fichier avant de transmettre le contenu vérifié à [Rhino 1.7.15.1](https://github.com/mozilla/rhino/security/advisories/GHSA-3w8q-xq97-5j7x).

- Seuls les fichiers locaux de 1 Mio maximum sont acceptés.
- Si le contenu change, tu dois autoriser à nouveau le script.
- Révoquer l’accès ne peut pas annuler les effets d’un script déjà exécuté.

## Récupération

Dans **Accueil → Maintenance**, tu peux suspendre les scripts et revenir à une configuration précédente. Après un plantage détecté par Luna, les scripts restent en pause jusqu’à ta confirmation.

Les trois dernières configurations distinctes restent dans le stockage privé de Luna. Elles peuvent contenir des chemins de dossiers et des réglages sensibles. La restauration remplace les réglages actuels et suspend les scripts. Le journal de maintenance conserve au maximum 32 événements datés, sans contenu de message ni code.

## Fichiers et réseau

La sauvegarde Android est désactivée. Les aperçus partagés proviennent d’un dossier privé du cache, avec un accès temporaire en lecture.

La [configuration réseau](app/src/main/res/xml/luna_network.xml) bloque le HTTP en clair, sauf vers `127.0.0.1` pour le traitement des médias. L’application hôte applique ses propres règles.

## Luna Snap Manager

Le gestionnaire vérifie hors ligne les APK de 256 Mio maximum avec un seul signataire. Il ne demande aucun accès à Internet et ne peut ni installer ni désinstaller d’application.

Compare l’empreinte SHA-256 du certificat à celle publiée par l’éditeur. Une signature valide ne suffit pas à identifier l’auteur du fichier.
