# Plan d'Architecture — Automatisation Complète des Tests E2E Fonctionnels ELYKIA

## 1. Objectif & Philosophie

### Objectif
Construire une suite de **vrais tests fonctionnels E2E (type Playwright / Katalon)** couvrant **100 % des fonctionnalités métier d'ELYKIA à travers les vraies interfaces utilisateur** :
- **Admin Web** ([`frontend/`](file:///home/antigravity/AQUILA04/ELYKIA/frontend)),
- **Mobile Terrain local-first SQLite** ([`mobile/`](file:///home/antigravity/AQUILA04/ELYKIA/mobile)),
- **Espace Client Web/Mobile** ([`customer-space/`](file:///home/antigravity/AQUILA04/ELYKIA/customer-space)),

toutes connectées au **vrai Backend Spring Boot + vraie base PostgreSQL 15 (migrations Flyway V000→V126 réelles) + MinIO** (zéro mock d'API interne), en testant systématiquement :
1. **Happy flow (nominal)**,
2. **Scénarios alternatifs** (annulations, livraisons partielles, relais, mode hors ligne, réouvertures),
3. **Cas limites & garde-fous** (validations formulaires, stock insuffisant, plafonds/planchers FCFA, permissions `ROLE_*` masquées/refusées, client `DORMANT`/`ARCHIVED`, période/exercice clos, conflits/rejets sync mobile),

avec un **pipeline GitHub Actions dédié** déclenché **manuellement ou lors d'une release**, sans ralentir les CI/CD actuels.

### Pourquoi Playwright comme moteur E2E unique (vs Katalon)
- Déjà installé et configuré dans les 3 applications ([`frontend/playwright.config.ts`](file:///home/antigravity/AQUILA04/ELYKIA/frontend/playwright.config.ts), [`mobile/playwright.config.ts`](file:///home/antigravity/AQUILA04/ELYKIA/mobile/playwright.config.ts), [`customer-space/playwright.config.ts`](file:///home/antigravity/AQUILA04/ELYKIA/customer-space/playwright.config.ts)).
- Natif GitHub Actions (`ubuntu-24.04`), parallélisable par shards/matrices, captures vidéo + traces interactives (`trace.zip`) + screenshots automatiques sur échec, support du mode hors ligne (`context.setOffline(true)`), émulation mobile (`Pixel 5`) + desktop (`1440x900`), et vérification de téléchargements PDF/Excel.

---

## 2. Architecture E2E Optimale : Complète, Rapide et Non-Flaky

Le piège classique d'une grosse suite E2E (Katalon/Playwright) est de devenir **lente (2h+)** et **instable (flaky)**. Voici les **6 piliers architecturaux** retenus pour garantir **vitesse, stabilité et intégrité ACID** :

### Pilier 1 — Ordonnancement strict par Couches de Dépendances (DAG)
On teste **d'abord les modules indépendants**, puis les modules qui dépendent des pré-conditions déjà validées :

```mermaid
flowchart TD
    L0["Couche 0 : Socle Indépendant (Admin Web)\nAuth & RBAC, Entreprise & Charte, Agences/Utilisateurs/RH,\nClients 2027 (création/renouvellement/archivage), Paramètres, Recrutement"]
    L1["Couche 1 : Stock & Consignation (Admin Web)\nArticles/Fournisseurs -> BC -> Réception FIFO -> Demandes sortie\n-> Préparation -> Remise magasin -> Retours -> Transferts -> Inventaire"]
    L2S["Couche 2A : Ventes (Admin Web)\nCrédit, Comptant, Commandes, Recouvrements,\nAnnulations, Dettes, Clôture journée"]
    L2T["Couche 2B : Tontine (Admin Web)\nSessions annuelles/extra, Packs, Adhésions,\nCollectes 2 dates, Livraisons, Clôture"]
    L2F["Couche 2C : Finance & Caisse (Admin Web)\nJournée comptable, Versements, Billetage,\nDépenses, Manquants, Clôture mois/exercice"]
    L3A["Couche 3A : Carnet & RM (Admin Web)\nPlans tournée, Contrôles, Écarts, Packs RM"]
    L3B["Couche 3B : Personnel & Paie (Admin Web)\nBarèmes, Gains, Avances/Prêts, Paie,\nSolde tout compte, Self-service"]
    L3M["Couche 3C : Mobile Terrain (Playwright Pixel 5)\nSQLite v49 offline -> Ventes/Recouvrements/Tontine\n/Renouvellement -> Sync réelle -> Rejets 4xx + RM"]
    L3C["Couche 3D : Espace Client (Mobile + Desktop)\nOTP/PIN -> Dashboard -> Catalogue/Panier/Commande\n-> Paiement Mobile Money -> Tontine/Packs -> Blocage DORMANT"]
    L4["Couche 4 : Pilotage, Rapports, BI & IA (Admin Web)\nExports PDF/Excel (ELY-XXXX), Ancien portefeuille,\nBI Rentabilité/Insights, Elykia IA (RAG + Text-to-SQL)"]
    GC["Parcours Chaîne Continue (Golden Chain)\n100% UI sans raccourci : Client -> Stock -> Vente ->\nRecouvrement -> Caisse -> Rapport PDF"]

    L0 --> L1
    L1 --> L2S
    L1 --> L2T
    L0 --> L2F
    L2S & L2T --> L3A
    L2S & L2T & L2F --> L3B
    L2S & L2T & L2F --> L3M
    L2S & L2T --> L3C
    L3A & L3B & L3M & L3C --> L4
    L4 --> GC
```

### Pilier 2 — Modèle Hybride de Pré-conditions (*UI-Tested-Once, API-Seeded-After*)
C'est le secret pour tester **100 % des écrans en vrai E2E** en **~20–25 minutes** au lieu de 3 heures :
1. **Chaque couche teste ses propres écrans à 100 % via l'UI** :
   - En Couche 1, les specs Playwright cliquent réellement tous les formulaires de Stock (réception, demande, validation, préparation, remise magasin, retour, inventaire) en nominal, alternatif et cas limites.
2. **Pour les couches aval (ex. Couche 2 Ventes), les pré-conditions déjà validées en Couche 0 & 1 sont préparées via `ScenarioSeeder` (appels REST au vrai backend)** en `beforeAll` (~200 ms) sur une **agence dédiée au spec** :
   - Le spec `sale-credit.spec.ts` ne perd pas 3 minutes à recréer un article, réceptionner un stock et livrer un commercial dans l'UI — il appelle `seeder.seedCommercialWithStock()` (qui passe par les vrais endpoints API), puis exécute **100 % des scénarios Ventes (nominal + alternatifs + cas limites) dans le navigateur**.
3. **1 Parcours « Chaîne Continue » (`golden-chain.spec.ts`)** en fin de suite exécute **tout le flux de bout en bout uniquement par clics UI** (Création Client → Réception Stock → Sortie Commercial → Vente Crédit → Recouvrement → Versement Caisse → Export PDF) pour prouver qu'aucun maillon UI inter-modules ne manque.

### Pilier 3 — Page Object Model (POM) & Sélecteurs Stables (`data-testid`)
- **Structure unifiée dans un dossier dédié `e2e/system/`** par application (`frontend/e2e/system/`, `mobile/e2e/system/`, `customer-space/e2e/system/`), séparé des smoke tests existants.
- **Page Objects (`pages/*.page.ts`)** encapsulant la navigation, les formulaires, les modales `AlertDialogComponent` (`@angular/cdk/dialog`), les toasts `ngx-sonner`, les tableaux `ely-paginator` et les sélecteurs `ng-select`.
- **Convention `data-testid`** ajoutée progressivement sur les champs/boutons critiques pour zéro fragilité si un libellé français change.
- **Authentification optimisée (`storageState`)** : un `auth.setup.ts` authentifie les profils (`GESTIONNAIRE`, `STOREKEEPER`, `PROMOTER`, `RECOVERY_MANAGER`, `CASHIER`, `ADMIN`, `SECRETARY`) et réutilise leurs tokens dans les specs métier, tandis qu'un spec dédié `auth-login.spec.ts` teste le vrai formulaire de connexion (nominal, mauvais mot de passe, compte désactivé `RG-05`, expiration).

### Pilier 4 — Profil Backend `e2e-system` (Déterministe, sans dépendance externe)
Pour que les 3 applications tournent à 100 % contre le **vrai backend** en CI sans casser à cause d'un service tiers :
- **Base PostgreSQL 15 réelle avec Flyway `V000→V126` (`ddl-auto=validate`)** + **MinIO réel**.
- **Stubs déterministes activés uniquement en profil `e2e-system`** pour les 3 services externes hors périmètre ELYKIA :
  - **Notification Hub (OTP SMS)** : enregistre le code OTP en mémoire et l'expose sur un endpoint interne `/api/e2e-control/last-otp?phone=...` (actif **uniquement** sous `@Profile("e2e-system")`) → l'Espace Client teste le vrai parcours OTP de bout en bout !
  - **PayGate (Mobile Money)** : simule au choix succès, échec ou timeout webhook via `/api/e2e-control/paygate/simulate`.
  - **Fournisseur LLM (Elykia IA)** : mock déterministe au niveau `ChatModel` pour tester le vrai flux UI SSE + SQL AST + RAG sans coût ni clé API externe.
- **Horloge pilotable (`MutableTestClock`)** via `/api/e2e-control/clock/advance` (profil `e2e-system` uniquement) → permet de tester dans l'UI les alertes contrats J-30/J0, les clôtures de journée/mois/exercice fiscal et le rollover 2027 instantanément.

### Pilier 5 — Complément léger API/Sécurité (ce que le navigateur seul ne peut pas simuler)
En plus des 85 %+ de tests Playwright UI, un petit noyau ciblé de tests d'intégration API (`*SecurityAndConcurrencyIT`) couvre les cas impossibles à reproduire proprement par un clic utilisateur :
- **Concurrence simultanée** (2 requêtes au même milliseconde sur le dernier quota d'un pack tontine ou le dernier article en stock),
- **Contournement d'UI** (appel HTTP direct avec token d'un autre profil ou d'une autre agence → doit retourner `403`),
- **Upgrade Flyway** depuis le schéma production.

### Pilier 6 — Moteur d'Assertions ACID & Intégrité des Cascades (Avant / Après, Succès & Échecs)
Un test E2E ne se contente **jamais** de vérifier qu'un toast « Succès » ou « Erreur » s'affiche. Chaque opération métier à effets de bord (cascades) suit obligatoirement le motif **Snapshot Avant → Action UI → Assertions ACID Après** via un module dédié `e2e/system/assertions/` (`InvariantAsserter`) appuyé sur un endpoint de lecture seule `/api/e2e-control/audit/snapshot` (actif **uniquement** sous `@Profile("e2e-system")`) :

1. **En cas de SUCCÈS (Nominal & Alternatif)** :
   - Vérification des **deltas exacts** sur toutes les tables/agrégats impactés (conservation des quantités, équation FIFO, parité FCFA `BigDecimal` à 0 franc près),
   - Vérification de la **traçabilité exhaustive** (exactement `+1` ligne de mouvement dans chaque grand livre concerné avec la bonne quantité, le bon signe, la bonne référence d'opération et le bon `origin_warehouse_lot_id`),
   - Vérification de la **cohérence UI ↔ BDD** (les chiffres affichés dans les écrans correspondent exactement aux valeurs persistées en base).
2. **En cas d'ÉCHEC / REJET (Cas limites — Atomicité & Rollback total)** :
   - Appel systématique à `assertUnchanged(before, after)` :
   - **0 variation** sur les stocks (magasin, réservé, disponible, commercial), soldes clients, caisses, dettes, cotisations ;
   - **0 mouvement parasite** inséré dans les grands livres (`warehouse_stock_ledger_entry`, `commercial_stock_ledger_entry`, `daily_operation_log`, `treasury_movement`, `tontine_collection`) ;
   - Preuve formelle qu'aucune écriture partielle n'a fui en cas de rollback.

#### Exemple concret (Livraison de stock au commercial — Succès vs Échec)
```ts
// 1. Capture de l'état exact AVANT l'action UI (magasin, commercial, couches FIFO, grands livres)
const before = await stockInvariants.snapshot({ agencyId, commercial, articleId, activityType: 'CREDIT' });

// 2. Action réelle dans le navigateur (remise magasin)
await stockPage.handOverRequest(requestId, deliveredQty);

// 3. Assertions ACID & Cascades APRÈS succès
await stockInvariants.assertDeliveryCascade(before, {
  deliveredQty,
  expectedWarehouseOnHandDelta: -deliveredQty,     // Stock physique agence débité
  expectedWarehouseReservedDelta: -deliveredQty,   // Réservation consommée
  expectedWarehouseAvailableDelta: 0,              // Déjà déduit à la validation
  expectedCommercialQtyDelta: +deliveredQty,       // Stock commercial incrémenté
  expectedWarehouseLedgerEntries: +1,              // +1 mouvement sortie magasin tracé (-qty)
  expectedCommercialLedgerEntries: +1,             // +1 mouvement entrée commercial tracé (+qty)
  expectFifoLayerWithOriginLot: true,              // Couche FIFO tracée avec origin_warehouse_lot_id
});

// En cas limite (ex. tentative de livraison > préparé) :
const beforeFail = await stockInvariants.snapshot({ agencyId, commercial, articleId, activityType: 'CREDIT' });
await stockPage.attemptInvalidHandOver(requestId, preparedQty + 5);
await stockPage.expectErrorToast();
await stockInvariants.assertUnchanged(beforeFail); // 0 delta stock, 0 mouvement parasite
```

#### Matrice des Cascades & Invariants ACID vérifiés systématiquement
| Opération métier | Assertions en cas de SUCCÈS (Avant → Après) | Assertions en cas d'ÉCHEC (Rollback ACID) |
|---|---|---|
| **Réception fournisseur** | `warehouse.onHand +Q`, `available +Q`, lot FIFO `ArticleStockLot` créé au prix d'achat exact, `+1 WarehouseStockLedgerEntry`, BC `receivedQty +Q`, dépense approvisionnement tracée | 0 lot, 0 mouvement magasin, `onHand`/`available` inchangés, BC inchangé |
| **Validation demande sortie** | `warehouse.reserved +Q`, `available -Q`, `onHand` inchangé, `WarehouseStockReservation` créée | Stock insuffisant ou article gelé (`frozen_by_count_id`) → 0 réservation, `available` inchangé |
| **Livraison stock au commercial** | `warehouse.onHand -Q`, `reserved -Q`, `commercial.position +Q`, couche FIFO `CommercialStockLayer` avec `origin_warehouse_lot_id`, `+1 WarehouseStockLedgerEntry` (`-Q`) + `+1 CommercialStockLedgerEntry` (`+Q`) ; si partielle → reliquat enfant `parent_request_id` pour `Q_req - Q` | Remise > préparé ou période close → 0 delta magasin/commercial, 0 mouvement, 0 reliquat |
| **Retour commercial contrôlé** | `commercial.position -Q`, `warehouse.onHand +Q_ok`, quarantaine `+Q_quar`, ajustement `RETURN_MISSING` sur `Q_miss`, mouvements tracés dans les 2 grands livres | Quantité > détenu → 0 delta, 0 mouvement |
| **Transfert inter-agences** | Expédition : `source.onHand -Q`, `in_transit +Q`. Réception : `in_transit -Q`, `dest.onHand +Q_recu`, si écart → `RECEIVED_WITH_DISCREPANCY` + litige. Conservation globale `(source + in_transit + dest)` vérifiée | Transfert invalide → conservation inchangée, 0 mouvement |
| **Vente à crédit** | `commercial.position(CREDIT) -Q` (consommation FIFO `commercial_stock_layer_consumption`), crédit créé avec `remaining = total - miseInitiale`, `+1 CommercialStockLedgerEntry`, `+1 daily_operation_log` | Client `DORMANT`, stock insuffisant ou plafond commercial → 0 crédit, 0 consommation FIFO, stock inchangé |
| **Recouvrement (mise)** | `paid +M`, `remaining -M`, `remainingDaysCount == ceil(remaining / dailyStake)`, statut `SETTLED` si `remaining == 0`, journal & caisse `+M` | Mise < `reste ÷ 30`, journée close → crédit & caisse 100 % inchangés |
| **Annulation vente (crédit / comptant)** | Statut `CANCELLED`, restauration idempotente couches FIFO (`commercial +Q` ou `warehouse +Q`), extourne caisse/comptable, mouvement d'annulation tracé ; 2ᵉ annulation refusée (idempotence) | Annulation non autorisée / période close → vente, stock et caisse inchangés |
| **Vente comptant + remise magasin** | Vente : `article_warehouse_reservation +Q`, caisse comptant `+Montant` (remise ligne exacte). Remise magasin : `warehouse.onHand -Q`, `reserved -Q`, mouvement tracé | Remise sans droit ou stock épuisé → 0 réservation, caisse inchangée |
| **Tontine (collecte, livraison, solde sans livraison)** | Collecte : `totalContribution +M`, part société V3 exacte `BigDecimal` (0 FCFA d'écart), registre Finance `+M` sur `receivedOn`. Livraison : stock commercial `TONTINE -Q` FIFO, reçu `ELY-XXXX-XXXX`. `SETTLED_NO_DELIVERY` : part V3 retenue, net sur `client_account_movement`, pièce trésorerie, session `ENDED` | Session close, quota pack atteint → 0 collecte, 0 mouvement compte/trésorerie/stock |
| **Finance & Caisse** | Versement : caisse `+M`, `sum(billetage) == M`, `+1 treasury_movement`. Annulation versement : extourne symétrique. Dépense : caisse `-M`. Écart reporté soldé au versement | `FiscalYearGuard` (exercice clos), plafond guichet, avoir `< 0` → 0 écriture, soldes inchangés |
| **Paie & Retenues** | Run validé (double contrôle) : `+1 treasury_movement (PAYROLL_*)`, retenue `SALARY_DEDUCTION` débite la dette commerciale du même montant exact | Avance `> 50 %`, même validateur, fonds insuffisants → 0 mouvement trésorerie, dette inchangée |
| **Mobile Sync (SQLite ↔ Serveur)** | Succès : entités créées serveur + marquées synced SQLite + re-sync idempotente (0 doublon). Rejet 4xx : rollback local propre (`Refusée`, `sale_sync_failure` / `tontine_sync_rejection`) | 0 donnée corrompue ni en SQLite ni en PostgreSQL |

---

## 3. Matrice Complète des Scénarios E2E par Couche & Module

Chaque fichier `.spec.ts` suit strictement la structure en 3 blocs `test.describe` :
- `Happy Flow (Nominal)`
- `Scénarios Alternatifs`
- `Cas Limites & Permissions`

### Couche 0 — Socle Indépendant (`frontend/e2e/system/layer-0-foundation/`)
| Spec | Nominal | Alternatif | Cas limites & Permissions |
|---|---|---|---|
| `01-auth-rbac.spec.ts` | Login valide par profil, navigation 3 colonnes (`ModuleRail` + `ModuleMenu`), déconnexion | Changement mot de passe, changement d'agence courante | Mauvais mot de passe, compte désactivé (`RG-05` + révocation session), accès direct URL interdite redirigé/403, menus masqués selon `ROLE_*` |
| `02-company-branding.spec.ts` | Modification nom, couleurs, police, arrondis, upload logo (`/administration/entreprise`) + vérification CSS `--ely-*` | Restauration valeurs par défaut | Upload logo > 2 Mo ou SVG malveillant rejeté, alerte contraste WCAG < 4.5:1, non-admin bloqué |
| `03-organization-staff.spec.ts` | Création agence, localité, utilisateur, dossier personnel (`/equipe/personnel`), contrat | Avenant de contrat, affectation multi-agences, désactivation utilisateur | Chevauchement de dates de contrat refusé, alerte contrat J-30/J0 (via horloge `e2e-system`), doublon username |
| `04-client-lifecycle-2027.spec.ts` | Création client 2027 (règles Togo, pièce d'identité, photo), fiche 360°, compte client | Renouvellement client `DORMANT → ACTIVE` (`/client/renew/:id`), prévisualisation & archivage par agence (`/client/archive`), export CSV | Téléphone invalide / mineur rejeté, client `DORMANT`/`ARCHIVED` bloqué à la création de vente/tontine, archivage bloqué si opération en cours (`RG-33`), filtre « Actifs » par défaut |
| `05-parameters-recruitment.spec.ts` | Consultation/modification paramètre général, création candidature/recrutement | Activation/désactivation flag (`RESTRICT_UNIT_PRICE_VISIBILITY`, `TONTINE_ORDER_AUTO_VALIDATION`) vérifiée sur l'écran cible | Valeur invalide, permissions secrétariat vs admin |

### Couche 1 — Stock Magasin & Stock Commercial (`frontend/e2e/system/layer-1-stock/`)
| Spec | Nominal | Alternatif | Cas limites & Permissions |
|---|---|---|---|
| `01-catalog-supply-reception.spec.ts` | Création type d'article, article, fournisseur, BC fournisseur (export PDF), réception magasin FIFO, vérification colonnes En stock / Réservé / Disponible | Réception partielle, refus réception, tolérance de prix | Quantité ≤ 0, prix négatif, prix unitaire masqué pour profil non autorisé |
| `02-commercial-stock-flow.spec.ts` | Demande de sortie commercial → Validation (réservation active) → Préparation (`PREPARED`) → Remise magasin (`hand-over`) → Onglet Couches FIFO | Livraison partielle créant reliquat enfant (`parent_request_id`), transfert `CREDIT ↔ TONTINE`, retour contrôlé (`INSPECTED`) + quarantaine | Sortie > stock disponible refusée, remise > quantité préparée refusée, régularisation antidatée interdite si solde historique < 0 |
| `03-transfers-inventory-close.spec.ts` | Transfert inter-agences (`STOREKEEPER_MANAGER`) + réception conforme, campagne d'inventaire (`StockCount`) + comptage + clôture de période + exports PDF/Excel | Transfert reçu avec écart (`RECEIVED_WITH_DISCREPANCY`) + litige, ajustement motivé | Mouvement bloqué sur article gelé (`frozen_by_count_id`), mouvement bloqué sur période close, décision d'écart obligatoire avant validation |

### Couche 2 — Opérations Commerciales, Tontine & Finance (`frontend/e2e/system/layer-2-operations/`)
| Spec | Nominal | Alternatif | Cas limites & Permissions |
|---|---|---|---|
| `01-sale-credit-recovery.spec.ts` | Nouvelle vente crédit (`/sales/new`), recouvrement (mise sur fiche + batch `/recoveries`), clôture journée ventes (`/sales/day-close`) | Commande `READY`, transfert portefeuille client (unitaire + bulk), annulation vente + retour stock, dette commerciale | Client `DORMANT` refusé, stock commercial insuffisant refusé, mise < reste÷30 rejetée, mise > reste plafonnée, plafond commercial atteint |
| `02-sale-cash-register.spec.ts` | Vente au comptant (`CASHIER`), remise magasin (`/sales/deliveries`), onglet Caisse ventes comptant | Remise par ligne (`ROLE_CASH_SALE_DISCOUNT`), paiement Flooz / Mixx by Yas, échange d'article | Remise sans permission refusée, annulation/clôture sur journée fermée refusée |
| `03-tontine-sessions-packs.spec.ts` | Création session annuelle, création & publication pack (`/tontine/packs`), adhésion client sur pack, collecte 2 dates (`cotisationDate`/`receivedOn`), livraison, reçu PDF `ELY-XXXX-XXXX`, clôture session | Session `EXTRA`, formule libre, solde sans livraison (`SETTLED_NO_DELIVERY`), réouverture/prolongation motivée, annulation COM → ADM | 2ᵉ session annuelle même agence/année refusée, quota pack atteint (fermeture auto), collecte sur session close refusée, prorata FCFA exact à 0 franc, masquage coût/marge (`RG-48`) |
| `04-finance-cashdesk-fiscal.spec.ts` | Ouverture journée comptable, versement + billetage, dépense, rapport journalier, clôture journée & mois | Annulation versement dans délai J+3 / J+7, réouverture journée/mois, écart reporté soldé par versement | Avoir < 0 bloqué, plafond espèces guichet dépassé, clôture mois sans solde bancaire refusée, écriture sur exercice fiscal clos bloquée (`FiscalYearGuard`) sur caisse/ventes/tontine/stock |

### Couche 3 — Aval, Mobile Terrain & Espace Client
| App & Spec | Nominal | Alternatif | Cas limites & Permissions |
|---|---|---|---|
| **Admin** `layer-3-downstream/01-carnet-rm.spec.ts` | Plan de tournée RM, contrôle carnet crédit & tontine, clôture contrôle | Déclaration écart carnet → décision gestionnaire, pack RM | Contrôle hors périmètre/agence refusé, doubles contrôles |
| **Admin** `layer-3-downstream/02-payroll.spec.ts` | Barème commissions + simulateur (`/equipe/remuneration/scales`), calcul gains journaliers, run de paie (`/equipe/payroll`) + double contrôle `CH-22` + validation, self-service `/my-remuneration` | Avance salaire, prêt, retenue dette `SALARY_DEDUCTION`, solde de tout compte (checklist 6 points) | Avance > 50 % bloquée, même validateur en double contrôle bloqué, self-service bloqué sur autre agent (`RG-28`) |
| **Mobile** `mobile/e2e/system/01-commercial-offline-sync.spec.ts` | Login commercial → init SQLite v49 (filtré `commercialUsername`) → passage hors ligne → vente crédit + recouvrement + collecte tontine 2 dates → retour en ligne → synchro → vérification côté serveur | Renouvellement client `DORMANT` hors ligne prioritaire en tête de `syncAll`, consultation stock dispo magasin vs stock terrain, reçu PDF | Rejet serveur 4xx (vente **Refusée** + rollback, `tontine_sync_rejection`), client `ARCHIVED` exclu, isolation stricte `commercialUsername` |
| **Mobile** `mobile/e2e/system/02-rm-offline-controls.spec.ts` | Login `RECOVERY_MANAGER` (`rm-tabs`) → chargement plan & portefeuille → contrôles carnet + clôtures hors ligne → synchro | Déclaration écart hors ligne + reprise | Commercial ne peut pas accéder à `rm-tabs` (`RmProfilGuard`) |
| **Espace Client** `customer-space/e2e/system/01-onboarding-orders-pay.spec.ts` | Inscription + validation OTP réel (via `/api/e2e-control/last-otp`) + PIN, dashboard (mobile + desktop), catalogue → panier → commande → paiement Mobile Money (webhook PayGate simulé) → suivi achat | Branding entreprise dynamique, déconnexion & reconnexion PIN | Client `DORMANT`/`ARCHIVED` voit bandeau 2027 et peut consulter mais est bloqué sur `CartPage` et `TontineJoinPage`, numéro Togo invalide |
| **Espace Client** `customer-space/e2e/system/02-tontine-packs-client.spec.ts` | Consultation sessions & packs publiés, adhésion pack ou formule libre, suivi cotisations | Consultation notifications client | Adhésion sur pack épuisé ou session close refusée |

### Couche 4 — Pilotage, Rapports, BI, IA & Chaîne Continue (`frontend/e2e/system/layer-4-analytics/`)
| Spec | Nominal | Alternatif | Cas limites & Permissions |
|---|---|---|---|
| `01-reporting-pdf-excel.spec.ts` | Génération & téléchargement réel PDF (fiche vente, reçu tontine `ELY-XXXX-XXXX`, rapport inventaire, caisse) & Excel, écran Ancien portefeuille | Filtres par agence/période/commercial | PDF non vide et valide (`%PDF-`), pagination `n/N`, accès refusé sans permission |
| `02-bi-insights.spec.ts` | Tableaux de bord BI, rentabilité agents (`/bi/insights`), indicateurs `year-end-readiness` | Filtrage multi-agences vs mono-agence | Cloisonnement agence respecté, confidentialité paie respectée, pas de double comptage |
| `03-elykia-ia.spec.ts` | Chat guide (RAG), question chiffrée Text-to-SQL (streaming SSE + tableau résultat), historique groupé + recherche, onglet Fournisseurs LLM | Changement fournisseur actif, filtrage RAG par profil | Requête malveillante (`DROP`/`DELETE`/fuite autre agence) bloquée par sandbox SQL, accès sans `ROLE_AI_CHAT` bloqué |
| `04-golden-chain-full-ui.spec.ts` | **100 % clics UI sans seeder** : Client → Réception Stock → Sortie Commercial → Vente Crédit → Recouvrement → Versement Caisse → Rapport PDF | — | Prouve la continuité complète inter-modules de bout en bout |

---

## 4. Pipeline GitHub Actions Dédié (`qa-full-system.yml`)

Les workflows existants (`ci-detect.yml`, `ci-backend.yml`, `ci-frontend.yml`, `ci-mobile.yml`, `ci-customer-space.yml`, `cd-*.yml`, `e2e.yml`) restent **strictement inchangés et rapides**.

Le nouveau workflow **`.github/workflows/qa-full-system.yml`** orchestre les vagues en parallèle :

```mermaid
flowchart LR
    T["Déclencheur\nworkflow_dispatch\nou release"] --> B["Job 0 : build-stack\nBackend JAR + Builds statiques\nFrontend / Mobile / Customer-Space"]
    B --> L0["Wave 1 : e2e-layer-0-foundation\n(Admin Web + Flyway validate)"]
    L0 --> L1["Wave 2 : e2e-layer-1-stock\n(Admin Web)"]
    L1 --> L2S["Wave 3 : e2e-layer-2-sale"]
    L1 --> L2T["Wave 3 : e2e-layer-2-tontine"]
    L1 --> L2F["Wave 3 : e2e-layer-2-finance"]
    L2S & L2T & L2F --> L3A["Wave 4 : e2e-layer-3-carnet-payroll"]
    L2S & L2T & L2F --> L3M["Wave 4 : e2e-layer-3-mobile"]
    L2S & L2T & L2F --> L3C["Wave 4 : e2e-layer-3-customer-space"]
    L3A & L3M & L3C --> L4["Wave 5 : e2e-layer-4-analytics-golden"]
    L3A & L3M & L3C --> SEC["Wave 5 : backend-security-concurrency-it"]
    L4 & SEC --> GATE["Job Final : qa-release-gate\nRapport consolidé HTML + Traces + Go/No-Go"]
```

- **Chaque job de vague** démarre un environnement éphémère propre (`postgres:15-alpine` + `minio` + le JAR backend compilé en Job 0 avec `--spring.profiles.active=e2e-system` + le build statique de l'app concernée).
- **Entrées manuelles (`workflow_dispatch`)** :
  - `target_layer` : `all` (défaut) | `layer-0` | `layer-1` | `layer-2` | `layer-3` | `layer-4`
  - `app_scope` : `all` (défaut) | `frontend` | `mobile` | `customer-space`
  - `fail_fast` : `true` (défaut) | `false`
- **Durée totale estimée** : **~20 à 25 minutes** en vagues parallèles pour l'intégralité du système (Web Admin + Mobile + Espace Client + sécurité/concurrence), avec **0 seconde ajoutée** aux CI/CD quotidiens.

---

## 5. Découpage en Lots Incrémentaux

| Lot | Contenu livré | Valeur immédiate |
|---|---|---|
| **Lot 0 — Socle E2E & Pipeline** | Profil backend `e2e-system` (Flyway `validate`, `MutableTestClock`, stubs OTP/PayGate/LLM, `/api/e2e-control/**` dont `audit/snapshot`), `ScenarioSeeder` partagé, moteur **`InvariantAsserter`** (snapshots Avant/Après + `assertUnchanged`), `auth.setup.ts`, configs Playwright `system` (`frontend`, `mobile`, `customer-space`), workflow `.github/workflows/qa-full-system.yml` exécutable | Pipeline complet et moteur d'assertions ACID opérationnels dès le jour 1 |
| **Lot 1 — Couche 0 (Socle)** | 5 specs Playwright Admin Web (Auth/RBAC, Branding, Org/RH, Clients 2027, Paramètres/Recrutement) + Page Objects de base | Pré-conditions de base 100 % vérifiées en UI |
| **Lot 2 — Couche 1 (Stock)** | 3 specs Playwright Admin Web (Catalogue/BC/Réception FIFO, Stock commercial continu/Retours, Transferts/Inventaire/Clôture) + `StockSeeder` | Pré-conditions Stock 100 % vérifiées en UI |
| **Lot 3 — Couche 2 (Ventes, Tontine, Finance)** | 4 specs Playwright Admin Web (Ventes crédit/recouvrement, Ventes comptant/caisse, Tontine sessions/packs, Finance/exercice fiscal) | Cœur métier commercial & financier couvert en UI |
| **Lot 4 — Couche 3 (Carnet, Paie, Mobile, Espace Client)** | 2 specs Admin Web (Carnet/RM, Paie) + 2 specs Mobile offline/SQLite contre vrai backend + 2 specs Espace Client sans mock | 3 applications clientes couvertes contre le vrai backend |
| **Lot 5 — Couche 4 (Rapports/BI/IA), Chaîne Continue & Sécurité** | 4 specs Admin Web (PDF/Excel, BI, IA, `golden-chain-full-ui.spec.ts`) + suite courte concurrence/sécurité API + mise à jour `docs/README_E2E_TEST.md`, `docs/CHANGELOG.md`, `memory-bank/` | Couverture 99 % Go/No-Go complète prête pour release |

---

## 6. Points de Validation avant de lancer le Lot 0

> [!IMPORTANT]
> Confirmez-vous cette architecture **100 % E2E Playwright-first** (Web Admin + Mobile + Espace Client contre vrai Backend + Postgres + MinIO) ainsi que les 3 paramètres ci-dessous ?

1. **Déclencheurs de `qa-full-system.yml`** : `workflow_dispatch` (manuel) + `release` (`published`/`prereleased`) + `push` sur `release/**` (et optionnellement un `schedule` hebdomadaire le dimanche 02h00 GMT ?).
2. **Stubs externes en profil `e2e-system`** : valider l'ajout d'un profil Spring `e2e-system` (jamais actif en `prod`) exposant des stubs déterministes pour OTP Notification Hub, PayGate, LLM et horloge métier afin que les tests E2E UI tournent à 100 % sans flakiness externe.
3. **Démarrage par le Lot 0** : valider le lancement immédiat du **Lot 0** (socle `e2e-system` + `ScenarioSeeder` + squelette `qa-full-system.yml`), puis exécution incrémentale **Lot 1 → Lot 5**.
