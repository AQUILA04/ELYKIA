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
* **Filtres de statut client** : Par défaut, la liste affiche les clients **Actifs** (valides pour le cycle en cours). Des pastilles permettent de basculer vers les clients **Dormants** (à mettre à jour avant toute nouvelle opération), **Archivés** ou **Tous**.
* **Validation & Bascule** : Les profils autorisés accèdent à l'écran de paramétrage des règles de validation, de bascule annuelle et d'archivage via le bouton **« Validation & Bascule »**.
* **Origine** : Les pastilles **Tous** / **Espace client** permettent d'afficher uniquement les clients qui se sont inscrits eux-mêmes depuis l'application Espace Client. Dans le tableau, ces clients portent le badge **Espace client** à côté de leur nom.
* **Persistance de navigation** : La recherche, le commercial sélectionné, le statut, l'origine et la pagination sont conservés dans l'état de l'application lorsque vous ouvrez une fiche client et revenez à la liste.
* **Fiche Client PDF** : Dès qu'un commercial est filtré, le bouton **« Fiche Client PDF »** devient actif pour générer le document imprimable de son portefeuille clients.

### B. Indicateurs du bandeau supérieur
Quatre cartes KPIs résument la dynamique du portefeuille affiché :
1. **Clients enregistrés** : Nombre total de clients actifs (hors dossiers supprimés).
2. **Crédit en cours** : Nombre de clients ayant au moins une vente à crédit active en cours de remboursement.
3. **Membres tontine** : Nombre de clients souscripteurs d'un cycle d'épargne tontine.
4. **Sans crédit ni tontine** : Prospects ou clients n'ayant aucun engagement financier actif.

---

## 2. Enrôlement et renouvellement d'un client (Bouton + Ajouter / Mettre à jour pour continuer)

Pour créer un nouveau client, cliquez sur le bouton **« + Ajouter »** en haut à droite de la liste. Pour réactiver un client au statut **Dormant**, cliquez sur **« Renouveler »** depuis la liste ou sur **« Mettre à jour pour continuer »** sur sa fiche. Un récapitulatif en haut du formulaire indique en direct les éventuels critères manquants avant l'enregistrement.

<!-- CAPTURE À INSÉRER : Formulaire d'ajout client montrant l'envoi de la photo de profil, la saisie d'identité, la pièce justificative et les commerciaux. -->

### Section 1 : Identité
* **Photo de profil** :
  * Cliquez sur l'icône de l'appareil photo pour téléverser une photo d'identité (format JPG ou PNG, recadrage carré recommandé).
  * La photo est automatiquement convertie et enregistrée en base de données. Un bouton permet de la retirer ou de la remplacer si besoin.
* **Nom & Prénom** *(Obligatoires)* : Identité civile complète du client (les valeurs génériques ou incomplètes sont refusées). En mode renouvellement, le nom et le prénom d'une fiche déjà synchronisée sont vérifiés et protégés s'il existe déjà des opérations.
* **Adresse** *(Obligatoire)* : Adresse physique de résidence ou de commerce.
* **Numéro de téléphone** *(Obligatoire)* : Numéro principal du client (8 chiffres commençant par un préfixe national autorisé).
* **Confirmation téléphone** : Cochez la case **« Numéro vérifié avec le client »** après vérification directe avec la personne.

### Section 2 : Pièce d'identité
* **Type de pièce** *(Obligatoire)* : Sélection parmi les formats d'identification légaux actifs configurés par l'agence (par exemple : `Carte nationale d'identité`, `Carte d'électeur`, `Passeport`, `Carte e-ID`, `Permis de conduire`).
* **Numéro de pièce** *(Obligatoire)* : Numéro officiel d'enregistrement de la pièce d'identité (conforme à la longueur minimale requise).
* **Document numérisé (Fichier ou Webcam)** *(Obligatoire)* : Téléversez le scan/photo de la pièce d'identité (PDF, JPEG, PNG) ou capturez-le directement avec la **webcam** du poste.

### Section 3 : Informations personnelles
* **Date de naissance** *(Obligatoire)* :
  * **Contrôle d'âge minimum (18 ans par défaut)** : L'application vérifie automatiquement que le client atteint l'âge légal paramétré par l'agence à la date du jour.
* **Occupation** *(Obligatoire)* : Profession ou activité génératrice de revenus du client (ex: commerçante, couturière, artisan, etc.).
* **Localité** *(Obligatoire)* : Sélection avec autocomplétion intelligente parmi le référentiel des localités et quartiers enregistrés dans ELYKIA.

### Section 4 : Personne à contacter (Garant / Proche)
* **Nom complet** *(Obligatoire)* : Identité de la personne de confiance à contacter en cas d'injoignabilité.
* **Téléphone & Adresse** *(Obligatoires)* : Numéro valide (8 chiffres, préfixe national autorisé) et adresse de la personne à contacter.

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

Cliquez sur **« Enregistrer »** pour créer ou renouveler le dossier client. Dès validation, un client **Dormant** repasse immédiatement au statut **Actif** pour le cycle en cours (badge **Client 2027**).

---

## 3. Consultation détaillée du client (Fiche client 360°)

En cliquant sur le nom d'un client dans la liste, vous accédez à sa **Fiche Client Détaillée**, structurée pour offrir une vue à 360 degrés de sa solvabilité :

<!-- CAPTURE À INSÉRER : Fiche client détaillée avec panneau d'identité, indicateurs financiers d'achats et onglets Achats / Historiques / En Attente. -->

### A. Synthèse d'en-tête
* **Bandeau de statut** : Si le client est **Dormant**, un bandeau d'avertissement propose le bouton **« Mettre à jour pour continuer »** afin de renouveler sa fiche avant toute nouvelle vente, commande ou adhésion tontine. Les encaissements sur les opérations déjà ouvertes restent possibles. Un client sans opération en cours peut également être **Archivé** par un profil autorisé.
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

### B. Onglets chronologiques et historique des modifications
1. **Onglet « Achats »** : Liste détaillée des crédits actuellement en cours de remboursement, avec la référence, les articles associés, la mise journalière, le montant total et le reste à payer.
2. **Onglet « Historiques »** : Archives de l'ensemble des crédits soldés (entièrement remboursés) ou annulés dans le passé, permettant d'apprécier la ponctualité historique du client.
3. **Onglet « En Attente »** : Dossiers de vente créés ou validés par la gestion en attente de démarrage ou de livraison de marchandise.
4. **Onglet « Historique des états & modifications »** : Journal chronologique des changements de statut (actif, dormant, renouvelé, archivé) et des modifications de champs effectuées sur la fiche (auteur, date, canal Web/Mobile et ancienne/nouvelle valeur).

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

# Stock commercial (Demandes, Suivi & Retours)

Le **Stock Commercial** représente la marchandise physique effectivement confiée à un agent commercial pour réaliser ses ventes sur le terrain. L'agent est personnellement et financièrement comptable des articles mis à sa disposition jusqu'à leur vente enregistrée ou leur réintégration au magasin central.

---

## 1. Demander du stock au magasin (Menu Stock Commercial > Demandes de sortie)

Pour s'approvisionner, le commercial ou son responsable initie une **Demande de sortie stock**.

Sous le titre de **Demandes de sortie**, **Stock** et **Retours**, le sélecteur **Crédit** / **Tontine** affiche soit le stock des ventes, soit le stock des livraisons tontine. Cliquez sur le choix voulu avant de créer une demande, de consulter le stock ou d'enregistrer un retour.

<!-- CAPTURE À INSÉRER : Formulaire Nouvelle demande de sortie stock avec sélection des articles, quantités et bouton d'envoi. -->

### A. Création de la demande (Bouton + Nouvelle demande)
1. Dans le menu latéral gauche, ouvrez **Stock Commercial > Demandes de sortie** et cliquez sur le bouton bleu **« + Nouvelle demande »** (si ce bouton n'apparaît pas, vous ne disposez pas des habilitations requises). En tant que commercial, vous visualisez uniquement vos propres demandes ; en tant que gestionnaire, vous avez la visibilité sur l'ensemble des commerciaux de l'agence.
2. Sélectionnez le commercial destinataire (pré-rempli à votre nom pour un commercial).
3. Ajoutez les articles souhaités dans la grille et indiquez pour chacun la quantité requise.
4. Cliquez sur **« Enregistrer »**.
5. Sur la liste, cliquez sur **« Voir »** : la référence s'affiche en haut, avec les articles et les quantités. **« Télécharger »** enregistre la fiche de cette demande.

### B. Cycle de vie de la demande
* **Statut En attente (Créée)** :
  * La demande est enregistrée et transmise pour arbitrage.
  * Tant qu'elle n'est pas validée, le commercial ou le gestionnaire peut la **Modifier** (icône crayon) ou l'**Annuler** (icône croix rouge).
  * Le gestionnaire peut la **Valider** (icône coche verte) ou la **Refuser**.
* **Statut Validée** :
  * Le gestionnaire a autorisé la sortie. La demande est transmise au magasin dépôt.
  * Les articles sont physiquement préparés par le magasinier.
* **Remise** :
  * Le magasin prépare la demande, puis la remet. Vous indiquez votre nom lorsque la marchandise vous est confiée.
  * **Effet immédiat** : Les articles sont crédités dans votre **Stock**. Le sélecteur **Crédit** / **Tontine** sépare le stock des ventes et le stock des livraisons tontine. La date et l'heure de remise sont figées.

---

## 2. Stock commercial (Menu Stock Commercial > Stock)

Le menu **Stock Commercial > Stock** ouvre le stock confié au commercial. Un gestionnaire voit toute l'équipe ; un commercial arrive directement sur **sa fiche**. Le sélecteur **Crédit** / **Tontine** affiche le stock de l'activité choisie.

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
| **Articles et stock disponible** | Les articles sont déduits du **Stock Commercial** de l'agent, activité **Crédit**. Seuls les articles que le commercial a effectivement en sa possession pour les ventes peuvent être vendus. | Les articles sont pris dans le stock du magasin. Une fois la vente enregistrée, ces quantités ne peuvent plus être vendues une seconde fois. Le magasin remet ensuite la marchandise. |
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
1. **Créer une commande** : Cliquez sur **Créer une commande**, sélectionnez le client et ajoutez les articles souhaités avec leurs quantités. Si le stock d’un article ne suffit pas, les substituts de la même catégorie encore disponibles sont proposés. Choisissez-en un : il garde son propre prix.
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

Le module **Tontines** gère l'épargne collective et les cotisations annuelles des clients ELYKIA. Il permet d'inscrire des membres, de suivre leurs versements quotidiens sur un cycle annuel de 11 mois (de janvier à novembre), de vérifier la conformité de leurs carnets physiques, d'effectuer des contrôles sur le terrain, d'organiser la remise des articles de fin d'année et d'assurer l'archivage propre des campagnes passées.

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
| **Tontines > Commandes** | Les commandes encore ouvertes, avec leur date prévue. | Annuler une commande pas encore remise, ou changer seulement la date prévue. |
| **Tontines > Pilotage des livraisons** | L'étape de chaque membre : commande, sortie, marchandise, remise. | Voir qui reste à servir, y compris après la clôture de session. |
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
- **Session ouverte** : Les inscriptions, cotisations, ajustements de mise et vérifications de carnet sont accessibles.
- **Livraisons en cours** : La session est fermée aux nouvelles cotisations. Les remises d'articles restent possibles.
- **Session terminée** : Consultation seule. Un bandeau rappelle que les modifications sont désactivées.
- **Comparaison pluriannuelle** : Le bouton **Comparer** vous permet de sélectionner de 2 à 5 années pour observer l'évolution du nombre d'adhérents et des montants collectés de la session annuelle de chaque année.

### Plusieurs sessions dans l'année
La session annuelle, du 1er janvier au 30 novembre, est ouverte d'elle-même pour l'année. D'autres sessions peuvent exister en parallèle, par exemple pour Pâques, les vacances ou un événement.

1. Sur **Tontines > Liste**, ouvrez la liste **Session**.
2. Chaque ligne affiche le nom, la date de début, la date de fin et l'état.
3. Si le bouton **Nouvelle session** est affiché, saisissez le nom, la date de début et la date de fin. Le code est facultatif. Appuyez sur **Créer**.
4. Choisissez la session dans la liste avant **Ajouter un Membre** ou **Ajout Multiple**. L'inscription est enregistrée sur la session affichée.
5. Un même client peut être membre de plusieurs sessions en même temps.
6. Le bouton **Paramètres**, lorsqu'il est affiché, modifie le nom et les dates de la session ouverte sélectionnée.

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
- **Inscription individuelle** : Cliquez sur **Ajouter un Membre**, sélectionnez le client dans la liste, indiquez le montant de sa mise journalière (par exemple 500 ou 1 000 FCFA), ajoutez si besoin une observation dans **Notes**, puis enregistrez. La mise est d’au moins **100 FCFA par jour**, en formule libre comme en pack, même si le membre verse à la semaine ou au mois : on saisit toujours la mise d’un jour.
- **Adhésion avec un ou plusieurs packs** : sur le web comme sur le téléphone, cochez les packs voulus. La mise devient la somme des mises des packs et ne se saisit plus. Sans pack coché, l’adhésion est en formule libre.
- **Versement d’un membre à plusieurs packs** : un multiple de la mise totale couvre tous les packs. Pour un autre montant, cochez les packs que le versement couvre ; il doit être un multiple de leur mise. Sinon la collecte est refusée, aussi hors ligne. La note est conservée sur la fiche du membre, avec la première période de mise.
- **Inscriptions multiples** : En début de campagne, le bouton **Ajout Multiple** permet d'enrôler rapidement plusieurs adhérents à la chaîne.
- **Auto-inscription Espace Client** : Les clients peuvent aussi rejoindre la session depuis l’application **Espace Client** (écran **Mes tontines** → **Rejoindre la session**). Leur premier paiement Mobile Money éventuel apparaît dans **Paiements clients** > **Cotisations tontine** pour validation.
- **Commercial tontine obligatoire** : Le client doit avoir un **commercial tontine** sur sa fiche pour être inscrit. Sinon, le message « Le client n'a pas de commercial tontine associé : impossible d'enregistrer l'adhésion. » s'affiche : renseignez d'abord le commercial tontine du client, puis recommencez.
- **Rapport journalier** : Chaque adhésion, y compris une auto-inscription depuis l’Espace Client, est comptée dans la case **Tontine Adhésions** du rapport journalier du commercial tontine du client.

---

### Inscription par le chef de recouvrement et prise en charge

Le chef de recouvrement et le gestionnaire peuvent inscrire un membre depuis **Tontines > Nouvelle adhésion**, pendant la collecte et après sa clôture, jusqu'à ce que l'édition soit soldée.

* Après la clôture, le **contrôle de carnet** est obligatoire : ajoutez chaque mois lu sur le carnet, avec le commercial et le montant.
* Une inscription faite par le chef de recouvrement attend la **prise en charge** du commercial du client. Pendant ce temps, les cotisations continuent, mais la commande, la remise et le solde sans livraison sont bloqués.
* Dans **Tontines > Prises en charge**, le commercial touche **Prendre en charge**, ou saisit un motif puis **Refuser**.
* Après un refus, le gestionnaire **réattribue** l'inscription à un autre commercial ou l'**annule** (seulement sans cotisation).
* Le gestionnaire peut cocher **Acceptation directe** : les inscriptions du chef sont alors prises en charge sans attendre.
* Le chef de recouvrement choisit le pack à l'inscription ; il ne le change plus ensuite.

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

### 5. Progression sur les 11 mois (Janvier à Novembre)
Le cycle annuel de tontine compte 11 mois d'épargne (pour les nouvelles sessions). Chaque mois nécessite **31 jours de mise** pour être considéré comme validé :
- Une grille présente les 11 mois de l'année (*Janvier, Février, Mars, Avril, Mai, Juin, Juillet, Août, Septembre, Octobre, Novembre*).
- **Mois validé** : Pastille verte cochée dès que les 31 jours de cotisation sont atteints.
- **Mois en cours** : Jauge animée montrant l'avancement exact (ex. `21/31 j`).
- **Mois à venir** : Mois futurs en attente.

### 6. Synthèse des collectes et pastilles journalières
Un tableau liste chaque mois. Le mois le plus récent est en haut. Les mois plus anciens suivent, jusqu'à janvier.
- Le nombre de cotisations et le montant total en FCFA.
- **Des pastilles numérotées** : Chaque pastille représente un jour complet de mise acquis par le membre, calculé d'après sa mise journalière en vigueur.

### 7. Historique des changements de mise
Si la mise quotidienne du membre est modifiée en cours d'année (par exemple de 500 à 1 000 FCFA), un tableau retrace chaque période : date de début, date de fin éventuelle, montant de la mise, statut en cours ou clôturé, date d'enregistrement et **Note**.

Pour modifier la mise et garder une trace de la demande du membre :
1. Sur la fiche du membre, cliquez sur **Modifier**.
2. Dans la fenêtre **Modifier la mise du membre**, saisissez la nouvelle **Mise par jour** (au moins 100 FCFA).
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
   - La fenêtre affiche le **Solde disponible** (déjà encaissé) et le **Solde prévisionnel** (estimation de fin d'année si chaque mois est cotisé en entier). Le panier peut aller jusqu'à ce prévisionnel, même si l'épargne déjà encaissée est plus basse. Il ne peut pas aller au-delà : le **Reste au plafond** passe en dessous de zéro et l'enregistrement est refusé.
   - Choisissez la source des articles : **Catalogue général** (pas besoin que le commercial ait déjà du stock tontine) ou **Stock tontine de** son commercial. Le stock affiche, pour chaque article, **Disponible**, **Réservé** (déjà commandé par d'autres membres pas encore livrés) et **Libre**, à titre indicatif. **Ajouter** met l'article dans la commande ; une commande ne sort rien du stock, seule la remise le décompte.
   - Pour chaque article, la liste **Offre** propose l'unité, le gros, le demi-gros lorsqu'il existe, et les offres libres de la fiche (par exemple 3 unités pour 250). Le montant retenu est le prix de l'offre, pas un prix unitaire recalculé.
   - Si les articles choisis coûtent moins que le solde déjà encaissé, la différence reste conservée comme **Solde non utilisé** au profit du client.
   - Sous le panier, **Date de livraison prévue (facultatif)** fixe le jour de remise prévu avec le membre. Laissez-la vide si la date n'est pas encore connue.
   - Le dossier passe au statut **En attente**.
   - Une confirmation propose de **télécharger le reçu**. Le document reprend la référence, la membre, les articles, les quantités et le montant total. Un code discret en bas du reçu permet de le vérifier plus tard dans Elykia.
   - Sur la fiche, **Télécharger le reçu** ressort le même document. Après une réduction du panier, la même proposition s'affiche.

   - **Livraison directe** (session clôturée seulement) : la fenêtre s'ouvre sur le **Stock tontine** du commercial. **Livraison directe** enregistre, valide et remet la commande en une seule fois : le stock est décompté et le reliquat versé sur le compte du client. Le bouton n'est actif que si tous les articles viennent de ce stock, dans la limite de la quantité **Disponible**, et si le **Solde disponible** couvre le total ; sinon la raison s'affiche sous le panier et seule **Enregistrer la commande** reste possible.

2. **Modifier la commande** :
   - Tant que la commande n'est pas livrée et que la session n'est pas terminée, **Modifier la commande** rouvre la fenêtre avec les articles déjà commandés (offre et quantité reprises).
   - Ajoutez des articles du stock tontine ou du catalogue, changez les quantités ou la date prévue, puis **Enregistrer les modifications**. Le total ne peut pas dépasser le plafond (le plus grand du solde prévisionnel et du solde disponible).
   - Si la commande est déjà dans une demande de stock, un message l'annonce avant l'enregistrement. Quand la demande ne contient que cette commande, elle est annulée. Quand elle regroupe d'autres commandes, seule celle-ci en sort et les autres restent. Une demande déjà livrée ne change pas. Il faudra refaire une demande de stock pour la commande modifiée.

3. **Valider la Livraison** :
   - Un responsable examine la sélection et clique sur **Valider la Livraison**. Le statut passe à **Validé**.

4. **Livrer** :
   - Une fois la session clôturée, au moment de la remise en mains propres, cliquez sur **Livrer**. Le bouton est proposé pour une commande en attente comme pour une commande validée, comme sur le mobile.
   - La fenêtre **Livrer la commande** s'ouvre : articles, **Plafond de la commande** (le plus grand du solde prévisionnel et du solde net), **Solde net cotisé**, **Montant de la commande**, puis **Reste à payer** ou **Reliquat à restituer**. Une commande au-dessus du plafond ne peut pas être livrée : réduisez-la.
   - **Confirmer la livraison** n'est possible que si le solde couvre la commande. Sinon, cliquez sur **Réduire la commande** : retirez ou diminuez des articles jusqu'à ce que le total tienne dans le solde, enregistrez, puis cliquez de nouveau sur **Livrer**. Le complément de cotisation au moment de la remise se fait sur l'application mobile.
   - Après la confirmation, **Télécharger le reçu** donne le reçu de remise : **Solde net cotisé**, **Total utilisé** et **Total restant**.
   - Cette action déduit définitivement les articles du **stock tontine** du commercial et clôture le dossier du membre. Le commercial doit donc avoir reçu les articles via une demande de stock tontine avant la remise.
   - Tant que la commande n'est pas remise, la fiche indique **Pas encore livrée** à la place de la date de livraison.
   - La fiche conserve la preuve complète : date, commercial ayant servi le client et détail des articles livrés. La date de livraison prévue, si elle a été choisie, s'affiche aussi sous **Livraison prévue le**.
   - Après la clôture, une livraison directe suit le même plafond : le panier peut aller jusqu'au solde prévisionnel de l'année, et la remise attend que le solde disponible couvre ce panier.
5. **Soldes de la commande** (bloc **Livraison de Fin d'Année** de la fiche et reçu PDF **Télécharger le reçu**) :
   - Avant la remise : **Solde net cotisé** (cotisations moins la part société, compléments inclus), **Montant de la commande**, puis **Reste à payer** si la commande dépasse le solde, ou **Reliquat à restituer** si elle lui est inférieure.
   - Après la remise : **Solde net cotisé**, **Total utilisé** et **Total restant** (0 si tout le solde a servi).

### Surplus d'un pack : espèces ou compte client

À la remise d'un pack, quand le solde net dépasse le prix :

- **Mise d'au moins 200 FCFA par jour** : le membre reçoit les articles et le surplus **en espèces**. La sortie du **coffre** de l'agence est enregistrée dans la même opération. Si le coffre ne la couvre pas, rien n'est remis : ni stock, ni vente, ni livraison.
- **Mise sous 200** : pas d'espèces. Vous pouvez ajouter des articles pour absorber l'écart ; sinon la somme va sur le compte client.
- **Plusieurs packs** : les mises des packs commencés le même jour s'additionnent ; sinon chaque pack est jugé sur sa propre mise.
- **Formule libre** : le reliquat va sur le compte client.

**Plusieurs packs.** Si le solde net couvre le total des prix, la remise se fait sans répartition à la main. Sinon, le surplus d'un pack couvre le manque d'un autre ; pour un pack encore insuffisant, complétez le solde ou réduisez ses articles.

La liste des articles d'un membre en pack se limite à ceux du pack (ou à un substitut accepté), sauf pour absorber un écart sous 200. Une livraison avec espèces remises ne peut plus être annulée.

### Consulter l'ensemble des livraisons (Menu Tontines > Livraison)
Dans le menu latéral gauche, cliquez sur **Tontines** puis sur **Livraison**. Cet espace centralise toutes les opérations de distribution de l'agence :
- Indicateurs globaux : nombre de colis livrés, montant total distribué, livraisons restant à honorer, soldes non utilisés.
- Filtres temporels (ce jour, cette semaine, ce mois, plage de dates) et filtre par commercial.
- Recherche instantanée par nom ou référence de client.
- **Reçu** sur une ligne télécharge le reçu de la commande. La colonne **Prévue le** donne la date de livraison prévue, quand elle a été choisie.
- **Sans date prévue** : cochez cette case pour ne voir que les commandes dont la date prévue est vide.
- **Membres à livrer le** : choisissez une date, puis cliquez sur **PDF**. Le document liste les membres dont la livraison est prévue ce jour-là et qui ne sont pas encore livrés : membre, téléphone et quartier, commande et statut, articles, montant, solde net, reste à payer, et une case **Remis** à cocher sur le terrain. Les membres sont classés par commercial, puis par quartier. Avec un commercial choisi dans le filtre, seules ses commandes y figurent.
- **Vérifier un reçu** : saisissez le code imprimé sur le document. Elykia affiche la référence, la membre, la date, le statut, le commercial, le montant et les articles. Si le code est inconnu, le message indique que ce reçu ne provient pas d'Elykia. Un reçu recopié avec un autre montant ne correspond pas à cet affichage.

1. Cochez les lignes **En attente** de la page, puis cliquez sur **Valider la sélection**. Le statut passe à **Validée**.
2. **Tout valider** valide toutes les livraisons **En attente** de la période, de la recherche et du commercial choisi. Une confirmation indique le nombre.
3. **Faire une demande de stock** regroupe les commandes cochées d'un même commercial en une seule demande de sortie tontine. Un article peut figurer sur plusieurs lignes : une par conditionnement choisi dans les commandes (unité, gros, demi-gros ou offre) et par prix. Les quantités d'un même conditionnement et d'un même prix s'additionnent. Le montant de chaque ligne reprend celui des commandes. Le magasinier livre ensuite ce commercial en une seule opération.
4. **Demande de stock (en attente)** prépare la même demande pour toutes les livraisons **En attente** du filtre, qui ne sont pas déjà dans une demande de stock. La fenêtre rappelle, par commercial, chaque article avec son conditionnement, sa quantité et son montant.
5. Quand la demande de stock est validée, les commandes liées encore **En attente** passent à **Validée**. La remise au membre se fait toujours avec **Livrer**, sur la fiche du membre.

### Commandes de pack créées à la clôture

Quand la collecte d'une session est clôturée, une **commande en attente** est créée pour chaque membre en pack, avec les articles de tous ses packs au prix des packs. Validez-les par lot comme les autres commandes. Un membre qui attend sa prise en charge n'a pas de commande : elle est créée à la prise en charge. Si la commande existe déjà, rien n'est ajouté.

### Commandes, date prévue et annulation
1. Ouvrez **Tontines > Commandes**.
2. Sur une commande pas encore remise, **Changer la date prévue** enregistre uniquement le jour convenu. Les articles et le montant restent les mêmes.
3. **Annuler la commande** retire la commande. Une nouvelle commande peut ensuite être saisie pour le même membre.
4. **Tontines > Remises** liste les remises faites. **Annuler la livraison** n'apparaît que pour une remise déjà faite : indiquez le motif. La vente est défaite, le stock tontine du commercial revient, le crédit échu éventuellement imputé retrouve son reste, et une nouvelle remise redevient possible.
5. **Tontines > Pilotage des livraisons** montre, pour chaque membre, s'il a une commande, si la marchandise est chez le commercial, et s'il a déjà été remis.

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

---

## 9. Refonte du module Tontine : pilotage, clôture automatique et nouveaux écrans

Le module **Tontine** propose un espace unifié découpé en **15 écrans** accessibles depuis le menu du module :

| Écran | Rôle métier |
|---|---|
| **Vue d'ensemble** (`/tontine`) | Indicateurs clés de pilotage : épargne détenue (passif clients), part société acquise (règle unique **V3**), couverture marchandise et stock commercial continu, taux de collecte, membres dormants, pipeline des commandes et points d'attention. |
| **Sessions** (`/tontine/sessions`) | Une **session annuelle par agence et par année** plus les sessions extraordinaires (ex. Tabaski, Noël). Chaque session affiche le droit d’entrée de l’inscription interne et celui de l’espace client. **0** s’affiche **Adhésion gratuite**. Le bouton **Tarifs** permet de corriger ces montants tant que la session est ouverte. Les membres déjà inscrits gardent le montant de leur fiche. |
| **Membres & Fiche membre** (`/tontine/members`, `/tontine/members/:id`) | Liste paginée avec totaux, filtre **Dormants**, fiche complète avec onglets Cotisations (deux dates), Part société V3 et **Solde sans livraison**. |
| **Nouvelle adhésion** (`/tontine/enroll`) | Inscription d'un client dans une session ouverte (unicité par client et par session). Le client se choisit uniquement dans la recherche. Si le droit d’entrée interne est supérieur à 0, l’écran l’affiche et demande de confirmer l’encaissement. S’il vaut 0, l’inscription se fait sans cette confirmation. |
| **Collectes & Saisir une collecte** (`/tontine/collections`, `/tontine/collections/new`) | Registre paginé distinguant le **jour d'encaissement** (qui alimente le registre « à verser » Finance) et le **jour de cotisation** (qui peut être passé lors d'un rattrapage dans la limite de `TONTINE_CATCHUP_MAX_DAYS` jours et du plafond `TONTINE_COLLECTION_MAX_FACTOR` mises). Reçu PDF à la demande avec code d'authenticité `ELY-XXXX-XXXX` vérifiable. |
| **Contrôle de carnet** (`/tontine/carnets`) | Visa des carnets physiques en masse et export PDF de tournée. |
| **Part société** (`/tontine/society-share`) | Politique unique **V3** (une mise par mois entamé, puis une mise par bloc de 31 jours) et validation unitaire ou par lot. |
| **Commandes** (`/tontine/orders`) | Pipeline explicite **À commander → En attente de validation (`ORDER_AWAITING`) → Validée (`VALIDATED`) → Prête (`READY`) → Remise (`DELIVERED`)**. Validation par lot et marquage **Prête** par le magasinier. |
| **Remises** (`/tontine/handovers`) | Remise au client par le commercial dans une **transaction unique** : consommation du stock commercial continu (activité `TONTINE`, coût FIFO), création de la vente tontine soldée et crédit automatique du reliquat sur le compte client. |
| **Demandes et rejets** (`/tontine/inbox`) | Trois onglets : **Demandes d'annulation de collecte** (demandées par le commercial, visibles par gestionnaire / chef de recouvrement / secrétaire, décidées par l'**administrateur seul**, permises même après versement au guichet mais refusées si une commande validée n'est plus couverte), **Demandes d'adhésion** issues de l'espace client (client, pack ou formule libre, mise, droit d'entrée de la session — **Adhésion gratuite** si le tarif vaut 0 — avec l'état du paiement : à payer, déclaré, encaissé ou à régulariser. L'acceptation exige un droit déclaré ou encaissé lorsque le tarif est supérieur à 0. Un droit déclaré montre le numéro et la référence à rapprocher avant d’accepter. Le montant du membre est celui de la demande, même si le tarif de la session a changé depuis. Un refus ou une expiration après une déclaration ou un paiement affiche **Remboursé** ou **Action manuelle** ; choisissez **Action manuelle** quand l’argent déclaré n’a jamais été reçu) et **Synchronisations rejetées** (historique en lecture seule sans litige : le commercial corrige et renvoie). |
| **Clôture de session** (`/tontine/closure`) | Préparation en lecture seule sur **7 points de contrôle**, **clôture automatique** à la date de fin de la session par agence, prolongation motivée, réouverture exceptionnelle motivée réservée à l'administrateur et **Fiche de clôture PDF**. |
| **Paramètres** (`/tontine/settings`) | Réglage des paramètres métier (`TONTINE_CATCHUP_MAX_DAYS`, `TONTINE_DORMANT_DAYS`, `TONTINE_COLLECTION_MAX_FACTOR`, `TONTINE_AUTO_CLOSE_ENABLED`, `TONTINE_ORDER_AUTO_VALIDATION`) et **grille tarifaire tontine** distincte du crédit. |
| **Outils d'administration** (`/tontine/admin-tools`) | Double validation obligatoire (**Gestionnaire + Administrateur**, deux utilisateurs distincts) avec aperçu chiffré et motif pour les opérations lourdes. |

### Solder un membre sans livraison
Lorsqu'un membre d'une session clôturée renonce à la marchandise (déménagement, motif motivé), un responsable habilité peut **Solder sans livraison** depuis la fiche membre. Sur le téléphone, il faut du réseau, et le membre comme ses cotisations doivent déjà être synchronisés :
1. La part société acquise est retenue.
2. Le solde disponible est crédité sur le **compte client**.
3. Le membre passe à l'état **Soldé sans livraison**. Lorsque tous les membres d'une session sont livrés ou soldés sans livraison, la session passe automatiquement à l'état **Soldée**.



---

## Priorité du crédit échu à la livraison tontine

Lors de la remise des articles d'une session tontine clôturée, si le membre possède un ou plusieurs crédits de vente **échus non soldés** (date de fin dépassée et reste à payer > 0) :

1. La cotisation tontine disponible (après part société) est imputée en priorité sur le crédit échu le plus ancien, puis sur les suivants.
2. **Si la cotisation ne suffit pas à solder le crédit échu** : l'intégralité du disponible est affectée au crédit ; le membre passe à l'état **Soldé sans livraison** et aucune marchandise tontine n'est remise.
3. **S'il reste un disponible après règlement du crédit échu** : ce reste devient le plafond d'articles livrables. Si la commande dépasse ce reste, elle doit être réduite avant la remise.
4. Sur la fiche membre, **Annuler le solde sans marchandise** extourne le crédit imputé et restitue le disponible tontine. Cette action n’est proposée que lorsque le membre est **Soldé sans livraison** après imputation du crédit échu.
5. Si une remise déjà faite est annulée depuis **Tontines > Remises**, le crédit échu imputé à cette remise retrouve aussi son reste, une seule fois. Le crédit réapparaît alors parmi les crédits en cours.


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
* **Nouvelle Distribution** : pour faire une vente à crédit tout de suite. Si l’agence a activé la vente uniquement par commande, cette case n’ouvre plus la vente directe : créez une commande, puis livrez-la.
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

### A. Consulter et rechercher une cliente (Clients 2027 & Clients existants)
1. Dans la barre du bas de l'écran, touchez l'onglet **Clients**.
2. Deux onglets séparent votre portefeuille :
   * **Clients 2027** *(ouvert par défaut à chaque visite)* : affiche uniquement vos clientes actives pour le cycle en cours (nouvelles clientes ou clientes existantes déjà renouvelées). Si la liste est vide au démarrage d'un nouveau cycle, touchez **« Voir les clients existants »** pour réactiver vos clientes fidèles ou **« + »** pour enrôler une nouvelle cliente.
   * **Clients existants** : affiche vos clientes au statut **Dormant** issues de l'exercice précédent. Les clientes archivées ne sont pas affichées sur le téléphone.
3. **Pour retrouver une cliente rapidement** : tapez son nom, son prénom, son numéro de téléphone ou son numéro de pièce d'identité dans la barre de recherche tout en haut.
4. **Retrouver une cliente de l'agence** : touchez le bouton **« Rechercher dans l'agence »** et saisissez son numéro de téléphone ou son numéro de pièce exact (connexion requise) pour retrouver une cliente de l'agence et la rattacher à votre tournée avant de la renouveler.
5. **Utiliser les filtres rapides (pastilles sous la recherche)** :
   * **Tous** : affiche l'ensemble des clientes de l'onglet choisi.
   * **Crédit en cours** : n'affiche que les clientes qui ont un achat à crédit en train d'être remboursé.
   * **Nouveau** : affiche les clientes que vous venez d'inscrire sur votre téléphone et qui ne sont pas encore synchronisées.
   * **Par Quartier** : classe vos clientes par ordre alphabétique de quartier pour organiser votre tournée.
6. **Comprendre les badges colorés sur chaque fiche cliente** :
   * Badge **Dormant** : la cliente doit être mise à jour avant une nouvelle vente, commande ou adhésion tontine.
   * Badge **Renouvellement en attente** : la fiche a été renouvelée hors ligne et partira en priorité à la prochaine synchronisation.
   * Badge **Crédit** : la cliente a une vente en cours de remboursement.
   * Badge **Local (Orange)** : la cliente est enregistrée sur votre smartphone mais pas encore envoyée au serveur central.
   * Badge **Synchronisé (Bleu)** : la cliente est validée et enregistrée sur le serveur de l'agence.

### B. Voir le dossier complet et renouveler une cliente existante
Touchez le nom d'une cliente dans la liste pour ouvrir son dossier. Vous y trouvez trois onglets faciles à lire :
* **Bandeau de renouvellement (cliente Dormante)** : si la cliente est au statut **Dormant**, un bandeau propose le bouton **« Mettre à jour pour continuer »**. Tant qu'elle n'est pas renouvelée, vous pouvez toujours encaisser ses crédits ou cotisations déjà en cours, mais aucune nouvelle vente ou adhésion tontine n'est autorisée.
* **Renouveler même sans réseau** : touchez **« Mettre à jour pour continuer »**, complétez ou vérifiez tous les champs demandés (identité, téléphone vérifié avec la cliente, pièce d'identité avec photo, date de naissance, garant et GPS), puis enregistrez. La cliente passe immédiatement dans **Clients 2027** et vous pouvez lui faire une vente dans la foulée. Lors de la synchronisation, le renouvellement est envoyé en premier avant la nouvelle vente. Si le serveur refuse le renouvellement (par exemple un champ invalide), la cliente repasse en **Dormant** avec la raison affichée. La vente déjà saisie part quand même : elle n’est ni effacée ni bloquée.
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
   * Tapez son Nom, son Prénom et son Métier (les mentions génériques ou incomplètes sont refusées).
   * Indiquez sa date de naissance : l'application vérifie automatiquement que la cliente atteint l'âge légal requis (18 ans par défaut).
   * Écrivez son numéro de téléphone (8 chiffres avec un préfixe national autorisé) et activez l'interrupteur **« Numéro vérifié avec le client »**. L'application vérifie immédiatement que ce numéro n'appartient pas déjà à une autre cliente.
4. **Photographiez sa pièce d'identité** *(Obligatoire)* :
   * Choisissez le type de pièce dans la liste configurée par l'agence (par exemple *CNI*, *Passeport*, *Carte d'électeur*, *Carte e-ID* ou *Permis de conduire*).
   * Tapez le numéro inscrit sur sa pièce.
   * Touchez le bouton photo pour photographier le document.
5. **Enregistrez son adresse et sa position géographique** :
   * Tapez son adresse exacte et choisissez son quartier dans la liste déroulante.
   * Appuyez sur le bouton vert **« Obtenir la position GPS »** : le téléphone capte automatiquement les coordonnées précises de son domicile ou de sa boutique.
6. **Indiquez son garant** *(Obligatoire)* : écrivez le nom complet, le numéro de téléphone valide et l'adresse de sa personne garante.
7. **Vérifiez la liste de contrôle et validez** : le bandeau de contrôle en bas du formulaire vous indique immédiatement s'il manque un critère obligatoire. Appuyez sur le bouton vert **Enregistrer**.
   * La cliente est instantanément créée dans **Clients 2027** avec le badge **Local**. Vous pouvez immédiatement lui faire une vente ou l'inscrire à la tontine, même au fin fond d'un village sans réseau Internet !
   * Note : dans le sélecteur de cliente d'une vente, commande ou tontine, seules vos clientes actives de **Clients 2027** apparaissent. Pour servir une cliente existante, ouvrez d'abord l'onglet **Clients existants** pour la renouveler.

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
   * **Refusée** : la vente n'a pas été acceptée à la synchronisation. Le motif s'affiche sous la ligne. Corrigez la vente, puis renvoyez-la.
   * Badge **Local** : la vente est enregistrée sur votre téléphone en attente de synchronisation.
   * Badge **Synchronisé** : la vente est scellée sur le serveur central.

### B. Enregistrer une nouvelle vente à crédit pas à pas
1. **Ouvrez la vente** :
   * Sur l'accueil, touchez la case **Nouvelle Distribution**, ou dans l'onglet **Distributions**, appuyez sur le bouton rond jaune (**+**).
   * Si la vente directe est fermée, ouvrez **Commandes**, créez la commande, puis livrez-la.
   * Un dossier marqué inactif reste visible. Vous pouvez le consulter. Vous ne pouvez plus y enregistrer une nouvelle vente, une commande, une mise ou une opération tontine tant que le gestionnaire ne l’a pas réactivé.
2. **Choisissez la cliente** :
   * Touchez **Sélectionner un client**.
   * Tapez son nom et touchez sa fiche.
   * *Règle de protection* : si la cliente a déjà un crédit non terminé, l'application vous avertit. Tant que les crédits professionnel et événement ne sont pas proposés, un seul crédit personnel est possible.
   * Lorsque l'écran propose **Personnel**, **Professionnel** ou **Événement**, choisissez le type. Un seul crédit ouvert est possible pour chacun. L'écran indique le plafond du type choisi. Le personnel reste plafonné à 35 000 FCFA. Le professionnel et l'événement sont plafonnés à 6 fois le solde de l'adhésion. Synchronisez vos données pour récupérer les adhésions à jour.
3. **Choisissez les articles dans votre sacoche** :
   * La liste affiche les articles que vous avez physiquement sur vous pour les ventes à crédit.
   * Appuyez sur **+** ou **-** pour régler les quantités. Vous ne pouvez pas vendre plus d'articles que ce que vous avez réellement dans votre stock crédit.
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
* En modifiant, chaque article déjà vendu garde son prix. Le **Stock disponible** affiché compte ce que vous avez sur vous, plus ce que cette vente contient déjà.
* La correction n'est plus possible si la vente est déjà partie au serveur ou en cours d'envoi, ou si un recouvrement est enregistré dessus. L'application vous indique le motif.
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
* **Le filtre « À faire » pour votre tournée tontine** :
  * Sous les compteurs, touchez la pastille **À faire**.
  * Vos membres sont automatiquement classées par quartier, et seules celles **qui n'ont pas encore cotisé aujourd'hui** sont affichées. Vous avancez rue par rue sans jamais oublier personne !

* **Les filtres rapides de la liste** :
  * **Tous**, **Actifs** et **À faire** n'affichent plus les membres **déjà livrées** : votre liste ne contient que les membres à suivre.
  * **Livrés** affiche uniquement les membres déjà livrées, la dernière livraison en haut de la liste.
  * Après la clôture de la session, les pastilles deviennent **Tous**, **Commandés**, **Livrés** et **Sans commande**. **Commandés** permet de filtrer par date prévue, y compris **Sans date**.
  * Les quartiers de votre carnet apparaissent sous les pastilles. Touchez un quartier pour ne garder que ces membres, ou **Tous les quartiers** pour revenir à la liste entière.
  * Sur **Commandés**, **Feuille de tournée** imprime les commandes encore à remettre, une membre par ticket, avec le reste à payer ou le reliquat, puis un ticket de totaux.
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
   * Le **droit d'entrée** de la session s'affiche sous la mise. S'il vaut 0, l'écran indique **Adhésion gratuite**. S'il est supérieur à 0, cochez que vous l'avez encaissé. Ce montant est distinct de la mise. Hors ligne, le téléphone reprend le tarif déjà copié avec la session.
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
* **L'historique des cotisations** : la liste numérotée de tous ses versements passés. Chaque ligne montre la **date de cotisation** et la **date de réception**.
* **Droit à l'erreur** : si vous venez d'enregistrer une cotisation par erreur avec le badge **Local**, touchez la petite corbeille rouge sur la ligne pour l'annuler aussitôt. Le total est recalculé sans aucune fausse note.
* **Demander l'annulation** : pour une cotisation déjà synchronisée, touchez **Annuler**, indiquez le motif, puis envoyez. La demande part tout de suite ou à la prochaine synchronisation. L'administrateur décide ensuite. La ligne affiche **Annulation demandée**.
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
3. **Vérifiez les deux dates** : l'écran affiche la **date de cotisation** et la **date de réception**. Pour une cotisation du jour, les deux dates sont celles du jour. Une cotisation saisie sans réseau garde ces dates quand elle part plus tard à la synchronisation.
4. **Validez l'argent reçu** :
   * Touchez le bouton **Confirmer la cotisation**.
   * Une boîte de confirmation vous rappelle le montant : touchez **Oui, encaisser**.
5. **Imprimez le reçu de cotisation** :
   * Le reçu officiel s'affiche avec le nom de la membre, la somme du jour et le **Solde net** de la membre.
   * Touchez le bouton bleu **Imprimer** pour donner son ticket papier à la membre.

> **Après la clôture** : la cotisation habituelle n'est plus proposée sur la fiche. Pour un montant manquant au moment de la remise, utilisez **Compléter le solde** depuis la commande ou la livraison. Quand la campagne est terminée pour tout le monde, plus aucun complément n'est possible.

> **Portefeuille tontine** : vous ne pouvez collecter que pour les membres qui vous sont affectées en commercial tontine. Si une membre a été réaffectée à un autre commercial, l’enregistrement de la cotisation est refusé avec un message clair. Actualisez vos données (synchronisation) pour ne garder que votre carnet à jour.

### E. Remettre les articles de fin d'année (Livraison tontine)
Pendant la campagne, la membre peut déjà choisir ses articles. La remise en mains propres se fait après la clôture de la session.

1. **Ouvrez la commande ou la livraison** :
   * Sur la fiche de la membre, touchez les trois petits points (**⋮**) en haut à droite.
   * Pendant la session ouverte, choisissez **Commande de tontine**.
   * Après la clôture, choisissez **Livraison Fin d'Année**.
2. **Regardez le bandeau en haut** :
   * **Solde disponible** : ce qui est déjà encaissé pour la membre.
   * **Solde prévisionnel** : l'estimation de fin d'année si chaque mois de la session est cotisé en entier. C'est le plafond du panier, que la session soit encore ouverte ou déjà clôturée.
   * **Reste au plafond** : ce qu'il reste avant d'atteindre ce plafond.
   * **Réajustement obligatoire** : quand l'agence l'a rendu obligatoire pour la session, le formulaire de part société s'ouvre tout seul à l'arrivée sur l'écran, avant les articles, pour une commande comme pour une livraison directe. Touchez **Enregistrer et continuer**. Si vous annulez, l'écran se ferme. L'étape est sautée si la part est déjà validée ou corrigée (par vous ou le chef de recouvrement).
   * **Réajuster la part société** : si la part société de la membre est fausse, corrigez-la ici avant de choisir les articles. Saisissez la part de toute l'année : le solde disponible et le plafond se recalculent aussitôt, et la part est enregistrée avec la commande (dans le même envoi). Si elle est conforme, elle est simplement validée.
3. **Choisissez les articles avec la cliente** :
   * En haut de la liste, choisissez **Mon stock tontine** (les articles reçus du magasin) ou **Catalogue général** (tous les articles de l'agence).
   * **Pendant la session ouverte** : l'écran s'ouvre sur le **Catalogue général**. Vous pouvez aussi passer sur **Mon stock tontine** pour commander ce que vous avez déjà en main : la commande ne sort rien de votre stock.
   * **Après la clôture** : l'écran s'ouvre sur **Mon stock tontine**. La **Livraison directe** ne se fait qu'à partir de votre stock, puisque la remise le décompte. Une **Commande** peut venir du stock ou du **Catalogue général**.
   * Dans **Mon stock tontine**, chaque article indique **Disponible**, puis **Réservé** (quantité déjà commandée par vos autres membres pas encore livrés) et **Libre** (ce qui reste après ces commandes). Ces chiffres sont indicatifs : ils ne bloquent rien. **Libre : 0** en orange signale qu'il faudra une nouvelle demande de stock pour servir tout le monde.
   * Les prix affichés sont ceux de la grille tontine de l’agence. Si cette grille n’est pas disponible, un message l’indique et l’article ne s’ajoute pas au panier.
   * Touchez **+** pour ajouter les articles. Si l'article a plusieurs offres (unité, gros, demi-gros ou une offre libre), choisissez-la dans la liste avant d'augmenter la quantité. Le prix d'un pack affiché dans la liste et dans le panier est celui de la grille tontine de l'agence (le prix du pack s'il y est défini, sinon le prix unitaire multiplié par le nombre d'articles du pack), le même que celui enregistré par l'agence.
   * Pour revoir ce que vous avez choisi, touchez **Panier** en bas de l'écran : la liste affiche chaque article avec sa quantité et le total. Vous pouvez y ajouter ou retirer une unité, ou supprimer une ligne.
   * Le panier peut dépasser le solde déjà encaissé. Il ne peut pas dépasser le **plafond** : le **solde prévisionnel**, ou le **solde disponible** s'il est plus élevé (par exemple une membre qui a déjà cotisé 40 000 alors que l'estimation est de 39 000 peut commander jusqu'à 40 000). Au-delà, **Valider** reste indisponible : retirez ou diminuez des articles.
4. **Si le solde déjà encaissé ne couvre pas le panier** :
   * Pendant la session ouverte, vous pouvez quand même enregistrer la **Commande**. **Compléter le solde** est proposé, sans être obligatoire.
   * Au moment de la remise, deux possibilités :
     1. **Compléter le solde** : l'écran de cotisation s'ouvre avec le montant manquant (ou le montant que la cliente souhaite verser). Ce complément n'est pas limité par le solde prévisionnel : vous pouvez encaisser le montant convenu, même s'il est élevé. Revenez ensuite sur le panier.
     2. **Modifier la commande** / **Modifier le panier** : diminuez les quantités ou retirez des articles, puis enregistrez.

#### Enregistrer une commande (session ouverte ou clôturée)

* Touchez **Valider**, puis **Commande**. La fenêtre de confirmation propose une **date de livraison prévue**, facultative : choisissez le jour convenu avec la membre, ou laissez le champ vide. Touchez **Confirmer** : le dossier passe au statut **Commande** et votre stock n'est pas encore touché.
* La date prévue s'affiche sur le reçu de commande et sur la fiche de la membre (**Livraison prévue le**). Elle est transmise à l'agence à la synchronisation.
* L'aperçu du reçu s'ouvre. Il reprend la référence, la date, la membre, les articles avec leur nom complet, les quantités et le montant de la commande. Un code discret en bas du reçu permet de le vérifier plus tard dans Elykia.
* Le reçu indique le **Solde net cotisé** de la membre, le montant de la commande, puis :
  * **Reste à payer** quand la commande dépasse ce solde : c'est le complément à encaisser avant la remise ;
  * **Reliquat à restituer** quand la commande est inférieure au solde : c'est ce qui reste à la membre après la remise.
* La fiche de la membre affiche les mêmes montants sous le total de la commande. Pendant **Modifier la commande**, ils suivent le nouveau total.
* À l'ouverture de l'aperçu, le reçu est enregistré en PDF sur la tablette (dossier `Documents/elykia/receipt`).
* Touchez **Imprimer** pour sortir le ticket sur l'imprimante de ceinture. Si l'imprimante n'est pas disponible, le reçu est enregistré en PDF, un message indique où, et l'aperçu se ferme. Touchez **Fermer** pour revenir au tableau de bord.
* Le code est reconnu dans Elykia une fois la commande transmise à l'agence.
* Pendant la session ouverte, l'option **Livraison directe** apparaît grisée : la remise attend la clôture de la session.
* Ensuite, préparez vos cartons au dépôt (demande de stock tontine) pour être prêt le jour de la remise. Si l'envoi de la demande échoue faute de réseau, renvoyez la même saisie sans quitter l'écran : une seule demande est créée.
* Pour imprimer à nouveau, ouvrez la fiche de la membre et touchez **Imprimer le reçu**. Après une modification, le message **Commande mise à jour** propose **Voir le reçu**.

#### Remettre les articles (après la clôture de la session)

* Le panier, en livraison directe comme pour une commande déjà posée, peut aller jusqu'au **solde prévisionnel** de l'année.
* **Livraison directe** : si vous avez les articles dans votre stock tontine et que le solde disponible couvre le panier, validez en **Livraison directe**. Les articles sortent de votre stock, le dossier passe à **Livré** et vous imprimez le bon de remise. Le bon indique le **Solde net cotisé**, le **Total utilisé** par la livraison et le **Total restant**.
* **Plafond de la commande** : la carte **Livraison** de la fiche affiche le plafond tant que la commande n'est pas livrée. C'est le plus grand du **solde prévisionnel** et du **solde net cotisé**. **Livrée le** n'apparaît qu'une fois la commande remise.
* **Changer la date prévue** : tant que la commande n'est pas livrée, **Changer la date prévue** enregistre seulement le jour convenu. Le consentement du jour est demandé avant l'enregistrement.
* **Annuler la commande** : tant qu'elle n'est pas livrée, **Annuler la commande** retire la commande. Une nouvelle commande peut ensuite être saisie. Si l'agence a déjà annulé la commande, la fiche se réaligne dès que le serveur répond : la commande annulée n'occupe plus le dossier.
* Si l'agence annule une remise déjà faite, synchronisez : la fiche n'affiche plus **Livré**, le crédit échu éventuellement imputé retrouve son reste, et une nouvelle remise redevient possible.
* Avant **Livrer**, le téléphone relit tout le stock tontine quand le serveur est joignable, page après page.
* **Modifier la commande** : la fiche membre affiche la commande sans la modifier. Tant qu'elle n'est pas livrée, touchez le crayon de la carte **Livraison**, le bouton **Modifier la commande** ou le menu ⋮ : la page **Modifier la commande** s'ouvre. Vous ajustez les quantités avec **−** et **+**, ou touchez **Ajouter un article** : choisissez **Mon stock** (stock tontine) ou **Catalogue**, cherchez l'article, touchez-le. La fenêtre rappelle ce qu'il reste sous le plafond. Touchez ensuite **Enregistrer**. Si la commande est déjà dans une demande de stock, un message l'annonce d'abord : la demande est annulée quand elle ne contient que cette commande, ou la commande en sort quand la demande en regroupe d'autres. Le message **Commande mise à jour** propose **Voir le reçu**, puis vous revenez à la fiche.
  * Au-dessus du plafond, le dépassement s'affiche en rouge et **Enregistrer** reste grisé : réduisez la commande.
  * **Sans réseau**, la modification est enregistrée sur le téléphone et le message **Commande mise à jour** précise qu'elle sera envoyée à la prochaine synchronisation. Une commande pas encore synchronisée se modifie de la même façon : c'est la version modifiée qui est envoyée. Si vous remettez la commande avant la synchronisation, les nouveaux articles partent d'abord, puis la remise.
  * Quand le réseau répond, la modification part tout de suite. Si le serveur la refuse (par exemple le plafond), un message en clair l'explique et la commande reste telle qu'elle était.  * **Annuler** (ou la flèche retour) demande confirmation si vous avez changé quelque chose ; rien n'est enregistré.
  * Le total peut rester au-dessus du solde déjà encaissé : le contrôle du solde réel se fait à la remise.
* **Livrer une commande déjà enregistrée** : sur la fiche membre, touchez **Livrer** (bouton sous la commande ou menu ⋮). Le **Récapitulatif avant remise** s'ouvre :
  * les articles, avec votre stock tontine pour chacun ;
  * le **Plafond de la commande**, le **Solde net cotisé**, le **Montant de la commande**, puis le **Reste à payer** ou le **Reliquat à restituer**.
* **Si le solde ne couvre pas la commande** : touchez **Compléter le solde** pour encaisser le montant manquant (sans plafond). Après l'enregistrement de la cotisation, le récapitulatif se rouvre avec le nouveau solde. Vous pouvez aussi **réduire la commande** directement dans le récapitulatif avec le bouton **−** de chaque article.
* **Ajouter un article de mon stock** : à la livraison, seuls les articles de votre stock tontine peuvent être ajoutés. Le bouton **+** et l'ajout s'arrêtent quand votre stock ne couvre plus une unité de plus. Une commande modifiée dans le récapitulatif est enregistrée avant la remise, ou avant d'aller **Compléter le solde**.
* **Article épuisé** : quand votre stock tontine ne couvre plus un article, ses substituts de la même catégorie sont proposés sous son nom, dans la fenêtre d'ajout et avec **Voir les substituts** dans le récapitulatif de livraison. Seuls les substituts présents dans votre stock tontine sont listés. Le substitut garde son propre prix et se compte à l'unité. La liste vient de la dernière synchronisation : elle reste disponible sans réseau.
* **Confirmer la livraison** s'active quand le solde couvre la commande, que la commande reste sous le plafond et que votre stock tontine suffit pour chaque article. Si un article manque, réduisez-le ou faites d'abord une demande de stock tontine au magasin. Une commande réduite est enregistrée avec les nouvelles quantités au moment de la livraison.
* Après la confirmation, le **bon de remise** s'affiche : **Solde net cotisé**, **Total utilisé** et **Total restant**. Il est enregistré en PDF à l'ouverture. Touchez **Imprimer** pour sortir le ticket ; sans imprimante, le PDF reste sur la tablette et un message l'indique. Le stock tontine n'est décompté qu'à ce moment-là.
* **Messages d'erreur** : une fenêtre **Opération impossible** (ou **Commande refusée**, **Livraison refusée**) donne la raison en clair, par exemple le plafond et le dépassement. Quand le serveur refuse une saisie, rien n'est enregistré, même hors ligne : corrigez puis recommencez.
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
2. Touchez le bouton rond jaune (**+**) en bas à droite. Vous pouvez aussi ouvrir le formulaire tout de suite : **Nouvelle commande** dans **Plus**, ou la carte **Nouvelle Commande** dans l’onglet **Distributions**. Si un article n’a plus de stock, touchez **Voir les substituts** et choisissez un article de la même catégorie encore disponible.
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

### C. Démarrage rapide et gestion automatique des mises à jour
* **Démarrage rapide par delta** : lors de la toute première connexion, l'application télécharge l'ensemble de votre portefeuille (et reprend là où elle s'est arrêtée en cas de coupure réseau). Si cette synchronisation n'aboutit pas, l'initialisation s'arrête et un message d'erreur s'affiche : reconnectez-vous au réseau puis relancez. Aux ouvertures suivantes, seuls les changements intervenus depuis votre dernière synchronisation sont récupérés en quelques secondes, sans jamais effacer vos saisies locales. Si vous restez plus de **35 jours** sans connexion, l'application recharge automatiquement un instantané frais tout en préservant vos opérations en attente d'envoi.
* **Fusion automatique par champ (priorité serveur)** : si l'agence modifie une information d'une cliente (par exemple son téléphone) pendant que vous modifiez un autre champ hors ligne (par exemple son adresse), les deux modifications sont automatiquement fusionnées sans perte. Si un même champ a été modifié des deux côtés, la valeur validée par l'agence l'emporte et une notice non bloquante **« Mise à jour serveur prioritaire »** vous en informe dans **Plus > Erreurs de synchronisation**.

### D. Que faire en cas d'erreur de synchronisation ?
Si une opération n'a pas pu partir (par exemple si un numéro de téléphone manquait sur une cliente ou si la cliente existait déjà) :
* L'opération n'est jamais perdue : elle est placée dans la boîte **Erreurs de synchronisation** (accessible via **Plus > Erreurs de synchronisation**), et les opérations qui en dépendent (distribution, recouvrement, tontine) sont mises en attente (**En attente du parent**) jusqu'à sa résolution.
* Les **rejets tontine** enregistrés par l'agence (collecte, commande ou remise refusée) s'affichent aussi sur cet écran, avec le message d'erreur. Corrigez la saisie puis renvoyez.
* Touchez **« Réessayer »** après avoir corrigé la fiche parente, ou touchez **« Rattacher au client existant »** lorsqu'une cliente créée hors ligne existe déjà à l'agence afin de relier automatiquement toutes ses opérations enfants à sa fiche existante.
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

Ce montant correspond très exactement aux espèces physiques que le caissier va compter dans vos mains. Aucun litige possible !

### C. Imprimer le ticket de clôture
1. En bas de l'écran, touchez le gros bouton vert **« Imprimer le Rapport »** (ou l'icône d'imprimante en haut).
2. Votre imprimante Bluetooth sort un ticket récapitulatif détaillé avec les totaux par catégorie, le montant net à verser et deux lignes de signature en bas : une pour vous, une pour le caissier.
3. Donnez les espèces et le ticket au caissier : votre journée de tournée est officiellement et parfaitement clôturée !

### D. Signer la journée sur le téléphone
1. Sur le tableau de bord, touchez **Ma journée**.
2. L'écran reprend le crédit et la tontine encaissés aujourd'hui sur ce téléphone, votre avoir, les versements déjà reçus au guichet (référence et code de vérification) et les écarts, avec la date limite quand il y en a une.
3. Ces versements et ces écarts se mettent à jour quand vous synchronisez. Vous pouvez les relire ensuite sans réseau.
4. Indiquez une note si besoin, puis touchez **Signer la journée**. Le guichet voit ce récapitulatif sur votre fiche.
5. Sans réseau, la signature reste sur le téléphone et part à la prochaine synchronisation.

### E. Ma rémunération et Mon dossier
1. Ouvrez **Plus**, section **Personnel**, puis **Ma rémunération**. Vous pouvez aussi toucher **Ma rémunération** sur le tableau de bord.
2. Après synchronisation, l'écran reprend le salaire de base, le variable du mois, le gain du jour et les bulletins des campagnes validées. Un jour clos s'affiche **Figé**.
3. Hors ligne, si des ventes, mises ou collectes du jour ne sont pas encore parties, le gain du jour porte la mention **Estimation**. L'estimation ajoute ces opérations à ce qui était déjà synchronisé.
4. Touchez **Ouvrir** sur un bulletin pour enregistrer le PDF. Le code d'authenticité est celui du bulletin. Une **demande d'avance** saisie sans réseau reste sur le téléphone et part à la prochaine actualisation ; la ressaisir à l'identique n'en crée pas une seconde.
5. **Mon dossier** montre votre identité et le contrat actif. Ces deux écrans se relisent ensuite sans réseau.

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

## Règles des ventes à crédit (version 3.4.0)

* **Mise journalière** : elle est calculée à partir du total. Une vente se recouvre en 30 jours au plus ; une mise plus faible est refusée. Vous pouvez proposer une mise plus forte.
* **Prix** : il vient de votre stock, vous ne le saisissez pas. Si le prix du téléphone n'est plus celui du serveur, la vente est refusée : synchronisez votre stock puis refaites la vente.
* **Retours en attente** : les articles d'une demande de retour pas encore validée ne sont plus vendables. Pour les vendre, annulez d'abord la demande de retour (menu Stock, tant qu'elle n'est pas validée). Sinon le serveur refuse la vente pour **stock manquant**.
* **Plafond** : votre gestionnaire peut fixer un plafond d'encours. Au-delà, la vente est refusée.
* **Distribution par commande** : si le paramètre est activé, vous ne distribuez plus directement ; vous créez une commande pour le client et vous vendez en la livrant.
* **Vente refusée** : elle reste visible avec le statut **Refusée** et le motif du serveur.


\newpage



---

