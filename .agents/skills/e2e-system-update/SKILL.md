---
name: e2e-system-update
description: >
  Impose la mise à jour des tests E2E Full-System (`e2e/system`) à chaque ajout
  ou modification de fonctionnalité. À appliquer systématiquement dès qu'un
  parcours, une règle métier, un écran, un droit, un calcul ou une API visible
  change dans frontend/, mobile/, customer-space/ ou backend/.
---

# Tests E2E Full-System — mise à jour obligatoire

La suite Full-System est la preuve de bout en bout contre le vrai backend, PostgreSQL et MinIO. Un test unitaire vert, un smoke Playwright ou un guide régénéré ne la remplacent pas.

Référence d'exécution : [`docs/README_E2E_TEST.md`](../../../docs/README_E2E_TEST.md) § Suite E2E Full-System. Plan d'architecture : [`.cursor/plans/e2e_full_system_automation.plan.md`](../../plans/e2e_full_system_automation.plan.md).

## Quand l'appliquer

Dès qu'une tâche **ajoute** une fonctionnalité ou **modifie** une fonctionnalité existante :

- nouvel écran, bouton, champ, statut, permission, paramètre ou message de parcours
- changement de calcul (montant, stock, dette, plafond, date, session)
- nouvel endpoint ou contrat consommé par un client
- changement de workflow (validation, livraison, synchro, hors ligne, clôture)

Les trois applications ont leur dossier dédié, séparé des smoke tests :

| Application | Dossier |
|-------------|---------|
| Admin web | `frontend/e2e/system/` |
| Mobile terrain | `mobile/e2e/system/` |
| Espace client | `customer-space/e2e/system/` |

Couches web : `layer-0-foundation` (socle, clients, droits), `layer-1-stock`, `layer-2-operations` (vente, tontine, finance), `layer-3-downstream` (carnet, paie), `layer-4-analytics` (rapports, BI, IA, chaîne d'or).

## Définition du fini

Une fonctionnalité n'est pas livrée tant que :

1. Le spec Full-System du parcours touché est **créé ou mis à jour** dans le `e2e/system/` de chaque application concernée.
2. Le cas nominal **et** au moins un cas de refus ou d'invariant (droit, stock, montant, statut) sont couverts lorsque la fonctionnalité les introduit.
3. Les sélecteurs stables (`data-testid`) et, si besoin, le Page Object (`frontend/e2e/system/pages/`) suivent le changement d'écran.
4. Un seed API (`ScenarioSeeder` / helpers) prépare les préconditions déjà validées en amont ; le parcours sous test passe par l'UI ou par l'API réelle, sans mock d'API interne.
5. Les assertions métier utilisent `InvariantAsserter` (`before` / `after` sur succès, `assertUnchanged` sur refus) dès que stock, vente, tontine, finance, paie ou client bougent.
6. La commande de la couche concernée est indiquée dans le résumé (`npm run test:e2e:system:layerN` ou `npm run test:e2e:system`).

## Où ranger le spec

- Client / droits / paramètres / cycle 2027 → `frontend/e2e/system/layer-0-foundation/`
- Catalogue, réception, stock commercial, transfert, inventaire → `layer-1-stock/`
- Crédit, caisse, tontine, finance → `layer-2-operations/`
- Carnet, chef de recouvrement, paie → `layer-3-downstream/`
- Rapports, BI, Elykia IA, chaîne d'or → `layer-4-analytics/`
- Parcours téléphone commercial ou chef de recouvrement → `mobile/e2e/system/`
- Parcours client (OTP, panier, tontine, paiement) → `customer-space/e2e/system/`

Si le changement traverse plusieurs couches, mettre à jour chaque spec dont le parcours ou l'invariant change, y compris la chaîne d'or si le maillon UI inter-modules change.

## Exceptions

- Refactor purement interne sans changement de comportement, d'UI, de contrat ni de règle
- CI, dépendances, docs seules, skill, changelog
- Correctif de test Full-System lui-même

En cas de doute : mettre à jour `e2e/system`.

## Interdit

- Livrer une fonctionnalité nouvelle ou modifiée sans toucher `e2e/system/`
- Se contenter d'un test unitaire, d'un smoke ou d'un golden path historique
- Laisser un spec qui décrit l'ancien libellé, l'ancien plafond, l'ancien droit ou l'ancienne date
- Ajouter un mock d'API interne dans `e2e/system/` (réservé aux smoke mockés hors Full-System)

## Checklist avant de répondre

```
- [ ] Fonctionnalité ajoutée ou modifiée ?
- [ ] Spec e2e/system créé ou mis à jour pour chaque application touchée
- [ ] Page Object / data-testid alignés si l'écran a changé
- [ ] InvariantAsserter sur les écritures d'argent, stock, dette, droit
- [ ] Commande de couche citée dans le résumé
```
