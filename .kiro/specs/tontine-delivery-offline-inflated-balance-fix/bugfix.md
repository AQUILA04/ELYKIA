# Bugfix Requirements Document

## Introduction

Dans le flux de livraison fin d'année (commande tontine), le formulaire de commande sur l'application mobile affiche des montants gonflés lorsqu'il est utilisé en **mode offline**. Les champs `solde disponible`, `solde prévisionnel` et `plafond` lisent une valeur incorrecte depuis le cache local au lieu du solde disponible validé par le chef de recouvrement.

**Exemple concret (membre DEBORAH EKLOU — Code 03059) :**
- Solde disponible attendu : 55 000 F CFA
- Valeur affichée en offline : 90 200 F CFA

La valeur incorrecte (≈ 90 200 F) est proche du champ `solde_apres` enregistré dans l'historique de la part société (90 800 F), ce qui indique que le formulaire mobile lit le mauvais champ depuis le cache local — probablement le `solde_apres` de l'historique part société au lieu du `solde_disponible` de la fiche membre validée.

---

## Bug Analysis

### Current Behavior (Defect)

1.1 WHEN le commercial ouvre le formulaire de commande tontine (livraison fin d'année) en mode offline THEN le système affiche dans le champ **solde disponible** la valeur issue du champ `solde_apres` de l'historique de la part société au lieu du champ `solde_disponible` de la fiche membre validée

1.2 WHEN le commercial ouvre le formulaire de commande tontine (livraison fin d'année) en mode offline THEN le système affiche dans le champ **solde prévisionnel** une valeur gonflée calculée à partir du mauvais champ source au lieu du solde net validé

1.3 WHEN le commercial ouvre le formulaire de commande tontine (livraison fin d'année) en mode offline THEN le système affiche dans le champ **plafond** une valeur gonflée dérivée du `solde_apres` de l'historique part société au lieu du `solde_disponible` de la fiche membre validée

1.4 WHEN la fiche membre a subi un contrôle carnet validé et que le chef de recouvrement a enregistré une part société THEN le système confond le `solde_apres` de l'entrée historique de la part société avec le `solde_disponible` net de la fiche membre dans le cache local

### Expected Behavior (Correct)

2.1 WHEN le commercial ouvre le formulaire de commande tontine (livraison fin d'année) en mode offline THEN le système SHALL afficher dans le champ **solde disponible** la valeur du champ `solde_disponible` de la fiche membre telle qu'elle a été synchronisée dans le cache local après validation par le chef de recouvrement (ex. : 55 000 F CFA)

2.2 WHEN le commercial ouvre le formulaire de commande tontine (livraison fin d'année) en mode offline THEN le système SHALL calculer et afficher dans le champ **solde prévisionnel** une valeur cohérente basée sur le `solde_disponible` validé de la fiche membre

2.3 WHEN le commercial ouvre le formulaire de commande tontine (livraison fin d'année) en mode offline THEN le système SHALL afficher dans le champ **plafond** une valeur dérivée du `solde_disponible` de la fiche membre et non de l'historique de la part société

2.4 WHEN la fiche membre a subi un contrôle carnet validé et que le chef de recouvrement a enregistré une part société THEN le système SHALL lire le `solde_disponible` net depuis la table/collection de la fiche membre dans le cache local, et non depuis la table/collection de l'historique de la part société

### Unchanged Behavior (Regression Prevention)

3.1 WHEN le commercial ouvre le formulaire de commande tontine en **mode online** THEN le système SHALL CONTINUE TO afficher les montants corrects tels que retournés par l'API (ce flux n'est pas affecté par le correctif)

3.2 WHEN un membre a un solde disponible positif avec un historique de part société vide THEN le système SHALL CONTINUE TO afficher le solde disponible correct depuis le cache local sans régression

3.3 WHEN un membre n'a pas encore subi de contrôle carnet THEN le système SHALL CONTINUE TO afficher les montants du formulaire tontine selon la logique existante (solde brut des cotisations)

3.4 WHEN la synchronisation offline est effectuée après une validation en ligne THEN le système SHALL CONTINUE TO synchroniser correctement l'ensemble des champs de la fiche membre (total contribué, part société, collectes à la livraison, et solde disponible) dans le cache local

3.5 WHEN le formulaire de commande tontine est soumis (mode offline ou online) avec les montants corrects THEN le système SHALL CONTINUE TO traiter la commande selon la logique métier existante sans modification du flux de soumission

---

## Dérivation de la condition de bug

**Bug Condition Function :**

```pascal
FUNCTION isBugCondition(X)
  INPUT: X de type TontineDeliveryFormContext
  OUTPUT: boolean
  
  // Le bug se déclenche quand toutes les conditions suivantes sont vraies :
  RETURN X.mode = OFFLINE
    AND X.membre.ficheValidee = true
    AND X.membre.historiquePartSociete IS NOT EMPTY
    AND X.sourceChampSolde ≠ "fiche_membre.solde_disponible"
END FUNCTION
```

**Property — Fix Checking :**

```pascal
// Property: Fix Checking — Affichage correct du solde en mode offline
FOR ALL X WHERE isBugCondition(X) DO
  result ← afficherFormulaireCommandeTontine'(X)
  ASSERT result.soldeDisponible = X.membre.ficheValidee.soldeDisponible
    AND result.soldePrevisionnel est_coherent_avec(result.soldeDisponible)
    AND result.plafond est_derive_de(result.soldeDisponible)
END FOR
```

**Preservation Goal :**

```pascal
// Property: Preservation Checking — Comportement inchangé pour les cas hors bug
FOR ALL X WHERE NOT isBugCondition(X) DO
  ASSERT afficherFormulaireCommandeTontine(X) = afficherFormulaireCommandeTontine'(X)
END FOR
```
