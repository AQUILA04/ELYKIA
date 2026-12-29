# G9 — Espace client tontine (E12, E13, E40)

Lot unique du plan `.cursor/plans/plan_audit_gaps_migration_develop.plan.md`. Base : `origin/migration-develop`.

## Constat vérifié dans le code (avant changement)

- E40 : `tontine-join.page.ts` plafonne `remainingSessionMonths` à 10. Une session du 1er janvier au 30 novembre compte 11 mois, l’écran en compte 10.
- E40 : `tontine-detail.page.ts` divise `validatedMonths` par 10 ; le HTML téléphone affiche `validatedMonths/10`. Le bureau plafonne aussi le carnet à 10 lignes.
- E12 : `tontines.page.ts` et `home-mobile.component.ts` calculent la jauge au temps écoulé (`Date.now()`), pas au net sur le prix du pack.
- E13 : `tontines.page.ts` `statusLabel` ne traduit pas `READY` (ni `ORDER_AWAITING`, ni `SETTLED_NO_DELIVERY`) : le code brut s’affiche.
- Le backend expose `/api/v2/tontine/packs/tracking` au personnel seulement. Les contributions client n’ont ni pack, ni pourcentage pack, ni nombre de mois de session.
- `GET /api/customer/tontine/packs` passe déjà par `listPublishedForAgency` (`toView(..., false)`) : coût et marge déjà nuls. Pas un écart G9.
- `joinTontineSession` appelle déjà `membershipRequestService.submit` (L4). G9 ne change pas l’adhésion.

## Cible

- Estimation d’adhésion : mois restants réels, horloge `Africa/Lome`, sans plafond 10.
- Jauge pack : `availableContribution / packPrice`, même formule que le suivi personnel.
- Jauge formule libre : mois validés / durée réelle de session, pas le calendrier seul.
- Statut `READY` : « Prête ».
- Lecture client du pack : prix, net, pourcentage, statut. Aucun coût, aucune marge, aucune part société.
- Téléphone et bureau.

## Cas qui faussent l’opération

| Cas | Fait observable | Test |
|---|---|---|
| Session 1 janv.–30 nov. | Estimation = 11 mois | `TontineSessionCalendarTest`, spec join |
| Session plus longue que 10 mois | Plus de plafond 10 | spec join |
| Pack à mi-parcours | Jauge = net / prix pack, pas le temps écoulé | IT pack + spec détail |
| Formule libre | Jauge = mois validés / durée session | spec détail |
| Statut READY | Libellé « Prête » | spec liste |
| Autre client | Lecture pack refusée | IT ownership |
| JSON client | Pas de `societyShare`, `estimatedCost`, `estimatedMargin` | IT + e2e system |
| Pack introuvable | Pas de 500 ; jauge session | IT |
| Prix pack nul | Pourcentage 0, pas de division par zéro | test calcul |
