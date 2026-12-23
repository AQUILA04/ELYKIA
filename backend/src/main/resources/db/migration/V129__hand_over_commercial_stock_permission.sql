-- Remise d'une demande de sortie commerciale : permission nominative.
-- ROLE_STOCK_MANAGEMENT reste la consultation et la préparation.

INSERT INTO public.uperm (reg_user_id, date_reg, visibility, permnam, permdfltnam)
SELECT 'System', NOW(), 'ENABLED', 'ROLE_HAND_OVER_COMMERCIAL_STOCK', 'ROLE_HAND_OVER_COMMERCIAL_STOCK'
WHERE NOT EXISTS (SELECT 1 FROM public.uperm WHERE permnam = 'ROLE_HAND_OVER_COMMERCIAL_STOCK');

INSERT INTO public.upro_perms (permid, proid)
SELECT u.permid, pr.proid FROM public.uperm u CROSS JOIN public.upro pr
WHERE u.permnam = 'ROLE_HAND_OVER_COMMERCIAL_STOCK'
  AND pr.name IN ('STOREKEEPER', 'STOREKEEPER_MANAGER', 'GESTIONNAIRE', 'ADMIN', 'SUPER_ADMIN')
  AND NOT EXISTS (SELECT 1 FROM public.upro_perms up WHERE up.permid = u.permid AND up.proid = pr.proid);

INSERT INTO public.uacc_perms (accid, permid)
SELECT a.accid, u.permid FROM public.uacc a
JOIN public.upro pr ON pr.proid = a.proid
JOIN public.uperm u ON u.permnam = 'ROLE_HAND_OVER_COMMERCIAL_STOCK'
WHERE pr.name IN ('STOREKEEPER', 'STOREKEEPER_MANAGER', 'GESTIONNAIRE', 'ADMIN', 'SUPER_ADMIN')
  AND NOT EXISTS (SELECT 1 FROM public.uacc_perms ap WHERE ap.accid = a.accid AND ap.permid = u.permid);
