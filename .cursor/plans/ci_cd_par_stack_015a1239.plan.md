---
name: "CI CD par stack"
overview: "Découper le monorepo en CI et CD indépendants par stack (backend, frontend, mobile, customer-space web, customer-space APK, website), avec une pré-analyse des chemins, un CD déclenché uniquement après le CI réussi de la même stack, un promote lié à chaque CD, et des pipelines plus rapides."
todos:
  - id: "ci-detect"
    content: "Ajouter ci-detect.yml et la carte des chemins ; dispatcher uniquement les CI des stacks touchées (PR + push, y compris migration-develop)."
    status: completed
  - id: "split-ci"
    content: "Extraire ci-backend, ci-frontend, ci-website ; recâbler ci-mobile et ci-customer-space ; job ci-success par stack."
    status: completed
  - id: "deploy-partial"
    content: "Rendre deploy.sh capable de déployer frontend ou backend seul, avec flock et release file cohérent."
    status: completed
  - id: "split-cd"
    content: "Créer un CD + promote par livrable ; après CI customer-space, lancer en parallèle le CD web et le CD APK ; recâbler E2E et Play."
    status: completed
  - id: "speed"
    content: "Caches Docker/Playwright, dist frontend réutilisé, concurrence, checkout court, image CD = SHA du CI, skip Docker sur PR."
    status: completed
  - id: "docs-retire"
    content: "Retirer ci.yml/cd.yml ; mettre à jour changelog Docs & Infra, README-DEPLOY, EXPLOITATION et memory-bank."
    status: in_progress
isProject: false
---

# CI/CD indépendants par stack

## Constat actuel

Sur `migration-develop`, le flux est encore groupé :

- [`ci.yml`](.github/workflows/ci.yml) construit frontend, backend et website dans **un** workflow. Un job `changes` filtre déjà les chemins, mais le CD attend la fin de tout le workflow.
- [`cd.yml`](.github/workflows/cd.yml) déploie **toujours** frontend + backend ensemble (`deploy.sh` exige les deux images). Un changement frontend redéploie aussi le backend (image précédente résolue en parcourant jusqu’à 100 commits GHCR).
- [`ci-mobile.yml`](.github/workflows/ci-mobile.yml) et [`ci-customer-space.yml`](.github/workflows/ci-customer-space.yml) sont déjà séparés, mais l’APK / le web espace client attendent le CD admin (`build-*-apk.yml` écoute `ELYKIA CD Pipeline`).
- Aujourd’hui [`build-customer-space-apk.yml`](.github/workflows/build-customer-space-apk.yml) mélange **deux livrables** dans un seul workflow : déploiement web (`clients[-test]`) **et** génération APK MinIO. Un échec web bloque la lecture du run APK, et inversement.
- Les PR vers `migration-develop` lancent `ci.yml`, **pas** la CI mobile ni customer-space.
- Branches CD inchangées après arbitrage : **TEST sur `main`**, **PROD sur `prod/**`**, promote TEST → PROD. `migration-develop` : **CI seulement**.
- Website devient une **5e stack** indépendante (arbitrage).

```mermaid
flowchart LR
  pushOrPr[Push_ou_PR]
  detect[CI_Detect]
  ciBe[CI_Backend]
  ciFe[CI_Frontend]
  ciMo[CI_Mobile]
  ciCs[CI_CustomerSpace]
  ciWs[CI_Website]
  cdBe[CD_Backend]
  cdFe[CD_Frontend]
  cdMo[CD_Mobile]
  cdCsWeb[CD_CustomerSpace_Web]
  cdCsApk[CD_CustomerSpace_APK]
  cdWs[CD_Website]
  play[Play_internal]
  pushOrPr --> detect
  detect --> ciBe
  detect --> ciFe
  detect --> ciMo
  detect --> ciCs
  detect --> ciWs
  ciBe -->|success_main_ou_prod| cdBe
  ciFe -->|success_main_ou_prod| cdFe
  ciMo -->|success_main_ou_prod| cdMo
  ciCs -->|success_main_ou_prod| cdCsWeb
  ciCs -->|success_main_ou_prod| cdCsApk
  ciWs -->|success_main_ou_prod| cdWs
  cdCsApk -->|APK_prod_success| play
```

## Cible

Chaque stack a son CI. Un changement frontend lance uniquement le CI frontend ; si ce CI réussit sur `main` / `prod/**`, le CD frontend déploie **seulement** l’image frontend (le backend en place reste). Le promote frontend promeut uniquement l’image frontend de TEST vers PROD.

**Customer-space est le cas à deux CD.** Après un CI customer-space réussi, deux workflows CD partent **en parallèle**, sans s’attendre :
- **CD Customer Space Web** : image GHCR + déploiement `clients-test` / `clients`.
- **CD Customer Space APK** : APK signé publié sur MinIO (TEST ou PROD).

L’échec du web n’empêche pas l’APK, et l’échec de l’APK n’empêche pas le web. Chaque CD a son propre promote TEST → PROD. Play Store reste un workflow séparé, déclenché seulement après succès du **CD APK prod**.

Un CI en échec ou sauté **ne** déclenche **pas** ses CD. Les autres stacks du même commit continuent.

## 1. Pré-analyse des chemins

Nouveau workflow [`ci-detect.yml`](.github/workflows/ci-detect.yml) (job unique, checkout + script, quelques secondes) :

- **PR** : diff vs base de la PR (`dorny/paths-filter` ou `git diff`).
- **Push** : fenêtre `dernier succès du CI de cette stack .. HEAD`, via [`.github/scripts/detect-path-changes-since-last-success.sh`](.github/scripts/detect-path-changes-since-last-success.sh) (évite qu’un CI rouge suivi d’un fix hors chemin saute le rebuild).
- Sorties booléennes : `backend`, `frontend`, `mobile`, `customer_space`, `website`, plus `deploy_admin`, `deploy_customer_space`, `deploy_website`.

Carte des chemins (à figer dans le detect) :

- **backend** : `backend/**`, scripts CI backend, `flyway-guard` déjà autonome.
- **frontend** : `frontend/**`, `user-guide/**`.
- **mobile** : `mobile/**`, configs Android / Gradle mobile, workflow CI/APK mobile.
- **customer-space** : liste actuelle de [`ci-customer-space.yml`](.github/workflows/ci-customer-space.yml).
- **website** : `website/**`, `deploy/deploy-website.sh`.
- **deploy admin** : `deploy/deploy.sh`, compose test/prod admin, `pre-deploy.sh` — pas de rebuild image, CD admin avec `-fu`.

Déclenchement des CI : le detect fait `gh workflow run` (`workflow_dispatch`) **uniquement** pour les stacks touchées. Les CI n’écoutent plus `push`/`pull_request` en direct, pour éviter les doubles runs. `GITHUB_TOKEN` peut déclencher `workflow_dispatch`.

Les CI restent aussi lançables à la main (`workflow_dispatch`) avec `sha` + `ref`.

Inclure `migration-develop` (et `develop`, `release/**`) dans le detect : CI sur PR **et** push, sans CD.

[`gitleaks.yml`](.github/workflows/gitleaks.yml) et [`flyway-guard.yml`](.github/workflows/flyway-guard.yml) restent des gardes transverses (déjà filtrés par chemins pour Flyway). Ajouter `migration-develop` au push gitleaks si besoin d’alignement.

## 2. Un CI par stack

Remplacer le monolithe `ci.yml` par :

- [`ci-backend.yml`](.github/workflows/ci-backend.yml) : `mvn verify` + JaCoCo sur push ; tests Modulith sélectifs sur PR ([`resolve-backend-test-filter.py`](.github/scripts/resolve-backend-test-filter.py)) ; image `ghcr.io/<repo>-backend:<sha>` poussée seulement hors PR.
- [`ci-frontend.yml`](.github/workflows/ci-frontend.yml) : gardes architecture / lazy-loading / tokens, Vitest, sync `user-guide/site`, image frontend.
- [`ci-website.yml`](.github/workflows/ci-website.yml) : image website.
- [`ci-mobile.yml`](.github/workflows/ci-mobile.yml) : conserver tests + APK debug ; déclenché par le detect.
- [`ci-customer-space.yml`](.github/workflows/ci-customer-space.yml) : idem.

Chaque CI a un job final `ci-success` qui n’est vert que si le build de **cette** stack a réussi. C’est ce workflow que le CD écoute (`workflow_run`, `conclusion == success`).

Noms stables pour `workflow_run` :

- `ELYKIA CI Backend` → `ELYKIA CD Backend`
- `ELYKIA CI Frontend` → `ELYKIA CD Frontend`
- `ELYKIA CI Mobile` → `ELYKIA CD Mobile`
- `ELYKIA CI Customer Space` → `ELYKIA CD Customer Space Web` **et** `ELYKIA CD Customer Space APK` (deux `workflow_run` indépendants)
- `ELYKIA CI Website` → `ELYKIA CD Website`

Supprimer le deploy gate commun de `ci.yml`. Retirer `ci.yml` / `cd.yml` une fois les nouveaux fichiers en place (les anciens noms ne doivent plus être écoutés).

## 3. Un CD par stack, lié au CI et au promote

CD automatique seulement si :

- le CI de **cette** stack a `conclusion == success` ;
- la branche est `main` (TEST) ou `prod/**` (PROD) ;
- le job de build de la stack a bien tourné (pas un workflow vert parce que tout a été skippé — le detect ne lance pas le CI dans ce cas).

Comportement par stack :

- **Backend** : [`deploy.sh`](deploy/deploy.sh) met à jour `BACKEND_IMAGE`, recrée le service `backend`, healthcheck + rollback backend. Frontend lu depuis `/opt/elykia/<env>/.env`.
- **Frontend** : met à jour `FRONTEND_IMAGE`, recrée `frontend` seulement (`compose up -d --no-deps frontend`). Pas d’attente health backend si l’image backend n’a pas changé.
- **Website** : [`deploy-website.sh`](deploy/deploy-website.sh) uniquement.
- **Customer-space Web** : nouveau [`cd-customer-space-web.yml`](.github/workflows/cd-customer-space-web.yml). Écoute uniquement `ELYKIA CI Customer Space`. Construit / réutilise l’image `ghcr.io/<repo>-customer-space:<sha>`, puis [`deploy-customer-space.sh`](deploy/deploy-customer-space.sh). N’attend ni le CD admin, ni le CD APK.
- **Customer-space APK** : [`cd-customer-space-apk.yml`](.github/workflows/cd-customer-space-apk.yml) (extrait de [`build-customer-space-apk.yml`](.github/workflows/build-customer-space-apk.yml)). Écoute uniquement `ELYKIA CI Customer Space`. APK signé + MinIO. N’attend ni le CD admin, ni le CD web. [`publish-customer-space-play.yml`](.github/workflows/publish-customer-space-play.yml) écoute ce CD APK, job prod réussi.
- **Mobile** : APK release MinIO (reprendre [`build-mobile-apk.yml`](.github/workflows/build-mobile-apk.yml)), déclenché uniquement par le CI mobile réussi. Plus d’attente du CD admin.

**Promote** (`workflow_dispatch`) **dans chaque CD** :

- Frontend : lit `FRONTEND_IMAGE` de TEST, déploie cette image en PROD, laisse le backend PROD en place.
- Backend : idem pour `BACKEND_IMAGE`.
- Website : promote de l’image site TEST → PROD.
- Customer-space Web : promote de l’image web TEST → PROD, sans reconstruire l’APK.
- Customer-space APK : promote de l’APK (rebuild prod depuis le SHA TEST), sans redéployer le web.
- Mobile APK : promote de l’APK seulement.
- `stop_test_after_promote` : uniquement sur un dispatch explicite « arrêter TEST », plus après un promote d’une seule stack (sinon un promote frontend couperait tout TEST).

**Verrou serveur** : frontend et backend partagent le compose `elykia-<env>`. Ajouter un `flock` dans `deploy.sh` et une `concurrency` GitHub `elykia-admin-<env>` (`cancel-in-progress: false`) pour sérialiser les deux CD admin. Customer-space et website ont leurs propres groupes.

**`deploy/` seul** : le detect marque `deploy_admin` ; un job CD admin « infra » relit les images déjà en TEST/PROD et relance `deploy.sh -fu` sans rebuild.

Adapter [`rollback.sh`](deploy/rollback.sh) et les fichiers de release pour un déploiement mono-composant (toujours enregistrer les deux images, dont celle inchangée lue dans `.env`).

[`e2e.yml`](.github/workflows/e2e.yml) : se déclencher après CD frontend **ou** CD backend TEST réussi (plus après l’ancien CD unique).

[`deploy-website.yml`](.github/workflows/deploy-website.yml) : le rattacher au promote / dispatch du CD website, ou le laisser en secours manuel documenté.

[`deploy-migration-v4-test.yml`](.github/workflows/deploy-migration-v4-test.yml) : hors périmètre (branche morte `migration-v4`).

## 4. Accélérer tous les pipelines

Gains prévus, sans baisser les seuils JaCoCo / tokens / architecture :

- Detect unique au lieu de 3 checkouts `fetch-depth: 0` + pagination API par workflow.
- `concurrency` CI par stack+ref, `cancel-in-progress: true` sur PR.
- Checkout `fetch-depth: 1` dans les jobs de build ; historique complet seulement dans le detect push.
- Cache Docker Buildx `type=gha` (absent aujourd’hui) sur frontend, backend, website, customer-space web.
- Frontend : produire `dist/` une fois dans le CI, image nginx qui **copie** le dist (plus de `npm ci` + `ng build` dans le Dockerfile). Aujourd’hui [`frontend/Dockerfile`](frontend/Dockerfile) rebuild tout.
- Backend : `mvn -T 1C` ; sur PR, pas de Docker sauf Dockerfile / entrypoint ; conserver le JAR déjà produit par `verify` pour l’image.
- Customer-space : un seul `npm ci` utile par job ; cache Playwright ; éviter de rejouer l’E2E complet et le smoke sur deux runners si le smoke suffit au job APK debug.
- Mobile : cache navigateurs Playwright ; garder [`.github/actions/setup-gradle-resilient`](.github/actions/setup-gradle-resilient) + [`gradle-with-retry.sh`](.github/scripts/gradle-with-retry.sh).
- CD : l’image à déployer est `<sha>` du CI qui vient de réussir. Fin de la marche GHCR sur 100 commits.
- Runners Playwright / Android : `ubuntu-24.04`. Remplacer `apt-get install jq` par `gh` déjà présent.
- Skip Docker sur PR (build+push seulement après merge), comme le backend PR actuel.

## 5. Docs et mémoire

- [`docs/CHANGELOG.md`](docs/CHANGELOG.md) section Docs & Infra.
- [`memory-bank/techContext.md`](memory-bank/techContext.md), [`activeContext.md`](memory-bank/activeContext.md), [`progress.md`](memory-bank/progress.md).
- [`README-DEPLOY.md`](README-DEPLOY.md) et [`deploy/EXPLOITATION.md`](deploy/EXPLOITATION.md) : nouveaux noms de workflows, promote par livrable, `deploy.sh` mono-service, customer-space web et APK découplés.
- Pas de guide utilisateur (infra).
- Après merge : recaler les checks requis GitHub (anciens « ELYKIA CI Pipeline » / « Deploy gate ») vers les 5 CI. À faire côté dépôt, hors code.

## Ordre d’exécution

1. Detect + carte des chemins + dispatch.
2. Extraire les 5 CI ; brancher `migration-develop`.
3. `deploy.sh` mono-service + flock.
4. CD + promote par livrable (dont **deux** CD customer-space : web et APK, en parallèle après le même CI) ; recâbler E2E et Play.
5. Caches, dist frontend, concurrence, résolution d’image par SHA.
6. Retirer `ci.yml` / `cd.yml` ; docs + changelog + memory-bank.
