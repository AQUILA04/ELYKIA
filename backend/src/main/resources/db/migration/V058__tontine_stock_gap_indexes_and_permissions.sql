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

-- Lecture du pilotage : la secrétaire prépare une date pour un commercial,
-- le commercial prépare la sienne (le service le limite à son nom).
INSERT INTO upro_perms (permid, proid)
SELECT u.permid, pr.proid
FROM uperm u
CROSS JOIN upro pr
WHERE u.permnam = 'ROLE_TONTINE_DELIVERY_BOARD'
  AND pr.name IN ('SECRETARY', 'PROMOTER')
  AND NOT EXISTS (
      SELECT 1 FROM upro_perms up
      WHERE up.permid = u.permid AND up.proid = pr.proid
  );

INSERT INTO uacc_perms (accid, permid)
SELECT a.accid, u.permid
FROM uacc a
JOIN upro pr ON pr.proid = a.proid
JOIN uperm u ON u.permnam = 'ROLE_TONTINE_DELIVERY_BOARD'
WHERE pr.name IN ('SECRETARY', 'PROMOTER')
  AND NOT EXISTS (
      SELECT 1 FROM uacc_perms ap
      WHERE ap.accid = a.accid AND ap.permid = u.permid
  );

-- Création de la demande de sortie du manque : commercial, gestionnaire, secrétaire, admin, super admin.
INSERT INTO upro_perms (permid, proid)
SELECT u.permid, pr.proid
FROM uperm u
CROSS JOIN upro pr
WHERE u.permnam = 'ROLE_ORDER_STOCK_REQUEST'
  AND pr.name IN ('PROMOTER', 'GESTIONNAIRE', 'SECRETARY', 'ADMIN', 'SUPER_ADMIN')
  AND NOT EXISTS (
      SELECT 1 FROM upro_perms up
      WHERE up.permid = u.permid AND up.proid = pr.proid
  );

INSERT INTO uacc_perms (accid, permid)
SELECT a.accid, u.permid
FROM uacc a
JOIN upro pr ON pr.proid = a.proid
JOIN uperm u ON u.permnam = 'ROLE_ORDER_STOCK_REQUEST'
WHERE pr.name IN ('PROMOTER', 'GESTIONNAIRE', 'SECRETARY', 'ADMIN', 'SUPER_ADMIN')
  AND NOT EXISTS (
      SELECT 1 FROM uacc_perms ap
      WHERE ap.accid = a.accid AND ap.permid = u.permid
  );

-- Nouveau droit : manques magasin. Aussi admin et super admin.
INSERT INTO uperm (reg_user_id, date_reg, visibility, permnam, permdfltnam)
SELECT 'System', NOW(), 'ENABLED', 'ROLE_TONTINE_WAREHOUSE_GAP', 'ROLE_TONTINE_WAREHOUSE_GAP'
WHERE NOT EXISTS (
    SELECT 1 FROM uperm WHERE permnam = 'ROLE_TONTINE_WAREHOUSE_GAP'
);

INSERT INTO upro_perms (permid, proid)
SELECT u.permid, pr.proid
FROM uperm u
CROSS JOIN upro pr
WHERE u.permnam = 'ROLE_TONTINE_WAREHOUSE_GAP'
  AND pr.name IN ('STOREKEEPER', 'GESTIONNAIRE', 'SECRETARY', 'ADMIN', 'SUPER_ADMIN')
  AND NOT EXISTS (
      SELECT 1 FROM upro_perms up
      WHERE up.permid = u.permid AND up.proid = pr.proid
  );

INSERT INTO uacc_perms (accid, permid)
SELECT a.accid, u.permid
FROM uacc a
JOIN upro pr ON pr.proid = a.proid
JOIN uperm u ON u.permnam = 'ROLE_TONTINE_WAREHOUSE_GAP'
WHERE pr.name IN ('STOREKEEPER', 'GESTIONNAIRE', 'SECRETARY', 'ADMIN', 'SUPER_ADMIN')
  AND NOT EXISTS (
      SELECT 1 FROM uacc_perms ap
      WHERE ap.accid = a.accid AND ap.permid = u.permid
  );
