---
name: RM file UNIQUE sync
overview: Empêcher l’échec UNIQUE sur rm_offline_ops lors de la synchro RM (contrôles tontine et autres files), en rendant la réécriture de file atomique et sérialisée, et en empêchant deux envois simultanés.
todos:
  - id: atomic-saveops
    content: Réécrire saveOps en un seul executeSet (DELETE + INSERT) pour que la file ne reste jamais vide entre les deux
    status: completed
  - id: serialize-queue
    content: Sérialiser upsert / markSynced / markError / clearAll / keep par file, pour qu’une écriture lise l’état mémoire à jour
    status: completed
  - id: single-sync-wave
    content: Faire passer Plus → Synchroniser par RmPendingSyncCoordinator (une vague à la fois, parts société incluses)
    status: completed
  - id: retry-rm-errors
    content: Brancher Relancer l’envoi des erreurs rm-* sur la synchro de la file concernée
    status: completed
  - id: tests-changelog-guide
    content: Specs de non-régression, version mobile 2.59.4, changelog, guide RM + index RAG + HTML frontend
    status: completed
isProject: false
---

# File RM : UNIQUE constraint failed sur `rm_offline_ops`

## Constat

Sur le shell RM (`recov001`), **Plus → Erreurs de synchronisation** affiche 253 lignes **Contrôle tontine · CREATE** avec :

`ExecuteSet: UNIQUE constraint failed: rm_offline_ops.queue_key,...`

Ce n’est pas un refus métier du serveur. SQLite refuse un second insert de la même clé primaire `(queue_key, local_id)`.

[`RmLocalStore.saveOps`](mobile/src/app/core/services/rm/rm-local-store.service.ts) fait :

1. `DELETE FROM rm_offline_ops WHERE queue_key = ?` via `execute` / `run`
2. puis les `INSERT` via `executeSet`

Ces deux étapes ne sont pas atomiques, et rien n’empêche deux réécritures de la même file en même temps. Un croisement `DELETE A → DELETE B → INSERT A → INSERT B` reproduit exactement ce message.

Déclencheurs concrets :

- envoi auto [`RmPendingSyncCoordinator`](mobile/src/app/core/services/rm/rm-pending-sync.coordinator.ts) (réseau, reprise, connexion, retry) **et** bouton **Synchroniser** de [`RmMorePage`](mobile/src/app/rm-tabs/more/rm-more.page.ts), qui rappelle chaque `syncPending()` hors coordinateur ;
- `upsert` d’un contrôle pendant qu’une synchro fait `markSynced` / `markError`.

Dans [`RmTontineFieldControlSyncService.syncOne`](mobile/src/app/core/services/rm/rm-tontine-field-control-sync.service.ts), le `POST` serveur part **avant** `markSynced`. Une partie des 253 contrôles a donc pu être acceptée côté serveur ; l’échec affiché est l’écriture locale qui suit. Le serveur est déjà idempotent sur `reference`.

Effet de bord actuel : si le `DELETE` a réussi et que l’`INSERT` échoue, la file SQLite peut rester vide jusqu’à la prochaine réécriture mémoire.

**Relancer l’envoi** sur le détail d’erreur ignore les types `rm-*` (`performRetrySync` → `default: return false`).

## Correctif proposé

### 1. Réécriture atomique de la file

Dans `RmLocalStore.saveOps` :

- construire un seul `executeSet` : d’abord le `DELETE` de la `queue_key`, puis un `INSERT` par opération dédoublonnée ;
- `executeSet` est transactionnel par défaut côté plugin : soit toute la file est remplacée, soit l’ancienne reste.

`INSERT OR REPLACE` seul ne suffit pas : deux snapshots mémoire périmés pourraient encore s’écraser. L’atomicité protège SQLite ; la sérialisation protège le contenu.

### 2. Une écriture à la fois par file

Dans [`RmOfflineOpsQueueStore`](mobile/src/app/core/services/rm/rm-offline-ops-queue.base.ts), enchaîner `upsert`, `markSynced`, `markError`, `keep` et `clearAll` sur une promesse de file (`writeChain`). Chaque mutation relit `opsSubject` **après** avoir obtenu le tour, puis persiste.

Sans ça, deux `markSynced` concurrents peuvent encore perdre un statut même si SQLite n’émet plus `UNIQUE`.

Le mutex est par instance de file (donc par `queue_key`). Les files distinctes restent indépendantes.

### 3. Une seule vague d’envoi

`RmMorePage.syncPending` appelle `rmPendingSync.syncNow('plus')` au lieu d’enchaîner les `syncPending()` un par un.

Conséquences :

- le bouton **Synchroniser** et l’envoi auto partagent le verrou `running` du coordinateur ;
- les **parts société** partent aussi depuis Plus (aujourd’hui seulement dans l’envoi auto) ;
- le toast reprend `synced` / `failed` / première erreur du coordinateur ;
- le PDF du jour et le compteur d’erreurs restent après la vague.

Si une vague auto est déjà en cours, le bouton attend la même promesse au lieu d’en lancer une seconde.

### 4. Relancer les erreurs RM

Dans `SyncErrorService.performRetrySync`, pour chaque `entityType` `rm-*`, relancer la synchro de la file correspondante (contrôle tontine, contrôle crédit, carnet, contact, transfert, clôture, part société) et considérer le retry réussi si l’opération n’est plus en attente.

Le détail d’erreur RM pourra alors renvoyer **un** dossier via **Relancer l’envoi**. Le guide RM décrit déjà **Erreurs de synchronisation** ; il faudra ajouter cette relance.

### 5. Tests et livraison

- `rm-local-store.service.spec.ts` : `saveOps` n’appelle plus `execute(DELETE)` séparé ; le premier statement de `executeSet` est le `DELETE`, les suivants des `INSERT`.
- `rm-offline-ops-queue.base.spec.ts` : deux `markSynced` / `upsert` concurrents conservent les deux opérations et les deux statuts.
- Spec retry RM si le branchement est dans `SyncErrorService`.
- Mobile **2.59.4** (`package.json`, `environment.ts`, `environment.prod.ts`).
- Entrée `docs/CHANGELOG.md`.
- Guide [`user-guide/docs/recovery-manager/mobile.md`](user-guide/docs/recovery-manager/mobile.md) : **Relancer l’envoi** depuis le détail ; **Synchroniser** n’envoie plus en parallèle de l’envoi auto. Puis `python user-guide/generate_rag_index.py` et `python -m mkdocs build -f user-guide/mkdocs.yml -d ../frontend/src/user-guide`.
- `memory-bank/activeContext.md`.

## Hors scope

- Pas de changement backend : l’idempotence par `reference` existe déjà.
- Pas de purge automatique des 253 lignes d’erreur déjà enregistrées sur le téléphone. Après mise à jour APK, **Plus → Synchroniser** (ou **Relancer l’envoi**) renvoie les contrôles encore en attente ; ceux déjà acceptés par le serveur reviennent par la même `reference`.
- Pas de migration SQLite : le schéma de `rm_offline_ops` ne change pas.

## Après validation

Implémenter dans cet ordre : store atomique → mutex de file → Plus via coordinateur → retry RM → tests / version / guide.
