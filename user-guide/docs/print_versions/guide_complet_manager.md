# Guide Utilisateur - Profil Manager

_Ce document est une compilation de la documentation pour impression._

\newpage

# Guide Gestionnaire

Ce guide accompagne les gestionnaires et secrétaires dans les tâches de pilotage. Les responsabilités exactes restent déterminées par les permissions attribuées au compte : la présence d’un menu ou d’un bouton confirme qu’il est autorisé pour votre session.

<!-- CAPTURE À INSÉRER : Accueil web d’un gestionnaire avec le menu développé et les indicateurs du tableau de bord. -->

## Votre espace de pilotage

Le menu peut notamment donner accès au **Dashboard**, aux **Clients**, aux **Commerciaux**, aux **Articles**, au **Stock Commercial** (sélecteur **Crédit** / **Tontine**), aux **Ventes**, aux **Tontines**, aux **Dépenses**, à la **Configuration**, au **Rapport Journalier** et aux **Inventaires**. Certains éléments, comme les rapports mensuels, le recrutement ou ELYKIA IA, ne s’affichent que si la permission et le paramétrage nécessaires sont actifs.

Dans la barre du haut, le sélecteur **Agence de travail** indique l’agence sur laquelle vous enregistrez. Choisissez-la avant une vente, une session ou une demande. Sans agence, l’enregistrement est refusé. Les gestionnaires, administrateurs et responsables magasin la choisissent à chaque connexion : l’agence de leur compte n’est pas reprise, et l’application mobile, qui n’a pas ce sélecteur, ne leur permet plus d’enregistrer. La gestion des utilisateurs et des agences reste possible sans choix. Un changement d’agence recharge les listes de stock et de tontine de l’agence choisie.

| Priorité | Où intervenir | Finalité |
|---|---|---|
| Démarrer et contrôler l’activité | Caisse, Clients, Ventes | Sécuriser les opérations du jour et les portefeuilles. |
| Garantir la disponibilité des articles | Articles, Inventaires, Stock Commercial, Traçabilité des Lots, Transferts Inter-Agences | Suivre par agence le stock physique (**En stock**), les engagements (**Réservé**) et le disponible (**Disponible**), éditer le **Bon de Commande Fournisseur (PDF)**, tracer la liquidation de chaque lot et piloter les transferts inter-agences. |
| Suivre et régler les dettes | Dettes, Stock mensuel, Rapport journalier, Inventaires | Constituer les dettes marchandise / caisse / inventaire et enregistrer les règlements. |
| Contrôler l’argent et la performance | Rapport Journalier, Dépenses | Lire les indicateurs, les versements et les remises. |
| Suivre l’espace client | Inscriptions clients | Valider les inscriptions de l’espace client. |
| Paramétrer l’agence | Configuration | Maintenir les référentiels et les paramètres. |

## Connexion sécurisée

Selon le mode activé par votre organisation, l'écran **Connexion** propose :

- la connexion par **Identifiant** et **Mot de passe** ;
- le bouton **Se connecter via SSO (OAuth2)**, qui ouvre le portail d'authentification sécurisé puis vous ramène automatiquement sur votre espace avec vos droits habituels (profil, permissions et agence) ;
- ou les deux options pendant une période de transition.

Votre session se renouvelle automatiquement tant qu'elle reste active. À la déconnexion, la session est fermée sur l'application et, si le mode SSO est actif, sur le portail d'authentification.

## Règles de travail

La gestion d’une opération doit toujours suivre son statut. Dès qu’une demande de sortie est **Validée**, sa quantité est réservée au magasin de l’agence (et un éventuel manquant est automatiquement alloué en FIFO à la prochaine réception) ; en cas de livraison partielle, une demande reliquat enfant est créée automatiquement au statut **Validée**. Une réception de stock en attente n’a pas encore augmenté le stock ; une vente validée n’est pas encore démarrée. Les boutons disponibles sur une ligne correspondent à l’étape atteinte et à vos droits.

Consultez les pages suivantes selon la tâche à accomplir :

- [Tableaux de bord](dashboard.md) pour lire les KPI sans confondre les périodes.
- [Opérations quotidiennes](operations.md) pour les caisses, clients, comptes et versements.
- [Commerciaux](commerciaux.md) pour savoir qui utilise chaque compte commercial, et sur quelle période.
- [Inscriptions](client_registrations.md) (**Services en ligne**) pour valider les demandes de l’espace client.
- [Stocks, ventes et commandes](stock_sales.md) pour les flux de marchandises et de crédits.
- [Finances et tontines](finance.md) pour les dépenses, remises et contrôles tontine.
- [Rapports et configuration](reporting_config.md) pour l’analyse et les référentiels.


\newpage



---

# Tableaux de bord et Pilotage (Dashboard V2 & BI)

Le module **Tableaux de bord** constitue le centre de contrôle opérationnel et stratégique d'ELYKIA. Il offre aux gestionnaires, secrétaires, chefs d'agence et magasiniers une visibilité immédiate et en temps réel sur la santé financière, le recouvrement des créances, la mobilisation de l'épargne tontine, l'activité commerciale et la gestion des stocks.

L'application web propose deux niveaux de pilotage complémentaires :
1. **Le Tableau de bord opérationnel V2 (Menu Accueil)** : Suivi au mois le mois des flux d'exploitation, des crédits en cours, des cotisations tontine, des alertes de rupture et des transactions récentes.
2. **Le Dashboard décisionnel BI (Menu Dashboard BI)** : Plateforme de Business Intelligence offrant une analyse multi-périodique des tendances de vente, de la rentabilité commerciale, de la solvabilité du portefeuille et de la rotation des stocks.

---

## 1. Tableau de bord opérationnel V2 (Menu Accueil)

Accessible dès la connexion via l'icône d'accueil de la barre latérale, le **Dashboard V2** consolide l'ensemble des données d'exploitation en temps réel.

<!-- CAPTURE À INSÉRER : Vue d'ensemble du Dashboard V2 montrant le sélecteur de mois, la grille des 5 KPIs, les graphiques d'évolution et les alertes stock. -->

### A. Bandeau de contrôle temporel et actualisation
En tête de page, la barre de navigation et le bandeau de pilotage affichent :
* **Horloge temps réel** : Affichage permanent de la date et de l'heure à la seconde près.
* **Horodatage de synchronisation** : Indication de la dernière actualisation des données (`Actualisation : HH:mm:ss`).
* **Sélecteur de mois civil** : Un contrôle interactif muni d'un calendrier annuel permettant de sélectionner n'importe quel mois de l'exercice en cours ou passé. Dès la sélection, l'ensemble des indicateurs, graphiques et listes se recalculent instantanément sur le mois cible.
* **Bouton « Actualiser »** : Permet de recharger immédiatement l'ensemble des métriques sans recharger la page entière du navigateur.

---

### B. La grille supérieure regroupe 5 indicateurs clés synthétiques. Ces indicateurs financiers s'affichent si vous disposez des habilitations de consultation financière.

| Carte KPI | Visuel & Teinte | Métrique principale affichée | Sous-indicateurs & Détails | Particularités métier |
|---|---|---|---|---|

#### 1. Évolution des Ventes et Recouvrements
* **Courbes comparatives** : Affiche sur le même axe la courbe des **Ventes à crédit** (bleu marine) et la courbe des **Recouvrements / Encaissements** (bleu cyan).
* **Bascule de granularité** : Trois boutons en haut à droite du graphique permettent de changer immédiatement l'échelle temporelle d'analyse :
  * **Mois** : Découpage journalier précis sur les jours du mois sélectionné.
  * **Trimestre** : Agrégation trimestrielle (T1, T2, T3, T4) de l'exercice.
  * **Année** : Cumul annuel global.
* **Formatage intelligent** : Les montants sur l'axe vertical sont automatiquement abrégés pour une clarté optimale (ex : `500 k`, `1,2 M`).

#### 2. Statut & Disponibilité du Stock (Graphique Donut)
* Diagramme circulaire ventilé en 3 segments de couleurs normées :
  * **En stock (Vert)** : Articles disposant d'une quantité suffisante pour honorer les demandes.
  * **Stock faible (Orange)** : Articles ayant atteint ou franchi le seuil d'alerte de réapprovisionnement.
  * **Rupture de stock (Rouge)** : Articles indisponibles (quantité égale à 0).
* Au centre du diagramme, le **pourcentage de disponibilité globale** du magasin est indiqué en grand.

---

### D. Panneaux de traçabilité des transactions récentes

Deux panneaux situés sous les graphiques permettent un audit visuel direct des flux :

#### 1. Dernières Ventes
* Liste les 5 dernières ventes à crédit conclues dans l'application.
* Présente pour chaque ligne :
  * L'avatar et le nom complet du client avec sa référence de dossier (`#REF`).
  * Le montant total de la vente en FCFA.
  * Le badge de statut coloré : **Nouveau** (Gris - en attente de validation), **Validé** (Bleu - validé par la gestion), **En cours** (Vert - marchandise livrée, crédit en cours de remboursement) ou **Soldé** (Pourpre - crédit intégralement soldé).
  * La date de démarrage de la vente.
* Un lien direct **« Voir tout »** redirige vers la liste complète des ventes (menu latéral **Ventes > Liste des ventes**).

#### 2. Activité Récente
* Fil chronologique des 5 dernières opérations administratives et financières (ouvertures/fermetures de caisse, versements bancaires, modifications de portefeuille).
* Affiche un message explicatif, une icône thématique et le temps écoulé en langage naturel (`il y a 10 min`, `il y a 2 h`).
* Un lien direct **« Voir tout l'historique »** redirige vers le [Rapport Journalier](reporting_config.md) (menu **Rapports > Rapport Journalier**).

---

### E. Section Alertes Stock Magasin
Cette section s'affiche au bas du tableau de bord pour les profils en charge du stock (si vous ne voyez pas cette section, vous ne disposez pas des habilitations requises) afin de prévenir tout arrêt de distribution :
* **Tableau Rupture de Stock (Rouge)** : Liste paginée des articles dont le stock physique est tombé à zéro (numéro d'ordre, nom de l'article, catégorie/type).
* **Tableau Rupture Imminente (Orange)** : Liste paginée des articles dont le niveau de stock est critique, avec affichage d'une pastille numérique d'alerte.
* **Lien direct** : Le bouton **« Voir le catalogue »** permet de basculer immédiatement sur la gestion des articles (menu **Articles > Liste**).

---

## 2. Tableau de bord décisionnel BI (Menu Dashboard BI)

Accessible via le menu latéral **Dashboard BI** pour les profils d'analyse, directeurs et gestionnaires, ce module est conçu pour l'analyse stratégique approfondie et le pilotage de la performance.

<!-- CAPTURE À INSÉRER : Page Dashboard BI avec filtres Aujourd'hui/Semaine/Mois/Année/Personnalisé, cartes de rentabilité et centre d'alertes. -->

### A. Filtres de période multi-dimensionnels
Le Dashboard BI propose une barre de sélection temporelle rapide à 5 options :
1. **Aujourd'hui** : Analyse de la journée en cours.
2. **Cette semaine** : Synthèse hebdomadaire glissante.
3. **Ce mois** : Vue consolidée du mois civil.
4. **Cette année** : Bilan annuel cumulé.
5. **Personnalisé** : Déploiement de deux sélecteurs de calendrier permettant de définir une plage de dates libre (`Date début` et `Date fin`).

### B. Indicateurs stratégiques de rentabilité
Le bandeau BI présente 4 cartes de performance avancée :
* **Chiffre d'Affaires Ventes** : Volume total des ventes conclues sur la période et taux de variation par rapport à la période précédente.
* **Marge Brute Dégagée** : Marge commerciale nette réalisée en FCFA et pourcentage de marge sur coût d'achat.
* **Encaissements & Recouvrement** : Cumul des liquidités réellement collectées et taux de recouvrement effectif par rapport au prévisionnel.
* **Valeur Globale du Stock** : Montant immobilisé en magasin et taux de rotation des marchandises.

### C. Liens rapides d'analyse spécialisée
Trois raccourcis permettent de plonger dans les sous-modules de Business Intelligence :
* **Analyse des Ventes** : Analyse détaillée du chiffre d'affaires ventilé par commercial, par article et par catégorie.
* **Analyse des Recouvrements** : Analyse fine des créances en souffrance, pyramide des retards de paiement et distribution de solvabilité des clients.
* **Analyse du Stock** : Matrice de rotation des stocks, détection des articles dormants et suivi des alertes d'approvisionnement.

### D. Centre d'Alertes et Notifications BI
Le module BI analyse automatiquement les risques opérationnels et génère des cartes d'avertissement en temps réel :
* **Alerte Ruptures** : Notification rouge dès qu'un article passe en rupture avec lien vers le détail.
* **Alerte Stock Faible** : Notification jaune listant les articles sous le seuil critique.
* **Alerte Créances en Souffrance** : Avertissement rouge indiquant le montant cumulé des échéances impayées nécessitant une relance du chef de recouvrement.
* **Indicateur d'Efficacité de Recouvrement** : Pastille de notation automatique (Excellente, Bonne, Vigilance) selon le ratio montant collecté / montant attendu.

---

## 3. Bonnes pratiques de lecture et réflexes de gestion

1. **Toujours vérifier la période active** : Avant d'analyser un montant ou de tirer une conclusion sur le chiffre d'affaires, vérifiez systématiquement le mois sélectionné dans le sélecteur temporel.
2. **Différencier stock magasin et stock commercial** : Ne confondez pas la valorisation globale du stock magasin (articles physiques en réserve) avec le stock commercial attribué aux équipes terrain.
3. **Contrôler les créances avant d'octroyer de nouvelles ventes** : Utilisez le ratio *Recouvrement encours / Crédits en cours* pour apprécier la liquidité globale avant d'approuver de nouveaux dossiers de vente à crédit.
4. **Bouton d'actualisation** : Après la clôture d'une caisse, la réception d'un arrivage ou la validation d'une série de ventes, cliquez sur **« Actualiser »** pour rafraîchir instantanément les agrégats financiers.



\newpage



---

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




\newpage



---

# Gestion des stocks, réceptions et inventaires (Vision Gestionnaire)

Dans l'application ELYKIA, la marchandise suit un circuit d'approvisionnement et de distribution hautement sécurisé. Chaque mouvement physique est tracé par une étape de validation stricte, interdisant toute entrée ou sortie non autorisée.

L'organisation repose sur **trois niveaux étanches de stock** :
1. **Stock Central Magasin** : Stock physique détenu au dépôt principal, administré par le magasinier et audité par les inventaires.
2. **Stock Commercial** (accessible via le menu latéral **Stock Commercial**) : Stock opérationnel attribué aux commerciaux pour les ventes à crédit.
3. **Stock Tontine** : même menu **Stock Commercial**, sélecteur **Tontine**. Stock réservé aux livraisons de fin d'exercice des membres de la tontine.

---

## 1. Référentiel Articles et Valorisation du Stock

Pour consulter l'ensemble des articles, rendez-vous dans le menu latéral puis cliquez sur **Articles**.

Le catalogue centralise les articles commercialisables, leurs grilles tarifaires et leurs seuils d'alerte logistique.

<!-- CAPTURE À INSÉRER : Liste du catalogue d'articles avec filtres de type, prix d'achat/vente et seuils de réapprovisionnement. -->

### A. Données obligatoires de la fiche article (Bouton « Nouvel Article »)
* **Identification produit** : Nom de l'article, Marque, Modèle et Catégorie / Famille de produits.
* **Grille tarifaire à 3 niveaux** :
  * **Prix d'achat fournisseur** : Coût d'acquisition servant de base au calcul de valorisation du stock et aux marges brutes.
  * **Prix de vente comptant** : Montant appliqué lors des règlements immédiats en espèces, à l'unité.
  * **Prix de vente à crédit** : Montant contractuel pour les paiements échelonnés sur 30 jours (incluant la marge financière).
* **Colis** : si l'article se reçoit en carton ou en sac, indiquez le nombre d'unités du colis. Ce nombre peut être impair. Le demi-gros est la moitié du colis lorsque le nombre est pair. Lorsqu'il est impair, le champ **Unités du demi-gros** apparaît : laissez-le vide s'il n'y a pas de demi-gros, ou indiquez combien d'unités il contient.
* **Prix de vente du colis** : prix de vente du gros, et prix de vente du demi-gros seulement si le demi-gros existe. Vous pouvez aussi ajouter des offres libres, par exemple 3 unités pour 250 : le montant est celui des 3 unités, pas le prix d'une seule.
* **Paramètres de réapprovisionnement** :
  * **Point de commande (Seuil d'alerte)** : Quantité minimale en deçà de laquelle l'article bascule en alerte orange *Rupture imminente*.
  * **Niveau de stock optimal** : Quantité cible recommandée en magasin.

La liste des articles affiche **En stock**, **Réservé** et **Disponible** du magasin de l'agence. Sur la fiche d'un article, le bloc **Réservations** indique le total réservé, puis chaque origine : quantité, type, référence, commercial, client et date. L'origine peut être une vente comptant, une demande de stock commercial, un transfert entre agences ou une commande client. Une référence de vente comptant ouvre cette vente. Une ligne **Réservation antérieure** est une quantité déjà réservée dont l'origine n'a pas pu être retrouvée.

Le bloc **Substituts de même type** permet d’associer des articles de la même catégorie. Si le stock de l’article demandé ne suffit pas, ces substituts sont proposés à la vente, à la commande ou à la livraison. Chaque substitut garde son prix.

---

## 2. Entrées Fournisseurs & Historique des Réceptions

Toute livraison de marchandise par un fournisseur doit faire l'objet d'une saisie d'entrée, soumise à une **validation préalable obligatoire** du gestionnaire avant d'impacter le stock disponible.

Pour accéder à la liste des réceptions, ouvrez le menu latéral **Stock Commercial**, puis cliquez sur **Historique Entrée**.

<!-- CAPTURE À INSÉRER : Page Historique des réceptions avec les filtres de recherche, les statuts et les boutons Valider / Refuser / Abandonner. -->

### A. Circuit d'approbation d'une réception
1. **Saisie de l'entrée** : Le magasinier saisit les articles et quantités reçus via le bouton **« Entrées stock »** de la page **Inventaires**.
2. **Étape « En attente »** : Une référence de réception unique est générée. Les articles ne sont **pas encore intégrés** au stock vendable.
3. **Contrôle et Validation par le gestionnaire** :
   * Rendez-vous dans **Stock Commercial > Historique Entrée**.
   * Cliquez sur **« Voir »** pour contrôler la concordance entre le bon de livraison fournisseur physique et les quantités saisies à l'écran, ou directement sur **« Valider »**.
   * Une fenêtre de confirmation liste les articles. Les prix d'achat (unitaire, ou prix du colis / demi-colis) sont préremplis avec le catalogue : vous pouvez les modifier ou les laisser tels quels. Le demi-gros n'est proposé que s'il est défini sur la fiche. Les prix de vente du lot (unité, gros, demi-gros) sont aussi préremplis et modifiables pour cette entrée.
   * Cliquez sur **« Confirmer la validation »** : le stock magasin est **instantanément augmenté** avec les prix confirmés. En cas d'erreur, le message s'affiche dans la fenêtre : corrigez puis renvoyez.
   * **Refuser** : Rejette la réception en cas de non-conformité majeure (marchandise abîmée, erreur de produit). Le statut passe à **Refusé**.
   * **Abandonner** : Permet au créateur de la réception en attente de supprimer sa saisie avant validation si une erreur a été commise.
   * **Annuler** : Réservé aux gestionnaires habilités pour annuler une réception déjà validée suite à une régularisation comptable, décrémentant le stock du magasin.

| Statut Réception | Badge Couleur | Impact sur le Stock Magasin | Actions Disponibles |
|---|---|---|---|
| **En attente** | Jaune | **Aucun impact** (en cours de contrôle) | Valider, Refuser, Abandonner |
| **Validée** | Vert | **Stock magasin augmenté** | Voir, Annuler (selon vos droits) |
| **Refusée** | Rouge | Aucun impact (réception rejetée) | Voir |
| **Annulée** | Gris | Le stock préalablement ajouté est **retiré** | Voir |

### B. Consulter le détail et télécharger les documents
1. **Ouvrir le détail** : cliquez sur **« Voir »**. Vous retrouvez la référence, la date, le reçu par, le montant total, puis la liste des articles avec quantité, prix d'achat et prix total de chaque ligne.
2. **Télécharger la fiche d'une entrée** : depuis le détail, cliquez sur **« Télécharger PDF »**. Le document reprend les articles, les quantités et le montant total de l'entrée.
3. **Télécharger le récapitulatif d'une journée** :
   * Sur **Historique Entrée**, choisissez une **date** dans le filtre.
   * Cliquez sur **« PDF du jour »**.
   * Le fichier regroupe toutes les entrées de ce jour, avec les quantités cumulées par article et le montant total de la journée.

---

## 3. Demandes de Sortie de Stock Commercial

Pour suivre les mouvements de réapprovisionnement des commerciaux, rendez-vous dans le menu latéral **Stock Commercial**, puis cliquez sur **Demandes de sortie**.

Le réapprovisionnement suit ces étapes : **À valider**, **À préparer**, **Prêtes à remettre**, puis **Remises**.

<!-- CAPTURE À INSÉRER : Liste des demandes de sortie de stock commercial avec statuts Créée, Validée, Livrée et boutons d'action. -->

### A. Les étapes de traitement pas à pas
1. **Étape 1 : Création (Statut « Créée »)** :
   * Le commercial (ou le gestionnaire) soumet une demande via le bouton **« Nouvelle demande »** en sélectionnant le commercial destinataire, les articles et les quantités voulues.
   * La demande est en attente d'approbation hiérarchique. Le créateur ou le gestionnaire peut encore la **Modifier** ou l'**Annuler**.
2. **Étape 2 : Validation gestionnaire (Statut « Validée »)** :
   * Le gestionnaire contrôle la disponibilité physique en magasin et les encours du commercial, puis clique sur le bouton vert **« Valider »**.
   * La demande passe à l'état **Validée**. La marchandise est alors réservée au magasin.
   * Tant que la demande n'est pas livrée, **Annuler** reste disponible dans la liste et en bas de la fenêtre **Voir**. Après confirmation, la demande passe au statut **Annulée**. Le stock du magasin ne change pas.
   * Si la demande est liée à des **commandes** (mention « Commandes liées » dans la liste), les commandes encore en attente passent automatiquement à **Validée**. Elles restent **Validée** si la demande de sortie est ensuite annulée.
3. **Étape 3 : Préparation puis remise** :
   * Sur **Demandes de sortie**, l'onglet **À préparer** propose **Préparer**. Le prélèvement est saisi ligne par ligne, puis **Marquer préparée**.
   * L'onglet **Prêtes à remettre** propose **Remettre**. Il faut indiquer **Reçu par**.
   * À la remise, seule la quantité préparée sort du stock magasin et le stock du commercial est crédité. La demande passe à **Remises**.

Une vente payée au comptoir se remet depuis **Remises magasin**, avec le bouton **Remettre**. La vente est alors soldée.

### B. Détail d'une demande
1. Cliquez sur **« Voir »**.
2. La référence de la demande s'affiche en haut de la fenêtre.
3. Contrôlez le commercial, les dates, le statut et la liste des articles.
4. Pour une demande au statut **Créée**, **« Valider »** et **« Refuser »** sont en bas de la fenêtre. Pour une demande au statut **Validée**, **« Annuler »** est en bas de la fenêtre. La confirmation est la même que depuis la liste.
5. Cliquez sur **« Télécharger »** pour enregistrer la fiche de sortie de cette demande.

### C. Téléchargements et exports PDF
* **Fiche de sortie unitaire** : Téléchargement du bon de sortie physique signé pour une demande précise.
* **Télécharger sélection (N)** : Cochez plusieurs demandes dans la liste pour générer en un clic un PDF d'approvisionnement consolidé.
* **Fiche sortie PDF globale** : Export synthétique sur la période active (*Aujourd'hui, Cette semaine, Ce mois, Mois précédents*).

---

## 4. Stock Tontine (sélecteur Tontine)

Dans **Stock Commercial**, les écrans **Demandes de sortie**, **Stock** et **Retours** proposent le sélecteur **Crédit** / **Tontine** sous le titre.

1. Ouvrez l'écran voulu.
2. Cliquez sur **Tontine**.
3. La liste, les filtres et les actions se rechargent pour les mouvements tontine.

* Ce stock prépare les paniers de fin d'exercice des membres ayant cotisé.
* Le cycle d'approbation (**Créée → Validée → Livrée**) et le retour (**En attente → Réceptionné**) suivent les mêmes boutons que le stock crédit.
* Sur **Demandes de sortie**, **« Voir »** ouvre le détail : la référence est en haut. Pour une demande **Créée**, **« Valider »** et **« Refuser »** sont en bas de la fenêtre. Pour une demande validée encore à préparer, **« Annuler »** est en bas de la fenêtre. **« Télécharger »** enregistre la fiche de cette demande. La préparation et la remise suivent **Préparer**, **Marquer préparée**, puis **Remettre** avec **Reçu par**.
* Une demande créée depuis **Tontines > Livraison** affiche **Commandes liées**. Le détail de la demande liste chaque commande : référence, membre, statut, date prévue et montant. À la validation, ces commandes encore en attente passent à **Validée**. Le magasinier livre le commercial en une seule opération, pour toutes les commandes regroupées. La fiche PDF d'une demande sélectionnée reprend ces commandes liées.
* **Stock**, onglet **Tontine** : le stock de l'année pour toute l'équipe. Le flux **Pris = Livré + Retourné + Restant** est donné en quantités et en valeur. Le tableau a une ligne par commercial, triée par valeur restante. Dépliez une ligne pour voir ses articles, avec **Mouvements** et **Livraisons**. **PDF** télécharge le rapport tontine du commercial. Le sélecteur **Année** affiche les années précédentes. Ce stock n'a ni dette ni recouvrement.
* **Retours** permet de **Réceptionner** un retour au statut **En attente**.

---

## 5. Inventaires physiques et réconciliation des écarts

Accessible via le menu latéral **Inventaires**, ce module permet de confronter le stock théorique calculé par l'informatique au stock physique réel compté sur les étagères du magasin dépôt.

<!-- CAPTURE À INSÉRER : Panneau d'actions inventaire avec boutons Créer un inventaire, Saisir quantités physiques, Réconcilier les écarts et Clôturer. -->

### A. Indicateurs de valorisation du stock magasin
Pour les gestionnaires, le bandeau supérieur présente 5 métriques financières stratégiques :
1. **Valeur d'achat FIFO / Total achat** : Valeur monétaire du stock au coût d'acquisition fournisseur.
2. **Prix total vente crédit** : Valeur projetée de réalisation du stock si l'ensemble des articles est distribué à crédit.
3. **Marge estimée (crédit)** : Marge brute prévisionnelle dégagée sur le stock (Vente crédit $-$ Coût d'achat).
4. **Prix total vente comptant** : Valeur du stock au prix de vente comptant.
5. **Marge estimée (comptant)** : Marge brute projetée au comptant.

### B. Déroulement méthodique d'une session d'inventaire
Une session d'inventaire se déroule en 4 étapes séquentielles :

```mermaid
graph LR
    A["1. Créer l'inventaire<br/>(En cours)"] --> B["2. Télécharger PDF<br/>& Compter en rayon"]
    B --> C["3. Saisir quantités<br/>physiques constatées"]
    C --> D["4. Réconcilier les écarts<br/>& Clôturer"]
```

1. **Création de session** : Cliquez sur le bouton vert **« Créer un inventaire »**. La session est créée au statut **Brouillon** et affiche la date, le statut et l'auteur. Elle passe à **En cours** dès que des quantités physiques sont enregistrées.
2. **Impression de la feuille de comptage** : Cliquez sur **« Télécharger PDF »** pour éditer le document de comptage vierge destiné aux équipes de magasin.
3. **Saisie des quantités réelles** : Cliquez sur **« Saisir quantités physiques »**. Dans la fenêtre qui s'ouvre, saisissez les quantités effectivement dénombrées pour chaque référence d'article.
4. **Réconciliation des écarts** :
   * Cliquez sur **« Réconcilier les écarts »** pour afficher la balance comparative : `Quantité Théorique Système` vs `Quantité Physique Constatée` = `Écart (Surplus ou Manquant)`.
   * Enregistrez les motifs d'écart (casse, avarie, vol, erreur de saisie).
5. **Clôture définitive** : Cliquez sur **« Clôturer l'inventaire »**. Les stocks théoriques sont automatiquement réalignés sur le comptage physique approuvé et la session est archivée dans l'**Historique des inventaires** (accessible via l'onglet ou le bouton Historique).

### C. Annuler un brouillon

1. Tant que le statut affiché est **Brouillon**, cliquez sur **« Annuler l'inventaire »**.
2. Confirmez. Le stock du magasin n'est pas modifié.
3. Le bouton **« Créer un inventaire »** redevient disponible.
4. Dans **Historique inventaires**, le filtre **Annulé** retrouve cette session.

### D. Stock magasin pendant l'inventaire

Tant que l'inventaire est **Brouillon** ou **En cours**, les entrées de stock, la remise à zéro, la livraison d'une sortie et le retour de marchandise vers le magasin sont refusés. Le message affiché est : « Un inventaire est en cours. Veuillez attendre la fin de l'inventaire avant de continuer cette opération. »

Les ventes et les crédits pris sur le stock du commercial restent possibles. Une demande de sortie peut être créée ; sa livraison attend la fin ou la suspension de l'inventaire.

### E. Suspendre et reprendre

1. Sur un inventaire **Brouillon** ou **En cours**, cliquez sur **« Suspendre l'inventaire »** et confirmez. Le statut devient **Suspendu**. Les entrées et sorties de magasin redeviennent possibles. Un autre inventaire ne peut pas être créé tant que celui-ci est suspendu.
2. Pour continuer le comptage, cliquez sur **« Reprendre l'inventaire »**.
3. Confirmez : « La reprise recalcule les quantités théoriques à partir du stock actuel. Les quantités physiques déjà saisies seront effacées. »
4. Le statut repasse à **En cours**. Saisissez à nouveau les quantités physiques.

---

## 6. Historique des annulations de ventes (Menu Ventes > Annulation Ventes)

Cet écran présente les annulations de ventes déjà effectuées et leurs pièces d'audit.

1. Dans le menu latéral, cliquez sur **Ventes**, puis sur **Annulation Ventes**. L'écran **Rapports & Archives d'Annulations de Ventes** s'ouvre.
2. Au besoin, filtrez avec **Recherche**, **Commercial** et la **Période ciblée** (date début / date fin), puis **Appliquer**. **Réinitialiser** efface les filtres.
3. Chaque ligne indique l'opération et sa date, le commercial, la période ciblée, le statut, le nombre de ventes annulées, le montant reversé, les ventes rejetées et la personne qui a lancé l'opération.
4. Cliquez sur **Actualiser** pour recharger la liste.
5. Cliquez sur **Voir** pour ouvrir le détail : motif déclaré, ventes annulées, ventes rejetées et **Pièces justificatives et rapports d'audit**.
6. Cliquez sur **Télécharger** pour récupérer le bordereau d'annulation d'une vente ou le rapport de synthèse de l'opération.

<!-- CAPTURE À INSÉRER : historique des annulations de ventes et fenêtre de détail avec les pièces d'audit -->


---

## 7. Stock commercial continu, couches FIFO et réalignement de prix

Le stock confié à chaque commercial est suivi en continu par activité (**Crédit** et **Tontine**), avec report naturel d'un mois sur l'autre :

1. Dans **Stock Commercial > Stock**, ouvrez la fiche d'un commercial puis cliquez sur un article pour ouvrir le panneau de détail.
2. L'onglet **Couches FIFO** affiche le stock continu en main et chaque couche ouverte avec son **Coût d'achat FIFO** (qui ne change jamais) et son **Prix de vente actif**.
3. **Réaligner le prix de vente** : saisissez le nouveau prix et cliquez sur **« Appliquer »**. Le prix de vente des unités déjà sorties s'aligne sur le nouveau tarif sans retour magasin et sans modifier le coût d'achat.
4. **Transférer vers le stock Tontine** : saisissez la quantité et cliquez sur **« Transférer »** pour déplacer des unités du stock Crédit du commercial vers sa poche Tontine, sans mouvement au magasin.
5. Dans **Administration > Paramètres**, le paramètre **`CREDIT_SALE_PRICE_SOURCE`** permet de choisir entre **Prix figé sur la couche FIFO (réalignable)** et **Prix catalogue courant au moment de la vente**.


\newpage



---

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


\newpage



---

# Rapports d'activité, Assistant ELYKIA IA & Paramètres (Guide Gestionnaire & Analyste)

Ce guide détaille l'ensemble des modules d'analyse, d'archivage mensuel, d'interrogation par intelligence artificielle et de paramétrage des référentiels d'agence.

---

## 1. Rapport Journalier d'activité

Pour y accéder, rendez-vous dans le menu latéral et cliquez sur **Rapport Journalier**.

Le menu ouvre la **nouvelle présentation** du rapport : un cockpit qui montre en un écran ce que l'équipe doit remettre en caisse, ce qui a été versé et qui est en écart. L'**ancienne présentation**, organisée en onglets, reste disponible (voir plus bas).

### Nouvelle présentation : pilotage des commerciaux

<!-- CAPTURE À INSÉRER : Cockpit équipe avec les 4 chiffres, les points d'attention et le tableau équipe. -->

#### Visite guidée
À la première ouverture de chaque écran (cockpit, fiche commercial, versements, journal), une **visite guidée** présente les zones une par une : cliquez sur **Suivant**, **Précédent** ou **Passer** (la touche **Échap** ferme la visite, les flèches du clavier font avancer ou reculer). Elle n'est proposée qu'une fois ; le bouton **Visite guidée** en haut de l'écran la relance à tout moment.

#### Filtres
* **Période** : **Aujourd'hui**, **Semaine** (depuis lundi), **Mois**, ou **Dates** pour choisir une plage puis **Appliquer**.
* **Commercial** : laisser vide pour toute l'équipe, ou choisir un commercial.
* Les filtres suivent l'utilisateur d'un écran à l'autre (fiche, versements, journal) et restent dans l'adresse de la page : un lien copié rouvre le rapport sur la même période.

#### Cockpit équipe
1. **Les 4 chiffres à lire en premier** :
   * **Dû à la caisse** : ce que les commerciaux doivent remettre pour la période. C'est l'« A Verser » des opérations de la période **plus les rattrapages saisis** pendant la période pour des jours passés. La sous-ligne détaille **Opérations · Rattrapages** et la variation par rapport à la période précédente de même durée (**vs hier** pour Aujourd'hui).
   * **Versé au secrétariat** : total des versements portés sur la période, avec le surplus éventuel.
   * **Reste à verser** : ce qui n'est pas encore rentré. À zéro, tout l'argent dû est en caisse.
   * **Taux de versement** : part du dû déjà versée. Les **manquants antérieurs** (jours avant la période) sont rappelés dessous.
2. **Points d'attention** : les écarts, du plus gros montant au plus petit — argent non versé, rattrapages non versés, surplus à équilibrer, manquants antérieurs. Un clic ouvre la fiche du commercial, ou l'écran Versements pour un surplus.
3. **Tableau équipe** : une ligne par commercial, les commerciaux en retard en haut. Colonnes **Crédit**, **Tontine** (cotisations de la période), **Rattrapages** (cotisations de jours passés saisies pendant la période), **Dû caisse**, **Versé**, **Écart** (− manquant, + versé en trop) et **Statut** (*En retard*, *Surplus*, *À jour*, *Inactif*). Un rattrapage n'est jamais compté à la fois dans Tontine et dans Rattrapages. Un clic sur le nom ouvre la fiche.
4. **Caisse** : total encaissé de toutes les caisses, dépenses hors approvisionnement, dépenses avec approvisionnement et **solde de caisse** (même calcul que l'ancienne « Synthèse caisse »).
5. **Origine du dû** : répartition crédit, tontine, rattrapages et solde des nouveaux comptes.
6. **Portefeuille crédit de l'année** (équipe) : portefeuille confié, versé, reste chez les commerciaux, reste chez les clients, dette marchandise. Il ne dépend pas de la période et se charge quand on fait défiler jusqu'à lui.
7. Les boutons **Versements & rapprochement** et **Journal des opérations** ouvrent les deux écrans détaillés.

#### Fiche commercial
Ouverte depuis le tableau, une alerte ou le filtre Commercial. Un commercial connecté arrive directement sur sa propre fiche.
* **Rapprochement de la période** : Crédit + Tontine + Solde Nx + Rattrapages = **Dû à la caisse** ; Dû − **Versé** = **Reste**. Les manquants antérieurs sont rappelés dessous.
* **Activité** en trois blocs : **Crédit** (sortie stock, ventes, recouvrements, commandes, avances, reliquats), **Tontine** (collectes, rattrapages saisis et déjà versés, adhésions, livraisons), **Clients** (nouveaux clients, solde des nouveaux comptes, opérations).
* **7 derniers jours** : pour chaque jour, ce qui était à verser (barre claire) et ce qui a été versé (barre foncée, orange en cas de retard).
* **Bilans de l'année** crédit et tontine, avec **Reste chez les clients · détail**. Si les versements tontine dépassent les collectes, une mention **À vérifier** l'indique : l'écart vient en général de collectes faites chez des membres non enregistrés, que le contrôle carnet permet de retrouver.
* **Nouveau versement** (un seul jour affiché, montant restant dû) et **Équilibrer le surplus** sont disponibles ici. Les flèches **‹ ›** passent au commercial précédent ou suivant ; **Télécharger le PDF** reprend le rapport du commercial.

#### Versements & rapprochement
* Totaux de la période : **Total versé**, **Crédit**, **Tontine** (rattrapages compris), **Solde nouveaux comptes**, **Surplus non catégorisé**.
* Un dépôt par ligne (heure, référence, commercial, reçu par, ventilation, total). Les lignes en surplus sont surlignées et proposent **Équilibrer**. Les rattrapages répartis sur des jours passés sont détaillés sous le dépôt. Le filtre **Avec surplus** ne garde que les dépôts concernés. Le gestionnaire peut **Annuler** un versement dans les 3 jours (l'administrateur sans délai).
* **Remise secrétaire → gérant** ouvre la remise de caisse (ancien onglet « Remise »).

#### Remise au gestionnaire
Le bouton **Remise au gestionnaire**, en haut du cockpit, ouvre l'écran de remise de la nouvelle présentation : mois et dates, six indicateurs (reste à remettre, crédit, tontine, solde des nouveaux comptes, dépenses, montant net), dépenses à déduire, **Soumettre la remise** (secrétaire), **Accuser réception** ou **Initier la réception** (gestionnaire), et historique des remises. Une secrétaire sans indicateurs financiers arrive directement sur cet écran. Détail du cycle : [Finances & Remises](finance.md).

#### Journal des opérations
* Une carte par type d'opération avec son nombre et son montant ; un clic ne garde que ce type, un second clic l'enlève.
* La liste est horodatée et paginée ; **Exporter en PDF** reprend la période, le commercial et le type choisis.

#### Revenir à l'ancienne présentation
Le lien **Ancienne présentation**, en haut du cockpit et de la fiche, ouvre l'écran en onglets décrit ci-dessous, sur la même période et le même commercial. Un bandeau en haut de l'ancienne présentation permet de revenir à la nouvelle. **Recouvrement terrain** ouvre le board de pilotage du recouvrement, sur la même période : points d'attention, taux du mois et objectif, comparaison au mois précédent, tendance sur 30 jours, retards prioritaires et, par défaut, **Tous les chefs** côte à côte ; un chef choisi montre aussi sa couverture des carnets, son activité terrain, ses opérations et l'export PDF. Un chef de recouvrement sans indicateurs financiers arrive directement sur cet écran. Détail : guide [Chef de recouvrement — application web](../recovery-manager/web.md).

| Ancienne tuile | Où la trouver |
|---|---|
| A Verser (Crédit / Tontine / Solde Nx) | Colonnes Crédit, Tontine et Dû caisse du tableau ; rapprochement de la fiche |
| Versé, Reste | Colonnes Versé et Écart ; rapprochement de la fiche |
| Tontine Rattrapages | Colonne Rattrapages ; bloc Tontine de la fiche |
| Synthèse caisse | Bloc Caisse du cockpit |
| Bilan crédit / tontine | Bas de la fiche commercial ; portefeuille équipe en bas du cockpit |
| Onglets Journal, Versements, Remise | Écrans Journal et Versements |

### Ancienne présentation (onglets)

L'ancienne présentation propose 5 onglets thématiques. Elle reste accessible pendant la transition.

<!-- CAPTURE À INSÉRER : Écran du Rapport Journalier avec sélecteur de période, sélecteur de commercial, bouton Voir marges et onglets de navigation. -->

### A. Barre de filtres globale
Les filtres définis dans la barre supérieure s'appliquent automatiquement à l'ensemble des onglets du rapport :
* **Période** : Boutons rapides **« Aujourd'hui »**, **« Cette semaine »**, **« Ce mois »**, ou **« Personnalisé »** (avec calendrier interactif pour choisir une plage *Du ... Au ...*).
* **Filtre Commercial** :
  * **Pour un commercial** : Votre nom est pré-sélectionné automatiquement. Vous visualisez uniquement vos propres données d'activité (vos ventes, vos recouvrements, vos collectes).
  * **Pour un gestionnaire** : Vous pouvez laisser le champ vide pour obtenir la consolidation globale de toute l'agence, ou sélectionner un commercial dans la liste pour auditer son portefeuille spécifique. La **Synthèse caisse** de la Vue d'ensemble reste celle de toutes les caisses, même lorsqu'un commercial est choisi.
* **Bouton « Voir marges » / « Masquer marges »** : Disponible pour les profils habilités, ce bouton permet d'afficher ou de masquer les indicateurs de marge commerciale brute calculée sur les ventes.
* **Bouton « Réinitialiser »** : Remet les filtres sur la période par défaut.

---

### B. Onglet 1 : Vue d'ensemble
Cet onglet présente la synthèse globale de la performance de l'agence sur la période :

#### 1. Bilans annuels (lorsqu'un commercial est sélectionné)
Dès qu'un commercial est ciblé dans la barre de filtre, deux blocs de bilan annuel apparaissent :
* **Bilan Crédit Annuel** :
  * **Portefeuille confié** : Valorisation totale des articles confiés pour distribution au commercial au cours de l'année (stock d'ouverture au 1er janvier + dotations nettes des mouvements).
  * **Stock d'ouverture** : Valeur du stock détenu par l'agent au premier jour de l'exercice.
  * **Total Ventes** : Montant global des ventes à crédit contractualisées.
  * **Portefeuille cédé / reçu** : Montants issus des passations de dossiers entre commerciaux.
  * **Versements crédit** : Montant cumulé des remboursements déjà encaissés et remis en caisse.
  * **Reste chez le commercial** : Valeur des marchandises actuellement sous la responsabilité physique de l'agent.
  * **Reste chez le client** : Montant total restant dû par les clients du portefeuille. Un clic sur ce montant ouvre la liste nominative des clients débiteurs avec option d'export PDF.
  * **Total carnets** : somme des montants relevés sur les carnets déjà contrôlés. Le sous-texte indique le montant des écarts encore ouverts lorsque le carnet dépasse le système.
* **Bilan Tontine Annuel** :
  * Total des cotisations collectées sur l'année.
  * Montant des versements tontine remis au siège.
  * Reste des cotisations entre les mains du commercial en attente de versement.
  * **Total carnets** : même lecture que sur le bilan crédit, limitée aux lignes de tontine de l’année contrôlées pour ce commercial.

#### 2. Cartes d'indicateurs de la période
* **Ventes crédit** : Montant total vendu, nombre de contrats signés et marge brute (si activée).
* **Recouvrements crédit** : Montant total encaissé et nombre de règlements d'échéances.
* **Tontine** : Montant total des cotisations perçues et nombre de collectes réalisées.
* **Nouveaux comptes** : Montant des dépôts initiaux d'ouverture et nombre de nouveaux clients enrôlés.

#### Synthèse caisse
Sur la Vue d'ensemble, le bloc **Synthèse caisse** reprend l'ensemble des caisses pour la période choisie (**Aujourd'hui**, **Cette semaine**, **Ce mois** ou **Personnalisé**). Le choix d'un commercial ne change pas ces quatre montants.

1. **Dépenses (avec approvisionnement)** : total de toutes les dépenses de la période, approvisionnements compris.
2. **Dépenses (sans approvisionnement)** : total des dépenses de la période, hors approvisionnements.
3. **Total versé (période)** : argent remis en caisse pendant la période, pour l'ensemble des commerciaux. Les rattrapages de jours précédents remis pendant cette période sont inclus. Un rattrapage remis un autre jour n'entre pas dans ce total. Sous le montant, la ligne **Opérations : … · Rattrapages : …** détaille ce qui appartient aux opérations de la période et ce qui a été remis pour des jours précédents. Si des cotisations de la période ont été remises à une autre date, la mention **Versé après la période** indique leur montant. Lorsqu'un commercial est choisi dans le filtre, une ligne **dont COM005 : …** (avec son nom) précise la part de ce commercial dans ce total, avec ses opérations et ses rattrapages.
4. **Solde de caisse** : total versé moins les dépenses sans approvisionnement. C'est l'argent resté en caisse à la fin de la journée, ou de la période sélectionnée.

<!-- CAPTURE À INSÉRER : Bloc Synthèse caisse de la Vue d'ensemble avec les quatre montants. -->

#### 3. Fiche d’un commercial : à verser, versé et reste
Sur la fiche d’un commercial (après sélection dans le filtre) :
* **A Verser (Crédit / Tontine / Solde Nx)** : ce qui doit être remis en caisse pour chaque catégorie, avec le déjà versé et le reste.
* **Versé** : total des versements de la période. S’il reste un surplus non affecté à une catégorie, la mention **dont surplus non catégorisé** s’affiche sous le montant.
* **Reste** : ce qui manque encore en crédit, tontine ou solde. Un montant déjà couvert par un surplus porte la mention **dont couvert par surplus** : il diminue le reste, sans changer le montant versé de ce jour.
* **Dû à la caisse** : l'« A Verser » de la période plus les **rattrapages saisis** pendant la période pour des jours passés. La ligne **Dû de la période : … · Rattrapages saisis : …** détaille les deux parts. Une cotisation de la période saisie plus tard est déjà dans « A Verser » : elle n'est pas comptée deux fois.
* **Total encaissé** : argent réellement remis par le commercial pendant la période. La ligne **Opérations : … · Rattrapages : …** sépare la part des opérations de la période de la part remise pour des jours précédents. Exemple : si le commercial remet 200 000, dont 150 000 pour les opérations d’aujourd’hui et 50 000 pour des journées passées, la carte affiche 200 000 avec **Opérations : 150 000 · Rattrapages : 50 000**. Les cartes **A Verser**, **Versé** et **Reste** restent celles des opérations de la période.

#### Versement du jour

Lorsque la période affichée est un seul jour et qu’il reste un montant à remettre :

1. Cliquez sur **Faire un versement**.
2. Comptez les espèces dans le billetage.
3. Si des cotisations tontine de jours précédents ont été saisies ce jour-là, la fenêtre affiche le KPI **Reste rattrapages** et un champ **Rattrapage**, séparé de la **Tontine du jour**. Le **Reste à verser** ajoute ces rattrapages au crédit, à la tontine et au solde des nouveaux comptes du jour. Chaque date reçoit au plus le montant saisi ce jour pour elle ; un montant plus ancien encore dû sur cette date reste à remettre sur sa propre date.
4. Le champ **Rattrapage** est rempli automatiquement : le billetage sert d'abord le crédit, la tontine du jour et le solde des nouveaux comptes, puis les rattrapages, des dates les plus anciennes aux plus récentes. Vous pouvez le corriger à la main : le rattrapage saisi est alors réservé en premier et le reste du billetage est réparti sur les autres catégories. Une valeur saisie à la main est conservée si le billetage change. Un rattrapage supérieur au **Reste rattrapages** est signalé et refusé.
5. La liste **Rattrapages du jour** montre la part de chaque date.
6. Cliquez sur **Valider le versement**. Ce qui dépasse les montants dus reste un surplus du jour d’encaissement.

<!-- CAPTURE À INSÉRER : Fenêtre Nouveau versement avec le bloc Rattrapages du jour. -->

#### 4. Équilibrer le surplus
Le bouton **Équilibrer le surplus** est proposé lorsqu’un commercial a un **surplus non catégorisé** et un manque en crédit, tontine ou solde. Ce manque peut être sur la période affichée ou sur un jour plus ancien.

1. Cliquez sur **Équilibrer le surplus**.
2. La fenêtre indique le surplus de toute la période affichée, avec le montant de chaque jour.
3. Le tableau liste chaque jour en manque : crédit, tontine, solde, et le montant qui sera affecté. Un jour antérieur à la période porte la mention **Avant la période**.
4. La case **Utiliser le surplus pour les soldes des nouveaux comptes** est décochée. Le surplus sert alors le crédit, puis la tontine. Ce qui reste passe au crédit et à la tontine des jours suivants. Cochez la case pour que le solde d’un jour soit couvert après le crédit et la tontine de ce jour.
5. Cochez **Prioritaire** sur les jours à servir en premier. Ces jours sont traités du plus ancien au plus récent. Le surplus qui reste va ensuite aux autres jours, du plus ancien au plus récent. Sans case prioritaire, les jours les plus anciens sont servis en premier.
6. Le total qui sera affecté, le surplus restant et le reste après se mettent à jour quand vous changez une case.
7. Cliquez sur **Équilibrer**. Le total versé ne change pas.
8. Après validation, le surplus diminue et le reste du jour couvert diminue d’autant. Si l’argent a été encaissé un autre jour, ce jour affiche **dont couvert par surplus** et son montant versé reste celui qui a été encaissé.
9. Une mention reste visible sur la fiche : date, heure, auteur, montants et jours couverts.
10. La même opération apparaît dans le **Journal des opérations** avec le type **Équilibrage surplus** (filtrable).

Un jour déjà transformé en écart de caisse n’est pas repris par cet équilibrage.

<!-- CAPTURE À INSÉRER : Fiche commercial avec « dont surplus non catégorisé », bouton Équilibrer le surplus et mention d’équilibrage. -->

#### 5. Tableau de performance par commercial (vue agence)
Lorsque aucun agent n'est filtré, un tableau comparatif classe les commerciaux de l'agence selon leurs réalisations de la période (ventes, recouvrements, tontine, nouveaux comptes et total produit).

---

### C. Onglet 2 : Journal des opérations
Le **Journal** est le registre chronologique et exhaustif de toutes les transactions financières enregistrées sur la période :
* Chaque ligne précise la date et l'heure exacte, le type d'opération (Vente, Recouvrement, Cotisation tontine, Dépôt compte, **Équilibrage surplus**), le client ou le sujet, le commercial concerné et le montant en Francs CFA.
* **Filtres par nature** : Isolez en un clic les seuls recouvrements, les ventes, les cotisations ou les équilibrages de surplus.
* **Export PDF** : Le bouton de téléchargement génère une version imprimable officielle du journal des opérations, idéale pour les arrêtés comptables de fin de journée.

---

### D. Onglet 3 : Recouvrement terrain
Réservé aux chefs de recouvrement et aux gestionnaires d'agence :
* **Activité terrain** : Contrôles carnet crédit et contrôles carnet tontine faits sur la période, chacun rapporté au total des dossiers encore en cours. Le détail indique les contrôles conformes et les écarts. Les clôtures crédit (totales et partielles) et les carnets vérifiés sur la période sont affichés à côté. Le filtre Commercial réduit ces totaux au portefeuille de l’agent choisi.
* **Taux du mois** : Pourcentage d'efficacité de recouvrement sur le mois courant (montant encaissé sur le terrain rapporté au montant total exigible de tous les retards de délai de l'agence).
* **Indicateurs clés** : Total collecté, nombre d'interventions terrain et nombre de commerciaux audités.
* **Tableau « À remettre par commercial »** : Décompte précis des sommes perçues sur le terrain par dossier commercial.
* **Détail des opérations** : Date, référence crédit, nom du client, commercial titulaire, montant et nature du règlement (**Partiel** ou **Total**).
* **Export PDF** : Édition immédiate du bordereau de recouvrement terrain.

---

### E. Onglet 4 : Versements de caisse
Cet onglet audite tous les versements de caisse enregistrés au guichet :
* Décomposition par source financière : Crédit, Tontine, Dépôts initiaux des nouveaux comptes, Surplus éventuels, et Total versé.
* Permet de rapprocher les montants déclarés par les agents avec les liquidités réelles reçues en caisse.
* Un versement qui couvre des rattrapages tontine s’affiche sur le jour d’encaissement avec le total compté et le détail de chaque date. Sur la date de cotisation, la ligne ne reprend que la part tontine de ce jour, avec la mention du jour où l’argent a été reçu.
* Le bouton d’annulation reste disponible pendant 3 jours à compter du jour d’encaissement, tant que le versement n’a pas été inclus dans une remise. Annuler un versement qui couvre des rattrapages retire la part de chaque date en une seule fois.

---

### F. Onglet 5 : Remise au gestionnaire
Cet onglet permet de réaliser le versement des fonds collectés de la période au gestionnaire en déduisant les dépenses justificatives. Pour le détail complet du cycle de remise, consultez le guide [Finances & Remises](finance.md).

---

## 2. Rapports Mensuels consolidés

Pour accéder aux archives mensuelles, ouvrez le menu latéral et cliquez sur **Rapports Mensuels**.

Ce module gère la conservation et le téléchargement des archives comptables officielles d'ELYKIA.

<!-- CAPTURE À INSÉRER : Arborescence des rapports mensuels avec dossiers Années, sous-dossiers Mois et liste des fichiers PDF téléchargeables. -->

### A. Indicateurs d'archivage
* **Années archivées** : Nombre d'exercices annuels couverts dans la base de données.
* **Mois disponibles** : Nombre total de dossiers mensuels d'ores et déjà clôturés et compilés.
* **Fichiers PDF** : Volume total de documents archivés (rapports généraux + rapports individuels par commercial).
* **Dernier rapport** : Indication du mois le plus récent disponible dans les archives.

### B. Arborescence chronologique des archives
L'écran présente une vue hiérarchique dépliable :
1. **Niveau Année** : Cliquez sur le bandeau d'une année pour dévoiler les mois archivés.
2. **Niveau Mois** : Cliquez sur un mois (de Janvier à Décembre) pour accéder aux documents générés.
3. **Fichiers PDF téléchargeables en 1 clic** :
   * **Rapport Général de l'Agence** : Synthèse institutionnelle consolidée des ventes, des recouvrements, de la tontine, des stocks et de la rentabilité.
   * **Rapports Individuels par Commercial** : Un fichier PDF spécifique pour chaque agent retraçant l'intégralité de son activité mensuelle (ventes, encaissements, état de son stock personnel et portefeuille restant).

### C. Génération à la demande
À la fin de chaque mois civil, le système compile automatiquement les documents. Pour anticiper ou régulariser une archive, le bouton **« Générer mois précédent »** permet de déclencher manuellement la création immédiate des fichiers PDF.

---

## 3. Assistant Décisionnel ELYKIA IA

L'application intègre un assistant d'intelligence artificielle conversationnelle permettant d'interroger instantanément l'ensemble des données d'exploitation en langage naturel.

<!-- CAPTURE À INSÉRER : Interface de discussion Elykia IA avec panneau latéral des sessions, suggestions par domaine et réponse enrichie avec tableau de données. -->

### A. Accès et présentation
* **Accès au module** : Menu latéral **Elykia IA** (icône intelligence artificielle). Si vous ne voyez pas ce menu, vous ne disposez pas des habilitations requises pour votre profil.
* **En haut de l'écran** : les onglets (**Discussion**, et selon vos droits **Statistiques** et **Fournisseurs**) et, à droite, le modèle d'IA actif.
* **À l'ouverture** : des exemples de questions sont proposés. Cliquez sur l'un d'eux pour l'envoyer.

### B. Retrouver ses discussions
* **Volet des discussions** : elles sont classées en **Aujourd'hui**, **7 derniers jours** et **Plus anciennes**, et renommées selon le sujet abordé.
* **Rechercher** : saisissez un mot du titre dans **Rechercher…**.
* **Nouvelle discussion** : ouvre un fil vierge.
* **Supprimer** : icône corbeille à côté de la discussion, puis confirmez.
* **Sur téléphone** : ouvrez le volet avec le bouton ☰ en haut à gauche.

### C. Interroger l'IA en langage naturel
Posez vos questions en français, comme à un analyste :
* *« Quel est le montant total des impayés de plus de 15 jours sur l'agence ? »*
* *« Donne-moi le top 5 des articles les plus vendus le mois dernier. »*
* *« Quel commercial a réalisé le plus fort taux de recouvrement cette semaine ? »*
* *« Combien de membres sont inscrits à la session de tontine active ? »*
* *« Quels sont les articles dont le stock en magasin est sous le seuil d'alerte ? »*

**Entrée** envoie la question, **Maj+Entrée** ajoute une ligne. Le bouton d'arrêt interrompt la réponse en cours. Vous pouvez remonter dans la discussion pendant qu'elle s'écrit ; la flèche vers le bas ramène à la fin.

### D. Exploiter les réponses
* **Tableaux** : les montants sont en FCFA et les dates au format jour/mois/année.
* **Copier**, **Exporter CSV** (ouvrable dans un tableur) et **Agrandir** se trouvent au-dessus de chaque tableau. Si la mention « Aperçu de … sur … » apparaît, la copie et l'export ne contiennent que les lignes affichées.
* **Sous la réponse** : **Copier la réponse** ou **Régénérer** (repose la même question).
* **En cas d'échec** : le message est signalé dans la discussion, avec un bouton **Réessayer**.
* **Requête utilisée** : pour les utilisateurs habilités, **Voir la requête SQL** montre la requête exécutée.
* **Onglet Statistiques** : métriques d'utilisation (nombre de questions, temps de réponse, thématiques les plus sollicitées).

### E. Ce que l'assistant peut consulter
L'assistant ne voit que les données auxquelles votre profil a droit :

* **Commercial** : uniquement ses propres clients, ventes, encaissements et membres de tontine.
* **Profils rattachés à une agence** : uniquement les données de leur agence.
* **Données de ressources humaines et de paie** : réservées aux profils habilités.
* **Mots de passe, jetons et clés** : jamais accessibles, quel que soit le profil.

Une question hors de ce périmètre renvoie un résultat vide ou un message invitant à la reformuler.

### F. Fournisseurs du modèle d'IA (administrateurs)
Dans Elykia IA, l'onglet **Fournisseurs** permet de choisir le fournisseur actif, son modèle et sa clé API.

1. Ouvrez l'onglet **Fournisseurs**.
2. Modifiez le fournisseur souhaité, puis enregistrez.
3. Activez-le : le changement s'applique aux questions suivantes.

Si vous modifiez l'adresse (URL) d'un fournisseur dont la clé est déjà enregistrée, **ressaisissez la clé API** (ou effacez-la) : sinon l'enregistrement est refusé.

### G. Assistant momentanément indisponible
Si l'assistant répond qu'un **problème de facturation** l'empêche de répondre :
1. Votre question reste affichée et enregistrée dans la discussion.
2. Copiez-la depuis la discussion.
3. Lorsque le service est rétabli, collez-la de nouveau dans la zone de saisie et envoyez-la.

---

## 4. Référentiels et Configuration de l'agence

Pour les profils administrateurs ou gestionnaires autorisés, le menu latéral **Configuration** regroupe les paramètres fondamentaux qui régissent les calculs et les nomenclatures de l'application :

| Rubrique du menu | Rôle fonctionnel |
|---|---|
| **Localités** | Gestion du répertoire des zones, communes et quartiers. Permet d'harmoniser les adresses des clients et d'organiser les tournées de recouvrement. |
| **Types d'Articles** | Définition des catégories du catalogue de marchandises (Électroménager, Multimédia, Mobilier, etc.). Chaque type peut avoir une photo : **Choisir une photo** (5 Mo maximum), aperçu, puis enregistrement. La photo est réduite automatiquement. |
| **Types de Dépense** | Référentiel des motifs de décaissement d'exploitation (Carburant, Loyer, Maintenance, etc.). |
| **Mobile Money** | Configuration des numéros de transfert d'argent (Mixx by YAS et Moov Money) attribués à chaque commercial pour les règlements clients à distance. |
| **Frais de retrait** | Grilles de frais de retrait Mixx by Yas et Flooz, utilisées lorsque le client paie depuis l’Espace Client. |
| **Paramètres généraux** | Réglage des clés système fondamentales, notamment le mode de calcul de la part société de la tontine et la valorisation du stock magasin. |

### Activer la valorisation du stock magasin par lots

1. Ouvrez **Configuration** → **Paramètres généraux**.
2. Repérez le paramètre de valorisation du stock magasin (`ENABLED_FIFO_STOCK_VALUATION`).
3. Passez sa valeur à **true**, puis enregistrez.

À l'enregistrement, le stock déjà en magasin est repris sur un premier lot pour chaque article concerné. Si des lots existent déjà et couvrent moins que la quantité en magasin, la différence est ajoutée au prix d'achat. Si les lots couvrent plus que la quantité en magasin, l'excédent est soldé pour que les deux quantités coïncident, y compris lorsqu'un article est à zéro. Les quantités affichées ne changent pas. Les prochaines entrées de stock s'ajoutent ensuite derrière ces lots.

La livraison d'une demande de sortie suit la quantité en magasin. Si cette quantité est plus élevée que ce qui a été repris à l'activation, la différence est valorisée au prix d'achat de l'article et sert après le stock déjà repris. La livraison aboutit dès que le magasin couvre la demande.

Si un article en stock n'a pas de prix d'achat renseigné, l'activation est refusée et le paramètre reste désactivé. Complétez le prix d'achat de l'article (ou validez une réception avec prix), puis réessayez.

### Mode de paiement de l’Espace Client

1. Ouvrez **Configuration** → **Paramètres généraux**.
2. Repérez **CUSTOMER_PAYMENT_COLLECTION_MODE**.
3. Cliquez sur **Modifier**.
4. Choisissez **Déclaration manuelle**, **Paiement depuis l’application** ou **Les deux**, puis enregistrez.

### Vérification automatique après un contrôle de carnet tontine

1. Ouvrez **Configuration** → **Paramètres généraux**.
2. Repérez **TONTINE_AUTO_VERIFY_ON_FIELD_CONTROL**.
3. Cliquez sur **Modifier**.
4. Choisissez **OUI** pour que chaque contrôle de carnet terrain marque le membre tontine comme vérifié, y compris hors connexion après actualisation du pack terrain.
5. Laissez **NON** pour n’enregistrer que le contrôle. Le badge **Déjà contrôlé** s’affiche quand même, et le carnet reste à vérifier jusqu’à une action **Vérifier**.

### Validation automatique des commandes tontine

Le paramètre **TONTINE_ORDER_AUTO_VALIDATION** règle le statut d'une commande tontine au moment où elle est enregistrée, depuis le web ou depuis l'application mobile.

1. Ouvrez **Configuration** → **Paramètres généraux**.
2. Repérez **TONTINE_ORDER_AUTO_VALIDATION**.
3. Cliquez sur **Modifier**.
4. Passez la valeur à **true**, puis enregistrez : chaque commande créée passe directement au statut **Validée**. Il n'y a plus d'étape **Valider la Livraison**, ni de **Tout valider** sur la page des livraisons pour ces commandes. Une commande complétée depuis un autre téléphone reste aussi **Validée**.
5. Laissez **false** (valeur de départ) pour garder la validation par le gestionnaire : une commande saisie par un commercial reste **En attente**. Une commande que vous saisissez vous-même est toujours validée directement.

Une commande enregistrée hors ligne prend son statut au moment de la synchronisation du téléphone.

### Paramètres opérationnels de la tontine

Quatre paramètres complémentaires gouvernent les contrôles de collecte, le suivi des membres dormants et la clôture automatique (également modifiables depuis **Tontine → Paramètres** avec la permission `ROLE_TONTINE_SETTINGS`) :

| Paramètre | Valeur par défaut | Rôle |
|-----------|-------------------|------|
| **TONTINE_CATCHUP_MAX_DAYS** | 7 | Ancienneté maximale autorisée (en jours) entre le jour de cotisation et le jour d'encaissement lors d'un rattrapage. |
| **TONTINE_DORMANT_DAYS** | 15 | Nombre de jours sans cotisation au-delà duquel un membre actif est signalé comme **dormant**. |
| **TONTINE_COLLECTION_MAX_FACTOR** | 5 | Plafond d'une collecte unitaire exprimé en multiple de la mise du membre (ex. 5 × mise). |
| **TONTINE_AUTO_CLOSE_ENABLED** | true | Active la clôture automatique nocturne de la collecte à la date de fin effective de chaque session (par agence). |

### Objectifs du recouvrement terrain

Deux paramètres fixent les objectifs affichés sur l’écran **Recouvrement terrain**. Ce sont des pourcentages, valables pour chaque chef de recouvrement.

| Paramètre | Valeur de départ | Ce qu’il règle |
|-----------|------------------|----------------|
| **RECOVERY_MONTHLY_RATE_TARGET** | 10 | Taux du mois visé : montant recouvré dans le mois rapporté au dû des retards délai. |
| **RECOVERY_COVERAGE_TARGET** | 30 | Part des dossiers en cours (crédit et tontine) dont le carnet est contrôlé dans le mois. |

1. Ouvrez **Configuration** → **Paramètres généraux**.
2. Repérez le paramètre, puis cliquez sur **Modifier**.
3. Saisissez un nombre entre 1 et 100 (par exemple `12` ou `12,5`), puis enregistrez.
4. Videz la valeur pour retirer l’objectif : le trait de repère et l’alerte correspondante disparaissent.

Les valeurs de départ ont été posées en attendant un objectif décidé par l’agence. L’alerte compare la valeur à l’objectif ramené aux jours écoulés du mois.

### Prix unitaires sur les documents

Trois paramètres règlent l’affichage du prix unitaire et du montant de chaque ligne. Le montant total du document reste toujours affiché, y compris sur les PDF.

| Paramètre | Ce qu’il couvre |
|-----------|-----------------|
| **RESTRICT_CASH_SALE_UNIT_PRICE_VISIBILITY** | Les ventes comptant (saisie, reçu, fiche de la vente, achats d’un client, PDF d’annulation) ainsi que les commandes et livraisons tontine (choix des articles, fiche du membre, reçu de commande) et les PDF du stock tontine (fiches de demandes de sortie, fiches de retours, rapport des sorties). |
| **RESTRICT_CUSTOMER_SPACE_UNIT_PRICE_VISIBILITY** | L’Espace Client : catalogue, panier, détail d’un achat. |
| **RESTRICT_UNIT_PRICE_VISIBILITY** | Tout le reste : ventes à crédit, commandes clients, sorties et retours du stock commercial, dettes, rapports et autres PDF. |

1. Ouvrez **Configuration** → **Paramètres généraux**.
2. Repérez le paramètre voulu.
3. Cliquez sur **Modifier**.
4. Laissez **true** pour masquer le prix unitaire et le montant de ligne. Sur les écrans de gestion, le gestionnaire et les administrateurs les voient toujours. Dans l’Espace Client, aucun client ne les voit.
5. Passez la valeur à **false**, puis enregistrez, pour que tout le monde les voie dans le périmètre de ce paramètre.

Les écrans relisent ces réglages à l’accueil, dans **Paramètres**, et au plus toutes les 6 heures.

### Grilles de frais de retrait

1. Ouvrez **Configuration** → **Frais de retrait**.
2. Choisissez **Mixx by Yas** ou **Flooz**.
3. Saisissez **De**, **À** et **Frais**, puis appuyez sur **Ajouter**.
4. Les tranches d’un même réseau ne doivent pas se chevaucher.
5. **Modifier** recharge la tranche dans le formulaire. Ajustez les montants, puis appuyez sur **Enregistrer**.
6. **Retirer** enlève une tranche.

Pour une mise comprise dans une tranche, ces frais sont ajoutés avant les frais du paiement en ligne.

> **Prudence d'administration.** La modification d'un paramètre général est une opération sensible qui engage la cohérence des écritures passées et futures. Une fois la valorisation par lots activée, ne la désactivez pas. Toute modification doit respecter les consignes strictes de la direction. Si vous n'avez pas accès à ces écrans, vous ne disposez pas des habilitations nécessaires.

---

## 5. Profil utilisateur & Sécurité de session

Dans le coin supérieur droit de l'écran, le menu utilisateur assure la sécurisation de votre poste de travail :
* **Informations de profil** : Affiche votre nom, prénom, profil opérationnel et l'agence à laquelle vous êtes rattaché.
* **Changer de mot de passe** : Permet de renouveler régulièrement votre code d'accès confidentiel.
* **Déconnexion** : En fin de poste ou avant de quitter votre bureau, cliquez impérativement sur **« Déconnexion »** pour fermer votre session et empêcher tout accès non autorisé à vos données.
* **Session expirée** : Si la session n'est plus reconnue pendant le travail, l'application revient d'elle-même à l'écran de connexion et affiche **Session expirée**. Saisissez à nouveau votre identifiant et votre mot de passe.
* **Ruban d’environnement** : sur un environnement de test, un ruban rouge oblique en haut à gauche affiche **TEST** (ou le nom de l’environnement). Vérifiez toujours ce ruban avant de saisir ou de valider une opération.

---

## 6. Archives des collectes tontine

Ces archives servent à rapprocher une annulation de collectes avec l'argent déjà remis.

1. Dans le menu latéral, cliquez sur **Tontines**, puis sur **Archives collectes**.
2. Ouvrez l'année, puis l'opération marquée **Annulation** suivie du nom du commercial.
3. Trois volets sont disponibles :
   - **Lignes** : chaque collecte retirée, avec le client, la date, la référence et le montant. **Exporter CSV** reprend la même liste.
   - **Membres** : pour chaque client concerné, le montant **Retiré**, le montant **Conservé** (collectes des autres commerciaux) et les totaux avant et après.
   - **Jours à rapprocher** : pour chaque jour, la tontine et le montant **À verser** avant et après, plus le montant **Déjà versé**.
4. **Télécharger** ouvre le PDF du quartier correspondant.

Pour le rapprochement, comparez **Déjà versé** et **À verser après** sur le jour concerné. Le montant déjà remis en caisse ne change pas. L'écart entre les deux est le montant à expliquer avec la caisse. Le rapport journalier du commercial, sur la même date, affiche les montants après annulation.

<!-- CAPTURE À INSÉRER : détail d'une annulation avec les volets Lignes, Membres et Jours à rapprocher -->

---

## 7. Synthèses Pilotage 2027 & Rentabilité des agents

Dans le module **Pilotage & Rapports**, la fonctionnalité **Synthèses 2027 & Rentabilité** (`/bi/insights`) rassemble quatre vues consolidées, cloisonnées automatiquement sur votre agence :

1. **Clients 2027** : compteurs des clients **Actifs** (ventilation des renouvellements du cycle), **Dormants**, **Archivés** et **En attente**, avec le taux de renouvellement global et par commercial (clients renouvelés rapportés aux anciens clients, renouvelés et dormants ; les nouveaux clients de l'année ne comptent pas).
2. **Packs Tontine** : nombre de packs publiés, répartition des membres pack vs formule libre, avancement (atteints, en bonne voie, en retard), chiffre d'affaires et remises accordées, sans double comptage. La marge estimée n'est affichée que pour les profils habilités.
3. **Masse salariale & Contrats** *(accès réservé aux profils paie et personnel)* : livre de paie consolidé du mois choisi (brut, retenues, net à payer, déjà réglé, reste à régler), encours des avances et prêts actifs, et échéancier des contrats (fins de contrat et fins de période d'essai sur l'horizon choisi).
4. **Rentabilité des agents** *(accès réservé aux profils paie)* : classement des commerciaux sur la période sélectionnée rapprochant ventes, recouvrements et marge générée du coût variable de rémunération (contribution nette et ratio marge / coût). Si aucun gain n'a été calculé sur la période, le coût variable affiche **gains non calculés** : ce n'est pas une marge réelle à zéro.



\newpage



---

