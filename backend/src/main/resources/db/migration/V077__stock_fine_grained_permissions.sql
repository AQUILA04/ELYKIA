-- Refonte du stock magasin : permissions fines (plan stock_redesign §7).
-- Remplacent ROLE_REPORT / ROLE_STOREKEEPER_MANAGER sur les actions d'écriture du stock.

INSERT INTO public.uperm (reg_user_id, date_reg, visibility, permnam, permdfltnam)
SELECT 'System', NOW(), 'ENABLED', 'ROLE_PURCHASE_ORDER', 'ROLE_PURCHASE_ORDER'
WHERE NOT EXISTS (SELECT 1 FROM public.uperm WHERE permnam = 'ROLE_PURCHASE_ORDER');

INSERT INTO public.uperm (reg_user_id, date_reg, visibility, permnam, permdfltnam)
SELECT 'System', NOW(), 'ENABLED', 'ROLE_VALIDATE_RECEPTION', 'ROLE_VALIDATE_RECEPTION'
WHERE NOT EXISTS (SELECT 1 FROM public.uperm WHERE permnam = 'ROLE_VALIDATE_RECEPTION');

INSERT INTO public.uperm (reg_user_id, date_reg, visibility, permnam, permdfltnam)
SELECT 'System', NOW(), 'ENABLED', 'ROLE_STOCK_ADJUSTMENT', 'ROLE_STOCK_ADJUSTMENT'
WHERE NOT EXISTS (SELECT 1 FROM public.uperm WHERE permnam = 'ROLE_STOCK_ADJUSTMENT');

INSERT INTO public.uperm (reg_user_id, date_reg, visibility, permnam, permdfltnam)
SELECT 'System', NOW(), 'ENABLED', 'ROLE_APPROVE_STOCK_ADJUSTMENT', 'ROLE_APPROVE_STOCK_ADJUSTMENT'
WHERE NOT EXISTS (SELECT 1 FROM public.uperm WHERE permnam = 'ROLE_APPROVE_STOCK_ADJUSTMENT');

INSERT INTO public.uperm (reg_user_id, date_reg, visibility, permnam, permdfltnam)
SELECT 'System', NOW(), 'ENABLED', 'ROLE_PLAN_STOCK_COUNT', 'ROLE_PLAN_STOCK_COUNT'
WHERE NOT EXISTS (SELECT 1 FROM public.uperm WHERE permnam = 'ROLE_PLAN_STOCK_COUNT');

INSERT INTO public.uperm (reg_user_id, date_reg, visibility, permnam, permdfltnam)
SELECT 'System', NOW(), 'ENABLED', 'ROLE_COUNT_STOCK', 'ROLE_COUNT_STOCK'
WHERE NOT EXISTS (SELECT 1 FROM public.uperm WHERE permnam = 'ROLE_COUNT_STOCK');

INSERT INTO public.uperm (reg_user_id, date_reg, visibility, permnam, permdfltnam)
SELECT 'System', NOW(), 'ENABLED', 'ROLE_APPROVE_STOCK_COUNT', 'ROLE_APPROVE_STOCK_COUNT'
WHERE NOT EXISTS (SELECT 1 FROM public.uperm WHERE permnam = 'ROLE_APPROVE_STOCK_COUNT');

INSERT INTO public.uperm (reg_user_id, date_reg, visibility, permnam, permdfltnam)
SELECT 'System', NOW(), 'ENABLED', 'ROLE_CLOSE_STOCK_PERIOD', 'ROLE_CLOSE_STOCK_PERIOD'
WHERE NOT EXISTS (SELECT 1 FROM public.uperm WHERE permnam = 'ROLE_CLOSE_STOCK_PERIOD');

INSERT INTO public.uperm (reg_user_id, date_reg, visibility, permnam, permdfltnam)
SELECT 'System', NOW(), 'ENABLED', 'ROLE_REOPEN_STOCK_PERIOD', 'ROLE_REOPEN_STOCK_PERIOD'
WHERE NOT EXISTS (SELECT 1 FROM public.uperm WHERE permnam = 'ROLE_REOPEN_STOCK_PERIOD');

INSERT INTO public.uperm (reg_user_id, date_reg, visibility, permnam, permdfltnam)
SELECT 'System', NOW(), 'ENABLED', 'ROLE_STOCK_SETTINGS', 'ROLE_STOCK_SETTINGS'
WHERE NOT EXISTS (SELECT 1 FROM public.uperm WHERE permnam = 'ROLE_STOCK_SETTINGS');

-- ROLE_PURCHASE_ORDER : STOREKEEPER_MANAGER, GESTIONNAIRE, ADMIN, SUPER_ADMIN
INSERT INTO public.upro_perms (permid, proid)
SELECT u.permid, pr.proid FROM public.uperm u CROSS JOIN public.upro pr
WHERE u.permnam = 'ROLE_PURCHASE_ORDER' AND pr.name IN ('STOREKEEPER_MANAGER', 'GESTIONNAIRE', 'ADMIN', 'SUPER_ADMIN')
  AND NOT EXISTS (SELECT 1 FROM public.upro_perms up WHERE up.permid = u.permid AND up.proid = pr.proid);

INSERT INTO public.uacc_perms (accid, permid)
SELECT a.accid, u.permid FROM public.uacc a
JOIN public.upro pr ON pr.proid = a.proid
JOIN public.uperm u ON u.permnam = 'ROLE_PURCHASE_ORDER'
WHERE pr.name IN ('STOREKEEPER_MANAGER', 'GESTIONNAIRE', 'ADMIN', 'SUPER_ADMIN')
  AND NOT EXISTS (SELECT 1 FROM public.uacc_perms ap WHERE ap.accid = a.accid AND ap.permid = u.permid);

-- ROLE_VALIDATE_RECEPTION : STOREKEEPER_MANAGER, GESTIONNAIRE, ADMIN, SUPER_ADMIN
INSERT INTO public.upro_perms (permid, proid)
SELECT u.permid, pr.proid FROM public.uperm u CROSS JOIN public.upro pr
WHERE u.permnam = 'ROLE_VALIDATE_RECEPTION' AND pr.name IN ('STOREKEEPER_MANAGER', 'GESTIONNAIRE', 'ADMIN', 'SUPER_ADMIN')
  AND NOT EXISTS (SELECT 1 FROM public.upro_perms up WHERE up.permid = u.permid AND up.proid = pr.proid);

INSERT INTO public.uacc_perms (accid, permid)
SELECT a.accid, u.permid FROM public.uacc a
JOIN public.upro pr ON pr.proid = a.proid
JOIN public.uperm u ON u.permnam = 'ROLE_VALIDATE_RECEPTION'
WHERE pr.name IN ('STOREKEEPER_MANAGER', 'GESTIONNAIRE', 'ADMIN', 'SUPER_ADMIN')
  AND NOT EXISTS (SELECT 1 FROM public.uacc_perms ap WHERE ap.accid = a.accid AND ap.permid = u.permid);

-- ROLE_STOCK_ADJUSTMENT : STOREKEEPER, STOREKEEPER_MANAGER
INSERT INTO public.upro_perms (permid, proid)
SELECT u.permid, pr.proid FROM public.uperm u CROSS JOIN public.upro pr
WHERE u.permnam = 'ROLE_STOCK_ADJUSTMENT' AND pr.name IN ('STOREKEEPER', 'STOREKEEPER_MANAGER')
  AND NOT EXISTS (SELECT 1 FROM public.upro_perms up WHERE up.permid = u.permid AND up.proid = pr.proid);

INSERT INTO public.uacc_perms (accid, permid)
SELECT a.accid, u.permid FROM public.uacc a
JOIN public.upro pr ON pr.proid = a.proid
JOIN public.uperm u ON u.permnam = 'ROLE_STOCK_ADJUSTMENT'
WHERE pr.name IN ('STOREKEEPER', 'STOREKEEPER_MANAGER')
  AND NOT EXISTS (SELECT 1 FROM public.uacc_perms ap WHERE ap.accid = a.accid AND ap.permid = u.permid);

-- ROLE_APPROVE_STOCK_ADJUSTMENT : STOREKEEPER_MANAGER, GESTIONNAIRE, ADMIN, SUPER_ADMIN
INSERT INTO public.upro_perms (permid, proid)
SELECT u.permid, pr.proid FROM public.uperm u CROSS JOIN public.upro pr
WHERE u.permnam = 'ROLE_APPROVE_STOCK_ADJUSTMENT' AND pr.name IN ('STOREKEEPER_MANAGER', 'GESTIONNAIRE', 'ADMIN', 'SUPER_ADMIN')
  AND NOT EXISTS (SELECT 1 FROM public.upro_perms up WHERE up.permid = u.permid AND up.proid = pr.proid);

INSERT INTO public.uacc_perms (accid, permid)
SELECT a.accid, u.permid FROM public.uacc a
JOIN public.upro pr ON pr.proid = a.proid
JOIN public.uperm u ON u.permnam = 'ROLE_APPROVE_STOCK_ADJUSTMENT'
WHERE pr.name IN ('STOREKEEPER_MANAGER', 'GESTIONNAIRE', 'ADMIN', 'SUPER_ADMIN')
  AND NOT EXISTS (SELECT 1 FROM public.uacc_perms ap WHERE ap.accid = a.accid AND ap.permid = u.permid);

-- ROLE_PLAN_STOCK_COUNT : STOREKEEPER_MANAGER, GESTIONNAIRE
INSERT INTO public.upro_perms (permid, proid)
SELECT u.permid, pr.proid FROM public.uperm u CROSS JOIN public.upro pr
WHERE u.permnam = 'ROLE_PLAN_STOCK_COUNT' AND pr.name IN ('STOREKEEPER_MANAGER', 'GESTIONNAIRE')
  AND NOT EXISTS (SELECT 1 FROM public.upro_perms up WHERE up.permid = u.permid AND up.proid = pr.proid);

INSERT INTO public.uacc_perms (accid, permid)
SELECT a.accid, u.permid FROM public.uacc a
JOIN public.upro pr ON pr.proid = a.proid
JOIN public.uperm u ON u.permnam = 'ROLE_PLAN_STOCK_COUNT'
WHERE pr.name IN ('STOREKEEPER_MANAGER', 'GESTIONNAIRE')
  AND NOT EXISTS (SELECT 1 FROM public.uacc_perms ap WHERE ap.accid = a.accid AND ap.permid = u.permid);

-- ROLE_COUNT_STOCK : STOREKEEPER, STOREKEEPER_MANAGER
INSERT INTO public.upro_perms (permid, proid)
SELECT u.permid, pr.proid FROM public.uperm u CROSS JOIN public.upro pr
WHERE u.permnam = 'ROLE_COUNT_STOCK' AND pr.name IN ('STOREKEEPER', 'STOREKEEPER_MANAGER')
  AND NOT EXISTS (SELECT 1 FROM public.upro_perms up WHERE up.permid = u.permid AND up.proid = pr.proid);

INSERT INTO public.uacc_perms (accid, permid)
SELECT a.accid, u.permid FROM public.uacc a
JOIN public.upro pr ON pr.proid = a.proid
JOIN public.uperm u ON u.permnam = 'ROLE_COUNT_STOCK'
WHERE pr.name IN ('STOREKEEPER', 'STOREKEEPER_MANAGER')
  AND NOT EXISTS (SELECT 1 FROM public.uacc_perms ap WHERE ap.accid = a.accid AND ap.permid = u.permid);

-- ROLE_APPROVE_STOCK_COUNT : STOREKEEPER_MANAGER, GESTIONNAIRE, ADMIN, SUPER_ADMIN
INSERT INTO public.upro_perms (permid, proid)
SELECT u.permid, pr.proid FROM public.uperm u CROSS JOIN public.upro pr
WHERE u.permnam = 'ROLE_APPROVE_STOCK_COUNT' AND pr.name IN ('STOREKEEPER_MANAGER', 'GESTIONNAIRE', 'ADMIN', 'SUPER_ADMIN')
  AND NOT EXISTS (SELECT 1 FROM public.upro_perms up WHERE up.permid = u.permid AND up.proid = pr.proid);

INSERT INTO public.uacc_perms (accid, permid)
SELECT a.accid, u.permid FROM public.uacc a
JOIN public.upro pr ON pr.proid = a.proid
JOIN public.uperm u ON u.permnam = 'ROLE_APPROVE_STOCK_COUNT'
WHERE pr.name IN ('STOREKEEPER_MANAGER', 'GESTIONNAIRE', 'ADMIN', 'SUPER_ADMIN')
  AND NOT EXISTS (SELECT 1 FROM public.uacc_perms ap WHERE ap.accid = a.accid AND ap.permid = u.permid);

-- ROLE_CLOSE_STOCK_PERIOD : GESTIONNAIRE, ADMIN, SUPER_ADMIN
INSERT INTO public.upro_perms (permid, proid)
SELECT u.permid, pr.proid FROM public.uperm u CROSS JOIN public.upro pr
WHERE u.permnam = 'ROLE_CLOSE_STOCK_PERIOD' AND pr.name IN ('GESTIONNAIRE', 'ADMIN', 'SUPER_ADMIN')
  AND NOT EXISTS (SELECT 1 FROM public.upro_perms up WHERE up.permid = u.permid AND up.proid = pr.proid);

INSERT INTO public.uacc_perms (accid, permid)
SELECT a.accid, u.permid FROM public.uacc a
JOIN public.upro pr ON pr.proid = a.proid
JOIN public.uperm u ON u.permnam = 'ROLE_CLOSE_STOCK_PERIOD'
WHERE pr.name IN ('GESTIONNAIRE', 'ADMIN', 'SUPER_ADMIN')
  AND NOT EXISTS (SELECT 1 FROM public.uacc_perms ap WHERE ap.accid = a.accid AND ap.permid = u.permid);

-- ROLE_REOPEN_STOCK_PERIOD : ADMIN, SUPER_ADMIN
INSERT INTO public.upro_perms (permid, proid)
SELECT u.permid, pr.proid FROM public.uperm u CROSS JOIN public.upro pr
WHERE u.permnam = 'ROLE_REOPEN_STOCK_PERIOD' AND pr.name IN ('ADMIN', 'SUPER_ADMIN')
  AND NOT EXISTS (SELECT 1 FROM public.upro_perms up WHERE up.permid = u.permid AND up.proid = pr.proid);

INSERT INTO public.uacc_perms (accid, permid)
SELECT a.accid, u.permid FROM public.uacc a
JOIN public.upro pr ON pr.proid = a.proid
JOIN public.uperm u ON u.permnam = 'ROLE_REOPEN_STOCK_PERIOD'
WHERE pr.name IN ('ADMIN', 'SUPER_ADMIN')
  AND NOT EXISTS (SELECT 1 FROM public.uacc_perms ap WHERE ap.accid = a.accid AND ap.permid = u.permid);

-- ROLE_STOCK_SETTINGS : STOREKEEPER_MANAGER, GESTIONNAIRE, ADMIN, SUPER_ADMIN
INSERT INTO public.upro_perms (permid, proid)
SELECT u.permid, pr.proid FROM public.uperm u CROSS JOIN public.upro pr
WHERE u.permnam = 'ROLE_STOCK_SETTINGS' AND pr.name IN ('STOREKEEPER_MANAGER', 'GESTIONNAIRE', 'ADMIN', 'SUPER_ADMIN')
  AND NOT EXISTS (SELECT 1 FROM public.upro_perms up WHERE up.permid = u.permid AND up.proid = pr.proid);

INSERT INTO public.uacc_perms (accid, permid)
SELECT a.accid, u.permid FROM public.uacc a
JOIN public.upro pr ON pr.proid = a.proid
JOIN public.uperm u ON u.permnam = 'ROLE_STOCK_SETTINGS'
WHERE pr.name IN ('STOREKEEPER_MANAGER', 'GESTIONNAIRE', 'ADMIN', 'SUPER_ADMIN')
  AND NOT EXISTS (SELECT 1 FROM public.uacc_perms ap WHERE ap.accid = a.accid AND ap.permid = u.permid);
