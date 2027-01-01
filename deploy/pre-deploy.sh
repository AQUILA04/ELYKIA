#!/usr/bin/env bash
set -euo pipefail

# Usage: pre-deploy.sh <env> [backend_image]
#
# Prépare le serveur avant un déploiement (test ou prod). Appelé par deploy.sh.
# Peut être relancé sans risque : rien d'existant n'est remplacé.
# Aucun secret n'est affiché (les journaux de la CD sont publics).
#
#   1. contrôle des secrets obligatoires ;
#   2. ELYKIA_AI_ENCRYPTION_KEY et clé de signature OAuth2 générées si elles manquent ;
#   3. POSTGRES_IMAGE (pgvector) choisie selon la Debian de la base existante ;
#   4. sauvegarde de la base avant une nouvelle version du backend.
#
# Toute erreur arrête le déploiement avant le remplacement des conteneurs.

ENV="${1:?env required (test|prod)}"
NEW_BACKEND_IMAGE="${2:-}"

case "$ENV" in
  test|prod) ;;
  *) echo "pre-deploy: rien à préparer pour l'environnement '$ENV'."; exit 0 ;;
esac

ROOT_DIR="$(cd "$(dirname "$0")" && pwd)"
# shellcheck source=lib/stack.sh
source "$ROOT_DIR/lib/stack.sh"

STACK_DIR="$(elykia_stack_dir "$ENV")"
ENV_FILE="$(elykia_stack_env_file "$ENV")"
DB_CONTAINER="elykia-$ENV-db"
DB_VOLUME="elykia-${ENV}_db_data"
# Image utilisée avant le passage à pgvector.
LEGACY_DB_IMAGE="postgres:15"

log() { echo "pre-deploy[$ENV]: $*"; }
fail() { echo "pre-deploy[$ENV]: ERREUR: $*" >&2; exit 1; }

if [[ ! -f "$ENV_FILE" ]]; then
  log "$ENV_FILE absent : rien à préparer."
  exit 0
fi

# Dernière valeur d'une clé du .env, sans guillemets ni retour chariot.
env_value() {
  local value
  value="$(sed -n "s/^$1=//p" "$ENV_FILE" | tail -n 1 | tr -d '\r')"
  value="${value%\"}"; value="${value#\"}"
  value="${value%\'}"; value="${value#\'}"
  printf '%s' "$value"
}

# Écrit KEY=value sans passer la valeur à une commande externe (visible via ps).
# Réécrit le contenu en place : les droits et le propriétaire du fichier sont conservés.
env_write() {
  local key="$1" value="$2" tmp
  tmp="$(mktemp)"
  grep -v "^${key}=" "$ENV_FILE" > "$tmp" || true
  if [[ -s "$tmp" && -n "$(tail -c 1 "$tmp")" ]]; then
    echo >> "$tmp"
  fi
  printf '%s=%s\n' "$key" "$value" >> "$tmp"
  cat "$tmp" > "$ENV_FILE"
  rm -f "$tmp"
}

# --- 1. Contrôles -----------------------------------------------------------
check_secrets() {
  [[ -n "$(env_value JWT_SECRET)" ]] \
    || fail "JWT_SECRET est vide dans $ENV_FILE (openssl rand -base64 48)."

  local sa_path
  sa_path="$(env_value GCP_VERTEX_SA_PATH)"
  sa_path="${sa_path:-/opt/elykia/secrets/vertex-ai-sa.json}"
  if [[ ! -f "$sa_path" && -z "$(env_value GEMINI_API_KEY)" ]]; then
    log "AVERTISSEMENT: ni compte de service Vertex ($sa_path) ni GEMINI_API_KEY : l'IA ne répondra pas."
  fi
}

# --- 2. Clé de chiffrement des clés API -------------------------------------
ensure_encryption_key() {
  if [[ -n "$(env_value ELYKIA_AI_ENCRYPTION_KEY)" ]]; then
    log "ELYKIA_AI_ENCRYPTION_KEY déjà définie."
    return 0
  fi

  local key
  if command -v openssl >/dev/null 2>&1; then
    key="$(openssl rand -base64 32)"
  else
    key="$(head -c 32 /dev/urandom | base64)"
  fi
  [[ "${#key}" -ge 40 ]] || fail "impossible de générer ELYKIA_AI_ENCRYPTION_KEY."

  env_write ELYKIA_AI_ENCRYPTION_KEY "$key"
  log "ELYKIA_AI_ENCRYPTION_KEY générée dans $ENV_FILE. Copiez-la en lieu sûr et ne la changez plus."
}

# Sans cette clé le backend ne démarre pas (serveur OAuth2 embarqué). La changer
# déconnecte tout le monde : elle n'est générée que si elle manque.
ensure_signing_key() {
  if [[ -n "$(env_value SECURITY_OAUTH2_JWK_PRIVATE_KEY_PEM)" ]]; then
    log "SECURITY_OAUTH2_JWK_PRIVATE_KEY_PEM déjà définie."
    return 0
  fi

  command -v openssl >/dev/null 2>&1 \
    || fail "openssl est absent : renseignez SECURITY_OAUTH2_JWK_PRIVATE_KEY_PEM dans $ENV_FILE."

  local key
  # PEM encodé en Base64 : une seule ligne dans le .env.
  key="$(openssl genpkey -algorithm RSA -pkeyopt rsa_keygen_bits:2048 2>/dev/null | base64 | tr -d '\r\n')"
  [[ "${#key}" -ge 1500 ]] || fail "impossible de générer SECURITY_OAUTH2_JWK_PRIVATE_KEY_PEM."

  env_write SECURITY_OAUTH2_JWK_PRIVATE_KEY_PEM "$key"
  log "SECURITY_OAUTH2_JWK_PRIVATE_KEY_PEM générée dans $ENV_FILE. Copiez-la en lieu sûr."
}

has_database() {
  docker volume inspect "$DB_VOLUME" >/dev/null 2>&1
}

# --- 3. Image PostgreSQL ----------------------------------------------------
# Les index texte dépendent de la libc : l'image pgvector doit garder la même Debian.
ensure_postgres_image() {
  if [[ -n "$(env_value POSTGRES_IMAGE)" ]]; then
    log "POSTGRES_IMAGE déjà définie : $(env_value POSTGRES_IMAGE)"
    return 0
  fi
  if ! has_database; then
    log "Aucune base existante : image PostgreSQL par défaut."
    return 0
  fi

  local image
  image="$(docker inspect -f '{{.Image}}' "$DB_CONTAINER" 2>/dev/null || true)"
  if [[ -z "$image" ]]; then
    # Stack arrêtée (conteneur supprimé) : l'ancienne image est encore sur le serveur.
    docker image inspect "$LEGACY_DB_IMAGE" >/dev/null 2>&1 \
      || fail "Debian de la base inconnue (ni conteneur $DB_CONTAINER ni image $LEGACY_DB_IMAGE). Définissez POSTGRES_IMAGE dans $ENV_FILE."
    image="$LEGACY_DB_IMAGE"
  fi

  local codename
  codename="$(docker run --rm --network none --entrypoint cat "$image" /etc/os-release \
    | sed -n 's/^VERSION_CODENAME=//p' | tr -d '\r"')"

  case "$codename" in
    bookworm|trixie) ;;
    *) fail "Debian '$codename' non prévue. Définissez POSTGRES_IMAGE dans $ENV_FILE." ;;
  esac

  env_write POSTGRES_IMAGE "pgvector/pgvector:pg15-$codename"
  log "POSTGRES_IMAGE=pgvector/pgvector:pg15-$codename (base actuelle sous Debian $codename)."
}

# --- 4. Sauvegarde ----------------------------------------------------------
backup_database() {
  if ! has_database; then
    log "Aucune base existante : pas de sauvegarde."
    return 0
  fi

  local current="$STACK_DIR/releases/${ENV}_current.txt" deployed=""
  if [[ -f "$current" ]]; then
    deployed="$(sed -n 's/^BACKEND_IMAGE=//p' "$current")"
  fi
  local target="${NEW_BACKEND_IMAGE:-$(env_value BACKEND_IMAGE)}"
  if [[ -n "$deployed" && "$deployed" == "$target" ]]; then
    log "Backend inchangé : pas de sauvegarde."
    return 0
  fi

  if [[ "$(docker inspect -f '{{.State.Running}}' "$DB_CONTAINER" 2>/dev/null || true)" != "true" ]]; then
    log "Démarrage de la base pour la sauvegarde."
    elykia_compose "$ROOT_DIR" "$ENV" up -d db
  fi

  local user db attempt
  user="$(env_value POSTGRES_USER)"
  db="$(env_value POSTGRES_DB)"
  for attempt in $(seq 1 30); do
    if docker exec "$DB_CONTAINER" pg_isready -h 127.0.0.1 -U "$user" -d "$db" >/dev/null 2>&1; then
      break
    fi
    [[ "$attempt" -lt 30 ]] || fail "la base ne répond pas : pas de sauvegarde, déploiement arrêté."
    sleep 2
  done

  local backup_root="${BACKUP_ROOT:-/var/backups/elykia}"
  if ! mkdir -p "$backup_root" 2>/dev/null || [[ ! -w "$backup_root" ]]; then
    backup_root="$STACK_DIR/backups"
    mkdir -p "$backup_root"
    log "Dossier de sauvegarde habituel non accessible : utilisation de $backup_root."
  fi

  BACKUP_ROOT="$backup_root" bash "$ROOT_DIR/db_backup.sh" "$ENV" "$DB_CONTAINER" \
    || fail "la sauvegarde a échoué : déploiement arrêté."
}

check_secrets
ensure_encryption_key
ensure_signing_key
ensure_postgres_image
backup_database
log "Serveur prêt."
