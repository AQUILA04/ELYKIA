# Imprimante Senraise (prototype)

Plugin Capacitor Android pour le service d'impression préinstallé sur un terminal Senraise
(`recieptservice.com.recieptservice.service.PrinterService`). Il parle AIDL, pas via l'AAR.

L'application mobile affiche **Reçu test TPE** dans **Plus**, section **À propos** (commercial et chef de recouvrement), seulement si le plugin natif répond. Le message de succès veut dire que le service a accepté les commandes. Il ne garantit pas que le papier est sorti.

## Installer sur le terminal

1. Produire un APK Android du mobile (le pipeline habituel : `npm install --legacy-peer-deps`, `npm run build`, `npx cap add android`, `npx cap sync android`, puis le `assembleDebug` ou l'APK de CI). Le `cap sync` enregistre ce plugin tout seul.
2. Copier l'APK sur le terminal (Android 13) et l'installer. Le droit d'installer une application hors Play Store dépend du terminal : **non vérifié ici**.
3. Ouvrir Elykia, onglet **Plus**, **Reçu test TPE**.

Sur un téléphone sans ce service, le bouton s'affiche aussi (le plugin est dans l'APK) et la connexion échoue avec un message. Sur le web et iOS, le bouton n'est pas affiché.

## Ce qui est vérifié sans terminal

Compilation TypeScript, construction du ticket d'essai, et `assembleDebug` du projet Android généré.

## À confirmer sur l'appareil

- Le service `recieptservice.com.recieptservice` est bien préinstallé et exporté.
- L'installation de l'APK Elykia est autorisée.
- Largeur imprimable : les images sont ramenées à 384 points (58 mm souvent 384, parfois plus).
- Les broadcasts `printer_paper_not_ready`, `printer_paper_ready` et `printer_normal_heat`. Le dernier est traité comme surchauffe parce que le pont React Native du vendeur le nomme ainsi. Le document anglais 1.2.0 ne les décrit pas.
- `beginWork` / `endWork` sont appelés autour du ticket (présents dans l'AIDL, absents du document 1.2.0).

Licence des sources AIDL : voir `NOTICE.md`.

Les versions Maven du module sont figées dans `android/gradle.lockfile` et `android/buildscript-gradle.lockfile`. Après un changement de dépendance, régénérer avec `./gradlew :elykia-capacitor-senraise-printer:dependencies --write-locks` depuis `mobile/android`.
