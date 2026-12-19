# Velo – écran vélo flottant

Application Android native destinée à afficher la fréquence cardiaque d’une ceinture Garmin HRM 200 et la cadence d’un capteur Magene S3+ dans une petite fenêtre superposée aux autres applications.

## État actuel – prototype 0.2.0

- Recherche Bluetooth LE de la ceinture cardio (service Heart Rate) et du capteur de cadence (service Cycling Speed and Cadence, ou nom contenant S3 / Magene).
- Connexion directe aux deux capteurs et abonnement aux mesures.
- Affichage en grand de la fréquence cardiaque (bpm) et de la cadence (tr/min, calculée à partir du compteur de tours du pédalier, retour à 0 après 3 s sans tour).
- Reconnexion automatique si un capteur décroche.
- Écran maintenu allumé.
- Compilation APK Debug automatisée par GitHub Actions.

**À faire ensuite :** service Android persistant et véritable fenêtre flottante par-dessus les autres applications.

## Matériel ciblé

- Garmin HRM 200 : humidifier les électrodes pour la réveiller.
- Montre Garmin : connecter la ceinture et le S3+ en **ANT+ uniquement**, pour laisser le Bluetooth libre à la tablette. Désactiver la diffusion de fréquence cardiaque de la montre, sinon l'appli risque de se connecter à la montre au lieu de la ceinture.
- Magene S3+ : mode cadence (voyant rouge).
- Téléphone Android : autoriser les appareils à proximité et, pour la future fenêtre, l'affichage par-dessus les autres applications.

Le S3+ ne doit pas être associé depuis les paramètres Bluetooth Android : l'application le détectera et s'y connectera directement.

## Récupérer l'APK

Après une compilation réussie : onglet **Actions** du dépôt, ouvrir le dernier workflow **Build Android APK**, puis télécharger l'artefact **velo-debug-apk**.

## Confidentialité

Aucun compte ni accès réseau applicatif prévu. Les données BLE sont traitées localement.
