# Ordre de migration des modules frontend — révision de décembre 2026

> Statut : proposition, en attente de validation métier des trois cahiers des charges (décembre 2026).
> Les cahiers sont dans `docs/cahiers-des-charges/`. Aucune vérification dans le code n'a été faite pour ce document.
>
> **Suite exécutable (vérifiée sur `migration-develop` au 2026-12-14) :** voir [`.cursor/plans/plan_implementation_migration_2027.plan.md`](plan_implementation_migration_2027.plan.md) — plan d'implémentation étape par étape (Étapes 0 à 6, lots Backend/Frontend/Mobile/Espace client, inventaire des 12 points d'entrée `RG-31`, impacts croisés, réservations Flyway `V110`–`V120` et SQLite `v47`–`v49`, et réalignement constatant que **Finance Lots 1–8** et **Tontine Lots 1–7 & 10** sont déjà fusionnés sur `migration-develop`).

## Sources

| Cahier | Fichier | Version | Échéance |
|---|---|---|---|
| Validation des clients 2027 | `docs/cahiers-des-charges/cahier-des-charges-validation-clients-2027-elykia.pdf` | 2.0 — 10/12/2026 | Passage à 2027 proposé le **1er janvier 2027** (Q-01) |
| Packs tontine prédéfinis | `docs/cahiers-des-charges/cahier-des-charges-packs-tontine-elykia.pdf` | 1.0 — 09/12/2026 | Catalogue publié avant l'ouverture des adhésions de la 5ᵉ édition |
| Gestion du personnel | `docs/cahiers-des-charges/cahier-des-charges-gestion-personnel-elykia.pdf` | 1.0 — 08/12/2026 | Aucune |

Modules déjà migrés : Stock, Ventes & Recouvrement, Finance & Caisse (lots 1 à 8, `.cursor/plans/finance_redesign.plan.md`), Tontine (lots 1 à 7 et 10, `.cursor/plans/tontine_redesign.plan.md`).

## Ce que chaque cahier impose

### Validation des clients 2027
- États Actif / Dormant / Archivé sur le statut d'activation existant ; historique des changements d'état et de champs.
- Une seule définition des « bonnes informations » (mobile, web, espace client, serveur) ; listes de référence paramétrables (RG-03) : types de pièces, préfixes de téléphone, numéros génériques interdits, âge minimum.
- Le serveur refuse toute nouvelle opération pour un client non actif (RG-31) : vente à crédit, distribution, rattrapage, adhésion tontine, commande, ouverture de compte ou d'adhésion. Les encaissements sur l'existant suivent CH-04.
- Le mobile envoie la date de saisie (RG-14) ; la date de synchronisation n'est plus la référence.
- Mobile : « Clients 2027 » par défaut, « Clients existants », renouvellement hors ligne, mise à jour synchronisée avant l'opération (CH-05).
- Web : filtre par état, renouvellement (CH-07), archivage par agence (CH-08), compteurs (RG-39).
- Lots du cahier : 1 critères + états + liste 2027 + renouvellement mobile + contrôle serveur ; 2 renouvellement web + archivage + compteurs ; 3 doublons probables.

### Packs tontine
- Se construisent sur la refonte Tontine (éditions par agence, prix tontine, commandes, remises) : une seule refonte, pas deux.
- Catalogue, choix à l'adhésion (mobile hors ligne, web, espace client), suivi de la collecte, remise « pack + argent », répartition du prix sur les lignes (marges), prévision des besoins, rapports.
- Dépend de la validation clients (un client dormant se renouvelle avant d'adhérer) et de Finance si le surplus est remis en espèces (CH-06 B).

### Gestion du personnel
- « Organisation & Équipe » devient un module à fortes règles : dossiers, contrats et alertes, barèmes de commissions, cumul journalier (web et mobile « Ma journée »), avances, prêts, retenues, paie, bulletins, rapports.
- Dépend de Finance : journées figées, versement au guichet (CH-07), dépenses de type « Salaire », clôture du mois (CH-21), sorties d'argent des avances.
- Dépend de Ventes & Recouvrement : nouveau mode de règlement « Retenue sur salaire » dans les dettes ; commission de recouvrement liée aux mises couvertes par un versement.
- Dépend de la Tontine pour la commission tontine.
- Les fiches « promoteur » (commerciaux enregistrés comme clients) : voir Q-07 du cahier clients.

## Ordre proposé

| Étape | Module | Contenu |
|---|---|---|
| **1** (avant le 1er janvier) | **Clients — lot Validation 2027** | Backend : états, historique, critères communs, date de saisie, contrôle serveur dans Ventes / Tontine / Commandes / Comptes. Mobile : liste 2027, clients existants, renouvellement hors ligne. Web : migration de l'écran Clients avec filtre par état et renouvellement. Écran de paramétrage des listes de référence. |
| **1 bis** (en parallèle) | **Finance & Caisse, lots 1 à 4** | Registre « à verser », journée par agence, guichet, trésorerie, arrêté du jour. Prévus avant janvier 2027. |
| **2** (janvier) | **Clients — suite et Services en ligne** | Archivage des dormants, compteurs, puis doublons probables (facultatif, Q-08) ; inscriptions, adhésions et paiements clients de l'espace client. |
| **3** (début 2027) | **Tontine + Packs** | Refonte Tontine avec les packs, dans la même livraison. Catalogue publié avant l'ouverture des adhésions de la 5ᵉ édition. |
| **4** | **Personnel & Paie** | Lot 1 (dossiers, contrats, alertes) démarrable plus tôt car indépendant de Finance. Lots 2 et 3 (barèmes, cumul, déductions, paie) après la clôture du mois de Finance et la Tontine. |
| **5** | **Pilotage & Rapports** | Lisent tous les autres modules ; reprennent les compteurs clients, les tableaux de bord packs, la masse salariale, la rentabilité par agent. |
| **6** | **Administration** et référentiels restants | Peu de règles métier ; les accès suivent le statut « Suspendu » / « Sorti » du personnel. |

## Risques

1. **Charge avant janvier** : l'étape 1 et la fin de Finance tombent dans la même fenêtre. Repli : livrer le minimum du passage (critères, états, contrôle serveur, liste mobile) et reporter archivage, compteurs fins et doublons.
2. **Date de passage (Q-01)** : le 1er janvier laisse peu de temps pour livrer l'application mobile (déploiement) et former les commerciaux. À confirmer avec le métier.
3. **Bascule** : le passage met tous les clients existants à « Dormant » d'un coup ; prévoir une répétition sur des données proches de la production et la vérification que les encaissements en cours restent possibles (CH-04).
4. **Date de création** : aujourd'hui, la date retenue est celle de la synchronisation ; sans la date de saisie du terrain, une fiche saisie hors ligne avant le passage serait mal classée (RG-14).
5. **Ventes (déjà livré)** : le contrôle de l'état client et le mode « Retenue sur salaire » touchent un module fini ; à traiter comme évolutions, sans rouvrir la migration.
6. **Mobile (lot 8 en attente)** : liste 2027, packs, « Ma journée » avec rémunération, hors ligne ; à traiter module par module plutôt qu'en lot séparé final.

## Décisions métier attendues

- Clients : CH-01 à CH-08 et Q-01 à Q-08 du cahier, en priorité Q-01 (dates), CH-03, CH-04, CH-05, Q-03 (âge), Q-07 (promoteurs).
- Packs : CH-01 à CH-17 et Q-01 à Q-09, en priorité CH-01, CH-03, CH-06, CH-07.
- Personnel : CH-01 à CH-22 et Q-01 à Q-09, en priorité CH-04, CH-05, CH-07, CH-21, CH-22.
- Finance : les 19 questions du plan `finance_redesign.plan.md`.

## Prochaines actions

- Ouvrir une session plan et maquettes pour l'étape 1 (Clients — Validation 2027).
- Repérer dans le code tous les points d'entrée d'opérations qui devront refuser un client non actif.
- Relire les cahiers Packs et Personnel pour en extraire les points qui touchent Finance et Ventes et les reporter dans leurs plans.
