# Guide Utilisateur - Profil Commercial

_Ce document est une compilation de la documentation pour impression._

\newpage

# Guide Commercial

Ce guide présente les parcours de terrain disponibles sur le web et, dans sa dernière partie, sur l’application mobile. Votre interface montre uniquement les actions correspondant à vos droits : l’absence d’un bouton de validation, d’export ou de réaffectation est normale si l’habilitation n’est pas attribuée.

<!-- CAPTURE À INSÉRER : Menu d’un commercial avec Clients, Stock Commercial, Ventes, Tontines et Rapport Journalier. -->

## Votre cycle de travail

| Moment | Module | Objectif |
|---|---|---|
| Préparer le portefeuille | Clients | Créer et mettre à jour les informations client. |
| Obtenir les articles | Stock Commercial | Créer une demande de sortie et suivre sa livraison. |
| Distribuer et suivre | Ventes | Créer une vente, suivre son statut et encaisser les mises. |
| Collecter l’épargne | Tontines | Inscrire, collecter, suivre la progression et préparer la livraison. |
| Relire un ancien dossier | Ancien portefeuille | Consulter les membres, crédits et ventes comptant que vous avez suivis, sans nouvelle saisie. |
| Rendre compte | Caisse, Rapport Journalier | Contrôler les versements et les opérations de la période. |
| Suivre vos dettes | Dettes | Consulter vos positions marchandise et caisse, et leur règlement. |
| Traiter une disparité | Écarts de carnet | Accepter pour recaler la tontine sur le carnet, ou rejeter le constat. |

Suivez les pages [Clients et comptes](clients_accounts.md), [Stock](stock.md), [Dettes](debts.md), [Écarts de carnet](ecarts_carnet.md), [Ventes et commandes](sales_orders.md), [Tontines](tontine.md) et [Application mobile](mobile_app.md).


\newpage



---

# Clients et comptes (Répertoire, Enrôlement & Suivi)

Le module **Clients** est le socle de l'ensemble des opérations commerciales et financières d'ELYKIA. Il centralise les données d'identité, les coordonnées géographiques, les pièces justificatives, les affectations commerciales ainsi que l'historique complet des crédits et de la tontine.

---

## 1. Rechercher et consulter la clientèle (Menu Clients > Liste)

Accessible via le menu latéral gauche **Clients**, la vue liste fournit un accès direct à l'ensemble du portefeuille.

<!-- CAPTURE À INSÉRER : Liste web des clients avec la barre de recherche, le filtre commercial, les KPI et les boutons d'action. -->

### A. Outils de filtrage et recherche
* **Recherche instantanée** : Saisissez un nom, un prénom, un numéro de téléphone (8 chiffres) ou un nom de localité dans le champ de recherche, puis appuyez sur Entrée ou cliquez sur la loupe.
* **Sélecteur de commercial** : Permet d'isoler en un clic le portefeuille géré par un commercial précis.
* **Origine** : Les pastilles **Tous** / **Espace client** permettent d'afficher uniquement les clients qui se sont inscrits eux-mêmes depuis l'application Espace Client. Dans le tableau, ces clients portent le badge violet **Espace client** à côté de leur nom.
* **Persistance de navigation** : La recherche, le commercial sélectionné, l'origine et la pagination sont conservés dans l'état de l'application lorsque vous ouvrez une fiche client et revenez à la liste.
* **Fiche Client PDF** : Dès qu'un commercial est filtré, le bouton **« Fiche Client PDF »** devient actif pour générer le document imprimable de son portefeuille clients.

### B. Indicateurs du bandeau supérieur
Quatre cartes KPIs résument la dynamique du portefeuille affiché :
1. **Clients enregistrés** : Nombre total de clients actifs (hors dossiers supprimés).
2. **Crédit en cours** : Nombre de clients ayant au moins une vente à crédit active en cours de remboursement.
3. **Membres tontine** : Nombre de clients souscripteurs d'un cycle d'épargne tontine.
4. **Sans crédit ni tontine** : Prospects ou clients n'ayant aucun engagement financier actif.

---

## 2. Enrôlement d'un nouveau client (Bouton + Ajouter)

Pour créer un nouveau client, cliquez sur le bouton bleu **« + Ajouter »** en haut à droite de la liste. Le formulaire est structuré en 7 sections normées :

<!-- CAPTURE À INSÉRER : Formulaire d'ajout client montrant l'envoi de la photo de profil, la saisie d'identité, la pièce justificative et les commerciaux. -->

### Section 1 : Identité
* **Photo de profil** :
  * Cliquez sur l'icône de l'appareil photo pour téléverser une photo d'identité (format JPG ou PNG, recadrage carré recommandé).
  * La photo est automatiquement convertie et enregistrée en base de données. Un bouton permet de la retirer ou de la remplacer si besoin.
* **Nom & Prénom** *(Obligatoires)* : Identité civile du client.
* **Adresse** *(Obligatoire)* : Adresse physique de résidence ou de commerce.
* **Numéro de téléphone** *(Obligatoire)* : Numéro principal du client (exactement 8 chiffres requis selon la numérotation nationale).

### Section 2 : Pièce d'identité
* **Type de pièce** *(Obligatoire)* : Sélection parmi les formats d'identification légaux autorisés :
  * `Carte d'électeur (CENI)`
  * `Passport`
  * `Carte nationale d'identité (ID Card)`
  * `Carte e-ID / Numéro d'Identification Unique (NIU)`
  * `Permis de conduire (Driver License)`
* **Numéro de pièce** *(Obligatoire)* : Numéro officiel d'enregistrement de la pièce d'identité.
* **Document numérisé (Fichier)** : Téléversement du scan ou de la photo de la pièce d'identité (formats acceptés : PDF, JPEG, PNG).

### Section 3 : Informations personnelles
* **Date de naissance** *(Obligatoire)* :
  * **Contrôle d'âge minimum (16 ans)** : L'application vérifie automatiquement que le client est âgé d'au moins 16 ans révolus à la date du jour. Une date inférieure à 16 ans bloque la validation avec le message d'alerte `Âge minimum 16 ans`.
* **Occupation** *(Obligatoire)* : Profession ou activité génératrice de revenus du client (ex: commerçante, couturière, artisan, etc.).
* **Localité** *(Obligatoire)* : Sélection avec autocomplétion intelligente parmi le référentiel des localités et quartiers enregistrés dans ELYKIA.

### Section 4 : Personne à contacter (Garant / Proche)
* **Nom complet** : Identité de la personne de confiance à contacter en cas d'injoignabilité.
* **Téléphone & Adresse** : Coordonnées de contact du garant.

### Section 5 : Géolocalisation
* **Mode Automatique GPS** : Cliquez sur le bouton **« Obtenir la position GPS »** pour capturer automatiquement les coordonnées géographiques actuelles depuis le navigateur ou l'appareil.
* **Mode Saisie Manuelle** : Activez l'interrupteur à bascule pour saisir directement la `Latitude` et la `Longitude` (utile pour les enregistrements a posteriori au bureau).

### Section 6 : Commerciaux associés
L'application sépare strictement les responsabilités commerciales pour une traçabilité optimale :
* **Commercial crédit** *(Obligatoire)* : Commercial chargé du recouvrement des crédits et de la distribution des articles.
* **Commercial tontine** *(Obligatoire)* : Commercial chargé des collectes de cotisations d'épargne.
* **Commercial agence** : Commercial référent rattaché à l'agence.

### Section 7 : Type & Compte
* **Type de client** *(Obligatoire)* : Choix entre `Client` (client final bénéficiaire) ou `Commercial` (compte interne pour un commercial).
* **Compte associé & Solde initial** :
  * **Numéro de compte** : Généré automatiquement par le système.
  * **Solde initial en FCFA** *(Obligatoire)* : Dépôt d'ouverture, entre **500 FCFA** et **2 000 000 FCFA**. Ce montant est le solde du compte. Lorsque le bloc **Adhésions** est affiché sur la fiche, il devient aussi le solde de l'adhésion personnelle, et le crédit personnel reste plafonné à **35 000 FCFA**.

Cliquez sur **« Enregistrer »** pour créer le dossier client.

---

## 3. Consultation détaillée du client (Fiche client 360°)

En cliquant sur le nom d'un client dans la liste, vous accédez à sa **Fiche Client Détaillée**, structurée pour offrir une vue à 360 degrés de sa solvabilité :

<!-- CAPTURE À INSÉRER : Fiche client détaillée avec panneau d'identité, indicateurs financiers d'achats et onglets Achats / Historiques / En Attente. -->

### A. Synthèse d'en-tête
* **Informations de profil** : Nom, téléphone, adresse, profession, numéro de compte et lien vers le commercial référent.
* **Badge « Inscrit via l'Espace client »** : Affiché sous le nom lorsque le client a créé son dossier depuis l'application Espace Client.
* **Indicateurs financiers en temps réel** :
  * **Achats en cours** : Nombre de crédits actifs.
  * **Montant total de l'achat en cours** (FCFA).
  * **Montant total dû à date** (FCFA) : Montant théorique qui devrait être remboursé selon le calendrier d'échéances.
  * **Montant total payé à date** (FCFA) : Somme réelle des remboursements déjà perçus.
  * **Achats terminés** : Nombre de crédits entièrement soldés avec succès.
  * **Achats en retard** : Nombre de crédits en défaut de paiement.

Lorsque le bloc **Adhésions** est affiché, il liste chaque type ouvert (personnel, business, événement) avec son statut, son solde et son plafond de crédit. Le crédit personnel est plafonné à 35 000 FCFA. Le crédit professionnel et le crédit événement sont plafonnés à 6 fois le solde du type correspondant. Sans ce bloc, un seul crédit personnel est possible et le montant autorisé dépend du solde du compte.

### B. Les 3 Onglets chronologiques d'opérations
1. **Onglet « Achats »** : Liste détaillée des crédits actuellement en cours de remboursement, avec la référence, les articles associés, la mise journalière, le montant total et le reste à payer.
2. **Onglet « Historiques »** : Archives de l'ensemble des crédits soldés (entièrement remboursés) ou annulés dans le passé, permettant d'apprécier la ponctualité historique du client.
3. **Onglet « En Attente »** : Dossiers de vente créés ou validés par la gestion en attente de démarrage ou de livraison de marchandise.

---

## 4. Réaffectation en masse de portefeuille

Lorsque les tournées sont réorganisées, les gestionnaires peuvent transférer un groupe de clients vers un nouveau commercial :

1. Cochez les cases des clients concernés dans la liste.
2. Cliquez sur le bouton d'action **« Changer de commercial (N) »**.
3. Sélectionnez le nouveau **Commercial crédit** et/ou le nouveau **Commercial tontine**.
4. **Transfert automatique des ventes** : Cochez la case *« Transférer automatiquement les ventes du commercial vers le nouveau commercial »* pour que tous les crédits en cours suivent instantanément le client chez le nouvel agent.
5. Validez l'opération.

---

## 5. Gestion des comptes financiers (Menu Comptes)

Le sous-menu **Comptes** offre une vue d’ensemble des comptes rattachés aux clients :

1. La liste affiche pour chaque compte : le numéro, le titulaire, le solde et le statut.
2. Cliquez sur **Voir** : un panneau s’ouvre à droite avec le détail (client, n° compte, solde, statut) et les actions possibles (activer / désactiver / modifier).
3. Fermez le panneau avec **Fermer** pour revenir à la liste.

### Créer un compte

1. Cliquez sur **Ajouter** (ou l’action équivalente) pour ouvrir le formulaire de création de compte.
2. Recherchez et sélectionnez le **client** : seuls les clients déjà validés apparaissent dans la liste. Un client encore en attente de validation d’inscription n’est pas proposé.
3. Si le client n’apparaît pas, validez d’abord son inscription depuis **Services en ligne > Inscriptions**, puis revenez créer le compte.
4. Renseignez le numéro de compte et le solde initial, puis enregistrez.
5. Si ce client a déjà un compte, l'enregistrement est refusé. Le message indique son nom et le numéro du compte déjà ouvert.



\newpage



---

# Stock commercial (Demandes, Suivi Mensuel & Retours)

Le **Stock Commercial** représente la marchandise physique effectivement confiée à un agent commercial pour réaliser ses ventes sur le terrain. L'agent est personnellement et financièrement comptable des articles mis à sa disposition jusqu'à leur vente enregistrée ou leur réintégration au magasin central.

---

## 1. Demander du stock au magasin (Menu Stock Commercial > Demandes Sortie)

Pour s'approvisionner, le commercial ou son responsable initie une **Demande de sortie stock**.

Sous le titre de **Demandes Sortie**, **Stock** et **Retours**, le sélecteur **Crédit** / **Tontine** affiche soit le stock des ventes, soit le stock des livraisons tontine. Cliquez sur le choix voulu avant de créer une demande, de consulter le stock ou d'enregistrer un retour.

<!-- CAPTURE À INSÉRER : Formulaire Nouvelle demande de sortie stock avec sélection des articles, quantités et bouton d'envoi. -->

### A. Création de la demande (Bouton + Nouvelle demande)
1. Dans le menu latéral gauche, ouvrez **Stock Commercial > Demandes Sortie** et cliquez sur le bouton bleu **« + Nouvelle demande »** (si ce bouton n'apparaît pas, vous ne disposez pas des habilitations requises). En tant que commercial, vous visualisez uniquement vos propres demandes ; en tant que gestionnaire, vous avez la visibilité sur l'ensemble des commerciaux de l'agence.
2. Sélectionnez le commercial destinataire (pré-rempli à votre nom pour un commercial).
3. Ajoutez les articles souhaités dans la grille et indiquez pour chacun la quantité requise.
4. Cliquez sur **« Enregistrer »**.
5. Sur la liste, cliquez sur **« Voir »** : la référence s'affiche en haut, avec les articles et les quantités. **« Télécharger »** enregistre la fiche de cette demande.

Pour une demande **Tontine** saisie à la main : si le réseau coupe pendant l'enregistrement, renvoyez la même demande. Elle n'est pas créée une seconde fois. Si une demande identique (mêmes articles et mêmes quantités) est encore **En attente** ou **Validée** et a été créée il y a moins de cinq minutes, l'enregistrement est refusé et le message indique la référence déjà créée. Une demande **Annulée** ou **Refusée** n'empêche pas d'en créer une nouvelle. Une quantité différente, ou d'autres articles, restent possibles.

### B. Cycle de vie de la demande
* **Statut En attente (Créée)** :
  * La demande est enregistrée et transmise pour arbitrage.
  * Tant qu'elle n'est pas validée, le commercial ou le gestionnaire peut la **Modifier** (icône crayon) ou l'**Annuler** (icône croix rouge).
  * Le gestionnaire peut la **Valider** (icône coche verte) ou la **Refuser**.
* **Statut Validée** :
  * Le gestionnaire a autorisé la sortie. La demande est transmise au magasin dépôt.
  * Les articles sont physiquement préparés par le magasinier.
* **Statut Livrée** :
  * Le magasinier remet la marchandise au commercial et clique sur **« Livrer »**.
  * **Effet immédiat** : Les articles sont instantanément crédités dans le **Stock Mensuel** du commercial. La date et l'heure de remise physique sont figées.

---

## 2. Stock commercial mensuel (Menu Stock Commercial > Stock)

Le menu **Stock Commercial > Stock** ouvre le stock du mois. Un gestionnaire voit toute l'équipe ; un commercial arrive directement sur **sa fiche**.

La première fois, une **visite guidée** présente l'écran. Le bouton **Visite guidée** la relance. Le lien **Ancienne présentation**, en haut de l'écran, ouvre l'ancien tableau de bord par panneaux mensuels ; un lien **Nouvelle présentation** permet d'y revenir.

<!-- CAPTURE À INSÉRER : vue équipe du stock commercial avec les deux flux et le tableau par commercial. -->

### A. Vue équipe
* **Mois** : les flèches ‹ › passent au mois précédent ou suivant. Le mois en cours indique dans combien de jours il est clôturé. Les mois passés remplacent l'ancien bouton **Historique**.
* **Crédit / Tontine** : bascule entre le stock crédit (mensuel) et le stock tontine (annuel, voir plus bas).
* **Commercial** et **filtres** : **Avec stock restant**, **Avec dette**, **Recouvrement < 50 %**.
* **Mois clôturés à régulariser** : un bandeau orange liste les mois passés dont un reste n'est ni vendu, ni retourné, ni transformé en dette. Un clic ouvre la régularisation (section C).
* **Deux flux** :
  * **Marchandise** : pris = vendu + retourné + en dette + restant (en valeur de vente).
  * **Argent** : total dû (vendu + dette + restant) − recouvré = **reste à recouvrer**. Le recouvré compte les encaissements des ventes et la dette marchandise déjà réglée.
* **Une ligne par commercial**, triée par reste à recouvrer. Cliquez sur une ligne pour ouvrir la fiche.

### B. Fiche d'un commercial
* **En-tête** : commercial et mois, taux de recouvrement, boutons commercial précédent / suivant, **Ventes liées**, **Régularisation** (mois passé avec un reste ou une dette), **Voir la dette**, **Télécharger le rapport** (PDF).
* **Flux Marchandise** (en quantités) et **Argent** (en valeur) du commercial.
* **Articles** : par défaut, seuls les articles **À suivre** (avec un reste ou une dette) sont affichés ; **Tous** montre aussi les articles entièrement vendus. Le champ de recherche filtre par nom.
* **Détail ›** ouvre le panneau de l'article :
  * **Mouvements** : entrées, ventes et retours, avec les quantités avant / après ;
  * **Ventes** : date, crédit, client, quantité, prix moyen (PMP) et montant de chaque vente ;
  * **Valorisation** : total vendu du stock, somme des ventes valorisées, et un contrôle **Concordant** ou **Écart à expliquer**.
* **Ventes liées** ouvre le panneau des crédits qui ont débité ce stock (rattrapages compris) : montant, montant imputé au stock, **payé**, **reste client**, statut. Les filtres **En cours** / **Soldées** et la recherche (client ou référence) aident à retrouver une vente. L'encart vert **Concordant** confirme que le stock vendu correspond aux ventes imputées ; en cas d'écart, il passe en orange avec le montant.

Le lien « stock source » du détail d'un crédit ouvre directement la fiche, panneau **Ventes liées** ouvert.

### C. Régulariser un mois clôturé
Après la fin du mois, ce qui reste chez le commercial doit être **retourné au magasin** ou **transformé en dette**. Ouvrez **Régularisation** depuis la fiche, ou un mois du bandeau orange de la vue équipe.

1. **Cycle du mois** : cinq étapes (sorties magasin, ventes et retours, clôture, régularisation du reste, dette soldée). L'étape en cours est en orange.
2. **Reste à régulariser** : chaque article restant, valorisé au prix moyen de vente arrondi au franc supérieur. C'est le montant de la future dette.
3. Choisissez :
   * **Enregistrer un retour en magasin** : ouvre le retour sur mois antérieur, commercial et mois déjà choisis. Le retour n'est plus possible une fois la dette constituée.
   * **Constituer la dette** (profil « gestion des dettes ») : les quantités restantes passent en **Dette**. Une seule dette par mois et par commercial.
4. **Dette marchandise** : montant, réglé, reste à payer. Pour enregistrer un règlement, choisissez **Espèces**, **Avoir (surplus)** (le montant disponible est affiché) ou **Abandon** (motif obligatoire), indiquez le montant (paiement partiel possible), puis **Valider le règlement**.
5. **Annuler la dette** n'est proposé que tant qu'aucun règlement n'est enregistré.

### D. Les dettes
Voir la page dédiée [Vos dettes](debts.md).

---

## 3. Retours de marchandise au magasin (Menu Stock Commercial > Retours)

Lorsqu'un commercial souhaite réintégrer un article invendu, défectueux ou faire une fin de tournée, il crée une opération de retour dans **Stock Commercial > Retours**.

### A. Déclaration du retour (Bouton + Nouveau retour)
1. Cliquez sur le bouton bleu **« + Nouveau retour »**.
2. Sélectionnez le commercial, l'article et la quantité à restituer.
3. Renseignez obligatoirement le **motif du retour** (invendu, emballage détérioré, demande du client annulée).
4. Enregistrez. Le retour passe au statut **En attente**.

### B. Réception magasin
* Le magasinier vérifie l'état physique de l'article au dépôt.
* Dès que le magasinier clique sur **« Réceptionner »**, le statut bascule à **Réceptionné**.
* **Impact comptable immédiat** : Le stock commercial de l'agent est automatiquement déchargé de la quantité retournée, et le stock central du magasin est réapprovisionné.

---

## 4. Retour de stock antérieur (Bouton Retour stock antérieur)

Pour les situations où des articles confiés lors d'un mois civil antérieur doivent être restitués plusieurs semaines après la clôture du mois d'origine :
* Le bouton **« Retour stock antérieur »** (accessible sous réserve de disposer des habilitations requises) permet d'enregistrer un retour rattaché spécifiquement au mois d'origine de la dotation.
* Cela garantit que les bilans mensuels d'ouverture et de clôture ne subissent aucun décalage d'imputation comptable.



\newpage



---

# Guide des Ventes, Crédits, Recouvrements et Commandes

Le module **Ventes** et le module **Commandes** constituent le moteur commercial de la plateforme ELYKIA. Ils permettent d'enregistrer des ventes au comptant ou à crédit, de suivre le remboursement quotidien des contrats, de gérer les retards et les échéances, d'organiser les réaffectations de dossiers entre commerciaux, de régulariser des ventes de rattrapage et de transformer les réservations clients en ventes effectives.

> [!NOTE]
> **Visibilité selon votre profil d'utilisateur** :
> - **En tant que commercial** : vous visualisez exclusivement vos propres ventes, vos clients rattachés et les articles présents dans votre stock commercial.
> - **En tant que gestionnaire ou responsable d'agence** : vous avez accès à l'ensemble des ventes de l'agence avec la possibilité de filtrer sur n'importe quel commercial.
> - **Habilitations** : si certaines fonctionnalités, boutons ou indicateurs décrits dans ce manuel ne s'affichent pas sur votre écran, c'est que vous ne disposez pas des habilitations nécessaires (contactez votre administrateur).

---

## 1. Vue d'ensemble de la navigation commerciale

Le menu latéral gauche vous donne accès aux espaces de vente selon vos attributions :

| Menu / Écran | Ce que vous y trouvez | Utilisation au quotidien |
|---|---|---|
| **Ventes > Liste** | Le tableau de bord principal des ventes, la recherche multicritères, le suivi des statuts, la fusion de crédits et les réaffectations. | Suivre les contrats en cours, valider les dossiers, enregistrer les encaissements ou réassigner des portefeuilles. |
| **Ventes > Ancien portefeuille** | Les crédits et les ventes comptant en agence que vous avez suivis. | Relire une passation et vos encaissements, sans enregistrer de nouveau recouvrement. |
| **Ventes > Retards** | La liste des crédits présentant des impayés (délais dépassés ou échéances dues). | Prioriser les visites de relance, consigner les contrôles terrain et clôturer les dossiers compromis. |
| **Ventes > Échéances** | Le calendrier des montants attendus aujourd'hui, cette semaine ou sur une date précise. | Anticiper les rentrées de fonds et préparer les tournées quotidiennes. |
| **Ventes > Recouvrements** | Le journal chronologique de tous les encaissements perçus. | Contrôler la traçabilité des règlements et rectifier d'éventuelles erreurs de saisie. |
| **Ventes > Transfert Ventes** | Le rapport de passation de portefeuilles entre commerciaux. | Auditer les transferts de contrats entre un commercial cédant et un commercial repreneur. |
| **Ventes > Rattrapages** | L'outil de régularisation de ventes passées. | Enregistrer des ventes historiques adossées à d'anciens stocks résiduels sans toucher au stock central actuel. |
| **Ventes > Articles** | Le tableau récapitulatif des volumes vendus par article et par commercial. | Analyser les performances de vente sur une période donnée (jour, semaine, mois). |
| **Commandes** | Le registre des précommandes et réservations clients. | Traiter les demandes d'achat des clients et les convertir en ventes réelles en un clic. |

---

## 2. Tableau de bord des ventes (Menu Ventes > Liste des ventes)

L'écran principal rassemble la totalité des opérations de vente de votre périmètre.

### Les indicateurs financiers de vente
En haut de page, les cartes synthétiques vous présentent la situation financière sur la période choisie :
- **Total Ventes** : Nombre d'opérations de vente enregistrées.
- **Montant Total** : Valeur totale cumulée des contrats signés (en FCFA).
- **Montant Encaissé** : Somme des acomptes initiaux et de l'ensemble des mises journalières perçues.
- **Solde Restant** : Montant global qui reste à recouvrer.
- **Taux de Recouvrement** : Pourcentage financier recouvré (`Montant Encaissé / Montant Total`).

### Filtres temporels et recherche avancée
1. **Filtres de période rapides** :
   - `Aujourd'hui` : Ventes du jour.
   - `Cette semaine` : Ventes du lundi au dimanche en cours.
   - `Ce mois` : Ventes depuis le premier jour du mois civil.
   - `Personnalisée` : Choix libre d'une date de début et d'une date de fin.
2. **Recherche rapide** : Tapez directement une référence de contrat ou le nom d'un client.
3. **Recherche avancée multicritères** :
   - Mot-clé général (nom client, référence contrat ou référence de rattrapage).
   - Type de client (particulier, entreprise).
   - Type de vente (Crédit ou Comptant).
   - Statut du contrat (Enregistré, Validé, En cours, Soldé).
   - Commercial (pour un gestionnaire, sélection du commercial à auditer).

### Indicateurs visuels d'échéance (Pastilles colorées)
Chaque ligne de vente affiche une pastille colorée indiquant le nombre de jours restants avant l'échéance :
- 🟢 **Vert** : Plus de 5 jours restants avant la fin du contrat (situation normale).
- 🟡 **Orange** : Moins de 5 jours restants (alerte échéance imminente).
- 🔴 **Rouge** : 0 jour restant ou date d'échéance dépassée (retard contractuel).

### Les étapes de vie d'un contrat de vente
Une vente progresse selon des étapes claires garantissant la sécurité des marchandises et des fonds :

| Statut du contrat | Ce que cela signifie | Actions disponibles |
|---|---|---|
| **Enregistré** | La vente vient d'être saisie. La marchandise n'est pas encore sortie du stock. | - **Valider** : Approuve le contrat de vente.<br>- **Modifier** : Corrige les articles, acomptes ou informations client.<br>- **Supprimer** : Annule la saisie erronée. |
| **Validé** | Le contrat est approuvé administrativement. Les articles sont prêts à être remis au client. | - **Démarrer** : Confirme la remise physique des articles au client et déstocke automatiquement le matériel du stock du commercial.<br>- **Détails** : Ouvre la fiche complète du dossier. |
| **En cours** | La marchandise a été livrée, le crédit est actif et en cours de remboursement. | - **Encaisser** : Ouvre directement la fenêtre de paiement pour saisir une mise quotidienne (avec rappel du reliquat disponible).<br>- **Modifier la mise** : Réajuste le montant journalier convenu.<br>- **Détails** : Consultation 360°. |
| **Soldé** | Le client a remboursé la totalité de son crédit. Le solde restant dû est à zéro. | - **Consulter** : Historique complet, date de clôture effective et archivage. Les dossiers soldés ne sont plus modifiables. |

### Actions groupées : Réaffectation et Fusion de crédits
- **Changer de commercial en lot** :
  1. Cochez les cases des ventes en cours que vous souhaitez réaffecter (les dossiers déjà soldés ne sont pas sélectionnables).
  2. Cliquez sur **Changer le commercial**.
  3. Sélectionnez le nouveau commercial dans la liste déroulante.
  4. Validez : l'ensemble des contrats cochés est transféré au nouveau commercial en une seule opération.
- **Fusionner plusieurs crédits** :
  1. Cliquez sur le bouton **Fusionner**.
  2. Sélectionnez le commercial concerné.
  3. Choisissez entre **2 et 10 crédits en cours** appartenant à ce commercial pour un même client.
  4. Cliquez sur **Confirmer la fusion**.
  5. Le système consolide les soldes restants et les articles en un contrat unique avec une nouvelle référence, puis clôture proprement les anciens dossiers.

---

## 3. Enregistrer une nouvelle vente (Bouton Nouvelle vente)

Pour créer une vente, cliquez sur le bouton bleu **« + Nouvelle vente »** en haut à droite (ou depuis le menu **Ventes > Nouvelle vente**).

### Choisir entre Vente à Crédit et Vente au Comptant

| Critère | Vente à Crédit | Vente au Comptant |
|---|---|---|
| **Commercial responsable** | **Obligatoire**. En tant que commercial, votre nom est automatiquement renseigné. En tant que gestionnaire, vous choisissez le commercial qui portera la vente. | Non requis. La vente est une opération directe en boutique. |
| **Choix du client** | La liste propose les clients déjà rattachés au commercial sélectionné. | Recherche universelle parmi l'ensemble des clients de l'agence. |
| **Articles et stock disponible** | Les articles sont déduits du **Stock Commercial** de l'agent. Seuls les articles que le commercial a effectivement en sa possession peuvent être vendus. | Les articles sont pris dans le stock du magasin. Une fois la vente enregistrée, ces quantités ne peuvent plus être vendues une seconde fois. Le magasin remet ensuite la marchandise. |
| **Montant de la vente** | Le montant suit le tarif du crédit, à l'unité. | Le montant suit le tarif du comptant. Sur chaque ligne, la liste **Offre** permet de vendre à l'unité, au gros, au demi-gros ou selon une offre libre (par exemple 3 pour 250). Le total de la ligne est le prix de l'offre multiplié par le nombre choisi. Le même article peut figurer deux fois si les offres diffèrent. |
| **Paiement et échéances** | Saisie d'une avance initiale facultative, calcul automatique du solde restant dû, de la mise journalière et de la date de fin prévue. | Le client paie tout de suite au comptoir. La vente reste **En attente de livraison** jusqu'à la remise des articles, puis passe à **Clôturé**. |
| **Usage du crédit** | Sans le bloc **Adhésions**, un seul crédit personnel. Lorsque plusieurs adhésions sont actives, choix **Personnel**, **Professionnel** ou **Événement**. Un seul crédit ouvert par type. | Sans objet. |

### Remise d'une vente au comptant

Le client doit déjà être rattaché à un commercial.

1. Enregistrez la vente. Le client paie au comptoir. Si l'impression du reçu est activée, le ticket s'affiche tout de suite et indique que la marchandise se retire au magasin.
2. Dans la liste des ventes, la ligne affiche **En attente de livraison**. Vous pouvez ouvrir **Détails**, ou **Annuler** tant que le magasin n'a pas remis les articles.
3. Lorsque le magasin a remis les articles, la vente passe à **Clôturé**.
4. **Annuler** avant cette remise retire l'argent de la caisse : remboursez le client. La marchandise reste au magasin. Après la remise, la vente ne s'annule plus.

### Reçu de caisse et impression immédiate
Si l'impression immédiate est activée dans votre agence :
1. Dès que vous enregistrez la vente, une fenêtre affiche l'aperçu du ticket de caisse thermique (format 80 mm).
2. Le reçu détaille : l'en-tête ELYKIA, la référence unique du contrat, le nom et téléphone du client, le nom du commercial, la liste des articles et des quantités, le montant total, l'acompte versé, le solde restant et la mise journalière convenue.
3. Cliquez sur **Imprimer** pour sortir le ticket destiné au client.

---

## 4. Fiche détaillée 360° d'un crédit

En ouvrant un crédit, vous accédez à un dossier complet regroupant l'ensemble des aspects contractuels, financiers et logistiques. Dans l'historique des paiements, chaque mise concernée indique le **reliquat généré** et/ou le **reliquat utilisé**, ce qui permet de rapprocher la mise imputée au crédit des espèces réellement encaissées :

### 1. Jauge de progression du remboursement
- Barre graphique indiquant le pourcentage remboursé à date.
- Rappel du montant déjà payé par rapport au montant total du contrat.
- Décompte du montant restant dû et du nombre de jours contractuels restants.
- Date de début et date de fin prévue (ou date de fin effective si le crédit est soldé).

### 2. Indicateurs financiers du contrat
- **Montant Total** : Valeur totale de la vente en FCFA.
- **Déjà Payé** : Somme de l'acompte initial et des règlements journaliers perçus.
- **Restant Dû** : Montant net qui reste à percevoir. Sous ce montant, la ligne **Reste effectif chez le client** indique ce que le client doit encore réellement payer une fois son reliquat déduit (Restant dû − Reliquat, jamais en dessous de 0).
- **Mise Journalière** : Somme quotidienne attendue selon le contrat.

### 3. Informations sur le client et reliquat
- Nom, prénom, pièce d'identité, téléphone et adresse.
- Lien direct vers sa fiche client complète.
- **Affichage du Reliquat** : Le solde disponible en reliquat chez ce client apparaît en vert s'il est positif. Cela permet de savoir immédiatement si le client possède un avoir qui peut être utilisé pour régler sa mise.

### 4. Commercial responsable et historique des transferts
- Nom du commercial actuellement en charge du dossier.
- Bouton **Modifier** : Permet à un responsable de réassigner ce crédit à un autre commercial.
- **Lien vers le stock source** : Permet de retrouver en un clic le lot mensuel d'origine duquel proviennent les articles livrés.
- **Historique des transferts** : Frise chronologique retraçant tous les changements de commercial intervenus sur ce contrat (date, ancien commercial, nouveau commercial, solde restant au moment de la passation).

### 5. Consentement numérique et Contrôle terrain
- **Codes de consentement** : Affiche les codes de confirmation générés lors des opérations mobiles pour garantir l'accord du client.
- **Contrôle terrain** : Si un chef de recouvrement a inspecté le carnet du client, cette section affiche le montant système, le montant noté sur le carnet papier, l'écart éventuel, le statut (🟢 **Conforme** ou 🔴 **Disparité**) ainsi que les observations de l'auditeur.

### 6. Articles livrés
Tableau listant chaque article avec sa désignation, sa catégorie et la quantité livrée. Le montant total du crédit reste affiché au-dessus du tableau.

### 7. Situation de recouvrement et compteurs de retard
Un bandeau évalue la ponctualité des règlements du client :
- 🟢 *À jour — aucun retard* (0 jour de retard).
- 🟡 *Léger retard de paiement* (1 à 5 jours de retard).
- 🔴 *Retard significatif* (plus de 5 jours de retard).
- **Les 4 compteurs de contrôle** :
  1. *Jours écoulés* : Nombre de jours passés depuis la signature.
  2. *Jours payés* : Nombre de jours de mise effectivement couverts par les paiements du client.
  3. *Jours de retard* : Différence entre les jours écoulés et les jours payés.
  4. *Jours restants* : Nombre de jours restant avant l'échéance finale.

### 8. Historique des paiements et droit d'annulation
Chaque mise encaissée apparaît dans la liste chronologique avec sa date, son heure, la référence du reçu et le nom du commercial qui a perçu l'argent.
- Un badge indique si le montant correspond à la **Mise normale** ou à une **Mise spéciale** (paiement partiel ou avance de plusieurs jours).
- Lorsqu'une mise crée ou consomme un avoir client, la ligne précise **Reliquat généré** et/ou **Reliquat utilisé**. Ces montants expliquent l'écart éventuel entre la mise imputée au crédit et les espèces réellement encaissées.
- En cas d'erreur de saisie, un utilisateur habilité peut cliquer sur **Annuler** : le système demande confirmation et corrige immédiatement le solde du crédit ainsi que le journal de caisse.

### 9. Historique des changements de mise
Si la mise quotidienne a été renégociée, un tableau consigne chaque modification : ancienne mise $\rightarrow$ nouvelle mise, solde restant à ce moment-là, auteur et date du changement.

---

## 5. Gestion des impayés et retards (Menu Ventes > Retards)

L'écran **Retards** est l'outil principal de pilotage pour le chef de recouvrement et le gestionnaire :
- **Indicateurs clés** : Nombre total de dossiers en retard, nombre de délais dépassés, nombre d'échéances du jour et montants financiers correspondants.
- **Filtres de travail** : Filtrage par commercial, par mois, par quartier/localité et par type de retard (délai expiré ou échéance du jour).
- **Clôture exceptionnelle** : Permet de solder administrativement un crédit irrécouvrable en consignant le motif.
- **Saisie de contrôle terrain** : Permet au chef de recouvrement d'enregistrer directement le montant constaté sur le carnet du client.
- **Export PDF** : Génère une feuille de route pour la tournée de recouvrement avec les adresses, numéros de téléphone et montants exigibles.

---

## 6. Calendrier des échéances (Menu Ventes > Échéances)

Le sous-menu **Échéances** permet d'anticiper les règlements attendus :
- Visualisation des échéances du jour, de la semaine ou d'une date choisie sur calendrier.
- Filtre par commercial pour mesurer la charge d'encaissement de chaque collaborateur.

---

## 7. Journal des recouvrements (Menu Ventes > Recouvrements)

Le sous-menu **Recouvrements** est le registre des encaissements de crédits :
- Il présente la totalité des versements perçus jour après jour.
- Vous pouvez filtrer par plage de dates (*du ... au ...*) et par commercial.
- Pour chaque ligne, vous retrouvez la référence, le client, le commercial, le montant versé et l'heure exacte.
- Les profils autorisés peuvent annuler un encaissement erroné avec recalcul instantané des soldes.

### Encaissements à distance par Mobile Money
Vos clients ont également la faculté de régler leurs échéances sans attendre votre passage grâce à l'Espace Client ELYKIA :
- Le client effectue son transfert vers le numéro Mobile Money (Mixx by YAS ou Moov Money) attribué à son commercial référent.
- Il déclare son règlement sur son portail en indiquant le numéro de transaction opérateur.
- La soumission parvient instantanément dans le menu latéral gauche **Paiements clients** où elle est rattachée au commercial responsable du dossier.
- Dès la validation de la déclaration, l'échéance du crédit est automatiquement soldée et le montant s'ajoute à vos recouvrements du jour.

---

## 8. Rapport de transfert des ventes (Menu Ventes > Transferts)

Le rapport de passation permet de suivre avec précision les mouvements de portefeuille :
- Filtres par commercial cédant, commercial repreneur et période.
- Statistiques globales : nombre de dossiers transférés, valeur totale des contrats, montants déjà payés et soldes restants transférés.
- Sélecteur de paires : permet de cliquer sur une passation spécifique (par exemple *Commercial A $\rightarrow$ Commercial B*) pour afficher le détail des dossiers concernés.
- **Règle d'exactitude** : Si un contrat a changé de main plusieurs fois sur la période, il n'est comptabilisé qu'une seule fois, sur son transfert le plus récent, pour éviter tout double comptage.

---

## 9. Rattrapage de ventes antérieures (Menu Ventes > Rattrapage)

Cette procédure exceptionnelle est réservée aux régularisations :
1. Elle permet d'enregistrer une vente réalisée dans le passé sans impacter le stock physique actuel du magasin central.
2. Déroulement en 3 étapes :
   - Sélection du commercial et choix de son **stock résiduel archivé**.
   - Sélection des articles et quantités vendus à l'époque dans ce lot.
   - Sélection du client, saisie de l'acompte éventuel et validation de l'échéancier.
3. Les ventes de rattrapage reçoivent une référence distinctive pour faciliter leur suivi comptable.

---

## 10. Rapport des articles vendus (Menu Ventes > Articles)

Cet écran regroupe les ventes par article et par commercial.

1. Ouvrez le menu **Ventes**, puis **Articles**.
2. Choisissez la période : **Ce jour**, **Cette semaine**, **Ce mois** ou **Personnalisé** (dates **Du** et **Au**).
3. Pour limiter la liste à une personne, choisissez-la dans **Commercial**. **Tous les commerciaux** affiche l’ensemble.
4. Le bandeau **Montant total** indique le montant de toutes les ventes correspondant à ces filtres, y compris celles des autres pages.
5. Chaque ligne affiche l’article, le commercial et la **Quantité totale**.
6. Cliquez sur **Télécharger** pour obtenir le PDF de la même sélection : les articles, les quantités et le montant total y figurent.

Le téléchargement porte sur un mois au plus.

---

## 11. Gestion des commandes clients (Menu Commandes)

Le module **Commandes** gère les précommandes et réservations avant leur contractualisation définitive. Les commandes passées depuis l’Espace Client portent le badge **En ligne** ; elles sont aussi listées dans **Services en ligne** > **Commandes**.

### Le tableau de bord des commandes
Les commandes sont réparties selon leur avancement :
- **En attente** : Nouvelles demandes enregistrées nécessitant une confirmation.
- **Validées** : Commandes confirmées, prêtes à être livrées / transformées en vente.
- **Livrées** : Commandes converties en ventes.
- **Autres** : Demandes refusées ou annulées.

1. Dans **Recherche**, saisissez un numéro de commande, un nom, un code ou un téléphone, puis cliquez sur la loupe ou appuyez sur Entrée.
2. La recherche et l’onglet en cours restent affichés lorsque vous quittez la page et y revenez.
3. **Réinitialiser** efface la recherche et ramène la première page.

### Traitement d'une commande
1. **Créer une commande** : Cliquez sur **Créer une commande**, sélectionnez le client et ajoutez les articles souhaités avec leurs quantités.
2. **Accepter** : sur une commande en attente, cliquez sur **Accepter**. Pour plusieurs commandes de la page, cochez-les puis cliquez sur **Accepter la sélection**. Pour toutes les commandes en attente de la liste, cliquez sur **Tout accepter**. Une confirmation indique le nombre.
3. **Annuler** : le bouton **Annuler** apparaît sur une commande que vous avez créée, ou qui a été créée pour vous. La commande passe dans l’onglet **Autres**.
4. **Vendre** : sur une commande validée, transformez-la en vente. La vente est créée automatiquement et la commande passe à **Livrée**.
5. **Fiche** : sur chaque ligne, cliquez sur **Fiche** pour télécharger la fiche de la commande. Le bouton est présent pour une commande en attente, validée, livrée, refusée ou annulée.
6. Ouvrez la commande, puis cliquez sur **Télécharger la fiche**. Le document reprend l’entreprise, le nom et le prénom du client, son téléphone, son quartier, son adresse, le commercial associé, la date, le statut, les articles, les quantités et le montant total.
7. **Demande de stock (en attente)** prépare une demande de stock pour toutes les commandes en attente qui ne sont pas déjà dans une demande. La fenêtre rappelle les articles et les quantités. Cochez **Pour le mois prochain** si la sortie doit porter sur le mois suivant, puis confirmez.
8. Sur **Services en ligne** > **Commandes**, **Fiche** et **Télécharger la fiche** fonctionnent de la même façon. **Demande de stock (en attente)** ne reprend alors que les commandes en ligne en attente.

---

## 12. Ancien portefeuille (Menu Ventes > Ancien portefeuille)

Après un transfert, le contrat quitte votre liste des ventes en cours. Vous pouvez relire la situation au moment de la passation et les encaissements enregistrés à votre nom.

1. Ouvrez **Ventes**, puis **Ancien portefeuille**. Le compteur **Dossiers affichés** indique le nombre de dossiers de l'onglet ouvert.
2. Onglet **Crédit** : chaque ligne affiche la référence, le client, la date de passation, le montant et le reste dû figés à ce moment-là, puis le total de vos recouvrements.
3. Cliquez sur **Voir** pour le détail de vos recouvrements (date, référence, montant).
4. Onglet **Agence** : les ventes comptant enregistrées à votre nom, regroupées par client, lorsque vous ne suivez plus ce client pour les opérations en agence.
5. Cet écran ne propose pas d'encaissement. Les nouveaux recouvrements se saisissent sur les ventes que vous suivez actuellement.



\newpage



---

# Guide Tontines

Le module **Tontines** gère l'épargne collective et les cotisations annuelles des clients ELYKIA. Il permet d'inscrire des membres, de suivre leurs versements quotidiens sur un cycle annuel de 10 mois (de février à novembre), de vérifier la conformité de leurs carnets physiques, d'effectuer des contrôles sur le terrain, d'organiser la remise des articles de fin d'année et d'assurer l'archivage propre des campagnes passées.

> [!NOTE]
> **Visibilité selon votre profil d'utilisateur** :
> - **En tant que commercial** : vous accédez exclusivement aux membres, cotisations et livraisons de votre propre portefeuille.
> - **En tant que gestionnaire ou responsable d'agence** : vous bénéficiez d'une vision d'ensemble sur toute l'agence et pouvez filtrer les données pour chaque commercial.
> - **Habilitations** : si certaines actions, boutons ou indicateurs décrits dans ce guide ne s'affichent pas sur votre écran, c'est que vous ne disposez pas des droits d'accès correspondants.

---

## 1. Vue d'ensemble de la navigation

Le menu **Tontines** propose quatre espaces de travail adaptés au déroulement de la campagne :

| Menu / Écran | Ce que vous y trouvez | Utilisation au quotidien |
|---|---|---|
| **Tontines > Liste** | Le tableau de bord de la session active, les indicateurs d'épargne, la liste des membres et les outils de vérification. | Inscrire de nouveaux membres, suivre les adhésions, vérifier les carnets et consulter la progression. |
| **Tontines > Ancien portefeuille** | Les membres que vous avez suivis et les collectes enregistrées à votre nom. | Relire un dossier après un changement de commercial, sans enregistrer de nouvelle collecte. |
| **Tontines > Collectes** | Le journal chronologique de l'ensemble des cotisations enregistrées. | Contrôler les versements perçus, rechercher un paiement par période ou par commercial. |
| **Tontines > Livraison** | Le suivi des commandes de marchandises de fin d'année. | Suivre les colis à préparer, valider les livraisons et confirmer la remise aux membres. |
| **Tontines > Pilotage livraisons** | Le manque à demander pour un jour de livraison. | Préparer la demande de sortie du jour, pour votre portefeuille. |
| **Tontines > Archives collectes** | L'historique des campagnes annuelles clôturées. | Consulter et télécharger les récapitulatifs PDF par commercial et par quartier des années antérieures. |

---

## 2. Tableau de bord de la session

L'écran principal de la liste vous donne une vue synthétique sur la campagne en cours.

### Les indicateurs clés de la campagne
En haut de l'écran, les cartes récapitulatives vous informent en temps réel sur la santé de la tontine.
- **Membres Actifs** : Nombre d'adhérents inscrits cette année. Lorsqu'un commercial est choisi, seuls les membres qui lui sont associés actuellement sont comptés.
- **Montant Total Collecté** : Sans commercial choisi, somme des cotisations des membres de la session. Avec un commercial choisi, somme des collectes enregistrées à son nom, y compris pour des membres transférés ensuite.
- **Revenu Total (Part Société)** : Part société de ces mêmes collectes.
- **En Attente de Livraison** : Nombre de membres encore associés qui attendent leurs articles de fin d'année (avec le nombre de colis déjà livrés).
- **Contribution Moyenne** : Montant moyen épargné par membre encore associé.
- **Collectes à la livraison** : Montants perçus lors de la délivrance des articles. Avec un commercial choisi, seules ses collectes de livraison sont additionnées.

Sous les filtres, le bouton **Voir l'historique** ouvre les membres transférés et les collectes enregistrées au nom du commercial choisi. La liste principale reste celle des membres encore associés.

### Session en cours vs Sessions antérieures
- **Session en cours (Active)** : La campagne annuelle est ouverte. Toutes les opérations quotidiennes (inscriptions, cotisations, ajustements de mise, vérifications de carnet) sont accessibles.
- **Sessions passées (Historiques)** : Permet de consulter les campagnes précédentes en mode consultation seule. Un bandeau d'information rappelle que les modifications y sont désactivées. Le bouton **« Session actuelle »** vous ramène immédiatement à l'année en cours.
- **Comparaison pluriannuelle** : Le bouton **Comparer** vous permet de sélectionner de 2 à 5 années pour observer l'évolution du nombre d'adhérents et des montants collectés.

### Téléchargements et exports PDF
La barre d'outils propose des exports prêts à imprimer :
- **Export des membres par commercial** : Génère un document récapitulant les coordonnées, la mise journalière et le total cotisé pour le portefeuille choisi.
- **Export des vérifications de carnets** : Produit la liste des carnets déjà vérifiés ou en attente de vérification, idéal pour organiser les tournées de contrôle.

### Vérifier les carnets en masse
Pour les utilisateurs habilités à viser les carnets physiques :
1. Cochez les cases des membres dont vous avez inspecté les carnets.
2. Cliquez sur le bouton **Vérifier la sélection** dans la barre d'actions groupées.
3. Confirmez l'opération : la date, l'heure et votre nom sont automatiquement enregistrés sur chacun des dossiers cochés.

### Inscrire un nouveau membre
- **Inscription individuelle** : Cliquez sur **Ajouter un Membre**, sélectionnez le client dans la liste, indiquez le montant de sa mise journalière (par exemple 500 ou 1 000 FCFA), ajoutez si besoin une observation dans **Notes**, puis enregistrez. La note est conservée sur la fiche du membre, avec la première période de mise.
- **Inscriptions multiples** : En début de campagne, le bouton **Ajout Multiple** permet d'enrôler rapidement plusieurs adhérents à la chaîne.
- **Auto-inscription Espace Client** : Les clients peuvent aussi rejoindre la session depuis l’application **Espace Client** (écran **Mes tontines** → **Rejoindre la session**). Leur premier paiement Mobile Money éventuel apparaît dans **Paiements clients** > **Cotisations tontine** pour validation.
- **Commercial tontine obligatoire** : Le client doit avoir un **commercial tontine** sur sa fiche pour être inscrit. Sinon, le message « Le client n'a pas de commercial tontine associé : impossible d'enregistrer l'adhésion. » s'affiche : renseignez d'abord le commercial tontine du client, puis recommencez.
- **Rapport journalier** : Chaque adhésion, y compris une auto-inscription depuis l’Espace Client, est comptée dans la case **Tontine Adhésions** du rapport journalier du commercial tontine du client.

---

## 3. Trouver rapidement un membre

La barre de recherche et de filtres vous permet de cibler des dossiers précis. Vos filtres restent en place si vous quittez la page puis y revenez, jusqu'à ce que vous cliquiez sur **Effacer**.

- **Par texte** : Tapez le nom, prénom, numéro de téléphone ou code du client.
- **Par commercial** : Sélectionnez un commercial dans la liste déroulante. La liste montre les membres qui lui sont associés actuellement. Le montant collecté additionne les collectes enregistrées à son nom. Le bouton **Voir l'historique** ouvre les membres transférés. Pour un commercial, votre secteur est pré-sélectionné.
- **Par statut de livraison** : Filtrez les membres en cours de session, ceux dont la livraison est en attente, validée ou déjà terminée.
- **Par état du carnet** : Affichez uniquement les membres dont le carnet est vérifié ou ceux restant à contrôler.
- **Par origine** : Choisissez **Espace client** pour ne voir que les membres qui se sont inscrits eux-mêmes depuis l'application Espace Client, ou **Personnel** pour ceux inscrits par l'agence. Dans la liste, ces auto-inscrits portent le badge violet **Espace client** sous leur nom.
- **Badge Déjà contrôlé** : dans la colonne **Carnet**, à côté de l'état de vérification. Il apparaît lorsqu'un contrôle de carnet terrain a déjà été enregistré pour ce membre.

---

## 4. Fiche détaillée d'un membre

En cliquant sur un membre, vous ouvrez sa fiche complète à 360°, véritable dossier de suivi pour toute la durée de la campagne.

### 1. En-tête du dossier et statut du carnet
- Rappel du nom, du code client et du commercial assigné.
- **Badge « Inscrit via l'Espace client »** : Affiché à côté du statut du carnet lorsque le membre a rejoint la session depuis l'application Espace Client.
- **Badge d'état du carnet** :
  - 🟢 **Carnet vérifié** : Indique la date, l'heure et le nom de l'agent qui a certifié le carnet.
  - ⚪ **Carnet non vérifié** : Indique que le carnet physique n'a pas encore été visé.
- **Badge Déjà contrôlé** : affiché à côté de l'état du carnet lorsqu'un contrôle de carnet terrain a déjà été enregistré pour ce membre.
- **Bouton Vérifier / Annuler la vérification** : Permet à un utilisateur habilité d'apposer ou de retirer la certification du carnet en un clic.
- **Bouton Télécharger** : Génère une attestation PDF complète des cotisations du membre.
- **Bouton Contrôle terrain** : Permet au chef de recouvrement de consigner un audit contradictoire.

### 2. Situation financière du membre
Quatre indicateurs résument sa position :
- **Total Contribué** : Montant brut total de ses cotisations depuis le début de la session.
- **Solde Disponible** : Somme réellement utilisable pour choisir les marchandises de fin d'année (après déduction de la part société).
- **Part Société (Payé / Dû)** : Montant de la cotisation société versée par rapport au montant théorique attendu. Le montant dû se calcule selon les mois validés et les jours entamés. Si le montant versé est insuffisant, l'indicateur apparaît en orange.
- **Collectes à la livraison** : Montants additionnels encaissés au moment de la livraison.

### Réajuster la part société
Le bouton **Réajuster la part société** (en-tête de la fiche) corrige la part société quand les collectes mal enregistrées donnent un montant différent de celui attendu par l'entreprise. Il est visible pour les commerciaux, les gestionnaires, le chef de recouvrement et les administrateurs, tant que le membre n'est pas livré et qu'il a des cotisations.
- La fenêtre affiche le **total cotisé** (hors collectes à la livraison), la **part société du système**, le **total disponible**, puis le **total disponible réel après saisie** dès que le montant est tapé.
- Saisissez la **part société réelle de toute l'année** et, si besoin, une note d'observation.
- Montant **égal** à la part en place : rien ne change, la part est marquée **Validée**.
- Montant **différent** : il remplace le calcul de l'application. Le **Solde Disponible** et le plafond de la commande en attente sont recalculés tout de suite. Les collectes qui suivent ne modifient plus cette part.
- La part ne peut pas dépasser le total cotisé hors collectes à la livraison. Ces collectes restent exclues de la part société.
- Le chef de recouvrement est prioritaire : après sa validation ou sa correction, la saisie d'un commercial est refusée. Une commande en attente qui dépasse le nouveau plafond repasse **En attente** et doit être réduite avant la remise.
- Un membre déjà livré est en lecture seule.
- Le réajustement se règle par session, dans **Paramètres de la session** (tableau de bord tontine) : **Obligatoire**, **Facultatif** ou **Aucun**. Le réglage reste modifiable après la clôture, mais plus une fois la session terminée.
  - **Obligatoire** : **Commande de tontine** ou **Livraison fin d'année** ouvre d'abord la fenêtre de part société si elle n'est ni validée ni corrigée ; sans saisie, la fenêtre de commande se ferme. La part est enregistrée avec la commande.
  - **Facultatif** : le bouton est disponible sur la fiche et dans la fenêtre de commande, sans être imposé.
  - **Aucun** : le bouton est caché et aucune saisie n'est acceptée ; les parts déjà saisies restent appliquées.
- L'indicateur **Part Société** affiche **Validée** ou **Corrigée**, avec la mention du chef de recouvrement lorsque c'est lui qui a statué.
- La section **Historique de la part société** liste chaque saisie : date, auteur, écran d'origine, résultat, part **calculée** par l'application, part **avant** la saisie, montant **saisi**, part **retenue**, solde après et commentaire.
- Les administrateurs peuvent cliquer sur **Revenir au calcul automatique** dans la fenêtre de la fiche membre : la saisie est retirée et l'application reprend son calcul.
- Les KPI de part société (par période et par commercial) intègrent l'écart des parts réajustées, à la date de la saisie.

### 3. Répartition des cotisations par commercial
Si le membre a cotisé auprès de plusieurs commerciaux au cours de l'année (remplacement de tournée, déménagement de quartier), une grille affiche pour chaque commercial :
- Son nom et ses initiales.
- Le nombre de fois où il a encaissé pour ce membre.
- Le total perçu.
- Un badge **Actuel** met en avant le commercial officiellement affecté au dossier aujourd'hui.

### 4. Contrôle terrain contradictoire
Lorsqu'un chef de recouvrement contrôle le carnet au domicile du client, un volet dédié compare les deux sources :
- **Total système** : Somme enregistrée dans l'application sur les mois audités.
- **Total carnet** : Montant écrit de la main du commercial sur le carnet papier.
- **Écart constaté** : Différence entre le système et le carnet.
- **Statut** : 🟢 **Conforme** (aucun écart) ou 🔴 **Disparité** (différence constatée).
- Date, nom du contrôleur, remarques éventuelles et décomposition mois par mois pour localiser précisément tout écart.

Après l'enregistrement, le badge **Déjà contrôlé** s'affiche sur la fiche et dans la liste. Si l'agence a activé la vérification automatique du carnet, le badge **Carnet vérifié** s'applique en même temps. Si ce réglage est désactivé, seul le contrôle est enregistré et l'état de vérification du carnet ne change pas.

### 5. Progression sur les 10 mois (Février à Novembre)
Le cycle annuel de tontine compte exactement 10 mois d'épargne. Chaque mois nécessite **31 jours de mise** pour être considéré comme validé :
- Une grille présente les 10 mois de l'année (*Février, Mars, Avril, Mai, Juin, Juillet, Août, Septembre, Octobre, Novembre*).
- **Mois validé** : Pastille verte cochée dès que les 31 jours de cotisation sont atteints.
- **Mois en cours** : Jauge animée montrant l'avancement exact (ex. `21/31 j`).
- **Mois à venir** : Mois futurs en attente.

### 6. Synthèse des collectes et pastilles journalières
Un tableau liste chaque mois. Le mois le plus récent est en haut. Les mois plus anciens suivent, jusqu'à février.
- Le nombre de cotisations et le montant total en FCFA.
- **Des pastilles numérotées** : Chaque pastille représente un jour complet de mise acquis par le membre, calculé d'après sa mise journalière en vigueur.

### 7. Historique des changements de mise
Si la mise quotidienne du membre est modifiée en cours d'année (par exemple de 500 à 1 000 FCFA), un tableau retrace chaque période : date de début, date de fin éventuelle, montant de la mise, statut en cours ou clôturé, date d'enregistrement et **Note**.

Pour modifier la mise et garder une trace de la demande du membre :
1. Sur la fiche du membre, cliquez sur **Modifier**.
2. Dans la fenêtre **Modifier la mise du membre**, saisissez le nouveau **Montant de la mise**.
3. Choisissez la **Portée de la modification** : *Mois en cours et futurs*, *Mois futurs uniquement* ou *Rétroactif (tout recalculer)*.
4. Dans **Notes**, écrivez l'observation à conserver (par exemple les articles visés : riz, huile, sucrerie).
5. Cliquez sur **Mettre à jour**.

La note apparaît sur la ligne de la nouvelle période dans **Historique des montants de mise**. Les notes des périodes précédentes restent affichées sur leur ligne. La dernière note saisie est aussi rappelée en haut de la section, sous **Note actuelle**. Si vous laissez **Notes** vide, la note déjà enregistrée est conservée.

### 8. Enregistrer une cotisation
Deux boutons vous permettent d'enregistrer des versements :
- **Enregistrer une Collecte** : pour un encaissement réalisé le jour même, pendant que la session est ouverte.
- **Collecte de rattrapage** : pour une cotisation d'un jour antérieur qui n'avait pas pu être saisie à temps. Ce bouton reste disponible après la clôture de la session. Vous choisissez une date déjà passée, comprise dans la session, confirmez la mise applicable à ce moment-là, et visualisez immédiatement l'effet sur le solde et les mois validés avant de confirmer.

### 9. Annulation d'une collecte
En cas d'erreur de saisie, les utilisateurs habilités peuvent annuler une ligne de collecte directement dans l'historique. Les collectes les plus récentes sont en haut de la liste. Après confirmation, l'application recalcule automatiquement le total épargné, le solde disponible, la part société et les compteurs de jours.

### Cotisations à distance par Mobile Money
Les membres peuvent également cotiser en toute autonomie depuis leur Espace Client ELYKIA :
- Le membre effectue son transfert vers le numéro Mobile Money attribué à son commercial tontine référent.
- La déclaration est transmise dans le menu latéral gauche **Paiements clients**, puis onglet **Cotisations tontine**.
- Après validation du paiement, la cotisation s'enregistre sur la session active du membre et son compteur de jours cotisés progresse immédiatement.

---

## 5. Livraisons de fin d'année

Les membres choisissent leurs marchandises pendant la campagne ouverte. La remise en mains propres se fait après la clôture de la session.

### Le cycle d'une livraison

```mermaid
flowchart LR
    A[Session ouverte ou clôturée] -->|Commande| B[Choix des articles : stock tontine ou catalogue]
    B -->|Validation administrative| C[Commande validée]
    C -->|Session clôturée puis Livrer| D[Livraison terminée]
    A -->|Session clôturée : Livraison directe| D
```

1. **Enregistrer une commande** :
   - Un membre sans commande a le bouton **Commande de tontine** tant que la session est ouverte, puis **Livraison fin d'année** une fois la session clôturée. La commande reste possible après la clôture, jusqu'à la fin de la session.
   - Après la clôture, les boutons **Valider la Livraison** et **Livrer** n'apparaissent que si le membre a réellement une commande.
   - Quand le réajustement de la part société est **Obligatoire** pour la session et que la part n'est ni validée ni corrigée, la fenêtre de part société s'ouvre d'abord. Touchez **Enregistrer et continuer**. Si vous annulez, la fenêtre de commande se ferme. **Réajuster la part société** reste aussi disponible pendant le choix des articles (modes Obligatoire et Facultatif) : le **Solde disponible** et le **Solde prévisionnel** se mettent à jour tout de suite, et la part part avec la commande.
   - La fenêtre affiche le **Solde disponible** (déjà encaissé) et le **Solde prévisionnel** (estimation de fin d'année si chaque mois est cotisé en entier). Le panier ne peut pas dépasser ce prévisionnel : le **Reste au plafond** passe en dessous de zéro et l'enregistrement est refusé. S'il dépasse le **Solde disponible**, la commande peut quand même être enregistrée. Le complément de solde se saisit sur le téléphone, à la création de la commande ou à la remise. Un montant supérieur au manque reste dans le solde, sans part société.
   - Choisissez la source des articles : **Catalogue général** (pas besoin que le commercial ait déjà du stock tontine) ou **Stock tontine de** son commercial. Le stock affiche, pour chaque article, **Disponible**, **Réservé** (déjà commandé par d'autres membres pas encore livrés) et **Libre**, à titre indicatif. **Ajouter** met l'article dans la commande ; une commande ne sort rien du stock, seule la remise le décompte.
   - Pour chaque article, la liste **Offre** propose l'unité, le gros, le demi-gros lorsqu'il existe, et les offres libres de la fiche (par exemple 3 unités pour 250). Le montant retenu est le prix de l'offre, pas un prix unitaire recalculé.
   - Si les articles choisis coûtent moins que le solde déjà encaissé, la différence reste conservée comme **Solde non utilisé** au profit du client.
   - Sous le panier, **Date de livraison (obligatoire)** fixe le jour de remise convenu avec le membre. Le jour choisi est aujourd'hui ou un jour à venir. Sans cette date, la commande ne s'enregistre pas.
   - Le dossier passe au statut **En attente**.
   - Une confirmation propose de **télécharger le reçu**. Le document reprend la référence, la membre, les articles, les quantités et le montant total. Un code discret en bas du reçu permet de le vérifier plus tard dans Elykia.
   - Sur la fiche, **Télécharger le reçu** ressort le même document. Après une réduction du panier, la même proposition s'affiche.

   - **Livraison directe** (session clôturée seulement) : la fenêtre s'ouvre sur le **Stock tontine** du commercial. **Livraison directe** enregistre, valide et remet la commande en une seule fois : le stock est décompté et le reliquat versé sur le compte du client. Le bouton n'est actif que si tous les articles viennent de ce stock, dans la limite de la quantité **Disponible**, et si le **Solde disponible** couvre le total ; sinon la raison s'affiche sous le panier et seule **Enregistrer la commande** reste possible.

2. **Modifier la commande** :
   - Tant que la commande n'est pas livrée et que la session n'est pas terminée, **Modifier la commande** rouvre la fenêtre avec les articles déjà commandés (offre et quantité reprises).
   - Ajoutez des articles du stock tontine ou du catalogue, changez les quantités ou la date prévue, puis **Enregistrer les modifications**. Le total ne peut pas dépasser le plafond (le plus grand du solde prévisionnel et du solde disponible).
   - **Appliquer les prix du catalogue** remplace, dans la fenêtre, le prix de chaque ligne par le prix actuel du catalogue. Une confirmation liste les lignes qui changent (ancien prix, nouveau prix). Rien n'est enregistré tant que vous ne cliquez pas sur **Enregistrer**. Le bouton est inactif quand toutes les lignes ont déjà le prix du catalogue. Sur le téléphone, ce sont les prix du catalogue enregistrés sur l'appareil.
   - Si la commande est déjà dans une demande de stock, un message l'annonce avant l'enregistrement. Quand la demande ne contient que cette commande, elle est annulée. Quand elle regroupe d'autres commandes, seule celle-ci en sort et les autres restent. Une demande déjà livrée ne change pas. Il faudra refaire une demande de stock pour la commande modifiée.

3. **Valider la Livraison** :
   - Un responsable examine la sélection et clique sur **Valider la Livraison**. Le statut passe à **Validé**.

4. **Livrer** :
   - Une fois la session clôturée, le jour de la **date de livraison**, cliquez sur **Livrer**. Le bouton est proposé pour une commande en attente comme pour une commande validée, comme sur le mobile. Un autre jour, le bouton est inactif et un message indique quand la remise est possible. Une date passée se reporte à aujourd'hui avec **Modifier la commande**.
   - La fenêtre **Livrer la commande** s'ouvre : articles, **Plafond de la commande** (le plus grand du solde prévisionnel et du solde net), **Solde net cotisé**, **Montant de la commande**, puis **Reste à payer** ou **Reliquat à restituer**. Une commande au-dessus du plafond ne peut pas être livrée : réduisez-la.
   - **Confirmer la livraison** n'est possible que si le solde couvre la commande. Sinon, cliquez sur **Réduire la commande** : retirez ou diminuez des articles jusqu'à ce que le total tienne dans le solde, enregistrez, puis cliquez de nouveau sur **Livrer**. Le complément de cotisation au moment de la remise se fait sur l'application mobile.
   - Après la confirmation, **Télécharger le reçu** donne le reçu de remise : **Total cotisé (net)**, **Total utilisé** et **Total restant**.
   - Cette action déduit définitivement les articles du **stock tontine** du commercial et clôture le dossier du membre. Le commercial doit donc avoir reçu les articles via une demande de stock tontine avant la remise.
   - Tant que la commande n'est pas remise, la fiche indique **Pas encore livrée** à la place de la date de livraison.
   - La fiche conserve la preuve complète : date, commercial ayant servi le client et détail des articles livrés. La date de livraison s'affiche sous **Livraison prévue le**.
   - **Annuler la commande** retire une commande qui n'a pas encore été remise. Si une demande de stock liée n'est pas encore livrée, elle est annulée (ou la commande en sort quand la demande en regroupe d'autres). Si la demande est déjà livrée, elle reste telle quelle (articles, quantités, montants et statut) : seule la commande en est retirée. Les articles déjà sortis ne reviennent pas en stock automatiquement ; leur retour se fait par un retour de stock. Les cotisations déjà encaissées restent sur le solde.
   - Après la clôture, une livraison directe suit le même plafond : le panier peut aller jusqu'au solde prévisionnel de l'année, et la remise attend que le solde disponible couvre ce panier.
5. **Soldes de la commande** (bloc **Livraison de Fin d'Année** de la fiche et reçu PDF **Télécharger le reçu**) :
   - Avant la remise : **Solde net cotisé** (cotisations moins la part société, compléments inclus), **Montant de la commande**, puis **Reste à payer** si la commande dépasse le solde, ou **Reliquat à restituer** si elle lui est inférieure.
   - Le prix de chaque article est celui affiché au moment de la commande. Si le catalogue a changé depuis, la ligne indique le prix catalogue actuel et l'écart. Le montant de la commande ne change pas.
   - Après la remise : **Total cotisé (net)**, **Total utilisé** et **Total restant** (0 si tout le solde a servi).

### Consulter l'ensemble des livraisons (Menu Tontines > Livraison)
Dans le menu latéral gauche, cliquez sur **Tontines** puis sur **Livraison**. Cet espace centralise toutes les opérations de distribution de l'agence :
- Indicateurs globaux : nombre de colis livrés, montant total distribué, livraisons restant à honorer, soldes non utilisés.
- Filtres temporels (ce jour, cette semaine, ce mois, plage de dates) et filtre par commercial.
- Recherche instantanée par nom ou référence de client.
- **Reçu** sur une ligne télécharge le reçu de la commande. La colonne **Prévue le** donne la date de livraison prévue, quand elle a été choisie.
- **Membres à livrer le** : choisissez une date, puis cliquez sur **PDF**. Le document liste les membres dont la livraison est prévue ce jour-là et qui ne sont pas encore livrés : membre, téléphone et quartier, commande et statut, articles, montant, solde net, reste à payer, et une case **Remis** à cocher sur le terrain. Les membres sont classés par commercial, puis par quartier. Avec un commercial choisi dans le filtre, seules ses commandes y figurent.
- **Vérifier un reçu** : saisissez le code imprimé sur le document. Elykia affiche la référence, la membre, la date, le statut, le commercial, le montant et les articles. Si le code est inconnu, le message indique que ce reçu ne provient pas d'Elykia. Un reçu recopié avec un autre montant ne correspond pas à cet affichage.

1. Cochez les lignes **En attente** de la page, puis cliquez sur **Valider la sélection**. Le statut passe à **Validée**.
2. **Tout valider** valide toutes les livraisons **En attente** de la période, de la recherche et du commercial choisi. Une confirmation indique le nombre.
3. **Faire une demande de stock** regroupe les commandes cochées d'un même commercial en une seule demande de sortie tontine. Un article peut figurer sur plusieurs lignes : une par conditionnement choisi dans les commandes (unité, gros, demi-gros ou offre) et par prix. Les quantités d'un même conditionnement et d'un même prix s'additionnent. Le montant de chaque ligne reprend celui des commandes. Le magasinier livre ensuite ce commercial en une seule opération.
4. **Demande de stock (en attente)** prépare la même demande pour toutes les livraisons **En attente** du filtre, qui ne sont pas déjà dans une demande de stock. La fenêtre rappelle, par commercial, chaque article avec son conditionnement, sa quantité et son montant.
5. **Demande de stock du filtre** reprend toutes les livraisons **En attente** ou **Validée** du filtre (période, date prévue, commercial, recherche), y compris celles des pages suivantes. Les commandes déjà dans une demande de stock sont laissées de côté. La fenêtre indique le nombre de commandes et les quantités. **Tout sélectionner (cette page)** coche seulement la page affichée.
6. **Date**, sur une livraison en attente ou validée, ouvre le choix de la date de livraison prévue. Seule cette date change : les articles et les montants restent ceux de la commande. La date ne peut pas être dans le passé.
7. Quand la demande de stock est validée, les commandes liées encore **En attente** passent à **Validée**. La remise au membre se fait toujours avec **Livrer**, sur la fiche du membre.
8. Sur la fiche du membre, **Date de livraison** fait le même changement, sans ouvrir **Modifier la commande**. Sur le téléphone, ce bouton demande une connexion : hors ligne, un message l'indique. Si le code de consentement du jour n'a pas encore été validé, l'application le demande avant d'enregistrer la date. Si vous fermez cette demande, la date ne change pas.

### Préparer une date (Menu Tontines > Pilotage livraisons)

1. Ouvrez **Tontines**, puis **Pilotage livraisons**, puis **Préparer une date**.
2. Choisissez le jour de livraison, ou cochez **Non planifié** pour toutes les commandes ouvertes sans date, qu'elles aient déjà une demande de stock ou non. Celles qui n'en ont pas encore entrent dans le manque, pour pouvoir être préparées.
3. Laissez **En attente** et **Validé** cochés, ou n'en gardez qu'un.
4. Le tableau montre le **Besoin**, le **Disponible** déjà chez vous, le **Promis avant** (jours précédents pas encore remis), les quantités **En attente** et **Validées**, le **Total manque** et la quantité **À demander**.
5. Le total manque est ce qui n'est pas encore dans votre stock. Il ne retire pas les demandes en attente ou validées. Cliquez sur **Créer la demande de sortie du manque** : un récapitulatif indique, par article, le total manque, l'en attente, les validées et la quantité qui sera demandée (le reste). Il liste aussi les demandes encore ouvertes, avec leur ancienneté. Faites-vous livrer ces demandes, sinon il manquera des articles à la livraison. Une mention **Rupture magasin** signale un article à zéro au magasin. Confirmez. La demande part en validation, puis en sortie magasin.
6. **PDF** et **Excel** téléchargent le tableau.
7. **Membres concernés** liste les commandes dont au moins un article manque au magasin. Cliquez la référence pour voir l'article, la quantité commandée et la quantité manquante, puis **Modifier la commande**. **PDF des membres** et **Excel des membres** téléchargent cette liste.

Une remise peut toujours utiliser le stock déjà chez vous, même s'il avait été demandé pour une autre commande.

---

## 6. Journal des collectes (Menu Tontines > Collectes)

Dans le menu latéral gauche, cliquez sur **Tontines** puis sur **Collectes**. C'est le grand livre de caisse de la tontine :
- Il présente les encaissements de la période, jour après jour.
- Vous pouvez filtrer les résultats par période (*du ... au ...*) et par commercial.
- Chaque ligne affiche l'heure exacte, le montant, le commercial encaisseur, le membre concerné et les codes de confirmation client.

---

## 7. Archives et transition annuelle (Menu Tontines > Archives collectes)

Dans le menu latéral gauche, cliquez sur **Tontines** puis sur **Archives collectes**. Cet espace est réservé aux responsables de l'agence pour réaliser la clôture administrative de fin d'année et préparer la plateforme pour la nouvelle campagne.

### Bibliothèque des archives PDF
Toutes les archives générées sont rangées dans une arborescence par année :
- **Par année** : Par exemple `2025`, `2026`.
- **Par exécution** : Horodatage précis de l'opération d'archivage avec le statut.
- **Par fichier** : Les récapitulatifs PDF sont découpés **par commercial et par quartier**. Un bouton de téléchargement permet d'ouvrir chaque document pour impression ou classement.

### Les deux actions disponibles
1. **Archiver uniquement** : Génère l'ensemble des documents PDF de sauvegarde pour tous les commerciaux sans modifier aucune donnée dans l'application. Recommandé pour préparer les bilans de fin d'année.
2. **Archiver et réinitialiser** :
   - Opération majeure réalisée une seule fois par an, au changement de session.
   - L'application sauvegarde d'abord l'intégralité des collectes en PDF.
   - Puis elle remet à zéro les compteurs d'épargne de la session active pour ouvrir la nouvelle année.
   - **Tous les membres, leurs coordonnées et leurs affectations commerciales restent précieusement conservés** : les clients n'ont pas besoin d'être réenrôlés pour la nouvelle campagne.

---

## 8. Ancien portefeuille (Menu Tontines > Ancien portefeuille)

Quand un membre change de commercial, il quitte votre liste de la session en cours. Vous pouvez toujours relire ce que vous avez collecté pour lui.

1. Ouvrez **Tontines**, puis **Ancien portefeuille**. Le bouton **Voir l'historique**, sous les filtres de la liste, ouvre le même écran.
2. Restez sur l'onglet **Tontine**. Le compteur **Dossiers affichés** indique le nombre de dossiers de cet onglet.
3. Chaque ligne affiche le nom, le code, le téléphone, le quartier, l'année et le total des collectes enregistrées à votre nom.
4. Cliquez sur **Voir**. Au-dessus de la liste, chaque mois de collecte affiche des pastilles numérotées. Une pastille correspond à un jour complet de mise, selon la mise en vigueur à la date de la collecte. Elles se rangent par lignes de 7 : 1 à 7, puis 8 à 14, et ainsi de suite. La liste en dessous reprend vos collectes (date, référence, montant) et leur total.
5. Cet écran ne contient pas de bouton pour enregistrer une collecte. Les nouvelles collectes se saisissent depuis la liste des membres que vous suivez actuellement.


\newpage



---

# Application mobile de terrain

L’application mobile ELYKIA est l'outil indispensable du commercial sur le terrain. Conçue pour fonctionner **partout, même sans aucune connexion Internet**, elle vous permet d'enregistrer toutes vos clientes, vos ventes, vos encaissements et vos cotisations de tontine directement sur votre smartphone. Dès que vous retrouvez du réseau ou rentrez à l'agence, vous pouvez synchroniser toutes vos opérations avec le serveur central en toute sécurité.

---

## 1. Tableau de bord principal (Accueil)

Dès que vous vous connectez avec votre identifiant et votre mot de passe, vous arrivez sur le **Tableau de Bord**. C'est votre écran d'accueil, votre tour de contrôle pour suivre toute votre journée.

### A. Ce que vous voyez en haut de l'écran
* **Bandeau d’environnement** : sur un téléphone relié à l’environnement de test, un bandeau rouge en haut de l’écran affiche **TEST**. Sur l’écran de connexion, le même libellé apparaît aussi sous le titre. Vérifiez-le avant toute saisie pour éviter une opération sur le mauvais environnement.
* **Votre nom** : votre nom et prénom s'affichent en haut à gauche.
* **Le témoin de connexion** :
  * Une pastille **Verte (En ligne)** : votre téléphone est bien connecté au serveur central.
  * Une pastille **Grise ou Orange (Hors ligne)** : vous travaillez sans Internet. Pas d'inquiétude, l'application continue de fonctionner normalement et enregistre tout sur votre téléphone ! Si le réseau se coupe sans que le téléphone s'en aperçoive (wifi sans internet), une fenêtre **Serveur injoignable** peut s'ouvrir : touchez **Rester ici** pour continuer votre saisie (elle est gardée sur le téléphone), ou **Retour** pour revenir à l'écran précédent.
* **Le bouton de synchronisation (en haut à droite)** : une petite icône avec des flèches en cercle. Un chiffre dans une bulle orange vous indique exactement le nombre d'opérations enregistrées sur votre téléphone qui attendent d'être envoyées au bureau.
* **Les 4 pastilles de période** : d'un simple toucher du doigt, vous recalculez tous les chiffres de l'écran :
  * **Jour** : ce que vous avez fait aujourd'hui.
  * **Semaine** : le cumul de votre semaine.
  * **Mois** : le cumul du mois en cours.
  * **Année** : le bilan complet de l'année.

Si une opération en ligne est refusée parce que la session n’est plus reconnue, l’application revient à l’écran de connexion et affiche **Session expirée**. Saisissez à nouveau votre identifiant et votre mot de passe.

### B. Les 6 compteurs clés (Indicateurs financiers)
1. **Ventes (FCFA)** : montant total des marchandises que vous avez vendues à crédit sur la période.
2. **Recouvrements (FCFA)** : montant total des mises quotidiennes que vous avez encaissées en espèces ou par transfert d'argent.
3. **Sorties stock (FCFA)** : valeur des articles sortis de votre sacoche pour les remettre aux clients.
4. **Restant à recouvrer** : total de l'argent que vos clientes vous doivent encore.
5. **Non distribué (FCFA)** : valeur des articles en votre possession non encore vendus.
6. **Tontine (FCFA)** : montant total des cotisations d'épargne collective que vous avez collectées.

### C. Le graphique des tendances
Deux courbes vous montrent l'évolution de votre activité :
* La courbe **Marine** montre vos **Ventes**.
* La courbe **Verte** montre vos **Recouvrements** (l'argent encaissé).
L'objectif est d'avoir une courbe verte qui suit toujours de très près la courbe marine !

### D. Les 6 boutons d'Actions Rapides
Au centre de l'écran, six grandes cartes colorées vous permettent de lancer directement une tâche sans chercher dans les menus :
* **Nouvelle Distribution** : pour faire une vente à crédit tout de suite.
* **Recouvrement** : pour encaisser la mise d'une cliente.
* **Nouveau Client** : pour enregistrer une nouvelle cliente dans votre portefeuille.
* **Rapport** : pour consulter votre bilan du jour et voir combien d'espèces vous devez verser au caissier.
* **Tontine** : pour ouvrir tout le carnet de tontine (adhésions, collectes, livraisons).
* **Stock** : pour voir ce que vous avez dans votre sacoche ou demander du matériel au magasinier.

### E. La barre de navigation en bas de l'écran
Tout en bas de l'écran de votre téléphone, 4 onglets restent toujours visibles :
1. **Tableau de Bord** : pour revenir à cet écran d'accueil à tout moment.
2. **Clients** : pour voir la liste de toutes vos clientes, leurs adresses et leurs téléphones.
3. **Distributions** : pour suivre tous vos contrats de vente à crédit en cours.
4. **Plus** : pour régler vos options, lancer la synchronisation manuelle ou consulter vos outils d'aide.

À la connexion, l'application vérifie seule si une version plus récente est disponible. Si c'est le cas, elle la télécharge pendant que vous travaillez, puis ouvre l'installation Android. Dans **Plus**, **Mettre à jour l'application** permet de relancer cette vérification vous-même.

---

## 2. Module Clients : gérer vos clientes sur le terrain

Avant de vendre un article ou d'inscrire quelqu'un à la tontine, la personne doit obligatoirement être enregistrée dans votre liste de clientes.

### A. Consulter et rechercher une cliente
1. Dans la barre du bas de l'écran, touchez l'onglet **Clients**.
2. Vous voyez la liste complète de toutes vos clientes avec leur photo, leur nom, leur numéro de téléphone et leur quartier.
3. **Pour retrouver une cliente rapidement** : tapez simplement son nom, son prénom ou son numéro de téléphone dans la barre de recherche tout en haut.
4. **Utiliser les filtres rapides (pastilles sous la recherche)** :
   * **Tous** : affiche l'ensemble de vos clientes.
   * **Crédit en cours** : n'affiche que les clientes qui ont un achat à crédit en train d'être remboursé.
   * **Nouveau** : affiche les clientes que vous venez d'inscrire sur votre téléphone et qui ne sont pas encore synchronisées.
   * **Par Quartier** : classe vos clientes par ordre alphabétique de quartier pour organiser votre tournée.
5. **Comprendre les badges colorés sur chaque fiche cliente** :
   * Badge **Crédit** : la cliente a une vente en cours de remboursement.
   * Badge **Local (Orange)** : la cliente est enregistrée sur votre smartphone mais pas encore envoyée au serveur central.
   * Badge **Synchronisé (Bleu)** : la cliente est validée et enregistrée sur le serveur de l'agence.

### B. Voir le dossier complet d'une cliente
Touchez le nom d'une cliente dans la liste pour ouvrir son dossier. Vous y trouvez trois onglets faciles à lire :
* **Appel en un clic** : touchez l'icône bleue de téléphone à côté de son nom pour composer directement son numéro sans quitter l'application !
* **Onglet 1 : Informations** :
  * Son état civil, son métier, son adresse et sa photo de pièce d'identité (touchez **« Voir la photo de la pièce »** pour la vérifier).
  * Le nom et le numéro de sa personne de confiance (le garant).
  * Son **Reliquat disponible** (affiché en vert) : c'est la monnaie ou l'avoir en FCFA que la cliente a laissé chez vous et qui peut servir à payer ses prochaines mises !
  * Sa position géographique : touchez **« Voir sur la carte »** pour voir précisément où se trouve sa maison ou sa boutique sur le plan.
* **Onglet 2 : Crédits** :
  * La liste de tous ses achats à crédit avec une jauge colorée qui montre le pourcentage déjà remboursé et le montant qui reste à payer.
  * Sur chaque carte crédit, le badge **Vérifié** apparaît lorsque le carnet de cette vente a déjà été contrôlé et certifié.
  * Sur chaque carte crédit, la ligne **Reste effectif chez le client** vous donne ce que la cliente doit encore vraiment payer une fois son reliquat déduit (Restant − Reliquat disponible, jamais en dessous de 0).
  * Si vous touchez un crédit ici, l'application vous amène directement sur l'écran pour encaisser sa mise !
* **Onglet 3 : Historique** :
  * La liste de toutes les opérations passées avec la date, l'heure et le numéro de reçu : en bleu les marchandises remises, en vert l'argent encaissé.

### C. Inscrire une nouvelle cliente pas à pas (Tutoriel en direct)
Voici comment enregistrer une nouvelle cliente en moins de deux minutes :

1. **Ouvrez le formulaire** :
   * Soit depuis l'accueil, en touchant la case **Nouveau Client**.
   * Soit depuis l'onglet **Clients** en bas, en touchant le gros bouton rond jaune avec un plus (**+**) en bas à droite.
2. **Prenez la cliente en photo** : touchez le cadre de photo pour ouvrir l'appareil photo du smartphone et prenez un portrait net du visage de la cliente.
3. **Remplissez son identité** :
   * Tapez son Nom, son Prénom et son Métier.
   * Indiquez sa date de naissance : l'application vérifie automatiquement que la cliente est majeure (18 ans minimum).
   * Écrivez son numéro de téléphone (8 chiffres). L'application vérifie immédiatement que ce numéro n'appartient pas déjà à une autre cliente.
4. **Photographiez sa pièce d'identité** :
   * Choisissez le type de pièce : Carte Nationale d'Identité (*CNI*), *Passeport*, *Carte d'électeur* ou *Carte e-ID*.
   * Tapez le numéro inscrit sur sa pièce.
   * Touchez le bouton photo pour photographier le document recto-verso.
5. **Enregistrez son adresse et sa position géographique** :
   * Tapez son adresse exacte et choisissez son quartier dans la liste déroulante.
   * Appuyez sur le bouton vert **« Obtenir la position GPS »** : le téléphone capte automatiquement les coordonnées précises de son domicile ou de sa boutique.
6. **Indiquez son garant** : écrivez le nom et le numéro de téléphone de sa personne garante.
7. **Validez l'inscription** : appuyez sur le bouton vert **Enregistrer** tout en bas.
   * La cliente est instantanément créée sur votre téléphone avec le badge **Local**. Vous pouvez immédiatement lui faire une vente ou l'inscrire à la tontine, même au fin fond d'un village sans réseau Internet !

---

## 3. Module Ventes à crédit (Distributions de marchandises)

Une fois la cliente enregistrée, vous pouvez lui remettre des articles à crédit prélevés directement dans votre sacoche ou votre coffre.

### A. Consulter vos contrats de vente
1. Dans la barre du bas de l'écran, touchez l'onglet **Distributions**.
2. Vous retrouvez toutes les ventes que vous avez réalisées avec le nom de la cliente, les articles remis, le montant total et la mise à payer chaque jour.
3. Les statuts affichés :
   * **En cours** : la cliente a reçu sa marchandise et rembourse ses mises tous les jours.
   * **Terminé (Soldé)** : la cliente a totalement remboursé sa dette. Bravo !
   * **En retard** : la cliente n'a pas versé ses dernières échéances.
   * Badge **Local** : la vente est enregistrée sur votre téléphone en attente de synchronisation.
   * Badge **Synchronisé** : la vente est scellée sur le serveur central.

### B. Enregistrer une nouvelle vente à crédit pas à pas
1. **Ouvrez la vente** :
   * Sur l'accueil, touchez la case **Nouvelle Distribution**, ou dans l'onglet **Distributions**, appuyez sur le bouton rond jaune (**+**).
2. **Choisissez la cliente** :
   * Touchez **Sélectionner un client**.
   * Tapez son nom et touchez sa fiche.
   * *Règle de protection* : si la cliente a déjà un crédit non terminé, l'application vous avertit. Tant que les crédits professionnel et événement ne sont pas proposés, un seul crédit personnel est possible.
   * Lorsque l'écran propose **Personnel**, **Professionnel** ou **Événement**, choisissez le type. Un seul crédit ouvert est possible pour chacun. L'écran indique le plafond du type choisi. Le personnel reste plafonné à 35 000 FCFA. Le professionnel et l'événement sont plafonnés à 6 fois le solde de l'adhésion. Synchronisez vos données pour récupérer les adhésions à jour.
3. **Choisissez les articles dans votre sacoche** :
   * La liste affiche les articles que vous avez physiquement sur vous.
   * Appuyez sur **+** ou **-** pour régler les quantités. Vous ne pouvez pas vendre plus d'articles que ce que vous avez réellement dans votre stock.
4. **Regardez le calcul automatique de la mise par jour** :
   * Vous n'avez aucun calcul à faire dans votre tête ! L'application calcule automatiquement la mise journalière sur 30 jours, arrondie aux 50 FCFA supérieurs, avec un plancher minimum de 200 FCFA par jour.
   * Elle calcule aussi l'avance minimale requise si nécessaire.
5. **Si la cliente donne une avance en espèces plus importante** :
   * Écrivez simplement la somme versée dans le champ **Avance**. L'application recalcule aussitôt le reste à payer et raccourcit la durée du crédit.
6. **Confirmez et imprimez le ticket** :
   * Touchez le bouton vert **Confirmer la distribution**.
   * Les articles sont automatiquement déduits du stock de votre sacoche.
   * Le contrat s'affiche sur votre écran avec un code sécurisé (QR code).
   * Touchez **Imprimer** : votre imprimante portable Bluetooth de ceinture sort immédiatement le reçu officiel en double exemplaire pour la cliente et pour vous !

### C. Droit à l'erreur (Corriger ou annuler une vente)
Vous vous êtes trompé d'article ou de quantité ? Pas de panique :
* Tant que la vente porte le badge **Local** (non synchronisée), ouvrez la vente et touchez **Modifier** pour corriger, ou touchez la corbeille rouge **Supprimer**.
* En cas de suppression, la dette de la cliente est effacée et **les articles retournent automatiquement dans votre stock sur le téléphone** !

---

## 4. Module Recouvrement : encaisser les mises journalières

C'est votre tâche principale lors de votre tournée quotidienne : collecter l'argent des clientes qui ont une vente en cours.

### A. Préparer votre tournée avec « Clients à Recouvrer »
Ne perdez pas de temps à chercher qui doit payer aujourd'hui :
1. Dans la barre du bas, allez sur l'onglet **Clients**.
2. Touchez les **trois petits points (⋮)** tout en haut à droite.
3. Choisissez **« Clients à Recouvrer »** (vous pouvez aussi toucher directement la case **Recouvrement** sur l'écran d'accueil).
4. Cette liste magique classe vos clientes **par quartier** et n'affiche que celles qui ont une dette active.
5. Dès que vous encaissez une cliente, **elle disparaît automatiquement de la liste du jour** ! Vous voyez votre liste diminuer au fur et à mesure de votre tournée.

### B. Encaisser une cliente pas à pas
1. Dans la liste, touchez le nom de la cliente devant laquelle vous vous trouvez.
2. Son dossier s'ouvre avec le montant de sa mise par jour (par exemple 1 000 FCFA) et ce qu'elle doit encore au total.
3. **Choisissez le nombre de jours payés avec les pastilles numérotées** :
   * Vous n'avez pas besoin de taper le montant au clavier !
   * Si la cliente paie pour 1 jour : appuyez simplement sur la pastille **1**.
   * Si la cliente paie pour 3 jours d'un coup : appuyez sur la pastille **3**. L'application calcule immédiatement la somme exacte (par exemple 3 000 FCFA).
4. **Gérer facilement la monnaie et les avoirs (Reliquat)** :
   * *Cas 1 : La cliente a déjà un avoir chez vous* : une option **« Utiliser ce reliquat pour payer »** apparaît. Cochez-la pour déduire son avoir de ce qu'elle doit payer aujourd'hui.
   * *Cas 2 : La cliente vous donne un billet trop gros* (par exemple un billet de 2 000 FCFA pour une mise de 1 500 FCFA) : cochez la case **« Conserver ce reliquat pour le client »**. Le surplus (500 FCFA) est mis de côté sur son compte pour sa prochaine visite !
5. **Confirmez l'encaissement** :
   * Touchez le bouton vert **Encaisser**.
   * Une petite fenêtre vous demande de vérifier le montant physique en espèces que vous tenez dans votre main. Touchez **Oui, confirmer**.
6. **Sortez le reçu papier** :
   * Le ticket de caisse s'affiche avec la date, l'heure, le montant payé et le solde restant.
   * Touchez **Imprimer** : votre imprimante Bluetooth de ceinture imprime le ticket officiel pour la cliente.

> **Portefeuille crédit** : vous ne pouvez encaisser que les clientes qui vous sont affectées en commercial crédit. Si une cliente a été réaffectée à un autre commercial, l’enregistrement du recouvrement est refusé avec un message clair. Actualisez vos données (synchronisation) pour ne garder que votre portefeuille à jour.

---

## 5. Module Tontine : l'épargne collective

Le module **Tontine** permet aux clientes de mettre de l'argent de côté chaque jour ou chaque semaine pour s'offrir des vivres, des appareils électroménagers ou des cadeaux en fin d'année.

### A. Le tableau de bord de la Tontine
* **Comment y accéder** : sur votre écran d'accueil, touchez la case **Tontine**.
* **Ce que vous voyez en haut** :
  * **Membres actifs** : le nombre de clientes inscrites dans votre tontine cette année.
  * **Total collecté** : le montant total en FCFA épargné par toutes vos membres.
  * **Session** : l'année en cours (par exemple 2026).
  * **En attente livraison** : le nombre de membres prêtes à recevoir leurs cadeaux.
* **Le filtre « À faire » pendant la collecte** (session encore ouverte) :
  * Sous les compteurs, touchez la pastille **À faire**.
  * Vos membres sont automatiquement classées par quartier, et seules celles **qui n'ont pas encore cotisé aujourd'hui** sont affichées. Vous avancez rue par rue sans jamais oublier personne !
  * **Tous**, **Actifs** et **À faire** affichent les membres qui ne sont pas encore livrées.
  * **Livrés** affiche uniquement les membres déjà livrées, la dernière livraison en haut de la liste.

* **Quand la session est clôturée** (commandes et livraisons) :
  * À l'ouverture, la pastille **À faire** est déjà choisie.
  * **Tous** : les membres qui ont une commande en attente de livraison, et celles qui n'ont pas encore commandé.
  * **Commandés** : les membres qui ont déjà commandé et qui attendent la livraison.
  * **Livrés** : les membres déjà livrées, la dernière livraison en haut de la liste.
  * **À faire** : les membres qui n'ont pas encore de commande.

* **Livraison prévue** (session clôturée, pastille **Commandés**) :
  1. Chaque membre affiche la date prévue de sa commande (**Prévue le…**) ou **Sans date prévue**. La liste commence par la date la plus proche ; les commandes sans date sont à la fin.
  2. Touchez **Livraison prévue**, sous **Localité**.
  3. Choisissez **Toutes les dates**, **En retard** (date déjà passée), **Aujourd’hui**, **7 prochains jours** (aujourd’hui compris), **Choisir une date** ou **Sans date**.
  4. Avec **Choisir une date**, touchez **Date prévue** et sélectionnez le jour. Une date passée est acceptée.
  5. Le choix se combine avec la recherche et la localité, et fonctionne sans connexion.
  6. Touchez **Imprimer la feuille de tournée** pour imprimer toutes les commandes du filtre en cours (date prévue, localité, recherche), même celles qui ne sont pas encore affichées à l’écran. La fenêtre d’impression du téléphone s’ouvre, comme pour un reçu.
     * Chaque commande indique le membre, son téléphone, son quartier, la date prévue, la référence, les articles avec leurs quantités, puis le même bloc que le reçu : solde net cotisé, montant de la commande, et soit **Reste à payer**, soit **Reliquat à restituer**. Une case **Remis** est à cocher.
     * Les commandes sont classées par date prévue, puis par quartier et par nom ; les commandes sans date sont à la fin.
     * **Chaque commande sort sur sa propre page**, avec le nom du commercial et la date d’édition : découpez-la et collez-la dans le carnet du membre.
     * Une dernière page récapitule le nombre de commandes, le montant total, le total restant à payer et le total des reliquats.

* **Localité** (sous les pastilles, session ouverte ou clôturée) :
  1. Touchez **Localité**.
  2. Choisissez un quartier, ou **Toutes les localités**.
  3. La liste ne montre alors que les membres de ce quartier, dans la pastille déjà choisie (par exemple **Commandés** à Agoè).
  4. **Autre** regroupe les membres dont le quartier n'est pas renseigné, lorsqu'il y en a.
* **La photo de la cliente** : la photo de profil apparaît à la place de l'initiale, dans la liste comme sur la fiche de la membre. Touchez la photo pour l'agrandir ; si la cliente n'a pas de photo, l'initiale reste affichée.

### B. Inscrire une nouvelle membre à la tontine pas à pas
1. **Ouvrez le formulaire** : dans l'écran Tontine, touchez le bouton rond jaune avec un plus (**+**) en bas à droite.
2. **Choisissez la cliente** :
   * Touchez **Sélectionner un client**.
   * Choisissez la cliente parmi celles qui vous sont affectées (en tant que commercial, vous visualisez uniquement votre propre portefeuille).
3. **Choisissez la fréquence de cotisation** :
   * **Quotidien** : si elle cotise tous les jours.
   * **Hebdomadaire** : si elle verse son épargne chaque semaine.
   * **Mensuel** : si elle cotise une fois par mois.
4. **Indiquez le montant de la mise** : écrivez la somme versée à chaque échéance (par exemple 500 ou 1 000 FCFA).
5. **Si vous modifiez une membre existante** : un choix **« Portée de la modification »** vous demande à quel moment appliquer le nouveau montant (*Mois en cours et futurs*, *Mois futurs uniquement* ou *Tout recalculer depuis le début*).
6. **Ajoutez une observation si besoin** : dans **Notes / Observations**, écrivez ce que la membre demande (par exemple les articles visés). La note est conservée et reste visible sur sa fiche, sous **Notes**.
7. **Enregistrez** : touchez le bouton vert **Enregistrer**. La membre apparaît immédiatement dans votre carnet tontine avec le badge **Local** !
8. **À la synchronisation** : l'adhésion est comptée dans la case **Tontine Adhésions** du rapport journalier du commercial tontine de la cliente. Si la cliente n'a pas de commercial tontine sur sa fiche, l'adhésion est refusée : faites renseigner son commercial tontine, puis inscrivez-la à nouveau.

### C. Consulter la fiche complète d'une membre tontine
Dans la liste de tontine, touchez le nom d'une membre pour ouvrir son carnet :
* Vous voyez le montant de sa mise, le total déjà cotisé en vert et son quartier.
* **Le badge sous son nom** (aussi visible dans la liste de tontine) :
  * **Commande** ou **Validée** : une commande est enregistrée pour elle. La carte **Livraison** de la fiche liste ses articles et le total.
  * **Livré** : ses articles lui ont été remis.
  * **À livrer** : la session est clôturée et elle attend sa remise de fin d'année, sans commande enregistrée pour l'instant. Utilisez **Livraison Fin d'Année** dans le menu ⋮.
* **L'historique des cotisations** : la liste numérotée de tous ses versements passés.
* **Droit à l'erreur** : si vous venez d'enregistrer une cotisation par erreur avec le badge **Local**, touchez la petite corbeille rouge sur la ligne pour l'annuler aussitôt. Le total est recalculé sans aucune fausse note.
* **Le menu d'options (trois petits points ⋮ en haut à droite)** :
  * **Cotiser** / **Enregistrer une cotisation** : pour enregistrer un versement pendant la session ouverte. Après la clôture, cette action n'apparaît plus sur la fiche.
  * **Voir le client** : pour voir la fiche générale de la cliente.
  * **Commande de tontine** : pendant la session ouverte, pour choisir les articles de la membre. Après la clôture, la même action s'appelle **Livraison Fin d'Année** : vous pouvez y enregistrer une **Commande** (catalogue) ou faire la remise en mains propres (**Livraison directe**, stock tontine).
  * **Modifier la commande** : si une commande est déjà enregistrée et pas encore livrée, pour ajuster les articles. Si la carte **Livraison** indique que les articles ne sont pas encore sur le téléphone, lancez d'abord une synchronisation : le bouton apparaît dès que les articles sont affichés.
  * **Réajuster la part société** (aussi en bouton sous **Solde disponible**) : voir ci-dessous.
* **Réajuster la part société** : quand le carnet ne tombe pas sur le montant attendu par l'agence, saisissez la **part société que la membre doit sur toute l'année**, et une note d'observation si besoin. Le formulaire affiche le **total cotisé** (hors livraison), la **part société du système**, le **total disponible**, puis le **total disponible réel après saisie** dès que vous tapez le montant :
  * si votre montant est le même que celui de l'application, la part est simplement **validée** ;
  * sinon, votre montant remplace le calcul et le **Solde disponible** est recalculé tout de suite. Les cotisations suivantes ne changent plus cette part.
  * Hors connexion, la saisie reste sur la tablette et part à la prochaine synchronisation.
  * Le bouton n'apparaît pas pour une membre déjà livrée (sa fiche est en lecture seule), pour une membre sans cotisation, ni quand le réajustement est désactivé pour la session.
  * Une fois enregistrée, la fiche, la liste des membres et les reçus affichent le solde disponible après réajustement.
  * Si le chef de recouvrement a déjà validé ou corrigé cette part, votre saisie est refusée : c'est sa valeur qui compte. La ligne **Part société** de la fiche indique alors **Validée par le chef de recouvrement** ou **Corrigée par le chef de recouvrement**.

### D. Enregistrer une cotisation de tontine pas à pas
1. **Ouvrez la saisie** :
   * Sur la fiche de la membre, touchez le bouton **Cotiser** (ou **Enregistrer une cotisation** dans le menu ⋮). Ces boutons sont disponibles tant que la session est ouverte.
2. **Le montant habituel est déjà renseigné** :
   * Si la membre donne son montant habituel, vous n'avez rien à modifier.
   * Si elle donne le double ou une avance, vous pouvez changer le montant au clavier.
3. **Validez l'argent reçu** :
   * Touchez le bouton **Confirmer la cotisation**.
   * Une boîte de confirmation vous rappelle le montant : touchez **Oui, encaisser**.
4. **Imprimez le reçu de cotisation** :
   * Le reçu officiel s'affiche avec le nom de la membre, la somme du jour et le **Total cotisé à ce jour**.
   * Touchez le bouton bleu **Imprimer** pour donner son ticket papier à la membre.

> **Après la clôture** : la cotisation habituelle n'est plus proposée sur la fiche. Un complément de solde reste possible à la création de la commande et dans le récapitulatif de remise. Quand la campagne est terminée pour tout le monde, plus aucun complément n'est possible.

> **Portefeuille tontine** : vous ne pouvez collecter que pour les membres qui vous sont affectées en commercial tontine. Si une membre a été réaffectée à un autre commercial, l’enregistrement de la cotisation est refusé avec un message clair. Actualisez vos données (synchronisation) pour ne garder que votre carnet à jour.

### E. Remettre les articles de fin d'année (Livraison tontine)
Pendant la campagne, la membre peut déjà choisir ses articles. La remise en mains propres se fait après la clôture de la session.

1. **Ouvrez la commande ou la livraison** :
   * Sur la fiche de la membre, touchez les trois petits points (**⋮**) en haut à droite.
   * Pendant la session ouverte, choisissez **Commande de tontine**.
   * Après la clôture, choisissez **Livraison Fin d'Année**.
2. **Regardez le bandeau en haut** :
   * **Solde disponible** : ce qui est déjà encaissé pour la membre.
   * **Solde prévisionnel** : l'estimation de fin d'année si chaque mois de la session est cotisé en entier. Le plafond du panier est le plus élevé entre cette estimation et le solde disponible. Un complément saisi pour cette commande, même pas encore synchronisé, entre dans ce solde. Le pied de page affiche ce plafond.
   * **Reste au plafond** : ce qu'il reste avant d'atteindre ce plafond.
   * **Réajustement obligatoire** : quand l'agence l'a rendu obligatoire pour la session, le formulaire de part société s'ouvre tout seul à l'arrivée sur l'écran, avant les articles, pour une commande comme pour une livraison directe. Touchez **Enregistrer et continuer**. Si vous annulez, l'écran se ferme. L'étape est sautée si la part est déjà validée ou corrigée (par vous ou le chef de recouvrement).
   * **Réajuster la part société** : si la part société de la membre est fausse, corrigez-la ici avant de choisir les articles. Saisissez la part de toute l'année : le solde disponible et le plafond se recalculent aussitôt, et la part est enregistrée avec la commande (dans le même envoi). Si elle est conforme, elle est simplement validée.
3. **Choisissez les articles avec la cliente** :
   * En haut de la liste, choisissez **Mon stock tontine** (les articles reçus du magasin) ou **Catalogue général** (tous les articles de l'agence).
   * **Pendant la session ouverte** : l'écran s'ouvre sur le **Catalogue général**. Vous pouvez aussi passer sur **Mon stock tontine** pour commander ce que vous avez déjà en main : la commande ne sort rien de votre stock.
   * **Après la clôture** : l'écran s'ouvre sur **Mon stock tontine**. La **Livraison directe** ne se fait qu'à partir de votre stock, puisque la remise le décompte. Une **Commande** peut venir du stock ou du **Catalogue général**.
   * Dans **Mon stock tontine**, chaque article indique **Disponible**, puis **Réservé** (quantité déjà commandée par vos autres membres pas encore livrés) et **Libre** (ce qui reste après ces commandes). Ces chiffres sont indicatifs : ils ne bloquent rien. **Libre : 0** en orange signale qu'il faudra une nouvelle demande de stock pour servir tout le monde.
   * Touchez **+** pour ajouter les articles. Si l'article a plusieurs offres (unité, gros, demi-gros ou une offre libre), choisissez-la dans la liste avant d'augmenter la quantité. Sans réseau, ces offres restent proposées après une mise à jour du catalogue faite en ligne. Dans **Mon stock tontine**, un colis plus grand que la quantité disponible n'apparaît pas.
   * Pour revoir ce que vous avez choisi, touchez **Panier** en bas de l'écran : la liste affiche chaque article avec sa quantité et le total. Vous pouvez y ajouter ou retirer une unité, ou supprimer une ligne.
   * Le panier ne peut pas dépasser le **plafond** : le **solde prévisionnel**, ou le **solde disponible** s'il est plus élevé. Au-delà, **Valider** reste indisponible : retirez ou diminuez des articles.
4. **Si le solde déjà encaissé ne couvre pas le panier** :
   * Si le panier dépasse le solde disponible, touchez **Compléter le solde** pour encaisser le manque (vous pouvez saisir davantage : le surplus reste dans le solde). Ce complément n'attend pas le jour de livraison. Vous pouvez aussi laisser un reste à payer.
   * Au moment de la remise, deux possibilités :
     1. **Compléter le solde** : depuis le récapitulatif de remise, l'écran de cotisation s'ouvre avec le montant manquant. Ce complément n'est pas limité par le solde prévisionnel. Revenez ensuite au récapitulatif.
     2. **Réduire la commande** : diminuez les quantités dans le récapitulatif.
   * Dans le récapitulatif, chaque article indique **Stock tontine** avec la quantité que vous avez. Quand le téléphone est en ligne, ce stock est relu sur le serveur à l'ouverture du récapitulatif et à la confirmation : il est toujours à jour. Hors ligne, c'est le dernier stock enregistré sur le téléphone qui s'affiche ; si un article n'y figure pas, la quantité n'est pas indiquée et la remise attend le retour de la connexion.

#### Enregistrer une commande (session ouverte ou clôturée)

* Touchez **Valider**, puis **Commande**. La fenêtre de confirmation demande la **date de livraison**, obligatoire : choisissez aujourd'hui ou un jour à venir, convenu avec la membre. Sans date, **Confirmer** reste inactif. Le dossier passe au statut **Commande** et votre stock n'est pas encore touché.
* La date prévue s'affiche sur le reçu de commande et sur la fiche de la membre (**Livraison prévue le**). Elle est transmise à l'agence à la synchronisation.
* L'aperçu du reçu s'ouvre. Il reprend la référence, la date, la membre, les articles, les quantités et le montant de la commande. Un code discret en bas du reçu permet de le vérifier plus tard dans Elykia.
* Sous le montant, le reçu indique le **Solde net cotisé** de la membre, puis :
  * **Reste à payer** quand la commande dépasse ce solde : c'est le complément à encaisser avant la remise ;
  * **Reliquat à restituer** quand la commande est inférieure au solde : c'est ce qui reste à la membre après la remise.
* La fiche de la membre affiche les mêmes montants sous le total de la commande. Pendant **Modifier la commande**, ils suivent le nouveau total.
* À l'ouverture de l'aperçu, le reçu est enregistré en PDF sur la tablette (dossier `Documents/elykia/receipt`).
* Touchez **Imprimer** pour sortir le ticket sur l'imprimante de ceinture. Si l'imprimante n'est pas disponible, le reçu est enregistré en PDF, un message indique où, et l'aperçu se ferme. Touchez **Fermer** pour revenir au tableau de bord.
* Le code est reconnu dans Elykia une fois la commande transmise à l'agence.
* Pendant la session ouverte, l'option **Livraison directe** apparaît grisée : la remise attend la clôture de la session.
* Ensuite, préparez vos cartons au dépôt (demande de stock tontine) pour être prêt le jour de la remise.
* Pour imprimer à nouveau, ouvrez la fiche de la membre et touchez **Imprimer le reçu**. Après une modification, le message **Commande mise à jour** propose **Voir le reçu**.

#### Remettre les articles (après la clôture de la session)

* Le panier, en livraison directe comme pour une commande déjà posée, peut aller jusqu'au **solde prévisionnel** de l'année.
* **Livraison directe** : si vous avez les articles dans votre stock tontine et que le solde disponible couvre le panier, validez en **Livraison directe**. Les articles sortent de votre stock, le dossier passe à **Livré** et vous imprimez le bon de remise. Le bon indique le **Total cotisé (net)**, le **Total utilisé** par la livraison et le **Total restant**.
* **Plafond de la commande** : la carte **Livraison** de la fiche affiche le plafond tant que la commande n'est pas livrée. C'est le plus grand du **solde prévisionnel** et du **solde net cotisé**. **Livrée le** n'apparaît qu'une fois la commande remise.
* **Modifier la commande** : la fiche membre affiche la commande sans la modifier. Tant qu'elle n'est pas livrée, touchez le crayon de la carte **Livraison**, le bouton **Modifier la commande** ou le menu ⋮ : la page **Modifier la commande** s'ouvre. Vous ajustez les quantités avec **−** et **+**, ou touchez **Ajouter un article** : choisissez **Mon stock** (stock tontine) ou **Catalogue**, cherchez l'article, touchez-le. La fenêtre rappelle ce qu'il reste sous le plafond. Touchez ensuite **Enregistrer**. Si la commande est déjà dans une demande de stock, un message l'annonce d'abord : la demande est annulée quand elle ne contient que cette commande, ou la commande en sort quand la demande en regroupe d'autres. Le message **Commande mise à jour** propose **Voir le reçu**, puis vous revenez à la fiche.
* **Date de livraison** : tant que la commande n'est pas livrée, ce bouton change seulement le jour prévu. Les articles et les montants restent ceux de la commande. Le téléphone doit être connecté. Choisissez la date, puis **Enregistrer**. Si le code de consentement du jour n'a pas encore été validé, l'application le demande d'abord ; ensuite la date est enregistrée et le message **Date enregistrée** s'affiche. Si vous fermez cette demande, la date ne change pas.
  * Au-dessus du plafond, le dépassement s'affiche en rouge et **Enregistrer** reste grisé : réduisez la commande.
  * **Sans réseau**, la modification est enregistrée sur le téléphone et le message **Commande mise à jour** précise qu'elle sera envoyée à la prochaine synchronisation. Une commande pas encore synchronisée se modifie de la même façon : c'est la version modifiée qui est envoyée. Si vous remettez la commande avant la synchronisation, les nouveaux articles partent d'abord, puis la remise.
  * Quand le réseau répond, la modification part tout de suite. Si le serveur la refuse (par exemple le plafond), un message en clair l'explique et la commande reste telle qu'elle était.  * **Annuler** (ou la flèche retour) demande confirmation si vous avez changé quelque chose ; rien n'est enregistré.
  * Le total peut rester au-dessus du solde déjà encaissé : le contrôle du solde réel se fait à la remise.
* **Livrer une commande déjà enregistrée** : le bouton **Livrer** est actif le jour de la date de livraison, une fois la session clôturée. Un autre jour, un message indique la date prévue, ou vous invite à reporter une date passée à aujourd'hui avec **Modifier la commande**. Touchez **Livrer** (bouton sous la commande ou menu ⋮). Le **Récapitulatif avant remise** s'ouvre :
  * les articles, avec votre stock tontine pour chacun ;
  * le **Plafond de la commande**, le **Solde net cotisé**, le **Montant de la commande**, puis le **Reste à payer** ou le **Reliquat à restituer**.
* **Si le solde ne couvre pas la commande** : touchez **Compléter le solde** pour encaisser le montant manquant (sans plafond). Après l'enregistrement de la cotisation, le récapitulatif se rouvre avec le nouveau solde. Vous pouvez aussi **réduire la commande** directement dans le récapitulatif avec le bouton **−** de chaque article.
* **Ajouter un article de mon stock** : à la livraison, seuls les articles de votre stock tontine peuvent être ajoutés. Le bouton **+** et l'ajout s'arrêtent quand votre stock ne couvre plus une unité de plus. Une commande modifiée dans le récapitulatif est enregistrée avant la remise, ou avant d'aller **Compléter le solde**.
* **Confirmer la livraison** s'active quand le solde couvre la commande, que la commande reste sous le plafond et que votre stock tontine suffit pour chaque article. Si un article manque, réduisez-le ou faites d'abord une demande de stock tontine au magasin. Une commande réduite est enregistrée avec les nouvelles quantités au moment de la livraison.
* Après la confirmation, le **bon de remise** s'affiche : **Total cotisé (net)**, **Total utilisé** et **Total restant**. Il est enregistré en PDF à l'ouverture. Touchez **Imprimer** pour sortir le ticket ; sans imprimante, le PDF reste sur la tablette et un message l'indique. Le stock tontine n'est décompté qu'à ce moment-là.
* **Messages d'erreur** : une fenêtre **Opération impossible** (ou **Commande refusée**, **Livraison refusée**) donne la raison en clair, par exemple le plafond et le dépassement. Quand le serveur refuse une saisie, rien n'est enregistré, même hors ligne : corrigez puis recommencez.
* **Annuler la commande** : sur la fiche, si vous avez le droit, touchez **Annuler la commande**. Si le code de consentement du jour n'a pas encore été validé, l'application le demande d'abord. Si vous fermez cette demande, la commande reste en place. Une fois l'annulation faite, la commande non remise disparaît de la fiche. Une demande de stock pas encore livrée est annulée, ou la commande en sort si la demande en regroupe d'autres. Si la demande est déjà livrée, elle reste telle quelle : seule la commande en est retirée, et les articles déjà sortis ne reviennent pas en stock automatiquement. Les cotisations déjà encaissées restent sur le solde.
* Lorsque la campagne est terminée pour tout le monde, il n'y a plus de commande, plus de complément et plus de remise.

#### Plusieurs téléphones sur le même compte

Le serveur contrôle chaque commande et chaque remise.

* **Commande complétée** : si une commande était déjà enregistrée pour ce membre sur un autre téléphone, et que le solde prévisionnel couvre les deux, vos articles y sont ajoutés. Le message donne la référence et le nouveau total, puis le reçu de la commande complète s'affiche.
* **Déjà enregistré sur un autre appareil** : la commande ou la livraison est refusée quand le membre est déjà livré, quand une commande existe déjà et que le solde ne couvre pas les deux, ou quand vous tentez une **Livraison directe** alors qu'une commande attend sa remise. Le message donne la référence déjà enregistrée. Il n'y a pas d'enregistrement hors ligne possible pour cette saisie : synchronisez, puis ouvrez la fiche du membre.
* **Déjà livré sur un autre appareil** : en touchant **Livrer**, vous apprenez que la commande a déjà été remise. La fiche se recharge.
* Une saisie faite hors ligne et refusée à la synchronisation apparaît dans les erreurs de synchronisation avec le même message. Signalez-la à votre gestionnaire.

---

## 6. Articles, commandes clients et stock de la sacoche

Ce module vous permet de surveiller votre dotation de marchandises et d'échanger avec le magasinier de l'agence.

### A. Consulter les articles et votre stock disponible
1. Dans la barre du bas, appuyez sur l'onglet **Plus**, puis touchez **Articles** (ou sur l'accueil, touchez la case **Stock**).
2. Deux onglets vous permettent de tout voir :
   * **Onglet « Mon Stock »** : affiche uniquement ce que vous avez physiquement sur vous dans votre sacoche ou votre voiture. Pour chaque article, vous voyez la quantité exacte disponible.
   * **Onglet « Catalogue »** : affiche tous les articles vendus par l'agence. Très pratique pour montrer les nouveautés aux clientes sans avoir besoin de tout transporter !

### B. Prendre une commande client sur catalogue
Parfois, une cliente veut un congélateur ou une télévision que vous n'avez pas sur vous. Vous pouvez lui réserver l'article grâce aux **Commandes** :
1. Dans la barre du bas, allez dans **Plus**. Dans la section **Commandes**, touchez **Liste des commandes**.
2. Touchez le bouton rond jaune (**+**) en bas à droite. Vous pouvez aussi ouvrir le formulaire tout de suite : **Nouvelle commande** dans **Plus**, ou la carte **Nouvelle Commande** dans l’onglet **Distributions**.
3. Sélectionnez votre cliente, puis choisissez les articles dans le catalogue général avec les quantités.
4. Touchez le bouton **Valider** en bas de l’écran pour enregistrer la commande.
5. L’aperçu du reçu s’ouvre. Il reprend la référence, la date, la cliente, les articles, les quantités et le montant total.
6. Touchez **Imprimer** pour sortir le ticket sur l’imprimante de ceinture. Touchez **Fermer** pour revenir à la liste sans imprimer.
7. La commande est enregistrée avec le statut **En attente**. Dès que le magasinier prépare le produit et que la vente est conclue, un simple appui sur le bouton **Vendre** transformera la commande en contrat de vente sans rien avoir à retaper !

Pour imprimer à nouveau, ouvrez la commande dans la liste, puis touchez **Imprimer** en bas de l’écran. Après une modification d’une commande **En attente**, le même aperçu s’affiche quand vous touchez **Enregistrer**.

### C. Gérer vos échanges avec le magasinier (Demandes et Retours)
Sur votre écran d'accueil, touchez la case **Stock** :

1. **Les deux types de stock en haut (Pastilles de contexte)** :
   * **Standard** : vos articles pour vos ventes à crédit habituelles.
   * **Tontine** : les articles destinés exclusivement aux colis de fin d'année des membres d'épargne.
2. **Les deux flux en bas** :
   * **Onglet Demandes** : pour demander de nouveaux articles au magasinier le matin avant de partir en tournée.
   * **Onglet Retours** : pour rendre au magasinier le soir des articles invendus, des emballages abîmés ou des marchandises retournées.
3. **Faire une nouvelle demande au magasinier pas à pas** :
   * Choisissez **Standard** ou **Tontine** en haut.
   * Touchez l'onglet **Demandes** en bas.
   * Appuyez sur le bouton rond jaune (**+**) en bas à droite.
   * Choisissez les articles et les quantités dont vous avez besoin pour votre tournée.
   * Touchez **Envoyer la demande**.
   * Votre demande s'affiche avec le statut **En attente**. Quand le magasinier prépare le carton, elle passe au statut **Validé**, et dès qu'il vous remet physiquement les articles, elle passe au statut **Livré** et votre stock mobile augmente automatiquement !
   * Pour une demande **Tontine**, si le réseau coupe, renvoyez la même demande : elle n'est pas créée une seconde fois. Si une demande identique est encore **En attente** ou **Validée** depuis moins de cinq minutes, l'envoi est refusé et le message indique la référence déjà créée. Après **Annuler**, vous pouvez renvoyer la même demande.
   * Une demande tontine **En attente** ou **Validée** indique depuis combien de jours elle attend. Au-delà de sept jours, le nombre de jours est mis en évidence : faites-vous livrer cette demande, ou annulez-la si elle n'a plus lieu d'être.
   * Touchez **Voir les détails** : pour une demande tontine, **Couverture des commandes** indique, par article, la quantité de la demande, celle des commandes liées, ce qui reste non couvert et le stock du magasin. **Rupture** signale un article à zéro au magasin.
4. **Annuler une demande faite par erreur** :
   * Tant que votre demande est au statut **En attente**, un bouton rouge **« Annuler la demande »** vous permet de la supprimer avant que le magasinier ne commence à préparer le matériel.

---

## 7. Synchronisation : envoyer vos données au bureau

Tout ce que vous faites sur le terrain s'enregistre d'abord sur votre téléphone avec le badge **Local (Orange)**. La synchronisation permet de téléverser vos opérations sur les serveurs de l'agence.

### A. La bulle de notification
Sur l'écran d'accueil, l'icône de synchronisation en haut à droite affiche une bulle avec un chiffre (par exemple `12`). Cela signifie que vous avez 12 opérations enregistrées sur votre téléphone qui attendent de partir vers le serveur central.

### B. Comment lancer la synchronisation pas à pas
1. **Ouvrez l'écran de synchronisation** :
   * Touchez l'icône de synchronisation en haut à droite du tableau de bord (ou allez dans **Plus > Synchronisation manuelle**).
2. **Sélectionnez les données à envoyer** :
   * Vous voyez des onglets pour chaque catégorie : *Clients*, *Distributions*, *Recouvrements*, *Membres*, *Collectes*, *Livraisons*.
   * Vous pouvez cocher individuellement les lignes de votre choix, ou simplement appuyer sur **« Tout sélectionner »**.
3. **Lancez l'envoi** :
   * Touchez le gros bouton rond de synchronisation en bas à droite.
4. **La sécurité en 3 étapes simples** :
   Transférer de l'argent et des contrats est un acte important. L'application vous demande trois confirmations rapides :
   * Tapez votre mot de passe de session.
   * Recopiez le petit code à l'écran.
   * Cochez la case certifiant que vous avez bien vérifié vos montants.
   * Touchez **Valider** : une jauge défile pendant que vos données partent vers le serveur.
5. **Résultat immédiat** :
   * Toutes vos opérations validées prennent le badge **Synchronisé (Bleu)**. Elles sont désormais enregistrées pour toujours à l'agence !
   * Les cotisations et les compléments de solde d'une membre partent avant sa commande. Si une collecte n'est pas confirmée, la commande reste en attente.

### C. Que faire en cas d'erreur de synchronisation ?
Si une opération n'a pas pu partir (par exemple si un numéro de téléphone manquait sur une cliente) :
* L'opération n'est jamais perdue : elle est placée dans la boîte **Erreurs de synchronisation** (accessible via **Plus > Erreurs de synchronisation**).
* Touchez la ligne en échec : **Relancer l'envoi** renvoie l'opération. Pour une commande, les collectes de la membre partent d'abord.
* Un bouton **« Éditer le parent »** vous amène directement sur la fiche à corriger. Dès que vous avez corrigé le champ manquant, relancez la synchronisation : tout rentrera dans l'ordre !
* Si la cliente a déjà un compte à l'agence, le téléphone reprend ce compte (numéro et solde) et affiche un message qui le précise. Le compte local en double n'est pas créé une seconde fois. Si ce compte n'était pas encore actif, il le devient.

---

## 8. Fin de journée : bilan, rapport et versement de caisse

En fin de tournée, avant de remettre les espèces au caissier de l'agence, vous devez imprimer votre feuille de clôture journalière.

### A. Ouvrir votre rapport d'activité
* Sur l'écran d'accueil, touchez la case **Rapport** (ou allez dans **Plus > Rapport Journalier**).
* L'écran affiche la date du jour et calcule instantanément le résumé de tout ce que vous avez accompli :
  1. **Distributions** : nombre de ventes et valeur totale des marchandises remises.
  2. **Recouvrements** : nombre de clientes encaissées et total des mises perçues.
  3. **Nouveaux clients** : nombre de nouvelles personnes enrôlées dans la journée.
  4. **Avances encaissées** : acomptes en espèces perçus lors des ventes.
  5. **Tontine** : cotisations d'épargne collectées aujourd'hui. Les onglets du bas séparent les **Commandes** (passées aujourd'hui et pas encore remises : rien n'est encaissé) des **Livraisons** (remises aujourd'hui, même si la commande date d'un autre jour). Une commande remise plus tard passe des **Commandes** aux **Livraisons** du jour de la remise.
  6. **Reliquats nets** : solde des monnaies laissées ou déduites.

### B. Le chiffre le plus important : « Montant total à verser »
Au milieu de l'écran, un grand encadré bleu clair calcule automatiquement la somme exacte en espèces que vous devez avoir dans votre sacoche et remettre au caissier :

$$\text{Montant total à verser} = \text{Recouvrements} + \text{Avances} + \text{Tontine} + \text{Monnaie conservée} - \text{Avoirs utilisés}$$

La remise d'une commande tontine n'est pas un recouvrement. Elle figure dans l'onglet **Livraisons** et n'augmente pas ce total : les espèces ont déjà été comptées dans les cotisations.

Ce montant correspond très exactement aux espèces physiques que le caissier va compter dans vos mains. Aucun litige possible !

### C. Imprimer le ticket de clôture
1. En bas de l'écran, touchez le gros bouton vert **« Imprimer le Rapport »** (ou l'icône d'imprimante en haut).
2. Votre imprimante Bluetooth sort un ticket récapitulatif détaillé avec les totaux par catégorie, le montant net à verser et deux lignes de signature en bas : une pour vous, une pour le caissier.
3. Donnez les espèces et le ticket au caissier : votre journée de tournée est officiellement et parfaitement clôturée !

---

## 9. Sécurité et conseils pratiques pour le terrain

* **Chaque matin au démarrage** : l'application vous demande de valider votre **Code de consentement journalier**. C'est une signature numérique qui sécurise toutes les opérations que vous ferez au cours de la journée.
* **Batterie et imprimante Bluetooth** : pensez à recharger votre smartphone et votre imprimante thermique chaque soir. Si l'imprimante n'a plus de batterie pendant la tournée, pas de panique : les reçus restent enregistrés dans le téléphone et vous pourrez les réimprimer plus tard dès que l'imprimante sera branchée.
* **Mot de passe personnel** : ne donnez jamais votre mot de passe à un tiers. Toutes les opérations effectuées avec votre compte sur le téléphone engagent votre responsabilité financière personnelle.

---

## 10. Ancien portefeuille

1. Ouvrez **Plus**, section **Tontine**, puis **Ancien portefeuille**.
2. Touchez **Actualiser** lorsque vous avez du réseau : le téléphone enregistre une copie consultable ensuite, même hors ligne.
3. L'onglet **Tontine** liste vos anciens membres. Touchez un nom pour voir les collectes enregistrées à votre nom.
4. L'onglet **Crédit** liste les contrats transférés et vos recouvrements.
5. L'onglet **Agence** liste vos ventes comptant pour les clients que vous ne suivez plus en agence.
6. Ces écrans n'ont pas de bouton d'enregistrement. Une nouvelle collecte ou un nouveau recouvrement se fait depuis le portefeuille actuel.


\newpage



---

