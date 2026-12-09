# Keep Changelog — ELYKIA

Met à jour `docs/CHANGELOG.md` au format Keep a Changelog après chaque tâche qui modifie le code, la configuration ou la documentation du projet ELYKIA. Chaque composant (Frontend, Mobile, Customer-space, Backend) a sa propre section versionnée, alignée sur `package.json` ou `pom.xml`.

## Déclencheur

**Après l'exécution de toute tâche** qui produit un changement notable dans le dépôt.

Exceptions (pas de mise à jour requise) :
- Question purement informative sans modification de fichiers
- Revue ou analyse en lecture seule
- Tâche annulée ou bloquée sans aucun changement livré

## Workflow

1. **Incrémenter la version** du ou des composants touchés selon les règles SemVer
2. **Documenter** le changement dans `docs/CHANGELOG.md` sous la section de version correspondante

## Sources de version par composant

| Composant | Fichier source | Champ |
|-----------|----------------|-------|
| **Frontend** | `frontend/package.json` | `"version"` |
| **Mobile** | `mobile/package.json` | `"version"` |
| **Customer-space** | `customer-space/package.json` | `"version"` |
| **Backend** | `backend/pom.xml` | `<version>` du projet `optimize-elykia-core` |

La version affichée dans le changelog **doit toujours correspondre** à la valeur lue dans le fichier source après incrément.

## Règles d'incrément SemVer

Format `MAJEUR.MINEUR.PATCH` (ex. `2.9.2`, `1.0.1`).

| Type de changement | Incrément | Exemple |
|--------------------|-----------|---------|
| Correctif, refactor, tests, config, petit ajout UI | **PATCH** | `2.9.1` → `2.9.2` |
| Nouvelle fonctionnalité, écran majeur, refonte de flux | **MINEUR** | `2.9.5` → `2.10.0` |
| Rupture incompatible (rare, explicite) | **MAJEUR** | `2.10.3` → `3.0.0` |

**Par défaut : PATCH.**

## Structure du changelog

### Titres de section

```markdown
## Frontend — [2.9.2] — 2026-07-02
## Mobile — [2.10.1] — 2026-07-01
## Backend — [1.0.1] — 2026-06-28
## Customer-space — [0.0.2] — 2026-06-20
## Docs & Infra
```

Format : `## <Composant> — [X.Y.Z] — YYYY-MM-DD`

- **Date** = date du jour lors de la première entrée de cette version
- **Ordre** : versions décroissantes au sein de chaque composant (récente en haut)
- Lors d'un nouvel incrément, **créer une nouvelle section** en tête du bloc composant

### Catégories

| Catégorie | Usage |
|-----------|-------|
| `Added` | Nouvelles fonctionnalités, fichiers, endpoints |
| `Changed` | Comportement modifié |
| `Deprecated` | Fonctionnalités bientôt supprimées |
| `Removed` | Fonctionnalités supprimées |
| `Fixed` | Corrections de bugs |
| `Security` | Correctifs de vulnérabilités |

### Rédaction

1. **Ne pas préfixer** par le nom du composant si la section l'indique déjà
2. Pour **Docs & Infra** ou changement multi-composants, conserver le préfixe : **`Mobile —`**, **`Backend —`**, etc.
3. Rédiger en français, phrases complètes, orientées impact utilisateur
4. Une puce = un changement logique

## Exemple

**Correctif frontend (patch + changelog) :**

- `frontend/package.json` : `2.9.1` → `2.9.2`
- Changelog :

```markdown
## Frontend — [2.9.2] — 2026-07-02

### Fixed

- `ClientSelectComponent` : annulation des requêtes HTTP paginées à la destruction du composant.
```

## Anti-patterns

- Laisser tout sous `[Unreleased]` au lieu de versionner par composant
- Documenter une version dans le changelog sans l'incrémenter dans `package.json` / `pom.xml`
- Versions désynchronisées entre changelog et fichier source
- Oublier le changelog parce que l'utilisateur ne l'a pas mentionné
- Créer un changelog séparé ailleurs que `docs/CHANGELOG.md`
