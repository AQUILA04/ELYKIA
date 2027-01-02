# Opérations quotidiennes (Journée comptable, Caisse, Billetage & Clients)

Ce guide décrit l'ensemble des procédures opérationnelles et des gestes de contrôle quotidiens : ouverture et fermeture de la journée comptable, gestion des caisses agents, décompte physique par billetage, suivi de l'opération journalière et réaffectation stratégique des portefeuilles clients.

---

## 1. Gestion de la journée comptable (Menu Opérations > Journée comptable)

La **Journée comptable** est le verrou d'intégrité central d'ELYKIA. Aucune opération financière (décaissement, encaissement, vente, collecte) ne peut être initiée sans qu'une journée comptable ne soit préalablement ouverte.

<!-- CAPTURE À INSÉRER : Écran de gestion de la journée comptable avec date comptable, bouton Ouvrir/Fermer et liste des caisses ouvertes. -->

### A. Cycle d'ouverture et de fermeture
* **Date comptable proposée** : La date affichée correspond à la date du jour système. Elle est verrouillée en lecture seule pour interdire toute antidatation artificielle.
* **Ouverture de la journée** :
  * Si la journée est fermée, le gestionnaire clique sur le bouton bleu **« Ouvrir »**.
  * Le système enregistre l'ouverture et autorise l'initialisation des caisses individuelles.
* **Fermeture de la journée** :
  * En fin de journée d'exploitation, le bouton rouge **« Fermer »** permet de clôturer la journée comptable.
  * **Contrôle préventif bloquant** : L'écran affiche en temps réel la liste des **Caisses Ouvertes** (nom du commercial et heure d'ouverture). Toutes les caisses des agents doivent impérativement être fermées avant de pouvoir clore la journée générale.

| Statut Journée | Bouton Disponible | Condition d'Exécution | Conséquence Système |
|---|---|---|---|
| **Fermée** | **Ouvrir** | Date comptable du jour valide. | Active la possibilité d'ouvrir les caisses individuelles. |
| **Ouverte** | **Fermer** | Aucune caisse agent ne doit rester ouverte dans la table de monitoring. | Fige les écritures comptables du jour. |

---

## 2. Gestion de la caisse agent (Menu Caisse > Ouverture / Fermeture)

Chaque commercial ou caissier au siège doit disposer d'une caisse ouverte pour enregistrer ses opérations de vente et d'encaissement.

* **Accès au module** : Menu latéral **Caisse > Ouverture / Fermeture** (selon vos habilitations de caisse).
* **Fonctionnement unitaire** :
  * L'écran affiche automatiquement l'identifiant de l'agent connecté : `Ouvrir la caisse de l'utilisateur : [username]`.
  * Un clic sur **« Ouvrir Caisse »** attribue un numéro de caisse actif pour la journée en cours.
  * En fin de tournée ou de journée guichet, l'utilisateur revient sur cet écran pour cliquer sur **« Fermer Caisse »**.

---

## 3. Billetage physique des espèces (Menu Caisse > Billetage)

Le **Billetage** permet de réaliser le comptage contradictoire et rigoureux des espèces physiques (billets et pièces de monnaie en Francs CFA) avant tout versement ou clôture.

<!-- CAPTURE À INSÉRER : Grille de billetage avec visuels des coupures de billets et pièces, sous-totaux par ligne et total global. -->

### A. Grille de décomposition des coupures
L'interface présente deux colonnes distinctes avec les reproductions visuelles officielles des billets et pièces de la zone UMOA / BCEAO :

1. **Colonne Billets (Badge B)** :
   * `10 000 FCFA`
   * `5 000 FCFA`
   * `2 000 FCFA`
   * `1 000 FCFA`
   * `500 FCFA`
2. **Colonne Pièces (Badge P)** :
   * `500 FCFA`
   * `250 FCFA`
   * `200 FCFA`
   * `100 FCFA`
   * `50 FCFA`
   * `25 FCFA`
   * `20 FCFA`
   * `10 FCFA`
   * `5 FCFA`

### B. Saisie et calcul instantané
* L'utilisateur saisit uniquement le **nombre d'unités physiques** constatées dans le champ `qté`.
* **Sous-total par ligne** : Dès la frappe, la ligne affiche le montant monétaire calculé (ex : 15 billets de 10 000 FCFA = `150 000 F`).
* **Total Billetage en pied de page** : Un encadré met en évidence la somme totale en FCFA en temps réel.
* Cliquez sur **« Suivant »** pour valider et transmettre le bordereau de billetage aux états financiers.

> **Règle d'or.** Le billetage doit refléter exactement les espèces contenues dans la sacoche ou le tiroir-caisse. Il ne doit jamais être ajusté arbitrairement pour compenser un écart avec les montants du système.

---

## 4. Opération journalière et feuille de route (Menu Finance > Opération Journalière)

Accessible via le menu **Caisse > Opération Journalière**, cette interface permet de superviser l'ensemble des crédits actifs dont les mises sont attendues sur la journée.

* **Indicateurs par ligne** :
  * Nom et prénom du client.
  * Localité / Quartier.
  * **Mise journalière** contractuelle en FCFA.
  * **Reste à payer** global sur le crédit.
* **Actions et documents** :
  * **Détails** : Ouverture de la fiche complète du crédit ciblé.
  * **Saisir des encaissements** : ouvre l'écran **Ventes > Saisir des encaissements** (voir ci-dessous).
  * **Télécharger PDF** : Génération immédiate de la fiche de tournée et de contrôle journalier pour les agents de recouvrement.

### Saisir des encaissements

Accessible via **Ventes > Saisir des encaissements**, cet écran enregistre les montants reçus des clients sur les ventes à crédit en cours.

* **Qui saisit** : le commercial, pour ses propres clients ; le secrétariat, le gestionnaire et l'administrateur, au nom d'un commercial qu'ils choisissent (droit « saisie au nom d'un commercial »).
* **Montant libre** : saisissez le montant réellement reçu, dans la limite du reste à payer. Le bouton **Mise du jour** reprend la mise prévue. Les montants saisis sont conservés quand vous changez de page ou de recherche.
* **Résultat ligne par ligne** : après **Enregistrer les encaissements**, chaque ligne indique **Encaissé** ou **Refusé** avec le motif ; les refus restent listés sous le tableau.
* **Sans réponse du serveur** : les montants sont figés ; renvoyez-les, rien n'est compté deux fois.
* Le billetage et la clôture de la journée se font dans **Finance**.

---

## 5. Portefeuille Clients & Réaffectation de masse (Menu Clients > Liste)

Le module **Clients** regroupe l'annuaire centralisé des clients et prospects, enrichi de contrôles de gestion de portefeuille.

### A. Bandeau KPI du portefeuille
En haut de page, 4 cartes synthétiques donnent une photographie immédiate du portefeuille :
* **Clients enregistrés** : Nombre total de clients actifs enregistrés dans la base (hors fiches supprimées).
* **Crédit en cours** : Nombre de clients détenant actuellement au moins une vente à crédit non soldée.
* **Membres tontine** : Nombre de clients inscrits à au moins un cycle de tontine.
* **Sans crédit ni tontine** : Clients inactifs ou prospects n'ayant aucun engagement financier en cours.

### B. Outils de recherche et filtres
* **Recherche universelle** : Recherche en texte libre par nom, prénom, numéro de téléphone (8 chiffres) ou quartier/localité.
* **Filtre Commercial** : Permet d'isoler en un clic le portefeuille attribué à un commercial spécifique.
* **Export Fiche Client PDF** : Dès qu'un commercial est sélectionné, un bouton de téléchargement permet d'éditer la liste complète de ses clients au format PDF.

---

### C. Réaffectation en masse de portefeuille

Lorsqu'un commercial quitte l'entreprise, change de zone ou qu'un rééquilibrage de tournée est nécessaire, les gestionnaires autorisés peuvent réaffecter plusieurs clients en un seul geste :

<!-- CAPTURE À INSÉRER : Fenêtre modale Changer de commercial avec sélection commercial crédit, commercial tontine et case de transfert des ventes. -->

1. **Sélection des clients** :
   * Cochez les cases individuelles devant les noms des clients souhaités, ou utilisez la case d'en-tête pour sélectionner l'ensemble des lignes de la page.
   * Le bouton d'action contextuelle **« Changer de commercial (N) »** apparaît automatiquement.
2. **Configuration dans la fenêtre modale** :
   * **Commercial crédit** : Choisissez le nouveau commercial responsable du suivi des crédits.
   * **Commercial tontine** : Choisissez le nouveau commercial chargé des collectes de tontine (peut être identique ou différent du commercial crédit).
3. **Option stratégique : Transfert automatique des ventes** :
   * La case à cocher **« Transférer automatiquement les ventes du commercial vers le nouveau commercial »** s'active dès qu'un commercial crédit est sélectionné.
   * **Effet opérationnel** : Si cette case est cochée, l'ensemble des crédits actifs des clients sélectionnés sont automatiquement transférés au nouveau commercial, garantissant la continuité des tournées et la justesse des bilans de passation.
4. **Validation** : Cliquez sur **« Valider »** pour appliquer les réaffectations. L'historique des changements de commercial est intégralement archivé pour audit.

---

### D. Adhésions et plafonds de crédit

Le bloc **Adhésions** apparaît sur la fiche client lorsque les crédits professionnel et événement sont ouverts pour votre organisation. Tant que ce bloc n'est pas affiché, la vente reste un crédit personnel : un seul crédit à la fois, et le montant autorisé dépend du solde du compte.

Lorsque le bloc est affiché, il indique, pour chaque type, le statut, le solde et le plafond de crédit.

<!-- CAPTURE À INSÉRER : Bloc Adhésions de la fiche client avec soldes, plafonds et boutons de souscription. -->

1. **Adhésion personnelle (500)** : le dépôt de 500 FCFA ouvre le crédit personnel, plafonné à **35 000 FCFA**. Un ajout au solde augmente le solde affiché. Le plafond personnel reste 35 000 FCFA.
2. **Adhésion business (2 000)** : le dépôt de 2 000 FCFA devient le solde de départ. Le plafond du crédit professionnel est égal à **6 fois ce solde**. Cette souscription ouvre aussi le crédit personnel (plafond 35 000 FCFA) et le crédit événement, sans autre frais. Le crédit événement démarre avec un solde à 0 : utilisez **Ajouter au solde** pour augmenter son plafond (6 fois le solde).
3. **Adhésion événement (2 000)** : même règle de plafond (6 fois le solde) pour un crédit événement, lorsque cette adhésion n'est pas déjà ouverte.
4. Un client ne peut avoir qu'un crédit ouvert de chaque type à la fois : personnel, professionnel, événement.
5. Les comptes déjà ouverts apparaissent en adhésion personnelle. Le badge **Adhésion business** s'affiche lorsque l'adhésion business est active.
6. Les déclarations Mobile Money en attente figurent sous le bloc. **Valider** applique la souscription ou l'ajout au solde après contrôle du transfert. **Rejeter** écarte la déclaration.

À l'ouverture d'un compte, le dépôt saisi est le solde du compte. Lorsque le bloc **Adhésions** est affiché, ce dépôt est aussi le solde de l'adhésion personnelle et le crédit personnel reste plafonné à 35 000 FCFA.

### E. Validation clients, bascule annuelle et archivage (Menu Clients > Validation & Bascule)

Accessible depuis le module **Clients** (fonctionnalité **Validation & Bascule**), cet écran centralise les règles de qualité des dossiers clients et les opérations de cycle annuel :

1. **Règles de validation et listes de référence** :
   * Définissez l'**âge minimum** (18 ans par défaut), la **longueur minimale du numéro de pièce**, les **préfixes téléphoniques autorisés**, les **valeurs génériques interdites** (noms, prénoms ou professions invalides) et les **types de pièces d'identité** actifs.
   * Choisissez si la **photo de pièce d'identité** et le **renouvellement depuis le web** sont activés, ainsi que le **cycle actif** (par exemple `2027`).
   * Les modifications enregistrées s'appliquent immédiatement sur le web et sont récupérées automatiquement par les téléphones lors de la synchronisation.
2. **Bascule annuelle (passage en Dormant)** :
   * Indiquez le **cycle cible** (ex. `2027`), la **date de coupure**, le choix d'inclure ou non les promoteurs et un **motif** obligatoire, puis cliquez sur **« Lancer la bascule »**.
   * Tous les clients créés avant la date de coupure passent au statut **Dormant** : ils devront être vérifiés et renouvelés avant toute nouvelle opération, tout en gardant leurs encaissements en cours ouverts.
   * Une même bascule ne s'exécute qu'une seule fois par cycle et par agence ; le tableau **Historique des bascules** conserve la date, l'auteur, le motif et le nombre de clients basculés.
3. **Archivage manuel des dormants** :
   * Saisissez une **date de référence** et un **motif**, puis lancez **« Archiver les dormants éligibles »** (ou archivez un client individuellement depuis sa fiche).
   * **Protection des opérations en cours** : tout client ayant encore un crédit ouvert, une commande en attente, une adhésion tontine active ou un solde de compte non nul est automatiquement **exclu de l'archivage** et signalé dans le compte-rendu.

---

## 6. Commandes passées en ligne (Menu Services en ligne > Commandes)

Les commandes passées par les clients depuis l’Espace Client apparaissent dans **Services en ligne** > **Commandes**.

<!-- CAPTURE À INSÉRER : Liste des commandes en ligne avec onglets En attente / Validées / Livrées et barre d’actions groupées. -->

1. Ouvrez **Services en ligne** > **Commandes**.
2. Dans **Recherche**, saisissez un numéro de commande, un nom, un code ou un téléphone, puis cliquez sur la loupe ou appuyez sur Entrée.
3. Dans **Commercial**, choisissez une personne pour n’afficher que ses commandes. **Réinitialiser** efface la recherche et le commercial.
4. La recherche, le commercial et l’onglet restent en place lorsque vous quittez la page et y revenez.
5. Parcourez les onglets **En attente**, **Validées**, **Livrées** et **Autres**.
6. Sur une commande en attente, cliquez sur **Valider**. Pour en traiter plusieurs sur la page, cochez-les puis cliquez sur **Valider la sélection**. Pour toutes les commandes en attente du filtre en cours (recherche et commercial), cliquez sur **Tout valider**. Une confirmation indique le nombre.
7. Pour écarter une commande en attente, cliquez sur **Refuser**. La même action existe pour une sélection : **Refuser la sélection**. La commande passe dans l’onglet **Autres**.
8. Une fois la commande validée et la marchandise chez le commercial, cliquez sur **Marquer comme livrée** : la vente est créée automatiquement et la commande passe à **Livrée**.
9. Sur chaque ligne, cliquez sur **Fiche** pour télécharger la fiche. Le bouton est présent pour une commande en attente, validée, livrée, refusée ou annulée. Dans le détail, le bouton s’appelle **Télécharger la fiche**. Le document reprend l’entreprise, le nom et le prénom du client, son téléphone, son quartier, son adresse, le commercial associé, la date, le statut et les articles avec le montant.
10. Cliquez sur **Demande de stock (en attente)** pour préparer une demande par commercial. Chaque demande regroupe les commandes en ligne en attente de ce commercial qui ne sont pas déjà dans une demande de stock. La fenêtre rappelle les articles et les quantités. Cochez **Pour le mois prochain** si la sortie doit porter sur le mois suivant, puis confirmez.

### Menu Commandes

1. Ouvrez **Commandes**.
2. Sur l'onglet **En attente**, **Tout accepter** accepte toutes les commandes en attente du filtre en cours. Si un commercial est choisi, seules ses commandes sont acceptées. Une confirmation indique le nombre.
3. **Fiche** sur la liste, et **Télécharger la fiche** dans le détail, sont disponibles pour chaque commande, quel que soit son statut.
4. **Demande de stock (en attente)** prépare une demande par commercial. Chaque demande regroupe les commandes en attente de ce commercial qui ne sont pas déjà dans une demande de stock.

---

## 7. Traitement des déclarations de paiements clients Mobile Money (Menu Services en ligne > Paiements)

Le module **Paiements** (sous **Services en ligne**) permet d'arbitrer les déclarations d'encaissement effectuées par les clients depuis l'Espace Client ELYKIA via **Mobile Money** (Mixx by YAS ou Moov Money).

Après un **Valider** ou un **Rejeter**, la déclaration quitte immédiatement la liste des attentes. Pendant le traitement, les boutons de la ligne sont momentanément indisponibles.

<!-- CAPTURE À INSÉRER : Écran de gestion des déclarations de paiement Mobile Money avec onglets Recouvrement crédit et Cotisations tontine, et boutons Valider/Rejeter. -->

### A. Présentation générale et indicateurs
* **Accès au module** : Menu latéral **Services en ligne** > **Paiements**. Si vous ne voyez pas ce menu, vous ne disposez pas des habilitations requises.
* **Barre d'état** : Heure d'actualisation en direct et bouton **« Actualiser »** pour vérifier l'arrivée de nouveaux versements.
* **Compteur dynamique** : Affiche le nombre de déclarations actuellement en attente d'instruction.
* **Visibilité des données** :
  * **Pour un gestionnaire** : Visualisation globale de toutes les déclarations de l'agence, avec affichage du commercial affecté.
  * **Pour un commercial** : Consultation restreinte aux seules déclarations de paiement de son portefeuille clients.

---

### B. Traitement des remboursements de crédit (Onglet Recouvrement crédit)
Cet onglet centralise les règlements d'échéances de vente à crédit.

#### Actions de validation ou de rejet :
1. **Valider** :
   * Après vérification de la réception effective des fonds sur le compte récepteur de l'agence, cliquez sur le bouton vert **« Valider »**. Pendant le traitement, les boutons de la ligne sont momentanément indisponibles.
   * **Conséquences automatiques** : Le paiement est instantanément imputé sur le crédit du client, son solde restant dû diminue, le versement est enregistré dans le journal des recouvrements du commercial et comptabilisé dans les encaissements du jour. La déclaration quitte immédiatement la liste des attentes.
2. **Rejeter** :
   * Si la transaction est introuvable, incorrecte ou frauduleuse, cliquez sur le bouton rouge **« Rejeter »**.
   * Une boîte de dialogue vous demande confirmation avant d'annuler définitivement la déclaration. Une fois confirmé, la ligne disparaît de la liste.

| Information affichée | Description fonctionnelle |
|---|---|
| **Client** | Nom et prénom du client ou son numéro d'identifiant. |
| **Commercial** | Commercial gestionnaire du dossier de crédit. |
| **Crédit** | Numéro du crédit. Cliquer sur le lien bleu `#ID` ouvre directement la fiche 360° du crédit. |
| **Échéance** | Numéro de l'échéance réglée par le client. |
| **Montant** | Somme versée en Francs CFA (affichée en gras). |
| **Téléphone** | Numéro de téléphone Mobile Money utilisé pour le transfert. |
| **Référence** | Numéro de transaction officiel fourni par l'opérateur (Mixx ou Moov). Des pastilles peuvent signaler une **référence différente** de celle lue sur le justificatif, ou un **justificatif déjà utilisé**. |
| **Justificatif** | Bouton **Agrandir** pour ouvrir la capture ou le reçu PDF fourni par le client. |
| **Date** | Date et heure de déclaration du paiement par le client. |

#### Actions de validation ou de rejet :
1. **Consulter le justificatif** : cliquez sur **Agrandir** pour visualiser la preuve avant de décider.
2. **Valider** :
   * Après vérification de la réception effective des fonds sur le compte récepteur de l'agence, cliquez sur le bouton vert **« Valider »**.
   * **Conséquences automatiques** : Le paiement est instantanément imputé sur le crédit du client, son solde restant dû diminue, le versement est enregistré dans le journal des recouvrements du commercial et comptabilisé dans les encaissements du jour.
3. **Rejeter** :
   * Si la transaction est introuvable, incorrecte ou frauduleuse, cliquez sur le bouton rouge **« Rejeter »**.
   * Une boîte de dialogue vous demande confirmation avant d'annuler définitivement la déclaration.

---

### C. Traitement des cotisations tontine (Onglet Cotisations tontine)
Cet onglet regroupe les cotisations d'épargne rotative versées en ligne par les adhérents de la tontine, y compris le **premier paiement** déclaré par un nouveau membre qui s’est inscrit depuis l’Espace Client.

#### Décision gestionnaire :
* **Consulter le justificatif** : cliquez sur **Agrandir** avant de décider.
* **Valider** : Valide l'encaissement, crédite la cagnotte du membre dans la session active, applique la règle de déduction de la part société selon le barème paramétré et met à jour l'état d'avancement de son carnet d'épargne. La cotisation quitte immédiatement la liste des attentes.
* **Rejeter** : Rejette la déclaration après confirmation ; la ligne disparaît ensuite de la liste et le client est alerté.

| Information affichée | Description fonctionnelle |
|---|---|
| **Client** | Nom et identifiant du membre souscripteur. |
| **Commercial tontine** | Commercial responsable du suivi de la tontine pour ce secteur. |
| **Membre** | Numéro d'adhésion officiel tontine (`#ID`). |
| **Montant** | Montant cotisé en Francs CFA. |
| **Téléphone & Référence** | Coordonnées de l'émetteur et identifiant de transaction opérateur. Des pastilles peuvent signaler une **référence différente** ou un **justificatif déjà utilisé**. |
| **Justificatif** | Bouton **Agrandir** pour ouvrir la capture ou le reçu PDF. |
| **Date** | Date et heure de l'opération. |

---

## 8. Centre de notifications et suivi des alertes

ELYKIA intègre un système d'alerte multicanal pour avertir immédiatement les équipes des événements requérant une attention rapide.

<!-- CAPTURE À INSÉRER : Centre de notifications avec cloche dans la barre supérieure, badge de notifications non lues et liste chronologique des événements. -->

### A. Cloche de notification (Barre de navigation supérieure)
* **Pastille numérique rouge** : Indique en temps réel le nombre exact de notifications en attente de traitement.
* **Menu déroulant instantané** : Un clic sur la cloche ouvre une fenêtre contextuelle présentant les dernières alertes groupées par date.
* **Raccourci direct** : Cliquer sur une notification la marque automatiquement comme lue et vous redirige directement sur l'écran opérationnel concerné (ex: détail d'une commande client, déclaration de paiement correspondante avec mise en surbrillance de la ligne).
* **Lien complet** : Le lien en bas de volet **« Voir toutes les notifications »** ouvre la page dédiée.

### B. Page dédiée du centre de notifications

1. Ouvrez la page via **« Voir toutes les notifications »** (cloche) ou le menu correspondant.
2. En haut de page, les indicateurs **Total** et **Non lues** résument le volume d’alertes.
3. Cliquez sur **« Tout lire »** pour marquer toutes les alertes affichées comme lues.
4. Cliquez sur **« Actualiser »** pour recharger la liste sans quitter la page.
5. Les alertes sont regroupées par date. Cliquez sur une ligne pour l’ouvrir (elle est marquée lue) et accéder à l’écran concerné.

**Types d’alertes :**
* **Paiement** : déclaration de remboursement de crédit initiée en ligne par un client.
* **Cotisation tontine** : déclaration de cotisation d’épargne par un membre.
* **Commande** : nouvelle réservation ou précommande d’article soumise par un client.
* **Rattrapage** : régularisation de versement de rattrapage sur un mois antérieur.


