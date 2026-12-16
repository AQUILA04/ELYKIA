# Pilotage des livraisons de fin d'année (Menu Tontines > Pilotage livraisons)

Une fois la session de tontine clôturée, cette page suit le déroulement des livraisons : combien de commandes sont en demande de sortie, quelle valeur de marchandises est sortie du magasin, quel montant est déjà livré sur le total de la session, qui est livré et qui reste.

La page est ouverte au **gestionnaire**, à la **secrétaire**, au **commercial** (ses propres livraisons), à l'**administrateur** et au **super administrateur**. Le menu **Pilotage livraisons** suit cette habilitation.

## 1. Les cinq étapes d'un membre

Chaque membre est compté **une seule fois**, à l'étape la plus avancée qu'il a atteinte.

| Étape | Ce que cela veut dire |
|-------|-----------------------|
| **Pas de commande** | Le membre n'a pas encore commandé. Son solde disponible reste à utiliser. |
| **Commandé, sans demande** | La commande existe, mais le stock n'a pas encore été demandé au magasin. |
| **Stock demandé** | La commande est reprise dans une demande de sortie, créée ou validée, que le magasinier n'a pas encore servie. |
| **Chez le commercial** | Le magasinier a sorti la marchandise : elle est chez le commercial, pas encore remise au membre. |
| **Livré** | La commande est remise au membre. |

Une **livraison directe** est une remise faite sans demande de sortie, avec le stock que le commercial avait déjà demandé pour servir ses clients. Elle est comptée **à part** : elle n'entre ni dans les commandes, ni dans les demandes de sortie.

## 2. Les indicateurs

- **Commandes en demande de sortie** : combien de commandes sont déjà reprises dans une demande, sur le total des commandes.
- **Marchandises sorties du magasin** : valeur des commandes dont la demande est servie, avec le nombre de demandes servies et ce qui est encore chez les commerciaux.
- **Montant livré / total de la session** : le total de la session est la somme des soldes disponibles des membres, après la part société.
- **Part société acquise** : part société des membres déjà livrés, sur la part société de toute la session.
- **Membres livrés** : dont les livraisons directes.

## 3. Vues

Le bouton **Vue** change l'affichage.

- **Tableau de bord** : répartition par étape, points **À traiter aujourd'hui**, avancement par commercial, liste **Qui reste à livrer**, marchandises sorties et remises par article, demandes de sortie et rythme des remises (avec une date de fin estimée du lundi au samedi).
- **Kanban** : une colonne par étape, une carte par membre. Les cartes indiquent la demande de sortie, le nombre de jours depuis la sortie du magasin (en rouge au-delà de 7 jours), la date de livraison prévue, la livraison directe et la part société des membres livrés.
- **Préparer une date** : le manque à demander pour un jour de livraison.
- **Manques magasin** : ce que le magasin doit encore sortir pour ce jour, et une alerte sur ce qui pourrait arriver.

## 3 bis. Préparer une date

1. Choisissez **Préparer une date**.
2. Indiquez le jour de livraison, ou cochez **Non planifié** pour les commandes sans date.
3. Choisissez un commercial, ou tous les commerciaux. Sur un compte commercial, le tableau reste le sien.
4. Cochez **En attente**, **Validé**, ou les deux. Les deux sont cochés au départ.
5. Le tableau indique, par article : **Besoin**, **Disponible** (déjà chez le commercial), **Promis avant** (commandes des jours d'avant, pas encore remises), **En attente**, **Validées**, **Total manque** et **À demander**. Une demande ouverte depuis au moins sept jours est mise en évidence dans le récapitulatif.

Le total manque est ce que le commercial n'a pas encore dans son stock. Les demandes en attente ou validées ne sont pas retirées de ce total. La quantité à demander est le reste : total manque moins en attente moins validées. Une demande déjà sortie du magasin n'est pas recomptée : la marchandise est déjà dans le disponible.

Le jour **Non planifié** passe après les jours datés : le stock encore libre sert d'abord les dates prévues.

6. **PDF** et **Excel** téléchargent le tableau.
7. **Créer la demande de sortie du manque** ouvre un récapitulatif : par article, total manque, en attente, validées et quantité qui sera demandée, puis la liste des demandes en attente ou validées (référence, statut, date, ancienneté). Un article à zéro au magasin porte la mention **Rupture magasin**. Confirmez. Le bouton reste inactif pendant la création. Elle suit ensuite la validation, puis la sortie magasin.
8. **Membres concernés** liste chaque commande dont au moins un article manque au magasin : référence, membre, commercial, date prévue, statut et nombre d'articles manquants. Ouvrez la référence pour voir les articles (quantité commandée, quantité manquante) et cliquez sur **Modifier la commande**. **PDF des membres** et **Excel des membres** téléchargent toute la liste, pas seulement la page affichée.

La demande est créée pour le commercial affiché. Elle ne contient que le manque.

## 3 ter. Manques magasin

1. Choisissez **Manques magasin**, ou le menu **Manques magasin tontine**.
2. Choisissez le jour, ou **Non planifié**.
3. Le premier tableau, **À sortir**, reprend les quantités des demandes créées ou validées liées aux commandes de ce jour, le stock du magasin, et le manque.
4. Le second tableau, **Alerte préventive**, reprend le manque des commandes de ce jour qui n'ont pas encore de demande, lorsque cette quantité manque aussi au magasin.
5. **PDF** et **Excel** téléchargent les deux tableaux.
6. **Membres concernés** reprend les mêmes commandes en manque magasin, avec le détail des articles et **Modifier la commande**.

## 4. Filtres et chargement

La barre de filtres du tableau de bord et du Kanban reste disponible :

- **Recherche** : nom, téléphone, code client ou référence de demande de sortie.
- **Commercial** : un seul commercial, ou tous. Dans le tableau par commercial, cliquer une ligne règle ce filtre.
- **Localité**.
- **Livraison prévue** : un jour ou une période (champs « du » et « au », bornes comprises). Les boutons **Aujourd'hui**, **Demain** et **Cette semaine** remplissent les dates d'un clic. Seuls les membres dont la commande a une date de livraison prévue dans la période restent dans les listes, classés par date. Les chiffres du tableau de bord ne changent pas. Le PDF d'une liste respecte la période choisie.

Les listes ne se chargent pas en entier : 20 membres s'affichent, la suite arrive en faisant défiler la liste (ou avec **Charger la suite**). Les chiffres, eux, portent toujours sur tous les membres.

## 5. Télécharger en PDF

Le bouton **Télécharger en PDF** donne accès à chaque catégorie d'information :

- **Chiffres** : synthèse des livraisons, avancement par commercial, demandes de sortie, marchandises sorties et remises.
- **Listes de membres** : membres restant à livrer, sans commande, commandes sans demande de sortie, stock demandé, marchandise chez le commercial, membres livrés, livraisons directes.

Les boutons **PDF** des cartes téléchargent la catégorie affichée (la liste en cours, une colonne du Kanban). Les filtres commercial, localité et recherche s'appliquent au document.
