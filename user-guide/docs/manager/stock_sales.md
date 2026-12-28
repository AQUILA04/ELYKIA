# Gestion des stocks, réceptions et inventaires (Vision Gestionnaire)

Dans l'application ELYKIA, la marchandise suit un circuit d'approvisionnement et de distribution hautement sécurisé. Chaque mouvement physique est tracé par une étape de validation stricte, interdisant toute entrée ou sortie non autorisée.

L'organisation repose sur **trois niveaux étanches de stock** :
1. **Stock Central Magasin** : Stock physique détenu au dépôt principal, administré par le magasinier et audité par les inventaires.
2. **Stock Commercial** (accessible via le menu latéral **Stock Commercial**) : Stock opérationnel attribué aux commerciaux pour les ventes à crédit.
3. **Stock Tontine** : même menu **Stock Commercial**, sélecteur **Tontine**. Stock réservé aux livraisons de fin d'exercice des membres de la tontine.

---

## 1. Référentiel Articles et Valorisation du Stock

Pour consulter l'ensemble des articles, rendez-vous dans le menu latéral puis cliquez sur **Articles**.

Le catalogue centralise les articles commercialisables, leurs grilles tarifaires et leurs seuils d'alerte logistique.

<!-- CAPTURE À INSÉRER : Liste du catalogue d'articles avec filtres de type, prix d'achat/vente et seuils de réapprovisionnement. -->

### A. Données obligatoires de la fiche article (Bouton « Nouvel Article »)
* **Identification produit** : Nom de l'article, Marque, Modèle et Catégorie / Famille de produits.
* **Grille tarifaire à 3 niveaux** :
  * **Prix d'achat fournisseur** : Coût d'acquisition servant de base au calcul de valorisation du stock et aux marges brutes.
  * **Prix de vente comptant** : Montant appliqué lors des règlements immédiats en espèces, à l'unité.
  * **Prix de vente à crédit** : Montant contractuel pour les paiements échelonnés sur 30 jours (incluant la marge financière).
* **Colis** : si l'article se reçoit en carton ou en sac, indiquez le nombre d'unités du colis. Ce nombre peut être impair. Le demi-gros est la moitié du colis lorsque le nombre est pair. Lorsqu'il est impair, le champ **Unités du demi-gros** apparaît : laissez-le vide s'il n'y a pas de demi-gros, ou indiquez combien d'unités il contient.
* **Prix de vente du colis** : prix de vente du gros, et prix de vente du demi-gros seulement si le demi-gros existe. Vous pouvez aussi ajouter des offres libres, par exemple 3 unités pour 250 : le montant est celui des 3 unités, pas le prix d'une seule.
* **Paramètres de réapprovisionnement** :
  * **Point de commande (Seuil d'alerte)** : Quantité minimale en deçà de laquelle l'article bascule en alerte orange *Rupture imminente*.
  * **Niveau de stock optimal** : Quantité cible recommandée en magasin.

La liste des articles affiche **En stock**, **Réservé** et **Disponible** du magasin de l'agence. Sur la fiche d'un article, le bloc **Réservations** indique le total réservé, puis chaque origine : quantité, type, référence, commercial, client et date. L'origine peut être une vente comptant, une demande de stock commercial, un transfert entre agences ou une commande client. Une référence de vente comptant ouvre cette vente. Une ligne **Réservation antérieure** est une quantité déjà réservée dont l'origine n'a pas pu être retrouvée.

Le bloc **Substituts de même type** permet d’associer des articles de la même catégorie. Si le stock de l’article demandé ne suffit pas, ces substituts sont proposés à la vente, à la commande ou à la livraison. Chaque substitut garde son prix.

---

## 2. Entrées Fournisseurs & Historique des Réceptions

Toute livraison de marchandise par un fournisseur doit faire l'objet d'une saisie d'entrée, soumise à une **validation préalable obligatoire** du gestionnaire avant d'impacter le stock disponible.

Pour accéder à la liste des réceptions, ouvrez le menu latéral **Stock Commercial**, puis cliquez sur **Historique Entrée**.

<!-- CAPTURE À INSÉRER : Page Historique des réceptions avec les filtres de recherche, les statuts et les boutons Valider / Refuser / Abandonner. -->

### A. Circuit d'approbation d'une réception
1. **Saisie de l'entrée** : Le magasinier saisit les articles et quantités reçus via le bouton **« Entrées stock »** de la page **Inventaires**.
2. **Étape « En attente »** : Une référence de réception unique est générée. Les articles ne sont **pas encore intégrés** au stock vendable.
3. **Contrôle et Validation par le gestionnaire** :
   * Rendez-vous dans **Stock Commercial > Historique Entrée**.
   * Cliquez sur **« Voir »** pour contrôler la concordance entre le bon de livraison fournisseur physique et les quantités saisies à l'écran, ou directement sur **« Valider »**.
   * Une fenêtre de confirmation liste les articles. Les prix d'achat (unitaire, ou prix du colis / demi-colis) sont préremplis avec le catalogue : vous pouvez les modifier ou les laisser tels quels. Le demi-gros n'est proposé que s'il est défini sur la fiche. Les prix de vente du lot (unité, gros, demi-gros) sont aussi préremplis et modifiables pour cette entrée.
   * Cliquez sur **« Confirmer la validation »** : le stock magasin est **instantanément augmenté** avec les prix confirmés. En cas d'erreur, le message s'affiche dans la fenêtre : corrigez puis renvoyez.
   * **Refuser** : Rejette la réception en cas de non-conformité majeure (marchandise abîmée, erreur de produit). Le statut passe à **Refusé**.
   * **Abandonner** : Permet au créateur de la réception en attente de supprimer sa saisie avant validation si une erreur a été commise.
   * **Annuler** : Réservé aux gestionnaires habilités pour annuler une réception déjà validée suite à une régularisation comptable, décrémentant le stock du magasin.

| Statut Réception | Badge Couleur | Impact sur le Stock Magasin | Actions Disponibles |
|---|---|---|---|
| **En attente** | Jaune | **Aucun impact** (en cours de contrôle) | Valider, Refuser, Abandonner |
| **Validée** | Vert | **Stock magasin augmenté** | Voir, Annuler (selon vos droits) |
| **Refusée** | Rouge | Aucun impact (réception rejetée) | Voir |
| **Annulée** | Gris | Le stock préalablement ajouté est **retiré** | Voir |

### B. Consulter le détail et télécharger les documents
1. **Ouvrir le détail** : cliquez sur **« Voir »**. Vous retrouvez la référence, la date, le reçu par, le montant total, puis la liste des articles avec quantité, prix d'achat et prix total de chaque ligne.
2. **Télécharger la fiche d'une entrée** : depuis le détail, cliquez sur **« Télécharger PDF »**. Le document reprend les articles, les quantités et le montant total de l'entrée.
3. **Télécharger le récapitulatif d'une journée** :
   * Sur **Historique Entrée**, choisissez une **date** dans le filtre.
   * Cliquez sur **« PDF du jour »**.
   * Le fichier regroupe toutes les entrées de ce jour, avec les quantités cumulées par article et le montant total de la journée.

---

## 3. Demandes de Sortie de Stock Commercial

Pour suivre les mouvements de réapprovisionnement des commerciaux, rendez-vous dans le menu latéral **Stock Commercial**, puis cliquez sur **Demandes de sortie**.

Le réapprovisionnement suit ces étapes : **À valider**, **À préparer**, **Prêtes à remettre**, puis **Remises**.

<!-- CAPTURE À INSÉRER : Liste des demandes de sortie de stock commercial avec statuts Créée, Validée, Livrée et boutons d'action. -->

### A. Les étapes de traitement pas à pas
1. **Étape 1 : Création (Statut « Créée »)** :
   * Le commercial (ou le gestionnaire) soumet une demande via le bouton **« Nouvelle demande »** en sélectionnant le commercial destinataire, les articles et les quantités voulues.
   * La demande est en attente d'approbation hiérarchique. Le créateur ou le gestionnaire peut encore la **Modifier** ou l'**Annuler**.
2. **Étape 2 : Validation gestionnaire (Statut « Validée »)** :
   * Le gestionnaire contrôle la disponibilité physique en magasin et les encours du commercial, puis clique sur le bouton vert **« Valider »**.
   * La demande passe à l'état **Validée**. La marchandise est alors réservée au magasin.
   * Tant que la demande n'est pas livrée, **Annuler** reste disponible dans la liste et en bas de la fenêtre **Voir**. Après confirmation, la demande passe au statut **Annulée**. Le stock du magasin ne change pas.
   * Si la demande est liée à des **commandes** (mention « Commandes liées » dans la liste), les commandes encore en attente passent automatiquement à **Validée**. Elles restent **Validée** si la demande de sortie est ensuite annulée.
3. **Étape 3 : Préparation puis remise** :
   * Sur **Demandes de sortie**, l'onglet **À préparer** propose **Préparer**. Le prélèvement est saisi ligne par ligne, puis **Marquer préparée**.
   * L'onglet **Prêtes à remettre** propose **Remettre**. Il faut indiquer **Reçu par**.
   * À la remise, seule la quantité préparée sort du stock magasin et le stock du commercial est crédité. La demande passe à **Remises**.

Une vente payée au comptoir se remet depuis **Remises magasin**, avec le bouton **Remettre**. La vente est alors soldée.

### B. Détail d'une demande
1. Cliquez sur **« Voir »**.
2. La référence de la demande s'affiche en haut de la fenêtre.
3. Contrôlez le commercial, les dates, le statut et la liste des articles.
4. Pour une demande au statut **Créée**, **« Valider »** et **« Refuser »** sont en bas de la fenêtre. Pour une demande au statut **Validée**, **« Annuler »** est en bas de la fenêtre. La confirmation est la même que depuis la liste.
5. Cliquez sur **« Télécharger »** pour enregistrer la fiche de sortie de cette demande.

### C. Téléchargements et exports PDF
* **Fiche de sortie unitaire** : Téléchargement du bon de sortie physique signé pour une demande précise.
* **Télécharger sélection (N)** : Cochez plusieurs demandes dans la liste pour générer en un clic un PDF d'approvisionnement consolidé.
* **Fiche sortie PDF globale** : Export synthétique sur la période active (*Aujourd'hui, Cette semaine, Ce mois, Mois précédents*).

---

## 4. Stock Tontine (sélecteur Tontine)

Dans **Stock Commercial**, les écrans **Demandes de sortie**, **Stock** et **Retours** proposent le sélecteur **Crédit** / **Tontine** sous le titre.

1. Ouvrez l'écran voulu.
2. Cliquez sur **Tontine**.
3. La liste, les filtres et les actions se rechargent pour les mouvements tontine.

* Ce stock prépare les paniers de fin d'exercice des membres ayant cotisé.
* Le cycle d'approbation (**Créée → Validée → Livrée**) et le retour (**En attente → Réceptionné**) suivent les mêmes boutons que le stock crédit.
* Sur **Demandes de sortie**, **« Voir »** ouvre le détail : la référence est en haut. Pour une demande **Créée**, **« Valider »** et **« Refuser »** sont en bas de la fenêtre. Pour une demande validée encore à préparer, **« Annuler »** est en bas de la fenêtre. **« Télécharger »** enregistre la fiche de cette demande. La préparation et la remise suivent **Préparer**, **Marquer préparée**, puis **Remettre** avec **Reçu par**.
* Une demande créée depuis **Tontines > Livraison** affiche **Commandes liées**. Le détail de la demande liste chaque commande : référence, membre, statut, date prévue et montant. À la validation, ces commandes encore en attente passent à **Validée**. Le magasinier livre le commercial en une seule opération, pour toutes les commandes regroupées. La fiche PDF d'une demande sélectionnée reprend ces commandes liées.
* **Stock**, onglet **Tontine** : le stock de l'année pour toute l'équipe. Le flux **Pris = Livré + Retourné + Restant** est donné en quantités et en valeur. Le tableau a une ligne par commercial, triée par valeur restante. Dépliez une ligne pour voir ses articles, avec **Mouvements** et **Livraisons**. **PDF** télécharge le rapport tontine du commercial. Le sélecteur **Année** affiche les années précédentes. Ce stock n'a ni dette ni recouvrement.
* **Retours** permet de **Réceptionner** un retour au statut **En attente**.

---

## 5. Inventaires physiques et réconciliation des écarts

Accessible via le menu latéral **Inventaires**, ce module permet de confronter le stock théorique calculé par l'informatique au stock physique réel compté sur les étagères du magasin dépôt.

<!-- CAPTURE À INSÉRER : Panneau d'actions inventaire avec boutons Créer un inventaire, Saisir quantités physiques, Réconcilier les écarts et Clôturer. -->

### A. Indicateurs de valorisation du stock magasin
Pour les gestionnaires, le bandeau supérieur présente 5 métriques financières stratégiques :
1. **Valeur d'achat FIFO / Total achat** : Valeur monétaire du stock au coût d'acquisition fournisseur.
2. **Prix total vente crédit** : Valeur projetée de réalisation du stock si l'ensemble des articles est distribué à crédit.
3. **Marge estimée (crédit)** : Marge brute prévisionnelle dégagée sur le stock (Vente crédit $-$ Coût d'achat).
4. **Prix total vente comptant** : Valeur du stock au prix de vente comptant.
5. **Marge estimée (comptant)** : Marge brute projetée au comptant.

### B. Déroulement méthodique d'une session d'inventaire
Une session d'inventaire se déroule en 4 étapes séquentielles :

```mermaid
graph LR
    A["1. Créer l'inventaire<br/>(En cours)"] --> B["2. Télécharger PDF<br/>& Compter en rayon"]
    B --> C["3. Saisir quantités<br/>physiques constatées"]
    C --> D["4. Réconcilier les écarts<br/>& Clôturer"]
```

1. **Création de session** : Cliquez sur le bouton vert **« Créer un inventaire »**. La session est créée au statut **Brouillon** et affiche la date, le statut et l'auteur. Elle passe à **En cours** dès que des quantités physiques sont enregistrées.
2. **Impression de la feuille de comptage** : Cliquez sur **« Télécharger PDF »** pour éditer le document de comptage vierge destiné aux équipes de magasin.
3. **Saisie des quantités réelles** : Cliquez sur **« Saisir quantités physiques »**. Dans la fenêtre qui s'ouvre, saisissez les quantités effectivement dénombrées pour chaque référence d'article.
4. **Réconciliation des écarts** :
   * Cliquez sur **« Réconcilier les écarts »** pour afficher la balance comparative : `Quantité Théorique Système` vs `Quantité Physique Constatée` = `Écart (Surplus ou Manquant)`.
   * Enregistrez les motifs d'écart (casse, avarie, vol, erreur de saisie).
5. **Clôture définitive** : Cliquez sur **« Clôturer l'inventaire »**. Les stocks théoriques sont automatiquement réalignés sur le comptage physique approuvé et la session est archivée dans l'**Historique des inventaires** (accessible via l'onglet ou le bouton Historique).

### C. Annuler un brouillon

1. Tant que le statut affiché est **Brouillon**, cliquez sur **« Annuler l'inventaire »**.
2. Confirmez. Le stock du magasin n'est pas modifié.
3. Le bouton **« Créer un inventaire »** redevient disponible.
4. Dans **Historique inventaires**, le filtre **Annulé** retrouve cette session.

### D. Stock magasin pendant l'inventaire

Tant que l'inventaire est **Brouillon** ou **En cours**, les entrées de stock, la remise à zéro, la livraison d'une sortie et le retour de marchandise vers le magasin sont refusés. Le message affiché est : « Un inventaire est en cours. Veuillez attendre la fin de l'inventaire avant de continuer cette opération. »

Les ventes et les crédits pris sur le stock du commercial restent possibles. Une demande de sortie peut être créée ; sa livraison attend la fin ou la suspension de l'inventaire.

### E. Suspendre et reprendre

1. Sur un inventaire **Brouillon** ou **En cours**, cliquez sur **« Suspendre l'inventaire »** et confirmez. Le statut devient **Suspendu**. Les entrées et sorties de magasin redeviennent possibles. Un autre inventaire ne peut pas être créé tant que celui-ci est suspendu.
2. Pour continuer le comptage, cliquez sur **« Reprendre l'inventaire »**.
3. Confirmez : « La reprise recalcule les quantités théoriques à partir du stock actuel. Les quantités physiques déjà saisies seront effacées. »
4. Le statut repasse à **En cours**. Saisissez à nouveau les quantités physiques.

---

## 6. Historique des annulations de ventes (Menu Ventes > Annulation Ventes)

Cet écran présente les annulations de ventes déjà effectuées et leurs pièces d'audit.

1. Dans le menu latéral, cliquez sur **Ventes**, puis sur **Annulation Ventes**. L'écran **Rapports & Archives d'Annulations de Ventes** s'ouvre.
2. Au besoin, filtrez avec **Recherche**, **Commercial** et la **Période ciblée** (date début / date fin), puis **Appliquer**. **Réinitialiser** efface les filtres.
3. Chaque ligne indique l'opération et sa date, le commercial, la période ciblée, le statut, le nombre de ventes annulées, le montant reversé, les ventes rejetées et la personne qui a lancé l'opération.
4. Cliquez sur **Actualiser** pour recharger la liste.
5. Cliquez sur **Voir** pour ouvrir le détail : motif déclaré, ventes annulées, ventes rejetées et **Pièces justificatives et rapports d'audit**.
6. Cliquez sur **Télécharger** pour récupérer le bordereau d'annulation d'une vente ou le rapport de synthèse de l'opération.

<!-- CAPTURE À INSÉRER : historique des annulations de ventes et fenêtre de détail avec les pièces d'audit -->


---

## 7. Stock commercial continu, couches FIFO et réalignement de prix

Le stock confié à chaque commercial est suivi en continu par activité (**Crédit** et **Tontine**), avec report naturel d'un mois sur l'autre :

1. Dans **Stock Commercial > Stock**, ouvrez la fiche d'un commercial puis cliquez sur un article pour ouvrir le panneau de détail.
2. L'onglet **Couches FIFO** affiche le stock continu en main et chaque couche ouverte avec son **Coût d'achat FIFO** (qui ne change jamais) et son **Prix de vente actif**.
3. **Réaligner le prix de vente** : saisissez le nouveau prix et cliquez sur **« Appliquer »**. Le prix de vente des unités déjà sorties s'aligne sur le nouveau tarif sans retour magasin et sans modifier le coût d'achat.
4. **Transférer vers le stock Tontine** : saisissez la quantité et cliquez sur **« Transférer »** pour déplacer des unités du stock Crédit du commercial vers sa poche Tontine, sans mouvement au magasin.
5. Dans **Administration > Paramètres**, le paramètre **`CREDIT_SALE_PRICE_SOURCE`** permet de choisir entre **Prix figé sur la couche FIFO (réalignable)** et **Prix catalogue courant au moment de la vente**.
