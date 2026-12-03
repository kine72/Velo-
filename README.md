# Velo – écran vélo flottant

Application Android native destinée à afficher la fréquence cardiaque d’une Garmin Venu 2S et la cadence d’un capteur Magene S3+ dans une petite fenêtre superposée aux autres applications.

## État du projet

Première base technique en cours de construction. Le dépôt ne contient pas encore d’APK prêt à installer.

## Matériel ciblé

- Garmin Venu 2S : diffusion de fréquence cardiaque Bluetooth activée sur la montre.
- Magene S3+ : mode cadence (voyant rouge), Bluetooth LE.
- Téléphone Android : autoriser les appareils à proximité et l’affichage par-dessus les autres applications.

Le S3+ ne doit pas être associé depuis les paramètres Bluetooth Android : l’application le détectera et s’y connectera directement.

## Sécurité

L’application ne demande pas de compte ni de données réseau. Les données BLE sont traitées localement.
