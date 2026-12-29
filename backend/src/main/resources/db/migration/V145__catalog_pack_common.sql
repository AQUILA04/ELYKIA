-- V2-C1 : catalogue commun Stock > Packs (versions, usages, historique)
-- et reprise des tontine_pack existants en offres liées.
-- Numérotation : V144 est réservé à une autre session (G5) ; V143 est le dernier sur migration-develop.

CREATE TABLE IF NOT EXISTS public.catalog_pack (
    id                   BIGSERIAL PRIMARY KEY,
    code                 VARCHAR(60) NOT NULL,
    name                 VARCHAR(160) NOT NULL,
    description          TEXT,
    image_object_key     VARCHAR(255),
    category             VARCHAR(120),
    status               VARCHAR(30) NOT NULL DEFAULT 'DRAFT',
    current_version_id   BIGINT,
    created_at           TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by           VARCHAR(120),
    updated_at           TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    updated_by           VARCHAR(120),
    CONSTRAINT uq_catalog_pack_code UNIQUE (code),
    CONSTRAINT chk_catalog_pack_status CHECK (status IN ('DRAFT', 'ACTIVE', 'ARCHIVED'))
);

CREATE TABLE IF NOT EXISTS public.catalog_pack_version (
    id                 BIGSERIAL PRIMARY KEY,
    catalog_pack_id    BIGINT NOT NULL REFERENCES public.catalog_pack(id),
    version_number     INTEGER NOT NULL,
    created_at         TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    created_by         VARCHAR(120),
    CONSTRAINT uq_catalog_pack_version_number UNIQUE (catalog_pack_id, version_number),
    CONSTRAINT chk_catalog_pack_version_number CHECK (version_number > 0)
);

ALTER TABLE public.catalog_pack
    DROP CONSTRAINT IF EXISTS fk_catalog_pack_current_version;
ALTER TABLE public.catalog_pack
    ADD CONSTRAINT fk_catalog_pack_current_version
    FOREIGN KEY (current_version_id) REFERENCES public.catalog_pack_version(id);

CREATE TABLE IF NOT EXISTS public.catalog_pack_item (
    id               BIGSERIAL PRIMARY KEY,
    version_id       BIGINT NOT NULL REFERENCES public.catalog_pack_version(id) ON DELETE CASCADE,
    article_id       BIGINT NOT NULL REFERENCES public.articles(id),
    article_name     VARCHAR(255) NOT NULL,
    sale_pack_mode   VARCHAR(30) NOT NULL DEFAULT 'UNIT',
    pack_label       VARCHAR(120),
    units_per_pack   INTEGER NOT NULL DEFAULT 1,
    quantity         INTEGER NOT NULL,
    CONSTRAINT uq_catalog_pack_item_article UNIQUE (version_id, article_id),
    CONSTRAINT chk_catalog_pack_item_quantity CHECK (quantity > 0),
    CONSTRAINT chk_catalog_pack_item_units CHECK (units_per_pack > 0)
);

CREATE INDEX IF NOT EXISTS idx_catalog_pack_item_version
    ON public.catalog_pack_item (version_id);

CREATE TABLE IF NOT EXISTS public.catalog_pack_usage (
    catalog_pack_id  BIGINT NOT NULL REFERENCES public.catalog_pack(id) ON DELETE CASCADE,
    usage            VARCHAR(20) NOT NULL,
    PRIMARY KEY (catalog_pack_id, usage),
    CONSTRAINT chk_catalog_pack_usage CHECK (usage IN ('TONTINE', 'CREDIT', 'CASH'))
);

CREATE TABLE IF NOT EXISTS public.catalog_pack_history (
    id               BIGSERIAL PRIMARY KEY,
    catalog_pack_id  BIGINT NOT NULL REFERENCES public.catalog_pack(id) ON DELETE CASCADE,
    action           VARCHAR(40) NOT NULL,
    old_json         TEXT,
    new_json         TEXT,
    actor            VARCHAR(120) NOT NULL,
    occurred_at      TIMESTAMP NOT NULL DEFAULT CURRENT_TIMESTAMP,
    reason           VARCHAR(500)
);

CREATE INDEX IF NOT EXISTS idx_catalog_pack_history_pack
    ON public.catalog_pack_history (catalog_pack_id, occurred_at DESC);

ALTER TABLE public.tontine_pack
    ADD COLUMN IF NOT EXISTS catalog_pack_id BIGINT,
    ADD COLUMN IF NOT EXISTS catalog_pack_version_id BIGINT;

-- Reprise : chaque tontine_pack devient une offre liée.
-- Même code + même composition => un seul pack de catalogue, plusieurs offres.
-- Même code + composition différente => code catalogue suffixé par l'édition.
DO $$
DECLARE
    offer RECORD;
    signature TEXT;
    existing_id BIGINT;
    existing_sig TEXT;
    catalog_id BIGINT;
    version_id BIGINT;
    catalog_code VARCHAR(60);
    catalog_status VARCHAR(30);
    item RECORD;
BEGIN
    FOR offer IN
        SELECT p.*
        FROM public.tontine_pack p
        ORDER BY p.id
    LOOP
        SELECT COALESCE(string_agg(
                   i.article_id::text || ':' || i.quantity::text || ':' || i.sale_pack_mode || ':' || i.units_per_pack::text,
                   ',' ORDER BY i.article_id), '')
          INTO signature
          FROM public.tontine_pack_item i
         WHERE i.pack_id = offer.id;

        existing_id := NULL;
        SELECT cp.id
          INTO existing_id
          FROM public.catalog_pack cp
          JOIN public.catalog_pack_version cv ON cv.id = cp.current_version_id
         WHERE cp.code = offer.code
         LIMIT 1;

        IF existing_id IS NOT NULL THEN
            SELECT COALESCE(string_agg(
                       i.article_id::text || ':' || i.quantity::text || ':' || i.sale_pack_mode || ':' || i.units_per_pack::text,
                       ',' ORDER BY i.article_id), '')
              INTO existing_sig
              FROM public.catalog_pack_item i
              JOIN public.catalog_pack cp ON cp.current_version_id = i.version_id
             WHERE cp.id = existing_id;

            IF existing_sig IS DISTINCT FROM signature THEN
                existing_id := NULL;
            END IF;
        END IF;

        IF existing_id IS NULL THEN
            catalog_code := offer.code;
            IF EXISTS (SELECT 1 FROM public.catalog_pack WHERE code = catalog_code) THEN
                catalog_code := LEFT(offer.code, 40) || '_S' || offer.tontine_session_id::text;
            END IF;
            IF EXISTS (SELECT 1 FROM public.catalog_pack WHERE code = catalog_code) THEN
                catalog_code := LEFT(offer.code, 36) || '_P' || offer.id::text;
            END IF;

            catalog_status := CASE
                WHEN offer.status IN ('PUBLISHED', 'CLOSED_TO_ENROLLMENT') THEN 'ACTIVE'
                WHEN offer.status = 'ARCHIVED' THEN 'ARCHIVED'
                ELSE 'DRAFT'
            END;

            INSERT INTO public.catalog_pack (
                code, name, description, image_object_key, category, status,
                created_at, created_by, updated_at, updated_by)
            VALUES (
                catalog_code, offer.name, offer.description, offer.image_object_key, NULL, catalog_status,
                COALESCE(offer.created_at, CURRENT_TIMESTAMP), COALESCE(offer.created_by, 'migration'),
                COALESCE(offer.updated_at, CURRENT_TIMESTAMP), COALESCE(offer.updated_by, 'migration'))
            RETURNING id INTO catalog_id;

            INSERT INTO public.catalog_pack_version (catalog_pack_id, version_number, created_at, created_by)
            VALUES (catalog_id, 1, COALESCE(offer.created_at, CURRENT_TIMESTAMP), COALESCE(offer.created_by, 'migration'))
            RETURNING id INTO version_id;

            UPDATE public.catalog_pack SET current_version_id = version_id WHERE id = catalog_id;

            FOR item IN
                SELECT * FROM public.tontine_pack_item WHERE pack_id = offer.id ORDER BY id
            LOOP
                INSERT INTO public.catalog_pack_item (
                    version_id, article_id, article_name, sale_pack_mode, pack_label, units_per_pack, quantity)
                VALUES (
                    version_id, item.article_id, item.article_name, item.sale_pack_mode,
                    item.pack_label, GREATEST(item.units_per_pack, 1), item.quantity);
            END LOOP;

            INSERT INTO public.catalog_pack_usage (catalog_pack_id, usage)
            VALUES (catalog_id, 'TONTINE');

            INSERT INTO public.catalog_pack_history (
                catalog_pack_id, action, old_json, new_json, actor, occurred_at, reason)
            VALUES (
                catalog_id, 'REPRISED', NULL,
                '{"sourceOfferId":' || offer.id || ',"code":"' || replace(catalog_code, '"', '') || '"}',
                'migration', CURRENT_TIMESTAMP, 'Reprise du pack d''édition #' || offer.id);
        ELSE
            catalog_id := existing_id;
            SELECT current_version_id INTO version_id FROM public.catalog_pack WHERE id = catalog_id;

            IF offer.status IN ('PUBLISHED', 'CLOSED_TO_ENROLLMENT') THEN
                UPDATE public.catalog_pack
                   SET status = 'ACTIVE',
                       updated_at = CURRENT_TIMESTAMP,
                       updated_by = 'migration'
                 WHERE id = catalog_id
                   AND status <> 'ACTIVE';
            END IF;
        END IF;

        UPDATE public.tontine_pack
           SET catalog_pack_id = catalog_id,
               catalog_pack_version_id = version_id
         WHERE id = offer.id;
    END LOOP;
END $$;

DO $$
BEGIN
    IF EXISTS (SELECT 1 FROM public.tontine_pack WHERE catalog_pack_id IS NULL OR catalog_pack_version_id IS NULL) THEN
        RAISE EXCEPTION 'V145 : reprise incomplète, une offre tontine_pack n''est pas liée au catalogue';
    END IF;
END $$;

ALTER TABLE public.tontine_pack
    ALTER COLUMN catalog_pack_id SET NOT NULL,
    ALTER COLUMN catalog_pack_version_id SET NOT NULL;

ALTER TABLE public.tontine_pack
    DROP CONSTRAINT IF EXISTS fk_tontine_pack_catalog_pack;
ALTER TABLE public.tontine_pack
    ADD CONSTRAINT fk_tontine_pack_catalog_pack
    FOREIGN KEY (catalog_pack_id) REFERENCES public.catalog_pack(id);

ALTER TABLE public.tontine_pack
    DROP CONSTRAINT IF EXISTS fk_tontine_pack_catalog_pack_version;
ALTER TABLE public.tontine_pack
    ADD CONSTRAINT fk_tontine_pack_catalog_pack_version
    FOREIGN KEY (catalog_pack_version_id) REFERENCES public.catalog_pack_version(id);

ALTER TABLE public.tontine_pack
    DROP CONSTRAINT IF EXISTS uq_tontine_pack_session_catalog_pack;
ALTER TABLE public.tontine_pack
    ADD CONSTRAINT uq_tontine_pack_session_catalog_pack UNIQUE (tontine_session_id, catalog_pack_id);

CREATE INDEX IF NOT EXISTS idx_tontine_pack_catalog_pack
    ON public.tontine_pack (catalog_pack_id);
CREATE INDEX IF NOT EXISTS idx_tontine_pack_catalog_version
    ON public.tontine_pack (catalog_pack_version_id);

CREATE OR REPLACE FUNCTION elykia_grant_catalog_pack_perm(perm_name text, profile_names text[]) RETURNS void
LANGUAGE plpgsql AS $$
BEGIN
    INSERT INTO public.uperm (reg_user_id, date_reg, visibility, permnam, permdfltnam)
    SELECT 'System', NOW(), 'ENABLED', perm_name, perm_name
    WHERE NOT EXISTS (SELECT 1 FROM public.uperm WHERE permnam = perm_name);

    INSERT INTO public.upro_perms (permid, proid)
    SELECT u.permid, pr.proid
    FROM public.uperm u
    CROSS JOIN public.upro pr
    WHERE u.permnam = perm_name
      AND pr.name = ANY (profile_names)
      AND NOT EXISTS (
          SELECT 1 FROM public.upro_perms up WHERE up.permid = u.permid AND up.proid = pr.proid
      );

    INSERT INTO public.uacc_perms (accid, permid)
    SELECT a.accid, u.permid
    FROM public.uacc a
    JOIN public.upro pr ON pr.proid = a.proid
    JOIN public.uperm u ON u.permnam = perm_name
    WHERE pr.name = ANY (profile_names)
      AND NOT EXISTS (
          SELECT 1 FROM public.uacc_perms ap WHERE ap.accid = a.accid AND ap.permid = u.permid
      );
END $$;

SELECT elykia_grant_catalog_pack_perm(
    'ROLE_CATALOG_PACK_DRAFT',
    ARRAY['STOREKEEPER', 'STOREKEEPER_MANAGER', 'GESTIONNAIRE', 'ADMIN', 'SUPER_ADMIN']);
SELECT elykia_grant_catalog_pack_perm(
    'ROLE_CATALOG_PACK_ACTIVATE',
    ARRAY['GESTIONNAIRE', 'ADMIN', 'SUPER_ADMIN']);

DROP FUNCTION elykia_grant_catalog_pack_perm(text, text[]);
