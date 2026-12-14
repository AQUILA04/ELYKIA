-- Pilotage du manque par date de livraison.
--
-- Index (les plans ci-dessous sont ceux attendus sur Postgres, filtres du calcul) :
-- 1. idx_tontine_delivery_planned_commercial_order
--    Besoin et promis-avant : planned_delivery_date = :jour (ou < :jour), puis commercial et order_status.
--    L'index existant idx_tontine_delivery_planned_date ne porte que la date (et exclut les NULL) :
--    le commercial restait un filtre après lecture de toutes les commandes du jour.
-- 2. idx_tontine_delivery_unplanned_commercial
--    Jour « Non planifié » : planned_delivery_date IS NULL. L'index de date ne les voit pas,
--    donc sans cet index partiel la requête parcourait toute la table.
-- 3. idx_tontine_delivery_item_delivery
--    Jointure commande → lignes. Aucun index sur delivery_id : chaque commande du jour
--    relisait tontine_delivery_item.
-- 4. idx_stock_tontine_request_collector_status
--    En route : demandes CREATED/VALIDATED d'un commercial. Pas d'index (collector, status).
-- 5. idx_stock_tontine_request_item_request
--    Jointure demande → lignes. La clé étrangère n'était pas indexée.
-- Les liens commande/demande et les sources de ligne ont déjà un index (V039, V053).
-- Le stock commercial est déjà unique sur (commercial, article_id, year).

CREATE INDEX IF NOT EXISTS idx_tontine_delivery_planned_commercial_order
    ON public.tontine_delivery (planned_delivery_date, commercial_username, order_status);

CREATE INDEX IF NOT EXISTS idx_tontine_delivery_unplanned_commercial
    ON public.tontine_delivery (commercial_username, order_status)
    WHERE planned_delivery_date IS NULL;

CREATE INDEX IF NOT EXISTS idx_tontine_delivery_item_delivery
    ON public.tontine_delivery_item (delivery_id);

CREATE INDEX IF NOT EXISTS idx_stock_tontine_request_collector_status
    ON public.stock_tontine_request (collector, status);

CREATE INDEX IF NOT EXISTS idx_stock_tontine_request_item_request
    ON public.stock_tontine_request_item (stock_tontine_request_id);

-- Nouveau droit manques magasin. Les droits déjà créés sont seulement rattachés.
INSERT INTO uperm (reg_user_id, date_reg, visibility, permnam, permdfltnam)
SELECT 'System', NOW(), 'ENABLED', 'ROLE_TONTINE_WAREHOUSE_GAP', 'ROLE_TONTINE_WAREHOUSE_GAP'
WHERE NOT EXISTS (
    SELECT 1 FROM uperm WHERE permnam = 'ROLE_TONTINE_WAREHOUSE_GAP'
);

-- Une seule attribution : profil et comptes déjà existants.
-- Secrétaire et commercial : pilotage. Commercial, gestionnaire, secrétaire, admin,
-- super admin : demande de sortie. Magasinier, gestionnaire, secrétaire, admin,
-- super admin : manques magasin.
DO $$
DECLARE
  grant_spec record;
BEGIN
  FOR grant_spec IN
    SELECT *
    FROM (VALUES
      ('ROLE_TONTINE_DELIVERY_BOARD', ARRAY['SECRETARY', 'PROMOTER']),
      ('ROLE_ORDER_STOCK_REQUEST', ARRAY['PROMOTER', 'GESTIONNAIRE', 'SECRETARY', 'ADMIN', 'SUPER_ADMIN']),
      ('ROLE_TONTINE_WAREHOUSE_GAP', ARRAY['STOREKEEPER', 'GESTIONNAIRE', 'SECRETARY', 'ADMIN', 'SUPER_ADMIN'])
    ) AS planned(permission_name, profile_names)
  LOOP
    INSERT INTO upro_perms (permid, proid)
    SELECT permission.permid, profile.proid
    FROM uperm permission
    CROSS JOIN upro profile
    WHERE permission.permnam = grant_spec.permission_name
      AND profile.name = ANY (grant_spec.profile_names)
      AND NOT EXISTS (
          SELECT 1
          FROM upro_perms already
          WHERE already.permid = permission.permid
            AND already.proid = profile.proid
      );

    INSERT INTO uacc_perms (accid, permid)
    SELECT account.accid, permission.permid
    FROM uacc account
    JOIN upro profile ON profile.proid = account.proid
    JOIN uperm permission ON permission.permnam = grant_spec.permission_name
    WHERE profile.name = ANY (grant_spec.profile_names)
      AND NOT EXISTS (
          SELECT 1
          FROM uacc_perms already
          WHERE already.accid = account.accid
            AND already.permid = permission.permid
      );
  END LOOP;
END $$;
