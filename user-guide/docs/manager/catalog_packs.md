# Packs du catalogue

Les packs du catalogue sont des lots d’articles réutilisables. Ils se préparent dans **Stock & Logistique → Packs**. Le prix de vente n’est pas saisi ici : il appartient à l’offre d’une édition de tontine.

<!-- CAPTURE À INSÉRER : Liste Stock > Packs avec statuts Brouillon, Actif et Archivé. -->

## Consulter le catalogue

1. Ouvrez le module **Stock & Logistique**, puis **Packs**.
2. La liste affiche le code, le nom, la version, le nombre d’articles, les usages (Tontine, Crédit, Comptant) et le statut.
3. Filtrez par statut ou recherchez un code ou un nom.
4. **Voir** ouvre les versions et la composition de chacune.

## Préparer un brouillon

1. Cliquez sur **Nouveau pack**.
2. Indiquez le code, le nom, éventuellement la catégorie et la description.
3. Cochez au moins un usage.
4. Ajoutez au moins **2 postes** (bouton **Ajouter un poste**). Chaque poste a un libellé (par exemple **Riz**), un article par défaut et une quantité.
5. Pour proposer un choix sur un poste, ajoutez ses **autres articles** (variantes). Un article ne figure qu'une fois dans le pack. Les variantes doivent être au **même prix tontine** : un avertissement signale un écart, et l'offre ne pourra pas être publiée.
6. Cliquez sur **Enregistrer le brouillon**.

Un pack déjà actif peut être modifié : si la composition change, une nouvelle version est créée. Les offres déjà publiées gardent leur version.

## Activer ou archiver

1. Sur un pack **Brouillon**, cliquez sur **Activer**. Un article désactivé empêche l’activation.
2. **Archiver** retire le pack des nouveaux usages. Un pack déjà utilisé par une offre ne se supprime pas.

Les packs déjà présents dans une édition de tontine ont été repris dans ce catalogue et restent liés à leur offre. Les membres inscrits conservent le même pack.

## Inscriptions au contrôle

Ouvrez **Tontine > Inscriptions au contrôle**. L'écran montre les inscriptions en attente, prises en charge, refusées ou faites après clôture, le délai moyen de prise en charge, les écarts de carnet et le nombre de packs par membre.

- **Excel (CSV)** télécharge le tableau ; **PDF (imprimer)** ouvre l'impression du navigateur.
- **Vie d'un pack** : choisissez un pack pour voir ses éditions et l'historique de sa composition.

<!-- CAPTURE À INSÉRER : inscriptions au contrôle -->

## Notifications des packs

Vous êtes prévenu quand une offre est publiée, qu'un quota atteint 90 % ou 100 %, qu'une demande d'adhésion avec pack, un changement de pack ou une substitution attend une décision, qu'une prise en charge tarde (2 jours par défaut, réglage `TONTINE_ENROLMENT_ACK_DELAY_DAYS`), et chaque lundi avec une synthèse des retards et des besoins. Le commercial est prévenu des inscriptions de ses clients à prendre en charge.

## Rappel de cotisation aux clients

Désactivé par défaut. Pour l'activer, saisissez les jours dans le paramètre `TONTINE_CONTRIBUTION_REMINDER_DAYS` (par exemple `MONDAY,THURSDAY`). Avec `TONTINE_CONTRIBUTION_REMINDER_MODE=CUMULATED`, le montant couvre les jours depuis le rappel précédent ; sinon c'est une seule mise. Le client le lit dans les notifications de son espace.

## Demandes d'adhésion

Le secrétariat et le gestionnaire les valident. Un commercial ne le peut que s'il a reçu le droit `ROLE_TONTINE_MEMBERSHIP_VALIDATE`, et seulement pour ses clients. Le chef de recouvrement ne les valide jamais.

## Gérer le pack d'un membre

Ouvrez la fiche du membre, onglet **Packs** : pack suivi, aperçu de la remise (surplus ou manque), changement de pack avec motif, historique. Une montée de pack affiche le bouton **Encaisser** ; si ce versement est annulé ensuite, le membre retrouve son ancien pack et la demande attend de nouveau le versement. Quand une commande existe, vous pouvez demander la substitution d'un article.

Les demandes se décident dans **Tontine > Validations packs**.

<!-- CAPTURE À INSÉRER : onglet Packs de la fiche membre -->

## Inscription tardive et fiche pack

À l'inscription d'un membre en pack, le **manque prévu** à la fin de la session s'affiche sous le pack choisi. L'inscription reste possible et la mise ne change pas : le membre complétera plus tard.

Dans **Packs de l'édition**, le bouton **Fiche PDF** imprime la composition, le prix et l'économie d'un pack, à remettre au client.

<!-- CAPTURE À INSÉRER : manque prévu à l'inscription -->
