# ADR-003 — Façade d'authentification OAuth2 / OIDC dans `common-security`

- **Statut :** Accepté & Implémenté (2026-12-10)
- **Composants :** Backend `2.36.0` (`com.optimize.common.securities`, `customer`, `company`, `bootstrap`), Frontend `3.21.0`, Mobile `3.6.0`, Customer-space `0.20.0`, Flyway `V109`

## Contexte

Historiquement, le module `com.optimize.common.securities` s'appuyait exclusivement sur un JWT symétrique **HS256** (`JwtUtils` + `AuthTokenFilter`), des refresh tokens opaques sans rotation (`RefreshTokenService`), et un couplage direct depuis `CustomerAuthService` / `CustomerRegistrationService` / `CustomerActivityLogService`.

Pour renforcer la sécurité (OAuth 2.1, PKCE `S256`, signatures asymétriques `RS256`/`ES256`, rotation des clés JWKS, révocation, SSO centralisé Keycloak) sans casser les clients déployés ni les 20 modules Spring Modulith, il fallait une **façade de sécurité** permettant un basculement contrôlé `JWT` → `HYBRID` → `OAUTH2`.

## Décisions

1. **Façade unique (`SecurityAuthFacade`) + Stratégies pluggables (`TokenValidationStrategy`)**
   - Pilotée par `SECURITY_AUTH_MODE` ∈ `{JWT, HYBRID, OAUTH2}` (défaut `JWT`) et `SECURITY_OAUTH2_PROVIDER` ∈ `{EXTERNAL, EMBEDDED}`.
   - Les auto-configurations Spring Boot 4 OAuth2 par défaut sont exclues dans `application.yml` afin que la façade contrôle 100 % l'activation des filtres selon le mode.
   - `JwtHeaderInspector` inspecte l'en-tête JOSE (`alg`, `kid`) uniquement pour router vers la stratégie autorisée et bloquer immédiatement `alg=none` ou toute tentative de confusion d'algorithme (`HS256` contre clé publique RSA).

2. **Double fournisseur OAuth2 derrière la même façade**
   - **`EXTERNAL`** : *OAuth2 Resource Server* strict (Keycloak `auth.optimizesolux.com` ou tout IdP OIDC), validation `iss`, `aud` (avec fallback `azp`), `exp`/`nbf` avec clock skew, et révocation RFC 7009 au logout.
   - **`EMBEDDED`** : *Spring Authorization Server* (Spring Security 7.2) embarqué, OAuth 2.1 pur (Authorization Code + PKCE `S256` obligatoire, `reuseRefreshTokens=false`, persistance PostgreSQL `V109`, clé RSA persistée obligatoire en `prod` + rotation double clé JWKS).

3. **Invariant `UserDetailsImpl` & BDD ELYKIA source de vérité des droits**
   - `OAuth2LocalUserResolver` résout l'identité `(oauth2_issuer, oauth2_subject)` (puis `preferred_username`, `sub`, ou `email` uniquement si `email_verified=true`), vérifie que le compte local est `ENABLED` + `active=true`, et hydrate `UserDetailsImpl` avec les permissions `ROLE_*`, le `profil` et `agencyId` de la BDD ELYKIA.
   - `DeviceAuthorizationFilter`, `AgencyScopeFilter`, `RecoveryReportAccess`, `DefaultSecurityAuditorAware` et tous les `@PreAuthorize` fonctionnent sans aucune modification.

4. **Endpoints façade & Découplage des clients**
   - `GET /api/auth/config?channel=web|mobile|customer` : découverte dynamique sans secret.
   - `GET /api/auth/me` : contrôle de licence + enregistrement appareil + profil complet ELYKIA après callback OAuth2.
   - `POST /api/auth/logout` : révocation refresh token + URL `end_session_endpoint`.
   - Clients Web & Mobile : client PKCE `S256` natif Web Crypto (0 dépendance tierce) ; Mobile utilise Chrome Custom Tabs (`@capacitor/browser` + `com.optimize.elykia://auth/callback`) sans modifier SQLite local-first ni le filtrage `commercialUsername`.
   - Espace Client : découplé de `JwtUtils` via `SecurityAuthFacade`, préserve le parcours Téléphone + OTP SMS + PIN avec émission RS256 révocable en mode `EMBEDDED` et refresh silencieux (`/api/customer/auth/refresh`).

## Conséquences

- Zéro régression au déploiement grâce au défaut `SECURITY_AUTH_MODE=JWT`.
- Transition sans coupure possible via `SECURITY_AUTH_MODE=HYBRID` puis coupure définitive du legacy (`410 Gone` sur `/signin` et `/refreshtoken`) en `OAUTH2`.
- Les tables OAuth2 (`oauth2_authorization`, etc.) sont volontairement exclues de `schema-catalog.json` (sécurité Elykia IA).
