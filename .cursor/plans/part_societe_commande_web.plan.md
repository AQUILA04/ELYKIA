---
name: "Part société commande web"
overview: "La fenêtre de commande tontine du web (PR #313) ne saisit pas la part société et ne l’envoie pas avec la commande, contrairement au mobile. Le serveur refuse donc l’enregistrement à la fin. Le correctif aligne ce parcours sur le mobile, sur une branche partie de origin/main."
todos:
  - id: "branch-main"
    content: "Créer la branche depuis origin/main"
    status: completed
  - id: "order-share-flow"
    content: "Saisie différée, plafond local et societyShareAdjustment dans la fenêtre de commande (création et livraison directe)"
    status: completed
  - id: "member-entry"
    content: "Ouvrir la fenêtre d'articles sans enregistrer la part à part avant"
    status: completed
  - id: "tests-docs"
    content: "Specs, changelog 2.71.2, guide utilisateur, index RAG et memory bank"
    status: in_progress
isProject: false
---

# Part société dans la commande tontine web

## Constat

La PR [#313](https://github.com/AQUILA04/elykia/pull/313) (`2d6d0f9c`, fusionnée le 2026-12-01) aligne la fenêtre d’articles du web sur le mobile : stock ou catalogue, commande, livraison directe, modification. Elle ne reprend pas la saisie de la part société qui, sur le mobile, fait partie de cet écran.

Le serveur, dans [`TontineDeliveryService.applySocietyShareAdjustment`](backend/src/main/java/com/optimize/elykia/core/service/tontine/TontineDeliveryService.java), refuse la **première** commande et la livraison directe quand la session est en mode obligatoire, que la part est encore `AUTO` et qu’il y a des cotisations hors livraison — sauf si `CreateDeliveryDto.societyShareAdjustment` arrive **dans la même requête**. Message : « Réajustement de la part société obligatoire : saisissez la part société réelle de ce membre avant d'enregistrer la commande ou la livraison. » La part est appliquée avant le contrôle du plafond.

```mermaid
flowchart LR
  subgraph mobile [Mobile]
    open[Ouverture commande] --> form[Formulaire part société]
    form --> cart[Articles]
    cart --> post["POST commande + societyShareAdjustment"]
  end
  subgraph web [Web actuel]
    click[Commande de tontine] --> maybe[Dialogue séparé, parfois]
    maybe --> articles[Fenêtre d'articles]
    articles --> bare["POST sans part société"]
    bare --> reject[Refus du serveur]
  end
```

Écart précis avec [`delivery-creation.page.ts`](mobile/src/app/features/tontine/pages/delivery-creation/delivery-creation.page.ts) :

- Le mobile ouvre le formulaire **avant les articles** si le mode est obligatoire et que la part n’est ni validée, ni corrigée, ni verrouillée par le chef de recouvrement. Annuler ferme l’écran.
- Pendant la commande, **Réajuster la part société** reste disponible (mode obligatoire ou facultatif). Le montant est gardé à l’écran : le solde disponible et le plafond se recalculent tout de suite.
- **Enregistrer la commande** et **Livraison directe** envoient la même saisie : `reference`, `declaredSocietyShare`, `comment`, `source: DELIVERY_CREATION` (voir [`tontine-delivery-sync.service.ts`](mobile/src/app/core/services/sync/tontine-delivery-sync.service.ts)).

Côté web, [`DeliveryArticleSelectionModalComponent.buildCreateDto`](frontend/src/app/tontine/components/modals/delivery-article-selection-modal/delivery-article-selection-modal.component.ts) et la livraison directe n’envoient que le membre, les articles et la date. [`CreateDeliveryDto`](frontend/src/app/tontine/types/tontine.types.ts) n’a pas le champ `societyShareAdjustment`.

La fiche membre a déjà un garde-fou dans `onPrepareDelivery` : il ouvre [`AdjustSocietyShareModalComponent`](frontend/src/app/tontine/components/modals/adjust-society-share-modal/adjust-society-share-modal.component.ts), qui **enregistre tout de suite** via `POST …/society-share-adjustments` (`source: WEB_MEMBER`, réservé à `ROLE_EDIT_TONTINE`, chef de recouvrement, admin). Ce n’est pas le parcours mobile : la fenêtre d’articles ne voit pas la saisie, le plafond ne bouge pas dans la même opération, et un commercial qui peut commander sans ce droit ne peut pas faire passer l’étape. S’il arrive quand même au bouton d’enregistrement, le serveur refuse à la fin.

Le backend ne change pas : le contrat `societyShareAdjustment` existe déjà.

## Correctif

Branche créée depuis `origin/main` (l’arbre actuel est `migration/navigation-modules-design-tokens`).

1. **Saisie différée dans le formulaire existant.** Ajouter un mode au dialogue de réajustement : il affiche les mêmes montants (total cotisé hors livraison, part du système, total disponible, part réelle, note, total disponible réel) mais **ne poste pas**. Il renvoie le montant et la note. Le bouton de la fiche membre continue d’enregistrer tout de suite.
2. **Dans la fenêtre de commande (création seulement).** Au premier affichage, si la session du membre est `MANDATORY`, la part est `AUTO`, il y a des cotisations hors livraison et la part n’est pas verrouillée : ouvrir ce formulaire avant les articles. Annuler ferme la fenêtre de commande. Un bouton **Réajuster la part société** reste visible en mode obligatoire ou facultatif (masqué si « Aucun », membre livré, ou part verrouillée). La modification et la réduction d’une commande déjà enregistrée ne redemandent pas l’étape : le serveur ne l’impose que lorsqu’aucune commande n’existe.
3. **Plafond local, même règle que le mobile.** Tant que la saisie n’est pas envoyée : le disponible devient `disponible + part actuelle − part saisie` (plancher 0, part plafonnée au total cotisé hors livraison). Le plafond prévisionnel déjà renvoyé par le serveur baisse de la hausse au-dessus de la part du système ; une baisse de part ne le relève pas. Le plafond du panier reste `max(prévisionnel ajusté, disponible)`. La livraison directe se juge sur ce disponible recalculé. Fonction pure à côté de `directDeliveryBlocker`, couverte par le spec existant.
4. **Même requête que la commande.** `CreateDeliveryDto` porte `societyShareAdjustment`. `buildCreateDto` et la livraison directe l’ajoutent quand une saisie est en cours : une référence stable pour la fenêtre (`SSA-WEB-…`), le montant, la note, `source: DELIVERY_CREATION`. Avant l’envoi, si l’étape est encore obligatoire et qu’aucune saisie n’est là, le bouton reste inactif et le message s’affiche dans la fenêtre — pas après le refus du serveur.
5. **Fiche membre.** `onPrepareDelivery` ouvre directement la fenêtre d’articles. Plus d’enregistrement séparé avant le choix des articles, pour ne pas appliquer la part deux fois.

## Livraison

- Frontend **2.71.2** (correctif de parcours, backend inchangé) dans [`docs/CHANGELOG.md`](docs/CHANGELOG.md) et [`frontend/package.json`](frontend/package.json).
- Guide commercial [`user-guide/docs/commercial/tontine.md`](user-guide/docs/commercial/tontine.md) : dans **Commande de tontine** / **Livraison fin d’année**, la part société se saisit dans la fenêtre, avant les articles quand la session l’exige, et le solde affiché suit la saisie. Régénérer l’index RAG et le guide HTML.
- [`memory-bank/activeContext.md`](memory-bank/activeContext.md) : une phrase sur ce parcours.
