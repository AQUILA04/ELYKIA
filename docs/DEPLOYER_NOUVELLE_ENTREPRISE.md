# Déployer ELYKIA pour une nouvelle entreprise (Charte sans code)

Ce guide explique comment configurer l'identité visuelle complète d'une nouvelle entreprise dans ELYKIA **sans modifier le code source**, depuis **Administration › Entreprise & Charte** (`/administration/entreprise`, rôle `ROLE_ADMIN`).

## 1. Identité de l'entreprise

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
