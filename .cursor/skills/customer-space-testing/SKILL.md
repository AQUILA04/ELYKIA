---
name: customer-space-testing
description: >
  Impose les tests automatiques obligatoires pour customer-space (Angular/Ionic) :
  tests unitaires Karma/Jasmine et tests E2E Playwright à chaque fonctionnalité.
  À appliquer systématiquement pour toute tâche touchant customer-space/.
---

# Tests automatiques — Espace Client ELYKIA

## Quand appliquer ce skill

- Nouvelle **feature**, **page**, **service**, **guard** ou **composant shared** dans `customer-space/`
- Correctif de bug sur une fonctionnalité visible
- Modification d'un parcours utilisateur (auth, dashboard, achats, etc.)

**Complémentaire à** [`customer-space-ui-style`](../customer-space-ui-style/SKILL.md) (UI) et [`keep-changelog`](../keep-changelog/SKILL.md).

## Definition of Done — obligatoire

Aucune fonctionnalité n'est livrée sans :

1. **Tests unitaires** (`npm run test:unit`)
2. **Test E2E fonctionnel** (`npm run test:e2e` ou spec ciblé)
3. **Test E2E Full-System** dans `customer-space/e2e/system/` dès qu'une fonctionnalité est ajoutée ou modifiée (skill `e2e-system-update`)
4. **`data-testid`** sur les éléments testés (voir [e2e-conventions.md](e2e-conventions.md))
5. Entrée **CHANGELOG** sous préfixe `Customer-space —`

## Tests unitaires (Karma/Jasmine)

| Cible | Fichier | Outils |
|-------|---------|--------|
| Utilitaires purs | `*.spec.ts` à côté du fichier | Pas de `TestBed` |
| Services HTTP | `*.service.spec.ts` | `HttpClientTestingModule`, `HttpTestingController` |
| Guards | `*.guard.spec.ts` | `RouterTestingModule`, mock session |
| Pages / composants | `*.page.spec.ts`, `*.component.spec.ts` | `TestBed`, mocks API/session |

**OTP** : mocker `CustomerApiService.sendOtp` / `verifyOtp` — jamais d'appel réseau réel vers Notification Hub.
**Firebase Remote Config** : mocker `FeatureFlagService` — jamais d'appel réseau réel.

```bash
cd customer-space && npm run test:unit
```

## Tests E2E (Playwright)

| Élément | Convention |
|---------|------------|
| Dossier specs | `customer-space/e2e/specs/<feature>/` |
| Fixtures | `customer-space/e2e/fixtures/` |
| Viewport | `Pixel 5` (mobile) |
| Port dev | `8100` |
| API | Interception `page.route('**/api/customer/**')` — pas de backend requis en CI smoke |
| Auth | Fixture `loginAsCustomer(page)` — session JWT mock |
| Mode E2E app | `window.__E2E__` injecté via `addInitScript` (splash court, OTP court-circuité) |

```bash
cd customer-space && npm run test:e2e
cd customer-space && npm run test:e2e:smoke   # tag @smoke
```

## Matrice par feature (référence)

| Feature | Unit | E2E |
|---------|------|-----|
| Splash / boot | `app.component.spec.ts` | `smoke/app-boot.spec.ts` |
| Auth | guard, session, phone-normalizer, auth.page | `auth/login-pin.spec.ts`, `auth/setup-pin.spec.ts`, `auth/register-onboarding.spec.ts` |
| Dashboard | dashboard.page, credit-progress-card | `dashboard/dashboard.spec.ts` |
| Achats | purchases, recovery-pills | `purchases/purchases-flow.spec.ts` |
| Paiement | payment.page | `payment/mobile-money.spec.ts` |
| Commande | cart.service, catalog, cart | `order/order-flow.spec.ts` |

## CI

Workflow découplé [`.github/workflows/ci-customer-space.yml`](../../.github/workflows/ci-customer-space.yml). Après succès, `cd-customer-space-web.yml` et `cd-customer-space-apk.yml` partent en parallèle. Un échec customer-space ne bloque pas les autres stacks.

## Checklist avant livraison

```
- [ ] Spec unitaire créée ou mise à jour pour la logique touchée
- [ ] Spec E2E couvre le happy path de la feature
- [ ] data-testid ajoutés sur éléments interactifs / assertions
- [ ] npm run test:unit OK
- [ ] npm run test:e2e OK (spec concerné au minimum)
- [ ] Spec `customer-space/e2e/system/` créé ou mis à jour (skill `e2e-system-update`)
- [ ] CHANGELOG mis à jour
```

## Anti-patterns

- Livrer une page sans `*.spec.ts` ni spec Playwright
- Sélecteurs CSS fragiles en E2E au lieu de `data-testid`
- Tests E2E dépendant d'un backend réel ou Notification Hub en CI
- Oublier le mock `sendOtp` / `verifyOtp` dans les tests unitaires de l'auth
- Oublier le mock Firebase Remote Config / FeatureFlagService
