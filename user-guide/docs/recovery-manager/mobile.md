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
4. **Tontine** : suivez la prise en charge par le commercial (l’inscription se fait depuis **Clients**, voir ci-dessous).

Après un encaissement, le reçu PDF est enregistré sur le téléphone. En bas figure la mention **vérif. reçu Elykia**.


## Inscrire un client à la tontine

1. Ouvrez **Clients**, puis **Tontine** sur la fiche du client.
2. Saisissez la mise par jour et la fréquence.
3. Si la collecte est clôturée, saisissez un mois du carnet (obligatoire).
4. Confirmez le droit d'entrée s'il est demandé, puis **Inscrire**.

Sans réseau, l'inscription reste sur le téléphone : synchronisez depuis **Plus**. Si le serveur la refuse, le motif s'affiche et vous pouvez **Abandonner**. L'inscription se fait en formule libre ; le commercial ajoute ensuite les packs. Le commercial du client doit la prendre en charge, sauf si l'acceptation directe est activée.

<!-- CAPTURE À INSÉRER : inscription tontine du chef de recouvrement -->
