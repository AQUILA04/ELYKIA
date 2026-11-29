---
name: Alignement carnet crédit
overview: Sur la branche feat/credit-carnet-inverse-align (worktree isolé depuis origin/main), accepter un écart vente où le système dépasse le carnet en annulant les recouvrements nécessaires, en réenregistrant le reliquat pour coller au carnet, et en gardant une trace qu’un administrateur peut annuler.
todos:
  - id: gitignore-mobile
    content: Ignorer mobile/test-results/ ; laisser le checkpoint d’artefacts sur l’autre branche
    status: completed
  - id: align-service
    content: "Accepter l’écart vente inverse : annuler le dernier recouvrement ou N recouvrements + montant réenregistré, avec journal V052"
    status: completed
  - id: admin-revert
    content: Endpoint admin de retour arrière qui restaure les timelines et repasse la décision à REVERTED
    status: completed
  - id: ui-guide
    content: Activer Accepter / Revenir en arrière à l’écran, mettre à jour le guide, l’index RAG et le changelog
    status: in_progress
isProject: false
---

# Accepter un écart vente quand le système dépasse le carnet

Le commit local d’artefacts (`target/`, `.factorypath`, `test-results`) reste sur `migration/navigation-modules-design-tokens`. Ces chemins sont déjà ignorés côté `backend-lib` ; `mobile/test-results/` ne l’est pas : l’ajouter à [mobile/.gitignore](mobile/.gitignore).

Travail dans `c:\Users\kahonsu\Documents\GitHub\ELYKIA-wt-credit-carnet-align`, branche `feat/credit-carnet-inverse-align` (basée sur `origin/main`, backend `1.68.0`, frontend `2.69.0`).

Aujourd’hui, [CarnetEcartDecisionService.acceptCredit](backend/src/main/java/com/optimize/elykia/core/service/carnet/CarnetEcartDecisionService.java) ignore l’écart dès que le carnet n’est pas supérieur au système. L’annulation d’un recouvrement existe déjà : `CreditTimelineService.cancelRecovery` (soft-delete, baisse du payé, événement de caisse du jour d’origine).

## Règle d’alignement

Écart à retirer = montant système − montant carnet.

Recouvrements concernés : timelines du crédit encore actives, de la plus récente à la plus ancienne.

- Si cet écart est égal au **dernier** recouvrement : on annule seulement celui-là. Rien n’est réenregistré.
- Sinon : on annule les recouvrements les plus récents jusqu’à ce que leur somme couvre l’écart. Si la somme dépasse l’écart, on **enregistre** un recouvrement du trop-annulé (somme annulée − écart), daté du jour du recouvrement qui chevauchait la limite. Le payé du crédit retombe sur le carnet. Si la somme tombe juste, aucun montant n’est réenregistré.
- Si les recouvrements actifs ne couvrent pas l’écart : refus, rien n’est modifié.

Pas de manquant de caisse : le carnet dit qu’il y a eu moins d’encaissé. L’annulation retire la caisse du jour d’origine ; le montant réenregistré revient sur **ce même jour** (pas sur aujourd’hui), pour que le net de la journée égale la part encore présente au carnet.

```mermaid
flowchart TD
  accept[Accepter écart inverse vente]
  excess[Ecart = système moins carnet]
  last{Egal au dernier recouvrement}
  cancelOne[Annuler ce dernier recouvrement]
  cancelN[Annuler les recouvrements récents jusqu à couvrir l écart]
  over{Somme annulée supérieure à l écart}
  record[Enregistrer le trop-annulé au jour du recouvrement partiel]
  history[Journal d alignement lié à la décision]
  accept --> excess --> last
  last -->|oui| cancelOne --> history
  last -->|non| cancelN --> over
  over -->|oui| record --> history
  over -->|non| history
```

Qui accepte : les mêmes personnes qu’aujourd’hui (le commercial du dossier, le gestionnaire, l’admin). Qui revient en arrière : **admin seulement**.

## Historique et retour arrière

Migration `V052` : table `carnet_ecart_credit_alignment` (décision, crédit, timeline, action `CANCELLED` ou `RECORDED`, montant, référence, date d’opération, commercial, reliquats, `reverted_at` / `reverted_by`).

Statut `REVERTED` sur la décision (chaîne, [CarnetEcartStatus](backend/src/main/java/com/optimize/elykia/core/enumaration/CarnetEcartStatus.java)). Après retour arrière, la file traite cette décision comme absente : l’écart réapparaît dans **Écart inverse**. Les lignes du journal restent.

`POST /api/v1/carnet-ecarts/{decisionId}/revert` réservé à `ADMIN` / `SU` :

- chaque timeline `CANCELLED` redevient active, le payé du crédit est recrédité, l’encaissement du jour d’origine est republié ;
- la timeline `RECORDED` passe par `cancelRecovery` ;
- les lignes sont marquées revenues, la décision passe à `REVERTED`.

Refus si déjà revenu, ou si un recouvrement plus récent a été saisi après l’alignement.

Entrée minimale dans [schema-catalog.json](backend/src/main/resources/ai/schema-catalog.json).

## Écran et guide

Dans [carnet-ecart-list](frontend/src/app/features/carnet-ecart/pages/carnet-ecart-list/carnet-ecart-list.component.ts) : **Accepter** devient possible pour une vente en écart inverse. La fenêtre décrit l’annulation (dernier recouvrement, ou plusieurs plus le montant réenregistré). Le bouton Confirmer n’est plus bloqué dans ce cas. Sur **Acceptés**, un admin voit **Revenir en arrière**.

Guide, langage métier, sans comparer les rôles dans la page du commercial : [user-guide/docs/commercial/ecarts_carnet.md](user-guide/docs/commercial/ecarts_carnet.md) et la phrase correspondante de [user-guide/docs/recovery-manager/web.md](user-guide/docs/recovery-manager/web.md). Puis index RAG et build MkDocs vers `frontend/src/user-guide/`.

Versions : backend `1.69.0`, frontend `2.70.0`, changelog. Mobile inchangé (l’acceptation est sur le web).
