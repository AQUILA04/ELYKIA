# Gestion financière, Dépenses & Remises de trésorerie (Guide Gestionnaire)

Ce guide détaille l'ensemble des mécanismes de gestion financière, de suivi des dépenses d'exploitation et de validation des remises de trésorerie d'agence.

---

## 1. Tableau de bord des dépenses

Pour y accéder, rendez-vous dans le menu latéral puis cliquez sur **Finances > Tableau de bord** (ou directement **Dépenses** selon la configuration de votre menu).

Le tableau de bord des dépenses offre une vision synthétique et immédiate des flux de décaissement engagés pour le fonctionnement de l'agence.

<!-- CAPTURE À INSÉRER : Tableau de bord des dépenses avec horloge temps réel, KPIs comparatifs par période et tableau des dernières dépenses. -->

### A. Présentation et outils rapides
* **Horloge en temps réel** : Affiche la date et l'heure système en direct.
* **Heure d'actualisation** : Indique l'horodatage exact de la dernière synchronisation avec le serveur.
* **Bouton « Actualiser »** : Recharge instantanément les indicateurs et les listes sans recharger la page.
* **Bouton « Types »** : Raccourci vers la gestion du catalogue des types de dépense.
* **Bouton « + Nouvelle dépense »** : Ouvre immédiatement le formulaire de saisie d'un nouveau décaissement.

### B. Bandeau des indicateurs comparatifs de dépenses
Sous réserve de disposer des habilitations financières requises (si ce bandeau ne s'affiche pas, vous ne disposez pas des autorisations nécessaires) :
* Une série de cartes d'indicateurs met en regard les montants décaissés sur plusieurs périodes de référence (mois en cours, mois précédent, etc.).
* Chaque carte précise l'intervalle calendaire exact (*du JJ/MM au JJ/MM/AAAA*) et le montant cumulé en Francs CFA.

### C. Tableau des dernières dépenses
* Liste chronologique des dépenses, affichée par pages.
* Le lien **Voir tout**, à droite du titre, ouvre la liste complète avec les filtres par mois et par type.
* Colonnes : Date, Type de dépense, Montant formaté en FCFA, et bouton d'action.
* Un clic sur l'œil ouvre une fenêtre récapitulative présentant le détail de la dépense.

---

## 2. Registre et gestion des dépenses

Pour consulter le registre complet, ouvrez **Dépenses**, puis cliquez sur **Voir tout** à droite du titre **Dernières dépenses**.

Cet écran centralise la totalité des décaissements de l'agence et permet leur filtrage multicritères.

<!-- CAPTURE À INSÉRER : Liste complète des dépenses avec sélecteurs de mois et de type, badge Comptabilisée et action Éditer. -->

### A. Barre de filtres et recherche
1. **Filtre par Mois** : Menu déroulant listant les mois civils de l'année en cours pour isoler rapidement les charges d'une période précise.
2. **Filtre par Type** : Liste déroulante des catégories de dépense (ex: Loyer, Carburant, Fournitures, Électricité, Maintenance, etc.).
3. **Compteur de résultats** : Affiche en direct le nombre de dépenses correspondant aux critères sélectionnés.

### B. Informations détaillées par dépense
| Colonne | Description fonctionnelle |
|---|---|
| **Date** | Date calendaire à laquelle la charge a été engagée. |
| **Type & Statut** | Intitulé de la catégorie et présence éventuelle du badge vert **« Comptabilisée »**. |
| **Montant** | Montant décaissé en Francs CFA. |
| **Description** | Motif explicatif et justification opérationnelle de la dépense. |
| **Référence** | Numéro de pièce justificative (facture, reçu de caisse, bon de carburant). |
| **Actions** | Bouton **Éditer** (icône crayon). |

### C. La règle d'intégrité : Dépense Comptabilisée
> **Verrou d'intégrité comptable.** Lorsqu'une dépense porte le badge **« Comptabilisée »**, elle a été intégrée dans une remise de trésorerie validée :
> - Le bouton **Éditer** est désactivé.
> - Une infobulle précise : *« Dépense comptabilisée — modification impossible »*.
> - Ce verrou interdit toute modification rétroactive une fois la trésorerie actée.

---

## 3. Enregistrement d'une dépense

Pour saisir une nouvelle dépense, cliquez sur le bouton bleu **« + Nouvelle dépense »** :

1. **Type de dépense** *(Obligatoire)* : Sélectionnez la nature de la charge dans la liste paramétrée (ex: Carburant, Fournitures).
2. **Montant en FCFA** *(Obligatoire)* : Saisissez la somme exacte déboursée (montant strictement positif).
3. **Date de dépense** *(Obligatoire)* : Date d'engagement de la charge.
4. **Référence de pièce** : Numéro officiel de la facture ou du bon de caisse pour audit.
5. **Description** : Commentaire libre détaillant le contexte du décaissement.
6. Cliquez sur **« Enregistrer »** pour acter la dépense.

---

## 4. Remise de trésorerie au gestionnaire

Pour y accéder, ouvrez **Rapport Journalier**, puis le bouton **Remise au gestionnaire** en haut du cockpit. L'écran **Remise au gestionnaire** s'ouvre (adresse `/report/daily/remittance`). La même remise reste disponible dans **Versements & rapprochement**, bouton **Remise secrétaire → gérant**, et dans l'ancienne présentation, onglet **Remise**.

**Secrétaire.** Si votre compte n'a pas les indicateurs financiers du rapport, **Rapport Journalier** ouvre directement l'écran **Remise au gestionnaire**. C'est votre écran du rapport : vous y préparez et soumettez la remise.

À la première ouverture, une **visite guidée** présente l'écran zone par zone. Le bouton **Visite guidée** la relance.

La **Remise** est le processus formel par lequel le caissier ou la secrétaire verse au gestionnaire de l'agence les espèces collectées sur une période, en déduisant les dépenses d'exploitation autorisées.

<!-- CAPTURE À INSÉRER : Écran de Remise au gestionnaire avec bandeau des 6 KPIs, liste à cocher des dépenses à déduire et boutons Soumettre/Accuser réception. -->

### A. Paramétrage de la période de remise
La remise s'effectue au sein d'un mois civil. Les flèches **‹ ›** de part et d'autre du mois (par exemple **Novembre 2026**) passent au mois précédent ou suivant ; le mois en cours est le dernier proposé. Les champs **« Du »** et **« Au »** isolent un intervalle de dates dans ce mois :
* Permet d'effectuer des remises intermédiaires (hebdomadaires, décadaires ou de mi-mois).
* N'affiche et ne prend en compte que les encaissements qui n'ont **pas encore été remis** au gestionnaire.

---

### B. Le bandeau des 6 indicateurs de trésorerie
Dès la sélection de la période, l'application calcule instantanément les masses financières :

```mermaid
flowchart LR
    A[Total des versements bruts] --> C[Montant Net à remettre]
    B[Dépenses cochées à déduire] --> C
    C -->|Si Net >= 0| D[Soumission autorisée]
    C -->|Si Net < 0| E[Action bloquée : Alerte rouge]
```

1. **Reste à remettre (ou Montant en attente)** : Total brut des versements enregistrés sur la plage de dates qui n'ont pas encore fait l'objet d'une remise acceptée. Si des remises partielles antérieures ont déjà eu lieu sur le mois, la mention *« Déjà remis : X FCFA »* s'affiche en sous-titre.
2. **Crédit** : Part des versements provenant des acomptes et des remboursements de crédit.
3. **Tontine** : Part des versements provenant des cotisations d'épargne tontine.
4. **Solde Nouveaux comptes** : Dépôts initiaux versés par les nouveaux clients lors de l'ouverture de leur compte.
5. **Dépenses** : Cumul des dépenses cochées pour déduction sur cette remise.
6. **Montant net** : `Versements bruts - Dépenses à déduire`. C'est le montant physique en espèces que la secrétaire doit remettre en main propre au gestionnaire.

> **Contrôle bloquant : Montant net négatif.** Si le total des dépenses cochées dépasse le montant des versements collectés, la carte du Montant net vire au rouge et le message d'alerte apparaît : *« Le total des dépenses dépasse le montant versé. Retirez des dépenses pour continuer. »* Toute soumission est bloquée tant que l'équilibre financier n'est pas rétabli.

---

### C. Sélection des dépenses à déduire
* La section **Dépenses associées** présente la liste de toutes les dépenses de la période non encore rattachées à une remise.
* La secrétaire coche les cases des dépenses correspondant aux justificatifs physiques présentés.
* Chaque coche met à jour en direct le montant net à remettre.
* **Règle de gestion** : Les dépenses de type *Approvisionnement* ne peuvent jamais être déduites d'une remise d'exploitation.

---

### D. Cycle de validation entre Secrétaire et Gestionnaire

| Étape | Rôle opérationnel | Action dans l'application | Conséquence système |
|---|---|---|---|
| **1. Préparation** | Secrétaire / Caissier | Sélectionne les dates et coche les dépenses justificatives. | Le montant net se calcule automatiquement. |
| **2. Soumission** | Secrétaire / Caissier | Clique sur le bouton bleu **« Soumettre la remise »**. | La remise passe au statut **En attente**. Les dates de la remise sont verrouillées. |
| **3. Contrôle contradictoire** | Gestionnaire | Reçoit les espèces et les pièces justificatives au bureau. | Le gestionnaire examine les dépenses associées. Tant que la remise est en attente, il peut décocher une dépense non admise. |
| **4. Accusé de réception** | Gestionnaire | Clique sur le bouton vert **« Accuser réception »**. | La remise passe au statut **Réceptionnée**. Les dépenses cochées deviennent définitivement **Comptabilisées**. |
| **Option directe** | Gestionnaire | Clique sur le bouton **« Initier la réception »**. | Permet au gestionnaire de préparer et d'acter la remise en une seule étape sans attendre la soumission secrétaire. |

---

### E. Historique des remises et audit
Le bas de page conserve le journal exhaustif de toutes les remises passées :
* **Période** : Mois et année concernés.
* **Ventilation financière** : Total brut, Crédit, Tontine, Nouveaux comptes, Dépenses, Montant net remis.
* **Statut** : Badge coloré **En attente** (jaune) ou **Réceptionnée** (vert).
* **Traçabilité** : Nom de la personne ayant soumis la remise et nom du gestionnaire ayant accusé réception avec horodatage.
* **Déploiement accordéon (petite flèche)** : Permet d'ouvrir le détail de tous les versements individuels inclus dans la remise pour un contrôle pièce par pièce.


---

## 5. Caisse dédiée « Ventes comptant » (Rapport journalier)

Les ventes au comptant réalisées en agence sont tracées dans une caisse dédiée, visible directement dans le rapport journalier :

1. Ouvrez **Rapports > Rapport Journalier**, choisissez la période puis cliquez sur l'onglet **« Caisse ventes comptant »**.
2. Les cartes en haut affichent : **Encaissements ventes comptant**, **Annulations / Extournes**, **Net encaissé caisse** et **Sessions (ouvertes)**.
3. **Qui peut vendre en caisse** : le **Caissier**, la **Secrétaire**, le **Gestionnaire** et les **Administrateurs**. La vente est refusée tant qu'aucune session n'est ouverte pour l'agence. Chaque personne a sa propre session : deux caisses peuvent être ouvertes en même temps dans la même agence. L'encaissement reste dans cette caisse. Il n'est pas ajouté au montant à verser du commercial.
4. **Ouverture et clôture de session** (réservées au Caissier, au Gestionnaire et aux Administrateurs) :
   * Saisissez le **Fond de caisse ouverture** puis cliquez sur **« Ouvrir la caisse »**. La caisse ne s'ouvre plus toute seule à la première vente.
   * En fin de journée, saisissez le **Montant compté clôture** et les éventuelles **Notes clôture**, puis cliquez sur **« Clôturer la session »**. L'écart entre le solde attendu et le montant compté est calculé automatiquement. S'il y a un écart, indiquez le motif.

## 6. Point de vente

1. Ouvrez **Ventes & Recouvrement > Sessions de caisse**.
2. Saisissez le fond de caisse puis cliquez sur **Ouvrir la session**.
3. Ouvrez **Point de vente**.
4. Indiquez le **N° de fiche client** s'il est déjà enregistré. Sinon, saisissez le nom du **Client de passage**.
5. Cherchez l'article, cliquez sur **Ajouter**, puis ajustez la quantité.
6. Répartissez le montant entre **Espèces** et **Mobile Money**. Le Mobile Money demande la référence de la transaction. Seules les espèces comptent dans le tiroir.
7. Cliquez sur **Encaisser**. Le ticket affiche la référence et, en bas, la mention **vérif. reçu Elykia** avec son code.
8. Le magasin remet les articles. Tant que ce n'est pas fait, la fiche indique que la remise magasin est en attente.
9. En fin de journée, revenez sur **Sessions de caisse**, saisissez le comptage, le motif s'il y a un écart, puis **Clôturer**. Le bouton **Ticket Z** puis **Télécharger le PDF** reprend les espèces, le Mobile Money et le montant attendu dans le tiroir.

## 7. Registre des ventes

1. Ouvrez **Ventes & Recouvrement > Vue d'ensemble** pour voir les montants du mois et le nombre de ventes encore à remettre au magasin.
2. Ouvrez **Registre des ventes**. Filtrez par Comptant, Crédit ou Tontine.
3. Cliquez sur **Fiche** pour voir les articles, les quantités, les paiements et le code du reçu.
4. Sur la fiche, vous pouvez **Demander une remise**, **Demander une annulation** ou **Demander un retour**. Indiquez le motif. Une autre personne décide.

## 8. À traiter

1. Ouvrez **Ventes & Recouvrement > À traiter**.
2. Onglet **Remises** : lisez le montant et le motif, puis **Approuver** ou **Refuser**. Vous ne traitez pas une demande que vous avez vous-même envoyée.
3. Onglet **Annulations** : une vente qui n'a pas encore commencé peut être annulée. Si elle a déjà démarré, la décision est refusée : utilisez un retour.
4. Onglet **Retours** : **Avoir sur le reste dû** diminue ce que le client doit encore. **Remboursement caisse** concerne une vente au comptoir ; le montant à rendre est indiqué sur la demande.
5. Onglet **Échecs** : ventes refusées au moment de la synchronisation. Vous lisez la date, la référence, le commercial et le message renvoyé au téléphone. La correction se fait sur le téléphone, puis la vente est renvoyée.

## 9. Portefeuille

1. Ouvrez **Ventes & Recouvrement > Portefeuille**.
2. Les cartes montrent le reste dû des ventes à jour, puis les retards de 1 à 7 jours, de 8 à 30 jours, de 31 à 90 jours et de plus de 90 jours.
3. **PAR30** est la part du reste dû qui a plus de 30 jours de retard.
4. Le tableau **Retards** liste les ventes dont la fin prévue est dépassée. Cliquez la référence pour ouvrir la fiche.
5. Sur la fiche, section **Promesses de paiement** : saisissez le montant, la date, puis **Appel** ou **Visite**, et cliquez sur **Enregistrer la promesse**. Plus tard, marquez-la **Tenue** ou **Non tenue**.

## 10. Clôture du jour

1. Ouvrez **Ventes & Recouvrement > Clôture du jour**.
2. Choisissez la date. La liste indique les sessions de caisse encore ouvertes, les remises, annulations et retours en attente, et les ventes payées dont le magasin n'a pas encore remis les articles.
3. Le bilan reprend les ventes de la date, les espèces et le Mobile Money encaissés en caisse.
4. Cliquez sur **Clôturer la journée**. Si un point bloque, indiquez le motif avant de clôturer.
5. **Télécharger le PDF** reprend les contrôles et les encaissements.
6. Une journée close refuse une nouvelle vente de cette date.
