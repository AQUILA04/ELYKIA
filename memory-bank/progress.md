# Avancement

État au 2026-12-02 (GMT). « Ça marche » signifie : le parcours est dans le produit et le changelog, pas qu’un essai runtime a été refait pour cette note.

## En place

- Finance lots 1 à 6 (`migration/finance-redesign-maquettes`, Backend 2.32.2, Frontend 3.18.1, `V090`–`V098`) : journée de caisse, registre « à verser », guichet, trésorerie, remises, arrêtés, écarts et avoirs, dépenses déduites de la remise. Le reçu et le bordereau banque sont des fichiers rouverts à l'écran ; un échec d'archivage ne défait pas l'opération. Lots 7 à 9 pas encore faits. Prochaine migration : `V099` (clôture du mois).
- Cycle agence : référentiels, stock magasin multi-agences (`En stock / Réservé / Disponible`, réservations Option A, transferts inter-agences 2 étapes, traçabilité de liquidation des lots FIFO, Bon de Commande Fournisseur PDF Navy Elykia, profil `STOREKEEPER_MANAGER`), stock commercial continu et demandes/retours unifiés (`CREDIT` & `TONTINE`, livraison partielle avec reliquat automatique), crédits, comptant avec remise magasin, caisse, rapport journalier, BI, commandes.
- Refonte vente, lots 1 à 9 puis corrections de revue (`migration/sale-redesign-maquettes`, Backend 2.26.0, Frontend 3.13.0, Mobile 3.4.0 ; remise magasin caisse, remise par ligne, Flooz / Mixx by Yas, contrat v2, retours réservés, commandes prêtes) : stock continu, point de vente, registre `/sales`, file À traiter, balance âgée, promesses, clôture du jour, historique des échecs de synchronisation, statut **Refusée** sur le téléphone. Le stock mensuel et l'ancienne table de litige restent en base, dépréciés, jusqu'à la migration des données en production.
- Tontine : adhésion multi-sessions (`ANNUAL` + `EXTRA`), collectes, session, livraison plafonnée, écarts de carnet, annulation des collectes d’un commercial (admin), ancien portefeuille et relais de carnet. Sur la fiche membre mobile, **Commande de tontine** (session ouverte) et **Livraison Fin d’Année** (session clôturée) ne s’appuient que sur la livraison en cours de cette membre.
- Mobile terrain local-first (commercial et chef de recouvrement, SQLite v41 avec `warehouseAvailableQuantity` distinct du `stockQuantity` terrain), synchro, sauvegarde locale, contrôle de version APK au login.
- Espace client Android et web : achats, catalogue, panier, tontine, Mobile Money, OTP, pages confidentialité et suppression de compte.
- Elykia IA branchée (`/ai-chat`, API `api/v1/ai`), catalogue de schéma et index du guide (362 chunks). Fournisseur cloud optionnel.
- CI images, CD test/prod Contabo, E2E web après le test, APK mobile et espace client, gitleaks.
- Guide utilisateur par profil, servi dans l’admin (`frontend/src/user-guide/`) et indexé pour l’IA.

## Points d’attention (pas une liste de bugs ouverts)

- Docs générées en retard sur la stack : `docs/project-overview.md` et `docs/architecture-frontend.md` disent Angular 14 ; le `package.json` est en Angular 21 LTS (`3.0.0`). `docs/index.md` omet l’espace client et le site.
- `backend/README.md` est encore un TODO.
- Préfixes REST `/api` et `/api/v1` coexistent.
- Parents Spring Boot de `backend-lib/` (3.1.3, 3.4.1, 3.3.0) ne sont pas alignés sur l’API (3.3.0).
- Client OTP maison dans `notificationhub/` : ne pas l’étendre (starter Java 21 / Boot 3.5, backend Java 17 / Boot 3.3). L’envoi est activé par défaut ; la prod a besoin du secret Keycloak du client `elykia` (`backend/docs/NOTIFICATION_HUB_LOCAL.md`).
- Procédure FIFO `docs/diagnostic-fifo-entrees-sans-lot.md` (article « CUBE: ONGA quart », livraison refusée). Issue encore ouverte ou non : **à compléter**. Les heures du compte-rendu sont en GMT (UTC+0), sans conversion.
- Seuils JaCoCo du backend volontairement bas (lignes globales 0,46, branches 0,12) : filet anti-régression, pas un objectif de couverture.
- `package.json` à la racine ne déclare que `@ngrx/entity`. Ce n’est pas le point d’entrée d’une app. Rôle exact : **à compléter**.

## Suite

Backlog produit, priorités et dette choisie : **à compléter** (pas de fichier d’issues suivi dans le dépôt au moment de cette note ; les PR GitHub sont l’historique récent).
