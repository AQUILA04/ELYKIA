# Guide Utilisateur - Profil Storekeeper

_Ce document est une compilation de la documentation pour impression._

\newpage

# Guide Magasinier

Le magasinier sécurise la circulation physique de la marchandise : catalogue, réceptions, inventaires, sorties, retours et stock tontine. Il ne valide pas automatiquement chaque étape ; les boutons disponibles dans les listes indiquent les actions autorisées à son profil.

<!-- CAPTURE À INSÉRER : Menu d’un magasinier avec Articles, Stock Commercial, Inventaires et Historique Entrée. -->

## Vos priorités

| Priorité | Objectif |
|---|---|
| Préparer les articles | Vérifier la référence, le type, le stock et les informations de la fiche article. |
| Réceptionner correctement | Créer une entrée puis attendre sa validation lorsqu’elle est requise. |
| Servir les demandes validées | Livrer les demandes au statut Validée, en Crédit ou en Tontine. |
| Traiter les retours | Réceptionner les retours autorisés et conserver leur traçabilité. |
| Contrôler le physique | Participer à l’inventaire, à la saisie et au traitement des écarts selon vos droits. |
| Suivre vos dettes | Consulter les montants d’inventaire enregistrés à votre nom. |

Consultez les pages dédiées pour [les articles](articles.md), [les inventaires et entrées](inventory.md), [les dettes](debts.md) et [le stock](stock_commercial.md).


\newpage



---

# Gestion des articles et seuils de stock (Guide Magasinier)

Le catalogue **Articles** est la base de données centrale de référence pour toutes les opérations de stockage, de réapprovisionnement, de distribution et de tontine. Le magasinier s'y réfère quotidiennement pour contrôler les références, surveiller les seuils d'alerte et préparer les commandes.

---

## 1. Consulter et rechercher dans le catalogue (Menu Articles > Liste)

Accessible depuis le menu latéral gauche **Articles** (si vous ne voyez pas ce menu, vous ne disposez pas des habilitations requises), la liste présente l'ensemble des articles enregistrés.

<!-- CAPTURE À INSÉRER : Catalogue des articles avec recherche dynamique, filtre par type, quantités en stock et boutons de consultation. -->

### A. Outils de recherche et filtres
* **Recherche instantanée** : Recherchez par nom d'article, marque ou modèle.
* **Filtre par Type** : Isolez une catégorie d'articles spécifique (ex: Électroménager, Textile, Téléphonie, etc.).
* **Fiche détaillée de l'article** :
  * Cliquez sur **« Voir »** pour afficher la fiche complète.
  * Le bloc **Réservations** montre le total réservé et, ligne par ligne, la quantité, l'origine, le commercial, le client et la date. Une référence de vente comptant ouvre cette vente. **Réservation antérieure** signifie que la quantité était déjà réservée sans origine enregistrée.
  * Consultez l'historique chronologique de tous les mouvements de stock ayant affecté cet article (réceptions fournisseurs, sorties vers commerciaux, retours au magasin).
* **Photo** : la liste affiche une miniature à côté du nom lorsqu'une photo est disponible.

## Photo de l'article

1. Ouvrez **Articles**, puis **Ajouter**, ou le crayon de modification d'un article existant.
2. Dans **Photo**, cliquez sur **Choisir une photo** et sélectionnez l'image du produit (5 Mo maximum).
3. L'aperçu s'affiche. **Retirer** enlève la photo de cet article.
4. Enregistrez. La photo est réduite automatiquement.

Si l'article n'a pas encore sa photo, l'aperçu reprend celle de son type lorsqu'elle existe. Le catalogue de l'espace client affiche la même image.

## Colis et demi-gros

1. Sur la fiche, choisissez **Carton** ou **Sac**, puis le nombre d'unités du colis. Ce nombre peut être impair.
2. S'il est impair, le champ **Unités du demi-gros** apparaît. Laissez-le vide s'il n'y a pas de demi-gros. Sinon, indiquez combien d'unités il contient.
3. Le prix d'achat du demi-gros et son prix de vente ne s'affichent que si le demi-gros est défini.
4. Vous pouvez ajouter des offres de vente, par exemple 3 unités pour 250. Le montant est celui des 3 unités.
5. À l'entrée de stock, le demi-gros n'est proposé que s'il est défini. Le gros reste possible même si le colis est impair. Les prix de vente du lot sont préremplis et modifiables pour cette entrée.

---

## 2. Seuils logistiques et alertes de stock

Pour éviter toute rupture de distribution sur le terrain, chaque article dispose de paramètres de réapprovisionnement surveillés par le système :

| Paramètre Logistique | Rôle dans l'Application | Comportement en cas de franchissement |
|---|---|---|
| **Point de commande** | Seuil critique de sécurité physique (quantité minimale à conserver en réserve). | Dès que le stock réel devient inférieur ou égal à cette valeur, l'article bascule dans la table **« Rupture imminente »** sur le Dashboard d'accueil avec une pastille orange. |
| **Niveau de stock optimal** | Quantité cible recommandée à détenir en réserve pour couvrir l'activité habituelle. | Sert de référence pour calculer le volume des commandes à passer auprès des fournisseurs. |
| **Stock physique (0)** | Quantité nulle en magasin. | L'article bascule dans la table **« Rupture de stock »** avec une pastille rouge d'alerte prioritaire. |

Sur l'accueil, dans **Alertes stock magasin**, chaque ligne affiche le nom commercial suivi du nom de l'article.

1. Ouvrez **Accueil**.
2. À droite du titre **Rupture de stock**, cliquez sur l'icône de téléchargement : le fichier reprend le nom commercial, le nom, le type et la quantité de tous les articles indisponibles, y compris ceux des autres pages.
3. À droite du titre **Rupture imminente**, cliquez sur l'icône de téléchargement : le fichier reprend les mêmes informations pour tous les articles sous le seuil d'alerte.

---

## 3. Règle de suppression et archivage

* **Intégrité référentielle** : Il est formellement interdit de supprimer un article qui a déjà fait l'objet d'un mouvement de stock, d'une vente ou d'une distribution.
* En cas d'arrêt de commercialisation d'une référence, modifiez son statut pour le passer à **Inactif** afin qu'il n'apparaisse plus dans les nouveaux formulaires de vente ou de demande de stock, tout en préservant l'historique comptable des opérations passées.



\newpage



---

# Inventaires et entrées de stock (Guide Magasinier)

Le magasinier est le garant de la sécurité physique des marchandises stockées dans le dépôt principal. Il supervise les entrées de nouveaux articles livrés par les fournisseurs et participe activement aux opérations d'inventaire physique.

---

## 1. Réceptionner des marchandises et créer une entrée (Menu Inventaires)

Toute marchandise déchargée au dépôt doit être immédiatement enregistrée dans le système pour amorcer le processus de contrôle.

<!-- CAPTURE À INSÉRER : Formulaire Entrées stock avec sélection des articles, quantités reçues et bouton de validation. -->

### A. Procédure d'enregistrement d'une entrée
1. Ouvrez le menu latéral gauche **Inventaires** et cliquez sur le bouton bleu **« Entrées stock »**.
2. Sélectionnez l'article reçu dans la liste déroulante.
3. Saisissez la quantité physique constatée sur le bordereau du transporteur ou du fournisseur.
4. Répétez l'opération pour chaque ligne du bon de livraison.
5. Cliquez sur **« Valider l'entrée »**.

### B. Suivi dans l'Historique des Entrées (Menu Inventaires > Historique Entrée)
* Dès la validation de la saisie, l'application génère une référence unique de réception (ex: `REC-2026-0042`) avec le statut initial **En attente**.
* **Consigne de sécurité stricte** : Une entrée en attente **n'augmente pas encore le stock disponible**. Vous ne devez jamais servir une demande de sortie sur la base d'une entrée non encore validée par le gestionnaire.
* Dès que le gestionnaire valide la réception dans son interface, le statut passe à **Validé** et la marchandise devient officiellement disponible pour les sorties.

#### Consulter une entrée
1. Ouvrez **Historique Entrée**.
2. Repérez la ligne dans la liste (référence, date, montant total, statut).
3. Cliquez sur **« Voir »** pour afficher le détail : articles reçus et quantités.

#### Télécharger la fiche d'une entrée
1. Ouvrez le détail de l'entrée.
2. Cliquez sur **« Télécharger PDF »**.
3. Le document reprend la référence, la date, le reçu par, la liste des articles avec leurs quantités, et le montant total.

#### Télécharger le récapitulatif d'une journée
1. Sur **Historique Entrée**, choisissez une **date** dans le filtre.
2. Cliquez sur **« PDF du jour »** (le bouton devient disponible une fois la date sélectionnée).
3. Le fichier regroupe toutes les entrées de ce jour, avec les quantités cumulées par article et le montant total de la journée.

---

## 2. Réalisation d'un inventaire physique magasin

L'inventaire physique permet de vérifier que le stock réel en rayon correspond rigoureusement aux quantités enregistrées en base de données.

<!-- CAPTURE À INSÉRER : Écran de session d'inventaire avec statut En cours, téléchargement PDF et saisie des quantités physiques. -->

### A. Les 4 étapes de l'inventaire pour le magasinier

```mermaid
graph TD
    A["1. Téléchargement du Support PDF<br/>(Feuille de comptage vierge)"] --> B["2. Comptage Physique en Rayon<br/>(Dénombrement manuel par carton/unité)"]
    B --> C["3. Saisie des Quantités Physiques<br/>(Bouton Saisir quantités physiques)"]
    C --> D["4. Examen des Écarts avec la Gestion<br/>(Surplus ou Manquants)"]
```

1. **Étape 1 : Téléchargement du support de comptage** :
   * Lorsqu'une session est ouverte (statut **En cours**), cliquez sur **« Télécharger PDF »**.
   * Ce document liste l'ensemble des références du catalogue sans afficher les quantités théoriques afin de garantir un comptage en aveugle impartial.
2. **Étape 2 : Comptage physique en rayon** :
   * Les équipes de magasin parcourent les allées et dénombrent physiquement chaque article (unités, cartons, blisters).
   * Notez soigneusement les quantités sur la fiche papier.
3. **Étape 3 : Saisie des quantités constatées** :
   * Cliquez sur **« Saisir quantités physiques »**.
   * Renseignez le nombre réel compté en face de chaque référence produit.
   * Validez la saisie.
4. **Étape 4 : Analyse contradictoire des écarts** :
   * En concertation avec le gestionnaire, examinez les écarts éventuels (`Surplus` ou `Manquant`).
   * Vérifiez si des entrées ou des sorties n'ont pas été omises avant que le gestionnaire ne procède à la clôture définitive de la session.
   * Lorsqu’un manquant est enregistré comme dette à votre nom, vous pouvez en suivre le montant et le règlement dans le menu **Dettes**.



\newpage



---

# Vos dettes d’inventaire

Le menu **Dettes** vous permet de consulter les montants liés aux écarts d’inventaire enregistrés à votre nom, et de suivre leur règlement.

## Accéder à vos dettes

1. Dans le menu latéral, cliquez sur **Dettes**.
2. La liste affiche vos positions d’inventaire avec la date, le montant et le reste à régler.
3. Cliquez sur **Voir** pour consulter les articles concernés et l’historique des règlements.

## Lien avec l’inventaire

Lorsqu’un inventaire constate un manquant et qu’il est enregistré comme dette à votre nom :

1. Le stock magasin est aligné sur le comptage physique.
2. Une position apparaît dans **Dettes** avec les articles et les quantités.
3. Vous suivez le montant restant jusqu’au règlement complet.


\newpage



---

# Gestion physique du stock (Sorties & Retours)

Le magasinier est l'acteur clé de la délivrance physique des articles aux commerciaux. Aucune marchandise ne doit quitter le magasin sans bon de sortie validé, et aucun retour ne doit être réintégré sans contrôle contradictoire de son état physique.

Le menu **Stock Commercial** regroupe les sorties, le stock et les retours. Sur chaque écran, le sélecteur **Crédit** / **Tontine** (sous le titre) recharge la liste pour le stock choisi.

1. Ouvrez **Stock Commercial**, puis **Demandes Sortie**, **Stock** ou **Retours**.
2. Cliquez sur **Crédit** pour les ventes, ou sur **Tontine** pour les livraisons de fin de cycle.
3. Les filtres, le tableau et les boutons (**Voir**, **Livrer**, **Annuler**, **Réceptionner**, **Télécharger**) s'appliquent au choix affiché.

---

## 1. Servir et livrer une demande de sortie (Menu Stock Commercial > Demandes Sortie)

Choisissez **Crédit** sur le sélecteur avant de préparer une sortie de vente.

Toutes les demandes de sortie validées par la gestion arrivent dans le menu **Stock Commercial > Demandes Sortie** (accessible si vous disposez des habilitations requises).

<!-- CAPTURE À INSÉRER : Demande de sortie au statut Validée avec le bouton Livrer visible pour le magasinier. -->

### A. Contrôle avant remise physique
1. Filtrez la liste des demandes par statut ou par commercial pour localiser la commande à préparer.
2. Cliquez sur **« Voir »** pour ouvrir le détail de la demande :
   * La référence s'affiche en haut de la fenêtre.
   * Vérifiez la liste exacte des articles et les quantités commandées.
   * Assurez-vous que le statut est bien **Validée**.
   * Si la sortie ne doit pas être remise, cliquez sur **« Annuler »** en bas de la fenêtre, puis confirmez. La demande passe au statut **Annulée**. La marchandise reste au magasin.
   * Cliquez sur **« Télécharger »** pour enregistrer la fiche de sortie de cette demande. Pour une demande tontine, chaque article y figure une seule fois, avec la quantité totale à sortir du magasin, en unités.
3. Prélevez les articles en rayon et regroupez-les dans la zone de délivrance.

### B. Remise physique et validation du départ (`Livrer`)
1. Sur la liste, une demande **Validée** propose **Livrer** et **Annuler**. Choisissez **Annuler** puis confirmez si la sortie ne part pas. La demande passe au statut **Annulée** et le stock du magasin ne change pas.
2. Procédez au comptage contradictoire avec le commercial présent au comptoir.
3. Cliquez sur le bouton bleu **« Livrer »**. Si l'enregistrement échoue, un message l'indique et aucune quantité ne sort du stock. La demande reste au statut **Validée**. Réessayez, ou prévenez le gestionnaire si le message revient.
4. **Conséquences automatiques** :
   * Le statut de la demande passe définitivement à **Livrée**.
   * Le stock physique du magasin est automatiquement débité.
   * Le stock commercial du destinataire est automatiquement crédité.
   * La date et l'heure précises de livraison sont horodatées.
5. Cliquez sur l'icône de téléchargement pour imprimer la **Fiche de sortie PDF** signée par les deux parties.

### C. Vente au comptant

Une vente payée au comptoir apparaît dans la même liste, déjà au statut **Validée**.

1. Repérez la ligne marquée **Vente comptant** et la référence de la vente.
2. Cliquez sur **Voir** et préparez toutes les quantités. La remise se fait en une seule fois, au client.
3. Cliquez sur **Livrer** et confirmez.
4. La vente passe à **Clôturé**. Le stock du magasin diminue.
5. Si le client ne prend pas la marchandise, cliquez sur **Annuler** et confirmez. L'argent encaissé est retiré de la caisse : le comptoir rembourse le client. La marchandise reste au magasin.

> **Consigne absolue.** Ne remettez jamais de marchandise à un commercial sur une demande au statut **Créée / En attente**. Le bouton « Livrer » n'apparaît que sur les demandes expressément validées par la gestion (**Validée**). Une vente au comptant est déjà **Validée** : vous pouvez la livrer sans attendre une autre validation.

---

## 2. Traitement physique des retours d'articles (Menu Stock Commercial > Retours)

Lorsqu'un commercial restitue des articles au dépôt central (invendus de tournée, emballages détériorés, réajustement de dotation), l'opération est traitée dans **Stock Commercial > Retours**, sélecteur **Crédit**.

### A. Réceptionner un retour conforme
1. Le commercial présente les articles au magasin avec son numéro de déclaration de retour.
2. Ouvrez **Stock Commercial > Retours** et identifiez la ligne au statut **En attente**.
3. Vérifiez l'intégrité des produits restitués (état de marche, emballage intact, conformité des références).
4. Si les articles sont conformes, cliquez sur le bouton vert **« Réceptionner »**.
   * Le statut bascule à **Réceptionné**.
   * Le stock central du magasin est réapprovisionné et les articles sont remis en rayon.
   * Le commercial est déchargé de la marchandise.

### B. Refus d'un retour non conforme
* Si un article est détérioré par la faute du commercial ou incomplet, le magasinier ou le gestionnaire clique sur **« Refuser »**.
* Le retour passe au statut **Refusé** : le stock central n'est pas incrémenté et l'article reste sous la responsabilité comptable du commercial jusqu'à règlement du litige.

---

## 3. Sorties et retours tontine (sélecteur Tontine)

À l'approche des fêtes de fin d'année et de la clôture des cycles de cotisation, les commerciaux reçoivent des dotations d'articles destinés aux membres tontine. Ces mouvements se traitent dans le même menu, avec le sélecteur **Tontine**.

<!-- CAPTURE À INSÉRER : Demandes de sortie avec le sélecteur Tontine actif et le bouton Livrer. -->

### A. Délivrance
1. Ouvrez **Stock Commercial > Demandes Sortie**.
2. Cliquez sur **Tontine**.
3. Repérez la demande au statut **Validée**. Si une commande est modifiée avant la remise, la demande qui ne contenait que cette commande passe à **Annulée** ; une demande qui regroupe d'autres commandes perd seulement celle-ci.
4. Cliquez sur **« Voir »** pour examiner les articles et les quantités. Un article peut occuper plusieurs lignes, une par conditionnement (unité, gros, demi-gros ou offre), avec le montant des commandes. Une demande plus ancienne s'affiche à l'unité, avec le montant déjà indiqué. La référence s'affiche en haut. S'il y a des commandes, le badge **Commandes liées** indique leur nombre : la fenêtre liste la référence, le client, le statut et la date prévue. Le tableau **Couverture des commandes liées** indique, par article, la quantité de la demande, celle des commandes, ce qui reste non couvert et le stock du magasin. **Rupture** signale un article à zéro. Sur la liste, une demande **En attente** ou **Validée** affiche son ancienneté en jours. **« Télécharger »** enregistre la fiche de cette demande.
5. Rassemblez les colis entiers et vérifiez les références avec le commercial au guichet. S'il manque des unités pour finir un colis, ce colis reste sur une nouvelle demande au statut **Validée**.
6. Si la dotation ne doit pas partir, cliquez sur **« Annuler »** puis confirmez. La demande passe au statut **Annulée** et le stock tontine ne change pas.
7. Cliquez sur **« Livrer »**. Si le dépôt n'a qu'une partie des unités, la quantité disponible part et le reste demeure sur une nouvelle demande au statut **Validée**. Si l'enregistrement échoue, un message l'indique et aucune quantité ne sort du stock. La demande reste **Validée**. Réessayez, ou prévenez le gestionnaire si le message revient.
   * Le stock dépôt tontine est débité.
   * Le commercial est crédité de sa dotation tontine.
   * La demande passe au statut **Livrée**.

La remise au membre se fait ensuite dans le menu **Tontines**, sur la fiche du membre.

### B. Retour
1. Ouvrez **Stock Commercial > Retours** et cliquez sur **Tontine**.
2. Examinez la ligne au statut **En attente**.
3. Après inspection des emballages, cliquez sur **« Réceptionner »** pour réintégrer les articles au stock tontine.

Le suivi des quantités annuelles se fait dans **Stock Commercial > Stock**, sélecteur **Tontine**.



\newpage



---

