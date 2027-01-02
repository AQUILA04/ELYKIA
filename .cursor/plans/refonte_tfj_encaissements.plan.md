# Plan : refonte de la TFJ (saisie des encaissements)

Statut : à valider. Rien n'est développé.

## Constat (`/cash-desk/tfj`, écran repris de l'ancien système)

1. Il distingue des « mises normales » (1x) et « spéciales » (>1x), notion abandonnée. On ne peut saisir
   qu'un multiple de la mise (0x à Nx), pas un montant libre.
2. Il ne montre que les crédits du compte connecté (`by-collector/all-grouped`) : un gestionnaire voit une page vide.
3. Les encaissements refusés sont perdus de vue : la réponse de `recoveries/batch` (réussis et échoués) est
   ignorée par `tfj.component.ts`, qui enchaîne sur le billetage et affiche un récapitulatif.
4. Il mélange trois actes : encaisser, compter les billets, fermer la caisse (`finish()`).
5. Les mots « normale / spéciale » restent ailleurs : fiche crédit classique (web), liste de synchronisation (mobile),
   `isDefaultStake` (modèle et base mobile).

## Cible

Un écran « Saisir des encaissements » dans Ventes → Recouvrement, au style des nouvelles pages.

- **Choix** du commercial (imposé pour un commercial connecté) et de la date.
- **Liste** des crédits en cours : recherche, regroupement par quartier, pagination ; reste à payer, mise prévue,
  reliquat disponible.
- **Montant libre** par ligne, prérempli à vide ; un raccourci « mise du jour ». Plafond : reste à payer,
  l'excédent suivant les règles de reliquat existantes.
- **Envoi** en un seul lot (`POST /api/v1/credits/recoveries/batch`), puis **résultat ligne par ligne** :
  encaissé, ou refusé avec le motif, et reprise des seuls refusés sans doublon (`recoveryId` conservé).
- **Pas de billetage ni de fermeture de caisse** sur cet écran : ils restent dans Finance (journées des commerciaux,
  arrêté de caisse).

## Lots

| Lot | Contenu | Points de contrôle |
|---|---|---|
| 1 | Serveur : crédits à encaisser d'un commercial donné, paginés et filtrables ; droits | Un commercial ne voit que son portefeuille |
| 2 | Écran web, résultat ligne par ligne, entrée de menu | Montant libre, refus visibles, double envoi sans doublon |
| 3 | `/cash-desk/tfj` redirige vers le nouvel écran ; suppression de l'ancien composant | Aucun lien mort |
| 4 | Vocabulaire « normale / spéciale » retiré des écrans web et mobile | `isDefaultStake` reste en base mobile tant que d'anciens APK synchronisent |
| 5 | Après mise en production : retrait de `default-daily-stake` et `special-daily-stake` (déjà dépréciés) | Plus aucun APK ancien actif |

## Décisions à prendre

1. Qui saisit : le secrétariat et le gestionnaire au nom d'un commercial, ou seulement le commercial ?
   *Proposition : les deux, avec un droit dédié pour saisir au nom d'un autre.*
2. Billetage : le retirer de cet écran ? *Proposition : oui, il appartient à la journée de versement.*
3. Saisie hors ligne sur le web : nécessaire ? *Proposition : non, le mobile la couvre.*

## À vérifier avant le lot 1

- La règle d'affectation appliquée quand un gestionnaire encaisse pour un commercial
  (`assertPromoterMayRecover`, et le contrôle du collecteur dans `CreditRecoveryApplicationService`).
- La source à enregistrer pour ces saisies (`WEB_TFJ_BATCH` et ses effets, ou une nouvelle source).
- Le sort des droits et de l'état de caisse liés à la fermeture faite aujourd'hui par la TFJ.
