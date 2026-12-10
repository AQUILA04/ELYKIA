# Plan d'implémentation — Façade OAuth2 / OIDC pour `common-security` (switch JWT ↔ OAuth2)

## 1. Objectif & Constat de l'étude de `common-security`

L'objectif est d'introduire dans le module Spring Modulith [`com.optimize.common.securities`](file:///home/antigravity/AQUILA04/ELYKIA/backend/src/main/java/com/optimize/common/securities/package-info.java) une **façade d'authentification unifiée** permettant de basculer proprement et sans coupure entre :
- le mécanisme **JWT HS256 existant** (`mode=JWT`, valeur par défaut pour zéro régression),
- un mode **hybride de transition** (`mode=HYBRID`) acceptant simultanément les deux familles de jetons pendant le déploiement progressif des applications,
- un mode **OAuth2 / OIDC complet et durci** (`mode=OAUTH2`) supportant **deux fournisseurs interchangeables** derrière la même façade :
  - **`EXTERNAL`** : fournisseur OIDC externe (Keycloak `auth.optimizesolux.com` déjà présent dans l'écosystème Optimize Solux, ou tout IdP OIDC standard), ELYKIA agissant en *OAuth2 Resource Server* strict ;
  - **`EMBEDDED`** : *Spring Authorization Server* embarqué dans ELYKIA (OAuth 2.1, Authorization Code + PKCE `S256`, signatures asymétriques `RS256` avec rotation JWKS, rotation des refresh tokens et persistance PostgreSQL).

### Constats clés issus de l'audit du code actuel

| Zone auditée | État actuel constaté | Point d'attention / Durcissement à traiter |
|---|---|---|
| [`WebSecurityConfig`](file:///home/antigravity/AQUILA04/ELYKIA/backend/src/main/java/com/optimize/common/securities/security/WebSecurityConfig.java) | Chaîne unique stateless avec [`AuthTokenFilter`](file:///home/antigravity/AQUILA04/ELYKIA/backend/src/main/java/com/optimize/common/securities/security/jwt/AuthTokenFilter.java) couplé directement à [`JwtUtils`](file:///home/antigravity/AQUILA04/ELYKIA/backend/src/main/java/com/optimize/common/securities/security/jwt/JwtUtils.java). | Remplacer le couplage direct par une façade (`SecurityAuthFacade`) + filtre unique (`UnifiedBearerAuthenticationFilter`) et ajouter les en-têtes HTTP de sécurité (`nosniff`, `DENY`, `no-store`). |
| Invariant `Principal` & droits | [`DeviceAuthorizationFilter`](file:///home/antigravity/AQUILA04/ELYKIA/backend/src/main/java/com/optimize/common/securities/security/jwt/DeviceAuthorizationFilter.java), [`AgencyScopeFilter`](file:///home/antigravity/AQUILA04/ELYKIA/backend/src/main/java/com/optimize/common/securities/security/agency/AgencyScopeFilter.java), [`RecoveryReportAccess`](file:///home/antigravity/AQUILA04/ELYKIA/backend/src/main/java/com/optimize/elykia/carnet/application/RecoveryReportAccess.java), [`UserAuthorizedDeviceService`](file:///home/antigravity/AQUILA04/ELYKIA/backend/src/main/java/com/optimize/common/securities/service/UserAuthorizedDeviceService.java), [`DefaultSecurityAuditorAware`](file:///home/antigravity/AQUILA04/ELYKIA/backend/src/main/java/com/optimize/common/securities/config/DefaultSecurityAuditorAware.java) et [`UserService.getCurrentUser()`](file:///home/antigravity/AQUILA04/ELYKIA/backend/src/main/java/com/optimize/common/securities/security/services/UserService.java#L216-L235) attendent **impérativement** un principal [`UserDetailsImpl`](file:///home/antigravity/AQUILA04/ELYKIA/backend/src/main/java/com/optimize/common/securities/security/services/UserDetailsImpl.java) portant `profil`, `agencyId` et les permissions BDD `ROLE_*`. | La stratégie OAuth2 résoudra l'identité vers le compte local `UserAccount` (`oauth2_issuer` + `oauth2_subject`, puis fallback vérifié) et produira une `Authentication` dont le principal est **`UserDetailsImpl`**. **Zéro régression** sur les 20 modules Modulith et les `@PreAuthorize`. |
| [`AuthController`](file:///home/antigravity/AQUILA04/ELYKIA/backend/src/main/java/com/optimize/common/securities/controllers/AuthController.java) & [`UserController`](file:///home/antigravity/AQUILA04/ELYKIA/backend/src/main/java/com/optimize/common/securities/controllers/UserController.java) | `@CrossOrigin(origins = "*")` contourne la liste blanche CORS de `WebSecurityConfig`. Le `/refreshtoken` ne fait pas de rotation du refresh token ni de révocation au logout. | Supprimer `@CrossOrigin(origins = "*")`, ajouter `GET /api/auth/config`, `GET /api/auth/me` (licence + appareil + profil), `POST /api/auth/logout`, rate-limiting brute-force et rotation du refresh token. |
| Module `customer` ([`CustomerAuthService`](file:///home/antigravity/AQUILA04/ELYKIA/backend/src/main/java/com/optimize/elykia/customer/application/CustomerAuthService.java), [`CustomerRegistrationService`](file:///home/antigravity/AQUILA04/ELYKIA/backend/src/main/java/com/optimize/elykia/customer/application/CustomerRegistrationService.java), [`CustomerActivityLogService`](file:///home/antigravity/AQUILA04/ELYKIA/backend/src/main/java/com/optimize/elykia/customer/application/CustomerActivityLogService.java)) | Injection directe de `JwtUtils` pour le parcours client Téléphone + OTP SMS + PIN. | Découpler via `SecurityAuthFacade` afin que l'Espace Client fonctionne de manière transparente dans les 3 modes (`JWT`, `HYBRID`, `OAUTH2`) sans casser l'UX OTP/PIN. |
| Topologie Traefik ([`deploy/docker-compose.prod.yml`](file:///home/antigravity/AQUILA04/ELYKIA/deploy/docker-compose.prod.yml#L118-L123)) | Traefik expose le backend sous `PathPrefix(/api)` avec `stripprefix=/api`. | En mode `EMBEDDED`, l'issuer public sera `https://<host>/api` avec `server.forward-headers-strategy=framework` : `/oauth2/**` et `/.well-known/**` deviennent automatiquement accessibles sous `https://<host>/api/oauth2/**` sans casser les routes front. |
| Clients (`frontend`, `mobile`, `customer-space`) | `frontend` (Angular 21) ne rafraîchit pas encore silencieusement sur `401` et gère le SSO mobile `#sso=`. `mobile` (Ionic 9 / Capacitor 8) embarque déjà `@capacitor/browser` et `@capacitor/app`, et protège les saisies hors ligne RM sur `401`. | Implémenter un client **OIDC / PKCE `S256` natif Web Crypto** sans dépendance tierce fragile, piloté dynamiquement par `GET /api/auth/config`, préservant 100 % le local-first SQLite mobile, le filtrage `commercialUsername`, le `#sso=` RM et le parcours OTP/PIN client. |

---

## 2. Points nécessitant votre validation (`User Review Required`)

> [!IMPORTANT]
> **Découplage des clients OAuth2 publics (PKCE sans secret) & Clients natifs**
> Conformément à OAuth 2.1 / RFC 8252 / RFC 9700 :
> - Les 3 applications (`elykia-web`, `elykia-mobile`, `elykia-customer`) sont configurées en **clients publics** (`clientAuthenticationMethod = NONE`) avec **PKCE `S256` strictement obligatoire** et **aucun `client_secret` embarqué dans le JS/APK**.
> - Le grant legacy `password` (ROPC) et le flux `implicit` sont **interdits** en mode OAuth2.
> - Pour `mobile/`, la connexion OAuth2 ouvre le navigateur système sécurisé (Chrome Custom Tabs via `@capacitor/browser`) et revient sur l'app via le schéma `com.optimize.elykia://auth/callback` (jamais dans une WebView embarquée).

> [!IMPORTANT]
> **Stratégie de l'Espace Client (`customer-space`) en mode `OAUTH2`**
> Les clients finaux s'authentifient par **Téléphone + OTP SMS + Code PIN** (sans compte Keycloak employé). Le plan prévoit donc deux options cumulatives pilotées par config (`security.auth.customer-oauth2-policy`) :
> 1. **`EMBEDDED_TOKEN_EXCHANGE` (recommandé par défaut)** : le parcours UX Téléphone + OTP + PIN reste intact ; en mode `EMBEDDED`, le backend émet des tokens OAuth2 **RS256** signés par le même `JWKSource` + enregistrés dans `oauth2_authorization` (avec `aud=elykia-customer`, TTL court + refresh token rotatif révocable). En mode `EXTERNAL`, un paramètre explicite `allow-customer-pin-local-jwt=true` (par défaut `true`) autorise uniquement le profil `CLIENT` à conserver la validation de ses tokens locaux pendant que tout le personnel bascule sur Keycloak.
> 2. **`OIDC_PKCE`** : si vous configurez un realm/flux OTP+PIN dédié sur Keycloak pour les clients finaux, l'activation de `customer-oauth2-policy=OIDC_PKCE` bascule `customer-space/` sur le flux OIDC PKCE (`com.optimize.elykia.customer://auth/callback`).

> [!WARNING]
> **Fail-fast en profil `prod` & Clés cryptographiques**
> - En mode `OAUTH2` ou `HYBRID` avec `provider=EMBEDDED`, le profil `prod` **refusera de démarrer** si `SECURITY_OAUTH2_JWK_PRIVATE_KEY_PEM` n'est pas fourni (pour empêcher l'utilisation de clés RSA éphémères qui invalideraient toutes les sessions à chaque redémarrage).
> - La suppression de `@CrossOrigin(origins = "*")` sur `AuthController` et `UserController` impose que toute origine appelante (web, mobile Capacitor) figure bien dans `SECURITY_CONFIG_ALLOW_ORIGIN` (déjà configuré dans `docker-compose.prod.yml` et `docker-compose.test.yml`).

> [!NOTE]
> **Compatibilité Spring Modulith & AI Schema Catalog**
> - Toutes les nouvelles classes backend vivent exclusivement dans le module `securities` (`com.optimize.common.securities.*`), qui reste `OPEN` avec `allowedDependencies = {"entities"}` : aucun nouveau module, aucun cycle Modulith (`ModularityTests` reste à 20 modules).
> - Par mesure de sécurité, les tables `oauth2_authorization`, `oauth2_registered_client`, `oauth2_authorization_consent` et les colonnes `oauth2_*` ne seront **pas exposées** dans `backend/src/main/resources/ai/schema-catalog.json` (l'IA Text-to-SQL ne doit jamais pouvoir requêter des jetons d'authentification).

---

## 3. Architecture cible

### 3.1 Vue composants — Façade `SecurityAuthFacade` & Chaînes de filtres

```mermaid
flowchart TD
    Req["Requête HTTP\nAuthorization: Bearer <token>"] --> Dispatch{"UnifiedBearerAuthenticationFilter\n(inspecte header JOSE alg/kid)"}

    Dispatch -->|"mode ∈ {OAUTH2, HYBRID}\nalg ∈ {RS256, ES256}"| OAuthStrat["OAuth2JwtTokenStrategy\n(NimbusJwtDecoder + iss/aud/exp/skew)"]
    Dispatch -->|"mode ∈ {JWT, HYBRID}\nalg == HS256"| JwtStrat["LegacyJwtTokenStrategy\n(JwtUtils HS256)"]
    Dispatch -->|"alg == none ou interdit\nou stratégie inactive"| Reject["401 Unauthorized\n(AuthEntryPointJwt)"]

    OAuthStrat --> Provider{"security.auth.oauth2.provider"}
    Provider -->|EXTERNAL| ExtJwks["External IdP JWKS / OIDC\n(ex. Keycloak auth.optimizesolux.com)"]
    Provider -->|EMBEDDED| EmbJwks["Embedded Auth Server JWKSource\n(RSA-2048/3072 + rotation)"]

    OAuthStrat --> Resolver["OAuth2LocalUserResolver\n1. (oauth2_issuer, oauth2_subject)\n2. preferred_username / email_verified\n3. Contrôle active & ENABLED\n4. Liaison auto sécurisée"]
    JwtStrat --> Uds["UserDetailsServiceImpl\n(BDD ELYKIA)"]
    Resolver --> Uds

    Uds --> Principal["SecurityContextHolder\nPrincipal = UserDetailsImpl\n(id, username, profil, agencyId, ROLE_*)"]
    Principal --> DevFilter["DeviceAuthorizationFilter\n(X-Device-Id)"]
    DevFilter --> AgencyFilter["AgencyScopeFilter\n(AgencyContext ThreadLocal)"]
    AgencyFilter --> Controllers["Contrôleurs REST & @PreAuthorize\n(20 modules Modulith inchangés)"]
```

### 3.2 Séquence — Connexion OAuth2 PKCE + Hydratation ELYKIA (`/api/auth/me`)

```mermaid
sequenceDiagram
    autonumber
    participant Client as Client (Web / Mobile / Customer)
    participant API as Backend ELYKIA (Façade)
    participant IdP as IdP OAuth2 (Keycloak ou Embedded SAS)
    participant DB as PostgreSQL ELYKIA

    Client->>API: GET /api/auth/config?channel=web|mobile|customer
    API-->>Client: { mode, provider, oauth2Enabled, oauth2: { authorizeUrl, tokenUrl, clientId, ... } }

    Note over Client: Génère code_verifier (64B), code_challenge (S256), state, nonce
    Client->>IdP: GET /authorize?response_type=code&code_challenge=...&code_challenge_method=S256&state=...
    IdP-->>Client: Redirect callback?code=AUTH_CODE&state=STATE

    Note over Client: Vérifie state anti-CSRF
    Client->>IdP: POST /token (grant_type=authorization_code, code, code_verifier, client_id)
    IdP-->>Client: { access_token (RS256), refresh_token, id_token, expires_in }

    Client->>API: GET /api/auth/me (Bearer access_token + X-Device-Id)
    API->>API: Valide signature JWKS, iss, aud, exp
    API->>DB: Résout UserAccount (sub/issuer → username) + Permissions ROLE_* + Licence + Appareil
    API-->>Client: SessionProfileResponse { id, username, roles, profil, agencyId, deviceRestrictionActive, mustChangePassword }
    Note over Client: Hydrate session, permissions ngx-permissions / Preferences SQLite local-first
```

### 3.3 Matrice de bascule `SECURITY_AUTH_MODE` × `SECURITY_OAUTH2_PROVIDER`

| Mode (`SECURITY_AUTH_MODE`) | `POST /api/auth/signin` | `POST /api/auth/refreshtoken` | Tokens acceptés sur `/api/**` | Endpoints `/oauth2/**` & `/.well-known/**` | Usage recommandé |
|---|---|---|---|---|---|
| **`JWT`** (défaut) | Actif (HS256 + refresh rotatif) | Actif (rotation) | HS256 uniquement | Désactivés (`404`) | État actuel — zéro impact au déploiement |
| **`HYBRID`** (`EXTERNAL`) | Actif (legacy) | Actif (legacy) | RS256/ES256 (IdP externe) **OU** HS256 | Désactivés (servis par Keycloak) | Phase de migration sans coupure (Keycloak) |
| **`HYBRID`** (`EMBEDDED`) | Actif (legacy) | Actif (legacy) | RS256 (Embedded SAS) **OU** HS256 | **Actifs** (OAuth 2.1 + PKCE) | Phase de migration sans coupure (autonome) |
| **`OAUTH2`** (`EXTERNAL`) | Refusé (`410 AUTH_LEGACY_DISABLED`) | Refusé (`410`) | RS256/ES256 (IdP externe) uniquement* | Désactivés (servis par Keycloak) | Cible production SSO Keycloak |
| **`OAUTH2`** (`EMBEDDED`) | Refusé (`410 AUTH_LEGACY_DISABLED`) | Refusé (`410`) | RS256 (Embedded SAS) uniquement | **Actifs** (OAuth 2.1 + PKCE) | Cible production OAuth 2.1 autonome |

*\*Sauf exception explicite configurable `security.auth.allow-customer-pin-local-jwt=true` limitée au profil `CLIENT` si l'Espace Client conserve son authentification Téléphone + OTP + PIN sans Keycloak.*

---

## 4. Changements proposés

### Lot 1 — Backend : Dépendances Spring Boot 4.2, Propriétés, Flyway `V109` & Façade `SecurityAuthFacade`

#### [MODIFY] [pom.xml](file:///home/antigravity/AQUILA04/ELYKIA/backend/pom.xml)
Ajout des starters modulaires **Spring Boot 4.2.0 / Spring Security 7** (versions gérées par le BOM `spring-boot-starter-parent:4.2.0`) :
```xml
<!-- OAuth2 Resource Server & Embedded Authorization Server (module securities, Spring Boot 4 / Security 7) -->
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-security-oauth2-resource-server</artifactId>
</dependency>
<dependency>
    <groupId>org.springframework.boot</groupId>
    <artifactId>spring-boot-starter-security-oauth2-authorization-server</artifactId>
</dependency>
```

#### [NEW] `backend/src/main/resources/db/migration/V109__oauth2_security_facade.sql`
Migration idempotente (vérifiée contre `check-flyway-versions.py`, après `V108__tontine_self_service.sql`) :
1. Liaison d'identité externe sur `uacc` :
   - `oauth2_subject VARCHAR(255)`
   - `oauth2_issuer VARCHAR(255)`
   - `oauth2_linked_at TIMESTAMP`
   - Index unique partiel : `CREATE UNIQUE INDEX IF NOT EXISTS uq_uacc_oauth2_issuer_subject ON uacc (oauth2_issuer, oauth2_subject) WHERE oauth2_subject IS NOT NULL;`
2. Durcissement des refresh tokens existants (`refreshtoken`) :
   - `token_family VARCHAR(64)`
   - `revoked BOOLEAN NOT NULL DEFAULT FALSE`
   - `revoked_at TIMESTAMP`
   - `replaced_by_token VARCHAR(255)`
3. Persistance PostgreSQL du Spring Authorization Server (schéma officiel Spring Security 7 / SAS, préfixé `oauth2_`) :
   - `oauth2_registered_client`
   - `oauth2_authorization`
   - `oauth2_authorization_consent`

#### [MODIFY] [UserAccount.java](file:///home/antigravity/AQUILA04/ELYKIA/backend/src/main/java/com/optimize/common/securities/models/UserAccount.java) & [UserRepository.java](file:///home/antigravity/AQUILA04/ELYKIA/backend/src/main/java/com/optimize/common/securities/repository/UserRepository.java) & [RefreshToken.java](file:///home/antigravity/AQUILA04/ELYKIA/backend/src/main/java/com/optimize/common/securities/models/RefreshToken.java)
- Ajout des champs `oauth2Subject`, `oauth2Issuer`, `oauth2LinkedAt` (`@JsonIgnore`) sur `UserAccount`.
- Ajout de `findByUserAccount_oauth2IssuerAndUserAccount_oauth2Subject(String issuer, String subject)` et `findByEmailIgnoreCase(String email)` sur `UserRepository`.
- Ajout des champs `tokenFamily`, `revoked`, `revokedAt`, `replacedByToken` sur `RefreshToken` + `RefreshTokenRepository.revokeFamily(String tokenFamily)` pour la détection de réutilisation (replay attack detection).

#### [NEW] `backend/src/main/java/com/optimize/common/securities/security/facade/`
Création du package façade dans le module `securities` :
- `AuthMode.java` : enum `JWT`, `OAUTH2`, `HYBRID`.
- `OAuth2ProviderType.java` : enum `EXTERNAL`, `EMBEDDED`.
- `CustomerOAuth2Policy.java` : enum `EMBEDDED_TOKEN_EXCHANGE`, `LOCAL_PIN_COMPAT`, `OIDC_PKCE`.
- `SecurityAuthProperties.java` : `@ConfigurationProperties(prefix = "security.auth")` validé au démarrage (`@PostConstruct` / `Validator` : contrôle cohérence `mode`/`provider`, interdiction de clé RSA éphémère en `prod`, vérification taille `JWT_SECRET` ≥ 32 octets décodés quand `JWT`/`HYBRID` actif).
- `AuthenticatedTokenResult.java` : record `(Authentication authentication, AuthSource source, String issuer, String subject, String tokenId, Instant expiresAt)`.
- `ElykiaAuthenticationDetails.java` : encapsule `WebAuthenticationDetails` + métadonnées OAuth2/JWT pour l'audit.
- `TokenValidationStrategy.java` : interface SPI interne (`boolean supports(JwtHeaderHint hint)`, `Optional<AuthenticatedTokenResult> validate(String rawToken)`).
- `JwtHeaderInspector.java` : parseur ultra-léger du segment 0 (header JOSE Base64URL) pour extraire `alg` et `kid` **sans jamais faire confiance au payload**, bloquant immédiatement `alg=none` ou tout algorithme hors liste blanche (prévention *Algorithm Confusion*).
- `SecurityAuthFacade.java` (interface) & `DefaultSecurityAuthFacade.java` (implémentation) :
  - `authenticateBearerToken(String rawToken)`
  - `issueLocalToken(Authentication authentication)` (et variante pour `CustomerAuthService`)
  - `getPublicAuthConfig(String channel)`
  - `buildSessionProfile(Authentication auth, DeviceInfoDto deviceInfo, boolean enforceLicence)`
  - `logout(Authentication auth, String refreshToken)`
- `SecurityBrandingProvider.java` : interface SPI optionnelle (0 dépendance vers `company`) pour afficher nom/couleurs/logo entreprise sur la page `/oauth2/login` du serveur embarqué.

---

### Lot 2 — Backend : Adaptateurs OAuth2 (`EXTERNAL` IdP & `EMBEDDED` Authorization Server)

#### [NEW] `backend/src/main/java/com/optimize/common/securities/security/oauth2/`
- `OAuth2LocalUserResolver.java` :
  1. Recherche d'abord par `(issuer, sub)` via `UserRepository`.
  2. Sinon recherche par claim configuré (`preferred_username`, puis fallback `sub`).
  3. Fallback `email` autorisé **uniquement** si `allow-email-lookup=true` **ET** claim `email_verified == true` (empêche le détournement de compte via email non vérifié dans un IdP).
  4. Vérifie `State.ENABLED` et `Boolean.TRUE.equals(userAccount.getActive())` → sinon rejette avec `DisabledException` (`401`).
  5. Si le compte trouvé n'est pas encore lié (`oauth2Subject == null`), enregistre `(issuer, sub, now)` ; s'il est déjà lié à un **autre** `sub`, refuse la connexion (`BadCredentialsException` + log alerte sécurité).
  6. Retourne `UserDetailsImpl.build(user)` (permissions `ROLE_*`, `profil`, `agencyId` lus en BDD).
- `AudienceJwtValidator.java` : `OAuth2TokenValidator<Jwt>` vérifiant que `aud` (ou `azp` en fallback configurable Keycloak) intersecte `expected-audiences`.
- `OAuth2JwtTokenStrategy.java` : implémente `TokenValidationStrategy` pour `mode ∈ {OAUTH2, HYBRID}` ; utilise le `JwtDecoder` injecté (`externalOAuth2JwtDecoder` ou `embeddedOAuth2JwtDecoder`), valide `iss`, `aud`, `exp`/`nbf` avec `clockSkew`, et en mode `EMBEDDED` vérifie aussi que le token n'est pas révoqué dans `OAuth2AuthorizationService`.
- `LegacyJwtTokenStrategy.java` : implémente `TokenValidationStrategy` pour `mode ∈ {JWT, HYBRID}` (et option `LOCAL_PIN_COMPAT` profil `CLIENT` si activée). Encapsule `JwtUtils` (durci avec vérification explicite `HS256`).
- `ExternalOAuth2Config.java` (`@ConditionalOnExpression` : `mode != JWT && provider == EXTERNAL`) :
  - Construit le `JwtDecoder` via `NimbusJwtDecoder.withJwkSetUri(...)` ou `.withIssuerLocation(...)` avec `SignatureAlgorithm` restreints à `allowed-jws-algorithms` (`RS256`, `ES256`) + `DelegatingOAuth2TokenValidator(timestamp, issuer, audience)`.
  - Fournit un client RFC 7009 (`ExternalOAuth2RevocationClient`) pour révoquer les refresh tokens auprès de Keycloak au logout.
- `EmbeddedOAuth2AuthorizationServerConfig.java` (`@ConditionalOnExpression` : `mode != JWT && provider == EMBEDDED`) :
  - Chaîne `@Order(1)` dédiée exclusivement aux endpoints protocole OAuth2/OIDC (`/oauth2/**`, `/.well-known/**`, `/userinfo`, `/connect/**`, `/oauth2/login`), avec **CSRF actif** sur `/oauth2/login` et `X-Frame-Options: DENY` + CSP stricte.
  - `JdbcRegisteredClientRepository`, `JdbcOAuth2AuthorizationService`, `JdbcOAuth2AuthorizationConsentService` adossés à PostgreSQL (`DataSource` principal).
  - `EmbeddedOAuth2ClientRegistrar` (`ApplicationRunner`) : enregistre/met à jour idempotemment les clients publics PKCE (`elykia-web`, `elykia-mobile`, `elykia-customer`) avec :
    - `ClientAuthenticationMethod.NONE`
    - `AuthorizationGrantType.AUTHORIZATION_CODE` + `AuthorizationGrantType.REFRESH_TOKEN`
    - `requireProofKey(true)` (PKCE `S256` obligatoire)
    - `reuseRefreshTokens(false)` (rotation stricte)
    - `accessTokenTimeToLive(15m)` / `refreshTokenTimeToLive(14d)`
    - `redirectUris` strictement validées depuis la configuration (aucun wildcard).
  - `RsaJwkSourceProvider.java` :
    - Charge la clé privée RSA depuis `SECURITY_OAUTH2_JWK_PRIVATE_KEY_PEM` (PEM PKCS#8 ou Base64) ;
    - Charge optionnellement `SECURITY_OAUTH2_JWK_PREVIOUS_PUBLIC_KEY_PEM` pour assurer une **rotation de clés sans coupure** (les deux clés publiques publiées sur `/oauth2/jwks`, signature uniquement par la clé primaire) ;
    - Hors profil `prod`, si aucune clé n'est fournie, génère une paire RSA-2048 en mémoire avec un warning explicite.
  - `OAuth2TokenCustomizer<JwtEncodingContext>` : ajoute `preferred_username`, `aud`, `jti`, `elykia_profil`, `elykia_agency_id` dans les tokens émis (les droits restent résolus depuis la BDD à chaque requête pour prise en compte immédiate d'une révocation de permission).
  - `EmbeddedOAuth2LoginController.java` + template Thymeleaf `backend/src/main/resources/templates/oauth2/login.html` : formulaire de connexion propre et léger pour le mode `EMBEDDED`, utilisant `SecurityBrandingProvider` (logo/couleurs entreprise si disponible), avec contrôle de licence avant émission du code d'autorisation.

#### [NEW] `backend/src/main/java/com/optimize/common/securities/security/UnifiedBearerAuthenticationFilter.java`
Remplace l'usage direct de `AuthTokenFilter` dans `WebSecurityConfig` :
- Extrait `Authorization: Bearer <token>`.
- Délègue à `SecurityAuthFacade.authenticateBearerToken(token)`.
- Place l'`Authentication` (avec principal `UserDetailsImpl` et `ElykiaAuthenticationDetails`) dans `SecurityContextHolder`.
- En cas d'échec explicite de validation (algorithme interdit, utilisateur désactivé, token expiré/révoqué), efface le contexte et laisse `AuthEntryPointJwt` renvoyer un `401` JSON propre.
*(Note : `AuthTokenFilter` est conservé `@Deprecated` ou délégué vers `UnifiedBearerAuthenticationFilter` si des tests existants le référencent.)*

#### [MODIFY] [WebSecurityConfig.java](file:///home/antigravity/AQUILA04/ELYKIA/backend/src/main/java/com/optimize/common/securities/security/WebSecurityConfig.java)
- Annoter `filterChain` avec `@Order(2)` afin que la chaîne `@Order(1)` du serveur embarqué (si actif) matche en priorité les endpoints protocole OAuth2.
- Brancher `UnifiedBearerAuthenticationFilter` avant `UsernamePasswordAuthenticationFilter`, suivi de `DeviceAuthorizationFilter` puis `AgencyScopeFilter` (ordre inchangé).
- Autoriser publiquement `/api/auth/config` et `/api/auth/signin` / `/api/auth/refreshtoken` / `/api/auth/signup` (en gardant `/api/auth/me` et `/api/auth/logout` **authentifiés** !).
- Ajouter les en-têtes de sécurité HTTP (`contentTypeOptions`, `frameOptions().deny()`, `referrerPolicy(NO_REFERRER)`) et enrichir CORS `exposedHeaders` si nécessaire.
- Exclure les auto-configurations Spring Boot OAuth2 par défaut (`OAuth2AuthorizationServerAutoConfiguration`, `OAuth2AuthorizationServerJwtAutoConfiguration`, `OAuth2ResourceServerAutoConfiguration`) dans `application.yml` afin que seule notre façade contrôle l'activation des beans selon `security.auth.mode` et `security.auth.oauth2.provider`.

---

### Lot 3 — Backend : Endpoints Façade, Durcissement, Module `customer` & OpenAPI

#### [MODIFY] [AuthController.java](file:///home/antigravity/AQUILA04/ELYKIA/backend/src/main/java/com/optimize/common/securities/controllers/AuthController.java)
- **Supprimer `@CrossOrigin(origins = "*")`** (sécurité CORS).
- **`GET /api/auth/config`** (public, paramètre optionnel `?channel=web|mobile|customer`) : retourne `AuthClientDiscoveryResponse` (mode actif, provider, endpoints OAuth2, `clientId`, `scopes`, `pkceRequired`, `legacyPasswordLoginEnabled`, `Cache-Control: no-store`).
- **`GET /api/auth/me`** (authentifié) : retourne `SessionProfileResponse` après validation de la `DeploymentLicence`, de la date système et enregistrement/validation éventuelle de l'appareil (`X-Device-Id`, `X-Device-Label`, `X-Device-Platform`, `X-Device-Model`, `X-App-Version`).
- **`POST /api/auth/logout`** (authentifié, body optionnel `{ refreshToken }`) : révoque le refresh token (BDD locale en `JWT`, `OAuth2AuthorizationService` en `EMBEDDED`, RFC 7009 en `EXTERNAL`) et renvoie `{ loggedOut: true, endSessionUrl }`.
- **`POST /api/auth/signin` & `POST /api/auth/refreshtoken`** :
  - Si `mode == OAUTH2`, rejette immédiatement avec HTTP `410 Gone` et `{ code: "AUTH_LEGACY_DISABLED", message: "L'authentification par mot de passe local est désactivée. Utilisez OAuth2." }`.
  - En mode `JWT` / `HYBRID` :
    - Applique un **rate-limiter anti brute-force** (`AuthRateLimiter` basé sur Caffeine, ex. 10 tentatives / 5 min par `(ip, username)` → HTTP `429 Too Many Requests`).
    - `/refreshtoken` effectue désormais une **rotation du refresh token** (crée un nouveau token dans la même `tokenFamily`, marque l'ancien `revoked=true` ; si un token déjà révoqué est rejoué, **révoque toute la famille** et force la reconnexion !).

#### [MODIFY] [UserController.java](file:///home/antigravity/AQUILA04/ELYKIA/backend/src/main/java/com/optimize/common/securities/controllers/UserController.java)
- Supprimer `@CrossOrigin(origins = "*")`.
- Ajouter un endpoint admin (`@PreAuthorize("hasAuthority('ROLE_EDIT_USER')")`) `DELETE /api/v1/users/{id}/oauth2-link` pour délier manuellement le `oauth2_subject` d'un utilisateur (ex. migration de compte Keycloak).

#### [MODIFY] Module `customer` (découplage de `JwtUtils`)
- [CustomerAuthService.java](file:///home/antigravity/AQUILA04/ELYKIA/backend/src/main/java/com/optimize/elykia/customer/application/CustomerAuthService.java) & [CustomerRegistrationService.java](file:///home/antigravity/AQUILA04/ELYKIA/backend/src/main/java/com/optimize/elykia/customer/application/CustomerRegistrationService.java) :
  - Remplacer l'injection directe de `JwtUtils` par `SecurityAuthFacade` (`issueCustomerTokens(Authentication auth)` qui retourne access token + refresh token selon la politique active `JWT` / `EMBEDDED` RS256 / `LOCAL_PIN_COMPAT`).
  - Ajouter `refreshToken` optionnel dans `CustomerLoginResponse` + nouvel endpoint `POST /api/customer/auth/refresh`.
- [CustomerActivityLogService.java](file:///home/antigravity/AQUILA04/ELYKIA/backend/src/main/java/com/optimize/elykia/customer/application/CustomerActivityLogService.java) :
  - Remplacer `jwtUtils.validateJwtToken` / `jwtUtils.getUserNameFromJwtToken` dans `resolveClientIdFromBearer` par `securityAuthFacade.authenticateBearerToken(token)`.

#### [NEW] Bridge optionnel Branding (`company` → `securities`)
- `backend/src/main/java/com/optimize/elykia/company/infrastructure/CompanySecurityBrandingProvider.java` : implémente `SecurityBrandingProvider` (défini dans `securities`) en réutilisant `CompanyProfileService` → zéro dépendance inverse de `securities` vers `company`.

#### [MODIFY] [SwaggerConfig.java](file:///home/antigravity/AQUILA04/ELYKIA/backend/src/main/java/com/optimize/elykia/bootstrap/config/SwaggerConfig.java), [application.yml](file:///home/antigravity/AQUILA04/ELYKIA/backend/src/main/resources/application.yml), [application-prod.yml](file:///home/antigravity/AQUILA04/ELYKIA/backend/src/main/resources/application-prod.yml), [application-uat.yml](file:///home/antigravity/AQUILA04/ELYKIA/backend/src/main/resources/application-uat.yml), [application-formation.yml](file:///home/antigravity/AQUILA04/ELYKIA/backend/src/main/resources/application-formation.yml), [backend/src/test/resources/application.yml](file:///home/antigravity/AQUILA04/ELYKIA/backend/src/test/resources/application.yml)
- Déclarer les propriétés `security.auth.*` avec valeurs par défaut sûres (`mode: ${SECURITY_AUTH_MODE:JWT}`, `server.forward-headers-strategy: framework`).
- Ajouter le `SecurityScheme` OAuth2 (`authorizationCode` + PKCE) dans `SwaggerConfig` en plus de `bearerAuth` quand OAuth2 est actif.

---

### Lot 4 — Frontend Admin (`frontend/`, Angular 21 Standalone)

Respect strict de `frontend-lazy-loading-migration`, des 4 couches (`@core/*`, `@layout/*`, `@shared/*`, `@features/*`), des tokens `--ely-*` (0 hex) et du control flow natif (`@if`/`@for`).

#### [NEW] `frontend/src/app/core/auth/`
- `auth-config.model.ts` : interfaces `AuthClientDiscovery`, `OAuth2ClientConfig`, `SessionProfile`.
- `auth-config.service.ts` : charge `GET /api/auth/config?channel=web` au démarrage dans `provideAppInitializer` (avec fallback `JWT` si endpoint indisponible en mode dégradé/mock).
- `oidc-pkce.service.ts` : client OAuth2/OIDC PKCE `S256` pur Web Crypto (`crypto.getRandomValues` + `crypto.subtle.digest('SHA-256', ...)`), stocke `code_verifier`/`state`/`nonce`/`returnUrl` en `sessionStorage`, échange le code sur `tokenEndpoint`, gère `refreshWithOAuth2(refreshToken)` et construit l'URL de déconnexion OIDC (`end_session_endpoint`).
- `auth-config.service.spec.ts` & `oidc-pkce.service.spec.ts` (Vitest).

#### [NEW] `frontend/src/app/features/auth/callback/oauth2-callback.component.ts`
- Composant standalone lazy-loaded sur la route publique `/auth/callback` dans [`app.routes.ts`](file:///home/antigravity/AQUILA04/ELYKIA/frontend/src/app/app.routes.ts) :
  1. Vérifie `state` et `error` query params.
  2. Échange `code` + `code_verifier` via `OidcPkceService`.
  3. Appelle `GET /api/auth/me` avec le Bearer token.
  4. Persiste token, refreshToken, `authMode: 'OAUTH2'`, `idToken`, profil utilisateur + `agencyId` dans [`TokenStorageService`](file:///home/antigravity/AQUILA04/ELYKIA/frontend/src/app/shared/service/token-storage.service.ts).
  5. Hydrate [`AuthService`](file:///home/antigravity/AQUILA04/ELYKIA/frontend/src/app/features/auth/service/auth.service.ts) et redirige vers `returnUrl` (ou `/user/change-password?forced=true` si `mustChangePassword`).

#### [MODIFY] [`app.config.ts`](file:///home/antigravity/AQUILA04/ELYKIA/frontend/src/app/app.config.ts), [`app.routes.ts`](file:///home/antigravity/AQUILA04/ELYKIA/frontend/src/app/app.routes.ts), [`token-storage.service.ts`](file:///home/antigravity/AQUILA04/ELYKIA/frontend/src/app/shared/service/token-storage.service.ts), [`auth.service.ts`](file:///home/antigravity/AQUILA04/ELYKIA/frontend/src/app/features/auth/service/auth.service.ts), [`auth.interceptor.ts`](file:///home/antigravity/AQUILA04/ELYKIA/frontend/src/app/core/http/auth.interceptor.ts), [`login.component.ts`](file:///home/antigravity/AQUILA04/ELYKIA/frontend/src/app/features/auth/login/login.component.ts) (+ `.html` / `.scss`)
- `TokenStorageService` : ajout de `saveRefreshToken` / `getRefreshToken`, `saveAuthMode` / `getAuthMode`, `saveIdToken` / `getIdToken`.
- `AuthService` :
  - `loginWithOAuth2(returnUrl)` → délègue à `OidcPkceService.startLogin()`.
  - `refreshAccessToken()` avec verrou `refreshInFlight` (gère les deux modes : `/api/auth/refreshtoken` en `JWT`, `tokenEndpoint` en `OAUTH2`).
  - `logout()` : appelle `POST /api/auth/logout`, nettoie le stockage local et redirige vers `endSessionUrl` en mode `OAUTH2` (ou `/login` en `JWT`).
- `AuthInterceptor` : sur `401` hors routes publiques (`/api/auth/`, `/oauth2/`), tente **un** refresh silencieux via `AuthService.refreshAccessToken()` et rejoue la requête avant de clôturer la session.
- `LoginComponent` :
  - Préserve intégralement `tryConsumeMobileSso()` (`#sso=...` pour `RECOVERY_MANAGER`).
  - Adapte le template via `@if`:
    - `mode === 'JWT'` : formulaire identifiant/mot de passe existant inchangé.
    - `mode === 'HYBRID'` : formulaire existant + bouton SSO stylisé `--ely-*` (« Se connecter via SSO / OAuth2 »).
    - `mode === 'OAUTH2'` : écran SSO uniquement (bouton principal + message clair si erreur de retour IdP).
- Incrément de version dans `frontend/package.json` (`3.20.0` → `3.21.0`).

---

### Lot 5 — Mobile Terrain (`mobile/`, Ionic 9 / Angular 21 / Capacitor 8 — Local-First préservé)

Respect absolu des règles `mobile-local-first-architecture`, `user-specific-data-access` (`commercialUsername`) et `mobile-version-bump`.

#### [NEW] `mobile/src/app/core/services/mobile-oauth2-pkce.service.ts` (+ `.spec.ts`)
- Client OIDC/PKCE `S256` natif Capacitor :
  - Découvre la configuration via `GET ${environment.apiUrl}/api/auth/config?channel=mobile` (mis en cache dans `@capacitor/preferences` pour fonctionner hors ligne).
  - Sur Android natif (`Capacitor.isNativePlatform()`), ouvre l'URL d'autorisation dans Chrome Custom Tabs via `@capacitor/browser` (`Browser.open`) et écoute le retour via `@capacitor/app` (`App.addListener('appUrlOpen')` sur `com.optimize.elykia://auth/callback`).
  - Sur navigateur dev (`ionic serve` / Playwright), utilise la redirection standard `http://localhost:8100/auth/callback`.
  - Échange `code` + `code_verifier`, appelle `GET /api/auth/me` avec `X-Device-Id` + métadonnées appareil (`DeviceIdentityService`), et renvoie un objet `AuthResponse` strictement compatible avec `AuthService` (incluant `username`, `accessToken`, `refreshToken`, `authMode: 'OAUTH2'`, `idToken`).

#### [MODIFY] [`mobile/src/app/core/services/auth.service.ts`](file:///home/antigravity/AQUILA04/ELYKIA/mobile/src/app/core/services/auth.service.ts), [`session-expired.interceptor.ts`](file:///home/antigravity/AQUILA04/ELYKIA/mobile/src/app/core/interceptors/session-expired.interceptor.ts), page login mobile & `auth.model.ts`
- Aucune modification de SQLite, d'initialisation locale, de `SequentialSyncManager` ni du filtrage `commercialUsername`.
- `AuthService.loginWithOAuth2()` : exécute le flux PKCE, puis exécute **exactement la même** persistance `Preferences` + dispatch NgRx `AuthActions.loginSuccess` + validation d'initialisation SQLite.
- `AuthService.doRefreshAccessToken()` :
  - Si `user.authMode === 'OAUTH2'`, rafraîchit via `MobileOAuth2PkceService.refreshToken(user.refreshToken)` et persiste le nouveau couple `(accessToken, refreshToken)` (rotation) dans `Preferences`.
  - Sinon conserve l'appel `POST /api/auth/refreshtoken` existant (en persistant aussi le `refreshToken` rotatif renvoyé par le backend).
- `SESSION_EXPIRED_EXCLUSIONS` dans `session-expired.interceptor.ts` : exclut également `/oauth2/` et `/.well-known/` ; préserve intégralement la protection `rmPendingQueues.hasPending()`.
- Page de connexion mobile : affiche le bouton SSO OAuth2 en mode `HYBRID` et `OAUTH2`, et masque le formulaire mot de passe en mode `OAUTH2` pur.

#### [MODIFY] Deep links Android & Bump version mobile
- [`.github/workflows/android-config/AndroidManifest.xml`](file:///home/antigravity/AQUILA04/ELYKIA/.github/workflows/android-config/AndroidManifest.xml) & [`.github/workflows/android-config-prod/AndroidManifest.xml`](file:///home/antigravity/AQUILA04/ELYKIA/.github/workflows/android-config-prod/AndroidManifest.xml) : ajout de l'`<intent-filter>` custom scheme `com.optimize.elykia://auth/callback`.
- Bump simultané (`3.5.1` → `3.6.0`) dans `mobile/package.json`, `mobile/src/environments/environment.ts`, `mobile/src/environments/environment.prod.ts`.

---

### Lot 6 — Espace Client (`customer-space/`, Ionic 8 / Angular 20 / Capacitor 8)

#### [NEW] `customer-space/src/app/core/services/customer-auth-config.service.ts` & `customer-oauth2-pkce.service.ts` (+ `.spec.ts`)
- Interroge `GET /api/auth/config?channel=customer` (cache + fallback silencieux sur le flux OTP/PIN natif).
- Supporte le flux PKCE (`com.optimize.elykia.customer://auth/callback`) uniquement si `customerOAuth2Policy === 'OIDC_PKCE'`.

#### [MODIFY] [`customer-auth.model.ts`](file:///home/antigravity/AQUILA04/ELYKIA/customer-space/src/app/shared/models/customer-auth.model.ts), [`customer-session.service.ts`](file:///home/antigravity/AQUILA04/ELYKIA/customer-space/src/app/shared/services/customer-session.service.ts), [`customer-auth.interceptor.ts`](file:///home/antigravity/AQUILA04/ELYKIA/customer-space/src/app/core/interceptors/customer-auth.interceptor.ts), [`auth.page.ts`](file:///home/antigravity/AQUILA04/ELYKIA/customer-space/src/app/features/auth/auth.page.ts)
- Ajout de `refreshToken?: string` et `authMode?: 'JWT' | 'OAUTH2'` sur `CustomerLoginResponse` et `CustomerSession`.
- `CustomerAuthInterceptor` : gestion d'un refresh silencieux sur `401` (`POST /api/customer/auth/refresh` ou OAuth2 token endpoint selon `authMode`) avant déconnexion.
- Préservation intégrale du wizard Téléphone → OTP SMS → PIN dans `auth.page.*` (mobile + desktop).
- Deep link `com.optimize.elykia.customer://auth/callback` dans `.github/workflows/android-config-customer-space/AndroidManifest.xml`.
- Incrément de version dans `customer-space/package.json` (`0.19.1` → `0.20.0`).

---

### Lot 7 — Infra Contabo, Documentation, Guide Utilisateur + RAG, Changelog & Memory Bank

#### [MODIFY] [`deploy/docker-compose.prod.yml`](file:///home/antigravity/AQUILA04/ELYKIA/deploy/docker-compose.prod.yml) & [`deploy/docker-compose.test.yml`](file:///home/antigravity/AQUILA04/ELYKIA/deploy/docker-compose.test.yml)
- Déclaration explicite des variables d'environnement avec défaut rétrocompatible `SECURITY_AUTH_MODE: ${SECURITY_AUTH_MODE:-JWT}` :
  - `SECURITY_OAUTH2_PROVIDER` (`EXTERNAL` par défaut)
  - `SECURITY_OAUTH2_ISSUER_URI`, `SECURITY_OAUTH2_JWK_SET_URI`, `SECURITY_OAUTH2_EXPECTED_AUDIENCES`, `SECURITY_OAUTH2_ENFORCE_AUDIENCE`
  - `SECURITY_OAUTH2_EMBEDDED_ISSUER`, `SECURITY_OAUTH2_JWK_PRIVATE_KEY_PEM`, `SECURITY_OAUTH2_JWK_PREVIOUS_PUBLIC_KEY_PEM`
  - `SECURITY_OAUTH2_WEB_REDIRECT_URIS`, `SECURITY_OAUTH2_MOBILE_REDIRECT_URIS`, `SECURITY_OAUTH2_CUSTOMER_REDIRECT_URIS`

#### [NEW] Documentation & Architecture
- `docs/adr/ADR-003-oauth2-security-facade.md` : décision d'architecture, choix du principal `UserDetailsImpl`, gestion de `EXTERNAL` vs `EMBEDDED`, stratégie Espace Client.
- `docs/security-oauth2-migration.md` : runbook complet d'exploitation :
  1. Configuration d'un realm Keycloak (`elykia`) avec 3 clients publics PKCE (`elykia-web`, `elykia-mobile`, `elykia-customer`) + mapping `aud`.
  2. Génération et rotation sans coupure des clés RSA en mode `EMBEDDED`.
  3. Procédure de bascule zéro-downtime : `JWT` → `HYBRID` (déploiement clients) → `OAUTH2` (coupure du legacy) → rollback immédiat si besoin (`SECURITY_AUTH_MODE=JWT`).
- Copie du plan dans `.cursor/plans/oauth2_security_facade.plan.md` (règle `include-cursor-plans-in-commits`).

#### [MODIFY] Guide Utilisateur, RAG, Changelog & Memory Bank
- Mise à jour de `user-guide/docs/` (connexion SSO / OAuth2 Web & Mobile, déliaison SSO administrateur) + régénération de l'index RAG (`python user-guide/generate_rag_index.py` → `backend/src/main/resources/ai/user-guide-index.json`).
- Mise à jour de `docs/CHANGELOG.md` (Backend `2.36.0`, Frontend `3.21.0`, Mobile `3.6.0`, Customer-space `0.20.0`, Docs & Infra).
- Mise à jour de `memory-bank/activeContext.md`, `memory-bank/systemPatterns.md`, `memory-bank/decisions.md` et `memory-bank/techContext.md`.

---

## 5. Plan de vérification

### 5.1 Tests automatisés

#### Backend (`backend/`)
- **Tests unitaires sécurité (nouveaux)** :
  - `JwtHeaderInspectorTest` : rejet de `alg=none`, algorithmes non whitelistés, routage strict `HS256` vs `RS256`/`ES256`.
  - `AudienceJwtValidatorTest` : rejet audience absente/erronée, acceptation audience attendue.
  - `OAuth2LocalUserResolverTest` : résolution `(issuer, sub)`, fallback `preferred_username`, rejet `email_verified=false`, rejet utilisateur `DISABLED`/`active=false`, rejet conflit de liaison `sub`, liaison automatique sécurisée.
  - `DefaultSecurityAuthFacadeTest` : comportements dans les 3 modes (`JWT`, `HYBRID`, `OAUTH2`), désactivation `/signin` en `OAUTH2`, rotation & détection de réutilisation des refresh tokens.
  - `RsaJwkSourceProviderTest` : chargement PEM, rotation double clé (primaire + précédente), fail-fast en profil `prod` sans clé.
  - `AuthRateLimiterTest` : blocage `429` après dépassement du seuil.
- **Tests d'intégration Spring Boot + Testcontainers PostgreSQL (nouveaux)** :
  - `SecurityAuthModeJwtIntegrationTest` : rétrocompatibilité complète en `SECURITY_AUTH_MODE=JWT` (`signin`, `refreshtoken` rotatif, `me`, `logout`, `AgencyScopeFilter`, `DeviceAuthorizationFilter`, `CustomerAuthService`).
  - `SecurityAuthModeHybridExternalIntegrationTest` : serveur JWKS RSA mocké localement ; accepte simultanément un JWT HS256 legacy et un JWT RS256 externe, hydrate `UserDetailsImpl` + `ROLE_*` + `agencyId`, rejette un token HS256 forgé avec la clé publique RSA (*algorithm confusion*), rejette mauvaise audience.
  - `SecurityAuthModeEmbeddedOAuth2IntegrationTest` : flux complet **OAuth 2.1 Authorization Code + PKCE `S256`** sur le serveur embarqué (rejet sans PKCE, rejet PKCE `plain`, échange code → `access_token` RS256 + `refresh_token`, appel `/api/auth/me` et endpoint protégé `@PreAuthorize`, rotation du refresh token, révocation `/oauth2/revoke`, rejet `/api/auth/signin` en `410`).
- **Commandes de validation** :
  ```bash
  # Garde-fou Flyway
  python3 .github/scripts/check-flyway-versions.py

  # Tests backend + ModularityTests + JaCoCo quality gates
  cd backend && mvn test
  cd backend && mvn verify -DskipITs=false
  ```

#### Frontend Admin (`frontend/`)
```bash
cd frontend && npm run test:ci
cd frontend && npm run check:architecture && npm run check:lazy-loading && npm run check:design-tokens
cd frontend && npm run build
```
- Nouveaux tests Vitest : `auth-config.service.spec.ts`, `oidc-pkce.service.spec.ts`, `oauth2-callback.component.spec.ts`, mise à jour `auth.interceptor.spec.ts` (refresh silencieux sur 401) et `login.component.spec.ts` (modes `JWT` / `HYBRID` / `OAUTH2` + préservation `#sso=`).

#### Mobile Terrain (`mobile/`)
```bash
cd mobile && npm run test:ci
cd mobile && npm run build
```
- Nouveaux tests Vitest : `mobile-oauth2-pkce.service.spec.ts`, mise à jour `auth-unauthorized.spec.ts` et `session-expired.interceptor.spec.ts` (refresh OAuth2 + préservation file RM hors ligne).

#### Espace Client (`customer-space/`)
```bash
cd customer-space && npm run test:unit
cd customer-space && npm run build
```
- Nouveaux tests Karma/Jasmine : `customer-auth-config.service.spec.ts`, `customer-oauth2-pkce.service.spec.ts`, refresh silencieux dans `customer-auth.interceptor.spec.ts`.

### 5.2 Vérification manuelle (recette)
1. **Mode `JWT` (défaut)** : démarrer le backend sans nouvelle variable OAuth2 → vérifier que `GET /api/auth/config` renvoie `mode: "JWT"` et que les connexions Web, Mobile et Espace Client fonctionnent à l'identique.
2. **Mode `HYBRID` + `EMBEDDED`** : démarrer avec `SECURITY_AUTH_MODE=HYBRID` et `SECURITY_OAUTH2_PROVIDER=EMBEDDED` → vérifier :
   - découverte `GET /.well-known/openid-configuration` et `GET /oauth2/jwks`,
   - connexion Web par bouton SSO (redirection PKCE → login → `/auth/callback` → `/api/auth/me` → accès aux modules avec permissions `ROLE_*`),
   - maintien d'une session legacy JWT en parallèle,
   - déconnexion propre + révocation du refresh token.
3. **Mode `OAUTH2` + `EXTERNAL` (Keycloak)** : pointer `SECURITY_OAUTH2_ISSUER_URI` vers le realm Keycloak test → vérifier que `/api/auth/signin` répond `410`, que le login SSO fonctionne et que la désactivation d'un utilisateur dans ELYKIA bloque immédiatement ses appels API.
4. **Migration Flyway réelle sur PostgreSQL 15** : vérifier l'application de `V109__oauth2_security_facade.sql` sans erreur (`ddl-auto=validate`).
