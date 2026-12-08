# Tontine Delivery Offline Inflated Balance — Bugfix Design

## Overview

Le formulaire de commande tontine (livraison fin d'année) affiche des montants gonflés en mode offline pour les membres ayant subi un contrôle carnet validé par le chef de recouvrement. Les champs "solde disponible", "solde prévisionnel" et "plafond" affichent ≈ 90 200 F CFA au lieu de 55 000 F CFA (exemple : DEBORAH EKLOU — Code 03059).

La cause racine probable est que `TontineCalculationService.calculateMemberStatus` recalcule `availableBudget` depuis les collectes locales, et ces collectes incluent des montants dont l'allocation (part société vs capital) n'est pas encore confirmée localement. En conséquence, le service de calcul produit un résultat divergeant de la valeur `availableContribution` que le serveur a envoyée et qui est stockée dans la table `tontine_members` du cache. La valeur incorrecte (≈ 90 800 F) correspond à ce que l'historique de parts société (`tontine_member_amount_history`) calcule comme solde avant déduction de la part société finale validée.

L'approche de correction consiste à identifier précisément quel chemin de code produit la valeur incorrecte et à s'assurer que la page `delivery-creation` utilise la valeur `availableContribution` de la fiche membre synchronisée (issue du serveur) quand elle est disponible et fiable, plutôt que de la recalculer entièrement depuis des collectes potentiellement partielles ou non allocuées.

---

## Glossary

- **Bug_Condition (C)** : La condition qui déclenche le bug — le formulaire de commande tontine est ouvert en mode offline, le membre a une fiche validée avec `availableContribution` serveur stockée en cache, et la page affiche un montant supérieur à ce `availableContribution`.
- **Property (P)** : Le comportement attendu quand C est vraie — les champs "solde disponible", "solde prévisionnel" et "plafond" SHALL afficher des valeurs cohérentes avec `member.availableContribution` tel que synchronisé depuis le serveur.
- **Preservation** : Le comportement existant pour les cas hors-bug qui ne doit pas changer — calcul en ligne, membres sans historique part société, membres sans contrôle carnet.
- **`calculateMemberStatus`** : Méthode de `TontineCalculationService` (`mobile/src/app/core/services/tontine-calculation.service.ts`) qui recalcule `availableBudget` depuis les collectes locales selon l'algorithme V1/V2/V3 de répartition part société / capital.
- **`projectBalance`** : Méthode de `TontineCalculationService` qui estime le solde prévisionnel à la fin de la session, en se basant sur l'historique des montants de mise journalière.
- **`availableContribution`** : Champ de `TontineMember` stocké dans `tontine_members` — c'est la valeur autorisée calculée et envoyée par le serveur après validation du chef de recouvrement.
- **`availableBudget`** : Résultat de `calculateMemberStatus` recalculé localement — peut diverger de `availableContribution` si les collectes locales sont partielles ou si l'algorithme local diverge du serveur.
- **`isOfflineEstimate`** : Indicateur dans `TontineMemberAllocationStatus` — `true` si au moins une collecte régulière est locale et non synchronisée (`isLocal && !isSync`).
- **`solde_apres`** : Champ de l'historique part société (table `tontine_member_amount_history`) représentant le solde restant après déduction de la part société d'un mois donné — ce champ n'est PAS équivalent à `availableContribution` de la fiche membre.
- **`TontineDeliveryFormContext`** : Contexte d'affichage du formulaire tel que défini dans `bugfix.md` — inclut le mode (online/offline), la fiche membre et la source du champ solde.

---

## Bug Details

### Bug Condition

Le bug se manifeste quand le formulaire `delivery-creation` est ouvert en mode offline pour un membre dont la fiche a été validée par le chef de recouvrement. Dans ce cas, `loadMemberData` appelle `calculateMemberStatus` sur les collectes en cache local. Si les collectes locales incluent des montants dont l'allocation part société / capital a été recalculée différemment du serveur (ou si des collectes de livraison `isDeliveryCollection = true` s'ajoutent au budget alors qu'elles ne devraient pas l'être dans ce contexte), le `availableBudget` local est supérieur au `availableContribution` validé par le serveur.

**Formal Specification :**

```
FUNCTION isBugCondition(X)
  INPUT: X de type TontineDeliveryFormContext
  OUTPUT: boolean

  RETURN X.mode = OFFLINE
    AND X.member.availableContribution > 0           -- valeur serveur stockée en cache
    AND X.member.isSync = true                        -- fiche bien synchronisée
    AND X.member.societyShareLocked = true            -- contrôle carnet validé
    AND calculatedAvailableBudget(X.member, X.collections)
         > X.member.availableContribution             -- le recalcul local diverge vers le haut
END FUNCTION
```

### Examples

- **DEBORAH EKLOU (03059)** : `availableContribution` serveur = 55 000 F CFA ; affichage offline = 90 200 F CFA. L'écart de ≈ 35 200 F est proche de la part société déduite par le serveur. Le recalcul local ne tient probablement pas compte de la déduction validée.
- **Membre sans contrôle carnet** : `societyShareLocked = false`. Le recalcul local et le solde serveur convergent — pas de bug.
- **Membre avec `isSync = false`** (collectes non envoyées) : `isOfflineEstimate = true` et l'interface affiche déjà un avertissement d'estimation. Ce cas est distinct du bug — la valeur affichée est intentionnellement approximative.
- **Mode online** : Le serveur est consulté ; il retourne `availableContribution` directement. Pas de bug.

---

## Expected Behavior

### Preservation Requirements

**Comportements qui ne doivent pas changer :**

- Les membres sans historique de part société validée (pas de contrôle carnet) doivent continuer à voir leur solde calculé localement selon la logique V1/V2/V3 existante.
- En mode online, le serveur reste la source de vérité ; aucun changement dans ce flux.
- La soumission de la commande (online ou offline) doit continuer à fonctionner exactement comme avant — seul l'affichage du solde est concerné par le correctif.
- La synchronisation des données doit continuer à mettre à jour `availableContribution` dans le cache sans régression.
- Quand `isOfflineEstimate = true` (collectes non synchronisées), l'avertissement d'estimation doit continuer à s'afficher.
- Les membres avec `societyShareOverride` saisi localement (réajustement en cours) doivent continuer à voir le solde recalculé avec cet ajustement.

**Périmètre :**

Tous les inputs qui ne vérifient PAS `isBugCondition` (mode online, membre non verrouillé, pas de divergence) doivent produire exactement le même résultat avant et après le correctif.

**Note :** Le comportement correct attendu (Property 1) est défini dans la section "Correctness Properties" ci-dessous.

---

## Hypothesized Root Cause

Sur la base de l'analyse du code et de l'exemple concret, les causes probables sont, par ordre décroissant de vraisemblance :

1. **Le recalcul local ne reproduit pas la déduction de part société validée par le serveur**
   - `calculateMemberStatus` recalcule la part société depuis les collectes locales selon l'algorithme V2/V3.
   - Mais le serveur a appliqué une part société "locked" (`societyShareLocked = true`) issue du contrôle carnet.
   - Si les collectes locales ne portent pas toutes les informations d'allocation (`contributionMonth`, `societyShareAmount`) du serveur, l'algorithme local alloue moins à la part société, laissant plus au capital disponible — d'où un `availableBudget` gonflé.
   - Cette divergence est amplifiée pour les membres dont l'historique de mise journalière (`tontine_member_amount_history`) est complet mais dont les collectes ont été validées / corrigées côté serveur.

2. **Les collectes de livraison (`isDeliveryCollection = true`) sont ajoutées au budget dans un ordre incorrect**
   - Dans `calculateMemberStatus`, les `topUps` (collectes de livraison) sont ajoutés à `availableBudget` *après* le calcul principal.
   - Si une collecte de livraison antérieure est présente en cache pour ce membre et que son traitement décale l'allocation part société, le solde final peut être incorrect.

3. **`projectBalance` utilise `tontine_member_amount_history` pour estimer le solde prévisionnel**
   - Cette estimation est basée sur la mise journalière historique, indépendamment du `availableContribution` serveur.
   - Si la mise journalière en cache correspond à un montant élevé (ex. 3 010 F/jour × 30 × n mois), `projectBalance` peut retourner 90 800 F, ce qui correspond exactement à la valeur observée.
   - Dans `loadMemberData`, `vm.projectedBudget = Math.max(estimated, status.availableBudget)` — si `estimated` est gonflé, le plafond affiché le sera aussi même si `availableBudget` est correct.

4. **`applySocietyShareOverride` ne s'applique pas correctement quand `societyShareOverride` est null mais que `societyShareLocked = true`**
   - Quand la part société est verrouillée par le chef de recouvrement, le serveur stocke la valeur dans `societyShare` et `availableContribution`, mais `societyShareOverride` peut rester `null`.
   - `applySocietyShareOverride` ne fait rien si `override` est `null/undefined`, donc l'override ne corrige pas la divergence.

---

## Correctness Properties

Property 1: Bug Condition — Affichage du solde disponible en mode offline après contrôle carnet

_For any_ contexte de formulaire `X` où `isBugCondition(X)` est vraie (mode offline, fiche synchronisée, `societyShareLocked = true`, recalcul local divergent vers le haut), le formulaire de commande tontine après correction SHALL afficher :
- `vm.availableBudget` ≤ `member.availableContribution` tel que stocké en cache depuis le serveur
- `vm.projectedBudget` cohérent avec `vm.availableBudget` (pas supérieur au prévisionnel théorique diminué de la part société validée)
- Le plafond affiché dérivé de `vm.availableBudget` et `vm.projectedBudget` corrects

**Validates: Requirements 2.1, 2.2, 2.3, 2.4**

Property 2: Preservation — Comportement inchangé pour les membres hors-condition de bug

_For any_ contexte de formulaire `X` où `isBugCondition(X)` est fausse (mode online, ou `societyShareLocked = false`, ou `availableContribution` non fiable), le formulaire corrigé SHALL produire exactement le même résultat que le formulaire original, préservant le calcul local existant et l'ensemble des comportements décrits dans les exigences 3.1 à 3.5.

**Validates: Requirements 3.1, 3.2, 3.3, 3.4, 3.5**

---

## Fix Implementation

### Changes Required

> ⚠️ Ces changements supposent que la cause racine principale est la n°1 (recalcul local divergent). Ils seront validés ou révisés après la phase exploratoire.

**File :** `mobile/src/app/features/tontine/pages/delivery-creation/delivery-creation.page.ts`

**Function :** `loadMemberData`

**Specific Changes :**

1. **Utiliser `availableContribution` serveur quand la fiche est verrouillée (`societyShareLocked = true`)**
   - Après l'appel à `calculateMemberStatus`, si `member.societyShareLocked === true` et que `member.availableContribution` est disponible en cache (valeur > 0 ou explicitement définie par le serveur), utiliser `Math.min(status.availableBudget, member.availableContribution)` comme valeur de `vm.availableBudget`.
   - Cela garantit que le recalcul local ne peut pas produire un solde supérieur à ce que le serveur a validé.

2. **Protéger `vm.projectedBudget` contre l'inflation par `projectBalance`**
   - Dans le calcul `vm.projectedBudget = Math.max(estimated, status.availableBudget)`, si `member.societyShareLocked === true`, plafonner également `estimated` à une valeur cohérente : `Math.min(estimated, member.availableContribution + societyShareIncrease)`.
   - Ou plus simplement : si la fiche est verrouillée et que `member.availableContribution` est fiable, `vm.projectedBudget = Math.max(estimated, Math.min(status.availableBudget, member.availableContribution))`.

3. **Journalisation de la divergence détectée**
   - Ajouter un log `tontineLog` quand `status.availableBudget > member.availableContribution` pour faciliter le diagnostic en production (`grep TONTINE`).

**File secondaire éventuel :** `mobile/src/app/core/services/tontine-calculation.service.ts`

**Changes secondaires (si cause racine n°1 confirmée) :**

4. **Vérifier que `applySocietyShareOverride` est appelée avec la bonne valeur quand `societyShareLocked = true`**
   - Si `member.societyShareLocked === true` et que `member.societyShareOverride` est `null`, mais que `member.societyShare` porte la valeur validée, s'assurer que l'override est appliqué correctement.
   - Option : passer `member.societyShare` (et non `member.societyShareOverride`) comme override effectif quand `societyShareLocked === true`.

5. **Vérifier que les collectes de livraison ne gonflent pas le budget à tort**
   - Confirmer que le filtre `isDeliveryCollection` fonctionne correctement avec les collectes en cache issues d'une session antérieure.

---

## Testing Strategy

### Validation Approach

La stratégie suit deux phases : d'abord reproduire le bug sur le code non corrigé (exploration), puis vérifier le correctif et l'absence de régressions.

### Exploratory Bug Condition Checking

**Goal :** Reproduire la divergence `availableBudget > member.availableContribution` pour un membre `societyShareLocked = true` avec des collectes localement complètes mais une part société validée.

**Test Plan :** Écrire des tests unitaires qui simulent exactement les données du cas DEBORAH EKLOU — un membre avec `societyShareLocked = true`, `availableContribution = 55_000`, des collectes régulières totalisant ≈ 90 200 F, et un `societyShare` validé ≈ 35 200 F. Appeler `calculateMemberStatus` sur ces données et observer si `availableBudget` vaut 90 200 (bug confirmé) ou 55 000 (bug non confirmé par cette hypothèse).

**Test Cases :**

1. **Test Fiche Verrouillée — Part Société Non Appliquée** : membre avec `societyShareLocked = true`, `societyShare = 35_200`, `availableContribution = 55_000`, collectes = [90_200 F]. Appeler `calculateMemberStatus` et asserter que `availableBudget = 55_000`. Si le test échoue avec `availableBudget = 90_200`, la cause racine n°1 est confirmée. (Ce test va échouer sur le code non corrigé.)

2. **Test Inflation via projectBalance** : membre avec `amount = 3_010` (mise journalière), session de 10 mois. Appeler `projectBalance` et asserter que la valeur retournée ne dépasse pas `availableContribution = 55_000`. Si elle vaut ≈ 90 300, la cause racine n°3 est confirmée. (Ce test peut échouer sur le code non corrigé.)

3. **Test Collectes de Livraison** : membre avec une collecte `isDeliveryCollection = true` de 5 000 F incluse dans le cache. Asserter que cette collecte ne gonfle pas `availableBudget` au-delà du solde validé.

4. **Test Fiche Non Verrouillée — Pas de Bug** : membre avec `societyShareLocked = false`, `availableContribution = 55_000`, collectes = [90_200 F]. Ce test doit aussi échouer sur le code non corrigé si la cause affecte tous les membres, ou passer — confirmant que le bug est bien lié à `societyShareLocked`.

**Expected Counterexamples :**

- `calculateMemberStatus` retourne `availableBudget = 90_200` pour un membre dont `availableContribution` serveur est 55 000.
- `projectBalance` retourne ≈ 90 300 F basé sur la mise journalière, gonflant `vm.projectedBudget`.
- Causes possibles : `applySocietyShareOverride` n'effectue aucune déduction quand `societyShareOverride` est `null`; `societyShare` validé non passé comme override effectif.

### Fix Checking

**Goal :** Vérifier que pour tous les inputs vérifiant `isBugCondition`, le formulaire corrigé affiche `vm.availableBudget ≤ member.availableContribution`.

**Pseudocode :**

```
FOR ALL X WHERE isBugCondition(X) DO
  result := loadMemberData_fixed(X)
  ASSERT result.vm.availableBudget <= X.member.availableContribution
  ASSERT result.vm.projectedBudget <= max(X.member.availableContribution, projectBalance_theoretical(X))
  ASSERT result.vm.isOfflineEstimate = expected_offline_flag(X)
END FOR
```

### Preservation Checking

**Goal :** Vérifier que pour tous les inputs ne vérifiant PAS `isBugCondition`, le formulaire corrigé produit exactement le même résultat que l'original.

**Pseudocode :**

```
FOR ALL X WHERE NOT isBugCondition(X) DO
  ASSERT loadMemberData_original(X) = loadMemberData_fixed(X)
END FOR
```

**Testing Approach :** Les tests property-based sont recommandés pour la preservation checking parce qu'ils génèrent automatiquement de nombreux cas sur le domaine des entrées, notamment les cas limites (montant zéro, session fermée, historique vide, `societyShareOverride` présent). Ils offrent une garantie forte que le comportement est inchangé pour toutes les entrées non-buggy.

**Test Plan :** Observer le comportement sur le code non corrigé pour les inputs hors-condition, puis écrire des tests PBT pour capturer ce comportement et vérifier qu'il est préservé.

**Test Cases :**

1. **Preservation Mode Online** : Vérifier que le flux online (appel API) n'est pas affecté par les changements apportés à `loadMemberData` pour le mode offline.
2. **Preservation Membre Sans Contrôle Carnet** : `societyShareLocked = false` — le solde doit continuer à être calculé par `calculateMemberStatus` sans restriction supplémentaire.
3. **Preservation `societyShareOverride` Saisi** : Un membre avec `societyShareOverride` explicite (réajustement en cours) doit continuer à voir le solde recalculé avec cet ajustement.
4. **Preservation Collectes Non Synchronisées** : `isOfflineEstimate = true` — l'indicateur et l'avertissement d'estimation doivent continuer à s'afficher correctement.

### Unit Tests

- Tester `calculateMemberStatus` avec un membre `societyShareLocked = true` et diverses combinaisons de collectes pour confirmer ou infirmer la divergence.
- Tester `projectBalance` avec `member.amount = 3_010` et une session de 10 mois pour mesurer l'inflation.
- Tester `loadMemberData` (page) avec un mock retournant `availableContribution = 55_000` et `calculateMemberStatus` retournant `availableBudget = 90_200` — asserter que `vm.availableBudget = 55_000` après correction.

### Property-Based Tests

- Générer des états membres aléatoires avec `societyShareLocked ∈ {true, false}` et `availableContribution ∈ [0, 150_000]` — vérifier que `vm.availableBudget ≤ availableContribution` quand `societyShareLocked = true`.
- Générer des configurations de collectes aléatoires (montants, dates, `isDeliveryCollection`) et vérifier que l'ajout de collectes de livraison ne gonfle pas `availableBudget` au-delà de `totalContribution - societyShare`.
- Tester que les membres avec `societyShareLocked = false` produisent le même `availableBudget` avant et après le correctif, pour tout jeu de collectes.

### Integration Tests

- Simuler le flux complet : synchronisation initiale → contrôle carnet côté serveur → re-sync → ouverture du formulaire en mode offline → vérification que `vm.availableBudget = 55_000`.
- Vérifier la cohérence entre `vm.availableBudget`, `vm.projectedBudget` et `vm.usedBudget` après saisie d'articles.
- Tester la soumission de la commande avec le solde corrigé — s'assurer que la commande est créée avec les bons montants.
