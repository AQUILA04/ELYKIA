-- V177 : variantes d'articles dans les packs tontine.
-- Un poste = une ligne de pack (catalog_pack_item / tontine_pack_item) ; article_id reste l'article
-- par défaut. Les variantes au choix sont au même prix tontine. Les choix sont portés par le pack suivi.

-- Catalogue : postes et variantes
ALTER TABLE public.catalog_pack_item
    ADD COLUMN IF NOT EXISTS slot_label VARCHAR(255),
    ADD COLUMN IF NOT EXISTS default_article_id BIGINT;

CREATE TABLE IF NOT EXISTS public.catalog_pack_item_variant (
    id                   BIGSERIAL PRIMARY KEY,
    catalog_pack_item_id BIGINT       NOT NULL REFERENCES public.catalog_pack_item (id) ON DELETE CASCADE,
    article_id           BIGINT       NOT NULL REFERENCES public.articles (id),
    article_name         VARCHAR(255) NOT NULL,
    sort_order           INTEGER      NOT NULL DEFAULT 0,
    CONSTRAINT uq_catalog_pack_item_variant UNIQUE (catalog_pack_item_id, article_id)
);

-- Offre d'édition : composition figée
ALTER TABLE public.tontine_pack_item
    ADD COLUMN IF NOT EXISTS slot_label VARCHAR(255),
    ADD COLUMN IF NOT EXISTS default_article_id BIGINT;

CREATE TABLE IF NOT EXISTS public.tontine_pack_item_variant (
    id                   BIGSERIAL PRIMARY KEY,
    tontine_pack_item_id BIGINT        NOT NULL REFERENCES public.tontine_pack_item (id) ON DELETE CASCADE,
    article_id           BIGINT        NOT NULL REFERENCES public.articles (id),
    article_name         VARCHAR(255)  NOT NULL,
    sort_order           INTEGER       NOT NULL DEFAULT 0,
    tontine_unit_price   NUMERIC(19,2) NOT NULL DEFAULT 0,
    CONSTRAINT uq_tontine_pack_item_variant UNIQUE (tontine_pack_item_id, article_id)
);

-- Choix du membre : une ligne par poste du pack suivi
CREATE TABLE IF NOT EXISTS public.tontine_member_pack_choice (
    id                     BIGSERIAL PRIMARY KEY,
    tontine_member_pack_id BIGINT       NOT NULL REFERENCES public.tontine_member_pack (id) ON DELETE CASCADE,
    tontine_pack_item_id   BIGINT       NOT NULL REFERENCES public.tontine_pack_item (id) ON DELETE CASCADE,
    chosen_article_id      BIGINT       NOT NULL REFERENCES public.articles (id),
    chosen_article_name    VARCHAR(255) NOT NULL,
    customized             BOOLEAN      NOT NULL DEFAULT FALSE,
    chosen_at              TIMESTAMP    NOT NULL DEFAULT CURRENT_TIMESTAMP,
    chosen_by              VARCHAR(120) NOT NULL,
    CONSTRAINT uq_tontine_member_pack_choice UNIQUE (tontine_member_pack_id, tontine_pack_item_id)
);

-- Choix portés par une demande d'adhésion client jusqu'à son acceptation
CREATE TABLE IF NOT EXISTS public.tontine_membership_request_choice (
    id                   BIGSERIAL PRIMARY KEY,
    request_id           BIGINT NOT NULL REFERENCES public.tontine_membership_request (id) ON DELETE CASCADE,
    tontine_pack_item_id BIGINT NOT NULL REFERENCES public.tontine_pack_item (id) ON DELETE CASCADE,
    chosen_article_id    BIGINT NOT NULL REFERENCES public.articles (id),
    CONSTRAINT uq_tontine_membership_request_choice UNIQUE (request_id, tontine_pack_item_id)
);

-- Ligne de commande : l'article vient-il du défaut ou d'une personnalisation ?
ALTER TABLE public.tontine_delivery_item
    ADD COLUMN IF NOT EXISTS chosen_from_default BOOLEAN;

-- Reprise (D10) : chaque ligne existante devient un poste à un seul article, le défaut.
UPDATE public.catalog_pack_item
   SET slot_label = article_name, default_article_id = article_id
 WHERE slot_label IS NULL OR default_article_id IS NULL;

UPDATE public.tontine_pack_item
   SET slot_label = article_name, default_article_id = article_id
 WHERE slot_label IS NULL OR default_article_id IS NULL;

INSERT INTO public.catalog_pack_item_variant (catalog_pack_item_id, article_id, article_name, sort_order)
SELECT i.id, i.article_id, i.article_name, 0
  FROM public.catalog_pack_item i
 WHERE NOT EXISTS (SELECT 1 FROM public.catalog_pack_item_variant v WHERE v.catalog_pack_item_id = i.id);

INSERT INTO public.tontine_pack_item_variant (tontine_pack_item_id, article_id, article_name, sort_order, tontine_unit_price)
SELECT i.id, i.article_id, i.article_name, 0, i.tontine_unit_price
  FROM public.tontine_pack_item i
 WHERE NOT EXISTS (SELECT 1 FROM public.tontine_pack_item_variant v WHERE v.tontine_pack_item_id = i.id);

INSERT INTO public.tontine_member_pack_choice
    (tontine_member_pack_id, tontine_pack_item_id, chosen_article_id, chosen_article_name, customized, chosen_at, chosen_by)
SELECT mp.id, i.id, i.article_id, i.article_name, FALSE, mp.created_at, mp.created_by
  FROM public.tontine_member_pack mp
  JOIN public.tontine_pack_item i ON i.pack_id = mp.pack_id
 WHERE NOT EXISTS (
     SELECT 1 FROM public.tontine_member_pack_choice c
      WHERE c.tontine_member_pack_id = mp.id AND c.tontine_pack_item_id = i.id
 );

-- Synchro mobile : un changement de choix republie le membre (créé après la reprise, qui n'a pas à l'émettre).
CREATE OR REPLACE FUNCTION public.trg_mse_tontine_member_pack_choice()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
DECLARE
    v_member  RECORD;
BEGIN
    IF public.elykia_sync_is_suppressed() THEN
        RETURN COALESCE(NEW, OLD);
    END IF;

    SELECT tm.id, tm.sync_uid,
           COALESCE(c.commercial_username, c.collector) AS com,
           COALESCE(c.tontine_commercial_username, c.tontine_collector) AS ton_com
      INTO v_member
      FROM public.tontine_member_pack mp
      JOIN public.tontine_member tm ON tm.id = mp.tontine_member_id
      JOIN public.client c ON c.id = tm.client_id
     WHERE mp.id = COALESCE(NEW.tontine_member_pack_id, OLD.tontine_member_pack_id);

    IF v_member.sync_uid IS NULL THEN
        RETURN COALESCE(NEW, OLD);
    END IF;
    IF v_member.com IS NOT NULL THEN
        PERFORM public.elykia_emit_sync_event('TONTINE_MEMBER', v_member.sync_uid, v_member.id::TEXT, 'COMMERCIAL', v_member.com, 'UPSERT');
    END IF;
    IF v_member.ton_com IS NOT NULL AND v_member.ton_com IS DISTINCT FROM v_member.com THEN
        PERFORM public.elykia_emit_sync_event('TONTINE_MEMBER', v_member.sync_uid, v_member.id::TEXT, 'COMMERCIAL', v_member.ton_com, 'UPSERT');
    END IF;
    RETURN COALESCE(NEW, OLD);
END;
$$;

DROP TRIGGER IF EXISTS trg_mse_tontine_member_pack_choice ON public.tontine_member_pack_choice;
CREATE TRIGGER trg_mse_tontine_member_pack_choice
    AFTER INSERT OR UPDATE OR DELETE ON public.tontine_member_pack_choice
    FOR EACH ROW EXECUTE FUNCTION public.trg_mse_tontine_member_pack_choice();
