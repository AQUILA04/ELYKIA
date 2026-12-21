# Avancement

État au 2026-11-18 (GMT). « Ça marche » signifie : le parcours est dans le produit et le changelog, pas qu’un essai runtime a été refait pour cette note.

## En place

- Cycle agence : référentiels, stock commercial et tontine, crédits, comptant avec remise magasin, caisse, rapport journalier, BI, commandes. Une demande de sortie tontine saisie à la main n'est plus créée deux fois par un double envoi ou un nouvel essai réseau.
- Tontine : adhésion, collectes, session, livraison plafonnée, écarts de carnet, annulation des collectes d’un commercial (admin), ancien portefeuille. Commande : date de livraison obligatoire, remise seulement ce jour-là (Africa/Lome), complément de solde seulement à la remise, annulation d'une commande non remise. Deux remises simultanées de la même livraison ne créent plus qu'une vente, y compris si le reliquat est nul. Un administrateur peut annuler une remise déjà faite (vente, stock du commercial, reliquat du compte, livraisons du jour) : s'il y a deux ventes sur la même livraison, les deux sont annulées. La remise n'entre pas dans les recouvrements ni dans le montant à verser. Le stock tontine contrôlé et décompté à la remise est celui du commercial de la commande, pas celui du commercial crédit du client. Sur la fiche membre mobile, **Commande de tontine** (session ouverte) et **Livraison Fin d’Année** (session clôturée) ne s’appuient que sur la livraison en cours de cette membre.
- Mobile terrain local-first (commercial et chef de recouvrement), synchro, sauvegarde locale, contrôle de version APK au login.
- Espace client Android et web : achats, catalogue, panier, tontine, Mobile Money, OTP, pages confidentialité et suppression de compte.
- Elykia IA branchée (`/ai-chat`, API `api/v1/ai`), catalogue de schéma et index du guide. Fournisseur cloud optionnel.
- CI images, CD test/prod Contabo, E2E web après le test, APK mobile et espace client, gitleaks.
- Guide utilisateur par profil, servi dans l’admin (`frontend/src/user-guide/`) et indexé pour l’IA.

## Points d’attention (pas une liste de bugs ouverts)

- Docs générées en retard sur la stack : `docs/project-overview.md` et `docs/architecture-frontend.md` disent Angular 14 ; le `package.json` est en 18.2. `docs/index.md` omet l’espace client et le site.
- `backend/README.md` est encore un TODO.
- Préfixes REST `/api` et `/api/v1` coexistent.
- Parents Spring Boot de `backend-lib/` (3.1.3, 3.4.1, 3.3.0) ne sont pas alignés sur l’API (3.3.0).
- Client OTP maison dans `notificationhub/` : ne pas l’étendre (starter Java 21 / Boot 3.5, backend Java 17 / Boot 3.3). L’envoi est activé par défaut ; la prod a besoin du secret Keycloak du client `elykia` (`backend/docs/NOTIFICATION_HUB_LOCAL.md`).
- Procédure FIFO `docs/diagnostic-fifo-entrees-sans-lot.md` (article « CUBE: ONGA quart », livraison refusée). Issue encore ouverte ou non : **à compléter**. Les heures du compte-rendu sont en GMT (UTC+0), sans conversion.
- Seuils JaCoCo du backend volontairement bas (lignes globales 0,46, branches 0,12) : filet anti-régression, pas un objectif de couverture.
- `package.json` à la racine ne déclare que `@ngrx/entity`. Ce n’est pas le point d’entrée d’une app. Rôle exact : **à compléter**.

## Suite

Backlog produit, priorités et dette choisie : **à compléter** (pas de fichier d’issues suivi dans le dépôt au moment de cette note ; les PR GitHub sont l’historique récent).
