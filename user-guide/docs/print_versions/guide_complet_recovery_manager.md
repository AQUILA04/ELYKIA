# Guide Utilisateur - Profil Recovery_manager

_Ce document est une compilation de la documentation pour impression._

\newpage

# Guide Chef de recouvrement

Ce guide s’adresse au **Chef de recouvrement** chargé de suivre les crédits en retard, de contrôler les carnets sur le terrain, de clôturer les dossiers autorisés et d’assurer la synchronisation des opérations mobiles. Le profil dispose d’un parcours spécifique sur l’application web et d’un espace terrain dédié sur l’application mobile.

> **Périmètre du rôle.** Le Chef de recouvrement ne remplace ni le gestionnaire, ni le commercial, ni le magasinier. Il intervient sur les portefeuilles et opérations auxquels son plan de terrain et ses permissions lui donnent accès.

<!-- CAPTURE À INSÉRER : Vue d’ensemble du Chef de recouvrement, avec le menu Ventes > Retards sur le web et le shell mobile Retards / Terrain / Clients / Plus. -->

## Responsabilités principales

| Responsabilité | Objectif | Outil privilégié |
|---|---|---|
| Prioriser les retards | Identifier les crédits à traiter par gravité, délai, échéance, localité et commercial. | Application web ou onglet mobile **Retards**. |
| Contrôler les carnets | Comparer les montants relevés auprès du client aux montants système. | Action **Terrain** sur le web ou onglet **Terrain** mobile. |
| Clôturer un dossier | Enregistrer une clôture totale ou partielle selon le montant réellement encaissé et le reliquat applicable. | Action **Clôturer** sur les retards. |
| Mettre à jour le contact client | Corriger le téléphone et la géolocalisation du client rencontré. | Onglet mobile **Clients**. |
| Piloter le recouvrement | Suivre le taux du mois et l’objectif, les points d’attention, les retards prioritaires, les montants collectés et à remettre par commercial. | Écran web **Rapport Journalier > Recouvrement terrain**. |
| Synchroniser le terrain | Envoyer les opérations différées, résoudre les erreurs et mettre à jour le pack hors ligne. | Onglet mobile **Plus**. |

## Deux environnements complémentaires

Le **web** est adapté au pilotage, à la recherche dans les retards, à la consultation des fiches et au rapport de recouvrement. Le **mobile** est conçu pour la préparation du plan du jour, les visites terrain et le travail avec un pack local lorsque le réseau est limité.

Consultez le [parcours web](web.md) pour les retards, contrôles et rapports, puis le [parcours mobile](mobile.md) pour le plan du jour, les quatre onglets terrain et la synchronisation.

## Règles à respecter

Les contrôles de carnet doivent refléter le montant réellement observé, avec une note lorsqu’un écart doit être expliqué. Une clôture ne doit être confirmée qu’après vérification du montant encaissé, du montant restant net et des informations affichées par le formulaire. Lorsqu’une opération est en attente de synchronisation, ne la saisissez pas une seconde fois : utilisez l’onglet **Plus** pour la synchroniser et traiter les éventuelles erreurs.


\newpage



---

# Chef de recouvrement — application web

L’application web permet au Chef de recouvrement de préparer et contrôler les dossiers avant, pendant ou après une tournée. Les actions particulières de ce profil apparaissent principalement dans **Ventes > Retards**, la fiche crédit, la fiche membre tontine et l’écran **Recouvrement terrain** du Rapport Journalier.

## Traiter les crédits en retard

Ouvrez **Ventes > Retards**. La liste peut être filtrée par commercial, période, localité et type de retard. Chaque ligne présente une référence, le client, son téléphone, sa localité, le commercial concerné, le montant restant, la date prévue et la gravité du retard.

<!-- CAPTURE À INSÉRER : Liste web des crédits en retard avec badges Délai / Échéance, action Terrain et bouton de clôture. -->

| Élément affiché | Utilisation opérationnelle |
|---|---|
| Gravité et jours de retard | Aider à prioriser les visites, sans modifier le montant dû. |
| Type de retard | Distinguer un **délai dépassé** d’une **échéance**. |
| Client et localité | Préparer la visite, puis ouvrir la fiche client si nécessaire. |
| Montant restant et payé | Vérifier la situation système avant d’encaisser ou de clôturer. |
| Bouton **Voir** | Ouvrir le détail du crédit et son historique. |

Le profil Chef de recouvrement voit des cases de sélection sur les listes adaptées. Sur écran mobile web, les mêmes dossiers sont présentés sous forme de cartes avec les actions **Voir**, **Terrain** et **Clôturer**.

## Enregistrer un contrôle terrain crédit

Sur une ligne de retard, choisissez **Terrain**. Le formulaire rappelle la référence, le client, le montant payé dans le système et le restant dû. Saisissez le **total noté dans le carnet client**, puis ajoutez une note si l’observation doit être expliquée.

| Situation observée | Traitement attendu |
|---|---|
| Montant carnet identique au système | Enregistrer le contrôle ; le statut sera conforme. |
| Montant carnet différent | Saisir le montant réellement constaté et décrire l’écart dans la note. |
| Carnet indisponible ou illisible | Ne pas inventer de montant ; suivre la procédure interne et documenter la situation si un contrôle est requis. |

Après enregistrement, la fiche crédit peut afficher la section **Contrôle terrain** avec les montants système et carnet, l’écart, le statut et l’auteur du contrôle.

Le commercial traite ensuite la disparité dans **Écarts de carnet**. S’il accepte une tontine, le dossier est recalé sur le carnet : les mois manquants sont enregistrés avec leur manquant de caisse, et les mois en trop sont annulés. S’il accepte une vente où le système dépasse le carnet, les derniers recouvrements sont annulés (et un montant réenregistré si besoin) pour coller au carnet. S’il rejette le constat, un motif est enregistré et aucun mouvement n’est passé.

## Vérifier un carnet de vente à crédit

La vérification du carnet est une action distincte du contrôle terrain. Elle atteste que le carnet physique a été inspecté, sans modifier les montants ni le résultat du contrôle.

1. Ouvrez **Ventes > Liste** ou la fiche d’une vente à crédit en cours.
2. Le badge **Carnet vérifié** ou **Carnet non vérifié** indique l’état actuel.
3. Choisissez **Vérifier** pour certifier le carnet, ou **Annuler la vérification** pour retirer la certification.
4. Sur la liste, sélectionnez plusieurs ventes puis **Vérifier la sélection** pour traiter plusieurs carnets d’un coup.
5. Utilisez le filtre **Carnet** de la recherche avancée pour n’afficher que les carnets déjà vérifiés ou ceux encore à traiter.

## Clôturer un ou plusieurs retards

Utilisez le bouton de clôture de la ligne concernée. Selon l’écran et les droits, la procédure peut regrouper plusieurs crédits sélectionnés. La fenêtre de clôture affiche, pour chaque dossier, le client, le commercial, le restant, le mode partiel éventuel et le montant prévu.

> **Vérification obligatoire.** Comparez le montant encaissé au restant net affiché par le système. Un reliquat peut réduire le cash nécessaire pour solder un crédit ; il ne doit pas être traité comme un encaissement supplémentaire.

Avant de choisir **Confirmer l’opération**, contrôlez le résumé financier. Une clôture totale ou partielle est journalisée et devient disponible dans le rapport de recouvrement. Ne confirmez jamais une clôture à partir d’une promesse de paiement non encaissée.

## Contrôler la tontine depuis le web

La fiche membre tontine donne accès au bouton **Contrôle terrain** pour le Chef de recouvrement, y compris après la clôture de la session. Lorsque plusieurs commerciaux ont collecté pour le même membre, le formulaire présente **un bloc par commercial**. Dans chaque bloc, sélectionnez les mois concernés et saisissez le montant marqué dans le carnet de ce commercial. Sur un mois coché, **Pas dans le carnet** enregistre 0 F sans saisie : **Enregistrer** devient disponible, et l'acceptation retire les cotisations de ce mois. L’écart s’affiche pour chaque commercial, puis au total. Un commercial laissé sans mois sélectionné reste **non contrôlé** pour cette visite.

Pour un mois encore à zéro dans le système, choisissez **Collecté par** parmi tous les commerciaux, puis indiquez la **Mise du mois** lue sur le carnet. Si cette mise est la même que celle déjà en vigueur, rien de plus n’est enregistré. Si elle diffère, elle sera retenue pour ce mois au moment de l’acceptation. Un mois qui a déjà des cotisations reste rattaché au commercial qui les a encaissées. Un même mois vide ne peut être attribué qu’à un seul commercial.

La fiche conserve ensuite le total système, le total carnet, l’écart, le statut **Conforme** ou **Disparité**, le détail par commercial, la date et l’auteur. Le commercial choisi retrouve ses mois en disparité dans **Écarts de carnet** pour les accepter ou les rejeter. Le bouton **Vérifier** reste disponible après la clôture de la session.

La liste des membres et la fiche affichent le badge **Déjà contrôlé** lorsqu’un contrôle de carnet terrain a déjà été enregistré.

La vérification administrative du carnet est une action distincte du contrôle terrain. Le badge **Carnet vérifié** peut être appliqué ou retiré seulement si vous disposez des habilitations nécessaires ; il atteste la vérification physique du carnet sans modifier les montants des collectes ni l’état du contrôle terrain. Si l’agence a activé la vérification automatique, l’enregistrement du contrôle marque aussi le carnet comme vérifié. Si ce réglage est désactivé, seul le contrôle est enregistré.

## Piloter le recouvrement terrain

Ouvrez **Rapport Journalier** : un Chef de recouvrement arrive directement sur l’écran **Recouvrement terrain** ; un gestionnaire y accède par le bouton **Recouvrement terrain** du cockpit, sur la même période.

* **Période** : **Aujourd’hui**, **Semaine**, **Mois**, ou **Dates** puis **Appliquer**. **Commercial** : vide pour toute l’équipe, ou un commercial. Les filtres restent dans l’adresse de la page.
* Le Chef de recouvrement ne voit que ses propres chiffres. Le gestionnaire arrive sur **Tous les chefs** et peut choisir un **Chef de recouvrement** dans la liste (voir plus bas).
* À la première ouverture, une **visite guidée** présente l’écran ; le bouton **Visite guidée** la relance.
* **Ancienne présentation** ouvre l’onglet **Recouvrement** de la présentation en onglets, sur la même période.

<!-- CAPTURE À INSÉRER : Recouvrement terrain — points d'attention, bande des cinq chiffres, tendance et retards prioritaires. -->

### Les points d’attention

En haut de l’écran, chaque point d’attention est un bouton. Les plus urgents (en orange) passent avant les autres (en ocre).

| Point d’attention | Ce qu’il signale | Que faire |
|---|---|---|
| **Écarts de carnet en attente** | Vos contrôles en écart que le commercial n’a pas encore acceptés ou rejetés, avec le montant et les commerciaux concernés. | Relancer le commercial. Le gestionnaire ouvre **Écarts de carnet** d’un clic. |
| **Gros retards jamais contrôlés** | Parmi les retards prioritaires, ceux dont le carnet n’a jamais été contrôlé. | Les mettre dans la prochaine tournée. Le clic descend au tableau des retards. |
| **Sans contrôle depuis plus de 30 jours** | Retards prioritaires dont le dernier contrôle est ancien. | Refaire un contrôle terrain. |
| **Taux du mois sous le repère** | Le taux du mois est sous l’objectif ramené aux jours déjà écoulés du mois. | Concentrer les visites sur les plus gros dus. |
| **Couverture des carnets sous le repère** | La part des dossiers en cours contrôlés ce mois est sous l’objectif ramené aux jours écoulés. | Augmenter les contrôles de carnet. |

Le repère suit le mois : avec un objectif de 30 % au 15 d’un mois de 30 jours, le repère est de 15 %. Sans objectif réglé, ces deux alertes n’apparaissent pas.

### Les cinq chiffres

| Chiffre | Lecture |
|---|---|
| **Taux du mois** | Montant recouvré dans le mois de fin de période, rapporté au dû de **tous les retards délai** de l’application (net du reliquat client). Le trait sur la barre marque l’objectif du mois ; la ligne **Objectif** donne aussi le repère à ce jour. |
| **Recouvré · période** | Montant recouvré et nombre d’opérations sur la période choisie. |
| **Mois vs mois précédent** | Recouvré du 1er au jour affiché, comparé aux mêmes jours du mois précédent. Le taux du mois précédent n’est pas affiché : le dû des retards change chaque jour. |
| **À remettre** | Argent recouvré pour le compte des commerciaux, avec le nombre de commerciaux concernés. |
| **Retards délai** | Nombre de crédits dont la date de fin est dépassée et montant encore dû. |

### Tendance et retards prioritaires

* **Recouvré par jour · 30 derniers jours** : une barre par jour jusqu’à la fin de la période. Survolez une barre, ou placez-y le focus au clavier, pour lire le montant et le nombre d’opérations. Un trait vertical marque le début du mois.
* **Retards prioritaires** : les 10 plus gros montants dus en retard de délai (à montant égal, le plus ancien retard d’abord), avec le quartier, le commercial, le nombre de jours de retard et le **Dernier contrôle** (date, **Conforme** ou **Écart**, ou **Jamais**). **Voir** ouvre le crédit. Ce portefeuille est commun à tous les chefs ; le filtre **Commercial** le réduit.

### Le détail de vos chiffres

| Partie du rapport | Contenu |
|---|---|
| Couverture des carnets du mois | Dossiers crédit et membres tontine en cours contrôlés depuis le 1er du mois, avec le trait de l’objectif, puis la part d’ensemble. |
| Activité terrain | Contrôles carnet crédit et tontine faits sur la période, chacun rapporté au total encore en cours, avec les conformes et les écarts. Clôtures crédit (totales et partielles) et carnets vérifiés sur la période. |
| À remettre par commercial | Une carte par commercial : montant à remettre et nombre d’opérations. Si votre compte a accès au rapport financier, la carte ouvre la fiche du commercial. |
| Détail des opérations | Date, référence crédit, client, commercial (et chef de recouvrement pour le gestionnaire), montant et type **Partiel** ou **Total**. Boutons **Précédent** / **Suivant** au-delà de 20 opérations. |
| Exporter en PDF | Génère le rapport correspondant à la période et aux filtres appliqués. |

### Vue du gestionnaire : tous les chefs

Sans chef choisi, la liste **Chef de recouvrement** affiche **Tous les chefs**. Les points d’attention et les chiffres portent alors sur toute l’équipe, et le tableau **Chefs de recouvrement côte à côte** donne une ligne par chef :

| Colonne | Lecture |
|---|---|
| **Recouvré**, **Opérations** | Sur la période choisie. |
| **Taux du mois**, **vs mois préc.** | Taux du mois du chef et évolution du recouvré par rapport aux mêmes jours du mois précédent. Un taux sous le repère du jour s’affiche en orange. |
| **Couverture crédit**, **Couverture tontine** | Dossiers en cours contrôlés par le chef depuis le 1er du mois. |
| **Écarts**, **Carnets vérifiés** | Contrôles en écart et vérifications de carnet du chef sur la période. |
| **Tournée du jour** | **Ouverte** ou **Clôturée** avec les quartiers prévus, **En préparation**, ou **Aucune**. |

La ligne **Équipe** totalise les chefs ; sa couverture compte une seule fois un dossier contrôlé par deux chefs. Un point d’attention signale aussi un chef **sans opération depuis 5 jours** ou plus. Le nom d’un chef ouvre sa vue ; choisissez **Tous les chefs** dans la liste pour revenir. L’activité terrain, le détail des opérations et l’export PDF ne s’affichent que pour un chef choisi.

Utilisez l’export uniquement après contrôle de la période et des filtres. Un montant de recouvrement terrain fait désormais l'objet d'un **bordereau de remise RM** dédié vers la caisse agence.

## Recouvrement terrain

Dans le module **Ventes & Recouvrement**, ouvrez **Recouvrement terrain**. Les écrans suivants sont disponibles :

| Écran | Utilisation |
|---|---|
| **Cockpit Recouvrement** | Balance âgée des retards (1 à 7 jours, 8 à 30, 31 à 60, 61 à 90, plus de 90), dossiers en **pré-recouvrement** (relance avant échéance, sans encaissement), et matrice de risque par commercial et par localité. |
| **Tournées & Plans du jour** | Préparer ou clôturer la tournée du jour depuis le bureau, synchronisée avec l'application mobile, et consulter l'historique (visites, clôtures, encaissé). |
| **Promesses & Relances** | Consigner une visite, un appel ou un message WhatsApp/SMS, créer une promesse de paiement et suivre les promesses en cours, tenues ou non tenues. |
| **Dossiers & Contentieux** | Classer un dossier (à surveiller, injoignable, contesté, contentieux, proposition de passage en perte), l'escalader au gestionnaire et lire la décision. |
| **Caisse & Remises RM** | Consulter le cash en main ventilé par commercial, soumettre un bordereau de remise à la caisse agence, télécharger les reçus clients et le bordereau PDF, et suivre les demandes d'annulation. En bas du reçu figure la mention **vérif. reçu Elykia**. |
| **Écarts de carnet** | Consulter les écarts issus de vos propres contrôles (en attente, acceptés, rejetés avec le motif du commercial) et escalader un écart rejeté au gestionnaire. |

Pour remettre les espèces :

1. Ouvrez **Caisse & Remises RM**.
2. Vérifiez le cash en main et la ventilation par commercial.
3. Saisissez le montant déclaré, puis cliquez sur **Soumettre le bordereau**.
4. La caisse agence saisit le montant réellement reçu, puis valide ou rejette le bordereau. Si ce montant diffère du montant attendu, une note est obligatoire. Après validation, le commercial voit la remise sur son compte.



\newpage



---

# Chef de recouvrement — application mobile

L’application mobile fournit un espace terrain dédié au Chef de recouvrement. Après la connexion, le profil accède au **Plan du jour**, puis au shell composé de quatre onglets : **Retards**, **Terrain**, **Clients** et **Plus**. L’identité de l’utilisateur et l’état **En ligne / Hors ligne** sont affichés dans le parcours afin d’indiquer si les opérations seront envoyées immédiatement ou placées en attente de synchronisation.

Sur un téléphone relié à l’environnement de test, un **bandeau rouge** en haut de l’écran affiche **TEST** (également visible sur l’écran de connexion). Vérifiez-le avant toute opération pour rester sur le bon environnement.

Si la session n’est plus reconnue pendant le travail en ligne, l’application revient d’elle-même à l’écran de connexion et affiche **Session expirée**. Saisissez à nouveau l’identifiant et le mot de passe pour reprendre le plan du jour.

## Préparer le plan du jour

Le plan du jour détermine le périmètre du pack hors ligne. Il se déroule en trois étapes.

<!-- CAPTURE À INSÉRER : Mobile Chef de recouvrement — les trois étapes du Plan du jour et le bouton Télécharger le pack. -->

| Étape | Action | Résultat |
|---|---|---|
| 1. Commerciaux | Sélectionner de **1 à 5 commerciaux**. La liste indique les retards, le montant restant et les commerciaux qui suivent une tontine, même s'ils n'ont pas de retard. Une recherche permet de retrouver un nom. | Le portefeuille à traiter est borné. |
| 2. Localités | Conserver toutes les localités ou effectuer une sélection multiple avec recherche. | Le pack peut être limité aux zones de tournée. |
| 3. Téléchargement | Vérifier l’estimation : commerciaux, retards, montant dû et localités, puis choisir **Télécharger le pack**. | Le téléphone reçoit les données utiles au travail terrain. |

Le pack est nécessaire pour travailler hors ligne. Si l’onglet **Retards** indique qu’aucun pack n’est disponible, revenez au plan du jour au lieu de tenter d’effectuer des opérations sans périmètre.

## Onglet Retards : prioriser, contrôler et clôturer

L’onglet **Retards** affiche les KPI **Retards**, **Dû** et **Clôturé** (périmètre du **plan du jour**), puis un bandeau distinct **Taux du mois** : le taux de recouvrement du chef sur **tous les retards délai** de l’application (pas seulement le pack). Ce bandeau nécessite le réseau ; hors ligne, la dernière valeur mise en cache peut s’afficher, sinon un message indique que le taux est disponible en ligne uniquement. Un sélecteur de mois simple permet de consulter le mois courant ou un mois passé.

En haut à droite, l’icône carte ouvre à nouveau l’écran du plan du jour pour changer les commerciaux ou les localités.

Les dossiers sont regroupés par localité. Des filtres par commercial sélectionné dans le plan permettent de concentrer la tournée.

Chaque carte affiche le client, la référence, le commercial, le téléphone lorsque disponible, le montant restant et les jours de retard. La pastille **Sync** indique que les opérations de ce dossier sont déjà transmises. La pastille **Local** indique qu’une opération de ce dossier est encore sur le téléphone. Si l’envoi a échoué, une icône d’avertissement apparaît à côté de la pastille : touchez-la pour ouvrir le détail de l’erreur. 

Le badge **Vérifié** indique qu’un carnet a déjà été certifié. Les boutons **Vérifier**, **Contrôle** et **Clôturer** ouvrent les actions correspondantes. **Vérifier** certifie le carnet physique ; **Contrôle** compare les montants système et carnet.

### Contrôle crédit

Le formulaire rappelle la **mise journalière**, le **montant total** du crédit et le montant déjà payé.

1. Saisissez l’**avance lue sur le carnet**. L’avance déjà enregistrée s’affiche à côté, avec la mention **Identique** ou **Différente**.
2. Les pastilles vont de **1** à **31**. Touchez le dernier jour coché sur le carnet : les jours du 1 jusqu’à ce numéro passent au vert. La **somme des mises** se calcule en même temps.
3. Le **total carnet** additionne cette somme et l’avance saisie.
4. Ajoutez une note si besoin, puis **Capturer le contrôle**. Le résultat affiche **CONFORME** lorsque le total carnet correspond au montant payé, sinon **ECART**.

Lorsque la mise journalière n’est pas affichée, saisissez directement le montant lu sur le carnet.

Si ce crédit a déjà un écart qui n’a pas encore été accepté, la carte indique **Déjà contrôlé** et le montant de l’écart. Le formulaire reprend le montant saisi et le bouton devient **Modifier le contrôle**. Lorsque l’écart a été accepté ou refusé, ou si le dernier contrôle est **CONFORME**, un nouveau contrôle peut être saisi.

### Clôture totale ou partielle

Le formulaire de clôture rappelle le client, la référence, le commercial, le restant dû brut et le reliquat appliqué, le cas échéant. Choisissez **Total** ou **Partiel**, puis saisissez le montant encaissé. En mode partiel, des raccourcis facilitent la saisie rapide :
* **10 000** : applique directement un palier rond de 10 000 FCFA (si le restant dû le permet).
* **½** : pré-remplit la moitié exacte du montant net dû.
* **Net** : bascule immédiatement sur le solde net restant après déduction du reliquat client.

Le montant final saisi doit toujours correspondre à l’encaissement physique réel.

> **Ne doublez pas une clôture hors ligne.** Après confirmation, consultez l’onglet **Plus** pour vérifier si l’opération a été synchronisée ou placée dans la file d’attente.

## Onglet Terrain : carnets crédit et tontine

L’onglet **Terrain** regroupe les portefeuilles par commercial et par localité. Il distingue les crédits en cours des membres tontine.

En ligne, l’onglet affiche tous les membres tontine et tous les crédits en cours, y compris ceux qui ne sont pas en retard, sans se limiter au plan du jour. La liste se complète au fil du défilement. Deux boutons, **Tontine** et **Crédits**, permettent de passer d’une liste à l’autre. Hors ligne, les crédits en cours sont ceux des commerciaux et des localités du plan du jour.

La recherche en haut de la liste filtre par nom, téléphone, localité ou commercial. En ligne, elle interroge l’ensemble des données. Hors ligne, elle filtre le pack.

Sous la recherche, deux totaux indiquent le nombre de clients tontine et le nombre de clients dont un crédit est en cours. Ce sont les totaux complets, pas seulement les lignes déjà affichées. Pendant une recherche, le premier nombre correspond aux résultats et le second au total général.

Sous ces totaux, trois pastilles filtrent la liste en un geste : **Tous**, **À faire** et **Déjà fait**. Le même filtre s’applique aux crédits et aux membres tontine, en ligne comme hors ligne. Le chiffre avant la barre est le nombre de dossiers de la pastille. Le chiffre après la barre est le total des dossiers.

| Pastille | Ce qu’elle affiche |
|---|---|
| **Tous** | L’ensemble des dossiers. |
| **À faire** | Seulement les dossiers qui n’ont encore jamais eu de contrôle terrain. |
| **Déjà fait** | Les dossiers qui ont déjà un contrôle terrain. Un contrôle fait un autre jour reste compté. |

Lorsque le pack est téléchargé ou actualisé, chaque crédit et chaque membre tontine du plan reprend son dernier contrôle déjà enregistré. Les cartes **Tontine** et **Crédits** suivent donc tout le travail déjà fait sur ces dossiers, et pas seulement les contrôles du jour.

Un nouveau contrôle peut être saisi lorsque le dernier contrôle est **CONFORME**, ou lorsque l’écart a été accepté ou refusé. Un écart encore ouvert se modifie.

Chaque ligne de crédit et chaque ligne de tontine affiche aussi la pastille **Sync** ou **Local**. **Sync** signifie que les opérations de ce dossier sont déjà transmises. **Local** signifie qu’un contrôle, une vérification de carnet, une clôture, un contact ou un transfert lié à ce dossier est encore sur le téléphone. L’icône d’avertissement, lorsqu’elle est présente, ouvre le détail de l’envoi qui a échoué.

| Zone | Action |
|---|---|
| Crédits | Vérifier ou annuler la vérification d’un carnet, lancer un **Contrôle**, puis utiliser **Naviguer** lorsqu’une position est disponible. Le badge **Retard** signale un crédit en retard. |
| Tontine | Vérifier ou annuler la vérification d’un carnet, lancer un contrôle, ou passer en mode sélection pour une vérification en masse. |

La clôture d’un crédit en retard se fait sur l’onglet **Retards**.

Le contrôle d’un crédit affiche la mise journalière et le montant total, puis l’avance lue sur le carnet à côté de l’avance déjà enregistrée. Touchez le dernier jour coché : les pastilles du 1 jusqu’à ce jour passent au vert, la somme des mises s’affiche, et le total carnet ajoute l’avance. Les pastilles s’arrêtent à 31.

### Contrôle d’un carnet tontine

Le contrôle tontine reste disponible après la clôture de la session. Il ouvre un formulaire par commercial lorsque plusieurs agents ont collecté pour le membre. Dans chaque bloc (le commercial actuel est signalé), cochez les mois à contrôler. Chaque mois n’apparaît que dans le bloc du commercial qui l’a encaissé, ou, s’il est encore à zéro, dans les blocs où vous pouvez encore l’attribuer. Pour chaque mois coché, la mise du mois est affichée avec des pastilles de 1 à 31. Ce montant est celui en vigueur pour ce mois : un mois ancien conserve l’ancienne mise lorsqu’elle a changé. Pour un mois encore à zéro, **Collecté par** permet de choisir le commercial qui a rempli le carnet, et **Mise du mois** permet de saisir la mise lue sur le carnet. Chaque mois vide que vous cochez propose ces choix de son côté. Si vous laissez la mise identique, rien de plus n’est enregistré. Si vous la changez, le total des jours cochés se recalcule, et cette mise sera retenue pour ce mois à l’acceptation. Un mois déjà cotisé garde le commercial qui l’a encaissé, sans nouveau choix de commercial, mais **Mise du mois** reste modifiable : si le carnet indique une autre mise que celle du système (affichée en repère), saisissez-la et le message « Mise corrigée » le confirme. Les montants déjà collectés ne changent pas, seuls les jours et la part société du mois sont recalculés. Sans écart de montant, la correction est appliquée dès l’enregistrement du contrôle ; avec un écart, elle l’est à l’acceptation de l’écart. Si le carnet physique montre aussi des jours pour un autre commercial sur ce même mois, touchez **+** sur la ligne déjà cotisée : une **ligne carnet additionnelle** s’ajoute juste en dessous. Choisissez un commercial différent, puis indiquez les jours (ou le montant) lus sur le carnet. La mise reste celle du mois d’origine. Vous pouvez ajouter jusqu’à deux lignes carnet de cette façon, et retirer une ligne additionnelle avec la corbeille avant d’enregistrer. Hors ligne, après la mise à jour de l’application, utilisez **Actualiser le pack** pour retrouver ces montants et la liste des commerciaux. Touchez le dernier jour coché : le montant du mois se calcule automatiquement. **Étendre le mois** apparaît lorsque le jour 31 est coché, puis à chaque fois que le dernier jour affiché est coché. Chaque appui ajoute 31 jours. **Réduire le mois** retire le dernier bloc ajouté. Si vous cochez un jour inférieur à 31, la liste revient d’elle-même à 31 jours. La comparaison **Système / Carnet / Écart** s’affiche pour le commercial et pour l’ensemble de la sélection. Une note peut être ajoutée. 

Sur un mois coché, **Pas dans le carnet** enregistre 0 F sans choisir de jours : le bouton d'enregistrement s'active. Un mois déjà cotisé que vous ne cochez pas est enregistré à 0 F. Lorsque l’écart de ce commercial est accepté, les cotisations de ce mois sont retirées pour suivre le carnet. Un mois encore à zéro que vous ne cochez pas n’est pas enregistré. Le badge **Vérifié** indique la vérification de carnet. Le badge **Déjà contrôlé** indique qu’un contrôle terrain a déjà été enregistré, même un autre jour. Le badge **CONFORME** ou **ECART** correspond au résultat de ce contrôle. Ces informations sont complémentaires.

Lorsque l’agence a activé la vérification automatique, le badge **Vérifié** s’affiche dès l’enregistrement du contrôle, en ligne comme hors ligne. Le téléphone reprend ce réglage dans le pack du jour. S’il est désactivé, seul le contrôle est enregistré et le badge **Vérifié** ne change pas. Après un changement de ce réglage, utilisez **Actualiser le pack** pour que le téléphone hors ligne suive le nouveau choix. À la synchronisation, le carnet reprend l’état confirmé par l’agence.

### Valider ou corriger la part société d’un membre tontine

En haut du formulaire de contrôle tontine, le bloc **Part société** affiche le total cotisé (hors livraison), la part société du système, la part en place, le total disponible et l’état de la part (**Calcul automatique, non validée**, **Confirmée par le commercial**, **Réajustée par le commercial**, **Validée** ou **Corrigée par le chef de recouvrement**). Saisissez la part société de toute l’année : le **total disponible réel après saisie** s’affiche aussitôt. Ajoutez une note d’observation si besoin, puis touchez **Valider / corriger la part société**. Le bloc est absent quand le réajustement est désactivé pour la session (actualisez le pack pour voir les montants si certains manquent) :

- montant **égal** à la part en place : la part est validée, sans autre mise à jour ;
- montant **différent** : la part du membre est corrigée et son solde disponible recalculé immédiatement, sans validation supplémentaire.

Votre saisie prime sur celle du commercial : après vous, il ne peut plus modifier cette part. Le bloc n’apparaît pas pour un membre déjà livré. Hors ligne, la saisie est gardée dans la file **Parts société** et envoyée à la reconnexion ; actualisez le pack pour voir la part en place si elle affiche **Retéléchargez le pack**.

Lorsqu’un écart est affiché, son montant apparaît à côté du badge, avec la mention **Déjà contrôlé**. Si cet écart n’a pas encore été accepté, le formulaire reprend les montants déjà saisis et le bouton **Modifier le contrôle** met à jour ce contrôle. Si le dernier contrôle est **CONFORME**, ou si l’écart a été accepté ou refusé, un nouveau contrôle peut être enregistré avec **Capturer le contrôle**. Ce choix entre modification et nouveau contrôle est le même pour un crédit et pour un membre tontine.

<!-- CAPTURE À INSÉRER : Mobile Chef de recouvrement — onglet Terrain, liste Crédits avec badge Retard et bouton Contrôle. -->

## Onglet Clients : contact, GPS et changement de commercial

L’onglet **Clients** recherche les clients contenus dans le pack par nom, téléphone ou localité. Chaque carte montre le téléphone, le quartier, les commerciaux crédit et tontine, ainsi que l’état GPS. La pastille **Sync** ou **Local** suit le même principe que sur Terrain : **Local** apparaît lorsqu’un contact, un transfert, ou une opération liée à un crédit ou à une tontine de ce client est encore sur le téléphone.

Lorsqu’une opération de ce client n’a pas pu être envoyée, une icône d’avertissement apparaît à côté de la pastille. Touchez cette icône pour ouvrir le détail de l’erreur. Le reste de la carte ouvre toujours la fiche du client.

Touchez une carte pour modifier uniquement les données autorisées : le **téléphone** et la **géolocalisation**. Le quartier est visible comme information de périmètre et reste en lecture seule. Utilisez **Mettre à jour ma position** lorsque vous êtes sur le lieu du client ; utilisez **Ouvrir Maps** pour consulter une position déjà enregistrée.

La sélection multiple donne accès à **Changer de commercial**. La feuille permet de choisir séparément le commercial crédit et le commercial tontine. La case de transfert automatique des ventes en cours n’est activable qu’après sélection d’un commercial crédit.

## Onglet Plus : synchroniser et maintenir le pack

L’onglet **Plus** est le point de contrôle de la journée. Il présente le plan actif, les informations du pack et la file d’attente classée par type d’opération : transferts de commercial, modifications de contact, contrôles crédit, contrôles tontine, vérifications de carnet crédit et tontine, et clôtures.

| Action | Quand l’utiliser |
|---|---|
| **Synchroniser** | Après une période hors ligne ou avant la fin de tournée, pour transmettre les opérations en attente. |
| **Erreurs de synchronisation** | Pour consulter les opérations qui n’ont pas pu être envoyées, puis ouvrir le détail d’une ligne. |
| **Télécharger le rapport du jour** | Pour enregistrer à nouveau le PDF des opérations du jour, ou l’ouvrir lorsque vous en avez besoin. |
| **Actualiser le pack** | Lorsque le périmètre ou les informations téléchargées doivent être renouvelés. |
| **Changer le plan du jour** | Lorsque les commerciaux ou les localités à traiter changent. L'écran du plan s'ouvre à nouveau pour préparer un nouveau pack. |
| **Sauvegarder les données** | Pour enregistrer tout de suite une copie du plan, du pack et des opérations encore sur le téléphone. |
| **Ma rémunération** | Pour consulter vos gains, vos bulletins validés et demander une avance. |
| **Mon dossier** | Pour relire votre identité et votre contrat actif. |
| **Mettre à jour l’application** | Pour relancer vous-même la vérification et l’installation. |

Traitez les erreurs affichées avant de recommencer une opération. Une opération placée dans la file est déjà enregistrée localement avec un identifiant unique d’idempotence : même en cas de coupure réseau pendant l’envoi, le serveur reconnaît l’opération et évite tout doublon. La synchronisation envoie toutes les opérations en un lot ordonné (transferts de commerciaux, contacts, contrôles crédit et tontine, vérifications de carnets, part société, puis clôtures) afin de conserver la cohérence du compte rendu terrain.

1. Ouvrez l’onglet **Plus**.
2. Touchez **Erreurs de synchronisation**. La liste ne reprend que les opérations de votre tournée.
3. Touchez une ligne pour lire le message, la date et les informations de l’opération, ou utilisez **Réessayer** après correction pour relancer immédiatement la synchronisation.

Sur **Retards**, **Terrain** et **Clients**, la même erreur est signalée par l’icône d’avertissement sur la ligne concernée. Touchez l’icône pour arriver directement sur ce détail.

À la connexion, l’application vérifie seule si une version plus récente est disponible. Si c’est le cas, elle la télécharge pendant que vous travaillez, puis ouvre l’installation Android. Un message vous prévient au début du téléchargement et lorsque l’installation est prête. **Mettre à jour l’application** reste disponible dans **Plus** pour relancer cette vérification vous-même.

Si le téléphone a perdu les données de la journée, l’écran de connexion propose **Restaurer une sauvegarde**. La restauration remet le plan du jour, le pack et les opérations encore en attente, tels qu’ils étaient dans la dernière copie enregistrée. Si la restauration échoue, elle est entièrement annulée : les données du téléphone restent telles qu’elles étaient. Pour garder une copie à jour avant une période à risque, ouvrez **Plus** puis **Sauvegarder les données**. Dès que le réseau revient, **Actualiser le pack** remet le périmètre à jour.

À la fin de **Synchroniser**, l’application enregistre le rapport du jour en PDF sur le téléphone, avec ou sans réseau, que les opérations soient toutes transmises ou qu’une partie ait échoué. Le document reprend les opérations faites dans la journée : le type, le dossier, l’heure et le statut **Sync**, **Local** ou **Échec**. Chaque synchronisation enregistre un nouveau PDF. **Télécharger le rapport du jour** en enregistre un autre.

## Espace RM Complet

Ouvrez **Plus**, puis **Espace RM Complet**. Quatre onglets sont disponibles :

1. **Visite / PTP** : consignez une visite, un appel, un message WhatsApp ou SMS, et une promesse de paiement (montant et date). Hors ligne, la saisie reste sur le téléphone et part à la prochaine synchronisation.
2. **Caisse** : consultez le solde encaissé en main, ventilé par commercial, puis soumettez le bordereau de remise à la caisse agence. Hors ligne, le bordereau reste en attente d'envoi.
3. **Écarts** : suivez vos contrôles en écart (en attente, acceptés, rejetés avec le motif du commercial).
4. **Tontine** : inscrivez un client et suivez la prise en charge par le commercial.

Après un encaissement, le reçu PDF est enregistré sur le téléphone. En bas figure la mention **vérif. reçu Elykia**.



\newpage



---

