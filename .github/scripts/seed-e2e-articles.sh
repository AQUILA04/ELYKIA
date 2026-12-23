#!/usr/bin/env bash
# Seed articles de référence pour les tests E2E (environnement vierge).
# Idempotent : les INSERT utilisent ON CONFLICT DO NOTHING (ex-migration Flyway V14, archivée dans db/legacy).
set -euo pipefail

SCRIPT_DIR="$(cd "$(dirname "${BASH_SOURCE[0]}")" && pwd)"
REPO_ROOT="$(cd "$SCRIPT_DIR/../.." && pwd)"
SQL_FILE="$REPO_ROOT/backend/src/main/resources/db/legacy/V14__insert_articles.sql"

PGHOST="${PGHOST:-localhost}"
PGPORT="${PGPORT:-5432}"
PGUSER="${PGUSER:-oec}"
if [[ -z "${PGPASSWORD:-}" ]]; then
  echo "PGPASSWORD est requis (mot de passe du rôle Postgres de test)." >&2
  exit 1
fi
PGDATABASE="${PGDATABASE:-oec}"
MIN_ENABLED_WITH_STOCK="${MIN_ENABLED_WITH_STOCK:-1}"

if [ ! -f "$SQL_FILE" ]; then
  echo "Fichier SQL introuvable : $SQL_FILE" >&2
  exit 1
fi

export PGPASSWORD

# E2E : Flyway V000+V001 sur une base existante, ou Hibernate ddl-auto=update en local.
# packaging_type est NOT NULL sans DEFAULT PostgreSQL. Les INSERT V14 ne la
# renseignent pas — on pose le défaut avant le seed.
psql -h "$PGHOST" -p "$PGPORT" -U "$PGUSER" -d "$PGDATABASE" -v ON_ERROR_STOP=1 <<'SQL'
DO $$
BEGIN
  IF EXISTS (
    SELECT 1 FROM information_schema.columns
    WHERE table_schema = 'public' AND table_name = 'articles' AND column_name = 'packaging_type'
  ) THEN
    ALTER TABLE public.articles ALTER COLUMN packaging_type SET DEFAULT 'NONE';
    UPDATE public.articles SET packaging_type = 'NONE' WHERE packaging_type IS NULL;
  END IF;
END $$;
SQL

echo "Application des INSERT articles depuis $SQL_FILE sur $PGHOST:$PGPORT/$PGDATABASE ..."
grep '^INSERT INTO public.articles' "$SQL_FILE" | psql -h "$PGHOST" -p "$PGPORT" -U "$PGUSER" -d "$PGDATABASE" \
  -v ON_ERROR_STOP=1

SEQ_EXISTS=$(psql -h "$PGHOST" -p "$PGPORT" -U "$PGUSER" -d "$PGDATABASE" -tAc \
  "SELECT 1 FROM pg_class WHERE relname = 'articles_id_seq' AND relkind = 'S';" | tr -d '[:space:]')
if [ "$SEQ_EXISTS" = "1" ]; then
  psql -h "$PGHOST" -p "$PGPORT" -U "$PGUSER" -d "$PGDATABASE" \
    -c "SELECT pg_catalog.setval('public.articles_id_seq', (SELECT COALESCE(MAX(id), 1) FROM articles), true);"
fi

ENABLED_COUNT=$(psql -h "$PGHOST" -p "$PGPORT" -U "$PGUSER" -d "$PGDATABASE" -tAc \
  "SELECT COUNT(*) FROM articles WHERE visibility = 'ENABLED';" | tr -d '[:space:]')

echo "Articles ENABLED en base : $ENABLED_COUNT"

if [ "${ENABLED_COUNT:-0}" -lt "$MIN_ENABLED_WITH_STOCK" ]; then
  echo "Échec : au moins $MIN_ENABLED_WITH_STOCK article ENABLED attendu pour les E2E." >&2
  exit 1
fi

WITH_STOCK=$(psql -h "$PGHOST" -p "$PGPORT" -U "$PGUSER" -d "$PGDATABASE" -tAc \
  "SELECT COUNT(*) FROM articles WHERE visibility = 'ENABLED' AND stock_quantity >= 20;" | tr -d '[:space:]')

echo "Articles ENABLED avec stock >= 20 : $WITH_STOCK"

if [ "${WITH_STOCK:-0}" -lt 1 ]; then
  echo "Avertissement : aucun article avec stock >= 20 ; ensureArticleWithStock fera une entrée stock." >&2
fi

# Renseigner current_agency_id = DEFAULT pour les profils terrain seedés après V069
psql -h "$PGHOST" -p "$PGPORT" -U "$PGUSER" -d "$PGDATABASE" -v ON_ERROR_STOP=1 <<'SQL'
UPDATE uacc
   SET current_agency_id = (SELECT id FROM agency WHERE code = 'DEFAULT' LIMIT 1)
 WHERE current_agency_id IS NULL
   AND (
        accuser IN ('secret001', 'mag001', 'recov001', 'COM020', 'ges003', 'manager')
        OR accuser LIKE 'COM%'
   );
INSERT INTO upro_perms (proid, permid)
SELECT pr.proid, pm.permid
  FROM upro pr, uperm pm
 WHERE pr.name = 'SECRETARY'
   AND pm.permnam = 'ROLE_CASH_REGISTER_MANAGE'
ON CONFLICT DO NOTHING;
INSERT INTO uacc_perms (accid, permid)
SELECT a.accid, pm.permid
  FROM uacc a, uperm pm
 WHERE a.accuser = 'secret001'
   AND pm.permnam = 'ROLE_CASH_REGISTER_MANAGE'
ON CONFLICT DO NOTHING;
SQL

echo "Seed articles E2E terminé."
