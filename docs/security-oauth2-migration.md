# Guide d'exploitation & bascule JWT ↔ OAuth2 / OIDC

Ce guide explique comment configurer et basculer ELYKIA entre le **JWT HS256 historique** et **OAuth2 / OIDC** (Keycloak externe ou serveur d'autorisation embarqué), sans interruption de service.

## 1. Variables d'environnement principales

| Variable | Valeurs | Défaut | Rôle |
|---|---|---|---|
| `SECURITY_AUTH_MODE` | `JWT` \| `HYBRID` \| `OAUTH2` | `JWT` | Mode de fonctionnement de la façade |
| `SECURITY_OAUTH2_PROVIDER` | `EXTERNAL` \| `EMBEDDED` | `EXTERNAL` | Fournisseur OAuth2 actif en `HYBRID`/`OAUTH2` |
| `SECURITY_CUSTOMER_OAUTH2_POLICY` | `EMBEDDED_TOKEN_EXCHANGE` \| `LOCAL_PIN_COMPAT` \| `OIDC_PKCE` | `EMBEDDED_TOKEN_EXCHANGE` | Stratégie du canal Espace Client (OTP + PIN) |
| `SECURITY_ALLOW_CUSTOMER_PIN_LOCAL_JWT` | `true` \| `false` | `true` | Autorise le profil `CLIENT` à conserver OTP/PIN local en `OAUTH2 + EXTERNAL` |
| `SECURITY_ROTATE_LEGACY_REFRESH_TOKEN` | `true` \| `false` | `true` | Active la rotation + détection de replay sur `/api/auth/refreshtoken` |

## 2. Option A — Configuration avec Keycloak (`SECURITY_OAUTH2_PROVIDER=EXTERNAL`)

1. Créer un realm (ex. `elykia`) sur `https://auth.optimizesolux.com`.
2. Créer 3 clients **publics** (`Client authentication = OFF`, `Standard flow = ON`, `Direct access grants = OFF`, `PKCE Code Challenge Method = S256`) :
   - **`elykia-web`** :
     - Valid redirect URIs : `https://elykia.amenouveve-yaveh.com/auth/callback`
     - Valid post logout redirect URIs : `https://elykia.amenouveve-yaveh.com/login`
     - Web origins : `https://elykia.amenouveve-yaveh.com`
   - **`elykia-mobile`** :
     - Valid redirect URIs : `com.optimize.elykia://auth/callback`
     - Valid post logout redirect URIs : `com.optimize.elykia://auth/logout`
   - **`elykia-customer`** (si `OIDC_PKCE` activé pour l'Espace Client) :
     - Valid redirect URIs : `com.optimize.elykia.customer://auth/callback`, `https://clients.amenouveve-yaveh.com/auth/callback`
3. Ajouter un **Audience Mapper** sur les clients Keycloak pour inclure `elykia-api` dans le claim `aud` (ou conserver `elykia-web`/`elykia-mobile` dans `SECURITY_OAUTH2_EXPECTED_AUDIENCES`).
4. Renseigner dans `/opt/elykia/prod/.env` :
   ```env
   SECURITY_AUTH_MODE=HYBRID
   SECURITY_OAUTH2_PROVIDER=EXTERNAL
   SECURITY_OAUTH2_ISSUER_URI=https://auth.optimizesolux.com/realms/elykia
   SECURITY_OAUTH2_EXPECTED_AUDIENCES=elykia-api,elykia-web,elykia-mobile,elykia-customer
   ```

## 3. Option B — Serveur OAuth 2.1 embarqué (`SECURITY_OAUTH2_PROVIDER=EMBEDDED`)

Aucune dépendance à un serveur Keycloak externe. Les endpoints `/.well-known/openid-configuration`, `/oauth2/authorize`, `/oauth2/token`, `/oauth2/jwks`, `/oauth2/revoke`, `/oauth2/login` et `/connect/logout` sont servis directement par le backend ELYKIA (derrière Traefik sous `https://<host>/api`).

### Générer la paire de clés RSA-2048 (obligatoire en `prod`)

```bash
openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 -out elykia-oauth2-private.pem
openssl rsa -in elykia-oauth2-private.pem -pubout -out elykia-oauth2-public.pem
# Encoder la clé privée en une ligne Base64 pour .env :
base64 -w 0 elykia-oauth2-private.pem
```

Renseigner dans `/opt/elykia/prod/.env` :
```env
SECURITY_AUTH_MODE=HYBRID
SECURITY_OAUTH2_PROVIDER=EMBEDDED
SECURITY_OAUTH2_EMBEDDED_ISSUER=https://elykia.amenouveve-yaveh.com/api
SECURITY_OAUTH2_JWK_KEY_ID=elykia-rsa-2026-01
SECURITY_OAUTH2_JWK_PRIVATE_KEY_PEM=<base64-du-pem-pkcs8>
```

### Rotation de clé RSA sans coupure

1. Générer la nouvelle paire (`key-v2`).
2. Copier l'ancienne clé **publique** (`key-v1.pub`, Base64) dans `SECURITY_OAUTH2_JWK_PREVIOUS_PUBLIC_KEY_PEM` et son `kid` dans `SECURITY_OAUTH2_JWK_PREVIOUS_KEY_ID`.
3. Placer la nouvelle clé privée dans `SECURITY_OAUTH2_JWK_PRIVATE_KEY_PEM` avec un nouveau `SECURITY_OAUTH2_JWK_KEY_ID`.
4. Redémarrer le backend : `/oauth2/jwks` publie les deux clés publiques ; les nouveaux jetons sont signés par `v2` tandis que les jetons `v1` restent valides jusqu'à expiration (15 min).
5. Une fois la fenêtre expirée, retirer `SECURITY_OAUTH2_JWK_PREVIOUS_PUBLIC_KEY_PEM`.

## 4. Procédure de bascule zéro-downtime & Rollback

1. **Étape 1 (`JWT`)** : Déployer le code backend (`V109` appliquée par Flyway), frontend (`3.21.0`), mobile (`3.6.0`) et espace client (`0.20.0`) avec `SECURITY_AUTH_MODE=JWT`. Aucun changement visible pour les utilisateurs.
2. **Étape 2 (`HYBRID`)** : Passer `SECURITY_AUTH_MODE=HYBRID` + config `EXTERNAL` ou `EMBEDDED`. Les clients affichent le bouton SSO OAuth2 tout en acceptant les sessions JWT déjà ouvertes sur les téléphones terrain.
3. **Étape 3 (`OAUTH2`)** : Une fois tous les appareils migrés, passer `SECURITY_AUTH_MODE=OAUTH2`. Les endpoints `/api/auth/signin` et `/api/auth/refreshtoken` répondent `410 Gone (AUTH_LEGACY_DISABLED)`.
4. **Rollback immédiat** : Repasser `SECURITY_AUTH_MODE=JWT` (ou `HYBRID`) dans `.env` et redémarrer le conteneur backend.
5. **Déliaison d'un compte utilisateur** : Si un identifiant externe change dans Keycloak, un administrateur (`ROLE_EDIT_USER`) peut réinitialiser la liaison via `DELETE /api/v1/users/{id}/oauth2-link`.
