-- Droit d'accès au board de pilotage des livraisons tontine de fin d'année.
-- Accordé par défaut aux profils et comptes gestionnaire, admin et super admin déjà existants.

INSERT INTO uperm (reg_user_id, date_reg, visibility, permnam, permdfltnam)
SELECT 'System', NOW(), 'ENABLED', 'ROLE_TONTINE_DELIVERY_BOARD', 'ROLE_TONTINE_DELIVERY_BOARD'
WHERE NOT EXISTS (
    SELECT 1 FROM uperm WHERE permnam = 'ROLE_TONTINE_DELIVERY_BOARD'
);

INSERT INTO upro_perms (permid, proid)
SELECT u.permid, pr.proid
FROM uperm u
CROSS JOIN upro pr
WHERE u.permnam = 'ROLE_TONTINE_DELIVERY_BOARD'
  AND pr.name IN ('GESTIONNAIRE', 'ADMIN', 'SUPER_ADMIN')
  AND NOT EXISTS (
      SELECT 1 FROM upro_perms up
      WHERE up.permid = u.permid AND up.proid = pr.proid
  );

INSERT INTO uacc_perms (accid, permid)
SELECT a.accid, u.permid
FROM uacc a
JOIN upro pr ON pr.proid = a.proid
JOIN uperm u ON u.permnam = 'ROLE_TONTINE_DELIVERY_BOARD'
WHERE pr.name IN ('GESTIONNAIRE', 'ADMIN', 'SUPER_ADMIN')
  AND NOT EXISTS (
      SELECT 1 FROM uacc_perms ap
      WHERE ap.accid = a.accid AND ap.permid = u.permid
  );
