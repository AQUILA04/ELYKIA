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

