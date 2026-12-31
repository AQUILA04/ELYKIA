# Personnel, Contrats & Paie (Module Organisation & Équipe)

Le module **Organisation & Équipe** regroupe la gestion complète de l'annuaire du personnel, du cycle de vie des contrats et de la rémunération (barèmes de commissions, gains quotidiens, avances, prêts, retenues, campagnes de paie et solde de tout compte).

## 1. Annuaire du personnel et contrats

- **Fiches collaborateurs (`/equipe/personnel`)** : chaque membre du personnel dispose d'un matricule unique, d'un poste métier (`COMMERCIAL`, `CAISSIER`, `MAGASINIER`, `SECRETAIRE`, `GESTIONNAIRE`, etc.), d'une agence de rattachement et d'un mode de règlement préféré (`CASH`, `MOBILE_MONEY`, `BANK_TRANSFER`).
- **Suspension immédiate (`ROLE_STAFF_SUSPEND`)** : la suspension d'un collaborateur désactive immédiatement son compte applicatif, coupe sa session et clôt son affectation de compte commercial. Le compte commercial peut être réaffecté le jour même.
- **Contrats & avenants (`/equipe/contracts`)** : l'écran liste les contrats, distinct de l'annuaire. La sortie se prépare sur `/equipe/exit/:contractId`. **Importer un fichier Excel** charge les contrats initiaux à partir du fichier fourni ; une ligne dont le matricule est inconnu est refusée.
- **Alertes** : les échéances de contrat, de période d'essai et de pièce apparaissent dans les notifications, aux jalons **J-30, J-15, J-7 et J0**. Un contrat dont la date de fin est passée sans décision passe à **Expiré sans décision**.
- **Gains du jour (`/equipe/remuneration/daily`)** : liste des gains, provisoires ou figés.
- **Avances, prêts et retenues (`/equipe/deductions`)** : suivi des avances, prêts et retenues du mois.
- **Règles des contrats** :
  - Un collaborateur ne peut pas avoir deux contrats actifs ou suspendus qui se chevauchent dans le temps.
  - Les avenants (salaire de base, poste, date de fin) sont versionnés et soumis à validation (`ROLE_STAFF_CONTRACT_DECIDE`).
  - Des alertes automatiques idempotentes sont émises aux jalons **J-30, J-15, J-7 et J0** avant la fin de contrat ou de période d'essai.

### Faire un avenant

1. Ouvrez **Organisation & Équipe > Contrats** et choisissez **Avenants** sur le contrat.
2. Renseignez la date d'effet, le motif et au moins un changement (salaire, poste, mode de rémunération ou date de fin).
3. Choisissez **Demander l'avenant**.
4. Le décideur choisit **Approuver** ou **Rejeter** (le rejet demande une note).

Un avenant s'approuve à partir de sa date d'effet ; le contrat change alors tout de suite.

<!-- CAPTURE À INSÉRER : avenants d'un contrat -->

## 2. Barèmes de commissions et simulateur

- **Barèmes versionnés (`/equipe/remuneration/scales`)** : paramétrage par poste métier (avec priorité d'un barème d'agence sur un barème global), date d'effet, taux en pourcentage ou forfait par opération, seuil minimal, plafond et nombre de jours tolérés après l'échéance d'un crédit.
- **Simulateur** : permet d'estimer la commission sans écriture en base à partir de volumes de vente à crédit, de recouvrement crédit et de collecte tontine.
- **Gains quotidiens & contestations** : le gain du jour est calculé à partir des ventes validées et des mises enregistrées. Il n'y a plus de saisie manuelle des volumes. La clôture de la journée de caisse fige le gain du jour. La validation de campagne fige le mois, y compris un gain resté provisoire. Rouvrir la journée remet le gain en provisoire seulement s'il n'est pas déjà pris dans une campagne validée. Un collaborateur peut contester un gain depuis son espace personnel.

### Contester un gain

1. Ouvrez **Ma rémunération** (web) ou **Plus > Ma rémunération** (mobile).
2. Sur la journée concernée, choisissez **Contester**.
3. Écrivez le motif et, si vous le connaissez, le montant attendu.
4. Envoyez. La réponse s'affiche dans **Mes contestations**.

Sans réseau, le téléphone garde la demande avec la mention **À envoyer** ; elle part à la synchronisation suivante. Une seule contestation peut être en attente par journée.

### Traiter les contestations (gestionnaire)

1. Ouvrez **Organisation & Équipe > Contestations de gains**.
2. Choisissez **Traiter** sur la demande.
3. Vérifiez l'ajustement proposé, écrivez la réponse au collaborateur.
4. **Accepter** ajoute l'ajustement à la prochaine campagne de paie. **Rejeter** demande une réponse écrite.

Vous ne pouvez pas décider votre propre contestation.

<!-- CAPTURE À INSÉRER : file des contestations de gains -->

### Dérogation de barème pour une personne

1. Ouvrez **Organisation & Équipe > Barèmes de commissions**.
2. Dans **Dérogations par personne**, choisissez le collaborateur.
3. Choisissez l'activité, un taux ou un montant par opération, la date d'effet et le motif.
4. Choisissez **Ajouter la dérogation**. **Arrêter** rend le barème du poste applicable à partir d'aujourd'hui.

La dérogation suit le contrat : après un renouvellement, saisissez-la à nouveau.

<!-- CAPTURE À INSÉRER : dérogations par personne -->

### Quand une commission est-elle acquise ?

| Activité | Acquise |
| --- | --- |
| Vente à crédit validée | dès la validation, même sans mise |
| Mise de crédit ou de tontine encaissée | **en attente**, puis acquise quand le versement est reçu à la caisse |
| Vente non validée | aucune commission |

- Une commission au pourcentage est arrondie **au franc inférieur**.
- La part en attente est affichée sur **Ma rémunération** (web et mobile). Une campagne ne paie que la part acquise ; le reste est payé par la première campagne qui suit le versement, même s'il date d'un mois précédent.
- Un versement annulé remet la commission en attente. Si elle était déjà payée, la campagne suivante la reprend.
- Une annulation ou une mise arrivée après le gel de la journée ajoute une **ligne de correction** ; le bulletin déjà validé ne change pas. **Ne saisissez pas d'ajustement manuel pour une annulation** : la correction est automatique, un ajustement la compterait deux fois.
- Une reprise plus forte que la paie du mois donne un net à 0 et le reste est retenu le mois suivant.

### Barèmes par défaut des contrats

À la mise à jour, l'application crée et active deux barèmes, sauf si un barème global est déjà actif pour le poste. Ils prennent effet le jour de la mise à jour.

| Activité | Commercial | Chef de recouvrement |
| --- | --- | --- |
| Vente à crédit validée | 0,5 % | |
| Recouvrement de crédit fait par la personne | 2 % | 0,25 % |
| Part sur un encaissement du chef chez son client | 0,25 % | |
| Encaissement d'un crédit échu depuis plus de 10 jours | rien | 0,25 % |
| Collecte tontine | 1 % | |
| Tontine payée en ligne par le client | 0,5 % | |
| Carnet vendu (adhésion crédit ou tontine payée) | 50 F par carnet | |

- Le retard se compte en jours après la date de fin prévue du crédit. Au dixième jour, l'encaissement est encore dans les délais.
- Le chef n'est payé que sur les sommes qu'il encaisse lui-même.
- Un carnet de crédit est compté à l'ouverture d'un compte avec le droit d'adhésion, à la souscription d'une adhésion (guichet ou espace client), ou quand une recharge active une adhésion en attente. Une adhésion offerte et une simple recharge ne comptent pas. Le carnet reste au commercial du client le jour de la vente.
- Le salaire de base (30 000 F pour le commercial, 60 000 F pour le chef) se saisit dans le contrat de chaque personne.
- Un barème d'agence actif remplace le barème global pour son agence.

### Commission du chef de recouvrement

- Un encaissement fait par le chef de recouvrement compte pour **le chef**. Le commercial du client n'en reçoit une part que si son barème porte le taux « part sur encaissement du chef ».
- Crédit dont l'échéance est dépassée, au-delà des jours tolérés par le barème : seul le taux « recouvrement de crédit échu » s'applique (20 000 à 2 % donnent 400, et non 400 + 200). Sans ce taux au barème, ou s'il est à zéro, le taux de recouvrement ordinaire s'applique.
- La commission est acquise quand le commercial verse la somme à la caisse.
- Un barème porte un seul taux par activité.

## 3. Campagnes de paie, retenues et solde de tout compte

- **Avances, prêts et retenues** :
  - Les avances sur salaire sont plafonnées par défaut à **50 % du salaire de base**.
  - Les prêts génèrent un échéancier mensuel automatique.
  - Les dettes commerciales peuvent être imputées en mode **Retenue sur salaire (`SALARY_DEDUCTION`)**.
  - Les retenues sont appliquées par ordre de priorité avec plafonnement garantissant un **net à payer ≥ 0** (report automatique du reliquat).
- **Double contrôle de validation (`/equipe/payroll`)** : la personne qui valide une campagne de paie (`ROLE_PAYROLL_VALIDATE`) doit obligatoirement être différente de la personne qui l'a préparée (`ROLE_PAYROLL_PREPARE`).
- **Solde de tout compte** : la validation d'une sortie exécute les **6 points de contrôle** (résiliation contrat, révocation accès, retour stock, apurement écarts caisse, restitution avoir, règlement prêts/dettes). Un point encore ouvert refuse la validation.
- **Documents** : le bulletin, le livre de paie et le solde de tout compte se téléchargent en PDF. Le code `ELY-PAY-…` se vérifie depuis l'écran des campagnes.

## 4. Espace personnel & application mobile

- **Web (`/my-profile`)** : chaque collaborateur (`ROLE_STAFF_SELF_VIEW`) consulte son identité et son contrat en cours.
- **Web (`/my-remuneration`)** : chaque collaborateur consulte uniquement ses gains, ses demandes d'avance et ses bulletins de paie (code d'authenticité `ELY-PAY-YYYYMM-XXXX`).
- **Mobile** : **Plus > Ma rémunération** et **Plus > Mon dossier**. Après synchronisation, le téléphone reprend les mêmes gains que le web. Un jour clos s'affiche **Figé**. Hors ligne, une estimation est marquée **Estimation**. Le bulletin d'un mois validé s'ouvre en PDF.
