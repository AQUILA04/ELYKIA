-- Complément de solde rattaché à la commande remise, et annulation douce d'une commande non livrée.
-- Les collectes de livraison déjà enregistrées ne sont pas modifiées : l'argent a bien été encaissé.

ALTER TABLE public.tontine_collection
    ADD COLUMN IF NOT EXISTS tontine_delivery_id bigint;

DO $$
BEGIN
    IF NOT EXISTS (
        SELECT 1 FROM pg_constraint WHERE conname = 'fk_tontine_collection_delivery'
    ) THEN
        ALTER TABLE public.tontine_collection
            ADD CONSTRAINT fk_tontine_collection_delivery
            FOREIGN KEY (tontine_delivery_id) REFERENCES public.tontine_delivery (id);
    END IF;
END $$;

CREATE INDEX IF NOT EXISTS idx_tontine_collection_delivery
    ON public.tontine_collection (tontine_delivery_id);

ALTER TABLE public.tontine_delivery
    ADD COLUMN IF NOT EXISTS order_status character varying(20) NOT NULL DEFAULT 'OPEN';

ALTER TABLE public.tontine_delivery
    ADD COLUMN IF NOT EXISTS cancelled_at timestamp(6) without time zone;

ALTER TABLE public.tontine_delivery
    ADD COLUMN IF NOT EXISTS cancelled_by character varying(100);

ALTER TABLE public.tontine_delivery
    ADD COLUMN IF NOT EXISTS cancellation_note text;

-- Une seule commande ouverte par membre. Les commandes annulées restent en base.
ALTER TABLE public.tontine_delivery DROP CONSTRAINT IF EXISTS uksa2jlj728dge3iqtrnp9hfejs;
ALTER TABLE public.tontine_delivery DROP CONSTRAINT IF EXISTS tontine_delivery_tontine_member_id_key;

DO $$
DECLARE
    constraint_name text;
BEGIN
    SELECT con.conname INTO constraint_name
    FROM pg_constraint con
    JOIN pg_class rel ON rel.oid = con.conrelid
    JOIN pg_attribute att ON att.attrelid = rel.oid AND att.attnum = ANY (con.conkey)
    WHERE rel.relname = 'tontine_delivery'
      AND con.contype = 'u'
      AND att.attname = 'tontine_member_id'
      AND array_length(con.conkey, 1) = 1;
    IF constraint_name IS NOT NULL THEN
        EXECUTE format('ALTER TABLE public.tontine_delivery DROP CONSTRAINT %I', constraint_name);
    END IF;
END $$;

CREATE UNIQUE INDEX IF NOT EXISTS uk_tontine_delivery_open_member
    ON public.tontine_delivery (tontine_member_id)
    WHERE order_status = 'OPEN';

-- Droit d'annuler une commande tontine non remise.
INSERT INTO uperm (reg_user_id, date_reg, visibility, permnam, permdfltnam)
SELECT 'System', NOW(), 'ENABLED', 'ROLE_CANCEL_TONTINE_ORDER', 'ROLE_CANCEL_TONTINE_ORDER'
WHERE NOT EXISTS (
    SELECT 1 FROM uperm WHERE permnam = 'ROLE_CANCEL_TONTINE_ORDER'
);

INSERT INTO upro_perms (permid, proid)
SELECT u.permid, pr.proid
FROM uperm u
CROSS JOIN upro pr
WHERE u.permnam = 'ROLE_CANCEL_TONTINE_ORDER'
  AND pr.name IN ('SUPER_ADMIN', 'ADMIN', 'GESTIONNAIRE', 'SECRETARY', 'PROMOTER')
  AND NOT EXISTS (
      SELECT 1 FROM upro_perms up
      WHERE up.permid = u.permid AND up.proid = pr.proid
  );

INSERT INTO uacc_perms (accid, permid)
SELECT a.accid, u.permid
FROM uacc a
JOIN upro pr ON pr.proid = a.proid
JOIN uperm u ON u.permnam = 'ROLE_CANCEL_TONTINE_ORDER'
WHERE pr.name IN ('SUPER_ADMIN', 'ADMIN', 'GESTIONNAIRE', 'SECRETARY', 'PROMOTER')
  AND NOT EXISTS (
      SELECT 1 FROM uacc_perms ap
      WHERE ap.accid = a.accid AND ap.permid = u.permid
  );
