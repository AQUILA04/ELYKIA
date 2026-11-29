# Plan : navigation par modules métier et design system à tokens (frontend admin)

Statut : **implémenté (2026-11-28) — Backend `2.18.0`, Frontend `3.6.0`, Customer-space `0.19.1`.**
Maquettes de référence : canevas « Elykia — Navigation par modules » (accueil, module Ventes, module Stock, fonctionnalité Retards, correspondance), versionné dans `docs/maquettes/navigation-modules/` avec ses captures.
Règles d'implémentation pour les agents : skill `frontend-module-ui-migration` (`.cursor/skills/` et `.agents/skills/`).

## 1. Objectifs

1. **Navigation.** Remplacer le menu latéral unique (jusqu'à 26 entrées de premier niveau) par trois zones :
   - à gauche, la liste des **modules** ;
   - au centre, le contenu ;
   - à droite, les **fonctionnalités** du module ouvert.

   Chaque module ouvre un tableau de bord dont les indicateurs dépendent des permissions de l'utilisateur.
2. **Design system à tokens.** Aucune couleur, police ou arrondi de marque ne doit être codé en dur. Déployer Elykia pour une autre entreprise doit se faire en configurant **Administration › Entreprise & Charte**, sans toucher au code.
3. **Vocabulaire.** « Domaine » reste un terme du code (DDD). L'interface dit **module** et **fonctionnalités**.

Hors périmètre de ce plan : l'app mobile terrain. L'espace client n'est repris qu'en phase 6, pour adopter les mêmes noms de tokens.

## 2. État des lieux (vérifié dans le code)

### 2.1 Ce qui existe déjà dans `company`

| Élément | Où | Constat |
|---|---|---|
| Profil entreprise singleton | `company/domain/CompanyProfile.java`, `V062__company_profile_branding.sql` | Noms (`company_name`, `short_name`, `tagline`), coordonnées, **6 couleurs** (`primary`, `secondary`, `accent`, `sidebar_bg`, `sidebar_text`, `background`), logo `BYTEA`, `theme_version` |
| API | `CompanyPublicController` (`/api/public/company/**`, `ETag`/`304`), `CompanyAdminController` (`ROLE_ADMIN`) | Bonne base, cache Caffeine |
| Application au front | `core/services/company-branding.service.ts` + `core/utils/color-palette.util.ts` (`buildBrandCssVariables`) | Dérive une gamme (`-dark`, `-pale`, `-xpale`, `-rgb`, sidebar actif/survol, contraste) et l'écrit en variables `--brand-*` sur `:root`. Cache `localStorage`, synchro entre onglets, aperçu (`preview` / `revertPreview`) |
| PDF | `CompanyPdfBrandProfileProvider` → `shared.pdf.PdfBrandProfileProvider` | Les PDF lisent déjà la charte |
| Espace client | `CustomerBrandingService` (`--elyk-*`) | Même source, **autres noms de variables** |

### 2.2 Ce qui empêche aujourd'hui de changer de marque sans code

- **436** occurrences de `#003366` et environ **3 190** couleurs hexadécimales dans les `.scss` de `frontend/src/app`. Les variables `--brand-*` ne sont utilisées qu'environ 400 fois.
- La valeur par défaut `#003366` est la **couleur historique**. Le skill `elykia-pdf-style` fixe la marine de référence à **`#0a2472`**, avec sa palette (`#e8edf8`, `#f2f5fc`, accent `#1565c0`, texte `#0d1b3e`, bordure `#e2e8f0`).
- Les polices sont figées dans le code : `Plus Jakarta Sans` dans `styles.scss`, `Inter` et `DM Mono` dans `_report-v2.scss`, soit environ 600 déclarations `font-family`.
- **Aucun token sémantique** pour les statuts (retard, surplus, à jour), les surfaces, les bordures, les arrondis ou les ombres. Chaque page les recopie.
- Le menu est écrit en HTML dans `layout/sidebar/sidebar.component.html` (711 lignes, permissions `*ngxPermissionsOnly` en dur). Aucune structure de données ne décrit les modules.

## 3. Architecture cible

### 3.1 Tokens en trois niveaux

```
Niveau 1 · Primitives de marque   (configurables, stockées dans company_profile)
   └─ --brand-primary, --brand-secondary, --brand-accent, --brand-bg,
      --brand-font-sans, --brand-font-mono, --brand-radius-base, logo, nom
Niveau 2 · Tokens sémantiques      (calculés par buildBrandCssVariables, jamais saisis)
   └─ --ely-color-*, --ely-text-*, --ely-surface-*, --ely-border-*,
      --ely-status-*, --ely-radius-*, --ely-shadow-*, --ely-nav-*
Niveau 3 · Composants              (shared/ui, consomment UNIQUEMENT le niveau 2)
   └─ ely-page-header, ely-kpi-card, ely-attention-list, ely-segmented,
      ely-data-table, ely-pill, ely-panel, ely-module-rail, ely-module-menu
```

Règle : **une page ne lit que des tokens `--ely-*` ou des composants `shared/ui`.** Seul `color-palette.util.ts` connaît les primitives `--brand-*`. Les `--brand-*` existantes restent en place, comme alias, le temps de la migration (phase 5).

### 3.2 Tokens sémantiques (niveau 2)

Leurs valeurs par défaut reprennent la palette du skill PDF et le style rapport v2.

| Token | Dérivé de | Défaut |
|---|---|---|
| `--ely-color-primary` / `-hover` / `-subtle` / `-surface` | `primary` (assombri / éclairci) | `#0a2472` / `#071a55` / `#e8edf8` / `#f2f5fc` |
| `--ely-color-on-primary` | contraste calculé | `#ffffff` |
| `--ely-color-accent` | `secondary` | `#1565c0` |
| `--ely-text` / `-muted` / `-subtle` | fixe, mélangé à `primary` | `#0d1b3e` / `#4a5568` / `#64748b` |
| `--ely-surface-page` / `-card` | `background` / blanc | `#f2f5fc` / `#ffffff` |
| `--ely-border` / `-strong` | fixe | `#e2e8f0` / `#cbd5e1` |
| `--ely-status-late` / `-late-bg` | fixe (sens métier) | `#b54800` / `#fff3e6` |
| `--ely-status-warn` / `-warn-bg` | fixe | `#92600a` / `#fff8e1` |
| `--ely-status-ok` / `-ok-bg` | fixe | `#2e7d32` / `#e8f5e9` |
| `--ely-status-info` / `-info-bg` | `primary` | `#0a2472` / `#f2f5fc` |
| `--ely-font-sans` / `-mono` | `font_sans` / `font_mono` | `Inter` / `DM Mono` |
| `--ely-radius-sm` / `-md` / `-lg` | `radius_preset` | `8px` / `12px` / `16px` |
| `--ely-shadow-sm` / `-md` | `primary` en rgb | `0 1px 3px rgba(primary, .08)` |
| `--ely-nav-bg` / `-text` / `-active-bg` / `-active-text` / `-hover-bg` | `sidebar_bg`, `sidebar_text`, `primary` | blanc / `#0d1b3e` / `primary` / contraste / `-subtle` |

Les couleurs de statut **ne sont pas configurables** dans la v1 : elles portent un sens métier (retard, écart) et doivent rester lisibles. Elles sont tout de même exposées en tokens, pour pouvoir les ouvrir plus tard sans refonte.

### 3.3 Extensions du profil entreprise (backend `company`)

Migration Flyway `V071__company_profile_design_tokens.sql`, à renuméroter selon la dernière migration au moment de la PR :

| Colonne | Type | Rôle |
|---|---|---|
| `font_sans` | `VARCHAR(40)`, liste fermée | Police de texte (`INTER`, `PLUS_JAKARTA_SANS`, `ROBOTO`) |
| `font_mono` | `VARCHAR(40)`, liste fermée | Police des chiffres (`DM_MONO`, `ROBOTO_MONO`) |
| `radius_preset` | `VARCHAR(20)` | `SHARP` / `DEFAULT` / `ROUNDED` |
| `logo_mark_data`, `logo_mark_content_type` | `BYTEA`, `VARCHAR(80)` | Logo carré pour la barre des modules (48 px). Repli : initiales de `short_name` |

- Validation côté domaine :
  - couleurs au format `#rrggbb` ;
  - **contraste ≥ 4,5:1** entre `primary` et le blanc, et entre le texte de navigation et son fond ;
  - polices limitées à la liste fermée.

  Un refus renvoie un message clair, et l'écran Charte l'affiche avant l'enregistrement.
- Les polices de la charte sont déclarées dans `frontend/src/assets/fonts/` et chargées à la demande. Elles sont servies par Google Fonts (déjà autorisé par `index.html`) ; l’auto-hébergement via `@fontsource` reste à faire quand le registre npm sera accessible depuis le poste de build.
- `theme_version` est incrémenté à chaque changement. Le cache `ETag` existant suffit.
- **Défaut `#003366` → `#0a2472`** : la migration ne met à jour que les lignes qui ont encore l'ancien défaut exact (`WHERE primary_color = '#003366'`). Une entreprise qui a personnalisé sa couleur n'est pas touchée. *Décision à confirmer (§ 8).*
- Le DTO public `CompanyProfileDto` expose les nouveaux champs. L'espace client et les PDF peuvent les lire.

### 3.4 Registre des modules (source unique de la navigation)

Nouveau fichier `frontend/src/app/core/navigation/app-modules.registry.ts`. Il est typé et ne contient que des données, sans dépendance vers `@features` (règle 6 de `check-frontend-architecture.py`) :

```ts
export interface AppFeatureLink {
  id: string;                  // 'ventes.retards'
  label: string;               // 'Retards'
  icon: string;                // nom Material Symbols
  route: string;               // URL actuelle, inchangée : '/credit/late'
  permissions: string[];       // ex. ['ROLE_CONSULT_CREDIT']
  badgeKey?: string;           // compteur fourni par le backend (§ 3.6)
}
export interface AppModule {
  id: 'ventes' | 'tontine' | 'clients' | 'stock' | 'finance' | 'equipe' | 'pilotage' | 'admin';
  label: string; shortLabel: string; icon: string; description: string;
  routePrefixes: string[];     // '/credit', '/debts', '/carnet-ecarts'… pour savoir quel module est ouvert
  sections: { title: string; items: AppFeatureLink[] }[];
}
```

- Le registre reprend la table de correspondance des maquettes (menu actuel → 8 modules).
- `NavigationService` (dans `core`) filtre les modules et les fonctionnalités avec `NgxPermissionsService`. Un module sans fonctionnalité visible disparaît.
- Le même registre alimente la barre des modules, le menu de droite, les cartes de l'accueil, le fil d'Ariane (`BreadcrumbService`) et, plus tard, la recherche globale.
- **Les URL existantes ne changent pas** (favoris, liens des notifications, deep links des PDF). Seuls s'ajoutent les tableaux de bord des modules, sous `/modules/:moduleId` : `/stock` est déjà pris par une fonctionnalité.

### 3.5 Nouvelle coque (`layout/`)

| Composant | Rôle |
|---|---|
| `ModuleRailComponent` (`layout/module-rail/`) | Barre de gauche (92 px) : logo, Accueil, modules visibles. Elykia IA et Guide en bas. Sur téléphone, devient un bandeau horizontal en haut |
| `ModuleMenuComponent` (`layout/module-menu/`) | Menu de droite (256 px) : fonctionnalités du module ouvert, par sections, avec compteurs. Masqué sur l'accueil. Sur téléphone, passe au-dessus du contenu |
| `TopbarComponent` (refonte de `layout/header/`) | Fil d'Ariane, recherche globale, sélecteur d'agence (V069), notifications, menu du compte (mot de passe, sécurité, déconnexion) |
| `MainLayoutComponent` | Grille sur trois colonnes : barre des modules, `router-outlet`, menu du module |

La coque actuelle (`layout/sidebar/`) reste en place derrière un **interrupteur** `ui.navigation.v2`. C'est un paramètre applicatif, réglable dans Configuration › Paramètres, avec une surcharge locale pour les tests. On bascule agence par agence, puis on supprime l'ancien menu (phase 5).

### 3.6 Tableaux de bord des modules et points d'attention

Côté front : `features/module-home/`, en standalone et lazy-loaded, sur la route `/modules/:moduleId`. Chaque module déclare ses **widgets**, chacun avec les permissions qu'il exige : indicateurs, points d'attention, tableau, carte latérale.

Le tableau de bord affiche les widgets autorisés, dans l'ordre prévu par le module. **On s'appuie sur les permissions, pas sur les noms de profils** : un profil sur mesure fonctionne sans code.

Côté backend : le DDD est respecté, chaque module expose ses propres données.

- **Port partagé** dans `shared` (OPEN) : `AttentionPointProvider` et `FeatureBadgeProvider`. Chaque module (`sale`, `carnet`, `commercialstock`, `inventory`, `finance`, `tontine`, `customer`…) les implémente sur son propre modèle de lecture, en appliquant la portée de l'utilisateur (agence, portefeuille).
- **Agrégateur** : `GET /api/v1/navigation/attention` et `GET /api/v1/navigation/badges`. Un seul appel par écran ; cache court (30 à 60 s) par utilisateur et par agence.
- **Indicateurs** : un endpoint `GET /api/v1/<module>/dashboard?period=` par module, dans son propre package `web/`. On réutilise d'abord les requêtes existantes : pilotage des commerciaux, retards, demandes de sortie, stock FIFO.
- Les tests `ModularityTests` doivent rester verts : aucune nouvelle dépendance entre modules, seulement le port de `shared`.

## 4. Découpage en phases et PR

Chaque PR part de `migration-develop`, avec la mise à jour `memory-bank/` et `docs/CHANGELOG.md` dans la même PR.

### Phase 1 : fondations des tokens (aucun changement visible)
- **PR 1.1 (backend).** Migration `V071`, champs `font_sans`, `font_mono`, `radius_preset` et logo carré dans `CompanyProfile`. Validation du contraste, DTO, tests unitaires et web (`CompanyProfileService`, contrôleurs).
- **PR 1.2 (frontend).**
  - Nouveau `src/styles/_tokens.scss` : déclaration de tous les `--ely-*` avec leurs valeurs par défaut.
  - `buildBrandCssVariables` étendu pour produire les `--ely-*`, les `--brand-*` étant conservées en alias.
  - Polices auto-hébergées et chargement selon le profil.
  - Tests Vitest : dérivation, contraste, repli sur les défauts si l'API ne répond pas.
- **PR 1.3 (garde-fou CI).** Script `.github/scripts/check-frontend-design-tokens.py` en mode **cliquet**. Le nombre de couleurs hexadécimales et de `font-family` en dur par dossier `features/*` ne peut que baisser : référence de départ versionnée dans `.github/design-tokens-baseline.json`. Aucun hexadécimal n'est accepté dans `shared/ui/` ni `layout/`.

### Phase 2 : kit d'interface `shared/ui`
- **PR 2.1.** Extraire du style rapport v2 (`shared/report-ui/styles/_report-v2.scss`) des composants standalone qui ne consomment que des `--ely-*` : `ely-page-header`, `ely-kpi-card` (barre de couleur à gauche, valeur en police mono), `ely-attention-list`, `ely-segmented`, `ely-pill`, `ely-panel`, `ely-data-table` (styles), `ely-empty-state`.
- **PR 2.2.** Faire passer la page **Pilotage des commerciaux** (`features/report/pages/report-cockpit`) sur ce kit. Elle sert de preuve de parité visuelle avec captures avant/après.

### Phase 3 : registre et nouvelle coque (derrière l'interrupteur)
- **PR 3.1.** `app-modules.registry.ts` (8 modules, toutes les entrées actuelles, permissions recopiées de `sidebar.component.html`) et `NavigationService`. Tests : un utilisateur ne voit que ce que ses permissions autorisent, pour chacun des profils ADMIN, GESTIONNAIRE, RECOVERY_MANAGER, STOREKEEPER, STOREKEEPER_MANAGER, CASHIER et PROMOTER. Un test vérifie aussi que **chaque route de `app.routes.ts` appartient à un module** (aucune page orpheline).
- **PR 3.2.** `ModuleRailComponent`, `ModuleMenuComponent`, refonte de la `Topbar` et `MainLayoutComponent` sur trois colonnes, derrière `ui.navigation.v2`. Mise en page responsive : bandeau des modules puis menu au-dessus du contenu sur téléphone.
- **PR 3.3.** Page d'accueil (portail des modules et points d'attention, à partir des données existantes), plus l'agrégateur backend des points d'attention et des compteurs (§ 3.6).

### Phase 4 : tableaux de bord, un module par PR
Ordre proposé, selon le volume d'usage :
1. **Ventes & Recouvrement** (`sale`, `carnet`)
2. **Stock & Logistique** (`inventory`, `commercialstock`)
3. **Pilotage & Rapports** (`bi`, `reporting`) : y ranger le pilotage des commerciaux existant
4. **Finance & Caisse** (`finance`)
5. **Tontine** (`tontine`)
6. **Clients & Services en ligne** (`client`, `customer`)
7. **Organisation & Équipe** (`organization`, `recruitment`)
8. **Administration** (`securities`, `company`) : y intégrer l'écran Charte enrichi (polices, arrondis, logo carré, aperçu en direct, alerte de contraste)

Chaque PR contient : l'endpoint backend du module, les widgets front avec leurs permissions, les tests, et une page du guide utilisateur.

### Phase 5 : bascule et nettoyage
- Activer `ui.navigation.v2` par défaut, puis supprimer `layout/sidebar/` et l'interrupteur.
- Faire passer chaque `features/*` sur les tokens, module par module, jusqu'à une référence de **0** couleur en dur hors `_tokens.scss`. Le cliquet de la PR 1.3 empêche tout retour en arrière.
- Supprimer les alias `--brand-*` qui ne sont plus utilisés.

### Phase 6 : alignement des autres surfaces
- **Espace client.** `CustomerBrandingService` produit les mêmes `--ely-*` (les `--elyk-*` deviennent des alias).
- **PDF.** `PdfBrandProfileProvider` lit les nouveaux champs (police, arrondis) en restant dans le cadre du skill `elykia-pdf-style`.
- Ajouter une page « Déployer pour une nouvelle entreprise » dans `docs/`, avec la liste des réglages de la Charte.

## 5. Tests et vérifications

- **Backend.** Tests du domaine `CompanyProfile` (validation, contraste), tests web des contrôleurs, `ModularityTests`, tests des implémentations d'`AttentionPointProvider` par module (portée agence et portefeuille). La migration est validée sur un Postgres 15/16 : les tests tournent en `create-drop`.
- **Frontend.**
  - Vitest : `buildBrandCssVariables`, `NavigationService` (visibilité par permission), couverture des routes par le registre, widgets.
  - Contrôles CI : `check-frontend-architecture.py`, lazy-loading, nouveau cliquet des tokens.
- **Charte.** Un test charge une palette fictive (par exemple primaire `#7a1f2b`) et vérifie qu'aucun écran du kit ne garde de marine. C'est la preuve qu'on peut changer de marque sans code.
- **E2E** (`.github/workflows/e2e.yml`) : parcours Accueil → module → fonctionnalité → retour, pour 2 profils, en version bureau et téléphone.
- **Accessibilité.** Navigation au clavier dans la barre des modules et le menu de droite, `aria-current` sur l'élément actif, contraste 4,5:1 vérifié à l'enregistrement de la charte.

## 6. Documentation à tenir à jour

- `memory-bank/systemPatterns.md` (section Frontend : coque à trois colonnes, registre, tokens), `activeContext.md`, `decisions.md` (décisions du § 8).
- `docs/adr/` : un ADR « Navigation par modules et design tokens ».
- `user-guide/docs/` : nouvelle page « Se repérer : modules et fonctionnalités », captures mises à jour, puis régénération de l'index RAG et de `frontend/src/user-guide/`.
- `docs/CHANGELOG.md` et version de `frontend/package.json` (proposition : `3.6.0` pour les tokens, `4.0.0` pour la bascule de navigation).

## 7. Risques et parades

| Risque | Parade |
|---|---|
| Permissions recopiées à la main dans le registre, avec des oublis | Test de couverture des routes, plus une comparaison automatique avec les permissions de `sidebar.component.html` tant que l'ancien menu existe |
| Coût des appels de compteurs et de points d'attention | Un seul appel agrégé par écran, cache court, calculs sur des modèles de lecture existants |
| Couleurs choisies illisibles par une entreprise | Contrôle de contraste bloquant à l'enregistrement, texte sur fond calculé automatiquement |
| Utilisateurs perdus par la nouvelle navigation | Bascule progressive par paramètre, tour guidé (bouton « Visite guidée » déjà présent sur les rapports), page du guide |
| Migration des ~3 190 couleurs en dur | Pas de grand soir : le cliquet impose la baisse, module par module, au fil des PR de la phase 5 |

## 8. Décisions à valider

1. **Couleur par défaut** : passer de `#003366` à `#0a2472` pour les installations qui n'ont pas personnalisé leur charte ?
2. **URL** : garder les URL actuelles des fonctionnalités (recommandé) et n'ajouter que `/modules/:moduleId` ? Ou préfixer toutes les URL par module, avec des redirections ?
3. **Polices proposées** : Inter / Plus Jakarta Sans / Roboto pour le texte, DM Mono / Roboto Mono pour les chiffres. D'autres choix ?
4. **Arbitrages de rangement** : Mobile Money et Frais de retrait, dans Finance & Caisse ou dans Clients & Services en ligne ?
5. **Mode sombre** : hors périmètre v1 ? Les tokens le permettront plus tard, sans refonte.
6. **Ordre des modules** de la phase 4 : convient-il ?
