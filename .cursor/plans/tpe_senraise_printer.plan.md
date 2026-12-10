# Prototype imprimante TPE Senraise

## Décision

Plugin Capacitor local `mobile/plugins/capacitor-senraise-printer`, branché comme dépendance `file:` du mobile. Le dossier `mobile/android/` reste généré par `cap add` / `cap sync` (gitignore) : le code natif vit dans le plugin, et les manifests copiés par la CI (`mobile/.github/workflows/android-config` et `.github/workflows/android-config-prod`) déclarent `<queries>` pour le paquet `recieptservice.com.recieptservice`.

Liaison AIDL directe du service `recieptservice.com.recieptservice.service.PrinterService`. L'AAR et le JAR vendeur ne sont pas commités (licence absente de l'archive). Les AIDL le sont, avec `NOTICE.md`.

## Comportement

- API : `connect`, `disconnect`, `getStatus`, `printReceipt`, écouteur `printerStatusChanged`.
- Un fil, une tâche à la fois. Chaque appel Capacitor se termine par resolve ou reject.
- Reconnexion au prochain `connect` ou `printReceipt` si le binder est mort. Pas de réimpression automatique.
- `submitted` = les appels du service sont revenus sans erreur détectée.
- Web / iOS : le plugin web rejette `UNAVAILABLE`. Le bouton **Reçu test TPE** ne s'affiche qu'après un `getStatus` natif réussi.
- Images ramenées à 384 points de large si plus larges. Valeur à confirmer sur le terminal 58 mm.

## Hors de ce prototype

Remplacer l'impression Bluetooth ou PDF existante. Code d'authenticité `ELY-` sur un vrai reçu client (le ticket d'essai n'est pas une pièce enregistrée).
