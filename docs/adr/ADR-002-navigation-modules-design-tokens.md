# ADR-002 : Navigation par modules métier et design system à tokens (`--ely-*`)

- **Statut :** Accepté
- **Date :** 2026-11-28
- **Branche :** `migration/navigation-modules-design-tokens`
- **Plan de référence :** `.cursor/plans/navigation_modules_design_tokens.plan.md`

## Contexte

L'interface d'administration ELYKIA présentait jusqu'à 26 entrées de premier niveau dans un menu latéral HTML statique (`sidebar.component.html`), avec ~3 500 couleurs hexadécimales et ~600 déclarations `font-family` codées en dur. Déployer ELYKIA pour une nouvelle entreprise imposait encore des modifications de code.

## Décisions

1. **Coque à trois zones** (`UI_NAVIGATION_V2`, désactivée par défaut et activée après recette via le paramètre applicatif ; surcharge locale `elykia-ui-navigation-override` pour tester sur un poste) :
   - Barre des modules à gauche (`ModuleRailComponent`, 92 px, bandeau horizontal < 760 px)
   - Contenu central (`Topbar` avec fil d'Ariane + recherche globale + `router-outlet`, max-width 1320 px)
   - Menu des fonctionnalités du module actif à droite (`ModuleMenuComponent`, 256 px, masqué sur l'Accueil)
2. **Registre unique des 8 modules** (`frontend/src/app/core/navigation/app-modules.registry.ts`) :
   - Source de vérité unique des modules, sections, fonctionnalités, icônes, routes et permissions `ROLE_*`.
   - Les URLs existantes restent inchangées ; seuls s'ajoutent `/modules` (portail d'accueil) et `/modules/:moduleId` (tableaux de bord par module).
   - Un test Vitest (`navigation.service.spec.ts`) garantit que 100 % des routes de `app.routes.ts` appartiennent à un module ou à la liste explicite hors module.
   - Vocabulaire UI strict : dire **module** et **fonctionnalités**, jamais « domaine ».
3. **Design system à 3 niveaux de tokens** :
   - Niveau 1 (primitives configurables en base `company_profile`, `V055`) : 6 couleurs, `font_sans` (`INTER`, `PLUS_JAKARTA_SANS`, `ROBOTO`), `font_mono` (`DM_MONO`, `ROBOTO_MONO`), `radius_preset` (`SHARP`, `DEFAULT`, `ROUNDED`), logo principal et logo carré (`logo_mark_*`).
   - Validation WCAG 2.1 (contraste ≥ 4,5:1) côté domaine (`ColorContrastValidator`) et en direct dans l'écran Charte avant enregistrement.
   - Niveau 2 (tokens sémantiques `--ely-*` dans `frontend/src/styles/_tokens.scss`, dérivés par `buildBrandCssVariables`) ; les `--brand-*` et `--elyk-*` (espace client) restent synchronisés en alias.
   - Niveau 3 (`shared/ui` standalone) : 0 hexadécimal ni `font-family` littéral, vérifié en CI par `.github/scripts/check-frontend-design-tokens.py` (mode cliquet sur `.github/design-tokens-baseline.json`).
4. **Agrégateur backend respectueux de Spring Modulith** :
   - Ports SPI `AttentionPointProvider` et `FeatureBadgeProvider` dans `shared` (`OPEN`).
   - Agrégateur caché par `(utilisateur, agence)` dans `bootstrap` (`GET /api/v1/navigation/attention` et `/badges`).
   - Endpoints `GET /api/v1/<module>/dashboard?period=` dans chaque module métier sans aucune nouvelle dépendance inter-modules (`ModularityTests` vert).
5. **Palette par défaut alignée sur `#0a2472`** :
   - La migration `V055` met à jour uniquement les lignes ayant encore l'ancien défaut `#003366`, préservant toute charte personnalisée.
6. **Arbitrages de rangement** :
   - Configuration Mobile Money → **Clients & Services en ligne**.
   - Frais de retrait → **Finance & Caisse**.
   - Mode sombre : hors périmètre v1 (les tokens `--ely-*` le rendent activable sans refonte ultérieure).
