# Changelog

All notable changes to this project will be documented in this file.

The format is based on [Keep a Changelog](https://keepachangelog.com/en/1.1.0/),
and this project adheres to [Semantic Versioning](https://semver.org/spec/v2.0.0.html).

Sections are grouped **by component** (Frontend, Mobile, Backend, Customer-space, Docs & Infra).
Within each component, versions are ordered **descending** (most recent at the top).
Version numbers align with `package.json` (frontend apps) or `backend/pom.xml` (API).

## Backend

### [2.67.0] - 2027-01-02

#### Ajouté
- **Encaissements —** liste des ventes à encaisser d'un commercial et droit « saisie au nom d'un commercial ».

### [2.66.6] - 2027-01-02

#### Corrigé
- **Commandes —** la liste envoyait la photo de chaque client (10 Mo pour 20 commandes) et mettait plus de 10 secondes à s’afficher.
- **Fiche membre tontine —** nouveau point `GET /api/v2/tontine/members/{id}`.

### [2.66.5] - 2027-01-02

#### Ajouté
- **Session tontine annuelle —** créée automatiquement pour chaque agence, au démarrage du serveur et chaque nuit.

### [2.66.4] - 2027-01-02

#### Corrigé
- **Ajustements de stock —** la liste échouait (erreur 500) sur PostgreSQL quand aucune période n'était choisie.

### [2.66.3] - 2027-01-02

#### Corrigé
- **Paramètres —** un administrateur détenant le droit `ROLE_CLIENT` ne pouvait plus les consulter et l'écran le déconnectait. Le compte client se reconnaît désormais à son profil.
- **Refus d'accès —** un « non autorisé » sur une action (403) était transformé en session expirée (401).

### [2.66.2] - 2027-01-02

#### Corrigé
- **Connexion d'un profil complet —** après connexion, chaque écran était rejeté (erreur 400) : le jeton dépassait la taille d'en-tête acceptée par le serveur. Le jeton est raccourci et la limite relevée à 32 Ko.

### [Customer-space 0.29.1] - 2027-01-01

#### Corrigé
- **Jauge tontine —** elle restait à « 0/11 » en V3 : elle compte les paliers de 31 jours, et le total suit au-delà des mois de la session (« 12/12 »).

### [Mobile 3.21.4] - 2027-01-01

#### Modifié
- **Tontine —** seules les sessions de l'année en cours sont chargées et affichées. Les éditions précédentes feront l'objet d'un historique.

### [2.66.1] - 2027-01-01

#### Modifié
- **Paliers tontine V3 —** chaque tranche de 31 jours cotisés compte pour un mois, sans plafond.
- **Synchronisation mobile —** la tontine envoyée au téléphone se limite aux sessions de l'année en cours.

#### Corrigé
- **Mise à niveau de la production —** `V068` échouait sur une adhésion tontine en double et vide : elle la désactive.
- **V3 non rétroactive —** plus aucun recalcul au démarrage. Les sessions antérieures à 2027 gardent leur règle (paramètre `TONTINE_SOCIETY_SHARE_VERSION`) ; V3 s'applique dès 2027. La bascule automatique et `V138` sont supprimées.

### [2.66.0] - 2027-01-01

#### Ajouté
- **Espace client —** lecture par le client de ses commandes (`GET /api/customer/orders` et `/orders/{id}`), sans coût d'achat.

### [2.65.1] - 2027-01-01

#### Corrigé
- **Espace client —** un refus (commande au-delà du plafond, par exemple) partait avec le code HTTP 200 : l'application affichait « Commande soumise ! » et vidait le panier alors que rien n'était enregistré. Le code HTTP est maintenant celui de l'erreur.
- **Espace client —** l'échéancier d'un crédit annonçait une mise de trop.

### [2.65.0] - 2026-12-31

#### Ajouté
- Journal d’activité de l’application mobile terrain (`mobile_activity_log`, migration Flyway `V180`) : ingestion par lots idempotents (`POST /api/v2/mobile/activity-logs`, résolution anti-usurpation `username`/`actorProfil`/`agencyId` depuis le JWT, rejet `401` anti-perte si jeton invalide/expiré ou événement métier non authentifié, limitation de débit `429` sur les événements anonymes pré-authentification par IP, assainissement et bornage JSONB à 25 clés), journalisation serveur sur les lots Sync v2 (`SYNC_PUSH_SERVER_PROCESSED`, `SYNC_PUSH_FAILED`, `SYNC_MEDIA_UPLOADED`), purge automatique à 180 jours (`@SchedulerLock`), et API d’audit admin (`GET /api/v1/mobile-activity-logs`, `/summary`, `/sessions/{sessionId}` via JPA `Specification`) protégée par `ROLE_AUDIT` avec cloisonnement multi-agence.
- Raccourci **Audit mobile terrain** (`/audit/mobile`) ajouté au tableau de bord du module Administration (`AdminModuleDashboardController`), déclaration de `mobile_activity_log` dans le catalogue Elykia IA (`schema-catalog.json`) et régénération de l’index RAG du guide utilisateur.

#### Corrigé
- Audit mobile : un échec d’écriture du journal ne fait plus échouer une synchronisation réussie ; la limite anonyme ne se contourne plus par `X-Forwarded-For` (adresse `X-Real-IP` et plafond global `anonymous-global-rate-limit-per-minute`, 600 par défaut).

### [2.64.0] - 2026-12-31

#### Mise en production
- Reprise du correctif de production `V063` (session tontine 2026 rouverte pour les livraisons du 31 décembre) ; le stock commercial continu passe de `V063` à `V063_1`. Bases de test déjà migrées : voir `docs/deployment-guide.md`.
- Le contrôle `flyway-guard` vérifie aussi les sous-versions (`V063_1`).

#### Mise à jour des téléphones en production
- Toute ligne créée par le serveur reçoit un identifiant de synchro recalculable par le téléphone (migration V179).
- Une fiche client restée en attente sur la version précédente est reçue sans position GPS ni confirmation du téléphone, à compléter ensuite.
- Un client créé sur le mobile a de nouveau son commercial tontine.
- Le compte d'un client créé sur le mobile est actif : la vente peut suivre.

#### Ajouté
- **Packs tontine —** postes à plusieurs articles au même prix tontine : catalogue, offre d'édition figée, choix par membre et par demande, commande de clôture, besoins et livraison sur l'article choisi (migration V177, packs existants repris avec leur article comme défaut).

#### Corrigé
- **Packs tontine —** les besoins en articles comptent tous les packs suivis, plus seulement le premier.
- **Notifications tontine —** une offre et une demande d'adhésion de même numéro ne se heurtent plus : la demande du client n'échoue plus en erreur.

### [2.63.0] - 2026-12-31

#### Ajouté
- **Paie —** barèmes par défaut des contrats commercial et chef de recouvrement, actifs s'il n'existe pas déjà de barème global pour le poste (migration V176).
- **Paie —** commissions sur la part du commercial quand le chef encaisse, sur la tontine payée en ligne et sur les carnets vendus.
- **Paie —** un barème peut fixer des jours tolérés après l'échéance : au-delà, le commercial ne touche rien et le chef passe au taux « crédit échu ».

#### Corrigé
- **Paie —** le simulateur ne compte plus un forfait quand le volume saisi est nul.

### [2.62.2] - 2026-12-31

#### Corrigé
- Ventes : les droits (remise à la caisse, annulation, promesse de paiement, clôture de journée) n'étaient jamais créés ; sur une base neuve, personne ne pouvait clôturer une journée de vente. Ils sont créés puis accordés au démarrage.
- Inventaire : un comptage ne peut plus être démarré, saisi, approuvé ou annulé depuis une autre agence de travail que la sienne, ce qui relevait et ajustait le stock de la mauvaise agence.

### [2.62.1] - 2026-12-31

#### Corrigé
- Espace client : les articles de remplacement étaient en erreur dès qu'il existait plusieurs agences ; le stock lu est celui de l'agence du client.
- Espace client : la réponse des articles de remplacement ne contient plus le prix d'achat.

### [2.62.0] - 2026-12-30

#### Ajouté
- La synchronisation mobile accepte une vente rattachée à une commande (`orderUid`), avec les règles du bouton « Vendre » du web.

### [2.61.0] - 2026-12-30

#### Ajouté
- Le pack suivi figure dans les réponses membre, les listes, les commandes, les remises et le pilotage des livraisons.
- Les demandes à valider portent le nom du membre, des packs et des articles.
- Le reçu de commande indique les espèces rendues quand la règle V2-K5 les autorise.

### [2.60.0] - 2026-12-30

#### Ajouté
- Instantané quotidien des besoins en articles des packs (5 h).
- Le reçu de commande cite le pack, son prix et l’économie.

#### Corrigé
- Annuler le versement d’une montée de pack rend au membre son ancien pack ; la demande attend de nouveau le versement.

### [2.59.0] - 2026-12-30

#### Ajouté
- Notifications des packs et de la prise en charge (inscription à prendre en charge, automatique, refusée, en retard, après clôture ; offre publiée ; quota à 90 % et 100 % ; demande d’adhésion avec pack ; changement et substitution à valider ; synthèse du lundi). Flyway `V175`.
- Rapports `inscriptions au contrôle` et `vie d’un pack` (`/api/v2/tontine/packs/reports/control`, `/{id}/life`), sans coût ni marge.
- Rappel de cotisation dans l’espace client, désactivé tant que `TONTINE_CONTRIBUTION_REMINDER_DAYS` est vide. Aucune part société dans le message.
- Droit `ROLE_TONTINE_MEMBERSHIP_VALIDATE` : un commercial ne valide les demandes d’adhésion que s’il est habilité, pour ses clients. Créé sans attribution.

#### Modifié
- Le chef de recouvrement ne peut plus valider une demande d’adhésion.

### [2.58.5] - 2026-12-30

#### Corrigé
- Un écart entre le montant reçu et le montant attendu d'un bordereau de remise exige une note avant toute écriture de caisse.
- Les totaux, le rapport PDF et le tableau de bord du recouvrement restent dans l'agence de travail. Une pièce sans agence n'est plus lisible dès qu'une agence est choisie.
- La clôture d'un crédit d'une autre agence est refusée, sans encaissement.

### [2.58.4] - 2026-12-30

#### Ajouté
- Pack hors ligne du chef de recouvrement : édition tontine en cours, collecte clôturée ou non, droit d’entrée.

#### Corrigé
- Une inscription du chef renvoyée après une réponse perdue retrouve le membre au lieu d’être refusée.

### [2.58.3] - 2026-12-30

#### Corrigé
- La validation caisse d'un bordereau de remise du chef de recouvrement entre l'argent au guichet et solde le « à verser » de chaque commercial concerné.
- Un montant déclaré ou reçu nul ou négatif est refusé. L'annulation d'un encaissement encore dans un bordereau soumis recalcule le montant attendu.
- L'extourne du rapport journalier reprend la date de l'encaissement d'origine. Une opération sans écriture de crédit ne peut pas être annulée.
- La vérification d'un reçu, le PDF et les lectures d'opération restent dans l'agence et le périmètre de l'utilisateur. Un code inconnu ou hors périmètre répond que la pièce ne provient pas d'Elykia.
- Les retards, le pré-recouvrement, les visites et les dossiers sont filtrés par agence. La secrétaire peut lire et valider les remises.
- La synchro mobile accepte le bordereau de remise et l'inscription tontine du chef, et conserve le code d'authenticité envoyé par le téléphone.
- Un versement créé par la validation d'une remise RM ne s'annule plus depuis la caisse commerciale : l'argent est déjà entré au guichet avec le bordereau.
- Les visites, promesses, dossiers et inscriptions tontine sans agence ne traversent plus le filtre d'agence.

### [2.58.2] - 2026-12-30

#### Corrigé
- **`RecoveryCaseStatusRepository`** : hérite désormais de `JpaRepository<RecoveryCaseStatus, Long>` au lieu de `GenericRepository` (dont la requête dérivée `findByIdAndState` exigeait un champ `id`, absent sur `RecoveryCaseStatus` dont la clé primaire est `creditId`), corrigeant le démarrage du contexte Spring dans les tests d'intégration CI.

### [2.58.1] - 2026-12-30

#### Corrigé
- **Flyway `V172`–`V174` (validés sur PostgreSQL 16 via `FlywayProductionUpgradeIntegrationTest`)** : alignement des colonnes d'audit de `V173` et `V174` sur `BaseEntity` (`date_reg`, `reg_user_id`, `date_mod`, `mod_user_id`, `visibility`) et correction du backfill `agency_id` de `V172` sur `public.uacc` (`accuser` / `current_agency_id`).
- **Sécurité `@PreAuthorize` des contrôleurs recouvrement** : bascule de `hasAnyRole('GESTIONNAIRE', ...)` vers `@recoveryReportAccess` (`canWork`, `canSupervise`, `canValidateCash`, `canReadCash`) sur `RecoveryCaseController`, `RecoveryRemittanceController`, `RecoveryAnalyticsController` et `CarnetEcartController` + `RecoveryReportAccessTest`.
- **Extourne comptable réelle sur annulation RM** : `RecoveryManagerRemittanceService.approveCancellation` invoque désormais `CreditRecoveryUseCase.cancelRecovery(creditTimelineId)` pour rouvrir le crédit et extourner les reliquats.
- **Pré-recouvrement paginé** : `RecoveryAnalyticsService.getPreDelinquency` parcourt toutes les pages de crédits `INPROGRESS` au lieu d'être plafonné aux 1000 premiers.

### [2.58.0] - 2026-12-30

#### Ajouté
- **Gestion complète du Chef de recouvrement (Lots 0 à 6, Flyway `V172`–`V174`) :**
  - **CRM Recouvrement (`/api/v2/recovery/{visits,promises,cases}`)** : journal des visites/contacts terrain (`recovery_field_visit`), promesses de paiement PTP (`recovery_payment_promise`) avec rapprochement automatique à l'encaissement et job ShedLock `RecoveryPromiseMonitorJob` marquant `BROKEN` les promesses échues, stades de dossier et escalade contentieuse (`recovery_case_status`).
  - **Trésorerie RM & Reçus authentifiés (`/api/v2/recovery/remittances/**`, `/cancel-requests/**`)** : bordereaux de remise d'espèces RM vers caisse agence (1A), validation/rejet caisse avec écart, génération de reçus clients et bordereaux PDF authentifiés `ELY-XXXX-XXXX`, vérification publique `/api/v2/recovery/receipts/verify/{code}`, et demandes d'annulation encadrées avec extourne.
  - **Analytique avancée (`/api/v2/recovery/analytics/{aging,pre-delinquency,risk-matrix,tours/history}`)** : balance âgée en 5 tranches, pré-recouvrement préventif avant échéance (2A), matrice de risque commercial/localité et historique des tournées.
  - **Sync Engine v2** : prise en charge des mutations `RM_FIELD_VISIT` et `RM_PAYMENT_PROMISE` dans `RmMobileSyncPushHandler` + restitution de `receiptNumber`/`authenticityCode` sur `RM_CLOSE_CREDIT`.
  - **Catalogue IA & Permissions** : ajout des 5 tables recouvrement dans `schema-catalog.json`, index RAG régénéré (`461` chunks), permissions `ROLE_AI_CHAT` et `ROLE_TONTINE_RM_ENROL` ajoutées au profil `RECOVERY_MANAGER`.

#### Corrigé
- **`/api/v1/carnet-ecarts` (correctif 403)** : le profil `RECOVERY_MANAGER` peut consulter en lecture ses propres constats d'écart (en attente, acceptés, rejetés avec motif) et escalader un écart rejeté au gestionnaire (`POST /api/v1/carnet-ecarts/{decisionId}/escalate`).
- **Multi-agence (`V172`)** : ajout de `agency_id` sur `recovery_manager_operation` et `recovery_field_day_plan` ; exclusion des opérations annulées des agrégations.

### [2.57.91] - 2026-12-30

#### Corrigé
- Commande de pack saisie à la main : le total, le reste à payer et le reliquat suivent le prix du pack porté par les lignes, et non la grille de prix (saisie, seconde commande fusionnée, modification). Les unités au-delà du pack restent au prix de la grille.

### [2.57.90] - 2026-12-30

#### Ajouté
- **V2-K6 —** l'aperçu de remise (`/members/{id}/handover-preview`) porte sur tous les packs du membre et propose l'équilibrage pack par pack : solde propre, apport des autres packs, manque restant.

### [2.57.89] - 2026-12-30

#### Ajouté
- **V2-K5 —** surplus d'un pack remis en **espèces** à partir d'une mise de 200 FCFA par jour, avec une sortie du coffre tracée et unique ; la remise est annulée si la sortie échoue. Sous 200 : compte client ou articles en plus dans la limite de l'écart. Les lignes d'un membre en pack se limitent aux articles du pack.

### [2.57.88] - 2026-12-30

#### Ajouté
- **V2-K4 —** à la clôture de la collecte, une commande « en attente » est créée pour chaque membre en pack, avec les lignes de tous ses packs au prix du pack. Les inscriptions en attente de prise en charge sont exclues ; la commande suit à la prise en charge.

### [2.57.86] - 2026-12-30

#### Ajouté
- Dérogations de barème : liste par contrat (`GET /api/v2/payroll/scales/overrides`) et arrêt (`POST …/{id}/stop`).

#### Corrigé
- Une dérogation exige un contrat accessible, un seul des deux montants dans ses bornes, des dates cohérentes et un motif.

### [2.57.85] - 2026-12-30

#### Corrigé
- Avenants : au moins un changement exigé, dates cohérentes, pas d'approbation avant la date d'effet ni sur un contrat qui n'est plus actif, rejet motivé ; demande possible sur un contrat « bientôt échu ».

### [2.57.83] - 2026-12-30

#### Ajouté
- **V2-R1 —** inscription par le chef de recouvrement, pendant la collecte et après sa clôture (contrôle de carnet obligatoire), prise en charge par le commercial, réattribution ou annulation par le gestionnaire, réglage « Acceptation directe » (Flyway `V171`). Commande, remise et solde sans livraison sont bloqués tant que l'inscription attend.

### [2.57.82] - 2026-12-30

#### Corrigé
- Une vente refusée par la synchronisation v2 du mobile (`POST /api/v2/mobile/sync/push`) entre dans l'historique « À traiter > Échecs ». Seuls les anciens points d'entrée l'alimentaient.

### [2.57.79] - 2026-12-30

#### Ajouté
- Contestations de gain : la file du gestionnaire et « Mes contestations » renvoient le collaborateur, la journée, le gain et l'ajustement accordé.

#### Corrigé
- La file des contestations est limitée à l'agence de travail ; personne ne décide sa propre contestation ; un rejet exige un motif ; un renvoi de la même demande rend la contestation déjà ouverte.

### [2.57.78] - 2026-12-30

#### Corrigé
- **V2-K8 —** le client ne voit que le **solde net** : reçu de collecte, relevé, export détail membre, API espace client et jauge du pack. Le total cotisé n'y figure plus. Le reçu de commande retrouve sa ligne « Solde net cotisé », avec le reste à payer ou le reliquat.

### [2.57.76] - 2026-12-30

#### Ajouté
- **V2-K3 —** une montée de pack attend le versement de la période écoulée (écart de mise × jours) avant de prendre effet (`POST /api/v2/tontine/packs/changes/{id}/regularize`, Flyway `V162`).

#### Corrigé
- Un changement de pack réaligne désormais la mise du membre à partir du mois en cours ; les collectes passées ne changent pas.

### [2.57.75] - 2026-12-30

#### Ajouté
- **V2-K2 (serveur) —** plusieurs packs par membre (Flyway `V161`) : mise cumulée imposée, pack ajouté en cours d'édition, affectation des cotisations aux packs ; un versement non multiple exige de désigner les packs couverts.

#### Modifié
- La mise d'un membre en pack ne se ressaisit plus : elle est la somme des mises de ses packs.

### [2.57.72] - 2026-12-30

#### Modifié
- **V2-K8 —** le reçu de collecte et le relevé client ne montrent plus la part société. Les vues et exports internes la gardent.
- **V2-K8 —** aucun document ni champ remis au client ne porte la part société ni le solde net, qui la donnerait par différence : reçu de collecte, reçu de commande, export détail membre, API espace client. Le pourcentage de pack montré au client est calculé sur le total cotisé et reste sous 100 tant que le pack n'est pas couvert.

### [2.57.32] - 2026-12-29

#### Modifié
- **V2-K1 —** mise minimale de 100 FCFA par jour pour toute adhésion, libre ou pack, contrôlée à l'inscription, à la modification et à la demande client (Flyway `V152` : le minimum des packs passe de 200 à 100).

#### Corrigé
- Un membre à versement hebdomadaire ou mensuel n'est plus refusé d'un pack parce que sa mise par jour était divisée par 7 ou 30.

### [2.57.31] - 2026-12-29

#### Ajouté
- **V2-C3 —** base du Module 10 (Flyway `V151`) : répartition du prix d'un pack selon l'opération, offres crédit et comptant en brouillon non publiables, filtre d'opération du bilan packs. Aucun écran, aucune vente.

### [2.57.30] - 2026-12-29

#### Ajouté
- **V2-C2 —** offres d'édition créées depuis le catalogue commun (`/api/v2/tontine/packs/offers`), aperçu avec mise proposée, fenêtre d'adhésion (Flyway `V150`) et reprise d'édition en brouillon.

#### Modifié
- **Mise proposée —** `ceil(prix / 300)` arrondi à la centaine supérieure ; la publication refuse une mise sous cette valeur.
- **Publication —** une offre publiée garde la version de catalogue de son brouillon ; une saisie libre ne peut plus réécrire un pack de catalogue actif.
- **Archivage —** une offre archivée ne réserve plus son code ni son pack dans l'édition.

#### Déprécié
- `createPack`, `updatePack` et `duplicatePack` (composition libre), à retirer après la mise en production.

## Frontend

### [3.45.0] - 2027-01-02

#### Modifié
- **Saisir des encaissements —** remplace la TFJ : montant libre, résultat ligne par ligne, plus de « mise normale / spéciale » ni de billetage sur cet écran.

### [3.44.3] - 2027-01-02

#### Corrigé
- **Listes de Ventes —** le total et la pagination restaient à zéro (commandes, recouvrements, articles vendus, transferts, annulations).
- **Demandes de sortie —** « Aucun stock » s’affichait avant la validation et sur les demandes closes.
- **Fiche membre tontine —** vide pour un membre ancien ; l’état s’affichait en code technique.
- **Saisie de collecte —** le membre se choisit par son nom ou son téléphone, plus par son identifiant.

### [3.44.2] - 2027-01-02

#### Modifié
- **Rapports mensuels —** activés pour les profils autorisés (droit `ROLE_REPORT`), sans drapeau à distance.

### [3.44.1] - 2027-01-02

#### Modifié
- **Navigation par modules —** menus clairs avec accents bleus, comme sur la maquette : la couleur de menu de la société ne s'applique plus qu'à l'ancien menu latéral.

### [3.44.0] - 2026-12-31

#### Ajouté
- Nouvel écran **Audit mobile terrain** (`/audit/mobile`, module `Administration > Accès & Audit`, permission `ROLE_AUDIT`) : consultation paginée des actions des commerciaux et chefs de recouvrement, bandeau KPI (événements, agents actifs, actions hors ligne, erreurs/sync, sessions), presets rapides, filtres avancés (profil, catégorie, type d’événement précis, type d’entité métier, mode offline, identifiant de session), tiroir détail + timeline chronologique de session terrain (avec raccourci *Filtrer par cette session*) et export CSV.
- Spec E2E Full-System `frontend/e2e/system/layer-4-analytics/05-mobile-activity-audit.spec.ts`, page du guide utilisateur `admin/mobile_activity_audit.md` (indexée dans `admin/index.md`) et reconstruction du guide statique `frontend/src/user-guide/`.

#### Corrigé
- Audit mobile : **Actualiser** et **Filtrer** font avancer la période jusqu’à maintenant.

### [3.43.0] - 2026-12-31

#### Ajouté
- **Packs —** édition des postes et variantes au catalogue, avertissement sur les écarts de prix, bouton **Personnaliser** à l'inscription, sur la fiche du membre et sur les demandes.

### [3.42.0] - 2026-12-31

#### Ajouté
- **Barèmes —** saisie des taux « tontine en ligne » et « part sur encaissement du chef », du montant par carnet et des jours tolérés.

### [3.41.1] - 2026-12-30

#### Corrigé
- Le sélecteur « Agence de travail » revenait sur son libellé après le rechargement, alors que l'agence choisie restait active.

### [3.41.0] - 2026-12-30

#### Ajouté
- Manque prévu à l'inscription en pack, fiche pack imprimable, pack dans les listes de la tontine.

#### Corrigé
- Les compteurs de l'écran **Commandes tontine** affichaient `undefined`.

### [3.40.0] - 2026-12-30

#### Ajouté
- Onglet **Packs** sur la fiche membre : changement de pack, encaissement d’une montée, aperçu de remise, demande de substitution.
- Écran **Validations packs** (changements et substitutions).
- Export Excel (CSV) et PDF (impression) du bilan des packs.

### [3.39.0] - 2026-12-30

#### Ajouté
- Écran **Tontine > Inscriptions au contrôle** : suivi des prises en charge, packs par membre, vie d’un pack, export Excel (CSV) et PDF (impression).

### [3.38.3] - 2026-12-30

#### Corrigé
- Sur **Caisse & Remises RM**, **Valider** exige une note lorsque le montant reçu diffère du montant attendu.

### [3.38.2] - 2026-12-30

#### Corrigé
- La secrétaire et la caisse ouvrent **Caisse & Remises RM** depuis **Ventes & Recouvrement** ou **Finance & Caisse**. Un compte caisse qui arrive sur le hub recouvrement est renvoyé vers les remises.
- Sur cet écran, seuls la caisse et le gestionnaire voient **Valider** / **Rejeter** ; seul le gestionnaire arbitre une demande d'annulation. Le mouvement de trésorerie de la remise s'affiche **Remise chef de recouvrement**.

### [3.38.1] - 2026-12-30

#### Ajouté
- **Fiche crédit (`credit-details`)** : section « Suivi recouvrement (visites, promesses & contentieux) » affichant le stade du dossier, les promesses, le journal des visites et un accès direct à l'enregistrement de relance.
- **Caisse & Remises RM (`/recovery/remittances`)** : actions complètes de validation/rejet caisse sur les bordereaux soumis, demande d'annulation sur les encaissements non remis, et tableau d'arbitrage gestionnaire des demandes d'annulation ; lien direct ajouté dans le module **Finance & Caisse** (`Remises Chefs de recouvrement`).
- **Écarts de carnet (`/carnet-ecarts`)** : file `Escaladés`, masquage des boutons Accepter/Rejeter pour le profil `RECOVERY_MANAGER`, affichage du motif de rejet et action `Escalader`.
- **Dossiers & Cockpit** : arbitrage gestionnaire (`Décider`) dans `/recovery/cases`, actions rapides `Relancer / Promesse` (pré-recouvrement) et `Planifier tournée / zone` (matrice de risque) avec pré-remplissage des paramètres de requête.

#### Corrigé
- **Compilation & URLs API** : correction de l'import `AlertService` (`@shared/service/alert.service`) sur les 5 pages recouvrement et ajout du préfixe `/api` dans `RecoveryHubApiService`.

### [3.38.0] - 2026-12-30

#### Ajouté
- **Hub Recouvrement terrain (`/recovery`, feature standalone `features/recovery/`, 0 hex / 0 font-family) :**
  - **Cockpit Recouvrement (`/recovery`)** : balance âgée 5 tranches, pré-recouvrement préventif avant échéance (2A), matrice de risque par commercial et par localité.
  - **Tournées & Plans du jour (`/recovery/tours`)** : préparation et clôture web du plan du jour (synchronisé avec le mobile) + historique d'exécution.
  - **Promesses & Relances (`/recovery/promises`)** : consignation des visites/contacts et agenda des promesses de paiement (PTP).
  - **Dossiers & Contentieux (`/recovery/cases`)** : classement et escalades contentieuses.
  - **Caisse & Remises RM (`/recovery/remittances`)** : solde encaissé en main, soumission de bordereau 1A, téléchargement des reçus clients et bordereaux PDF `ELY-XXXX-XXXX`.
  - Section **Recouvrement terrain** intégrée au module `sale` (`Ventes & Recouvrement`, décision 3A) + spec E2E Full-System `03-recovery-hub-complete.spec.ts`.

### [3.37.81] - 2026-12-30

#### Modifié
- **V2-K5 —** les écrans de remise disent quand le surplus sort en espèces ; la fiche membre affiche le montant remis.

### [3.37.80] - 2026-12-30

#### Ajouté
- **Barèmes de commissions** : dérogations par personne.

### [3.37.79] - 2026-12-30

#### Ajouté
- **Contrats** : avenants (liste, demande, approbation et rejet).

### [3.37.78] - 2026-12-30

#### Ajouté
- **V2-R1 —** écran **Tontines > Prises en charge** ; « Nouvelle adhésion » accepte une session clôturée avec le carnet, pour le chef de recouvrement et le gestionnaire.

### [3.37.75] - 2026-12-30

#### Ajouté
- **Ma rémunération** : gains du mois, bouton **Contester** et suivi des contestations.
- Écran **Organisation & Équipe > Contestations de gains** pour accepter ou rejeter.

### [3.37.74] - 2026-12-30

#### Ajouté
- **V2-K2 —** choix d'un ou plusieurs packs à l'inscription, mise imposée, et désignation des packs couverts à la saisie d'une collecte.

### [3.37.31] - 2026-12-29

#### Modifié
- Inscription et modification d'un membre tontine : la saisie est nommée « Mise par jour » et refuse moins de 100 FCFA.

### [3.37.30] - 2026-12-29

#### Modifié
- **V2-C2 —** Tontine > Packs de l'édition : ajout depuis le catalogue, modification du brouillon, dates d'adhésion, filtre par édition et reprise d'édition. La saisie libre de composition et la duplication ne sont plus proposées.

## Mobile

### [3.21.6] - 2027-01-02

#### Modifié
- **Synchronisation —** plus de mention « mise normale / spéciale ».

### [3.21.3] - 2027-01-01

#### Corrigé
- Mise à jour d’un téléphone en production (v46) : `PRAGMA foreign_keys = OFF` était posé dans une transaction, donc sans effet. La conversion des identifiants échouait sur `FOREIGN KEY constraint failed` dès qu’une ligne en référençait une autre. Il est désormais posé et rétabli hors transaction (migrations v29 et v53).

### [3.21.2] - 2027-01-01

#### Corrigé
- Restauration d’une sauvegarde : elle n’était protégée par aucune transaction (`isTransactionActive()` rend `{ result }`, toujours « vrai », donc `BEGIN` était sauté). Chaque instruction était validée seule et les clés étrangères restaient actives : la restauration s’arrêtait sur un parent encore référencé et un échec laissait la base à moitié effacée. Tout tient désormais dans une seule transaction (contrôle et saisies RM non envoyées compris) ; les autres écritures attendent la fin.
- Lecture d’une sauvegarde : une valeur contenant `/*`, une barre oblique inverse ou un retour à la ligne suivi de `--` ne fait plus disparaître de lignes.
- Écrans **Plus** et connexion : une restauration annulée n’est plus annoncée comme réussie.

#### Supprimé
- `OrderRepository.saveOrderItems`, sans appelant.

### [3.21.1] - 2027-01-01

#### Corrigé
- **Tontine, plusieurs sessions —** la session choisie reste courante (elle revenait à l'annuelle dès qu'une fiche était ouverte, et l'inscription suivante partait dans la mauvaise session).
- **Tontine, plusieurs sessions —** chaque session n'apparaît plus qu'une fois dans la liste ; l'une des deux copies n'avait aucun membre.
- Le solde d'un membre se calcule avec les dates de sa session ; le rapport du jour reprend les inscriptions de toutes les sessions.
- Le statut d'un membre s'affiche « En cours » au lieu de « SESSION_INPROGRESS ».
- **Ma rémunération —** les gains, bulletins et barèmes ne s'enregistraient jamais sur le téléphone (erreur de transaction à chaque synchronisation).

### [3.21.0] - 2026-12-31

#### Ajouté
- Journalisation d’activité mobile terrain hors ligne et en ligne (`core/telemetry/`, migration SQLite `v75` `mobile_activity_queue` scopée par `username` avec opérations sérialisées, plafond 2 000 FIFO) pour les commerciaux et chefs de recouvrement : authentification, navigation (`SCREEN_VIEW`), mutations Sync v2, pont RM (`RmSyncV2BridgeService`, `RmEnrolmentService`, `RmHubApiService`), ventes en attente, impression/PDF de reçus, demandes/retours stock, contestations/avances paie, consentement journalier, bootstrap/sync, nettoyage local, sauvegarde/restauration et erreurs HTTP/Angular. Envoi par lots idempotents dès le retour du réseau avec rafraîchissement silencieux unique sur `401` et backoff exponentiel (sans jamais déconnecter l’utilisateur).
- Spec E2E Full-System `mobile/e2e/system/08-mobile-activity-audit.spec.ts` (incluant la vérification du rejet `401` anti-perte sur événement métier non authentifié).

#### Corrigé
- Audit mobile : la déconnexion n’attend plus l’envoi du journal au-delà de 3 s ; un événement refusé ne bloque plus la file ; le ping de santé n’est plus journalisé, les erreurs HTTP identiques sont regroupées et la file pleine sacrifie d’abord la navigation et les erreurs.

### [3.20.1] - 2026-12-31

- Liste des membres tontine : chacun affiche sa vraie fréquence (tous étaient marqués « Hebdomadaire »).
- Stock : les identifiants internes des articles ne sont plus affichés.

- Reçu de commande : le total à payer, écrit en bleu foncé sur fond bleu foncé, est de nouveau lisible.
- Reçu de tontine : la fréquence s'affiche en français.
- Tontine : le téléphone affiche la session annuelle même quand une session supplémentaire existe.
- Tontine : l'inscription est refusée sur place quand la session est terminée, au lieu d'être rejetée à la synchronisation.

- Un trop-perçu encaissé hors ligne n'est plus compté deux fois en reliquat.
- Un encaissement supprimé avant envoi ne part plus au serveur.
- Vente : la demande de mot de passe du jour n'est plus recouverte par le voile de chargement.
- Les listes en ligne ne rechargent plus à l'ancienne manière, qui cassait la synchro des ventes et des encaissements.
- Les écritures dans la base locale passent l'une après l'autre.

- Mise à jour depuis la production : les commandes, comptes, localités et photos saisis hors ligne sont désormais envoyés, et un encaissement garde sa date.

#### Corrigé
- Mise à jour d'un téléphone en production : les quantités en magasin des articles, le motif de refus d'une vente et l'agence de l'utilisateur manquaient dans la base ; la synchronisation échouait (SQLite v74).
- Une ligne de stock commercial supprimée sur le serveur restait sur le téléphone.
- La suppression d'un paramètre ou d'un article faisait échouer la synchronisation.

### [3.20.0] - 2026-12-31

#### Ajouté
- **Packs tontine —** bouton **Personnaliser** à l'inscription et sur la fiche membre, hors ligne compris ; articles rappelés dans **Mes packs** (SQLite v73).

#### Corrigé
- **Packs tontine —** les tables locales des packs acceptent les identifiants de la synchronisation ; le catalogue des packs est rechargé après la mise à jour.

### [3.19.2] - 2026-12-31

#### Corrigé
- Synchronisation : l'arrivée d'un reliquat client depuis le serveur faisait échouer l'enregistrement local (« erreurs » à l'écran alors que le serveur avait accepté l'encaissement).
- Nouveau client : la photo de la pièce est jointe à l'envoi de la fiche ; sans elle, le serveur refusait la création.
- Photos clients : la synchronisation les lit là où l'application les enregistre ; sur téléphone, elles n'étaient pas envoyées.

### [3.19.1] - 2026-12-31

#### Corrigé
- Chef de recouvrement : la synchronisation pouvait échouer avec une erreur « UNIQUE » quand l'envoi manuel croisait l'envoi automatique. Chaque file est réécrite en une seule transaction et les écritures se font l'une après l'autre (report du correctif de production).

### [3.19.0] - 2026-12-30

#### Ajouté
- Bouton **Vendre** sur une commande acceptée ou prête, en ligne et hors ligne, avec le stock du commercial.

#### Corrigé
- Les ventes, commandes et encaissements saisis recevaient un identifiant `local-…` ou `REC-…` que le serveur refusait : tout le lot d'envoi échouait. Les saisies déjà en file sont réparées à la mise à jour.

### [3.18.0] - 2026-12-30

#### Ajouté
- Reçu d'adhésion (pack, mise, économie, droit d'entrée) et manque prévu à l'inscription.
- À la remise d'un pack : espèces à rendre ou montant porté au compte client.
- Économie et espèces sur les reçus de commande et de remise.

#### Corrigé
- **Mes packs** calcule le solde prévisionnel comme le serveur (part société déduite).

### [3.17.0] - 2026-12-30

#### Ajouté
- **Mes packs** (Tontine > Options) : membres en retard d’abord, hors ligne.
- Le pack figure sur la fiche membre et sur les reçus de commande et de livraison.

### [3.16.5] - 2026-12-30

#### Corrigé
- **Espace RM Complet > Tontine —** le formulaire qui n’envoyait ni droit d’entrée ni carnet est remplacé par l’inscription depuis **Clients** ; la liste affiche le statut et le motif de refus.

#### Ajouté
- **V2-R1 —** le chef de recouvrement inscrit un client à la tontine depuis **Clients**, y compris hors ligne ; le commercial prend en charge ou refuse depuis **Tontine > Prises en charge**.

- SQLite `v71` : tables locales des visites, promesses, bordereaux de remise et inscriptions tontine du chef, filtrées par l'utilisateur connecté.

#### Corrigé
- Le bordereau de remise et l'inscription tontine s'enregistrent hors ligne puis partent à la synchronisation.
- Après un encaissement, le reçu PDF est enregistré sur le téléphone avec le code d'authenticité créé à la saisie. Ce code est conservé par le serveur s'il est encore libre.
- L'identifiant local d'une visite ne repose plus sur l'horloge seule. La date de visite est le jour civil du téléphone.

### [3.16.3] - 2026-12-30

#### Corrigé
- **Durcissement production-ready `RmHubPage` & `RmHubCacheService`** :
  - Annulation des requêtes HTTP en vol + garde anti race condition (`loadSeq`) lors de changements rapides d'onglet ou de file d'écarts, et nettoyage propre dans `ngOnDestroy`.
  - Distinction entre vrai mode hors ligne (`status === 0` / `!navigator.onLine`) et erreur serveur/autorisation (`401`/`403`/`500` affichée dans un bandeau d'erreur dédié au lieu d'un faux bandeau hors ligne).
  - Réinitialisation de `lastSyncAt` à chaque changement d'onglet/file, réactivité aux navigations répétées (`route.queryParamMap` + `ionViewWillEnter`), rechargement après restauration backup (`watchRestore`), et verrous anti double-clic (`savingVisit`, `submittingRemittance`, `submittingEnrolment`).
  - Refus de lecture/écriture SQLite sans utilisateur connecté (pas de clé `anonymous`), résilience `try/catch` SQLite, et réconciliation `markLocalVisitsSynced` ; ajout de `rm-hub.page.spec.ts` et extension de `rm-hub-cache.service.spec.ts`.

### [3.16.2] - 2026-12-30

#### Ajouté
- **Miroirs SQLite local-first scopés par utilisateur (`RmHubCacheService`)** : les onglets **Visite/PTP**, **Caisse**, **Écarts** et **Tontine** de `RmHubPage` chargent immédiatement depuis SQLite (`rm_scope` isolé par `username` connecté), rafraîchissent en SWR lorsque le réseau est disponible, basculent sur le miroir local avec bandeau hors ligne et horodatage de dernière synchro si le réseau est absent, et journalisent localement les visites saisies hors ligne.

### [3.16.1] - 2026-12-30

#### Ajouté
- **Espace RM Complet (`/rm-tabs/hub`)** : promesses en cours avec pré-remplissage, liste des encaissements non remis avec reçu PDF (`ELY-XXXX-XXXX`) et demande d'annulation, filtre de file (`Attente`/`Rejetés`/`Escaladés`/`Acceptés`) + bouton `Escalader` sur les écarts rejetés, et formulaire de création d'inscription tontine RM.
- **Onglet Retards (`rm-dashboard`)** : bouton rapide `Visite / PTP` sur chaque carte de crédit en retard ouvrant `/rm-tabs/hub` pré-rempli.
- **Sync Engine v2** : ajout de `RM_FIELD_VISIT` et `RM_PAYMENT_PROMISE` dans `SyncEntityType`, `MUTATION_PRIORITIES` et `RM_SYNC_ENTITY_LABELS`.

#### Corrigé
- **Compilation & URLs API** : remplacement d'`IonicModule` par les imports standalone Ionic 8 dans `RmHubPage` et ajout du préfixe `/api` dans `RmHubApiService`.

### [3.16.0] - 2026-12-30

#### Ajouté
- **Espace RM Complet (`/rm-tabs/hub`, accessible depuis Plus) :**
  - Saisie hors ligne des visites terrain & promesses de paiement (`RM_FIELD_VISIT` / `RM_PAYMENT_PROMISE` via `RmSyncV2BridgeService` et `sync_outbox`).
  - Onglet **Caisse** (solde encaissé en main ventilé par commercial et soumission de bordereau de remise RM).
  - Onglet **Écarts** (suivi des constats d'écart du RM avec statut et motif de rejet).
  - Onglet **Tontine** (suivi des inscriptions tontine RM `V2-R1` et statut de prise en charge).
  - Tests unitaires `rm-hub-api.service.spec.ts` et spec E2E Full-System `07-rm-complete-hub.spec.ts`.

### [3.15.77] - 2026-12-30

#### Ajouté
- **Ma rémunération** : contester un gain, même hors ligne ; la demande part à la synchronisation (SQLite v70).

### [3.15.76] - 2026-12-30

#### Corrigé
- **G14 —** une vente modifiée ou supprimée au moment où la synchronisation démarre ne part plus dans son ancienne version : la modification passe avant l'envoi, ou elle est refusée (« en cours d'envoi »).

### [3.15.75] - 2026-12-30

#### Corrigé
- **V2-K8 —** les reçus remis au client (collecte, commande, bon de remise) montrent le **solde net**, plus le total cotisé.

### [3.15.73] - 2026-12-30

#### Ajouté
- **V2-K2 —** packs à l'inscription et à la collecte, hors ligne : mise imposée, versement non multiple refusé avant enregistrement.

### [3.15.71] - 2026-12-30

#### Modifié
- Le reçu de collecte hors ligne ne mentionne plus la part société.
- Le reçu de collecte imprime le **total cotisé** au lieu du solde disponible ; le reçu de commande ne montre plus le solde net.

### [3.15.30] - 2026-12-29

#### Modifié
- Adhésion tontine : « Mise par jour », 100 FCFA au minimum ; une ancienne mise inchangée reste acceptée.

## Espace client

### [0.29.0] - 2027-01-01

#### Ajouté
- **Mes commandes** et **suivi d'une commande** : état, étapes datées et articles, de l'envoi à la livraison.

### [0.28.1] - 2027-01-01

#### Corrigé
- Compte en attente de validation : la tontine et le catalogue disent pourquoi, au lieu de « Vérifiez votre connexion » ou d'une liste vide.
- Le justificatif envoyé avec un paiement n'est plus redemandé en suppression après la déclaration.
- La page « Adhésions » ouverte alors que la fonction est fermée ramène au tableau de bord.

### [0.28.0] - 2026-12-31

#### Ajouté
- **Tontine —** choix des articles d'un pack à l'inscription et dans le détail de la tontine, jusqu'à la commande.

### [0.27.8] - 2026-12-30

#### Corrigé
- **V2-K8 —** les écrans montrent le **solde net** à la place du total cotisé.

### [0.27.6] - 2026-12-30

#### Modifié
- **V2-K8 —** le solde disponible n'est plus affiché : seul le total cotisé l'est.

## Docs & Infra — 2027-01-01

### Modifié
- **Déploiement de recette (`deploy-migration-v4-test`)** : le web d'administration n'est plus pris sur `main`. Il est construit depuis `migration-v4`, et le même passage déploie aussi l'espace client web et construit les deux APK de test.

### Corrigé
- **Démarrage sur TEST et production** : sans clé de signature OAuth2 dans le `.env`, le nouveau serveur refusait de démarrer. `pre-deploy.sh` la génère désormais. La recette utilise les scripts `deploy/` de la branche.

## Docs & Infra — 2026-12-30

### Corrigé
- **CI —** `qa-full-system.yml` était rejeté par GitHub (contexte `env` utilisé dans les conditions de job) : la suite Full System ne démarrait jamais et chaque push affichait un échec. Ses déclencheurs sont inchangés.

## Docs & Infra — 2026-12-29

### Modifié
- **Website —** le site vitrine lit le nom, le slogan, le logo et les couleurs de la charte entreprise. Si la lecture échoue, l’erreur est visible dans la console et le nom déjà présent sur la page reste affiché.

## Docs & Infra — 2026-12-28

### Ajouté
- **Docs —** plan V2 personnel et packs (`.cursor/plans/plan_v2_personnel_packs.plan.md`) : complément du plan d'implémentation 2027 après la revue métier du 28 décembre 2026, écart entre le cahier packs tontine v1.0 et le cahier packs v3.0, inscription avec pack sur le web et le mobile dans le même lot, et remise sans espèces pour un pack à mise de 100 FCFA/jour. Aucun code applicatif.
- **Docs —** plan des écarts d'audit (`.cursor/plans/plan_audit_gaps_migration_develop.plan.md`) : lots G1 à G15 pour les 66 écarts relevés sur `migration-develop`, renvoi aux lots V2 déjà prévus, et décision à prendre sur le report des correctifs de `main`. Aucun code applicatif.

### Modifié
- **Docs —** plan des écarts d'audit : décisions D1 à D4 prises. Les correctifs de `main` sont réécrits pour `migration-develop` (G1 scindé en G1a et G1b). Un client rejeté ne crée plus de commande tant que le secrétariat n'a pas revu le dossier. Les gains sont figés à la clôture de journée. L'espace client passe par la file d'adhésion. Le droit d'entrée tontine devient configurable par session et par source (lot G16). Aucun code applicatif.
- **Docs —** plan des écarts d'audit : le propriétaire confirme que le « montant de l'adhésion » est le droit d'entrée tontine de G16, distinct de la mise. Aucun code applicatif.
- **Docs —** plan des écarts d'audit : G16 précise que le métier peut rendre l'adhésion gratuite pour une session. L'inscription passe alors sans paiement d'adhésion, sans contrôle bloquant et sans écriture de caisse. Aucun code applicatif.
- **Docs —** plan V2 personnel et packs : points rouverts tranchés. Écart d'un pack sous 200, mises 101–199, seuil 200 multi-packs, insuffisance multi-packs, part société invisible au client (lot V2-K8), `CH-03` A et formule de mise. Le plan d'audit renvoie à ces décisions. Aucun code applicatif.
- **Docs —** plan V2 personnel et packs : la mise proposée est arrondie à la centaine supérieure, plancher 100. Cet arrondi remplace l'arrondi actuel à la cinquantaine. Exemple : 30 100 / 300 = 100,33 → 101 → 200. Aucun code applicatif.
- **Docs —** plans d'audit et V2 : fusion de `migration-develop` après livraison de G1a et livraison partielle de G1b. Les décisions V2, dont l'arrondi de mise à 100, sont conservées. Aucun code applicatif.

## Docs & Infra — 2026-12-27

### Modifié
- **CI Backend (`.github/workflows/ci-backend.yml`, `.github/scripts/resolve-backend-test-filter.py`, `backend/pom.xml`)** :
  - Un simple bump de `<version>` racine dans `backend/pom.xml` (exigé par le changelog) ne court-circuite plus le mode sélectif Spring Modulith sur les PR modulaires (comparaison XML sans `<project><version>`).
  - En mode `full`, la CI exécute désormais en parallèle `unit-and-arch-tests` (tests unitaires sous JaCoCo + `ModularityTests`/`SystemClockUsageTest`/`ScheduledJobsLockTest` sans agent JaCoCo : ~12,6 s au lieu de 78 s) et `integration-tests`, puis fusionne les `.exec` via le profil Maven `ci-merge-jacoco` avant `verify` (rapports + quality gates JaCoCo conservés à l'identique) et le build Docker.
- **Docker Backend (`backend/Dockerfile`)** : pré-entraînement du cache AOT Java 25 (`-XX:AOTCacheOutput`) stabilisé sans base active (`-Dspring.session.store-type=none`, `-Dsecurity.auth.mode=JWT`, exclusion AOT de `JdbcSessionRepositoryAutoConfiguration` et `PgVectorStoreAutoConfiguration`).

## Docs & Infra — 2026-12-24

### Modifié
- **Website —** le site vitrine reprend l’identité bleu royal et jaune des maquettes : une page responsive, hero, packs tontine Kankpé, impact, catalogue, application et recrutement. Les boutons **Commander**, **Voir tout le catalogue**, **Espace client**, **Ouvrir l’Espace Client Web**, WhatsApp et le téléchargement APK restent branchés. Les chiffres publiés (+1 500 commandes, +1 000 clients, +6 marchés, 3 livraisons par semaine) et les photos produits / impact sont conservés. Le guide client cite les nouveaux libellés ; index RAG et pages HTML du guide régénérés.
- **Website —** le mockup téléphone du bandeau application reprend l’écran de la maquette : barre d’état, en-tête bleu, carnet vert 1 à 30, carte tontine, livraison et barre d’onglets.
- **Website —** le hero commence directement par le titre, sans le badge « Finance Alimentaire à Lomé ».
- **CI —** une modification limitée à `backend/src/main/resources/ai/user-guide-index.json` ne lance plus le build backend. Un autre fichier sous `backend/` continue de le déclencher.
- **CI —** un changement des scripts de détection (`ci-detect.yml`, `detect-ci-stacks.sh`) ne lance plus les CI mobile, espace client, backend, frontend ou site. Chaque stack ne part que si ses propres fichiers changent.

## Docs & Infra — 2026-12-23

### Ajouté
- Skill `e2e-system-update` et règle toujours active : tout ajout ou modification de fonctionnalité met à jour les tests Full-System `e2e/system/` (admin web, mobile, espace client).

### Modifié
- Le seed E2E rattache aussi `ges003` et `manager` à l'agence `DEFAULT`.
- Le guide utilisateur décrit **Demandes de sortie**, **Préparer**, **Marquer préparée**, **Remettre** et **Remises magasin**. Index RAG et pages HTML du guide régénérés.
- Vérification locale sur base vide : frontend 70/70, mobile 5/5, espace client 6/6.
- Guide secrétariat, substituts et crédit échu tontine : index RAG et pages HTML du guide régénérés. Specs Full-System ajoutés pour la vérification, les substituts et l’imputation du crédit échu.

## Docs & Infra — 2026-12-22

### Ajouté
- **Pipeline QA Full-System (`.github/workflows/qa-full-system.yml`)** : exécution ordonnée en DAG strict (`Layer 0` → `Layer 1` → `Layer 2` → `Layer 3` Frontend/Mobile/Espace Client → `Layer 4` + Chaîne d'Or complète) sur PostgreSQL 15 + MinIO réels, déclenchable manuellement (`workflow_dispatch`), sur `release`/`release/**` et hebdomadairement, sans ralentir les CI/CD existants.
- **Seed E2E (`.github/scripts/seed-e2e-articles.sh`)** : rattache automatiquement les comptes terrain seedés (`secret001`, `mag001`, `recov001`, `COM*`) à l'agence `DEFAULT` après `V069` et accorde `ROLE_CASH_REGISTER_MANAGE` au secrétaire de test pour les ventes comptoir.
- **Documentation** : mise à jour de `docs/README_E2E_TEST.md`, `memory-bank/` et `.cursor/plans/e2e_full_system_automation.plan.md`.
- Les builds Maven de CI (`ci-backend`, E2E, `deploy-migration-v4-test`) passent par `.github/scripts/mvn-ci.sh` : miroir Google de Maven Central d’abord, Central en repli, puis jusqu’à 3 tentatives si le téléchargement échoue (429).

### Modifié
- **Sécurité OAuth2 par défaut** : `deploy/docker-compose.{prod,test}.yml`, `.env.contabo.{prod,test}.example`, `.github/workflows/e2e.yml` et `qa-full-system.yml` activent par défaut `SECURITY_AUTH_MODE=HYBRID` + `SECURITY_OAUTH2_PROVIDER=EMBEDDED`.

## Backend — [2.57.77] — 2026-12-29

### Fixed

- Demande d’avance self-service idempotente (`clientRequestId`, migration `V170`) : un renvoi du téléphone rend la même avance.
- **Ma rémunération** reçoit les volumes du jour par activité, base de l’estimation hors ligne.

## Backend — [2.57.74] — 2026-12-29

### Changed

- **Agence de travail obligatoire (L4-02)** : un profil global (gestionnaire, administrateur, responsable magasin) ne peut plus écrire sans avoir choisi son agence (en-tête `X-Agency-Id`). L’agence de son compte n’est plus reprise. Les comptes, profils, agences et consultations restent accessibles ; les commerciaux gardent leur agence rattachée.
- Adhésion tontine traitée par le personnel : l’agence choisie passe avant celle du client.

## Backend — [2.57.73] — 2026-12-29

### Fixed

- Le droit d’entrée d’une adhésion espace client est celui de la demande : un tarif de session modifié avant l’acceptation ne s’applique plus au membre.
- Refuser (ou laisser expirer) une demande dont le droit d’entrée a été **déclaré** la place à régulariser (`REFUND_DUE`) au lieu de classer la déclaration en échec.
- La session espace client renvoie le montant de la demande en attente.

## Backend — [2.57.70] — 2026-12-29

### Fixed

- Une collecte tontine saisie hors ligne sur le téléphone garde sa date de cotisation et sa date de réception à la synchronisation, y compris quand elle vient d’un envoi qui ne portait que la date de saisie.
- La synchro v2 conserve le conditionnement (unité, gros, demi-gros, lot) des lignes de commande tontine, à l’envoi comme au retour.
## Backend — [2.57.50] — 2026-12-29

### Added

- La synchro mobile v2 envoie avec chaque article la liste de ses substituts. Modifier un lien ré-émet l’article (Flyway `V160`).

### Fixed

- Le rapport de réassort compare les commandes acceptées au stock magasin, en gardant ce qu’elles ont déjà réservé. Les compteurs, listes de rupture et de stock faible et la valorisation lisent les positions magasin de l’agence de travail, plus la colonne historique de l’article.
## Backend — [2.57.18] — 2026-12-29

### Added

- **Paie —** commission du chef de recouvrement sur les sommes qu'il encaisse, avec un taux propre sur les crédits échus (migration V147).

### Fixed

- Un encaissement du chef de recouvrement n'est plus compté dans la commission du commercial.
- Un barème ne peut plus porter deux taux pour la même activité.

## Backend — [2.57.17] — 2026-12-29

### Added

- **Paie —** la commission d'une mise est « en attente » jusqu'au versement à la caisse, puis acquise (RG-30). Une campagne ne paie que la part acquise et pas encore payée, y compris celle des mois précédents (migration V146).

### Changed

- Une commission au pourcentage est arrondie au franc inférieur (RG-31).

### Fixed

- **Paie —** le gain recalculé après une vente ou une mise est désormais enregistré : le recalcul après commit n'avait pas de transaction à lui.
- Une annulation après le gel de la journée ajoute une ligne de correction, payée ou reprise par la campagne suivante, au lieu d'être seulement journalisée.
- Un ajustement saisi après le gel est désormais payé au lieu d'être marqué appliqué sans effet.
- Une reprise plus forte que la paie du mois donne un net à 0 et un report sur le mois suivant.

## Backend — [2.57.16] — 2026-12-29

### Fixed

- Synthèse de clôture d'exercice : limitée à une agence, elle renvoie désormais les dettes du personnel de cette agence au lieu d'un montant vide.
- La synthèse est ouverte au droit `ROLE_FINANCE_VIEW`. Sans droit de paie, les avances et les prêts ne sont ni lus ni renvoyés.
- Le champ `openStaffDebtsGlobal` devient `openStaffDebts`.

## Backend — [2.57.15] — 2026-12-29

### Fixed

- L’annulation d’une remise tontine déjà faite extourne l’imputation du crédit échu : le crédit retrouve son reste, une seule fois. Une seconde annulation est refusée. Recréer la remise réimpute le crédit avec une nouvelle clé.
- L’extourne d’une imputation tontine n’écrit pas de sortie au registre « à verser » ni au rapport de caisse : cette imputation n’y était jamais entrée.
- Une imputation sans recouvrement associé interrompt l’annulation au lieu de rendre le disponible sans rouvrir le crédit.

## Backend — [2.57.14] — 2026-12-29

### Added

- Catalogue commun des packs (`V145`) : `catalog_pack`, versions, articles, usages `TONTINE` / `CREDIT` / `CASH` et historique. Le pack n’a pas de prix de vente.
- Droits `ROLE_CATALOG_PACK_DRAFT` (magasinier, responsable magasinier, gestionnaire) et `ROLE_CATALOG_PACK_ACTIVATE` (gestionnaire). Un magasinier peut préparer un brouillon ; seul le gestionnaire active.
- API `/api/v2/stock/packs` : liste, brouillon, activation, archivage, versions. Un article désactivé bloque l’activation. Un pack déjà lié à une offre ne se supprime pas.
- Reprise des `tontine_pack` existants : chaque offre est liée à une version de catalogue. Deux éditions au même code et à la même composition partagent le pack. Le membre reste sur la même offre, composition inchangée.

### Changed

- La création, la modification, la publication et la duplication d’une offre tontine maintiennent le lien catalogue (`catalog_pack_id`, `catalog_pack_version_id` obligatoires). L’écran Tontine > Packs prédéfinis reste en place jusqu’au lot V2-C2.

## Backend — [2.57.13] — 2026-12-29

### Added

- Import Excel initial des contrats (`POST /api/v2/staff/contracts/import`) : le fichier est la seule source ; un matricule inconnu est refusé, aucun contrat n'est inventé.
- Les alertes de contrat, de période d'essai et de pièce expirée créent une notification visible par le gestionnaire, en plus du journal `staff_alert_log`.
- Statuts de contrat `EXPIRING_SOON` et `EXPIRED_NO_DECISION` (`V144`).

### Changed

- La désactivation d'un compte révoque les refresh tokens et les autorisations OAuth2 du principal.
- La suspension ou la sortie d'un collaborateur clôt son affectation de compte commercial à la date d'effet, sans désactiver le compte `COM…` s'il peut être repris.

### Fixed

- Les branches de notification d'alerte personnel (identifiant manquant, doublon, titre et lien par défaut) et du scheduler (échéance proche, expiré sans décision, pièce expirée, doublon) sont couvertes par des tests. Le seuil JaCoCo du paquet `notification.application` reste inchangé.

## Backend — [2.57.12] — 2026-12-29

### Added

- La fiche utilisateur expose si le compte est lié à une identité SSO, sans publier l’émetteur ni le sujet.

### Changed

- Le retrait du lien OAuth2 refuse un compte sans identifiant de connexion. Un compte déjà délié reste inchangé. `ROLE_ADMIN` peut retirer le lien, comme `ROLE_EDIT_USER`.
- Les profils administrateur reçoivent `ROLE_EDIT_USER` à l’amorçage, pour que la fiche puisse proposer le retrait.

## Backend — [2.57.11] — 2026-12-29

### Added

- Chaque session porte un droit d’entrée interne et un droit d’entrée espace client (`V143`). Un tarif à 0 rend l’adhésion gratuite pour cette source. Le montant est figé sur le membre et n’entre ni dans le solde cotisé ni dans la part société.
- Un droit d’entrée payé par la gateway Mobile Money est encaissé dès que la gateway valide le paiement. Le callback est idempotent, un rapprochement relit les paiements encore en cours, et un refus ou une expiration après paiement ouvre un remboursement ou une action manuelle tracée.
- La feuille de journée et le registre à verser distinguent le droit d’entrée tontine de la cotisation et du frais d’adhésion crédit.

### Changed

- L’acceptation d’une demande n’est possible, lorsque le tarif espace client est supérieur à 0, que si le droit d’entrée est déclaré ou encaissé. Un rejet n’encaisse rien.

## Backend — [2.57.10] — 2026-12-29

### Added

- Le collaborateur télécharge le PDF de son propre bulletin validé (`GET /api/v2/payroll/my-remuneration/payslips/{id}/pdf`). Un bulletin d'un autre agent, ou d'une campagne encore préparée, est introuvable.
- `GET /api/v2/payroll/my-remuneration` renvoie aussi le barème actif du collaborateur, avec les overrides de contrat, pour l'estimation hors ligne du téléphone.

## Backend — [2.57.8] — 2026-12-29

### Added

- L’espace client dépose une demande d’adhésion tontine. Pour un pack, la mise est celle de l’offre ; une autre mise est refusée. L’acceptation crée le membre et recopie le pack. Un refus ne crée pas de membre. Le droit d’entrée reste à 0 tant que le lot G16 n’est pas livré.
- Une seule demande en attente par client et par session (`V142`). Après un refus, une nouvelle demande est possible.
- La synchro mobile accepte une demande d’annulation de collecte hors ligne. Un commercial ne lit que ses propres rejets tontine.
- `GET /api/v2/tontine/pricing` renvoie la grille de l’agence, avec le prix commun en repli.

### Changed

- La boîte **Demandes d’adhésion** expose le nom du client, le pack, la source espace client et le droit d’entrée.

## Backend — [2.57.3] — 2026-12-29

### Changed

- Un test vérifie qu’une vente portant le marqueur de renouvellement local reste traitée après un renouvellement refusé dans le même lot.

## Backend — [2.57.2] — 2026-12-29

### Added

- Flyway `V140` : historique des décisions de vérification secrétaire (vérifier, rejeter, revoir).
- `POST /api/v1/clients/secretary-verification/{clientId}/review` : un dossier rejeté se rouvre ou s’accepte après revue, avec motif obligatoire et droit `ROLE_VERIFY_CLIENT`.

### Changed

- L’inscription espace client applique l’âge, les préfixes et les numéros génériques du paramétrage, plus seulement le format togolais figé.
- La vérification secrétaire qui active une inscription rejoue les mêmes règles d’activation que le back-office.
- Un client rejeté ne peut plus créer de commande, même si la saisie avant vérification est autorisée. Le paramètre ne règle plus que les dossiers encore en attente.
- La synchro mobile retire du téléphone un client devenu archivé, au lieu de le laisser en local.

## Backend — [2.57.1] — 2026-12-29

### Added

- L’espace client lit la progression tontine (`GET /api/customer/tontine/contributions/{id}/pack-progress` et champs sur les cotisations) : pour un pack, le pourcentage suit le net disponible sur le prix du pack ; en formule libre, les mois validés sur la durée réelle de session. Les mois restants d’une session du 1er janvier au 30 novembre comptent 11, sans plafond à 10. Aucun coût, aucune marge, aucune part société.

## Backend — [2.57.0] — 2026-12-29

### Added

- La clôture de journée fige les gains du jour de l'agence. La réouverture les remet en provisoire seulement s'ils ne sont pas déjà pris dans une campagne validée. Flyway `V139` lie chaque paiement de salaire à une dépense `SALAIRE`.
- La préparation de paie refuse un mois dont une journée d'activité n'est pas arrêtée ou dont un écart de caisse est encore ouvert, et liste ces points.
- Le paiement d'un bulletin crée la dépense salaire liée à l'agent et au mois, en plus du mouvement de trésorerie.
- Les bulletins, le livre de paie et le solde de tout compte ont un PDF. Le code `ELY-PAY-…` se vérifie.
- La validation d'une sortie exécute la checklist des 6 points au lieu de seulement la déclarer.

### Changed

- Un règlement de dette en mode `SALARY_DEDUCTION` est refusé sur `/api/debts/settle` : la retenue se programme depuis la paie, sans second encaissement.

## Backend — [2.56.5] — 2026-12-29

### Added

- Le gain du jour est recalculé à partir des ventes validées, des ventes comptant, des recouvrements crédit et des mises tontine. L’appel manuel ne prend plus de volumes saisis. La rentabilité des agents affiche « gains non calculés » tant qu’aucun gain n’existe, au lieu d’un coût variable à zéro.

## Backend — [2.56.4] — 2026-12-29

### Fixed

- Le contrôle de bascule V3 lit le marqueur par injection de constructeur, comme l’exige la structure des modules.

## Backend — [2.56.3] — 2026-12-29

### Changed

- Flyway `V138` ne modifie plus `TONTINE_SOCIETY_SHARE_VERSION`. Il pose le marqueur `TONTINE_SOCIETY_SHARE_V3_CUTOVER` (`PENDING` si la base n’est pas déjà en V3, `DONE` sinon).
- Au démarrage, le recalcul V2 → V3 passe par `tontine_allocation_migration_run`, les snapshots et les échecs. Le paramètre passe à V3 seulement quand chaque session à membres a un run `deploy-v3` terminé sans échec. Un run interrompu est repris. Les écritures tontine restent suspendues tant que le marqueur n’est pas `DONE`.

## Backend — [2.56.2] — 2026-12-29

### Fixed

- Le test d’intégration de la chaîne crédit crée sa propre agence et l’affecte au commercial et au client. Il ne dépend plus d’une agence `DEFAULT` absente du schéma de test.

## Backend — [2.56.1] — 2026-12-29

### Fixed

- La synchronisation mobile pose l’agence du commercial sur le contexte lorsqu’elle n’y est pas déjà, pour qu’une distribution ne soit pas refusée faute d’agence de travail.
- La création d’un client reprend l’agence de travail lorsqu’elle est connue.

## Backend — [2.56.0] — 2026-12-29

### Added

- Flyway `V138` : le paramètre de part société tontine passe à **V3**. V1 et V2 restent dépréciées jusqu’à L-PURGE.
- Le profil global choisit l’agence de travail par l’en-tête `X-Agency-Id`. Une écriture de vente sans agence est refusée. Un traitement sans utilisateur courant reste possible dès que la pièce ou le client porte l’agence.

### Changed

- Les lectures client filtrent sur `credit_commercial_username`, `tontine_commercial_username`, `agency_commercial_username` et `recovery_commercial_username`.
- `POST /api/customer/tontine/join` crée une demande d’adhésion, pas un membre. Le pack choisi est conservé sur la demande et recopié à l’acceptation. Le premier versement est refusé tant que la demande n’est pas acceptée.
- Les DTO de l’espace client ne portent plus `societyShare` ni `societyShareAmount`.

## Backend — [2.55.1] — 2026-12-29

### Fixed

- Le garde-fou d’affectation **INACTIVE** ne s’applique qu’à un commercial `PROMOTER` authentifié. Un recouvrement, une synchro ou une distribution sans utilisateur courant (appel interne, lot, test d’intégration) n’est plus refusé pour « commercial, client ou activité manquant ». Un promoteur sans client ou sans activité reste refusé, et un dossier inactif reste en consultation seule.
- Une mise de synchro dont le crédit est introuvable ou clos est renvoyée dans `failedRecoveries` au lieu d’être ignorée sans trace.

## Backend — [2.55.0] — 2026-12-29

### Added

- Flyway `V137` : une affectation passée **INACTIVE** reste dans le delta mobile (UPSERT), pour que le dossier demeure consultable.

### Changed

- Un commercial `PROMOTER` inactif sur un client ne peut plus vendre, commander, recouvrer ni opérer en tontine. Le staff n’est pas borné par cette affectation.
- L’horloge applicative est `Africa/Lome`. La vente crédit lit la date métier par cette horloge.

## Backend — [2.54.3] — 2026-12-28

### Fixed

- L'année du stock tontine et le commentaire de réalignement de prix lisent la date métier `Africa/Lome` via l'horloge de l'application.

## Backend — [2.54.2] — 2026-12-28

### Fixed

- La projection du stock tontine lit l'année sur l'horloge de l'application.

## Backend — [2.54.1] — 2026-12-28

### Fixed

- Le test de lecture du stock tontine suit les positions continues, plus la table historique.

## Backend — [2.54.0] — 2026-12-28

### Added

- Les demandes de sortie unifiées portent une clé d'envoi `client_request_id` unique. Un rejeu du téléphone retrouve la même demande.
- La validation d'une demande unifiée prévient les commandes crédit et les livraisons tontine liées.

### Changed

- Les commandes et les livraisons tontine créent une demande de sortie unifiée. Les manques magasin lisent aussi ces demandes.
- Un article désactivé est refusé à la création d'une demande ou d'un retour.
- Le réalignement de prix met à jour les positions continues crédit et tontine.
- La lecture du stock tontine historique projette les positions continues. La synchro fantôme du stock legacy est coupée par défaut.
- Les créations v1 de demandes et de retours sont refusées : le circuit d'écriture est `/api/v2/commercial-stock-requests`.

### Deprecated

- Les contrôleurs et services de stock mensuel, de demandes v1 et de stock tontine restent marqués pour suppression.

## Backend — [2.53.6] — 2026-12-28

### Changed

- Le recouvrement vérifie la journée de caisse de l'agence et n'ouvre plus de caisse `DailyAccountancy`. La journée legacy n'est plus unique pour toute l'entreprise.
- La liste des crédits du jour ne crée plus la caisse legacy du collecteur.
- La date de journée de caisse vient de l'horloge de l'application.
- Sans contexte HTTP, le recouvrement prend l'agence du crédit ou du collecteur avant de vérifier la journée. À défaut, il utilise l'agence unique ou l'agence `DEFAULT`, et la crée si aucune agence n'existe.
- Les totaux de mises du jour lisent la date comptable de la mise, même sans caisse `DailyAccountancy`.
- Les tests de clôture ouvrent eux-mêmes la ligne `DailyAccounting` du jour, puisque la mise ne crée plus cette journée legacy.

## Backend — [2.53.5] — 2026-12-28

### Fixed

- Le complément de solde s'enregistre à la commande, session ouverte ou clôturée, et se rattache à la commande même si la collecte arrive avant elle. Une session terminée le refuse. L'historique des collectes ne renvoie plus l'entité complète.
- Les tests du complément de solde suivent la référence de commande et le message de session terminée.
- Le détail et la fiche PDF d'une demande de sortie tontine listent les commandes liées.

## Backend — [2.53.4] — 2026-12-28

### Fixed

- La validation des jetons de session accepte HS256, HS384 et HS512, comme la signature selon la longueur de la clé.

## Backend — [2.53.3] — 2026-12-28

### Fixed

- Le test de la liste des livraisons web attend le filtre **Sans date prévue** désactivé, comme l’appel réel du service.

## Backend — [2.53.2] — 2026-12-28

### Changed

- Le renouvellement de session signe le jeton avec l'algorithme de la clé configurée (HS256, HS384 ou HS512), comme la connexion.
- L'édition d'une commande tontine garde le prix déjà enregistré d'une ligne inchangée ; une ligne nouvelle ou modifiée suit la grille d'agence.
- La liste des commandes peut ne montrer que celles sans date prévue.
- L'annulation d'une commande dont la sortie est déjà livrée détache le lien sans modifier la demande livrée.
- Le tri `commercialName` du catalogue est traduit vers type, marque, modèle et identifiant.
- Le stock tontine est paginé avec un tri stable commercial puis identifiant.
- Les manques magasin exposent les totaux, les membres en manque et l'ancienneté des demandes ouvertes.

### Fixed

- Les calculs du board de pilotage et des manques magasin sont couverts par des tests, pour respecter le seuil de couverture des paquets de service.

## Backend — [2.53.1] — 2026-12-28

### Fixed

- Le comptage des lignes du rapport de caisse lit le champ JPA `state` de `DailyOperationLog`, ce qui permet au contexte Spring de démarrer.
- Les tests de commande tontine donnent un commercial tontine au client, comme l'exige l'enregistrement de la commande.
- La recherche des demandes de sortie récentes lit `createdDate`, ce qui permet au contexte Spring de démarrer.

## Backend — [2.53.0] — 2026-12-28

### Added

- Annulation d'une commande tontine non remise, changement de la seule date prévue, et annulation d'une remise déjà faite (vente, stock continu tontine, reliquat).
- Board de pilotage des livraisons et manques magasin par date prévue, lus sur le stock magasin d'agence.
- Clé d'envoi `clientRequestId` à la création manuelle d'une demande de sortie tontine : un second envoi de la même clé rend la demande déjà créée.
- Solde automatique d'un crédit en cours dès que le reliquat client couvre tout le reste.

### Changed

- La commande et la remise tontine suivent le commercial tontine du client, pas le commercial crédit.
- La remise tontine n'ajoute plus une seconde ligne au rapport de caisse du commercial.

## Backend — [2.52.1] — 2026-12-27

### Fixed

- **Arrêt propre du scheduler (`SchedulingConfiguration`)** : désactive l'exécution des tâches périodiques et différées après `shutdown()` (`setRemoveOnCancelPolicy(true)`, `setContinueExistingPeriodicTasksAfterShutdownPolicy(false)`, `setExecuteExistingDelayedTasksAfterShutdownPolicy(false)`) et expose `app.scheduling.await-termination-seconds` (`30` par défaut, `0` en profil `test`). Supprime le blocage de **60 s** à chaque fermeture de contexte Spring (`@DirtiesContext` en CI et redémarrages en production).
- **Initialisation paramètres sans base active (`ParameterInitializer`)** : vérifie `parameterProperties.isInitEnabled()` avant d'acquérir le verrou consultatif Postgres `ClusterInitLock`, débloquant le pré-entraînement du cache AOT Java 25 dans `backend/Dockerfile`.

## Backend — [2.52.0] — 2026-12-27

### Added

- **Lot 5 — Unification Chef de Recouvrement (RM) sur Mobile Sync Engine v2 (`RmMobileSyncPushHandler`)** :
  - Prise en charge des 8 opérations hors ligne RM dans `POST /api/v2/mobile/sync/push` (`RM_COLLECTOR_ASSIGN`, `RM_CLIENT_CONTACT`, `RM_CREDIT_FIELD_CONTROL`, `RM_TONTINE_FIELD_CONTROL`, `RM_TONTINE_CARNET_VERIFICATION`, `RM_CREDIT_CARNET_VERIFICATION`, `RM_SOCIETY_SHARE`, `RM_CLOSE_CREDIT`) dans des transactions isolées `REQUIRES_NEW` avec reçus d'idempotence `mobile_mutation_receipt(mutation_id)` restituant le payload canonique serveur lors des rejeux.
  - Contrôles d'autorisations RBAC stricts identiques aux contrôleurs REST historiques (classification explicite `FORBIDDEN` sur `AccessDeniedException`) et dépendance Modulith `mobilesync -> carnet` vérifiée sans cycle.
  - Guide utilisateur RM mis à jour (`user-guide/docs/recovery-manager/mobile.md`) et index RAG `user-guide-index.json` régénéré.

## Backend — [2.51.0] — 2026-12-27

### Added

- **Mobile Sync Engine v2 (module Modulith `mobilesync`, migration Flyway `V134__mobile_sync_engine_v2.sql`)** :
  - Identifiant stable universel `sync_uid` (UUIDv7 généré par le client pour les créations offline, UUIDv5 déterministe `elykia_legacy_sync_uid` pour l'existant) sur 21 tables synchronisées, éliminant définitivement les réécritures de clés primaires et les tables de mapping `id_mappings` pour les cascades parent → enfant.
  - Journal d'événements `mobile_sync_event` alimenté automatiquement par triggers PostgreSQL (fenêtre de rétention de **35 jours**, purge nocturne `MobileSyncRetentionJob`, expiration de curseur `HTTP 410 GONE`).
  - Nouveaux endpoints `/api/v2/mobile/sync/*` (`capabilities`, `bootstrap` paginé avec snapshot cohérent, `pull` incrémental delta par `serverSeq`, `push` par lots avec reçus d'idempotence `mobile_mutation_receipt`, fusion automatique champ par champ `CLIENT.UPDATE_INFO` avec priorité serveur en cas de collision tout en préservant les champs locaux non modifiés, mutations commutatives `RELIQUAT` `ADD_DELTA`/`CONSUME_DELTA`, et résolution de doublon via alias `mobile_uid_alias`).
- Guide utilisateur mobile mis à jour (`user-guide/docs/commercial/mobile_app.md`) et index RAG `user-guide-index.json` régénéré (443 chunks).

## Backend — [2.50.1] — 2026-12-23

### Fixed

- L’imputation du crédit échu à la livraison tontine rejoint la transaction de la remise : un échec de livraison annule aussi le recouvrement.
- Un rejeu d’imputation déjà faite diminue le reste disponible au lieu d’ignorer le montant déjà soldé.
- Le recalcul du disponible depuis les collectes retranche les imputations crédit encore actives.
- **Annuler le solde sans marchandise** n’est possible que lorsqu’un crédit échu a réellement été imputé ; un solde volontaire reste en place.
- La prévisualisation du crédit échu exige un droit tontine et masque un membre d’une autre agence.
- La vente caisse refuse un client encore en attente de vérification secrétariat.
- L’espace client peut lister les substituts d’un article via `/api/customer/articles/{id}/substitutes`.
- Après **Annuler le solde sans marchandise**, la référence du recouvrement extourné est libérée : une nouvelle imputation peut recouvrer le crédit au lieu de réutiliser la pièce annulée.

### Security

- `GET /api/v1/tontines/members/{memberId}/overdue-credit-preview` n’est plus ouvert sans contrôle de droit.

## Backend — [2.50.0] — 2026-12-23

### Added

- **Lot 2 — Vérification secrétariat des nouveaux clients (`V131`)** : paramètres `CLIENT_SECRETARY_VERIFICATION_REQUIRED` (`init-data[43]`, défaut `false`) et `CLIENT_ORDER_ALLOWED_BEFORE_VERIFICATION` (`init-data[44]`, défaut `true`), permission `ROLE_VERIFY_CLIENT` (`SECRETARY`, `GESTIONNAIRE`, `ADMIN`, `SUPER_ADMIN` + `ClientVerificationPermissionsInit`), garde `ClientSecretaryVerificationGuard` sur la création/validation/vente de commande et la distribution crédit, file `/api/v1/clients/secretary-verification` cloisonnée par agence (avec activation simultanée des inscriptions espace client).
- **Lot 3 — Substitution d'articles en rupture (`V132`)** : table `article_substitute` (contrainte même `Articles.type`, blocage du changement de type si liens actifs), colonnes `substituted_from_article_id`, port SPI `CommercialSubstituteAvailabilityPort`, API `/api/v1/articles/{id}/substitutes` (disponibilité lue exclusivement sur le stock canonique agence/commercial), et garde-fou `ArticleStockQuantityUsageTest` interdisant les lectures legacy `Articles.getStockQuantity()` / `getReservedQuantity()`.
- **Lot 4 — Crédit échu prioritaire à la livraison tontine (`V133`)** : origine `RecoverySource.TONTINE_CONTRIBUTION` (`publishesCollectionEventImmediately = false`), port Modulith `OverdueCreditQueryPort` (`sale :: api`), journal `tontine_credit_settlement`, `TontineOverdueCreditSettlementService` (imputation du plus ancien crédit échu `expected_end_date < today`, passage `SETTLED_NO_DELIVERY` si reste nul, plafond d'articles = reste, extourne à l'annulation) et prévisualisation `GET /api/v1/tontines/members/{memberId}/overdue-credit-preview`.
- Catalogue IA `schema-catalog.json` enrichi (`V131`–`V133`, 144 tables) et index RAG `user-guide-index.json` régénéré (440 chunks).

### Changed

- **Lot 1 — Session tontine annuelle dès janvier** : `TontineService.ensureAnnualSession` ouvre désormais les nouvelles sessions annuelles du 1er janvier au 30 novembre (sans migrer les sessions existantes) ; `TontineProjectedBalanceCalculator.MAX_MONTHS` passé à 11 ; mois de repli du contrôle carnet et du plan terrain élargis à janvier–novembre (`1..11`).

## Frontend — [3.37.73] — 2026-12-29

### Changed

- À la connexion, un profil global n’a plus l’agence de son compte présélectionnée : il la choisit dans l’en-tête. Guide utilisateur régénéré.

## Frontend — [3.37.71] — 2026-12-29

### Fixed

- **Demandes d’adhésion** affiche le numéro et la référence du droit d’entrée déclaré. Guide utilisateur régénéré.

## Frontend — [3.37.70] — 2026-12-29

### Changed

- Guide utilisateur régénéré (collecte hors ligne, prix des packs, solde sans livraison sur téléphone).
## Frontend — [3.37.18] — 2026-12-29

### Added

- **Barèmes —** taux du recouvrement de crédit échu par le chef de recouvrement.

## Frontend — [3.37.17] — 2026-12-29

### Added

- **Barèmes —** taux de la vente à crédit validée, à la création et au simulateur.
- **Ma rémunération —** part en attente du versement à la caisse.

## Frontend — [3.37.16] — 2026-12-29

### Added

- **Clôture de l'exercice —** bloc « Soldes à traiter avant la clôture » : dettes du personnel, avances et prêts (avec droit de paie), avoirs des commerciaux, soldes clients, clients archivés (E47).

## Frontend — [3.37.15] — 2026-12-29

### Changed

- **Tontines > Remises** : la confirmation d’**Annuler la livraison** indique que le crédit échu imputé sera aussi défait.

## Frontend — [3.37.14] — 2026-12-29

### Added

- Écran **Stock & Logistique → Packs** (`/stock/packs`) : liste, brouillon, versions, activation et archivage. Le magasinier prépare le brouillon ; le gestionnaire active. Aucun prix de vente sur cette fiche.

## Frontend — [3.37.13] — 2026-12-29

### Changed

- `/my-profile` ouvre **Mon dossier** (identité et contrat). **Ma rémunération** reste sur `/my-remuneration`.
- L'écran **Contrats** accepte un fichier Excel d'import initial et affiche les lignes refusées.
- Les notifications d'échéance personnel apparaissent dans la cloche.

## Frontend — [3.37.12] — 2026-12-29

### Changed

- Le sélecteur **Agence de travail** recharge la vue : les listes stock et tontine suivent l’agence choisie. Un chargement d’agences en échec s’affiche, il n’est plus ignoré.
- La fiche utilisateur indique si la connexion SSO est liée et propose **Retirer le lien OAuth2**.

## Frontend — [3.37.11] — 2026-12-29

### Added

- Les sessions affichent et permettent de corriger les deux montants d’adhésion. **0** s’affiche **Adhésion gratuite**.
- L’inscription interne affiche le droit d’entrée et demande sa confirmation lorsqu’il est supérieur à 0.
- La boîte des demandes montre l’état du droit d’entrée et permet de tracer un remboursement ou une action manuelle.

## Frontend — [3.37.10] — 2026-12-29

### Changed

- Guide HTML : le commercial et le chef de recouvrement ouvrent **Ma rémunération** et **Mon dossier** sur le téléphone.

## Frontend — [3.37.8] — 2026-12-29

### Changed

- **Demandes d’adhésion** : nom du client, pack ou formule libre, source espace client, mise, droit d’entrée (**Adhésion gratuite** à 0) et état en français.

## Frontend — [3.37.3] — 2026-12-29

### Changed

- Le guide commercial précise qu’après un renouvellement refusé, la vente déjà saisie part quand même.

## Frontend — [3.37.2] — 2026-12-29

### Added

- **Clients à vérifier** : onglet **Rejetés**, actions **Rouvrir** et **Accepter après revue**, historique des décisions.

### Changed

- **Nouvelle adhésion** tontine : le client se choisit uniquement dans la recherche.

## Frontend — [3.37.1] — 2026-12-29

### Changed

- Le guide Espace Client décrit la jauge pack ou session, le statut **Prête**, et l’estimation d’adhésion sur la durée réelle de session.

## Frontend — [3.37.0] — 2026-12-29

### Added

- `/equipe/contracts`, `/equipe/remuneration/daily` et `/equipe/deductions` ouvrent chacun leur écran. `/equipe/exit/:contractId` prépare la sortie et exécute la checklist à la validation.
- L'écran des dettes propose « Retenue sur salaire ». Les campagnes téléchargent le bulletin et le livre de paie, et vérifient le code d'authenticité.

## Frontend — [3.36.3] — 2026-12-29

### Changed

- `/bi/insights` affiche « gains non calculés » lorsque le coût variable d’un agent n’a pas encore été calculé.

## Frontend — [3.36.2] — 2026-12-29

### Changed

- Le paramètre de part société n’accepte plus que V3.

## Frontend — [3.36.1] — 2026-12-29

### Changed

- Le guide Espace Client précise que le premier versement tontine se fait après acceptation de la demande.

## Frontend — [3.36.0] — 2026-12-29

### Added

- La barre du haut propose **Agence de travail** aux profils globaux. Le choix est envoyé dans `X-Agency-Id`.

## Frontend — [3.35.1] — 2026-12-29

### Changed

- La vente web refuse un dossier crédit en consultation seule pour le commercial connecté.

## Frontend — [3.35.0] — 2026-12-28

### Changed

- La nouvelle vente lit le stock crédit du commercial. Les demandes et retours se créent et se modifient sur le circuit unifié.
- Les anciennes listes de demandes et de retours redirigent vers les tableaux Demandes et Retours.
- La fiche article et la liste affichent le disponible magasin de l'agence.

## Frontend — [3.34.5] — 2026-12-28

### Changed

- L'opération journalière et le TFJ lisent la journée de caisse v2. La fermeture du TFJ passe par la clôture de journée, plus par `/api/v1/cash-desks`.

## Frontend — [3.34.4] — 2026-12-28

### Added

- Le détail d'une demande de sortie tontine affiche chaque commande liée : référence, membre, statut, date prévue et montant.

## Frontend — [3.34.3] — 2026-12-28

### Added

- Filtre **Sans date prévue** sur les commandes tontine et sur la liste des livraisons.
- **Manques magasin** affiche les totaux, les membres en manque et les demandes de sortie encore ouvertes.
- Le formulaire de retour tontine affiche le nom de l'article.
- La liste des demandes de sortie tontine affiche l'ancienneté des demandes encore ouvertes.

## Frontend — [3.34.2] — 2026-12-28

### Fixed

- Les écrans **Commandes tontine** et **Remises tontine** partagent l’exécution des actions et le téléchargement du reçu, pour éviter la duplication signalée par l’analyse de code.

## Frontend — [3.34.1] — 2026-12-28

### Fixed

- La clé d'envoi d'une demande de sortie tontine utilise `crypto.randomUUID` ou `crypto.getRandomValues`.
- Le téléchargement du reçu de commande et de remise passe par un helper commun.

## Frontend — [3.34.0] — 2026-12-28

### Added

- Écrans **Pilotage des livraisons** et **Manques magasin**.
- Sur les commandes : **Annuler la commande** et **Changer la date prévue**.
- Sur les remises faites : **Annuler la livraison**, avec motif obligatoire.

## Frontend — [3.33.2] — 2026-12-24

### Fixed

- Le bouton **Associer** des substituts d’article utilise le jeton `--ely-on-primary`, sans couleur hexadécimale en dur.

## Frontend — [3.33.1] — 2026-12-23

### Added

- La fiche article permet d’associer des substituts de même type.
- Vente, commande, caisse et livraison tontine proposent un substitut lorsque le stock ne suffit pas.
- La fiche membre tontine prévisualise le crédit échu avant **Livrer**, et propose **Annuler le solde sans marchandise** après une imputation sans remise d’articles.

### Fixed

- Le sélecteur de substituts est branché sur les écrans de vente et de commande ; le récapitulatif de livraison utilise le reste après crédit échu.

## Frontend — [3.33.0] — 2026-12-23

### Added

- **Lot 2 — File Clients à vérifier** : écran standalone Angular 21 `/client-registrations/verify` (`ClientVerificationQueueComponent`, tokens `--ely-*`, 0 hex) accessible via `ROLE_VERIFY_CLIENT` (`SECRETARY`, `GESTIONNAIRE`, `ADMIN`, `SUPER_ADMIN`) avec actions **Vérifier** et **Rejeter**, enregistré dans `app-modules.registry.ts`.
- **Lot 3 — Sélecteur de substituts** : service `ArticleSubstituteService` et composant standalone `ArticleSubstitutePickerComponent` proposant les substituts de même type disponibles au stock canonique avec leur propre prix.
- **Lot 4 — Prévisualisation crédit échu tontine** : service `TontineOverdueCreditService` pour le récapitulatif d'imputation à la livraison.

### Changed

- **Lot 1 — Tontine dès janvier** : `MemberDetailsComponent` étendu à 11 mois (`Janvier` → `Novembre`, `TONTINE_JS_MONTHS = 0..10`) et libellés du contrôle carnet alignés sur janvier–novembre.

## Mobile — [3.15.74] — 2026-12-29

### Fixed

- Une demande d’avance n’est plus envoyée deux fois (réponse perdue, rafraîchissement raté, double toucher).
- L’estimation hors ligne du gain du jour ajoute les opérations non envoyées à ce qui était déjà synchronisé, au lieu de le remplacer (SQLite v69). Guide utilisateur régénéré.

## Mobile — [3.15.72] — 2026-12-29

### Fixed

- La demande de stock tontine transmet sa clé d’idempotence : renvoyer la même saisie après une coupure réseau ne crée plus de seconde demande. Guide utilisateur régénéré.

## Mobile — [3.15.70] — 2026-12-29

### Fixed

- **Solder sans livraison** envoie l’identifiant serveur du membre ; l’action demande une synchronisation tant que le membre ou ses cotisations ne sont pas envoyés.
- La collecte hors ligne transmet ses deux dates.
- Le panier tontine affiche le prix des packs de la grille tontine, et la commande envoie le conditionnement : un pack n’est plus enregistré au prix à l’unité.
## Mobile — [3.15.51] — 2026-12-29

### Fixed

- Modifier une vente pas encore envoyée change aussi ce qui part au serveur ; avant, le serveur recevait la première saisie.
- Supprimer une vente pas encore envoyée l’empêche de partir ; avant, elle était quand même créée sur le serveur.
- La modification garde le prix enregistré de chaque article et contrôle la quantité sur votre stock commercial, plus sur le prix et la quantité du catalogue.
- Une vente déjà envoyée, en cours d’envoi ou portant un recouvrement ne peut plus être modifiée ni supprimée, et le motif est affiché.
- Après un rafraîchissement du stock, les ventes pas encore envoyées sont bien retirées du disponible et un article n’est plus compté deux fois.
- Les demandes et retours de stock désignent les bons articles.

## Mobile — [3.15.50] — 2026-12-29

### Added

- Un article tontine épuisé propose ses substituts dans la fenêtre d’ajout, à la commande comme à la livraison.

### Fixed

- Les substituts n’arrivaient jamais sur le téléphone et les boutons **Voir les substituts** ne proposaient rien. Ils viennent maintenant avec la synchronisation et restent disponibles hors ligne (SQLite `v66`).
- La disponibilité d’un substitut tontine est lue sur le stock tontine du commercial connecté, plus sur le stock crédit.
- Après un rafraîchissement du stock en ligne, les positions restent rattachées à leurs articles.
## Mobile — [3.15.9] — 2026-12-29

### Added

- **Ma rémunération —** part en attente du versement à la caisse (SQLite v61).

### Changed

- L'estimation hors ligne arrondit un pourcentage au franc inférieur, comme le serveur.

## Mobile — [3.15.8] — 2026-12-29

### Fixed

- Après synchronisation, une remise tontine annulée par l’agence n’occupe plus le dossier : la copie locale **Livrée** passe à annulée, et le crédit échu revient avec son reste.

## Mobile — [3.15.7] — 2026-12-29

### Added

- L’inscription tontine copie les tarifs de la session (SQLite `v60`) et applique le droit d’entrée interne, y compris hors ligne. Un tarif à 0 n’affiche aucune confirmation de paiement. Un téléphone déjà en `v59` passe directement à `v60`.
- La feuille de journée signée peut porter le droit d’entrée tontine, distinct de la cotisation.

## Mobile — [3.15.6] — 2026-12-29

### Added

- **Plus > Ma rémunération** et **Plus > Mon dossier** : gains du jour, bulletins PDF, dossier et contrat, y compris hors ligne après synchronisation.
- SQLite `v59` : copie du dossier, overrides de barème et chemin du PDF bulletin. Un téléphone déjà en `v58` reçoit ce schéma sans rejouer `v57`. La synchro remplit le miroir de paie. Un jour clos s'affiche **Figé**. Hors ligne, le gain estimé est marqué **Estimation**.

## Mobile — [3.15.5] — 2026-12-29

### Added

- L’écran de cotisation et l’historique affichent la date de cotisation et la date de réception.
- Une cotisation synchronisée peut faire l’objet d’une demande d’annulation, y compris hors ligne (SQLite `v58`).
- **Solder sans livraison** est proposé sur le téléphone aux profils qui ont déjà ce droit sur le web.
- **Erreurs de synchronisation** liste aussi les rejets tontine de l’agence.
- La commande tontine lit la grille de prix de l’agence, copiée en local.

### Fixed

- Si la grille de prix tontine est indisponible et qu’aucune copie locale n’existe, la commande affiche l’erreur et n’utilise pas le prix catalogue.

## Mobile — [3.15.3] — 2026-12-29

### Fixed

- Un renouvellement local refusé ne retient plus la vente déjà saisie : elle part encore avec le marqueur de tentative, pour que l’anomalie `V112` soit créée. Le refus reste visible, la fiche repasse en **Dormant**.

## Mobile — [3.15.2] — 2026-12-29

### Changed

- SQLite `v56` : le téléphone conserve le marqueur d’un renouvellement local et l’envoie avec l’opération suivante.
- Un client archivé déjà présent en local est retiré à la synchronisation.

## Mobile — [3.15.1] — 2026-12-29

### Changed

- Le calcul local de part société utilise uniquement V3.

## Mobile — [3.15.0] — 2026-12-29

### Changed

- Un seul chemin de synchronisation : le moteur v2. Un 404 ne bascule plus une partie des agrégats vers l’ancien circuit. Les écritures, la synchro manuelle et l’initialisation refusent si le moteur v2 est absent.
- SQLite `v55` : statuts d’affectation crédit et tontine sur la fiche client, table `id_mappings` retirée.
- Si **Distribution par commande uniquement** est actif, **Nouvelle Distribution** est fermée.
- Un dossier **Inactif** reste consultable ; aucune nouvelle vente, commande, mise ou opération tontine hors ligne.

## Mobile — [3.14.0] — 2026-12-28

### Changed

- Le stock crédit et le stock tontine viennent des positions continues. Les demandes et retours partent vers le circuit unifié.
- L'initialisation s'arrête si la synchronisation v2 échoue. La fiche commerciale est rechargée ensuite.
- Une commande tontine déjà envoyée conserve son numéro serveur.

### Fixed

- L'enregistrement local du stock commercial s'appuie sur l'index unique d'upsert.

## Mobile — [3.13.4] — 2026-12-28

### Changed

- Le téléphone lit l'état de la journée de caisse v2 au lieu de déclarer la caisse toujours ouverte.

## Mobile — [3.13.3] — 2026-12-28

### Added

- Le reçu tontine imprime le nom complet de l'article, en colonnes fixes et une seule taille.
- Après clôture, le tableau de bord se filtre par commande, date prévue et quartier. **Feuille de tournée** imprime les commandes encore à remettre.
- Hors ligne, la commande tontine propose les conditionnements du catalogue local. Le complément de solde porte la référence de la commande, et les collectes du membre partent avant la commande.
- Les tests de synchro de commande fournissent le dépôt de collectes, et le code de reçu du test n'est plus pris pour une clé.

## Mobile — [3.13.2] — 2026-12-28

### Fixed

- L'initialisation du stock tontine relit toutes les pages avec un tri stable.

## Mobile — [3.13.1] — 2026-12-28

### Fixed

- La clé d'envoi d'une demande de sortie tontine utilise `crypto.randomUUID` ou `crypto.getRandomValues`.

## Mobile — [3.13.0] — 2026-12-28

### Added

- Fiche membre : **Changer la date prévue** et **Annuler la commande**, avec le consentement du jour.
- Avant la remise, relecture de toutes les pages du stock tontine quand le serveur répond.
- Si le serveur n'a plus de commande ouverte, la copie locale se réaligne et une nouvelle commande redevient possible.
- Demande de sortie tontine : clé d'envoi pour éviter un doublon au second envoi.

## Mobile — [3.12.0] — 2026-12-27

### Added

- **Lot 5 — Unification Chef de Recouvrement (RM) sur Mobile Sync Engine v2 (`RmSyncV2BridgeService`)** :
  - Pont unifié reliant les 8 types d'opérations RM (`RM_COLLECTOR_ASSIGN`, `RM_CLIENT_CONTACT`, `RM_CREDIT_FIELD_CONTROL`, `RM_TONTINE_FIELD_CONTROL`, `RM_TONTINE_CARNET_VERIFICATION`, `RM_CREDIT_CARNET_VERIFICATION`, `RM_SOCIETY_SHARE`, `RM_CLOSE_CREDIT`) à `sync_outbox` et au push batch idempotent `/api/v2/mobile/sync/push` avec `mutationId` déterministe (zéro doublon au rejeu), tout en conservant `RmOfflinePack`, le journal quotidien, les badges et la restauration `rm-queue-snapshot.json`.
  - Test E2E Full-System `mobile/e2e/system/05-rm-sync-v2-unified-outbox.spec.ts` (`@layer-3`) couvrant le contrôle RBAC (`FORBIDDEN` pour un commercial) et le rejeu idempotent RM.

### Changed

- **Envoi groupé RM en un lot ordonné** : `RmPendingSyncCoordinator` délègue l'ensemble des 8 files RM en un seul lot topologique (transferts → contacts → contrôles → carnets → part société → clôtures) via `RmSyncV2BridgeService`, avec repli transparent sur les services v1 en cas de rolling upgrade (HTTP 404).
- **Écran Erreurs de synchronisation** : libellés français dédiés pour les mutations `RM_*` dans `sync_outbox` et relance branchée sur `RmPendingSyncCoordinator.syncNow('retry-outbox')`.

## Mobile — [3.11.0] — 2026-12-27

### Added

- **Mobile Sync Engine v2 (`mobile/src/app/core/sync-v2/`, SQLite `v53`)** :
  - Moteur de synchronisation offline-first incrémental (`SyncEngineService`, `SyncApiService`, `SyncApplierService`, `SyncOutboxRepository`) basé sur des `sync_uid` UUIDv7 permanents, des curseurs de séquence `sync_cursors`, une file transactionnelle `sync_outbox` triée topologiquement, une journalisation des conflits `sync_conflicts` et un outbox média `media_outbox`.
  - Migration SQLite `v52 → v53` sans perte de données (`runMigrateToV53SyncV2`) : conversion des identifiants numériques vers `legacySyncUid` (parité bit-à-bit avec PostgreSQL et Java), réécriture unique des clés étrangères enfants, bascule des saisies locales non synchronisées vers `sync_outbox`, et suppression définitive de `id_mappings`.
  - Upserts atomiques `INSERT ... ON CONFLICT(id) DO UPDATE` protégés par `serverSeq` et `syncState` (`buildGuardedUpsert`) avec fusion champ par champ préservant les champs locaux modifiés (`dirtyFields`).
  - Écran des erreurs de synchronisation enrichi : actions **Réessayer** et **Rattacher au client existant** (`existingEntityUid`) sur les mutations bloquées, et avis non bloquants de fusion serveur (`AUTO_SERVER_WINS`) avec acquittement **Compris**.
  - Test E2E Full-System `mobile/e2e/system/04-sync-engine-v2-delta-cascade.spec.ts` (`@layer-3`) couvrant capabilities, bootstrap, push en cascade 3 niveaux sans `id_mappings`, idempotence et pull delta.

### Changed

- **Initialisation rapide sans purge destructive** : `InitialLoadingPage` passe par `SyncEngineService.ensureInitialized` (bootstrap paginé au premier démarrage, puis pull delta ultra-rapide aux reconnexions) avec repli transparent si le serveur n'expose pas encore l'API v2 (y compris en cas de réponse vide/invalide sur `/capabilities`).
- **Écritures locales unifiées** : `LocalityService`, `ClientService`, `DistributionService`, `RecoveryService`, `ReliquatService`, `OrderService`, `TontineWriteService` et `TontineSocietyShareService` enregistrent directement dans SQLite puis alimentent `sync_outbox` ; `SyncMasterService.synchronizeAllData` délègue à `SyncEngineService.syncNow`.
- **CI Mobile accélérée (`ci-mobile.yml`, `playwright.config.ts`)** : parallélisation en deux jobs (`test-mobile` et `build-mobile`), 2 workers Playwright en CI, timeouts fail-fast (`45 s` / `35 s` / `timeout-minutes: 8`), suppression du double `cap sync` et activation de `--parallel --build-cache` sur Gradle.

### Removed

- Suppression complète des `syncHash` / `generateHash`, de tous les `INSERT OR REPLACE` dans les repositories SQLite, de la table `id_mappings`, et des orchestrateurs legacy `SynchronizationService` et `SyncManagerService`.

## Mobile — [3.10.2] — 2026-12-24

### Fixed

- La prévisualisation du crédit échu et les paramètres de vérification secrétariat appellent `/api/...`, comme le reste de l’application. **Livrer** peut de nouveau ouvrir le récapitulatif.
- Un paramètre de vérification n’est actif que si le serveur renvoie un booléen ; une réponse vide n’active pas la garde.

## Mobile — [3.10.1] — 2026-12-23

### Added

- Commande, distribution et livraison tontine proposent des substituts hors ligne et conservent l’article d’origine jusqu’à la synchronisation (SQLite `v52`).

### Fixed

- Les gardes de vérification secrétariat bloquent réellement la commande, la distribution et la livraison hors ligne.
- Le récapitulatif **Livrer** lit le crédit échu et autorise la confirmation lorsque la cotisation solde le crédit sans marchandise.

## Mobile — [3.10.0] — 2026-12-23

### Added

- **Lot 2 — Vérification secrétariat (SQLite `v50`)** : colonne locale `clients.secretaryVerificationStatus` (`migrateToV50`) et service `ClientVerificationParamsService` (cache local des paramètres `CLIENT_SECRETARY_VERIFICATION_REQUIRED` et `CLIENT_ORDER_ALLOWED_BEFORE_VERIFICATION` avec gardes hors ligne).
- **Lot 3 — Substituts d'articles (SQLite `v51`)** : table locale `article_substitutes` (`migrateToV51`) et `LocalArticleSubstituteService` filtrant exclusivement sur `warehouseAvailableQuantity` (jamais sur l'ancien `stockQuantity`).
- **Lot 4 — Garde hors ligne crédit échu tontine** : `MobileTontineOverdueCreditGuardService` vérifiant le crédit échu auprès du serveur avant remise tontine et bloquant la remise hors ligne tant que le reste crédit n'est pas synchronisé.

## Backend — [2.49.3] — 2026-12-23

### Corrigé
- Les tests unitaires de `CommercialStockMovementService` et `StockRequestService` injectent l'horloge de l'application. Les sept appels à `record(...)` ne plantent plus sur une `Clock` nulle après le passage à `LocalDateTime.now(clock)`.

## Backend — [2.49.2] — 2026-12-23

### Corrigé
- Les mouvements de stock commercial et la date de stock mensuel d'une demande de sortie lisent l'horloge de l'application. Le garde-fou `SystemClockUsageTest` ne voit plus ces appels comme de nouveaux usages de l'horloge système après le changement de signature FIFO.

## Backend — [2.49.1] — 2026-12-23

### Ajouté
- **Permission `ROLE_HAND_OVER_COMMERCIAL_STOCK`** (`V129`) : la remise d'une demande de sortie est réservée aux profils magasin, gestionnaire et admin. `ROLE_STOCK_MANAGEMENT` ne suffit plus.
- **`V130`** : renseigne le numéro des comptes créés sans `account_number`.

### Corrigé
- Le renouvellement d'un jeton invalide répond `401` avec le message `Refresh token invalide ou révoqué`, sans renvoyer de jeton.
- `GET /api/v1/articles/enabled` utilise l'`agencyId` demandé, y compris lorsqu'une seconde agence existe.
- Un refus de transfert inter-agences répond `403`.
- La caisse du collecteur s'ouvre au premier affichage du TFJ. La liste clients du collecteur traite `activeOnly` omis comme faux. Un client dormant peut être renouvelé avant la suite du parcours.

## Frontend — [3.32.1] — 2026-12-23

### Corrigé
- Le TFJ réapplique la recherche après le chargement de la liste du jour.
- La suite Full-System ouvre la journée comptable avant le recouvrement crédit, et retrouve un paramètre même lorsque la pagination change de taille.
- `serve-dist` sert le build `dist/optimize-elykia-ui`. Les projets Playwright sans test ne passent plus avec `--pass-with-no-tests`.

## Mobile — [3.9.4] — 2026-12-23

### Corrigé
- Le téléchargement des clients demande aussi les fiches inactives (`activeOnly=false`).
- L'écran de synchronisation revérifie la caisse à l'entrée, et la réinitialisation de synchro conserve l'état de caisse.

## Customer-space — [0.27.7] — 2026-12-29

### [0.27.9] - 2026-12-30

#### Ajouté
- Icône du rappel de cotisation tontine dans les notifications.

### Fixed

- Sur ordinateur, la confirmation d’adhésion propose les champs **Numéro d’envoi** et **Référence** pour déclarer le droit d’entrée ; une déclaration vide est refusée avant l’envoi.
- Le droit d’entrée affiché après l’envoi est celui de la demande.

## Customer-space — [0.27.5] — 2026-12-29

### Added

- L’écran d’adhésion affiche le droit d’entrée de la session, distinct de la mise. Un tarif à 0 indique une adhésion gratuite. Après la demande, le client peut déclarer ou payer ce droit. Un paiement Mobile Money validé est affiché comme encaissé.

## Customer-space — [0.27.4] — 2026-12-29

### Changed

- L’adhésion à un pack impose la mise du lot. Tant que la demande est en attente, **Tontine** l’indique et ne propose pas de cotisation.

## Customer-space — [0.27.3] — 2026-12-29

### Changed

- Le test Full-System vérifie que les règles d’inscription exposent l’âge minimum et les préfixes autorisés.

## Customer-space — [0.27.2] — 2026-12-29

### Fixed

- L’estimation d’adhésion compte les mois restants réels de la session, sans plafond à 10 mois.
- La jauge tontine suit le pack (net / prix du pack) ou, en formule libre, les mois validés sur la durée de session, plus le seul temps écoulé.
- Le statut `READY` s’affiche **Prête**, sur téléphone et sur ordinateur.

## Customer-space — [0.27.1] — 2026-12-29

### Fixed

- L’écran Rejoindre la session indique que le premier versement se fait après acceptation. Le parcours de test ne cherche plus le dépôt Mobile Money à l’inscription.

## Customer-space — [0.27.0] — 2026-12-29

### Changed

- Rejoindre une session envoie une demande d’adhésion. L’écran confirme l’attente de validation. Le premier versement se fait après acceptation. Les fiches tontine n’affichent pas la part société.

## Customer-space — [0.26.2] — 2026-12-23

### Added

- Le panier propose des substituts de même catégorie lorsqu’un article n’est plus disponible, et envoie l’article d’origine avec la commande.

## Customer-space — [0.26.1] — 2026-12-23

### Corrigé
- Les parcours E2E renouvellent un client dormant, utilisent un préfixe téléphonique autorisé, et ignorent une requête coupée pendant la navigation.

## Backend — [2.49.0] — 2026-12-22

### Ajouté
- **Profil `e2e-system`** : horloge mutable (`/api/e2e-control/clock/**`), stubs OTP/PayGate (`/api/e2e-control/otp/**`, `/api/e2e-control/paygate/**`) et moteur d'audit ACID multi-domaines (`/api/e2e-control/audit/{stock,sale,tontine,finance,payroll,client}`).
- **Migrations Flyway `V127` & `V128`** : amorçage idempotent des types de dépenses cœur (`Approvisionnement`, `Achat`, `Salaire`) et autorisation du statut `RECEIVED_WITH_DISCREPANCY` dans la contrainte `ck_wst_status` (+ synchronisation `backend/src/main/resources/ai/schema-catalog.json`).

### Modifié
- **Authentification par défaut `HYBRID` + `EMBEDDED`** dans `application.yml`, `SecurityAuthProperties` et les configurations OAuth2 embarquées.

### Corrigé
- `AdviceController` : gestion dédiée d'`AccessDeniedException` et `TokenRefreshException` en HTTP `403` (au lieu de `500`).
- `StaffContractAlertScheduler` : séparation de `scheduledScanAndEmitAlerts()` (`void`, `@SchedulerLock`) et `scanAndEmitAlerts()` (`int`) corrigeant l'erreur ShedLock sur retour primitif.
- Stock v2 : ajout de `@JsonIgnore` sur les références parentes de `PurchaseOrderLine`, `StockCountLine` et `StockAdjustmentLine` (récursion Jackson infinie), + `StockV2JsonSerializationTest`.
- `StockValuationSnapshotRepository.deleteByPeriodId` : requête bulk `@Modifying(flushAutomatically = true, clearAutomatically = true)` évitant la violation de contrainte `uq_stock_val_snap_period_article` à la clôture de période.
- `StaffMemberRepository.search` : cast explicite `CAST(:search AS string)` corrigeant l'erreur PostgreSQL `function lower(bytea) does not exist` lorsque `:search` est null (préparation de paie).
- `BiCreditQueryRepository` : utilisation de la colonne SQL réelle `visibility` (au lieu de `state`) dans `sumSalesByAgent` et `sumRecoveriesByAgent`.

## Frontend — [3.32.0] — 2026-12-22

### Ajouté
- **Suite E2E Full-System Playwright (`frontend/e2e/system/`)** : moteur d'assertions ACID `InvariantAsserter` (`before`/`after` sur succès et `assertUnchanged` sur échec) couvrant **Layer 0** (Auth/RBAC/OAuth2, Branding, Org/Staff, Client 2027, Paramètres/Recrutement — 28/28), **Layer 1** (Stock v2 PO/Réceptions, Stock Commercial FIFO, Transferts/Inventaires/Périodes — 15/15), **Layer 2** (Crédit & Recouvrement, Caisse POS, Tontine & Packs RG-37, Finance & Exercice — 14/14), **Layer 3** (Carnet Écarts/RM, Paie v2 — 7/7) et **Layer 4** (Reporting/PDF, BI, Elykia IA, Chaîne d'Or complète cross-modules — 10/10).

### Corrigé
- `ElyPageHeaderComponent` : ajout de `<ng-content select="[header-actions]" />` restaurant les boutons d'action sur les écrans utilisant le slot.

## Mobile — [3.9.3] — 2026-12-22

### Ajouté
- **Suite E2E Full-System Playwright (`mobile/e2e/system/`)** : boot shell Ionic, contrat offline/sync commercial (`COM020`, cloisonnement par `commercialUsername`), contrôles terrain RM (`recov001`, offline-pack) et tests RBAC (5/5).

## Customer-space — [0.26.0] — 2026-12-22

### Ajouté
- **Suite E2E Full-System Playwright (`customer-space/e2e/system/`)** : onboarding complet CheckPhone → OTP réel (`/api/e2e-control/otp/last`) → PIN → Login → Dashboard & PayGate, consultation Tontine/Packs et isolation stricte du JWT client (5/5).

## Docs & Infra — 2026-12-21

### Ajouté
- Pack Amenouveve : couleurs maquette, visuels vitrine et cartes marketing dans `deploy/companies/amenouveve-yaveh/`. Le build espace client copie ces fichiers selon `COMPANY_SLUG`.
- **CI/CD par stack** : `ci-detect.yml` analyse les chemins modifiés et ne lance que les CI concernées (`ci-backend`, `ci-frontend`, `ci-mobile`, `ci-customer-space`, `ci-website`). Chaque CI réussi sur `main` ou `prod/**` déclenche uniquement son CD. L’espace client a deux CD parallèles après le même CI : web (`cd-customer-space-web.yml`) et APK (`cd-customer-space-apk.yml`). Chaque CD a son promote TEST → PROD.
- `deploy.sh --only frontend|backend` : un déploiement ne recrée que le service demandé ; un verrou `flock` sérialise frontend et backend sur le même environnement.
- **Pack entreprise** `deploy/companies/<slug>/company.json` (Amenouveve livré). Les APK MinIO s’appellent `{slug}-customer|mobile-{test|prod}-v{version}.apk`. Le CI frontend régénère le guide MkDocs depuis le pack (`COMPANY_SLUG`, défaut `amenouveve-yaveh`) ; l’index RAG substitue `{{COMPANY_NAME}}` via `user-guide/apply_company_name.py`. Le site vitrine injecte `COMPANY_NAME` au démarrage du conteneur.

### Modifié
- Les images GHCR sont déployées par le SHA du CI qui vient de réussir, sans parcourir l’historique GHCR.
- Le frontend CI compile le bundle une fois ; l’image nginx copie `dist/`.
- Les E2E web partent après un CD TEST frontend ou backend. Play Store écoute le CD APK espace client.
- `migration-develop` lance les CI (PR et push) sans CD.
- Les workflows CI/CD passent les SHA, branches et inputs par variables d’environnement, épinglent les actions Docker et placent les permissions au niveau des jobs. Le CI frontend installe avec `npm ci --ignore-scripts`.
- Le CI frontend installe MkDocs depuis `user-guide/requirements.txt` avec versions figées et `--only-binary :all:`. Les jobs APK mobile et espace client refusent un `workflow_run` issu d’un fork.
- Le CI frontend installe MkDocs en Python 3.12 depuis un `requirements.txt` verrouillé par hash (`--require-hashes`).

### Supprimé
- Workflows groupés `ci.yml`, `cd.yml`, `build-mobile-apk.yml` et `build-customer-space-apk.yml`.

## Backend — [2.48.1] — 2026-12-22

### Corrigé
- Le chargement des couleurs de pack entreprise utilise le mapper JSON de Spring Boot 4, pour que l’application démarre.

## Backend — [2.48.0] — 2026-12-21

### Ajouté
- `GET /api/public/customer/showcase` liste les packs tontine publiés (nom, description, visuel) pour la vitrine de connexion de l’espace client, sans coût ni marge.
- Au démarrage, si `COMPANY_SLUG` désigne un pack et que la charte a encore la palette ELYKIA non personnalisée, les couleurs du pack sont appliquées. **Réinitialiser la charte** restaure alors les couleurs du pack.

## Backend — [2.47.2] — 2026-12-21

### Modifié
- Les PDF restants (réception de stock, rapports mensuels, crédits en retard, archives tontine, audits d’annulation, opération journalière, inventaire, recouvrement terrain, reçu de collecte) prennent le nom d’entreprise depuis `PdfBrandProfileProvider`. Le téléchargement APK sert le nom de fichier du manifest.

## Backend — [2.47.1] — 2026-12-18

Corrections issues du lot 1 (multi-instances).

### Corrigé
- **Amorçage local** : le profil `CASHIER` n'avait pas d'entrée dans `security.config.profil-permissions`, ce qui faisait échouer le démarrage. L'entrée est ajoutée ; un profil sans entrée est désormais ignoré avec un avertissement, et un test vérifie que chaque profil déclaré a ses permissions.
- **Jauges Prometheus du stock** : `MetricsScheduler` n'avait pas de verrou utile (les jauges sont locales à chaque instance). Il tourne désormais sur chaque instance, aussi au démarrage, via `@RunOnEveryInstance` ; le test `ScheduledJobsLockTest` accepte cette annotation en plus de `@SchedulerLock`.
- **Mauvais mot de passe** sur `/api/auth/signin` : réponse **401** « Identifiants invalides » au lieu de 500.

## Backend — [2.47.0] — 2026-12-17

Préparation au déploiement multi-instances (lot 1, migration Flyway `V126`).

### Ajouté
- **Redis optionnel** (`REDIS_ENABLED`, base 2, préfixe `elykia:`) : compteurs de débit (authentification, IA, candidatures) partagés et invalidation des caches entre instances. Sans Redis, chaque instance compte et met en cache pour elle.
- **Spring Session JDBC** pour la session de `/oauth2/login` (serveur d'autorisation embarqué).
- Verrou consultatif Postgres autour des initialisations de démarrage (permissions, comptes, licence, paramètres, fournisseurs IA, clients OAuth2).

### Modifié
- Tous les `@Scheduled` portent un `@SchedulerLock` ; un test échoue sinon.
- **Fiches de sortie d'articles** : déposées dans MinIO (`item-release/<jour>/`). Les fiches existantes sur disque sont reprises au démarrage. Sans MinIO, leur impression échoue.
- **Outbox** (photos, justificatifs, rapports, annulations) : le contenu en attente est en base (`file_spool`) au lieu du disque local.
- Les PDF à la demande sont générés en mémoire.

### Changement de configuration
- `SECURITY_OAUTH2_JWK_PRIVATE_KEY_PEM` est obligatoire dès que le serveur OAuth2 embarqué est actif, quel que soit le profil. En développement : `SECURITY_OAUTH2_ALLOW_EPHEMERAL_KEY=true`.
- Report de `V061__cancel_delivered_tontine_delivery.sql` depuis `main` (script seul, sans le code applicatif). Une base `migration-develop` déjà au-delà de V061 doit l'appliquer une fois avec `spring.flyway.out-of-order=true`.

## Backend — [2.46.1] — 2026-12-17

### Sécurité
- **Paramètres** : `/api/parameters` n'est plus ouvert sans connexion. Lecture réservée aux utilisateurs connectés (hors comptes clients), écriture au gestionnaire et aux administrateurs. `GET /api/parameters/enabled/{key}` reste public.
- **Licences** : `create`, `deploy` et `initialize` exigent l'en-tête `X-Vendor-Key` (`SECURITY_LICENCE_VENDOR_KEY`) ; sans clé configurée elles sont fermées. `renew` et `validate` restent publics, avec limitation des tentatives.
- **`/api/test`** : contrôleur supprimé.
- **Actuator** : Traefik (test et prod) ne publie plus que `/api/actuator/health` ; les métriques restent sur le réseau Docker.

## Frontend — [3.31.2] — 2026-12-21

### Modifié
- Les aperçus de reçu crédit et le bandeau d’environnement ne portent plus le nom Amenouveve en dur : le reçu lit la charte entreprise, le bandeau se déduit de l’hôte (`-test`, localhost).

## Frontend — [3.31.1] — 2026-12-21

### Modifié
- **Image Docker** : le bundle de production est compilé une fois dans le CI frontend ; l’image nginx copie `dist/optimize-elykia-ui` au lieu de relancer `npm ci` et `ng build`.

## Frontend — [3.31.0] — 2026-12-17

### Modifié
- **Elykia IA — interface de discussion** : en-tête compact ; réponses mises en forme (Markdown, sans lien ni image) ; défilement respecté pendant la rédaction ; saisie qui s'agrandit ; exemples cliquables à la place des puces techniques.
- **Résultats** : en-têtes en français, montants en FCFA, dates formatées, copie, export CSV et agrandissement.
- **Discussions** : classement par date, recherche, tiroir sur téléphone.

### Corrigé
- Les échecs sont visibles dans la discussion, avec **Réessayer** ; le bouton de suppression n'est plus imbriqué dans un autre bouton.

## Docs & Infra — 2026-12-17

### Ajouté
- **Préparation automatique du serveur au déploiement (`deploy/pre-deploy.sh`)**, appelée par `deploy.sh` en test puis au promote en prod :
  - `ELYKIA_AI_ENCRYPTION_KEY` générée dans le `.env` si elle manque (jamais remplacée ni affichée) ;
  - `POSTGRES_IMAGE` (`pgvector`) choisie selon la Debian de la base existante ;
  - sauvegarde de la base avant une nouvelle version du backend (arrêt du déploiement en cas d'échec) ;
  - arrêt si `JWT_SECRET` est vide, avertissement sans accès Gemini.

### Modifié
- `deploy.sh` : délai du contrôle de santé du backend porté de 90 à 300 secondes (`BACKEND_HEALTH_TIMEOUT`).

## Backend — [2.46.0] — 2026-12-17

### Ajouté
- **Elykia IA — modernisation Spring AI 2.1.0 & Spring Boot 4.2.0 (Lots 0 à 5, migration Flyway `V125`)** :
  - **Administration multi-providers à chaud (`ai_provider_config`)** : table peuplée au premier démarrage depuis les variables d'environnement (sans écraser les modifications ultérieures), clés API chiffrées au repos en **AES-256-GCM** (`AiSecretCipher`, jamais renvoyées en clair), endpoints `GET/PUT /api/v1/ai/admin/providers` et `POST /api/v1/ai/admin/providers/{provider}/activate`, routage dynamique via `AiChatModelRegistry` / `RoutingChatModel`.
  - **Session Memory Spring AI 2.1** (`spring-ai-starter-model-session-jdbc`, `SessionAdvisors`) persistée sur `ai_session*` avec compaction asynchrone.
  - **Streaming SSE** (`POST /api/v1/ai/chat/stream`) exécuté sur **Virtual Threads Java 25** avec propagation `SecurityContext` / `AgencyContext` (`status`, `data`, `sources`, `token`, `done`, `error`).
  - **Architecture agentique optionnelle** (`elykia.ai.agentic-mode=false` par défaut) : `ToolCallingAdvisor`, `SafeGuardAdvisor` et outils `@Tool` (`searchUserGuide`, `inspectSchema`, `executeReadOnlySql`) recevant `AiUserContext` uniquement via `ToolContext`.
  - **RAG modulaire & PGVector** : `spring-ai-rag` (`VectorStoreDocumentRetriever`), `spring-ai-starter-model-google-genai-embedding` (multi-provider `gemini` | `ollama` | `openai`), indexation batch idempotente SHA-256 (`ai_guide_index_meta` via `JdbcClient`), filtrage strict par rôle/profil utilisateur (`PROMOTER`, `STOREKEEPER`, `GESTIONNAIRE`, `ADMIN`).
  - **Observabilité & gouvernance** : colonnes `provider`, `model`, `prompt_tokens`, `completion_tokens`, `total_tokens`, `estimated_cost_usd` sur `ai_query_log`, compteurs Micrometer `ai.tokens.*`, `AiConversationRetentionJob` (ShedLock, `retention-days=90`), et réponse HTTP `429 Too Many Requests` (`AiRateLimitExceededException`).

### Modifié
- **Sécurité SQL & isolation multi-agences** : le SQL généré s'exécute en lecture seule sous un rôle PostgreSQL restreint (`elykia_ai_reader`, `SELECT` sur les seules tables du catalogue) ; `SqlValidator` n'accepte que des `SELECT` avec une liste blanche de fonctions ; `SqlRowLevelFilter` remplace chaque table sensible par sa vue filtrée (agence, commercial, tontine), quelle que soit la forme de la requête, avec plafond `LIMIT`. Tables RH/paie vides pour les profils non autorisés. Catalogue de schéma réaligné sur les colonnes réelles et mise à jour de `sql-examples.json` vers les modèles canoniques (`warehouse_stock_position`, `commercial_stock_request`, `commercial_username`).
- **Modernisation & performance** : retrait de `@Transactional` sur `AiOrchestratorService.process()` (libère les connexions HikariCP pendant les appels LLM), migration de `SqlExecutionService` vers **`JdbcClient`** en transaction `READ ONLY` (`SET LOCAL statement_timeout`), **schema pruning** (8–14 tables pertinentes au lieu de 136), troncature des résultats formatés (20 lignes), `ResilientChatModel` modernisé avec `RetryTemplate`/`RetryPolicy` Spring Framework 7 (backoff + jitter, multi-provider, retry Reactor sur `stream()`) et `Semaphore`, `AiRateLimiter` avec `Clock` injectée et `ReentrantLock`.
- **Déploiement Contabo** : alignement de `deploy/docker-compose.{prod,test}.yml` sur `google-genai` (fin des variables Vertex AI Spring AI 1) et passage à `pgvector/pgvector:pg15-trixie` (même Debian que `postgres:15`, surchargeable par `POSTGRES_IMAGE`), transmission de `ELYKIA_AI_ENCRYPTION_KEY` et des variables IA, modèle par défaut `gemini-3.8-flash` conservé.

### Corrigé
- **Démarrage** : l'application ne s'arrête plus sans identifiants Google quand la recherche sémantique est désactivée ; description du paramètre `CREDIT_SALE_PRICE_SOURCE` ramenée sous 255 caractères (insertion impossible sur une base neuve).
- **Streaming** : la réponse se termine proprement (dispatch asynchrone autorisé), sans texte répété après une coupure ni détail technique envoyé au navigateur ; session rafraîchie sur `401`.
- **Fournisseurs** : cache vidé après validation de la transaction ; clé API à ressaisir si l'URL change.
- **Suivi** : tokens comptés sur tous les appels ; coût estimé à partir de `ELYKIA_AI_PRICE_INPUT_PER_MILLION` / `ELYKIA_AI_PRICE_OUTPUT_PER_MILLION` (0 si non renseignés).
- **Guide (RAG)** : réindexation sans doublons, tous les rôles de chaque page pris en compte.

## Frontend — [3.30.0] — 2026-12-17

### Ajouté
- **Elykia IA (`features/ai-chat/`)** : onglet **Fournisseurs LLM** (`AiProvidersAdminComponent`, réservé `ROLE_ADMIN`/`ROLE_SUPER_ADMIN`, 0 hex / 0 `font-family`) pour configurer modèle/clé API/endpoint et basculer de LLM à chaud ; consommation streaming SSE (`fetch` + `ReadableStream` + `AbortController`) avec bandeau de statut et bouton **Arrêter** ; KPIs tokens consommés et modèle actif dans `AiAdminStatsComponent`.

### Modifié
- Migration complète de `features/ai-chat/` en **composants standalone Angular 21** (`AI_CHAT_ROUTES`, suppression de `AiChatModule` et `AiChatRoutingModule`).
- Conservation du message utilisateur en cas d'erreur d'envoi et alignement de `showSql` sur `health.exposeSql`.

## Backend — [2.45.1] — 2026-12-17

### Fixed

- **Ventes comptant en attente de remise à la mise en production —** `V070` reprenait le compteur réservé sans créer de réservation dans le moteur de stock : la livraison ne consommait pas la réservation (et pouvait être refusée faute de disponible), l'annulation ne la libérait pas. `V124` crée ces réservations à partir du compteur déjà repris, sans le modifier ; les ventes les plus anciennes sont servies d'abord et la part non couverte devient un reliquat.

## Frontend — [3.29.0] — 2026-12-17

### Added

- **Fiche article (report de `main`) —** le bloc Réservations affiche le total réservé et chaque origine (quantité, type, référence, commercial, client, date), pour les profils ayant `ROLE_VIEW_ARTICLE_RESERVATIONS`. La référence d'une vente comptant ouvre cette vente.

## Backend — [2.45.0] — 2026-12-17

### Added

- **Réservations d'article (report de `main`, commit `9fdcd3499`) —** `GET /api/v1/articles/{id}/reservations` liste qui détient la quantité réservée au magasin : vente comptant, demande de stock commercial, transfert entre agences, commande client, ou réservation antérieure sans origine. La table `article_warehouse_reservation` (`V060`) est recalculée par le moteur de stock à la fin de chaque transaction qui réserve, libère ou sort du stock, ainsi qu'au démarrage et chaque nuit. Droit `ROLE_VIEW_ARTICLE_RESERVATIONS` (gestionnaire, magasinier, responsable magasin, secrétaire, admin, super admin).

## Backend — [2.44.0] — 2026-12-17

### Added

- **Clôture d'exercice, fin du lot 1.**
  - Un exercice clos refuse aussi les écritures de ventes, de tontine et de stock datées de cette année : création, suppression et annulation.
  - Numérotation par exercice et par agence à partir de 2027 : versements `VER-2027-<agence>-000001`, dépenses `DEP-…`, remises au gestionnaire `RG-2027-<agence>-0001` ; migration `V123`.

## Frontend — [3.28.1] — 2026-12-17

### Changed

- Les listes des dépenses et des remises affichent le numéro de pièce.

## Backend — [2.43.0] — 2026-12-17

### Added

- **Clôture d'exercice, lot 1** (`.cursor/plans/year_end_closure.plan.md`), à partir de l'exercice 2027.
  - API `/api/v2/finance/fiscal-years` : suivi par agence (points automatiques et attestés), clôture et réouverture d'agence puis d'entreprise, dernier jour ouvré, période complémentaire et jours fériés.
  - Un exercice clos refuse les écritures de caisse de l'année et la réouverture d'un de ses mois.
  - Permissions `ROLE_YEAR_CLOSE_AGENCY`, `ROLE_YEAR_CLOSE`, `ROLE_YEAR_REOPEN` ; migration `V122`.
- Report de `V060__article_warehouse_reservation.sql` depuis `main` (script seul, sans le code applicatif). Une base `migration-develop` déjà au-delà de V060 doit l'appliquer une fois avec `spring.flyway.out-of-order=true`.

## Frontend — [3.28.0] — 2026-12-17

### Added

- Rubrique « Exercice » (Finance & Caisse) : écrans « Clôture de l'exercice » (`/finance/year-end`) et « Calendrier de l'exercice » (`/finance/year-end/settings`).
## Frontend — [3.27.1] — 2026-12-17

### Fixed

- **Tableaux de bord BI** (général, ventes, stock, recouvrement) : les indicateurs protégés par permission ne s'affichaient pour aucun profil, faute d'import de `NgxPermissionsModule`.
- **Fiche client, liste des crédits** : les colonnes `P.U.` et `Total` restaient masquées, faute d'import de la directive `*appIfUnitPrice`.

## Backend — [2.42.0] — 2026-12-16

### Added

- **Étape 6 — Raccordement clôture d'exercice annuel (Lot 6.3, `.cursor/plans/year_end_closure.plan.md`).**
  - **Synthèse de préparation à la clôture (`GET /api/v1/pilotage/insights/year-end-readiness`)** : `YearEndClosureReadinessService` (cloisonné par agence, accès restreint aux profils paie/admin) agrégeant les 4 points d'interface de la migration 2027 : dettes du personnel & encours avances/prêts paie (`CH-19`), avoirs commerciaux (`CommercialCreditBalanceRepository.sumBalanceByAgency`, `RG-40`), soldes comptes clients incluant surplus/reliquats de packs tontine (`AccountRepository.sumActiveAccountsBalanceByAgency`, `CH-06 A`), et compteurs clients archivés isolés de l'historique comptable figé (`RG-09`).

### Fixed (revue PR #374)

- `GET /api/v2/staff/by-user/{userId}` : fiche personnel liée à un compte, limitée à l'agence courante (204 sinon).
- Test PostgreSQL des agrégats de la synthèse de clôture (`sumActiveAccountsBalanceByAgency`, `sumBalanceByAgency`).

## Frontend — [3.27.0] — 2026-12-16

### Changed & Added

- **Étape 6 — Migration complète du module `admin` & écrans actifs résiduels (Lot 6.1, `2455 hex / 468 font` → `1744 hex / 364 font`).**
  - **Module `admin` 100 % standalone & `--ely-*` (`0 hex / 0 font-family`)** : suppression de `UserModule`/`UserRoutingModule`, `SecurityModule`/`SecurityRoutingModule`, `CustomerActivityAuditModule`/`CustomerActivityAuditRoutingModule`, `ParametersModule`/`ParametersRoutingModule` ; nouvelles routes lazy `USER_ROUTES`, `SECURITY_ROUTES`, `CUSTOMER_ACTIVITY_AUDIT_ROUTES`, `PARAMETERS_ROUTES` ; épuration complète de `features/company-settings/` (`WHITE_HEX`/`DEFAULT_PRIMARY_HEX` centralisés dans `color-palette.util.ts`).
  - **Fiche utilisateur (`RG-05`)** : affichage du lien direct vers le dossier personnel (`/equipe/personnel`) et du statut RH (`Actif`, `Suspendu`, `Sorti`, `En congé`) dans `UserDetailsComponent`.
  - **Écrans actifs résiduels & briques partagées à `0 hex / 0 font-family`** : `carnet-ecart`, `cash-desk`, `article`, `article-type`, `inventory`, `notifications`, `ai-chat`, `dashboard`, `dashboard-chart`, `auth`, `license`, `shared/components`, `shared/report-ui`. Les seuls compteurs résiduels de `.github/design-tokens-baseline.json` correspondent au code `@Deprecated(forRemoval = true)` réservé au Lot 6.2 post-production.

### Fixed (revue PR #374)

- **Graphiques** : les tokens `--ely-*` sont résolus avant d'être passés à Chart.js et ApexCharts.
- **Couleurs** : texte secondaire et bordures claires ne sont plus en bleu accent ; les erreurs repassent en `status-late` et les fonds de succès en `status-ok-bg`.
- **Paramètres société** : le champ couleur suggère à nouveau un code avec `#`.
- **Fiche utilisateur** : seule la fiche liée est chargée, le badge est réinitialisé au changement d'utilisateur et le lien ouvre l'annuaire filtré sur le matricule.

## Backend — [2.41.1] — 2026-12-17

### Fixed (revue PR #370 — Pilotage)
- **Rentabilité des agents** : ventes, marge et recouvrements calculés à la source sur la période demandée ; les instantanés `commercial_performance` hebdomadaires et mensuels se chevauchaient et étaient additionnés.
- **Périmètre agence** : un commercial sans commission sur la période reste classé.
- **Taux de renouvellement** : `renouvelés / (renouvelés + dormants)`, sans les clients créés dans le cycle.

## Frontend — [3.26.1] — 2026-12-17

### Fixed (revue PR #370 — Pilotage)
- Style des boutons Material rétabli sur `/report`.
- Tableaux de bord BI (vue globale, ventes, recouvrements, stock) de nouveau réservés à `ROLE_REPORT`.
- `/bi/insights` : un refus d'accès ou une panne s'affiche, au lieu d'un écran vide ou d'un « Aucune donnée ».
- Graphique des retards : la tranche la plus grave reprend un rouge foncé.

## Backend — [2.41.0] — 2026-12-16

### Added

- **Étape 5 — Pilotage & Rapports (`reporting` & `bi`, Lot 5.1).**
  - **API Paie en lecture seule (`payroll :: api`)** : ajout de `PayrollReportingApi` et `PayrollReportingService` (`ledger`, `outstanding`, `variableCostByCommercial`), exposés aux modules `reporting` et `bi` (vérifié par `ModularityTests`), avec cloisonnement strict par agence.
  - **Insights Pilotage (`GET /api/v1/pilotage/insights/**`)** : `PilotageInsightsService` et `PilotageInsightsController` exposant les compteurs Clients 2027 (`Actifs`/`Dormants`/`Archivés`/`En attente` + taux de renouvellement par commercial, `RG-39`), la synthèse Packs Tontine sans double comptage (`RG-44`/`RG-45`, masquage financier `RG-48`), l'échéancier des contrats (`horizonDays`), le livre de paie consolidé et l'encours avances/prêts (accès restreint aux permissions paie/personnel).
  - **Rentabilité des agents (`GET /api/v1/bi/agents/profitability`)** : `BiAgentProfitabilityService` et `BiAgentProfitabilityController` classant les agents par contribution nette (ventes, recouvrements et marge générée vs coût variable de rémunération, ratio marge/coût, `RG-51`/`RG-52`/`PU-19`).

## Frontend — [3.26.0] — 2026-12-16

### Changed & Added

- **Étape 5 — Migration complète du module `pilotage` (`Lot 5.2`, `514 hex / 39 font` → `0 / 0`).**
  - **`features/bi/` (`123 hex / 0 font` → `0/0`)** : suppression de `BiModule`/`BiRoutingModule`, passage 100 % standalone (`BI_ROUTES`, `loadComponent`), résolution dynamique des palettes Chart.js depuis les tokens `--ely-*` via `getComputedStyle` (`bi-theme-palette.util.ts`).
  - **`features/report/` (`391 hex / 39 font` → `0/0`)** : suppression de `ReportModule`/`ReportRoutingModule`, passage 100 % standalone (`REPORT_ROUTES`, `loadComponent`) et migration intégrale aux tokens `--ely-*`.
  - **Nouvel écran `/bi/insights` (`BiInsightsDashboardComponent`)** : synthèses Clients 2027, Packs Tontine, Masse salariale & Contrats, et classement Rentabilité des agents, raccordé au registre `app-modules.registry.ts` et au service `PilotageInsightsApiService`.
  - **Baseline CI** : `.github/design-tokens-baseline.json` abaissé à `2455 hex / 468 font-family` (module `pilotage` à `0 / 0`).

## Backend — [Unreleased] — 2026-12-15

### Fixed (revue PR #366 — Personnel & Paie)
- **Trésorerie** : `payPayslip`, `disburseAdvance`, `createLoan` et le solde de tout compte créent désormais un mouvement (`PAYROLL_SALARY_PAYMENT` / `PAYROLL_ADVANCE` / `PAYROLL_LOAN`) avec contrôle des fonds, via `PayrollTreasuryGateway` (CASH→COFFRE, MOBILE_MONEY→FLOOZ, BANK_TRANSFER→BANQUE).
- **Retenues partielles** : reliquats d'avances, d'échéances de prêt et de retenues reportés (échéance suivante ou nouvelle retenue du mois suivant) ; reprise des éléments en attente des mois précédents.
- **Cohérence bulletin/retenues** : `validate` recalcule à blanc et refuse si les données ont changé depuis la préparation ; nouvel endpoint `POST /api/v2/payroll/runs/{id}/refresh`.
- **Concurrence** : verrous pessimistes sur campagne, bulletin, avance et solde de tout compte.
- **Séparation des tâches** : plus de repli sur `"System"` ; interdiction de traiter sa propre avance, son prêt ou son bulletin.
- **Chevauchement** : campagne globale et campagne d'agence ne peuvent plus coexister pour un même mois.
- **Self-service** : DTO dédiés, bulletins des seules campagnes validées ; `ROLE_PAYROLL_PREPARE` retiré du rôle self-service.
- **Avances/prêts** : refus sans contrat actif avec salaire ; échéance de prêt plafonnée à 50 % du fixe ; `listLoans` borné.
- **Dettes** : `DebtService.settleFromPayroll` prend un `BigDecimal` (plus d'arrondi `ceil`).
- **Sécurité** : `AuthTokenFilter` refuse les comptes désactivés (access token encore valide) ; injection de `RefreshTokenService` obligatoire.

## Backend — [2.40.0] — 2026-12-15

### Added

- **Étape 4 — Personnel & Paie (nouveau 21ᵉ module Spring Modulith `payroll` + enrichissement `organization` & `securities`, migrations Flyway `V116`–`V121`).**
  - **Annuaire personnel, contrats & alertes (`Lot 4.1`, `V116`–`V117`)** : tables `staff_job_role_ref`, `staff_contract_type_ref`, `staff_member` (backfill 1:1 depuis `promoter`), `staff_document`, `staff_change_history`, `staff_contract` (contrainte `EXCLUDE USING gist` anti-chevauchement), `staff_contract_amendment` et `staff_alert_log` ; durcissement `UserDetailsImpl.isEnabled()` + révocation immédiate des `RefreshToken` sur `UserService.setActive(id, false)` (`RG-05`) ; `StaffDirectoryService`, `StaffContractLifecycleService`, `StaffContractAlertScheduler` (J-30/J-15/J-7/J0 idempotent, `Clock` injectée) et `/api/v2/staff/**`.
  - **21ᵉ module Modulith `payroll` — Barèmes & gains quotidiens (`Lot 4.2`, `V118`–`V119`)** : module `CLOSED` avec interface `api`, tables `payroll_role_scale`, `payroll_scale_rule`, `payroll_contract_rate_override`, `payroll_scale_history`, `payroll_daily_earning`, `payroll_daily_earning_line`, `payroll_earning_adjustment` (`RG-22`) et `payroll_earning_dispute` (`RG-31`) ; `CommissionScaleService` (résolution agence/global + simulateur) et `DailyEarningsCalculator`.
  - **Retenues, campagnes de paie, bulletins & solde de tout compte (`Lot 4.3`, `V120`–`V121`)** : `DebtSettlementMode.SALARY_DEDUCTION` + `DebtService.settleFromPayroll`, natures `TreasuryMovementNature.PAYROLL_ADVANCE` / `PAYROLL_LOAN` / `PAYROLL_SALARY_PAYMENT` (`REQUIRES_FUNDS`), tables `payroll_salary_advance` (plafond 50 %), `payroll_staff_loan` + échéancier, `payroll_deduction_item`, `payroll_run` (`UNIQUE NULLS NOT DISTINCT`), `payroll_payslip` (code `ELY-PAY-*`), `payroll_payment` et `staff_exit_settlement` (checklist 6 points) ; double contrôle `preparedBy != validatedBy` (`CH-22 = B`), gel des gains à la validation et self-service `/api/v2/payroll/my-remuneration` (`RG-28`).
  - **Catalogue IA & Guide** : 6 tables personnel non sensibles ajoutées à `schema-catalog.json` (tables salariales `payroll_*` exclues conformément au plan §7), chapitre `personnel_paie.md` ajouté et index RAG `user-guide-index.json` régénéré.

## Frontend — [3.25.0] — 2026-12-15

### Added

- **Écrans Personnel & Paie (100 % standalone Angular 21, `--ely-*`, 0 hex) & fin migration tokens `equipe`/`debt`.**
  - Nouvelle feature lazy-loaded `features/staff/` (`/equipe/personnel`, `/equipe/contracts`, `/equipe/remuneration/scales`, `/equipe/payroll`, `/my-profile`, `/my-remuneration`), `StaffPayrollApiService` et registre `app-modules.registry.ts`.
  - Migration à `0 hex / 0 font-family` des features `commercial`, `gestion`, `locality`, `recruitment` et `debt` (cliquet `design-tokens-baseline.json` abaissé à `2969 hex / 507 font-family`).

## Mobile — [3.9.1] — 2026-12-21

### Modifié
- L’écran de connexion, les tickets et les rapports journaliers lisent le nom, le logo et le slogan de `/api/public/company/branding`, avec cache local hors ligne. L’APK Android prend le libellé et les icônes du pack entreprise.

### Corrigé
- Le mock E2E smoke expose `GET /api/v1/tontines/sessions/operational`, pour que le tableau de bord tontine charge les membres seedés (BOBO DIOUF, VITOR NOUHNA).

## Mobile — [3.9.0] — 2026-12-15

### Added

- **SQLite `v49` — Miroir local-first Personnel & Paie.**
  - 6 tables locales ajoutées dans `MigrationService.migrateToV49` et `DatabaseService.createTables()` (`payroll_remuneration_summary_copy`, `payroll_daily_earning_copy`, `payroll_deduction_preview_copy`, `payroll_active_scale_copy`, `payroll_advance_request_local`, `payroll_payslip_copy`).
  - `PayrollMirrorRepository` transactionnel, filtré par `commercialUsername`, avec estimateur local de commissions hors ligne (`CH-11 = B`).

## Backend — [2.39.0] — 2026-12-15

### Added

- **Étape 3 — Packs Tontine prédéfinis (migrations Flyway `V113__tontine_packs_catalog_and_enrollment.sql`, `V114__tontine_pack_tracking_and_delivery.sql`).**
  - **Catalogue, répartition prorata & permissions (`Lot 3.1`)** : tables `tontine_pack`, `tontine_pack_agency`, `tontine_pack_item`, `tontine_pack_history`, `tontine_member_pack_history`, extension `tontine_member` (`tontine_pack_id`, `formula_type`, `pack_chosen_at`) et `tontine_membership_request`, permissions `ROLE_TONTINE_PACK_MANAGE` / `ROLE_TONTINE_PACK_CHANGE_APPROVE` et 6 paramètres `TONTINE_PACK_*` dans `application.yml`.
  - **Moteurs métier (`TontinePackAllocator`, `TontinePackCatalogService`, `TontinePackEnrollmentService`)** : composition ≥ 2 articles distincts (`RG-01`), valorisation grille tontine (`RG-02`), répartition prorata au franc entier avec report d'arrondi sur la plus forte ligne (`RG-37`), publication figée (`RG-06`), duplication vers `DRAFT` (`RG-07`), verrou pessimiste et fermeture auto à 100 % du quota (`RG-05`), mise minimale `200` FCFA/j (`RG-10`), changement de pack dans le délai ou soumis à approbation (`RG-15`), masquage strict coût/marge hors `ROLE_TONTINE_PACK_MANAGE` (`RG-48`).
  - **Suivi collecte, besoins, substitutions & bilan (`Lot 3.2`)** : tables `tontine_pack_substitution_request` et `tontine_pack_need_snapshot`, extensions `tontine_delivery` / `tontine_delivery_item`, `TontinePackTrackingAndDeliveryService`, nature de trésorerie `TreasuryMovementNature.TONTINE_SURPLUS_REFUND` (`REQUIRES_FUNDS`), contrôleur REST `/api/v2/tontine/packs/**` et endpoint espace client `GET /api/customer/tontine/packs`.
  - **Catalogue IA & Guide** : `schema-catalog.json` enrichi (+7 tables + colonnes packs) et index RAG `user-guide-index.json` régénéré.

## Frontend — [3.24.0] — 2026-12-15

### Added

- **Écrans Packs Tontine v2 (100 % standalone Angular 21, `--ely-*`, 0 hex).**
  - `/tontine/packs` (`TontinePacksCatalogComponent`), `/tontine/packs/tracking` (`TontinePacksTrackingComponent`), `/tontine/packs/needs` (`TontinePacksNeedsComponent`) et `/tontine/packs/dashboard` (`TontinePacksDashboardComponent`), client API `TontinePackV2Service`, routes lazy dans `tontine.routes.ts` et section **Packs prédéfinis** dans `app-modules.registry.ts`.

## Mobile — [3.8.0] — 2026-12-15

### Added

- **SQLite `v48` — Alignement Tontine Lot 9 & Packs Tontine hors ligne.**
  - Collectes deux dates (`cotisationDate`, `receivedOn` sur `tontine_collections`), prise en charge des statuts v2 `ORDER_AWAITING`, `READY` et `SETTLED_NO_DELIVERY` dans `tontine-delivery-status.util.ts`.
  - Tables locales `tontine_packs` & `tontine_pack_items`, colonnes pack sur `tontine_members` / `tontine_deliveries`, et référentiel local-first `TontinePackRepository`.

## Customer-space — [0.25.2] — 2026-12-22

### Corrigé
- Sur ordinateur, la barre de recherche, la cloche et le salut restent visibles au-dessus de chaque écran, y compris **Aide & Support**.
- **Aide & Support** : icône d’envoi lisible sur le bouton, carte agence avec le lieu et le rôle de l’agence, formulaire aligné sur la maquette.
- Sur **Tontine**, la carte de cumul n’est plus écrasée en colonnes, et le détail reste accessible sans doubler la même session.
- Les montants restants et les activités récentes s’affichent en **FCFA**.

## Customer-space — [0.25.1] — 2026-12-22

### Modifié
- **Aide & Support** reprend la composition de la maquette sur téléphone et ordinateur : carte **Service Client Direct**, agence, questions fréquentes et **Envoyer la demande**. Téléphone, e-mail, adresse et horaires restent ceux de la charte.
- Les montants s’affichent au format français. L’en-tête téléphone reprend l’initiale du nom d’entreprise, le numéro de membre et une pastille claire. L’accueil superpose le texte sur le visuel. Les lots tontine affichent l’image du pack lorsqu’elle correspond.

## Customer-space — [0.25.0] — 2026-12-22

### Ajouté
- Sur téléphone, **Accueil** et **Tableau** sont deux écrans distincts. L’accueil présente le visuel, l’aperçu tontine / crédit et les cartes d’offres. Le tableau de bord reprend la carte crédit, les raccourcis et les activités récentes.

### Modifié
- La connexion, l’en-tête et les onglets téléphone suivent la même composition moderne pour toutes les entreprises. Les couleurs, le logo et les visuels restent ceux de la charte.
- Les onglets sont **Accueil**, **Tableau**, **Tontine**, **Crédits** et **Profil**. Le catalogue s’ouvre depuis la recherche, l’accueil ou **Commander**.
- **Tontine**, **Cotisation tontine**, le détail d’un crédit, **Profil**, le catalogue, le panier, le paiement, les notifications et **Aide & Support** reprennent cette disposition, avec les montants et parcours déjà servis (crédit, packs, Mobile Money).
- Sur le détail d’un crédit, **Reste à payer** reprend le solde de l’achat. **3 mises** et **5 mises** proposent un multiple de la mise journalière, plafonné au reste. **Profil** affiche le numéro de membre déjà connu de la session.
- Après connexion, l’espace s’ouvre sur **Accueil**.

## Customer-space — [0.24.0] — 2026-12-22

### Ajouté
- Sur ordinateur, **Accueil** et **Tableau de bord** sont deux écrans distincts. L’accueil présente les visuels, les packs et un aperçu tontine / crédit. Le tableau de bord reprend les indicateurs, les dernières opérations et les actions **Payer** / **Effectuer un versement**.
- L’écran **Aide & Support** affiche le téléphone, l’adresse et les questions fréquentes de la charte. **Envoyer la demande** ouvre la messagerie du client.

### Modifié
- Le menu desktop suit la composition des maquettes : **Accueil**, **Tableau de bord**, **Tontine**, **Mes achats à crédit**, **Catalogue & Commander**, **Panier**, **Mon profil**, **Aide & Support**. Les couleurs restent celles de la charte de l’entreprise.
- **Mes achats à crédit**, **Tontine**, **Effectuer une cotisation**, **Mon profil** et le panier desktop reprennent la disposition des maquettes, avec les montants et parcours déjà servis par l’API (crédit, packs, Mobile Money). Le **Tableau de bord** affiche le visuel du pack à côté de **Voir les lots**.
- Après connexion sur ordinateur, l’espace s’ouvre sur **Accueil**. Le téléphone conserve **Accueil** mobile.

## Customer-space — [0.23.1] — 2026-12-22

### Modifié
- La connexion, le menu, la barre haute et l’accueil desktop suivent la même composition moderne pour toutes les entreprises. Les couleurs et les visuels restent ceux de la charte (ELYKIA par défaut, pack entreprise sinon).
- L’accueil desktop s’intitule **Tableau de bord** et présente le bandeau, les cartes d’offres, les activités et la carte crédit avec **Payer**.

## Customer-space — [0.23.0] — 2026-12-21

### Ajouté
- Connexion desktop en vitrine : carrousel, cartes packs ou offres de l’entreprise, indicatif **+228**, aide et lien **Retour au site**. Le parcours téléphone → PIN ou SMS reste le même.
- Coque desktop : barre haute (recherche catalogue, notifications, nom du client) et menu latéral aux couleurs de la charte.
- Accueil desktop : bandeau visuel, indicateurs **Achats**, **Crédit restant** et **Dernière activité**, carte crédit avec **Payer**.

### Modifié
- Les couleurs ELYKIA restent le défaut. Un déploiement `amenouveve-yaveh` copie les visuels du pack et, côté serveur, applique les couleurs de la maquette tant que la charte n’a pas été personnalisée.

## Customer-space — [0.22.3] — 2026-12-21

### Corrigé
- Les tests catalogue et panier vident le panier de session avant chaque cas, pour que la quantité ajoutée ne dépende plus de l’ordre d’exécution.

## Customer-space — [0.22.2] — 2026-12-21

### Corrigé
- Le smoke d’indisponibilité attend le nom d’entreprise `AMENOUVEVE-YAVEH`, tel qu’affiché à l’écran.

## Customer-space — [0.22.1] — 2026-12-21

### Modifié
- CGU, confidentialité, tontine, indisponibilité, permissions appareil et suppression de compte interpolent le nom d’entreprise. L’APK launcher s’appelle **Amenouveve-yaveh** pour le pack actuel. Les fichiers MinIO suivent `{slug}-customer-{canal}-v{version}.apk`.

## Customer-space — [0.22.0] — 2026-12-15

### Added

- **Packs Tontine & statuts v2.** Extension de `TontineDeliveryStatus` (`ORDER_AWAITING`, `READY`, `SETTLED_NO_DELIVERY`), consommation de `GET /api/customer/tontine/packs` et sélecteur de pack (ou formule libre) dans `TontineJoinPage` avec transmission de `tontinePackId`.

## Backend — [2.38.0] — 2026-12-14

### Added

- **Étape 2 — Archivage des clients dormants par agence, compteurs `RG-39` & Espace Client (`DORMANT`/`ARCHIVED`).**
  - `ClientArchiveService` (`ROLE_CLIENT_ARCHIVE_DORMANT`) : prévisualisation par agence (`GET /api/v1/clients/archive-preview?agencyId=...`), export CSV sécurisé (`GET /api/v1/clients/archive-preview/export?agencyId=...`) et archivage confirmé des seuls dormants sans opération en cours (`POST /api/v1/clients/archive`, protection `RG-33`, journalisation `client_status_history`).
  - Tableau de bord module Clients (`GET /api/v1/clients/dashboard`) & `ClientsNavigationProvider` (`AttentionPointProvider` / `FeatureBadgeProvider`) : comptage strict des clients `ACTIVE` (`RG-39`), ventilation renouvelés vs créés dans le cycle, dormants, archivés, renouvellements des 7 derniers jours par utilisateur et anomalies hors ligne.
  - Espace Client (`CustomerOnboardingService`, `CustomerPortalService`, `CustomerAuthController`) : consultation et encaissement d'opérations existantes autorisés en `DORMANT`/`ARCHIVED` (`CH-04 B`), blocage des nouvelles commandes, adhésions tontine et déclarations avec le code stable `CLIENT_RENEWAL_REQUIRED`, et exposition publique de `GET /api/customer/auth/validation-rules` (`RG-01`).

### Fixed

- L'archivage relit chaque dossier sous verrou et n'écrit plus `ARCHIVED` si le client n'est plus dormant ou a une opération en cours entre-temps.
- Les compteurs « actifs créés dans le cycle » et « avec un crédit en cours » ne portent que sur les clients `ACTIVE` du cycle configuré. Le lien d'archivage du tableau de bord n'apparaît qu'avec le droit d'archiver.
- L'activation d'une inscription en ligne applique les règles d'identité, de pièce et de lieu (`RG-01`). Un identifiant d'agence nul ou négatif est refusé, et l'export CSV neutralise une formule précédée d'espaces.

## Frontend — [3.23.0] — 2026-12-14

### Added

- **Archivage des clients dormants par agence (`/client/archive`, `PU-06`).** Écran standalone Angular 21 (`--ely-*`) : sélection d'agence, prévisualisation des dormants et clients protégés par une opération en cours, téléchargement CSV et confirmation via `AlertService`. Entrée `clients.archive` ajoutée dans `app-modules.registry.ts`.

### Changed

- **Achèvement de la migration design tokens (`--ely-*`, `0 hex / 0 font-family`) du module Clients.** Migration complète de `features/account/`, `features/client-registrations/`, `features/customer-payments/` et `features/mobile-money-config/`, avec mise à jour de `.github/design-tokens-baseline.json`.
- **Comptes, inscriptions en ligne et paiements en ligne** sont chargés en composants autonomes (`account.routes.ts`, `client-registrations.routes.ts`, `customer-payments.routes.ts`).

### Fixed

- Changer d'agence efface la prévisualisation en cours. La confirmation d'archivage ne part qu'une fois, pour l'agence affichée, et la liste charge toutes les agences.

## Customer-space — [0.21.0] — 2026-12-14

### Added

- **Gestion des statuts `DORMANT` / `ARCHIVED` & règles communes `RG-01`.**
  - `DashboardPage` (mobile et desktop) : bandeau dédié invitant à mettre à jour le dossier pour 2027 tout en conservant la consultation des achats et tontines en cours.
  - `CartPage` et `TontineJoinPage` (mobile et desktop) : désactivation des actions de soumission avec bandeau explicatif lorsque le dossier requiert un renouvellement.
  - `AuthPage` : consommation de `GET /api/customer/auth/validation-rules` pour aligner l'âge minimum et les préfixes/numéros interdits avec le web et le mobile (`RG-01`).
  - Tests unitaires Karma/Jasmine (`cart.page.spec.ts`, `togo-phone.validator.spec.ts`) et spec E2E Playwright (`e2e/specs/dashboard/dormant-renewal.spec.ts`).

### Fixed

- Le panier et l'adhésion tontine relisent le statut du dossier à l'ouverture. L'écran « Mon dossier » applique les formats de pièce et l'obligation de photo renvoyés par le serveur. Le téléphone est revalidé quand les règles arrivent, y compris un préfixe vide ou un numéro interdit saisi avec des espaces.

## Backend — [2.37.1] — 2026-12-14

### Fixed

- **Validation Clients 2027 — classement, recherche agence, renouvellement et gardes.** Une création suit la dernière bascule (saisie d'avant la coupure = dormant, aucune bascule = actif). Les fiches historiques sans statut passent à actif (`V111`). La recherche agence compare le téléphone et la pièce normalisés, tient compte des trois commerciaux et refuse une autre agence. Le renouvellement via la mise à jour (`renew=true`) refuse une inscription en attente ou refusée et applique les règles de renouvellement. Les règles communes (téléphone confirmé, photo de pièce, type de pièce connu) s'appliquent toujours. L'archivage échoue si le contrôle des opérations en cours est absent ; le solde de compte et le solde d'adhésion bloquent seulement s'ils sont positifs. Une opération synchronisée avec le marqueur `X-Local-Renewal-Attempt-Id` est acceptée, le client reste dormant, et l'anomalie est journalisée (`V112`, `client_renewal_anomaly`). La bascule de production valide par lots. L'historique d'une fiche n'est visible que pour son commercial, ou pour un profil d'administration.

## Backend — [2.37.0] — 2026-12-14

### Added

- **Validation Clients 2027, cycle de vie & traçabilité complète (migrations Flyway `V110__client_validation_reference_config.sql`, `V111__client_lifecycle_states_and_history.sql`).**
  - **Référentiel dynamique (`RG-01`–`RG-05`)** : tables `client_validation_config` et `client_id_card_type`, `ClientValidationRulesService` (âge minimum `18` ans, préfixes téléphoniques nationaux, liste blanche de pièces d'identité, longueur minimale de pièce, liste noire des valeurs génériques, photo de pièce obligatoire par défaut, renouvellement web activé) exposées via `GET/PUT /api/v1/clients/validation-rules` (`ROLE_CLIENT_VALIDATION_SETTINGS`).
  - **Cycle de vie `DORMANT` / `ARCHIVED`, bascule annuelle idempotente & archivage manuel (`RG-06`–`RG-17`, `RG-33`)** : extension de `ClientActivationStatus` (`PENDING`, `ACTIVE`, `REJECTED`, `DORMANT`, `ARCHIVED`), champs de traçabilité sur `Client` (`captured_at`, `last_renewed_at`, `last_renewed_by`, `phone_verified_with_client`, `active_cycle_year`), journaux `client_status_history`, `client_field_change_history` (`ClientHistoryService`, `GET /api/v1/clients/{id}/history`) et `client_rollover_run` (`ClientRolloverService`, `POST /api/v1/clients/rollover`, `GET /api/v1/clients/rollover/runs`).
  - **Renouvellement, recherche agence exacte & archivage protégé** : `ClientRenewalService` (`POST /api/v1/clients/{id}/renew`, `GET /api/v1/clients/agency-lookup` par téléphone ou numéro de pièce exact `CH-06 A`), `POST /api/v1/clients/{id}/archive` et `POST /api/v1/clients/archive-dormant` (`ROLE_CLIENT_ARCHIVE_DORMANT`) garantissant `RG-33` (refus/exclusion si crédit, commande, tontine ou solde de compte en cours via le port SPI sans cycle Modulith `ClientOngoingOperationPort` + 3 adaptateurs `client`/`sale`/`tontine`).
  - **Garde serveur `RG-31` & filtres API** : `ClientActiveStatusGuard` posé sur les 12 points d'entrée d'opérations nouvelles (`AccountService`, `CreditSaleService`, `RattrapageCreditService`, `OrderService`, `PosCashSaleService`, `TontineService`, `TontineMembershipRequestService`, `AdhesionService`, `CustomerOnboardingService`), et support du paramètre `activationStatus` sur `GET /api/v1/clients` et `GET /api/v1/clients/elasticsearch`.
  - **Catalogue IA & Guide** : `backend/src/main/resources/ai/schema-catalog.json` enrichi (+5 tables + 5 colonnes `client`) et index RAG `user-guide-index.json` régénéré.

## Frontend — [3.22.1] — 2026-12-14

### Fixed

- **Formulaire client — le test de création ne lit plus les types de pièce tant que les règles ne sont pas prêtes.** Le sélecteur de pièce retombe sur les types par défaut si la configuration n'est pas encore chargée.

## Frontend — [3.22.0] — 2026-12-14

### Added

- **Module Clients — Validation 2027, 100 % standalone Angular 21 & tokens `--ely-*` (0 hex / 0 fontFamily).**
  - **Migration complète de `features/client/`** : suppression de `ClientModule` et `ClientRoutingModule` au profit de `client.routes.ts` (`CLIENT_ROUTES`) et de composants 100 % standalone (`ClientListComponent`, `ClientDetailsComponent`, `ClientAddComponent`, `ClientViewComponent` et 4 sous-composants), entièrement raccordés aux tokens `--ely-*` (baseline `client` ramenée de `141 hex / 20 fontFamily` à `0 / 0`).
  - **Nouvel écran `Validation & Bascule` (`/client/validation-settings`, `ClientValidationSettingsComponent`)** : édition des listes de référence `RG-03`, déclenchement de la bascule annuelle idempotente, journal des bascules et archivage manuel des dormants éligibles (`RG-33`), enregistré dans `app-modules.registry.ts`.
  - **Parcours renouvellement & historique (`RG-27`–`RG-30`)** : filtre par défaut `Actifs` + pastilles `Dormants` / `Archivés` / `Tous` et badges `Client 2027` / `Dormant` / `Archivé` dans la liste, bandeau d'avertissement + bouton **« Mettre à jour pour continuer »** et onglet **« Historique des états & modifications »** dans la fiche 360°, formulaire unifié (`/client/add`, `/client/add/:id`, `/client/renew/:id`) avec validation dynamique (`rules.minAge`, préfixes, types de pièces, liste noire), confirmation téléphone, **capture pièce par webcam ou dépôt de fichier** (`RG-29`) et checklist live `RG-02`. Sélecteurs actifs alignés sur `sale-new` et `tontine-enroll`.

## Mobile — [3.7.0] — 2026-12-14

### Added

- **Validation Clients 2027 local-first (SQLite `v47`), double vue & renouvellement hors ligne prioritaire.**
  - **Schéma SQLite `v47` & règles hors ligne** : migration `migrateToV47` (colonnes `capturedAt`, `lastRenewedAt`, `lastRenewedBy`, `phoneVerifiedWithClient`, `activeCycleYear`, `pendingRenewal` sur `clients` + table cache `client_validation_rules_cache`), utilitaire unifié `client-validation.util.ts` et service `ClientValidationRulesService` (rafraîchissement API + cache hors ligne + `lookupInAgency` exact `CH-06 A`).
  - **Double vue « Clients 2027 » / « Clients existants » (`RG-18`–`RG-26`)** : onglet **Clients 2027** sélectionné par défaut à chaque ouverture avec compteurs et état vide Jour 1, exclusion des `ARCHIVED` à la synchronisation (`RG-26`), recherche étendue par numéro de pièce, recherche agence exacte, bandeau **« Mettre à jour pour continuer »** sur la fiche dormante (recouvrements en cours conservés `CH-04 B`), verrouillage nom/prénom sur fiche déjà synchronisée (`RG-23`), formulaire `new-client` / `edit-client` (`?mode=renew`) avec interrupteur de vérification téléphone et checklist live `RG-02`, et filtrage actif par défaut dans `ClientSelectorModalComponent` (`RG-24`).
  - **Renouvellement hors ligne prioritaire (`CH-05 A`, `RG-21`–`RG-22`)** : un client renouvelé hors ligne repasse immédiatement actif localement (`pendingRenewal = 1`, protégé contre la purge), et `ClientSyncService.syncPendingRenewals()` s'exécute en tête de `syncAll` via `POST /api/v1/clients/{id}/renew` avant toute vente, commande ou tontine dépendante (rollback en `DORMANT` en cas de refus 4xx).

## Docs & Infra — Plan d'implémentation 2027 — 2026-12-14

### Added

- **Docs — Plan d'implémentation étape par étape des chantiers 2027 (`.cursor/plans/plan_implementation_migration_2027.plan.md`).** Audit vérifié du code réel de `migration-develop` (`Backend 2.36.0` / `V109`, `Frontend 3.21.0`, `Mobile 3.6.0` / SQLite `v46`, `Customer-space 0.20.0`) à partir de `.cursor/plans/ordre_migration_frontend_2027.plan.md` et des trois cahiers des charges de décembre 2026 (`Validation des clients 2027`, `Packs tontine prédéfinis`, `Gestion du personnel`) : feuille de route en 7 étapes (Étapes 0 à 6) réalignée sur les modules déjà livrés (Finance lots 1–8, Tontine lots 1–7 & 10, façade OAuth2), inventaire complet des 12 points d'entrée `RG-31`, architecture Spring Modulith (`ClientOngoingOperationPort` + futur 21ᵉ module `payroll`), réservations Flyway (`V110`–`V120+`) et SQLite (`v47`–`v49`), impacts ciblés sur les modules déjà migrés, matrice des arbitrages `CH-xx`/`Q-xx`, table `elykia-operations-rigor` et runbook de bascule 2027.

## Docs & Infra — Façade OAuth2 / OIDC & Contabo — 2026-12-10

### Added

- **Architecture & Exploitation OAuth2 (`ADR-003` & runbook).** Ajout de `docs/adr/ADR-003-oauth2-security-facade.md`, du guide de migration zéro-downtime `docs/security-oauth2-migration.md` (Keycloak `EXTERNAL` + serveur embarqué `EMBEDDED` + rotation RSA sans coupure), des variables `SECURITY_AUTH_MODE` / `SECURITY_OAUTH2_*` (défaut `JWT`) dans `deploy/docker-compose.prod.yml` et `deploy/docker-compose.test.yml`, des deep links OAuth2 Android (`com.optimize.elykia://auth/callback`, `com.optimize.elykia.customer://auth/callback`) dans `.github/workflows/android-config*/AndroidManifest.xml`, du plan `.cursor/plans/oauth2_security_facade.plan.md` et de la section **Connexion sécurisée** du guide utilisateur + index RAG.

## Backend — [2.36.0] — 2026-12-10

### Added

- **Façade d'authentification OAuth2 / OIDC dans `common-security` (migration Flyway `V109__oauth2_security_facade.sql`).**
  - Switch piloté par `SECURITY_AUTH_MODE` ∈ `{JWT, HYBRID, OAUTH2}` (défaut `JWT` rétrocompatible) et `SECURITY_OAUTH2_PROVIDER` ∈ `{EXTERNAL, EMBEDDED}` via `SecurityAuthFacade`, `SecurityAuthProperties`, `UnifiedBearerAuthenticationFilter` et `TokenValidationStrategy`.
  - **Adaptateur External IdP (`EXTERNAL`)** : *OAuth2 Resource Server* strict (Keycloak / OIDC) avec `NimbusJwtDecoder`, liste blanche d'algorithmes asymétriques (`RS256`/`ES256`), validation `iss` + `aud`/`azp` (`AudienceJwtValidator`) + `clockSkew`, et révocation RFC 7009 au logout.
  - **Adaptateur Serveur d'Autorisation Embarqué (`EMBEDDED`)** : Spring Authorization Server (Spring Security 7.2 / Spring Boot 4.2) OAuth 2.1 pur (Authorization Code + PKCE `S256` obligatoire, `reuseRefreshTokens=false`, persistance PostgreSQL `oauth2_registered_client`/`oauth2_authorization`/`oauth2_authorization_consent`, rotation de clés RSA sans coupure via `RsaJwkSourceProvider`, fail-fast en `prod` si `SECURITY_OAUTH2_JWK_PRIVATE_KEY_PEM` manque, page `/oauth2/login` aux couleurs entreprise via le port SPI `SecurityBrandingProvider`).
  - **Hydratation BDD locale (`OAuth2LocalUserResolver`)** : résolution `(oauth2_issuer, oauth2_subject)` sur `uacc` (puis `preferred_username`, `sub`, ou `email` uniquement si `email_verified=true`), rejet des comptes désactivés et anti-hijack sur conflit de `sub`, produisant toujours un principal `UserDetailsImpl` (préservation intégrale de `DeviceAuthorizationFilter`, `AgencyScopeFilter` et de tous les `@PreAuthorize`).
  - **Nouveaux endpoints & durcissement** : `GET /api/auth/config?channel=web|mobile|customer`, `GET /api/auth/me` (licence + appareil + profil), `POST /api/auth/logout`, `DELETE /api/v1/users/{id}/oauth2-link`, `POST /api/customer/auth/refresh`, protection anti-confusion d'algorithme (`JwtHeaderInspector`, rejet `alg=none`), rate-limiting brute-force (`AuthRateLimiter`, HTTP `429`), rotation et détection de replay par famille des refresh tokens legacy (`RefreshTokenService`), rejet HTTP `410 AUTH_LEGACY_DISABLED` sur `/signin` et `/refreshtoken` en mode `OAUTH2` strict, suppression des `@CrossOrigin` wildcards sur `AuthController`, `UserController` et `CustomerAuthController`, et découplage du module `customer` de `JwtUtils` vers `SecurityAuthFacade`.

## Frontend — [3.21.0] — 2026-12-10

### Added

- **Client OIDC / PKCE `S256` natif & bascule dynamique.** Ajout de `AuthConfigService` (initialisé dans `provideAppInitializer` via `GET /api/auth/config?channel=web`), `OidcPkceService` (Web Crypto natif, `state` anti-CSRF), route lazy-loaded `/auth/callback` (`OAuth2CallbackComponent` hydratant `/api/auth/me`), adaptation de `LoginComponent` aux 3 modes (`JWT`, `HYBRID`, `OAUTH2`, tokens `--ely-*`, `#sso=` mobile préservé), déconnexion OIDC dans `AuthService` et renouvellement silencieux sur `401` dans `AuthInterceptor`.

## Mobile — [3.6.0] — 2026-12-10

### Added

- **Support OAuth2 / OIDC PKCE `S256` (Chrome Custom Tabs) compatible local-first.** Ajout de `MobileOAuth2PkceService` (`@capacitor/browser` + `@capacitor/app` `appUrlOpen` sur `com.optimize.elykia://auth/callback`, cache de découverte hors ligne, hydratation `/api/auth/me` avec `X-Device-Id`), support du refresh OAuth2 rotatif et du bouton SSO dans `AuthService` et `LoginPage`, exclusions OAuth2 dans `SessionExpiredInterceptor`. Architecture SQLite local-first, filtrage `commercialUsername` et protection des saisies hors ligne intégralement préservés.

## Customer-space — [0.20.0] — 2026-12-10

### Added

- **Façade auth client & refresh silencieux.** Ajout de `CustomerAuthConfigService` (`GET /api/auth/config?channel=customer` + `POST /api/customer/auth/refresh`), prise en charge de `refreshToken`/`authMode` dans `CustomerSessionService` et renouvellement silencieux sur `401` dans `CustomerAuthInterceptor`, en préservant intégralement le parcours Téléphone + OTP SMS + PIN.

## Docs & Infra — Fusion de `origin/main` — 2026-12-09

### Changed

- **Fusion complète de `main` dans `migration/tontine-redesign-maquettes` (garde Flyway : V053 de `main` présente).** Le code de `main` (demande de stock au conditionnement, tranches de vente, alignement carnet, correctifs mobile 2.54.x) est reporté dans l'arborescence DDD. `TontineStockRequestSlices` vit dans `tontine.domain`, `CarnetEcartCreditAlignmentRepository` dans `carnet.infrastructure.persistence`, `CarnetEcartDecisionService` lit l'horloge via `Clock`. Le rattrapage sur session clôturée de `main` n'est pas repris (la refonte le remplace). SQLite mobile : v46 rejoue v43 puis ajoute `needsItemsSync`. Les entrées suivantes issues de `main` gardent leurs numéros d'origine.

## Frontend — [3.20.0] — 2026-12-08

### Added

- **Refonte complète du module Tontine (15 écrans standalone Angular 21, `--ely-*`, 0 hex).** Remplacement de l'ancien module NgModule par `tontine.routes.ts` et 15 écrans autonomes alignés sur les maquettes : **Vue d'ensemble** (`/tontine`), **Sessions** (`/tontine/sessions`), **Membres** (`/tontine/members`, `/tontine/members/:id`), **Nouvelle adhésion** (`/tontine/enroll`), **Collectes deux dates** (`/tontine/collections`, `/tontine/collections/new` avec reçu PDF à la demande et vérificateur de code `ELY-XXXX-XXXX`), **Contrôle de carnet** (`/tontine/carnets`), **Part société V3** (`/tontine/society-share`), **Commandes** (`/tontine/orders` avec pipeline `ORDER_AWAITING -> VALIDATED -> READY -> DELIVERED`), **Remises** (`/tontine/handovers`), **Demandes et rejets** (`/tontine/inbox` : annulations COM → ADM, adhésions espace client, journal des synchronisations rejetées en lecture seule), **Clôture de session** (`/tontine/closure` : 7 points de contrôle en lecture seule, prolongation motivée, réouverture ADM motivée, fiche PDF), **Paramètres & grille tarifaire tontine** (`/tontine/settings`) et **Outils d'administration** (`/tontine/admin-tools`, double validation GES + ADM).
- **Navigation et rétrocompatibilité.** Registre `app-modules.registry.ts` enrichi avec les permissions fines `ROLE_TONTINE_*` et redirections transparentes depuis les anciennes URL (`/tontine/collectes`, `/tontine/livraisons`, `/tontine/doublons`, `/tontine/reset-collectes`, `/tontine/member/:id`, `/tontine/compare`, `/tontine/magasinier`). `TontineModule` et `TontineRoutingModule` marqués `@deprecated` jusqu'au Lot 8.

## Backend — [2.35.0] — 2026-12-08

### Added

- **Refonte Tontine — Lots 1 à 7 & Lot 10 (migrations `V102`–`V108`).**
  - **Lot 1 (Permissions, horloge & états) :** 11 permissions fines `ROLE_TONTINE_*` (`V103`) posées par `@PreAuthorize` sur l'ensemble des contrôleurs historiques et `/api/v2/tontine`, retrait de la réouverture E2E sans motif, `Clock` injectée sur les services et calculateurs, statuts explicites `TontineMemberDeliveryStatus` (`ORDER_AWAITING`, `READY`, `SETTLED_NO_DELIVERY`), dépréciation `@Deprecated(forRemoval = true)` des tests de nom de profil.
  - **Lot 2 (Stock continu unique) :** passerelle `CommercialStockTontineGateway` branchée sur `CommercialStockFacade` (activité `TONTINE`, contrôle de disponibilité avant écriture, coût d'achat FIFO exact reporté sur `Credit`/`SaleLinePricing`, transaction unique de remise), dépréciation et sécurisation des contrôleurs `StockTontine*Controller`, script d'audit en lecture seule `deploy/scripts/audit-tontine-stock-consistency.sql`.
  - **Lot 3 (Exactitude monétaire) :** migration `V102` convertissant les colonnes monétaires tontine en `numeric(19,2)` avec vérification exacte des sommes, moteur `BigDecimal` (`TontineMoney`, `V3TontineAllocationPolicy`, `TontineProjectedBalanceCalculator`, `TontineOrderBalance`, `TontineSocietyShareOverride`, `TontineBalanceTopUp`, `ClientAccountMovement`), dépréciation des politiques `V1`/`V2`, test de parité à 0 franc.
  - **Lot 4 (Sessions par agence, clôture automatique & solde sans livraison) :** unicité annuelle `(agency_id, year)` (`V104`), clôture automatique paramétrable par agence (`TontineSessionScheduler` + `TontineSessionClosureService`), préparation en lecture seule sur 7 points, prolongation motivée, réouverture motivée réservée à `ROLE_TONTINE_SESSION_REOPEN`/`ROLE_ADMIN`, journal `tontine_session_closure`, **Fiche de clôture PDF** (`tontine-session-closure-sheet.html`), **Solde sans livraison** (`V107`, `TontineMemberSettlementService`, part société V3 retenue, solde net crédité au compte client avec pièce de trésorerie `SOL-TON-…`, passage automatique de la session en `ENDED` quand tous les membres sont terminaux).
  - **Lot 5 (Collectes deux dates, annulation COM → ADM, reçu PDF & journal des rejets) :** colonnes `cotisation_date`, `received_on` et `authenticity_code` (`V105`), écriture au registre « à verser » Finance sur `receivedOn` (`CommercialCashLedgerRecorder`), plafond configurable (`TONTINE_COLLECTION_MAX_FACTOR=5`), ancienneté de rattrapage (`TONTINE_CATCHUP_MAX_DAYS=7`), tolérance des collectes hors-ligne datées avant la fin de session, **Reçu PDF de cotisation à la demande** (`tontine-collection-receipt.html`) et vérification du code `ELY-XXXX-XXXX`, workflow de demande d'annulation COM → ADM (`TontineCollectionCancelRequestService`, refus si une commande validée n'est plus couverte, permis après versement au guichet), journal en lecture seule `tontine_sync_rejection` (`V106`).
  - **Lot 6 & 7 (API v2 paginée, pilotage §7, pipeline commandes & grille tarifaire) :** endpoints `/api/v2/tontine/**` (`PageResponse`, `SortWhitelist`), tableau de bord §7 (`TontineDashboardV2Service`, `TontineNavigationProvider`, `TontineModuleDashboardController`), validation unitaire et par lot des parts société et commandes, transition `VALIDATED -> READY`, grille tarifaire tontine distincte (`tontine_article_price`), double validation GES + ADM des outils d'administration (`TontineAdminToolApprovalService`).
  - **Lot 10 (Espace client & clôture des ventes) :** API libre-service (`/api/v2/tontine/self-service/statement`, `/self-service/membership-requests`, `V108`) avec validation back-office et attribution du commercial initiateur, et 3 lignes d'avertissement tontine ajoutées à `SaleDayClosureService` via le port SPI `SaleDayClosureContributor` (zéro cycle Spring Modulith).
- **Documentation & IA :** catalogue `schema-catalog.json` enrichi (+8 tables), guide utilisateur `user-guide/docs/commercial/tontine.md` et `manager/reporting_config.md` mis à jour, index RAG régénéré (413 chunks).


### Fixed

- **Revue de la refonte Tontine (PR 327).**
  - Recherche de session annuelle sûre depuis l'unicité `(agence, année)` : plus d'erreur 500 quand plusieurs agences ont leur session de la même année (`TontineSessionRepository.findAllByYearAndKind`, lecture par agence dans la comparaison, le recalcul de part société, l'espace client et l'annulation en masse).
  - Espace client : le relevé et la demande d'adhésion sont liés au client connecté (port `TontineSelfServiceClientPort`), un client ne peut plus viser un autre client par son identifiant.
  - Anciens endpoints : `DELETE /api/v1/tontines/collections/{id}` réservé à l'administrateur et tracé comme une demande d'annulation approuvée ; `POST /sessions/current/reopen` passe par la réouverture motivée (refus après remise, journal de clôture).
  - Collecte : date d'encaissement jamais future, date passée admise seulement pour une pièce hors ligne du téléphone du commercial ; le plafond d'une collecte suit les jours couverts par un rattrapage.
  - Clôture automatique : une transaction par session, l'échec d'une agence n'annule plus la clôture des autres.
  - Remise : seule une commande validée ou préparée (`VALIDATED`, `READY`) peut être remise au client.
  - Compte client : le reliquat de remise et le solde sans livraison passent par `ClientAccountService.deposit` (pièce `ClientAccountMovement` puis crédit du solde sous verrou par `AccountService.creditBalance`) ; la tontine n'écrit plus `accountBalance` elle-même (K19).
  - Prix tontine : la grille `tontine_article_price` (prix de l'agence, sinon prix commun) remplace le prix du crédit à la commande ; le coût reste celui de la couche FIFO et la marge est recalculée.
  - Montants exacts : les entités tontine (membre, collecte, commande, ligne, session, historique de mise, réajustement de part société) portent des `BigDecimal` en `numeric(19,2)`, comme la base depuis V102. La politique V3, le calculateur de plafond et le total des commandes calculent en `BigDecimal` ; les politiques V1 et V2 (dépréciées) convertissent aux bords. Les DTO, exports et PDF gardent leurs `Double` (conversion à la lecture, `null` conservé) ; les requêtes JPQL qui construisent ces DTO font un `CAST(... AS Double)`.
  - Demande de stock depuis les commandes : la création en masse, la sélection explicite et la validation de la demande (qui valide les commandes liées) acceptent `ORDER_AWAITING` en plus de `PENDING` ; depuis V103 une commande en attente est `ORDER_AWAITING` et n'était plus jamais retenue.

## Mobile — [3.5.1] — 2026-12-02

### Fixed

- **Ma journée.** Une signature refusée par le serveur (journée close) affiche son message et ne repart plus ; elle ne bloque plus les autres signatures en attente. Le téléphone dit « signée » seulement quand le serveur l'a reçue, et « gardée sur le téléphone » quand il manque le réseau. La copie des versements et des écarts se fait en une seule transaction. Le crédit du jour compte le reliquat généré et utilisé, comme le registre du serveur.

## Frontend — [3.19.2] — 2026-12-02

### Fixed

- **Écarts et avoirs.** L'avoir ne se restitue plus qu'à la fin du contrat du commercial (le motif « fin d'exercice » est retiré).
- **Clôture du mois.** Le mois proposé est le mois précédent ; le solde du relevé est obligatoire.
- **Dépenses.** Le réglage des types est réservé au gestionnaire ; le formulaire est vidé après l'enregistrement, ce qui évite un doublon au second clic.
- **Caisse et coffre.** Le bordereau déjà envoyé ne part plus avec le mouvement suivant ; les dépenses, annulations de dépense et restitutions d'avoir ont leur libellé dans le journal. Les journées, versements et fiches affichent l'erreur du serveur au lieu d'une liste vide.

## Backend — [2.34.1] — 2026-12-02

### Fixed

- **Garde-fou sur l'horloge.** Un test d'architecture (`SystemClockUsageTest`) refuse tout nouvel appel à `LocalDate.now()` sans horloge. Les 563 usages existants sont gelés dans `src/test/resources/archunit_store` et se convertissent petit à petit ; chaque conversion retire sa ligne. En production, la `Clock` de l'application est celle du système : la date réelle est utilisée.
- **Dates des tests.** L'application lit la date par une horloge injectée (`Clock`) pour les sessions de tontine du portail client et la clôture du mois. Les tests fixent leur date et passent à n'importe quel moment de l'année, y compris hors de la session annuelle.
- **Registre « à verser » (`V101`).** Un encaissement daté d'une journée ou d'un mois clos n'annule plus l'opération d'origine : il est inscrit sur la première journée ouverte, avec sa date réelle. L'agence manquante est retrouvée par le commercial, sinon par l'agence unique de l'installation ; avec plusieurs agences et aucun indice, l'encaissement est refusé. Chaque adhésion et chaque cotisation sans identifiant a sa propre clé d'idempotence.
- **Versements et écarts.** Un écart reporté reste ventilable et se solde par un versement. Les journées d'un commercial sont verrouillées pendant la ventilation.
- **Avoirs.** L'annulation d'un versement est refusée si son surplus a déjà servi ; le solde est verrouillé pendant sa mise à jour ; la restitution n'a lieu qu'en fin de contrat.
- **Trésorerie.** Un montant nul ou négatif est refusé ; une sortie ne peut pas dépasser le solde du compte, y compris pour une dépense payée depuis le coffre ou la banque.
- **Clôture du mois.** Toute journée avec activité doit avoir été arrêtée ; le mois doit être terminé ; le solde bancaire est celui de la fin du mois.
- **Droits.** Les types de dépense sont réservés au gestionnaire. Le gestionnaire accorde les pertes et rouvre une journée ou un mois. Les permissions par défaut ne sont accordées qu'une fois par version.

## Mobile — [3.5.0] — 2026-12-02

### Added

- **Ma journée**. Le téléphone calcule le crédit et la tontine du jour, montre l'avoir, les versements reçus et les écarts copiés à la synchronisation, et envoie une fin de journée signée. Sans réseau, la signature reste sur le téléphone. SQLite v45.

### Changed

- **Synchronisation.** Elle ne vérifie plus ni n'ouvre une caisse.

## Frontend — [3.19.1] — 2026-12-02

### Added

- **Fiche journée**. Quand le commercial a signé sa journée, la fiche affiche **Fin de journée signée**.

## Backend — [2.34.0] — 2026-12-02

### Added

- **Journée du commercial** (`V100`). Le téléphone reçoit ses versements, ses écarts et son avoir, et dépose le récapitulatif signé. Un mois clos refuse cette signature. La fiche web affiche le récapitulatif.

## Backend — [2.33.0] — 2026-12-02

### Added

- **Clôture du mois** (`V099`). Le gestionnaire clôture un mois d'agence : journées arrêtées, écarts décidés, remises reçues, dépenses du guichet rattachées, solde du relevé bancaire. Un écart avec le relevé demande un motif. Un mois clos refuse toute saisie de ce mois. La réouverture demande un motif. Le rapport sort en PDF et en Excel.
- **Vue d'ensemble** (`GET /api/v2/finance/dashboard`). Montants du jour, écarts, remises en attente, soldes de caisse et liste des points à traiter. Un mois précédent non clos après le 5 est signalé, sans blocage avant la clôture. Le rapport mensuel des commerciaux n'est pas figé par cette clôture.

## Frontend — [3.19.0] — 2026-12-02

### Added

- **Vue d'ensemble** (`/finance`) et **Clôture du mois** (`/finance/month-close`). Le menu Finance & Caisse ouvre ces écrans. Les anciennes adresses de journée, dépenses, dépôts et opérations, ainsi que les pages d'argent du rapport quotidien, ouvrent les écrans neufs. Le cockpit **Pilotage** reste en place.

## Backend — [2.32.2] — 2026-12-02

### Changed

- **Justificatifs.** Si l'archivage du reçu ou du bordereau n'aboutit pas tout de suite, la dépense ou le versement banque reste enregistré. Le fichier est conservé localement et renvoyé plus tard. **Voir le reçu** et **Voir le bordereau** l'ouvrent pendant ce délai. La saisie est refusée seulement si le fichier est absent, illisible ou trop lourd, ou si la copie locale elle-même échoue.

## Backend — [2.32.1] — 2026-12-02

### Added

- **Justificatifs** (`V098`). La photo du reçu (JPEG, PNG ou PDF, 5 Mo) est enregistrée avec la dépense et se rouvre depuis la dépense et depuis le calcul de la remise. Le scan du bordereau est enregistré avec le versement banque et se rouvre depuis le journal. L'annulation d'une dépense conserve le fichier.

## Frontend — [3.18.1] — 2026-12-02

### Added

- **Justificatifs**. Dépenses : joindre et rouvrir le reçu. Trésorerie : joindre le scan du bordereau et le rouvrir dans le journal. Remises : chaque dépense déduite propose **Voir le reçu**.

## Backend — [2.32.0] — 2026-12-02

### Added

- **Dépenses** (lot 6, `V098`). Une dépense naît payée et sort de la caisse choisie (guichet par défaut ; coffre et banque par le gestionnaire). Au-delà du seuil du type, la référence du reçu est obligatoire. Le dépassement du budget mensuel est un message, pas un blocage. L'annulation suit le même délai qu'un versement et écrit le mouvement inverse. Le montant à remettre retranche les dépenses du guichet qui comptent dans les charges, tant qu'elles ne sont pas déjà liées à une remise reçue. La clôture du mois passe en `V099`.

## Frontend — [3.18.0] — 2026-12-02

### Added

- **Dépenses** (`/finance/expenses`). Saisie après paiement, liste, annulation avec motif. **Calculer** sur Remises indique le montant des dépenses du guichet déjà déduit.

## Backend — [2.31.0] — 2026-12-02

### Added

- **Écarts, avoirs et dettes de caisse** (lot 5, `V097`). Le surplus d'un versement alimente l'avoir du commercial. Cet avoir couvre le manquant le plus ancien. La file permet de reporter (30 jours), d'imputer l'avoir, de constituer une dette de caisse ou d'accorder le manquant. La restitution d'un avoir, en fin d'exercice ou au départ du commercial, sort du guichet. La constitution de dette de caisse ne reprend plus les ventes au comptant.

### Deprecated

- `CashSurplusReallocationService` : l'avoir du commercial le remplace.

## Frontend — [3.17.0] — 2026-12-02

### Added

- **Écarts et avoirs** (`/finance/gaps`). File des manquants, décisions, liste des avoirs et restitution en espèces. Une journée reportée s'affiche **Reporté** dans les journées des commerciaux.

## Backend — [2.30.0] — 2026-12-01

### Added

- **Arrêtés de caisse et clôture d'agence** (lot 4, `V096`). Chaque caisse (guichet, coffre, Flooz, Mixx by Yas) s'arrête au comptage. La clôture des ventes arrête celles qui restent au solde calculé, avec la mention « Arrêtée par la clôture d'agence, non comptée. », et clôt la journée de caisse. La réouverture retire seulement ces arrêts automatiques. La liste de contrôle signale les remises de caisse encore à réceptionner. Le PDF « Arrêté de caisse du jour » reprend les caisses et les journées des commerciaux. Le coffre se ferme avec la clôture de journée ou le mouvement de trésorerie.

## Frontend — [3.16.0] — 2026-12-01

### Added

- **Arrêté de caisse** (`/finance/day-close`). Comptage par caisse, liste de contrôle, clôture de l'agence (la même action que la clôture des ventes) et téléchargement de l'arrêté. La page Ventes « Clôture du jour » indique que la clôture arrête aussi les caisses encore ouvertes.

## Backend — [2.29.0] — 2026-12-01

### Added

- **Trésorerie et remises** (lot 3, `V094`, `V095`). Comptes par agence : guichet, coffre, banque, Flooz, Mixx by Yas. Le solde est la somme des mouvements. Un versement reçu écrit l'entrée correspondante ; son annulation écrit le mouvement inverse, sauf si la date est déjà dans une remise reçue. La clôture d'une session de caisse ouvre une remise à réceptionner. La remise au gestionnaire couvre une période sans chevauchement, au plus une remise en attente, et fait passer le montant reçu du guichet au coffre. Le versement banque exige le numéro de bordereau. Un comptage avec écart exige un motif et ajuste le compte.
- Plafond d'espèces du guichet : `FINANCE_GUICHET_CASH_LIMIT` vide signifie sans plafond. Au-delà, la synthèse signale de faire une remise.

### Deprecated

- `AgencyDailyReport`, `AgencyWeeklyReport`, `AgencyWeeklyDeposit`, `CashPeriodRemittance` et leurs API `/api/v1`. Le journal de trésorerie les remplace. Retrait au lot de nettoyage.

## Frontend — [3.15.0] — 2026-12-01

### Added

- **Trésorerie et remises** (`/finance/treasury`, `/finance/remittances`). Soldes, compte banque, versement ou retrait banque, virement, comptage par coupure, réception des caisses clôturées, remise de période et déclaration d'une remise déjà reçue.

## Backend — [2.28.0] — 2026-12-01

### Added

- **Versements du guichet** (lot 2, `V093`). `POST /api/v2/finance/deposits` enregistre le billetage, Flooz et Mixx by Yas (référence obligatoire), ventile du jour le plus ancien au plus récent (crédit, tontine, adhésions, contrôle terrain) et laisse le surplus visible. Le reçu porte un numéro `VRS-…` et un code `ELY-XXXX-XXXX`. `GET …/verify` répond « Ce reçu ne provient pas d'Elykia » si le code est inconnu ou hors agence. L'annulation suit le délai de la permission et refuse une journée de caisse close sans l'habilitation illimitée.

## Frontend — [3.14.0] — 2026-12-01

### Added

- **Journées des commerciaux, fiche, guichet et versements** (`/finance/days`, `/finance/counter`, `/finance/deposits`). Le billetage affiche l'image de chaque coupure. Le reçu se télécharge en PDF. La vérification d'un code se fait sur Versements.

## Backend — [2.27.0] — 2026-12-01

### Added

- **Journée de caisse par agence et registre « à verser »** (lot 1 de la refonte Finance, `V090`–`V092`). `finance_day` est unique par agence et par date ; une journée close refuse l'écriture, sauf régularisation (`ROLE_FINANCE_DAY_REGULARIZE`). Chaque encaissement terrain écrit une ligne `commercial_cash_entry` dans la transaction de la pièce (crédit, tontine, adhésion), avec clé d'idempotence. `GET /api/v2/finance/commercial-days` et `/summary` lisent la synthèse.
- La clôture des ventes bloque si une journée de commercial est encore ouverte (`COMMERCIAL_DEPOSITS`). Le motif de levée reste possible.
- Permissions `ROLE_FINANCE_*`. L'annulation d'un versement et la remise de période suivent ces permissions : 3 jours, 7 jours, ou sans limite.

### Changed

- Montants encore actifs de la caisse ventes et du rapport journalier : `numeric(19,2)` (`V090`). Les tables gelées ne sont pas modifiées.
- Le cockpit, pour un jour déjà présent au registre, lit l'à verser et le versé sur ce registre.

### Deprecated

- `AccountingDay`, `DailyAccounting`, `DailyAccountancy`, `/api/v1/accounting-days`, `/api/v1/cash-desks`, et les compteurs « à verser » / « versé » du rapport journalier. `@Deprecated(forRemoval = true)`, retirés au lot de nettoyage.

## Frontend — [3.13.1] — 2026-12-01

### Changed

- Guide : la clôture du jour signale aussi les journées des commerciaux qui ne sont pas encore versées.

## Backend — [2.26.0] — 2026-11-30

### Added

- **Remise magasin des ventes caisse.** `GET /api/v2/cash-sales/deliveries` liste les ventes payées non remises de l'agence ; `POST /api/v2/cash-sales/{id}/deliver` (magasinier) consomme la réservation en sortie FIFO, inscrit le coût d'achat réel sur la ligne et solde la vente. Sans cette remise, une vente du point de vente restait « payée, non remise ».
- **Remise caisse par ligne** (`V088`). Permission nominative `ROLE_CASH_SALE_DISCOUNT`, motif obligatoire, plafond `CASH_SALE_DISCOUNT_MAX_PERCENT` (10 % par défaut), prix net au moins égal au coût d'achat sauf `CASH_SALE_ALLOW_BELOW_COST`. Une remise au ticket est répartie au prorata des lignes. Chiffre d'affaires et Z de caisse sur le net, « dont remises » à part (`cash_sales_register_session.total_discounts`).
- **Flooz et Mixx by Yas** à la caisse (référence de transaction obligatoire), modes acceptés `CASH_SALE_PAYMENT_MODES`, paiement mixte `CASH_SALE_MIXED_PAYMENT`. Le point de vente reprend les conditionnements et prix gros du magasin.
- **Contrat de distribution v2** `POST /api/v2/sales/distributions` (mobile et web, même service).
- **Règles des ventes des commerciaux.** Mise journalière au moins égale au reste ÷ 30 jours ; total imprimé par le téléphone contrôlé contre le prix du stock ; plafond d'encours par commercial (`commercial_sale_limit`, `V089`, écran Paramètres) ; paramètre `SALE_DISTRIBUTION_ORDER_ONLY` (vente par livraison de commande uniquement).
- **Retours en attente réservés.** Les articles d'une demande de retour pas encore validée ne sont plus vendables ; le commercial annule sa demande pour les vendre, sinon la vente est refusée « stock manquant ». L'instantané du téléphone (`/api/commercial-stocks/available/{collector}`) lit désormais le stock continu, retours en attente déduits.
- **Commandes** : état `READY` (« Prête »), réservation paramétrable `ORDER_STOCK_RESERVATION` (`NONE`, `WAREHOUSE`, `COMMERCIAL`), réservation magasin `CUSTOMER_ORDER` rendue à la vente, à l'annulation ou à la création de la demande de stock.
- **Échange client** (`SALE_CUSTOMER_EXCHANGE`) : article défectueux remplacé à l'identique ; vente caisse : entrée puis quarantaine de l'article rendu, sortie FIFO du remplaçant.
- `GET /api/v2/sales/closing` : échéances (crédits en cours dont la fin prévue tombe sur la période), en SQL et paginé.
- `GET /api/v2/sales/settings` et `/settings/commercial-limits` (`ROLE_SALE_SETTINGS`). Clôture du jour : heure limite `SALE_DAY_CLOSE_TIME` (21:00), chiffre d'affaires marchandises tous canaux (caisse, crédit, tontine), Flooz, Mixx by Yas et remises.

### Changed

- Le crédit magasin prend le prix catalogue à crédit (plus le prix du stock mensuel d'un commercial). Le registre `/api/v2/sales` n'affiche plus les ventes tontine (elles restent au module Tontine).
- Report tel quel de `V052__carnet_ecart_credit_alignment.sql` depuis `main` (garde-fou Flyway).

### Deprecated

- `PATCH /api/v1/credits/distribute-articles`, `CashSaleService` (vente comptant via le commercial d'agence : création refusée), `Client.agencyCommercialUsername`, demandes de remise (`ROLE_SALE_DISCOUNT_APPROVE`), `SaleRefundMode.CREDIT_NOTE` / `CASH_REFUND`, `CashRegisterPaymentMode.MOBILE_MONEY`, `CreditStatus.MERGED`, `ROLE_SALE_SYNC_DISPUTE`. Tous `@Deprecated(forRemoval = true)`, supprimés à l'itération de nettoyage après la mise en production.

### Removed

- Fusion de crédits (`MergeCreditDto`).

## Frontend — [3.13.0] — 2026-11-30

### Added

- **Remises magasin** (`/sales/deliveries`) et **Paramètres des ventes** (`/sales/settings`, plafonds d'encours par commercial).
- **Écrans du module crédit reconstruits dans Ventes** (composants autonomes, listes paginées) : nouvelle vente à crédit sur le web (`/sales/new`, stock du commercial, contrat v2), commandes (`/sales/orders` : statuts, prête, livraison, demande de stock, PDF, filtre agence / en ligne), échéances (`/sales/closing`), recouvrements (`/sales/recoveries`), articles vendus (`/sales/sold-articles`, PDF), transferts de ventes (`/sales/transfers`), ancien portefeuille (`/sales/former-portfolio`), annulation en masse (`/sales/bulk-cancel`), restructuration de la mise sur la fiche vente.
- Point de vente : Flooz, Mixx by Yas, paiement mixte selon le paramètre, remise caisse avec motif réservée à `ROLE_CASH_SALE_DISCOUNT`.
- Commandes : état « Prête », action « Marquer prête » ; les commandes passent dans le module **Ventes & Recouvrement**.

### Changed

- À traiter : plus d'onglet Remises ; « Retours » devient « Échanges ». Fiche vente : demande d'échange (pas de remboursement). Clôture et Z de caisse : Flooz, Mixx by Yas, remises, chiffre d'affaires tous canaux, heure limite.

### Deprecated

- `features/credit` et `features/orders` : plus routés. Les adresses `/credit/...` et `/orders/...` redirigent vers `/sales/...`. Les pièces partagées ont été déplacées (`features/sale/api/` pour le client d'API vente, `shared/components/article-selector`) ; des relais `@deprecated` restent aux anciennes adresses jusqu'à la suppression.

### Removed

- Fusion de crédits (modal, appels `merge` / `mergeable`).

## Mobile — [3.4.0] — 2026-11-30

### Changed

- La synchronisation des ventes crédit utilise `POST /api/v2/sales/distributions`. Le stock téléchargé est le stock continu, retours en attente déduits. Un refus « stock manquant » ou « mise trop faible » passe la vente au statut **Refusée** avec le motif.

## Backend — [2.25.0] — 2026-11-30

### Added

- **Historique des échecs de synchronisation.** Un filtre enregistre le HTTP 400 de `PATCH /api/v1/credits/distribute-articles` dans `sale_sync_failure` (`V087`), sans changer la réponse du téléphone. `GET /api/v2/sales/sync-failures` liste la date, la référence, le commercial et le message.

### Changed

- Les écritures et lectures du stock mensuel restent dépréciées. Aucune table n'est supprimée : la suppression attend la migration des données en production.
- `POST /api/v2/sales/sync-disputes` et la décision associée sont dépréciés. La table `sale_sync_dispute` est conservée.

## Frontend — [3.12.0] — 2026-11-30

### Changed

- **À traiter.** L'onglet **Échecs** remplace les litiges. Il affiche l'historique des ventes refusées à la synchronisation, sans bouton Accepter ni Refuser.

## Mobile — [3.3.1] — 2026-11-30

### Changed

- Une vente crédit refusée à la synchronisation (HTTP 400) passe au statut **Refusée** avec le message du serveur. Une synchronisation réussie retire ce statut. Schéma SQLite v44 (`syncRefusal`).

## Backend — [2.24.0] — 2026-11-30

### Added

- **Clôture du jour (lot 6).** `GET /api/v2/sales/day-closures` affiche les sessions de caisse ouvertes, les remises, annulations et retours en attente, les ventes payées non remises, les ventes du jour et les encaissements caisse. `POST …/{date}/close` fige la date (`V086`). Un point bloquant exige un motif. Une vente au comptoir ou une distribution sur une date close est refusée, sauf régularisation tracée. PDF sur `…/{date}/pdf`.

## Frontend — [3.11.0] — 2026-11-30

### Added

- **Clôture du jour.** Écran `/sales/day-close` : contrôles, motif, clôture et PDF.

## Backend — [2.23.0] — 2026-11-30

### Added

- **Demandes de vente (lot 4).** Remise, annulation et retour client se demandent sur la fiche et se décident dans la file (`V083`). Le demandeur ne valide pas sa propre demande. Une vente déjà commencée ne s'annule pas : elle passe par un retour (avoir sur le reste dû, ou remboursement caisse pour une vente au comptoir). Une vente refusée à la synchronisation s'ouvre comme litige (`V084`).
- **Portefeuille (lot 5).** `GET /api/v2/sales/portfolio/aging` calcule en SQL les tranches à jour, 1–7, 8–30, 31–90 et plus de 90 jours, plus le PAR30. `GET /api/v2/sales/late` pagine les retards. Une promesse d'appel ou de visite se note sur la fiche (`V085`).

## Frontend — [3.10.0] — 2026-11-30

### Added

- **À traiter et portefeuille.** Écrans `/sales/inbox` (remises, annulations, retours, litiges) et `/sales/portfolio` (balance âgée, PAR30, retards). La fiche vente permet de demander une remise, une annulation ou un retour, et d'enregistrer une promesse.

## Backend — [2.22.0] — 2026-11-30

### Added

- **Point de vente (lot 2).** `POST /api/v2/cash-sales` encaisse un client de la fiche ou un client de passage, sans commercial et sans demande de sortie. Les paiements espèces et Mobile Money sont enregistrés (`V082`, `cash_register_payment`) ; seul le cash entre dans le tiroir. Le stock magasin est réservé pour la remise. Le ticket porte un code `ELY-XXXX-XXXX` vérifiable (`GET /api/v2/cash-sales/verify`). Le ticket Z est disponible en JSON et en PDF sur la session.
- **Registre des ventes (lot 3).** `GET /api/v2/sales`, `/summary`, `/dashboard` et `/{id}` : liste paginée, totaux, répartition par type et fiche (articles et paiements).

## Frontend — [3.9.0] — 2026-11-30

### Added

- **Ventes.** Écrans `/sales` (vue d'ensemble), `/sales/list`, `/sales/:id`, `/sales/pos` et `/sales/pos/sessions`. L'ancien menu Crédit reste en place. Le caissier voit le point de vente et les sessions. Le code (dossiers, classes, routes) est en anglais ; seuls les libellés d'écran sont en français.

## Backend — [2.21.0] — 2026-11-30

### Changed

- **Vente sur le stock continu (lot 1 de la refonte Vente).** La distribution, le rattrapage, l'annulation de vente et le retour commercial consomment ou restituent `CommercialStockFacade`. Le prix de la distribution suit le paramètre `CREDIT_SALE_PRICE_SOURCE`. Ces flux n'écrivent plus le stock mensuel et ne rejouent plus le miroir, pour ne pas compter deux fois la même sortie.
- **Caisse ventes comptant.** Une session ouverte par caissier et par agence (`V081`), plus d'ouverture automatique. L'encaissement exige une session ouverte ; un échec d'écriture annule la vente. La vente comptant n'augmente plus le stock du commercial ni son montant à verser. Les droits d'ouverture et de vente passent par `ROLE_CASH_REGISTER_MANAGE` et `ROLE_CASH_REGISTER_SALE`.
- Script de contrôle en lecture seule `deploy/scripts/audit-commercial-stock-consistency.sql`.
- **Stock mensuel déprécié pour suppression.** Les flux qui l'écrivent encore sont marqués `@Deprecated(forRemoval = true)` : livraison des demandes v1, retour v1, dette marchandise issue du mois, clôture mensuelle du stock commercial, amorçage E2E du stock résiduel, historique de valeur vendue.

## Backend 2.20.0 & Frontend 3.8.0 — 2026-11-29 (Refonte du stock magasin multi-agences et des inventaires — Lots 1 à 6)

### Added

- **Backend 2.20.0 —** achèvement des écrans du stock v2 (plan `stock_completion_lots_3_5.plan.md`, migration `V078`) :
  - **transferts** : réception comptée ligne par ligne avec motif d'écart, liste par sens (entrants, sortants) et noms d'agences (`GET /api/v2/stock/agencies`) ;
  - **réception fournisseur v2** (`/api/v2/stock/receptions`) : réception depuis un bon de commande ou libre, n° de BL et de facture, quantités reçues et refusées, contrôle du prix d'achat (`stock_settings.price_tolerance_percent`, 20 % par défaut), soumission puis validation, mise à jour du bon de commande, bon de réception PDF ;
  - **demandes de sortie** (`/api/v2/commercial-stock-requests`) : liste par étape (`/board`), compteurs, indicateurs de service, validation en lot, priorité des reliquats, bon de préparation PDF, saisie du prélevé avec décision d'écart (reliquat ou comptage ciblé), statut `PREPARED`, remise avec « reçu par » (`/hand-over`) ; toute remise est plafonnée par le préparé ;
  - **retours contrôlés** (`/api/v2/commercial-stock-returns`) : contrôle bon / abîmé / périmé / manquant, statut `INSPECTED`, validation (abîmé et périmé en quarantaine avec rebut soumis à approbation, manquant imputé au commercial par un ajustement soumis), refus motivé, statistiques de retour par commercial ;
  - **quarantaine** dans le moteur (`moveToQuarantine`, `scrapFromQuarantine`, `releaseFromQuarantine`) et origines d'ajustement `RETURN_QUARANTINE` et `RETURN_MISSING` ;
  - **tableau de bord** `GET /api/v2/stock/dashboard?agencyId&period` : points d'attention, répartition du stock, flux valorisés sur six mois, comparaison des agences et clôture du mois précédent.
- **Frontend 3.8.0 —** nouveaux écrans standalone : **Tableau de bord** (`/stock/tableau-de-bord`), **Réceptions** v2 (`/stock/receptions`, l'ancienne liste reste sur `/stock/receptions/classic`), **Préparation et remise** (`/stock/demandes`, `/stock/demandes/:id/preparation`), **Retours** contrôlés (`/stock/retours`, `/stock/retours/:id` ; l'ancienne liste reste sur `/stock/return`) et transferts entrants / sortants avec réception comptée ; libellés des origines d'ajustement.

- **Backend 2.20.0 —** socle de pagination serveur (`PageResponse<T>`, `SortWhitelist` dans `shared.web`) et port hexagonal `WarehouseStockPort` (`inventory.api`).
- **Backend 2.20.0 —** migrations Flyway `V072` à `V076` : fournisseurs & bons de commande (`supplier`, `purchase_order`, `purchase_order_line`), positions enrichies (transit, quarantaine, gel ciblé `frozen_by_count_id`, seuils, état calculé `stock_state`, `stock_settings`), motifs et ajustements motivés (`stock_reason_code`, `stock_adjustment`, `stock_adjustment_line`), campagnes d'inventaire (`stock_count`, `stock_count_line`, `stock_count_assignment`), clôtures mensuelles et instantanés FIFO (`stock_period`, `stock_valuation_snapshot`).
- **Backend 2.20.0 —** contrôleurs `/api/v2/stock/**` (`StockV2Controller`, `StockProcurementController`, `StockControlController`) : positions paginées + `/summary` + export CSV en flux, fiche article, journal v2 + `/summary` + export CSV, suggestions de réapprovisionnement, bons de commande, campagnes d'inventaire (aveugle, second comptage, gel ciblé), ajustements motivés avec séparation des rôles, clôtures mensuelles, paramètres, motifs, fournisseurs et comparaison inter-agences.
- **Backend 2.20.0 —** script d'audit en lecture seule `deploy/scripts/audit-warehouse-stock-consistency.sql` (comparaison position / lots FIFO / grand livre / compteur hérité).
- **Frontend 3.8.0 —** type `ElyPage<T>` (`@shared/models/ely-page.model`) et composant standalone `ely-paginator` (`@shared/ui`, tokens `--ely-*`, slot `[elyTableFooter]` dans `ely-data-table`).
- **Frontend 3.8.0 —** 8 nouveaux écrans standalone Angular 21 lazy-loaded dans le module **Stock & Logistique** (`/stock/magasin`, `/stock/magasin/:articleId`, `/stock/journal`, `/stock/reappro`, `/stock/inventaires`, `/stock/ajustements`, `/stock/clotures`, `/stock/parametres`) enregistrés dans `app-modules.registry.ts`.
- **Backend 2.20.0 —** documents imprimables du stock v2 sur un gabarit unique aux couleurs de la charte (`stock-document.html`, pagination n/N, paysage au-delà de 8 colonnes) : bon de commande fournisseur (`GET /api/v2/stock/purchase-orders/{id}/pdf`), bon de transfert sans prix (`GET /api/v2/warehouse-stocks/transfers/{id}/pdf`), bon d'ajustement (`GET /api/v2/stock/adjustments/{id}/pdf`), feuille de comptage à l'aveugle (`GET /api/v2/stock/counts/{id}/count-sheet.pdf`), rapport d'inventaire (`GET /api/v2/stock/counts/{id}/pdf` et `/report.xlsx`), rapport de clôture (`GET /api/v2/stock/periods/{id}/report.pdf` et `/report.xlsx`). Chaque document reprend la permission de lecture de son écran.
- **Backend 2.20.0 —** export Excel en flux des positions et du journal (`format=xlsx` sur `/positions/export` et `/ledger/export`), avec noms d'agences et d'articles ; le CSV reste le format par défaut.
- **Frontend 3.8.0 —** boutons de téléchargement PDF et Excel sur Réapprovisionnement, Transferts, Ajustements, Inventaires, Clôtures, Stock magasin et Journal ; téléchargement authentifié commun (`utils/stock-download.ts`).

### Changed

- **Backend 2.20.0 —** suppression de la double source de vérité (Lot 1) : plus aucune écriture sur `Articles.stockQuantity` / `reservedQuantity` ; suppression de `syncLegacyArticleCounters` et du repli inter-agences sur les lots FIFO ; ventes comptant (`CASH_SALE`), crédits magasin, demandes/retours hérités, réceptions, inventaires et lecteurs (`BiStockAnalyticsService`, `CustomerPortalService`, `CashSalePricingService`, `ArticleStockTrajectoryService`) branchés sur `WarehouseStockPosition` et `WarehouseStockLedgerEntry`.
- **Backend 2.20.0 —** transferts inter-agences enrichis : suivi `in_transit_quantity` à l'expédition/réception et gestion des écarts (`RECEIVED_WITH_DISCREPANCY`).
- **Docs & IA —** catalogue IA complété pour `V078` (préparation, remise, contrôle des retours, tolérance de prix) ; guide `stock_magasin.md` enrichi (réception fournisseur, préparation et remise, retours contrôlés, transferts entrants, tableau de bord) ; plan principal corrigé et Lot 7 renuméroté `V079`–`V080`.
- **Docs & IA —** mise à jour de `backend/src/main/resources/ai/schema-catalog.json` (+10 tables), ajout du guide `user-guide/docs/stock_magasin.md` et régénération de l'index RAG.
- **Backend 2.20.0 —** migration `V077` : permissions fines du stock (`ROLE_PURCHASE_ORDER`, `ROLE_VALIDATE_RECEPTION`, `ROLE_STOCK_ADJUSTMENT`, `ROLE_APPROVE_STOCK_ADJUSTMENT`, `ROLE_PLAN_STOCK_COUNT`, `ROLE_COUNT_STOCK`, `ROLE_APPROVE_STOCK_COUNT`, `ROLE_CLOSE_STOCK_PERIOD`, `ROLE_REOPEN_STOCK_PERIOD`, `ROLE_STOCK_SETTINGS`) rattachées aux profils ; les écritures `/api/v2/stock/**`, les réceptions et les transferts vérifient ces permissions et non plus le nom du profil.
- **Backend 2.20.0 —** `Articles.stock_quantity` / `reserved_quantity` deviennent une projection en lecture seule recalculée par le moteur à chaque mouvement ; recalcul nocturne des indicateurs des positions (sorties moyennes 30 j, couverture, état).
- **Frontend 3.8.0 —** écran Inventaires : décisions sur les écarts (accepter, recompter, imputer, motif obligatoire), colonne et saisie du second comptage ; état de la liste dans l'URL sur Inventaires, Ajustements (filtre de statut), Réapprovisionnement et Clôtures.

### Fixed

- **Frontend 3.8.0 —** l'export du stock magasin passait par un simple lien, sans le jeton d'authentification ; il passe désormais par une requête authentifiée.
- **Backend 2.20.0 —** le démarrage de l'application échouait : requêtes des positions sur des attributs inexistants d'`Articles` (`articleType`, `commercialName`).
- **Backend 2.20.0 —** livraisons des anciennes demandes (crédit, tontine), des demandes unifiées, des ventes comptant et des transferts : la réservation de la demande n'est plus comptée comme indisponible ni relâchée deux fois ; la synchronisation vers la demande unifiée n'échoue plus en silence.
- **Backend 2.20.0 —** les lots FIFO de l'agence sont réalignés sur la position avant chaque sortie ; plus de replis hors moteur (crédit, vente comptant, réception, retours) ni de repli sur l'agence par défaut quand plusieurs agences existent.
- **Backend 2.20.0 —** inventaires : quantité système relevée au moment du comptage, soumission refusée tant qu'un écart hors tolérance n'est pas décidé ; réceptions autorisées pendant un comptage (le gel ne bloque que les sorties).
- **Backend 2.20.0 —** écart de réception d'un transfert : mis en litige et soumis à approbation au lieu de disparaître ; listes des réservations et des lots paginées en SQL.

## Backend 2.19.0, Frontend 3.7.0 & Mobile 3.3.0 — 2026-11-29 (report de `main` dans `migration-develop`)

### Added

- **Report de `main` (jusqu'à `2bb36917`) —** les évolutions livrées sur `main` du 21 au 28 novembre (détaillées dans les sections reprises ci-dessous, avec leurs numéros de version `main`) sont reportées dans l'architecture de la migration : modules Spring Modulith côté backend, `features/` standalone et tokens `--ely-*` côté web, Ionic 9 standalone côté mobile. Fonctionnalités : part société V3 et recalcul avec page de suivi, réajustement de la part société paramétrable par session, collectes de livraison exemptées, date de livraison prévue et filtre « Livrés », dates d'opération et comptables, rapports v2 « Remise au gestionnaire » et « Recouvrement terrain », board de pilotage du recouvrement, paramètre `SHOW_RECEIPT_UNIT_PRICE`, refresh token de 14 jours.

### Changed

- **Flyway —** V046 à V051 sont identiques à `main` ; V052 à V061 sont réservées aux prochaines migrations de `main` ; les scripts propres à la migration sont renumérotés **V062 à V071**. Test de montée de version depuis le schéma de `main` et garde-fou CI sur la numérotation.
- **Mobile SQLite —** les versions locales v40 à v42 de `main` entraient en collision avec celles de la migration (stock entrepôt) : nouvelle version **v43** qui ajoute les colonnes manquantes et rejoue v40 à v42 de façon idempotente.
## Backend, Frontend & Mobile — 2026-12-09 (demande de stock tontine : revue de la PR 328)

### Fixed

- **Backend 1.69.6 → modification d'une commande liée à une demande de stock →** `PUT /deliveries/{id}/items` ne plante plus sur la clé étrangère de `stock_tontine_request_item_source`. Une demande qui ne contient que cette commande est annulée. Une demande qui regroupe d'autres commandes perd seulement celle-ci (quantités, montants, totaux et lien recalculés ; demande antérieure à `V053` allégée en unités). Une demande déjà livrée ne change pas. Nouveau `GET /deliveries/{id}/stock-request-impact` pour annoncer l'effet avant l'enregistrement.
- **Backend 1.69.6 → demande saisie à la main →** `saleLine` n'est plus lu depuis le JSON et une ligne sans commande d'origine repart du prix catalogue : le client ne peut plus imposer un conditionnement ni un montant.
- **Backend 1.69.6 → stock tontine d'un article sur plusieurs conditionnements →** une seule ligne de stock et un seul mouvement par article et par demande, en unités. `unitPrice` et `weightedAverageUnitPrice` valent la moyenne pondérée du stock, quel que soit l'ordre des lignes.
- **Backend 1.69.6 → remise partielle d'un colis →** le montant livré suit la somme des parts de commande prises dans l'ordre, la ligne et ses commandes concordent au centime. Prix unitaire d'un colis arrondi au centime (l'export ne coupe plus une même ligne en deux). Une ligne sans stock repart en copie vers la demande restante. Montant d'achat et marge posés à la création et sur le reliquat.
- **Frontend 2.71.5 → détail d'une demande de stock tontine →** la colonne **Montant** et le total suivent le droit de voir le prix unitaire. La modification d'une commande liée à une demande demande confirmation et dit ce qui sera annulé ou retiré.
- **Mobile 2.54.7 → modification d'une commande tontine →** si la commande est dans une demande de stock, un message l'annonce avant l'enregistrement (silencieux hors ligne : le serveur applique la même règle à la synchronisation).

## Backend & Frontend — 2026-12-08 (demande de stock tontine au conditionnement de la commande)

### Fixed

- **Backend 1.69.5 → demande de stock depuis des commandes tontine →** une demande peut contenir plusieurs lignes du même article, une par conditionnement (unité, gros, demi-gros, offre) et par prix. Les quantités d'un même conditionnement et d'un même prix s'additionnent, et chaque ligne de commande reste rattachée (`stock_tontine_request_item_source`, Flyway `V053`). Le montant de la demande reprend les montants des commandes. À la remise, un colis ne part que s'il est entier ; le reliquat reste sur une demande validée. Une demande saisie à la main reste au prix unitaire. Les lignes déjà en base passent en unité : libellé « Unité », prix du conditionnement = prix unitaire, montant = quantité × prix unitaire, montant d'achat = quantité × prix d'achat. Elles ne sont pas reconstituées en gros ou en demi-gros.
- **Frontend 2.71.4 → demande de stock tontine →** la fenêtre de préparation et le détail de la demande affichent, pour chaque ligne, le conditionnement, la quantité et le montant des commandes.

## Mobile — 2026-12-08 (solde de commande tontine gonflé hors ligne, suite)

### Fixed

- **Mobile 2.54.6 → commande tontine, part société validée par le chef de recouvrement →** le correctif 2.54.4 ne s'appliquait pas sur le téléphone : le membre est lu tel quel depuis SQLite, où `societyShareLocked` vaut `1`, et `applyValidatedServerShare` n'acceptait que `true`. Le solde de la commande restait celui de la part recalculée par le téléphone (ex. 90 200 FCFA au lieu de 55 000 FCFA). Le verrou est désormais lu en `1` ou `true`.
- **Mobile 2.54.6 → part validée et cotisation hors ligne en attente →** une cotisation pas encore envoyée faisait retomber le calcul sur la part recalculée par le téléphone. La part validée reste maintenant un minimum.
- **Mobile 2.54.6 → collectes annulées par le serveur restées en cache →** après un écart de carnet accepté, le serveur annule les collectes en trop, mais la synchro ne faisait qu'ajouter ou mettre à jour : le solde recalculé hors ligne les comptait encore. Désormais :
  - la synchro des collectes retire du téléphone les collectes synchronisées que le serveur ne renvoie plus (périmètre de `GET /tontines/collections` : commercial connecté, session de l'année), seulement si la liste reçue est complète. Une collecte pas encore envoyée n'est jamais touchée.
  - tant que le cache n'est pas resynchronisé, un total de collectes locales supérieur au total cotisé connu du serveur fait retenir le solde du serveur (`reconcileWithServerBalance`) : page commande / livraison, plafond de commande, part société saisie hors ligne. Une part société saisie s'applique sur le total du serveur. Le journal `[TONTINE]` trace ce cas.
  - une cotisation hors ligne sur un tel membre s'ajoute au solde du serveur au lieu de recalculer le solde depuis le cache.

## Mobile — 2026-12-05 (consentement du jour à la modification d'une commande)

### Fixed

- **Mobile 2.54.5 → Modifier la commande, consentement du jour →** modifier une commande tontine (écran **Modifier la commande**, et réduction du panier avant la remise) échouait avec « Consentement journalier requis pour écrire dans la table tontine_deliveries » quand c'était la première opération de la journée. Le consentement est maintenant demandé à l'enregistrement, comme pour le recouvrement et la distribution, puis la modification s'enregistre. Si l'utilisateur refuse, la commande reste inchangée et un message l'indique.

## Mobile — 2026-12-05 (part société validée : solde de la commande aligné sur la fiche)

### Fixed

- **Mobile 2.54.4 → commande tontine, part société validée par le chef de recouvrement →** le solde disponible de la commande (et le plafond) pouvait dépasser celui de la fiche membre : le téléphone refaisait son propre calcul de la part société (2 000 FCFA) au lieu de reprendre la part validée par le chef de recouvrement. Le solde de la commande affichait 90 200 FCFA contre 55 000 FCFA sur la fiche. Désormais, tant que la part est verrouillée par le chef de recouvrement, qu'aucune cotisation hors ligne n'attend d'être envoyée et qu'aucune part n'est saisie dans la commande, `calculateMemberStatus` reprend la part du serveur : le disponible reste le total cotisé hors livraison moins cette part. Une part saisie dans la commande continue de remplacer la part validée. `applyValidatedServerShare`.

## Frontend — 2026-12-04 (contrôle carnet : pas dans le carnet)

### Added

- **Frontend 2.71.3 → contrôle terrain tontine →** sur un mois coché, **Pas dans le carnet** enregistre 0 F. **Enregistrer** s'active sans montant saisi. À l'acceptation, les cotisations de ce mois sont retirées.

## Mobile — 2026-12-04 (contrôle carnet : pas dans le carnet)

### Added

- **Mobile 2.54.3 → contrôle carnet tontine →** sur un mois coché, **Pas dans le carnet** enregistre 0 F sans choisir de jours. Le bouton d'enregistrement s'active. À l'acceptation, les cotisations de ce mois sont retirées.

## Mobile — 2026-12-04 (contrôle carnet : mois système laissé à 0)

### Fixed

- **Mobile 2.54.2 → contrôle carnet tontine →** un mois déjà cotisé que le contrôle ne coche pas est envoyé avec un carnet à 0 F. À l'acceptation de l'écart, les cotisations de ce mois sont retirées. Un mois encore à zéro et non coché n'est pas envoyé.

## Mobile — 2026-12-03 (solde disponible hors ligne)

### Fixed

- **Mobile 2.54.1 → étape obligatoire de part société, hors ligne →** le formulaire affichait Total cotisé 20 000, part du système 600 et Total disponible 19 400, alors que la fiche membre indiquait 56 900. Cause : le formulaire (commande, livraison directe, et fiche membre) partait des seules collectes présentes dans SQLite, partielles hors ligne. Le **total cotisé**, base sur laquelle la part réelle saisie est retranchée et plafond de cette saisie, était donc sous-évalué, et le **disponible réel après saisie** aussi. `calculateMemberStatus` complète maintenant le total cotisé régulier avec l'instantané du membre (net + part société − collectes de livraison, qui sont comptées dans le net serveur). Le disponible reste le net : total cotisé régulier moins la part société, calculée ou saisie. Nouveau `status.regularContribution` et `regularContributionWithSnapshot` (fiche membre). Bénéficie aussi au plafond de commande et à `applyLocally`.

## Mobile — 2026-12-02 (commande tontine hors ligne et rapport journalier)

### Fixed

- **Mobile 2.54.0 → coupure réseau, plus de retour automatique au tableau de bord →** `NetworkErrorHandlerInterceptor` redirigeait vers `/server-unavailable` (route inexistante, donc tableau de bord) quand une requête échouait et que le serveur ne répondait pas au ping : l'écran en cours était quitté en pleine saisie (par exemple à l'enregistrement de la part société). Désormais, une **écriture** (POST, PUT, PATCH) remonte l'erreur à l'appelant, qui enregistre sur le téléphone. Une **lecture** (GET) remonte aussi l'erreur et la page courante reste en place ; une seule fenêtre **Serveur injoignable** s'ouvre (30 s minimum entre deux), avec **Rester ici** ou **Retour** (page précédente). Pas de fenêtre sur l'écran de connexion ni quand l'appareil sait déjà qu'il est hors ligne.
- **Mobile 2.54.0 → écritures online-first →** le ping du serveur n'est plus réutilisé au-delà de 15 s avant une écriture (`ConnectivityService.WRITE_PING_MAX_AGE_MS`) : un wifi sans internet n'est plus pris pour un serveur joignable pendant 2 minutes. Un 408 ou un 429 n'est plus un refus métier, la saisie n'est pas perdue.
- **Mobile 2.54.0 → rapport journalier →** une commande tontine pas encore remise n'est plus comptée comme une livraison. Onglet **Commandes** (PENDING ou VALIDATED, au jour de la commande, sans encaissement) et onglet **Livraisons** (DELIVERED, au jour de la remise, comme le rapport serveur). Le PDF reprend les deux sections. Le total à verser est inchangé.

### Added

- **Mobile 2.54.0 → Modifier la commande hors ligne →** une commande tontine se modifie sans réseau. Une commande pas encore synchronisée est modifiée directement dans SQLite. Une commande déjà synchronisée garde la modification dans `tontine_deliveries.needsItemsSync` (migration v43) et la synchro envoie `PUT /deliveries/{id}/items` avant une éventuelle remise. La remise en ligne envoie d'abord les articles en attente. Une réponse du serveur n'écrase plus une commande modifiée hors ligne (`saveTontineDeliveries`). Le message **Commande mise à jour** précise quand l'envoi attend la synchronisation. Un refus du serveur (plafond) reste affiché et la commande reste inchangée.
- **Mobile 2.54.0 → journal de l'application, parcours tontine →** traces `[TONTINE]` dans `Documents/elykia/app_logs.txt` (aucun nom ni téléphone : identifiants, statuts, montants, durées) : ouverture de la page commande, solde et plafond calculés, étape part société (ouverte, fermée sans saisie, validée), validation du panier, enregistrement (début, mode en ligne ou hors ligne, résultat, échec avec type et statut HTTP), remise, modification des articles, synchro de chaque commande. `[NAV]` : chaque navigation de l'application, avec la mention **REDIRIGÉ** quand l'adresse change. `[HTTP]` : échecs réseau, avec le résultat du ping et la décision (erreur remontée ou redirection). `[OnlineFirstWrite]` : mode hybride, serveur joignable, refus du serveur. Utilitaire `tontine-flow-log.ts`, jamais bloquant.
- **Mobile 2.54.0 → KPI tontine du jour →** `dailyOrdersCount` et `dailyOrdersAmount` (commandes en attente de remise). `dailyDeliveries*` ne compte plus que les remises effectives, à la date de remise.

### Notes

- Hors périmètre, à décider : le serveur rechiffre les lignes au prix du jour de la synchro (`quoteTontine`), quel que soit le `unitPrice` envoyé par le téléphone.
- `RapportJournalierPage` « should create » échoue déjà sur `main` (spec sans fournisseur `Store`), comme 48 autres specs de composants.

## Frontend — 2026-12-01 (part société dans la commande tontine web)

### Fixed

- **Frontend 2.71.2 → commande tontine web →** la saisie de la part société se fait dans la fenêtre de commande, comme sur le mobile : étape obligatoire avant les articles, bouton **Réajuster la part société** pendant le choix, solde et plafond recalculés tout de suite, part envoyée avec la commande ou la livraison directe (`societyShareAdjustment`). Plus de refus serveur seulement à l'enregistrement.

## Backend & Frontend — 2026-12-01 (rattrapage tontine après clôture)

### Added

- **Backend 1.69.3 → collecte tontine →** une **Collecte de rattrapage** (date strictement antérieure à aujourd'hui, dans la période de la session) reste acceptée quand la session est `CLOSED`. La cotisation du jour reste refusée. Une session `ENDED` refuse aussi le rattrapage.
- **Frontend 2.71.1 → fiche membre tontine →** le bouton **Collecte de rattrapage** reste affiché après la clôture de la session. **Enregistrer une Collecte** reste réservé à la session ouverte.

## Backend & Frontend — 2026-12-01 (commande et livraison tontine web alignées sur le mobile)

### Added

- **Frontend 2.71.0 → fiche membre tontine →** un membre sans commande a un bouton **Commande de tontine** (session ouverte) ou **Livraison fin d'année** (session clôturée). La fenêtre propose le stock tontine du commercial ou le catalogue général ; après la clôture, le stock est la source par défaut.
- **Frontend 2.71.0 → livraison directe →** session clôturée : bouton **Livraison directe** (`POST /deliveries/distribute`), possible si tous les articles viennent du stock tontine du commercial, dans la limite du disponible, et si le solde net cotisé couvre le total. Sinon la raison est affichée et il reste **Enregistrer la commande**.
- **Frontend 2.71.0 → Modifier la commande →** une commande en attente ou validée se modifie (articles du stock ou du catalogue, quantités, conditionnement, date prévue) jusqu'au plafond, tant que la session n'est pas terminée. Les articles de la commande sont repris avec leur conditionnement.
- **Backend 1.69.2 →** les lignes de commande tontine (`TontineDeliveryItemDto`) portent le conditionnement vendu (`salePackMode`, `packLabel`, `packCount`, `unitsPerPack`, `packPrice`).

### Fixed

- **Frontend 2.71.0 → fiche membre tontine →** après la clôture, **Valider la Livraison** s'affichait pour un membre sans commande (tous les membres passent en `PENDING`). Les boutons **Valider la Livraison** et **Livrer** ne s'affichent plus que pour une commande réellement enregistrée. **Livrer** est aussi proposé pour une commande en attente, comme sur le mobile.
- **Backend (tests) →** `CustomerPortalServiceTest` : la session de test finissait au 30 novembre de l'année courante et n'était plus joignable à partir du 1er décembre (2 erreurs en CI). Fin au 31 décembre, plus un test explicite d'une session dont la date de fin est passée.
## Backend & Frontend — 2026-11-29 (alignement carnet vente système > carnet)

### Added

- **Backend 1.69.0 → acceptation d’un écart vente inverse →** lorsque le système dépasse le carnet, **Accepter** annule le dernier recouvrement s’il égale l’écart, sinon annule les recouvrements les plus récents jusqu’à couvrir l’écart et réenregistre le trop-annulé sur le jour concerné (`CarnetEcartRules.planCreditInverse`, journal `carnet_ecart_credit_alignment` / Flyway `V052`). Aucun manquant de caisse.
- **Backend 1.69.0 → retour arrière admin →** `POST /api/v1/carnet-ecarts/{decisionId}/revert` (ADMIN / SUPER_ADMIN / ROOT) restaure les recouvrements annulés, retire le montant réenregistré, marque la décision `REVERTED` ; l’écart réapparaît dans **Écart inverse**. Refus si un recouvrement plus récent a été saisi après l’alignement.
- **Frontend 2.70.0 → Écarts de carnet →** **Accepter** disponible pour une vente en écart inverse ; dialogue d’alignement ; bouton **Revenir en arrière** sur les acceptés (admin).

### Changed

- **Backend 1.69.0 → caisse →** `CreditCollectionEvent` porte une `operationDate` optionnelle ; l’annulation d’un recouvrement utilise la journée comptable / d’opération du timeline.
- **Guide utilisateur →** procédures commercial et chef de recouvrement mises à jour ; index RAG et guide HTML régénérés.

### Fixed

- **Backend 1.69.1 →** le journal de recouvrement crédite la journée avec `operationDate` (test `CreditCollectionJournalAfterCommitTest` aligné).
- **Backend 1.69.1 →** retour arrière après ré-acceptation : ne lit que les lignes de journal non encore revenues ; `recordAlignmentRecovery` génère une nouvelle référence si `FC-ALIGN-*` est déjà soft-deleted.
- **Frontend 2.70.1 →** confirmation **Revenir en arrière** : Promise gérée (`void` + `.catch`) pour le Quality Gate Sonar (Reliability / typescript:S9383).

## Backend, Frontend & Mobile — 2026-11-28 (réajustement de la part société par session)

### Added

- **Backend 1.68.0 → mode de réajustement par session →** colonne `society_share_adjustment_mode` sur `tontine_session` (Flyway V051) : `MANDATORY` (obligatoire), `OPTIONAL` (facultatif) ou `DISABLED` (aucun). Session 2026 : obligatoire ; une nouvelle session démarre sans réajustement. Modifiable par `PUT /sessions/current` tant que la session n'est pas terminée (`ENDED`), donc aussi après la clôture.
- **Backend 1.68.0 → étape obligatoire →** en mode obligatoire, la première commande ou la livraison directe d'un membre est refusée tant que sa part société n'a été ni validée ni corrigée, sauf si la saisie arrive avec la commande. Sans collecte régulière, rien n'est imposé.
- **Backend 1.68.0 →** `TontineMemberRespDto.societyShareComputed` (part du système) ; le pack du chef de recouvrement porte aussi la part du système, le solde disponible, le total cotisé hors livraison et le mode de la session.
- **Frontend 2.69.0 → Paramètres de la session →** liste **Réajustement de la part société** (Obligatoire, Facultatif, Aucun).
- **Frontend 2.69.0 / Mobile 2.53.0 → formulaire de réajustement →** total cotisé (hors livraison), part société du système, total disponible, part réelle, note d'observation facultative, puis **Total disponible réel après saisie**, recalculé pendant la frappe. Même contenu dans le contrôle du chef de recouvrement.
- **Frontend 2.69.0 / Mobile 2.53.0 → mode obligatoire →** le formulaire s'ouvre avant le choix des articles (web : **Préparer la livraison** ; mobile : à l'ouverture de la commande, avant la commande comme la livraison directe). Sans saisie, l'écran de commande se ferme.

### Changed

- **Frontend / Mobile → mode Aucun →** les boutons de réajustement sont cachés (fiche membre web et mobile, commande, chef de recouvrement) ; le serveur refuse les saisies et ignore celle jointe à une commande. Les parts déjà saisies restent appliquées.
- **Frontend 2.69.0 →** le formulaire affiche les montants à tous les profils qui peuvent réajuster (plus seulement avec le droit de voir la part société).

### Fixed

- **Mobile 2.53.0 → import des membres →** la synchronisation n'effaçait plus l'état de la part société (validée, corrigée, verrou du chef de recouvrement) ; une saisie hors ligne pas encore envoyée est réappliquée après l'import, pour que la liste, la fiche et les reçus gardent le disponible réajusté. SQLite v42 (`societyShareAdjustmentMode` sur la session, `societyShareComputed` sur le membre).

## Backend, Frontend & Mobile — 2026-11-27 (réajustement de la part société tontine)

### Added

- **Backend 1.67.0 → réajustement de la part société →** `POST /api/v1/tontines/members/{id}/society-share-adjustments` : la part société réelle de l'année saisie pour un membre est validée si elle est égale à la part en place (à 1 FCFA près, aucune mise à jour), sinon elle remplace le calcul automatique (`society_share_override`) et le solde disponible est recalculé tout de suite. La part saisie survit à tous les recalculs (collectes, annulations, contrôle de carnet, migration V3, restauration commerciale) via `TontineSocietyShareOverride`, plafonnée au total des collectes régulières ; sans collecte, pas de réajustement. Les collectes à la livraison restent hors part société.
- **Backend 1.67.0 → historique →** table `tontine_society_share_adjustment` (Flyway V050) : part calculée par l'application, part avant la saisie, montant saisi, part retenue, soldes avant / après, écran d'origine, auteur, commentaire. `GET …/society-share-adjustments`.
- **Backend 1.67.0 → priorité du chef de recouvrement →** sa validation ou sa correction verrouille la part (`society_share_locked`) : la saisie d'un commercial est ensuite refusée (inscrite `REJECTED` quand elle arrive avec une commande, qui continue avec la part du chef de recouvrement).
- **Backend 1.67.0 → commande tontine →** `CreateDeliveryDto.societyShareAdjustment` : la part saisie pendant la commande est appliquée dans la même transaction, avant le contrôle du plafond. Le plafond retire de l'estimation la hausse de part saisie (une baisse ne le relève pas). Une commande en attente suit la nouvelle part (reliquat, solde prévisionnel) et repasse en attente si elle dépasse le nouveau plafond.
- **Backend 1.67.0 → retour au calcul automatique →** `POST …/society-share-adjustments/reset`, permission `ROLE_RESET_TONTINE_SOCIETY_SHARE` (super admin, admin).
- **Frontend 2.68.0 → fiche membre tontine →** bouton **Réajuster la part société**, mention **Validée** / **Corrigée** sur l'indicateur Part Société, section **Historique de la part société**, retour au calcul automatique pour l'administrateur.
- **Mobile 2.52.0 → fiche membre (commercial) →** **Réajuster la part société** (bouton et menu ⋮) : saisie sans voir la valeur calculée ; hors ligne, la saisie est gardée (`tontine_society_share_pending`, SQLite v41), appliquée au calcul local et envoyée à la synchronisation avant les commandes.
- **Mobile 2.52.0 → commande tontine (delivery-creation) →** **Réajuster la part société** recalcule tout de suite le solde et le plafond ; la part part avec la commande, dans la même requête.
- **Mobile 2.52.0 → chef de recouvrement →** bloc **Part société** dans le contrôle de carnet tontine : **Valider / corriger la part société**, file hors ligne `rm_tontine_society_shares` (pastille, synchro automatique). Le pack RM porte la part en place, son état et le verrou.

### Changed

- **Backend 1.67.0 → KPI de part société →** les totaux par période, par commercial et le revenu commercial de la session ajoutent l'écart des parts réajustées (date de la saisie).
- **Backend 1.67.0 → réinitialisation des collectes d'une session →** efface aussi les réajustements de part société.
- **Mobile 2.52.0 → calcul local →** `applySocietyShareOverride` applique la part saisie comme le serveur ; le plafond de la fiche et de la commande en tient compte.

## Backend & Mobile — 2026-11-26 (reçu de crédit lisible, prix unitaire sur les reçus)

### Added

- **Backend 1.66.0 → paramètre `SHOW_RECEIPT_UNIT_PRICE` →** (défaut désactivé) règle le prix unitaire sur le reçu de crédit et le reçu de livraison tontine, pour tous les profils. Désactivé : seul le total est imprimé.

### Changed

- **Mobile 2.51.0 → reçu de commande tontine (écran Livraison fin d'année) →** réécrit en 11–14 px gras noir, membre / commercial en blocs, soldes dans un encadré ; prix unitaire selon `SHOW_RECEIPT_UNIT_PRICE` (impression et aperçu), sinon quantités et total seulement.
- **Mobile 2.51.0 → reçu de crédit →** réécrit pour l'imprimante thermique 56 mm : texte 11–14 px en gras, noir pur (plus de gris pâle), articles sur deux lignes, bloc Total / Avance / Solde / Mise dans un encadré, QR code. Titre « REÇU D'ACHAT (Crédit) ».
- **Mobile → reçu de livraison tontine →** texte agrandi et noir ; prix unitaire selon `SHOW_RECEIPT_UNIT_PRICE` (type `RECEIPT` de `UnitPriceVisibilityService`, aussi dans les aperçus).

## Backend, Frontend & Mobile — 2026-11-26 (correction de la mise d'un mois déjà cotisé)

### Added

- **Mobile → contrôle de carnet tontine (RM) →** sur un mois déjà cotisé, le champ « Mise du mois » est modifiable (avec la mise du système en repère) quand le carnet physique indique une autre mise. Le commercial reste figé. La mise corrigée est restaurée en modification d'un contrôle.
- **Frontend → modal de contrôle terrain →** même correction de mise sur un mois déjà cotisé.
- **Backend → `TontineService.correctFieldControlMonthStake` →** corrige la mise d'un mois déjà cotisé : la tranche d'historique du mois est remplacée et l'allocation du membre recalculée, sans collecte ni dette créée.

### Changed

- **Backend → contrôle terrain tontine →** la mise déclarée n'est plus ignorée quand le mois a des cotisations. Sans écart de montant (rien à accepter), elle est appliquée à l'enregistrement du contrôle ; avec un écart, à l'acceptation, y compris pour un écart « système au-dessus du carnet ».

## Frontend — 2026-11-26 (synthèse mensuelle, suivi des recalculs)

### Changed

- **Frontend → fiche membre → synthèse des collectes par mois →** les collectes de livraison n'ouvrent plus de mois : elles sont présentées sur une ligne « À la livraison » à part (exemptée de la part société) et ne sont plus comptées dans les jours et le total de la synthèse.

### Fixed

- **Frontend → Administration → Recalcul parts société →** les KPI suivent le recalcul le plus récent au lieu de rester sur le run sélectionné au chargement (tant qu'aucun ancien run n'est ouvert explicitement).

## Backend, Frontend & Mobile — 2026-11-26 (collectes de livraison exemptées, bascule en file)

### Changed

- **Backend → Tontine → collectes de livraison →** une collecte faite à la livraison (`isDeliveryCollection`) est exemptée de la part société, que la session soit active ou clôturée (avant : seulement session clôturée). Elle est créditée en entier au solde disponible, n'ouvre aucun mois et sa part société vaut 0. Règle partagée par V1, V2 et V3 (`TontineBalanceTopUp`). Pour les membres déjà calculés, lancer « Recalcul complet » depuis Administration → Recalcul parts société.
- **Frontend → fiche membre →** les collectes de livraison sont surlignées dans la liste avec la pastille « Livraison · exemptée part société ».
- **Mobile →** le calcul hors ligne exempte aussi les collectes de livraison en session active.

### Fixed

- **Backend → recalcul des parts société →** un changement du paramètre pendant qu'un recalcul tourne était ignoré (ex. V3 → V2 puis V2 → V3 avant la fin : aucun recalcul vers V3). Il est maintenant mis en file : à la fin du run, si la version configurée diffère de celle du run, un nouveau recalcul complet démarre vers la version courante.

## Backend, Frontend & Mobile — 2026-11-25 (part société V3)

### Added

- **Backend → Tontine → part société V3 (`TONTINE_SOCIETY_SHARE_VERSION=V3`) →** une mise est prélevée dès qu'un mois de cotisation est entamé (même sans 31 jours), puis une mise de plus à chaque bloc de 31 jours collectés dans ce mois (32e jour, 63e jour…). Les jours sont comptés bruts (montant / mise du mois), sans plafond de mois ni de mises. V2 reste disponible.
- **Backend → recalcul des parts société →** le passage à V3 relance le recalcul de tous les membres actifs (collectes actives). Une transaction par membre : un membre en échec est annulé seul, enregistré avec son motif et sa pile d'appels (table `tontine_allocation_migration_failure`, `V049`) et ne bloque jamais les autres. La progression est écrite par lot de 50.
- **Backend → rôle `ROLE_VIEW_TONTINE_SOCIETY_SHARE` (`V048`) →** accordé par défaut à SUPER_ADMIN, ADMIN et GESTIONNAIRE ; migration `V047` (`failure_report`).
- **Frontend → Administration → « Recalcul parts société » (`/admin/allocation-migration`, admin) →** historique des recalculs, progression en direct, liste paginée des membres en erreur avec détail technique dépliable, bouton « Relancer ce recalcul » (reprise d'un run échoué) et « Recalcul complet ». API : `GET /allocation-migration/runs`, `/runs/{id}`, `/runs/{id}/failures`, `POST /runs/{id}/retry`.
- **Mobile →** estimation hors ligne V3 identique au serveur.

### Changed

- **Frontend → Tontine → fiche membre →** la carte « Part société » n'affiche plus que la part prélevée (plus de « dû ») et n'est visible qu'avec `ROLE_VIEW_TONTINE_SOCIETY_SHARE` ou admin ; la section « Progression des mois » est retirée. Le paramètre propose V1, V2 et V3.
- **Backend →** en V3, `validatedMonths` et `currentMonthDays` valent 0 (ils ne pilotent plus le calcul).

### Fixed

- **Backend → recalcul des parts société →** un démarrage qui échoue est désormais tracé dans l'historique (run `FAILED` avec le motif) et peut être repris depuis la page d'administration ; la page suit la charte UI du frontend (header, KPI, tableaux, panneau de détail, confirmations `AlertService`).
- **Backend → recalcul des parts société →** le changement du paramètre n'enregistrait aucun run (`run=null`, `findById(null)`) : `startMigration` était appelée depuis un listener `AFTER_COMMIT`, sans transaction active, donc l'INSERT `IDENTITY` était différé et l'id restait nul. Le run est désormais créé dans une transaction `REQUIRES_NEW` commitée avant le lancement du job asynchrone ; un job sans identifiant est refusé.
- **Backend → recalcul des parts société →** `processMemberInNewTransaction` était appelée par auto-invocation : le `REQUIRES_NEW` ne s'appliquait pas. Elle passe maintenant par un `TransactionTemplate`.

## Mobile & Backend — 2026-11-24 (photo des membres tontine, filtre « Livrés »)

### Added

- **Mobile → Tontine → liste et fiche membre — photo de profil du client →** la photo (miniature locale, donc disponible hors ligne) remplace l'initiale ; un clic ouvre l'aperçu agrandi sans ouvrir la fiche. Initiales conservées sans photo.
- **Mobile → Tontine → filtre rapide « Livrés » →** remplace « En attente » : uniquement les membres déjà livrés, le dernier livré en tête.
- **Backend → `GET /api/v1/tontines/members` →** paramètre `excludeDelivered` appliqué en base ; avec `deliveryStatus=DELIVERED`, tri par date de livraison décroissante.

### Changed

- **Mobile → Tontine → « Tous », « Actifs », « À faire » →** n'incluent plus les membres déjà livrés (hors ligne et en ligne ; en ligne, le filtre est appliqué par le serveur).

## Frontend & Backend — 2026-11-24 (filtre par date de livraison prévue)

### Added

- **Tontine → Livraisons — filtre « Livraison prévue » du … au … →** les paramètres `plannedFrom` / `plannedTo` (bornes incluses) s'appliquent à la liste, aux KPI, à la recherche, au compte et à la validation des commandes en attente, et à la demande de stock groupée, pour que les actions en masse visent exactement les lignes affichées. Le filtre remplace la période tant qu'il est actif ; le champ « Membres à livrer le » reprend la date de début.

### Changed

- **PDF « Membres à livrer » →** chaque membre affiche téléphone, quartier et adresse sur des lignes séparées, et la colonne « Solde net disponible » (solde cotisé du membre, distinct du montant de la commande).

## Mobile & Backend — 2026-11-24 (date de livraison prévue visible)

### Added

- **Tontine — sélecteur de date de livraison prévue →** carte cliquable avec icône calendrier et calendrier en français (jamais avant aujourd'hui, date effaçable), présente sur la page de création, dans la fenêtre « Confirmer la commande » (qui remplace l'alerte où le champ passait inaperçu) et sur « Modifier la commande ». API `PUT /deliveries/{id}/items` : champs `updatePlannedDate` et `plannedDeliveryDate` ; sans `updatePlannedDate`, la date existante reste intacte (anciens mobiles).

## Docs & Infra — 2026-11-21 (cache Gradle et miroir Maven Central)

### Fixed

- **Builds Android (CI mobile, CI espace client, APK release) —** Maven Central refusait souvent les téléchargements (429), et la relance existante échouait de la même façon car Gradle réutilisait la résolution ratée : le CI mobile échouait et l'APK n'était pas construit. Nouvelle action `.github/actions/setup-gradle-resilient` : cache des dépendances Gradle entre les builds (`gradle/actions/setup-gradle@v4`, écrit depuis `main`, lu par les PR) et miroir Google de Maven Central placé avant les dépôts du projet (script d'initialisation `.github/gradle/maven-central-mirror.init.gradle`). Script `.github/scripts/gradle-with-retry.sh` (3 tentatives, `--refresh-dependencies` dès la 2e) pour les 4 builds Gradle, y compris les APK release qui n'avaient pas de relance. Plan `.cursor/plans/ci_gradle_cache_miroir.plan.md`.

## Docs & Infra — 2026-11-21 (fiabilité terrain des commandes tontine)

### Changed

- **Guide utilisateur —** mobile : plafond affiché sur la fiche et au récapitulatif, **Ajouter un article** en modification et à la livraison, fenêtres d'erreur et de succès, reçu enregistré en PDF quand l'imprimante n'est pas disponible. Web : plafond dans l'aperçu de livraison. Index RAG et guide HTML régénérés.
- **Plan —** `.cursor/plans/tontine_fiabilite_terrain.plan.md` (audit des causes et cas limites).

## Docs & Infra — 2026-11-21 (board de pilotage du recouvrement)

### Changed

- **Guide utilisateur (chef de recouvrement, gestionnaire) —** écran **Recouvrement terrain** réécrit en board de pilotage : points d'attention, taux du mois et objectif, comparaison au mois précédent, tendance sur 30 jours, retards prioritaires, couverture des carnets, vue **Tous les chefs**. Paramètres **RECOVERY_MONTHLY_RATE_TARGET** et **RECOVERY_COVERAGE_TARGET** dans **Paramètres généraux**. Versions imprimables, index RAG et guide HTML régénérés. Plan `.cursor/plans/recouvrement_board_pilotage.plan.md`.

## Docs & Infra — 2026-11-21 (recouvrement terrain, nouvelle présentation)

### Changed

- **Guide utilisateur (chef de recouvrement, gestionnaire) —** écran **Recouvrement terrain** : accès, filtres, choix du chef, indicateurs, cartes par commercial. Versions imprimables, index RAG et guide HTML régénérés.

## Docs & Infra — 2026-11-21 (remise au gestionnaire, nouvelle présentation)

### Changed

- **Guide utilisateur (gestionnaire, secrétaire) —** écran **Remise au gestionnaire** : accès depuis le cockpit, arrivée directe du secrétaire sans indicateurs financiers, navigation par mois. Versions imprimables, index RAG et guide HTML régénérés.

## Docs & Infra — 2026-11-21 (liste des commerciaux et bilan tontine)

### Changed

- **Guide utilisateur (gestionnaire) —** mention **À vérifier** du bilan tontine : origine habituelle de l'écart et contrôle carnet. Versions imprimables, index RAG et guide HTML régénérés.

## Frontend — [2.66.2] — 2026-11-24

### Fixed

- Édition article : les prix de vente gros / demi-gros, les unités du demi-gros et les offres personnalisées sont à nouveau pré-remplis au rechargement du formulaire (évite aussi leur écrasement silencieux à l'enregistrement).

## Frontend — [2.66.1] — 2026-11-21

### Fixed

- **Fiche membre tontine —** « Date de livraison » affichait la date de demande pour une commande pas encore livrée (le serveur garde cette date tant que la remise n'est pas faite). Affiche désormais « Pas encore livrée ».

### Changed

- **Aperçu « Livrer » —** plafond de la commande (plus grand du solde prévisionnel et du solde net) et dépassement éventuel ; la confirmation reste bloquée au-delà.

## Frontend — [2.66.0] — 2026-11-21

### Added

- **Recouvrement terrain — board de pilotage (`/report/daily/recovery`) →** la page s'appuie sur `GET /api/v1/recovery-manager/board` (`RecoveryManagerService.getBoard`). Points d'attention cliquables (écarts de carnet en attente, gros retards jamais contrôlés ou sans contrôle depuis 30 jours, taux ou couverture sous l'objectif au prorata du mois, chef sans opération depuis 5 jours) ; cinq KPI (taux du mois avec repère d'objectif, recouvré sur la période, mois en cours comparé aux mêmes jours du mois précédent, à remettre, retards délai) ; tendance du recouvré par jour sur 30 jours (barres avec infobulle, clavier) ; **Retards prioritaires** (10 plus gros dus nets en retard de délai, dernier contrôle, lien vers le crédit). Pour un chef : **Couverture des carnets du mois** avec repère d'objectif, puis activité terrain, à remettre et opérations comme avant.
- **Vue « Tous les chefs » (gestionnaire) →** entrée par défaut de la liste **Chef de recouvrement** (plus de présélection du premier chef, pas de `?manager=`) : tableau des chefs côte à côte (recouvré, opérations, taux du mois, évolution, couverture crédit et tontine, écarts, carnets vérifiés, tournée du jour) avec ligne **Équipe** ; le nom d'un chef ouvre sa vue. L'activité terrain, le détail des opérations et l'export PDF restent propres à un chef et sont masqués dans cette vue.
- Visite guidée du recouvrement en version 2 (relancée une fois), test Playwright du cockpit étendu (board du chef, vue équipe, passage à un chef).

## Frontend — [2.65.0] — 2026-11-21

### Added

- **Rapport commerciaux — Recouvrement terrain →** nouvel écran `/report/daily/recovery` dans la nouvelle présentation : barre de filtres du rapport (période, commercial), choix du **Chef de recouvrement** par liste déroulante pour le gestionnaire (au lieu de la saisie de l'identifiant), quatre indicateurs (taux du mois, montant recouvré, à remettre, opérations) au format « 100 300 F », activité terrain, cartes **À remettre par commercial** (lien vers la fiche avec les KPI financiers), opérations paginées, **Exporter en PDF**, visite guidée, lien **Ancienne présentation** (`?tab=recovery`). Les appels sont ceux de l'onglet « Recouvrement », hérités sans duplication ; l'onglet reste inchangé.
- **Cockpit →** **Recouvrement terrain** ouvre la nouvelle page sur la même période. Un chef de recouvrement sans `ROLE_KPI_FINANCIER_RAPPORT_JOURNALIER` arrive sur cette page au lieu de l'ancienne présentation.

## Frontend — [2.64.0] — 2026-11-21

### Added

- **Rapport commerciaux — Remise au gestionnaire →** nouvel écran `/report/daily/remittance` dans la nouvelle présentation : mois **‹ ›** et dates **Du / au** dans le mois (gardés dans l'adresse), six indicateurs en « 100 300 F » (reste à remettre, crédit, tontine, solde nouveaux comptes, dépenses, montant net), dépenses à déduire, **Soumettre la remise** (secrétaire), **Accuser réception** / **Initier la réception** (gestionnaire), historique paginé avec les versements inclus, visite guidée. La logique est celle de l'onglet « Remise », héritée sans duplication ; l'onglet reste inchangé.
- **Cockpit →** bouton **Remise au gestionnaire** (gestionnaire, secrétaire). Un secrétaire sans `ROLE_KPI_FINANCIER_RAPPORT_JOURNALIER` arrive sur la remise au lieu de l'ancienne présentation.
- **Ancienne présentation →** `?tab=remittance` ouvre l'onglet **Remise** (lien « Ancienne présentation » de la remise, affiché seulement avec les KPI financiers du rapport).

## Frontend — [2.63.0] — 2026-11-21

### Fixed

- **Rapport commerciaux et stock commercial mensuel →** la liste déroulante **Commercial** (« Toute l'équipe ») s'ouvrait sous les cartes suivantes (KPI de **Pilotage des commerciaux**, bandeau « Mois clôturés à régulariser » de **Stock commercial mensuel**). Le panneau est rattaché à la page (`appendTo="body"`) et passe au-dessus.

### Changed

- **Fiche commercial — Bilan tontine →** la mention **À vérifier** ne donne plus d'explication entre parenthèses ; l'écart (collectes chez des membres non enregistrés) se retrouve au contrôle carnet.

## Mobile — [2.49.11] — 2026-11-24

### Changed

- **Livraison tontine —** sélecteur d'offre (Unité / Pack) sous forme de boutons avec prix visible à la place de la liste native ; cartes articles, compteur de quantité en pilule et récapitulatif du pied de page remaniés pour un rendu plus sobre, dans le design system existant.

### Fixed

- **Livraison tontine —** le pack choisi (ex. « Gros — 3 300 FCFA ») est maintenant pris en compte dans le panier : l'offre était ignorée et l'unité était toujours ajoutée. Le changement d'offre sur une ligne déjà au panier recalcule prix et total, et les quantités maximales (stock et catalogue) sont calculées en nombre de packs.

## Mobile — [2.49.10] — 2026-11-24

### Added

- **Recherche dans l'onglet Retards (RM) —** barre de recherche (nom, téléphone, référence, localité, commercial ; accents et casse ignorés). Hors ligne, elle filtre le pack local ; en ligne, elle interroge `GET /recovery-manager/field/late-credits` (même définition du retard que le pack) avec pagination « charger plus », en ne gardant que les commerciaux du plan du jour. Si le serveur échoue, repli sur le filtre local. Les compteurs Retards / Dû suivent la recherche ; les actions Vérifier, Contrôle et Clôturer sont inchangées.

### Fixed

- Libellé de l'onglet « Retardss » corrigé en « Retards ».

## Mobile — [2.49.9] — 2026-11-24

### Added

- **Journal de l'application : rotation, utilisateur, export (plan `plan_sauvegarde_RM.pdf`, Lot 3 / PR E) —** `app_logs.txt` est tourné à 1 Mo (3 fichiers conservés : `app_logs.txt`, `.1`, `.2`) au lieu de grossir sans limite. Chaque ligne porte désormais l'utilisateur connecté. Nouvel écran Plus RM « Exporter le journal » : les fichiers conservés sont réunis dans `Documents/elykia/journal-<utilisateur>-<date>.txt`, à transmettre au support.

## Mobile — [2.49.8] — 2026-11-24

### Added

- **Instantané des saisies RM après chaque saisie (plan `plan_sauvegarde_RM.pdf`, Lot 3 / PR F) —** `RmQueueSnapshotService` réécrit `Documents/elykia/rm-queue-snapshot.json` après chaque changement des files (au plus une fois par minute, la dernière modification est toujours écrite). Il contient uniquement les saisies non envoyées et disparaît dès que tout a été envoyé pendant la session. Aucun plugin natif : les plugins d'arrière-plan examinés n'accèdent pas à la base SQLite de l'application.
- **Récupération —** à l'ouverture de session RM, si les files sont vides alors que l'instantané existe, l'application propose de les restaurer (jamais automatiquement). L'instantané est consulté avant les sauvegardes complètes, car il est plus récent.

## Mobile — [2.49.7] — 2026-11-24

### Added

- **Restauration sûre des sauvegardes (plan `plan_sauvegarde_RM.pdf`, Lot 3 / PR D) —** avant toute restauration, la base courante est copiée dans `Documents/elykia/db-prerestore-*.sql` (3 conservées, jamais prises pour une sauvegarde classique). Les saisies RM non envoyées présentes avant la restauration sont replacées après elle (une sauvegarde est forcément plus ancienne que la base courante) ; la restauration restait déjà transactionnelle avec annulation en cas d'échec.
- **Saisies retrouvées à l'ouverture de session RM —** si les files sont vides alors qu'une des 5 sauvegardes récentes contient des saisies non envoyées, l'application propose de les restaurer (jamais automatiquement). La recherche passe avant l'écriture de la sauvegarde de début de session.

## Mobile — [2.49.6] — 2026-11-24

### Fixed

- **Terrain RM : les contrôles en attente restent visibles après reconnexion (plan `plan_sauvegarde_RM.pdf`, Lot 2 / PR C) —** en mode en ligne, la liste serveur ne connaît pas encore les contrôles crédit et tontine encore en file : le RM les croyait perdus et les refaisait. `mergeRmFieldControl` fusionne désormais liste serveur et file locale : sans contrôle serveur, ou si le contrôle local est plus récent, le statut local est affiché (avec la pastille « Local ») ; si le serveur a un contrôle plus récent, il est conservé et la pastille « Plus récent sur le serveur » signale le conflit (la saisie locale reste en file).

## Mobile — [2.49.5] — 2026-11-24

### Added

- **Envoi automatique des saisies RM (plan `plan_sauvegarde_RM.pdf`, Lot 2 / PR B) —** `RmPendingSyncCoordinator` envoie les saisies en attente au retour du réseau, à la reprise de l'application, à l'ouverture de session et avant une déconnexion volontaire. Une seule vague à la fois, les 7 files sont isolées (l'échec de l'une n'arrête pas les autres), nouvelles tentatives à 1 s, 5 s, 15 s puis 1 min, puis arrêt jusqu'au prochain déclencheur. Si la session ne peut plus être renouvelée, l'envoi s'interrompt jusqu'à la reconnexion. Chaque vague est tracée dans les journaux.
- **Pastille « en attente » —** nombre de saisies non envoyées en permanence sur l'onglet Terrain du RM (`RmPendingQueuesService.pendingCount$`).

## Mobile — [2.49.4] — 2026-11-24

### Added

- **Session durable pour les RM (plan `plan_sauvegarde_RM.pdf`, Lot 2 / PR A) —** un 401 (jeton de 24 h expiré) ne déconnecte plus : `AuthService.refreshAccessToken()` appelle `/api/auth/refreshtoken` (appel unique partagé, appareil transmis si la restriction est active), met à jour le jeton puis `SessionExpiredInterceptor` rejoue la requête une seule fois. Si le renouvellement échoue, le comportement du Lot 1 reste : aucune déconnexion tant que des saisies attendent d'être envoyées.

### Changed

- **Backend (configuration) —** `jwtRefreshExpirationMs` passe de 24 h à 14 jours (1 209 600 000 ms) en `prod`, `uat` et `formation`, sinon le refresh token expirait en même temps que le jeton. Pas de rotation du refresh token (le serveur renvoie le même).

## Mobile — [2.49.3] — 2026-11-23

### Fixed

- **Tontine — solde disponible partout —** la liste des membres, la fiche, la cotisation et le reçu de cotisation affichent le **solde disponible** (`availableContribution`) ; le total cotisé et la « contribution attendue » ne sont plus montrés.
- **Fiche membre à 0 ou à un montant réduit —** la fiche additionnait seulement les cotisations présentes sur le téléphone (historique parfois partiel). À l'ouverture, le membre et son historique complet sont relus sur le serveur s'il répond (sauf cotisations locales en attente). Hors ligne, une cotisation ajoute son montant au solde connu au lieu de recalculer sur un historique partiel (`replayLocalAllocation`).
- **Complément de solde à la livraison —** plus de reçu de tontine généré : un message confirme l'enregistrement puis retour au récapitulatif de la livraison avec le solde à jour.
- **Complément de solde à la livraison —** le montant ne peut plus être inférieur au reste à payer (formulaire et enregistrement).
- **Commande, catalogue —** le stock magasin s'affiche sur chaque article (page de commande et sélecteur d'article), avec l'heure de sa dernière lecture. En ligne, il est relu sur le serveur ; hors ligne, la dernière valeur lue est conservée (colonnes `articles.warehouseStock` et `warehouseStockAt`, SQLite v40, distinctes de `stockQuantity` qui reste à 0 à l'initialisation). Aucun blocage de la quantité.
- **Commande —** les choix « Mon stock » / « Catalogue » sont fixés dans l'en-tête (sélecteur d'article et page de commande) : le défilement n'agit plus dessus, et la recherche ne recouvre plus les blocs du dessus.

## Mobile — [2.49.2] — 2026-11-23

### Fixed

- **Chef de recouvrement — perte des contrôles non synchronisés —** une session expirée (jeton de 24 h) provoquait une déconnexion automatique qui vidait les files hors ligne (contrôles crédit et tontine, contacts, clôtures, carnets, affectations) avant toute reconnexion. La purge à la déconnexion ne retire désormais que les opérations déjà envoyées : une saisie non synchronisée n'est jamais supprimée, ni par la déconnexion automatique, ni par le bouton **Déconnexion** de l'onglet Plus, ni lors d'un changement de compte. Le plan et le pack du jour sont conservés tant qu'il reste des saisies à envoyer.
- **Session expirée (401) avec des saisies en attente —** plus de déconnexion automatique : la session reste ouverte, une fenêtre indique que les saisies sont conservées et propose **Se reconnecter**. Un 401 pendant une saisie en ligne n'est plus traité comme un refus métier : la saisie est enregistrée en local pour être envoyée après reconnexion.
- **Alerte de déconnexion et de sortie —** les données en attente du chef de recouvrement sont maintenant prises en compte (`hasUnsyncedData`), le bouton **Déconnexion** de l'onglet Plus demande confirmation s'il reste des éléments à envoyer.

### Added

- **Sauvegardes de la base —** une sauvegarde (`Documents/elykia/db-backup-*.sql`) est écrite à l'ouverture de session d'un chef de recouvrement et avant une déconnexion s'il reste des saisies non synchronisées. Seules les 10 plus récentes sont conservées.

## Backend — [1.64.1] — 2026-11-21

### Changed

- **Messages de plafond des commandes tontine —** création, seconde commande et `PUT /api/v1/tontines/deliveries/{id}/items` : le message donne le montant, le plafond et le dépassement au format français (« La commande (62 300 FCFA) dépasse le plafond de ce membre (25 500 FCFA) de 36 800 FCFA… »). Remise refusée : solde net, montant et manque en FCFA (fini `%.2f`). Test d'intégration PostgreSQL du plafond à la création et à la modification.

## Backend — [1.64.0] — 2026-11-21

### Added

- **Board de pilotage du recouvrement →** `GET /api/v1/recovery-manager/board?startDate&endDate&recoveryManagerUsername&commercialUsername` (`RecoveryBoardController`, `RecoveryBoardService`, `RecoveryBoardDto`), même contrôle d'accès que le rapport (`@recoveryReportAccess.canRead()`). Un chef reçoit toujours son propre board ; le gestionnaire reçoit un chef, ou **tous les chefs** sans `recoveryManagerUsername` (nouveau `RecoveryReportAccess.isSupervisor()`). Contenu : recouvré, opérations et à remettre par commercial de la période ; taux du mois (règle du taux mensuel : recouvré du mois / dû live des retards délai, net du reliquat) ; recouvré du 1er au jour J comparé au 1er–J du mois précédent (pas de taux du mois précédent : le dénominateur n'est pas historique) ; couverture des carnets depuis le 1er du mois ; recouvré par jour sur 30 jours ; 10 retards délai prioritaires (dû net décroissant, puis jours de retard) avec dernier contrôle ; points d'attention ; pour tous les chefs, une ligne par chef (profil `RECOVERY_MANAGER` actif ou chef présent dans les opérations) avec tournée du jour (`RecoveryFieldDayPlanRepository.findByPlanDate`).
- **Objectifs du recouvrement →** paramètres `RECOVERY_MONTHLY_RATE_TARGET` (`10`, taux du mois visé par chef, en %) et `RECOVERY_COVERAGE_TARGET` (`30`, part du portefeuille en cours contrôlée dans le mois, par chef, en %), `init-data[15]` et `[16]` (tests : `[4]`, `[5]`). Valeurs par défaut posées faute d'objectif métier ; vide ou hors 0–100 : pas d'objectif. Alerte quand la valeur est sous l'objectif au prorata des jours écoulés du mois.
- **Couverture de l'équipe →** les requêtes natives `summarizeInProgressCoverage` (crédit et tontine) acceptent un chef nul (`CAST(:observer AS text) IS NULL OR …`) : sans ce changement, la couverture « Tous les chefs » valait toujours 0. Le rapport d'un chef passe toujours son nom : son résultat ne change pas. Test Postgres ajouté à `RecoveryManagerActivityPostgresIntegrationTest`.
- Requêtes `RecoveryManagerOperationRepository.sumByDay`, `summarizeByRecoveryManager`, `findLastOperationDateByRecoveryManager`. `CarnetEcartItemDto.observedBy` et `CarnetEcartDecisionService.listPendingForBoard` (écarts en attente, sans contrôle d'accès, filtrés par le board sur l'auteur du constat). Tests `RecoveryBoardServiceTest`.

## Backend — [1.63.1] — 2026-11-21

### Fixed

- **Rapport de recouvrement terrain — accès du gestionnaire →** les cinq lectures de `api/v1/recovery-manager` (opérations, synthèse, activité, taux mensuel, PDF) exigeaient `hasAnyRole('RECOVERY_MANAGER', 'MANAGER', 'ADMIN')`. Il n'existe pas de `ROLE_MANAGER`, et les autorités Spring sont les permissions de l'utilisateur, pas son profil : le gestionnaire recevait « Access Denied ». Nouveau contrôle `RecoveryReportAccess` (`@PreAuthorize("@recoveryReportAccess.canRead()")`) : permission `ROLE_RECOVERY_MANAGER` ou `ROLE_ADMIN`, ou profil GESTIONNAIRE, ADMIN, SUPER_ADMIN. Un chef de recouvrement ne lit que son propre rapport : le `recoveryManagerUsername` qu'il envoie est remplacé par son nom.
- **Activité terrain sans filtre commercial →** `GET /api/v1/recovery-manager/report/activity` sans `commercialUsername` renvoyait 500 (`function lower(bytea) does not exist`) : le paramètre nul de `LOWER(:commercial)` n'était pas typé. `CAST(:commercial AS String)` dans `CreditRepository.countEnabledInProgress`, `countCarnetVerifiedByObserver` et leurs équivalents de `TontineMemberRepository`. Tests sur PostgreSQL : `RecoveryManagerActivityPostgresIntegrationTest`, `RecoveryManagerControllerSecurityIntegrationTest`.

## Docs & Infra — 2026-11-28 (navigation par modules métier, design tokens `--ely-*` & garde-fou CI)

### Added

- **Garde-fou CI design tokens (`.github/scripts/check-frontend-design-tokens.py`, `.github/design-tokens-baseline.json`, `.github/workflows/ci.yml`) —** contrôle en mode cliquet empêchant toute hausse des couleurs hexadécimales et déclarations `font-family` en dur par dossier `features/*` et imposant **0** occurrence dans les zones strictes (`shared/ui/`, `layout/module-rail/`, `layout/module-menu/`).
- **ADR & Guides (`docs/adr/ADR-002-navigation-modules-design-tokens.md`, `docs/DEPLOYER_NOUVELLE_ENTREPRISE.md`, `user-guide/docs/navigation_modules.md`) —** documentation de la navigation en trois colonnes, des tokens `--ely-*`, du déploiement multi-entreprises sans code et régénération de l'index RAG (`backend/src/main/resources/ai/user-guide-index.json`, 367 chunks).

## Docs & Infra — 2026-11-25 (refonte DDD du stock magasin multi-agences, traçabilité des lots & bon de commande fournisseur)

### Changed

- **Guide utilisateur & RAG (`user-guide/docs/storekeeper/index.md`, `user-guide/docs/storekeeper/articles.md`, `user-guide/docs/storekeeper/stock_commercial.md`, `user-guide/docs/manager/index.md`, `backend/src/main/resources/ai/user-guide-index.json`) —** documentation des 3 compteurs magasin par agence (**En stock / Réservé / Disponible**), du profil global **Responsable Magasinier (`STOREKEEPER_MANAGER`)**, de la réservation à la validation avec livraison partielle et création automatique d'une demande reliquat, du **Bon de Commande Fournisseur (PDF)**, de la **Traçabilité & Liquidation des Lots** (`/stock/lot-traceability`) et des **Transferts Inter-Agences** (`/stock/transfers`) ; régénération de l'index RAG (362 chunks).
- **Catalogue IA (`backend/src/main/resources/ai/schema-catalog.json`) —** ajout des tables `warehouse_stock_position`, `warehouse_stock_reservation`, `warehouse_stock_ledger_entry`, `warehouse_stock_transfer`, `warehouse_stock_transfer_item`, `commercial_stock_request`, `commercial_stock_request_item`, `commercial_stock_return`, `commercial_stock_return_item` et des règles métier de traçabilité des lots FIFO.

## Docs & Infra — 2026-11-24 (adaptation DDD multi-agences PR #113 & multi-sessions Tontine PR #184)

### Changed

- **Guide utilisateur & RAG (`user-guide/docs/commercial/tontine.md`, `user-guide/docs/customer/tontine.md`, `backend/src/main/resources/ai/user-guide-index.json`) —** documentation de la création et sélection de plusieurs sessions de tontine dans la même année (`ANNUAL` + `EXTRA`) côté commercial/gestionnaire et côté Espace Client ; régénération de l'index RAG (357 chunks).
- **Plan d'intégration (`.cursor/plans/multi_agency_and_multi_tontine_sessions.plan.md`) —** plan en 5 phases d'adaptation des PR #113 (multi-agences) et #184 (multi-sessions Tontine) aux 20 modules Spring Modulith, Angular 21 standalone et Ionic 9 sur la branche tronc `migration-develop`.

## Docs & Infra — 2026-11-22 (plan de refonte domaine `Sale`)

### Added

- **Plan d'architecture (`.cursor/plans/sale_domain_refactoring.plan.md`) —** formalisation du plan incrémental en 4 phases de refonte de l'entité/service `Credit` vers un domaine `Sale` (`SaleType { CREDIT, CASH, TONTINE }`, `sealed interface SaleLifecyclePolicy`, éclatement de `CreditService`/`CreditRepository`, objets-valeur `@Embeddable` sur `@Table(name = "credit")` sans rupture SQL/Envers/REST) sur la branche `migration/sale-domain-refactoring` (intégrant `migration/architecture-refonte` + `migration/frontend-angular-21`).

## Docs & Infra — 2026-11-21 (migration frontend Angular 21 — Docker, CI Vitest & règles standalone)

### Changed

- **Docker (`frontend/Dockerfile`) —** passage de `node:20.19.3` à **`node:22-bookworm-slim`** et de `npm install --legacy-peer-deps` à **`npm ci`** strict.
- **CI/CD (`.github/workflows/ci.yml`, `.github/workflows/e2e.yml`) —** ajout de l'exécution des tests unitaires Vitest (`npm run test:ci`, 113 fichiers / 233 tests) et de la garde d'architecture 4 couches (`.github/scripts/check-frontend-architecture.py`) sous Node 22 dans `build-frontend`, passage de `e2e.yml` à Node 22 + `npm ci` strict.
- **Gouvernance frontend (`docs/adr/ADR-001-frontend-angular-21-architecture.md`, `.cursor/rules/`, `.github/scripts/`) —** formalisation de l'architecture 4 couches (`core/`, `layout/`, `shared/`, `features/`), bootstrap 100 % standalone (`app.config.ts`, `app.routes.ts`, `MainLayoutComponent`), path aliases `@core/*` / `@layout/*` / `@shared/*` / `@features/*` / `@env/*` (suppression de `src/*`), et `AlertService` (`ngx-sonner` + `@angular/cdk/dialog`).

## Docs & Infra — 2026-11-21 (déploiement TEST dédié `migration-v4` & CI sélective PR)

### Added

- **CI/CD (`.github/workflows/deploy-migration-v4-test.yml`) —** workflow autonome déclenché uniquement sur la branche `migration-v4` (et `workflow_dispatch` verrouillé sur `migration-v4`) pour builder/tester le backend Java 25 (`mvn -B verify` + image Docker `ghcr.io/aquila04/elykia-backend:<sha>` & `:migration-v4`, sans toucher au tag `:latest`), résoudre automatiquement la dernière image `frontend` publiée sur `main`, et déployer **exclusivement** sur l'environnement `test` (aucun job ni secret `prod`).
- **CI PR sélective par module Spring Modulith (`.github/scripts/resolve-backend-test-filter.py`, `.github/workflows/ci.yml`) —** sur `pull_request`, calcule dynamiquement la fermeture transitive des modules impactés depuis les `package-info.java` et n'exécute que `ModularityTests` + les tests des modules modifiés et de leurs dépendants aval (bascule automatique en suite complète si un module socle ≥ 12 dépendants, `pom.xml`, `resources/`, `Dockerfile` ou un test `integration/` change). Désactive le `push` GHCR sur les `pull_request` (évite d'écraser `:latest` avant merge et économise le build Docker AOT sur PR) ; sur `push` (`main`, `develop`, `release/**`, `prod/**`), `ci.yml` conserve intégralement `mvn -B verify` + JaCoCo + `docker build/push` pour compatibilité 100 % avec `cd.yml` et `e2e.yml`.
- **Health check & rollback automatique CD (`deploy/deploy.sh`, `.github/workflows/deploy-migration-v4-test.yml`) —** après `docker compose up -d`, attend 10 s puis sonde `/actuator/health` du conteneur backend (via IP bridge + `curl` côté hôte, avec repli `/dev/tcp` bash sans dépendance `curl` dans `eclipse-temurin:25-jre`) toutes les 3 s jusqu'à 90 s avec détection rapide de crash-loop (`exited`/`dead` ou ≥ 3 restarts). Le pointeur `${ENV}_current.txt` n'est mis à jour qu'une fois `status=UP` confirmé ; en cas d'échec, les 80 dernières lignes de logs sont affichées, la release échouée est marquée `.failed`, un rollback automatique vers la release précédente est déclenché via `deploy/rollback.sh` et le job CD sort en erreur (`exit 1`).

## Docs & Infra — 2026-11-21 (refonte Monolithe Modulaire — CI/E2E & README)

### Changed

- **CI/CD (`.github/workflows/ci.yml`, `.github/workflows/e2e.yml`) —** suppression du dossier `backend-lib/`, du job `build-backend-lib`, des 3 étapes préalables `mvn clean install` (`common-entities`, `common-securities`, `elykia-client`) et de la publication Maven GitHub Packages (`Deploy Backend Maven Artifact`). Le backend est désormais compilé, vérifié et packagé en un seul build autonome `mvn -B verify --file backend/pom.xml`, livré uniquement via l'image Docker GHCR.
- **Documentation (`README.md`, `memory-bank/`) —** mise à jour de l'arborescence, des prérequis (Java 25, Maven 3.9+, sans build préalable de `backend-lib/`) et des 5 modules Spring Modulith.

## Docs & Infra — 2026-11-21 (migration backend Java 25 / Spring Boot 4.2.0 — Docker & CI)

### Changed

- **Docker (`backend/Dockerfile`) —** passage de l'image runtime de `eclipse-temurin:17-jre` à **`eclipse-temurin:25-jre`** (base Debian glibc, UID/GID 999 et Tesseract conservés).
- **CI/CD (`.github/workflows/ci.yml`, `.github/workflows/e2e.yml`) —** passage de `actions/setup-java@v5` de JDK `17` à **`25`** (`temurin`) pour les jobs `build-backend`, `build-backend-lib` et le démarrage backend du workflow E2E.

## Docs & Infra — 2026-11-21 (migration backend-lib Java 25 / Spring Boot 4.2.0)

### Changed

- **Backend-lib —** migration ordonnée des 3 bibliothèques partagées (`common-entities`, `common-security-service`, `optimize-elykia-client`) vers **Java 25 (LTS)**, **Spring Boot 4.2.0** (Spring Framework 7.1, Spring Security 7.2, Spring Data 2026.1 / Envers 4.2, Hibernate 7.4, Jackson 3, JUnit 6) et version uniforme **`4.0.0`** sur la branche `migration/java25-spring-boot-4` (étape 1 avant la migration de `backend/`).
- **Backend-lib (`common-entities:4.0.0`) —** starter modulaire `spring-boot-starter-webmvc`, versions `spring-data-envers`, `commons-lang3`, `lombok` (`1.18.48`) et `maven-compiler-plugin` (`3.16.0`) déléguées au BOM Spring Boot 4.2.0 ; remplacement de `jakarta.xml.bind.DatatypeConverter` par `java.util.Base64` dans `Converter`.
- **Backend-lib (`common-security-service:4.0.0`) —** adaptation de `WebSecurityConfig` à Spring Security 7 (`new DaoAuthenticationProvider(userDetailsService)`), migration de `AuthEntryPointJwt` vers Jackson 3 (`tools.jackson.databind.json.JsonMapper`), montée de `springdoc-openapi-starter-webmvc-ui` en `3.2.1` et de `jjwt` en `0.13.0` (`JwtUtils` migré vers `SecretKey`, `Jwts.SIG.HS256` et `Jwts.parser().verifyWith`), remplacement de `RandomStringUtils.randomAlphanumeric` déprécié par `RandomStringUtils.secure().nextAlphanumeric` dans `LicenceService`, ajout de `JwtUtilsTest` et `AuthEntryPointJwtTest`.
- **Backend-lib (`optimize-elykia-client:4.0.0`) —** remplacement de `@Where` (supprimé en Hibernate 7) par `@SQLRestriction` sur `Client`, suppression de l'import `JacksonProperties` (Boot 3) et remplacement de `DatatypeConverter` par `java.util.Base64` dans `ClientMapper`, comparaison typée sur l'enum `State` dans `ClientSpecification`, montée de MapStruct (`1.6.3`), Thumbnailator (`0.4.21`) et MinIO (`9.0.4` + `okhttp-jvm:5.5.1`, adaptation `ListAllMyBucketsResult.Bucket` et `PutObjectArgs.Builder.stream`), ajout de `ClientMapperBase64Test` et `MinioStorageServiceImplTest`.

## Docs & Infra — 2026-11-21 (date de livraison planifiée)

### Changed

- **Guide utilisateur —** web : date de livraison prévue à la préparation de la livraison, colonne **Prévue le** et PDF **Membres à livrer le** sur la page Livraison. Mobile : date prévue dans la confirmation de commande, sur le reçu et la fiche. Index RAG et guide HTML régénérés.
## Docs & Infra — 2026-11-21 (filtre stock / catalogue des commandes tontine)

### Changed

- **Guide utilisateur —** mobile : « Mon stock tontine / Catalogue général », Disponible / Réservé / Libre. Web : source des articles dans « Préparer la Livraison ». Index RAG et guide HTML régénérés.

## Docs & Infra — 2026-11-21 (validation automatique des commandes tontine)

### Changed

- **Guide utilisateur (gestionnaire) —** « Validation automatique des commandes tontine » dans les paramètres généraux. Index RAG et guide HTML régénérés.
- **Memory-bank —** `systemPatterns.md` décrit le mécanisme des paramètres applicatifs (`init-data`, amorçage des seules clés absentes, lecture `ParameterService` / `/api/parameters/enabled/{clé}`, ajout d'un paramètre).
## Docs & Infra — 2026-11-21 (livraison tontine avec récapitulatif)

### Changed

- **Guide utilisateur —** fiche membre web : bouton **Livrer** et fenêtre **Livrer la commande** (aperçu, réduction, confirmation, reçu de remise). Guide mobile : **Livrer**, **Récapitulatif avant remise**, complément de solde et réduction, bon de remise. Index RAG et guide HTML régénérés.

## Docs & Infra — 2026-11-20 (soldes des commandes tontine)

### Changed

- **Guide utilisateur —** fiche membre web et reçu PDF de commande tontine : solde net cotisé, montant, reste à payer ou reliquat ; après remise, total cotisé, utilisé et restant. Guide mobile : mêmes montants sur le reçu de commande, la fiche membre et le bon de remise. Index RAG et guide HTML régénérés.

### Fixed

- **Index RAG du guide —** `generate_rag_index.py` tronquait à 2 200 caractères une section encore trop longue après le découpage `###` / `####` : la fin des procédures longues (étapes de livraison tontine web et mobile) n'atteignait jamais l'assistant. Ces sections sont maintenant découpées par paragraphes en morceaux « (suite n) » (333 morceaux au lieu de 327). Guide mobile : section « Remettre les articles de fin d'année » scindée en deux sous-parties.
## Docs & Infra — 2026-11-20 (doublons tontine)

### Changed

- **Guide utilisateur —** nouvelle page gestionnaire « Doublons tontine » (règles de contrôle, journal, conduite à tenir). Guide mobile du commercial : messages **Commande complétée**, **Déjà enregistré sur un autre appareil**, **Déjà livré sur un autre appareil**. Index RAG et guide HTML régénérés.

## Docs & Infra — 2026-11-20 (prix unitaires)

### Changed

- **Guide utilisateur (gestionnaire) —** « Prix unitaires sur les documents » présente les trois paramètres : ventes comptant, Espace Client, et le paramètre général pour le reste. Index RAG et guide HTML régénérés.

## Docs & Infra — 2026-11-20

### Changed

- **Guide utilisateur (gestionnaire) —** « Rapports & Configuration » décrit la nouvelle présentation du rapport journalier (cockpit, fiche commercial, versements, journal, visite guidée, dû à la caisse), le retour à l'ancienne présentation avec la correspondance des anciennes tuiles, et le champ « Rattrapage » du versement. Pages Finances (remise), Chef de recouvrement (accès à l'onglet Recouvrement) et Dettes commercial ajustées. Index RAG et guide HTML régénérés.

## Docs & Infra — 2026-11-19

### Fixed

- **CI —** le workflow E2E Web démarre le backend avec le profil `prod`, qui exige depuis le 18/11 le secret OAuth2 du Notification Hub (`client-secret requis`). Le workflow coupe maintenant le hub avec `NOTIFICATION_HUB_ENABLED=false`. Un test (`NotificationHubConfigDefaultsTest`) garde ce réglage. Les stacks test et prod du VPS ne sont pas touchées : le secret y est présent.

## Docs & Infra — 2026-11-18

### Added

- **Cursor —** skill `elykia-document-design` : design system des documents imprimables (reçus, factures, bons, rapports) en mode clair navy `#0a2472`, avec maquette `assets/recu-commande.html`, `DESIGN.md` et captures `assets/screenshots/`.
- **Deploy —** variable `APP_ENV` (test|prod) pour le frontend admin : injectée dans `env.js` au démarrage du conteneur (ruban d’environnement).

### Changed

- **Deploy —** OTP SMS activé par défaut dans les compose Contabo et DigitalOcean, les modèles `.env` et `setup-server.sh`. La prod laisse `NOTIFICATION_HUB_ENVIRONMENT` vide (SMS réel) ; le test le force à `test`. Le secret Keycloak reste hors git. Checklist hub : `backend/docs/NOTIFICATION_HUB_LOCAL.md`.
- **Cursor —** skill `elykia-pdf-style` aligné sur ce design system : chemin Angular/HTML complet, chemin backend iText (tables, `PdfHtmlRenderer`, pagination `n/N`), palette cible `#0a2472` pour les nouveaux documents. Les fragments Thymeleaf historiques ne sont pas migrés d’office.
- **Documents / authenticité —** le code `ELY-XXXX-XXXX` est une information discrète (coin du pied de page), jamais brandie ; skills `elykia-document-design` / `elykia-pdf-style` et règle `receipt-authenticity` mis à jour ; maquette `recu-commande.html` inclut l’exemple.
- **CI mobile / espace client —** `assembleDebug` retente jusqu’à 3 fois avec backoff quand Maven Central répond 429 (Too Many Requests).
- **Guide utilisateur —** mention du ruban / bandeau d’environnement (admin, commercial, chef de recouvrement).

## Docs & Infra — 2026-11-16

### Changed

- **Deploy —** le backend de production ouvre jusqu'à 20 connexions Postgres. La migration des photos au démarrage est coupée dans le compose : elle empêchait l'API d'écouter tant qu'elle n'était pas terminée.

## Docs & Infra — 2026-11-15

### Added

- **Docs —** memory bank Cursor (`memory-bank/`) : brief produit, métier, architecture, stack, contexte actif, avancement et décisions, tenus à jour par la règle `.cursor/rules/memory-bank.mdc`. Un pointeur est ajouté dans `AGENTS.md`.
- **Reçus et factures —** tout document futur doit porter un code d’authenticité vérifiable, sur le modèle du reçu de commande tontine. Règle `.cursor/rules/receipt-authenticity.mdc`.

### Changed

- **Docs —** les heures de production et du métier se citent en GMT (UTC+0, Lomé). La procédure FIFO ne demande plus d’ajouter 4 h pour l’heure Maurice.

## Docs & Infra — 2026-11-09

### Changed

- **Sonar —** les directives de visibilité du prix unitaire, recopiées dans chaque client, sont exclues du calcul de duplication. Les trois applications ne partagent pas de librairie.

### Fixed

- **CI —** la promotion d'un APK (mobile et espace client) cherche le dernier build test réussi sur 60 lancements, au lieu de 30. Le build 2.36.1 était au-delà de l'ancienne fenêtre.

## Docs & Infra — 2026-11-06

### Changed

- **Grafana —** l'alerte de contrainte cite le texte de l'erreur (nom de la contrainte, ou message renvoyé au client lors d'une erreur 500).

## Docs & Infra — 2026-11-05

### Added

- **Grafana —** alerte e-mail lorsqu'une contrainte Postgres (check, clé étrangère ou doublon) apparaît dans les logs du backend de production. La règle active est dans optimize-common-infra ; la copie du dépôt reste alignée.

## Docs & Infra — 2026-11-04

### Fixed

- **CI —** les jobs qui installent Chromium via Playwright (`e2e-web`, mobile, espace client) tournent sur `ubuntu-24.04`. L’image `ubuntu-latest` est passée en 26.04, que Playwright 1.60 ne prend pas en charge.

### Added

- **Docs —** contrôle en lecture seule sur la prod pour une livraison FIFO refusée : requêtes pour identifier l’article, comparer le stock magasin aux lots, et retrouver qui a validé une entrée, un retour ou une régularisation d’inventaire (`docs/diagnostic-fifo-entrees-sans-lot.md`).

## Docs & Infra — 2026-10-24

### Fixed

- **Website —** les cinq photos d'équipe du carrousel « Notre impact quotidien » sont publiées avec le site (`impact-04.png` à `impact-08.png`). Elles s'affichent comme les photos de terrain déjà en place.

## Docs & Infra — 2026-10-23

### Added

- **Website —** le bouton Android de la page d'accueil télécharge l'APK de l'espace client (fichier publié sur MinIO, servi par l'API). Le bouton iOS indique « Coming soon ».
- **Cursor —** règle frontend : les confirmations passent par `AlertService`. `confirm()`, `alert()` et SweetAlert direct sont interdits hors de ce service.

### Changed

- **Website —** le carrousel « Notre impact quotidien » conserve deux photos de terrain, retire la troisième, et enchaîne cinq photos d'équipe. Les pastilles suivent le nombre de photos visibles.

### Fixed

- **Website —** lorsqu'aucune offre d'emploi n'est publiée, ou si les offres ne peuvent pas être chargées, la section Recrutement et ses liens de menu restent masqués.
- **CI E2E —** `JWT_SECRET` du job e2e-web est généré à l’exécution (`openssl rand -base64 48`), sans valeur versionnée. Le signin seed (`ges003`) reçoit une clé Base64 valide et gitleaks ne signale plus de fuite.
- **CI E2E —** le backend de test démarre avec l’amorçage des comptes activé et vérifie la connexion de `ges003` avant Playwright. Les échecs de seed apparaissent avant les tests UI.

## Docs & Infra — 2026-10-22

### Security

- **Deploy —** `JWT_SECRET` est obligatoire dans les compose test, prod et DigitalOcean, et dans les modèles `.env`. Sans cette variable le backend ne démarre pas.
- **CI —** le scan gitleaks parcourt les fichiers suivis à chaque push et pull request. Les logs de déploiement n’affichent plus les identifiants SSH. Les exemples de documentation avec un jeton fictif ne sont pas signalés.
- **Docs —** les guides de démarrage et d’E2E n’indiquent plus de mot de passe. Les secrets locaux restent dans l’environnement ou dans `.cursor/local-secrets.env`.

## Docs & Infra — 2026-10-17

### Changed

- Stack test : Paygate est activé et pointe vers `https://paygate-test-api.optimizesolux.com`. Le callback public est `https://elykia-test.amenouveve-yaveh.com/api/api/v1/paygate/callbacks` (Traefik retire un préfixe `/api`).

## Frontend — [3.6.0] — 2026-11-28

### Added

- **Design system à tokens `--ely-*` (`frontend/src/styles/_tokens.scss`, `color-palette.util.ts`, `CompanyBrandingService`) :** déclaration des tokens sémantiques de niveau 2 (couleurs de marque, surfaces, bordures, statuts métier, polices de la charte chargées à la demande (`assets/fonts/`, servies par Google Fonts en attendant l’auto-hébergement), arrondis, ombres, navigation) avec maintien des alias `--brand-*` / `--navy-*`, validation de contraste WCAG 4,5:1 et support du logo carré (`logoMarkUrl`, repli monogramme `brandInitials`).
- **Kit d'interface standalone `shared/ui` (`frontend/src/app/shared/ui/`) :** 8 composants standalone sans aucune couleur hexadécimale ni police en dur (`ely-page-header`, `ely-kpi-card`, `ely-attention-list`, `ely-segmented`, `ely-pill`, `ely-panel`, `ely-data-table`, `ely-empty-state`), testés avec une palette fictive `#7a1f2b`.
- **Registre unique des modules & coque 3 colonnes (`core/navigation/app-modules.registry.ts`, `NavigationService`, `ModuleRailComponent`, `ModuleMenuComponent`, `MainLayoutComponent`) :** regroupement des 26 entrées historiques en 8 modules métier filtrés par permissions `ROLE_*` (test de couverture 100 % des routes `app.routes.ts`), barre des modules à gauche (92 px), topbar avec fil d'Ariane et recherche globale de fonctionnalités au centre, menu des fonctionnalités à droite (256 px), responsive mobile (< 760 px), pilotée par le paramètre `UI_NAVIGATION_V2` (désactivé par défaut : l'interface actuelle reste en place jusqu'à la recette).
- **Portail d'accueil & tableaux de bord par module (`features/module-home/`, lazy-loaded sur `/modules` et `/modules/:moduleId`) :** portail des modules avec points d'attention agrégés et tableaux de bord dynamiques filtrés par permissions pour chacun des 8 modules.

### Changed

- **Tableaux de bord des modules — accès restreint :** chaque `GET /api/v1/<module>/dashboard` exige une permission du module (`@PreAuthorize`), les indicateurs non autorisés sont retirés côté serveur (`ModuleDashboardAccess`), et un utilisateur limité à une agence ne reçoit plus de chiffres consolidés toutes agences (tableau de bord, points d'attention et compteurs du menu).
- **Tableaux de bord des modules — chiffres réels :** la période (*Aujourd'hui*, *Semaine*, *Mois*) est appliquée côté serveur (`DashboardPeriod`), les compteurs portent sur ce qui reste à traiter (retards, demandes de sortie et retours créés ou validés, transferts non clos, ruptures et positions sous le seuil, dépôts en manque, rapports mensuels à reprendre) au lieu de tout l'historique, montants au format `48 600 000 F`. Pilotage n'est plus statique. Constructeur commun `ModuleDashboardBuilder` pour les 8 modules. Nouveaux compteurs du menu `ventes.retards` et `stock.retours` ; demandes et retours de stock limités à l'agence de l'utilisateur.
- **Entreprise & Charte :** le contrôle de contraste ne bloque l'enregistrement que si la couleur primaire ou les couleurs de navigation changent (serveur et écran) ; un champ de police absent conserve la valeur enregistrée.
- **Tableau de bord d'un module (frontend) :** une seule requête active (`switchMap`), un module inconnu n'appelle plus le serveur.
- **Polices de la charte :** les fichiers `assets/fonts/*.css` chargent réellement Inter, DM Mono, Plus Jakarta Sans, Roboto et Roboto Mono (Google Fonts) au lieu d'une simple déclaration `local()`.
- **Garde-fou design tokens :** analyse aussi les styles et gabarits des fichiers `.ts`, zones strictes étendues à `layout/shell` et `layout/header`, cliquet étendu à `layout/*`, `shared/*` et `core`.
- **Sonar :** maquettes `docs/maquettes/` exclues de l'analyse, registre des modules exclu de la détection de duplication, libellés associés aux champs de logo.
- **`V071` :** incrémente `theme_version` lors de l'alignement sur le marine `#0a2472`, pour que les navigateurs rechargent la charte au lieu de garder l'ancienne palette en cache.
- **Pilotage des commerciaux (`report-cockpit`, `_report-v2.scss`) :** migration vers les tokens `--ely-*` et les composants `ely-page-header` / `ely-empty-state`.
- **Administration › Entreprise & Charte (`company-settings`) :** ajout des sélecteurs de polices (`fontSans`, `fontMono`), du préréglage d'arrondis (`radiusPreset`), du téléversement/suppression du logo carré (48 px), de l'aperçu temps réel étendu et de l'alerte de contraste WCAG 4,5:1 avant enregistrement ; alignement du défaut sur `#0a2472`.

## Frontend — [3.5.1] — 2026-11-27

### Fixed

- **Démarrage de l'application (`WarehouseStockService`) :** dépendance circulaire avec `CommercialStockRequestService` supprimée (port du stock commercial résolu à l'usage via `ObjectProvider`) ; le contexte Spring démarre de nouveau sans `allow-circular-references`, ce qui réactive les tests d'intégration.
- **Réception fournisseur (`StockReceptionService`) :** la première réception d'un article sans position magasin comptait la quantité deux fois (ex. 10 + 5 donnait 20) ; le compteur de l'article est désormais mis à jour uniquement par le stock magasin. Même règle à l'annulation.
- **Test `FieldSearchPostgresIntegrationTest` :** session de tontine créée avec le code et le nom devenus obligatoires (V068).

### Changed

- **TFJ Caisse (`TFJComponent`, `CashDeskService`) —** unification sous le capot de la soumission des collectes journalières vers le nouvel endpoint batch `POST /api/v1/credits/recoveries/batch` avec montant explicite par crédit (fin de la double requête `default-daily-stake` + `special-daily-stake` et correction du bug latent de format payload `creditIds` vs `stakeUnits`), sans aucun changement d'interface utilisateur ; ajout des tests unitaires Vitest (`cash-desk.service.spec.ts`, `tfj.component.spec.ts`).

## Frontend — [3.5.0] — 2026-11-25

### Added

- **Stock magasin multi-agences & Bon de Commande Fournisseur (`@features/article`, `@features/stock`) —** ventilation du stock magasin par agence en 3 colonnes dans la liste des articles (**En stock**, **Réservé** avec badge de manquant réservé, **Disponible**), bouton **« Bon de Commande Fournisseur »** téléchargeant le PDF officiel Navy Elykia (`/api/v2/warehouse-stocks/restock-order/pdf`), et prise en charge du profil global `UserProfile.STOREKEEPER_MANAGER` (`Responsable Magasinier`) dans la navigation et les permissions de livraison/annulation de demandes de sortie.
- **Traçabilité & Liquidation des Lots (`/stock/lot-traceability`) —** composant standalone lazy-loaded `WarehouseLotTraceabilityComponent` affichant pour chaque lot FIFO son agence, sa source (`RECEPTION`, `INTER_AGENCY_TRANSFER`, `COMMERCIAL_RETURN`), les quantités restantes en magasin, transférées inter-agences, dotées aux commerciaux, vendues/livrées aux clients, le statut de liquidation (`En cours` / `100 % Liquidé`) et une modale de détail nominatif par commercial.
- **Transferts Inter-Agences (`/stock/transfers`) —** composant standalone lazy-loaded `WarehouseTransferListComponent` permettant de créer un bon de transfert inter-agences, d'expédier les lots FIFO depuis l'agence source (`IN_TRANSIT`), de réceptionner la marchandise à l'agence de destination (`RECEIVED`) ou d'annuler un transfert.

## Frontend — [3.4.0] — 2026-11-24

### Added

- **Multi-sessions Tontine (`@features/tontine`) —** modale `CreateSessionModalComponent` (« Nouvelle session », réservée aux profils `GESTIONNAIRE`, `ADMIN`, `SUPER_ADMIN`), édition du nom et des dates de toute session via `SessionSettingsModalComponent` (`PUT /api/v1/tontines/sessions/{sessionId}`), sélecteur enrichi `SessionSelectorComponent` affichant nom, plage de dates et état (`Session ouverte`, `Livraisons en cours`, `Session terminée`), filtrage de la liste des membres et rattachement des nouvelles adhésions unitaires/multiples par `sessionId`.

## Frontend — [3.3.0] — 2026-11-24

### Added

- **Portefeuille commercial multi-affectations & Historique (`@features/client`) —** nouvel onglet **« Commerciaux & Historique »** dans `ClientDetailsComponent` (liste des commerciaux par activité `CREDIT`, `TONTINE`, `AGENCY`, `RECOVERY` avec statut **Actif** vs **Inactif — consultation seule sur ses propres opérations**, prise de relais, ajout d'un co-commercial actif, désactivation/réactivation en 1 clic, et timeline d'historique des changements).
- **Opérations de portefeuille en masse (`ClientListComponent`) —** modale **« Relais / Portefeuille en masse »** permettant de cibler directement tout le portefeuille d'un commercial source (1 000+ clients en 1 clic, filtrable par activité et quartier, ou sur sélection) avec aperçu (`bulk-preview`) et 4 modes : **Passer le relais (A → B)**, **Co-commercial actif**, **Désactiver (consultation seule)** et **Réactiver le portefeuille**.

## Frontend — [3.2.0] — 2026-11-24

### Added

- **Stock commercial continu (`@features/stock`) —** méthodes et modèles v2 dans `CommercialStockService` (`/api/v2/commercial-stocks/positions`, `/reports/period`, `/reports/team-overview`, `/movements`, `/transfers`, `/realign-prices`). Nouvel onglet **« Couches FIFO »** dans le panneau latéral d'article (`StockArticlePanelComponent`) affichant le stock continu en main, le coût d'achat FIFO moyen immuable, le détail de chaque couche ouverte, et les actions gestionnaire **« Réaligner prix de vente »** (coût FIFO intact) et **« Transférer vers stock Tontine »**.
- **Paramètres (`@features/parameters`) —** sélecteur dédié pour `CREDIT_SALE_PRICE_SOURCE` (`LAYER_FIFO` | `CATALOG`).
- **Caisse dédiée « Ventes comptant » & Rapport journalier (`@features/report`) —** profil `UserProfile.CASHIER` (`ROLE_CASHIER`), service `DailyReportService` raccordé à `/api/daily-commercial-reports/cash-register-summary` et `/api/v1/cash-sales-register/{open,close}`, et nouvel onglet **« Caisse ventes comptant »** dans `DailyReportComponent` (KPIs encaissements / annulations / net caisse / sessions, ouverture avec fond de caisse, clôture avec billetage et écart, journal des opérations d'agence).

## Frontend — [3.1.0] — 2026-11-22

### Added

- **Administration — Entreprise & Charte graphique (`/administration/entreprise`, `@features/company-settings/`) —** nouvelle gestion dédiée (indépendante d'Agence, réservée à `ROLE_ADMIN`) permettant de configurer l'identité de l'entreprise déployée (raison sociale, nom court, slogan, coordonnées, NIF/RCCM), son logo personnalisé (PNG/JPEG/WEBP/SVG ≤ 2 Mo avec drag-and-drop, double aperçu clair/menu latéral et suppression) et sa palette de 6 couleurs (5 thèmes prédéfinis + sélecteurs hexadécimaux avec aperçu temps réel sur toute l'interface, réinitialisation par défaut et rollback automatique si l'on quitte sans enregistrer).
- **Moteur de charte dynamique & cache 3 niveaux (`@core/services/company-branding.service.ts`, `@core/utils/color-palette.util.ts`) —** hydratation synchrone depuis `localStorage` (`elykia.company-branding.v1`) sans clignotement visuel (anti-FOUC), revalidation HTTP conditionnelle `ETag` / `If-None-Match` (`304 Not Modified`) dans `provideAppInitializer`, synchronisation temps réel multi-onglets (`storage` event), mise à jour dynamique du `<title>` et du favicon, et génération harmonieuse des variables CSS `--brand-*` / `--navy-*` / `--teal-*` / `--ad-*`.

### Changed

- **Thémage dynamique de l'ensemble de l'application —** raccordement des 81 feuilles SCSS de composants (remplacement des `--navy*` / `--kpi-cyan` / `--bg` locaux figés par `var(--brand-*, ...)`), de la barre latérale (`SidebarComponent` : logo dynamique + entrée `Administration > Entreprise & Charte` + couleurs de fond/texte/actif), de l'écran de connexion (`LoginComponent` : logo, raison sociale, slogan et palette dynamiques) et de `AlertDialogComponent`.

## Frontend — [3.0.0] — 2026-11-21

### Changed

- **Angular 21 LTS (`21.2.26`) & Material/CDK (`21.2.14`) —** migration incrémentale d'Angular `18.2` vers `21.2.26` (`@angular/cli` & `@angular/build` `21.2.30`, TypeScript `5.9.3`, `zone.js ~0.16.0`, `rxjs ~7.8.2`), thème `indigo-pink.css` conservé, bootstrap **100 % standalone** (`bootstrapApplication(AppComponent, appConfig)` avec `app.config.ts` et `app.routes.ts`, `provideZoneChangeDetection({ eventCoalescing: true })`, `provideBrowserGlobalErrorListeners()`, `provideHttpClient(withInterceptorsFromDi())`, `provideAppInitializer` et `DOCUMENT` depuis `@angular/core`).
- **Architecture 4 couches (`docs/adr/ADR-001-frontend-angular-21-architecture.md`, Lots 1 à 4 achevés) —** racine `src/app/` réduite à 4 couches strictes (`core/`, `layout/`, `shared/`, `features/`), ajout des path aliases TypeScript (`@core/*`, `@layout/*`, `@shared/*`, `@features/*`, `@env/*`) et suppression complète de l'alias legacy `src/*` (279 fichiers TS + 5 SCSS réécrits, 0 import `src/app/` résiduel), rapatriement des **38 domaines métier** dans `src/app/features/<domaine>/` avec barrel public `index.ts`, regroupement de `core/http/`, `layout/breadcrumb/`, `shared/pipes/`, création du shell standalone `MainLayoutComponent` (`layout/shell/`), et garde CI d'architecture `.github/scripts/check-frontend-architecture.py` câblée dans `ci.yml` (`npm run check:architecture`).
- **Builder `@angular/build:application` (esbuild/Vite) —** remplacement du builder Webpack legacy (`@angular-devkit/build-angular:browser`), suppression de `src/polyfills.ts`, sortie préservée dans `dist/optimize-elykia-ui/` pour Nginx/Docker, `browserTarget` → `buildTarget`, imports par défaut `moment` et suppression de `--legacy-peer-deps` (`npm ci` strict).
- **Dépendances tierces natives Angular 21 —** montée de `@ng-select/ng-select` (`21.8.2`), `ngx-permissions` (`19.0.0`), `ngx-spinner` (`21.1.0`), `ngx-toastr` (`20.0.5`), `ng2-charts` (`10.0.0`, `BaseChartDirective` + `provideCharts(withDefaultRegisterables())`), `ng-apexcharts` (`2.5.0` + `apexcharts` `5.10.3`) et `firebase` (`12.19.0`), et ajout de **`ngx-sonner` (`3.1.0`)**.
- **Notifications & modales centralisées dans `AlertService` —** migration complète de `sweetalert2` vers **`ngx-sonner`** (toasts non bloquants `showSuccess`, `showError`, `showWarning`, `showInfo`, `toast*`, `notifySessionExpired`, `<ngx-sonner-toaster>` dans `AppComponent`) et **`@angular/cdk/dialog`** via le composant standalone **`AlertDialogComponent`** (`showConfirmation`, `showDeleteConfirmation`, `showActionAlert`, `showPrompt`). Suppression des 4 derniers appels directs à `Swal.fire` (`LoginComponent`, `UserDetailsComponent`, `SidebarComponent`, `ParameterListComponent`) et mise à jour des fixtures Playwright E2E.
- **Lazy-loading 100 % des domaines métier —** migration des 7 derniers domaines eager (`locality`, `cash-desk`, `gestion`, `operation`, `deposit`, `out`, `history`) vers `loadChildren` avec URLs normalisées (`/{domaine}/...`), ainsi que `loadComponent` sur `/login`, `/license`, `/chart` et `/configuration/mobile-money*`.
- **Control Flow natif Angular —** migration automatique des templates HTML (`*ngIf`/`*ngFor`/`*ngSwitch` → `@if`/`@for`/`@switch`).
- **Tests unitaires Vitest (`@angular/build:unit-test`) —** remplacement complet de Karma/Jasmine par Vitest `4.1` + `jsdom` (113/113 fichiers, 233/233 tests verts en ~16 s).

### Added

- **`docs/adr/ADR-001-frontend-angular-21-architecture.md` —** ADR formalisant l'architecture 4 couches (`core/`, `layout/`, `shared/`, `features/`), les frontières de dépendances, les path aliases et la feuille de route incrémentale en 4 lots.
- **`MainLayoutComponent` (`layout/shell/`) —** coquille applicative standalone pour toutes les routes authentifiées (avec `data-testid="e2e-app-shell"` préservé).
- **`GoogleAnalyticsService` —** service léger natif `gtag.js` + suivi `NavigationEnd` remplaçant `ngx-google-analytics` (bloqué Angular 14), couvert par tests unitaires.
- **`AlertDialogComponent` (standalone Angular 21 + `@angular/cdk/dialog`) —** modale accessible (`role="alertdialog"`) aux couleurs Navy ELYKIA gérant les confirmations, alertes d'action bloquantes (`showActionAlert`) et invites à saisie validée (`showPrompt`), avec sélecteurs `data-testid="elykia-alert-*"` et tests Vitest.

### Removed

- Suppression de **`AppModule`** et **`AppRoutingModule`** (remplacés par `app.config.ts` et `app.routes.ts`), de **`sweetalert2`** (et de ses styles `.custom-swal-*`/`.swal2-*` ainsi que son entrée `allowedCommonJsDependencies`), des paquets inutilisés (`@angular/fire`, `@angular/pwa`, `ngx-pagination`, `@types/chart.js`), de `ngx-google-analytics`, de `@angular/animations` / `BrowserAnimationsModule` (animation `[@slideDown]` de la recherche avancée crédit remplacée par CSS natif), de `@angular/platform-browser-dynamic` et de la chaîne Karma/Jasmine (`karma.conf.js`, `src/test.ts`).

### Fixed

- `ErrorHandlerService.extractErrorMessage` : priorité donnée à `error.error instanceof ErrorEvent` avant `error.error.message`, corrigeant la classification `CLIENT_ERROR` sur erreurs réseau.
- `RegisterComponent` : ajout du contrôle `confirmPassword` manquant dans le `FormGroup` par rapport au template HTML.

## Frontend — [2.62.0] — 2026-11-21

### Added

- **Tontine — date de livraison prévue →** champ facultatif **Date de livraison prévue** à la préparation d'une commande ; affichée sur la fiche membre (**Livraison prévue le**) et dans la colonne **Prévue le** de **Tontines > Livraison**.
- **Tontine > Livraison →** **Membres à livrer le** (date) + **PDF** : télécharge la liste des membres à livrer ce jour-là, sans ceux déjà livrés, pour le commercial filtré ou pour tous.
## Frontend — [2.61.0] — 2026-11-21

### Added

- **Tontine — Préparer la Livraison →** filtre **Catalogue général / Stock tontine de** (commercial du membre). Le stock liste les articles disponibles avec **Disponible**, **Réservé** et **Libre** (indicatif) et un bouton **Ajouter** ; les offres de l'article sont relues comme depuis le catalogue. Une commande ne sort rien du stock.

## Frontend — [2.59.0] — 2026-11-21

### Changed

- **Tontine — fiche membre →** **Marquer comme Livré** devient **Livrer**. Le bouton ouvre la fenêtre **Livrer la commande** (`TontineDeliverPreviewDialogComponent`) au lieu d'une confirmation directe : articles, solde net cotisé, montant, reste à payer ou reliquat. **Confirmer la livraison** reste grisé tant que le solde ne couvre pas la commande ; **Réduire la commande** ouvre l'édition de la commande. Test e2e « golden path » étape 26 adapté.

## Frontend — [2.58.0] — 2026-11-20

### Changed

- **Tontine — fiche membre →** le bloc **Livraison de Fin d'Année** affiche le **Solde net cotisé**, le **Montant de la commande**, puis le **Reste à payer** (en orange) ou le **Reliquat à restituer**. Après la remise : **Total cotisé (net)**, **Total utilisé**, **Total restant**. Remplace la seule ligne « Solde non utilisé ».
## Frontend — [2.57.0] — 2026-11-20

### Added

- **Tontines → Doublons** (`/tontine/doublons`, menu **Tontines > Doublons**) : journal des secondes commandes ou livraisons saisies pour un même membre, souvent depuis un autre téléphone sur le même compte commercial. Indicateurs, filtres commercial / issue / période, et pour chaque ligne la seconde saisie (type, référence, montant, articles), ce qui était déjà enregistré, le solde disponible et l'issue (**Ajoutée** ou **Refusée**, avec le motif). Accès : administrateur et gestionnaire.
- **Vérifier un reçu →** quand le reçu vient d'une commande ajoutée à une autre, la fenêtre affiche l'explication renvoyée par le serveur sous « Reçu reconnu ».

## Frontend — [2.56.1] — 2026-11-20

### Changed

- **Prix unitaire (tontine) —** la modale d'articles de livraison et la fiche du membre (articles livrés) suivent `RESTRICT_CASH_SALE_UNIT_PRICE_VISIBILITY`, comme les ventes comptant (`*appIfUnitPrice="'CASH'"`).

### Fixed

- **Livraison tontine (modale d'articles) —** le plafond de la commande ne descend plus sous le solde disponible : un membre qui a cotisé plus que l'estimation peut commander jusqu'à son solde disponible.

## Frontend — [2.56.0] — 2026-11-20

### Added

- **Stock commercial — régularisation d'un mois clôturé —** `/stock/my-stock/:commercial/:année/:mois/regularisation` : cycle du mois en cinq étapes, reste à régulariser valorisé au PMP de vente arrondi (montant de la future dette), **Enregistrer un retour en magasin** (retour sur mois antérieur, commercial et mois présélectionnés, retour à la régularisation après validation), **Constituer la dette**, règlement **Espèces / Avoir (surplus) / Abandon** avec contrôle du montant, de l'avoir disponible et du motif, annulation tant qu'aucun règlement n'est enregistré. Règles inchangées côté serveur.
- **Vue équipe —** bandeau **Mois clôturés à régulariser** (`to-settle`), filtré par le commercial choisi.
- **Onglet Tontine de la vue équipe —** stock annuel de l'équipe : flux pris = livré + retourné + restant (quantités et valeurs), une ligne par commercial triée par valeur restante, articles dépliables avec **Mouvements** et **Livraisons**, PDF par commercial, sélecteur d'année.

### Changed

- **Fiche stock —** le bouton **Créer la dette** est remplacé par **Régularisation**, présent sur un mois passé avec un reste ou une dette.
- Visite guidée de la vue équipe (version 2) : étape « Mois à régulariser », mention de l'onglet Tontine.
- **Guide utilisateur —** stock commercial (vue équipe, fiche, panneaux, régularisation), dettes marchandise (commercial et gestionnaire), stock tontine ; versions imprimables et index RAG régénérés.

## Frontend — [2.55.0] — 2026-11-20

### Added

- **Stock commercial — vue équipe —** `/stock/my-stock`, ouvert par le menu : navigation par mois (remplace « Historique »), onglets Crédit / Tontine, flux Marchandise (pris = vendu + retourné + en dette + restant) et Argent (dû − recouvré = reste à recouvrer), une ligne par commercial triée par reste à recouvrer, filtres « Avec stock restant », « Avec dette », « Recouvrement < 50 % ». Un seul appel (`team-overview`). Un commercial arrive directement sur sa fiche.
- **Stock commercial — fiche —** `/stock/my-stock/:commercial/:année/:mois` : les deux flux, les articles « À suivre » par défaut (reste ou dette) avec recherche et « Tous », commercial précédent / suivant, mois précédent / suivant, création et ouverture de la dette marchandise, téléchargement du rapport PDF.
- **Panneau Article —** mouvements, ventes (date, crédit, client, quantité, PMP, montant) et valorisation avec contrôle de concordance. Remplace les fenêtres « Historique des mouvements » et « Détails des ventes » dans la nouvelle présentation.
- **Panneau Ventes liées —** payé et reste par crédit, totaux, recherche, filtres En cours / Soldées, encart de concordance calculé par le serveur.
- Visites guidées de la vue équipe et de la fiche (première ouverture, relançables).

### Changed

- L'ancienne présentation du stock reste disponible sur `/stock/my-stock/classic`, avec un lien dans chaque sens. Le lien « stock source » du détail d'un crédit ouvre la fiche avec le panneau Ventes liées.
- Visite guidée, format FCFA et styles du rapport commerciaux déplacés dans un module partagé (`shared/report-ui`), utilisé par le rapport et le stock.
## Frontend — [2.54.0] — 2026-11-20

### Changed

- **Ventes comptant —** le prix unitaire et le montant de ligne suivent le nouveau paramètre **RESTRICT_CASH_SALE_UNIT_PRICE_VISIBILITY** : saisie de la vente, reçu à l'écran et imprimé, fiche de la vente et achats d'un client. Les ventes à crédit, les livraisons tontine et les autres écrans restent sur **RESTRICT_UNIT_PRICE_VISIBILITY**. Le gestionnaire et les administrateurs voient toujours les prix.
- Les directives `*appIfUnitPrice` et `*appIfNoUnitPrice` acceptent le type de la vente (`*appIfUnitPrice="credit.type"`). Sans valeur, elles suivent le paramètre général.

## Frontend — [2.53.1] — 2026-11-20

### Fixed

- **Visite guidée du rapport commerciaux —** le projecteur et la bulle étaient décalés, parfois hors de l'écran, au point de bloquer la visite. L'animation d'entrée des pages laissait un `transform` sur le conteneur, qui servait alors de repère aux éléments `position: fixed`. La visite est maintenant rattachée à `<body>`, l'animation se termine sans `transform`, et la bulle est placée d'après sa hauteur réelle (sous la zone, sinon au-dessus, sinon en bas de l'écran). Test en navigateur : projecteur exactement sur la cible malgré un parent transformé.
- **Journal —** libellé « Vente annulée » pour le type `CREDIT_SALE_CANCEL`.

## Frontend — [2.53.0] — 2026-11-20

### Added

- **Rapport commerciaux — Versements & rapprochement —** `/report/daily/deposits` : totaux de la période par compte (crédit, tontine rattrapages compris, solde Nx, surplus), un dépôt par ligne avec le détail des rattrapages, filtre « Avec surplus », bouton « Équilibrer » sur les lignes en surplus, annulation (gestionnaire 3 jours, administrateur sans délai) et vue « Remise secrétaire → gérant ».
- **Rapport commerciaux — Journal des opérations —** `/report/daily/journal` : une carte par type d'opération (nombre et montant) qui sert de filtre, liste horodatée paginée, libellés en français, export PDF.
- **Cockpit —** liens vers ces deux écrans ; une alerte de surplus ouvre Versements filtré sur le commercial. Visites guidées pour Versements et Journal.

## Frontend — [2.52.0] — 2026-11-20

### Added

- **Rapport commerciaux — cockpit équipe —** le menu « Rapport Journalier » ouvre un nouvel écran (`/report/daily`) : les 4 chiffres à lire en premier (dû à la caisse, versé, reste à verser, taux de versement, comparés à la période précédente), les points d'attention triés par montant, un tableau avec une ligne par commercial (crédit, tontine, rattrapages, dû, versé, écart, statut), la caisse et l'origine du dû. Le portefeuille crédit annuel de l'équipe se charge seulement quand on fait défiler jusqu'à lui. Un seul appel serveur par changement de filtre.
- **Fiche commercial —** `/report/daily/commercials/:username` : rapprochement de la période en une ligne (crédit + tontine + solde Nx + rattrapages = dû ; dû − versé = reste), activité groupée Crédit / Tontine / Clients, 7 derniers jours, bilans crédit et tontine de l'année (chargés à la demande), navigation ‹ › entre commerciaux, « Nouveau versement » et « Équilibrer le surplus ». Un commercial arrive directement sur sa fiche.
- **Visite guidée —** à la première ouverture du cockpit et de la fiche, un tutoriel pas à pas explique les nouveautés et comment retrouver les anciennes tuiles. Bouton « Visite guidée » pour la relancer. Vue une fois par utilisateur ; jamais lancée seule sous Playwright (`?tour=1` la force).
- **Ancienne présentation —** toujours disponible sur `/report/daily/classic`, avec les mêmes filtres, par le lien « Ancienne présentation ». Un bandeau y propose de revenir à la nouvelle. Le lien « Recouvrement terrain » ouvre directement l'onglet Recouvrement.
- **Nouveau versement —** KPI « Reste rattrapages » et champ « Rattrapage » séparé de la tontine du jour. Le champ est pré-rempli et modifiable ; une saisie manuelle est réservée en premier et conservée quand le billetage change. Le montant est envoyé au serveur (`catchupAmount`) ; un rattrapage trop élevé est bloqué avant l'envoi.
- **Ancienne présentation —** carte « Dû à la caisse » (dû de la période + rattrapages saisis) dans le panneau de chaque commercial, au-dessus du total encaissé.

### Changed

- Les montants du nouveau rapport ont un format unique : « 100 300 F ».
- Les tests E2E de l'ancien écran passent par `/report/daily/classic` ; nouveau `report-cockpit.spec.ts`.

## Frontend — [2.51.0] — 2026-11-19

### Added

- **Rapport journalier —** nouvelle carte **Total encaissé** sur la fiche de chaque commercial, avec le détail **Opérations** (rattachées à la période) et **Rattrapages** (remis pour des jours précédents). La **Synthèse caisse** affiche le même détail sous **Total versé (période)**, avec **Versé après la période** si des cotisations de la période ont été remises à une autre date. Lorsqu'un commercial est sélectionné, la ligne **dont COM… : …** de la synthèse donne sa part du total (opérations et rattrapages). Les montants des cartes **A Verser**, **Versé** et **Reste** ne changent pas.

## Frontend — [2.50.5] — 2026-11-18

### Added

- **Annulation de ventes —** barre de filtres sur l’historique : recherche, commercial et période ciblée (date début / date fin), avec réinitialisation.

### Fixed

- **Annulation de ventes —** champs de la barre de filtres associés à des libellés (`label` / `id`) pour l’accessibilité (quality gate Sonar).

### Changed

- **Guide utilisateur —** pages annulation de ventes et reçu de commande tontine alignées (filtres ; code de vérification discret en bas du reçu).

## Frontend — [2.50.4] — 2026-11-18

### Added

- **Environnement —** ruban oblique rouge (texte blanc) en haut à gauche hors production (`TEST`, `DEV`, …). Aucun ruban en prod. Source : `APP_ENV` runtime (+ fallback hôte / API).

## Frontend — [2.50.3] — 2026-11-17

### Fixed

- **Commande / livraison tontine —** dans la modale de sélection d’articles, le libellé affiche `commercialName` et `name` concaténés (`commercialName  name`). Le `name` seul ne suffisait pas à reconnaître l’article.

## Frontend — [2.50.2] — 2026-11-15

### Added

- **Livraisons tontine —** **Reçu** télécharge le reçu PDF de la commande. **Vérifier un reçu** contrôle le code imprimé : Elykia affiche la commande officielle, ou indique que le document ne provient pas d'Elykia. Après l'enregistrement ou la modification du panier, le téléchargement est proposé. **Télécharger le reçu** est aussi sur la fiche du membre.

### Fixed

- **Fiche membre tontine —** la proposition de téléchargement du reçu gère sa promesse. La note de fiabilité Sonar sur le code nouveau reste au niveau A.

## Frontend — [2.50.1] — 2026-11-15

### Fixed

- **Commerciaux —** les champs de recherche, la date de fin et la photo sont associés à un libellé. Les confirmations de retrait gèrent leur promesse. L'en-tête des pages n'est plus recopié.

## Frontend — [2.50.0] — 2026-11-15

### Added

- **Commerciaux —** menu distinct de la gestion des utilisateurs. **Comptes** montre qui utilise chaque compte et l'historique des périodes. **Personnel** tient l'annuaire (nom obligatoire, pièce et photo facultatives).

## Frontend — [2.49.1] — 2026-11-15

### Fixed

- **Commandes et livraisons tontine —** les confirmations d'acceptation et de validation groupées ne laissent plus de promesse sans gestion. La note de fiabilité Sonar sur le code nouveau repasse au niveau A.

## Frontend — [2.49.0] — 2026-11-15

### Added

- **Commandes —** **Tout accepter** (ou **Tout valider** pour les commandes en ligne) accepte toutes les commandes en attente du filtre en cours, y compris le commercial choisi.
- **Livraisons tontine —** sélection et **Tout valider** pour les commandes en attente. **Faire une demande de stock** et **Demande de stock (en attente)** regroupent les commandes d'un commercial en une seule demande de sortie tontine.

## Frontend — [2.48.1] — 2026-11-14

### Fixed

- **Accueil magasinier —** les listes de rupture lisent le total renvoyé par Spring (`page.totalElements`). Le téléchargement récupère tous les articles de la liste, sans se limiter à la page affichée.

## Frontend — [2.48.0] — 2026-11-14

### Added

- **Livraison tontine —** la préparation affiche le solde disponible et le solde prévisionnel. Le panier peut aller jusqu'au prévisionnel. À la remise, si le solde disponible ne couvre pas la commande, **Réduire la commande** permet de retirer des articles avant de confirmer.

## Frontend — [2.47.1] — 2026-11-14

### Fixed

- **Vente au comptant —** les confirmations d'annulation et de livraison attendent explicitement la réponse de la fenêtre, comme les autres actions de la liste.

## Frontend — [2.47.0] — 2026-11-14

### Changed

- **Vente au comptant —** la vente reste **En attente de livraison** après l'encaissement. Le reçu indique que la marchandise se retire au magasin. **Annuler** retire l'argent de la caisse tant que le magasin n'a pas livré. **Démarrer**, **Mise**, **Modifier** et **Supprimer** ne sont plus proposés sur cette vente.
- **Demandes de sortie —** une vente comptant déjà validée affiche **Vente comptant** et sa référence. **Livrer** confirme la remise. **Annuler** prévient que l'encaissement est retiré de la caisse.

## Frontend — [2.46.1] — 2026-11-14

### Added

- **Demandes de sortie —** sur une demande au statut Validée, le bouton Annuler apparaît dans la liste et en bas de la fenêtre Voir pour les comptes autorisés (crédit et tontine). Une demande déjà livrée ne propose pas cette action.

## Frontend — [2.46.0] — 2026-11-14

### Added

- **Contrôle carnet tontine —** sur un mois encore à zéro, le chef de recouvrement choisit le commercial qui a rempli le carnet et peut saisir la mise de ce mois. Un mois déjà cotisé reste au commercial qui l’a encaissé. L’écran Écarts de carnet prévient lorsque l’acceptation recule l’adhésion ou enregistre une mise de mois. Le contrôle et la vérification du carnet restent possibles après la clôture de la session.

## Frontend — [2.45.3] — 2026-11-14

### Fixed

- **Session expirée —** un jeton refusé ferme la session et ramène à la connexion, avec un seul avis « Session expirée ». La fenêtre « Authentification Requise » ne s'empile plus à chaque appel de la page.

## Frontend — [2.45.2] — 2026-11-14

### Changed

- **Accueil magasinier —** les listes Rupture de stock et Rupture imminente affichent le nom commercial suivi du nom de l'article. Une icône de téléchargement enregistre chaque liste complète.

## Frontend — [2.45.1] — 2026-11-13

### Fixed

- **Vente au pack —** la sélection d'articles compile avec les prix de vente du lot.

## Frontend — [2.45.0] — 2026-11-13

### Added

- **Articles et ventes —** un colis peut avoir un nombre impair d'unités. Le demi-gros se précise alors sur la fiche, et n'est proposé à l'entrée que s'il est renseigné. La fiche porte le prix de vente du gros, du demi-gros et des offres libres. La vente comptant et la livraison tontine permettent de choisir l'offre. Le détail de vente affiche le montant de la ligne.

## Frontend — [2.44.9] — 2026-11-13

### Changed

- **Dépenses —** l'annulation depuis le tableau de bord et depuis la liste suit le même traitement.

## Frontend — [2.44.8] — 2026-11-13

### Fixed

- **Dépenses —** la corbeille et l'annulation de la sélection sont sur le tableau **Dernières dépenses**, ouvert par le menu **Dépenses**.
- **Dépenses —** **Voir tout** ouvre la liste complète. La pagination n'affiche plus tous les numéros de page.

## Frontend — [2.44.7] — 2026-11-13

### Added

- **Tontines —** sur l'historique d'un ancien portefeuille, chaque mois affiche des pastilles numérotées selon la mise en vigueur, à raison de 7 par ligne.

### Fixed

- **Tontines —** le compteur **Dossiers affichés** de l'ancien portefeuille reprend le nombre de dossiers de l'onglet.

## Frontend — [2.44.6] — 2026-11-13

### Fixed

- **Dépenses —** la confirmation d'annulation gère le rejet de la promesse, pour le critère de fiabilité Sonar sur le nouveau code.

## Frontend — [2.44.5] — 2026-11-13

### Added

- **Dépenses —** le tableau de bord ouvre **Liste des dépenses**. Avec le droit d'annulation, la corbeille et les cases permettent de supprimer une ligne ou la sélection, sauf si la dépense est déjà dans une remise.

## Frontend — [2.44.4] — 2026-11-13

### Changed

- **Tontines —** lorsqu'un commercial est choisi, le montant collecté, la part société et les collectes à la livraison additionnent les collectes enregistrées à son nom, y compris pour des membres transférés. Le bouton **Voir l'historique** ouvre ces membres.

## Frontend — [2.44.3] — 2026-11-09

### Changed

- Commandes, ventes, demandes de sortie, tontines, dettes et détail des ventes : le prix unitaire et le montant de chaque ligne suivent le paramètre **RESTRICT_UNIT_PRICE_VISIBILITY**. Le gestionnaire et les administrateurs continuent de les voir. Le montant total du document reste affiché. Le réglage est relu à l’accueil, dans Paramètres, et au plus toutes les 6 heures.

## Frontend — [2.44.2] — 2026-11-09

### Changed

- Écarts de carnet : accepter une tontine annule les mois en trop et enregistre les mois manquants. Le bouton Accepter est aussi disponible sur un écart inverse de tontine.

## Frontend — [2.44.1] — 2026-11-09

### Fixed

- Archives collectes : le build de production compile la liste des commerciaux, et les confirmations d'annulation sont bien rattachées à leur résultat.

## Frontend — [2.44.0] — 2026-11-09

### Added

- Tontines, Archives collectes : l'administrateur annule les collectes d'un seul commercial sur la session de l'année, après un aperçu. Le gestionnaire ouvre le détail (lignes, membres, jours à rapprocher) et exporte le CSV. Le menu Tontines s'ouvre aussi pour l'administrateur.

## Frontend — [2.43.3] — 2026-11-07

### Added

- Commandes : le bouton **Fiche** sur chaque ligne, et **Télécharger la fiche** dans le détail, téléchargent la fiche quel que soit le statut.
- Commandes : **Demande de stock (en attente)** prépare une demande pour toutes les commandes en attente du périmètre, une par commercial lorsque plusieurs commerciaux sont concernés.

## Frontend — [2.43.2] — 2026-11-07

### Fixed

- Rapport journalier : le total versé et le solde de caisse comptent l'argent remis pendant la période, y compris les rattrapages de jours précédents versés ces jours-là. Un rattrapage remis un autre jour n'est pas compté une seconde fois.

## Frontend — [2.43.1] — 2026-11-07

### Fixed

- Commandes : la pagination de la liste est bien reliée au tableau, ce qui permet au build de production de passer.

## Frontend — [2.43.0] — 2026-11-07

### Added

- Commandes : recherche (numéro, nom, code, téléphone) et filtre par commercial, conservés au retour sur la page. L’acceptation se fait aussi sur plusieurs commandes cochées.

### Changed

- Commandes : **Supprimer** suit le droit de suppression, **Annuler** est réservé au commercial auteur ou destinataire, **Refuser** au gestionnaire et à l’administrateur, **Faire une demande de stock** au droit attribué.

## Frontend — [2.42.0] — 2026-11-06

### Added

- Commercial : menu **Ancien portefeuille** (tontine, crédit, agence). Consultation des anciens clients et des opérations enregistrées à son nom, sans bouton de saisie.

## Frontend — [2.41.6] — 2026-11-06

### Changed

- Annulation de ventes : un rattrapage enregistré ce mois-ci peut être annulé même s’il concerne un mois déjà passé. Ses articles reviennent dans le stock de ce mois-là. Une vente du mois en cours revient dans le stock de ce mois, et le rapport de son jour est corrigé.

## Frontend — [2.41.5] — 2026-11-06

### Changed

- Création d'un compte : si le client en a déjà un, le message indique son nom et le numéro du compte existant.

## Frontend — [2.41.4] — 2026-11-06

### Changed

- Guide d'utilisation : sur le mobile, les commandes se prennent depuis **Plus** (**Liste des commandes**, **Nouvelle commande**) ou depuis la carte **Nouvelle Commande** de l'onglet **Distributions**.

## Frontend — [2.41.3] — 2026-11-05

### Changed

- Guide d'utilisation : après la connexion, l'application mobile télécharge seule une version plus récente, puis ouvre l'installation. **Mettre à jour l'application** reste dans l'onglet Plus.

## Frontend — [2.41.2] — 2026-11-05

### Changed

- Guide d'utilisation : le chef de recouvrement consulte les erreurs de synchronisation depuis l'onglet Plus, et l'icône d'avertissement sur une ligne ouvre le détail. **Sauvegarder les données** enregistre une copie du plan, du pack et des opérations encore sur le téléphone.

## Frontend — [2.41.1] — 2026-11-04

### Added

- Rapport journalier, segment **Recouvrement** : l’activité terrain du chef affiche, sur la période choisie, les contrôles carnet crédit et tontine rapportés aux dossiers encore en cours, les clôtures crédit (totales et partielles) et les carnets vérifiés.

## Frontend — [2.41.0] — 2026-11-01

### Added

- Fiche d'un membre de tontine : le bouton **Modifier la date** permet de corriger la date d'adhésion, afin d'enregistrer les cotisations et les rattrapages depuis le vrai jour de début.

### Changed

- Rapport journalier, onglet **Versements** : l'administrateur et le super administrateur peuvent annuler un versement sans limite de trois jours. Le gestionnaire conserve ce délai.
- Fiche d'un membre de tontine : la synthèse des collectes par mois et l'historique des collectes affichent le plus récent en haut.

## Frontend — [2.40.8] — 2026-10-29

### Added

- Tableau de bord des tontines : le badge **Déjà contrôlé** apparaît dans la liste des membres et sur la fiche lorsqu'un contrôle de carnet terrain a déjà été enregistré.

## Mobile — [3.2.1] — 2026-11-27

### Changed

- **Synchronisation des recouvrements (`RecoverySyncService`, `sync.model.ts`) —** remplacement de la double logique `defaultStakes` / `specialStakes` (`/default-daily-stake` + `/special-daily-stake`) par un seul flux batch unifié `POST /api/v1/credits/recoveries/batch` (`syncBatch`, `syncSingle`, `postCreateRecovery`, `syncClosingRecoveries`) envoyant systématiquement le `amount` réel encaissé sur le terrain ; UI et architecture local-first SQLite intégralement préservées ; ajout de `recovery-sync.service.spec.ts`.

## Mobile — [3.2.0] — 2026-11-25

### Added

- **Disponibilité magasin par agence (local-first SQLite v41) —** migration SQLite `v41` ajoutant `warehouseOnHandQuantity`, `warehouseReservedQuantity` et `warehouseAvailableQuantity` sur `articles` ainsi que `agencyId` et `agencyName` sur `users`. `ArticleService.initializeArticles()`, `ArticleRepository.saveAll()` et `DatabaseService.saveArticles()` persistent les quantités magasin de l'agence du commercial tout en préservant strictement `stockQuantity` (initialisé à `0` au seed) pour le stock terrain local du commercial.
- **Affichage `Dispo magasin` Catalogue & Demandes de sortie —** affichage du badge `Dispo magasin : X unités` (et du réservé éventuel) dans l'onglet **Catalogue** (`article-list.page.html`), dans la modale de sélection d'articles (`stock-article-picker-modal.component.html`) et dans le formulaire de demande de sortie (`stock-request-form.component.html`).

## Mobile — [3.1.0] — 2026-11-24

### Added

- **Multi-sessions Tontine (local-first SQLite v40) —** migration SQLite `v40` ajoutant `name`, `code`, `kind` sur `tontine_sessions`, chargement des sessions opérationnelles via `GET /api/v1/tontines/sessions/operational` (repli `/current`), sélecteur de session par `ActionSheet` sur le tableau de bord Tontine, et propagation de `sessionId` lors de la synchronisation des adhésions.

## Mobile — [3.0.1] — 2026-11-24

### Added

- **Stock commercial continu (`CommercialStockService`) —** ajout de `fetchContinuousPositionsFromApi(username, activityType)` sur `/api/v2/commercial-stocks/positions` filtré par `commercialUsername`, tout en conservant l'architecture local-first SQLite (`commercial_stock_items`, `StockSnapshotRepository`) et la synchronisation `/api/commercial-stocks/available/{username}` intactes.

## Mobile — [3.0.0] — 2026-11-22

### Changed

- **Migration Ionic Framework `8` → `9.0.13` (Option 2B — Standalone Build complet) :** suppression intégrale de `IonicModule` (0 import `IonicModule`, 0 import `@ionic/angular/lazy`), adoption de `provideIonicAngular()` dans `AppModule`, déclarations explicites des composants standalone `Ion*` (`@ionic/angular`) dans tous les 73 NgModules et composants standalone concernés, registre centralisé `src/app/core/icons/register-icons.ts` enregistrant via `addIcons(...)` les 122 icônes Ionicons (`8.1.1`) utilisées dans `src/`, et retrait de la copie des SVG Ionicons dans `angular.json`.
- **Migration Angular `20.0` → `21` LTS (`21.2.26`, CLI/Build `21.2.30`) & builder esbuild :** remplacement de `@angular-builders/custom-webpack` (`webpack.config.js`) et des polyfills Node (`buffer`, `crypto-browserify`, `process`, `stream-browserify`, `vm-browserify`) par `@angular/build:application` (`outputPath: { base: "www", browser: "" }`), `platformBrowser().bootstrapModule(...)`, `provideZoneChangeDetection({ eventCoalescing: true })`, `provideHttpClient(withInterceptorsFromDi())`, `provideAppInitializer(...)`, `tsconfig.json` en `moduleResolution: "bundler"`, `.browserslistrc` mis à jour (`Chrome >=111`, `iOS >=16.4`), unification NgRx `21.1.1`, `angularx-qrcode` `21.0.5`, `firebase` `12.19.0`, `@playwright/test` `1.60.0`, et suppression des dépendances mortes (`@ionic-native/file-picker`, `@angular/animations`, `@angular/localize`, `@angular/platform-browser-dynamic`).
- **Migration Capacitor `7.4.2` → `8.6.2` & Android Edge-to-Edge :** alignement de tous les plugins natifs en v8 (`@capacitor-community/sqlite@8.1.1`, `@capacitor/*@8.x`, `@capacitor-firebase/*@8.6.0`, `@capacitor-mlkit/face-detection@8.2.2`, `@capawesome/capacitor-file-picker@8.1.1`, `@bcyesil/capacitor-plugin-printer@0.0.6`), remplacement de `android.adjustMarginsForEdgeToEdge` par le plugin `SystemBars` (`insetsHandling: 'css', style: 'DARK'`) et variables `--ion-safe-area-*` dans `global.scss`, garde défensive `try/catch` sur `StatusBar` pour Android 16 (API 36), et ajout de `|density` à `android:configChanges` dans les deux `AndroidManifest.xml`.
- **Dépendances strictes (`npm ci --ignore-scripts`) & CI/CD Mobile :** suppression de `mobile/.npmrc` (`legacy-peer-deps=true`), épinglage `sql.js@1.11.0` (compatibilité binaire WASM avec `jeep-sqlite@2.8.0`), passage à Node `22` LTS et `npm ci --ignore-scripts` dans `.github/workflows/ci-mobile.yml` et `.github/actions/build-mobile-apk/action.yml`, ajout de l'étape Vitest (`npm run test:ci`) dans `ci-mobile.yml` et unification du script Firebase (`configure-android-firebase.sh`).
- **Migration Karma/Jasmine → Vitest `4.1.12` (`@angular/build:unit-test`) :** suppression de `karma.conf.js` et `src/test.ts`, ajout de `src/test-providers.ts` et migration des **103 fichiers `.spec.ts`** (**565/565 tests verts**).

### Fixed

- **Double déclaration NgModule (`NG6007`) :** `ClientDetailPageModule` importe désormais `LocationUpdateModule` au lieu de redéclarer `LocationUpdateComponent`.
- **Qualité SonarCloud (`AppComponent`) :** déplacement de l'appel asynchrone `initializeApp()` hors du constructeur vers `ngOnInit()` avec gestion explicite d'erreur.

## Mobile — [2.49.1] — 2026-11-22

### Fixed

- **Tontine —** la liste des membres n'affiche plus de « Client Inconnu » pour les membres dont le client a été réassigné à un autre commercial. À la synchronisation des membres, les membres déjà synchronisés que le serveur ne renvoie plus sont retirés de la base locale. Les membres créés localement, non synchronisés, avec une cotisation non synchronisée ou avec une livraison sont conservés. La purge n'a lieu que si toutes les pages de membres ont été reçues sans erreur.

## Mobile — [2.49.0] — 2026-11-21

### Fixed

- **Articles qui s'ajoutaient « tout seuls » à une commande tontine —** l'import des commandes du serveur (`saveTontineDeliveries`) et `TontineDeliveryRepository.saveAll` ajoutaient les articles par identifiant sans effacer ceux déjà présents : après une modification, une fusion de seconde commande ou une création hors ligne, les anciennes lignes restaient et réapparaissaient à l'ouverture (total faux, refus 400 à l'enregistrement). Les articles du serveur remplacent maintenant ceux de la commande ; les tablettes déjà touchées se corrigent au prochain chargement.
- **Remise hors ligne écrasée —** une livraison faite hors ligne et pas encore envoyée n'est plus remplacée par la commande « en attente » renvoyée par le serveur.
- **Plafond non contrôlé en modification —** « Enregistrer la commande » vérifie le plafond (plus grand du solde prévisionnel et du solde net cotisé) avant d'appeler le serveur ; message avec plafond et dépassement, bouton désactivé tant que la commande dépasse.
- **Chargement « Enregistrement… » bloqué sur l'aperçu du reçu —** le chargement est fermé avant d'ouvrir le reçu. Les reçus tontine (commande, bon de remise, cotisation) s'enregistrent en PDF à l'ouverture avec un délai maximal ; si l'impression échoue, le PDF est enregistré, un message donne son emplacement et l'aperçu se ferme.
- **Toasts « Http failure response … 400 OK » —** les erreurs affichent le message du backend (`message` de la réponse) ou un texte en français, jamais le texte technique d'Angular.
- **« Livrée le » sur une commande non livrée,** montants au format anglais (« 12,800 ») dans les reçus et le récapitulatif (locale `fr-FR` pour toute l'application), titre du récapitulatif tronqué sur fond blanc, prix passant à la ligne dans la liste d'articles.
- **Refus du serveur à la création ou à la remise —** plus de proposition d'enregistrer hors ligne une saisie que le serveur refuse (elle serait refusée de nouveau à la synchronisation) ; le message de solde insuffisant du serveur ouvre toujours « Compléter le solde ».

### Added

- **Fenêtres communes d'erreur et de succès** (`FeedbackService`, `ElykFeedbackModalComponent`) au design system, réutilisables dans toute l'application ; utilisées par la fiche membre et la création de commande tontine.
- **Page « Modifier la commande »** (`tontine/order-edit/:memberId`) : la fiche membre reste en lecture seule ; le crayon de la carte **Livraison**, le bouton **Modifier la commande** et le menu ⋮ ouvrent cette page (quantités, ajout d'article, plafond, confirmation avant d'abandonner des changements). Après l'enregistrement, retour à la fiche, qui ouvre le reçu si demandé.
- **Ajouter un article** pendant la modification d'une commande (stock tontine ou catalogue, recherche, plafond restant) et au récapitulatif de livraison (stock tontine du commercial uniquement, quantité bornée par le stock). Une commande modifiée au récapitulatif est enregistrée avant la remise ou avant d'aller compléter le solde.
- **Plafond affiché** sur la fiche membre (commande non livrée) et au récapitulatif « Livrer ».

## Mobile — [2.48.0] — 2026-11-21

### Added

- **Tontine — date de livraison prévue →** champ date facultatif dans la confirmation **Confirmer la commande** ; la date est enregistrée (SQLite v39, colonne `plannedDeliveryDate`), envoyée à la synchronisation, reprise des chargements depuis le serveur, et affichée sur la fiche membre et le reçu de commande (aperçu et ticket).
## Mobile — [2.47.0] — 2026-11-21

### Changed

- **Tontine — création de commande →** le filtre **Mon stock tontine / Catalogue général** est proposé dès la session ouverte (avant : seulement après la clôture) ; ouverture par défaut sur le catalogue en session ouverte, sur le stock après clôture. La livraison directe reste réservée au stock.
- **Tontine — stock tontine →** chaque article indique **Réservé** (quantités des commandes non livrées du commercial, en local) et **Libre** (disponible moins réservé, jamais négatif, en orange à zéro). Indicatif : rien n'est bloqué.

## Mobile — [2.45.0] — 2026-11-21

### Changed

- **Tontine — synchronisation des commandes →** une commande saisie hors ligne prend le statut **Validée** quand le serveur la valide à la création (paramètre `TONTINE_ORDER_AUTO_VALIDATION`) ; avant, elle restait affichée « Commande » jusqu'au prochain chargement des membres (`TontineDeliveryRepository.setStatus`).
## Mobile — [2.44.0] — 2026-11-21

### Changed

- **Tontine — fiche membre →** **Marquer comme livré** devient **Livrer** (bouton et menu ⋮). Le bouton ouvre le **Récapitulatif avant remise** (`TontineDeliverRecapModalComponent`) : articles avec le stock tontine du commercial, solde net cotisé, montant, reste à payer ou reliquat. **Compléter le solde** ouvre la cotisation du montant manquant, puis le récapitulatif se rouvre au retour avec le nouveau solde. Les boutons **−** réduisent la commande (le **+** ne dépasse pas la quantité commandée). **Confirmer la livraison** ne s'active que si le solde couvre la commande et que le stock suffit ; une commande réduite est enregistrée avant la remise.
- **Tontine — après la remise →** le **bon de remise** s'affiche (total cotisé net, total utilisé, total restant), avec impression du ticket.
- **Qualité —** le pas de quantité d'une ligne (pack ou unité) est partagé entre la fiche membre et le récapitulatif (`stepTontineDeliveryItem`). Test e2e « S2 order then mark delivered » adapté.

## Mobile — [2.43.0] — 2026-11-20

### Changed

- **Tontine — reçu de commande (aperçu et ticket) →** sous le montant, le **Solde net cotisé** de la membre puis le **Reste à payer** ou le **Reliquat à restituer** (`computeTontineOrderBalance`). Une commande livrée affiche **Total cotisé (net)**, **Total utilisé**, **Total restant**. Le bloc d'articles partagé accepte un libellé de total (`totalLabel`) : « Montant de la commande » pour la tontine, « Total à payer » inchangé ailleurs.
- **Tontine — fiche membre →** mêmes montants sous le total de la commande, recalculés pendant **Modifier la commande**.
- **Tontine — bon de remise (livraison directe) →** libellés **Total cotisé (net)**, **Total utilisé**, **Total restant**.

### Fixed

- **Tontine — bon de remise →** « Restant » affichait le restant du **solde prévisionnel** ; il affiche maintenant le solde net moins la livraison.

## Mobile — [2.42.0] — 2026-11-20

### Added

- **Tontine — plusieurs téléphones sur le même compte →** quand le serveur ajoute une commande à celle déjà saisie sur un autre téléphone, l'écran affiche **Commande complétée** (référence et nouveau total), puis le reçu de la commande complète. Le téléphone remplace sa commande locale par la commande serveur (`applyMergedOrder`), en ligne comme à la synchronisation.

### Changed

- **Tontine — refus d'un doublon →** un refus serveur `409` (membre déjà livré, solde insuffisant pour les deux commandes, livraison directe alors qu'une commande attend sa remise) affiche **Déjà enregistré sur un autre appareil** ou **Déjà livré sur un autre appareil**, sans proposer l'enregistrement hors ligne, qui aurait reproduit le même refus à la synchronisation. `OnlineWriteError` garde désormais le statut HTTP.
## Mobile — [2.41.7] — 2026-11-20

### Fixed

- **Tontine — fiche membre →** après une remise, l'option **Marquer comme livré** n'est plus proposée dans le menu ⋮ ni sous la commande. Cause : quand une commande encore locale était livrée en ligne, le serveur la créait sous son propre identifiant ; le téléphone enregistrait la ligne livrée sous ce nouvel identifiant mais gardait l'ancienne ligne locale en `PENDING`, et la fiche pouvait retenir cette dernière. La ligne locale est maintenant supprimée (`deleteLocalTwin`), une livraison effectuée l'emporte toujours sur une ligne `PENDING` restée à côté, et un membre au statut `DELIVERED` n'a plus de remise proposée.

## Mobile — [2.41.6] — 2026-11-20

### Fixed

- **Tontine — fiche membre →** l'ouverture de la création de livraison ou de commande depuis le menu **Actions** attend maintenant la fermeture du menu avant de changer d'écran. Avant, l'écran de création (qui contient la fenêtre **Panier**) pouvait rester masqué aux lecteurs d'écran : Ionic ne réaffichait pas la page. Cela bloquait aussi le test e2e smoke « S2 order then mark delivered » (bouton **Valider** introuvable).

## Mobile — [2.41.5] — 2026-11-20

### Changed

- **Qualité (SonarCloud) —** les deux requêtes de vues membre tontine (par session, par année) partagent désormais une seule méthode (`queryMemberViewsPage`) au lieu de deux copies. La requête par année renvoie aussi l'indicateur de commande, comme la requête par session. L'échec de journalisation de `refreshSessionFromServerIfOnline` est explicitement ignoré (`void`).

## Mobile — [2.41.4] — 2026-11-20

### Fixed

- **Tontine — relecture de la session sans effet de bord sur l'écran —** à l'ouverture de la création de livraison et de la cotisation, la relecture serveur de la session bloquait l'initialisation de l'écran, puis remplaçait la session affichée même quand le statut n'avait pas changé (source des articles rechargée, panier vidé). Elle s'exécute maintenant en arrière-plan et ne modifie l'écran que si le statut a réellement changé sur le serveur. Corrige l'échec du test E2E S2 (commande puis livraison) sur la CI.

## Mobile — [2.41.3] — 2026-11-20

### Fixed

- **Tontine — session relue sur le serveur en mode hybride —** la fiche membre, la création de livraison et la cotisation lisaient le statut de session uniquement dans la base locale, mise à jour seulement au chargement initial. Une clôture faite pendant que le téléphone était connecté laissait « Marquer comme livré » grisé et bloquait la remise. Quand le mode hybride est actif et le backend joignable, la session est désormais relue sur `/api/v1/tontines/sessions/current` à l'ouverture de ces écrans et avant chaque enregistrement (remise, commande, cotisation). Hors ligne, la session locale reste la référence. En cas d'échec, la session locale est conservée (`TontineService.refreshSessionFromServerIfOnline`).

## Mobile — [2.41.2] — 2026-11-20

### Fixed

- **Tontine — commandes vides sur tous les membres après la clôture —** la liste `/tontines/members` renvoyait `delivery: { id: null }` pour chaque membre sans commande ; le téléphone l'enregistrait comme une livraison. Tant que la session était ouverte (membres `SESSION_INPROGRESS`) ces lignes restaient ignorées ; à la clôture, tous les membres passent `PENDING` et chaque fiche affichait une « Commande » sans article, avec un « Modifier la commande » sans effet. Les livraisons sans identifiant ne sont plus enregistrées (`hasPersistableTontineDeliveryId`, `saveTontineDeliveries`), celles déjà présentes sont supprimées au démarrage de la tontine et avant chaque synchro des livraisons (`purgePhantomDeliveries`), et `pickMemberTontineDelivery` les ignore.
- **Fiche membre —** badge de l'en-tête : statut de la commande enregistrée, sinon « À livrer » pour un membre en attente de remise. « Modifier la commande » n'apparaît que si la commande a des articles ; sinon un message invite à synchroniser.
- **Tableau de bord tontine —** badge « Commande » / « Validée » seulement si le membre a une commande sur le téléphone (`hasOrder`), sinon « À livrer ».

## Mobile — [2.41.1] — 2026-11-20

### Changed

- **Prix unitaire (tontine) —** écran de livraison/commande, panier, fiche du membre, reçu de commande (écran et ticket) et reçu de livraison suivent `RESTRICT_CASH_SALE_UNIT_PRICE_VISIBILITY` au lieu du paramètre général. `UnitPriceVisibilityService` charge les deux paramètres ; les directives `appIfUnitPrice` / `appIfNoUnitPrice` acceptent `'CASH'`.

## Mobile — [2.41.0] — 2026-11-20

### Added

- **Livraison tontine — Panier —** le bouton **Panier** du pied d'écran ouvre la liste des articles choisis avec leur quantité ; on peut y ajouter, retirer ou supprimer une ligne et voir le total.

### Fixed

- **Livraison tontine — plafond du panier —** le plafond est le plus grand du solde prévisionnel et du solde disponible. Avec 40 000 de solde disponible et 39 000 de prévisionnel, un panier de 39 400 peut être validé.

## Mobile — [2.40.6] — 2026-11-20

### Fixed

- **Commande tontine après clôture —** la commande est de nouveau possible quand la session est clôturée (refusée seulement une fois la session terminée). Sur l'écran de livraison, un sélecteur **Stock tontine (remise)** / **Catalogue (commande)** apparaît après clôture ; la livraison directe reste réservée au stock tontine.

## Mobile — [2.40.5] — 2026-11-18

### Changed

- **Reçu de commande —** aperçu aligné sur le design system documents (bande navy fine, cartes d’infos, total en bandeau). Sur le reçu tontine, le code de vérification est discret en bas à droite (plus de pastille navy proéminente) ; même principe sur le ticket thermique. Lignes d’articles et total extraits dans un composant partagé (`receipt-order-lines`).

## Mobile — [2.40.4] — 2026-11-18

### Added

- **Environnement —** bandeau rouge fixe en haut de l’app hors production, plus visible à la connexion (chip **Environnement TEST/DEV**). Barre de statut Android rouge hors prod. `envName` injecté au build APK selon la cible test|prod.

## Mobile — [2.40.3] — 2026-11-18

### Fixed

- **Complément à la livraison —** plus de plafond au solde prévisionnel : le commercial peut encaisser le montant convenu (y compris un montant élevé). Si la remise échoue faute de solde, l'alerte propose **Compléter le solde** ou **Modifier le panier** (plus seulement hors ligne / corriger).
- **Commande tontine —** sur la fiche membre, **Modifier la commande** reste proposé tant que le dossier n'est pas livré (bouton + menu ⋮). L'édition n'est plus limitée au solde déjà encaissé.

## Mobile — [2.40.2] — 2026-11-18

### Fixed

- **Collecte à la livraison —** **Compléter le solde** reste possible après la clôture de la session (`CLOSED`). Seule une campagne terminée (`ENDED`) bloque ce complément. La cotisation habituelle (**Cotiser** / **Enregistrer une cotisation**) disparaît dès la clôture.

## Mobile — [2.40.1] — 2026-11-17

### Fixed

- **Chef de recouvrement —** **Plus → Erreurs de synchronisation** (et le détail depuis Terrain / Clients / Accueil) ouvre bien la liste. `AuthGuard` n’autorise plus uniquement `/rm/*` : les routes partagées `/sync-errors` restent accessibles au profil RM au lieu de renvoyer vers le plan / l’accueil des retards.

## Mobile — [2.40.0] — 2026-11-16

### Added

- **Contrôle carnet tontine —** sur un mois déjà cotisé (`Système` > 0), le bouton **+** ajoute une ligne carnet pour un autre commercial (mise figée, système 0). Jusqu’à deux ajouts par mois calendaire ; corbeille pour retirer avant enregistrement. Les mois vraiment vides gardent **Collecté par** + **Mise du mois**.

### Fixed

- **Contrôle carnet tontine —** compilation TypeScript : `restoreExtraCarnetFromLine` renvoie `undefined` (plus `null`) pour rester assignable au résultat de `find` lors du préremplissage en modification.

## Mobile — [2.39.4] — 2026-11-16

### Fixed

- **Contrôle carnet tontine —** un mois déjà cotisé par un autre commercial n’apparaît plus comme « Système : 0 » grisé dans les autres blocs. Les mois vraiment vides restent cochables et proposent chacun **Collecté par** et **Mise du mois**. Un mois déjà cotisé garde sa mise en lecture seule, sans réattribution.

## Mobile — [2.39.3] — 2026-11-16

### Fixed

- **Fiche membre tontine —** le menu **⋮** affiche **Commande de tontine** pendant la session ouverte, et **Livraison Fin d'Année** après la clôture, lorsqu'aucune commande n'est en cours. L'entrée ne reste plus masquée par la livraison d'une autre membre. Une commande déjà en cours n'affiche pas cette entrée. Le statut affiché reprend celui de la membre lorsque la livraison synchronisée n'en porte pas.

## Mobile — [2.39.2] — 2026-11-15

### Added

- **Commande tontine —** après l'enregistrement, après une modification du panier, et depuis la fiche du membre, un aperçu permet d'imprimer le reçu sur l'imprimante de ceinture. Le ticket porte un code d'authenticité. Le prix unitaire suit le même réglage que les autres reçus. Le montant total reste affiché.

### Fixed

- **Commande tontine —** le contrôle automatique ferme l'aperçu du reçu au lieu d'attendre l'ancienne alerte « Commande enregistrée ».

## Mobile — [2.39.1] — 2026-11-14

### Fixed

- **Livraison tontine —** sans historique de mise, le solde prévisionnel reprend la mise en cours. Le contrôle de la remise attend l'affichage du solde disponible.

## Mobile — [2.39.0] — 2026-11-14

### Added

- **Livraison tontine —** le bandeau affiche le solde disponible, le solde prévisionnel et le reste au plafond. La commande, session ouverte ou déjà clôturée, peut aller jusqu'à ce prévisionnel. La remise attend que le solde disponible couvre le panier : **Compléter le solde** ou **Modifier la commande**.

## Mobile — [2.38.0] — 2026-11-14

### Added

- **Contrôle carnet tontine —** sur un mois encore à zéro, le chef de recouvrement choisit le commercial et la mise lus sur le carnet. Le total des jours cochés suit cette mise. La liste des commerciaux est reprise dans le pack terrain. Le contrôle reste possible après la clôture de la session.

## Mobile — [2.37.0] — 2026-11-13

### Added

- **Livraison tontine —** au moment de choisir les articles, une offre (unité, gros, demi-gros ou offre libre) peut être sélectionnée. Le bon de remise reprend le montant de la ligne.

## Mobile — [2.36.3] — 2026-11-09

### Added

- Commercial : après l’enregistrement ou la modification d’une commande, et depuis le détail d’une commande, un aperçu permet d’imprimer un ticket sur l’imprimante de ceinture. Le prix unitaire et le montant de chaque ligne suivent le même réglage que les autres reçus. Le montant total reste affiché.

## Mobile — [2.36.2] — 2026-11-09

### Changed

- Commercial : articles, commandes, distributions, livraisons tontine, demandes de stock et reçus imprimés n’affichent le prix unitaire et le montant de ligne que si le paramètre le permet pour le profil connecté. Le montant total du document reste. Hors ligne, la dernière valeur connue s’applique ; sans valeur connue, le prix unitaire reste absent.

## Mobile — [2.36.1] — 2026-11-07

### Fixed

- Chef de recouvrement : au contrôle d’un carnet tontine, la mise affichée et le montant calculé sont ceux en vigueur pour le mois coché. Un mois ancien conserve son ancienne mise lorsque celle-ci a changé. Hors ligne, actualiser le pack après la mise à jour.

## Mobile — [2.36.0] — 2026-11-06

### Added

- Commercial : **Plus > Ancien portefeuille**. Les anciens membres, crédits et ventes comptant sont téléchargés à part et restent consultables hors ligne, sans saisie.

## Mobile — [2.35.5] — 2026-11-06

### Fixed

- Synchronisation d'un compte : lorsqu'un client a déjà un compte à l'agence, le téléphone reprend ce compte (numéro et solde) et affiche un message qui nomme le client, au lieu d'un échec technique.

## Mobile — [2.35.4] — 2026-11-06

### Fixed

- Recouvrement : le reliquat du client est rechargé depuis le serveur après le chargement des clients, à chaque synchronisation, et à l'ouverture d'un recouvrement. Le solde (par exemple 800 FCFA) réapparaît et peut être proposé pour payer, au lieu de rester absent sur le téléphone.

## Mobile — [2.35.3] — 2026-11-06

### Changed

- Les commandes sont toujours disponibles : section **Commandes** de l'onglet Plus, carte **Nouvelle Commande** sur Distributions, et écrans de liste, création et détail. L'interrupteur distant `ordersManagement` ne les masque plus.

## Mobile — [2.35.2] — 2026-11-05

### Changed

- Les files d'attente du chef de recouvrement et la mise à jour depuis l'onglet Plus passent par un code commun, pour rester sous le seuil de duplication.

## Mobile — [2.35.1] — 2026-11-05

### Added

- À la connexion, l'application vérifie si une version plus récente est disponible, la télécharge en arrière-plan, puis ouvre l'installation Android. **Mettre à jour l'application** reste dans l'onglet Plus.

## Mobile — [2.35.0] — 2026-11-05

### Added

- Chef de recouvrement : l'onglet Plus propose **Erreurs de synchronisation**. La liste et le détail ne montrent que les opérations de sa tournée, même si un commercial a utilisé le même téléphone.
- Une icône d'avertissement sur Retards, Terrain et Clients ouvre le détail de l'envoi qui a échoué.
- Le plan du jour, le pack et les opérations encore sur le téléphone entrent dans la sauvegarde et reviennent avec **Restaurer une sauvegarde**.
- L'onglet Plus propose **Sauvegarder les données** pour enregistrer cette copie tout de suite.

## Mobile — [2.34.10] — 2026-10-29

### Added

- Chef de recouvrement : lorsque le paramètre d'agence est activé, un contrôle de carnet tontine marque le membre comme vérifié, en ligne comme hors ligne. Le réglage est repris dans le pack terrain. Désactivé, seul le contrôle est enregistré.

## Backend — [2.18.0] — 2026-11-28

### Added

- **Tokens de design sur `CompanyProfile` (`V071__company_profile_design_tokens.sql`) :** ajout des colonnes `font_sans` (`INTER`, `PLUS_JAKARTA_SANS`, `ROBOTO`), `font_mono` (`DM_MONO`, `ROBOTO_MONO`), `radius_preset` (`SHARP`, `DEFAULT`, `ROUNDED`) et du logo carré (`logo_mark_data`, `logo_mark_content_type`, `logo_mark_filename`) ; migration conditionnelle `#003366` → `#0a2472` uniquement pour les installations non personnalisées ; endpoints `GET /api/public/company/logo-mark`, `POST/DELETE /api/v1/admin/company/logo-mark` et cache Caffeine `company-logo-mark`.
- **Validation WCAG 2.1 (`ColorContrastValidator`) :** refus avec message explicite si le contraste entre `primaryColor` et le blanc ou entre le texte et le fond de navigation est inférieur à `4.5:1`.
- **Agrégateur de navigation & tableaux de bord des 8 modules :** ports SPI `AttentionPointProvider` et `FeatureBadgeProvider` dans `shared.navigation`, agrégateur caché `/api/v1/navigation/attention` et `/api/v1/navigation/badges` dans `bootstrap`, implémentations dans `sale`, `commercialstock`, `tontine`, paramètre `UI_NAVIGATION_V2` (`init-data`), et 8 endpoints `GET /api/v1/<module>/dashboard?period=` dans leurs modules respectifs (`ModularityTests` 20 modules vert).
- **Exports PDF (`PdfBrandProfile`, `CompanyPdfBrandProfileProvider`) :** exposition des champs `fontSans`, `fontMono` et `radiusPreset` dans le snapshot de marque PDF.

## Backend — [2.17.0] — 2026-11-27

### Added

- **Architecture Hexagonale & DDD du recouvrement unifié (`sale.domain`, `sale.api`, `sale.application`) —** introduction du Driving Port `CreditRecoveryUseCase` (`recordRecovery`, `recordRecoveryBatch`, `recordFieldControlRecovery`, `publishFieldControlCash`, `recordInitialSaleRecovery`, `cancelRecovery`, `reverseCollectionsForCancelledCashSale`), des commandes `RecordRecoveryCommand`, `RecordRecoveryBatchCommand`, `BatchRecoveryResult`, `FieldControlRecoveryCommand`, `FieldControlCreditPosting`, des Value Objects domaine `RecoveryPayment` et `RecoverySource`, des méthodes riches d'agrégat `Credit.applyRecovery(...)` / `Credit.reverseRecovery(...)`, et du moteur applicatif unifié `CreditRecoveryApplicationService`.
- **Endpoint REST batch unifié (`CreditController`) —** ajout de `POST /api/v1/credits/recoveries/batch` (`UnifiedRecoveryBatchDto` / `UnifiedRecoveryUnitDto`) avec isolation transactionnelle `REQUIRES_NEW` par unité et idempotence par référence.
- **Tests —** ajout de `CreditRecoveryDomainTest`, `CreditRecoveryApplicationServiceTest` et `CreditControllerRecoveryBatchTest`, vérifiés avec `ModularityTests` (20 modules Spring Modulith).

### Changed

- **Suppression de la bifurcation « mise normale vs mise spéciale » —** calcul déterministe et symétrique de `remainingDaysCount = ceil(totalAmountRemaining / dailyStake)` dans `Credit.applyRecovery` et `Credit.reverseRecovery` ; la colonne `credit_timeline.normal_stake` est conservée en attribut dérivé purement informatif sans rupture SQL/REST.
- **Découplage inter-modules —** `RecoveryManagerService`, `CarnetEcartDecisionService` (`carnet`), `CustomerMobileMoneySubmissionAdminService` (`customer`), `CashSaleService` et `TontineSaleService` (`sale`) consomment désormais le port `sale.api.CreditRecoveryUseCase` ; `CreditTimelineService` devient une façade délégante.
- **Rétrocompatibilité legacy —** `CollectorDailyStakeDto` tolère l'ancien format TFJ `creditIds` sans `stakeUnits`, et le flux legacy sans `amount` plafonne désormais le montant à `min(dailyStake, totalAmountRemaining)`.

### Deprecated

- **Endpoints legacy —** `POST /api/v1/credits/default-daily-stake` et `POST /api/v1/credits/special-daily-stake` marqués `@Deprecated(since = "2.17.0")` (conservés fonctionnels pour les APK déjà déployés).
- **Silo mort `Recovery` —** `Recovery`, `RecoveryRepository` et `RecoveryService` marqués `@Deprecated(since = "2.17.0", forRemoval = true)`.

## Backend — [2.16.0] — 2026-11-25

### Added

- **Refonte DDD du Stock Magasin Multi-Agences, Réservations & Transferts Inter-Agences (`V070__warehouse_stock_multi_agency_and_lot_traceability.sql`) :**
  - **Profil `STOREKEEPER_MANAGER` & permissions —** nouveau profil global `STOREKEEPER_MANAGER` (inclus dans `AgencyProfils.GLOBAL`), permissions `ROLE_STOREKEEPER_MANAGER` et `ROLE_INTER_AGENCY_STOCK_TRANSFER`, et `StorekeeperManagerPermissionsInit`.
  - **Positions, Réservations & Grand-Livre Magasin par Agence (`com.optimize.elykia.inventory`) —** entités `WarehouseStockPosition` (`onHandQuantity`, `reservedQuantity`, `availableQuantity`, `shortageQuantity` par `(agency_id, article_id)`), `WarehouseStockReservation` (Option A : réservation dès la validation avec allocation FIFO automatique au réapprovisionnement) et `WarehouseStockLedgerEntry` (journal immuable append-only).
  - **Transferts Inter-Agences en 2 étapes (`WarehouseStockTransferService`) —** entités `WarehouseStockTransfer`, `WarehouseStockTransferItem`, `WarehouseStockTransferLotSlice` ; expédition FIFO depuis l'agence source (`IN_TRANSIT`) et réception à l'agence de destination (`RECEIVED`) créant les lots enfants (`parent_lot_id`) au coût d'achat FIFO d'origine et allouant automatiquement les réservations en attente.
  - **Unification des demandes et retours de stock commercial (`com.optimize.elykia.commercialstock`) —** entités `CommercialStockRequest`, `CommercialStockRequestItem`, `CommercialStockReturn`, `CommercialStockReturnItem`, port SPI `WarehouseCommercialStockPort` (zéro cycle Modulith `inventory` ↔ `commercialstock`), `CommercialStockRequestService` (réservation Option A à la validation, livraison partielle Scénario B avec génération automatique d'une demande reliquat enfant `VALIDATED` liée par `parent_request_id`, et chaînage `originWarehouseLotId` sur `CommercialStockLayer`).
  - **Traçabilité de bout en bout des lots (`WarehouseLotTraceabilityService`) —** suivi complet Réception / Transfert / Retour → `ArticleStockLot` → `CommercialStockLayer` (`origin_warehouse_lot_id`) → Ventes & Livraisons clients (`LotLifecycleTraceDto`).
  - **Bon de Commande Fournisseur PDF (`SupplierRestockOrderService`) —** calcul des besoins d'approvisionnement par agence ou consolidés (déficit de réservation + écart au point de commande / stock optimal) et export PDF Navy Elykia (`supplier-purchase-order-sheet.html`, pagination `n/N`).
  - **API REST v2 & Rétrocompatibilité v1 —** contrôleurs `WarehouseStockController` (`/api/v2/warehouse-stocks/**`) et `CommercialStockRequestController` (`/api/v2/commercial-stock-requests/**`), enrichissement de `ArticlesController` (`GET /api/v1/articles` expose `agencyId`, `warehouseOnHandQuantity`, `warehouseReservedQuantity`, `warehouseAvailableQuantity`, `warehouseShortageQuantity`), hooks transparents sur `StockReceptionService`, `StockMovementService`, `StockRequestService`, `StockTontineRequestService`, `StockReturnService`, `StockTontineReturnService`, et annotation `@Deprecated(since = "2.16.0", forRemoval = true)` sur les silos legacy.

## Backend — [2.15.0] — 2026-11-24

### Added

- **Multi-sessions de Tontine dans l'année (adaptation DDD de la PR #184, `V068__tontine_multiple_sessions.sql`) —** ajout de `name`, `code` (unique), `kind` (`ANNUAL` | `EXTRA`) sur `tontine_session` ; remplacement de la contrainte unique sur `year` par un index unique partiel `uq_tontine_session_annual_year` (`WHERE kind = 'ANNUAL'`) ; création de sessions supplémentaires `POST /api/v1/tontines/sessions`, mise à jour `PUT /api/v1/tontines/sessions/{sessionId}`, liste opérationnelle `GET /api/v1/tontines/sessions/operational`, filtre `sessionId` sur `GET /api/v1/tontines/members`, adhésion multi-sessions d'un même client et exposition Espace Client `GET /api/customer/tontine/sessions`.
- **Gestion multi-agences Vagues 1 & 2 (adaptation DDD de la PR #113, `V069__multi_agency_management.sql`) —** enrichissement de `agency` (`active`, `deactivated_at`, `deactivated_by`, code unique), table `agency_assignment` (`user_id` = `users.useid`), `uacc.current_agency_id`, ajout et backfill vers l'agence `DEFAULT` de `agency_id` sur les 14 tables opérationnelles historiques ainsi que les 10 nouvelles tables `V063`..`V067` (`commercial_stock_position`, `commercial_stock_ledger_entry`, `commercial_stock_period_snapshot`, `stock_tontine_request`, `stock_tontine_return`, `tontine_stock`, `tontine_stock_movement`, `cash_sales_register_session`, `cash_sales_register_entry`, `client_commercial_assignment`).
- **Sécurité & Cloisonnement Agence (`com.optimize.common.securities.security.agency`) —** claim JWT `agencyId`, `JwtResponse.agencyId`, `UserDetailsImpl.agencyId`, `AgencyContext` (`ThreadLocal`), `AgencyProfils` (incluant `CASHIER` dans `TERRAIN`), et `AgencyScopeFilter` enregistrée dans `WebSecurityConfig` (Profil_Terrain sans agence → HTTP 403).
- **Catalogue IA (`schema-catalog.json`) —** ajout des tables `agency` et `agency_assignment`, des colonnes `name`/`code`/`kind` sur `tontine_session`, et de `agency_id` sur toutes les tables opérationnelles.

## Backend — [2.14.0] — 2026-11-24

### Added

- **Uniformisation de l'identifiant du commercial vers `commercial_username` & dépréciation de `collector` (Plan 1, `.cursor/plans/commercial_username_standardization.plan.md`) :**
  - **Migration Flyway `V066__standardize_commercial_username.sql` —** ajout et backfill de `commercial_username` (et variantes `old_/new_/credit_/tontine_/agency_/recovery_/target_commercial_username`) sur les 23 tables utilisant historiquement `collector`, `commercial` ou `commercial_id`, avec index et triggers PostgreSQL `BEFORE INSERT OR UPDATE` de synchronisation bidirectionnelle.
  - **Entités JPA & API —** exposition de `commercialUsername` synchronisé avec les getters/setters `collector`/`commercial`/`commercialId` marqués `@Deprecated(since = "2.14.0", forRemoval = true)` jusqu'à l'itération N+1.
- **Portefeuille commercial multi-affectations (`ACTIVE` / `INACTIVE`), Relais Tontine/Crédit & Opérations Bulk (Plan 2, `.cursor/plans/commercial_portfolio_management_ddd.plan.md`) :**
  - **Migration Flyway `V067__commercial_portfolio_multi_assignment_and_relay.sql` —** tables `client_commercial_assignment` `(client_id, commercial_username, activity_type, status ACTIVE|INACTIVE, is_primary)`, `client_commercial_assignment_history` et `tontine_member_commercial_assignment` (`INITIATOR`, `RELAY`, `CO_COLLECTOR`) avec reprise automatique de l'existant.
  - **Port Hexagonal & Services (`CommercialPortfolioAccessPort`, `ClientCommercialPortfolioService`, `TontineMemberRelayService`) —** statut `ACTIVE` (`READ_WRITE`) vs `INACTIVE` (`READ_ONLY_OWN_OPERATIONS` : consultation uniquement sur ses propres opérations réalisées, réactivable sans doublon), synchronisation automatique du commercial principal vers `Client`, relais de carnets tontine sans écraser les collectes passées, et moteur Bulk (`HANDOVER_RELAY`, `ADD_CO_COMMERCIAL`, `DEACTIVATE_COMMERCIAL`, `REACTIVATE_COMMERCIAL`) + endpoints REST (`/api/v1/clients/{id}/commercial-assignments*`, `/api/v1/clients/commercial-assignments/bulk-{preview,execute}`, `/api/v1/tontines/members/{id}/{stewardship,relay}`, `/api/v1/tontines/members/bulk-relay`).
  - **Catalogue IA (`schema-catalog.json`) & Guide utilisateur + Index RAG (`user-guide-index.json`, 353 chunks) —** mis à jour.

## Backend — [2.13.0] — 2026-11-24

### Added

- **Stock commercial continu — Phases 3 & 4 (`.cursor/plans/commercial_stock_ddd_refactoring.plan.md`) :**
  - **Double écriture après commit (`LegacyStockShadowSync` + `LegacyStockMovementEvent`) —** `sale.CommercialStockMovementService` et `tontine.TontineStockService` publient chaque entrée, vente crédit, livraison tontine, retour et annulation de vente vers `commercialstock` (`@TransactionalEventListener(AFTER_COMMIT)`, transaction `REQUIRES_NEW` isolée pour ne jamais bloquer le flux métier). Les ventes comptant (`CASH_SALE`) continuent d'alimenter le rapport journalier existant sans polluer le ledger continu.
  - **Dettes marchandise & Réalignement auto des prix —** `DebtService.createMerchandiseDebt` / `cancelDebt` répercutent `DEBT_WRITE_OFF` / `DEBT_REVERSAL` sur le stock continu ; `ArticlePriceChangedListener` réévalue en place le `effectiveSalePrice` des couches ouvertes (`CREDIT` et `TONTINE`) sans modifier `unitPurchaseCost`.
  - **Moteur de reporting périodique (`CommercialStockReportingService` / `CommercialStockReportingFacade`) —** reconstruction exacte `opening + in - sold - returned + transferNet - debt + adjustmentNet == closing` sur toute plage `[startDate, endDate]` par `accounting_date`, vue équipe unifiée, et génération des arrêtés mensuels (`computeMonthlySnapshots`, raccordé à `CommercialMonthlyStockCloseExecutor` avec marquage `restated_at` en cas de régularisation antidatée).
  - **API REST v2 (`CommercialStockController`, `/api/v2/commercial-stocks`) —** `GET /positions`, `GET /movements`, `GET /reports/period`, `GET /reports/team-overview`, `POST /transfers` (`CREDIT ↔ TONTINE`), `POST /realign-prices`.
- **Caisse dédiée « Ventes comptant » & Rôle `CASHIER` — Phase 7 :**
  - **Migration Flyway `V065__cash_sales_register_and_cashier_role.sql` + `CashRegisterPermissionsInit` —** création du profil `CASHIER` (`UserProfilConstant.CASHIER`), des permissions `ROLE_CASH_REGISTER_SALE` (accordée par défaut à `CASHIER`, `SECRETARY`, `GESTIONNAIRE`, `ADMIN`, `SUPER_ADMIN`) et `ROLE_CASH_REGISTER_MANAGE` (accordée par défaut à `CASHIER`, `GESTIONNAIRE`, `ADMIN`, `SUPER_ADMIN`), et des tables `cash_sales_register_session` et `cash_sales_register_entry`.
  - **Domaine & Service (`CashSalesRegisterService` / `CashSalesRegisterPort` / `CashSalesRegisterController`) —** gestion autonome des sessions de caisse (indépendante de `AccountingDay` : ouverture avec fond de caisse, encaissements auto depuis `CashSaleService.createCashSale`, extournes auto depuis `CashSaleService.cancelPendingCashSale`, clôture avec montant compté et calcul d'écart), endpoints `/api/v1/cash-sales-register/{current,open,close,report}` et `/api/daily-commercial-reports/cash-register-summary` pour le rapport journalier.
  - **Catalogue IA (`schema-catalog.json`) & Guide utilisateur + Index RAG (`user-guide-index.json`, 348 chunks) —** documentés et régénérés.

## Backend — [2.12.1] — 2026-11-22

### Added

- **Migration Flyway `V064__backfill_commercial_stock_from_legacy.sql` — Phase 2 du stock commercial continu.** Reprise idempotente (garde `LEGACY_MIGRATION`) des soldes courants : CREDIT depuis `commercial_monthly_stock_item.quantity_remaining > 0` (une couche FIFO par mois, la mise en dette remettant déjà le reste à 0), TONTINE depuis `tontine_stock` / `tontine_stock_layer` (couche unique au solde disponible si les couches sont incohérentes), caches de position recalculés, écriture d'ouverture `STOCK_IN` par position. Tables legacy jamais modifiées (archives). Vérifiée sur PostgreSQL (jeu de données seed, réconciliation `quantité position = Σ couches` à 0 écart, rejeu sans effet).

## Backend — [2.12.0] — 2026-11-22

### Added

- **Nouveau module Spring Modulith `commercialstock` (20e, `CLOSED`, interface `api`) — Phase 1 de la refonte « stock commercial continu » (`.cursor/plans/commercial_stock_ddd_refactoring.plan.md`).** Positions continues `(commercial, article, activité CREDIT|TONTINE)` composées de couches FIFO à **coût d'achat immuable** et prix de vente effectif réalignable, ledger append-only `commercial_stock_ledger_entry` (dates `accounting_date`/`occurred_at`, drapeau antidaté), traçabilité `commercial_stock_layer_consumption` pour restaurations exactes, snapshots `commercial_stock_period_snapshot`. `CommercialStockFacade` : entrée, consommation FIFO (vente/livraison/retour/dette), restauration idempotente (annulation de vente, extourne de dette), transfert interne CREDIT↔TONTINE sans impact magasin, réalignement des prix sans toucher au coût d'achat, garde-fou de solde non négatif pour les régularisations antidatées. Politiques `sealed` `CreditStockPolicy`/`TontineStockPolicy`.
- **Migration Flyway `V063__commercial_stock_continuous_model.sql` —** tables additives (aucune table historique modifiée ; la table legacy `commercial_stock_movement` est conservée, le nouveau ledger s'appelle `commercial_stock_ledger_entry`).
- **Paramètre `CREDIT_SALE_PRICE_SOURCE` (`LAYER_FIFO` par défaut | `CATALOG`) —** source du prix des ventes à crédit sur stock continu.
- **Catalogue IA (`schema-catalog.json`) —** 5 nouvelles tables `commercial_stock_*` et règle métier de conservation par période.

### Notes

- Aucun comportement existant n'est modifié (les modules `sale`/`tontine` seront raccordés en Phase 3).

## Backend — [2.11.3] — 2026-11-22

### Fixed

- **Tontine (`StockTontineReturnService`) —** la validation d'un retour de stock tontine (`validate()` et création directe par magasinier/gestionnaire/admin) réintègre désormais le stock magasin (lot FIFO au coût d'achat, `StockMovement` `RETURN`, `Articles.makeEntry`), comme le retour crédit. Auparavant seul le chemin de réalignement de prix le faisait. Test unitaire ajouté. Phase 0 du plan `.cursor/plans/commercial_stock_ddd_refactoring.plan.md` ; audit de réconciliation des retours passés à prévoir.

## Backend — [2.11.2] — 2026-11-22

### Added

- **Refonte domaine `Sale` — Phase 2 (éclatement de `CreditService` & `CreditRepository`) —** extraction de 5 services applicatifs cohésifs 100 % injectés par constructeur dans `com.optimize.elykia.sale.application` (`CashSaleService`, `CreditSaleService`, `TontineSaleService`, `SaleCollectorService`, `SaleQueryService`) appuyés par `SalePostStartPublisher` et `SaleReferenceGenerator`.
- **Dépôts spécialisés de lecture —** scission de `CreditRepository` (1 108 LOC → 330 LOC) avec extraction de `CreditRecoveryQueryRepository` (recouvrement du jour, retards, échéances, reste chez les clients, indicateurs chef de recouvrement) et `SaleSearchQueryRepository` (recherche multi-critères/Elasticsearch, projections paginées `CreditRespDto`, sorties de stock, anciens clients agence, exports).
- **Tests unitaires —** ajout de 7 suites dédiées (`CashSaleServiceTest`, `CreditSaleServiceTest`, `TontineSaleServiceTest`, `SaleCollectorServiceTest`, `SaleQueryServiceTest`, `SalePostStartPublisherTest`, `CreditServiceFacadeTest`) : **1 260/1 260 tests** verts, `ModularityTests` (19 modules), 6 seuils JaCoCo et boot PostgreSQL 15 (`V000→V062`, `ddl-auto=validate`, `ELYKIA_JPA_BOOTSTRAP_MODE=default`) validés.

### Changed

- **Façade mince `CreditService` —** réduction de 1 405 LOC à **122 LOC** et suppression intégrale des ~15 setters `@Autowired` circulaires ; 100 % des signatures publiques et des endpoints `/api/v1/credits/**` restent rétrocompatibles. `TontineCreditCreationService` consomme désormais `TontineSaleService.createTontineSale(...)` directement, et les services aval (`CreditLateService`, `CreditEcheanceService`, `RemainingAtClientsService`, `CommercialYearlyPortfolioService`, `RecoveryManagerActivityService`, `RecoveryFieldPlanService`, `FormerPortfolioService`, `ReportService`, `PdfService`, `CustomerPortalService`) ciblent les nouveaux dépôts spécialisés.

## Backend — [2.11.1] — 2026-11-22

### Added

- **Refonte domaine `Sale` — Phase 1 (`SaleType` & `SaleLifecyclePolicy`) —** introduction du discriminateur métier typé `com.optimize.elykia.sale.domain.SaleType` (`CREDIT`, `CASH`, `TONTINE`, passerelles explicites vers/depuis `OperationType`) et du polymorphisme exhaustif Java 25 `sealed interface SaleLifecyclePolicy` (`CreditSalePolicy`, `CashSalePolicy`, `TontineSalePolicy`, résolveur `SaleLifecyclePolicies.forType` / `forCredit`).
- **Fabriques explicites sur `Credit` —** ajout de `Credit.newCredit(...)`, `Credit.newCashSale(...)`, `Credit.initializeAsPendingCashSale(...)` et `Credit.newTontineSale(...)`, ainsi que des accesseurs `@JsonIgnore` `getSaleType()`, `isCredit()`, `isCash()`, `isTontine()` et `lifecyclePolicy()` (zéro changement sur la table `credit` ni sur le contrat JSON/REST).
- **Tests unitaires —** ajout de `SaleTypeTest`, `CreditSalePolicyTest`, `CashSalePolicyTest` et `TontineSalePolicyTest` (1 230/1 230 tests verts, `ModularityTests` 19 modules, 6 seuils JaCoCo et boot PostgreSQL 15 `ddl-auto=validate` validés).

### Changed

- **Délégation polymorphique du cycle de vie —** `Credit.checkAdvance()`, `Credit.start()`, `Credit.resolveArticleLineUnitPrice()` et `Credit.checkInProgressStatus()`, ainsi que `CreditService` (`changeDailyStake`, `startCredit`, `marginAndBIAggregationOperation`, `deleteSoft`, `createCashSale`), délèguent désormais aux politiques `SaleLifecyclePolicy` ; `TontineCreditCreationService.buildFromDelivery()` s'appuie sur `Credit.newTontineSale(...)`.

## Backend — [2.11.0] — 2026-11-22

### Added

- **Charte graphique & logo dynamiques sur tous les exports PDF (`shared.pdf` + `company`) —** introduction du snapshot immutable `PdfBrandProfile` et du port SPI `PdfBrandProfileProvider` dans `shared.pdf`, implémenté par `CompanyPdfBrandProfileProvider` (`company`, zéro dépendance circulaire vérifiée par `ModularityTests`, lecture directe depuis le cache Caffeine `CompanyProfileService`).
- **Injection transparente dans `PdfDocumentIdentity` et `PdfHtmlRenderer` —** tous les exports existants héritent automatiquement du nom d'entreprise, de l'adresse, du téléphone, des couleurs (primaire/secondaire/pâle) et du logo (`data:<mime>;base64,...` pour PNG/JPEG/SVG, repli monogramme pour WebP), y compris dans le tampon de pied de page `CLASSIC` et `MODERN` (`n/N`).
- **Templates Thymeleaf dynamiques —** mise à jour de `templates/pdf/fragments.html`, `templates/pdf/report-fragments.html` et `templates/tontine-order-receipt.html` via `<style th:inline="css">` et affichage conditionnel du logo personnalisé ; tests de rendu réel iText ajoutés (`CompanyPdfBrandProfileProviderTest`).

## Backend — [2.10.0] — 2026-11-22

### Added

- **Module Spring Modulith `company` (`com.optimize.elykia.company`, 19e module vérifié par `ModularityTests`) —** nouvelle gestion autonome du profil entreprise et de la charte graphique (indépendante d'`Agency`) :
  - **Migration Flyway `V062__company_profile_branding.sql` :** table singleton `public.company_profile` (`id = 1`) stockant raison sociale, nom court, slogan, coordonnées, 6 couleurs hexadécimales, logo binaire (`BYTEA` + MIME + nom de fichier) et compteur `theme_version` avec amorçage ELYKIA par défaut.
  - **API publique cacheable (`/api/public/company/branding`, `/api/public/company/logo`) :** en-têtes `ETag`, gestion `If-None-Match` → `304 Not Modified`, `Cache-Control: no-cache, must-revalidate` pour la config et `public, max-age=31536000, immutable` pour le logo versionné (`?v={themeVersion}`), en-têtes de sécurité `X-Content-Type-Options: nosniff` et `Content-Security-Policy` sandbox sur les SVG ; exposition CORS de `ETag` et `Cache-Control` dans `WebSecurityConfig`.
  - **API d'administration (`/api/v1/admin/company`, `ROLE_ADMIN`) :** lecture, mise à jour validée, upload logo (contrôle taille ≤ 2 Mo, MIME + magic bytes PNG/JPEG/WEBP, filtrage anti-XSS SVG), suppression logo et réinitialisation de la charte par défaut.
  - **Cache Caffeine (`CacheNames.COMPANY_PROFILE`, `CacheNames.COMPANY_LOGO`) :** enregistré dans `CacheConfig` et invalidé automatiquement à chaque mutation avec incrément de `themeVersion`.
- **Guide utilisateur & index RAG —** nouvelle page `user-guide/docs/admin/company_branding.md`, mise à jour de `user-guide/docs/admin/index.md` et `mkdocs.yml`, et régénération de `backend/src/main/resources/ai/user-guide-index.json` (346 chunks).

## Backend — [2.9.1] — 2026-11-21

### Changed

- **SpringDoc / Swagger désactivé par défaut en `prod` (`application-prod.yml`, `bootstrap.config.SwaggerConfig`) →** `springdoc.api-docs.enabled` (`SPRINGDOC_API_DOCS_ENABLED`, défaut `false`) et `springdoc.swagger-ui.enabled` (`SPRINGDOC_SWAGGER_UI_ENABLED`, défaut `false`), avec `@ConditionalOnProperty(name = "springdoc.api-docs.enabled", havingValue = "true", matchIfMissing = true)` sur `SwaggerConfig`. Réduit la surface exposée en production et évite l'initialisation SpringDoc au démarrage (`uat`, `formation` et `test` restent actifs).

## Backend — [2.9.0] — 2026-11-21

### Changed

- **Optimisation du temps de démarrage backend (`-54 %` vs `2.8.0`, **`20,1 s`** en conteneur Docker prod sur schéma migré contre > 100 s avant la refonte) →**
  - **Bootstrap JPA `LAZY` configurable en production (`bootstrap.config.JpaRepositoriesConfig`, `application-prod.yml`) :** extraction de `@EnableJpaRepositories` hors de `OptimizeElykiaCoreApplication` afin de piloter `BootstrapMode` via `elykia.jpa.repositories.bootstrap-mode` (`ELYKIA_JPA_BOOTSTRAP_MODE`, défaut **`lazy`** en profil `prod`, **`default`** en profil `test`/CI pour conserver la validation complète des 143 dépôts `@Query` à chaque build). Ajout explicite de `hibernate.dialect=org.hibernate.dialect.PostgreSQLDialect` et `hibernate.temp.use_jdbc_metadata_defaults=false` dans `application-prod.yml`.
  - **Suppression des I/O bloquantes dans les `@PostConstruct` (virtual threads Java 25 & sonde paresseuse) :**
    - `MinioStorageServiceImpl` : vérification/création des 6 buckets MinIO déplacée de `@PostConstruct` vers un virtual thread Java 25 (`minio-bucket-init`) lancé sur `ApplicationReadyEvent`.
    - `TesseractCliOcrEngine` : sonde du binaire système `tesseract` rendue paresseuse (exécutée une seule fois au premier appel `isAvailable()`/`extractText()`, `Semaphore` initialisé en `@PostConstruct`).
    - `UserGuideRagService` : indexation vectorielle des 340 chunks du guide (`guideVectorSearch.indexChunks`) exécutée en arrière-plan sur un virtual thread Java 25 (`ai-guide-embedding-init`) afin de ne jamais bloquer le démarrage par 340 appels HTTP d'embeddings (la recherche par mots-clés reste disponible immédiatement).
  - **Docker (`backend/Dockerfile`) — JAR extrait (`jarmode=tools`) + Cache AOT Java 25 Project Leyden :** décompression du fat JAR à la construction (`java -Djarmode=tools -jar /tmp/app.jar extract --destination /app`), pré-entraînement sans base de données du cache AOT `/app/app.aot` (`174 Mo`, Spring + Hibernate + Envers + Tomcat via `-XX:AOTCacheOutput=/app/app.aot -Dspring.context.exit=onRefresh`), et démarrage conteneur avec `-XX:AOTCache=/app/app.aot -jar /app/app.jar` (repli automatique sûr si le cache est invalidé).
- **Benchmark réel PostgreSQL 15 (`prod`, `ddl-auto=validate`) & qualité →**
  - Baseline `2.8.0` (fat JAR, JPA `DEFAULT`, hooks sync) : `53,6 s` froid avec Flyway / `43,7 s` sur schéma déjà migré.
  - `2.9.0` (fat JAR, JPA `LAZY` + hooks async, sans AOT) : `31,4 s` sur schéma déjà migré (`-28,1 %`).
  - `2.9.0` image Docker réelle (`jarmode=tools` + `-XX:AOTCache=/app/app.aot` + JPA `LAZY` + hooks async) : **`25,7 s`** froid avec 46 migrations Flyway (`-52,0 %`) et **`20,1 s`** sur schéma déjà migré (**`-53,9 %`**, `/actuator/health` = `UP`, appel paresseux `/api/parameters/enabled/...` vérifié).
  - 1 198/1 198 tests + 18 modules Spring Modulith + 2 quality gates JaCoCo `0.8.16` verts.

## Backend — [2.8.0] — 2026-11-21

### Changed

- **Migration DDD de `core` — Vague 7 (finale : `customer`, `bi`, `reporting`, `bootstrap` & suppression définitive de `core/`) →** achèvement complet du découpage DDD du backend en **18 modules Spring Modulith `2.2.0`** vérifiés en CI (360 fichiers déplacés via `git mv`, 3 fichiers vides/obsolètes supprimés, zéro référence résiduelle à `com.optimize.elykia.core`, zéro changement d'URL REST, de contrat JSON ou de schéma SQL/Flyway) :
  - **`customer` (`com.optimize.elykia.customer`, `CLOSED` avec `@NamedInterface("api")` exposant `AdhesionCashEvent`) :** Espace Client (portail, auth/OTP, onboarding, paiements Mobile Money & automatiques, paliers de frais, notifications client), Adhésion (`AdhesionService` implémentant `sale.api.AdhesionCreditPort`, `CreditCeilingPolicy`), PayGate (`infrastructure/paygate/`), OCR preuves de paiement (`infrastructure/ocr/`), `CustomerNotificationService` (implémentant `sale.api.OrderCustomerNotificationPort`), `CustomerTontineQueryRepository`, journaux d'activité et purge planifiée (`infrastructure/scheduler/`).
  - **`bi` (`com.optimize.elykia.bi`, `CLOSED`) :** tableaux de bord et analytique BI (ventes, recouvrement, stock, performance commerciale, snapshots quotidiens et portefeuille), `BiAggregationService` (implémentant `sale.api.SaleBiAggregationPort`), `BiCreditQueryRepository` et schedulers BI (`infrastructure/scheduler/`).
  - **`reporting` (`com.optimize.elykia.reporting`, `CLOSED`, `reporting → customer :: api`) :** génération PDF transverse (`PdfService` implémentant `tontine.api.TontineHtmlPdfPort`, adaptateurs SPI `SalePdfExportPortAdapter`, `InventoryControlPdfPortAdapter`, `CashDeskDailyOperationPdfPortAdapter`), rapports mensuels & outbox (`MonthlyReport*`), portefeuille annuel commercial (`CommercialYearlyPortfolioService` implémentant `finance.api.CommercialYearlyPortfolioPort`), export PDF clients (`ClientExportController`/`ClientListPdfService`), vue comptable (`AccountancyReportView`), `DailyReportEventListener`, et Ancien Portefeuille (`FormerPortfolioService`, `FormerPortfolioAccess`, `FormerPortfolioCreditPortAdapter`, `FormerPortfolioTontinePortAdapter`, dépôts lecture seule `FormerPortfolio*QueryRepository`).
  - **`bootstrap` (`com.optimize.elykia.bootstrap`, `CLOSED`) :** configuration transverse Spring (`AsyncConfig`, `CacheConfig`, `SchedulingConfiguration`, `ShedLockConfiguration`, `SwaggerConfig`, `TemplateEngineConfig`, `RequestLoggingFilterConfig`, `NonBlankPropertyCondition` mis à jour dans `logback-spring.xml`, `TransactionRollbackAdvice`), amorçages (`DataInit`, 6 `*PermissionsInit`), `CronManager`, synchronisation mobile (`MobileController`, `MobileTransaction*`, `ReliquatSync*`) et `AdminPhotoMigrationController`.
  - **Suppression de `com.optimize.elykia.core` :** dossiers `src/main/java/com/optimize/elykia/core` et `src/test/java/com/optimize/elykia/core` intégralement supprimés (tests d'intégration multi-modules regroupés sous `com.optimize.elykia.integration`). Nettoyage des références mortes `core/service` dans `backend/pom.xml` (tous les 6 seuils JaCoCo `0.8.16` strictement conservés).
- **Spring Modulith & qualité →** `ModularityTests` vérifie les **18 modules** (`entities`, `securities`, `client`, `shared`, `notification`, `organization`, `inventory`, `finance`, `sale`, `tontine`, `carnet`, `customer`, `bi`, `reporting`, `bootstrap`, `recruitment`, `ai`, `apprelease`), 0 cycle ; 1 198/1 198 tests + quality gates JaCoCo `0.8.16` (`bi.application` `78,6 % / 73,2 %`, `customer.domain` `75,6 % / 53,8 %`, `customer.application` `46,4 % / 32,3 %`, `reporting.application` `49,5 % / 40,9 %`, `bootstrap.application` `100 %`) + démarrage réel PostgreSQL 15 / `ddl-auto=validate` / Flyway `V000→V045` (`53,6 s` froid avec Flyway, `43,7 s` sur schéma déjà migré, `/actuator/health` = `UP`) verts.

## Backend — [2.7.0] — 2026-11-21

### Changed

- **Migration DDD de `core` — Vague 6 (`tontine` & `carnet`) →** extraction complète des domaines Tontine (sessions, adhésions, cotisations, livraisons, conflits multi-tablettes, réinitialisations, stock tontine, tarifs comptant magasin, contrôles terrain carnet tontine, mouvements de compte client tontine) et Carnet / Recouvrement terrain (écarts carnet, recontrôle, plans de tournée `RecoveryFieldDayPlan`, packs terrain RM, rapports PDF chef de recouvrement) hors de `com.optimize.elykia.core` (303 fichiers déplacés via `git mv`, zéro dépendance de `tontine` sur `carnet` ou `core`, zéro dépendance de `carnet` sur `core`, zéro changement d'URL REST, de contrat JSON ou de schéma SQL/Flyway) :
  - **`tontine` (`com.optimize.elykia.tontine`, module `OPEN`, `allowedDependencies = {"entities", "securities", "client", "shared", "notification :: api", "organization", "inventory", "finance", "sale"}`) :**
    - `domain/` : entités JPA Tontine, Stock Tontine, `TontineCollectionResetReportDay`, `ClientAccountMovement` (`@OneToOne TontineDelivery`), enums, règles et calculateurs (`TontineAmountHistoryHelper`, `TontineOrderBalance`, etc.).
    - `api/` : 3 ports SPI découplant `tontine` de `carnet` et `core` (`TontineCarnetRecontrolPort` implémenté directement par `carnet.application.CarnetEcartRecontrolPolicy`, `FormerPortfolioTontinePort` implémenté par `core.service.portfolio.FormerPortfolioTontinePortAdapter`, `TontineHtmlPdfPort` implémenté directement par `core.service.report.PdfService`).
    - `application/` : services applicatifs Tontine, Stock Tontine, `ClientAccountService`, `CashSalePricingService` (implémente directement `sale.api.WarehouseCashSalePricingPort`), `TontineCatchupQueryPortAdapter` (implémente directement `finance.api.TontineCatchupQueryPort`), `TontineCreditCreationService` (`tontine → sale` unidirectionnel) + suites de tests unitaires.
    - `infrastructure/persistence/` : dépôts JPA (requêtes lecture seule Carnet, Espace Client et Ancien Portefeuille extraites dans `carnet.infrastructure.persistence.CarnetTontineQueryRepository`, `core.repository.CustomerTontineQueryRepository` et `core.repository.FormerPortfolioTontineQueryRepository`) ; `web/` : contrôleurs, mappers MapStruct et DTOs.
  - **`carnet` (`com.optimize.elykia.carnet`, module `OPEN` aval, `allowedDependencies = {"entities", "securities", "client", "shared", "notification :: api", "organization", "inventory", "finance", "sale", "tontine"}`) :**
    - `domain/`, `event/`, `infrastructure/persistence/` (`CarnetTontineQueryRepository`, dépôts écarts et plans de tournée), `application/` (`CarnetEcartRecontrolPolicy` implémentant directement `CreditCarnetRecontrolPort` et `TontineCarnetRecontrolPort`, `RecoveryFieldPlanService`, `RecoveryManager*`, `CarnetEcart*`), `web/` et suites de tests.
- **Spring Modulith & qualité →** `ModularityTests` vérifie désormais les **15 modules** (`entities`, `securities`, `client`, `shared`, `notification`, `organization`, `inventory`, `finance`, `sale`, `tontine`, `carnet`, `recruitment`, `ai`, `apprelease`, `core`) ; zéro dépendance externe vers `core` depuis les 14 autres modules ; 1 198/1 198 tests + quality gates JaCoCo `0.8.16` (seuils inchangés, `tontine.domain` `79,7 % LINE`, `tontine.application` `53,8 % LINE`, `carnet.domain` `100 % LINE`, `carnet.application` `50,3 % LINE`) + démarrage réel PostgreSQL 15 / `ddl-auto=validate` / Flyway `V000→V045` (`49,8 s`, `/actuator/health` = `UP`) verts.

## Backend — [2.6.0] — 2026-11-21

### Changed

- **Migration DDD de `core` — Vague 5 (`sale` & enrichissement `shared`) →** extraction complète du cœur Ventes/Crédits, Commandes, Annulations de ventes, Stock commercial mensuel (`CommercialMonthlyStock`, `StockRequest`, `StockReturn`, `CommercialStockMovement`), Dettes commerciales (`DebtDocument`, `DebtLine`, `DebtAllocation`, `DebtSettlement`) et « Reste chez les clients » hors de `com.optimize.elykia.core` (313 fichiers déplacés via `git mv`, zéro dépendance de `sale` sur `core`, zéro changement d'URL REST, de contrat JSON ou de schéma SQL/Flyway) :
  - **`sale` (`com.optimize.elykia.sale`, module `OPEN` pendant le découpage, `allowedDependencies = {"entities", "securities", "client", "shared", "notification :: api", "organization", "inventory", "finance"}`) :**
    - `domain/` : 31 entités JPA (`Credit` découplé de `TontineDelivery`, `CreditArticles`, `CreditCollectorHistory`, `CreditDailyStakeHistory`, `CreditFieldControl`, `CreditPaymentEvent`, `CreditReturnHistory`, `CreditTimeline`, `CreditWithDistribution`, `ClientReliquat`, `Order`, `OrderItem`, `OrderStatusHistory`, `Recovery`, `SaleCancellation*`, `SaleLinePricing`, `CommercialMonthlyStock*`, `CommercialStockMovement`, `StockRequest*`, `StockReturn*`, `DebtDocument`, `DebtLine`, `DebtAllocation`, `DebtSettlement`), 23 enums domaine, et 7 règles/calculateurs métier (`ClientReliquatNetRemaining`, `CommercialMonthlyStockCashSalePricing`, `CreditArticleUnitPricePolicy`, `CreditSearchSqlFilter`, `RattrapageCreditSupport`, `SaleStockSortOrder`, `SaleStockDeliveryPricing`).
    - `api/` : 7 ports SPI découplant `sale` de `core` (`AdhesionCreditPort`, `SaleBiAggregationPort`, `OrderCustomerNotificationPort`, `SalePdfExportPort`, `FormerPortfolioCreditPort`, `CreditCarnetRecontrolPort`, `WarehouseCashSalePricingPort`).
    - `event/` : 7 événements métier (`CreditStartedEvent`, `CreditCollectionEvent`, `CreditCollectionCancelledEvent`, `OrderCreatedEvent`, `StockRequestValidatedEvent`, `StockRequestDeliveredEvent`, `StockReturnedEvent`).
    - `application/` : 42 services, listeners et adaptateurs — **absorbant directement 3 ponts temporaires des Vagues 3–4** (`CreditAccountingPortAdapter`, `FieldControlDebtPortAdapter`, `InventoryDebtPortAdapter`) — + 43 suites de tests unitaires dans `sale` (`domain/`, `application/`, `infrastructure/`, `web/`).
    - `infrastructure/persistence/` : 29 dépôts JPA (requêtes lecture seule BI et Ancien portefeuille extraites dans `core.repository.BiCreditQueryRepository`, `FormerPortfolioCreditQueryRepository`, `FormerPortfolioTimelineQueryRepository`) ; `web/` : 13 contrôleurs, 4 mappers MapStruct et 103 DTOs (`SaleLineQuote` découplé de `TontineDeliveryItem`).
  - **`shared` (enrichi) :** nouveau sous-package `shared.carnet` (`CarnetVerifiable`, `CarnetVerificationSupport`, `BulkCarnetVerificationResultDto`, `CarnetEcartRules`, `CarnetEcartStatus`, `CarnetEcartDomain`, `CarnetEcartDirection`, `CarnetEcartDetectedEvent`, `EcartDecisionView`, `RmFieldListProgress`, `RmFieldListProgressSql`), `shared.domain.MonthlyReportOutboxStatus` et `shared.web.BulkCountResult`.
  - **Orchestration unidirectionnelle `tontine → sale` :** création du crédit issu d'une livraison tontine portée par `core.service.tontine.TontineCreditCreationService` (zéro dépendance `sale → tontine`). Les services transverses ventes+tontine (`RecoveryFieldPlanService`, `RecoveryManager*`, `CashSalePricingService`, `StockExportService`, `StockPriceRealignmentService`) restent côté `core` jusqu'à la Vague 6 (`tontine` + `carnet`).
- **Spring Modulith & qualité →** `ModularityTests` vérifie désormais les **13 modules** (`entities`, `securities`, `client`, `shared`, `notification`, `organization`, `inventory`, `finance`, `sale`, `recruitment`, `ai`, `apprelease`, `core`) ; 1 198/1 198 tests + quality gates JaCoCo `0.8.16` (seuils inchangés, global `LINE 49,00 % / BRANCH 37,05 %`, `sale.domain` à `71,3 % LINE / 53,0 % BRANCH`, `sale.application` à `56,2 % LINE / 39,3 % BRANCH`, `shared.carnet` à `94,5 % LINE / 74,3 % BRANCH`) + démarrage réel PostgreSQL 15 / `ddl-auto=validate` / Flyway `V000→V045` verts.

## Backend — [2.5.0] — 2026-11-21

### Changed

- **Migration DDD de `core` — Vague 4 (`finance`) →** extraction complète du domaine Finances, Dépenses, Caisse, Journée comptable, Versements / Remises / Surplus, Rapports journaliers & mensuels commerciaux/agence hors de `com.optimize.elykia.core` (126 fichiers déplacés via `git mv`, zéro dépendance de `finance` sur `core`, zéro changement d'URL REST, de contrat JSON ou de schéma SQL/Flyway) :
  - **`finance` (`com.optimize.elykia.finance`, module `OPEN` pendant le découpage, `allowedDependencies = {"entities", "securities", "client", "shared", "organization", "inventory"}`) :**
    - `domain/` : 16 entités JPA (`Expense`, `ExpenseType`, `AgencyDailyReport`, `AgencyWeeklyDeposit`, `AgencyWeeklyReport`, `AccountingDay`, `DailyAccountancy`, `DailyAccounting`, `CashDeposit`, `CashPeriodRemittance`, `CashPeriodRemittanceExpense`, `CashSurplusReallocation`, `CashSurplusReallocationLine`, `CommercialReportMonthly`, `DailyCommercialReport`, `DailyOperationLog`), 7 enums domaine (`AccountancyStatus`, `AccountingDayStatus`, `DepositStatus`, `PeriodState`, `RemittanceInitiator`, `RemittanceStatus`, `WeekStatus`), et 4 règles/calculateurs métier (`CashDepositCategoryCalculator`, `CommercialReconciliationCalculator`, `OperationTypeLabels`, `ReportPeriod` + 2 suites de tests).
    - `api/` : 5 ports SPI découplant `finance` de `core` (`CreditAccountingPort`, `TontineCatchupQueryPort`, `FieldControlDebtPort`, `CashDeskDailyOperationPdfPort`, `CommercialYearlyPortfolioPort`) implémentés par de fins adaptateurs côté `core` (`CreditAccountingPortAdapter`, `TontineCatchupQueryPortAdapter`, `FieldControlDebtPortAdapter`, `CashDeskDailyOperationPdfPortAdapter`, `CommercialYearlyPortfolioService`).
    - `application/` : 21 services et adaptateurs applicatifs — incluant le transfert direct de `SupplyExpensePortAdapter` (implémentation d'`inventory.api.SupplyExpensePort`) de `core` vers `finance` — (`ExpenseService`, `ExpenseTypeService`, `AgencyDailyReportService`, `AgencyWeeklyReportService`, `AccountingDayService`, `DailyAccountancyService`, `DailyAccountingService`, `CashDepositService`, `CashDepositCatchupAllocator`, `CashDepositCatchupService`, `CashDeskOperationService`, `CashPeriodRemittanceService`, `CashSurplusReallocationService`, `CommercialCockpitService`, `CommercialReportMonthlyService`, `DailyOperationService`, `DailyReportPdfService`, `DailyReportService`, `DailyReportBackfillService`, `DailyReportReconciliationService`, `SupplyExpensePortAdapter`) + 14 suites de tests.
    - `infrastructure/persistence/` : 15 dépôts JPA ; `web/` : 11 contrôleurs (`DailyReportController` découplé des 3 endpoints portefeuille/tontine déplacés dans `core.controller.report.DailyReportPortfolioController` sous `/api/daily-commercial-reports`, `Expense*`, `Agency*`, `AccountingDay*`, `CashDeposit*`, `CashDeskOperation*`, `CashPeriodRemittance*`, `DailyOperation*`, `DailyReport*`), 5 mappers MapStruct et 31 DTOs.
  - **Éléments délibérément maintenus dans `core` pour les Vagues 5–7 :** `DebtDocument`/`DebtLine`/`DebtService` (liés par `@ManyToOne` à `CommercialMonthlyStock`/`CommercialMonthlyStockItem` → Vague 5 `sale`), et rapports transverses crédits/tontines (`ReportService`, `PdfService`, `MonthlyReportAggregationService`, `RemainingAtClients*`, `CommercialTontineYearlySummaryService`, `CommercialYearlyPortfolioService`, `RecoveryManagerReportPdfService`, `DailyTontineReportReconciler`).
- **Spring Modulith & qualité →** `ModularityTests` vérifie désormais les **12 modules** (`entities`, `securities`, `client`, `shared`, `notification`, `organization`, `inventory`, `finance`, `recruitment`, `ai`, `apprelease`, `core`) ; 1 198/1 198 tests + quality gates JaCoCo `0.8.16` (seuils inchangés, global `LINE 49,03 % / BRANCH 37,05 %`, `finance.application` à `74,5 % LINE / 50,7 % BRANCH`, `finance.domain` à `56,2 % LINE / 32,6 % BRANCH`) + démarrage réel PostgreSQL 15 / `ddl-auto=validate` / Flyway `V000→V045` verts.

## Backend — [2.4.0] — 2026-11-21

### Changed

- **Migration DDD de `core` — Vague 3 (`inventory` & enrichissement `shared`) →** extraction complète du cœur Catalogue, Magasin, Réceptions, Mouvements de stock, Valorisation FIFO, Packaging et Inventaires hors de `com.optimize.elykia.core` (129 fichiers déplacés via `git mv`, zéro changement d'URL REST, de contrat JSON ou de schéma SQL/Flyway) :
  - **`inventory` (`com.optimize.elykia.inventory`, module `OPEN` pendant le découpage, zéro dépendance sur `core`) :**
    - `domain/` : 16 entités JPA (`Articles`, `ArticleType`, `ArticleHistory`, `ArticlePriceHistory`, `ArticleStateHistory`, `ArticleSalePack`, `ArticleStockLot`, `ArticleStockLotConsumption`, `ArticleStockLotSalePack`, `StockReception`, `StockReceptionItem`, `ReceptionSalePack`, `StockMovement` découplé de `Credit` via `relatedCreditId` sur la même colonne `related_credit_id`, `Inventory`, `InventoryItem`, `InventoryReconciliation`), 15 enums domaine, et règles métier (`ArticleCodeGenerator`, `ArticlePackagingRules`, `ArticlePhotoKeys`, `ArticlePhotoView`, `ArticleCatalogSortOrder`, `StockPriceRealignmentParams`).
    - `api/` : 3 ports SPI découplant `inventory` de `core` (`SupplyExpensePort`, `InventoryDebtPort`, `InventoryControlPdfPort`) implémentés par de fins adaptateurs côté `core` (`SupplyExpensePortAdapter`, `InventoryDebtPortAdapter`, `InventoryControlPdfPortAdapter`).
    - `event/` : `ArticlePriceChangedEvent` consommé de manière asynchrone/événementielle par `core` (`StockPriceRealignmentService`).
    - `application/` : 16 services et listeners applicatifs (`ArticlesService` avec `makeStockRelease(Long, Integer, Long)` découplé de `CreditArticles` et suppression des champs morts `ExpenseService`/`ExpenseTypeRepository`, `ArticleTypeService`, `ArticleHistoryService`, `ArticlePhotoService`, `ArticleStockTrajectoryService`, `InventoryService`, `InventoryReconciliationService`, `InventoryWarehouseGuard`, `StockReceptionService`, `StockMovementService`, `ArticlePackagingPricingService`, `FifoStockActivationService`, `FifoStockActivationListener`, `FifoStockValuationService`, `LegacyStockValuationAdapter`, `StockValuationFacade`) + 14 suites de tests.
    - `infrastructure/persistence/` : 14 dépôts JPA ; `web/` : 6 contrôleurs (`ArticlesController` découplé des 2 endpoints vente déplacés vers `ArticleSaleQueryController` sous `/api/v1/articles`, `ArticleTypeController`, `StockReceptionController`, `StockFifoController`, `InventoryController`, `InventoryReconciliationController`), 3 mappers MapStruct et 33 DTOs.
  - **`shared` (enrichi) :** ajout de `BusinessMetricsPublisher` (`shared.monitoring`), `OperationType` (`shared.domain`), `PdfDocumentIdentity` et `UnitPriceVisibility` (`shared.pdf` + test).
- **Spring Modulith & qualité →** `ModularityTests` vérifie désormais les **11 modules** (`entities`, `securities`, `client`, `shared`, `notification`, `organization`, `inventory`, `recruitment`, `ai`, `apprelease`, `core`) ; 1 198/1 198 tests + quality gates JaCoCo `0.8.16` (seuils inchangés, `inventory.application` à 59,3 % LINE / 42,5 % BRANCH) + démarrage réel PostgreSQL 15 / `ddl-auto=validate` / Flyway `V000→V045` verts.

## Backend — [2.3.0] — 2026-11-21

### Changed

- **Migration DDD de `core` — Vague 2 (`notification`, `organization`, `client`, `shared`) →** extraction des modules `notification` et `organization`, rapatriement des extensions `client` et enrichissement de `shared` (87 fichiers déplacés via `git mv`, zéro changement d'URL REST, de contrat JSON ou de schéma SQL/Flyway) :
  - **`notification` (`com.optimize.elykia.notification`, module `CLOSED` avec `@NamedInterface("api")`, zéro dépendance sur `core`) :** `AppNotificationFacade` + 4 commandes immuables (`record` Java 25 : `PaymentDeclarationNotificationCommand`, `CustomerOrderNotificationCommand`, `TontinePaymentDeclarationNotificationCommand`, `TontineCatchupNotificationCommand`), `AppNotificationType`, client OTP `NotificationHubOtpClient` / `NotificationHubProperties` dans `api/` ; entités `AppNotification` & `AppNotificationRead` dans `domain/` ; `AppNotificationService` dans `application/` ; dépôts JPA & `NotificationHubConfig`/`NotificationHubTokenProvider` dans `infrastructure/` ; `AppNotificationController` & DTOs dans `web/`. Tous les appelants `core` passent désormais exclusivement par `notification :: api`.
  - **`organization` (`com.optimize.elykia.organization`, module `OPEN` pendant le découpage, zéro dépendance sur `core`) :** entités `Agency`, `Locality`, `Promoter`, `CommercialAccountAssignment` + `AssignmentPeriod`, `CommercialStaffPhotoKeys`, `LocalityNames` dans `domain/` ; 8 services applicatifs (`AgencyService`, `LocalityService`, `PromoterService`, `CommercialStaffService`, `CommercialAccountAssignmentService`, `CommercialDataSummaryService`, `CommercialStaffPhotoService`, `UserManagement`) dans `application/` ; 4 dépôts JPA dans `infrastructure/persistence/` ; 5 contrôleurs, 3 mappers MapStruct et 11 DTOs dans `web/`.
  - **`client` (`com.optimize.elykia.client`, enrichi) :** rapatriement de `BusinessCreditAuthorization*`, `ClientCollectorAssignment*`, `ClientCollectorHistory*`, `ClientPhotoUrl*`, de l'événement `InProgressCreditsTransferEvent` (`client.event`) et des helpers média MinIO (`ArticlePhotoBytes`, `ArticlePhotoCompressor`, `ArticlePhotoUrlService` dans `client.storage`).
  - **`shared` (`com.optimize.elykia.shared`, enrichi) :** ajout de `CollectorAudienceSecurity` (`shared.security`, règles RBAC/audience extraites de `AppNotificationService`), `CacheNames` (`shared.cache`) et `ElasticSearchWrapper` (`shared.web`).
- **Spring Modulith & qualité →** `ModularityTests` vérifie désormais les **10 modules** (`entities`, `securities`, `client`, `shared`, `notification`, `organization`, `recruitment`, `ai`, `apprelease`, `core`) dont la frontière stricte `core → notification :: api` ; 1 198/1 198 tests + quality gates JaCoCo `0.8.16` (seuils inchangés) + démarrage réel PostgreSQL 15 / Flyway `V000→V045` verts.

## Backend — [2.2.0] — 2026-11-21

### Changed

- **Migration DDD de `core` — Vague 0 (`shared`) & Vague 1 (`ai`, `apprelease`) →** extraction des 3 premiers modules DDD hors de `com.optimize.elykia.core` (78 fichiers déplacés via `git mv`, zéro changement d'URL REST, de contrat JSON ou de schéma SQL/Flyway) :
  - **`shared` (`com.optimize.elykia.shared`, module `OPEN`) :** socle partagé transverse (`security/` : `UserProfilConstant`, `UserPermissionConstant`, `ActingUserSecuritySupport` ; `util/` : `PhoneNormalizer`, `DateUtils`, `MonthEndCalculator`, `MoneyUtil`, `PageableCacheKeyHelper` ; `pdf/` : `PdfHtmlRenderer`, `PdfHeader`).
  - **`ai` (`com.optimize.elykia.ai`, module `CLOSED`, zéro dépendance sur `core`) :** 52 classes + 6 suites de tests restructurées en couches DDD pragmatiques (`domain/`, `application/`, `infrastructure/{persistence,llm,config}/`, `web/dto/`) ; mise à jour de `AiProviderEnvironmentPostProcessor` dans `META-INF/spring.factories`.
  - **`apprelease` (`com.optimize.elykia.apprelease`, module `CLOSED`, zéro dépendance sur `core`) :** regroupement de `MobileAppRelease*` et `CustomerAppRelease*` (`application/`, `web/dto/`, 2 suites de tests).
- **Spring Modulith & qualité →** élargissement de `@ConfigurationPropertiesScan` à `com.optimize.elykia`, mise à jour de `ModularityTests` pour vérifier les **8 modules** (`entities`, `securities`, `client`, `shared`, `recruitment`, `ai`, `apprelease`, `core`), et extension de la quality gate JaCoCo `check-jacoco-service-quality-gate` à `com/optimize/elykia/*/application/**` (tous les seuils strictement conservés).

## Backend — [2.1.0] — 2026-11-21

### Changed

- **Consolidation Monolithe Modulaire (Spring Modulith `2.2.0`) →** rapatriement complet des 3 projets `backend-lib/` (`common-entities`, `common-securities`, `elykia-client`) dans `backend/` (`optimize-elykia-core`), produisant désormais **un seul projet Maven et un seul fat JAR exécutable** autonome.
- **Frontières de modules vérifiées en CI →** ajout de `spring-modulith-bom:2.2.0` (`spring-modulith-starter-core`, `spring-modulith-starter-test`), remontée de `OptimizeElykiaCoreApplication` dans `com.optimize.elykia` avec `@Modulithic(systemName = "ELYKIA Backend", additionalPackages = "com.optimize.common")` et `@ConfigurationPropertiesScan` consolidé ; déclaration des 5 modules par `package-info.java` (`entities`, `securities`, `client`, `recruitment`, `core`) et ajout de `ModularityTests` (`ApplicationModules.verify()` + génération des diagrammes PlantUML C4).
- **Consolidation Spring & dépendances →** extraction des beans i18n/validation de l'ancien `CommonEntitiesApplication` dans `CommonEntitiesI18nConfig` (`i18n/default/messages.properties` déplacé dans `backend/src/main/resources/`), suppression des 3 `@SpringBootApplication` redondantes, intégration explicite des dépendances (`spring-data-envers`, `spring-boot-starter-security`, `spring-boot-starter-validation`, `commons-lang3`, `jjwt:0.13.0`, `minio:9.0.4`, `okhttp-jvm:5.5.1`, `thumbnailator:0.4.21`, `spring-security-test`) et suppression de `<distributionManagement>` Maven.
- **Tests & qualité →** intégration des 13 suites unitaires de `backend-lib` dans la suite principale `mvn verify` et dans le périmètre de la quality gate JaCoCo `0.8.16` (seuils strictement préservés).

## Backend — [2.0.0] — 2026-11-21

### Changed

- **Plateforme Java 25 & Spring Boot 4.2.0 →** migration de `optimize-elykia-core` vers **Java 25 (LTS)** (`<release>25</release>`, bytecode v69), **Spring Boot 4.2.0** (Spring Framework 7.1, Spring Security 7.2, Hibernate 7.4, Jackson 3.1.8, Logback 1.6.6, JUnit 6.1.3) et consommation des bibliothèques `backend-lib` **`4.0.0`** (`optimize-elykia-client`, `common-security-service`). Passage aux starters modulaires Boot 4 (`spring-boot-starter-webmvc`, `spring-boot-starter-restclient`, `spring-boot-starter-webmvc-test`, `spring-boot-starter-flyway` avec Flyway `12.11.0`), Testcontainers `2.0.5` (BOM), `jacoco-maven-plugin` `0.8.16` (tous les seuils de couverture conservés à l'identique), `springdoc-openapi-starter-webmvc-ui` `3.2.1`, `spring-boot-admin-starter-client` `4.1.5`, `shedlock` `7.11.0`, `mapstruct` `1.6.3`, `jsqlparser` `5.4`, `logstash-logback-encoder` `9.0` et `loki-logback-appender` `2.1.0`.
- **Spring AI 2.1.0 (`google-genai`) →** remplacement du starter supprimé `spring-ai-starter-model-vertex-ai-gemini` par **`spring-ai-starter-model-google-genai`** (`GoogleGenAiChatModel`, `spring.ai.model.chat=google-genai`, `spring.ai.google.genai.*` compatible Vertex AI Contabo et clé API Gemini). Adaptation de `ResilientChatModel` sur `com.google.genai.errors.ApiException` et `getOptions()`, et de `AiProviderEnvironmentPostProcessor` sur `org.springframework.boot.EnvironmentPostProcessor` (`META-INF/spring.factories`).
- **Jackson 3 & Boot 4 →** migration vers `tools.jackson.databind.*`, `JsonMapper`, `JacksonException`, `asString()` et `JacksonJsonHttpMessageConverter` dans l'ensemble du backend et des tests ; déplacement de `@EntityScan` vers `org.springframework.boot.persistence.autoconfigure.EntityScan` ; adaptation MinIO `9.0.4` (`io.minio.Http.Method`) dans `ArticlePhotoUrlService` et `ClientPhotoUrlService` ; adaptation JSqlParser `5.4` (`TablesNamesFinder.getTables`) dans `SqlValidator` ; suppression des `hibernate.dialect` redondants ; migration des tests vers `@MockitoBean`, `org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc` et `ContentCachingRequestWrapper(request, limit)`.
- **PDF & Excel →** montée vers `com.itextpdf:itext-core:9.8.1`, `html2pdf:6.3.4`, `pdfbox:3.0.8` et `poi:5.5.1` (conservation de `flying-saucer-pdf:9.1.22` + `itextpdf:5.5.13.4` pour les générateurs historiques).
- **Logback 1.6 sans Janino →** suppression de `org.codehaus.janino:janino`, ajout de `NonBlankPropertyCondition` (`PropertyConditionBase`, avec test `NonBlankPropertyConditionTest`), placement natif `<condition>` avant `<if>` et passage à `SizeAndTimeBasedRollingPolicy` dans `logback-spring.xml`.

## Backend — [1.63.0] — 2026-11-21

### Added

- **Tontine — date de livraison planifiée →** colonne `tontine_delivery.planned_delivery_date` (migration `V045`, index partiel) ; champ facultatif `plannedDeliveryDate` à la création (`CreateDeliveryDto`), exposé par `TontineDeliveryDto`, `TontineDeliveryListDto` et `TontineDeliveryRespDto` (chargements mobiles). Une commande complétée par une seconde saisie prend la date de celle-ci si la première n'en avait pas. Le reçu PDF affiche « Livraison prévue le ».
- **PDF des membres à livrer →** `GET /api/v1/tontines/deliveries/planned/pdf?date=AAAA-MM-JJ&commercial=` (`TontinePlannedDeliveriesPdfService`, gabarit `tontine-planned-deliveries.html` au design system des rapports) : commandes en attente ou validées prévues ce jour-là, sans les membres déjà livrés, triées par commercial, quartier et nom, avec articles, montant, solde net, reste à payer et case « Remis ». Un commercial ne reçoit que ses commandes.
## Backend — [1.62.0] — 2026-11-21

### Added

- **Tontine — réservation indicative du stock →** `GET /api/v1/tontines/deliveries/reservations?commercial=` (`TontineStockReservationService`) : quantité commandée et nombre de commandes par article, pour les commandes en attente ou validées du commercial dans les sessions non terminées. Un commercial ne lit que les siennes. Rien n'est réservé ni sorti du stock. Requête vérifiée sur PostgreSQL (`TontineContributionDeliveryIntegrationTest`).

## Backend — [1.60.0] — 2026-11-21

### Added

- **Tontine — validation automatique des commandes →** paramètre applicatif `TONTINE_ORDER_AUTO_VALIDATION` (`app.security.parameter.init-data[14]`, défaut `false`). Activé, toute commande tontine créée (web ou mobile) ou complétée par une seconde saisie passe directement en **VALIDATED** au lieu de **PENDING**. La saisie par un gestionnaire ou un administrateur reste validée dans tous les cas (`TontineDeliveryService.validatesOnCreation`).

## Backend — [1.59.0] — 2026-11-20

### Added

- **Tontine — soldes de commande →** `TontineOrderBalance` calcule le solde net cotisé, le reste à payer (commande au-dessus du solde) et le reliquat à restituer (commande en dessous). Une commande livrée garde les montants de la remise (commande + reliquat versé). `TontineDeliveryDto` expose `netContribution`, `amountDue`, `refundableBalance`.
- **Reçu PDF de commande tontine →** le bloc des totaux affiche ces soldes (« Solde net cotisé », « Montant de la commande », « Reste à payer » ou « Reliquat à restituer » ; après remise « Total cotisé (net) », « Total utilisé », « Total restant ») au lieu d'un « Total à payer » égal au montant. Test de rendu réel `TontineOrderReceiptRenderingTest`.
## Backend — [1.58.0] — 2026-11-20

### Fixed

- **Tontine — double remise →** `deliverDelivery` refusait seulement une session non clôturée. Deux téléphones qui livraient la même commande créaient au serveur deux crédits tontine et versaient deux fois le reliquat sur le compte client. Une commande déjà livrée est maintenant refusée (HTTP 409). `validateDelivery` refuse aussi une commande livrée, qu'elle aurait fait repasser en **Validée**.

### Added

- **Tontine — contrôle des doublons multi-téléphones →** une seconde commande pour un membre est ajoutée à la commande existante si le solde prévisionnel couvre les deux (elle repasse en attente, sauf saisie gestionnaire), sinon refusée. Une livraison directe est refusée si le membre est déjà livré ou si une commande attend sa remise. Une saisie rejouée par la synchronisation (même référence, ou déjà fusionnée) est renvoyée telle quelle, sans rien ajouter. Les refus sont des `TontineDeliveryDuplicateException` renvoyées en HTTP 409 avec un message métier.
- **Journal des doublons →** table `tontine_delivery_conflict` (migration `V044`), écrite dans sa propre transaction pour survivre au refus. Une même saisie rejouée incrémente `attempts`. Appareil lu dans l'en-tête `X-Device-Id` quand il est présent. Endpoint `GET /api/v1/tontines/deliveries/conflicts` (administrateur et gestionnaire). Table ajoutée au catalogue IA (`schema-catalog.json`).
- **Reçu d'une commande fusionnée →** le code d'authenticité du reçu imprimé par le second téléphone est gardé dans le journal (`incoming_authenticity_code`). **Vérifier un reçu** le reconnaît et renvoie la commande complète avec un message explicatif, au lieu de « code inconnu ».

## Backend — [1.57.5] — 2026-11-20

### Changed

- **Prix unitaire (stock tontine) —** les PDF « Fiche de demande(s) de sortie stock tontine », « Fiche de retour(s) stock tontine » (`StockExportService`) et « Rapport des Sorties de Stock Tontine » (`StockTontineRequestService.generatePdfExport`) suivent `RESTRICT_CASH_SALE_UNIT_PRICE_VISIBILITY`, comme les commandes et livraisons tontine. Le stock commercial garde le paramètre général. Tests : `StockExportServiceTest`. Guide gestionnaire : tableau des paramètres mis à jour.

## Backend — [1.57.4] — 2026-11-20

### Fixed

- **Tontine — liste des membres —** `findMembersDto` / `findMembersDtoWithSearch` (`LEFT JOIN tm.delivery d` + `new TontineDeliveryRespDto(d.id, …)`) construisaient une livraison vide (`id: null`) pour chaque membre sans commande. `TontineService.getMembers` renvoie désormais `delivery = null` dans ce cas (`TontineMemberRespDto.withoutPhantomDelivery`). Test : `getMembers_dropsTheDeliveryBuiltForMembersWithoutOrder`.

## Backend — [1.57.3] — 2026-11-20

### Changed

- **Prix unitaire (tontine) —** le PDF « Reçu de commande tontine » suit `RESTRICT_CASH_SALE_UNIT_PRICE_VISIBILITY` (`UnitPriceVisibility.apply(context, OperationType.CASH)`) au lieu du paramètre général. Guide gestionnaire : tableau des paramètres mis à jour.

## Backend — [1.57.2] — 2026-11-20

### Fixed

- **Commande tontine — plafond du panier —** `TontineProjectedBalanceCalculator.project` renvoie le plus grand du solde prévisionnel estimé et du solde disponible. Une commande couverte par le solde réel n'est plus refusée parce qu'elle dépasse l'estimation.

## Backend — [1.57.1] — 2026-11-20

### Fixed

- **Commande tontine —** `createDelivery` accepte une session ouverte ou clôturée (refus seulement si la session est terminée) : la commande n'est plus bloquée par « session clôturée ». La livraison directe et la remise restent réservées à la session clôturée.

## Backend — [1.57.0] — 2026-11-20

### Added

- **Stock commercial — vue équipe —** `GET /api/commercial-stocks/team-overview?year&month` : une ligne par commercial (quantités et valeurs prises, vendues, retournées, restantes, dette, total dû, recouvré, reste à recouvrer, taux, part écoulée, dette marchandise et statut, « à régulariser ») et les totaux de l'équipe. Les stocks du mois et leurs dettes sont chargés en deux requêtes ; le recouvrement reprend le calcul existant de l'écran stock.
- **Stock commercial — à régulariser —** `GET /api/commercial-stocks/to-settle` : mois clôturés dont le reste n'est ni retourné ni transformé en dette, valorisés comme la future dette marchandise (PMP de vente arrondi).
- **Ventes liées d'un stock —** montant payé et reste dû par crédit, totaux, et contrôle de concordance « stock vendu = ventes imputées » (`consistent`, `gapAmount`).

### Changed

- **PDF « Stock commercial mensuel » —** design system documents (flux marchandise et argent, articles, signatures, pied de page « Page n/N » clair). Les valeurs restent masquées pour les profils sans accès aux prix.
- Règle de recouvrement d'un stock (ventes recouvrées + dette réglée) factorisée en une seule méthode, utilisée par l'écran stock et la vue équipe.

### Fixed

- **Accès —** un commercial n'accède qu'à son propre stock mensuel sur tous les endpoints `api/commercial-stocks` (stock d'un mois, articles disponibles, ventes liées, vue équipe, à régulariser).
- **Clôture de fin de mois —** le traitement du 1er du mois clôturait les stocks du mois qui commence (`LocalDate.now()`) au lieu du mois rapporté.
- **PDF stock —** le « restant » d'un article ne retirait pas la quantité mise en dette (pris − vendu − retourné) : un reste déjà transformé en dette apparaissait encore comme restant.

## Backend — [1.56.1] — 2026-11-20

### Fixed

- Demande de stock tontine : l'enregistrement échouait avec « value too long for type character varying(255) » quand le nom d'un article (type, marque, modèle et nom) dépassait 255 caractères. Les colonnes `stock_tontine_request_item.item_name`, `tontine_delivery_item.article_name`, `tontine_stock.article_name` et `tontine_stock_movement.article_name` passent en `TEXT` (migration `V043`).

## Backend — [1.56.0] — 2026-11-20

### Added

- Paramètres **RESTRICT_CASH_SALE_UNIT_PRICE_VISIBILITY** (ventes comptant) et **RESTRICT_CUSTOMER_SPACE_UNIT_PRICE_VISIBILITY** (Espace Client), créés au démarrage à `true` s'ils n'existent pas. **RESTRICT_UNIT_PRICE_VISIBILITY** couvre tout le reste, comme avant.
- Le PDF d'audit d'annulation d'une vente comptant suit le paramètre des ventes comptant.

### Note de déploiement

- Les deux nouveaux paramètres démarrent à `true`, quelle que soit la valeur de **RESTRICT_UNIT_PRICE_VISIBILITY**. Si celui-ci est à `false` en production, passez aussi les nouveaux à `false` dans **Paramètres généraux** pour garder l'affichage actuel.

## Backend — [1.55.1] — 2026-11-20

### Changed

- **PDF du rapport commerciaux —** le rapport commercial (fiche), le journal des opérations et « Reste chez les clients » suivent le design system documents (navy `#0a2472`, bande de marque, cartes, tableaux, pied de page « Page n/N » clair). Mise en page par tableaux, compatible iText (l'ancienne mise en page en flex était ignorée).
- **Rapport commercial (PDF) —** affiche le rapprochement de l'écran (crédit + tontine + solde Nx + rattrapages = dû, moins versé, reste à verser), calculé par le même service que la fiche ; activité en trois blocs, détail des opérations par type, signatures commercial et gestionnaire.
- **Journal (PDF) —** totaux par type et libellés en français (au lieu des codes `CASH_DEPOSIT`…), ordre chronologique, total en pied de tableau.
- `PdfHtmlRenderer` accepte un style de pied de page `MODERN` ; les autres PDF gardent le pied de page navy.

## Backend — [1.55.0] — 2026-11-19

### Added

- **Rapport commerciaux (cockpit) —** `GET /api/daily-commercial-reports/cockpit` renvoie en un appel tout le cockpit équipe : une ligne de rapprochement par commercial (A Verser, rattrapages saisis, dû à la caisse, versé, reste, surplus, statut), les totaux de la période et de la période précédente (`compare`), la synthèse caisse et les points d'attention. Un commercial ne voit que sa ligne, sans la caisse.
- **Rapport commerciaux (fiche) —** `GET /api/daily-commercial-reports/commercials/{username}/summary` : rapprochement, activité agrégée et série des 7 derniers jours.
- **Portefeuille équipe —** `GET /api/daily-commercial-reports/yearly-summary/team?year=` additionne les bilans crédit de chaque commercial. Résultat en cache 5 minutes ; refusé à un commercial.
- **Journal —** `GET /api/daily-operations/totals` : nombre et montant par type d'opération sur une période (une requête groupée).
- **Versements —** `GET /api/cash-deposits/totals` (totaux par compte sur une période) et filtre `surplusOnly` sur la liste des versements.
- **Rattrapage dans le versement —** `catchupAmount` (non persisté) sur `POST /api/cash-deposits`. Renseigné, il est réservé aux rattrapages et réparti du plus ancien au plus récent ; la tontine reste sur le jour de saisie. Un rattrapage supérieur au dû est refusé. Sans ce champ, le comportement précédent est conservé.
- **Rattrapages saisis —** `catchup-cash-adjustment` renvoie `catchupEnteredAmount` (global et par commercial) : rattrapages saisis pendant la période pour une cotisation hors période. Ils s'ajoutent à « A Verser » pour former le dû à la caisse.
- **Base —** migration `V042` : index sur `daily_operation_log (date, commercial_username, type)`, `cash_deposit (date, commercial_username)`, `daily_commercial_report (date)` et `tontine_collection (date_reg)` (lignes actives).

## Backend — [1.54.0] — 2026-11-19

### Added

- Ajustement de caisse des rattrapages : `GET api/cash-deposits/catchup-cash-adjustment` renvoie, en plus du net (`amount`), les rattrapages remis dans la période (`catchupReceivedAmount`), les cotisations de la période remises hors période (`deferredAmount`) et le détail par commercial (`byCommercial`). Les annulations se compensent dans la catégorie de la ligne d'origine.

## Backend — [1.53.5] — 2026-11-18

### Fixed

- OTP espace client : l'envoi SMS n'est plus coupé par défaut. `NOTIFICATION_HUB_ENABLED` vaut `true` (profils prod, uat, formation, compose Contabo). Le profil prod active OAuth2 ; sans `NOTIFICATION_HUB_CLIENT_SECRET` le backend ne démarre pas.
- Le client OTP lit la réponse du hub (`expiresAt`, champ inconnu ignoré). Un HTTP 202 ne se termine plus en erreur de décodage.

## Backend — [1.53.4] — 2026-11-18

### Added

- **Annulation de ventes —** `GET /api/v1/sales/cancellation/runs` accepte les filtres optionnels `commercialUsername`, `startDate`, `endDate` et `search`.

### Changed

- **Reçu de commande tontine (PDF) —** rendu aligné sur le design system navy `#0a2472` (bande fine, cartes, totaux). Le code d’authenticité est placé discrètement en coin du pied de page.

### Fixed

- **Complément à la livraison —** le montant n'est plus plafonné au solde prévisionnel (`assertDeliveryTopUp`).
- **Édition de commande tontine —** `replaceItems` accepte un total au-dessus du solde réel tant qu'il reste sous le prévisionnel ; le solde réel n'est contrôlé qu'à la remise.

## Backend — [1.53.3] — 2026-11-18

### Fixed

- **Collecte tontine —** tests de non-régression : cotisation normale refusée en session `CLOSED` ; complément `isDeliveryCollection` accepté en `CLOSED` et refusé en `ENDED`.

## Backend — [1.53.2] — 2026-11-16

### Changed

- **Contrôle carnet tontine —** un mois déjà cotisé peut recevoir jusqu’à deux lignes carnet pour des commerciaux sans encaissement système (carnet physique multi-agents). Un mois totalement vide reste limité à un seul commercial. Le doublon même commercial|mois reste refusé.

### Fixed

- **Collecte tontine —** le rapport journalier est mis à jour après l'enregistrement de la mise. Avant, la mise à jour attendait un verrou tenu par la même opération et gardait les connexions base de données jusqu'à bloquer l'API.

## Backend — [1.53.1] — 2026-11-15

### Added

- **Commande tontine —** chaque commande reçoit un code d'authenticité `ELY-XXXX-XXXX`, conservé quand le panier change. Le reçu PDF reprend ce code. La vérification renvoie la commande officielle, ou indique que le document ne provient pas d'Elykia.

## Backend — [1.53.0] — 2026-11-15

### Added

- **Commerciaux —** annuaire des personnes et historique d'affectation des comptes. Deux périodes ne peuvent pas se chevaucher sur un compte, ni pour une même personne. Permission `ROLE_MANAGE_COMMERCIAL_STAFF`, accordée par défaut au gestionnaire, à la secrétaire, à l'administrateur et au super administrateur.

## Backend — [1.52.0] — 2026-11-15

### Added

- **Commandes —** acceptation de toutes les commandes en attente correspondant au commercial, à la recherche et à la source.
- **Livraisons tontine —** validation groupée des commandes en attente, et création d'une demande de stock tontine par commercial à partir d'une sélection ou de tout le filtre. La validation de la demande passe les commandes liées encore en attente à validée.

## Backend — [1.51.2] — 2026-11-14

### Added

- **Articles —** les listes complètes de rupture de stock et de rupture imminente sont disponibles sans pagination, pour le téléchargement depuis l'accueil.

## Backend — [1.51.1] — 2026-11-14

### Fixed

- **Livraison tontine —** une session clôturée sans historique de mise estime le prévisionnel avec la mise en cours. Un historique partiel ne complète toujours pas les mois absents.

## Backend — [1.51.0] — 2026-11-14

### Added

- **Livraison tontine —** le plafond de la commande est le solde prévisionnel de l'année (mises historiques, mise en cours pour les mois qui restent tant que la session est ouverte). La remise est refusée tant que le solde disponible ne couvre pas le panier. Après la clôture, une cotisation de complément à la remise est acceptée, dans la limite de ce prévisionnel, et une commande non livrée peut être réduite.

## Backend — [1.50.1] — 2026-11-14

### Fixed

- **Vente au comptant —** les listes de ventes incluent l'indicateur de livraison en attente. Le démarrage de l'application échouait tant que cette information manquait dans la requête.

## Backend — [1.50.0] — 2026-11-14

### Changed

- **Vente au comptant —** l'encaissement est enregistré tout de suite et la vente reste validée. Une demande de sortie validée est créée, les quantités restent en rayon mais ne peuvent plus être vendues une seconde fois. La livraison du magasinier sort le stock, inscrit la marchandise comme vendue et passe la vente à clôturée. Annuler avant la remise extourne l'encaissement. Une livraison incomplète est refusée.

## Backend — [1.49.1] — 2026-11-14

### Added

- **Demandes de sortie —** une demande validée (crédit ou tontine) peut être annulée tant qu'elle n'est pas livrée. Le droit `ROLE_CANCEL_VALIDATED_STOCK_REQUEST` est accordé par défaut au gestionnaire et au magasinier. Une demande livrée reste non annulable. Les commandes liées déjà validées ne changent pas de statut.

## Backend — [1.49.0] — 2026-11-14

### Added

- **Contrôle carnet tontine —** un mois sans cotisation ne peut être attribué qu’à un commercial connu. La mise saisie n’est conservée que si elle diffère de la mise déjà en vigueur. À l’acceptation, y compris session clôturée, l’adhésion recule au 1er du mois le plus ancien si besoin, la mise du mois est enregistrée, puis la cotisation de rattrapage et le manquant sont créés pour le commercial de la ligne. Le commercial actuel du client ne change pas. Les collectes du jour restent fermées après la clôture.

## Backend — [1.48.4] — 2026-11-13

### Fixed

- **Vente au pack —** la lecture d'un article et la livraison tontine de test suivent le prix de la fiche.

## Backend — [1.48.3] — 2026-11-13

### Fixed

- **Vente au pack —** le test de réalignement des prix construit le service articles avec le dépôt des packs.

## Backend — [1.48.2] — 2026-11-13

### Fixed

- **Vente au pack —** le calcul des offres de vente compile : le stock disponible n'est plus modifié dans la liste des packs.

## Backend — [1.48.1] — 2026-11-13

### Fixed

- **Vente au pack —** le mapping des réceptions importe le type des offres de vente, ce qui rétablit la compilation.

## Backend — [1.48.0] — 2026-11-13

### Added

- **Vente au pack —** un colis impair peut enregistrer un demi-gros optionnel. Les prix de vente (gros, demi-gros, offres libres) sont recopiés sur le lot à l'entrée. La vente comptant et la livraison tontine encaissent le prix de la fiche, ou le prix figé du lot si le paramètre `CASH_SALE_PRICE_SOURCE` vaut `FIFO_LOT`. La marge suit le coût d'achat du lot réellement sorti. Le crédit reste à l'unité.

## Backend — [1.47.8] — 2026-11-13

### Fixed

- Collectes tontine : rétablissement possible des lignes d'un commercial à partir de l'archive d'annulation, sans modifier les collectes des autres commerciaux. Les trois collectes de test de COM003 saisies après l'annulation sont annulées dans la même opération.

## Backend — [1.47.7] — 2026-11-13

### Changed

- **Tontines —** le détail d'un membre de l'ancien portefeuille transmet la mise journalière et les périodes de mise, pour les pastilles du mois.

## Backend — [1.47.6] — 2026-11-13

### Fixed

- **Terrain —** la recherche des membres tontine (vide, absente ou avec un nom) ne renvoie plus d'erreur serveur. Un filtre vide n'est plus envoyé à PostgreSQL sans type, ce qui provoquait `text ~~ bytea`. La recherche des commandes est protégée de la même façon.
- **Journal —** une déconnexion du client (téléchargement interrompu, connexion coupée) n'est plus enregistrée comme une erreur 500. `common-security-service` 1.2.2.

### Security

- Le journal des requêtes n'écrit plus le corps des appels d'authentification, et masque les mots de passe et les jetons dans les autres requêtes.

## Backend — [1.47.5] — 2026-11-13

### Added

- **Dépenses —** `ROLE_CANCEL_EXPENSE` est accordé aux profils ADMIN et SUPER_ADMIN. L'annulation d'une dépense ou d'un lot est refusée si elle est déjà rattachée à une remise, en attente ou reçue.

## Backend — [1.47.4] — 2026-11-13

### Fixed

- **Tontines —** les tests couvrent l'historique d'un commercial ouvert par un gestionnaire, pour rester au-dessus du seuil de couverture.

## Backend — [1.47.3] — 2026-11-13

### Changed

- **Tontines —** les totaux d'un commercial sur le tableau de bord viennent des collectes enregistrées à son nom. L'historique tontine accepte le commercial choisi par un gestionnaire ; un commercial ne consulte que le sien.

## Backend — [1.47.2] — 2026-11-09

### Added

- Paramètre **RESTRICT_UNIT_PRICE_VISIBILITY** (activé par défaut). Les PDF de commande, de vente, de sortie, de stock, d’annulation et les rapports mensuels omettent le prix unitaire et le montant de ligne, sauf pour un gestionnaire ou un administrateur. Le montant total du document reste. Désactivé, les colonnes actuelles reviennent.

## Backend — [1.47.1] — 2026-11-09

### Fixed

- Acceptation d’un écart de carnet tontine : les mois où le système dépasse le carnet sont annulés ou réduits, et retirés de la caisse de ces jours. Les mois manquants sont créés avec leur manquant de caisse. Un mois saisi en trop, comme un août absent du carnet, ne reste pas dans le dossier.

## Backend — [1.47.0] — 2026-11-09

### Added

- Annulation des collectes tontine d'un seul commercial sur une session active. Les lignes des autres commerciaux restent, les compteurs des membres partagés sont recalculés, le rapport journalier de ce commercial est reconstruit, et une archive (lignes, membres, jours, PDF) est conservée pour le rapprochement.

## Backend — [1.46.7] — 2026-11-08

### Fixed

- Recouvrement crédit : le journal et le montant à verser ne sont mis à jour qu'une fois le recouvrement enregistré. Un échec ensuite (reliquat introuvable, annulation de la transaction) ne laisse plus de ligne en double.
- Journée du 7 novembre 2026 de COM019 : retrait de la ligne de journal orpheline de 2 600 FCFA sur `REC-2026019-BF5594` (16:40). Le montant à verser redescend de 2 100 FCFA et rejoint le versement déjà fait (41 850).

## Backend — [1.46.6] — 2026-11-07

### Added

- Fiche PDF d'une commande (client, commercial, date, statut, articles), téléchargeable pour tous les statuts.
- Création d'une demande de stock pour toutes les commandes en attente : le commercial ne couvre que son portefeuille ; une demande est créée par commercial.

## Backend — [1.46.5] — 2026-11-07

### Fixed

- Liste des commandes : le chargement aboutit lorsqu’aucun commercial n’est choisi et sans texte de recherche.

## Backend — [1.46.4] — 2026-11-07

### Fixed

- Le contrôle de la preuve OTP refuse toujours un jeton modifié. Le test ne dépend plus des derniers caractères de la signature.

## Backend — [1.46.3] — 2026-11-07

### Fixed

- Une vente annulée reste consultable : le contrôle d'accès au dossier ne la traite plus comme une vente introuvable.

## Backend — [1.46.2] — 2026-11-07

### Fixed

- Synthèse de caisse : l'ajustement des rattrapages ajoute l'argent encaissé sur la période pour une date antérieure, et retire celui encaissé en dehors de la période.

## Backend — [1.46.1] — 2026-11-07

### Fixed

- Synchronisation d'un compte : si le client a déjà un compte qui n'est pas encore actif, ce compte est activé puis renvoyé avec son numéro et son solde.

## Backend — [1.46.0] — 2026-11-07

### Added

- Liste des commandes filtrable par recherche, commercial et plusieurs statuts (onglet Autres). Le droit `ROLE_ORDER_STOCK_REQUEST` permet d’attribuer la création d’une demande de stock depuis une commande.

### Changed

- Suppression d’une commande réservée au droit de suppression. Le refus est réservé au gestionnaire et à l’administrateur. L’annulation est réservée au commercial qui a créé la commande ou pour qui elle a été créée.

## Backend — [1.45.2] — 2026-11-07

### Fixed

- Pack terrain du chef de recouvrement : chaque mois d’un membre tontine indique la mise en vigueur à la fin de ce mois, d’après l’historique des mises.

## Backend — [1.45.1] — 2026-11-06

### Added

- Une erreur 500 est écrite dans les journaux avec le même message que celui renvoyé au client, pour que l'alerte e-mail cite ce texte.

## Backend — [1.45.0] — 2026-11-06

### Added

- Ancien portefeuille commercial : un promoteur retrouve en lecture seule ses anciens membres de tontine, ses crédits transférés et ses ventes comptant en agence, limités aux opérations enregistrées à son nom.
- Un changement de commercial agence est tracé dans l'historique des affectations.

### Changed

- La fiche membre, les collectes et la fiche crédit d'un promoteur qui n'est plus titulaire ne renvoient plus le dossier du commercial en place.

## Backend — [1.44.7] — 2026-11-06

### Fixed

- Annulation de ventes : un rattrapage est annulable selon le jour où il a été enregistré, et non selon le mois de la vente. Les articles reviennent dans le stock de ce mois, et le rapport du mois passé n’est pas modifié.

## Backend — [1.44.6] — 2026-11-06

### Fixed

- Création et synchronisation d'un compte : si le client a déjà un compte, la réponse nomme ce client et renvoie le compte existant, au lieu d'une erreur SQL de doublon. La synchronisation mobile peut ainsi rattacher le client à ce compte.

## Backend — [1.44.5] — 2026-11-06

### Fixed

- Le téléchargement des reliquats vers le mobile inclut les clients du commercial qu'il soit crédit, tontine, agence ou recouvrement, et ne renvoie que les soldes encore positifs.

## Backend — [1.44.4] — 2026-11-05

### Fixed

- La synchronisation d'un contrôle de carnet avec écart aboutit : la notification « écart de carnet » est acceptée par la base.
- Un échec de cette notification n'annule plus le contrôle : elle est envoyée après l'enregistrement, dans une transaction séparée.

## Backend — [1.44.3] — 2026-11-04

### Fixed

- L'activation de la valorisation par lots solde les lots qui dépassent la quantité en magasin, y compris quand cette quantité est à zéro, au lieu de refuser tout le traitement.
- La remise à zéro d'un article ou de tout le stock solde les lots ouverts en même temps que la quantité.
- Le démarrage d'une vente qui sort du magasin consomme les lots avant de diminuer la quantité.

### Docs

- Guide gestionnaire : à l'activation, un excédent de lots par rapport à la quantité en magasin est soldé. Index RAG et guide HTML régénérés.

## Backend — [1.44.2] — 2026-11-04

### Fixed

- Livraison d'une demande de sortie en valorisation par lots : le stock déjà en magasin à l'activation est repris sur un premier lot, et une entrée ou un ajustement ultérieur qui a augmenté la quantité sans nouveau lot ne bloque plus la livraison. La quantité manquante est valorisée au prix d'achat et sert après ce premier lot, tant que le stock affiché couvre la demande.
- Un ajustement d'inventaire (hausse ou baisse) recale les lots sur la quantité en magasin.
- Si des lots existent déjà mais couvrent moins que le stock, l'activation complète l'écart au lieu de refuser.

### Docs

- Guide gestionnaire : la livraison d'une demande de sortie suit la quantité en magasin lorsque celle-ci dépasse le stock repris à l'activation. Index RAG et guide HTML régénérés.

## Backend — [1.44.1] — 2026-11-04

### Added

- Rapport de recouvrement : les contrôles carnet crédit et tontine du chef, les clôtures crédit et les vérifications de carnet sont calculés sur la période du rapport, avec le total des dossiers encore en cours.

## Backend — [1.44.0] — 2026-11-01

### Added

- Permission de modification de la date d'adhésion d'un membre de tontine, accordée par défaut à l'administrateur et au super administrateur. La mise et les rattrapages partent de cette date, dans les limites de la session.

### Changed

- L'annulation d'un versement n'est plus limitée à trois jours pour l'administrateur et le super administrateur. Le gestionnaire reste limité à ce délai, et un versement déjà remis ne peut toujours pas être annulé.

## Backend — [1.43.8] — 2026-10-29

### Added

- Paramètre `TONTINE_AUTO_VERIFY_ON_FIELD_CONTROL` : activé, un contrôle de carnet terrain marque le membre tontine comme vérifié ; désactivé, seul le contrôle est enregistré.
- La liste des membres tontine indique si un contrôle de carnet terrain existe déjà. Le pack terrain du chef de recouvrement emporte le réglage de vérification automatique.

## Backend — [1.43.7] — 2026-10-27

### Changed

- L'assistant décrit le rapport du jour du chef de recouvrement comme un fichier enregistré sur le téléphone, avec ou sans réseau.

## Backend — [1.43.6] — 2026-10-27

### Changed

- Le pack terrain reprend le dernier contrôle de chaque crédit et de chaque membre tontine téléchargé, quelle que soit la date de ce contrôle.
- Les pastilles Terrain **À faire** et **Déjà fait** comptent tout ce travail : **Déjà fait** regroupe les dossiers déjà contrôlés, y compris un contrôle d'un jour précédent. **À faire** reste réservé aux dossiers jamais contrôlés.

## Backend — [1.43.5] — 2026-10-25

### Added

- Le pack terrain du chef de recouvrement inclut l'avance déjà enregistrée sur chaque crédit, pour la comparer à l'avance lue sur le carnet.

## Backend — [1.43.4] — 2026-10-24

### Changed

- Les adhésions business et événement, le plafond personnel de 35 000 FCFA et un crédit ouvert par type ne s'appliquent que si le paramètre `DUAL_CREDIT_AUTHORIZATION` est activé, en miroir du remote config `dualCreditAuthorization`.
- Paramètre désactivé : seul le crédit personnel est accepté. Le plafond redevient le solde du compte multiplié par le dividende lorsque le contrôle de solde est actif. Un crédit déjà ouvert bloque toute nouvelle vente.

## Backend — [1.43.3] — 2026-10-24

### Added

- Liste Terrain en ligne : paramètre `progress` (`ALL`, `TODO`, `DONE`) sur les crédits en cours et les membres tontine. À faire = jamais contrôlé. Déjà fait = écart encore ouvert, ou contrôle terminé depuis moins de 30 jours. Les contrôles plus anciens restent dans Tous.

## Backend — [1.43.2] — 2026-10-23

### Fixed

- Le test de la chaîne vente à crédit, encaissement et clôture ouvre un compte actif et une adhésion personnelle avant la distribution.

## Backend — [1.43.1] — 2026-10-23

### Fixed

- L'ouverture d'un compte crée l'adhésion personnelle après l'enregistrement du compte. Le démarrage de l'application n'est plus bloqué par le listener de cet événement.

## Backend — [1.43.0] — 2026-10-23

### Added

- Adhésions client personnel, business et événement : solde et frais séparés sur le compte unique. L'adhésion business ouvre aussi le crédit personnel et le crédit événement. Le plafond personnel est fixe (35 000 FCFA). Les plafonds business et événement valent le solde du type multiplié par le dividende.
- Les comptes existants sont migrés en adhésion personnelle. Les frais d'adhésion et les recharges alimentent le rapport journalier.
- L'espace client peut déclarer une souscription ou une recharge Mobile Money. Le gestionnaire valide ou rejette la déclaration.

### Changed

- Le plafond d'un crédit dépend de l'adhésion active du type choisi. Le paramètre global de contrôle du solde de compte ne décide plus du plafond.
- Un seul crédit ouvert est autorisé par type : personnel, professionnel, événement.

## Backend — [1.42.4] — 2026-10-23

### Added

- Terrain chef de recouvrement : liste paginée de tous les crédits en cours, et champ `inProgressCredits` du pack du jour. Les crédits en retard restent la file de l’onglet Retards. Le dernier contrôle est joint à chaque ligne de crédits en cours.

## Backend — [1.42.3] — 2026-10-23

### Changed

- Contrôle carnet : un écart encore en attente est mis à jour au lieu d’en créer un second. Un contrôle conforme, ou un écart déjà accepté ou refusé, enregistre un nouveau contrôle.
- Le pack terrain et la liste tontine en ligne exposent le dernier contrôle, son écart et s’il peut encore être modifié.

## Backend — [1.42.2] — 2026-10-23

### Fixed

- L’équilibrage d’un surplus est enregistré jusqu’au bout. Le journal des opérations refusait la ligne « Équilibrage surplus », et toute l’opération était annulée.
- La file des écarts de carnet s’ouvre sans filtre commercial. La comparaison du collecteur n’envoie plus un paramètre non typé à PostgreSQL.
- La recherche de la liste des types d’article filtre par nom, code ou description.

## Backend — [1.42.1] — 2026-10-23

### Fixed

- Les profils déployés lisent `SECURITY_CONFIG_AUTO_INITIALIZE_ENABLED` pour l’amorçage des comptes. La CI E2E peut ainsi créer `ges003` / `mag001` avec `LOCAL_SEED_PASSWORD` sans réactiver l’amorçage sur Contabo.

## Backend — [1.42.0] — 2026-10-22

### Added

- File des écarts de carnet : le commercial accepte ou rejette une disparité, seul ou par lot. L’acceptation d’un carnet supérieur au système crée la mise manquante (rattrapage tontine hors mois courant, reliquat crédit si le reste dû est dépassé) et un manquant de caisse. Un versement du même jour et de la même catégorie impute ce manquant. La constitution d’écart ne le compte pas une seconde fois.
- Les bilans annuels crédit et tontine exposent la somme des carnets contrôlés et le montant des écarts encore ouverts.
- Une notification prévient le commercial lorsqu’un contrôle terrain est enregistré en disparité.

## Backend — [1.41.0] — 2026-10-22

### Added

- Le versement espèce d'un jour inclut les rattrapages tontine saisis ce jour-là. Chaque date reçoit le total de rattrapage créé ce jour pour elle. Un solde plus ancien encore dû sur cette date n'est pas soldé par ce versement.
- L'annulation d'un versement est ouverte à l'administrateur et au super administrateur, en plus du gestionnaire. Un versement réparti s'annule en une fois, dans les 3 jours du jour d'encaissement.

## Backend — [1.40.0] — 2026-10-22

### Added

- Un inventaire encore en brouillon peut être annulé. Le stock magasin n'est pas modifié, et un nouvel inventaire peut être créé.
- Pendant un inventaire en brouillon ou en cours, les entrées, les livraisons de sortie, les retours vers le magasin et la remise à zéro sont refusés avec un message explicite.
- Un inventaire ouvert peut être suspendu pour autoriser ces opérations, puis repris. La reprise recalcule les quantités théoriques sur le stock du moment et efface les quantités physiques déjà saisies.

## Backend — [1.39.1] — 2026-10-22

### Security

- Les profils prod, uat et formation ne contiennent plus de mot de passe de base ni de clé de signature. Ces valeurs viennent de `SPRING_DATASOURCE_PASSWORD` et `JWT_SECRET`.
- L’amorçage des comptes est désactivé sur ces profils. Ailleurs, il ne s’active que si `SECURITY_CONFIG_AUTO_INITIALIZE_ENABLED=true`, avec un mot de passe fourni par `LOCAL_SEED_PASSWORD`.
- L’actuator du profil prod n’expose plus que health et prometheus.
- Flyway Maven n’a plus d’identifiants dans le pom. La commande les reçoit par `-Dflyway.url`, `-Dflyway.user` et `-Dflyway.password`.

## Backend — [1.39.0] — 2026-10-22

### Added

- L’aperçu d’équilibrage de surplus liste chaque jour en manque, même si le montant affecté est 0, et le surplus de chaque jour de la période. L’enregistrement accepte les jours prioritaires et le choix d’inclure les soldes de nouveaux comptes.

### Changed

- Sans demande explicite, le surplus sert le crédit puis la tontine. Le montant qui reste passe aux jours suivants. Les soldes de nouveaux comptes ne sont couverts que si l’appel le demande. Les jours choisis sont servis en premier, du plus ancien au plus récent.

## Backend — [1.38.0] — 2026-10-22

### Added

- Équilibrage de surplus : l’administrateur et le super-administrateur peuvent l’exécuter. Le surplus de la période peut couvrir un manque crédit, tontine ou solde plus ancien du même commercial, du jour le plus ancien au plus récent. Le reste de ce jour baisse ; son montant versé ne change pas. Un jour déjà constitué en écart de caisse est ignoré. Aperçu `GET /api/cash-deposits/reallocate-surplus/preview`.

## Backend — [1.37.1] — 2026-10-22

### Changed

- Un commercial ne peut plus enregistrer un recouvrement crédit ou une collecte tontine pour un client qui ne lui est plus affecté. Le message d’erreur indique clairement le motif. Les profils autres que commercial restent autorisés à saisir pour le compte d’un commercial.

## Backend — [1.37.0] — 2026-10-16

### Added

- Paiement Mobile Money depuis l’Espace Client via Optimize Paygate : mode manuel, automatique ou les deux (`CUSTOMER_PAYMENT_COLLECTION_MODE`), grilles de frais de retrait par réseau, encaissement puis validation automatique de la mise ou de la cotisation.

## Backend — [1.36.1] — 2026-10-16

### Fixed

- La mise à jour d'un type d'article conserve sa photo. Le test unitaire charge le type existant avant l'enregistrement.

## Backend — [1.36.0] — 2026-10-16

### Added

- Photo optionnelle sur un article et sur un type d'article. Un fichier jusqu'à 5 Mo est réduit en un JPEG d'environ 25 Ko avant enregistrement. Le catalogue de l'espace client affiche la photo de l'article, ou celle de son type si l'article n'en a pas.

## Backend — [1.35.1] — 2026-10-16

### Added

- Inscription espace client : une zone saisie via « AUTRES (à préciser) » est enregistrée sur le dossier sans créer de localité. À la validation du compte, le nom corrigé est ajouté aux localités, ou rattaché si une localité du même nom existe déjà.

## Backend — [1.35.0] — 2026-10-16

### Added

- Réinitialisation du code PIN de l’Espace Client : envoi et vérification d’un code SMS, puis enregistrement d’un nouveau code PIN distinct de l’ancien.

## Backend — [1.34.6] — 2026-10-16

### Fixed

- Liste Terrain tontine : la recherche paginée type le résultat de `translate` / `replace` en texte, pour que le contexte Spring démarre.

## Frontend — [2.40.7] — 2026-10-27

### Changed

- Guide du chef de recouvrement : le rapport du jour reprend les statuts **Sync**, **Local** et **Échec**, et il est enregistré sur le téléphone.

## Frontend — [2.40.6] — 2026-10-27

### Changed

- Guide du chef de recouvrement : le rapport du jour est enregistré sur le téléphone, avec ou sans réseau.

## Frontend — [2.40.5] — 2026-10-27

### Changed

- Guide d'utilisation du chef de recouvrement : pastilles **Sync** et **Local** sur les dossiers, et rapport du jour enregistré à la fin de la synchronisation.

## Frontend — [2.40.4] — 2026-10-27

### Changed

- Guide d'utilisation du chef de recouvrement : les pastilles **À faire** et **Déjà fait** décrivent tout le travail déjà enregistré sur les dossiers du plan, y compris les contrôles des jours précédents.

## Frontend — [2.40.3] — 2026-10-24

### Changed

- Le bloc Adhésions, le choix Professionnel / Événement et le plafond personnel de 35 000 FCFA n'apparaissent que si le remote config `dualCreditAuthorization` est activé.
- Réglage désactivé : la vente reste un crédit personnel, et l'ouverture de compte affiche de nouveau le solde du compte.

## Frontend — [2.40.2] — 2026-10-24

### Changed

- Guide d'utilisation servi dans l'application : l'onglet Terrain du chef de recouvrement décrit les pastilles Tous, À faire et Déjà fait.

## Frontend — [2.40.1] — 2026-10-23

### Fixed

- La confirmation d'une souscription ou d'un rejet d'adhésion ne laisse plus de promesse sans traitement.

## Frontend — [2.40.0] — 2026-10-23

### Added

- Fiche client : bloc Adhésions (solde, plafond, souscription, ajout au solde, validation des déclarations Mobile Money).
- Nouvelle vente : choix Personnel, Professionnel ou Événement selon les adhésions actives.
- Rapport journalier : filtres Adhésion personnelle, Adhésion business, Adhésion événement et Recharge d'adhésion.

### Changed

- L'ouverture de compte présente le dépôt comme solde de l'adhésion personnelle, avec un crédit personnel plafonné à 35 000 FCFA.
- Le badge Adhésion business remplace l'action d'autorisation ou de retrait du crédit business.

### Docs

- Guide gestionnaire, commercial et espace client : adhésions, plafonds et déclaration Mobile Money. Index RAG et guide HTML régénérés.

## Frontend — [2.39.0] — 2026-10-23

### Changed

- Le menu **Stock Commercial** regroupe les anciens écrans Stock Tontine. Sur Demandes Sortie, Stock et Retours, le sélecteur **Crédit** / **Tontine** recharge les données du canal choisi. Les adresses `/stock-tontine/...` redirigent vers ces écrans. Les API crédit et tontine restent séparées.

## Frontend — [2.38.3] — 2026-10-23

### Added

- Rapport journalier, Vue d'ensemble : le bloc **Synthèse caisse** affiche, pour la période choisie, les dépenses avec et sans approvisionnement, le total versé de toutes les caisses, et le solde de caisse (versé moins les dépenses hors approvisionnement).

## Frontend — [2.38.2] — 2026-10-23

### Fixed

- La création d’une dette marchandise compile à nouveau : l’identifiant du stock est conservé après la confirmation.

## Frontend — [2.38.1] — 2026-10-23

### Changed

- La création d’une dette marchandise (stock commercial) et d’un écart de caisse (rapport journalier) demande confirmation dans la fenêtre de l’application, plus dans celle du navigateur.

## Frontend — [2.38.0] — 2026-10-22

### Added

- Page **Écarts de carnet** : file, filtres, acceptation et rejet à l’unité ou en lot. Le menu est proposé au commercial, au gestionnaire et à l’administrateur.
- Rapport journalier : les bilans crédit et tontine affichent **Total carnets** et le montant des écarts encore ouverts.
- Les notifications d’écart de carnet portent le libellé **Écart de carnet**.

## Frontend — [2.37.0] — 2026-10-22

### Added

- La fenêtre de versement du rapport journalier affiche les rattrapages tontine du jour et le montant affecté à chaque date.
- L'historique des versements regroupe un encaissement réparti sur une seule ligne, avec le détail des dates. L'administrateur peut annuler un versement depuis cet onglet.

## Frontend — [2.36.0] — 2026-10-22

### Added

- Sur Inventaires, le gestionnaire peut annuler un brouillon, suspendre la session et la reprendre. Si la confirmation échoue, un message d'erreur s'affiche.
- Pendant un inventaire en brouillon ou en cours, les entrées de stock et la remise à zéro sont bloquées, avec le message d'attente de fin d'inventaire.
- L'historique des inventaires affiche les statuts Annulé et Suspendu.

## Frontend — [2.35.2] — 2026-10-22

### Security

- La clé web Firebase n’est plus dans les sources. En production elle est injectée au démarrage du conteneur par `FIREBASE_API_KEY`.

## Frontend — [2.35.1] — 2026-10-22

### Security

- Les tests E2E lisent les mots de passe uniquement dans les variables `E2E_*_PASSWORD` et `PGPASSWORD`.

## Frontend — [2.35.0] — 2026-10-22

### Added

- Rapport journalier : **Équilibrer le surplus** ouvre une fenêtre qui montre le surplus de toute la période et, pour chaque jour en manque, le montant qui sera affecté. La case des soldes de nouveaux comptes est décochée. Les jours cochés **Prioritaire** sont servis en premier.

## Frontend — [2.34.0] — 2026-10-22

### Added

- Rapport journalier : le bouton **Équilibrer le surplus** est aussi proposé à l’administrateur. Il couvre un manque plus ancien du commercial lorsqu’il en existe un. La confirmation liste les jours couverts. Une mention **dont couvert par surplus** apparaît sur le jour concerné.

## Frontend — [2.33.3] — 2026-10-22

### Changed

- Guide commercial mobile : précision sur le refus d’enregistrement si le client n’est plus dans le portefeuille crédit ou tontine.

## Frontend — [2.33.2] — 2026-10-17

### Changed

- Le menu Configuration affiche Paramètres, Mobile Money et Frais de retrait pour le profil administrateur.

## Frontend — [2.33.1] — 2026-10-17

### Changed

- Paramètres généraux : le mode de paiement de l’Espace Client se choisit dans une liste (Déclaration manuelle, Paiement depuis l’application, Les deux).

## Frontend — [2.33.0] — 2026-10-16

### Added

- Écran **Frais de retrait** : grilles Mixx by Yas et Flooz (montant minimum, maximum et frais) pour le paiement depuis l’Espace Client.

## Frontend — [2.32.1] — 2026-10-16

### Fixed

- Le choix de photo des formulaires article et type d'article passe par le même champ : aperçu, limite de 5 Mo et retrait.

## Frontend — [2.32.0] — 2026-10-16

### Added

- Formulaires article et type d'article : choix d'une photo, aperçu et retrait. Les listes affichent une miniature. Sans photo propre, l'article reprend celle de son type.

## Frontend — [2.31.6] — 2026-10-16

### Added

- Inscriptions clients : lorsqu’une zone n’est pas encore dans la liste, le formulaire de validation affiche **Nom de la zone** pour corriger le libellé avant de l’enregistrer.

### Docs

- Guide gestionnaire : validation d’une zone saisie libre. Index RAG et guide HTML régénérés.

## Frontend — [2.31.5] — 2026-10-16

### Fixed

- Fiche membre tontine : la mention des commerciaux non contrôlés compile en production.

## Mobile — [2.34.9] — 2026-10-27

### Changed

- Le rapport du jour du chef de recouvrement est enregistré comme le rapport journalier : fichier PDF dans le dossier des rapports du téléphone, à la fin de la synchronisation et depuis **Télécharger le rapport du jour**.

## Mobile — [2.34.8] — 2026-10-27

### Fixed

- Le rapport du jour est écrit sur le téléphone à partir des opérations déjà enregistrées. Il ne demande plus de réseau, y compris lorsque la synchronisation échoue faute de connexion.

## Mobile — [2.34.7] — 2026-10-27

### Added

- Retards, Terrain et Clients : chaque dossier affiche la pastille **Sync** ou **Local**, selon que ses opérations sont déjà transmises ou encore sur le téléphone.
- À la fin de **Synchroniser**, le rapport du jour est enregistré en PDF, que la synchronisation réussisse ou échoue. **Télécharger le rapport du jour** dans **Plus** permet de le récupérer à nouveau.

## Mobile — [2.34.6] — 2026-10-27

### Changed

- Terrain : **Déjà fait** compte chaque dossier déjà contrôlé, même si le contrôle date d'un autre jour. **À faire** ne garde que les dossiers jamais contrôlés.
- Le téléchargement et l'actualisation du pack conservent le dernier contrôle déjà enregistré sur chaque dossier, ainsi que les contrôles encore en attente de synchronisation.

## Mobile — [2.34.5] — 2026-10-25

### Changed

- Contrôle crédit : les pastilles restent de 1 à 31. Le bouton **Étendre le mois** n'est plus proposé.
- Contrôle tontine : **Étendre le mois** apparaît lorsque le dernier jour affiché est coché. **Réduire le mois** retire un bloc de 31 jours. Cocher un jour inférieur à 31 ramène la liste à 31.

## Mobile — [2.34.4] — 2026-10-25

### Changed

- Contrôle carnet crédit : la mise journalière et le montant total sont affichés. L'avance lue sur le carnet est comparée à l'avance enregistrée. Des pastilles de 1 à 31 calculent la somme des mises ; le total carnet ajoute l'avance. **Étendre le mois** ajoute 31 jours.
- Contrôle carnet tontine : chaque mois coché affiche la mise et des pastilles de 1 à 31. Le montant du mois se calcule automatiquement. **Étendre le mois** ajoute 31 jours pour ce mois.

## Mobile — [2.34.3] — 2026-10-24

### Changed

- Les crédits professionnel et événement, ainsi que leur plafond, ne sont proposés que si le remote config `dualCreditAuthorization` est activé.
- Réglage désactivé : une vente est refusée dès qu'un crédit est déjà en cours, quel que soit son type.

## Mobile — [2.34.2] — 2026-10-24

### Added

- Onglet Terrain du chef de recouvrement : pastilles **Tous**, **À faire** et **Déjà fait**. À faire ne contient que les dossiers jamais contrôlés. Déjà fait contient les écarts encore ouverts et les contrôles terminés depuis moins de 30 jours. Les contrôles plus anciens restent dans Tous, où un nouveau contrôle est possible.

## Mobile — [2.34.1] — 2026-10-24

### Changed

- L'icône de l'application Android est le logo ELYKIA, à la place de l'icône Ionic par défaut.

## Mobile — [2.34.0] — 2026-10-23

### Added

- Nouvelle distribution : choix Personnel, Professionnel ou Événement selon les adhésions synchronisées, avec le plafond du type avant confirmation.
- Un seul crédit ouvert par type. Les adhésions sont enregistrées sur le téléphone après la synchronisation des clients.

## Mobile — [2.33.25] — 2026-10-23

### Changed

- Terrain : la ligne d’un crédit en cours a une seule présentation, en ligne comme hors ligne.

## Mobile — [2.33.24] — 2026-10-23

### Changed

- Chef de recouvrement, onglet Terrain : le segment **Crédits** liste tous les crédits en cours. Le badge **Retard** marque ceux qui le sont. **Contrôle** ouvre la feuille de contrôle carnet. L’onglet **Retards** reste la file des retards et la clôture.

### Docs

- Guide chef de recouvrement mobile : crédits en cours sur Terrain. Index RAG et guide HTML régénérés.

## Mobile — [2.33.23] — 2026-10-23

### Changed

- Chef de recouvrement, onglet Terrain : un client déjà contrôlé reste dans la liste, avec le résultat du dernier contrôle, le montant de l’écart et la mention « Déjà contrôlé ».
- Tant que l’écart n’est pas accepté, **Contrôle** devient **Modifier le contrôle** et reprend les montants saisis. Après acceptation ou refus, ou si le contrôle est conforme, un nouveau contrôle peut être saisi. Même principe sur l’onglet Retards.

### Docs

- Guide chef de recouvrement mobile : écart visible et modification d’un contrôle déjà fait. Index RAG et guide HTML régénérés.

## Mobile — [2.33.22] — 2026-10-23

### Fixed

- Une session non reconnue ramène à l’écran de connexion avec le message « Session expirée », au lieu de laisser l’écran bloqué sur une erreur de chargement.

## Mobile — [2.33.21] — 2026-10-22

### Security

- Les comptes E2E mobile n’ont plus de mot de passe de repli. La variable d’environnement correspondante est obligatoire. Le jeton d’exemple des fixtures n’est plus une session réelle.

## Mobile — [2.33.20] — 2026-10-22

### Fixed

- Synchronisation automatique : le filtre de date s’applique aux livraisons tontine avant la limite de lot. Les livraisons de la période partent même s’il reste des livraisons plus anciennes en attente.

## Mobile — [2.33.19] — 2026-10-19

### Fixed

- Chef de recouvrement, onglet Terrain : gel définitif de la fiche de contrôle tontine après une recherche. La race condition entre l'animation de fermeture du clavier Android et l'ouverture du modal ionic est éliminée — le clavier est désormais attendu en séquence stricte avant le chargement du détail et la création du modal. Timeout de stabilisation porté à 600 ms.
- Chef de recouvrement, onglet Terrain : lenteur à la saisie dans la barre de recherche avec plus de 1 500 clients résolue. Les groupes filtrés (tontine et retards) sont précalculés et stockés explicitement plutôt que recalculés à chaque cycle de change detection.
- Chef de recouvrement, onglet Terrain : lenteur à l'ouverture de l'onglet résolue. Le chargement des groupes est différé d'une frame via requestAnimationFrame pour ne pas bloquer le premier rendu.
- Chef de recouvrement, onglet Terrain : les appels multiples à reloadFromPack en rafale (vérification carnet en mode sélection, rechargements successifs) sont absorbés par un debounce de 100 ms sur la souscription pack$. L'émission initiale du BehaviorSubject est ignorée au profit de ionViewWillEnter.

## Mobile — [2.33.18] — 2026-10-19

### Fixed

- Chef de recouvrement, Terrain : après une recherche, le contrôle d’un carnet attend la fermeture du clavier avant d’ouvrir la fiche. L’écran ne se fige plus (sélection des mois, défilement, Fermer, bouton retour).

## Mobile — [2.33.17] — 2026-10-19

### Fixed

- Journal mobile : les traces du contrôle tontine n’appellent plus Crashlytics et n’écrivent plus le fichier en parallèle. Cette rafale bloquait le fil Android dès l’ouverture de la fiche.

## Mobile — [2.33.16] — 2026-10-19

### Added

- Contrôle tontine Terrain : traces `[TontineControl]` dans le journal de l’application (battement chaque seconde, taps, erreurs, overlays) pour identifier ce qui fige l’écran.

## Mobile — [2.33.15] — 2026-10-19

### Fixed

- Chef de recouvrement, contrôle tontine Terrain : la fiche s’ouvre en plein écran. Le bouton Fermer, la sélection des mois et le défilement ne passent plus par le geste de la feuille.

## Mobile — [2.33.14] — 2026-10-19

### Fixed

- Chef de recouvrement, contrôle tontine Terrain : après une recherche, les mois du carnet se sélectionnent à nouveau. Le défilement de la feuille reste possible une fois un mois choisi.

## Mobile — [2.33.13] — 2026-10-16

### Fixed

- Contrôle tontine Terrain : le regroupement des mois par commercial compile avec la cible TypeScript du projet.

## Backend — [1.34.5] — 2026-10-16

### Added

- Contrôle terrain tontine : chaque ligne porte le commercial collecteur ; agrégats mensuels par commercial pour le pack et le détail Terrain ; récapitulatif et commerciaux non contrôlés dans la réponse API.

## Frontend — [2.31.4] — 2026-10-16

### Changed

- Fiche membre tontine : le **Contrôle terrain** saisit le carnet commercial par commercial, mois par mois, et affiche l’écart nommé ainsi que les commerciaux non contrôlés.

### Docs

- Guide chef de recouvrement web : contrôle terrain par commercial. Index RAG et guide HTML régénérés.

## Mobile — [2.33.12] — 2026-10-16

### Changed

- Chef de recouvrement, contrôle tontine Terrain : un bloc par commercial (badge **Actuel**), saisie carnet mois par mois, écart par commercial et global. Pack hors ligne enrichi avec la répartition système.

### Docs

- Guide chef de recouvrement mobile : contrôle terrain par commercial. Index RAG et guide HTML régénérés.

## Backend — [1.34.4] — 2026-10-16

### Added

- Chef de recouvrement : pages de membres tontine et de crédits en retard pour la liste Terrain en ligne, avec le total complet de la recherche.

## Mobile — [2.33.11] — 2026-10-16

### Changed

- Chef de recouvrement, onglet **Terrain** : en ligne, toute la tontine et tous les retards se chargent par défilement, sans se limiter au plan du jour. Les totaux viennent du nombre complet renvoyé par le serveur. Hors ligne, la liste reste le pack du plan du jour.

### Docs

- Guide chef de recouvrement mobile : source en ligne ou pack de l’onglet **Terrain**. Index RAG et guide HTML régénérés.

## Mobile — [2.33.10] — 2026-10-16

### Added

- Chef de recouvrement, onglet **Terrain** : totaux de clients tontine et de clients en retard sous la recherche. Pendant une recherche, l’affichage indique le nombre de résultats sur le total du périmètre.

### Docs

- Guide chef de recouvrement mobile : totaux de l’onglet **Terrain**. Index RAG et guide HTML régénérés.

## Mobile — [2.33.9] — 2026-10-16

### Added

- Chef de recouvrement, onglet **Terrain** : recherche par nom, téléphone, localité ou commercial sur le pack local (en ligne et hors ligne).

### Fixed

- Chef de recouvrement, onglet **Terrain** : le texte des boutons **Vérifier** et **Vérifier la sélection** est blanc sur le fond bleu.

### Docs

- Guide chef de recouvrement mobile : recherche de l’onglet **Terrain**. Index RAG et guide HTML régénérés.

## Mobile — [2.33.8] — 2026-10-13

### Fixed

- Chef de recouvrement : l’icône carte en haut à droite de **Retards** ouvre le plan du jour, comme **Changer le plan du jour** dans **Plus**.

### Docs

- Guide chef de recouvrement mobile : icône carte de l’onglet **Retards**. Index RAG et guide HTML régénérés.

## Mobile — [2.33.7] — 2026-10-13

### Fixed

- Chef de recouvrement : **Changer le plan du jour** dans **Plus** ouvre à nouveau le plan, au lieu de revenir sur l'onglet **Retards**.

### Changed

- Plan du jour : sélection de 1 à 5 commerciaux, recherche par nom, et affichage des commerciaux qui suivent une tontine même sans retard.

### Docs

- Guide chef de recouvrement mobile : plafond à 5 commerciaux et retour au plan depuis **Plus**. Index RAG et guide HTML régénérés.

## Mobile — [2.33.6] — 2026-10-13

### Fixed

- Nouvelle commande : le formulaire se vide (client et articles) à chaque réouverture après un enregistrement.

### Changed

- Nouvelle commande : bouton **Valider** en bas de l’écran (en plus de la coche du header), visible au-dessus de la barre d’onglets.

### Docs

- Guide commercial mobile : pas à pas commande aligné sur le bouton **Valider**. Index RAG et guide HTML régénérés.

## Frontend — [2.31.3] — 2026-10-15

### Added

- Articles vendus : colonnes **Prix unitaire** et **Prix total**, et bandeau **Montant total** recalculé selon la période et le commercial affichés.

### Docs

- Guide commercial : prix et montant total du rapport des articles vendus, y compris dans le PDF. Index RAG et guide HTML régénérés.

## Frontend — [2.31.2] — 2026-10-14

### Fixed

- Détail d’une commande : le bouton **Voir** est retiré. Il n’ouvrait aucun écran, la fiche étant déjà affichée.

## Frontend — [2.31.1] — 2026-10-14

### Fixed

- Modification d’une demande de stock : les articles absents de la première page du catalogue retrouvent leur nom, leur stock et leur prix unitaire. La quantité était déjà reprise.

## Frontend — [2.31.0] — 2026-10-13

### Added

- Rapport journalier : sous le total **Versé**, affichage du **surplus non catégorisé** lorsqu’il est supérieur à 0.
- Bouton **Équilibrer le surplus** (gestionnaire / secrétaire) pour affecter le surplus aux manquants crédit, tontine puis solde sur la période filtrée, avec confirmation et mentions d’audit sur la fiche et dans le journal (**Équilibrage surplus**).

### Docs

- Guide gestionnaire (rapport journalier) : surplus, équilibrage et journal.

## Backend — [1.34.3] — 2026-10-15

### Added

- Articles vendus : prix unitaire et prix total par ligne, montant total du filtre actif, et les mêmes montants dans le PDF.

## Backend — [1.34.2] — 2026-10-14

### Fixed

- Une commande saisie par le personnel n’enregistre plus de notification staff. Seule une commande passée depuis l’espace client crée l’alerte **Commande client**.

## Backend — [1.34.1] — 2026-10-13

### Changed

- Plan du jour du chef de recouvrement : jusqu'à 5 commerciaux. La liste inclut les commerciaux qui suivent une tontine en cours, même sans retard de crédit ni de cotisation.

## Backend — [1.34.0] — 2026-10-13

### Added

- Agrégation du surplus dans la recherche de rapports journaliers.
- Endpoint `POST /api/cash-deposits/reallocate-surplus` et historique `GET /api/cash-deposits/surplus-reallocations` : réaffectation du surplus vers les manquants, mise à jour des versements / rapports / remises, fiche d’audit et entrée journal `SURPLUS_REALLOCATION`.

## Frontend — [2.30.4] — 2026-10-12

### Added

- Détail d'une demande de sortie (stock commercial et stock tontine) : la référence s'affiche en haut. **Valider** et **Refuser** sont disponibles dans la fenêtre, comme sur la liste. **Télécharger** reprend le style des boutons de la page.

## Frontend — [2.30.3] — 2026-10-12

### Fixed

- Stock mensuel : le bouton **Créer la dette** est visible pour un administrateur sur un mois passé qui a encore un reste, à côté de **Télécharger rapport**.
- La carte **Valeur Dette** n’apparaît que lorsque le montant est supérieur à 0.

### Docs

- Guide stock et dettes : emplacement du bouton **Créer la dette** et affichage de la carte **Valeur Dette**.

## Frontend — [2.30.2] — 2026-10-12

### Changed

- Pages Dettes (liste et détail) alignées sur le design système : fil d’Ariane, en-tête, cartes, barre de filtres et tableau.

### Docs

- Guides Dettes : cartes de synthèse et bouton **Voir**. Index RAG et guide HTML régénérés.

## Frontend — [2.30.1] — 2026-10-12

### Fixed

- Liste Dettes : chaque filtre et la case de sélection sont associés à un libellé, pour le contrôle d’accessibilité SonarCloud.

## Frontend — [2.30.0] — 2026-10-12

### Added

- Module **Dettes** (`/debts`) : liste, détail, règlement multi-dettes (espèces, surplus, abandon).
- Stock mensuel : colonne **Dette**, carte **Valeur dette**, bouton **Créer la dette** (`ROLE_DEBT_MANAGEMENT`) sur les mois passés avec reste.
- Rapport journalier : constitution d’écart de caisse sur un jour passé ; bilan annuel crédit avec **Dette globale** et **Dette réglée**.
- Inventaire : saisie du magasinier responsable lors du marquage en dette.

### Docs

- Guides « Dettes » gestionnaire, commercial et magasinier ; mises à jour stock commercial et inventaire. Index RAG et guide HTML régénérés.

## Frontend — [2.29.8] — 2026-10-12

### Changed

- Validation FIFO d'une réception : clic sur **Valider** ouvre un modal listant les articles avec prix éditables (préremplis catalogue). Succès → fermeture ; erreur → message dans le modal pour corriger et renvoyer. Page détail en lecture seule.

### Docs

- Guide gestionnaire stocks : validation via la fenêtre de confirmation des prix. Index RAG et guide HTML régénérés.

## Frontend — [2.29.7] — 2026-10-12

### Docs

- Guide gestionnaire : activation de la valorisation du stock magasin par lots via **Paramètres généraux** (un seul paramètre). Index RAG et guide HTML régénérés.

## Backend — [1.33.1] — 2026-10-12

### Fixed

- La permission de gestion des dettes est accordée aux comptes admin, super admin et gestionnaire déjà existants. Un administrateur peut constituer une dette sans attendre cette permission dans sa session.

## Backend — [1.33.0] — 2026-10-12

### Added

- Module dettes : tables `debt_document` / `debt_line` / `debt_settlement` / `debt_allocation`, API `/api/debts`, permission `ROLE_DEBT_MANAGEMENT` (gestionnaire, admin, super admin).
- Dette marchandise : `quantity_debt` / `debt_unit_price` sur le stock mensuel ; total dû = vendu + dette + restant ; blocage rattrapage et retour historique.
- Dette / avoir de caisse (jour et mois) avec ventes comptant et imputation automatique du surplus.
- Dette magasinier à la réconciliation d’inventaire (ajustement stock + pièce financière).
- Bilan annuel : `merchandiseDebtGlobalAmount` et `merchandiseDebtSettledAmount`.

## Backend — [1.32.0] — 2026-10-12

### Added

- `POST /api/v1/stock-receptions/{id}/validate` accepte un body de lignes (`unitPrice` / `packagePrice`). En FIFO, le prix envoyé est la source de vérité exacte (jamais écrasé par le catalogue) ; le catalogue ne sert que de filet si la ligne est absente.
- Enrichissement des lignes PENDING FIFO avec les prix catalogue pour le préremplissage UI.

### Changed

- À la validation FIFO, recalcul systématique de `totalAmount` avant création de la dépense.

## Backend — [1.31.0] — 2026-10-12

### Added

- Activation FIFO atomique : passer `ENABLED_FIFO_STOCK_VALUATION` à `true` crée, dans la même transaction, un lot d'ouverture égal au stock existant (sans modifier `stockQuantity`). Les réceptions suivantes s'ajoutent derrière ce premier lot.
- Listener synchrone sur `ParameterUpdatedEvent` : refus de la désactivation FIFO ; rollback du paramètre si un article en stock n'a pas de prix d'achat.
- Verrouillage de la ligne du paramètre au début des écritures stock (réceptions, livraisons, retours) pour attendre la fin de l'activation.

### Changed

- `ParameterService.create` / `update` sont transactionnels (common-securities), afin qu'un listener métier puisse annuler l'écriture du paramètre.
- Backfill FIFO : un lot `MIGRATION` par article en stock, plus de reconstitution depuis les réceptions passées.

## Frontend — [2.29.6] — 2026-10-09

### Added

- Annulation de ventes : cases à cocher et « Tout sélectionner » sur les ventes éligibles après simulation. On peut annuler une seule vente ou une partie du lot. Le bandeau de sélection, le bouton de confirmation, la boîte de confirmation et l’onglet **Impact stock** reprennent les ventes cochées.

### Docs

- Annulation de ventes déplacée du guide commercial vers le guide administrateur (nouvelle page « Annulation de ventes », avec le choix des ventes à annuler). Guide gestionnaire : section consultation de l'historique des annulations et des pièces d'audit. Index RAG Elykia IA et guide HTML régénérés.

## Backend — [1.30.2] — 2026-10-09

### Changed

- Annulation de ventes : la simulation renvoie les articles et quantités de chaque vente éligible, pour calculer l’impact stock des seules ventes sélectionnées.

## Frontend — [2.29.5] — 2026-10-08

### Changed
- Guide utilisateur : commande tontine depuis le catalogue (sans stock commercial préalable) ; remise conditionnée au stock tontine.

## Mobile — [2.33.5] — 2026-10-08

### Fixed
- Smoke e2e : la commande prend le premier article du catalogue, et ce même article est doté en stock tontine pour la remise. La recherche lit la valeur saisie dans le champ.

## Mobile — [2.33.4] — 2026-10-08

### Fixed
- Smoke e2e commande tontine : l'article commandé est celui déjà présent dans le stock tontine, pour que la remise envoie bien la livraison.

## Mobile — [2.33.3] — 2026-10-08

### Fixed
- Smoke e2e commande tontine : le catalogue mocké (`/articles/enabled/all`) n'efface plus les articles locaux.

## Mobile — [2.33.2] — 2026-10-08

### Fixed
- Compilation de l'écran livraison tontine : le défilement catalogue et stock accepte les deux sélecteurs.

## Mobile — [2.33.1] — 2026-10-08

### Fixed
- SonarCloud : await des logs de migration `v34` et réduction de duplication (panier livraison / smoke e2e).

## Mobile — [2.33.0] — 2026-10-08

### Added
- Commande tontine depuis le **catalogue général** (session ouverte), sans exiger de stock tontine commercial ; prix `sellingPrice` synchronisé localement.

### Changed
- Remise / livraison directe : reste basée sur le **stock tontine** du commercial, avec message explicite si stock insuffisant.

## Backend — [1.30.1] — 2026-10-08

### Changed
- Message d’erreur à la remise tontine : indique clairement un stock tontine insuffisant et invite à une demande de stock tontine.

## Frontend — [2.29.4] — 2026-10-07

### Changed
- Tontine fiche membre : **Préparer la Livraison** pendant la session ouverte ; **Marquer comme Livré** uniquement après clôture.

## Mobile — [2.32.0] — 2026-10-07

### Added
- Commande tontine autorisée pendant la session ouverte ; **Livraison directe** et **Marquer comme livré** disponibles seulement après clôture (boutons grisés sinon).

## Backend — [1.30.0] — 2026-10-07

### Changed
- `POST /tontines/deliveries` (commande) réservé à une session `ACTIVE` ; `distribute` et `deliver` réservés à une session `CLOSED`.

## Frontend — [2.29.3] — 2026-10-07

### Added

- Fiche membre tontine : colonne **Note** dans **Historique des montants de mise** (et dans les archives de reset global), et rappel **Note actuelle** en haut de la section.

## Frontend — [2.29.2] — 2026-10-05

### Fixed

- Filtre commercial : la liste des commerciaux s’ouvre contre le champ, y compris sur Recouvrements, au lieu de flotter sur le titre de la page.

## Frontend — [2.29.1] — 2026-10-05

### Fixed

- Liste crédits : badge carnet factorisé via `ng-template` pour réduire la duplication Sonar sur le nouveau code.

## Frontend — [2.29.0] — 2026-10-05

### Added

- Vérification de carnet sur les ventes à crédit : badge **Vérifié**, filtre recherche avancée, vérification unitaire et en masse (droit `ROLE_CREDIT_CARNET_VERIFY`).

## Mobile — [2.31.2] — 2026-10-05

### Fixed

- Sonar duplication (QG ≤ 3 %) : HTTP/pack/confirm helpers partagés, file crédit en composition, toggles RM unifiés.

## Mobile — [2.31.1] — 2026-10-05

### Fixed

- Sonar Quality Gate (PR vérification carnet crédit) : factorisation des files/sync/écriture RM offline, `crypto.getRandomValues` pour les `localId`, hydrate lazy (plus d’async dans le constructeur), `await` des logs migration v33.

## Mobile — [2.31.0] — 2026-10-05

### Added

- Shell chef de recouvrement : **Vérifier** / **Annuler** et badge **Vérifié** sur les retards crédit (dashboard et onglet Terrain), avec file offline et synchronisation.
- Fiche client commercial : badge **Vérifié** en lecture seule sur chaque carte crédit dont le carnet a été certifié.

## Backend — [1.29.5] — 2026-10-07

### Fixed

- Elykia IA : quand le fournisseur refuse les appels pour un problème de facturation (Vertex AI `PERMISSION_DENIED` « dunning »), le chat ne renvoie plus de 500. La question est enregistrée dans la discussion avec une réponse claire indiquant de la renvoyer une fois le service rétabli. L’échec est journalisé en `FAILED` (statistiques admin) avec la cause technique.

## Backend — [1.29.4] — 2026-10-07

### Fixed

- Tontine : la note saisie à l’inscription ou à la modification de mise d’un membre est maintenant enregistrée (membre et période de mise concernée) au lieu d’être ignorée ; une note vide ne remplace plus une note existante.
- Flyway `V012` : colonne `notes` sur l’historique de mise, et création de la table d’archive des mises (reset global), absente en production car seulement dans un script legacy.

## Backend — [1.29.3] — 2026-10-05

### Fixed

- Rapport journalier : script `db/business/rebuild_amount_to_deposit.sql` (hors Flyway, non rejoué au déploiement), exécuté en production le 2026-10-05. Le montant à verser de 212 jours est recalculé (avances + recouvrements + reliquat généré − reliquat utilisé + collectes tontine + solde des nouveaux comptes). Écart corrigé : COM001 +100, COM003 −494 000, COM005 +61 800, COM008 −9 150, COM010 −22 900, COM015 +495 000. Les versements ne changent pas. Le script d’alignement des collectes recalcule désormais ce montant dans le même passage.

## Backend — [1.29.2] — 2026-10-05

### Fixed

- Journal des collectes tontine : la liste, le nombre de mises et le total collecté ne retiennent que les collectes actives. Une collecte annulée ne s’ajoute plus aux indicateurs.
- Bilans annuels : script `db/business/reclass_credit_deposits_without_credit_sales.sql` (hors Flyway, non rejoué au déploiement), exécuté en production le 2026-10-05. Les versements crédit d’un commercial sans vente à crédit sur l’année sont reclassés en versement tontine. 2026 : COM002 (390 350), COM003 (5 643 400), COM011 (67 475). Le total remis au secrétaire ne change pas.

## Backend — [1.29.1] — 2026-10-05

### Fixed

- Factorisation `CarnetVerificationSupport` / `CarnetVerifiable` pour la vérification de carnet crédit et tontine (seuil Sonar duplication).

## Backend — [1.29.0] — 2026-10-05

### Added

- Vérification de carnet crédit : colonnes `carnet_verified` / `_at` / `_by`, permission `ROLE_CREDIT_CARNET_VERIFY` (chef de recouvrement, admin), endpoints `PATCH /credits/{id}/carnet-verification` et `POST /credits/carnet-verifications`, filtre liste, exposition dans les retards et le catalog IA.

## Docs & Infra

### Added

- **CI —** Déploiement manuel du site public (`www.amenouveve-yaveh.com`) depuis `main` : workflow `deploy-website.yml` (« Deploy website from main »). Il publie la dernière image du site construite sur `main`, sans redéployer l’application. Le chemin automatique reste le pipeline CD sur une branche `prod/**`.
- **CI —** Publication Play Store de l’espace client, workflow séparé `publish-customer-space-play.yml` : piste de test interne, bundle de la build prod uniquement. Un échec Play ne fait pas échouer le pipeline APK, MinIO ou web.
- Fiche Play Console **suppression de compte** : `customer-space/docs/PLAY_CONSOLE_ACCOUNT_DELETION.md` (URL `https://clients.amenouveve-yaveh.com/suppression-compte`, traitement e-mail).

- Guide chef de recouvrement (web / mobile) et guide commercial mobile : procédures et badge **Vérifié** pour la vérification de carnet crédit ; index RAG et HTML MkDocs régénérés.

### Changed

- **Deploy —** Promotion manuelle test → prod : case « Stop the test environment after a successful prod promote » (cochée par défaut). Décochée, l’environnement de test reste allumé après le déploiement en prod.

## Frontend — [2.27.1] — 2026-10-05

### Fixed

- Sous-menu **Commandes** sous **Services en ligne** : visible aussi pour les comptes administrateur (`ROLE_ADMIN`), aligné sur Inscriptions ; ouverture du sous-menu plus fiable.

## Backend — [1.27.3] — 2026-10-05

### Fixed

- Profils ADMIN et SUPER_ADMIN : attribution des permissions commandes (`ROLE_CONSULT_ORDER`, `ROLE_EDIT_ORDER`), y compris rattrapage au démarrage pour les comptes déjà créés.
## Frontend — [2.28.2] — 2026-10-05

### Fixed

- Liste paiements clients : cellules montant / référence / justificatif factorisées via `ng-template` pour passer le seuil Sonar de duplication sur nouveau code.

## Customer-space — [0.19.1] — 2026-11-28

### Changed

- **Alignement des tokens de marque (`customer-branding-palette.ts`) :** exposition des tokens sémantiques unifiés `--ely-*` (`--ely-color-primary`, `-hover`, `-subtle`, `-surface`, `-accent`) aux côtés des alias `--elyk-*` existants et reconnaissance du défaut `#0a2472` sans altérer le thème wireflow par défaut.

## Customer-space — [0.19.0] — 2026-11-24

### Added

- **Multi-sessions Tontine —** affichage du nom de session (`sessionName`) sur la liste, le bandeau et le détail tontine ; sélection de la session à rejoindre parmi `GET /api/customer/tontine/sessions` lorsque plusieurs sessions sont ouvertes simultanément, avec envoi de `sessionId` dans `POST /api/customer/tontine/join`.

## Customer-space — [0.18.0] — 2026-11-22

### Added

- **Charte graphique, nom & logo dynamiques (`CustomerBrandingService`, `customer-branding-palette.ts`) —** chargement initial via `APP_INITIALIZER` (`GET /api/public/company/branding`) avec cache 3 niveaux (`localStorage` `elykia_customer_company_branding_v1` anti-FOUC, revalidation HTTP `ETag` / `If-None-Match` → `304 Not Modified`, synchronisation cross-tab `storage`), mise à jour dynamique du `<title>` et du favicon, et projection harmonieuse des couleurs configurées sur les tokens `--elyk-*` et `--ion-color-primary*` (palette wireflow navy/gold conservée à l'identique par défaut).
- **Écrans raccordés —** splash screen (`AppComponent`), connexion mobile (`AuthPage`), connexion desktop (`AuthDesktopComponent`) et menu latéral desktop (`DesktopSidebarComponent`) affichent le nom de l'entreprise, le nom court et le logo personnalisé avec repli gracieux en cas d'erreur réseau.
- **Tests automatiques —** tests unitaires Jasmine (`customer-branding-palette.spec.ts`, `customer-branding.service.spec.ts` — 211/211 verts) et spec E2E Playwright (`e2e/specs/branding/company-branding.spec.ts` + mock par défaut dans `customer-auth.ts`).

## Customer-space — [0.17.4] — 2026-11-20

### Changed

- Le prix unitaire et le montant de ligne (catalogue, panier, détail d'un achat) suivent le nouveau paramètre **RESTRICT_CUSTOMER_SPACE_UNIT_PRICE_VISIBILITY**, distinct de celui des écrans de gestion.

## Customer-space — [0.17.3] — 2026-11-09

### Fixed

- Les tests de l’espace client démarrent sans `HttpClient` : le réglage des prix unitaires reste masqué tant que l’appel n’est pas disponible.

## Customer-space — [0.17.2] — 2026-11-09

### Changed

- Catalogue, panier et détail d’achat (téléphone et ordinateur) : le prix unitaire et le montant de ligne suivent le paramètre d’agence. Le total du panier et le montant de l’achat restent affichés. Le réglage est lu à l’ouverture, puis conservé 6 heures.

## Customer-space — [0.17.1] — 2026-10-24

### Changed

- L'écran Adhésions, le menu correspondant et le choix du type de crédit au panier n'apparaissent que si le remote config `dualCreditAuthorization` est activé.

## Customer-space — [0.17.0] — 2026-10-23

### Added

- Écran Mes adhésions : soldes, plafonds, et déclaration Mobile Money d'une souscription ou d'un ajout au solde.
- Panier : choix du type de crédit lorsque plusieurs adhésions sont actives.

## Customer-space — [0.16.0] — 2026-10-16

### Added

- Paiement d’une mise, d’une cotisation ou du premier dépôt de tontine depuis l’application : choix Mixx by Yas ou Flooz, affichage des frais de retrait, des frais du réseau et du total prélevé, puis confirmation sur le téléphone.

## Customer-space — [0.15.0] — 2026-10-16

### Added

- Catalogue Commander : chaque produit affiche sa photo lorsqu'elle est disponible, sur téléphone et sur ordinateur.

## Customer-space — [0.14.2] — 2026-10-16

### Added

- Inscription : si la zone n’est pas dans la liste, **AUTRES (à préciser)** ouvre le champ **Précisez votre zone**. Le nom est transmis avec le dossier.

### Docs

- Guide espace client : choix **AUTRES (à préciser)** à l’inscription. Index RAG et guide HTML régénérés.

## Customer-space — [0.14.1] — 2026-10-16

### Changed

- Écran **Code PIN** : le lien **Code PIN oublié ?** est gris, sans soulignement.

## Customer-space — [0.14.0] — 2026-10-16

### Added

- Écran **Code PIN** : lien **Code PIN oublié ?**, code reçu par SMS, puis nouveau code PIN à confirmer avant l’ouverture de l’espace.

## Customer-space — [0.13.6] — 2026-10-06

### Added

- Page publique **Demander la suppression du compte** (`/suppression-compte`) : bouton d’envoi vers `support@optimizesolux.com`, délai de 30 jours, liens depuis la connexion, **Mon profil** et les règles de confidentialité.

## Customer-space — [0.13.5] — 2026-10-06

### Added

- Page publique **Règles de confidentialité** à l’adresse `/confidentialite` (`support@optimizesolux.com`).

## Customer-space — [0.13.4] — 2026-10-06

### Changed

- Inscription et captures : si une autorisation du téléphone (position, appareil photo, photos) n’est pas accordée, une fenêtre invite à l’accorder ou à ouvrir les paramètres de l’application.
- Inscription : si le GPS du téléphone est désactivé, une fenêtre **Activez le GPS** ouvre les paramètres de localisation, à la place du message affiché sur le formulaire.

## Customer-space — [0.13.3] — 2026-10-05

### Fixed

- E2E : mock justificatif factorisé (`tryFulfillPaymentProofRoute`) pour supprimer la duplication Sonar entre fixtures login et inscription.

## Frontend — [2.28.1] — 2026-10-05

### Fixed

- Aperçu PDF des justificatifs : annotation Sonar `NOSONAR` sur `bypassSecurityTrustResourceUrl` pour les blob URLs issus du flux API authentifié (aligné sur le pattern photos client).

## Frontend — [2.28.0] — 2026-10-05

### Added

- Déclarations de paiement : colonne **Justificatif** (Agrandir) sur les onglets crédit et tontine, avec aperçu image ou PDF et pastilles « Référence différente » / « Justificatif déjà utilisé ».
- Inscriptions clients : bouton **Voir le justificatif** sur le dépôt initial lorsqu’une preuve est jointe.

## Backend — [1.28.2] — 2026-10-05

### Fixed

- Couverture JaCoCo du package OCR (`PdfProofTextService`, `TesseractCliOcrEngine`) pour passer le seuil service par package (≥ 30 %).

## Backend — [1.28.1] — 2026-10-05

### Fixed

- Tests unitaires admin / onboarding : mock `PaymentProofService` manquant après injection du service de justificatifs (`ClientRegistrationAdminServiceTest`, `CustomerMobileMoneySubmissionAdminServiceTest`, `CustomerOnboardingServiceTest`).

## Backend — [1.28.0] — 2026-10-05

### Added

- Justificatifs de paiement Mobile Money : upload multipart `POST /api/customer/payment-proofs`, stockage MinIO (`payment-proofs/…`), OCR Tesseract (CLI dans l’image Docker) pour proposer la référence, rattachement aux déclarations crédit / tontine / dépôt initial.
- Endpoints admin de lecture du justificatif (`…/proof`) et indicateurs OCR / doublon sur les DTO de liste.
- Migration `V010__customer_payment_proof.sql` et purge des preuves non rattachées après 24 h.
- Flag `elykia.payment-proof.required` (désactivé par défaut pour compatibilité APK).

## Customer-space — [0.13.2] — 2026-10-05

### Fixed

- E2E Playwright : mock `POST /payment-proofs` et upload du justificatif avant soumission (paiement crédit, tontine, dépôt initial) — le submit restait désactivé sans preuve.

## Customer-space — [0.13.1] — 2026-10-05

### Fixed

- Sélecteur de justificatif : association `label`/`id` sur les champs fichier cachés (accessibilité Sonar).

## Customer-space — [0.13.0] — 2026-10-05

### Added

- Bloc **Justificatif du transfert** (capture ou PDF) en tête des formulaires de déclaration : crédit, cotisation tontine, adhésion tontine, dépôt initial.
- Pré-remplissage automatique de la référence (modifiable) après lecture OCR côté serveur ; compression des images avant envoi multipart.

## Docs & Infra — 2026-10-05

### Changed

- **Docs —** Guides client / gestionnaire : justificatif de paiement (dépôt initial, Agrandir, pastilles) ; index Elykia IA et guide HTML du frontend régénérés après fusion avec `main`.

## Frontend — [2.27.0] — 2026-10-02

### Added

- Sous-menu **Commandes** sous **Services en ligne** (`/orders/online`) : liste dédiée aux commandes passées depuis l’Espace Client.
- Action réutilisable **Faire une demande de stock** (détail unitaire et multi-sélection) sur la page Commandes et sur Commandes en ligne, avec récapitulatif par commercial.
- Badge **En ligne** et référence de demande de stock liée sur la liste des commandes ; mention **Commandes liées** sur les demandes de sortie.

### Changed

- Libellés adaptés sur les commandes en ligne : Valider / Validée, Marquer comme livrée / Livrée.

## Backend — [1.27.2] — 2026-10-03

### Fixed

- Réceptions de stock (mode legacy) : à la validation, valorisation des lignes et du montant total avec le prix d’achat catalogue du jour (et non le snapshot figé à la création) ; le catalogue n’est plus réécrit par la réception.

## Backend — [1.27.1] — 2026-10-03

### Fixed

- Rapport journalier : une adhésion tontine, y compris l’auto-inscription depuis l’Espace Client, est comptée dans le rapport du commercial tontine du client et non plus dans celui de l’auteur de la saisie (plus de rapport créé au nom d’un client).
- Inscription tontine refusée si le client n’a pas de commercial tontine, avec le message « Le client n'a pas de commercial tontine associé : impossible d'enregistrer l'adhésion. » (même règle que pour les collectes).

## Docs & Infra — 2026-10-03

### Changed

- **Docs —** Guide gestionnaire (stocks & ventes) : le montant d’une réception validée suit le prix d’achat catalogue en vigueur à la validation ; index Elykia IA et guide HTML du frontend régénérés.
- **Docs —** Guide commercial (tontine web et application mobile) : commercial tontine obligatoire pour inscrire un membre, et adhésion comptée dans le rapport journalier du commercial tontine ; index Elykia IA et guide HTML du frontend régénérés.

## Backend — [1.27.0] — 2026-10-02

### Added

- Colonne `orders.source` (`STAFF` / `CUSTOMER_SPACE`) avec backfill depuis `customer_user_mapping` ; filtre `source` sur `GET /api/v1/orders` et `/kpis`.
- Table `stock_request_order` et endpoint `POST /api/stock-requests/from-orders` : création de demandes de sortie regroupées par commercial à partir d’une ou plusieurs commandes.
- Validation d’une demande de stock liée : les commandes encore `PENDING` passent automatiquement à `ACCEPTED` ; copie des liens sur reliquat de livraison partielle.

### Fixed

- Dépendance circulaire Spring entre `StockRequestService` et `OrderStockRequestService` : extraction de `StockRequestOrderLinkService` pour la copie / résolution des liens commande ↔ demande.

## Docs & Infra — 2026-10-02

### Fixed

- SonarCloud : exclusion de `frontend/src/user-guide/**` (site MkDocs généré) de l’analyse et du CPD — le HTML dupliqué entre profils / print_versions ne fait plus échouer la quality gate « Duplication on New Code ».

## Frontend — [2.26.6] — 2026-10-02

### Fixed

- Liste des paiements clients (Mobile Money) : les boutons **Valider** / **Rejeter** sont désactivés pendant le traitement pour empêcher un double clic ; la déclaration validée ou rejetée disparaît immédiatement de la liste (crédit et tontine).

## Frontend — [2.26.5] — 2026-10-02

### Fixed

- Sélecteur de client (création de compte, crédits, tontine, commandes…) : seuls les clients déjà **validés** sont proposés ; un client encore en attente d’inscription n’apparaît plus dans la recherche.

## Backend — [1.26.3] — 2026-10-02

### Added

- Paramètre optionnel `activeOnly` sur `GET /api/v1/clients`, `POST /api/v1/clients/elasticsearch` et `GET /api/v1/clients/by-commercial/{commercial}` pour ne retourner que les clients au statut d’activation `ACTIVE`.

### Fixed

- Création / synchronisation / modification de compte : refus si le client n’est pas encore validé (`PENDING` ou `REJECTED`), avec un message explicite.

## Customer-space — [0.12.3] — 2026-10-04

### Changed

- Conditions d’utilisation : le texte affiché à l’inscription est inchangé. Il est rangé en un seul bloc pour ne plus être lu comme du code répété.

## Customer-space — [0.12.2] — 2026-10-04

### Changed

- Inscription : l’écran d’acceptation des conditions est le même composant sur téléphone et sur ordinateur.

## Customer-space — [0.12.1] — 2026-10-04

### Changed

- Conditions d’utilisation à l’inscription : le client s’engage de bonne foi à respecter les contrats de crédit de ses achats, à payer les échéances à la date prévue, et à ne pas causer de préjudice financier à AMENOUVEVE-YAVEH. Le manquement peut entraîner le refus de nouveaux achats, la suspension de l’espace et le recouvrement des sommes dues.

## Customer-space — [0.12.0] — 2026-10-04

### Added

- Inscription : lorsqu’un numéro n’est pas encore celui d’un client, un écran demande d’accepter les conditions d’utilisation avant l’envoi du SMS. **Retour**, à côté de **Continuer**, ramène à la saisie du numéro. Les conditions sont consultables depuis **Lire les conditions d’utilisation**.

### Changed

- Écran de connexion : le titre est **Bienvenue** à la première ouverture sur l’appareil ou le navigateur, et **Bon retour !** lorsqu’une visite précédente est déjà enregistrée.

### Fixed

- APK Android : le manifeste utilisé pour le build déclare les permissions de localisation, afin que l’inscription puisse demander la position du téléphone.

## Customer-space — [0.11.3] — 2026-10-02

### Fixed

- Tests AuthPage : la session en mémoire est bien vidée entre les cas (plus de faux positif sur le reset du wizard après login).

## Customer-space — [0.11.2] — 2026-10-02

### Fixed

- Desktop : les pages (tableau de bord, achats, tontines, catalogue, profil…) sont à nouveau défilables ; le panneau latéral « Récapitulatif » peut rester collé pendant le scroll.
- Inscription tontine (desktop) : l’estimation du récapitulatif tient compte de la date du jour et de la fin de session (même logique que le carnet de mises mensuelles), au lieu d’afficher toujours une année complète.
- Détail tontine (desktop) : le carnet et la progression utilisent le nombre réel de mois du membre, et non un fixe « 10 mois ».

## Docs & Infra — 2026-10-02 (relance stack test)

### Added

- **Deploy —** `redeploy-stack.sh [-fu] <env>` relance en une commande toutes les stacks d’un environnement (principale, espace client web, site) avec les images déjà enregistrées dans `/opt/elykia/<env>/.env` — à utiliser après l’arrêt de la stack test par la promotion prod, qui laissait l’espace client web test hors ligne.

### Changed

- **Deploy —** `deploy-website.sh` enregistre `WEBSITE_IMAGE` dans le `.env` de l’environnement pour que le site puisse être relancé sans la CI.
- **CI/CD —** l’étape « Stop test stack after promote » affiche la commande de relance de la stack test.
- **Docs —** `deploy/EXPLOITATION.md` : composition d’un environnement (stacks principale, espace client web, site), relance complète via `redeploy-stack.sh`, arrêt et démarrage de l’espace client web seul ; les commandes `docker compose` existantes sont signalées comme limitées à la stack principale.

### Security

- **Deploy —** `redeploy-stack.sh -fu` télécharge les scripts en HTTPS forcé (`--proto '=https' --tlsv1.2`), sans redirection vers HTTP.

## Frontend — [2.26.4] — 2026-10-01

### Fixed

- Tableau de bord tontine : les KPI et la liste des membres se rechargent correctement quand un gestionnaire (ou tout profil sans portefeuille) sélectionne un commercial — les requêtes en vol non filtrées ne peuvent plus écraser le filtre actif.

## Backend — [1.26.2] — 2026-10-01

### Fixed

- Stats session tontine filtrées par commercial : agrégats dédiés (`tontineCollector = :commercial`) au lieu du motif `IS NULL OR`, pour garantir le filtrage côté SQL.

## Customer-space — [0.11.1] — 2026-10-01

### Fixed

- Écran téléphone (connexion et inscription, mobile et desktop) : seul un numéro mobile togolais est accepté (8 chiffres, préfixes 90-93, 96-99, 70, 71, 78, 79, avec ou sans +228). Sinon le message « Veuillez saisir un numéro togolais valide. » s’affiche sous le champ et **Continuer** reste inactif. Exemple de saisie corrigé en « 90 XX XX XX ».

## Customer-space — [0.11.0] — 2026-10-01

### Added

- Centre de **notifications** (récupéré de PR #118/#119, jamais arrivé sur `main`) : cloche avec badge non-lus sur **Accueil** et **Profil**, page liste, marquage lu / tout lu, deep-links ; polling du badge toutes les 60 s + refresh à l’entrée Accueil.
- Desktop : entrée **Notifications** dans la barre latérale avec badge non-lus (`9+` au-delà de 9).
- Inscription : capture GPS automatique (latitude, longitude, lien Maps) et validation qu’un visage est présent sur la photo de profil (ML Kit, natif).

### Changed

- Inscription : sélecteur photo de profil soigné ; type et numéro de pièce saisis uniquement dans **Mon dossier** (mobile et desktop) ; erreur d’âge mineur (< 18 ans) affichée dès la saisie de la date de naissance.
- Accueil / Mon dossier : rechargement du statut d’activation à chaque entrée d’écran, pour faire disparaître le bandeau « compte en attente » dès la validation agence.

### Fixed

- Accessibilité : `aria-label` sur les inputs fichier photo (inscription / pièce), le type et le numéro de pièce (**Mon dossier**, mobile et desktop).
- E2E : `data-testid` `e2e-onboarding-card-type` / `e2e-onboarding-card-id` rétablis sur **Mon dossier** (parcours inscription → pièce → dépôt).

## Backend — [1.26.1] — 2026-10-01

### Fixed

- Espace client : `check-phone`, `login`, `send-otp`, `verify-otp`, `setup-pin` et `register` refusent tout numéro qui n’est pas un mobile togolais (8 chiffres, préfixes 90-93, 96-99, 70, 71, 78, 79) avec le message « Veuillez saisir un numéro togolais valide. ». Aucun SMS OTP n’est envoyé vers un numéro invalide (`PhoneNormalizer.requireTogoMobile`).

## Backend — [1.26.0] — 2026-10-01

### Added

- `POST /api/v1/clients/photos/urls` : URL MinIO signées (courte durée) pour photos de profil et de pièce, en lot (max 200). Contrôle portefeuille pour les commerciaux ; accès global pour le staff. Marqueur `legacy` si la photo n’est encore que dans PhotoStore.

## Frontend — [2.26.3] — 2026-10-01

### Fixed

- E2E smoke `client-registrations.spec.ts` : mock de `POST /api/v1/clients/photos/urls` (URL signées) ; sans lui, la photo de profil retombait sur les initiales et le bouton « Agrandir la photo de profil » n’existait plus, ce qui faisait échouer le test depuis la 2.26.1.

## Frontend — [2.26.2] — 2026-10-01

### Changed

- Menu latéral : nouveau menu dépliable **Administration**, placé en dernier dans la section Menu, qui regroupe **Audit**, **Utilisateurs** et **Sécurité** (Profils, Permissions). Il s’affiche dès qu’au moins un de ces sous-menus est autorisé et reste ouvert sur les écrans concernés ; **Utilisateurs** reste surligné sur les écrans d’ajout, de modification et de détail.
- Guide utilisateur : nouveau **Guide Administrateur** (`user-guide/docs/admin/`) décrivant le menu **Administration** ; la page **Journal espace client (Audit)** y est déplacée depuis le guide gestionnaire. Le guide gestionnaire (et sa version imprimable) ne mentionne plus Audit, Utilisateurs ni Sécurité. Index RAG Elykia IA régénéré (sections `admin` taguées rôle `admin`).
- Guide HTML servi par l’application (`frontend/src/user-guide/`) régénéré depuis MkDocs : il inclut désormais le guide administrateur, le guide espace client et la page inscriptions clients.
- Règles Cursor `update-user-guide-on-ui-or-business-change` et `user-guide-rag-index-sync` : toute modification de `user-guide/` impose de régénérer `frontend/src/user-guide/` dans la même tâche (`python -m mkdocs build -f user-guide/mkdocs.yml -d ../frontend/src/user-guide`).

## Frontend — [2.26.1] — 2026-10-01

### Fixed

- Inscriptions clients : si la photo de profil ou de pièce est injoignable, bascule sur l’URL suivante puis affichage des **initiales** (ou absence de vignette pièce) au lieu d’une image cassée.
- Photos clients (inscriptions + fiche client) : chargement via URL MinIO signées (`ClientPhotoUrlService`) ; plus de lecture anonyme sur le bucket privé ; repli PhotoStore isolé et transitoire.

## Mobile — [2.30.7] — 2026-10-01

### Fixed

- Sync photos : téléchargement des miniatures via URL MinIO signées (lots), puis stockage local ; affichage local d’abord (plus d’URL MinIO brutes).
- Avatars chef de recouvrement : miniatures signées en lot ; repli sur les initiales.

## Docs & Infra — 2026-10-01 (photos MinIO privées)

- Bucket clients reste privé ; lecture via URL présignées signées contre `MINIO_PUBLIC_URL` (hôte Traefik).
- Config `elykia.photos.presign-expiry-minutes` (défaut 60).

## Backend — [1.25.0] — 2026-10-01

### Added

- Notifications client (récupéré de PR #118/#119) : table `customer_notification` (migration renumérotée **V008**), API `/api/customer/notifications` (liste, unread-count, read, read-all).
- Hooks BO vers notifications : activation / refus inscription, validation / refus paiements crédit & tontine, changement de statut commande.
- Inscription espace client : persistance optionnelle de `latitude` / `longitude` / `mll` ; DTO inscriptions BO avec `profilPhotoThumbUrl` / `cardPhotoThumbUrl`.
- Profil `francis` : Notification Hub activé en local ; message explicite si le hub répond 404 sur `/v1/otp/*`.

### Changed

- Inscription espace client : `cardType` / `cardID` optionnels (renseignés à l’onboarding) ; âge minimum **18 ans**.
- Activation inscription BO : `tontineCollector` obligatoire et compte toujours créé **ACTIF**, même avec solde 0.

## Frontend — [2.26.0] — 2026-10-01

### Changed

- Menu latéral (récupéré de PR #118/#119) : groupe **Services en ligne** avec sous-menus **Inscriptions** et **Paiements** ; `/client-registrations` n’active plus le menu **Clients**.
- Inscriptions clients : avatar (photo ou initiales) en liste et détail, pièce en vignette avec aperçu **Agrandir** au clic, pagination visible (20 / page), **Valider l’inscription** actif seulement si commercial crédit et tontine sont choisis.
- Liste des comptes : détail en panneau latéral (l’ancienne page détail redirige vers la liste).
- Domaine **Comptes** migré en lazy-loading (`AccountModule`) : nouvelles URLs `/account/list`, `/account/add`, `/account/add/:id`, `/account/details/:id` (remplacent `/accountlist`, `/account-add`, `/accountdetails/:id`) ; sidebar et liens internes mis à jour.

### Fixed

- Liste des comptes : le fil d’Ariane renvoie vers le tableau de bord (`/home`).

## Docs & Infra — 2026-10-01 (récupération PR #118/#119)

- Cause : PR #118 et #119 avaient été mergées dans `cursor/client-self-registration-1ece` **après** le merge de PR #117 dans `main` ; leur contenu n’a jamais été déployé. Merge de récupération dans `main` avec résolution des conflits.
- Guide utilisateur : section **Espace client** (notifications), **Services en ligne** côté gestionnaire ; index RAG régénéré.
- Schema catalog IA : table `customer_notification` ajoutée.

## Frontend — [2.25.2] — 2026-10-01

### Fixed

- Tableau de bord tontine : les KPI se recalculent lorsque le filtre commercial change (et restent bornés au portefeuille pour un commercial connecté).
- Filtres de la liste des membres tontine : mémorisation par utilisateur dans le navigateur jusqu’à **Effacer**, y compris après déconnexion (`elykia.prefs.*`).

## Backend — [1.24.1] — 2026-10-01

### Fixed

- `GET /api/v1/tontines/sessions/{id}/stats` : paramètre optionnel `commercial` pour aligner les statistiques sur le filtre du dashboard ; un promoteur est forcé sur son propre username.

## Frontend — [2.25.1] — 2026-09-29

### Fixed

- Audit : association `label`/`for` + `id` sur tous les champs de filtre (Sonar `Web:InputWithoutLabelCheck`, Reliability Rating New Code).

## Frontend — [2.25.0] — 2026-09-29

### Added

- Module **Audit** (`/audit`) : journal espace client avec KPI, filtres avancés, presets ops, drawer détail, timeline de session et export CSV, réservé à `ROLE_AUDIT`.

## Customer-space — [0.10.2] — 2026-09-29

### Fixed

- Connexion desktop : le panneau bleu de gauche occupe de nouveau toute la hauteur de l’écran (régression 0.10.0) ; l’inscription reste défilable avec le panneau étiré sur toute la hauteur du formulaire.
- Décors d’en-tête : `header-ribbons` et `header-grid` étaient des PNG nommés `.svg`, donc non affichés (icône d’image cassée sur la connexion desktop). Renommés en `.png` et références mises à jour ; opacité du décor réduite sur le panneau de connexion desktop pour garder les textes lisibles.

## Customer-space — [0.10.1] — 2026-09-29

### Fixed

- Sélecteur de localité : association `label`/`for` + `id` sur le champ de recherche (Sonar `Web:InputWithoutLabelCheck`, Reliability Rating New Code).

## Customer-space — [0.10.0] — 2026-09-29

### Added

- Auth OTP : affichage de la **référence** renvoyée par le Notification Hub ; bouton **Renvoyer le code** (délai 60 s) ; message après renvoi indiquant que seul le dernier code est valide.
- Inscription : sélecteur **Ma zone (Localités)** (`ElykLocalityPickerComponent`) avec recherche, liste fournie par `GET /api/customer/auth/localities`.
- Message d’accueil : « Pas encore de compte ? Saisissez simplement votre numéro de téléphone et laissez-vous guider. »

### Fixed

- Desktop : formulaire d’inscription défilable (`ion-content` autour de `app-auth-desktop`).

## Backend — [1.24.0] — 2026-09-29

### Added

- OTP espace client : propagation du champ `reference` de la réponse Notification Hub vers `CustomerOtpSendResponse`.
- `GET /api/customer/auth/localities` : liste publique des localités triée par nom.
- Inscription : refus si `quarter` n’est pas une localité existante (« Veuillez choisir votre zone dans la liste. »).

## Backend — [1.23.0] — 2026-09-29

### Added

- Permission `ROLE_AUDIT` (YAML + Flyway V007) attribuée par défaut aux profils SUPER_ADMIN et ADMIN.
- API admin journal d’activité enrichie : filtres (catégorie, type, source, plateforme, version, HTTP, texte, outcome), `/summary` KPI et `/sessions/{sessionId}` timeline, protégés par `@PreAuthorize(ROLE_AUDIT)`.
- Indexes de performance sur `customer_activity_log` pour les filtres d’audit.

## Docs & Infra — 2026-09-29 (auth espace client 0.10)

### Added

- Guide client **Connexion** : référence OTP / renvoi, Ma zone (Localités), nouveau message d’accueil ; index RAG synchronisé.
- Patch Notification Hub (référence OTP 4 car. dans SMS + API) exporté sous `.cursor/plans/` (à pousser sur `AQUILA04/notification-hub` — droits bot insuffisants depuis cet agent).

## Docs & Infra — 2026-09-29 (module Audit)

### Added

- Guide manager **Journal espace client (Audit)** + index RAG synchronisé.

## Docs & Infra — 2026-09-29

### Added

- **Deploy —** OTP SMS de l’espace client via Notification Hub : variables `NOTIFICATION_HUB_*` transmises au backend dans `docker-compose.{test,prod}.yml` (hub interne `http://notification-hub-prod-api-1:8088`, OAuth2 client credentials, client Keycloak `elykia` du realm `notification-hub` provisionné par `optimize-common-infra`). Activation par le `.env` du VPS (`NOTIFICATION_HUB_ENABLED=true` + `NOTIFICATION_HUB_CLIENT_SECRET`, jamais commité) ; test = `NOTIFICATION_HUB_ENVIRONMENT=test` par défaut (aucun SMS réel, copie email `sms@optimizesolux.com`), prod = environnement dérivé du profil (SMS réel). Documenté dans `.env.contabo.*.example`.
- **Deploy —** espace client web sur Contabo derrière le Traefik partagé (OCI, réseau `traefik-public`) : `docker-compose.customer-space-{test,prod}.yml` (`clients-test.amenouveve-yaveh.com` / `clients.amenouveve-yaveh.com`) et `deploy-customer-space.sh <env> [image]` (URL d’API issue du secret CI, persistance dans le `.env`, trace de release). Documentation DNS Cloudflare dans `deploy/README.md`.
- **CI/CD —** `build-customer-space-apk.yml` construit l’image web `elykia-customer-space:<sha>` sur le même commit que l’APK et la déploie en test / prod (promotion réutilisant l’image du SHA promu) avec `TEST_API_URL` / `PROD_API_URL` ; l’arrêt de la stack test lors d’une promotion arrête aussi l’espace client web test.
- **CI/CD —** APK test / prod : contrôle avant build (ligne `apiUrl` remplacée par l’URL de la cible) et après build (URL présente dans le bundle, `assets/env.js` aligné) via `.github/scripts/verify-customer-space-api-url.sh` ; configuration Firebase injectée avant la compilation.
- **CI —** `ci.yml` publie enfin l’image `elykia-website:<sha>` (job `build-website`, inclus dans le deploy gate) : le CD redéploie le site vitrine quand `website/` change.
- **Website —** bouton « Espace client » (en-tête, menu mobile, pied de page) vers la connexion de l’espace client web ; les CTA « Commander » ouvrent le catalogue de l’espace client (URL configurable par `CUSTOMER_SPACE_URL`, `js/config.js` servi sans cache).

### Fixed

- **Website —** premier healthcheck après 2 s (`--start-interval=2s`) pour limiter la coupure Traefik à chaque déploiement.
- **Website —** healthcheck de l’image sur `http://127.0.0.1/` (même cause que l’espace client web : `localhost` en IPv6 → conteneur « unhealthy », ignoré par Traefik).

### Changed

- **Deploy —** CORS backend : origine de l’espace client web ajoutée aux valeurs par défaut et ajoutée automatiquement à `SECURITY_ALLOWED_ORIGINS` du `.env` par `deploy.sh` (`CUSTOMER_SPACE_HOSTNAME`).

### Fixed

- **Deploy —** backups DB automatiques (cron `deploy`) à nouveau fonctionnels après chaque CD : `deploy.sh` ne remet plus `/opt/elykia/<env>/.env` en `600` root-only mais en `640` groupe `deploy` (le `chmod 600` à chaque déploiement cassait `db_backup.sh` avec `Permission denied` → plus d’upload Google Drive depuis le 26/09). Même règle dans `migrate-do-to-contabo.sh` ; `lib/stack.sh` affiche un message explicite si le `.env` n’est pas lisible.

## Customer-space — [0.9.3] — 2026-09-29

### Fixed

- `apply-firebase-config.mjs` : le secret `CUSTOMER_SPACE_FIREBASE_WEB_CONFIG` est validé (`apiKey`, `authDomain`, `projectId`, `storageBucket`, `messagingSenderId`, `appId`) ; un JSON mal formé fait échouer le build au lieu d’embarquer des valeurs `"undefined"` (erreur Remote Config « API key not valid » sur la version web).

## Customer-space — [0.9.2] — 2026-09-29

### Fixed

- Image web : premier healthcheck après 2 s (`--start-interval=2s`) au lieu de 30 s. Traefik ne route qu’un conteneur « healthy » ; chaque déploiement provoquait jusqu’à ~30 s de 404 (CSS servi en `text/plain`, favicons introuvables).

## Customer-space — [0.9.1] — 2026-09-29

### Fixed

- Image web : healthcheck sur `http://127.0.0.1/` au lieu de `localhost` (résolu en IPv6 `[::1]` alors que nginx n’écoute qu’en IPv4). Le conteneur restait « unhealthy », Traefik ne créait pas le routeur et `clients-test.amenouveve-yaveh.com` répondait « 404 page not found ».

## Customer-space — [0.9.0] — 2026-09-29

### Added

- Version web servie par nginx (`Dockerfile`, `nginx.conf` avec retour sur `index.html` pour les routes, `docker-entrypoint.sh`) : l’URL d’API est injectée au démarrage du conteneur dans `assets/env.js` (`CUSTOMER_SPACE_API_URL`).
- Retour à la page demandée après connexion (`returnUrl`) : un lien vers le catalogue ouvert sans session revient au catalogue une fois connecté (URL interne uniquement, jamais vers `/auth`).

### Changed

- `environment.prod.ts` : URL d’API résolue depuis la configuration runtime (`resolveRuntimeApiUrl`) avec repli sur la prod ; ligne `apiUrl` unique conservée pour le remplacement lors du build APK.

## Customer-space — [0.8.2] — 2026-09-29

### Security

- Génération d'UUID de corrélation (`deviceId` / `sessionId` / `eventId`) via Web Crypto uniquement (`randomUUID` / `getRandomValues`), sans repli `Math.random` (Sonar `typescript:S2245`).
- Base URL factice de normalisation des chemins HTTP passée en `https://local.invalid` (Sonar `typescript:S5332`).

## Customer-space — [0.8.1] — 2026-09-29

### Fixed

- Tests unitaires : `UserJournalService` n'exige plus `HttpBackend` au constructeur (résolution lazy au flush), ce qui corrige NG0201 sur les specs pages/services.

## Customer-space — [0.8.0] — 2026-09-29

### Added

- Intégration Firebase Crashlytics (APK) et Analytics (APK + web) avec journal d'actions utilisateur (file persistante, lots vers `/api/customer/auth/activity-logs`).
- Corrélation `deviceId` / `sessionId` / `clientId`, ErrorHandler global, interception HTTP des erreurs et fil d'Ariane de navigation.

## Backend — [1.22.0] — 2026-09-29

### Added

- Table `customer_activity_log` (Flyway V006), ingestion client anti-usurpation, événements serveur d'auth, API admin de consultation, purge planifiée et entrée schema-catalog IA.

## Docs & Infra — 2026-09-29 (télémétrie Espace Client)

### Changed

- **CI / Customer-space —** câblage Gradle Crashlytics (`configure-android-firebase.sh`) dans le build APK release et le job debug ; validation pipeline mise à jour.

## Customer-space — [0.7.2] — 2026-09-29

### Fixed

- Quality Gate SonarCloud : suppression du fichier SCSS inutilisé `_breakpoints.scss` (bugs `css:S8776` « Missing scoping root » → Reliability Rating C).

## Customer-space — [0.7.1] — 2026-09-29

### Fixed

- Tests unitaires `AppComponent` : mock de `session$` / `LayoutService` après l’abonnement sidebar desktop (échec CI `session$.subscribe`).
- Tests unitaires `AuthPage` / `TontineJoinPage` : layout forcé mobile et `Router.events` pour `NavController` (viewport CI large).

## Customer-space — [0.7.0] — 2026-09-29

### Added

- Expérience desktop web dédiée (≥ 1024px) : barre latérale, pages multi-colonnes, tableaux et panneaux sticky pour tous les écrans (auth, dashboard, achats, catalogue, panier, tontine, profil).
- `LayoutService` : activation desktop uniquement sur plateforme web (les apps Android / iOS restent en layout mobile).
- Composants partagés `app-elyk-desktop-page`, `app-elyk-kpi-card`, styles `.elyk-table` / `.elyk-aside-sticky`.
- Projet Playwright **Desktop Chrome** et suite `e2e/specs/desktop/`.

### Changed

- Web étroit (< 1024px) : contenu mobile centré (max-width 640px) pour éviter l’étirement plein écran.
- Profil web : le bouton de mise à jour in-app (Android) est masqué.
- Guide utilisateur Espace Client : sections « Sur ordinateur » (connexion, achats/commandes, tontine) ; index RAG synchronisé.

## Customer-space — [0.6.12] — 2026-09-28

### Fixed

- Pipeline APK : application des icônes launcher sans `ffmpeg` en CI (pack `resources/android-icons/` pré-généré).

## Customer-space — [0.6.11] — 2026-09-28

### Changed

- Icône launcher Android (APK) générée depuis `resources/icon.png` (1024×1024) à chaque build CI / release.
- Favicon / apple-touch-icon alignés sur le même logo ELYKIA.

## Customer-space — [0.6.10] — 2026-09-28

### Changed

- Favicon et apple-touch-icon remplacés par le logo ELYKIA (or / bleu).

## Customer-space — [0.6.9] — 2026-09-28

### Changed

- Header **Connexion** : branding AMENOUVEVE-YAVEH / Elykia / Espace Client (hiérarchie visuelle entreprise > app > module).

## Customer-space — [0.6.8] — 2026-09-28

### Changed

- Écran **Connexion** aligné maquette S-02 (Type A) : header navy + rubans, carte overlap, champs outlined, CTA navy, titre « Bon retour ! ».

## Customer-space — [0.6.7] — 2026-09-28

### Added

- FAB **Payer une mise** sur **Détail de l'achat** et **Suivi des mises** (y compris timeline vide).

### Changed

- Statut crédit **INPROGRESS** affiché **EN COURS** ; filtre liste **En cours** / **Terminés**.

## Backend — [1.21.3] — 2026-09-28

### Fixed

- API customer : statut crédit `INPROGRESS` exposé tel quel (plus mappé en `VALIDE`) pour l'affichage **EN COURS**.

## Backend — [1.21.2] — 2026-09-28

### Fixed

- Validation d'une déclaration de paiement crédit Espace Client : crée désormais un **recouvrement** (`credit_timeline`) et met à jour le solde / rapport journalier (comme les cotisations tontine). Colonnes `validated_by`, `validated_at`, `credit_timeline_id`.

## Customer-space — [0.6.6] — 2026-09-28

### Fixed

- Budget styles composants : panier sous le seuil CI ; empty-state / body Type C partagés en global ; seuils `anyComponentStyle` alignés sur Type C.

## Customer-space — [0.6.5] — 2026-09-28

### Fixed

- Catalogue : libellé accessible associé au champ de recherche (Sonar Web:S6853).

## Customer-space — [0.6.4] — 2026-09-28

### Changed

- **Mon panier** : lignes avec vignette, prix gold Playfair, résumé de commande, bandeau info crédit et actions supprimer / vider.
- **Mes achats** : cartes enrichies (icône, montant Playfair, progression, chevron).
- **Mon dossier** : champs outlined et CTA formulaires en `ion-footer`.

## Customer-space — [0.6.3] — 2026-09-28

### Changed

- Migration Type C complète des écrans restants : **Accueil**, **Mes achats**, **Détail achat**, **Suivi des mises**, **Paiement Mobile Money**, **Mon panier**, **Confirmation commande**, **Suivi commande**, **Mon dossier**.
- Filtres achats en chips ; CTAs formulaires en `ion-footer` ; placeholders téléphone `+228`.

## Customer-space — [0.6.2] — 2026-09-28

### Changed

- Headers Type C (`app-elyk-page-header`) sur **Détail tontine**, **Timeline**, **Paiement cotisation**, **Nouvelle commande** et **Mon profil**.
- Catalogue : barre de recherche pill arrondie, cartes produits et bouton **Ajouter** visible (icône + libellé).
- Bouton **Voir la timeline** restylé (outline gold + icône).

### Fixed

- Paiement cotisation : numéro de destination explicite (Mixx → Moov → `96186822`), placeholder `+228`, CTA en `ion-footer`.

## Backend — [1.21.1] — 2026-09-28

### Fixed

- Carnet mensuel Espace Client : début des mois basé sur la date d’inscription du membre lorsque `USE_MEMBER_REGISTRATION_DATE_FOR_SHARE` est activé.

## Frontend — [2.24.3] — 2026-09-28

### Fixed

- Sélecteur d'articles (vente à crédit / cash, inventaire, demandes et retours de stock, livraison tontine) : le champ **Quantité** affiche toujours la valeur saisie en entier (ex. « 121 » au lieu du seul dernier chiffre). La colonne est élargie et l'indicateur de stock passe sous le champ, avec le libellé « Stock : N ».

## Frontend — [2.24.2] — 2026-09-28

### Added

- Détail d'un crédit : la carte **Restant dû** affiche aussi le **reste effectif chez le client** (montant restant moins le reliquat du client, jamais négatif).

## Frontend — [2.24.1] — 2026-09-28

### Changed

- Stock mensuel : le commercial sélectionné, le bouton **Historique** et la pagination sont conservés au retour sur l'écran pendant la session, avec une mémorisation propre à chaque utilisateur connecté sur le même navigateur.

## Frontend — [2.24.0] — 2026-09-27

### Added

- Liste clients : filtre **Origine** (Tous / Espace client) et badge **Espace client** pour les auto-inscrits.
- Fiches client (détails / vue) : badge **Inscrit via l'Espace client**.
- Tableau de bord tontine : filtre **Origine** (Toutes / Espace client / Personnel) et badge sur la liste et la fiche membre.

### Fixed

- Filtre Origine tontine : `label`/`id` associés (Quality Gate Reliability).

## Customer-space — [0.6.1] — 2026-09-28

### Fixed

- Estimation mensuelle de mise : calcul sur **31 jours** (ex. 500 → 15 500 FCFA).
- Bouton **Confirmer mon inscription** placé en `ion-footer` pour ne plus remonter au focus du clavier.
- Message du premier dépôt : numéro de destination explicite (Mixx → Moov → `96186822`).
- Après inscription, rechargement de la session/cotisations à chaque entrée sur **Mes tontines** ; le formulaire de join reconfirme côté API que l’utilisateur n’est pas déjà membre.

### Changed

- Design system Type C (`app-elyk-page-header`) ancré comme **défaut** pour les pages pas encore migrées (skill `customer-space-ui-style`).

## Customer-space — [0.6.0] — 2026-09-27

### Added

- Écran **Mes tontines** enrichi : carte session en cours, progression, CTA **Rejoindre la session** et section « Comment ça marche ».
- Parcours **Rejoindre la session** : choix de la mise (dès 100 FCFA), premier paiement Mobile Money facultatif, écran de bienvenue.
- Header Type C (`app-elyk-page-header`) et carte partagée des destinataires Mobile Money.

### Changed

- Tokens design system v2 (`--elyk-space-*`, `--elyk-gold-soft`, …) et classes globales (chips, steps, progress, sticky CTA) sur les écrans tontine.

## Backend — [1.21.0] — 2026-09-27

### Added

- Colonne `registration_source` sur `tontine_member` (STAFF / CUSTOMER_SPACE) pour identifier les auto-inscriptions Espace Client.
- Colonne `registration_source` sur `client` (STAFF / CUSTOMER_SPACE) ; positionnée à `CUSTOMER_SPACE` à l'auto-inscription Espace Client.
- API client : `GET /api/customer/tontine/session/current`, `GET /api/customer/tontine/mobile-money-recipients`, `POST /api/customer/tontine/join`.
- Filtre `registrationSource` sur `GET/POST /api/v1/clients` et `GET /api/v1/tontines/members`.

### Changed

- `TontineService.registerMember` accepte une source d’inscription (défaut STAFF) ; schema catalog IA mis à jour.

## Frontend — [2.23.1] — 2026-09-26

### Added

- E2E smoke : validation d'une inscription PENDING (`70155169`) depuis **Inscriptions clients** (commercial + dépôt).

## Frontend — [2.23.0] — 2026-09-26

### Added

- Page **Inscriptions clients** (`/client-registrations`) : file d’attente des auto-inscriptions espace client, filtre avec/sans dépôt initial, association commercial crédit/tontine et validation ou refus.

## Customer-space — [0.5.1] — 2026-09-26

### Added

- E2E Playwright : parcours complet auto-inscription (`70155169`) → OTP mock → fiche → PIN → onboarding pièce + dépôt. OTP Notification Hub court-circuité via `window.__E2E__` (code mock `123456` loggé).

## Customer-space — [0.5.0] — 2026-09-26

### Added

- Auto-inscription si le numéro est inconnu : OTP SMS, fiche client + photo de profil, création du PIN.
- Écran **Mon dossier** : photo de pièce d’identité et déclaration de dépôt initial pour accélérer l’activation.
- Tableau de bord limité tant que le compte est en attente de validation agence.

## Backend — [1.20.1] — 2026-09-26

### Fixed

- Couverture JaCoCo du package `service.customer` : tests unitaires auth / onboarding / registration / admin inscriptions pour repasser le quality gate (≥ 0,30).

## Backend — [1.20.0] — 2026-09-26

### Added

- Auto-inscription customer-space (`POST /api/customer/auth/register`) avec OTP, statut `activation_status` (`PENDING` / `ACTIVE` / `REJECTED`).
- Onboarding portal : upload pièce, dépôt initial déclaratif (`customer_initial_deposit_submission`).
- API admin `/api/v1/client-registrations` : liste, activation (commercial + solde), refus ; permission `ROLE_VALIDATE_CLIENT_REGISTRATION`.
- Schema catalog IA et index RAG user-guide synchronisés.

## Frontend — [2.22.17] — 2026-09-25

### Fixed

- 401 sur `app-notifications/unread-count` : toast non bloquant au lieu du SweetAlert ; l’appel attend la disponibilité du token (retry court) pour éviter la course au chargement du dashboard.

## Frontend — [2.22.16] — 2026-09-25

### Changed

- Annulation de ventes : onglets de simulation remplacés par un segment navy (style rapport journalier), avec compteurs en pastille — plus de `mat-tab` Material brut.

## Frontend — [2.22.15] — 2026-09-25

### Changed

- Page **Notifications** (`/notifications`) alignée sur le design system : breadcrumb, header-card, KPI Total / Non lues, liste groupée par date, états vide/chargement (plus de Bootstrap `list-group`).

## Frontend — [2.22.14] — 2026-09-25

### Fixed

- Toast login « opérations en attente de validation » : ne s’affiche plus s’il ne reste que des rattrapages (`TONTINE_CATCHUP`) ; la cloche continue de les compter.

## Frontend — [2.22.13] — 2026-09-25

### Changed

- **Annulation de ventes** : refonte UI alignée sur le design system (header-card, tableau, badges) ; alertes via `AlertService` (plus de SweetAlert brut) ; titres modales en blanc sur navy/rouge ; boutons Fermer / Actualiser / Télécharger en navy ou gris (plus de bleu ciel Bootstrap).

## Frontend — [2.22.12] — 2026-09-25

### Changed

- Historique des entrées : prix d'achat (PU / total ligne) masqués sans `ROLE_SHOW_PURCHASE_PRICE` ; bouton **PDF du jour** actif dès qu'une date est filtrée.

## Frontend — [2.22.11] — 2026-09-25

### Fixed

- `app-breadcrumb` exporté via `SharedComponentsModule` pour le module lazy `commercial` (build prod NG8001).

## Frontend — [2.22.10] — 2026-09-24

### Changed

- Domaine `commercial` migré en lazy-loading (`/commercial/list`, `/commercial/view/:id`).

### Fixed

- Annulation de ventes : labels associés aux champs du formulaire (gate Sonar a11y).

## Docs & Infra — 2026-09-25

## Docs & Infra — 2026-09-25

### Added

- **Deploy —** `setup-server.sh` installe désormais le crontab `deploy` (backup prod 08h / 19h + upload Google Drive le soir) et prépare les logs `/var/log/elykia_db_backup*.log` ; checklist post-migration Contabo rclone+cron dans `CONTABO_MIGRATION.md` et vérif one-shot dans `EXPLOITATION.md`.
- **Deploy / OCI —** observabilité métier Contabo : dashboard + alertes ELYKIA provisionnés dans `optimize-common-infra` (Grafana folder Elykia) ; docs ELYKIA marquées legacy DO pour `deploy/monitoring`.

### Fixed

- **Deploy —** `elykia_compose` dans `lib/stack.sh` : `shift 2` après `root_dir`/`env` pour que `docker compose` reçoive uniquement la sous-commande (sinon `db_backup.sh` échouait à résoudre le container).

### Changed

- Guide gestionnaire (opérations) : parcours pas à pas de la page Notifications (KPI Total / Non lues, Tout lire, Actualiser) ; index RAG synchronisé.
- Guide Historique des entrées (magasinier / gestionnaire) : procédures pas à pas uniquement (écran, boutons, PDF) ; formulation métier, sans détail de masquage technique.

### Fixed

- **E2E Web** : le `build_sha` ne parcourt plus les 30 derniers runs CI (pouvait résoudre un vieux SHA, ex. `1d7c304` avec `optimize:` YAML en double → Spring boot fail). Il utilise `workflow_run.head_sha` du CD déclencheur.
- **GitHub Actions Node 24** : `actions/upload-artifact@v4` → `@v6` dans `ci.yml` (JaCoCo) ; `actions/checkout@v4` → `@v6` dans `deploy-landing-page.yml` et les workflows Android debug mobile — fin de l’annotation de dépréciation Node 20 sur le runtime des actions.
- **CI path detection** : sur `push`, `ci.yml` / `ci-mobile.yml` / `ci-customer-space.yml` ne se limitent plus au diff du dernier push (`dorny/paths-filter`). Ils comparent les paths au `head_sha` du dernier job de build réussi (script `.github/scripts/detect-path-changes-since-last-success.sh`), pour qu’un CI rouge suivi d’un fix hors path rebuild bien l’image / l’APK. Les **pull_request** gardent dorny vs base de PR.
- **CD `-fu`** : la détection ne s’appuie plus sur l’API Events (`PushEvent.before`, faux négatifs sur merges PR). Elle compare désormais `deploy/` entre le `head_sha` du dernier CD réussi (job TEST ou PROD selon la branche) et le commit courant, ce qui couvre aussi le cas « push `deploy/` + CI rouge, puis fix CI sans toucher `deploy/` ». Logs explicites (BASE, HEAD, fichiers). Promote : mêmes logs sur la fenêtre image-TEST → `origin/main`.

## Docs & Infra

### Fixed

- Seed E2E articles : chemin mis à jour vers `db/legacy/V14__insert_articles.sql` après le rebaseline Flyway.
- SonarCloud : exclusion de `db/legacy/**` et CPD du dump `V000` ; suppression des dumps schéma redondants (`NAV01*`, `01_oec_schema.sql`) qui poussaient la duplication new-code à ~24 %.

## Backend — [1.19.17] — 2026-09-26

### Added

- Métriques Prometheus par article `elykia_article_lowstock` / `elykia_article_outofstock` (id, nom, stock, seuil) pour des alertes Grafana avec le libellé de l’article.

### Changed

- Alertes stock faible / rupture : une instance par article (nom + quantité + seuil) au lieu d’un compteur opaque.

## Backend — [1.19.16] — 2026-09-26

### Changed

- Activité récente : logs retour de stock (et tontine) enrichis avec le commercial, le montant total et le nombre d’articles ; logs versement avec le commercial concerné.

## Backend — [1.19.15] — 2026-09-25

### Fixed

- Flyway rebaseline sur base peuplée : `db/ops/reset_flyway_history_for_v000.sql` fait désormais `DROP TABLE` (plus `TRUNCATE`). `baseline-on-migrate` ne s’active que si la table d’historique est absente ; un `TRUNCATE` laissait Flyway rejouer `V000` et échouer (`function already exists`).

## Backend — [1.19.14] — 2026-09-25

### Fixed

- Endpoint `GET /api/v1/app-notifications/unread-count-for-toast` : compte les non-lus hors `TONTINE_CATCHUP` pour le toast login (badge `/unread-count` inchangé).

## Backend — [1.19.13] — 2026-09-25

### Changed

- Réceptions stock : prix d'achat ligne masqués en API sans `ROLE_SHOW_PURCHASE_PRICE` ; PDF fiche sans colonnes PU/PT ; nouveau PDF journalier agrégé (`/pdf/download-receptions-by-date`).

## Backend — [1.19.12] — 2026-09-24

### Fixed

- Tests d’intégration : image MinIO remplacée par `bitnamilegacy/minio` (Quay/Docker Hub inaccessibles sur GHA).
- Templates PDF d’annulation de ventes : `lang="fr"` et en-têtes de tableaux pour le gate Sonar a11y.

## Mobile — [2.30.6] — 2026-09-28

### Added

- Détail client, onglet crédits : chaque carte crédit affiche le **reste effectif chez le client** (montant restant moins le reliquat disponible, jamais négatif).

## Mobile — [2.30.5] — 2026-09-24

### Fixed

- **Sync offline** : après upload, les distributions et commandes réécrivent désormais la PK locale (UUID → id serveur) via `markAsSynced`, comme les clients — plus de jumeau après un refresh paginé. Le pull des distributions fusionne d’abord via `id_mappings` / `creditId` / `reference` et guérit les UUID orphelins sans supprimer les recouvrements. Même traitement pour les localités (réécriture PK + dédup par nom), les comptes (merge par `clientId`) et les livraisons tontine (`purgeSyncedOrphans`).

## Backend — [1.19.11] — 2026-09-24

### Fixed

- Recouvrements : les DTO mobile, détail crédit et liste web exposent désormais les montants de reliquat généré et utilisé persistés sur chaque mise, au lieu de les perdre lors du rechargement.

## Backend — [1.19.10] — 2026-09-24

### Fixed

- **Elykia IA** : une saturation du fournisseur LLM (Vertex AI `RESOURCE_EXHAUSTED` / 429) renvoyait un 500 opaque au navigateur. `ResilientChatModel` réessaie désormais avec backoff exponentiel (`elykia.ai.retry.*`, 3 tentatives par défaut) sur `RESOURCE_EXHAUSTED`, `UNAVAILABLE` et `DEADLINE_EXCEEDED`, puis `AiExceptionAdvice` rend un **503** avec un message lisible au lieu du 500 générique. Les erreurs non liées à un throttle remontent inchangées.

## Backend — [1.19.9] — 2026-09-24

### Changed

- Flyway **activé** : baseline `V000__init_schema.sql` (dump schéma-only de la prod du 2026-09-24), anciennes migrations déplacées dans `db/legacy/`, nouvelles versions à partir de `V001`. Hibernate `ddl-auto=none` en profil prod. Sur une base existante : `TRUNCATE flyway_schema_history` avant le premier boot (`db/ops/reset_flyway_history_for_v000.sql`).

### Added

- `V001__sale_cancellation_job_and_outbox.sql` (tables d’annulation + CHECK `CREDIT_SALE_CANCEL` / `SALE_CANCELLATION` / `CANCELLED`, absents du snapshot prod).

## Frontend — [2.22.9] — 2026-09-24

### Added

- Détail crédit : l'historique des recouvrements affiche le reliquat généré et le reliquat utilisé sur chaque mise concernée, afin de rapprocher la mise imputée et le cash réellement encaissé.

## Frontend — [2.22.8] — 2026-09-24

### Fixed

- Annulation de ventes : chargement de la liste des commerciaux via `/api/v1/promoters` (typo `prometers`) et lecture de `data.content` pour alimenter le sélecteur de simulation.

## Frontend — [2.22.7] — 2026-09-24

### Added

- Golden path Playwright **annulation de ventes** : création de deux ventes crédit COM020 sans recouvrement, simulation admin, exécution bornée aux deux IDs, puis assertions stock, rapport journalier, run `COMPLETED` et PDF d'audit (`npm run test:e2e:golden`).

## Frontend — [2.22.6] — 2026-09-24

### Fixed

- **Annulation de ventes** : succès affiché uniquement si le run est `COMPLETED` ; exécution limitée aux ventes confirmées par la simulation ; filtres de statut restreints à CREATED / VALIDATED / INPROGRESS ; enum `CreditStatus.CANCELLED` aligné sur le backend.

## Frontend — [2.22.5] — 2026-09-24

### Added

- **Module d'annulation de ventes commerciales (`SaleCancellationComponent`)** :
  - Nouveau composant d'annulation et d'audit des ventes accessible via la route `/credit/annulation` (menu latéral *Ventes > Annulation Ventes*), protégé par `NgxPermissionsGuard` pour `ROLE_ADMIN` et `ROLE_GESTIONNAIRE`.
  - Contrôle d'accès adaptatif : interface complète de configuration, simulation préalable (dry-run) et modal d'exécution avec saisie de motif obligatoire pour `ROLE_ADMIN` ; mode consultation en lecture seule (historique des runs, métadonnées, téléchargement des bordereaux unitaires et synthèses PDF) pour `ROLE_GESTIONNAIRE` sans affichage des éléments d'action.
  - Filtres stricts limités au mois en cours avec vérification d'intervalle <= 31 jours, sélecteur de commercial, statut (ou tous).
  - Tableau d'audit interactif avec détection visuelle des ventes éligibles et des ventes exclues (en raison de recouvrements existants), aperçu des pièces jointes et pagination.
  - Service Angular `SaleCancellationService` intégré aux endpoints REST backend avec téléchargement direct des fichiers PDF générés.

## Frontend — [2.22.4] — 2026-09-24

### Added

- **Consultation des archives d'historique de mise tontine (`member-details`)** :
  - Ajout d'une section repliable « Archives des mises antérieures (Reset Global) » dans la fiche membre tontine, réservée exclusivement aux utilisateurs ayant le rôle `ADMIN`.
  - Affichage de la date d'archivage, de l'opérateur responsable, des dates de validité antérieures et des montants avant/après reset.
  - Intégration de l'appel au service `getMemberAmountHistoryArchives` dans le cycle de vie de la page et lors des modifications de membres.

## Frontend — [2.22.3] — 2026-09-22

### Added

- **Badges commerciaux et filtrage par rôle sur la liste des clients (`client-list`)** :
  - Ajout d'une colonne dédiée **Commercial** dans le tableau desktop affichant sous forme de badges stylisés aux couleurs distinctes le commercial crédit (`client.collector`, bleu cyan doux `#e0f2fe`) et le commercial tontine (`client.tontineCollector`, vert émeraude doux `#dcfce7`).
  - Affichage similaire des deux badges dans les métadonnées de chaque carte mobile (`.mobile-card-meta`).
  - Ajout d'un sélecteur de rôle (pills : *Tous*, *Crédit*, *Tontine*) dans la barre d'outils dès qu'un commercial est sélectionné pour clarifier et affiner la recherche.
  - Transmission du paramètre `collectorType` au backend et conservation du filtre dans l'état de session (`sessionStorage`).

## Frontend — [2.22.2] — 2026-09-22

### Added

- **Changement de commercial tontine groupé (`tontine-dashboard`)** :
  - Sélection multiple de membres de tontine par cases à cocher sur le tableau de bord tontine (`/tontine`) pour les profils autorisés (`ROLE_ASSIGN_CLIENT_COLLECTOR` ou `ROLE_ADMIN`).
  - Découplage de la sélection par case à cocher dans `app-tontine-member-table` via `@Input() selectable`, permettant l'accès aux opérations groupées aux gestionnaires sans le rôle de vérification des carnets.
  - Bouton d'action groupée dédié *Changer de commercial (N)* dans la barre d'actions.
  - Modal spécifique de réaffectation du commercial tontine avec liste déroulante des commerciaux actifs et validation anti-redondance.
  - Prise en compte immédiate avec réactualisation de la table et des fiches membres.

## Frontend — [2.22.1] — 2026-09-22

### Fixed

- **Guide d'utilisation en ligne (Production & Nginx)** :
  - Intégration des fichiers statiques MkDocs directement dans `frontend/src/user-guide/` et mise à jour de `angular.json` pour garantir leur inclusion dans le bundle frontend lors des builds Docker (évitant l'absence des assets causée par le contexte de build restreint à `./frontend`).
  - Ajout d'une directive dédiée `location /user-guide/` dans `nginx.conf` empêchant tout fallback vers le routeur SPA Angular (`index.html`) en cas d'accès direct ou de ressource manquante, éliminant ainsi l'erreur `NG04002: 'user-guide/commercial'`.
  - Mise à jour de la pipeline CI (`.github/workflows/ci.yml`) pour synchroniser automatiquement `user-guide/site` et déclencher le build frontend lors de modifications apportées à la documentation.

## Frontend — [2.22.0] — 2026-09-19

### Added

- Sous-menu **Articles Vendus** (ou **Articles**) sous le menu Ventes pour afficher la liste globale des quantités vendues par article et par commercial.
- Filtres de période (Ce jour, Cette semaine, Ce mois, Personnalisé) et filtre par commercial sur la liste des articles vendus.

## Backend — [1.19.8] — 2026-09-24

### Fixed

- PDF d'audit d'annulation de vente : le libellé « Date & Heure » cassait le parseur XHTML (entité XML) et faisait échouer `POST /execute` en HTTP 500.
- Contraintes CHECK : `SALE_CANCELLATION` sur `commercial_stock_movement.movement_type` et `CANCELLED` sur `credit.status`.

## Backend — [1.19.7] — 2026-09-24

### Fixed

- **Annulation de ventes** : rollback transactionnel complet en cas d'échec (plus de ventes partiellement annulées avec HTTP 200) ; périmètre limité aux crédits `CREDIT` CREATED/VALIDATED/INPROGRESS ; restitution de `totalSoldValue`/`totalMargeValue` ; refus si stock ou rapport journalier manquant ; journal d'annulation à la date de vente dans la même transaction ; table outbox alignée sur `Auditable` ; retry des fichiers `UPLOADING` ; exécution bornée aux IDs de la simulation.

### Added

- Tests unitaires `SaleCancellationServiceTest` (éligibilité recouvrement, restitution stock, rapport journalier obligatoire, IDs de preview).

## Backend — [1.19.6] — 2026-09-24

### Added

- **Fonctionnalité d'annulation en masse de ventes d'un commercial avec intégrité comptable et archivage MinIO (`SaleCancellationService`)** :
  - Création des tables `sale_cancellation_run`, `sale_cancellation_file`, `sale_cancellation_outbox_entry` et mise à jour de la contrainte `daily_operation_log_type_check` via migration Flyway `V103__sale_cancellation_job_and_outbox.sql`.
  - Nouveaux statuts et types : `CreditStatus.CANCELLED`, `OperationType.CREDIT_SALE_CANCEL`, `CommercialStockMovementType.SALE_CANCELLATION`, `SaleCancellationRunStatus`, `SaleCancellationFileType`.
  - Service complet `SaleCancellationService` avec simulation `previewCancellation()` et exécution transactionnelle `executeCancellation()` :
    - Restitution des quantités d'articles vendus dans le stock commercial du mois.
    - Décrémentation rétroactive des agrégats dans `DailyCommercialReport` pour les dates d'opération respectives.
    - Traçabilité avec montants négatifs dans `DailyOperationLog` (type `CREDIT_SALE_CANCEL`).
    - Garde-fou strict excluant toute vente ayant des recouvrements perçus (`totalAmountPaid > 0` ou encaissement timeline).
    - Validation stricte de la période sur le mois en cours (`YearMonth.now()`) et durée <= 31 jours.
  - Génération de documents PDF certifiés via Flying Saucer et Thymeleaf :
    - Bordereau unitaire d'annulation par vente (`sale-cancellation-item-audit.html`) avec articles restitués, motif et signatures.
    - Rapport d'audit global de session (`sale-cancellation-summary-report.html`) avec liste détaillée des ventes annulées et des ventes exclues avec motif.
  - Stockage des pièces sur MinIO (`SaleCancellationStorageService`) avec fallback automatique sur le système de fichiers local et scheduler outbox asynchrone (`SaleCancellationOutboxRetryScheduler`).
  - Endpoints REST sécurisés dans `SaleCancellationController` avec `@PreAuthorize("hasRole('ADMIN')")` pour simulation/exécution et `@PreAuthorize("hasAnyRole('ADMIN', 'GESTIONNAIRE')")` pour consultation et téléchargement de documents.
  - Mise à jour du catalogue de schéma IA `backend/src/main/resources/ai/schema-catalog.json`.

## Backend — [1.19.5] — 2026-09-24

### Added

- **Archivage automatique avant reset global de mise tontine (`TontineService`)** :
  - Création de la table `tontine_member_amount_history_archive` (migration Flyway `V102__create_tontine_member_amount_history_archive.sql`) et de l'entité JPA associée `TontineMemberAmountHistoryArchive`.
  - Archivage automatique par lot (`batch_id` UUID, utilisateur connecté `archived_by`, horodatage `archived_at`, `new_amount`) de toutes les tranches actives antérieures dans `TontineService.handleAmountChange()` dès que le scope `GLOBAL` est sélectionné, avant purge de l'historique actif.
  - Ajout de l'endpoint sécurisé `GET /api/v1/tontine/members/{id}/amount-history-archives` protégé par `@PreAuthorize("hasRole('ADMIN')")`.
  - Tests unitaires complets dans `TontineServiceTest`.

## Backend — [1.19.4] — 2026-09-23

### Fixed

- **Prise en compte de la date d'adhésion pour l'historique des montants tontine (`TontineService`)** :
  - Lors du changement de mise avec la portée `GLOBAL` (tout recalculer), la date de début de la nouvelle tranche d'historique utilise désormais la date effective d'adhésion du membre (`getEffectiveMemberStartDate(member)` prenant en compte le paramètre `USE_MEMBER_REGISTRATION_DATE_FOR_SHARE` et `member.registrationDate`), au lieu d'imposer systématiquement la date de début de session (1er février).
  - Lors de la création initiale du membre (`createMember`), initialisation de la première tranche d'historique avec cette même date effective.
  - Ajout des tests unitaires correspondants dans `TontineServiceTest`.

## Backend — [1.19.3] — 2026-09-22

### Added

- **Filtrage par rôle commercial dans les API clients (`ClientController`, `ClientService`, `ClientRepository`)** :
  - Paramètre de requête optionnel `collectorType` (`CREDIT`, `TONTINE`, `ALL`) sur `GET /api/v1/clients`, `GET /api/v1/clients/kpis` et `POST /api/v1/clients/elasticsearch`.
  - Conditionnement de la clause WHERE dans `findClientsDto`, `getElasticsearchCriteria` et les requêtes de comptage KPI pour cibler précisément `c.collector = :username` pour le rôle Crédit ou `c.tontineCollector = :username` pour le rôle Tontine, évitant ainsi l'inclusion inattendue de clients lorsque l'utilisateur affine par rôle.
  - Surcharges par défaut garantissant la rétrocompatibilité totale avec les appelants existants.
  - Tests unitaires dans `ClientCommercialPredicatesTest`.

## Backend — [1.19.2] — 2026-09-22

### Added

- **Changement de commercial tontine groupé (`TontineMember`)** :
  - DTO `BulkTontineAssignCollectorDto` avec validations `@NotEmpty` et `@NotBlank`.
  - Endpoint `POST /api/v1/tontines/members/bulk-assign-collector` protégé par `@PreAuthorize("hasAnyRole('ROLE_ASSIGN_CLIENT_COLLECTOR', 'ROLE_ADMIN')")`.
  - Méthode `bulkAssignCollector` dans `TontineService` mappant les membres tontine vers leurs clients associés et exécutant la réaffectation atomique via `ClientService.bulkAssignCollectors` avec traçabilité complète dans `client_collector_history` (`ClientCollectorType.TONTINE`) et invalidation des caches de listes clients.

## Backend — [1.19.1] — 2026-09-21

### Fixed

- **Export PDF Stock & Tontine** : Résolution automatique du ou des commerciaux dans les fiches PDF lors des téléchargements unitaires ou multi-sélection (demandes et retours stock standard et tontine), évitant l'affichage par défaut de `Commercial : Tous` lorsque des lignes spécifiques sont sélectionnées.
- **Templates Thymeleaf Stock** : Adaptation dynamique du libellé (`Commercial :` ou `Commerciaux :`) et sécurisation du fallback dans `stock-request-sortie-export.html` et `stock-return-export.html`.

## Backend — [1.19.0] — 2026-09-19

### Added

- DTOs `SoldArticleDto` et `SoldArticleSearchDto` pour la recherche agrégée des articles vendus.
- Requête paginée `findSoldArticles` dans `CreditArticlesRepository` avec `GROUP BY` sur article et commercial.
- Endpoint `POST /api/v1/credits/articles-vendus/search` pour exposer les données agrégées.

## Mobile — [2.30.4] — 2026-09-24

### Fixed

- Rapport journalier : l'initialisation des recouvrements depuis le serveur conserve désormais les montants de reliquat généré et utilisé ; les indicateurs mobile restent alignés avec le rapport web après synchronisation.

## Mobile — [2.30.3] — 2026-09-24

### Fixed

- Sync client : transmission des URLs photo à `markAsSynced` ; plus d'upsert NgRx d'un client vide si l'entité locale n'est pas chargée ; `isLocal` mis à jour même si l'id local égale l'id serveur.
- Sync compte : action `accountSyncSuccess` pour réécrire l'id et les drapeaux de sync dans le store après création ou mise à jour.

## Mobile — [2.30.2] — 2026-09-24

### Fixed

- **Statut de synchronisation des nouveaux clients ("Local" persistant)** :
  - **Mise à jour immédiate du Store NgRx** : Ajout de l'action `ClientActions.clientSyncSuccess` dispatchée à la synchronisation d'un client par `ClientSyncService` pour mettre à jour l'entité SQLite synchronisée dans le Store NgRx (`isSync: true`, `isLocal: false`, bascule de l'ID temporaire UUID vers l'ID serveur numérique, mise à jour des URLs de photos).
  - **Réconciliation des comptes dans le Store** : Ajout de l'action `AccountActions.updateAccountClientId` pour associer immédiatement le compte du client au nouvel identifiant serveur du client dans le Store.
  - **Marquage synchronisé des comptes (`AccountSyncService`)** : Remplacement de l'appel `updateSyncStatus` par `markAsSynced(account.id, serverId)` lors de la création d'un compte local pour persister le nouvel ID serveur, `isSync = 1` et `isLocal = 0` dans la table SQLite `accounts`.
  - **Persistance SQLite `isLocal = 0`** : Surcharge de `updateSyncStatus` dans `ClientRepository` et `AccountRepository` pour s'assurer que `isLocal` bascule à 0 dès qu'une entité passe à `isSync = 1`.
  - **Rapport Journalier & Export PDF** : Évaluation du badge `isSync` des clients basée directement sur l'état réel du client (`client.isSync`) plutôt que sur le seul compte, avec fallbacks sur `client.fullName`.
  - **Actualisation automatique post-synchronisation** : Rechargement forcé des onglets filtrés par date dans le Rapport Journalier dès l'émission de `SyncStatus.COMPLETED`.

## Mobile — [2.30.1] — 2026-09-21

### Fixed

- **Navigation Recouvrement** : Correction de la route appelée depuis la fiche client (`client-detail.page.ts`) redirigeant désormais vers `/recovery` avec les paramètres `clientId` et `creditId` au lieu de la route inexistante `/recouvrement`.
- **Support Sélection Crédit** : Prise en compte du paramètre d'URL `creditId` dans `RecoveryPage` pour pré-sélectionner automatiquement le crédit ciblé.

## Docs & Infra — 2026-09-23

### Changed

- **Révision pédagogique globale des Guides Utilisateurs & Élimination des routes techniques** :
  - **Suppression intégrale des URLs et routes techniques Angular** (ex: `(/tontine/member-registration)`, `(/credit/list)`, `(/stock/request)`, etc.) sur l'ensemble des guides (commercial, magasinier, gestionnaire, chef de recouvrement), en particulier sur l'application mobile (APK).
  - **Refonte pas-à-pas style tutoriel en direct (pédagogique, clair et intuitif)** : guidage à travers les éléments concrets de l'interface (barre de navigation basse, menus et sous-menus latéraux, boutons colorés, bouton flottant jaune `+`, menus d'options `⋮`).
  - **Traduction systématique des statuts en langage naturel utilisateur** : élimination de tous les enums et codes techniques (`PENDING`, `VALIDATED`, `INPROGRESS`, `SETTLED`, `DELIVERED`, `CANCELLED`, etc.) au profit des libellés affichés (**En attente**, **Validé**, **En cours**, **Soldé**, **Livré**, **Annulé**).
  - **Suppression des mentions de permissions informatiques** au profit d'un discours fonctionnel par profil ("si vous ne voyez pas cette action, vous ne disposez pas des habilitations nécessaires").
  - **Régénération des guides consolidés pour impression** (`user-guide/docs/print_versions/`) pour les profils Gestionnaire, Magasinier, Commercial et Chef de recouvrement.
  - **Mise à jour de l'index RAG IA** (`backend/src/main/resources/ai/user-guide-index.json`, 107 segments indexés).

## Docs & Infra — 2026-09-22

### Fixed

- **Pipelines CI/CD APK (Customer-space & Mobile)** : Suppression du déclenchement automatique du build APK lors d'une promotion CD (`Promote test -> prod`). La promotion CD (`cd.yml`) concerne exclusivement le déploiement des conteneurs web/serveur (backend, frontend). Les APKs restent compilés lors des commits directs sur les branches ou manuellement via leur workflow dispatch dédié (`build-customer-space-apk.yml`, `build-mobile-apk.yml`).

### Added

- **User Guide (Frontend Web - Tableaux de bord & BI)** : Refonte et enrichissement exhaustif de la documentation du Tableau de bord gestionnaire dans `user-guide/docs/manager/dashboard.md` :
  1. *Dashboard Opérationnel V2 (`/home`)* : Horloge dynamique en temps réel, horodatage d'actualisation, sélecteur de mois civil (`startView="year"`), bouton de rafraîchissement instantané.
  2. *5 Cartes KPIs Financières & Opérationnelles* (`ROLE_KPI_FINANCIER_DASHBOARD`) : Crédits en cours avec calcul de marge conditionnel (masqué pour le profil promoteur), Recouvrement encours avec recouvré & restant net, Tontine avec cotisations brutes / mises / part société V1-V2, Clients actifs & avec crédit, Stock magasin (valorisation vente crédit & articles en stock) vs Stock commercial personnel.
  3. *Graphiques Dynamiques* : Évolution comparée ventes à crédit vs encaissements avec bascule de granularité en un clic (*Mois / Trimestre / Année*), et graphique donut de statut de stock (En stock, Stock faible, Rupture, % de disponibilité).
  4. *Panneaux de Traçabilité* : 5 dernières ventes avec statut coloré (`CREATED`, `VALIDATED`, `INPROGRESS`, `SETTLED`) et fil d'activité récente système avec heure relative.
  5. *Alertes Stock Magasin* (`ROLE_STOREKEEPER`) : Tables paginées d'articles en rupture et en rupture imminente avec pastilles d'alerte et redirection vers le catalogue.
  6. *Dashboard Décisionnel BI (`/bi`)* : Filtres temporels rapides (*Aujourd'hui, Cette semaine, Ce mois, Cette année, Personnalisé*), indicateurs stratégiques de rentabilité (`ROLE_KPI_FINANCIER_BI_DASHBOARD`), raccourcis vers l'analyse des ventes, des recouvrements et du stock, et centre d'alertes en temps réel.
- **User Guide (Frontend Web - Opérations quotidiennes, Caisse & Clients)** : Refonte complète de `user-guide/docs/manager/operations.md` et `user-guide/docs/commercial/clients_accounts.md` :
  1. *Journée comptable (`/accounting-day`)* : Verrou d'intégrité, date comptable non modifiable, ouverture/fermeture et tableau de monitoring des caisses agents ouvertes (contrôle bloquant).
  2. *Caisse agent (`/open-cashDesk`)* : Ouverture et fermeture individuelle par collecteur/agent guichet avec nom d'utilisateur connecté.
  3. *Billetage physique (`/billetage`)* : Grille complète des coupures UMOA/BCEAO avec visuels officiels des billets (10k, 5k, 2k, 1k, 500) et des pièces (500 à 5 FCFA), saisie des quantités, sous-totaux dynamiques et total calculé en temps réel.
  4. *Opération journalière (`/daily-operation`)* : Suivi des crédits du jour, mise journalière, reste à payer, accès direct TFJ et export PDF de tournée.
  5. *Répertoire et Enrôlement client (`/client/add`)* : Formulaire à 7 sections (Photo de profil JPG/PNG carré en base64, Nom/Prénom/Adresse/Tél 8 chiffres, Pièce d'identité CENI/Passport/CNI/NIU/Permis avec document numérisé, Date de naissance avec contrôle d'âge 16 ans, Localité avec autocomplétion, Garant/Contact, Géolocalisation GPS native ou saisie manuelle, Commercial crédit et tontine obligatoires, Type CLIENT/PROMOTER, Compte avec solde initial entre 500 et 2 000 000 FCFA).
  6. *Fiche client détaillée (`/client/view/:id`)* : Vue 360°, 6 KPIs financiers (achats en cours, dû à date, payé à date, retards), et 3 onglets chronologiques (*Achats*, *Historiques*, *En Attente*).
  7. *Réaffectation en masse de portefeuille (`ROLE_ASSIGN_CLIENT_COLLECTOR`)* : Sélection multiple, affectation distincte commercial crédit / commercial tontine, case conditionnelle de transfert automatique des crédits en cours, et gestion de l'autorisation de Crédit Business (badge B).
- **User Guide (Frontend Web - Stocks, Réceptions & Inventaires)** : Refonte complète de `user-guide/docs/manager/stock_sales.md`, `user-guide/docs/commercial/stock.md` et des guides Magasinier (`storekeeper/inventory.md`, `storekeeper/articles.md`, `storekeeper/stock_commercial.md`, `storekeeper/stock_tontine.md`) :
  1. *Architecture à 3 niveaux de stock* : Stock Central Magasin (dépôt), Stock Commercial (agents terrain) et Stock Tontine étanche (réservé aux livraisons de fin d'année des cotisants).
  2. *Entrées fournisseurs & Historique des réceptions (`/stock/receptions`)* : Saisie d'entrée, référence unique, statut initial `PENDING` sans impact stock, contrôle et validation obligatoire par le gestionnaire (`VALIDATED` augmentant le stock magasin), actions `Refuser`, `Abandonner` ou `Annuler`.
  3. *Demandes de sortie de stock commercial (`/stock/request`)* : Cycle complet en 3 temps (`CREATED` création commercial/gestionnaire $\rightarrow$ `VALIDATED` validation par gestionnaire $\rightarrow$ `DELIVERED` remise physique par magasinier avec débit magasin et crédit stock commercial), exports PDF unitaires et groupés par sélection.
  4. *Tableau de bord « Mon Stock » mensuel (`/stock/my-stock`)* : Accordéon par mois civil et commercial, 6 KPIs financiers de contrôle (Valeur stock restant, Valeur stock vendu avec carte cliquable ouvrant le détail des ventes liées, Valeur totale due, Montant recouvré, Reste à recouvrer, Taux de recouvrement %), table détaillée des mouvements par article (Pris, Vendu, Retourné, Restant, Valorisation PMP), et bouton de retour sur stock antérieur (`/stock/return/historique`).
  5. *Retours de marchandise (`/stock/return`)* : Déclaration avec motif (`PENDING`), contrôle physique et clic `Réceptionner` par le magasinier (`RECEIVED` réapprovisionnant le magasin central et déchargeant le commercial) ou refus.
  6. *Inventaires physiques & Réconciliation (`/inventory/list`)* : 5 indicateurs gestionnaire de valorisation (Achat FIFO, Vente crédit, Marge crédit, Vente comptant, Marge comptant), session active `IN_PROGRESS`, feuille de comptage en aveugle PDF, saisie des quantités réelles, calcul des écarts (surplus/manquants), motifs et clôture définitive réalignant le stock théorique.
  7. *Rôle Magasinier* : Réceptions, préparation physique des commandes, contrôle contradictoire au comptoir, alertes stock (Point de commande et Seuil d'alerte).
- **User Guide (Frontend Web - Ventes, Crédits, Recouvrements & Commandes)** : Refonte exhaustive de la documentation commerciale et du suivi de crédit dans `user-guide/docs/commercial/sales_orders.md` :
  1. *Liste des ventes & KPIs (`/credit/list`)* : Bandeau financier (`ROLE_KPI_FINANCIER_VENTE` : Total ventes, Montant total, Montant encaissé, Solde restant, Taux de recouvrement), filtres temporels rapides (Aujourd'hui, Cette semaine, Ce mois, Personnalisée), recherche avancée multi-critères, badges de criticité d'échéance colorés (vert > 5j, orange 1-5j, rouge 0j/dépassé).
  2. *Cycle de vie des ventes* : Statuts et actions associées (`CREATED` avec Valider/Modifier/Supprimer, `VALIDATED` avec Démarrer remise matériel et sortie de stock, `INPROGRESS` avec Encaisser/Modifier la mise, `SETTLED` soldé).
  3. *Opérations en lot & Fusion* : Réaffectation commerciale groupée (`ROLE_ASSIGN_CLIENT_COLLECTOR`) et modal de fusion de crédits (consolidation de 2 à 10 crédits d'un même commercial en un crédit unique).
  4. *Nouvelle vente (`/credit/add`)* : Dualité Vente au Comptant (`CASH` avec prix comptant, lazy-loading articles, sans commercial, impression ticket) vs Vente à Crédit (`CREDIT` avec sélection commercial verrouillée pour promoteur, clients filtrés, stock commercial disponible, prix crédit, calcul d'échéancier, avance, et finalité Personnel/Professionnel selon badge B et feature flag).
  5. *Impression reçu thermique* : Modal d'impression automatique post-vente 80mm récapitulant les coordonnées, articles, acompte, solde restant et mise journalière.
  6. *Fiche 360° Détail du Crédit (`/credit/details/:id`)* : Progression visuelle du remboursement (%, payé vs total, restant dû, jours restants), 4 KPIs financiers, fiche client avec solde reliquat mis en avant (vert si > 0), bloc commercial avec bouton de réassignation individuelle et historique des transferts, lien direct vers le stock mensuel source, codes de consentement numérique, contrôle terrain contradictoire (système vs carnet, écart, statut Conforme/Disparité), tableau desktop et cartes mobile des articles, bandeau d'évaluation de retard avec 4 compteurs (écoulés, payés, retard, restants), timeline des recouvrements avec annulation autorisée (`ROLE_CANCEL_RECOVERY`), et historique des changements de mise journalière.
  7. *Retards & Échéances (`/credit/late`, `/credit/echeance`)* : KPIs de retard (`ROLE_KPI_FINANCIER_RETARD`), clôture exceptionnelle de crédit compromis, contrôle terrain direct, export PDF de tournée, et tableau des échéances du jour et de la semaine (`ROLE_KPI_FINANCIER_ECHEANCE`).
  8. *Journal des recouvrements (`/credit/recouvrements`)* : Suivi chronologique des encaissements, KPIs de collecte, filtrage commercial et annulation d'encaissement avec recalcul automatique d'intégrité comptable.
  9. *Rapport de transfert des ventes (`/credit/transferts-commerciaux`)* : Matrice des passations entre commerciaux (`ROLE_KPI_FINANCIER_TRANSFERT_VENTE`), agrégats financiers par paire d'agents (`oldCollector → newCollector`), et règle stricte de déduplication sur la dernière passation.
  10. *Rattrapages de ventes (`/stock/credit/rattrapage`)* : Procédure exceptionnelle (`ROLE_RATTRAPAGE`) injectant des ventes passées adossées à un stock mensuel résiduel d'un agent sans déduire du stock physique magasin actuel.
  11. *Articles vendus (`/credit/articles-vendus`)* : Tableau de bord consolidé des volumes et montants vendus groupés par article et par commercial.
  12. *Pipeline des Commandes (`/orders`)* : Tableau de bord avec onglets par statut (`PENDING`, `ACCEPTED`, `DENIED`, `CANCEL`, `SOLD`, `ALL`), 6 KPIs de pipeline (en attente, valeur potentielle, taux d'acceptation, pipeline accepté, marge potentielle, croissance), formulaire de commande (`/orders/create`), détail (`/orders/details/:id`), approbation, et conversion directe en vente effective via l'action « Vendre ».
- **User Guide (Frontend Web - Tontines Web)** : Refonte complète et enrichissement de la documentation du module Tontine dans `user-guide/docs/commercial/tontine.md` :
  1. *Cycle annuel et sessions (`/tontine`)* : Cycle de 10 mois calendaires (février à novembre), session Active (`ACTIVE` avec pleins droits d'écriture) vs sessions Historiques (`CLOSED`/`ENDED` en lecture seule sécurisée avec alerte visuelle), et outil de comparaison pluriannuelle de sessions (`/tontine/compare`).
  2. *Bandeau KPIs Financiers Tontine (`ROLE_KPI_FINANCIER_TONTINE`)* : Membres actifs, total collecté, revenu total part société, livraisons en attente & livrées, contribution moyenne, et collectes perçues à la livraison.
  3. *Enrôlement & Vérification des carnets* : Inscription unitaire (`AddMemberModalComponent`) et en lot (`AddMultipleMembersModalComponent`), vérification groupée des carnets physiques avec horodatage et auditeur (`ROLE_TONTINE_CARNET_VERIFY`), et exports PDF ciblés par commercial et par statut de vérification de carnet.
  4. *Fiche Membre 360° (`/tontine/member/:id`)* : Vue intégrale, 4 KPIs financiers (total contribué, solde disponible net, part société payé vs dû théorique calculé, collectes livraison), répartition des cotisations par commercial avec mise en avant de l'agent actuel, contrôle terrain contradictoire (système vs carnet, écart, statut Conforme/Disparité et décomposition mensuelle), grille visuelle de progression des 10 mois (icônes validées pour 31 jours cotisés, jauge mois courant), synthèse mensuelle avec pastilles de jours acquis, historique des changements de mise journalière, codes de consentement, et téléchargement d'attestation PDF.
  5. *Cotisations & Droit à l'erreur* : Enregistrement de collecte du jour vs collecte de rattrapage sur date passée (`RecordCatchupCollectionModalComponent`) avec mise applicable et prévisualisation dynamique, et annulation de collecte avec recalcul immédiat d'intégrité financière (`ROLE_CANCEL_TONTINE_COLLECTION`).
  6. *Livraisons d'articles de fin d'année (`/tontine/livraisons`)* : Pipeline complet (`SESSION_INPROGRESS` $\rightarrow$ `PENDING` préparation du panier plafonné au solde disponible $\rightarrow$ `VALIDATED` approbation administrative $\rightarrow$ `DELIVERED` remise physique avec déstockage du Stock Tontine), gestion du solde non utilisé résiduel, et tableau de bord avec KPIs de livraison.
  7. *Journal des collectes (`/tontine/collectes`)* : Suivi exhaustif des encaissements par période et commercial.
  8. *Archives & Réinitialisation de campagne (`/tontine/reset-collectes`)* : Arborescence hiérarchique Année $\rightarrow$ Run $\rightarrow$ Fichiers PDF par commercial et quartier, action d'archivage simple, et action de réinitialisation annuelle de fin de campagne remettant à zéro les contributions de la session tout en préservant le fichier des membres.
- **User Guide (Frontend Web - Paiements Clients, Mobile Money & Notifications)** : Documentation opérationnelle et fonctionnelle complète dans `user-guide/docs/manager/operations.md`, `user-guide/docs/manager/reporting_config.md`, `user-guide/docs/commercial/sales_orders.md` et `user-guide/docs/commercial/tontine.md` :
  1. *Paiements clients en ligne (`/customer-payments`)* : Arbitrage des déclarations de paiement Mobile Money initiées par les clients depuis l'Espace Client ELYKIA, barre d'état et d'actualisation en temps réel, compteur dynamique des déclarations en attente, et distinction fonctionnelle des portefeuilles (gestionnaire = vue globale agence, commercial = clients assignés).
  2. *Onglet Recouvrement crédit* : Tableau des déclarations (client, commercial gestionnaire, lien cliquable vers le détail du crédit `#ID`, numéro d'échéance, montant en Francs CFA, numéro de téléphone, référence transaction opérateur), bouton de validation immédiate imputant le crédit et incrémentant la caisse/recouvrement du jour, et bouton de rejet avec boîte de dialogue de confirmation.
  3. *Onglet Cotisations tontine* : Tableau des cotisations d'épargne déclarées (client, commercial tontine, numéro de membre tontine `#ID`, montant, téléphone, référence), bouton de validation créditant la cagnotte active avec calcul automatique de la part société selon barème, et bouton de rejet.
  4. *Centre de Notifications (`/notifications`)* : Cloche d'en-tête avec pastille dynamique de non-lus (`unreadCount`), menu contextuel déroulant groupé par date, lien direct marquant l'alerte lue et ouvrant l'opération cible avec mise en surbrillance de ligne (`highlightId`), page centrale avec actions « Tout lire » et « Actualiser », et typologie des alertes (Paiement crédit, Cotisation tontine, Commande client, Rattrapage).
  5. *Configuration Mobile Money (`/configuration/mobile-money`)* : Paramétrage des numéros de transfert d'argent Mixx by YAS et Moov Money attribués à chaque commercial de l'agence, affichage des numéros globaux entreprise par défaut, KPIs de synthèse (commerciaux configurables et configurations spécifiques actives), tableau des commerciaux, colonne dynamique d'effectivité (application prioritaire du numéro spécifique ou repli automatique sur le numéro global de la société en cas de champ vide), et bouton d'enregistrement par ligne.
- **User Guide (Frontend Web - Finances, Dépenses & Remises)** : Refonte intégrale et enrichissement de la documentation financière et de trésorerie dans `user-guide/docs/manager/finance.md` :
  1. *Tableau de bord des dépenses (`/expense/dashboard`)* : Horloge en temps réel, horodatage d'actualisation, KPIs comparatifs plurimensuels des décaissements, raccourcis vers la création et les types de dépense, et tableau paginé des 10 dernières dépenses avec modal de consultation détaillée.
  2. *Registre des dépenses (`/expense/list`)* : Filtres combinables par mois civil et type de charge, colonnes date, montant en Francs CFA, description et référence de justificatif.
  3. *Verrou d'intégrité Comptabilisée* : Explicitation du badge vert « Comptabilisée » désactivant formellement l'édition et la suppression des dépenses déjà intégrées dans une remise de trésorerie validée.
  4. *Saisie d'une dépense (`/expense/add`)* : Formulaire avec type obligatoire, montant positif, date, référence de pièce et description justificative.
  5. *Remise au gestionnaire (`Rapport Journalier > Remise`)* : Cycle complet de versement de caisse entre secrétaire et gestionnaire d'agence sur une plage de dates personnalisée (*Du / Au*).
  6. *6 Indicateurs financiers de remise* : Reste à remettre brut (avec historique *Déjà remis*), ventilation crédit, cotisations tontine, dépôts de nouveaux comptes, cumul des dépenses déduites, et Montant net à remettre en espèces avec alerte bloquante rouge en cas de solde négatif.
  7. *Sélection et arbitrage des dépenses* : Déduction sélective des dépenses par case à cocher, exclusion stricte des dépenses d'approvisionnement, possibilité pour le gestionnaire de retirer une dépense contestée avant réception.
  8. *Cycle d'approbation et accusé de réception* : Statut initial `PENDING` lors de la soumission secrétaire, vérification contradictoire des espèces et pièces au bureau, et bouton « Accuser réception » (ou « Initier la réception » directe par le gestionnaire) figeant irrévocablement la remise (`SETTLED`) et passant les dépenses associées au statut comptabilisé.
  9. *Historique des remises* : Journal chronologique avec accordéon déroulant dévoilant l'ensemble des versements unitaires inclus.
- **User Guide (Frontend Web - Rapports d'activité, ELYKIA IA & Paramètres)** : Refonte complète et enrichissement de la documentation dans `user-guide/docs/manager/reporting_config.md` :
  1. *Rapport Journalier d'activité (`/report/daily`)* : 5 onglets opérationnels unifiés sous les filtres temporels (Aujourd'hui, Cette semaine, Ce mois, Personnalisé Du/Au) et filtre commercial (portefeuille personnel pour le commercial, vision globale d'agence ou ciblée pour le gestionnaire), et bascule d'affichage des marges commerciales brutes.
  2. *Bilan Annuel Commercial* : Bilans annuels crédit (portefeuille confié, stock d'ouverture au 01/01, ventes cumulées, passations reçues/cédées, versements crédit, reste chez le commercial et reste chez le client avec détail des débiteurs et export PDF) et tontine (collectes, versements remis, solde restant).
  3. *Segments Journal, Recouvrement & Versements* : Journal chronologique de toutes les opérations avec export PDF, suivi du recouvrement terrain (taux de recouvrement, montant à remettre par commercial, bordereau PDF) et traçabilité des versements de caisse ventilés par provenance (crédit, tontine, solde nouveaux comptes).
  4. *Rapports Mensuels Consolidés (`/report/monthly-reports`)* : Arborescence hiérarchique d'archives officielles (Année $\rightarrow$ Mois $\rightarrow$ Fichiers PDF), téléchargement 1 clic du Rapport Général de l'agence et des rapports individuels par commercial, et action « Générer mois précédent » à la demande.
  5. *Assistant Décisionnel ELYKIA IA (`/ai-chat`)* : Requêtes en langage naturel sur la base de données opérationnelle (Text-to-SQL sécurisé), volet d'historique des discussions, suggestions de prompts métier par domaine (Ventes, Crédits, Tontines, Stocks, Caisse), réponses tabulaires structurées, bouton d'affichage de la requête d'audit et temps de calcul, et métriques d'usage dans l'onglet Statistiques.
  6. *Référentiels et Paramètres d'agence (`/configuration`)* : Gestion des localités/quartiers (`/locality`), types d'articles (`/article-type`), types de dépense (`/expense/types`), numéros Mobile Money (`/configuration/mobile-money`) et paramètres généraux système (`/parameters` - dont version de calcul de part société tontine V1/V2).
  7. *Profil utilisateur & Sécurité* : Menu profil en barre supérieure (coordonnées, agence, changement de mot de passe) et déconnexion sécurisée obligatoire.
- **Harmonisation fonctionnelle & Suppression des codes techniques** : Élimination intégrale des codes techniques de permission (`ROLE_*`) sur l'ensemble de la documentation utilisateur au profit d'un langage fonctionnel et pédagogique d'auto-formation :
  1. *Habilitations* : Remplacement des vérifications techniques par l'explication naturelle de l'absence d'éléments (« si vous ne voyez pas ce bouton ou cet indicateur, vous ne disposez pas des habilitations nécessaires »).
  2. *Vocabulaire standard* : Adoption exclusive du terme **Commercial** en remplacement des dénominations techniques de code (promoteur, collecteur, collector, promotor).
  3. *Visibilité des données par profil* : Explicitation pédagogique des périmètres d'accès (le commercial ne visualise que ses propres données, tandis que le gestionnaire bénéficie d'une vision globale d'agence avec filtre par agent).
- **Générateur & RAG Index** : Compilation de l'ensemble des guides imprimables (`guide_complet_manager.md`, `guide_complet_commercial.md`, `guide_complet_storekeeper.md`, `guide_complet_recovery_manager.md`) et mise à jour de l'index RAG IA (107 fragments) dans `backend/src/main/resources/ai/user-guide-index.json`.

## Docs & Infra — 2026-09-21

### Added

- **User Guide (Application Mobile - Restructuration & Tontine)** : Réorganisation logique et pédagogique intégrale du guide de l'application mobile terrain dans `user-guide/docs/commercial/mobile_app.md` alignée sur le flux de travail naturel de l'utilisateur :
  1. *Tableau de bord d'accueil* : profil, connectivité En ligne/Hors ligne, période (Jour/Semaine/Mois/Année), 6 KPIs financiers, graphique interactif de tendances, grille des 6 actions rapides (*Nouvelle Distribution*, *Recouvrement*, *Nouveau Client*, *Rapport*, *Tontine*, *Stock*), et barre inférieure permanente d'onglets (Tabs).
  2. *Module Clients* (Mes clientes) : recherche, filtres chips, menu contextuel vers tournée de recouvrement, fiche à 3 onglets, appel direct 1 clic, reliquat, carte Leaflet GPS, formulaire complet avec photos, contrôle 18 ans et capture GPS.
  3. *Module Distribution* (Ventes à crédit) : consultation, modification/suppression locale avec réintégration immédiate du stock, règles financières de 30 jours, plancher 200 FCFA, arrondi 50 FCFA, avance résiduelle, reçu thermique Bluetooth avec QR code.
  4. *Module Recouvrement* : tournée « Clients à recouvrer » par quartier, pastilles de mise, reliquat, double confirmation, code de consentement, reçu thermique Bluetooth, suppression locale.
  5. *Module Tontine (Épargne collective)* : Dashboard avec 4 KPIs et filtre stratégique « À faire » (`todo`) groupé par quartier pour la tournée des cotisations non payées ; formulaire d'adhésion membre avec fréquence, montant, contrôle d'unicité et sélecteur de portée de modification (`updateScope`) ; fiche détaillée membre avec historique chronologique et droit à l'erreur (suppression de cotisation locale) ; saisie de cotisation avec double confirmation et reçu thermique Bluetooth avec cumul à date ; livraison de fin d'année avec déduction de la part société (V1/V2), bouton « Compléter le solde » en cas de surplus panier, double modalité Commande (`ORDER` - PENDING) vs Livraison directe (`DIRECT` - DELIVERED avec sortie de stock), et validation ultérieure « Marquer comme livré ».
  6. *Articles, commandes clients et gestion des stocks* : consultation des articles (double segment *Mon Stock* avec quantités réelles vs *Catalogue* général), commandes clients sur catalogue (réservation sans blocage du stock physique embarqué, création, détail, modification et suppression), et gestion logistique des stocks avec le magasin central (sélecteur de contexte *Standard* / *Tontine*, double flux *Demandes de réapprovisionnement* et *Retours de stock avec motif*, suivi des statuts *En attente/Validé/Livré* et annulation locale d'une opération PENDING).
  7. *Synchronisation hybride et fonctionnement hors-ligne* : architecture locale-d'abord (SQLite, badges Local/Sync, compteur en attente), protocole de sécurité et consentement obligatoire en 3 étapes (mot de passe, code challenge à recopier, engagement de responsabilité) avec vérification préalable de caisse ouverte, écran de synchronisation manuelle multi-onglets (*Clients, Distributions, Recouvrements, Membres, Collectes, Livraisons*) avec sélection globale/unitaire et bouton d'édition du parent pour résoudre les dépendances bloquées, gestionnaire des erreurs de synchronisation avec diagnostic technique JSON (requête, réponse, entité locale), et réglages réseau (synchronisation automatique, désactivation des photos lourdes data, fréquence et filtre d'historique).
  8. *Clôture journalière, rapport d'activité et versement de caisse* : bilan de fin de tournée via le module `rapport-journalier` (6 indicateurs synthétiques, formule de calcul exacte du montant en espèces à verser en caisse, 6 onglets chronologiques de vérification, impression thermique du ticket de bilan Bluetooth et export PDF de décharge).
  9. *Sécurité, conformité et profil Chef de recouvrement* : code de consentement journalier matinal (`DailyConsentGuard`), identification du terminal (Device ID), renouvellement de mot de passe obligatoire, mises à jour applicatives et délimitation claire avec l'espace dédié du Chef de recouvrement (`docs/recovery-manager/mobile.md`).
- **Générateur & RAG Index** : Compilation de l'ensemble des guides complets imprimables (`user-guide/docs/print_versions/guide_complet_commercial.md`, etc.) et régénération complète de l'index RAG IA à 74 fragments (`backend/src/main/resources/ai/user-guide-index.json`).

## Mobile — [2.30.0] — 2026-09-19

### Added

- Écran **Articles** : segment **Mon Stock** | **Catalogue** (titre inchangé).
- **Mon Stock** : liste stock commercial inchangée (quantité + prix crédit), SWR + infinite scroll.
- **Catalogue** : articles actifs (`state=ENABLED`), prix crédit seul, sans quantité ; SWR via `/articles/enabled` + cache SQLite.
- Colonne SQLite `articles.state` (migration v32) ; l’init reste sur `GET /articles` (ENABLED + DISABLED syncés pour références).
## Backend — [1.18.1] — 2026-09-19

### Fixed

- Crash-loop Logback après CD : UID `app` figé à **999**, entrypoint qui `chown` les volumes logs/photos puis passe en utilisateur non-root.

## Docs & Infra — 2026-09-19

### Added

- Règle Cursor : tout correctif Contabo doit être dans le repo Git avant (ou avec) le VPS, sinon le CD l’écrase.

### Fixed

- **Deploy —** `deploy.sh` / `rollback.sh` / `setup-server.sh` réalignent les bind mounts hôte sur UID 999 avant `up` (`fix-backend-bind-mounts.sh`) ; plus de `chown 100:101` Alpine dans la migration Contabo.

## Mobile — [2.29.1] — 2026-09-18

### Added

- Tests non-régression commande vs livraison directe tontine : sync unit (`tontine-delivery-sync.service.spec.ts`), smoke Playwright mock API S1/S2 (`tontine-delivery-order-smoke.spec.ts`), asserts stock/crédit backend renforcés.

## Mobile — [2.29.0] — 2026-09-17

### Added

- Livraison tontine : choix **Commande** vs **Livraison directe** à la validation (action sheet).
- Passage d'une commande tontine (`PENDING` / `VALIDATED`) à **Livrée** depuis la fiche membre (local-first + sync).
- Colonne SQLite `needsDeliverSync` (migration v31) pour synchroniser `PATCH …/deliver` après une commande déjà syncée.
- Sync : `POST /deliveries` pour les commandes, `POST /deliveries/distribute` pour la livraison directe, `PATCH /deliver` pour le passage livré.

## Backend — [1.17.2] — 2026-09-18

### Changed

- `TontineDeliveryServiceTest` : asserts explicites S1/S2 (crédit/stock never sur create commande ; called sur deliver/distribute).

## Backend — [1.17.1] — 2026-09-17

### Changed

- `deliverDelivery` met à jour `deliveryDate` au moment de la remise effective.
- Clarification OpenAPI : création = commande, `/distribute` = livraison directe.
- DTO livraison : exposition de `requestDate` et codes de consentement.

## Customer-space — [0.4.0] — 2026-09-17

### Added

- Déclaration Mobile Money de cotisation tontine : route `/tontines/:id/payment`, CTA sur le détail, API recipients/submit, affichage `INITIE` dans la timeline.
- E2E déclaration cotisation tontine (mocks recipients + POST).

## Frontend — [2.21.3] — 2026-09-18

### Fixed

- Dashboard v2 : input mois du date picker associé à un label (`id` / `for`) pour le quality gate Sonar (a11y).

## Frontend — [2.21.2] — 2026-09-18

### Fixed

- Dashboard v2 : date picker mois compact (label hors champ, affichage « Septembre 2026 », aligné au bouton Actualiser) ; grille KPI en 2 lignes (3 + 2).

## Frontend — [2.21.0] — 2026-09-17

### Added

- Onglet « Cotisations tontine » sur `/customer-payments` (liste / valider / rejeter) avec deep-link `?tab=tontine&id=`.
- Libellé de notification `TONTINE_PAYMENT_DECLARATION` dans la cloche et le hub `/notifications`.

## Backend — [1.17.0] — 2026-09-17

### Added

- Table `customer_tontine_mm_submission` (migration `V101`) pour les déclarations MM tontine customer-space.
- API customer : `GET/POST …/tontine/contributions/{memberId}/mobile-money(-recipients)`.
- API admin `/api/v1/customer-tontine-mm-submissions` (liste, validate → `TontineCollection`, reject).
- Type notif `TONTINE_PAYMENT_DECLARATION` routé vers `tontineCollector` uniquement.

## Frontend — [2.20.0] — 2026-09-17

### Added

- Cloche de notifications unifiée (déclarations Mobile Money, commandes customer-space, rattrapages tontine) dans le header.
- Toast login bas-droite (5 min) pour les profils SECRETARY / GESTIONNAIRE / ADMIN / PROMOTER lorsqu’il reste des opérations non lues.
- Pages `/notifications` (hub) et `/customer-payments` (validation des déclarations MM).
- Deep-links depuis chaque notification vers la page métier concernée.

## Backend — [1.16.0] — 2026-09-17

### Added

- Table unifiée `app_notification` + `app_notification_read` (migration `V100`) avec backfill des rattrapages tontine.
- API `/api/v1/app-notifications` (liste groupée, unread-count, mark-read) avec filtrage PROMOTER **par type** :
  - `PAYMENT_DECLARATION` / `CUSTOMER_ORDER` → commercial crédit (`target_collector`) uniquement
  - `TONTINE_CATCHUP` → commercial tontine (`tontine_collector`) uniquement
- Création automatique de notifications à la soumission MM, à la création de commande, et au rattrapage tontine ; résolution à la validation/rejet/changement de statut.
- API admin `/api/v1/customer-mobile-money-submissions` (liste INITIE, validate, reject).
- Filtrage des listes de commandes pour les PROMOTER sur `client.collector` uniquement.

## Mobile — [2.28.17] — 2026-09-17

### Fixed

- Tests de non-régression collectes tontine : après sync réussie, une seule ligne Sync (id serveur) et plus d’orphelin Local UUID ; purge d’une paire Local+Sync préexistante avant batch.

## Mobile — [2.28.16] — 2026-09-17

### Fixed

- Collectes tontine (sync hybride) : après un POST offline réussi, `markAsSynced` réécrit la PK locale vers l’id serveur avant de persister les champs V2 — plus de doublon Local UUID + Sync serveur dans SQLite, KPI et PDF.
- Purge automatique des orphelins Local déjà synchronisés (`purgeSyncedOrphans`) au démarrage tontine et avant chaque batch de sync collectes.

### Added

- Paramètre Plus **Autoriser les rapports antérieurs** (`allowPastDailyReports`, défaut off) : affiche un sélecteur de date sur le rapport journalier pour régénérer un PDF d’un jour passé (ex. 16/09/2026) après purge.
- Scénario ops : déployer 2.28.16 → ouvrir l’app (purge) → Plus activer le toggle → Rapport journalier choisir la date → PDF ; contrôler vs `GET /api/daily-commercial-reports?date=YYYY-MM-DD&commercialUsername=…`. Les collectes serveur restent saines (idempotence `reference`). Recouvrements non concernés (pas le même bug PK).

## Frontend — [2.19.0] — 2026-09-16

### Added

- Packaging d'achat sur la fiche article (carton/sac, unités/colis, prix gros et demi-gros de référence).
- Entrée de stock FIFO : modes Unitaire / Gros / Demi-gros avec préremplissage catalogue, aperçu qty/PU/total.
- Détail réception : résumé packaging (ex. « 3 cartons × 24 u = 72 u »).

## Backend — [1.15.0] — 2026-09-16

### Added

- Paramètre `ENABLED_AUTO_STOCK_PRICE_REALIGNMENT` : si activé, un changement de prix déclenche un job de réalignement (retour auto + re-sortie livrée) pour les stocks concernés, avec commentaires d'audit et identité du gestionnaire.
- Déclencheurs : `creditSalePrice` → stock commercial (mois courant) ; `sellingPrice` → stock tontine (année courante).
- Notes/commentaires sur demandes de sortie commercial et tontine (migration `V99`).

### Fixed

- Stock tontine : gel du prix à la création/livraison sur `sellingPrice` (plus `creditSalePrice`).
- Seed E2E articles : défaut `packaging_type = NONE` avant les INSERT V14 (évite l'échec NOT NULL sous Hibernate ddl-auto).

## Backend — [1.14.0] — 2026-09-16

### Added

- Packaging catalogue article (`packagingType`, `unitsPerPackage`, prix gros/demi-gros) — migration `V98`.
- Conversion gros/demi-gros → quantité unitaire + PU à l'entrée de stock, uniquement si FIFO actif.
- Trace packaging sur `StockReceptionItem` (mode, colis, snapshots).

## Frontend — [2.18.4] — 2026-09-15

### Added

- Encaissement crédit (modal mise) : affichage du reliquat client, option pour l’utiliser, clôture possible uniquement avec le reliquat si restant ≤ reliquat.
- Détail crédit : affichage systématique du reliquat client (y compris 0 FCFA).

## Mobile — [2.28.15] — 2026-09-15

### Changed

- Version bump pour relancer le pipeline CI / APK mobile (validation publication MinIO).

## Mobile — [2.28.14] — 2026-09-15

### Changed

- Workflows Android debug : alignement du setup SDK (`platform-tools` uniquement) pour éviter l’échec `Failed to find package 'tools'`.

## Mobile — [2.28.13] — 2026-09-15

### Fixed

- Recouvrement : le plan de reliquat n’utilise plus le montant à collecter comme espèces quand le champ cash est vide (plus de faux « nouveau reliquat »).
- Confirmation possible avec 0 FCFA d’espèces lorsque le reliquat couvre entièrement le montant (clôture du dernier solde).

## Backend — [1.13.3] — 2026-09-15

### Added

- `makeDailyStake` : consommation automatique du reliquat si cash + reliquat permettent de clôturer le crédit.
- `GET /api/v1/credits/{id}/client-reliquat` et champ `clientReliquatAmount` sur le détail crédit.

### Fixed

- Tests d’intégration : image MinIO Testcontainers basculée sur `quay.io/minio/minio` (Docker Hub `minio/minio` inaccessible / pull denied).

## Docs & Infra — 2026-09-15

### Fixed

- CI mobile : setup Android SDK (licences) pour débloquer `build-mobile` sur les runners récents.
- Pipeline APK (`build-mobile-apk` / `build-customer-space-apk` / `ci-customer-space`) : même correctif — plus de paquet SDK obsolète `tools` après acceptation des licences Google.
- Publication APK MinIO : téléchargement de `mc` via GitHub Releases (`dl.min.io` → HTTP 410).
- Publication APK MinIO : `curl` forcé en HTTPS (`--proto '=https' --tlsv1.2`) pour le Quality Gate SonarCloud (C Security Rating).
- Publication APK MinIO : buckets Contabo alignés (`elykia-mobile-releases[-test]`, idem customer-space) ; `mc mb` ne fait plus échouer le job si le bucket est déjà provisionné.
- CI / APK : plus d’`npm install -g @ionic/cli` non piné (résolvait `@types/node@*` → 404 npm) ; build via `npx ng build --configuration=production` + CLIs locaux.
- **CI APK —** promote manuel mobile / customer-space : le SHA prod est résolu depuis le dernier job `Build TEST APK` réussi (plus depuis le dernier déploiement CD TEST) ; échec explicite si un build TEST APK plus récent est encore en cours.
- **CI APK —** publication MinIO : logs de diagnostic (endpoint, bucket, access key masquée, `mc ls` des buckets visibles) pour comparer avec la console ; E2E Playwright retirés du packaging APK (restent dans `ci-mobile` / `ci-customer-space`).
- **Deploy Contabo —** script `mirror-minio-do-to-contabo.sh` + doc reprise mirror MinIO DO → OCI (objets seuls).

## Frontend — [2.18.3] — 2026-09-12

### Added

- Test E2E `@august-2026` : collecte tontine du jour + rattrapage mois précédent, KPI rapport journalier, cloche notifications secrétaire → deep-link rapport ; testids header / modal rattrapage / bouton fiche membre.

### Fixed

- E2E : candidat de mot de passe `Secret1234` pour `secret001` (init `application.yml`).

## Frontend — [2.18.2] — 2026-09-11

### Added

- Rapport journalier : KPI rattrapages tontine (nombre + montant) et deep-link `collector` / `startDate` / `endDate`.
- Header secrétaire/gestionnaire : badge notifications rattrapage, panel groupé par date métier, navigation vers le rapport journalier.

## Frontend — [2.18.1] — 2026-08-19

### Fixed

- Compilation production : le filtre carnet tontine n’envoie plus `'ALL'` dans `TontineMemberQueryParams.carnetVerified`, et une accolade orpheline du SCSS dashboard est retirée.

## Frontend — [2.18.0] — 2026-08-19

### Added

- Onglet Remise : plage Du / Au pour remettre seulement les versements d’un intervalle, sans forcer tout le mois.

### Changed

- Les dépenses de type Approvisionnement ne sont plus proposées à la déduction d’une remise.

## Frontend — [2.17.0] — 2026-08-19

### Added

- Vérification de carnet tontine : badge sur la fiche membre, bouton Vérifier/Annuler, sélection en masse, filtre Carnet et exports PDF vérifiés / à vérifier (`ROLE_TONTINE_CARNET_VERIFY`).

## Mobile — [2.28.12] — 2026-08-31

### Fixed

- Fiche client : correction compilation TypeScript lors de l’aperçu photo (`SafeUrl` → `string`).

## Mobile — [2.28.11] — 2026-08-31

### Fixed

- Fiche client : photo de profil affichée avec la même logique que la liste (fallback thumb/url/chemin local, `getPhotoUrl`, initiales si absent).

## Mobile — [2.28.10] — 2026-08-31

### Fixed

- Chef de recouvrement : reconnexion après déconnexion — restauration du plan du jour depuis le serveur au lieu de recréer un plan (contrainte `uk_rm_field_plan_active_day`).

## Mobile — [2.28.9] — 2026-08-31

### Fixed

- Login Chef de recouvrement : accès RM basé sur le profil/rôle uniquement — le flag Remote Config `recoveryManagerMobile` ne bloque plus la connexion ni n'affiche « module non activé ».

## Mobile — [2.28.8] — 2026-08-31

### Fixed

- Login Chef de recouvrement : plus de passage par l'initialisation commercial (`Chargement des infos commerciales`) — redirection directe vers `/rm/plan` ; détection RM renforcée (profil ou rôle `ROLE_RECOVERY_MANAGER`).
- Nouvelle distribution : rafraîchissement hybride du stock commercial en ligne (SWR) — affichage immédiat du cache local puis mise à jour depuis l'API, avec réconciliation des ventes offline non synchronisées.

### Added

- Wizard Plan du jour RM : bandeau « Aucun retard aujourd'hui » et empty-state si le portefeuille actif est vide ; possibilité de continuer vers l'application (contrôle carnet, changement de commercial).
- Dashboard Retards RM : message explicite quand le pack ne contient aucun retard.

### Changed

- Toast de téléchargement du pack RM adapté au cas « 0 retard » (clients + membres tontine).


## Mobile — [2.28.5] — 2026-08-20

### Changed

- Menu Options de la liste Clients (`Clients à Recouvrer`) aligné sur `elyk-action-sheet`.

### Fixed

- Dashboard ne reste plus « Hors ligne » après login : `resetAppData` ne réinitialise plus le statut réseau ; ping d’init + refresh au login et à l’entrée du dashboard mettent à jour le store.

## Mobile — [2.28.4] — 2026-08-20

### Changed

- CTA sélection client (recouvrement) en outline plus discret ; footer Imprimer le Rapport en navy ; consentement journalier et menus ActionSheet tontine (dashboard + détail membre) alignés DS ; alertes tontine via `elyk-alert`.

### Fixed

- Chevauchements hero/search/KPI : search-overlap −28px, KPI sans double overlap après search (distributions, tontine) ; liste Articles avec hero+search dans le même flux.

## Mobile — [2.28.3] — 2026-08-20

### Changed

- Menu popover fiche client et écran Modifier le client alignés sur le design system Elykia navy (cartes, champs, footer).

### Fixed

- Tontine : recherche repositionnée sous le hero (plus de chevauchement sur la 2ᵉ rangée de KPI).
- Dashboard : marge basse suffisante pour que la dernière action rapide ne soit plus masquée par la tab bar.

## Mobile — [2.28.2] — 2026-08-20

### Changed

- Écran de connexion : labels des champs hors chevauchement (structure `.elyk-field`) ; actions « web » et « restaurer » en liens discrets sous le statut, pour laisser « SE CONNECTER » en focus principal.

## Mobile — [2.28.1] — 2026-08-20

### Changed

- Gestion des commandes derrière le feature flag `ordersManagement` (défaut `false`) : guard routes, section Plus et raccourci Distributions masqués tant que le flag n'est pas activé via Remote Config.

## Mobile — [2.28.0] — 2026-08-20

### Added

- Domaine Commandes : page détail (`/tabs/orders/detail/:id`) avec lignes articles, badges statut/sync et actions Modifier/Supprimer si PENDING.

### Changed

- Liste des commandes branchée sur NgRx paginé + item compact DS (réf, client, montant, date, statut) ; create/edit via `base-transaction` aligné navy.
- Édition commande : hydratation client, persistance `clientId`, garde statut PENDING ; retour vers le détail après modification.

### Fixed

- Raccourci « Nouvelle Commande » depuis la liste Distributions (stub `console.log` → `/tabs/orders/new`).

## Mobile — [2.27.0] — 2026-08-20

### Changed

- Domaine Recouvrement : nouveau (create + credit-card, amount-input, reliquat), détail modal et reçu alignés sur le design system Elykia navy.

### Fixed

- FAB liste des recouvrements : lien mort `/tabs/more/recovery` remplacé par `/recovery`.

## Mobile — [2.26.0] — 2026-08-20

### Changed

- Domaine Tontine commercial : dashboard, détail membre, cotisation, inscription, livraison et reçus alignés sur le design system Elykia navy (heroes, KPI, cartes, search, footer sticky) ; suppression du thème violet legacy `#667eea`.

## Mobile — [2.25.0] — 2026-08-20

### Changed

- Onglet Plus / Paramètres et écrans enfants (sync manuelle, erreurs sync, mot de passe, localités, articles, recouvrements, rapport journalier) alignés sur le design system Elykia navy ; primitives `.elyk-settings-group` / `.elyk-settings-row`.

## Mobile — [2.24.1] — 2026-08-20

### Changed

- Historique recouvrements (détail distribution) : section en carte `.elyk-card`, lignes alignées sur le pattern liste, états vide/chargement/erreur DS.

## Mobile — [2.24.0] — 2026-08-20

### Changed

- Domaine Distributions : liste, item, détail modal, historique recouvrements, nouvelle/édition et modal de confirmation alignés sur le design system Elykia navy (heroes, KPI, cartes, search overlap, footer sticky).

## Mobile — [2.23.1] — 2026-08-20

### Changed

- Modal `client-selector` : hero navy, search en overlap, cartes clientes et avatars navy-pale, alignée sur le design system Elykia.

## Mobile — [2.23.0] — 2026-08-20

### Changed

- Design system commercial : navy Elykia poussé au-delà du shell RM (heroes lumineux, verre, KPI en overlap, tab bar flottante, login éditorial) sur login, dashboard, clientes, nouveau client et à recouvrer.

## Mobile — [2.22.1] — 2026-08-19

### Fixed

- Smoke Playwright : le dashboard tontine est vérifié via son titre, pas le `ion-content` caché de la page login encore dans la pile Ionic.

## Mobile — [2.22.0] — 2026-08-19

### Added

- Chef de recouvrement : transfert de commercial (crédit / tontine, ventes en cours) depuis l’onglet Clients, en hybride online-first avec file hors-ligne et sync prioritaire depuis Plus.

## Mobile — [2.21.1] — 2026-08-19

### Fixed

- Smoke Playwright : le dashboard tontine s’ouvre par navigation interne (sans rechargement) pour conserver la session mockée.

## Mobile — [2.21.0] — 2026-08-19

### Added

- Terrain chef de recouvrement : vérification unitaire et en masse des carnets tontine, badge Vérifié, file d’attente hors-ligne et sync depuis Plus.

## Backend — [1.13.2] — 2026-09-12

### Fixed

- `application.yml` : fusion des blocs `optimize:` dupliqués (client + notification hub) qui empêchaient le démarrage Spring Boot.

## Backend — [1.13.1] — 2026-09-12

### Added

- KPI rattrapage sur le rapport journalier du jour de saisie (`tontine_catchup_count` / `tontine_catchup_amount`) + PDF.
- Notifications rattrapage tontine pour secrétaire/gestionnaire (`/api/v1/tontine-catchup-notifications`).

## Backend — [1.13.0] — 2026-09-10

### Changed

- Authentification espace client : OTP SMS via **Notification Hub** (`POST /api/customer/auth/send-otp` et `/verify-otp`) à la place de Firebase Admin Phone Auth.
- `setup-pin` exige désormais `otpProofToken` (preuve HMAC après verify) au lieu de `firebaseIdToken`.

### Removed

- Dépendance `firebase-admin` et `FirebaseTokenVerifier` (vérification token Firebase espace client).

### Added

- Client OTP Notification Hub (`optimize.notification.hub.*`) aligné sur le contrat `OTP_CLIENT_INTEGRATION.md`.

## Backend — [1.12.8] — 2026-09-10

### Fixed

- Rapport journalier tontine : le cash d’un rattrapage alimente `totalAmountToDeposit` du **jour métier** (`collectionDate`), aligné sur « A Verser (Tontine) » — plus sur le jour de saisie.

## Backend — [1.12.7] — 2026-09-10

### Fixed

- Photos client : avec `optimize.client.s3-photo-migration.enabled=true`, create/update (`persistNewClient`, `photo-update`, batch) uploadent vers MinIO (thumbs + URLs) avec fallback outbox, au lieu de n’écrire que dans `PhotoStore`.
- `checkMissingPhotos` : une URL MinIO renseignée compte comme photo présente.

## Backend — [1.12.6] — 2026-09-10

### Fixed

- Collecte tontine : `commercial_username` et le rapport journalier utilisent le collector tontine du client (RM / secrétaire inclus), plus le username de l’opérateur.
- Annulation tontine après réaffectation : le rapport et le log restent sur le commercial historique de la collecte, pas sur le nouveau collector du client.

## Backend — [1.12.5] — 2026-09-10

### Fixed

- Rapport journalier tontine : les compteurs d’activité suivent `collectionDate` et le commercial persisté ; le cash à verser reste sur le jour de saisie (rattrapage).
- Annulation / reset tontine : reconstruction des totaux via `DailyTontineReportReconciler` depuis `tontine_collection`, sans décrément silencieux sur le mauvais jour.

## Backend — [1.12.4] — 2026-08-31

### Fixed

- Plan terrain chef de recouvrement : `POST /field-plans` flush la clôture du plan ACTIVE avant d’en insérer un nouveau, évitant la violation de contrainte `uk_rm_field_plan_active_day`.

### Changed

- `GET /recovery-manager/field-plans/collector-stats` : inclut le portefeuille actif (crédits ENABLED + commerciaux tontine session en cours) même sans retard ; quartiers issus du portefeuille si aucun retard.

## Backend — [1.12.3] — 2026-08-25

### Fixed

- Opération journalière : le reste à payer (liste et PDF) est net du reliquat client, comme pour les crédits en retard.

## Backend — [1.12.2] — 2026-08-19

### Fixed

- Liste clients : le filtre commercial matche aussi `tontineCollector`, `agencyCollector` et `recoveryCollector`, pas seulement le commercial crédit (recherche Elasticsearch, liste, KPI et export PDF).

## Backend — [1.12.1] — 2026-08-19

### Added

- Pack terrain RM : le DTO client expose `tontineCollector` en plus du commercial crédit.

## Backend — [1.12.0] — 2026-08-19

### Added

- Remise de période : `startDate` / `endDate` optionnels sur le résumé, la soumission et l’initiation pour lier seulement les versements de la plage.

### Changed

- Les dépenses de type Approvisionnement sont exclues des candidats et refusées à l’association d’une remise.

## Backend — [1.11.0] — 2026-08-19

### Added

- Flag `carnetVerified` sur le membre tontine (session courante), droit `ROLE_TONTINE_CARNET_VERIFY`, API unitaire/bulk et export PDF 3 colonnes (ordre alphabétique colonne d’abord).

## Frontend — [2.16.28] — 2026-08-18

### Fixed

- Playwright : le projet `golden-path` est de nouveau déclaré à côté de `smoke` et `august-2026` (`npm run test:e2e:golden` / pipeline `e2e.yml`).

## Backend — [1.10.10] — 2026-08-18

### Changed

- `GET /api/v1/credits/collector-transfers` : le détail des passations est paginé (`page` / `size`, 25 par défaut) pour éviter de tout charger en mémoire.

## Frontend — [2.16.27] — 2026-08-18

### Changed

- Transfert Ventes : tableau « Détail des ventes » paginé côté serveur (`mat-paginator`), avec rechargement au clic sur un couple et conservation de la page.

## Backend — [1.10.9] — 2026-08-17

### Changed

- Profil chef de recouvrement : `ROLE_CONSULT_CLIENT`, `ROLE_EDIT_CLIENT`, `ROLE_ASSIGN_CLIENT_COLLECTOR` et `ROLE_ASSIGN_CREDIT_COLLECTOR` attribués par défaut (nouveaux comptes et comptes existants, migration Flyway `V95`).

## Frontend — [2.16.26] — 2026-08-17

### Added

- E2E `W-P1-15` / `W-P1-16` : retrait d’une dépense sur remise PENDING (net recalculé, sans accusé) et plusieurs remises par période (versements déjà remis exclus du reste à remettre).

## Frontend — [2.16.25] — 2026-08-17

### Added

- E2E `W-P1-13` / `W-P1-14` : bilan tontine annuel (collectes − versements) et répartition des cotisations par commercial avec badge Actuel.

## Frontend — [2.16.24] — 2026-08-17

### Added

- E2E `W-P1-10` / `W-P1-11` : transfert async des ventes `INPROGRESS` depuis la liste clients (historique collector, restauration COM020) et champs commerciaux gated à l’édition.

## Frontend — [2.16.23] — 2026-08-17

### Added

- E2E `W-P1-08` / `W-P1-09` : case recherche uniquement par référence, et lien stock mensuel source vers le modal des ventes.

## Frontend — [2.16.22] — 2026-08-17

### Added

- E2E `W-P1-05` à `W-P1-07` : exports PDF reste clients, stock mensuel (qté panneau = PDF) et fiche client navy.

## Frontend — [2.16.21] — 2026-08-17

### Added

- E2E `W-P1-01` à `W-P1-04` : bilan crédit annuel (2 rangées KPI, formule reste commercial, reste client live, modal infinie + lien fiche).

## Frontend — [2.16.20] — 2026-08-17

### Changed

- E2E août : `recov001` doit avoir la gestion clients et le changement de commercial (JWT + menu Clients + colonnes de sélection).

## Backend — [1.10.8] — 2026-08-17

### Fixed

- Collecte tontine : une `collectionDate` égale à aujourd’hui n’est plus traitée comme rattrapage (collecte live, comme si le champ était absent).

## Mobile — [2.20.9] — 2026-08-18

### Added

- E2E `RM-P1-04` : arrange API d’un membre tontine COM020 `SESSION_INPROGRESS` (session année en cours) avant le pack, puis contrôle mois-par-mois CONFORME/ECART + badge Terrain.
- E2E `RM-P1-05` à `RM-P1-08` : édition client (téléphone, GPS, quarter lecture seule, MLL dérivé), ordre de sync Plus, barre session limitée à Retards/Plus, KPI Clôturé du jour + badge file d’attente.

## Mobile — [2.20.8] — 2026-08-18

### Added

- E2E `RM-P1-01` à `RM-P1-03` : plafond 3 commerciaux + toast, modal localités avec recherche, contrôle carnet crédit CONFORME/ECART + badge du jour. `RM-P1-04` skip si le pack n’a aucun membre tontine pour l’année de session en cours.

## Mobile — [2.20.7] — 2026-08-18

### Added

- E2E `M-P1-01` à `M-P1-05` : création client online-first, fallback 4xx hors ligne, SWR listes, budget livraison V1/V2. `M-P1-03` skip si aucun crédit COM020 ; `M-P1-06` skip Playwright (onglets inaccessibles depuis la pile tontine).

## Mobile — [2.20.6] — 2026-08-17

### Added

- E2E `RM-P0-06` : clôture terrain hors-ligne (backend arrêté), file Plus, un POST `close-credits` à la reconnexion.

## Mobile — [2.20.5] — 2026-08-17

### Added

- E2E `RM-P0-04` : wizard plan du jour (commerciaux, localités, téléchargement pack) jusqu’au shell Retards/Terrain/Clients/Plus.

### Changed

- M-P0-03 (reload init-safe) n’est pas joué en navigateur : le reload Playwright efface le stockage local, contrairement à l’APK.

## Mobile — [2.20.4] — 2026-08-17

### Changed

- E2E `M-P0-02` : collecte tontine hors-ligne après arrêt réel du backend, sync manuelle à la relance, puis contrôle API (un seul POST 2xx).

## Mobile — [2.20.3] — 2026-08-17

### Fixed

- Sync des cotisations du jour : `collectionDate` n’est envoyée que pour un vrai rattrapage (date strictement antérieure), ce qui évite le rejet serveur « date de rattrapage ».
- Ping `/actuator/health` : timeout 4 s pour ne pas bloquer l’écran d’initialisation quand le backend est arrêté.
- Init hors-ligne : pose `initialization_complete` pour éviter la boucle `/initial-loading` ↔ `/tabs`.

### Added

- E2E hybrid tontine (`M-P0-01` online) et parcours in-app (Cotiser, onglet Plus → sync manuelle).

## Backend — [1.10.7] — 2026-08-17

### Fixed

- Changement de commercial : rejet si le nouveau username est identique à l’actuel (vente unitaire, bulk ventes, bulk clients, `assign-collector`).

## Frontend — [2.16.19] — 2026-08-17

### Fixed

- Contrôle UI du changement de commercial : avertissement si le commercial sélectionné est déjà celui des ventes/clients choisis (listes + fiche crédit).

## Frontend — [2.16.18] — 2026-08-17

### Added

- Suite E2E Playwright `august-2026` (permissions KPI / change-collector, paramètre tontine V1/V2) rejouable via `npm run test:e2e:august`.

## Mobile — [2.20.2] — 2026-08-17

### Added

- Suite E2E Playwright shell chef de recouvrement (`@rm` / `@august-2026`) : login `/rm`, gate plan, refus commercial.

## Backend — [1.10.6] — 2026-08-17

### Fixed

- Éviction des caches listes clients (`clients-page`, `clients-by-commercial-page`) après changement de commercial depuis les ventes (unitaire / bulk) et après le transfert async des crédits `INPROGRESS`.

## Backend — [1.10.5] — 2026-08-17

### Added

- Permission `ROLE_ASSIGN_CREDIT_COLLECTOR` (migration Flyway `V94`) pour le changement de commercial sur les ventes (liste bulk et fiche crédit).
- Transfert async des ventes `INPROGRESS` depuis le modal liste clients (`transferInProgressCredits`) : historisation `credit_collector_history` et mise à jour set-based par lots.

### Changed

- Édition client (`PUT /api/v1/clients/{id}`) et `assign-collector` : détection des changements `collector` / `tontineCollector` avec historisation `client_collector_history` (même flux que le bulk).
- Endpoints `change-collector` / `bulk-change-collector` crédits et `bulk-assign-collectors` clients protégés par `@PreAuthorize`.

## Backend — [1.10.4] — 2026-08-17

### Fixed

- Cycle de beans Spring entre `TontineAllocationMigrationService` et `TontineAllocationMigrationJobRunner` (injection `@Lazy` côté runner).

## Backend — [1.10.3] — 2026-08-14

### Added

- Permissions KPI financiers par page (`ROLE_KPI_FINANCIER_*`) : migration Flyway `V93` (rôles, profils cibles et copie sur les comptes existants, hors chef de recouvrement).

### Security

- Les agrégats financiers (CA, marges, totaux, bilans, KPI BI/dépenses) exigent désormais la permission de la page correspondante ; le chef de recouvrement conserve les listes opérationnelles et le recouvrement.

## Frontend — [2.16.17] — 2026-08-17

### Added

- Liste clients : case « Transférer automatiquement les ventes… » dans le modal de changement de commercial (ventes `INPROGRESS` transférées en async côté backend).

### Changed

- Changement de commercial ventes et fiche crédit : contrôle par `ROLE_ASSIGN_CREDIT_COLLECTOR` (plus masquage par profil promoteur / chef de recouvrement).
- Liste clients : bulk changement de commercial visible via `ROLE_ASSIGN_CLIENT_COLLECTOR` uniquement (feature flag `clientBulkAssignCollector` retiré de l’UI).
- Formulaire client (édition) : champs commerciaux crédit/tontine modifiables seulement avec `ROLE_ASSIGN_CLIENT_COLLECTOR`.

## Frontend — [2.16.16] — 2026-08-14

### Added

- Masquage des bandeaux KPI financiers selon la permission de chaque page ; le rapport journalier ne conserve que l’onglet Recouvrement terrain sans le rôle KPI.

### Changed

- Module `dashboard` migré en lazy-loading (`loadChildren`), URL `/home` inchangée.

## Backend — [1.10.2] — 2026-08-14

### Added
- `TontineCollectionRespDto` expose `societyShareAmount`, `advanceToNextMonth` et `contributionMonth` pour le mobile.

## Backend — [1.10.1] — 2026-08-14

### Changed
- Validation stricte de `TONTINE_SOCIETY_SHARE_VERSION` : seules les valeurs `V1` et `V2` sont acceptées (normalisation en majuscules).

## Backend — [1.10.0] — 2026-08-14

### Added
- Part société tontine V1/V2 : paramètre `TONTINE_SOCIETY_SHARE_VERSION` (défaut V1), politiques d’allocation extraites (`V1TontineAllocationPolicy`, `V2TontineAllocationPolicy`).
- V2 : prélèvement uniquement sur les mois réellement cotisés (y compris rattrapage), capital pouvant dépasser 31 jours/mois, flag API `advanceToNextMonth`.
- Job async de migration à la bascule : snapshot par membre, recalcul keyset (`id > lastId ORDER BY id`), verrouillage des écritures tontine pendant le job.
- Endpoints `GET /allocation-migration/status` et `POST /sessions/current/recalculate-allocations`.
- Migration `V92__tontine_collection_allocation_v2.sql` (champs collecte + tables run/snapshot).
- `ParameterUpdatedEvent` et `ParameterService.getValue`.

## Frontend — [2.16.15] — 2026-08-14

### Changed
- Paramètre `TONTINE_SOCIETY_SHARE_VERSION` : sélection V1/V2 (plus de saisie libre).
- Module `parameters` migré en lazy-loading (`loadChildren`).

## Frontend — [2.16.14] — 2026-08-14

### Added
- Bandeau d’alerte sur les pages tontine pendant le recalcul des parts société (progression, blocage des actions d’écriture).

## Backend — [1.9.16] — 2026-08-14

### Added
- Bilan tontine annuel par commercial : total des collectes réellement enregistrées, versements tontine et reste à verser.
- Répartition des cotisations d’un membre par commercial collecteur, avec identification du commercial actuellement en charge.
- Migration `V91__tontine_yearly_indexes` pour accélérer les agrégats annuels et le détail membre.

## Frontend — [2.16.13] — 2026-08-14

### Added
- Rapport journalier : carte « Bilan tontine » présentant les collectes, les versements et le reste annuel du commercial.
- Fiche membre tontine : répartition du total cotisé entre les commerciaux ayant enregistré les collectes, avec badge « Actuel ».

## Backend — [1.9.15] — 2026-08-14

### Added
- Migration `V90__yearly_portfolio_indexes` : indexes partiels sur `credit_collector_history`, `credit` et `credit_timeline` pour accélérer le bilan annuel (stock 01/01, créances reçues/cédées, reste live).

## Backend — [1.9.14] — 2026-08-14

### Changed
- Bilan annuel crédit (option B) : stock d'ouverture au 01/01, créances reçues/cédées (passations), portefeuille confié ; `remainingAtCommercialAmount` = portefeuille − versements.
- « Reste chez le client » : somme live de tous les crédits encore dus chez le commercial (sans filtre `beginDate` sur l'année) ; modal et export PDF alignés.

## Frontend — [2.16.12] — 2026-08-14

### Changed
- Bilan crédit du rapport journalier : deux rangées KPI (stock ouverture, ventes, reçues, cédées ; portefeuille confié, versements, reste commercial, reste client live).
- Modal « Reste chez le client » : libellés portefeuille live actuel, KPI portefeuille confié.

## Backend — [1.9.13] — 2026-08-13

### Changed
- Bilan annuel crédit : `remainingAtCommercialAmount` (ventes − versements) et `remainingAtClientAmount` (somme des `totalAmountRemaining`).

## Frontend — [2.16.11] — 2026-08-13

### Changed
- Bilan crédit du rapport journalier : KPI navy (4 cartes), libellés « Reste chez le commercial » / « Reste chez le client » (détail au clic).

## Backend — [1.9.12] — 2026-08-13

### Added
- Bilan annuel crédit : champ `totalCreditPaidOnCreditsAmount` (somme des `totalAmountPaid` des crédits débutés dans l’année).

## Frontend — [2.16.10] — 2026-08-13

### Added
- Rapport journalier : sous « Versements Crédit », affichage secondaire du payé consigné sur les crédits de l’année.

## Backend — [1.9.11] — 2026-08-13

### Fixed
- Export PDF « Reste chez les clients » : correction du formatage Thymeleaf (`formatDecimal` / séparateur `WHITESPACE`) qui provoquait une erreur 500 au parsing du template.

## Backend — [1.9.10] — 2026-08-13

### Fixed
- Export PDF stock mensuel (`GET /api/commercial-stocks/export/pdf`) : données lues depuis le `CommercialMonthlyStock` (collector/année/mois), alignées sur le dashboard, thème navy.

## Frontend — [2.16.9] — 2026-08-13

### Fixed
- Dashboard stock mensuel : export PDF paramétré par commercial/année/mois (mêmes quantités que le panneau) ; bouton **Télécharger rapport** en style navy `.btn-download`.

## Backend — [1.9.9] — 2026-08-13

### Added
- Endpoints `GET /api/daily-commercial-reports/yearly-remaining-credits` (pagination) et `/export/pdf` : liste allégée des crédits encore dus sur l’année (projection minimale, PDF navy).

## Frontend — [2.16.8] — 2026-08-13

### Added
- Rapport journalier : le KPI « Reste chez les clients » ouvre un modal paginé (infinite scroll) avec lien vers la fiche crédit et export PDF.

## Backend — [1.9.8] — 2026-08-13

### Changed
- Fiches PDF stock (demandes de sortie et retours, commercial et tontine) : pagination `n/N` en pied de page navy.

## Backend — [1.9.7] — 2026-08-13

### Added
- Export PDF `GET /api/v1/clients/by-commercial/{commercial}/export/pdf` (fiche client par commercial, KPIs, groupement par quartier).
- Thème PDF navy réutilisable (`PdfHtmlRenderer`, `PdfDocumentIdentity`) : en-tête AMENOUVEVE-YAVEH / TOKOIN HÔPITAL, pagination `n/N`.

## Frontend — [2.16.7] — 2026-08-13

### Added
- Liste clients : bouton **Fiche Client PDF** visible uniquement lorsqu’un commercial est sélectionné, pour télécharger la liste complète de ses clients.

## Backend — [1.9.6] — 2026-08-13

### Changed
- Rattrapage crédit : la date de début doit être comprise entre le 1er et le dernier jour du mois du stock source ; à défaut, le dernier jour du mois est utilisé.

## Frontend — [2.16.6] — 2026-08-13

### Changed
- Formulaire rattrapage : le datepicker de début est limité au mois du stock mensuel sélectionné (défaut = dernier jour du mois).

## Backend — [1.9.5] — 2026-08-13

### Fixed
- Recherche avancée crédits : les références contenant un tiret (ex. `RAT-YVG7ZNJ3`) ne sont plus interprétées comme une plage de dates et filtrent correctement les résultats.

### Added
- Recherche avancée : option `searchByReference` pour filtrer uniquement sur la référence crédit.
- Fiche crédit (`GET /credit/{id}`) : expose `sourceMonthlyStocks` (stock mensuel source déduit de `stock_item_id`).

## Backend — [1.9.4] — 2026-08-13

### Added
- Historique des remises : chaque ligne inclut la liste des versements liés (`deposits`) avec commercial, montants et référence.

## Frontend — [2.16.5] — 2026-08-13

### Fixed
- Liste crédits : recherche par référence rattrapage (`RAT-*`) retourne désormais le crédit attendu au lieu de toute la liste.

### Added
- Recherche avancée crédits : case « Rechercher uniquement par référence ».
- Fiche crédit : lien cliquable vers le stock mensuel source, ouvrant le modal des ventes du stock sur le dashboard.

## Frontend — [2.16.4] — 2026-08-13

### Added
- Historique des remises : ligne extensible affichant les versements par commercial pour chaque remise reçue.

## Backend — [1.9.3] — 2026-08-13

### Fixed
- Migration V89 : correction du backfill V88 qui liait tous les versements du mois à une remise déjà reçue ; seuls les versements antérieurs à la soumission et couverts par le montant de la remise restent liés.

## Frontend — [2.16.3] — 2026-08-13

### Fixed
- Historique des remises : statut « Reçu » pour une remise individuelle (au lieu de « Tout remis » réservé au résumé période).

## Backend — [1.9.2] — 2026-08-13

### Changed
- Remises mensuelles : plusieurs remises par période possibles ; seuls les versements non encore remis (`remittance_id` null) sont proposés.
- Migration V88 : lien `cash_deposit.remittance_id`, suppression contrainte unique `(year, month)`.
- Annulation versement : bloquée uniquement si le versement est déjà inclus dans une remise (PENDING ou RECEIVED).

## Frontend — [2.16.2] — 2026-08-13

### Changed
- Onglet Remise : affiche le reste à remettre et le montant déjà remis ; statut « Nouveau versement » quand des versements subsistent après une remise reçue.

## Backend — [1.9.1] — 2026-08-13

### Changed
- Historique des remises : tri par défaut `id DESC` (dernières remises en premier) avec pagination Spring (`page`, `size`).

## Frontend — [2.16.1] — 2026-08-13

### Changed
- Onglet Remise : historique paginé côté backend (10 par page), tri `id DESC`, contrôles de pagination.

## Backend — [1.9.0] — 2026-08-12

### Added
- Validation gestionnaire des entrées de stock : statuts `PENDING`, `VALIDATED`, `REFUSED`, `CANCELLED` sur `StockReception`.
- Endpoints `POST /api/v1/stock-receptions/{id}/validate` et `POST /api/v1/stock-receptions/{id}/refuse`.
- Migration V87 : champs audit (`validatedBy`, `refusedBy`, `cancelledBy`, etc.) et défaut `PENDING` pour les nouvelles réceptions.

### Changed
- `makeStockEntries` crée une réception `PENDING` sans impact stock, FIFO, historique ni dépense.
- `cancelReception` : abandon sans reverse si `PENDING` (créateur ou gestionnaire/admin) ; reverse stock réservé à l'ADMIN sur `VALIDATED`.

## Frontend — [2.16.0] — 2026-08-12

### Added
- Liste et détail réceptions : badges statut, filtre, KPI « en attente », actions Valider / Refuser / Abandonner / Annuler selon rôle.
- Entrée stock (`inventory-add`, quick entry) : message et redirection vers `/stock/receptions` en attente de validation.

## Backend — [1.8.0] — 2026-08-12

### Added
- Remise au gestionnaire : association de dépenses avec calcul du montant net (total versé − dépenses).
- Table de liaison `cash_period_remittance_expense` (migration V86) ; colonnes `expense_amount` / `net_amount`.
- Accusé réception (`acknowledge`) accepte un sous-ensemble de dépenses (retrait par le gestionnaire) avec recalcul.
- Verrou : update/delete dépense refusé si liée à une remise `RECEIVED`.

## Frontend — [2.15.0] — 2026-08-12

### Added
- Onglet Remise : sélecteur de dépenses (pré-cochées par période), KPIs Dépenses + Net en temps réel.
- Contrôle gestionnaire en `PENDING` : retrait de dépenses avec recalcul du net avant réception.
- Historique des remises : colonnes Dépenses et Net.
- Liste dépenses : badge « Comptabilisée » + actions éditer/supprimer désactivées si remise `RECEIVED`.
- Formulaire dépenses : mode lecture seule avec bannière si comptabilisée.

## Mobile — [2.20.1] — 2026-08-17

### Added

- Page Plus du chef de recouvrement : affichage de la version et bouton « Mettre à jour l'application » (même flux in-app Android que les commerciaux).

## Mobile — [2.20.0] — 2026-08-14

### Added
- Calcul local tontine V1/V2 selon le dernier `TONTINE_SOCIETY_SHARE_VERSION` synchronisé, avec replay des collectes hors-ligne.
- Persistance SQLite des champs d’allocation (`societyShareAmount`, `contributionMonth`, `advanceToNextMonth`) et des totaux membre (`societyShare`, `availableContribution`, `validatedMonths`, `currentMonthDays`).
- Payload de sync des collectes enrichi (`collectionDate`, `advanceToNextMonth`) et réconciliation online-first avec la réponse serveur.
- Indication « estimation hors-ligne » sur le reçu et le budget de livraison lorsque des collectes ne sont pas synchronisées.
- Retry manuel des erreurs de sync `tontine-collection`.

### Changed
- Chargement des paramètres désormais attendu jusqu’à l’écriture SQLite, et inclus dans `initializeAllData`.

## Mobile — [2.19.8] — 2026-08-12

### Changed
- Sync photos commercial hybride : téléchargement des thumbs MinIO (`profilPhotoThumbUrl` / `cardPhotoThumbUrl`) pour offline, avec fallback batch bytes PhotoStore pour les clients non migrés.

## Frontend — [2.14.8] — 2026-08-12

### Changed
- Fiche client : affichage photo via URL MinIO (`profilPhotoUrl` / thumb) en priorité, fallback stream PhotoStore legacy.

## Backend — [1.7.2] — 2026-08-12

### Added
- Migration PhotoStore → MinIO (`PhotoMigrationJob`, endpoint admin `POST /api/v1/admin/migrate-photos`, bootstrap optionnel `optimize.client.migrate-photo.enabled`).
- `ClientRespDto` / requêtes JPQL : exposition `profilPhotoThumbUrl` / `cardPhotoThumbUrl`.

## Mobile — [2.19.7] — 2026-08-12

### Added
- Liste Clients RM : avatar circulaire (thumbnail MinIO `profilPhotoThumbUrl`, fallback initiales).

## Backend — [1.7.1] — 2026-08-12

### Added
- Thumbnails MinIO (Thumbnailator) : upload original + `thumb.jpg`, outbox photo avec thumbs, URLs profil dans le pack offline RM (`profilPhotoUrl` / `profilPhotoThumbUrl`).

## Mobile — [2.19.6] — 2026-08-12

### Changed
- Barre de session RM limitée aux onglets **Retards** et **Plus** (retirée de Plan, Terrain, Clients).

## Mobile — [2.19.5] — 2026-08-12

### Added
- **RM session —** barre d’identité (username chef de recouvrement) + indicateur En ligne / Hors ligne (ping backend, refresh 30s) sur Plan, Retards, Terrain, Clients et Plus.

## Mobile — [2.19.4] — 2026-08-11

### Fixed
- Scroll RM (Retards / Terrain / Clients / Plus) : contenu enveloppé dans `ion-content`.

### Changed
- Recherche Clients RM : barre arrondie (navy) ; en-têtes de groupes libellés « Localité · … ».

## Mobile — [2.19.3] — 2026-08-11

### Changed
- Plan du jour RM : sélection des **localités** via modal multi-select + recherche (plus de chips exhaustifs) ; libellé métier « Localités » (champ `quarter` inchangé).
- Boutons Continuer en sticky pour rester accessibles.

## Mobile — [2.19.2] — 2026-08-11

### Fixed
- Typage `tontineFieldControlsToday` dans le pack RM (plus de `unknown[]` / erreur `status` sur Terrain).

## Mobile — [2.19.1] — 2026-08-11

### Fixed
- Compilation Terrain RM : typage du statut de contrôle tontine du jour (`unknown[]`).

## Mobile — [2.19.0] — 2026-08-11

### Added
- **RM contrôle carnet tontine (V2) —** pack offline avec membres + mois système, sheet mois-par-mois, file `rm_tontine_field_controls` + sync via `POST /tontines/members/{id}/field-controls`.
- Onglet Terrain : liste tontine par commercial/quartier + badge CONFORME/ECART du jour.
- Sync Plus : contacts → contrôles crédit → contrôles tontine → clôtures.

## Backend — [1.7.0] — 2026-08-11

### Added
- **Offline pack RM —** `includeTontine=true` peuplé : membres `SESSION_INPROGRESS` (filtre `tontineCollector` + quarters), mois 2–11 avec montants système, contrôles tontine du jour.

## Mobile — [2.18.0] — 2026-08-11

### Added
- **RM contrôle carnet crédit —** sheet hybrid (CONFORME/ECART), file offline + sync idempotente via `POST /credits/{id}/field-controls`.
- Bouton Contrôle sur le dashboard Retards + badge statut du jour.

## Mobile — [2.17.0] — 2026-08-11

### Added
- **RM clients —** édition hybrid téléphone + géoloc (`latitude`/`longitude`/`mll`) depuis l’onglet Clients.
- File offline contacts + sync (avant les clôtures) dans Plus.

## Backend — [1.6.2] — 2026-08-11

### Added
- **`PATCH /api/v1/recovery-manager/clients/{id}/contact`** — phone + géoloc, scoping au plan ACTIVE du jour.
- **ClientService.updatePhoneAndGeo** — mise à jour contact limitée (+ génération `mll`).

## Mobile — [2.16.0] — 2026-08-11

### Added
- **RM clôture hybrid —** sheet total/partiel, `OnlineFirstWriteCoordinator` → `close-credits`, file offline `rm_close_ops` + sync depuis Plus.
- KPI « Clôturé » du jour et badge file d’attente sur le dashboard Retards.

## Backend — [1.6.1] — 2026-08-11

### Added
- **close-credits —** champ `reference` optionnel (idempotence mobile) ; replay même référence = succès sans double écriture.
- Montant clôture en `@PositiveOrZero` (aligné cas restant net 0 / reliquat).

## Mobile — [2.15.0] — 2026-08-11

### Added
- **Chef de recouvrement —** shell mobile dédié (`/rm`) : tabs Retards / Terrain / Clients / Plus, design navy `#003366`.
- **Plan du jour —** wizard 1–3 commerciaux + quartiers (`client.quarter`) + téléchargement pack offline.
- **Feature flag** `recoveryManagerMobile` (actif par défaut) ; auth RM sans redirection SSO web.

## Backend — [1.6.0] — 2026-08-11

### Added
- **Field day plan —** table `recovery_field_day_plan` (V85) + APIs `field-plans` (CRUD jour, collector-stats, offline-pack).

## Docs & Infra — 2026-09-10

### Changed
- **Deploy Contabo —** `docker-compose.prod.yml` / `test.yml` = stack Contabo (FE/BE/DB, MinIO common-infra). Anciens stacks DigitalOcean avec MinIO embarqué renommés en `docker-compose.DO.yml` / `DO-test.yml`.
- **CI customer-space —** Node.js `20.19.3` → `22` dans `ci-customer-space.yml` et `build-customer-space-apk` pour satisfaire `@capacitor/cli` 8.4 (`NodeJS >=22`).
- **CI customer-space —** `google-services.json` : écriture via env + validation JSON ; si le secret `CUSTOMER_SPACE_GOOGLE_SERVICES_JSON` est vide, le fichier n’est pas créé (évite `processDebugGoogleServices` / JSON malformé).

## Docs & Infra — 2026-08-13

### Added
- Skill Cursor `elykia-pdf-style` : tout nouveau PDF backend doit utiliser le thème navy et `PdfHtmlRenderer`.

## Docs & Infra — 2026-08-11

### Added
- **Spec —** Chef de Recouvrement mobile : écrans premium (navy `#003366`) + contrats API + hybrid-first — `.kiro/specs/recovery-manager-mobile/screens-and-api.md`.

## Docs & Infra — 2026-08-10

### Added
- **Deploy —** migration DigitalOcean → Contabo : `migrate-do-to-contabo.sh`, compose slim `docker-compose.contabo-{prod,test}.yml`, guide `CONTABO_MIGRATION.md` (Postgres + MinIO → OCI, shared-traefik, Grafana/pgAdmin partagés).
- **Deploy —** exemple d’env Contabo `.env.contabo.prod.example`.

### Changed
- **Deploy —** README : liens migration Contabo ; landing-page DNS documenté en Proxied (aligné shared-traefik DNS-01).

## Backend — [1.5.6] — 2026-08-10

### Fixed
- Gestion des retards : le montant restant (liste, KPI, PDF) est net du reliquat client ; la clôture terrain consomme le reliquat pour solder le crédit tout en n’encaissant que le cash dû.

## Frontend — [2.14.7] — 2026-08-10

### Fixed
- Clôture des retards : validation autorisant un encaissement à 0 lorsque le restant net (après reliquat) est déjà soldé.

## Backend — [1.5.5] — 2026-08-10

### Changed
- Export PDF membres tontine par commercial : tri `quarter` / `lastname` / `firstname` ; requêtes allégées (projection + agrégats mensuels SQL) pour les gros portefeuilles.

## Frontend — [2.14.6] — 2026-08-08

### Changed
- Tontine : boutons d’export PDF protégés par le nouveau rôle `ROLE_TONTINE_MEMBER_PDF` (et `ROLE_ADMIN`).

## Backend — [1.5.4] — 2026-08-08

### Added
- Permission `ROLE_TONTINE_MEMBER_PDF` (constante + initialisation `application.yml`, assignée au profil ADMIN).

### Changed
- Export PDF membres par commercial : détail du nombre et du montant cotisé par mois pour chaque client ; endpoints protégés par `ROLE_TONTINE_MEMBER_PDF`.

## Frontend — [2.14.5] — 2026-08-08

### Added
- Tontine : bouton « Télécharger » (PDF) sur la liste des membres lorsqu’un commercial est sélectionné, et sur la fiche membre pour l’export des cotisations — visibles uniquement avec `ROLE_REPORT` ou `ROLE_ADMIN`.

## Backend — [1.5.3] — 2026-08-08

### Added
- Export PDF des membres tontine d’un commercial (session en cours : total contribué, part société, total disponible) et export PDF du détail des cotisations d’un membre (`GET /api/v1/tontines/members/export/pdf`, `GET /api/v1/tontines/members/{id}/export/pdf`).

## Docs & Infra — 2026-08-04

### Added
- `docs/sql/rapport_transferts_commerciaux.sql` : requêtes de rapport passation (synthèse COM014→COM013, détail, agrégats par couple / sortant / entrant), avec déduplication 1 crédit = 1 fois (dernière passation).
- `docs/sql/diagnostic_stock_recovery.sql` §9 : diagnostic disparité KPI stock vendu vs rapport créances (`begin_date`), cas COM007/mai, export périmètre stock.

### Changed
- `docs/sql/rapport_transferts_commerciaux.sql` : agrégats basés sur `DISTINCT ON (credit_id)` pour éviter le double comptage des ventes multi-passations.
- `backend/src/main/resources/db/business/request.sql` : export ventes aligné sur le périmètre stock mensuel (history + `stock_item_id`) au lieu de `begin_date` seul.

## Docs & Infra — 2026-08-02

### Added
- Pipeline CD (`cd.yml`) : après un promote manuel test → prod réussi, le job `promote-stop-test` arrête la stack test (`docker compose ... elykia-test ... down`).

## Frontend — [2.14.4] — 2026-08-04

### Changed
- Modal « Valeur stock vendu » : alignement à droite des en-têtes Montant total / Imputé stock ; lignes et références cliquables vers la fiche crédit.

## Frontend — [2.14.3] — 2026-08-04

### Changed
- Modal « Valeur stock vendu » : mise en forme alignée palette ELYKIA (header navy, KPI à bande, tableau, badges statut, bouton Fermer).
- Transfert Ventes : sous-titre précisant qu’un crédit n’est compté qu’une fois (dernière passation).

## Frontend — [2.14.2] — 2026-08-04

### Changed
- Page et menu renommés en « Transfert Ventes » ; alignement des en-têtes et montants (colonnes numériques à droite) sur les tableaux de passation.

## Frontend — [2.14.1] — 2026-08-04

### Changed
- Menu « Transfert Ventes » visible pour les profils `GESTIONNAIRE`, `SECRETARY`, `RECOVERY_MANAGER`, `ADMIN` et `SUPER_ADMIN` (aligné sur `application.yml`).

## Frontend — [2.14.0] — 2026-08-04

### Added
- Page `/credit/transferts-commerciaux` : rapport global des passations de commercial (KPI, filtres sortant/entrant/période, agrégat par couple, détail des ventes avec lien fiche crédit).

## Frontend — [2.13.0] — 2026-08-04

### Added
- Stock mensuel : clic sur le KPI « Valeur Stock Vendu » ouvre la liste des ventes liées (référence, client, montant, date, valeur imputée).

## Frontend — [2.12.16] — 2026-08-02

### Fixed
- E2E golden path : sélecteurs `e2e-credit-row` limités aux éléments `:visible` (évite le conflit table desktop / carte mobile)

## Frontend — [2.12.15] — 2026-08-02

### Changed
- Fiche membre tontine — contrôle terrain : détail mois en format lisible (`Mois` puis `Système | Carnet | Écart`), empilé sur mobile.

## Frontend — [2.12.14] — 2026-08-02

### Changed
- Modals contrôle terrain (crédit et tontine) : style aligné sur le modal de mise (header navy, bloc info avec bordure gauche, champs et boutons arrondis) sans KPI.

## Frontend — [2.12.13] — 2026-08-02

### Changed
- Contrôle terrain crédit et tontine : envoi API depuis la modal avec garde anti-double-clic (`isSubmitting`), référence d’idempotence générée une seule fois à l’ouverture, boutons désactivés pendant l’enregistrement.

## Frontend — [2.12.12] — 2026-07-30

### Added
- Fiche membre tontine : bouton « Contrôle terrain » (chef de recouvrement) pour saisir, mois par mois, le total marqué dans le carnet client.
- Modal de saisie terrain tontine : sélection multi-mois, montant carnet par mois, comparaison avec le total système du mois, note optionnelle.
- Fiche membre tontine : section conditionnelle « Contrôle terrain » (affichée uniquement si une saisie existe) avec totaux, écart, statut et détail mois par mois.

### Changed
- Service tontine : ajout des appels `createMemberFieldControl` et `getLatestMemberFieldControl` pour brancher la saisie et la visualisation terrain.

## Frontend — [2.12.11] — 2026-07-30

### Added
- Crédits en retard : action « Terrain » par ligne (desktop/mobile) pour enregistrer le total constaté dans le carnet client pendant le ratissage.
- Modal de saisie « Contrôle terrain » sur les crédits en retard (montant carnet + note optionnelle) avec envoi API dédié.
- Détail crédit : nouvelle section conditionnelle « Contrôle terrain » (affichée uniquement si une saisie terrain existe) avec comparaison système vs carnet, écart et statut conformité/disparité.

### Changed
- Service crédit : ajout des appels frontend `createFieldControl` et `getLatestFieldControl` pour brancher la saisie terrain et la visualisation dans le détail crédit.

## Frontend — [2.12.10] — 2026-07-30

### Added
- Listes demandes/retours stock (standard et tontine) : téléchargement PDF par demande depuis la ligne et la fenêtre détail.
- Listes demandes/retours stock (standard et tontine) : sélection multiple avec case « tout sélectionner » et export d’une fiche PDF commune pour les demandes sélectionnées.

### Changed
- Services frontend stock et stock tontine : nouvel appel d’export PDF avec paramètre `requestIds` pour cibler un lot précis de demandes/retours.

## Frontend — [2.12.9] — 2026-07-24

### Changed
- Rapport journalier : navigation par segments (boutons) à la place des onglets Material scrollables, grille 2×2 sur mobile

## Frontend — [2.12.8] — 2026-07-24

### Changed
- Liste clients : toolbar filtres harmonisée (labels au-dessus, champs alignés) ; en-tête non fixé sur mobile
- Fiche client : en-tête non fixé sur mobile (scroll page entière)

## Frontend — [2.12.7] — 2026-07-24

### Changed
- Rapport journalier — onglet Recouvrement terrain : tableaux « À remettre par commercial » et « Détail des opérations » en cartes sur mobile

## Frontend — [2.12.6] — 2026-07-24

### Changed
- Rapport journalier : barre de filtres globaux (période, dates, commercial) en toolbar structurée au-dessus des onglets ; sélecteur chef de recouvrement aligné sur l’onglet Recouvrement terrain

## Frontend — [2.12.5] — 2026-07-24

### Changed
- Mobile (&lt;768px) : listes ventes, clients, membres tontine et collectes tontine en cartes ; tableaux desktop conservés
- Filtres période (échéances, recouvrements, collecte tontine, ventes) : empilement mobile (pills, dates, commercial, Apply pleine largeur)

## Frontend — [2.12.4] — 2026-07-24

### Changed
- Détail crédit : tableau des articles en cartes sur mobile (nom, type, quantité, prix, total) ; tableau conservé sur desktop

## Frontend — [2.12.3] — 2026-07-24

### Changed
- Crédits en retard — filtres mobile : champs empilés (commercial, mois, localité, type) sans séparateurs desktop, pills type et téléchargement pleine largeur
- Modal clôture terrain : liste en cartes sur mobile (client, commercial, partiel, montant) ; tableau conservé sur desktop

## Frontend — [2.12.2] — 2026-07-23

### Changed
- Fiche client : historiques des achats et cotisations masqués sur mobile (sous 768px) ; visibles sur tablette/desktop

## Frontend — [2.12.1] — 2026-07-23

### Added
- Page crédits en retard (mobile) : bandeau « Tout sélectionner / Tout désélectionner » pour le chef de recouvrement au-dessus des cartes

## Frontend — [2.12.0] — 2026-07-23

### Added
- Connexion SSO depuis l’app mobile via hash `#sso=` (profil chef de recouvrement)
- Bouton « Voir sur Maps » sur la fiche client lorsque les coordonnées GPS sont renseignées
- Listes mobile (cartes) pour crédits en retard, échéances et recouvrements

### Changed
- Expérience mobile-first des écrans chef de recouvrement (crédits, client, listes tontine)
- Sidebar mobile : fermeture automatique après navigation, backdrop cliquable, zones tactiles agrandies
- Nom du client cliquable vers `/client/details/:id` depuis retards et détail crédit

## Frontend — [2.11.3] — 2026-07-21

### Changed
- Détail article — historique des mouvements : colonnes **Pour** (bénéficiaire) et **Demande** (référence + lien vers la demande de sortie/retour) à la place de la seule colonne auteur

### Added
- Deep link `?id=` sur les listes demandes de sortie, retours stock et demandes/retours tontine pour ouvrir le modal détail depuis l’historique article

### Fixed
- Lien demande de sortie depuis l’historique article : ouverture du modal détail (`/stock/request?id=`) au lieu du formulaire d’édition

## Frontend — [2.11.2] — 2026-07-21

### Changed
- Composant `permission-picklist` (fiche utilisateur) : refonte visuelle alignée palette ELYKIA, compteurs, états vides, boutons personnalisés ; mise en page une colonne sur mobile avec flèches verticales

## Frontend — [2.11.1] — 2026-07-20

### Changed
- Bouton « Historique inventaires » et routes associées (`/inventory/history`, détail, trajectoire) réservés au rôle `ROLE_CONSULT_INVENTORY_HISTORY`

## Backend — [1.5.2] — 2026-08-04

### Fixed
- Rapport passations commerciaux : un crédit n’est plus compté plusieurs fois s’il a subi plusieurs transferts — agrégats et détail sur la dernière passation du crédit (filtre inclus).

## Backend — [1.5.1] — 2026-08-04

### Changed
- Rapport passations commerciaux : accès étendu aux profils `GESTIONNAIRE` et `SECRETARY` (en plus de `RECOVERY_MANAGER` et `ADMIN`), conformément à `application.yml`.

## Backend — [1.5.0] — 2026-08-04

### Added
- API rapport passations commerciaux : `GET /api/v1/credits/collector-transfers/summary` et `GET /api/v1/credits/collector-transfers` (filtres old/new collector + période, rôles RECOVERY_MANAGER / MANAGER / ADMIN).

## Backend — [1.4.0] — 2026-08-04

### Added
- Endpoint `GET /api/commercial-stocks/{stockId}/linked-sales` : ventes liées au stock mensuel (history + `stock_item_id`), avec totaux de contrôle pour le drill-down KPI.

## Backend — [1.3.8] — 2026-08-02

### Added
- Contrôle terrain crédit/tontine : colonne `reference` unique (migration Flyway `V84`) et création idempotente — une même référence renvoie le contrôle déjà créé au lieu d’en dupliquer un.

## Backend — [1.3.7] — 2026-07-30

### Added
- Contrôle terrain tontine : tables `tontine_member_field_control` et `tontine_member_field_control_line` (migration Flyway `V83`) pour tracer les montants carnet mois par mois face aux collectes système.
- API membres tontine : `POST /api/v1/tontines/members/{id}/field-controls`, `GET .../field-controls/latest` et `GET .../field-controls` (création réservée à `RECOVERY_MANAGER`, `MANAGER`, `ADMIN`).

## Backend — [1.3.6] — 2026-07-30

### Added
- Contrôle terrain crédit : nouvelle table `credit_field_control` (migration Flyway `V82`) pour tracer le total carnet observé, le montant système, l’écart, le statut et l’auteur du contrôle.
- API crédits : création et consultation des contrôles terrain via `POST /api/v1/credits/{id}/field-controls`, `GET /api/v1/credits/{id}/field-controls/latest` et `GET /api/v1/credits/{id}/field-controls`.

### Changed
- Sécurisation de la création de contrôle terrain : endpoint restreint aux rôles recouvrement/management (`RECOVERY_MANAGER`, `MANAGER`, `ADMIN`) pour garantir l’intégrité des saisies terrain.

## Backend — [1.3.5] — 2026-07-30

### Added
- Endpoints d’export PDF stock (`/api/stock-requests/export/pdf`, `/api/stock-returns/export/pdf`, `/api/v1/stock-tontine-request/export/pdf`, `/api/v1/stock-tontine-return/export/pdf`) : support du paramètre optionnel `requestIds` pour générer une fiche par demande ou par lot de demandes.
- Templates PDF sortie/retour : en-tête **Référence(s)** en mode sélection (unitaire ou multi), à la place de la période.

### Changed
- Agrégations SQL d’export stock : filtrage optionnel par identifiants de demandes/retours (`IN :requestIds`) en complément des filtres période/commercial.
- Export par sélection : inclusion de tous les statuts pertinents (pas seulement livré/réceptionné) pour afficher les articles de la demande ciblée.

## Backend — [1.3.4] — 2026-07-23

### Added
- Champ `clientId` exposé dans `CreditLateDTO` pour navigation vers la fiche client

## Backend — [1.3.3] — 2026-07-21

### Fixed

- Création client (`POST /api/v1/clients`) : idempotence renforcée contre les doublons concurrents (sync mobile) — verrou advisory PostgreSQL sur téléphone/pièce, `saveAndFlush`, puis re-résolution du client existant en cas de violation d'unicité SQL au lieu de laisser passer un second enregistrement.
- Verrou advisory client : exécution via `EntityManager` (au lieu d'une requête native Spring Data retournant `Long`) pour éviter l'échec silencieux de création client en E2E.

## Backend — [1.3.2] — 2026-07-21

### Added
- Historique article (`article_history`) : champs `beneficiary` et `reference_label` (migration V81) ; types `STOCK_TONTINE_REQUEST` / `STOCK_TONTINE_RETURN`
- Enregistrement du bénéficiaire et de la référence demande lors des entrées, sorties (demande commerciale/tontine), retours stock et ajustements inventaire
- API `GET /api/v1/articles/{id}/history` : expose `beneficiary`, `referenceType`, `referenceId`, `referenceLabel`

## Backend — [1.3.1] — 2026-07-20

### Added
- Rôle `ROLE_CONSULT_INVENTORY_HISTORY` (attribué par défaut au profil ADMIN) pour la consultation de l’historique inventaires et des trajectoires

## Frontend — [2.11.0] — 2026-07-20

### Added
- Module inventaire lazy-loadé (`/inventory/list`, `/inventory/history`, `/inventory/history/:id`, `/inventory/trajectory/:itemId`)
- Consultation des inventaires passés (filtres statut / dates) et détail lecture seule
- Vue trajectoire article depuis un item d’inventaire jusqu’à une date T (timeline jalons + mouvements)

## Backend — [1.3.0] — 2026-07-20

### Added
- Trajectoire stock article depuis un `InventoryItem` (API `GET /api/v1/inventories/items/{itemId}/trajectory` et `GET /api/v1/articles/{id}/trajectory`)
- Enrichissement `article_history` (`occurred_at`, lien inventaire, référence métier) — migration V80
- Liste inventaires filtrée avec résumé (`itemCount`, `discrepancyCount`)

### Fixed
- Double écriture d’historique et `stockBefore` incorrect lors des réconciliations inventaire

## Backend — [1.2.33] — 2026-07-18

### Fixed

- Liste articles : clé de cache SpEL pointe vers `com.optimize.elykia.core.util.PageableCacheKeyHelper` (la classe `common-entities` n'était pas dans le JAR déployé → EL1005E / 500).

## Backend — [1.2.32] — 2026-07-18

### Changed

- Listes / recherche articles (`GET /api/v1/articles`, `/enabled`, `/all`, elasticsearch, out-of-stock) : retournent `ArticleListItemDto` (id, code, name, marque, model, type, commercialName, prix, stock, status) au lieu de l'entité complète (sans champs BI / audit). `GET /{id}` reste l'entité pour le détail / édition. Customer-space inchangé (`CustomerArticleDto` déjà dédié).

## Backend — [1.2.31] — 2026-07-18

### Changed

- `GET /api/v1/promoters` et `/promoters/all` : retournent `PromoterUserDto` (id, username, firstname, lastname, gender, phone, email) au lieu de l'entité `User` avec ses relations JPA.

## Backend — [1.2.30] — 2026-07-18

### Fixed

- Annulation de recouvrement : décrémente le `DailyCommercialReport` (et journalise) sur la date du recouvrement (`createdDate`), plus sur la date du jour.

## Backend — [1.2.29] — 2026-07-18

### Fixed

- Flyway `V79` : ajout de `CREDIT_COLLECTION_CANCEL` à la contrainte `daily_operation_log_type_check` (échec 500 à l'annulation de recouvrement).

## Frontend — [2.10.11] — 2026-07-18

### Changed

- Création / modification de demande de stock (crédit et tontine) : envoi de `article: { id }` uniquement, aligné sur le backend qui recharge l'article par id.

## Frontend — [2.10.10] — 2026-07-18

### Fixed

- Annulation de recouvrement : affichage du `message` backend (`error.error.message`) au lieu du message générique HttpClient.

## Mobile — [2.14.0] — 2026-08-11

### Added
- Localité create online-first (`postCreateLocality` + repli offline)
- Updates client/compte online-first : infos, GPS, solde (`postUpdateClient*` / `postUpdateAccount`)
- Upload photos client best-effort après save online (file batch inchangée en fallback)

### Changed
- Effects client/localité : dialogue hybrid sync + retry `forceOffline` sur erreur métier

## Mobile — [2.13.2] — 2026-08-11

### Changed
- Init tontine safe : pas de `forceCleanup` s'il existe des données locales non syncées ; offline → session locale uniquement
- Validation d'intégrité : compte uniquement `isSync=1` ; skip en mode sync incrémentale

### Fixed
- Init tontine : plus d'échec de validation dû aux collectes/membres/livraisons locaux en file d'attente

## Mobile — [2.13.1] — 2026-08-11

### Added
- Listes tontine SWR : membres, collectes, livraisons et stocks (local immédiat puis refresh API paginé)

### Changed
- `tontine.effects` : première page remplacée après refresh serveur ; pages suivantes upsert SQLite sans double append NgRx

## Mobile — [2.13.0] — 2026-08-11

### Added
- Tontine online-first : `TontineWriteService` + `postCreate*` sur membres, collectes et livraisons
- Écritures tontine hybrides avec repli offline (dialogue « Corriger » / « Enregistrer hors ligne »)

### Changed
- Inscription membre, enregistrement collecte et création livraison : API-first si backend joignable, sinon file locale `isSync=false`

## Mobile — [2.12.1] — 2026-08-11

### Added
- Listes localités SWR : cache local puis rafraîchissement paginé serveur (`GET /api/v1/localities`)
- Tests unitaires : `AutoSyncSchedulerService`, `OnlineListRefreshService`

### Changed
- Distribution et commande : dialogue « Corriger » / « Enregistrer hors ligne » en erreur métier online (aligné client/encaissement)

## Mobile — [2.12.0] — 2026-08-11

### Added
- Architecture sync hybride online-preferring : écritures API-first (client, encaissement+reliquat, distribution, commande) avec repli offline
- `ConnectivityService` (cache ping 120s), `OnlineFirstWriteCoordinator`, sync auto foreground (`AutoSyncSchedulerService`)
- Listes SWR : affichage local immédiat puis rafraîchissement serveur (clients, encaissements, crédits)
- Paramètres : toggle sync auto branché + fréquence configurable (30 min à 4 h)

### Changed
- En erreur métier online : dialogue « Corriger » / « Enregistrer hors ligne » (client et encaissement)

## Mobile — [2.11.2] — 2026-08-02

### Fixed
- E2E offline smoke : clic login avec `exact: true` pour ne plus confondre « SE CONNECTER » et « Se connecter sur le web »

## Mobile — [2.11.1] — 2026-07-24

### Fixed
- Connexion web / SSO : si `apiUrl` est `localhost` (ou `127.0.0.1`) sur le port Spring `8081`, redirection vers le frontend Angular sur le port `4200`

## Mobile — [2.11.0] — 2026-07-23

### Added
- Lien « Se connecter sur le web » sur l’écran de login (URL dérivée de `apiUrl` sans suffixe `/api`)
- Redirection SSO vers le frontend pour le profil `RECOVERY_MANAGER` après login (token transmis en hash)

### Changed
- Refonte hiérarchie login : CTA primaire unique ; web et restauration en actions secondaires

## Mobile — [2.10.11] — 2026-07-21

### Fixed

- Initialisation clients : déduplication automatique des doublons serveur dans un même lot API (`cardID` / `phone` / `code` identiques, IDs différents) avant UPSERT SQLite, avec journalisation du client conservé et du client ignoré.

## Mobile — [2.10.10] — 2026-07-21

### Fixed

- Initialisation clients : en cas d'échec de contrainte SQL pendant l'import, les logs remontent désormais les clients suspects avec `id`, `fullName`, `cardID`, `phone`, `code` et l'éventuelle ligne locale en conflit pour identifier rapidement l'enregistrement fautif.
- Réconciliation avant import : tous les doublons locaux détectés sur `phone`, `cardID` ou `code` sont fusionnés avant l'UPSERT serveur, ce qui réduit les erreurs récurrentes de contrainte `UNIQUE` sur les clients.

## Mobile — [2.10.9] — 2026-07-18

### Added

- Suppression locale des recouvrements et cotisations tontine non synchronisés (`isSync = false`) depuis la liste/détail des recouvrements et l'historique du détail membre, avec reverse des soldes distribution/reliquats et de `totalContribution`.

## Frontend — [2.10.9] — 2026-07-18

### Added

- Journal des opérations (rapport journalier) : filtre de colonne sur le type d'opération (liste sélectionnable), appliqué après les filtres globaux de période et commercial.
- Domaine `report` migré en lazy-loading (`/report`, `/report/daily`, `/report/monthly`).

## Backend — [1.2.28] — 2026-07-18

### Added

- API journal des opérations : paramètre optionnel `type` sur `GET /api/daily-operations` et l'export PDF, en complément des filtres période / commercial.

## Backend — [1.2.27] — 2026-07-18

### Changed

- Recouvrements web : les endpoints d'historique et d'annulation exposent `CreditTimelineRespDto` (projection JPQL) au lieu de l'entité `CreditTimeline`, avec chargement `JOIN FETCH` à l'annulation pour éviter le N+1.

## Backend — [1.2.26] — 2026-07-18

### Added

- Annulation de recouvrement : `DELETE /api/v1/credits/timelines/{id}` (`CreditTimelineService.cancelRecovery`), soft-delete du timeline, reverse de `totalAmountPaid` / `totalAmountRemaining` (réouverture si crédit soldé), reverse des reliquats, événement `CreditCollectionCancelledEvent` traité par `DailyReportEventListener` (décrémente `DailyCommercialReport`, journal `CREDIT_COLLECTION_CANCEL`).
- Permission `ROLE_CANCEL_RECOVERY` attribuée uniquement au profil ADMIN.

## Frontend — [2.10.8] — 2026-07-18

### Added

- Annulation de recouvrement (rôle `ROLE_CANCEL_RECOVERY`) sur la liste des recouvrements et l'historique dans le détail crédit.
- Domaine `credit` migré en lazy-loading (`/credit/list`, `/credit/add`, `/credit/details/:id`, `/credit/view/:id/:client-type`, `/credit/late`, `/credit/echeance`, `/credit/recouvrements`, `/credit/change-daily-stake/:id`, `/credit/create-tontine`, `/credit/distribute/:id`).

## Backend — [1.2.25] — 2026-07-18

### Fixed

- Vente comptant / livraison tontine : le recouvrement initial reste dans la transaction de création (`recordInitialSaleRecovery`) au lieu de `makeDailyStake` en `REQUIRES_NEW`, ce qui corrige `resource.not.found` sur le crédit non encore commit (golden-path étape 15).
- `AccountingDayService` : import manquant de `DailyAccountancy` (échec de compilation après 1.2.24).
- Compilation : réimport de `DailyAccountancy` dans `AccountingDayService` (retour de `closeCollectorOperation`).

## Backend — [1.2.24] — 2026-07-18

### Fixed

- Bascule journée comptable : fermeture des caisses ouvertes en un seul `UPDATE` SQL bulk (`is_opened = false`) au lieu d'itérer des centaines de milliers de lignes (timeout CPU/HTTP). Le nettoyage ne crée plus de nouvelles caisses via `finishedCollectorOperation`.

## Backend — [1.2.23] — 2026-07-17

### Fixed

- Recouvrement : la préparation de journée comptable (`ensure`, `NOT_SUPPORTED`) n'est plus appelée au milieu d'une transaction JPA — elle s'exécute avant, puis la mise en `REQUIRES_NEW`, ce qui corrige `Could not open JPA EntityManager for transaction`.

### Added

- Tests `CreditTimelineServiceRecoveryFlowTest` : ensure avant ouverture TX, isolation `REQUIRES_NEW` par mise sync, et absence d'ensure dans `dailyStakeFactor`.

## Backend — [1.2.22] — 2026-07-17

### Fixed

- Sync mobile des recouvrements : chaque mise s'exécute en `REQUIRES_NEW` pour supprimer le `UnexpectedRollbackException` qui masquait l'erreur métier quand une unité échouait dans le lot.
- Journalisation complète (stacktrace) des échecs de recouvrement web/sync, de la préparation de journée comptable, et de l'ouverture de caisse ; handler dédié pour exposer la cause racine d'un `UnexpectedRollbackException`.

## Backend — [1.2.21] — 2026-07-17

### Fixed

- Recouvrements (web / sync mobile) : `ensureAccountingReadyForOperations` garantit une journée `OPENED` et un `DailyAccounting CURRENT` alignés avant chaque mise (fast-path lecture seule si déjà cohérent ; bascule bornée à 366 jours sous verrou sinon).
- `hasOpenedDay` : restauration en lecture seule réelle (plus de stub toujours `true`), sans ouverture/fermeture automatique pour éviter la saturation CPU.
- Réparation des états partiels : `DailyAccountingService.ensureCurrentRecordForDate` réactive ou crée le `CURRENT`, et ferme un `CURRENT` orphelin lors des bascules incomplètes.

## Backend — [1.2.20] — 2026-07-16

### Fixed

- Réception des retours stock commercial et livraison/réception stock tontine : verrouillage pessimiste pendant le traitement pour empêcher un double impact concurrentiel.

## Frontend — [2.10.7] — 2026-07-16

### Fixed

- Build production : correction du double binding structurel (`*ngIf` + `*ngxPermissionsOnly`) sur le bouton d’affectation commerciale en lot, et export du pipe `statusBadge` via `SharedComponentsModule` pour le module lazy `client`.

## Frontend — [2.10.6] — 2026-07-16

### Fixed

- Listes demandes/retours stock et stock tontine : protection des boutons Livrer / Réceptionner contre le double-clic pendant le traitement.

## Backend — [1.2.19] — 2026-07-16

### Fixed

- Livraison des demandes de stock commercial : verrouillage pessimiste de la demande pendant la livraison pour empêcher deux appels concurrents d'impacter deux fois le stock mensuel du commercial.

## Frontend — [2.10.5] — 2026-07-14

### Added

- Liste clients : changement de commercial en lot (sélection par cases, modal crédit + tontine) sous feature flag `clientBulkAssignCollector`, rôle `ROLE_ASSIGN_CLIENT_COLLECTOR`.

### Changed

- Domaine `client` migré en lazy-loading (`/client/list`, `/client/add`, `/client/details/:id`, `/client/view/:id`).

## Backend — [1.2.18] — 2026-07-14

### Fixed

- Changement commercial client en lot : validation des IDs, mise à jour uniquement des clients réellement modifiés, contrôle du nombre de lignes affectées avant publication de l'historique.

## Backend — [1.2.17] — 2026-07-14

### Fixed

- Historique commercial client : séparation du gate `@TransactionalEventListener(AFTER_COMMIT)` et du `@Async` (service dédié) pour garantir la persistance après commit sans ambiguïté d'ordre des aspects.

## Backend — [1.2.16] — 2026-07-14

### Added

- Historique asynchrone des changements de commercial client (`ClientCollectorsChangedEvent` → `client_collector_history`) avec traçabilité commercial X → Y pour crédit et tontine.

## Backend — [1.2.15] — 2026-07-14

### Added

- `POST /api/v1/clients/bulk-assign-collectors` : réaffectation batch des commerciaux crédit et/ou tontine sans charger les entités client (`ClientRepository.bulkUpdateCollector` / `bulkUpdateTontineCollector`).
- Rôle `ROLE_ASSIGN_CLIENT_COLLECTOR` (profils SECRETARY, GESTIONNAIRE, ADMIN, SUPER_ADMIN).

## Frontend — [2.10.4] — 2026-07-12

### Added

- Gestion utilisateurs : action admin pour exiger le changement de mot de passe (`mustChangePassword`) depuis la fiche utilisateur et en sélection multiple sur la liste (case à cocher + tout sélectionner).

## Frontend — [2.10.3] — 2026-07-12

### Fixed

- Sélection client (`app-client-select`) : correction du scroll infini (lecture de `data.page.totalPages`) et de la recherche backend lorsqu'un commercial est sélectionné (endpoint Elasticsearch avec filtre commercial).
- Formulaire **Nouvelle vente** : le commercial désactivé (agent) est bien transmis au sélecteur client via `getRawValue()`.

## Frontend — [2.10.2] — 2026-07-11

### Changed

- Formulaire offre **Recrutement** : champs custom (`field-input`) et zone d'upload image stylée (aperçu, overlay, retrait) à la place des composants Material / input file natif.

## Frontend — [2.10.1] — 2026-07-11

### Changed

- Module **Recrutement** : refonte UI alignée sur le style standard ELYKIA (header-card, KPIs, toolbar, tableau, boutons navy, états vide/chargement) pour les pages offres, candidatures et formulaires.

## Frontend — [2.10.0] — 2026-07-11

### Added

- Module **Recrutement** (lazy, feature flag `recruitment`) : gestion des offres d'emploi (CRUD, publication, image multipart) et consultation des candidatures avec téléchargement CV.

## Docs & Infra — 2026-07-11

### Added

- Site vitrine : section recrutement dynamique (offres API publique, modal candidature multipart), injection `ELYKIA_API_BASE` au démarrage Docker, documentation `docs/RECRUITMENT.md`.
- Deploy test : origine CORS `https://site.amenouveve-yaveh.com` pour les appels API depuis le site test.

## Frontend — [2.9.32] — 2026-07-11

### Added

- Configuration **Mobile Money** (menu Configuration) : numéros Mixx by YAS et Moov Money par commercial, avec repli sur les numéros globaux société.

## Frontend — [2.9.31] — 2026-07-10

### Fixed

- Mon stock : calcul de la plage mensuelle d'export PDF via `moment` (mois calendaire 1–12, aligné sur `stock-period.util`).

### Changed

- Règle lazy-loading : domaine `user` retiré de la liste eager (déjà migré : `user.module.ts`, routes `/user/...`).

## Frontend — [2.9.30] — 2026-07-10

### Added

- Stock tontine : filtre période **Hier** sur les listes demandes de sortie et retours.
- Stock tontine : **fiche sortie PDF** (demandes livrées, `deliveryDate`) et **fiche retours PDF** (réceptions, `receivedDate`).
- Stock tontine annuel : téléchargement du rapport PDF par panneau commercial/année sur **Mon stock tontine**.

### Changed

- Toasts des exports PDF stock / stock tontine : passage par `AlertService` (`toastSuccess` / `toastError`) au lieu de `ToastrService` direct.
- Listes retours stock / retours tontine : colonnes **Date demande** et **Date réception** (réception affichée « — » tant que le retour n'est pas réceptionné).

## Frontend — [2.9.29] — 2026-07-10

### Added

- Filtres période des listes **Demandes de sortie** et **Retours stock** : option **Hier** (jour calendaire précédent).

## Frontend — [2.9.28] — 2026-07-10

### Changed

- Changement de mot de passe obligatoire : sidebar réduite à la section Aide (changement + déconnexion), encart explicatif dans le menu et bannière sur la page de définition du nouveau mot de passe.

## Frontend — [2.9.27] — 2026-07-10

### Changed

- Mon stock : export PDF déplacé sur chaque panneau commercial/mois (plus de filtre période global) ; le téléchargement couvre le mois complet du stock affiché (courant ou historique).

## Frontend — [2.9.26] — 2026-07-10

### Fixed

- Mon stock : bouton « Télécharger rapport » aligné sur le style `historic-btn` (bleu marine #003366) et disposition sur une seule ligne avec le filtre période.

## Frontend — [2.9.25] — 2026-07-10

### Fixed

- Modal SweetAlert « Réinitialiser le mot de passe » : champ temporaire contenu dans le popup (largeur, `box-sizing`, classes `custom-swal-popup--form`).

## Frontend — [2.9.24] — 2026-07-09

### Changed

- Export PDF du rapport stock commercial (pris, vendu, retourné, restant) déplacé vers **Mon stock** (`my-stock-dashboard`) avec filtre période et commercial.
- Liste des demandes de sortie : export remplacé par une **fiche sortie** (articles, quantités et valeurs sorties, basée sur la date de livraison).
- Liste des retours stock : ajout du téléchargement **fiche retours PDF** (basée sur la date de réception).

## Frontend — [2.9.23] — 2026-07-09

### Fixed

- Validation JSR-303 du changement de mot de passe : `@AssertTrue` sur `ChangePasswordDto` pour exiger `oldPassword` lorsque `forced` n'est pas actif.
- Migration lazy-loading des domaines `user` (`/user/list`, `/user/add`, `/user/details/:id`, `/user/change-password`) et `accounting-day` (`loadChildren`).

## Frontend — [2.9.22] — 2026-07-09

### Added

- Réinitialisation du mot de passe utilisateur par l'admin depuis la fiche utilisateur (`PATCH /api/v1/users/{id}/reset-password`, permission `ROLE_EDIT_USER`).
- Flux de changement de mot de passe obligatoire à la première connexion après reset : redirection automatique vers `/change-password?forced=true`, garde d'accès et formulaire sans ancien mot de passe.

## Mobile — [2.10.8] — 2026-07-16

### Fixed

- Initialisation clients : une erreur SQL (ex. FK 787) bloque désormais la suite de l’init au lieu d’être avalée comme « mode hors ligne » ; le message d’erreur détaille la contrainte / tables enfants en cause.
- Purge clients avant ré-init : suppression préalable des `client_reliquats` (et orders legacy) pour éviter le conflit FK ; sauvegarde clients en UPSERT (`ON CONFLICT DO UPDATE`) au lieu de `INSERT OR REPLACE`.
- Migration v29 : reconstruction de `client_reliquats` sans `FOREIGN KEY(clientId)`.
- Validation post-init : écart critique sur le nombre de clients bloque la complétion (plus de passage au dashboard avec portefeuille incorrect).

## Mobile — [2.10.7] — 2026-07-13

### Fixed

- Changement de compte commercial : le dashboard et la page Paramètres affichent désormais le promoteur connecté (chargement local filtré par `username` au lieu de `LIMIT 1`), et plus de déconnexion erronée après reconnexion.
- Action legacy `loadClients` : relecture de la première page clients depuis SQLite via `loadFirstPageClients` (le store NgRx se resynchronise après init / sync).
- Recouvrement : chargement du client manquant du store par `getClientById` au lieu d’attendre un `loadClientsSuccess` qui n’était plus émis.

## Mobile — [2.10.6] — 2026-07-13

### Fixed

- Reçu de distribution : affichage du nom complet du client (`fullName`) au lieu de « null » lorsque `firstname` / `lastname` ne sont pas renseignés en base locale.

## Mobile — [2.10.5] — 2026-07-13

### Fixed

- Reçu de recouvrement : correction du calcul « Ancien solde » / « Nouveau solde » lorsque la distribution affichée n’était pas encore mise à jour après le paiement (ex. vente 14 200 FCFA, avance 200, recouvrement 2 000 → ancien 14 000, nouveau 12 000).

## Mobile — [2.10.4] — 2026-07-09

### Added

- Écran `/change-password` pour le changement obligatoire après reset admin, avec blocage de la navigation tant que le mot de passe n'est pas redéfini.
- Connexion hors ligne bloquée tant que `mustChangePassword` est actif ; mise à jour du hash local après changement réussi.

## Backend — [1.2.14] — 2026-07-14

### Fixed

- Création de compte client : réactivation du compte précédemment supprimé (même `client_id`) avec le nouveau solde et numéro de compte, au lieu d'échouer sur la contrainte d'unicité (`AccountService.createAccount` / `syncAccount`).

## Backend — [1.2.13] — 2026-07-12

### Added

- Endpoints admin `PATCH /api/v1/users/{id}/require-password-change` et `PATCH /api/v1/users/require-password-change` (sélection multiple) pour imposer `mustChangePassword` sans réinitialiser le mot de passe (`common-securities` 1.2.1).

## Backend — [1.2.12] — 2026-07-12

### Fixed

- Comptabilisation journalière : borne de fin de journée alignée sur le standard `atTime(23, 59, 59)` dans `DailyAccountingService` et `DailyAccountancyService` (au lieu de `23:59:00`).

## Backend — [1.2.11] — 2026-07-12

### Fixed

- Bascule journée comptable : lectures repository (`findByStatus`, `existsByStatusAndAccountingDate`, `findById`, caisses ouvertes) déléguées à `AccountingDayStepExecutor` en `REQUIRES_NEW` read-only, compatibles avec l'orchestration `NOT_SUPPORTED` sans `TransactionRequiredException`.

## Backend — [1.2.10] — 2026-07-12

### Fixed

- Snapshot BI quotidien : garde-fous sur les projections natives `SalesMetricsProjection` et `PortfolioMetricsProjection` lorsque les requêtes SQL ne retournent aucune ligne (évite `NullPointerException` sur base vide ou sans données du jour).

## Backend — [1.2.9] — 2026-07-12

### Fixed

- Bascule journée comptable : `openAccountingDay` / `closeAccountingDay` / `ensureCurrentAccountingDay` en `NOT_SUPPORTED` pour éviter une transaction Hibernate englobante pendant les étapes `REQUIRES_NEW` ; fermeture basée sur une seule résolution de la journée ouverte.
- Sécurité : retrait du wildcard `/api/v1/**` en `permitAll` ; seuls les endpoints publics explicites (releases APK, auth, etc.) restent ouverts, les routes admin recrutement exigent une authentification HTTP.
- Snapshot BI stock faible : comptage aligné sur le seuil de réapprovisionnement (`stockQuantity <= reorderPoint`) au lieu d'un seuil fixe à 6 unités.

## Backend — [1.2.8] — 2026-07-12

### Fixed

- Distribution mobile (`applyMobileFinancialTerms`) : à la création, `totalAmountPaid` est initialisé uniquement à partir de l'avance ; les montants payés/restant envoyés par le mobile (recouvrements locaux non encore synchronisés) ne sont plus recopiés, afin que les `CreditTimeline` puissent se synchroniser correctement.
- `BiScheduler` : suppression de l'import `Slf4j` dupliqué.
- `CronManager.updatePromoterCreditStatus` : ajout de `@SchedulerLock` pour éviter l'exécution concurrente en environnement distribué.
- `WebSecurityConfig` : endpoints publics explicites pour les mises à jour APK espace client et mobile (`/api/v1/customer/app/release/**`, `/api/v1/mobile/app/release/**`).

## Backend — [1.2.7] — 2026-07-11

### Fixed

- Bascule journée comptable (`rollForwardAccountingDay`) : transactions courtes par caisse/étape (`REQUIRES_NEW`) et `flushMode=COMMIT` sur les sommes SQL natives, pour éviter l'auto-flush Hibernate de milliers de `Credit` qui saturait le CPU (`scheduling-1` à 100 % pendant des heures).
- Fermeture journalière comptable : agrégat SQL natif au lieu de charger tous les `CreditTimeline` en mémoire.

## Backend — [1.2.6] — 2026-07-11

### Changed

- `updateDailyPaidForCredit` : `UPDATE` SQL natif sur `credit` (sans chargement Hibernate des entités), avec `clearAutomatically` et filtre `daily_paid = true` pour limiter les écritures disque.

## Backend — [1.2.5] — 2026-07-11

### Changed

- Performance des tâches planifiées : pool scheduler dédié (4 threads), ShedLock sur les jobs lourds, logs de durée.
- `autoCancelOldRequests` : mise à jour bulk SQL au lieu de charger/sauver chaque demande stock.
- `DailyBusinessSnapshotService` : agrégations SQL sans charger tout le portefeuille en mémoire.
- `MetricsScheduler` : intervalle porté à 15 minutes (au lieu de 5) pour réduire la charge CPU continue.
- `MonthlyReportJobOrchestrator` : correction d'une boucle busy-wait (`Thread.yield`) qui pouvait saturer un cœur CPU à 100 %.

## Backend — [1.2.4] — 2026-07-11

### Fixed

- Démarrage JPA : `@EntityScan("com.optimize.elykia")` pour enregistrer les entités du modulith `recruitment` (`JobOffer`, `JobApplication`).

## Backend — [1.2.3] — 2026-07-11

### Added

- Modulith **recruitment** (`site` / `admin` / `shared`) : API publique offres + candidatures, API admin CRUD offres et consultation CV, stockage MinIO bucket `elykia-recruitment`, migration Flyway V77, permission `ROLE_RECRUITMENT`.

## Backend — [1.2.2] — 2026-07-11

### Added

- Configuration Mobile Money : numéros globaux société (`app.customer.mobile-money.mixx-number` / `moov-number` dans `application.yml`), table `commercial_mobile_money_config`, API admin `/api/v1/commercial-mobile-money-config` et endpoint client `GET /api/customer/purchases/{id}/mobile-money-recipients` (repli global si aucun numéro commercial).

## Backend — [1.2.1] — 2026-07-10

### Fixed

- Téléchargement APK espace client : le manifest MinIO n'est plus chargé 4 fois par requête (`prepareLatestApkDownload`).

## Backend — [1.2.0] — 2026-07-10

### Added

- API release espace client (`GET /api/v1/customer/app/release/latest`, `GET /api/v1/customer/app/release/download`) avec bucket MinIO `elykia-customer-space-releases` et canal `CUSTOMER_SPACE_RELEASE_CHANNEL`.

## Backend — [1.1.5] — 2026-07-10

### Fixed

- Listes et KPI stock (demandes/retours, classique et tontine) : filtre période sur `COALESCE(date métier, date demande)` — les enregistrements **CREATED** sans date de livraison/réception réapparaissent dans la liste (corrige golden-path étape 3). Les exports PDF restent filtrés sur `deliveryDate` / `receivedDate` uniquement.

## Backend — [1.1.4] — 2026-07-10

### Added

- `StockExportService` — exports PDF stock tontine :
  - `GET /api/v1/stock-tontine-request/export/pdf` — fiche sortie (livraisons, `deliveryDate`).
  - `GET /api/v1/stock-tontine-return/export/pdf` — fiche retours (réceptions, `receivedDate`).
  - `GET /api/v1/tontines/stock/export/pdf` — rapport stock tontine annuel par commercial et année.

### Fixed

- KPI retours stock tontine : filtre période aligné sur `receivedDate` (cohérent avec la liste).
- Listes retours stock et retours tontine : `findFilteredList` expose `returnDate` et `receivedDate` (filtre période toujours sur `receivedDate`).
- Export PDF retours stock tontine : total montant basé sur `StockRequestExportDTO.getTotalAmount()` (aligné requête SQL et export stock classique).

## Backend — [1.1.3] — 2026-07-10

### Fixed

- Export PDF retours stock : `findAggregatedStockReturns` calcule désormais `totalAmount` via `SUM(quantity * unitPrice)` (aligné sur les sorties stock) ; template et `StockExportService` utilisent `item.totalAmount` comme source unique.

## Backend — [1.1.2] — 2026-07-09

### Added

- `StockExportService` et endpoints PDF dédiés :
  - `GET /api/commercial-stocks/export/pdf` — rapport stock commercial (pris / vendu / retourné / restant).
  - `GET /api/stock-requests/export/pdf` — fiche sortie (livraisons, filtre `deliveryDate`).
  - `GET /api/stock-returns/export/pdf` — fiche retours (réceptions, filtre `receivedDate`).

## Backend — [1.1.1] — 2026-07-09

### Added

- Colonne `must_change_password` sur `uacc`, flag exposé dans `JwtResponse` et sur le modèle utilisateur.
- Endpoint admin `PATCH /api/v1/users/{id}/reset-password` (mot de passe temporaire + `mustChangePassword=true`).
- Changement de mot de passe forcé via `PATCH /api/v1/users/change-password` avec `forced=true` (sans ancien mot de passe, nouveau mot de passe différent du temporaire).
- Nouveaux comptes créés via signup : `mustChangePassword=true` à la première connexion.

## Customer-space — [0.3.1] — 2026-09-10

### Fixed

- Dépendance `@capacitor/android@8.4.0` pour le build APK CI (`npx cap add android`).

## Customer-space — [0.3.0] — 2026-09-10

### Changed

- Première connexion : OTP SMS via le backend / Notification Hub (`send-otp` / `verify-otp`) au lieu de Firebase Phone Auth (reCAPTCHA retiré).
- `setup-pin` envoie `otpProofToken` à la place de `firebaseIdToken`.

### Removed

- `FirebaseAuthService` (Phone Auth) — Firebase reste uniquement pour Remote Config.

## Customer-space — [0.0.6] — 2026-07-08

## Customer-space — [0.2.4] — 2026-07-11

### Added

- Paiement Mobile Money : affichage des numéros Mixx by YAS et Moov Money du commercial (collector) avec repli sur la configuration globale société.

## Customer-space — [0.2.3] — 2026-07-11

### Added

- Feature flag Firebase Remote Config `customerSpaceAvailable` : vérification à la soumission du numéro sur la page de connexion ; si désactivé, message d'indisponibilité avec invitation à contacter l'agence Amenouveve-Yaveh.

## Customer-space — [0.2.2] — 2026-07-10

### Fixed

- Mise à jour in-app : résolution du chemin APK via `Filesystem.getUri()` avant vérification SHA-256 et installation native (chemin absolu au lieu du chemin relatif cache).

## Customer-space — [0.2.1] — 2026-07-10

### Fixed

- Mise à jour in-app : suppression du fichier APK en cache si l'installation échoue après vérification SHA-256 réussie.
- Pipeline APK : `validate-customer-space-pipeline.sh` vérifie aussi `config.xml` et `network_security_config.xml` (copiés par CI/release).

## Customer-space — [0.2.0] — 2026-07-10

### Added

- Pipelines CI/CD APK espace client : build test/prod (`build-customer-space-apk.yml`), job `build-customer-space` dans `ci-customer-space.yml`, promote manuel test → prod, publication MinIO (`elykia-customer-space-releases`).
- API backend `GET /api/v1/customer/app/release/latest` et `/download` avec manifest MinIO dédié (`CUSTOMER_SPACE_RELEASE_CHANNEL`).
- Mise à jour in-app Android : `AppUpdateService`, plugin natif `AppUpdate`, vérification automatique sur le dashboard (proposition ou mise à jour obligatoire).
- Affichage de la version courante sur la page de connexion et dans le profil (bouton « Mettre à jour l'application »).

## Customer-space — [0.1.0] — 2026-07-09

### Added

- Parcours tontine client en lecture seule : nouvelles routes `/tontines`, `/tontines/:id`, `/tontines/:id/timeline` avec navigation dashboard + tab bar, pages liste/detail/timeline et branchement API customer.
- Vue metier "carnet de mises" en pastilles numerotees mensuelles (composant partage `tontine-monthly-pills`) pour reprendre la logique de carnet connue des clients.
- Contrats frontend tontine (`CustomerTontineContribution*`, `CustomerTontinePayment*`), endpoints API client integres dans `CustomerApiService`, tests unitaires + spec E2E Playwright `tontine-readonly`.

### Changed

- Dashboard customer-space : ajout du raccourci "Tontine" dans les quick actions pour acces direct au suivi des mises.

## Customer-space — [0.0.6] — 2026-07-08

### Fixed

- Sécurité : credentials Firebase retirés des fichiers versionnés ; injection via `firebase.config.local.ts` (gitignored) et secrets CI.
- Version : `app-version.ts` synchronisé depuis `package.json` (`npm run sync:version`) — plus de décalage environment / package.
- Dashboard : état paiement (`canPayNext`, `paymentQueryParams`) calculé après chargement API, sans getters dépendant d'un `dashboard` null.

## Customer-space — [0.0.5] — 2026-07-07

### Fixed

- Dashboard : le bouton **Payer** ouvre directement le formulaire Mobile Money (`/payment/:id`) au lieu de la liste des achats ; champs `nextPaymentCreditId` et `nextInstallmentNumber` exposés par l'API dashboard.

## Customer-space — [0.0.4] — 2026-07-07

### Added

- Catalogue commande : affichage `commercialName + name` (champs `displayName` / `commercialName` API), filtres rapides par top 10 types d'articles les plus vendus (`GET /api/customer/articles/top-types`).

## Customer-space — [0.0.3] — 2026-07-07

### Fixed

- Déconnexion : retour à l'écran téléphone (wizard auth réinitialisé) au lieu de l'étape « Créer votre PIN » conservée en cache Ionic.

## Customer-space — [0.0.2] — 2026-07-07

### Fixed

- Auth OTP SMS : conteneur reCAPTCHA présent dès l'écran téléphone (avant `sendOtp`), config Firebase Web SDK (`appId` web), messages d'erreur Firebase explicites (`auth/configuration-not-found`, etc.).

## Docs & Infra — 2026-07-07

### Added

- Enforcement lazy-loading frontend : règle Cursor renforcée (checklist obligatoire inline, globs domaines eager), hook `postToolUse` (`.cursor/hooks/lazy-loading-reminder.py`), garde CI `.github/scripts/check-frontend-lazy-loading.py`, script local `npm run check:lazy-loading` dans `frontend/`.

## Backend — [1.1.0] — 2026-07-09

### Added

- API customer tontine read-only : `GET /api/customer/tontine/contributions`, `GET /api/customer/tontine/contributions/{memberId}`, `GET /api/customer/tontine/contributions/{memberId}/payments` avec verification d'ownership par client JWT.
- DTOs customer-space tontine (liste, detail, paiements pagines, synthese mensuelle "carnet") et aggregation mensuelle backend pour afficher les pastilles numerotees cote client.
- Migration `V74__customer_tontine_tracking_indexes.sql` pour les index de lecture tontine (`tontine_member(client_id, tontine_session_id)` et `tontine_collection(tontine_member_id, collection_date DESC)`).

## Backend — [1.0.29] — 2026-07-09

### Fixed

- `GET /api/v1/stock-receptions/{id}/items` : restauration du tri par défaut `id ASC` via `@PageableDefault` ; tie-breaker `sri.id` ajouté au tri article (type → marque → modèle → nom) pour une pagination stable.

## Backend — [1.0.28] — 2026-07-09

### Fixed

- KPI commandes (`GET /api/v1/orders/kpis`) : le champ `pendingOrders` est aligné sur le contrat frontend (au lieu de `pendingOrdersCount`), corrigeant l'affichage « Commandes en attente » à 0 alors que des commandes PENDING existent.

## Backend — [1.0.27] — 2026-07-09

### Fixed

- Détail stock (`getById` / `getItemsById`) : suppression du remplacement de la collection `items` sur l'entité JPA (erreur Hibernate `all-delete-orphan`) ; tri appliqué uniquement sur la `List` renvoyée par `/{id}/items`.

## Backend — [1.0.26] — 2026-07-09

### Added

- `GET /{id}/items` sur demandes/retours stock (standard et tontine) : lignes article triées en tableau JSON pour les modales de détail.

## Backend — [1.0.25] — 2026-07-09

### Changed

- `GET /api/stock-returns`, `/api/v1/stock-tontine-request` et `/api/v1/stock-tontine-return` : projections liste sans items ; `GET /{id}` pour le détail avec articles triés.

## Backend — [1.0.24] — 2026-07-09

### Changed

- Réception stock : articles triés par type → marque → modèle → nom sur `GET /api/v1/stock-receptions/{id}/items` (détail frontend) et sur le PDF `stock-reception-sheet.html` (via `getReceptionByIdWithItems`).

## Backend — [1.0.23] — 2026-07-09

### Changed

- `GET /api/stock-requests` : projection `StockRequestListDto` sans chargement des lignes article (performance liste).
- `GET /api/stock-requests/{id}` : articles triés par type, marque, modèle et nom.
- Export PDF stock : agrégation et tri alignés sur type → marque → modèle → nom (requêtes + fusion Java) ; endpoint `/export/pdf` inchangé côté contrat.

## Backend — [1.0.22] — 2026-07-08

### Fixed

- Rapport journalier : marge « Ventes à Crédit » recalculée via `calculTotalPurchase()` lorsque `totalPurchase` est absent ou nul (cas `mobileFinancialTermsLocked`) — évite une marge égale au montant de vente.
- Migration `V73__backfill_daily_report_credit_sales_margin.sql` : recalcul historique de `credit_sales_margin` dans `daily_commercial_report` depuis les crédits source (même formule que le correctif Java).

## Backend — [1.0.21] — 2026-07-07

### Added

- Espace client dashboard : champs `nextPaymentCreditId` et `nextInstallmentNumber` pour initier un paiement depuis l'accueil sans passer par la liste des achats.

## Backend — [1.0.20] — 2026-07-07

### Added

- Espace client : `GET /api/customer/articles/top-types` (top types d'articles vendus via crédits), champs `commercialName` et `displayName` sur `CustomerArticleDto`.

## Backend — [1.0.19] — 2026-07-07

### Fixed

- Espace client `check-phone` : un numéro n'est reconnu que s'il est lié à un dossier client (`customer_user_mapping` ou fiche `client` active) — évite l'échec `client.not.found` après OTP sur `setup-pin`.
- Résolution client : recherche téléphone tolérante aux formats (`92181351`, `+228…`, `0…`).

## Backend — [1.0.18] — 2026-07-07

### Fixed

- `PdfService.generateStockReceptionPdf` : utilise `getReceptionByIdWithItems` pour inclure toutes les lignes article dans le PDF, sans réintroduire les items dans l'endpoint API fiche.

## Frontend — [2.9.21] — 2026-07-09

### Fixed

- Permissions prod : `loadPermissions` ne reçoit plus `undefined` quand `user.roles` est absent (sidebar, accounting-day) ; normalisation centralisée dans `AuthService.setPermissions`.

## Frontend — [2.9.20] — 2026-07-09

### Fixed

- Remote Config prod : initialisation explicite de l'app Firebase modulaire (`initializeApp`) avant `getRemoteConfig` ; suppression de `AngularFireModule` compat qui n'enregistrait pas l'app `[DEFAULT]` attendue par le SDK v9+.

## Frontend — [2.9.19] — 2026-07-09

### Fixed

- `StockRequestStatus` (stock et stock-tontine) : ajout du statut `REFUSED` aligné sur l'API backend, corrigeant les incohérences de typage et l'affichage des demandes refusées.

## Frontend — [2.9.18] — 2026-07-09

### Fixed

- Modales détail stock (demandes, retours, tontine) : chargement explicite via `GET /{id}` + `GET /{id}/items` (plus de lignes vides) ; libellé article retour corrigé (`type: marque modèle nom`).

## Frontend — [2.9.17] — 2026-07-09

### Changed

- Listes retours stock, demandes tontine et retours tontine : listes allégées sans items ; détail chargé via `GET /{id}` à l'ouverture du modal.

## Frontend — [2.9.16] — 2026-07-09

### Changed

- Liste demandes de sortie stock : consommation de `StockRequestListDto` (sans items) ; chargement du détail via `GET /api/stock-requests/{id}` à l'ouverture du modal.

## Frontend — [2.9.15] — 2026-07-07

### Added

- Fiche article : modal d'historique complet des mouvements de stock accessible via « +x mouvements supplémentaires » lorsque la liste dépasse 6 entrées.

### Changed

- Domaine `article` migré en lazy-loading : module dédié, routes `/article/list`, `/article/add`, `/article/add/:id`, `/article/details/:id` ; sidebar et navigations internes alignées.

## Frontend — [2.9.14] — 2026-07-07

### Fixed

- `StockReceptionListComponent` : affichage lisible de la liste d'articles en stock insuffisant lors de l'échec d'une annulation (message backend sur plusieurs lignes).

## Backend — [1.0.17] — 2026-07-07

### Fixed

- `StockReceptionService.cancelReception` : validation préalable du stock avant annulation ; si un ou plusieurs articles n'ont pas la quantité suffisante, une `CustomValidationException` liste tous les articles concernés (disponible vs requis) au lieu d'échouer sur la contrainte `@PositiveOrZero` de `stockQuantity`.

## Frontend — [2.9.13] — 2026-07-07

### Changed

- `StockReceptionListComponent` : consommation du DTO liste backend (`StockReceptionListItem`) sans mapping défensif côté client ; les items ne transitent plus par la liste.

## Frontend — [2.9.12] — 2026-07-07

### Changed

- `StockReceptionDetailComponent` : chargement des lignes article découplé de la fiche, avec pagination serveur (30 par page), accumulation progressive et déclenchement automatique au scroll (infinite scroll) pour éviter les saturations mémoire sur les réceptions volumineuses.

### Fixed

- `StockReceptionListComponent` : normalisation défensive de la réponse pour ignorer toute collection `items` résiduelle côté liste et limiter l’empreinte mémoire affichage (remplacé en 2.9.13 par un DTO liste dédié côté backend).

## Frontend — [2.9.11] — 2026-07-06

### Fixed

- `DailyReport` : filtre commercial corrigé (`ng-select` avec `bindValue` renvoie une chaîne, pas un objet) — un seul panneau rapport affiché pour le commercial sélectionné.
- `DailyReport` : bilan crédit annuel affiche **0 FCFA** lorsque les valeurs sont absentes ou l'API ne renvoie pas de données.

## Frontend — [2.9.10] — 2026-07-06

### Added

- `DailyReport` : bilan crédit annuel (ventes, versements crédit remis au secrétaire, reste chez les clients) affiché lorsqu'un commercial est sélectionné, alimenté par l'agrégation mensuelle backend.

### Changed

- `MyStockDashboard` : rétablissement du taux de recouvrement (%) à la place des versements crédit sur le stock mensuel.

## Frontend — [2.9.9] — 2026-07-06

### Fixed

- édition demande de sortie stock : chargement des articles sans `setTimeout` ni dépendance au `ViewChild` ; le spinner reste affiché jusqu'à l'application complète des valeurs du formulaire.

## Frontend — [2.9.8] — 2026-07-06

### Added

- `StockRequestList` & `StockRequestCreate` : Ajout de la possibilité de modifier une demande de sortie de stock (CREATED ou VALIDATED). L'édition est protégée par le Feature Flag `editStockRequest` et le rôle `ROLE_EDIT_STOCK_REQUEST`. Toute demande validée repasse en `CREATED` après modification.

## Frontend — [1.0.5] — 2026-07-06

### Changed

- `MovementTableComponent` : Traduction de l'opération `CANCEL_RECEPTION` en "ANNUL. RÉCEPTION", formatage correct des montants et ajout du scroll horizontal sur la table d'historique.

## Backend — [1.0.16] — 2026-07-07

### Added

- `StockReceptionListDto` : DTO liste sans collection `items`, alimenté par des requêtes JPQL en projection (`SELECT new ...`) pour ne charger que les colonnes affichées (référence, date, reçu par, montant, statut).

### Changed

- `StockReceptionService` : les endpoints liste/recherche retournent `Page<StockReceptionListDto>` au lieu de mapper l'entité complète `StockReception`.

## Backend — [1.0.15] — 2026-07-07

### Added

- `StockReceptionController` : nouvel endpoint `GET /api/v1/stock-receptions/{id}/items` paginé pour récupérer les articles d’une réception à la demande.

### Changed

- `StockReceptionService.getReceptionById` : la fiche de réception renvoie désormais un DTO léger sans collection `items`; les lignes sont servies par endpoint dédié paginé.

## Backend — [1.0.14] — 2026-07-07

### Fixed

- `common-securities` : sérialisation JSON sécurisée sur la relation `UserAccount` ↔ `AccountPermission` via `@JsonManagedReference`/`@JsonBackReference`, pour empêcher toute récursion infinie lors de la conversion Jackson.

## Backend — [1.0.13] — 2026-07-07

### Fixed

- `common-securities` : exclusion des relations bidirectionnelles dans `toString()` de `UserAccount` et `AccountPermission` pour éviter la récursion infinie (`StackOverflowError`) lors des logs/sérialisations d'entités JPA.

## Backend — [1.0.12] — 2026-07-06

### Added

- Table `commercial_report_monthly` et service d'agrégation mensuelle des rapports journaliers (ventes crédit, versements crédit) avec backfill Flyway `V72` et synchronisation automatique à chaque mise à jour du rapport journalier.
- API `GET /api/daily-commercial-reports/yearly-summary` : totaux annuels ventes crédit, versements crédit et reste chez les clients pour un commercial.

### Fixed

- `V72` : reclassement sur `daily_commercial_report` des montants tontine migrés à tort en versement crédit (pré-split catégories V57), avant le backfill mensuel — sans toucher à `cash_deposit`.

## Backend — [1.0.11] — 2026-07-06

### Changed

- `ArticleHistoryRepository` : Remplacement du tri par `operation_date DESC` par `id DESC` (`findByArticles_IdOrderByIdDesc`) pour garantir que les opérations réalisées le même jour s'affichent correctement dans l'ordre chronologique inverse (la plus récente en premier) dans l'historique des mouvements.

## Backend — [1.0.10] — 2026-07-06

### Fixed

- `StockReceptionService` : Création de l'entrée d'historique `ArticleHistory` *avant* la mise à jour effective du stock lors de l'annulation d'une réception. Cela garantit que la quantité initiale capturée dans l'historique est correcte (stock avant annulation) et non le stock final.

## Backend — [1.0.9] — 2026-07-06

### Changed

- `StockReceptionController` : Ordonnancement par défaut de la liste des réceptions de stock par `id DESC` (des plus récentes aux plus anciennes) via `@PageableDefault`.

## Backend — [1.0.8] — 2026-07-06

### Fixed

- `ArticleHistory` : Ajout d'une migration Flyway `V71__update_article_history_operation_type_constraint.sql` pour autoriser la nouvelle valeur `CANCEL_RECEPTION` dans la contrainte `CHECK` de la colonne `operation_type`, corrigeant l'erreur SQL lors de l'annulation d'une réception.

## Backend — [1.0.7] — 2026-07-06

### Fixed

- `StockReception` : Ajout d'une migration Flyway `V70__add_status_to_stock_reception.sql` pour ajouter la colonne `status` (valeur par défaut 'VALIDATED') qui manquait dans la base de données après la modification de l'entité.

## Backend — [1.0.6] — 2026-07-06

### Fixed

- annulation réception stock : comparaison du statut `ReceptionStatus` via `.equals()` au lieu de `==`.

## Backend — [1.0.5] — 2026-07-06

### Fixed

- `ClientService` : validation explicite téléphone / pièce d'identité rétablie sur `updateClient`, `updateClientInfo` et `updateClientPhoto` ; contrôle d'incohérence croisée téléphone vs pièce conservé à la création et en mise à jour.

## Backend — [1.0.4] — 2026-07-06

### Added

- `StockRequestService` & `StockRequestController` : Ajout d'une API d'édition `PUT /api/stock-requests/{id}` et `GET /api/stock-requests/{id}` pour les demandes en statut `CREATED` ou `VALIDATED`. Repasse automatiquement la demande en `CREATED`.


## Frontend — [2.9.7] — 2026-07-04

### Fixed

- recherche avancée de la liste des ventes : les listes déroulantes restent au-dessus du tableau sans se détacher au scroll grâce à une hiérarchie de `z-index` locale sur la zone filtres, sans attache au `body`.

## Frontend — [2.9.6] — 2026-07-03

### Added

- fiche client : aperçu agrandi de la photo de profil (clic sur l'avatar ou bouton « Voir ») dans une modale avec backdrop, titre « Photo de profil de … » et fermeture par Échap ou clic extérieur.

## Frontend — [2.9.5] — 2026-07-02

### Fixed

- modales détail stock (retours, demandes, tontine) : bouton « Fermer » stylisé navy (fond, padding, coins arrondis) via feuille de style partagée `stock-detail-modal.scss`.

## Frontend — [2.9.4] — 2026-07-02

### Added

- retour stock historique : bouton et case d'en-tête « Tout sélectionner » pour cocher en masse les articles disponibles (quantité restante préremplie).

## Frontend — [2.9.3] — 2026-07-02

### Fixed

- `ArticleSelectorComponent` : pagination lazy-load (`totalPages` depuis la réponse API), recherche client sur marque/modèle/type, `data-article-id` sur les options pour les E2E.
- E2E golden path : `selectArticleInSelector` compatible chargement paginé serveur (debounce, termes partiels, sélection par id).

## Frontend — [2.9.2] — 2026-07-02

### Fixed

- modal livraison tontine : alignement des types articles sur `ItemService` (plus de cast vers `tontine.types.Article`) et pagination `totalPages` depuis la réponse paginée API.

## Frontend — [2.9.1] — 2026-07-02

### Added

- composant réutilisable `ClientSelectComponent` : pagination 20, infinite scroll et recherche serveur pour remplacer les chargements massifs de clients.
- chargement paginé des articles (20 par page, infinite scroll + recherche serveur) dans `ArticleSelectorComponent` pour les formulaires de demande de stock, inventaire, ventes comptant et livraisons tontine.
- saisie PU achat prérempli (entrées stock, inventaire, fiche article) lorsque le flag FIFO est actif ; onglet lots FIFO sur la fiche article ; libellés KPI inventaire adaptés en mode FIFO.
- contrôle des appareils autorisés pour l'app mobile : registre `user_authorized_device`, enforcement au login et sur les requêtes API (`X-Device-Id`), API admin `/api/v1/users/{id}/devices`, paramètre `ENABLED_MOBILE_DEVICE_RESTRICTION`, toggle par utilisateur `mobileDeviceRestrictionEnabled` ; flags Firebase `mobileDeviceManagement` (admin) et `mobileDeviceRestriction` (mobile) ; mobile **2.10.0** avec `@capacitor/device`.
- onglet « Statistiques » dans `/ai-chat` (requêtes fréquentes, SQL rejetés, distribution intents) pour `ROLE_AI_REPORT`.
- refonte UI liste des ventes (skill frontend-ui-style) : bandeaux KPI décisionnels, sélecteur de période (jour/semaine/mois/personnalisé), persistance `sessionStorage`, recherche avancée intégrée à la toolbar.
- refonte UI formulaire d'ajout de vente (`credit-add`) : structure breadcrumb + header-card + sections formulaire, palette navy, boutons `.btn-primary` / `.btn-outline`.
- refonte UI composant `article-selector` : lignes article en cartes navy-xpale, montants en FCFA (DM Mono), barre total cyan, badges stock palette skill, boutons SVG.
- correctif `article-selector` : rafraîchissement liste articles au chargement stock commercial (`ngOnChanges`), affichage sous-total/total vente comptant (`showPrices` respecté), recherche articles sans champ `name`.
- modal de versement avec répartition crédit / tontine / solde Nx comptes ; KPIs et historique par catégorie sur le rapport journalier ; onglet « Remise au gestionnaire ».
- stock mensuel : carte « Versements Crédit » remplace le taux de recouvrement %.
- fiche membre tontine : nouvelle section « Historique des montants de mise » affichant les périodes `tontine_member_amount_history` (dates, montant journalier, statut).
- modal de collecte de rattrapage tontine : ajout du champ « mise journalière du mois ciblé » transmis au backend avant calcul de la collecte.
- modal de rattrapage tontine : prévisualisation explicite avant soumission (mois ciblé, mise applicable, état verrouillé/modifiable) avec indicateurs visuels vert/orange.
- page « Archives collectes » sous Tontines : archivage PDF seul ou archivage + réinitialisation (ADMIN), consultation et téléchargement des archives.
- fiche détail commande : refonte UI alignée sur le style ELYKIA (sections client, commande, articles, historique conservées).
- synthèse mensuelle des collectes : équivalent en jours calculé collecte par collecte via l'historique des montants (plus le montant courant en repli).
- feature flag `dualCreditAuthorization` (Remote Config, défaut `false`) : habilitation client, sélecteur finalité à la vente, historique sur fiche client.
- feature flag `printReceiptAfterSale` (Firebase Remote Config / Local defaults) désactivé par défaut.
- modal d'aperçu du reçu (Cash et Crédit) pour la compagnie AMENOUVEVE-YAVEH, avec détails des articles, totaux, avances, reste à payer et mise journalière.
- intégration des actions d'impression Windows (`window.print()`) et de sauvegarde locale HTML via `file-saver` depuis le modal.
- tests E2E Playwright golden path **phase 6** : rattrapage crédit sur stock antérieur (seed API, distribution COM020, crédit `RAT-`, décrémentation stock résiduel) ; fixture `rattrapage-helpers`.
- `data-testid` E2E sur la page rattrapage crédit et lien sidebar Rattrapages.
- tests E2E Playwright golden path **phases 4–5** : retour stock commercial, vente comptant, contrôle totaux stock/rapport ; parcours tontine complet (membre, collecte, demande stock tontine, livraison client) avec validation KPIs ; fixtures `stock-return-helpers`, `stock-tontine-helpers`, `tontine-helpers`.
- `data-testid` E2E sur retours stock, stock tontine, tontine (membre, collecte, livraison) et KPIs tontine du rapport journalier.
- tests E2E Playwright (web admin) : golden path **phases 1–3** — après sortie stock, enchaînement vente à crédit, mise journalière (recouvrement), liste recouvrements, rapport journalier (filtre Aujourd'hui + COM020), versement caisse (billetage) et contrôle stock mensuel agrégé ; fixtures `credit-helpers`, extensions API crédits/recouvrements/rapport/stock.
- `data-testid` E2E sur vente crédit (`credit-add`, `credit-list`, modal mise), rapport journalier, versement caisse, billetage, recouvrements et lignes stock mensuel.
- tests E2E Playwright (web admin) : golden path phases 1–2 avec flux sortie stock ordonné (CREATED → validation **ges003** → livraison **mag001** → stock mensuel COM020), assertions API + UI sur les statuts, pagination liste demandes ; fixtures `stock-request-helpers`, API `getStockRequestStatus`.
- KPIs de recouvrement sur le dashboard stock mensuel (montant recouvré, reste à recouvrer, taux de recouvrement).
- nouvelle page `/monthly-reports` avec accordéons année/mois/fichiers et téléchargement direct des PDF, exposée dans le menu pour les profils `ROLE_REPORT`.
- feature flag `monthlyReports` (Firebase Remote Config) pour activer progressivement les rapports mensuels : guard de route, masquage du menu sidebar.
- page `/monthly-reports` alignée sur le style projet (header-card, KPIs, toolbar, tableau) ; skill `.cursor/skills/frontend-ui-style/` pour imposer ce pattern sur les futures pages UI.

### Changed

- sélection de clients : fin du chargement massif (`size=10000` / `100000`) sur ventes, comptes, distributions, rattrapage, **commandes** et **modal membre tontine** ; pagination 20 + infinite scroll + recherche serveur via `ClientSelectComponent`.
- sélection d'articles : fin du chargement massif (`size=10000`) ; pagination 20 + infinite scroll via `ItemService.getEnabledArticlesPage` ; `order.service` et modal livraison tontine alignés.
- modal de versement : colonne surplus, alertes informatives manquant/surplus sans blocage de validation ; historique des versements enrichi.
- opération journalière : pagination connectée à l'API (`page` / `size`) au lieu d'un chargement massif côté client.
- refonte UI du modal de versement caisse, du composant billetage et de l'onglet « Remise au gestionnaire » (palette navy, KPI strip, tableaux et boutons alignés sur le style pro du projet).
- fiche membre tontine : refonte du modal de modification de mise (header navy, résumé membre, champs et actions alignés au design standard ELYKIA) et remplacement des notifications `MatSnackBar` par des toasts `AlertService` sur les soumissions.
- page archives collectes : barre d'actions masquée pour le GESTIONNAIRE (consultation et téléchargement conservés).
- formulaire commande : refonte UI alignée sur le style formulaire ELYKIA (sections client/articles/résumé, autocomplétion conservée).
- tableau de bord commandes : refonte UI (KPI, toolbar, onglets) et liste `order-table` alignée sur le style tableau ELYKIA (data-table, pastilles, btn-detail, pagination corrigée).
- liste comptes : KPI métier (actifs, inactifs, solde total actifs) en complément du total enregistré, via l'endpoint dédié.
- formulaire compte : numéro de compte en lecture seule (`readonly`) en création et édition.
- listes localités, types d'article et inventaire : persistance session de la recherche et de la pagination au retour depuis formulaire ou détail.
- formulaire entrées stock (`inventory-add`) : refonte UI alignée sur le style formulaire ELYKIA.
- liste inventaire : refonte UI alignée sur `client-list` avec section dédiée aux actions inventaire (workflow + opérations stock).
- listes et formulaires localités / types d'article : refonte UI alignée sur `client-list` (palette navy, KPI, toolbar, `mat-paginator`, formulaires standard).
- pages types de dépense (liste et formulaire) : refonte UI alignée sur le module dépenses (KPI, tableau natif, pagination, persistance session, formulaire standard).
- listes demandes et retours stock tontine : refonte UI (KPI, filtres période/commercial, pagination, persistance session) alignée sur le stock classique.
- listes demandes de sortie et retours stock : refonte UI (KPI, filtres période/commercial, pagination, persistance session) alignée sur le style liste ELYKIA.
- fiche membre tontine : synthèse mensuelle affiche des pastilles numérotées (1, 2, 3…) — une pastille par jour collecté.
- modal collecte de rattrapage tontine : refonte UI alignée sur le design ELYKIA (header navy, champs et boutons standard).
- formulaire d'ajout de vente (`credit-add`) : remplacement de la popup de succès SweetAlert par un toast et affichage de l'aperçu du reçu si le feature flag `printReceiptAfterSale` est actif.
- livraison tontine : le bouton « Marquer comme Livré » est réservé au gestionnaire (`ROLE_REPORT`) et au commercial (`ROLE_EDIT_TONTINE`), plus au magasinier ; `data-article-id` sur les options du modal livraison ; golden path E2E étape 26 par COM020.
- golden path E2E : 31/31 étapes vertes — client dédié rattrapage (sans crédit en cours), mise journalière min. 200 FCFA, sélection article stock tontine/livraison alignée sur `testArticle`.

### Fixed

- `ArticleSelectorComponent` : nettoyage des abonnements `valueChanges` par ligne (PU achat) et des requêtes HTTP lazy-load à la destruction, suppression ou nouvelle recherche — évite les fuites mémoire.
- `ClientSelectComponent` : binding via `FormControl` interne (CVA pur, sans `ngModel`) ; annulation des requêtes HTTP paginées et de préchargement client à la destruction ou nouvelle recherche.
- modal livraison tontine : pagination articles (20/page) avec scroll infini dans l'autocomplete.
- `ArticleSelectorComponent` : snapshot des articles sélectionnés avant vidage de l'index ; garde sur `articleId` null dans `attachPurchasePriceSync`.
- `ClientSelectComponent` : chargement déclenché via `ngOnChanges` uniquement ; re-fetch du client sélectionné si absent de l'index après reset.
- `ClientService.getClients()` : suppression du double paramètre `username` sur la requête GET.
- vente comptant (`credit-add`) : clients crédit filtrés par commercial uniquement ; lazy-load articles au passage comptant ; reçu basé sur la réponse API si l'article n'est pas en cache local.
- `AddMemberModalComponent` : désabonnement de `amount.valueChanges` à la fermeture de la modale.
- `AccountAddComponent` : `combineLatest(params, queryParams)` pour éviter la course entre abonnements route.
- E2E golden-path étape 15 : sélecteur vente comptant aligné sur `credit-add` (`label.segment-btn` + `data-testid="e2e-credit-sale-type-cash"`) après refonte UI.
- accès chat/statistiques basé sur `ROLE_AI_CHAT` / `ROLE_AI_REPORT` (plus `ROLE_REPORT`).
- module lazy `ai-chat` (`/ai-chat`) avec sidebar sessions, fil de discussion, preview DATA et sources HOW_TO ; bouton header « Ask AI » et entrée sidebar « Elykia IA » ; feature flag `elykiaAi` + `environment.aiChatEnabled`.
- bulle des messages envoyés — conflit avec la classe globale `.content` (layout sidebar) corrigé ; la bulle s'adapte à la largeur du texte.
- bouton header « Ask AI » — contour réduit (override hauteur `nav-link` 70px, padding et icône plus compacts).
- liste des ventes : checkboxes sélection navy ; modal changement commercial restylé (tokens CSS autonomes hors page).
- téléchargement PDF opération journalière : nom de fichier avec date du jour et collecteur (plus de `Daily_Operation_null.pdf` lorsque `username` est absent du localStorage).
- modal de modification de mise tontine : scroll vertical activé sur petits écrans (hauteur max du dialog + corps scrollable) pour garder le bouton de validation accessible.
- fiche membre tontine : ajout d’un bouton « Annuler » sur l’historique des collectes avec appel API d’annulation et rafraîchissement des soldes.
- les formulaires de collecte tontine (normale et rattrapage), de mise journalière et de versement caisse envoient un `reference` stable par session de formulaire pour éviter les doubles soumissions métier.
- formulaire rattrapage : date de début par défaut = fin du mois stock source, message d'information recouvrement.
- page réinitialisation collectes tontine : colonne action élargie (libellé « Télécharger » vertical), spinner de téléchargement isolé, états de chargement et anti double-clic sur archivage/réinitialisation.
- listes retours et demandes stock : correction du chevauchement du bouton « Réinitialiser » sous le sélecteur commercial.
- fiche membre tontine : section livraison masquée lorsqu'aucune livraison n'existe (404 API), au lieu d'afficher un bloc vide.
- modal livraison tontine : recherche locale de repli quand l'API articles ne retourne rien (autocomplete vide en CI).
- tests E2E golden path étape 25 : sélection article livraison tontine stabilisée (attente chargement API, recherche par id/nom).
- tests E2E golden path étape 8 : ouverture journée comptable avant mise journalière et validation explicite du recouvrement.
- tests E2E golden path étape 7 : soumission vente à crédit stabilisée (skip Remote Config, modal reçu, erreurs Swal, libellé article aligné stock commercial).
- correction du reçu de vente en mode Comptant (Cash) : masquage de la mise journalière de relance ("Payez régulièrement vos mises") dans l'aperçu, l'impression Windows et le fichier HTML téléchargé (auparavant affichée en raison d'une mauvaise interpolation des variables interpolées avec backslash dans le template d'impression/sauvegarde).
- tests E2E golden path : robustesse mise journalière, KPIs journaliers, autocomplete livraison tontine, collecte 50 000 FCFA, réouverture session tontine en `beforeAll` ; ventes comptant via `COM001` ; collecte tontine par `COM020`.

## Mobile — [2.10.3] — 2026-07-09

### Changed

- Détail des opérations stock (demandes/retours standard et tontine) : chargement par ID depuis l'API.

## Mobile — [2.10.2] — 2026-07-09

### Changed

- Détail demande de sortie stock standard : chargement via `GET /api/stock-requests/{id}` (liste allégée sans items côté API).

## Mobile — [2.10.1] — 2026-07-02

### Added

- contrôle des appareils autorisés pour l'app mobile : registre `user_authorized_device`, enforcement au login et sur les requêtes API (`X-Device-Id`), API admin `/api/v1/users/{id}/devices`, paramètre `ENABLED_MOBILE_DEVICE_RESTRICTION`, toggle par utilisateur `mobileDeviceRestrictionEnabled` ; flags Firebase `mobileDeviceManagement` (admin) et `mobileDeviceRestriction` (mobile) ; mobile **2.10.0** avec `@capacitor/device`.
- design system Espace Client : composants shared `elyk-decor-header`, `elyk-overlap-card`, `elyk-outlined-field` ; tokens header/overlap ; variants boutons navy/gold ; skill et `design-system.md` alignés sur les maquettes S-01 à S-11.
- feature flag `dualCreditAuthorization` : persistance des champs habilitation client à l'initialisation, sélecteur PERSONAL/BUSINESS à la distribution, envoi `creditPurpose` à la synchronisation.
- mise à jour in-app depuis Paramètres : bouton « Mettre à jour l'application », vérification de version, téléchargement APK, contrôle SHA-256 et lancement de l'installation Android.
- synchronisation des fiches client modifiées (`updatedInfo`) via le nouvel endpoint, distincte des flux photo et localisation.

### Changed

- page de connexion : demande automatique de l'autorisation d'accès aux fichiers (stockage) à l'arrivée sur l'écran de login si elle n'est pas encore accordée (sauvegardes, logs, photos).
- CI E2E : suite smoke consolidée (1 login partagé par worker), retries réduits, fail-fast et suppression du `npm cache clean` pour accélérer le pipeline `build-mobile`.
- filtres liste clients : puce « Crédit en cours » → `hasActiveDistribution` ; « Nouveau » → `isLocal` ; « Par quartier » → tri par quartier (correction du passage erroné en `clientType`).
- édition complète d'un client déjà synchronisé : formulaire sans photos (gérées via le menu dédié), avec synchronisation différée des informations texte.
- purge conservatrice des clients synchronisés (`ClientRepository.deleteSyncedForReinit`) déclenchée après le succès de la première page API, avant l'insertion paginée ; préserve les clients locaux non synchronisés et ceux avec modifications en attente (`updated`, `updatedPhoto`, `updatedPhotoUrl`).
- même stratégie de purge conservatrice (`AccountRepository.deleteSyncedForReinit`) et fetch paginé (20 éléments/page) à la place d'un chargement unique de 2000 comptes.

### Fixed

- synchronisation et initialisation clients : fusion des doublons locaux (UUID) avec l'ID serveur avant import paginé ; `markAsSynced` gère le cas où la ligne serveur existe déjà (contraintes UNIQUE/PK) ; les erreurs d'import client ne sont plus masquées lors de l'initialisation.
- SQLite après mise à jour in-app (2.8.5 → 2.9.x) : `allowBackup=false`, `androidIsEncryption=false`, enregistrement explicite du plugin dans `MainActivity` ; guards redirigent vers `/initial-loading` si la DB n'est pas prête (évite le dashboard + déconnexion).
- initialisation SQLite : attente `Platform.ready()` et jeep-sqlite (web), détection plugin natif absent (`CapacitorSQLitePlugin: null`), asset `sql-wasm.wasm`, message explicite si rebuild `cap sync` requis.
- sync stock commercial à l'initialisation : réessai automatique si SQLite n'est pas prête (`ensureReady`), vérification avant le chargement initial, logs d'erreur détaillés (message SQLite, contexte article/commercial) à la place de `{}`.
- E2E smoke : `baseURL` et viewport transmis au contexte worker Playwright ; sélecteurs Ionic 8 (`getByPlaceholder`) pour le login ; navigation via `/` + fallback SPA sur `http-server`.
- CI E2E Playwright : démarrage via build statique + `http-server` (évite le timeout `webServer` de `ionic serve` à 120 s).
- correctif compilation E2E : accès `creditPurpose` sur `Record<string, unknown>` (TS4111).
- liste « Clients à recouvrer » : filtre sur les distributions avec `remainingAmount > 0` (au lieu du flag `creditInProgress` ignoré ou obsolète) ; exclusion des clients déjà recouvrés aujourd'hui conservée.
- badge « Crédit en cours » (liste clients) : affiché uniquement si une distribution active existe ; réconciliation automatique de `creditInProgress` en base lors de l'init (après distributions), de la sync et du chargement paginé (page 0).
- correction de l'écrasement de l'état `isLocal`/`isSync` lors de la modification d'un client synchronisé.
- suppression des entités synchronisées « fantômes » ou périmées lors de la ré-initialisation quotidienne, afin de refléter la dernière version serveur sans charger l'intégralité des clients en mémoire.

## Backend — [1.0.3] — 2026-07-03

### Fixed

- `ClientService` : validation d'unicité téléphone / pièce d'identité avant `update` (HTTP 400 explicite) ; création idempotente conservée pour la sync mobile (rejeu POST après timeout : retour du client existant si même prénom, nom, téléphone et `cardID`, afin de récupérer l'id serveur).

## Backend — [1.0.2] — 2026-07-02

### Fixed

- `StockReturnService.createHistoriqueReturn` : persistance des lignes `StockReturnItem` pour tous les profils sans déduction du stock cible tant que le retour n'est pas validé ; déduction du stock historique et réintégration magasin uniquement à la création pour magasinier/admin, ou à la validation pour les autres profils.

## Backend — [1.0.1] — 2026-07-02

### Added

- champ `code` sur les articles avec génération automatique à la création (`type`×3 + `marque`×2 + `model`×2 + initiales du `name` + `creditSalePrice`) ; migration Flyway `V69` pour ajouter la colonne et backfiller les articles existants sans code ; recherche elasticsearch étendue au code.

## Backend — [1.0.0] — 2026-07-02

### Added

- cache Caffeine sur les clients paginés par commercial (`GET /api/v1/clients/by-commercial/{commercial}`) et sur la liste paginée (`GET /api/v1/clients`).
- cache Caffeine (5 min) sur la liste des commerciaux (`GET /api/v1/promoters/all`) et sur les listes/p pages articles (`/api/v1/articles`, `/enabled`, `/all`).
- colonne `society_share_amount` sur `tontine_collection` et KPI `totalSocietyShare` sur `/api/v1/tontine-collections/web/summary` ; `lowStockCount` sur `/api/v1/articles/stock-kpis`.
- valorisation FIFO du stock magasin derrière le paramètre `ENABLED_FIFO_STOCK_VALUATION` (désactivé par défaut) : lots `article_stock_lot`, façade `StockValuationFacade`, service FIFO, activation/backfill admin (`POST /api/v1/stock/fifo/activate`), endpoints consultation lots et KPIs FIFO.
- colonne `unit_purchase_cost` sur les lignes crédit pour figer le coût d'achat à la distribution.
- contrôle des appareils autorisés pour l'app mobile : registre `user_authorized_device`, enforcement au login et sur les requêtes API (`X-Device-Id`), API admin `/api/v1/users/{id}/devices`, paramètre `ENABLED_MOBILE_DEVICE_RESTRICTION`, toggle par utilisateur `mobileDeviceRestrictionEnabled` ; flags Firebase `mobileDeviceManagement` (admin) et `mobileDeviceRestriction` (mobile) ; mobile **2.10.0** avec `@capacitor/device`.
- few-shot SQL par domaine (`sql-examples.json`, `SqlExamplesService`), RAG hybride embeddings Ollama + fallback mots-clés (`GuideVectorSearch`), métriques Micrometer (`AiMetricsService`), journal `ai_query_log` (migration V62), API admin `/api/v1/ai/admin/stats`, tests `SqlExamplesServiceTest`.
- endpoint `POST /api/v1/credits/list-summary` : KPIs ventes clôturées (SETTLED) par type crédit/cash/tontine (CA + marge FCFA), encours crédit (snapshot INPROGRESS) et total recouvré sur période, filtrable via recherche avancée.
- versements caisse scindés en 3 catégories (`creditAmount`, `tontineAmount`, `newBalanceAmount`) avec conservation du total `amount` ; sous-totaux déposés sur `DailyCommercialReport` ; calculateur `CashDepositCategoryCalculator` (solde nouveaux comptes distinct du crédit).
- remise périodique secrétaire → gestionnaire (`CashPeriodRemittance`) : soumission mensuelle, accusé de réception par le gestionnaire ou initiation directe ; migrations Flyway V57/V58.
- stock mensuel : agrégation `totalCreditDepositedAmount` depuis les versements crédit du mois.
- réinitialisation des collectes tontine de la session en cours : archivage PDF par commercial tontine et quartier (MinIO), remise à zéro des contributions membres, ajustement des rapports journaliers commerciaux (`totalAmountToDeposit`, collectes tontine), permissions dédiées consultation et exécution.
- endpoint `GET /api/v1/tontines/members/{id}/amount-history` : historique des montants journaliers d'un membre.
- dual-crédit : `creditPurpose` (PERSONAL/BUSINESS), habilitation business client (GESTIONNAIRE), historique, unicité par finalité ; rétrocompatibilité si `creditPurpose` absent (comportement actuel).
- migration Flyway V52, endpoints `POST/DELETE/GET .../business-credit-authorization`.
- API mobile release (`GET /api/v1/mobile/app/release/latest`, `GET /api/v1/mobile/app/release/download`) avec manifest et APK hébergés dans MinIO (`elykia-mobile-releases`).
- endpoint `POST /api/v1/tontines/sessions/current/reopen` pour réouvrir la session tontine entre deux exécutions E2E.
- endpoint `POST /api/v1/commercial-stock/e2e/seed-residual` pour préparer un stock résiduel du mois précédent (tests E2E rattrapage crédit).
- endpoint `POST /api/v1/tontines/sessions/current/close` pour clôturer la session tontine en cours (prérequis livraison E2E et opérations admin).
- agrégation de recouvrement sur le stock mensuel commercial (`recoverySummary`) : montant recouvré, reste à recouvrer et taux, calculés via l'historique de ventes (`deltaValue`) et les totaux crédit (`totalAmountPaid` / `totalAmountRemaining`).
- endpoint `PATCH /api/v1/clients/info-update` pour la mise à jour des informations client depuis le mobile, sans toucher aux photos.
- système complet de rapport mensuel avec entités `MonthlyReportRun`/`MonthlyReportFile`/`MonthlyReportSnapshot`/`MonthlyReportOutboxEntry`, API REST (`GET tree`, `GET download`, `POST generate`, `GET runs`) et génération PDF global + par commercial.

### Changed

- livraison des demandes de sortie (crédit et tontine) : prix de vente catalogue et prix d'achat courants appliqués à la livraison (FIFO : coût moyen consommé ; legacy : PU achat catalogue), au lieu de conserver les prix figés à la création.
- export PDF sorties/retours de stock : filtrage des sorties sur la date de livraison et des retours sur la date de réception (au lieu de la date de demande / création du retour).
- livraison des demandes de stock : le stock mensuel du commercial est rattaché au mois de la date de livraison (et non plus à la date de création de la demande).
- versements caisse : colonne `surplusAmount` (migration V59) pour tracer l'écart positif entre billetage physique et répartition système ; validation assouplie (manquant autorisé via versements partiels successifs).
- endpoints `/api/v1/credits/by-collector`, `/by-collector/all` et `/by-collector/all-grouped` : retour d'un DTO léger `DailyUnrecoveredCreditDto` (client, mise, reste à payer) plutôt que l'entité `Credit` complète.
- endpoints `/api/v1/articles/detailed-stock-value` et `/stock-kpis` : ajout de `sellingSaleTotal` et `sellingMargin` / `estimatedSellingMargin`.
- espace client `/api/customer/*` : auth (`check-phone`, `login`, `setup-pin`), dashboard, achats, recouvrements, catalogue, commandes, soumission Mobile Money (statut INITIÉ).
- profil `CLIENT` / permission `ROLE_CLIENT`, flag `pin_configured` sur `UserAccount`, table `customer_user_mapping` (orchestration core).
- provisioning automatique des comptes clients (`username` = numéro local, email `firstname.lastname@amenouveve-yaveh.com`), sync téléphone via `ClientPhoneUpdatedEvent`.
- intégration Firebase Admin (`FirebaseTokenVerifier`) pour validation OTP lors du setup PIN.
- `common-security-service` 1.2.0, migrations Flyway V55/V56.
- rattrapage tontine : la collecte peut désormais appliquer une mise journalière spécifique au mois passé ciblé si aucune collecte n'existe encore sur ce mois, sinon la modification est bloquée.
- ajout d'un endpoint de prévisualisation de rattrapage (`memberId` + `collectionDate`) pour retourner la mise applicable et indiquer si le mois est verrouillé.
- permissions archives collectes tontine : `ROLE_CONSULT_TONTINE_COLLECTION_RESET` (consultation/téléchargement, GESTIONNAIRE) séparée de `ROLE_RESET_TONTINE_COLLECTIONS` (archivage et réinitialisation, ADMIN uniquement).
- endpoints stock-tontine-request et stock-tontine-return : filtres date/commercial et KPIs dédiés.
- endpoints stock-requests et stock-returns : filtres `startDate`/`endDate`/`collector` sur la liste et KPIs dédiés (`/kpis`).
- rapports mensuels : régénération idempotente — purge des fichiers, outbox et snapshots existants (MinIO + base) avant une nouvelle génération pour le même mois.
- rapports mensuels : noms de fichiers téléchargeables suffixés par mois et année (`general-05-2026.pdf`, `commercial-COM001-05-2026.pdf`).
- templates PDF rapports mensuels : style aligné sur le rapport journalier (en-tête bleu, KPIs, tableaux), libellés métier sans références techniques (CreditTimeline, TontineDelivery, etc.), montants en FCFA.
- scheduler outbox rapports mensuels : logs INFO à chaque exécution (début, MinIO indisponible, volume à traiter, succès/échec par entrée, bilan).
- `PUT /api/v1/clients/{id}` : préservation des photos et URLs si le corps de requête ne les fournit pas.
- intégration MinIO étendue avec bucket dédié `elykia-reports`, clé de stockage normalisée des rapports et opérations génériques upload/download/delete réutilisables.
- enrichissement de la traçabilité `CommercialStockMovement` (prix achat/vente unitaires, marge ligne, source fonctionnelle) alimenté à l’écriture dans les flux sortie/retour/crédit.

### Fixed

- `ArticlesService` : `@CacheEvict` sur enable/disable utilise les noms de cache en littéral (tableau inline) — corrige l'échec de compilation CI (`String[]` non utilisable comme constante d'annotation Java), qui masquait des centaines d'erreurs Lombok fantômes.
- `ClientService` : invalidation cache clients paginés (`@EvictClientListCaches`, `beforeInvocation = true`) pour éviter des listes obsolètes après échec de `delete` ou mutation partielle.
- `ClientService` : invalidation cache clients paginés sur mise à jour localisation, photos (URL, binaire, batch).
- clé cache `ClientService.getAll()` : filtre commercial normalisé via `ClientCacheKeyHelper` (alignée sur `effectiveUsername` réellement utilisé en requête).
- `ArticlesService.disableArticle` / `enableArticle` : `@CacheEvict` direct sur les méthodes single-ID (appel à `doDisableArticle` / `doEnableArticle`) — suppression du proxy `@Lazy` auto-injecté.
- `AccountingDayService.getCurrentAccountingDate` : lecture seule (plus de fermeture/ouverture automatique à chaque appel) ; bascule journalière via `ensureCurrentAccountingDay()` (endpoint `/current`, cron 00:05) ; correction `openAccountingDay` (journée ouverte périmée, boucle bornée) pour éviter la saturation CPU ; verrou unique + méthodes internes sans `synchronized` imbriqué.
- `distributeArticlesV2` : conservation explicite du `totalAmount` mobile via `mobileFinancialTermsLocked` (après application du PMP stock).
- `POST /api/auth/refreshtoken` : champ `deviceRestrictionActive` aligné sur le signin.
- `Credit.start()` : initialisation défensive de `remainingDaysCount` (défaut 30 jours) avant calcul de `expectedEndDate` — évite une NPE si `start()` est appelé avant `@PrePersist` sans passage par `checkAdvance()`.
- sync distribution mobile (`distributeArticlesV2`) : conservation de la mise, de l'avance et de la date de fin (`endDate`) calculées et imprimées sur le mobile — le backend ne recalcule plus la mise via `checkAdvance()` ; flag persisté `mobile_financial_terms_locked` ; validation des montants mobile ; application unique dans `buildDistribution`.
- mode legacy stock (`ENABLED_FIFO_STOCK_VALUATION` OFF) : contrat `registerEntry()` documenté — retourne volontairement `null` (aucun lot créé), sans NPE côté appelants.
- refresh token : la chaîne `Optional` filtre désormais un `User` null (token orphelin / état DB corrompu) au lieu de provoquer une `NullPointerException` dans la validation device.
- livraison stock tontine : en mode legacy (FIFO désactivé), `purchasePrice` des lignes est désormais renseigné depuis le prix catalogue article à la livraison, aligné sur `StockRequestService` — corrige un `totalPurchasePrice` à 0 si le prix n'était pas figé à la création.
- ventes crédit : `totalMargeValue` sur le stock commercial cumule désormais la marge (`qty × (prix vente − PMP achat)`) et non le coût d'achat ; migration de rattrapage des données historiques.
- providers cloud **OpenAI** (`elykia.ai.provider=openai`) et **Gemini/Vertex AI** (`elykia.ai.provider=gemini`) ; doc mise à jour dans `AI_ASSISTANT.md`.
- provider cloud **Anthropic (Claude)** câblé (`elykia.ai.provider=anthropic`) ; doc providers cloud dans `AI_ASSISTANT.md`.
- rate limit cumulatif — **15/min** (anti-abus) + quotas **20/jour** et **120/semaine** ; rôles dédiés `ROLE_AI_CHAT` et `ROLE_AI_REPORT` (API + auto-init profils GESTIONNAIRE/ADMIN).
- rate limiting par utilisateur (`AiRateLimiter`), audit structuré (`AiAuditService`), tests `AiRateLimiterTest`.
- enrichissement `schema-catalog.json` (stock : `stock_request`, `stock_return`, `commercial_monthly_stock`, `commercial_stock_movement`, `article_history`, `cash_deposit`, rapport journalier étendu) ; filtre row-level par colonne catalogue (`collector` ou `commercial_username`).
- module `core/ai` avec Spring AI + provider stub/Ollama, orchestrateur dual pipeline (Text-to-SQL sécurisé + RAG user-guide), catalogue schéma (`schema-catalog.json`), validateur SQL (JSqlParser), filtre row-level commercial, sessions persistées (`ai_conversation` / `ai_message`, migration V61), API REST `/api/v1/ai/*` testable via Swagger, doc `backend/docs/AI_ASSISTANT.md`.
- démarrage sans clé OpenAI — désactivation explicite des modèles audio/image/moderation Spring AI (`spring.ai.model.audio.speech: none`, etc.) et ordre corrigé de `AiProviderEnvironmentPostProcessor`.
- démarrage avec plusieurs starters Spring AI — conflit `EmbeddingModel` (Ollama + OpenAI) résolu via `AiEmbeddingConfiguration`, `@Qualifier` dans `GuideVectorSearch` et `spring.ai.model.embedding: none` par défaut.
- KPI liste des ventes (`list-summary`) : requêtes SQL corrigées (`c.visibility` au lieu de `c.state`, colonne réelle en base).
- opération journalière caisse : la liste et le PDF des crédits non recouvrés s'appuient sur l'absence de ligne `CreditTimeline` pour la journée comptable courante, au lieu du flag `dailyPaid` (source de données incorrecte malgré le cron).
- opération journalière : requête optimisée (anti-join `LEFT JOIN` au lieu de `NOT EXISTS` corrélé), filtre sur la journée via `LocalDate.now()`, index Flyway V60 sur `credit_timeline` et `credit`.
- fiche PDF réception de stock : libellé article combinant désormais nom commercial et nom (`commercialName` + `name`) ; en-tête AMENOUVEVE - YAVEH, date de génération et copyright Elykia en pied de page.
- modification de mise tontine : les scopes `FUTURE_ONLY` et `CURRENT_AND_FUTURE` n'altèrent plus les allocations historiques (part société/contribution passées) ; seul `GLOBAL` déclenche un recalcul rétroactif des collectes.
- calcul de la mise applicable par date : prise en compte de `endDate` dans l'historique des montants pour éviter des sélections de montant hors période.
- annulation d’une collecte tontine (normale ou rattrapage) : suppression logique de la collecte, recalcul complet des contributions du membre, ajustement des agrégations `DailyCommercialReport` et journalisation d’une opération négative dédiée.
- nouvelle permission `ROLE_CANCEL_TONTINE_COLLECTION` attribuée au profil ADMIN pour contrôler l’action d’annulation.
- les opérations financières web de versement caisse et de mise journalière réutilisent désormais la première opération en cas de renvoi du même `reference` (idempotence anti-doublon sur réseau instable).
- recouvrement stock mensuel : exclusion explicite des crédits `RAT-*` non rattachés aux items du stock courant ; suppression migration V54 erronée (rattrapage avril ≠ stock mai).
- création crédit rattrapage : marqueur `RATTRAPAGE_STOCK` sur `oldReference`, validation de la date de début vs mois stock source.
- listes stock (demandes/retours) : requêtes filtrées compatibles PostgreSQL (paramètres date nullable via SpEL).
- entité `Credit` : suppression du `DEFAULT` dans `columnDefinition` de `credit_purpose` (DDL Hibernate incompatible PostgreSQL ; défaut géré par Flyway V52 et valeur Java).
- requêtes JPQL `CreditRepository` et `TontineMemberRepository` : constructeur `ClientRespDto` aligné sur les champs dual-crédit (démarrage application).
- `CreditRespDto` : champ `advance` exposé dans les réponses API et requêtes JPQL `CreditRepository` (sync mobile des distributions) ; corrige l'avance toujours à 0 dans le détail distribution après initialisation.
- KPI recouvrement stock mensuel : correction sur-attribution (retrait du rapprochement article/mois trop large, plafond sur `totalSoldValue`, invariant recouvré + reste = total dû) ; script SQL `docs/sql/diagnostic_stock_recovery.sql`.
- ventes comptant : valorisation du stock commercial corrigée (`totalSoldValue`, PMP, prix d'achat) avec repli sur `sellingPrice` si `unitPrice` absent, et migration `V50` de rattrapage des données historiques.
- ventes crédit/comptant : le `unitPrice` des lignes `CreditArticles` est figé dès le passage en `INPROGRESS` (setter, garde JPA `@PreUpdate`, blocage du recalcul catalogue dans `totalAmount`) pour éviter l'écrasement des prix historiques lors d'évolutions tarifaires.
- rapports mensuels : clôture des stocks mensuels hors transaction `prepare` (une transaction `REQUIRES_NEW` par commercial) pour éviter le rollback silencieux lorsque la clôture échoue pour un commercial.
- rapports mensuels : génération parallèle des PDF commerciaux — le run est commité avant les écritures outbox/fichiers (transactions `REQUIRES_NEW` par worker) pour éviter la violation de clé étrangère `run_id`.
- rapports mensuels : colonnes d'audit alignées sur `date_reg` / `reg_user_id` (convention `BaseEntity`) dans les migrations et requêtes SQL natives ; migration corrective `V49` pour les environnements déjà déployés.

## Customer-space — [0.0.1] — 2026-07-02

### Added

- infrastructure tests : Playwright (E2E mobile), Karma headless, skill `customer-space-testing`, workflow CI découplé `ci-customer-space.yml`.
- splash S-01, auth S-02, dashboard S-03, navigation par onglets bas (`CustomerTabBarComponent`).
- parcours achats S-04/05/06 (filtres, détail, timeline pastilles, lien paiement) avec tests unitaires et E2E `purchases-flow`.
- paiement Mobile Money S-07/08 (préremplissage montant/mise, confirmation) avec tests et E2E `mobile-money`.
- commande S-09/10/11 : `CartService`, catalogue, panier, confirmation API ; E2E `order-flow`.
- profil client (déconnexion) et Capacitor `com.optimize.elykia.customer` ; E2E `logout`.
- skill Cursor `customer-space-ui-style` aligné sur les maquettes wireflow (design tokens Playfair/DM Sans, patterns Ionic premium).
- thème global (`variables.scss`, `global.scss`, fonts) et wizard auth multi-étapes (téléphone local → PIN ou OTP Firebase + configuration PIN).
- utilitaire `PhoneNormalizer` (+228 côté Firebase uniquement) et intégration Firebase Phone Auth (SDK).
- E2E `auth/setup-pin` (OTP mocké via `window.__E2E__`) ; tests unitaires `catalog`, `cart`, `order-confirmation`.
- script `firebase:configure`, doc `docs/FIREBASE_SETUP.md`, job CI `build-customer-space-prod` avec secrets `CUSTOMER_SPACE_GOOGLE_SERVICES_JSON` / `CUSTOMER_SPACE_FIREBASE_WEB_CONFIG`.

### Fixed

- splash post-auth : redirection vers `/dashboard` uniquement depuis `/` ou `/auth` (ne bloque plus les deep links E2E `/catalog`, `/purchases`, etc.).
- `FirebaseAuthService` : court-circuit OTP en mode E2E pour le parcours setup PIN sans Firebase réel.

## Docs & Infra

### Fixed

- `bootstrap_server.sh` : service systemd `elykia.service` aligné sur `deploy.sh` (`--project-name elykia-prod`, `--env-file /opt/elykia/prod/.env`) pour ne plus recréer la stack fantôme `deploy-db-1` au boot.
- `import-db.sh` : heuristique de sélection du conteneur Postgres exclut le projet Compose legacy `deploy`.
- `README.md` / `EXPLOITATION.md` : exemples et dépannage mis à jour (`elykia-test-db-1` / `elykia-prod-db-1` au lieu de `deploy-db-1`).

### Changed

- CI `build-frontend` / `build-backend` : actions Docker mises à jour vers les majors Node.js 24 (`setup-buildx-action@v4`, `login-action@v4`, `metadata-action@v6`, `build-push-action@v7`).

### Added

- skill et règle Cursor `mobile-version-bump` : incrément obligatoire de la version mobile (`package.json`, `environment.ts`, `environment.prod.ts`) à chaque modification sous `mobile/`.
- skill Cursor `frontend-lazy-loading-migration` + règle `frontend/**` : activation automatique sur toute tâche frontend ; migration progressive lazy-loading (un domaine eager par tâche, URLs `/{domaine}/...`).
- `CreditListSummaryServiceTest`, specs composants `credit-list-kpi` et `credit-list`.
- `CashDepositCategoryCalculatorTest`, `CashPeriodRemittanceServiceTest`, spec modèle `daily-commercial-report.model`.
- publication automatique de l'APK test/prod vers MinIO et mise à jour du manifest après build release (`publish-mobile-apk.sh`).
- variables `MINIO_MOBILE_RELEASES_BUCKET` et `MOBILE_RELEASE_CHANNEL` (test/prod) pour le canal de distribution mobile.
- workflow GitHub Actions `e2e.yml` (ELYKIA QA — E2E Web) : smoke + golden path Playwright après déploiement TEST CD, en parallèle du build APK mobile.
- `README.md` racine (vue fonctionnelle, structure, démarrage dev) et `docs/README_E2E_TEST.md` (documentation complète des tests E2E).
- `db_restore_from_drive.sh` : restauration manuelle prod depuis le dernier backup Google Drive (reprise après incident), via `import-db.sh`.
- `docker-compose.dev.yml` : MinIO local sur les ports 19000 (API) et 19001 (console), sans Traefik, ports configurables via `MINIO_API_PORT` / `MINIO_CONSOLE_PORT`.
- skill Cursor `.cursor/skills/keep-changelog/` — impose la mise à jour du changelog après chaque tâche agent (équivalent projet de `.agent/skills/keep-changelog/`).
- `docs/CHANGELOG.md` — journal des modifications du monorepo ELYKIA (format Keep a Changelog).
- Skill `.agent/skills/keep-changelog/` — impose la mise à jour du changelog après chaque tâche agent.

### Changed

- script `diagnostic_stock_recovery.sql` : libellé article via `CONCAT(type, marque, model)` (requêtes 6–7), ajout requête 7 pré-déploiement (attribution history + `stock_item_id`).
- skill `frontend-ui-style` : règle obligatoire de persistance d'état liste (`sessionStorage`).
- CI/CD : le mobile est découplé du gate de déploiement (`ci-mobile.yml` indépendant de `ci.yml`) ; le CD ne bloque plus sur un échec mobile, l'APK release attend les deux workflows.
- spec dual-crédit : révocation possible même avec crédit BUSINESS en cours (bloque seulement les futures créations) ; historique immuable des habilitations/révocations (`BusinessCreditAuthorizationEvent`).
- pipeline CD : détection automatique des changements dans `deploy/` ; les jobs test, prod et promote passent `-fu` à `deploy.sh` pour resynchroniser `/opt/elykia/deploy` sur le serveur avant le déploiement.
- build APK test/prod : synchronisation de `versionName` et `versionCode` depuis `mobile/package.json` vers `android/app/build.gradle` avant `assembleRelease` (script `sync-android-version.sh`).
- convention d'ordre descendant des sections du changelog (date la plus récente en haut).
- skill `keep-changelog` : journal versionné par composant (`package.json` / `pom.xml`) à la place de `[Unreleased]` ; migration du contenu historique.

### Fixed

- `rollback.sh` : lecture/écriture des releases et du pointeur `*_current.txt` sous `/opt/elykia/<env>/releases/` (aligné sur `deploy.sh`), mise à jour de `/opt/elykia/<env>/.env` et `docker compose` avec `--project-name` / `--env-file` ; extraction des images tolérante (`grep || true`) ; `--last` basé sur le pointeur courant et l'ordre chronologique des fichiers (plus le tri `mtime`) pour enchaîner plusieurs rollbacks — corrige l'échec « No current release pointer found » en prod.
- service Ollama optionnel dans `deploy/docker-compose.dev.yml`.
- `SqlValidatorTest`, `SqlRowLevelFilterTest`, `AiOrchestratorServiceTest`.
- guide Ollama dev et dépannage TLS (`deploy/OLLAMA_DEV.md`).
- diagnostic recouvrement requête 7 : colonnes PMP, `quantity_sold`, `pmp × qty` et écart vs `total_sold_value`.
- pipeline E2E : seed automatique des articles de référence (`V14__insert_articles.sql`) après démarrage du backend sur Postgres vierge, corrigeant l'échec `ensureArticleWithStock` quand `/api/v1/articles/enabled` est vide.
- labels Traefik MinIO (test/prod) : liaison explicite router → service pour la console (port 9001) et l'API S3 (port 9000), corrigeant le 404 sur `minio*.amenouveve-yaveh.com` avec Traefik v3.
- `db_backup_upload.sh` : recherche des dumps alignée sur le nom réel produit par `db_backup.sh` (`elykia_db_backup_prod_*.dump` au lieu de `prod_*.dump`).
- réintégration de la configuration MinIO S3 depuis `feature/s3` : service MinIO dans les docker-compose test/prod, labels Traefik (console + API), variables d'environnement backend et templates `.env` dans `setup-server.sh` (conservation des ajouts rclone).
