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


