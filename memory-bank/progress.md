# Avancement

État au 2026-12-24 (GMT). « Ça marche » signifie : le parcours est dans le produit et le changelog, pas qu’un essai runtime a été refait pour cette note.

## En place

- Clients Validation 2027 (`feat/clients-validation-2027`, Backend `2.37.0`, Frontend `3.22.0`, Mobile `3.7.0`, Flyway `V110`–`V111`, SQLite `v47`) : référentiel dynamique (`minAge=18`, préfixes, pièces d'identité, liste noire), statuts `DORMANT`/`ARCHIVED`, bascule annuelle idempotente, archivage protégé (`RG-33`), garde `RG-31` sur 12 points d'entrée, historique d'états et de champs, double vue mobile « Clients 2027 » / « Clients existants » avec renouvellement hors ligne prioritaire, module web `features/client/` 100 % standalone Angular 21 (`0 hex / 0 fontFamily`) + écran `/client/validation-settings` + capture webcam/fichier. Prochaine migration : `V112`.
- Finance lots 1 à 8 et revue PR 316 (`migration/finance-redesign-maquettes`, Backend 2.34.1, Frontend 3.19.2, Mobile 3.5.1, `V090`–`V101`) : journée de caisse, registre, guichet, trésorerie, remises, arrêtés, écarts, dépenses, clôture du mois, vue d'ensemble, journée mobile signée. Un encaissement sur période close reste inscrit. Lot 9 pas encore fait.
- Cycle agence : référentiels, stock magasin multi-agences (`En stock / Réservé / Disponible`, réservations Option A, transferts inter-agences 2 étapes, traçabilité de liquidation des lots FIFO, Bon de Commande Fournisseur PDF Navy Elykia, profil `STOREKEEPER_MANAGER`), stock commercial continu et demandes/retours unifiés (`CREDIT` & `TONTINE`, livraison partielle avec reliquat automatique), crédits, comptant avec remise magasin, caisse, rapport journalier, BI, commandes.
- Refonte vente, lots 1 à 9 puis corrections de revue (`migration/sale-redesign-maquettes`, Backend 2.26.0, Frontend 3.13.0, Mobile 3.4.0 ; remise magasin caisse, remise par ligne, Flooz / Mixx by Yas, contrat v2, retours réservés, commandes prêtes) : stock continu, point de vente, registre `/sales`, file À traiter, balance âgée, promesses, clôture du jour, historique des échecs de synchronisation, statut **Refusée** sur le téléphone. Le stock mensuel et l'ancienne table de litige restent en base, dépréciés, jusqu'à la migration des données en production.
- Tontine : adhésion multi-sessions (`ANNUAL` + `EXTRA`), collectes, session, livraison plafonnée, écarts de carnet, annulation des collectes d’un commercial (admin), ancien portefeuille et relais de carnet. Sur la fiche membre mobile, **Commande de tontine** (session ouverte) et **Livraison Fin d’Année** (session clôturée) ne s’appuient que sur la livraison en cours de cette membre.
- Mobile terrain local-first (commercial et chef de recouvrement, SQLite `v47` avec règles de validation en cache et renouvellement hors ligne prioritaire), synchro, sauvegarde locale, contrôle de version APK au login.
- Espace client Android et web : achats, catalogue, panier, tontine, Mobile Money, OTP, pages confidentialité et suppression de compte. Branding entreprise (nom, textes, APK launcher Amenouveve-yaveh pour le pack actuel). Espace client (`0.25.2`) : **Accueil** et **Tableau** distincts sur ordinateur et téléphone ; dispositions maquette (connexion, tontine, achats, cotisation, profil, panier, support) ; couleurs de la charte. Onglets téléphone : Accueil, Tableau, Tontine, Crédits, Profil.
- Elykia IA branchée (`/ai-chat`, API `api/v1/ai`), catalogue de schéma (144 tables) et index du guide (442 chunks). Fournisseur cloud optionnel.
- CI/CD par stack (`ci-detect` + CI/CD dédiés), CD TEST/PROD Contabo, E2E web après CD frontend ou backend TEST, APK mobile et espace client (web et APK découplés), gitleaks.
- Guide utilisateur par profil, servi dans l’admin (`frontend/src/user-guide/`) et indexé pour l’IA.

## Points d’attention (pas une liste de bugs ouverts)

- Correctifs revue PR 401 (2026-12-23) : imputation crédit tontine dans la transaction de livraison, extourne avec libération de référence, écrans substituts/gardes, specs Full-System écrits. Suite Full-System runtime et navigateur local : **à compléter** (backend `:8081` et frontend `:4200` n’étaient pas démarrés).
- CI PR 402 (2026-12-24) : Frontend `3.33.2` (jeton `--ely-on-primary` sur les substituts d’article) ; Mobile `3.10.2` (preview crédit échu et paramètres de vérification sur `/api/...`, smoke **Livrer**).

- Docs générées en retard sur la stack : `docs/project-overview.md` et `docs/architecture-frontend.md` disent Angular 14 ; le `package.json` est en Angular 21 LTS (`3.0.0`). `docs/index.md` omet l’espace client et le site.
- `backend/README.md` est encore un TODO.
- Préfixes REST `/api` et `/api/v1` coexistent.
- Parents Spring Boot de `backend-lib/` (3.1.3, 3.4.1, 3.3.0) ne sont pas alignés sur l’API (3.3.0).
- Client OTP maison dans `notificationhub/` : ne pas l’étendre (starter Java 21 / Boot 3.5, backend Java 17 / Boot 3.3). L’envoi est activé par défaut ; la prod a besoin du secret Keycloak du client `elykia` (`backend/docs/NOTIFICATION_HUB_LOCAL.md`).
- Procédure FIFO `docs/diagnostic-fifo-entrees-sans-lot.md` (article « CUBE: ONGA quart », livraison refusée). Issue encore ouverte ou non : **à compléter**. Les heures du compte-rendu sont en GMT (UTC+0), sans conversion.
- Seuils JaCoCo du backend volontairement bas (lignes globales 0,46, branches 0,12) : filet anti-régression, pas un objectif de couverture.
- `package.json` à la racine ne déclare que `@ngrx/entity`. Ce n’est pas le point d’entrée d’une app. Rôle exact : **à compléter**.

## Suite

- G16 droit d’entrée tontine en PR #425 vers `migration-develop` (Backend `2.57.11`, Frontend `3.37.11`, Mobile `3.15.7`, Espace client `0.27.5`, Flyway `V143`, SQLite `v60`). Un téléphone déjà en `v59` passe directement à `v60`. G4 mergé (Backend `2.57.10`, Frontend `3.37.10`, Mobile `3.15.6`, SQLite `v59`). `v57` reste un trou. G10 mergé (Backend `2.57.8`, Frontend `3.37.8`, Mobile `3.15.5`, Espace client `0.27.4`, Flyway `V142`, SQLite `v58`). G15 (#424) prendra Backend `2.57.12` et Frontend `3.37.12`. G8 mergé (Backend `2.57.3`, Frontend `3.37.3`, Mobile `3.15.3`, Flyway `V140`, SQLite `v56`). G9 espace client tontine mergé (Backend `2.57.1`, Frontend `3.37.1`, Espace client `0.27.2`). Suite : lots suivants du plan d’audit. Plan V2 personnel et packs encore non implémenté.

Feuille de route 2027 structurée et vérifiée sur `migration-develop` dans [`.cursor/plans/plan_implementation_migration_2027.plan.md`](../.cursor/plans/plan_implementation_migration_2027.plan.md) (complétant `ordre_migration_frontend_2027.plan.md`) : Étape 0 (arbitrages `CH/Q` + maquettes HTML), Étapes 1–2 (Validation clients 2027 + migration `clients` + mobile `v47` + espace client), Étape 3 (Packs tontine sur Tontine v2 + alignement mobile Lot 9 `v48`), Étape 4 (Personnel & Paie, nouveau module `payroll` + `equipe` + mobile `v49`), Étape 5 (`pilotage`), Étape 6 (`admin`, suppression code `@Deprecated(forRemoval = true)`, raccordement `year_end_closure.plan.md`). Prochaine migration Flyway libre : `V110`.
