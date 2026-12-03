# Velo – écran vélo flottant

Application Android native destinée à afficher la fréquence cardiaque d’une Garmin Venu 2S et la cadence d’un capteur Magene S3+ dans une petite fenêtre superposée aux autres applications.

## État actuel – prototype 0.1.0

- Projet Android natif créé.
- Première détection Bluetooth LE des appareils annonçant les services cardio (Heart Rate) et cadence/vitesse (Cycling Speed and Cadence).
- Demande des autorisations Bluetooth Android.
- Bouton de demande d'autorisation d'affichage par-dessus les autres applications.
- Compilation APK Debug automatisée par GitHub Actions.

**À faire ensuite :** connexion GATT aux deux capteurs, lecture et décodage des mesures, puis service Android persistant et véritable fenêtre flottante. À ce stade, le prototype détecte les capteurs mais n'affiche pas encore leurs valeurs et ne crée pas encore la fenêtre flottante.

## Matériel ciblé

- Garmin Venu 2S : activer la diffusion de fréquence cardiaque Bluetooth sur la montre.
- Magene S3+ : mode cadence (voyant rouge).
- Téléphone Android : autoriser les appareils à proximité et, pour la future fenêtre, l'affichage par-dessus les autres applications.

Le S3+ ne doit pas être associé depuis les paramètres Bluetooth Android : l'application le détectera et s'y connectera directement.

## Récupérer l'APK

Après une compilation réussie : onglet **Actions** du dépôt, ouvrir le dernier workflow **Build Android APK**, puis télécharger l'artefact **velo-debug-apk**.

## Confidentialité

Aucun compte ni accès réseau applicatif prévu. Les données BLE sont traitées localement.
