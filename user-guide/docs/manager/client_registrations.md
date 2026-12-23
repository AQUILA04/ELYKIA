# Inscriptions clients (espace client)

Cette page explique comment valider les demandes d’inscription faites par les clients depuis l’application **Espace Client**.

---

## 1. Accéder à la liste

1. Dans le menu latéral, ouvrez **Services en ligne**, puis cliquez sur **Inscriptions**.
2. L’écran affiche les dossiers **en attente**, avec le nom, le téléphone, l’état de la pièce d’identité et le dépôt initial s’il a été déclaré.
3. Utilisez les filtres **Toutes**, **Avec dépôt** ou **Sans dépôt** pour prioriser les dossiers.
4. Naviguez entre les pages avec **Précédent** / **Suivant** si la liste dépasse une page.
5. Cliquez sur **Actualiser** pour recharger la liste.

<!-- CAPTURE À INSÉRER : Liste Inscriptions clients avec filtres et badge dépôt -->

---

## 2. Examiner un dossier

1. Cliquez sur **Voir** sur la ligne du client.
2. Vérifiez la photo de profil (à gauche du nom en haut du panneau, ou les initiales si elle n’est pas encore disponible), la photo de la pièce d’identité, l’adresse, le quartier et les informations de la pièce. Si le dossier indique que la zone n’est pas encore dans la liste, le nom saisi par le client apparaît dans **Nom de la zone**.
3. Cliquez sur la photo de profil ou sur **Agrandir** sous la pièce pour ouvrir l’aperçu, puis fermez-le.
4. Si un dépôt initial a été déclaré, contrôlez le montant, le numéro Mobile Money et la référence du transfert. Cliquez sur **Voir le justificatif** s’il est disponible pour ouvrir la capture ou le reçu PDF.

---

## 3. Valider l’inscription

1. Si le champ **Nom de la zone** est affiché, corrigez le nom si besoin. À la validation, cette zone est ajoutée à la liste des localités, ou rattachée si elle existe déjà.
2. Choisissez le **commercial crédit**.
3. Choisissez le **commercial tontine**.
4. Si un dépôt initial est en cours, laissez cochée l’option pour le valider et créditer le solde du compte.
5. Cliquez sur **Valider l’inscription** (le bouton devient actif seulement quand les deux commerciaux sont choisis et, s’il est demandé, quand le nom de la zone est renseigné).
6. Un compte client est créé automatiquement avec le statut **Actif** : solde égal au dépôt initial s’il a été validé, sinon 0.
7. Le client peut alors être sélectionné partout dans l’application (comptes, crédits, tontine, commandes) et utiliser pleinement l’espace client ; une notification lui confirme l’activation.

---

## 4. Refuser une inscription

1. Depuis le détail du dossier, cliquez sur **Refuser**.
2. Indiquez le motif du refus.
3. Le client verra un message l’invitant à contacter l’agence.

---

## 5. Côté client (Espace Client)

Un nouveau client qui saisit un numéro encore inconnu :

1. Reçoit un code SMS pour confirmer son téléphone.
2. Remplit sa fiche (prénom, nom, adresse, **votre zone**, date de naissance, occupation) et ajoute sa **photo de profil** (le visage doit être bien visible). S’il ne trouve pas sa zone, il choisit **AUTRES (à préciser)** et saisit le nom. La date de naissance doit correspondre à un client majeur (18 ans ou plus). L’application enregistre automatiquement sa position lors de la validation.
3. Crée son code PIN, puis se connecte.
4. Complète son dossier (**Mon dossier**) avec le **type** et le **numéro** de pièce d’identité, plus la photo de la pièce.
5. Peut déclarer un **dépôt initial** (transfert Mobile Money, ajout d’un justificatif — capture ou reçu PDF — puis saisie des détails ; la référence peut se remplir automatiquement) pour accélérer l’activation.
6. Attend la validation de l’agence ; une **notification** l’informe ensuite que le compte est activé.

---

## 6. Clients dormants, archivés et archivage par agence (2027)

- **Dans l’Espace Client** : un client dont le dossier est **Dormant** ou **Archivé** voit un bandeau d’information l’invitant à mettre à jour son dossier auprès de son commercial ou de son agence. Il conserve la **consultation** de ses achats, tontines et encaissements en cours, mais les nouvelles commandes, adhésions tontine et déclarations d’adhésion sont désactivées jusqu’au renouvellement de la fiche.
- **Archivage par agence (Back-Office)** : depuis le module **Clients**, ouvrez **Archivage des dormants** (`/client/archive`), choisissez une agence, prévisualisez les dossiers dormants et protégés (opérations en cours), téléchargez la liste CSV puis confirmez l’archivage des seuls dossiers sans opération en cours.



---

## Vérification secrétariat des nouveaux clients

Lorsque le paramètre général `CLIENT_SECRETARY_VERIFICATION_REQUIRED` est activé, chaque nouveau client (saisi par le personnel web/mobile ou inscrit depuis l'espace client) est placé dans la file **Clients > Clients à vérifier**.

- **Actions disponibles** : **Vérifier** (autorise la validation de commande et la vente ; pour une inscription espace client, active le dossier dans le même acte) ou **Rejeter** (motif obligatoire).
- **Profils habilités** : le secrétariat, le gestionnaire, l'administrateur et le super-administrateur accèdent directement à **Clients > Clients à vérifier** et disposent des mêmes boutons **Vérifier** et **Rejeter**.
- **Saisie de commande avant vérification** : le paramètre `CLIENT_ORDER_ALLOWED_BEFORE_VERIFICATION` (actif par défaut) autorise la saisie de commande tant que le client est en attente, tout en bloquant l'acceptation, le passage à prête et la vente. S'il est désactivé, même la saisie de commande est bloquée jusqu'à vérification.
