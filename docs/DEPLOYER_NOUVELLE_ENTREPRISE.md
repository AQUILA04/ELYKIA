# Déployer ELYKIA pour une nouvelle entreprise

Une entreprise = une installation (stack Docker + base Postgres + profil entreprise). Les agences restent des sites internes. On ne fork pas le dépôt.

Le pack d'identité vit dans `deploy/companies/<slug>/company.json`. Le pack livré est `amenouveve-yaveh`. Il fixe le nom launcher des APK, les domaines, l'e-mail support, les packs d'icônes, les couleurs de départ et les visuels de l’espace client (`customerSpace` : carrousel, cartes marketing, horaires d’aide). Au premier démarrage, si `COMPANY_SLUG` désigne ce pack et que **Entreprise & Charte** a encore la palette ELYKIA non personnalisée, le backend applique les couleurs du pack. Une charte déjà personnalisée n’est jamais écrasée. **Réinitialiser la charte** restaure les couleurs du pack, pas le navy ELYKIA. Les visuels sont copiés dans le build web de l’espace client selon `COMPANY_SLUG`. La charte (couleurs, logos, textes d’écran) se règle ensuite sans code depuis **Administration › Entreprise & Charte**.

## 0. Pack, licence, DNS, APK, site, guide

1. Copier `deploy/companies/amenouveve-yaveh/` vers `deploy/companies/<slug>/` et adapter `company.json` (`slug`, `companyName`, `shortName`, `apkLabelCustomer`, `apkLabelMobile`, domaines, `licenceSociety`).
2. Déposer les icônes launcher (densités `mipmap-*`) dans les dossiers indiqués par `customerIcons` et `mobileIcons`, ou réutiliser les packs existants le temps de la recette.
3. Licence : `security.licence.prod.society` (et la ligne `deployment.society_name` à la première activation) doit reprendre `licenceSociety`. Le profil `company_profile.company_name` porte le même nom officiel.
4. DNS et Traefik : `APP_HOSTNAME`, `CUSTOMER_SPACE_HOSTNAME`, site vitrine, CORS `SECURITY_ALLOWED_ORIGINS`. Variables déjà lues par les compose (`deploy/docker-compose.*.yml`, `deploy/docker-compose.customer-space-*.yml`, `deploy/deploy.sh`).
5. Secrets GitHub de l'environnement (test / prod) : `TEST_API_URL` / `PROD_API_URL`, MinIO, keystore Android, Firebase. Tant que l'`applicationId` reste `com.optimize.elykia.customer` et `com.optimize.elykia`, un projet Firebase commun suffit. Variable `COMPANY_SLUG` (défaut `amenouveve-yaveh`) sur les CD APK.
6. APK MinIO (hors Play) : `{slug}-customer-{test|prod}-v{version}.apk` et `{slug}-mobile-{test|prod}-v{version}.apk`. Le manifest du canal porte la clé objet ; le téléphone télécharge ce fichier. Buckets inchangés (`elykia-customer-space-releases[-test]`, `elykia-mobile-releases[-test]`).
7. Site : `ELYKIA_API_BASE`, `CUSTOMER_SPACE_URL`, `COMPANY_NAME` injectés au démarrage du conteneur (`website/docker-entrypoint.sh`).
8. Guide : `python user-guide/apply_company_name.py` puis `python user-guide/generate_rag_index.py` et `python -m mkdocs build -f user-guide/.generated/mkdocs.yml -d ../../frontend/src/user-guide`. Le nom par défaut est celui du pack Amenouveve.

Le CD lit le pack via `.github/scripts/load-company-pack.py` et applique le nom launcher avant `cap add` (`.github/scripts/apply-company-android-identity.sh`).

## 1. Identité de l'entreprise (charte sans code)

Renseigner dans la carte **Informations de l'entreprise** :

- **Nom officiel** (`companyName`) : affiché dans l'en-tête, les tableaux de bord et les exports PDF.
- **Nom court** (`shortName`) : utilisé comme titre d'onglet navigateur et source du monogramme (2 initiales) si aucun logo carré n'est téléversé.
- **Slogan / Sous-titre** (`tagline`) : affiché sur l'écran de connexion.
- **Coordonnées** (`address`, `phone`, `email`, `website`, `taxId`) : injectées automatiquement dans les en-têtes et pieds de page des documents PDF.

## 2. Palette de couleurs & Contrôle WCAG

Configurer les 6 primitives (ou choisir un thème prédéfini) :

| Champ | Rôle | Défaut ELYKIA |
|---|---|---|
| Couleur primaire | Boutons principaux, titres, lien actif, en-têtes PDF | `#0a2472` |
| Couleur secondaire | Accents, KPIs secondaires, graphiques | `#1565c0` |
| Couleur d'accent | Badges et mises en valeur positives | `#00c2a8` |
| Fond de la navigation | Fond de la barre des modules et du menu du module | `#ffffff` |
| Texte de la navigation | Libellés et icônes de la navigation | `#0d1b3e` |
| Fond des pages | Arrière-plan général de l'espace de travail | `#f2f5fc` |

> **Garde-fou d'accessibilité (WCAG 2.1 AA) :** le contraste entre la couleur primaire et le blanc, ainsi qu'entre le texte de navigation et son fond, doit être **≥ 4,5:1**. L'écran affiche une alerte en direct avant l'enregistrement et le backend rejette toute palette illisible.

## 3. Polices & Arrondis

- **Police d'interface** (`fontSans`) : `Inter` (défaut), `Plus Jakarta Sans` ou `Roboto`. Auto-hébergée (`frontend/src/assets/fonts/`), sans dépendance externe.
- **Police des chiffres** (`fontMono`) : `DM Mono` (défaut) ou `Roboto Mono` (chiffres tabulaires dans les tableaux et montants).
- **Style d'arrondis** (`radiusPreset`) : `SHARP` (4/6/10 px), `DEFAULT` (8/12/16 px) ou `ROUNDED` (12/16/22 px).

## 4. Logos

- **Logo principal** (`POST /api/v1/admin/company/logo`) : affiché sur l'écran de connexion, les exports PDF (PNG, JPEG ou SVG) et l'espace client. Formats autorisés : PNG, JPEG, WEBP, SVG sain (max 2 Mo).
- **Logo carré 48 × 48 px** (`POST /api/v1/admin/company/logo-mark`) : affiché en haut de la barre des modules. En son absence, un monogramme aux initiales du nom court est généré automatiquement.

## 5. Propagation automatique

Chaque enregistrement incrémente `theme_version` :
- Les caches serveur Caffeine (`company-profile`, `company-logo`, `company-logo-mark`) sont invalidés immédiatement.
- Les clients web (Admin et Espace Client) revalident leur cache `localStorage` par `ETag` HTTP et synchronisent les onglets ouverts via l'événement `storage`.
- Les exports PDF consomment instantanément les nouvelles couleurs, polices et logo via `PdfBrandProfileProvider`.
