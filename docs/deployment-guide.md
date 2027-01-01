# Deployment Guide

## Infrastructure Overview
The ELYKIA application is containerized using Docker and orchestrated via Docker Compose for local/staging environments.

## Docker Configuration

### Backend
*   **Dockerfile:** `backend/Dockerfile`
*   **Base Image:** `eclipse-temurin:17-jdk-alpine`
*   **Exposed Port:** 8080

### Frontend
*   **Dockerfile:** `frontend/Dockerfile`
*   **Base Image:** `nginx:alpine`
*   **Exposed Port:** 80

### Mobile
*   Mobile apps are built as native binaries (APK/AAB for Android, IPA for iOS) and distributed via app stores or direct installation.

## Deployment Steps (Docker Compose)

1.  **Build and Start Services:**
    ```bash
    docker-compose up -d --build
    ```

2.  **Verify Services:**
    *   Backend: `http://localhost:8080/api/v1/actuator/health`
    *   Frontend: `http://localhost:80`

## CI/CD Pipeline
*   **GitHub Actions:** `.github/workflows/` (if present) handles automated testing and building.

## Recette sur TEST (`migration-v4`)

Un push sur `migration-v4` lance `deploy-migration-v4-test.yml`. Il construit depuis cette branche puis déploie sur TEST le serveur, le web d'administration et l'espace client web, et enfin construit les APK de test mobile et espace client (artefacts du workflow, et dépôts de versions de TEST dans MinIO). Aucune étape ne vise la production.

Les scripts présents sur le serveur viennent de `main`. Le workflow dépose ceux de la branche dans `<TEST_DEPLOY_PATH>/deploy-recette` et s'en sert. `pre-deploy.sh` génère la clé de signature `SECURITY_OAUTH2_JWK_PRIVATE_KEY_PEM` si elle manque dans le `.env`, choisit l'image PostgreSQL avec pgvector et sauvegarde la base.

Les bases de TEST et de production sont au niveau `V063` de `main` : aucune action Flyway n'est à faire. Un retour arrière automatique remet l'ancienne image mais ne défait pas les migrations.

Au premier démarrage, le serveur recalcule la part société et les soldes des membres de tontine à partir des cotisations enregistrées (bascule V3). Les écritures de tontine sont refusées pendant ce calcul : attendre la ligne `Migration allocation tontine terminée` de chaque session avant d'ouvrir l'application, et comparer les soldes avec ceux d'avant.

Les parts société saisies ou validées par un utilisateur ne changent pas. Les parts jamais revues (`AUTO`) suivent la règle V3. Les parts par ligne de cotisation sont recalculées pour tous les membres : les totaux de part société par commercial changent.

Pendant la recette : un push sur `main` redéploie sur TEST le serveur et le web de `main`. L'éviter, ou relancer ensuite le workflow sur `migration-v4`.

## Réalignement Flyway V063 (bases locales de développement de la refonte)

La production a reçu `V063__reopen_tontine_session_2026_for_delivery`. Le `V063` de la refonte (stock commercial continu) est devenu `V063_1`.
TEST et la production n'ont rien à faire. Une base qui avait déjà appliqué l'ancien `V063` de la refonte refuse de démarrer ; au choix, la recréer, ou :

1. Exécuter sur cette base :
   ```sql
   UPDATE flyway_schema_history
   SET version = '063.1', script = 'V063_1__commercial_stock_continuous_model.sql'
   WHERE version = '063' AND script = 'V063__commercial_stock_continuous_model.sql';
   ```
2. Démarrer le backend **une seule fois** avec `SPRING_FLYWAY_OUT_OF_ORDER=true` (le correctif de production s'applique alors : les sessions tontine de 2026 repassent à `CLOSED`).
3. Retirer la variable.
