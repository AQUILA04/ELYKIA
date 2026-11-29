# Report des évolutions de `main` dans `migration-develop`

> Statut : **validé** — 2026-11-29
> Base : `origin/migration-develop` · Source : `origin/main` · Point de divergence : `588e3a6e` (PR #266, 2026-11-21)

## 1. Constat

| | `main` depuis la divergence | `migration-develop` depuis la divergence |
|---|---|---|
| Commits | 89 (dont **50 hors merges**, aucun déjà reporté) | 54 |
| Backend Java | 68 fichiers, **tous sous `core/`**, supprimé côté migration (Vague 7) | 1 917 fichiers (20 modules Modulith) |
| Frontend | 65 fichiers, dont 51 n'existent plus (passage à `features/`, standalone, tokens) | 1 326 fichiers |
| Mobile | 147 fichiers, dont 40 n'existent plus (Ionic 9 / Angular 21 standalone, Mobile 3.0) | 229 fichiers |
| Flyway | `V046` → `V051` | `V046` → `V054` (+ `V055` dans la PR 307) |

Une fusion Git brute (`git merge-tree`) produit **~100 conflits**, dont 25 « file location », 14 « modify/delete » et 2 « directory rename split » sur le backend. **Un `git merge` direct n'est donc pas exploitable** : il faut porter chaque évolution à la main, dans les nouveaux modules, comme cela a déjà été fait pour les PR #113 et #184 (commit `7b8e81b9`).

### Risque bloquant : collision des numéros Flyway

Les deux branches ont utilisé **les mêmes numéros `V046` à `V051` pour des scripts différents** :

| Version | `main` (en production) | `migration-develop` |
|---|---|---|
| V046 | `operation_and_accounting_dates` | `company_profile_branding` |
| V047 | `tontine_allocation_migration_failure_report` | `commercial_stock_continuous_model` |
| V048 | `view_tontine_society_share_permission` | `backfill_commercial_stock_from_legacy` |
| V049 | `tontine_allocation_migration_failure` | `cash_sales_register_and_cashier_role` |
| V050 | `tontine_society_share_adjustment` | `standardize_commercial_username` |
| V051 | `tontine_session_society_share_mode` | `commercial_portfolio_multi_assignment_and_relay` |
| V052–V055 | — | multi-sessions, multi-agences, stock magasin, tokens |

La base de production a (ou aura) appliqué les scripts de `main`. Déployer `migration-develop` tel quel ferait échouer la validation Flyway (somme de contrôle différente, `out-of-order: false`), et **l'application ne démarrerait pas**.

### Inventaire par module cible (backend)

| Module cible | Évolutions de `main` à porter | Fichiers |
|---|---|---|
| `tontine` | Part société V3 (une mise par mois entamé puis par bloc de 31 j), réajustement de la part société (fiche membre, commande, chef de recouvrement, paramétrable par session), collectes de livraison exemptées, run de recalcul créé avant l'async + reprise, rapport d'échec de migration d'allocation, date prévue de livraison, filtre « Livrés », commande/livraison fiables | 34 modifiés + 15 nouveaux |
| `carnet` | Date d'opération / date comptable, acceptation bornée au contrôle, correction d'une mise d'un mois déjà cotisé, couverture des carnets de toute l'équipe | 7 modifiés + `OperationDates` |
| `sale` / `reporting` | Board de pilotage du recouvrement terrain (`RecoveryBoard*`, `RecoveryReportAccess`), rapport de recouvrement du gestionnaire, pas d'alerte d'objectif sans portefeuille | 8 modifiés + 4 nouveaux |
| `shared.security` + `bootstrap` | Nouvelles permissions (`VIEW_TONTINE_SOCIETY_SHARE`, réajustement) et leur initialisation | 1 + init |
| `inventory` | Retour tontine → réintégration du stock magasin (`414a836f`) : **déjà livré côté migration (Phase 0, `2.11.3`)**, à vérifier seulement | 1 |

## 2. Décisions à valider

1. **Numérotation Flyway** *(validé)* : on garde à l'identique les scripts `V046`–`V051` de `main` (même nom, même contenu, donc même somme de contrôle que la production). **La plage `V052`–`V061` est réservée à `main`** pour les correctifs et petites évolutions livrés en production d'ici la mise en production de la migration (janvier 2027). Les scripts de `migration-develop` sont **renumérotés à partir de `V062`** :

   | Avant | Après |
   |---|---|
   | `V046__company_profile_branding` | `V062` |
   | `V047__commercial_stock_continuous_model` | `V063` |
   | `V048__backfill_commercial_stock_from_legacy` | `V064` |
   | `V049__cash_sales_register_and_cashier_role` | `V065` |
   | `V050__standardize_commercial_username` | `V066` |
   | `V051__commercial_portfolio_multi_assignment_and_relay` | `V067` |
   | `V052__tontine_multiple_sessions` | `V068` |
   | `V053__multi_agency_management` | `V069` |
   | `V054__warehouse_stock_multi_agency_and_lot_traceability` | `V070` |
   | `V055__company_profile_design_tokens` (PR 307) | `V071` |

   Les bases de test ou de recette qui ont déjà appliqué la numérotation de la migration devront être **réinitialisées** (ou recevoir un `flyway repair` + script de réalignement de `flyway_schema_history`). Tout nouveau script côté migration prend le numéro libre suivant à partir de `V072` ; tout nouveau script côté `main` prend le suivant dans `V052`–`V061`, puis est reporté tel quel dans la migration.
2. **Branche de travail** : `migration/backport-main` créée depuis `origin/migration-develop`, PR vers `migration-develop`, indépendante de la PR 307 (qui sera rebasée et renumérotée ensuite).
3. **Point de coupure** : tous les commits de `main` jusqu'à `2bb36917` (2026-11-28). Le périmètre exact des fonctionnalités et correctifs est vérifié contre le CHANGELOG de `main` et les plans associés (`.cursor/plans/`, `.kiro/specs/` sur `main`). À la fin, un commit de fusion `git merge -s ours origin/main` enregistre `main` comme intégré, pour que les prochains reports ne portent que sur les nouveaux commits.

## 3. Plan par lots

| Lot | Contenu | Sortie attendue |
|---|---|---|
| **0. Inventaire** | Tableau des 50 commits → module cible → statut (à porter / déjà présent / sans objet), dans ce fichier | Tableau complet, validé |
| **1. Flyway** | Renumérotation des scripts de migration, ajout des `V046`–`V051` de `main`, vérification que les scripts restent idempotents dans le nouvel ordre ; test d'upgrade sur un **schéma au niveau de la production** (dump `main` → migration) en Testcontainers ; garde-fou CI qui refuse un numéro Flyway déjà pris sur `main` | Démarrage OK sur base vierge **et** sur base « production » |
| **2. Backend `tontine`** | Part société V3 + réajustement + mode par session (en cohérence avec les sessions multiples V052) + run de recalcul + rapport d'échec ; tests portés depuis `main` | Tests `tontine` verts, `ModularityTests` 20 modules |
| **3. Backend `carnet`, `sale`, `reporting`** | Dates d'opération/comptable, carnet écart, board de recouvrement terrain (placement à arbitrer entre `carnet` et `reporting` selon les dépendances Modulith), permissions | Tests verts, aucune dépendance de module interdite |
| **4. Frontend** | Pages et modales de `main` réécrites dans `features/` (standalone, lazy-loading, tokens `--ely-*`) : admin du recalcul, modale de réajustement, fiche membre (photo, « Livrés »), filtre date prévue, rapports v2 (recouvrement, remise, cockpit, board), paramètres, préremplissage des prix gros | Vitest + build verts, garde-fou tokens vert |
| **5. Mobile** | Évolutions `2.49.2` → `2.49.x` de `main` (synchro RM automatique, session durable, instantanés et restauration, journal, recherche Retards RM, reçus lisibles + `SHOW_RECEIPT_UNIT_PRICE`, sélecteur de date prévue, modales part société et confirmation de commande) portées en Ionic 9 standalone ; local-first SQLite préservé | Vitest mobile vert, build Android en CI |
| **6. Documentation** | Guide utilisateur (10 pages modifiées sur `main`) + index RAG, CHANGELOG, memory-bank, versions | Docs à jour |
| **7. Validation & clôture** | Suite backend complète, Testcontainers, frontend et mobile, upgrade Flyway depuis la production ; commit `merge -s ours origin/main` | PR prête à relire |

## 4. Règles

- Un commit par lot (ou par fonctionnalité dans les lots 2 et 5), message qui cite les commits `main` d'origine.
- Aucune logique réécrite « au mieux » : comportement identique à `main`, seule la structure change.
- Interface : jamais « domaine », vocabulaire « module » / « fonctionnalités », charte marine `#0a2472`.
- Pas de push sur une PR déjà fusionnée.

## 5. Lot 0 — Inventaire des 50 commits de `main` (`588e3a6e..2bb36917`, hors merges)

Statuts : **à porter** (évolution reportée dans la migration), **déjà présent** (équivalent déjà livré côté migration), **sans objet** (rien à porter : artefact, numéro de version, doublon).

| # | Commit | Sujet | Cible migration | Statut | Lot |
|---|---|---|---|---|---|
| 1 | `ead28e50` | Liste des commerciaux au-dessus des cartes v2, bilan tontine sans parenthèse | frontend `report`, `stock` | à porter | 4 |
| 2 | `d59d11c1` | Remise au gestionnaire dans le rapport v2 | frontend `report` | à porter | 4 |
| 3 | `5500a330` | Recouvrement terrain dans le rapport v2 | frontend `report` | à porter | 4 |
| 4 | `ea34687b` | Rapport de recouvrement terrain pour le gestionnaire | `carnet` (`RecoveryManagerController`, `RecoveryReportAccess`), repositories `sale`/`tontine` | à porter | 3 |
| 5 | `7eeaa431` | Board de pilotage du recouvrement terrain (backend) | `carnet` (`RecoveryBoard*`) | à porter | 3 |
| 6 | `8d30f739` | Pas d'alerte d'objectif sans portefeuille de retards | `carnet` | à porter | 3 |
| 7 | `d07afe01` | Board de pilotage du recouvrement terrain (frontend) | frontend `report`, `credit` | à porter | 4 |
| 8 | `d5aa2a2f` | Couverture des carnets de toute l'équipe | repositories `sale`, `tontine` | à porter | 3 |
| 9 | `b41528ad` | Commande et livraison fiables sur le terrain | `tontine`, frontend `tontine`, mobile tontine | à porter | 2, 4, 5 |
| 10 | `430fc632` | Fiche membre en lecture seule, page « Modifier la commande » | mobile tontine | à porter | 5 |
| 11 | `f575eefc` | SonarCloud commande tontine | mobile | à porter | 5 |
| 12 | `e564e659` | Cache Gradle et miroir Maven Central (builds Android) | `.github/` | à porter | 6 |
| 13 | `a1d94261` | Purge des membres tontine obsolètes à la synchro | mobile sync | à porter | 5 |
| 14 | `4876c999` | Logs attendus dans la purge (Sonar) | mobile sync | à porter | 5 |
| 15 | `ea042304` | Version mobile 2.49.1 | — | sans objet (versions propres à la migration) | — |
| 16 | `414a836f` | Retour tontine → réintégration du stock magasin | `tontine`/`inventory` | déjà présent (Phase 0, `2.11.3`), équivalence à vérifier | 2 |
| 17 | `da2a2a58` | Ne plus perdre les saisies RM non synchronisées | mobile RM | à porter | 5 |
| 18 | `3cf040e4` | Tontine : solde disponible, fiche membre, complément livraison, stock magasin | mobile tontine | à porter | 5 |
| 19 | `e076c5e9` | Alerte montant insuffisant (Sonar) | mobile | à porter | 5 |
| 20 | `c5b0cea0` | Session durable RM (refresh token silencieux) | mobile + `application-*.yml` | à porter | 5 |
| 21 | `2eb7afe9` | Synchro automatique des saisies RM | mobile RM | sans objet (doublon de `bf8dc318`) | — |
| 22 | `2bfd13ac` | Contrôles en attente visibles après reconnexion | mobile RM | sans objet (doublon de `e19fa0b4`) | — |
| 23 | `bf8dc318` | Synchro automatique des saisies RM | mobile RM | à porter | 5 |
| 24 | `e19fa0b4` | Contrôles en attente visibles après reconnexion | mobile RM | à porter | 5 |
| 25 | `c468c955` | Restauration sûre et saisies RM retrouvées | mobile RM | à porter | 5 |
| 26 | `d05deb71` | Instantané des saisies RM | mobile RM | à porter | 5 |
| 27 | `f6a10bb0` | Journal : rotation, utilisateur, export | mobile + `.kiro/specs/retour-tontine-stock*` | à porter | 5 |
| 28 | `07d8bd56` | Recherche sur l'onglet Retards RM | mobile RM | à porter | 5 |
| 29 | `2c861541` | Pack sélectionné dans le panier de livraison tontine | mobile tontine | à porter | 5 |
| 30 | `1550d011` | Changelog mobile 2.49.11 | — | sans objet (versions) | — |
| 31 | `a630b8bd` | Pré-remplir les prix gros à l'édition d'article | frontend `article` | à porter | 4 |
| 32 | `4aa6f417` | Sélecteur de date prévue (mobile), filtre par date prévue (web) | `tontine`, frontend, mobile | à porter | 2, 4, 5 |
| 33 | `88dcd20a` | Tests alignés date prévue / confirmation | tests `tontine`, e2e mobile | à porter | 2, 5 |
| 34 | `5cbdce2d` | Retrait d'artefacts Playwright | — | sans objet | — |
| 35 | `ebf6ee13` | Photo client dans la liste des membres, filtre « Livrés » | `tontine`, mobile | à porter | 2, 5 |
| 36 | `87cde994` | E2E membre livré via « Livrés » | e2e mobile | à porter | 5 |
| 37 | `dc19ef0b` | Date d'opération/comptable, acceptation bornée au contrôle (`V046`) | `shared`, `sale`, `tontine`, `carnet`, mobile sync | à porter | 1, 3, 5 |
| 38 | `3e472347` | Champs communs des mises envoyées | mobile sync | à porter | 5 |
| 39 | `5b52da3b` | Part société V3 (`V047`, `V048`) | `tontine`, `shared.security`, paramètres, frontend, mobile | à porter | 1, 2, 4, 5 |
| 40 | `cba33b38` | Run de recalcul avant l'async + page admin (`V049`) | `tontine`, frontend | à porter | 1, 2, 4 |
| 41 | `df2a4d00` | Page admin recalcul aux standards UI, échec tracé | `tontine`, frontend | à porter | 2, 4 |
| 42 | `d304949d` | Collectes de livraison exemptées de la part société | `tontine`, frontend, mobile | à porter | 2, 4, 5 |
| 43 | `6742caef` | Promesses de confirmation (Sonar) | frontend | à porter | 4 |
| 44 | `060d1814` | KPI de la page recalcul sur le dernier run | frontend | à porter | 4 |
| 45 | `7a3d002f` | Collectes de livraison à part dans la synthèse mensuelle | frontend `tontine` | à porter | 4 |
| 46 | `5b6e2a60` | Correction de la mise d'un mois déjà cotisé au contrôle | `carnet`, `tontine`, frontend, mobile RM | à porter | 2, 4, 5 |
| 47 | `25038fac` | Reçus lisibles, `SHOW_RECEIPT_UNIT_PRICE` | mobile + `application.yml` | à porter | 5 |
| 48 | `f0fefb60` | Réajustement de la part société (`V050`) | `tontine`, `carnet`, `shared.security`, frontend, mobile | à porter | 1, 2, 4, 5 |
| 49 | `add37f6e` | Colonnes de part société dans le schéma web mobile | mobile | à porter | 5 |
| 50 | `2bb36917` | Réajustement paramétrable par session (`V051`) | `tontine`, `carnet`, frontend, mobile | à porter | 1, 2, 4, 5 |

Plans et spécifications de `main` repris tels quels : `.cursor/plans/rapport_v2_correctifs_remise_recouvrement.plan.md`, `recouvrement_board_pilotage.plan.md`, `tontine_fiabilite_terrain.plan.md`, `ci_gradle_cache_miroir.plan.md`, `fix_article_wholesale_prefills_533e6d3a.plan.md`, `.kiro/specs/retour-tontine-stock*/`.

### Lot 1 — Flyway (fait)

- `V046`–`V051` de `main` repris à l'identique ; scripts de la migration renumérotés `V062`–`V071` (y compris le `V055` de la PR 307, fusionnée avant ce report).
- Dans les scripts renumérotés, seules les mentions de version en commentaire ou en message changent ; les marqueurs écrits en base (`'V048'`, `'migration-v048'`, `'migration-v051'`) restent inchangés.
- `FlywayProductionUpgradeIntegrationTest` (Testcontainers) : base vierge → `V071` ; base au niveau de `main` (`V051` + données) → `V071` ; sommes de contrôle de `V046`–`V051` figées.
- Garde-fou CI : `.github/scripts/check-flyway-versions.py` et workflow `flyway-guard.yml`.
