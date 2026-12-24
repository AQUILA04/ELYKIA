---
name: elykia-operations-rigor
description: >
  Impose les invariants d'une opération d'entreprise Elykia avant de livrer :
  argent, stock, dette, droit, statut, pièce remise à une personne, synchronisation
  hors ligne. À appliquer pour toute modification de vente, crédit, recouvrement,
  tontine, adhésion, caisse, trésorerie, dépense, écart, avoir, stock, commande,
  livraison, inventaire, clôture, permission, reçu ou synchro mobile. Un chemin
  nominal vert ne suffit pas.
---

# Opérations d'entreprise : aucun trou

Elykia tient l'argent, le stock et les dettes de l'entreprise. Une écriture fausse, perdue, doublée ou visible par la mauvaise personne est un incident de production. Ce skill s'ajoute à `receipt-authenticity`, `mobile-local-first-architecture` et `senior-developer-rigor`. Il ne les remplace pas.

Lire [domains.md](domains.md) dès que le changement touche un module nommé (vente, tontine, stock, finance, carnet, espace client, mobile).

## Quand l'appliquer

Dès qu'un changement crée, modifie, annule, rejoue, clôture ou affiche :

- un montant, un solde, une ventilation, une remise, une dette, un avoir
- une quantité de stock, une réservation, une livraison, un retour, un inventaire
- un statut qui autorise ou fige une de ces écritures
- un droit, un périmètre d'agence, un paramètre qui change un calcul
- une pièce remise à une personne (reçu, ticket, PDF, bon)
- une file hors ligne qui rejouera une de ces opérations

Un écran, une migration, un écouteur, un job et une requête de lecture sont dans le périmètre.

## Définition du fini

1. Relever chaque phrase du plan ou de la décision qui change une quantité, une date, un droit, un périmètre ou un statut.
2. Écrire la table **Cas qui faussent l'opération** avant de coder le chemin nominal. Une ligne = un fait observable.
3. Coder.
4. Chaque ligne a un test qui échoue si l'invariant casse. Le test porte le nom du fait, pas le nom de la méthode.
5. Suivre la chaîne complète du module jusqu'aux modules voisins (voir [domains.md](domains.md)).
6. Relire la table de décisions. Une phrase non tenue reste un trou ouvert, annoncé dans la réponse, et le lot n'est pas déclaré fini pour cette phrase.
7. Mettre à jour les tests Full-System `e2e/system/` du parcours touché (skill `e2e-system-update`). Un test unitaire de l'invariant ne remplace pas ce spec.

Un test mocké du cas heureux ne prouve rien. L'absence de `node_modules` ou de téléphone ne dispense pas des tests d'écriture.

## Questions avant d'écrire

Répondre par écrit dans le plan du lot ou en tête du test. Une réponse « on verra », « journaliser et continuer », ou « le cas nominal suffit » arrête le travail.

1. Quelle est la pièce source, et quel identifiant stable la désigne (id serveur ou identifiant créé au moment de la saisie) ?
2. Quelles quantités bougent (argent, stock, dette, statut), dans quel sens, et sur quelle ligne durable ?
3. Qui a le droit, dans quelle agence, et qui ne l'a pas ?
4. Que se passe-t-il si la journée, le mois, la session ou la période de stock est déjà clos ?
5. Que se passe-t-il si la même saisie revient (rejeu de synchro, double clic, deux instances) ?
6. Que se passe-t-il si deux opérations légitimes se ressemblent le même jour ?
7. Que se passe-t-il si l'écriture suivante de la chaîne échoue ?
8. Que devient l'annulation quand une partie du montant ou du stock a déjà été consommée ?
9. Que compte le contrôle de clôture, et que veut dire une ligne absente ?
10. Que garde le téléphone si le serveur refuse une pièce, et les autres pièces du lot partent-elles quand même ?

## Invariants

### 1. Une seule vérité

Le chiffre montré à l'utilisateur est la somme de lignes durables qui pointent vers la pièce source. Un compteur incrémenté à côté, sans lien, n'est pas une source. L'écran, le PDF, le téléphone et la base montrent le même chiffre. Un zéro à la place d'une somme non calculée est un trou : le dire, le tracer dans la table, et ne pas présenter ce zéro comme le montant de la journée.

### 2. Une opération déjà faite n'est jamais détruite par un verrou de période

Une collecte, une vente, une cotisation, une livraison ou un recouvrement saisi sur le terrain s'enregistre même si la journée, le mois, la session ou la période de stock a été clos entre-temps. La conséquence (registre, stock, dette) part sur la période encore ouverte, ou dans une file de régularisation portée par la même transaction. Le verrou de période refuse une saisie nouvelle et discrétionnaire (dépense, virement, restitution, inventaire saisi après coup). Il ne fait pas échouer la pièce d'origine ni tout le lot de synchronisation.

### 3. L'échec se voit, il ne se tait pas

Une donnée obligatoire manquante (agence, acteur, pièce, date, montant) lève une erreur métier sur **cette** pièce. `log` puis `return` perd l'opération. Une pièce refusée reste visible, avec son motif, et se rejoue. Les autres pièces du lot continuent.

Un système externe (fichier, SMS, Drive) ne fait pas reculer l'opération métier. La charge utile est durable dans la même transaction et retentée. Si cette copie durable ne peut pas être écrite, l'opération recule : sinon elle existe sans preuve.

### 4. Identité de la pièce

La clé d'idempotence est l'identifiant stable de la pièce. Deux opérations légitimes qui ont le même montant, le même texte et la même personne le même jour existent toutes les deux. Rejouer la même saisie ne crée ni une seconde collecte, ni un second mouvement de stock, ni une seconde dette. Tronquer une clé au point de pouvoir la confondre avec une autre est interdit. Une clé bâtie sur l'horloge est interdite.

### 5. L'annulation défait la chaîne réelle

Annuler une vente, une collecte, un versement, une livraison ou un écart défait chaque conséquence encore en vie (stock, avoir, ventilation, trésorerie, dette), pour le montant encore là. Le solde, le stock disponible et la dette ne traversent pas un état impossible. Réécrire l'opposé du montant d'origine, alors qu'une partie a déjà été imputée, revendue ou livrée, est interdit. Chaque contre-écriture pointe vers la pièce annulée et garde l'auteur.

### 6. Aucune quantité ne traverse un état impossible

Avant de débiter un compte, un avoir, un crédit, une réservation ou un stock, le disponible couvre l'opération. Sinon : refus métier, rien n'est écrit. À la frontière, un montant ou une quantité d'opération est strictement positif. Zéro et négatif sont un refus, jamais un `null`, jamais une erreur 500, jamais une ligne stockée. Les montants nouveaux sont des décimaux exacts (`numeric` / `BigDecimal`, ou des entiers en plus petite unité). Un `double` hérité est converti une fois à la frontière, et le test montre le centime.

### 7. Deux appels en même temps

Toute lecture-puis-écriture d'un solde, d'une réservation, d'une ventilation ou d'un stock prend un verrou de ligne ou une version avec nouvel essai. L'unicité d'une clé empêche le doublon de pièce. Elle ne protège pas un solde. Deux livraisons, deux recouvrements ou deux restitutions simultanés sur la même pièce produisent un seul effet, ou un refus propre.

### 8. Un contrôle compte la population attendue

« Tous les jours sont clos », « toutes les lignes sont livrées », « le stock correspond » : l'absence d'une ligne attendue est un échec. Un solde « au 31 » somme les mouvements jusqu'à cette date. La somme de toute la vie du compte n'est pas un solde de période. Une liste de contrôle vide, ou toujours vraie parce qu'elle ne voit que les lignes déjà closes, ne laisse pas clôturer.

### 9. Le droit est celui de la décision, et il a un périmètre

La personne nommée par la décision peut faire l'acte. Les autres ne peuvent pas. Quand la décision dit qu'un superviseur est en appui, il a le même droit, et un test le prouve. Quand la décision sépare les rôles, celui qui fait l'acte ne l'approuve pas. Un droit de payer, de vendre ou de livrer ne donne pas le droit de changer la règle du calcul (budget, seuil, barème, « compte dans le chiffre », plafond). Ce paramètre est un droit de réglage, limité à l'agence, ou à l'entreprise si la décision le dit. Chaque lecture d'argent, de stock ou de personne filtre l'agence et le périmètre du rôle. Une liste sans filtre est une fuite.

### 10. Le hors ligne est une opération à part entière

Le téléphone enregistre l'opération avec son identifiant de saisie, sa date métier et, s'il y a un reçu, son code d'authenticité. La date métier est le jour civil local (`année-mois-jour` du calendrier de l'agence). Une conversion UTC qui change le jour est interdite. La synchro rejoue pièce par pièce. Un refus n'annule pas le lot. La copie locale des données serveur est filtrée sur l'utilisateur et l'agence en cours. Le téléphone ne signe pas, ne verse pas et n'annule pas la pièce d'un autre.

### 11. La chaîne entière

Une opération métier traverse souvent plusieurs modules. Le test suit la chaîne, pas seulement la méthode du lot. Une garde ajoutée au dernier maillon (registre, stock, dette) est testée avec la pièce d'origine : collecte, vente, cotisation, livraison. Un écouteur synchrone dans la transaction de l'éditeur peut faire échouer cette pièce : ce choix se teste avec la pièce, et le cas « période close » suit l'invariant 2.

### 12. Le statut dit ce que la décision dit

Un statut inventé dans le code reste dans le comportement décrit. « Reste ouvert et se règle » veut dire que l'argent ou le stock peut encore solder la pièce. Une transition est explicite. Un statut terminal ne se rouvre que par le droit nommé. Une clôture fige les saisies nouvelles et laisse passer le rejeu prévu à l'invariant 2.

### 13. La pièce remise à une personne

Suivre la règle `receipt-authenticity`. Le code ne change pas quand les lignes changent. La réimpression montre le contenu officiel actuel. Un code inconnu, ou hors périmètre, répond que la pièce ne provient pas d'Elykia.

## Table des cas

Tenir cette table dans le plan du lot. Aucune ligne ne reste vide au moment de dire que c'est fini.

| Cas | Fait observable | Test |
|---|---|---|
| Période close | La pièce terrain déjà saisie est conservée. La saisie nouvelle est refusée. | |
| Agence ou acteur absent | Cette pièce est refusée avec un message métier. Rien n'est oublié en silence. | |
| Rejeu | La même saisie ne double ni l'argent, ni le stock, ni la dette. | |
| Deux pièces semblables | Les deux existent. | |
| Deux appels simultanés | Un seul effet, ou un refus. Le solde ne devient pas négatif. | |
| Annulation après consommation | Le solde et le stock restent possibles. La chaîne réelle est défaite. | |
| Montant ou quantité nulle ou négative | Refus métier. Pas de 500. | |
| Disponible insuffisant | Refus métier. Aucune ligne écrite. | |
| Contrôle de clôture | Une ligne attendue manquante bloque. Un solde est daté. | |
| Mauvais droit, autre agence, autre personne | Refus. La lecture ne montre pas la pièce. | |
| Synchro partielle | La pièce refusée reste au téléphone. Les autres partent. | |
| Maillon suivant en échec | La pièce d'origine et sa conséquence restent d'accord. | |
| Paramètre de calcul | Seul le droit de réglage le change, dans le bon périmètre. | |

Ajouter les lignes propres au métier (remise, échange, reliquat, session close, réservation partielle, report d'écart, fin de contrat). La liste ci-dessus est le plancher, pas le plafond.

## Preuve

- Le test exécute le service qui écrit, avec la pièce d'origine. Mocker le dépôt pour vérifier un libellé reste utile. Il ne remplace pas le cas limite.
- Deux fils sur le même solde ou la même réservation quand le changement touche un solde.
- Le message de refus est une phrase métier, stable, que l'écran peut montrer.
- La réponse à l'utilisateur cite les lignes de la table encore ouvertes. Elle ne dit pas « livré » pour une phrase du plan laissée en chemin.
