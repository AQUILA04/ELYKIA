# Chaînes par domaine

Lire ce fichier en plus de `SKILL.md` quand le changement touche un de ces modules. Chaque chaîne se teste de bout en bout. Les faits listés sont des rappels de décisions déjà écrites : si le code s'en écarte, la table des cas le montre.

## Vente et crédit

Chaîne : saisie (caisse ou téléphone) → pièce de vente → stock continu → reste du crédit → recouvrement → registre « à verser » → clôture du jour.

- La remise de caisse est portée par la ligne (brut, remise, net, motif, auteur). Le chiffre et le Z sont sur le net.
- L'échange est à l'identique. La mise est au moins le reste divisé par 30.
- Le prix envoyé par le téléphone est contrôlé contre le stock.
- Un retour en attente réserve la quantité. Le commercial annule sa demande pour revendre.
- L'instantané mobile lit le stock continu.
- La clôture des ventes contrôle les versements encore dus. Elle arrête les caisses restantes et clôt la journée finance. La réouverture ne retire que ces arrêts automatiques.
- Une vente de caisse n'entre pas dans le registre « à verser » du commercial.
- Le recouvrement d'un chef de recouvrement passe par l'encaissement de crédit, une seule fois.

## Tontine

Chaîne : adhésion ou cotisation → solde du membre → registre « à verser » → commande → livraison plafonnée → écart de carnet.

- Une session annuelle est unique par année. Les sessions extraordinaires sont parallèles. Un client peut adhérer à plusieurs sessions distinctes.
- Deux adhésions ou deux cotisations légitimes le même jour existent toutes les deux. La clé est l'identifiant de la pièce, pas une empreinte du montant et du texte.
- Le rattrapage de cotisation se ventile sur le jour de cotisation qu'il concerne.
- La livraison ne dépasse pas le plafond de la session et le disponible du membre.
- Une session close fige les nouvelles cotisations et commandes. Elle ne détruit pas une cotisation déjà saisie hors ligne.

## Recouvrement et carnet

Chaîne : passage terrain → encaissement → reste du crédit → éventuel écart de carnet → registre « à verser ».

- Chaque recouvrement porte un montant explicite. Le nombre de jours restants se recalcule à partir du reste et de la mise.
- Un lot synchronisé refuse pièce par pièce. Un recouvrement daté d'une journée close reste enregistré (invariant 2 du skill).
- Le contrôle terrain qui crée une dette ou un « à verser » pointe vers la pièce de contrôle. Il n'est pas un second encaissement du même argent.

## Finance et caisse

Chaîne : encaissement terrain → ligne de registre → journée du commercial → versement au guichet → trésorerie → remise → écart ou avoir → clôture de journée → clôture de mois.

- Le registre est écrit avec la pièce source. Une journée ou un mois clos ne fait pas échouer cette pièce.
- L'écart reporté reste payable au guichet jusqu'à son échéance. L'argent versé réduit cet écart. Il devient un avoir seulement au-delà du « à verser ».
- L'avoir ne passe pas sous zéro. Annuler un versement défait le surplus encore libre et les imputations déjà faites.
- Accorder une perte et rouvrir une journée ou un mois : le gestionnaire, l'administrateur en appui avec le même droit.
- La restitution d'espèces n'existe qu'en fin de contrat du commercial. En fin d'exercice, l'avoir est imputé sur les dettes ouvertes et le reste est conservé.
- Budget, seuil de reçu et « charge de l'agence » sont un réglage, pas un droit de payer, et ils sont limités à l'agence.
- Le solde bancaire comparé au relevé s'arrête à la fin du mois. Un jour du mois sans journée close bloque la clôture.

## Stock

Chaîne : demande → réservation du disponible → livraison partielle → reliquat → retour → transfert inter-agences → inventaire.

- `Articles` est un catalogue. Le disponible est la position de l'agence (`en stock − réservé`).
- Réserver plus que le disponible crée un reliquat explicite. Le disponible ne devient pas négatif.
- Une livraison partielle ne livre que le réservé de cette demande. Le reliquat reste une demande.
- Un inventaire qui gèle une position bloque les mouvements de cette position. Les mouvements déjà saisis hors ligne suivent l'invariant 2.
- Un transfert inter-agences a deux étapes. Le stock ne quitte l'agence source qu'au départ, et n'entre à destination qu'à la réception.
- Deux livraisons simultanées de la même réservation n'expédient la quantité qu'une fois.

## Espace client

Chaîne : commande → paiement → pièce → stock ou tontine concernée.

- Le paiement a l'identifiant de la tentative. Un double envoi ne débite pas deux fois et ne crée pas deux commandes.
- Le client ne voit que ses pièces. Un code de reçu hors de son périmètre répond que la pièce ne provient pas d'Elykia.

## Mobile

- La base locale est celle de la personne connectée. Les requêtes filtrent encore son identifiant et son agence.
- La date métier est le jour civil local.
- La synchro reprend à la pièce refusée. Elle ne recommence pas les pièces déjà acceptées, et elle n'abandonne pas les suivantes.
- Ouvrir une caisse, un jour ou un stock « pour que la synchro passe » est interdit. L'opération portée est la pièce métier, pas un drapeau technique.
