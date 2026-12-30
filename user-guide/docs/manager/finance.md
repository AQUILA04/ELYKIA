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

## Remises des chefs de recouvrement

1. Ouvrez **Finance & Caisse**, puis **Remises Chefs de recouvrement**.
2. La liste montre les bordereaux soumis, avec le montant attendu, le montant déclaré et le chef.
3. Pour un bordereau **Soumis**, saisissez le montant réellement reçu, puis cliquez sur **Valider**. Si ce montant diffère du montant attendu, la note est obligatoire. Pour refuser, saisissez le motif puis **Rejeter**.
4. **Bordereau** télécharge le PDF. En bas figure la mention **vérif. reçu Elykia**.
5. Après validation, l'argent entre en caisse agence et le commercial voit la remise sur son compte.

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
4. **Ouverture et clôture de session** (Caissier, Gestionnaire, Administrateurs, et Secrétaire qui a la permission de caissier) :
   * Saisissez le **Fond de caisse ouverture** puis cliquez sur **« Ouvrir la caisse »**. La caisse ne s'ouvre plus toute seule à la première vente.
   * En fin de journée, saisissez le **Montant compté clôture** et les éventuelles **Notes clôture**, puis cliquez sur **« Clôturer la session »**. L'écart entre le solde attendu et le montant compté est calculé automatiquement. S'il y a un écart, indiquez le motif.

## 6. Point de vente

1. Ouvrez **Ventes & Recouvrement > Sessions de caisse**.
2. Saisissez le fond de caisse puis cliquez sur **Ouvrir la session**.
3. Ouvrez **Point de vente**.
4. Indiquez le **N° de fiche client** s'il est déjà enregistré. Sinon, saisissez le nom du **Client de passage**.
5. Cherchez l'article, cliquez sur **Ajouter**, puis ajustez la quantité.
6. **Remise caisse** (seulement si votre compte a la permission de remise caisse) : saisissez le montant de la remise et son **motif**. La remise ne dépasse pas le plafond fixé (10 % par défaut) et le prix ne descend pas sous le coût d'achat. Elle est répartie sur les lignes du ticket. Le chiffre d'affaires est enregistré **net de remise**.
7. Section **Paiement** : choisissez **Espèces**, **Flooz** ou **Mixx by Yas** et le montant. Flooz et Mixx by Yas demandent la référence de la transaction. **Ajouter un mode** permet un paiement mixte, si le paramètre l'autorise. Seules les espèces comptent dans le tiroir.
8. Cliquez sur **Encaisser**. Le ticket affiche la référence et, en bas, la mention **vérif. reçu Elykia** avec son code.
9. Le magasinier ouvre **Ventes & Recouvrement > Remises magasin** et clique sur **Remettre** quand le client récupère ses articles. La vente est alors soldée et le stock du magasin baisse.
10. En fin de journée, revenez sur **Sessions de caisse**, saisissez le comptage, le motif s'il y a un écart, puis **Clôturer**. Le bouton **Ticket Z** puis **Télécharger le PDF** reprend les espèces, Flooz, Mixx by Yas, les remises accordées et le montant attendu dans le tiroir.

La caisse ne passe par aucun commercial : une vente au comptoir ne compte ni dans le stock, ni dans les objectifs, ni dans le montant à verser d'un commercial.

## 7. Registre des ventes

1. Ouvrez **Ventes & Recouvrement > Vue d'ensemble** pour voir les montants du mois et le nombre de ventes encore à remettre au magasin.
2. Ouvrez **Registre des ventes**. Filtrez par Comptant ou Crédit. Les ventes tontine restent dans le module Tontine.
3. Cliquez sur **Fiche** pour voir les articles, les quantités, les paiements et le code du reçu.
4. Sur la fiche, vous pouvez **Demander une annulation** ou **Demander un échange** (article défectueux remplacé à l'identique, si l'échange est activé). Il n'y a jamais de remboursement. Indiquez le motif. Une autre personne décide.

## 8. À traiter

1. Ouvrez **Ventes & Recouvrement > À traiter**.
2. Onglet **Annulations** : une vente qui n'a pas encore commencé peut être annulée. Si elle a déjà démarré, la décision est refusée. Vous ne traitez pas une demande que vous avez vous-même envoyée.
3. Onglet **Échanges** : l'article défectueux est remplacé à l'identique, sans mouvement d'argent. Pour une vente caisse, l'article rendu part en quarantaine au magasin et le remplaçant sort du magasin. Pour une vente d'un commercial, il remplace l'article depuis son stock puis rapporte l'article défectueux par un retour.
5. Onglet **Échecs** : ventes refusées au moment de la synchronisation. Vous lisez la date, la référence, le commercial et le message renvoyé au téléphone. La correction se fait sur le téléphone, puis la vente est renvoyée.

## 9. Portefeuille

1. Ouvrez **Ventes & Recouvrement > Portefeuille**.
2. Les cartes montrent le reste dû des ventes à jour, puis les retards de 1 à 7 jours, de 8 à 30 jours, de 31 à 90 jours et de plus de 90 jours.
3. **PAR30** est la part du reste dû qui a plus de 30 jours de retard.
4. Le tableau **Retards** liste les ventes dont la fin prévue est dépassée. Cliquez la référence pour ouvrir la fiche.
5. Sur la fiche, section **Promesses de paiement** : saisissez le montant, la date, puis **Appel** ou **Visite**, et cliquez sur **Enregistrer la promesse**. Plus tard, marquez-la **Tenue** ou **Non tenue**.

## 10. Clôture du jour

1. Ouvrez **Ventes & Recouvrement > Clôture du jour**.
2. Choisissez la date. La liste indique les sessions de caisse encore ouvertes, les journées des commerciaux qui ne sont pas encore versées, les remises de caisse encore à réceptionner, les annulations et échanges en attente, et les ventes payées dont le magasin n'a pas encore remis les articles. Les caisses encore ouvertes sont signalées : la clôture les arrête au solde calculé.
3. Le bilan reprend le **chiffre d'affaires marchandises** de la date (caisse, crédit et tontine), les remises caisse, les espèces, Flooz et Mixx by Yas encaissés en caisse.
4. Cliquez sur **Clôturer la journée** avant l'heure limite (21 h par défaut). La clôture est faite par le Gestionnaire, l'Administrateur, ou la Secrétaire qui en a la permission. Elle fige les ventes de la date et arrête les caisses de l'agence qui ne l'ont pas été. Si un point bloque, indiquez le motif avant de clôturer.
5. **Télécharger le PDF** reprend les contrôles et les encaissements.
6. Une journée close refuse une nouvelle vente de cette date.

## 11. Autres écrans du module Ventes

Les anciens écrans « Crédit » et « Commandes » sont remplacés. Les anciennes adresses ouvrent automatiquement le nouvel écran.

| Besoin | Écran (Ventes & Recouvrement) |
|---|---|
| Vendre à crédit depuis le web | **Nouvelle vente à crédit** : choisissez le client ; le stock proposé est celui de son commercial, au prix du stock. La mise est calculée par le serveur (reste ÷ 30 jours au plus). |
| Suivre les commandes | **Commandes** : onglets En attente, Acceptées, Prêtes, Livrées. **Demander le stock** crée la demande du commercial ; **Marquer prête** quand il a la marchandise ; **Livrer** crée la vente. Filtre Agence / En ligne. |
| Crédits qui se terminent | **Échéances** : aujourd'hui, 7 jours ou une période. |
| Mises encaissées | **Recouvrements** : période et commercial. |
| Quantités vendues | **Articles vendus** : période, commercial, export PDF. |
| Ventes changées de commercial | **Transfert ventes**. |
| Données de l'année précédente | **Ancien portefeuille** : crédits, tontine, agence. |
| Régularisation de fin de mois | **Annulation en masse** (Gestionnaire, Administrateur) : prévisualisez, indiquez le motif, puis annulez. |
| Augmenter ou baisser une mise | Fiche vente, section **Restructurer la mise**. |

## 12. Paramètres des ventes

1. Ouvrez **Ventes & Recouvrement > Paramètres des ventes**.
2. La page résume les règles en vigueur : distribution par commande uniquement, réservation des commandes, modes de paiement et paiement mixte, plafond de remise caisse, échange d'un article défectueux, heure limite de clôture. Pour les modifier, cliquez sur **Modifier les paramètres**.
3. **Plafond d'encours par commercial** : saisissez l'identifiant du commercial et le plafond, puis **Enregistrer le plafond**. Au-delà, ses nouvelles ventes à crédit sont refusées. Sans plafond, il n'y a pas de limite. Le stock du commercial n'a pas de seuil : c'est vous qui autorisez ses demandes de stock.
4. Le plafond d'un client dépend de son adhésion : montant fixe pour l'adhésion personnelle, solde de l'adhésion multiplié par le coefficient pour l'adhésion business ou événement.

## 13. Recevoir un versement

1. Ouvrez **Finance & Caisse > Journées des commerciaux**. Choisissez la date. Chaque ligne indique le commercial, l'à verser, le versé et l'écart.
2. Cliquez sur **Voir**. Le détail reprend les encaissements. Si le commercial a signé sa journée sur le téléphone, la fiche affiche **Fin de journée signée** avec le crédit, la tontine, les adhésions, le droit d'entrée tontine, le contrôle terrain et la note. **Recevoir un versement** ouvre le guichet.
3. Au guichet, choisissez le commercial. Le tableau rappelle les jours encore ouverts, du plus ancien au plus récent, avec le crédit, la tontine, les adhésions et le contrôle terrain.
4. Comptez les billets et les pièces : chaque coupure a son image, sa valeur et le nombre. Ajoutez Flooz ou Mixx by Yas seulement avec la référence de la transaction.
5. Cliquez sur **Calculer la ventilation**. L'argent est affecté d'abord au jour le plus ancien, crédit puis tontine puis adhésions. Vous pouvez corriger une ligne avant d'enregistrer. Ce qui dépasse l'attendu devient un avoir du commercial.
6. Cliquez sur **Enregistrer le versement**. Le reçu indique le numéro, le commercial, la ventilation et le total. **Télécharger le PDF** reprend le même contenu.
7. Dans **Versements**, saisissez le code du reçu puis **Vérifier**. S'il est inconnu, le message indique que ce reçu ne provient pas d'Elykia.
8. Pour annuler, cliquez sur **Annuler** et indiquez le motif. Le délai dépend de votre habilitation. Une journée de caisse déjà close ne s'annule que si votre habilitation le permet. Un versement déjà compris dans une remise reçue ne s'annule plus.

## 14. Trésorerie et remises

1. Ouvrez **Finance & Caisse > Trésorerie**. Chaque carte indique un compte de l'agence et son solde : guichet, coffre, Flooz, Mixx by Yas, et les comptes banque.
2. Si un plafond d'espèces est défini et que le guichet le dépasse, un message invite à faire une remise.
3. Pour ajouter une banque, indiquez le nom et la référence, puis cliquez sur **Ajouter le compte**.
4. Pour envoyer des espèces à la banque, choisissez **Versement banque**, le coffre, le compte banque, le montant, le numéro du bordereau et le scan (photo JPEG, PNG ou PDF, 5 Mo au plus), puis **Enregistrer**. Le versement est conservé même si l'archivage du scan prend un moment : **Voir le bordereau** l'ouvre quand même. Un retrait banque ramène l'argent de la banque vers le coffre : la référence est obligatoire. Un virement relie deux autres comptes, avec une référence.
5. Le passage du guichet au coffre se fait par une remise, pas par un virement.
6. Pour compter le guichet ou le coffre, choisissez le compte, saisissez le nombre de chaque coupure et, si le total diffère du solde, le motif. Cliquez sur **Valider le comptage**.
7. Le journal reprend chaque mouvement : date, nature, comptes, montant et référence.
8. Ouvrez **Finance & Caisse > Remises**. Une caisse clôturée apparaît dans **Caisses à réceptionner**, avec les espèces, Flooz et Mixx by Yas attendus. Saisissez les montants recomptés. S'ils diffèrent, indiquez le motif, puis **Réceptionner**.
9. Pour la remise au gestionnaire, cliquez sur **Cette semaine** ou **Ce mois**, ou saisissez les dates. **Calculer** affiche le montant à remettre : les versements en espèces de la période et les caisses déjà réceptionnées, moins les dépenses du guichet qui comptent dans les charges de l'agence. Chaque dépense déduite est listée. **Voir le reçu** ouvre la photo ou le PDF joint. Saisissez le montant compté. S'il diffère, indiquez le motif, puis **Remettre**. La remise reste en attente.
10. Sur la ligne en attente, une autre personne saisit le montant recompté et, s'il diffère, le motif, puis **Réceptionner**. Les espèces passent au coffre.
11. Si la remise a déjà été faite sans saisie préalable, ouvrez **Déclarer une remise reçue**. Indiquez la secrétaire, la période et le montant, puis **Déclarer et réceptionner**.

## 15. Arrêté de caisse

1. Ouvrez **Finance & Caisse > Arrêté de caisse**. Choisissez la date.
2. L'écran indique si la journée est ouverte ou close, le total des caisses déjà arrêtées, et les points du soir : remises de caisse encore à réceptionner, caisses encore ouvertes, espèces encore au guichet.
3. Pour le guichet ou le coffre, saisissez le nombre de chaque coupure. Pour Flooz et Mixx by Yas, saisissez le montant du relevé. Si le total diffère du solde calculé, indiquez le motif, puis **Arrêter cette caisse**.
4. Cliquez sur **Clôturer l'agence**. C'est la même clôture que **Ventes & Recouvrement > Clôture du jour** : les ventes de la date sont figées, et chaque caisse encore ouverte est arrêtée au solde calculé, avec la mention « Arrêtée par la clôture d'agence, non comptée. » Si un point bloque, indiquez le motif : la journée se ferme quand même.
5. Cliquez sur **Télécharger l'arrêté**. Le document reprend chaque caisse (solde calculé, montant compté, note) et, pour chaque commercial, le montant à verser, le montant versé et l'écart.

## 16. Écarts et avoirs

1. Ouvrez **Finance & Caisse > Écarts et avoirs**. Chaque ligne indique le commercial, la date, le reste à décider et le motif déjà saisi.
2. Un avoir du commercial couvre d'abord le manquant le plus ancien. S'il le couvre en entier, la ligne passe à **Décidé**.
3. Pour laisser le versement à plus tard, indiquez la date limite (au plus 30 jours) et le motif, puis **Reporter**. Passé cette date, la ligne revient avec la mention **Report dépassé**.
4. **Imputer l'avoir** utilise l'avoir encore disponible. **Mettre en dette** ouvre une dette de caisse : le motif est obligatoire. **Accorder** solde le manquant : le motif est obligatoire.
5. La liste **Avoirs** montre le solde de chaque commercial. Pour rendre des espèces, indiquez le commercial, le montant, le motif **Fin du contrat du commercial**, une précision, puis **Restituer en espèces**. Le montant sort du guichet. En fin d'année, l'avoir n'est pas rendu : il est imputé sur les dettes du commercial et le reste est conservé pour l'année suivante.

## 17. Dépenses

1. Ouvrez **Finance & Caisse > Dépenses**. La dépense est saisie une fois qu'elle a été payée.
2. Choisissez le type, le montant, la date, le bénéficiaire et le motif. La caisse par défaut est le **Guichet**. Le **Coffre** et la **Banque** se règlent par le gestionnaire.
3. Dans **Réglage du type**, indiquez le budget du mois, le montant à partir duquel la référence du reçu est demandée, et si ce type compte dans les charges de l'agence. Cliquez sur **Enregistrer le type**.
4. Si le montant dépasse le seuil du type, indiquez la **référence du reçu** et joignez la photo ou le PDF (5 Mo au plus), puis **Enregistrer la dépense**. La dépense est conservée même si l'archivage du fichier prend un moment. **Voir le reçu** rouvre ce fichier, y compris après une annulation.
5. Si le total du mois dépasse le budget du type, un message l'indique. La dépense reste enregistrée.
6. Pour annuler une dépense encore payée, indiquez le motif et cliquez sur **Annuler**. Le délai est le même que pour un versement. Une dépense déjà comprise dans une remise reçue ne s'annule plus.
7. Les dépenses du guichet qui comptent dans les charges de l'agence sont déduites quand vous cliquez sur **Calculer** dans **Remises**.

## 18. Vue d'ensemble

1. Ouvrez **Finance & Caisse > Vue d'ensemble**.
2. Le haut de l'écran indique le montant à verser aujourd'hui, le montant déjà versé, les commerciaux encore ouverts, les écarts sans décision et les remises en attente.
3. La liste **Caisses** indique le solde de chaque caisse.
4. La liste **À traiter** commence par le point le plus urgent. Cliquez sur la ligne pour ouvrir l'écran concerné. Si le mois précédent n'est pas clos après le 5, une ligne le signale. Rien n'est bloqué avant la clôture.

## 19. Clôture du mois

1. Ouvrez **Finance & Caisse > Clôture du mois** et choisissez le mois.
2. L'écran liste les points à régler : journées arrêtées, écarts décidés, remises reçues, dépenses du guichet rattachées à une remise reçue. Les avoirs restent disponibles le mois suivant. Le rapport mensuel des commerciaux reste dans **Pilotage**.
3. Indiquez le **solde du relevé bancaire**. S'il diffère du solde banque calculé, indiquez le motif.
4. Cliquez sur **Clôturer le mois**. Une fois le mois clos, aucune saisie de ce mois n'est acceptée.
5. **Télécharger le PDF** et **Télécharger Excel** reprennent le statut, le solde banque, le solde du relevé et la liste des points.
6. Pour rouvrir le mois, indiquez le motif puis cliquez sur **Rouvrir**.

## Clôture de l'exercice

La clôture annuelle s'applique à partir de l'exercice **2027**. Ouvrez **Finance & Caisse > Exercice > Clôture de l'exercice**.

Le bloc **Soldes à traiter avant la clôture** donne la situation du jour : les dettes du personnel ouvertes, les avoirs des commerciaux, les soldes des comptes clients et le nombre de clients archivés. Avec un droit de paie, il ajoute les avances et les prêts en cours. Si une agence de travail est choisie, les montants sont ceux de cette agence.

1. Avant décembre, saisissez les jours fériés dans **Calendrier de l'exercice** : ils fixent le dernier jour ouvré de l'année. Les dimanches sont déjà non ouvrés.
2. À partir du 1er décembre, traitez les points de chaque agence et cliquez sur **Confirmer** pour ceux qui se vérifient à la main (session tontine, inventaire du dernier jour ouvré, avoirs des commerciaux, crédits de plus de 90 jours, commandes en attente, relevés bancaires).
3. Une fois l'année terminée, l'agence peut être close : les douze mois clos, aucun écart sans décision, aucune remise en attente et tous les points bloquants confirmés. Cliquez sur **Clôturer l'agence**.
4. Quand toutes les agences sont closes, cliquez sur **Clôturer l'exercice**, depuis la vue de toute l'entreprise.

La période complémentaire, du 1er au 15 janvier par défaut, sert à finir les rapprochements. Sa date de fin se règle dans **Calendrier de l'exercice**.

Une fois l'exercice clos, aucune écriture de caisse, de vente, de tontine ou de stock datée de l'année n'est acceptée et ses mois ne peuvent plus être rouverts. Une personne autorisée peut rouvrir l'entreprise, puis une agence, en indiquant un motif.

La clôture et la réouverture sont réservées au gestionnaire et à l'administrateur. La clôture d'une agence peut être déléguée au secrétariat.

### Numéros des pièces

À partir de 2027, les versements (`VER`), les dépenses (`DEP`) et les remises au gestionnaire (`RG`) portent l'année, le code de l'agence et un numéro qui repart à 1 chaque 1er janvier, par exemple `VER-2027-LC-000001`. Les pièces déjà émises gardent leur numéro.
