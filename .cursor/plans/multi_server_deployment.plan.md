# ELYKIA : déploiement multi-serveurs (base : `origin/migration-develop`)

## Contexte

Aujourd'hui : un VPS Contabo (8 vCPU, 23 Go, environ 55 conteneurs, plusieurs produits), ELYKIA en `docker compose` avec un backend unique, un Postgres unique, des secrets en `.env`, et une coupure à chaque `up -d`.

Objectif : une plateforme qui fonctionne sur **1 serveur** et utilise **tout serveur ajouté**, sans changement de code. Démarrage avec 2 serveurs au maximum. Déploiement sans coupure avec retour arrière, rate limiting, base répliquée, secrets dans Vault.

Choix validés : **Docker Swarm**, démarrage à 2 VPS.

## Principe : une seule stack, de 1 à n serveurs

Le travail de code (rendre le backend multi-instances) se fait **une fois**. Ensuite, ajouter un serveur est une opération d'exploitation : `add-node.sh <ip> --roles app,edge,db-replica`.

| Composant | Comment il suit le nombre de serveurs |
|---|---|
| Backend, frontend | Services Swarm `global` sur les nœuds étiquetés `app` : une instance par serveur, démarrée automatiquement à l'arrivée du nœud |
| Traefik | Sur chaque nœud `edge` ; il découvre les instances seul. Sur VPS1, le Traefik partagé existant est étendu |
| PostgreSQL | 1 maître ; une réplique par nœud `db-replica`. La liste des hôtes JDBC est de la configuration, régénérée par le script |
| Vault, Redis, MinIO, Keycloak, supervision | Instances existantes, jointes par leur nom ; non dupliquées. Exception : miroir des fichiers sur le 2e serveur |
| Cloudflare | Ajouter le nouveau nœud `edge` au pool |

`remove-node.sh` fait l'inverse (drain puis retrait).

### Ce que chaque taille apporte

| Serveurs | Zéro coupure au déploiement | Si un serveur tombe | Managers Swarm |
|---|---|---|---|
| 1 | oui | tout s'arrête | 1 (VPS1) |
| 2 | oui | ELYKIA repart sur le survivant ; promotion **manuelle** de la base si c'était VPS1 | 1, déplacé sur VPS2 sans coupure |
| 3 et plus | oui | bascule automatique une fois Patroni + etcd ajoutés | 3 |

À 1 serveur, il faut la mémoire pour deux backends pendant un déploiement (environ 1 à 1,5 Go de plus, estimation à mesurer avec `docker stats`). VPS2 : 4 vCPU / 8 Go comme point de départ.

Limite à 2 serveurs : Vault, Redis, MinIO principal, Keycloak et le Notification Hub (OTP SMS client) restent sur VPS1. Le backend doit donc démarrer et servir en mode dégradé sans Redis ni hub. Les répliquer est un chantier ultérieur, côté `optimize-common-infra`.

## Architecture

- **Entrée** : Cloudflare devant les nœuds `edge`. Recommandé à partir de 2 : Cloudflare Load Balancer avec sondes de santé (option payante, tarif à vérifier). Les autres produits gardent leur DNS vers VPS1.
- **Swarm** : initialisé sur VPS1 seul. L'ajout de nœuds ne redémarre pas les conteneurs existants.
- **Découverte** : DNS Swarm + provider `swarm` de Traefik, via un `docker-socket-proxy` en lecture seule sur les managers. Le provider `docker` reste pour les autres produits. **Ni Eureka ni Spring Cloud Gateway** (décision validée : un seul service backend). La Gateway pourra s'insérer derrière Traefik si le backend est découpé ou si des quotas par client API sont nécessaires. À prouver : routes conservées quand le manager est éteint (repli : provider `file`).
- **Réseaux overlay chiffrés** `elykia-edge` et `elykia-data` (attachables), dès le premier serveur. Ports Swarm (2377, 7946, 4789) filtrés sur les IP des nœuds.
- **PostgreSQL** : reste en compose, hors du cycle des déploiements, connecté à l'overlay.

## Zéro coupure

- `update_config`: `order: start-first`, `parallelism: 1`, `failure_action: rollback`, `monitor`. L'ancienne version reste en service tant que la nouvelle n'est pas saine.
- Healthcheck sur la readiness (l'image n'a pas `curl` : réutiliser la sonde `/dev/tcp` de `deploy/deploy.sh`), arrêt gracieux, `stop_grace_period`.
- Mise à jour nœud par nœud. `start-first` sur un service `global` est à prouver en test sur 1 nœud ; repli : service répliqué dont le nombre de répliques suit le nombre de nœuds.
- **Flyway** : job unique avant la mise à jour ; règle « expand puis contract » (l'ancienne version doit fonctionner sur le nouveau schéma ; valable aussi pour les mobiles non mis à jour). Contrôle en CI à côté de `check-flyway-versions.py`.
- **SPA** : pendant la bascule, un ancien `index.html` peut demander un chunk absent du nouveau conteneur. Embarquer les assets de la version précédente dans l'image.

## Rendre le backend multi-instances (préalable bloquant)

| Constat dans le code | Action |
|---|---|
| ShedLock présent mais absent de `BiSchedulerService` (4), `BiScheduler` (2 sur 3), outbox finance/rapports/annulations/photos, purges, `StaffContractAlertScheduler` | `@SchedulerLock` partout + test qui échoue sur un `@Scheduled` sans verrou |
| Fichiers sur disque local (`PhotoOutboxService`, `FinanceDocumentStorage`, `SaleCancellationStorageService`, `PdfService`/`PdfController`) | Passer par MinIO. À faire avant de verrouiller l'outbox photos, sinon les fichiers de l'autre nœud sont ignorés |
| Caches Caffeine locaux (`CacheConfig`) | Invalidation diffusée par Redis pub/sub |
| `AuthRateLimiter`, `AiRateLimiter`, `RecruitmentApplicationRateLimiter` en mémoire | Compteurs Redis (`db 2`, préfixe `elykia:`), mode dégradé local si Redis absent |
| Clé RSA OAuth2 optionnelle ; login `/oauth2/login` peut-être en session mémoire | Clé obligatoire et identique partout ; Spring Session JDBC si la session est confirmée |
| `ApplicationReadyEvent` (permissions, licence) sur chaque instance | Verrou consultatif Postgres |

## Rate limiting (3 niveaux)

1. **Cloudflare** : règles sur `/api/api/customer/auth/**` et `/api/api/public/**`.
2. **Traefik** : `rateLimit` + `inFlightReq` par route (auth client, public, API générale, callbacks paygate). IP réelle via `CF-Connecting-IP`, origine limitée aux plages Cloudflare. Limites par instance.
3. **Application** : limites métier dans Redis (téléphone, compte, utilisateur), réponse 429 + `Retry-After`.

À corriger : `resolveClientIp` (`AuthController`, `RecruitmentSiteController`, `CustomerActivityLogService`) prend le premier `X-Forwarded-For`, falsifiable. Valeurs de limites calées sur les access logs.

## Base de données

- Réplication streaming asynchrone PG15 sur TLS, rôle dédié, slot avec `max_slot_wal_keep_size`, alerte sur le retard.
- URL JDBC multi-hôtes (`db-a,db-b` avec `targetServerType=primary`) : pas de reconfiguration après promotion.
- Script `promote-db.sh` avec isolement préalable de l'ancien maître, et procédure de reconstruction.
- La réplication ne remplace pas la sauvegarde : ajouter l'archivage WAL / pgBackRest hors site (aujourd'hui : dump quotidien).
- Pas de lectures sur la réplique au départ.

## Secrets : Vault, plus de secrets en `.env`

- Réutiliser le Vault existant (KV v2) : `secret/optimizesolux/elykia/{env}/...`, AppRole par environnement.
- Créer une policy `elykia-read` : l'actuelle `product-read.hcl` lit les secrets de **tous** les produits.
- Au déploiement : lecture Vault puis **Docker secrets** versionnés, lus par Spring (`configtree:/run/secrets/`). L'application ne dépend pas de Vault à l'exécution.
- La configuration non secrète va dans des fichiers versionnés.
- Après redémarrage de VPS1, Vault est scellé : procédure de descellement, sauvegarde hors site, clés hors du serveur.
- Rotation des secrets actuels après migration ; `docker login` une fois au lieu de passer `GHCR_TOKEN` en ligne de commande SSH.

## Sécurité : correctif séparé, avant le reste

Lu dans `WebSecurityConfig` de `migration-develop` (non testé en production ; `main` utilise la librairie `common-security-service` 1.2.3, non vérifiée) :

- **Paramètres** : création, modification, suppression anonymes. Sécuriser tout sauf `GET /api/parameters/enabled/{key}` (utilisé par le web et l'espace client).
- **Licences** : la page de réactivation n'appelle que `POST /api/licences/renew`, qui **reste public** (avec rate limit). Un utilisateur non connecté pourra donc toujours activer.
  - `create`, `deploy`, `initialize` : aucun client du dépôt ne les appelle (le démarrage passe par le service Java). `create` est anonyme, ce qui permet de fabriquer un code puis de l'activer. `initialize` repose sur un code écrit en dur dans les sources.
  - Les protéger par une **clé éditeur** (en-tête, secret dans Vault), pas par une connexion : on peut ainsi générer un code même licence expirée.
- `/actuator/**`, `/api/test/**` publics : bloquer au niveau Traefik et supprimer `TestController`.

## Lots

Étape A, sur le serveur actuel seul :

0. Correctif sécurité (PR à part, avec vérification de `main`).
1. Backend multi-instances (tableau ci-dessus), mesures de ressources, 2 instances en test.
2. Vault + Docker secrets.
3. Swarm à 1 nœud, overlay, Traefik étendu, stack unique, déploiement sans coupure, rate limits ; test puis prod.

Étape B, ajout du 2e serveur :

4. `add-node.sh` / `remove-node.sh`, VPS2, miroir MinIO.
5. Réplication Postgres, `promote-db.sh`, archivage WAL.
6. Exercices de panne et runbooks.

Plus tard (3 serveurs et plus) : 3 managers, Patroni + etcd.

## Fichiers principaux

- `deploy/` : nouveaux `stack.prod.yml` et `stack.test.yml`, `docker-compose.db-replica.yml`, `deploy.sh`, `rollback.sh`, `lib/stack.sh`, `db_backup.sh`, scripts `add-node.sh`, `remove-node.sh`, `promote-db.sh`, `vault-sync.sh` et un inventaire des nœuds.
- `.github/workflows/cd.yml`, `backend/Dockerfile`, `application-prod.yml`, `frontend/Dockerfile`.
- Dépôt `optimize-common-infra` et config du Traefik partagé : réseaux, providers, policy Vault. Tout changement serveur est versionné.
- Documentation : `memory-bank/`, `docs/CHANGELOG.md`, `deploy/EXPLOITATION.md`.

## Précautions de mise en place

- Vérifier que `live-restore` n'est pas activé sur VPS1 (incompatible avec Swarm ; le désactiver redémarre Docker).
- Modifier le Traefik partagé touche tous les produits : fenêtre dédiée et retour arrière prêt.

## Vérification

- Charge k6 continue pendant un déploiement, à **1 puis 2 nœuds** : zéro réponse 5xx.
- Ajout puis retrait d'un nœud sous charge : instances créées et utilisées sans modifier le code ni la stack.
- Image volontairement cassée : retour arrière automatique, service intact.
- Arrêt de VPS2 puis de VPS1 (en test) : comportements attendus ci-dessus, promotion chronométrée (RTO/RPO mesurés).
- Manager éteint : Traefik conserve ses routes.
- Deux répliques : chaque job planifié s'exécute une seule fois ; jeton émis par A accepté par B ; cache invalidé sur les deux.
- Rate limit : 429 et `Retry-After`, `X-Forwarded-For` forgé sans effet.
- Restauration d'une sauvegarde sur une base vierge.
- `mvn test` (dont `ModularityTests`) et CI existante.
