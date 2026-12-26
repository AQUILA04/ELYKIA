# Solde automatique des crédits couverts par le reliquat

## Constat

La liste des retards soustrait le reliquat client du restant affiché (`CreditLateService.applyClientReliquatDeduction`) sans solder le crédit. `applyAutoReliquatForClosure` ne s’exécute que lors d’une nouvelle mise. Des dossiers déjà couverts restent `INPROGRESS` avec 0 FCFA net affiché.

## Correctif

- Service `CreditReliquatAutoSettlementService` : si un crédit `CREDIT` / `INPROGRESS` a un restant entièrement couvert par le reliquat, imputer le reliquat, créer une timeline `REL-AUTO-{creditId}`, passer le crédit en `SETTLED`.
- Reliquat partiel : le crédit reste `INPROGRESS`, le reliquat n’est pas consommé.
- Plusieurs crédits : ordre `expectedEndDate`, `beginDate`, `id`. Un crédit non entièrement couvert est laissé intact ; un crédit suivant entièrement couvert peut être soldé avec le reliquat restant.
- Déclencheurs : après mise web/mobile/écart/alignement/restauration, après ajout de reliquat, après démarrage d’un crédit, synchro reliquat mobile.
- Rattrapage au démarrage, une transaction par client, idempotent via la référence `REL-AUTO-{creditId}` (y compris timeline annulée, pour ne pas réappliquer une annulation).
- Le rattrapage n’émet pas d’événement de caisse du jour : l’argent a déjà été encaissé quand le reliquat a été créé. Le solde live publie l’événement comme une clôture à 0 FCFA cash (`cash = amount - reliquatUsed = 0`).

## Hors périmètre

- Pas de migration Flyway : aucune colonne nouvelle.
- Pas de déploiement.
