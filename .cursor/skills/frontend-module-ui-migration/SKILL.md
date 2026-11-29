---
name: frontend-module-ui-migration
description: >
  Règles de la migration de l'interface admin ELYKIA vers la navigation par modules
  métier (modules à gauche, contenu au centre, fonctionnalités à droite) et vers le
  design system à tokens --ely-* configurable depuis le profil entreprise (module
  company). À appliquer pour toute tâche qui touche la coque (layout/), le registre
  des modules, un tableau de bord de module, la charte (Entreprise & Charte,
  CompanyProfile, buildBrandCssVariables) ou la migration d'une page vers les tokens.
---

# Migration UI : modules métier et design tokens

Ce skill complète **`frontend-ui-style`**. Celui-ci reste la référence pour la **structure** d'une page (en-tête, KPI, barre d'outils, tableau). Celui-ci fixe la **navigation**, le **vocabulaire** et les **tokens**. En cas de conflit sur une couleur, une police ou un arrondi, ce skill l'emporte.

## À lire avant d'implémenter

| Quoi | Où |
|---|---|
| Plan, phases et décisions | `.cursor/plans/navigation_modules_design_tokens.plan.md` |
| Captures des maquettes | `docs/maquettes/navigation-modules/captures/` (accueil, module Ventes, module Stock, fonctionnalité Retards) |
| Correspondance menu actuel → modules | `docs/maquettes/navigation-modules/Correspondance.dc.html` et § 3.4 du plan |
| Palette de marque | skill `elykia-pdf-style` (marine `#0a2472`) |
| Langage visuel web | `frontend/src/app/shared/report-ui/styles/_report-v2.scss` |
| Charte existante | `backend/.../company/domain/CompanyProfile.java`, `frontend/src/app/core/services/company-branding.service.ts`, `frontend/src/app/core/utils/color-palette.util.ts` |

## 1. Vocabulaire de l'interface

- Ne **jamais** afficher « domaine » : c'est un terme du code (DDD, Spring Modulith).
- Côté utilisateur, dire **module** (Ventes & Recouvrement, Stock & Logistique…) et **fonctionnalités** (Retards, Demandes de sortie…).
- Libellés, `aria-label`, titres, guide utilisateur et toasts suivent la même règle. Dans le code (noms de fichiers, packages), « domain » reste autorisé.

## 2. Coque à trois zones

```
┌──────────┬───────────────────────────────────┬──────────────────┐
│ Modules  │ Barre supérieure (Ariane, agence, │ Menu du module   │
│ (92 px)  │ notifications, compte)            │ (256 px)         │
│          ├───────────────────────────────────┤ sections +       │
│ Accueil  │ Contenu (router-outlet)           │ fonctionnalités  │
│ Ventes…  │ max-width 1320px                  │ + compteurs      │
│ IA/Guide │                                   │                  │
└──────────┴───────────────────────────────────┴──────────────────┘
```

- **Modules** (`layout/module-rail/`) : fond `--ely-nav-bg`, élément actif plein `--ely-nav-active-bg`. Icônes Material Symbols. Elykia IA et Guide en bas.
- **Menu du module** (`layout/module-menu/`) : **à droite**, bordure gauche. Il est masqué sur l'Accueil. Titres de section en police mono capitales, compteurs en pastilles (`--ely-status-late-bg` quand il y a du retard).
- **Barre supérieure** : fil d'Ariane Accueil › Module › Fonctionnalité, sélecteur d'agence, cloche, menu du compte (mot de passe, sécurité, déconnexion).
- **Téléphone** (< 760 px) : les modules deviennent un bandeau horizontal en haut, puis viennent le menu du module, puis le contenu.
- Une page de fonctionnalité **ne dessine jamais sa propre navigation** : ni lien « retour au tableau de bord » dans le contenu, ni sous-menu local. Le fil d'Ariane et le menu du module suffisent. Si une page suit `frontend-ui-style`, son `.breadcrumb-bar` est retiré une fois la coque v2 active.

## 3. Registre des modules : source unique

- Tout passe par `frontend/src/app/core/navigation/app-modules.registry.ts` : module, sections, fonctionnalités, icône, route, permissions, `badgeKey`.
- **Ajouter ou déplacer une page = modifier le registre**, jamais un template de menu.
- Les permissions des fonctionnalités sont les `ROLE_*` existants. On ne teste **jamais** un nom de profil (`GESTIONNAIRE`…) dans le code : un profil sur mesure doit fonctionner.
- Les URL des fonctionnalités ne changent pas. Seuls les tableaux de bord des modules vivent sous `/modules/:moduleId`.
- Le test de couverture doit rester vert : chaque route de `app.routes.ts` appartient à un module ou figure dans la liste explicite des routes hors module (login, licence, changement de mot de passe).

## 4. Tokens : règles absolues

1. Une page, un composant `shared/ui` ou un composant `layout` ne lit que des **`--ely-*`**. Seul `color-palette.util.ts` lit les primitives `--brand-*`.
2. **Interdit** dans les `.scss` et les `.html` : couleur hexadécimale, `rgb()` codé en dur, `font-family` littéral, rayon en px de marque. Seules exceptions : `src/styles/_tokens.scss` et `color-palette.util.ts`.
3. Une nouvelle notion visuelle (par exemple un nouveau statut) devient d'abord un token dans `_tokens.scss` et `buildBrandCssVariables`, avec sa valeur par défaut, puis est utilisée.
4. Les couleurs de **statut** (`--ely-status-late/warn/ok/info`) portent un sens métier. On ne les détourne pas pour décorer.
5. Le garde-fou CI (`check-frontend-design-tokens.py`, en cliquet) n'accepte aucune hausse. Une PR qui touche une page en profite pour la migrer.

### Correspondance des anciennes variables vers les tokens

| Ancien (pages `frontend-ui-style`, `report-v2`) | Token |
|---|---|
| `--navy`, `#003366`, `#0a2472` | `--ely-color-primary` |
| `--navy-dark`, `#002244` | `--ely-color-primary-hover` |
| `--navy-pale`, `#e8eef6` | `--ely-color-primary-subtle` |
| `--navy-xpale`, `#f0f4f9` | `--ely-color-primary-surface` |
| texte blanc sur fond marine | `--ely-color-on-primary` |
| `--kpi-cyan`, `#0095c8`, `#0078a8` | `--ely-color-accent` |
| `--bg-page`, `#f2f4f8` | `--ely-surface-page` |
| `--bg-white`, `#ffffff` (cartes) | `--ely-surface-card` |
| `--border`, `#dde3ec` | `--ely-border` |
| `--border-dark`, `#c5cfe0` | `--ely-border-strong` |
| `--text`, `#1a2133` | `--ely-text` |
| `--text-muted` | `--ely-text-muted` |
| `--text-light` | `--ely-text-subtle` |
| `--orange`, `#b54800`, `#c75000` / `--orange-pale` | `--ely-status-late` / `--ely-status-late-bg` |
| `--amber` / `--amber-pale` | `--ely-status-warn` / `--ely-status-warn-bg` |
| `--green` / `--green-pale` | `--ely-status-ok` / `--ely-status-ok-bg` |
| `--radius-sm` (8px) / `--radius` (12px) | `--ely-radius-sm` / `--ely-radius-md` |
| `--shadow-sm` / `--shadow-md` | `--ely-shadow-sm` / `--ely-shadow-md` |
| `'Inter'` | `var(--ely-font-sans)` |
| `'DM Mono'` | `var(--ely-font-mono)` |

Tant que la PR 1.2 du plan n'est pas fusionnée, les `--ely-*` n'existent pas : ne pas migrer de page avant.

## 5. Composants `shared/ui`

Utiliser ces composants plutôt que de recopier le style rapport v2 :

| Composant | Usage |
|---|---|
| `ely-page-header` | Surtitre mono capitales, heure d'actualisation, titre marine avec icône, actions, sous-titre |
| `ely-kpi-card` | Barre de couleur à gauche (ton : `primary`, `accent`, `late`, `ok`), libellé capitales, valeur mono, sous-texte, tendance |
| `ely-attention-list` | « N point(s) d'attention », cartes sur fond pâle avec barre (`late`, `warn`, `info`), triées du plus urgent au moins urgent |
| `ely-segmented` | Période Aujourd'hui / Semaine / Mois / Dates |
| `ely-pill` | Statuts de ligne et compteurs |
| `ely-panel` | Carte latérale clé/valeur avec barre de répartition |
| `ely-data-table` (styles) | En-têtes capitales marine sur fond pâle, chiffres en mono alignés |
| `ely-empty-state` | État vide ou chargement |

## 6. Tableaux de bord des modules

- Route `/modules/:moduleId`, feature `features/module-home/`, standalone et lazy-loaded.
- Ordre des blocs, comme dans les maquettes :
  1. `ely-page-header`
  2. filtres (période, commercial ou magasin)
  3. 4 `ely-kpi-card`
  4. `ely-attention-list`
  5. tableau principal + `ely-panel` à droite
- Chaque **widget** déclare ses permissions. Le tableau de bord affiche les widgets autorisés : c'est ce qui donne une vue différente par profil.
- Données : l'endpoint `GET /api/v1/<module>/dashboard` **du module lui-même**. Les points d'attention et les compteurs du menu viennent de l'agrégateur `/api/v1/navigation/attention` et `/api/v1/navigation/badges`, en un seul appel par écran.
- Montants au format `48 600 000 F` en police mono. Dates en `JJ/MM/AAAA`. Commerciaux identifiés par leur code (`COM005`).

## 7. Backend

- Les points d'attention et les compteurs passent par les ports `AttentionPointProvider` et `FeatureBadgeProvider` déclarés dans `shared` (OPEN). Chaque module les implémente sur **son** modèle de lecture, en appliquant la portée de l'utilisateur (agence, portefeuille).
- Aucune nouvelle dépendance entre modules : `ModularityTests` doit rester vert.
- Toute nouvelle option de charte va dans `CompanyProfile`, avec une migration Flyway, une validation (format, **contraste ≥ 4,5:1**, liste fermée de polices), le DTO public, l'incrément de `theme_version` et des tests. Le schéma change ? Mettre aussi à jour `backend/src/main/resources/ai/schema-catalog.json`.

## 8. Charte entreprise : ne rien coder en dur

- Nom, nom court, logo, logo carré, couleurs, polices, arrondis : **toujours** lus depuis `CompanyBrandingService`. Jamais « ELYKIA », « AMENOUVEVE-YAVEH » ni un logo en dur dans un template.
- Une nouvelle option de charte est **visible dans l'aperçu** de l'écran Entreprise & Charte (`preview` / `revertPreview`) avant enregistrement.
- Test obligatoire quand on touche aux tokens : appliquer une palette fictive (par exemple primaire `#7a1f2b`) et vérifier qu'aucune couleur marine ne reste sur les écrans concernés.

## 9. Accessibilité

- Vrais `<a>` et `<button>`, `aria-current="page"` sur le module et la fonctionnalité actifs, `aria-label` sur les boutons à icône seule.
- Zones cliquables d'au moins 44 px dans la barre des modules et le menu du module.
- Contraste 4,5:1 pour tout texte, y compris les libellés gris de 11 px.

## Checklist avant PR

- [ ] Aucun « domaine » visible dans l'interface
- [ ] Registre des modules à jour, test de couverture des routes vert
- [ ] Aucune couleur, police ou arrondi en dur ajouté (cliquet CI vert)
- [ ] Rendu vérifié en version bureau et téléphone, avec au moins deux profils
- [ ] Palette fictive testée si les tokens ont été modifiés
- [ ] Tests Vitest (et backend si endpoint) verts
- [ ] `user-guide/docs/` mis à jour, index RAG régénéré, `docs/CHANGELOG.md`, version, `memory-bank/`
