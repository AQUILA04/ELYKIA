-- Annulation d'une livraison tontine déjà remise.
-- Le mouvement de retour au stock du commercial a son propre type.
-- Le journal du rapport réutilise TONTINE_DELIVERY avec un montant négatif
-- (la contrainte daily_operation_log_type_check ne change pas).

ALTER TABLE public.tontine_stock_movement DROP CONSTRAINT IF EXISTS tontine_stock_movement_movement_type_check;
ALTER TABLE public.tontine_stock_movement
    ADD CONSTRAINT tontine_stock_movement_movement_type_check
        CHECK (movement_type IN (
            'STOCK_IN',
            'TONTINE_DELIVERY',
            'TONTINE_DELIVERY_CANCEL',
            'RETURN'
        ));

INSERT INTO uperm (reg_user_id, date_reg, visibility, permnam, permdfltnam)
SELECT 'System', NOW(), 'ENABLED', 'ROLE_CANCEL_TONTINE_DELIVERY', 'ROLE_CANCEL_TONTINE_DELIVERY'
WHERE NOT EXISTS (
    SELECT 1 FROM uperm WHERE permnam = 'ROLE_CANCEL_TONTINE_DELIVERY'
);

INSERT INTO upro_perms (permid, proid)
SELECT u.permid, pr.proid
FROM uperm u
CROSS JOIN upro pr
WHERE u.permnam = 'ROLE_CANCEL_TONTINE_DELIVERY'
  AND pr.name IN ('SUPER_ADMIN', 'ADMIN')
  AND NOT EXISTS (
      SELECT 1 FROM upro_perms up
      WHERE up.permid = u.permid AND up.proid = pr.proid
  );

INSERT INTO uacc_perms (accid, permid)
SELECT a.accid, u.permid
FROM uacc a
JOIN upro pr ON pr.proid = a.proid
JOIN uperm u ON u.permnam = 'ROLE_CANCEL_TONTINE_DELIVERY'
WHERE pr.name IN ('SUPER_ADMIN', 'ADMIN')
  AND NOT EXISTS (
      SELECT 1 FROM uacc_perms ap
      WHERE ap.accid = a.accid AND ap.permid = u.permid
  );
