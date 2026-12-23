# Stock magasin multi-agences et inventaires

Le module **Stock & Logistique** repose sur une source de vérité unique par agence (`WarehouseStockPosition`), un moteur de mouvement unique et un grand livre immuable (`Journal des mouvements`).

## Fonctionnalités du module

- **Tableau de bord (`/stock/tableau-de-bord`)** : ce qui doit sortir, entrer ou être contrôlé aujourd'hui (demandes à servir, retours à contrôler, réceptions attendues, inventaires en cours), points d'attention du plus urgent au moins urgent, entrées et sorties sur six mois, répartition du stock et comparaison des agences. La période (aujourd'hui, semaine, mois, 12 mois) et l'agence se choisissent en haut de l'écran.
- **Stock magasin (`/stock/magasin`)** : consultation paginée par agence des quantités en stock, réservées, disponibles, en transit et en quarantaine, avec filtrage par état (rupture, à commander, réservé, surstock, gelé), par rayon et export CSV.
- **Fiche stock article (`/stock/magasin/:articleId`)** : répartition par agence, lots FIFO ouverts avec contrôle de cohérence (`lots = en stock`), et historique des mouvements de l'article.
- **Journal des mouvements (`/stock/journal`)** : grand livre unique filtrable par date, référence ou motif, avec totaux d'entrées et de sorties et export CSV.
- **Réapprovisionnement (`/stock/reappro`)** : suggestions calculées sur les seuils par agence, le stock en transit et les reliquats commerciaux (avec alerte de surstock dans une autre agence), et gestion des bons de commande fournisseur (`Brouillon → Soumis → Approuvé → Envoyé → Reçu → Soldé`).
- **Réceptions fournisseur (`/stock/receptions`)** : réception depuis un bon de commande ou libre, avec n° de bon de livraison et de facture, quantités reçues et refusées (motif obligatoire), contrôle du prix d'achat et validation par un responsable.
- **Préparation et remise (`/stock/demandes`)** : une seule liste des demandes de sortie (crédit et tontine) par étape, avec la couverture du stock, la validation en lot, le bon de préparation et la remise au commercial.
- **Retours des commerciaux (`/stock/retours`)** : contrôle ligne par ligne au magasin (bon, abîmé, périmé, manquant) avant la validation.
- **Campagnes d'inventaire (`/stock/inventaires`)** : inventaires complets, tournants ou ciblés par agence, comptage à l'aveugle (quantité système masquée pendant le comptage), gel ciblé des seuls articles comptés, second comptage automatique hors tolérance, décision motivée sur chaque écart, et génération automatique de l'ajustement à l'approbation.
- **Ajustements motivés (`/stock/ajustements`)** : saisie d'ajustements hors inventaire (casse, péremption, vol, perte, échantillon, don, correction) avec séparation stricte des rôles (l'auteur ne peut pas approuver).
- **Clôtures mensuelles (`/stock/clotures`)** : liste de contrôle mensuelle, instantané figé de la valorisation FIFO par agence et blocage automatique des mouvements sur une période clôturée (réouverture réservée à l'administrateur avec motif obligatoire).
- **Paramètres du stock (`/stock/parametres`)** : tolérances d'inventaire, plafonds d'approbation, référentiel des motifs d'ajustement et référentiel fournisseurs.

## Revue des écarts d'inventaire

Quand le comptage est terminé, la campagne passe en **revue**. Le tableau **Écarts à décider** liste les lignes dont l'écart dépasse la tolérance réglée dans les paramètres (en quantité, en pourcentage ou en valeur).

Pour chaque écart, saisissez un **motif** (obligatoire), puis choisissez :

- **Accepter** : l'écart sera passé en stock à l'approbation.
- **Recompter** : la ligne repasse en saisie ; un second comptage est attendu dans la colonne **2e comptage**.
- **Imputer** : l'écart est mis à la charge d'un magasinier, dont vous indiquez l'identifiant.

La campagne ne peut être ni soumise ni approuvée tant qu'une ligne reste à recompter ou qu'un écart hors tolérance n'a pas de décision.

Pendant le comptage, seuls les articles comptés sont gelés dans l'agence : leurs sorties sont bloquées, mais les réceptions fournisseur restent possibles.

## Recevoir une livraison fournisseur

1. Dans **Réapprovisionnement**, sur un bon de commande envoyé, cliquez **Réceptionner** : la réception reprend les lignes restant à recevoir. Une réception peut aussi être créée sans bon de commande.
2. Saisissez le n° du bon de livraison, puis pour chaque ligne la quantité **reçue** et la quantité **refusée** (avec son motif : abîmé, non conforme, en trop…).
3. Si le prix d'achat s'écarte du prix du bon de commande au-delà de la tolérance réglée dans les paramètres (20 % par défaut), un commentaire est demandé.
4. **Soumettez** la réception. Un responsable la **valide** (jamais la sienne) : seule la quantité acceptée entre en stock, et le bon de commande passe à « Partiellement reçu » ou « Reçu ».

Les prix d'achat ne s'affichent qu'aux personnes autorisées à les voir.

## Préparer et remettre une demande de sortie

L'écran **Préparation et remise** suit chaque demande en quatre étapes :

1. **À valider** : cochez plusieurs demandes et cliquez **Valider la sélection**. La validation réserve le stock disponible ; ce qui manque devient un **reliquat**.
2. **À préparer** : ouvrez la demande, imprimez le **bon de préparation** (trié par rayon, lots FIFO proposés, sans prix) et saisissez le **prélevé** de chaque ligne. Si vous prélevez moins que réservé, choisissez la décision : reliquat pour le commercial, ou écart de stock (un comptage ciblé est alors lancé). Cliquez **Marquer préparée**. Rien ne sort encore du stock.
3. **Prêtes à remettre** : indiquez **qui reçoit** la marchandise et cliquez **Remettre**. Seule la quantité préparée sort du stock.
4. **Remises** : la demande est close.

Un reliquat peut être rendu **prioritaire** (motif obligatoire) : il sera servi en premier à la prochaine réception. Les demandes validées depuis l'application mobile ou l'ancienne liste restent remises comme avant, sans étape de préparation.

## Contrôler un retour de commercial

Un retour déclaré (sur le mobile ou à l'écran) arrive dans l'onglet **À contrôler** de l'écran **Retours**.

1. Ouvrez le retour et, pour chaque article, répartissez la quantité déclarée entre **bon**, **abîmé**, **périmé** et **manquant**. La somme doit égaler le déclaré.
2. Cliquez **Terminer le contrôle** : le retour passe **À valider**. Rien ne bouge encore dans le stock.
3. Cliquez **Valider le retour**. À la validation :
   - le stock confié au commercial diminue de toute la quantité déclarée ;
   - le **bon** revient au stock disponible du magasin ;
   - l'**abîmé** et le **périmé** passent en **quarantaine** (hors stock disponible) et une mise au rebut est soumise au chef magasinier dans **Ajustements**. Approuvée, la marchandise sort de la quarantaine ; refusée, elle redevient disponible ;
   - le **manquant** n'entre pas au magasin : un ajustement « Perte » imputé au commercial est soumis à approbation.

Un retour non validé peut être **refusé** avec un motif. Le bas de l'écran montre la qualité des retours du commercial sur 90 jours (part revenue en bon état, abîmé ou périmé, manquants).

## Écart à la réception d'un transfert

Dans **Transferts inter-agences**, l'onglet **Entrants** liste les transferts à recevoir dans votre agence. À la réception, saisissez la quantité **comptée** de chaque ligne ; un écart demande un motif.

Si l'agence reçoit moins que ce qui a été expédié, la quantité manquante est mise **en litige** : elle reste réservée et un ajustement « Écart de transfert » est soumis à approbation. Approuvé, l'écart sort du stock ; refusé, la quantité redevient disponible.

## Imprimer et exporter les documents

Chaque document du stock se télécharge depuis son écran, au format PDF aux couleurs de l'entreprise. Les longues listes se téléchargent aussi au format Excel.

| Document | Où le trouver | Formats |
|---|---|---|
| Bon de commande fournisseur | Réapprovisionnement, onglet Commandes, bouton **PDF** | PDF |
| Bon de transfert | Transferts inter-agences, bouton **Bon PDF** | PDF |
| Bon de réception | Réceptions, bouton **PDF** (liste) ou **Bon PDF** (détail) | PDF |
| Bon de préparation | Préparation d'une demande, bouton **Bon de préparation** | PDF |
| Bon d'ajustement | Ajustements, bouton **PDF** | PDF |
| Feuille de comptage | Inventaires, bouton **Feuille PDF** | PDF |
| Rapport d'inventaire | Inventaires, à partir de la revue des écarts | PDF, Excel |
| Rapport de clôture | Clôtures, période close | PDF, Excel |
| État du stock | Stock magasin, **Exporter Excel** (avec les filtres affichés) | Excel |
| Journal du stock | Journal, **Exporter Excel** (avec la recherche et la période affichées) | Excel |

À savoir :

- La **feuille de comptage** sert au comptage sur papier : elle liste les articles par rayon avec des cases vides pour le premier et le second comptage. Elle n'imprime jamais la quantité attendue.
- Le **bon de transfert** accompagne la marchandise : il ne montre aucun prix. Après la réception, il indique les quantités reçues et les écarts mis en litige.
- Le **rapport de clôture** reprend la valorisation figée à la clôture : il est identique à chaque téléchargement.
- Chaque document demande la même permission que l'écran qui le montre.

## Qui peut faire quoi

| Action | Permission |
|---|---|
| Créer et envoyer un bon de commande | Bons de commande fournisseur |
| Valider une réception saisie par un magasinier (jamais la sienne) | Validation des réceptions |
| Préparer et remettre une demande, contrôler et valider un retour | Gestion du stock ou Magasinier |
| Rendre un reliquat prioritaire | Chef magasinier |
| Créer un ajustement motivé | Ajustements de stock |
| Approuver ou refuser un ajustement (jamais le sien) | Approbation des ajustements |
| Planifier, lancer ou annuler un inventaire | Planification des inventaires |
| Saisir les comptages | Comptage d'inventaire |
| Décider des écarts et approuver un inventaire | Approbation des inventaires |
| Clôturer une période | Clôture du stock |
| Rouvrir une période close | Réouverture du stock (administrateur) |
| Régler seuils, tolérances, motifs et fournisseurs | Paramètres du stock |

Les listes du module gardent leur page, leur taille et leurs filtres dans l'adresse : un rechargement ou un lien partagé rouvre la même vue.


---

## Substituts d'articles en rupture

Un article du catalogue peut référencer un ou plusieurs **substituts de même type** (`Articles.type`).

- **Configuration** : depuis la fiche article (profils disposant de la modification d'article : secrétariat, gestionnaire, administrateur), associez des substituts choisis parmi les articles du même type.
- **Proposition automatique** : en vente, commande ou livraison tontine, lorsque le stock disponible de l'agence (ou du commercial selon le canal) est insuffisant pour la quantité demandée, les substituts de même type disposant encore de stock sont proposés à l'opérateur.
- **Prix et traçabilité** : aucun remplacement n'est silencieux. Chaque substitut conserve son propre prix de vente, le stock débité est celui du substitut choisi, et la ligne conserve la référence de l'article d'origine.
