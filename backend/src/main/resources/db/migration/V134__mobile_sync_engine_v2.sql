-- ============================================================================
-- V134 — Mobile Sync Engine v2
--   1. Identité universelle immuable `sync_uid UUID` sur les tables synchronisées
--      (élimine id_mappings et les réécritures de clés primaires en cascade).
--   2. Backfill déterministe `elykia_legacy_sync_uid(entity_type, server_id)`
--      identique au générateur TypeScript mobile pour migration offline v52->v53.
--   3. Change Log monotone PostgreSQL `mobile_sync_event` (seq + xid8) avec
--      triggers AFTER INSERT/UPDATE/DELETE couvrant aussi bulk SQL / relais.
--   4. Idempotence universelle `mobile_mutation_receipt` + `mobile_uid_alias`.
--   5. Rétention par défaut : 35 jours (`mobile_sync_meta`).
-- ============================================================================

-- ----------------------------------------------------------------------------
-- 1. Fonction déterministe pour backfill historique (sans extension externe)
-- ----------------------------------------------------------------------------
CREATE OR REPLACE FUNCTION public.elykia_legacy_sync_uid(p_entity_type TEXT, p_server_id BIGINT)
RETURNS UUID
LANGUAGE SQL
IMMUTABLE
STRICT
AS $$
    SELECT (
        substr(h, 1, 8) || '-' ||
        substr(h, 9, 4) || '-' ||
        '5' || substr(h, 14, 3) || '-' ||
        lpad(to_hex((('x' || substr(h, 17, 2))::bit(8)::int & 63) | 128), 2, '0') || substr(h, 19, 2) || '-' ||
        substr(h, 21, 12)
    )::UUID
    FROM (
        SELECT md5('elykia:sync:v2:' || lower(trim(p_entity_type)) || ':' || p_server_id::TEXT) AS h
    ) s;
$$;

-- ----------------------------------------------------------------------------
-- 2. Ajout et backfill de `sync_uid` sur les tables synchronisées avec le mobile
-- ----------------------------------------------------------------------------
DO $$
DECLARE
    entry RECORD;
BEGIN
    FOR entry IN
        SELECT * FROM (VALUES
            ('articles',                      'id',    'ARTICLE'),
            ('locality',                      'id',    'LOCALITY'),
            ('parameters',                    'parid', 'PARAMETER'),
            ('warehouse_stock_position',      'id',    'WAREHOUSE_STOCK'),
            ('commercial_stock_position',     'id',    'COMMERCIAL_STOCK'),
            ('client',                        'id',    'CLIENT'),
            ('account',                       'id',    'ACCOUNT'),
            ('credit',                        'id',    'DISTRIBUTION'),
            ('credit_articles',               'id',    'DISTRIBUTION_ITEM'),
            ('credit_timeline',               'id',    'RECOVERY'),
            ('orders',                        'id',    'ORDER'),
            ('order_items',                   'id',    'ORDER_ITEM'),
            ('client_reliquats',              'id',    'RELIQUAT'),
            ('tontine_session',               'id',    'TONTINE_SESSION'),
            ('tontine_pack',                  'id',    'TONTINE_PACK'),
            ('tontine_pack_item',             'id',    'TONTINE_PACK_ITEM'),
            ('tontine_member',                'id',    'TONTINE_MEMBER'),
            ('tontine_collection',            'id',    'TONTINE_COLLECTION'),
            ('tontine_delivery',              'id',    'TONTINE_DELIVERY'),
            ('tontine_delivery_item',         'id',    'TONTINE_DELIVERY_ITEM'),
            ('tontine_member_amount_history', 'id',    'TONTINE_AMOUNT_HISTORY')
        ) AS t(tbl_name, pk_col, entity_type)
    LOOP
        EXECUTE format('ALTER TABLE public.%I ADD COLUMN IF NOT EXISTS sync_uid UUID', entry.tbl_name);
        EXECUTE format(
            'UPDATE public.%I SET sync_uid = public.elykia_legacy_sync_uid(%L, %I::BIGINT) WHERE sync_uid IS NULL',
            entry.tbl_name, entry.entity_type, entry.pk_col
        );
        EXECUTE format('ALTER TABLE public.%I ALTER COLUMN sync_uid SET DEFAULT gen_random_uuid()', entry.tbl_name);
        EXECUTE format('ALTER TABLE public.%I ALTER COLUMN sync_uid SET NOT NULL', entry.tbl_name);
        EXECUTE format(
            'CREATE UNIQUE INDEX IF NOT EXISTS uk_%s_sync_uid ON public.%I (sync_uid)',
            entry.tbl_name, entry.tbl_name
        );
    END LOOP;
END $$;

-- ----------------------------------------------------------------------------
-- 3. Tables du moteur de synchronisation v2
-- ----------------------------------------------------------------------------
CREATE TABLE IF NOT EXISTS public.mobile_sync_event (
    seq          BIGSERIAL    PRIMARY KEY,
    txid         XID8         NOT NULL DEFAULT pg_current_xact_id(),
    entity_type  VARCHAR(40)  NOT NULL,
    entity_uid   UUID         NOT NULL,
    entity_id    VARCHAR(64)  NOT NULL,
    scope_type   VARCHAR(16)  NOT NULL,
    scope_key    VARCHAR(100) NOT NULL DEFAULT '*',
    op           VARCHAR(10)  NOT NULL,
    occurred_at  TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT ck_mse_scope_type CHECK (scope_type IN ('GLOBAL', 'AGENCY', 'COMMERCIAL')),
    CONSTRAINT ck_mse_op         CHECK (op IN ('UPSERT', 'DELETE'))
);

CREATE INDEX IF NOT EXISTS idx_mse_scope_seq
    ON public.mobile_sync_event (scope_type, scope_key, seq);
CREATE INDEX IF NOT EXISTS idx_mse_occurred_at
    ON public.mobile_sync_event (occurred_at);
CREATE INDEX IF NOT EXISTS idx_mse_txid_entity
    ON public.mobile_sync_event (txid, entity_type, entity_id);

CREATE TABLE IF NOT EXISTS public.mobile_mutation_receipt (
    mutation_id          UUID         PRIMARY KEY,
    commercial_username  VARCHAR(100) NOT NULL,
    aggregate_type       VARCHAR(40)  NOT NULL,
    aggregate_uid        UUID,
    server_entity_id     VARCHAR(64),
    status               VARCHAR(20)  NOT NULL,
    error_code           VARCHAR(64),
    error_message        TEXT,
    response_json        JSONB,
    server_seq           BIGINT,
    created_at           TIMESTAMPTZ  NOT NULL DEFAULT NOW(),
    CONSTRAINT ck_mmr_status CHECK (status IN ('APPLIED', 'REJECTED', 'CONFLICT'))
);

CREATE INDEX IF NOT EXISTS idx_mmr_uid
    ON public.mobile_mutation_receipt (aggregate_type, aggregate_uid)
    WHERE aggregate_uid IS NOT NULL;
CREATE INDEX IF NOT EXISTS idx_mmr_commercial_created
    ON public.mobile_mutation_receipt (commercial_username, created_at DESC);

CREATE TABLE IF NOT EXISTS public.mobile_uid_alias (
    alias_uid     UUID        PRIMARY KEY,
    entity_type   VARCHAR(40) NOT NULL,
    canonical_uid UUID        NOT NULL,
    created_at    TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

CREATE INDEX IF NOT EXISTS idx_mua_entity_canonical
    ON public.mobile_uid_alias (entity_type, canonical_uid);

CREATE TABLE IF NOT EXISTS public.mobile_sync_meta (
    id                   INTEGER     PRIMARY KEY CHECK (id = 1),
    oldest_available_seq BIGINT      NOT NULL DEFAULT 0,
    retention_days       INTEGER     NOT NULL DEFAULT 35,
    updated_at           TIMESTAMPTZ NOT NULL DEFAULT NOW()
);

INSERT INTO public.mobile_sync_meta (id, oldest_available_seq, retention_days, updated_at)
VALUES (1, 0, 35, NOW())
ON CONFLICT (id) DO NOTHING;

-- ----------------------------------------------------------------------------
-- 4. Fonctions helper d'émission d'événements Change Log
-- ----------------------------------------------------------------------------
CREATE OR REPLACE FUNCTION public.elykia_sync_is_suppressed()
RETURNS BOOLEAN
LANGUAGE SQL
STABLE
AS $$
    SELECT COALESCE(current_setting('elykia.sync_suppress_trigger', true), '0') = '1';
$$;

CREATE OR REPLACE FUNCTION public.elykia_emit_sync_event(
    p_entity_type TEXT,
    p_entity_uid  UUID,
    p_entity_id   TEXT,
    p_scope_type  TEXT,
    p_scope_key   TEXT,
    p_op          TEXT
)
RETURNS VOID
LANGUAGE plpgsql
AS $$
BEGIN
    IF p_entity_uid IS NULL OR p_entity_id IS NULL THEN
        RETURN;
    END IF;
    IF p_scope_type <> 'GLOBAL' AND (p_scope_key IS NULL OR length(trim(p_scope_key)) = 0) THEN
        RETURN;
    END IF;

    INSERT INTO public.mobile_sync_event (
        entity_type, entity_uid, entity_id, scope_type, scope_key, op
    ) VALUES (
        p_entity_type,
        p_entity_uid,
        p_entity_id,
        p_scope_type,
        CASE WHEN p_scope_type = 'GLOBAL' THEN '*' ELSE trim(p_scope_key) END,
        p_op
    );
END;
$$;

-- ----------------------------------------------------------------------------
-- 5. Triggers PostgreSQL par catégorie de table
-- ----------------------------------------------------------------------------

-- 5.1 Référentiels GLOBAL : articles, locality, parameters
CREATE OR REPLACE FUNCTION public.trg_mse_global_entity()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
DECLARE
    v_entity_type TEXT := TG_ARGV[0];
    v_pk_col      TEXT := TG_ARGV[1];
    v_row         JSONB;
    v_uid         UUID;
    v_id          TEXT;
    v_vis         TEXT;
    v_op          TEXT;
BEGIN
    IF public.elykia_sync_is_suppressed() THEN
        RETURN COALESCE(NEW, OLD);
    END IF;

    IF TG_OP = 'DELETE' THEN
        v_row := to_jsonb(OLD);
        v_op := 'DELETE';
    ELSE
        v_row := to_jsonb(NEW);
        v_vis := upper(COALESCE(v_row->>'visibility', 'ENABLED'));
        v_op := CASE WHEN v_vis = 'DELETED' THEN 'DELETE' ELSE 'UPSERT' END;
    END IF;

    v_uid := (v_row->>'sync_uid')::UUID;
    v_id  := v_row->>v_pk_col;

    PERFORM public.elykia_emit_sync_event(v_entity_type, v_uid, v_id, 'GLOBAL', '*', v_op);
    RETURN COALESCE(NEW, OLD);
END;
$$;

DROP TRIGGER IF EXISTS trg_mse_articles ON public.articles;
CREATE TRIGGER trg_mse_articles
    AFTER INSERT OR UPDATE OR DELETE ON public.articles
    FOR EACH ROW EXECUTE FUNCTION public.trg_mse_global_entity('ARTICLE', 'id');

DROP TRIGGER IF EXISTS trg_mse_locality ON public.locality;
CREATE TRIGGER trg_mse_locality
    AFTER INSERT OR UPDATE OR DELETE ON public.locality
    FOR EACH ROW EXECUTE FUNCTION public.trg_mse_global_entity('LOCALITY', 'id');

DROP TRIGGER IF EXISTS trg_mse_parameters ON public.parameters;
CREATE TRIGGER trg_mse_parameters
    AFTER INSERT OR UPDATE OR DELETE ON public.parameters
    FOR EACH ROW EXECUTE FUNCTION public.trg_mse_global_entity('PARAMETER', 'parid');

-- 5.2 Entités scopées AGENCY : warehouse_stock_position, tontine_session, tontine_pack (+ items)
CREATE OR REPLACE FUNCTION public.trg_mse_warehouse_stock()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
DECLARE
    v_art_uid UUID;
    v_art_id  BIGINT;
    v_agency  BIGINT;
BEGIN
    IF public.elykia_sync_is_suppressed() THEN
        RETURN COALESCE(NEW, OLD);
    END IF;

    v_art_id := COALESCE(NEW.article_id, OLD.article_id);
    v_agency := COALESCE(NEW.agency_id, OLD.agency_id);

    -- Ré-émet un UPSERT ARTICLE au niveau AGENCY afin que le stock disponible magasin se rafraîchisse
    SELECT sync_uid INTO v_art_uid FROM public.articles WHERE id = v_art_id;
    IF v_art_uid IS NOT NULL AND v_agency IS NOT NULL THEN
        PERFORM public.elykia_emit_sync_event('ARTICLE', v_art_uid, v_art_id::TEXT, 'AGENCY', v_agency::TEXT, 'UPSERT');
    END IF;

    RETURN COALESCE(NEW, OLD);
END;
$$;

DROP TRIGGER IF EXISTS trg_mse_warehouse_stock_position ON public.warehouse_stock_position;
CREATE TRIGGER trg_mse_warehouse_stock_position
    AFTER INSERT OR UPDATE OR DELETE ON public.warehouse_stock_position
    FOR EACH ROW EXECUTE FUNCTION public.trg_mse_warehouse_stock();

CREATE OR REPLACE FUNCTION public.trg_mse_tontine_session()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
DECLARE
    v_uid    UUID;
    v_id     BIGINT;
    v_agency BIGINT;
    v_op     TEXT;
BEGIN
    IF public.elykia_sync_is_suppressed() THEN
        RETURN COALESCE(NEW, OLD);
    END IF;

    IF TG_OP = 'DELETE' THEN
        v_uid := OLD.sync_uid; v_id := OLD.id; v_agency := OLD.agency_id; v_op := 'DELETE';
    ELSE
        v_uid := NEW.sync_uid; v_id := NEW.id; v_agency := NEW.agency_id;
        v_op := CASE WHEN upper(COALESCE(NEW.visibility, 'ENABLED')) = 'DELETED' THEN 'DELETE' ELSE 'UPSERT' END;
    END IF;

    IF v_agency IS NOT NULL THEN
        PERFORM public.elykia_emit_sync_event('TONTINE_SESSION', v_uid, v_id::TEXT, 'AGENCY', v_agency::TEXT, v_op);
    ELSE
        PERFORM public.elykia_emit_sync_event('TONTINE_SESSION', v_uid, v_id::TEXT, 'GLOBAL', '*', v_op);
    END IF;
    RETURN COALESCE(NEW, OLD);
END;
$$;

DROP TRIGGER IF EXISTS trg_mse_tontine_session ON public.tontine_session;
CREATE TRIGGER trg_mse_tontine_session
    AFTER INSERT OR UPDATE OR DELETE ON public.tontine_session
    FOR EACH ROW EXECUTE FUNCTION public.trg_mse_tontine_session();

CREATE OR REPLACE FUNCTION public.trg_mse_tontine_pack()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
DECLARE
    v_uid UUID;
    v_id  BIGINT;
    v_op  TEXT;
BEGIN
    IF public.elykia_sync_is_suppressed() THEN
        RETURN COALESCE(NEW, OLD);
    END IF;

    IF TG_OP = 'DELETE' THEN
        v_uid := OLD.sync_uid; v_id := OLD.id; v_op := 'DELETE';
    ELSE
        v_uid := NEW.sync_uid; v_id := NEW.id;
        v_op := CASE WHEN upper(COALESCE(NEW.status, 'PUBLISHED')) = 'ARCHIVED' THEN 'DELETE' ELSE 'UPSERT' END;
    END IF;

    PERFORM public.elykia_emit_sync_event('TONTINE_PACK', v_uid, v_id::TEXT, 'GLOBAL', '*', v_op);
    RETURN COALESCE(NEW, OLD);
END;
$$;

DROP TRIGGER IF EXISTS trg_mse_tontine_pack ON public.tontine_pack;
CREATE TRIGGER trg_mse_tontine_pack
    AFTER INSERT OR UPDATE OR DELETE ON public.tontine_pack
    FOR EACH ROW EXECUTE FUNCTION public.trg_mse_tontine_pack();

CREATE OR REPLACE FUNCTION public.trg_mse_tontine_pack_item()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
DECLARE
    v_pack_id  BIGINT := COALESCE(NEW.pack_id, OLD.pack_id);
    v_pack_uid UUID;
BEGIN
    IF public.elykia_sync_is_suppressed() THEN
        RETURN COALESCE(NEW, OLD);
    END IF;
    SELECT sync_uid INTO v_pack_uid FROM public.tontine_pack WHERE id = v_pack_id;
    IF v_pack_uid IS NOT NULL THEN
        PERFORM public.elykia_emit_sync_event('TONTINE_PACK', v_pack_uid, v_pack_id::TEXT, 'GLOBAL', '*', 'UPSERT');
    END IF;
    RETURN COALESCE(NEW, OLD);
END;
$$;

DROP TRIGGER IF EXISTS trg_mse_tontine_pack_item ON public.tontine_pack_item;
CREATE TRIGGER trg_mse_tontine_pack_item
    AFTER INSERT OR UPDATE OR DELETE ON public.tontine_pack_item
    FOR EACH ROW EXECUTE FUNCTION public.trg_mse_tontine_pack_item();

-- 5.3 Client + réaffectations de portefeuille (commercial_username, tontine_commercial_username, ARCHIVED)
CREATE OR REPLACE FUNCTION public.trg_mse_client()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
DECLARE
    v_old_com TEXT;
    v_new_com TEXT;
    v_old_ton TEXT;
    v_new_ton TEXT;
    v_is_deleted BOOLEAN;
BEGIN
    IF public.elykia_sync_is_suppressed() THEN
        RETURN COALESCE(NEW, OLD);
    END IF;

    IF TG_OP = 'DELETE' THEN
        v_old_com := COALESCE(OLD.commercial_username, OLD.collector);
        v_old_ton := COALESCE(OLD.tontine_commercial_username, OLD.tontine_collector);
        PERFORM public.elykia_emit_sync_event('CLIENT', OLD.sync_uid, OLD.id::TEXT, 'COMMERCIAL', v_old_com, 'DELETE');
        IF v_old_ton IS NOT NULL AND v_old_ton IS DISTINCT FROM v_old_com THEN
            PERFORM public.elykia_emit_sync_event('CLIENT', OLD.sync_uid, OLD.id::TEXT, 'COMMERCIAL', v_old_ton, 'DELETE');
        END IF;
        RETURN OLD;
    END IF;

    v_new_com := COALESCE(NEW.commercial_username, NEW.collector);
    v_new_ton := COALESCE(NEW.tontine_commercial_username, NEW.tontine_collector);
    v_is_deleted := upper(COALESCE(NEW.visibility, 'ENABLED')) = 'DELETED'
                 OR upper(COALESCE(NEW.activation_status, 'ACTIVE')) = 'ARCHIVED';

    IF TG_OP = 'UPDATE' THEN
        v_old_com := COALESCE(OLD.commercial_username, OLD.collector);
        v_old_ton := COALESCE(OLD.tontine_commercial_username, OLD.tontine_collector);
        -- Si le client change de commercial principal : tombstone DELETE pour l'ancien commercial
        IF v_old_com IS NOT NULL AND v_old_com IS DISTINCT FROM v_new_com AND v_old_com IS DISTINCT FROM v_new_ton THEN
            PERFORM public.elykia_emit_sync_event('CLIENT', NEW.sync_uid, NEW.id::TEXT, 'COMMERCIAL', v_old_com, 'DELETE');
        END IF;
        IF v_old_ton IS NOT NULL AND v_old_ton IS DISTINCT FROM v_new_ton AND v_old_ton IS DISTINCT FROM v_new_com THEN
            PERFORM public.elykia_emit_sync_event('CLIENT', NEW.sync_uid, NEW.id::TEXT, 'COMMERCIAL', v_old_ton, 'DELETE');
        END IF;
    END IF;

    PERFORM public.elykia_emit_sync_event(
        'CLIENT', NEW.sync_uid, NEW.id::TEXT, 'COMMERCIAL', v_new_com,
        CASE WHEN v_is_deleted THEN 'DELETE' ELSE 'UPSERT' END
    );
    IF v_new_ton IS NOT NULL AND v_new_ton IS DISTINCT FROM v_new_com THEN
        PERFORM public.elykia_emit_sync_event(
            'CLIENT', NEW.sync_uid, NEW.id::TEXT, 'COMMERCIAL', v_new_ton,
            CASE WHEN v_is_deleted THEN 'DELETE' ELSE 'UPSERT' END
        );
    END IF;

    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_mse_client ON public.client;
CREATE TRIGGER trg_mse_client
    AFTER INSERT OR UPDATE OR DELETE ON public.client
    FOR EACH ROW EXECUTE FUNCTION public.trg_mse_client();

CREATE OR REPLACE FUNCTION public.trg_mse_client_assignment()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
DECLARE
    v_client_id  BIGINT := COALESCE(NEW.client_id, OLD.client_id);
    v_com        TEXT   := COALESCE(NEW.commercial_username, OLD.commercial_username);
    v_client_uid UUID;
    v_op         TEXT;
BEGIN
    IF public.elykia_sync_is_suppressed() THEN
        RETURN COALESCE(NEW, OLD);
    END IF;

    SELECT sync_uid INTO v_client_uid FROM public.client WHERE id = v_client_id;
    IF v_client_uid IS NULL THEN
        RETURN COALESCE(NEW, OLD);
    END IF;

    IF TG_OP = 'DELETE' OR upper(COALESCE(NEW.status, 'ACTIVE')) <> 'ACTIVE' THEN
        v_op := 'DELETE';
    ELSE
        v_op := 'UPSERT';
    END IF;

    PERFORM public.elykia_emit_sync_event('CLIENT', v_client_uid, v_client_id::TEXT, 'COMMERCIAL', v_com, v_op);
    RETURN COALESCE(NEW, OLD);
END;
$$;

DROP TRIGGER IF EXISTS trg_mse_client_commercial_assignment ON public.client_commercial_assignment;
CREATE TRIGGER trg_mse_client_commercial_assignment
    AFTER INSERT OR UPDATE OR DELETE ON public.client_commercial_assignment
    FOR EACH ROW EXECUTE FUNCTION public.trg_mse_client_assignment();

-- 5.4 Entités commerciales directes : credit, credit_timeline, commercial_stock_position, tontine_collection, tontine_delivery
CREATE OR REPLACE FUNCTION public.trg_mse_commercial_direct()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
DECLARE
    v_entity_type TEXT := TG_ARGV[0];
    v_com_col     TEXT := TG_ARGV[1];
    v_fallback    TEXT := TG_ARGV[2];
    v_old_json    JSONB;
    v_new_json    JSONB;
    v_old_com     TEXT;
    v_new_com     TEXT;
    v_uid         UUID;
    v_id          TEXT;
    v_op          TEXT;
BEGIN
    IF public.elykia_sync_is_suppressed() THEN
        RETURN COALESCE(NEW, OLD);
    END IF;

    IF TG_OP = 'DELETE' THEN
        v_old_json := to_jsonb(OLD);
        v_old_com := COALESCE(v_old_json->>v_com_col, CASE WHEN length(v_fallback) > 0 THEN v_old_json->>v_fallback ELSE NULL END);
        PERFORM public.elykia_emit_sync_event(
            v_entity_type, (v_old_json->>'sync_uid')::UUID, v_old_json->>'id', 'COMMERCIAL', v_old_com, 'DELETE'
        );
        RETURN OLD;
    END IF;

    v_new_json := to_jsonb(NEW);
    v_uid := (v_new_json->>'sync_uid')::UUID;
    v_id  := v_new_json->>'id';
    v_new_com := COALESCE(v_new_json->>v_com_col, CASE WHEN length(v_fallback) > 0 THEN v_new_json->>v_fallback ELSE NULL END);
    v_op := CASE WHEN upper(COALESCE(v_new_json->>'visibility', 'ENABLED')) = 'DELETED' THEN 'DELETE' ELSE 'UPSERT' END;

    IF TG_OP = 'UPDATE' THEN
        v_old_json := to_jsonb(OLD);
        v_old_com := COALESCE(v_old_json->>v_com_col, CASE WHEN length(v_fallback) > 0 THEN v_old_json->>v_fallback ELSE NULL END);
        IF v_old_com IS NOT NULL AND v_old_com IS DISTINCT FROM v_new_com THEN
            PERFORM public.elykia_emit_sync_event(v_entity_type, v_uid, v_id, 'COMMERCIAL', v_old_com, 'DELETE');
        END IF;
    END IF;

    PERFORM public.elykia_emit_sync_event(v_entity_type, v_uid, v_id, 'COMMERCIAL', v_new_com, v_op);
    RETURN NEW;
END;
$$;

DROP TRIGGER IF EXISTS trg_mse_credit ON public.credit;
CREATE TRIGGER trg_mse_credit
    AFTER INSERT OR UPDATE OR DELETE ON public.credit
    FOR EACH ROW EXECUTE FUNCTION public.trg_mse_commercial_direct('DISTRIBUTION', 'commercial_username', 'collector');

DROP TRIGGER IF EXISTS trg_mse_credit_timeline ON public.credit_timeline;
CREATE TRIGGER trg_mse_credit_timeline
    AFTER INSERT OR UPDATE OR DELETE ON public.credit_timeline
    FOR EACH ROW EXECUTE FUNCTION public.trg_mse_commercial_direct('RECOVERY', 'commercial_username', 'collector');

DROP TRIGGER IF EXISTS trg_mse_commercial_stock_position ON public.commercial_stock_position;
CREATE TRIGGER trg_mse_commercial_stock_position
    AFTER INSERT OR UPDATE OR DELETE ON public.commercial_stock_position
    FOR EACH ROW EXECUTE FUNCTION public.trg_mse_commercial_direct('COMMERCIAL_STOCK', 'commercial_username', 'collector');

DROP TRIGGER IF EXISTS trg_mse_tontine_collection ON public.tontine_collection;
CREATE TRIGGER trg_mse_tontine_collection
    AFTER INSERT OR UPDATE OR DELETE ON public.tontine_collection
    FOR EACH ROW EXECUTE FUNCTION public.trg_mse_commercial_direct('TONTINE_COLLECTION', 'commercial_username', '');

DROP TRIGGER IF EXISTS trg_mse_tontine_delivery ON public.tontine_delivery;
CREATE TRIGGER trg_mse_tontine_delivery
    AFTER INSERT OR UPDATE OR DELETE ON public.tontine_delivery
    FOR EACH ROW EXECUTE FUNCTION public.trg_mse_commercial_direct('TONTINE_DELIVERY', 'commercial_username', '');

-- 5.5 Entités enfants qui propagent un UPSERT sur leur agrégat parent
CREATE OR REPLACE FUNCTION public.trg_mse_credit_articles()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
DECLARE
    v_credit_id  BIGINT := COALESCE(NEW.credit_id, OLD.credit_id);
    v_credit_uid UUID;
    v_com        TEXT;
BEGIN
    IF public.elykia_sync_is_suppressed() THEN
        RETURN COALESCE(NEW, OLD);
    END IF;
    SELECT sync_uid, COALESCE(commercial_username, collector)
      INTO v_credit_uid, v_com
      FROM public.credit WHERE id = v_credit_id;
    IF v_credit_uid IS NOT NULL THEN
        PERFORM public.elykia_emit_sync_event('DISTRIBUTION', v_credit_uid, v_credit_id::TEXT, 'COMMERCIAL', v_com, 'UPSERT');
    END IF;
    RETURN COALESCE(NEW, OLD);
END;
$$;

DROP TRIGGER IF EXISTS trg_mse_credit_articles ON public.credit_articles;
CREATE TRIGGER trg_mse_credit_articles
    AFTER INSERT OR UPDATE OR DELETE ON public.credit_articles
    FOR EACH ROW EXECUTE FUNCTION public.trg_mse_credit_articles();

CREATE OR REPLACE FUNCTION public.trg_mse_tontine_delivery_item()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
DECLARE
    v_del_id  BIGINT := COALESCE(NEW.delivery_id, OLD.delivery_id);
    v_del_uid UUID;
    v_com     TEXT;
BEGIN
    IF public.elykia_sync_is_suppressed() THEN
        RETURN COALESCE(NEW, OLD);
    END IF;
    SELECT sync_uid, commercial_username
      INTO v_del_uid, v_com
      FROM public.tontine_delivery WHERE id = v_del_id;
    IF v_del_uid IS NOT NULL THEN
        PERFORM public.elykia_emit_sync_event('TONTINE_DELIVERY', v_del_uid, v_del_id::TEXT, 'COMMERCIAL', v_com, 'UPSERT');
    END IF;
    RETURN COALESCE(NEW, OLD);
END;
$$;

DROP TRIGGER IF EXISTS trg_mse_tontine_delivery_item ON public.tontine_delivery_item;
CREATE TRIGGER trg_mse_tontine_delivery_item
    AFTER INSERT OR UPDATE OR DELETE ON public.tontine_delivery_item
    FOR EACH ROW EXECUTE FUNCTION public.trg_mse_tontine_delivery_item();

-- 5.6 Entités commerciales résolues via le parent `client` : account, orders, client_reliquats, tontine_member
CREATE OR REPLACE FUNCTION public.trg_mse_client_owned()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
DECLARE
    v_entity_type TEXT := TG_ARGV[0];
    v_row         JSONB;
    v_client_id   BIGINT;
    v_uid         UUID;
    v_id          TEXT;
    v_op          TEXT;
    v_com         TEXT;
    v_ton_com     TEXT;
BEGIN
    IF public.elykia_sync_is_suppressed() THEN
        RETURN COALESCE(NEW, OLD);
    END IF;

    IF TG_OP = 'DELETE' THEN
        v_row := to_jsonb(OLD);
        v_op := 'DELETE';
    ELSE
        v_row := to_jsonb(NEW);
        v_op := CASE WHEN upper(COALESCE(v_row->>'visibility', 'ENABLED')) = 'DELETED' THEN 'DELETE' ELSE 'UPSERT' END;
    END IF;

    v_client_id := (v_row->>'client_id')::BIGINT;
    v_uid := (v_row->>'sync_uid')::UUID;
    v_id  := v_row->>'id';

    SELECT COALESCE(commercial_username, collector), COALESCE(tontine_commercial_username, tontine_collector)
      INTO v_com, v_ton_com
      FROM public.client WHERE id = v_client_id;

    IF v_com IS NOT NULL THEN
        PERFORM public.elykia_emit_sync_event(v_entity_type, v_uid, v_id, 'COMMERCIAL', v_com, v_op);
    END IF;
    IF v_ton_com IS NOT NULL AND v_ton_com IS DISTINCT FROM v_com THEN
        PERFORM public.elykia_emit_sync_event(v_entity_type, v_uid, v_id, 'COMMERCIAL', v_ton_com, v_op);
    END IF;

    RETURN COALESCE(NEW, OLD);
END;
$$;

DROP TRIGGER IF EXISTS trg_mse_account ON public.account;
CREATE TRIGGER trg_mse_account
    AFTER INSERT OR UPDATE OR DELETE ON public.account
    FOR EACH ROW EXECUTE FUNCTION public.trg_mse_client_owned('ACCOUNT');

DROP TRIGGER IF EXISTS trg_mse_orders ON public.orders;
CREATE TRIGGER trg_mse_orders
    AFTER INSERT OR UPDATE OR DELETE ON public.orders
    FOR EACH ROW EXECUTE FUNCTION public.trg_mse_client_owned('ORDER');

DROP TRIGGER IF EXISTS trg_mse_client_reliquats ON public.client_reliquats;
CREATE TRIGGER trg_mse_client_reliquats
    AFTER INSERT OR UPDATE OR DELETE ON public.client_reliquats
    FOR EACH ROW EXECUTE FUNCTION public.trg_mse_client_owned('RELIQUAT');

DROP TRIGGER IF EXISTS trg_mse_tontine_member ON public.tontine_member;
CREATE TRIGGER trg_mse_tontine_member
    AFTER INSERT OR UPDATE OR DELETE ON public.tontine_member
    FOR EACH ROW EXECUTE FUNCTION public.trg_mse_client_owned('TONTINE_MEMBER');

CREATE OR REPLACE FUNCTION public.trg_mse_order_items()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
DECLARE
    v_order_id  BIGINT := COALESCE(NEW.order_id, OLD.order_id);
    v_order_uid UUID;
    v_com       TEXT;
BEGIN
    IF public.elykia_sync_is_suppressed() THEN
        RETURN COALESCE(NEW, OLD);
    END IF;
    SELECT o.sync_uid, COALESCE(c.commercial_username, c.collector)
      INTO v_order_uid, v_com
      FROM public.orders o
      JOIN public.client c ON c.id = o.client_id
     WHERE o.id = v_order_id;
    IF v_order_uid IS NOT NULL THEN
        PERFORM public.elykia_emit_sync_event('ORDER', v_order_uid, v_order_id::TEXT, 'COMMERCIAL', v_com, 'UPSERT');
    END IF;
    RETURN COALESCE(NEW, OLD);
END;
$$;

DROP TRIGGER IF EXISTS trg_mse_order_items ON public.order_items;
CREATE TRIGGER trg_mse_order_items
    AFTER INSERT OR UPDATE OR DELETE ON public.order_items
    FOR EACH ROW EXECUTE FUNCTION public.trg_mse_order_items();

CREATE OR REPLACE FUNCTION public.trg_mse_tontine_member_assignment()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
DECLARE
    v_member_id  BIGINT := COALESCE(NEW.tontine_member_id, OLD.tontine_member_id);
    v_com        TEXT   := COALESCE(NEW.commercial_username, OLD.commercial_username);
    v_member_uid UUID;
    v_op         TEXT;
BEGIN
    IF public.elykia_sync_is_suppressed() THEN
        RETURN COALESCE(NEW, OLD);
    END IF;
    SELECT sync_uid INTO v_member_uid FROM public.tontine_member WHERE id = v_member_id;
    IF v_member_uid IS NULL THEN
        RETURN COALESCE(NEW, OLD);
    END IF;
    IF TG_OP = 'DELETE' OR upper(COALESCE(NEW.status, 'ACTIVE')) <> 'ACTIVE' THEN
        v_op := 'DELETE';
    ELSE
        v_op := 'UPSERT';
    END IF;
    PERFORM public.elykia_emit_sync_event('TONTINE_MEMBER', v_member_uid, v_member_id::TEXT, 'COMMERCIAL', v_com, v_op);
    RETURN COALESCE(NEW, OLD);
END;
$$;

DROP TRIGGER IF EXISTS trg_mse_tontine_member_commercial_assignment ON public.tontine_member_commercial_assignment;
CREATE TRIGGER trg_mse_tontine_member_commercial_assignment
    AFTER INSERT OR UPDATE OR DELETE ON public.tontine_member_commercial_assignment
    FOR EACH ROW EXECUTE FUNCTION public.trg_mse_tontine_member_assignment();

CREATE OR REPLACE FUNCTION public.trg_mse_tontine_amount_history()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
DECLARE
    v_row       JSONB;
    v_member_id BIGINT;
    v_op        TEXT;
    v_com       TEXT;
    v_ton_com   TEXT;
BEGIN
    IF public.elykia_sync_is_suppressed() THEN
        RETURN COALESCE(NEW, OLD);
    END IF;

    IF TG_OP = 'DELETE' THEN
        v_row := to_jsonb(OLD); v_op := 'DELETE';
    ELSE
        v_row := to_jsonb(NEW);
        v_op := CASE WHEN upper(COALESCE(v_row->>'visibility', 'ENABLED')) = 'DELETED' THEN 'DELETE' ELSE 'UPSERT' END;
    END IF;

    v_member_id := (v_row->>'tontine_member_id')::BIGINT;
    SELECT COALESCE(c.commercial_username, c.collector), COALESCE(c.tontine_commercial_username, c.tontine_collector)
      INTO v_com, v_ton_com
      FROM public.tontine_member tm
      JOIN public.client c ON c.id = tm.client_id
     WHERE tm.id = v_member_id;

    IF v_com IS NOT NULL THEN
        PERFORM public.elykia_emit_sync_event('TONTINE_AMOUNT_HISTORY', (v_row->>'sync_uid')::UUID, v_row->>'id', 'COMMERCIAL', v_com, v_op);
    END IF;
    IF v_ton_com IS NOT NULL AND v_ton_com IS DISTINCT FROM v_com THEN
        PERFORM public.elykia_emit_sync_event('TONTINE_AMOUNT_HISTORY', (v_row->>'sync_uid')::UUID, v_row->>'id', 'COMMERCIAL', v_ton_com, v_op);
    END IF;
    RETURN COALESCE(NEW, OLD);
END;
$$;

DROP TRIGGER IF EXISTS trg_mse_tontine_member_amount_history ON public.tontine_member_amount_history;
CREATE TRIGGER trg_mse_tontine_member_amount_history
    AFTER INSERT OR UPDATE OR DELETE ON public.tontine_member_amount_history
    FOR EACH ROW EXECUTE FUNCTION public.trg_mse_tontine_amount_history();
