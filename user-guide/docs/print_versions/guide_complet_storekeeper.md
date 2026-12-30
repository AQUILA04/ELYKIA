# Guide Utilisateur - Profil Storekeeper

_Ce document est une compilation de la documentation pour impression._

\newpage

# Guide Magasinier & Responsable Magasinier

Le magasinier sécurise la circulation physique de la marchandise au sein de son agence : catalogue, réceptions, réservations, inventaires, sorties, retours et stock tontine. Le profil **Responsable Magasinier (`STOREKEEPER_MANAGER`)** dispose en plus d'une visibilité multi-agences globale, de la création/expédition des transferts inter-agences et de l'édition du Bon de Commande Fournisseur consolidé.

<!-- CAPTURE À INSÉRER : Menu d’un magasinier avec Articles, Stock Commercial, Traçabilité des Lots, Transferts Inter-Agences, Inventaires et Historique Entrée. -->

## Vos priorités

| Priorité | Objectif |
|---|---|
| Préparer les articles & quantités | Contrôler les 3 compteurs temps réel par agence : **En stock** (physique), **Réservé** (demandes validées & ventes comptant en attente de retrait) et **Disponible** (libre). |
| Réceptionner correctement | Créer une entrée de stock par agence ; lors de la validation, les réservations en attente de réapprovisionnement sont allouées automatiquement en FIFO. |
| Servir les demandes validées | **Préparer** la demande, puis **Remettre** la quantité préparée. Ce qui manque devient un reliquat. |
| Piloter les lots & transferts | Suivre la liquidation de chaque lot (`Traçabilité des Lots`) et exécuter les transferts inter-agences en 2 étapes (`Expédition` puis `Réception`). |
| Traiter les retours | Réceptionner les retours autorisés et réintégrer automatiquement les lots FIFO d'origine au magasin de l'agence. |
| Contrôler le physique | Participer à l’inventaire, à la saisie et au traitement des écarts selon vos droits. |
| Suivre vos dettes | Consulter les montants d’inventaire enregistrés à votre nom. |

Consultez les pages dédiées pour [les articles](articles.md), [les packs du catalogue](catalog_packs.md), [les inventaires et entrées](inventory.md), [les dettes](debts.md) et [le stock](stock_commercial.md).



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
  * Le bloc **Réservations** montre le total réservé et, ligne par ligne, la quantité, l'origine, le commercial, le client et la date. L'origine peut être une vente comptant, une demande de stock commercial, un transfert entre agences ou une commande client. Une référence de vente comptant ouvre cette vente. **Réservation antérieure** signifie que la quantité était déjà réservée sans origine enregistrée.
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

### A. Lecture des 3 colonnes Stock Magasin (En stock / Réservé / Disponible)
Dans la liste **Articles**, le stock magasin de votre agence (ou de l'agence filtrée) est ventilé en trois colonnes :
* **En stock** : Quantité physique réellement présente dans le magasin de l'agence.
* **Réservé** : Quantité engagée par des demandes de sortie validées non encore livrées ou des ventes au comptant en attente de remise au client. Si les réservations dépassent le stock physique, un badge rouge **« Manquant : X »** signale le déficit à réapprovisionner.
* **Disponible** : Quantité librement disponible pour de nouvelles demandes ($\max(0, \text{En stock} - \text{Réservé})$). Sur l'application Mobile, ce compteur s'affiche dans l'onglet **Catalogue** et dans le sélecteur de demande sous le libellé `Dispo magasin : X unités`.

### B. Bon de Commande Fournisseur (PDF)
Depuis la barre d'outils de la liste **Articles**, cliquez sur le bouton **« Bon de Commande Fournisseur »** pour générer instantanément la fiche PDF officielle (thème Navy Elykia) regroupant tous les articles de l'agence (ou de toutes les agences) qui présentent un déficit de réservation ou qui ont franchi leur point de commande, avec calcul automatique de la quantité recommandée à commander et du budget d'achat estimé.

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

**Tontines > Manques magasin** compare les articles des livraisons prévues au stock magasin disponible. Choisissez la date, ou cochez **Non planifié** pour les commandes sans date. L'écran affiche le total à sortir, le manque, les membres dont la commande n'est pas couverte, et les demandes de sortie encore ouvertes avec leur ancienneté.

1. Ouvrez **Stock Commercial**, puis **Demandes de sortie**, **Stock** ou **Retours**.
2. Cliquez sur **Crédit** pour les ventes, ou sur **Tontine** pour les livraisons de fin de cycle.
3. Les filtres, le tableau et les boutons (**Préparer**, **Remettre**, **Réceptionner**) s'appliquent à l'activité affichée.

---

## 1. Servir et livrer une demande de sortie (Menu Stock Commercial > Demandes de sortie)

Choisissez **Crédit** sur le sélecteur avant de préparer une sortie de vente.

Les demandes validées arrivent dans **Stock Commercial > Demandes de sortie**. L'écran suit les étapes **À valider**, **À préparer**, **Prêtes à remettre**, **Reliquats**, **Remises** et **Refusées / annulées**.

<!-- CAPTURE À INSÉRER : Demande à l'étape À préparer avec le bouton Préparer. -->

### A. Préparer la demande
1. Ouvrez l'onglet **À préparer** et repérez la demande par sa référence ou le nom du commercial.
2. Cliquez sur **Préparer**.
3. Sur l'écran **Préparation**, les lignes sont triées par rayon. Le lot proposé suit l'ordre d'entrée en stock.
4. Cliquez sur **Bon de préparation** pour imprimer la liste à prélever.
5. Saisissez la quantité **Prélevé** de chaque ligne.
6. Si vous prélevez moins que la quantité réservée, choisissez **Reliquat pour le commercial** ou **Écart de stock (comptage ciblé)**.
7. Cliquez sur **Marquer préparée**. Rien ne sort encore du stock.

### B. Remettre la marchandise
1. Ouvrez l'onglet **Prêtes à remettre** et cliquez sur **Remettre**.
2. Comptez la marchandise avec la personne présente au comptoir.
3. Saisissez le nom dans **Reçu par**.
4. Cliquez sur **Remettre**.
5. La demande passe à l'étape **Remises**. Seule la quantité préparée sort du stock du magasin, et le stock du commercial est crédité.

### C. Vente au comptant

Une vente payée au comptoir se remet depuis **Remises magasin**.

1. Repérez la vente et cliquez sur **Remettre**.
2. La vente est soldée et le stock du magasin diminue.

> **Consigne.** Ne remettez pas de marchandise tant que la demande n'est pas à l'étape **Prêtes à remettre**. Le bouton **Remettre** n'apparaît qu'après **Marquer préparée**.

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

<!-- CAPTURE À INSÉRER : Demandes de sortie tontine à l'étape À préparer. -->

### A. Délivrance
1. Ouvrez **Stock Commercial > Demandes de sortie**.
2. La colonne **Activité** indique **Tontine** pour une dotation.
3. Repérez la demande à l'étape **À préparer**. Si une commande est modifiée avant la remise, la demande qui ne contenait que cette commande passe à **Refusées / annulées** ; une demande qui regroupe d'autres commandes perd seulement celle-ci.
4. Cliquez sur **Préparer** et contrôlez les articles et les quantités. Un article peut occuper plusieurs lignes, une par conditionnement. Cliquez sur **Bon de préparation** pour imprimer la liste.
5. Rassemblez les colis et vérifiez les références avec le commercial. Saisissez le **Prélevé**. S'il manque des unités, choisissez **Reliquat pour le commercial**.
6. Cliquez sur **Marquer préparée**, puis ouvrez **Prêtes à remettre** et cliquez sur **Remettre**.
7. Indiquez **Reçu par**, puis confirmez **Remettre**.
   * Le stock dépôt tontine est débité de la quantité préparée.
   * Le commercial est crédité de sa dotation tontine.
   * La demande passe à l'étape **Remises**.

La remise au membre se fait ensuite dans le menu **Tontines**, sur la fiche du membre.

### B. Retour
1. Ouvrez **Stock Commercial > Retours** et cliquez sur **Tontine**.
2. Examinez la ligne au statut **En attente**.
3. Après inspection des emballages, cliquez sur **« Réceptionner »** pour déduire les articles de la dotation tontine du commercial et réintégrer automatiquement les quantités et le lot FIFO dans le stock du magasin central.

Le suivi des quantités annuelles se fait dans **Stock Commercial > Stock**, sélecteur **Tontine**.

---

## 4. Réservation à la validation, livraison partielle et reliquat automatique

1. **Réservation dès la validation** : Dès qu'une demande de sortie est **Validée**, les quantités sont réservées dans le magasin de l'agence (`Réservé` augmente, `Disponible` diminue). Si le stock physique est insuffisant au moment de la validation, l'écart est enregistré en réservation prioritaire et sera automatiquement alloué en FIFO dès la prochaine réception fournisseur ou le prochain transfert entrant.
2. **Livraison partielle et demande reliquat** : Lors de la remise physique au comptoir, si une partie seulement des quantités validées est disponible en magasin, la demande initiale passe au statut **Partiellement livrée** pour les quantités remises, et le système crée automatiquement une **demande reliquat enfant** déjà au statut **Validée** (liée à la demande parente) qui conserve la réservation active sur le reste à livrer.

---

## 5. Traçabilité & Liquidation des Lots (Menu Stock Commercial > Traçabilité des Lots)

L'écran **Traçabilité des Lots** (`/stock/lot-traceability`) permet de suivre le cycle de vie complet de chaque lot d'articles entré en magasin :
* **Restant en magasin** : unités du lot toujours présentes dans les rayons de l'agence.
* **Transféré inter-agences** : unités expédiées vers une autre agence (conservant la filiation avec le lot parent).
* **Doté aux commerciaux** : unités remises aux commerciaux, avec le détail nominatif par commercial (`Pris`, `Vendu / Livré client`, `Retourné`, `Restant en main`).
* **Statut de liquidation** : indique si le lot est **En cours d'écoulement** ou **100 % Liquidé** (plus aucune unité ni en magasin ni entre les mains des commerciaux).

---

## 6. Transferts Inter-Agences (Menu Stock Commercial > Transferts Inter-Agences)

Les utilisateurs habilités (**Responsable Magasinier**, **Gestionnaire**, **Administrateur**) peuvent équilibrer les stocks entre agences via un workflow sécurisé en 2 étapes (`/stock/transfers`) :
1. **Création & Expédition (Agence source)** : Créez le bon de transfert en sélectionnant l'agence source, l'agence destination et les articles/quantités, puis cliquez sur **« Expédier »**. Le stock physique de l'agence source est débité en FIFO et les lots transférés passent au statut **En transit**.
2. **Réception (Agence destination)** : À l'arrivée physique de la marchandise, le magasinier de l'agence destinataire clique sur **« Réceptionner »**. Les lots entrants sont créés dans l'agence de destination avec leur coût d'achat FIFO d'origine (et liés au lot parent), et toute réservation en attente dans l'agence de destination est immédiatement servie.




\newpage



---

