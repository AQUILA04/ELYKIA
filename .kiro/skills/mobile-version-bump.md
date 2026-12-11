# Mobile — incrément de version

Incrémente la version de l'app mobile ELYKIA (package.json, environment.ts, environment.prod.ts) après chaque modification dans `mobile/`. À appliquer systématiquement en fin de tâche mobile avant de répondre à l'utilisateur.

## Règle obligatoire

**Après toute modification livrée** sous `mobile/`, incrémenter la version dans **les trois fichiers** suivants, avec **la même valeur** partout :

| Fichier | Champ |
|---------|-------|
| `mobile/package.json` | `"version"` |
| `mobile/src/environments/environment.ts` | `version` dans `environment` |
| `mobile/src/environments/environment.prod.ts` | `version` dans `environment` |

Exceptions (pas d'incrément requis) :
- Question purement informative ou revue en lecture seule
- Tâche annulée sans changement livré
- La version a déjà été incrémentée dans la même tâche / le même PR
- Modification **uniquement** de `docs/CHANGELOG.md` ou de fichiers hors `mobile/`

## Quel segment incrémenter ?

Format **SemVer** `MAJEUR.MINEUR.PATCH` (ex. `2.9.1`).

| Type de changement | Incrément | Exemple |
|--------------------|-----------|---------|
| Correctif, refactor, tests, config, petit ajout UI | **PATCH** | `2.9.1` → `2.9.2` |
| Nouvelle fonctionnalité large, écran majeur, refonte de flux métier | **MINEUR** | `2.9.5` → `2.10.0` |
| Rupture incompatible (rare, explicite) | **MAJEUR** | `2.10.3` → `3.0.0` |

**Par défaut : PATCH.**

## Workflow

```
- [ ] Des fichiers sous mobile/ ont été modifiés ?
- [ ] Lire la version actuelle dans mobile/package.json
- [ ] Choisir PATCH (défaut) ou MINEUR (feature large)
- [ ] Mettre à jour mobile/package.json → "version"
- [ ] Mettre à jour mobile/src/environments/environment.ts → version
- [ ] Mettre à jour mobile/src/environments/environment.prod.ts → version
- [ ] Vérifier que les trois valeurs sont identiques
```

## Exemple

**Correctif stock commercial (patch) :**
- `2.9.1` → `2.9.2` dans les 3 fichiers

**Nouvel écran tontine complet (mineur) :**
- `2.9.2` → `2.10.0` dans les 3 fichiers

## Complément

Appliquer aussi le skill **keep-changelog** : documenter le changement sous `## Mobile — [X.Y.Z] — YYYY-MM-DD` dans `docs/CHANGELOG.md`.
