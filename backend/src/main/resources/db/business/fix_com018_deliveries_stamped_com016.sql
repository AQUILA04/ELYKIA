-- Script métier, hors Flyway (db/business). Ne pas déplacer dans db/migration.
-- À appliquer manuellement sur elykia_prod_db.
--
-- Les commandes tontine enregistraient le commercial crédit du client (collector)
-- au lieu du commercial tontine (tontine_collector). Les commandes des membres
-- dont le commercial tontine est COM018 et le commercial crédit est COM016
-- sont donc listées sous COM016.
--
-- Ce script réécrit uniquement commercial_username de ces commandes vers COM018.
-- Les montants, les articles et les mouvements de stock déjà passés ne changent pas.

BEGIN;

SELECT d.id,
       d.reference,
       c.firstname,
       c.lastname,
       d.commercial_username AS commercial_commande,
       c.tontine_collector,
       c.collector AS commercial_credit,
       tm.delivery_status
  FROM tontine_delivery d
  JOIN tontine_member tm ON tm.id = d.tontine_member_id
  JOIN client c ON c.id = tm.client_id
 WHERE d.visibility = 'ENABLED'
   AND tm.visibility = 'ENABLED'
   AND c.visibility <> 'DELETED'
   AND d.commercial_username = 'COM016'
   AND c.tontine_collector = 'COM018'
   AND c.collector = 'COM016'
 ORDER BY d.id;

UPDATE tontine_delivery d
   SET commercial_username = 'COM018',
       mod_user_id = 'ops-com018-delivery',
       date_mod = NOW()
  FROM tontine_member tm
  JOIN client c ON c.id = tm.client_id
 WHERE d.tontine_member_id = tm.id
   AND d.visibility = 'ENABLED'
   AND tm.visibility = 'ENABLED'
   AND c.visibility <> 'DELETED'
   AND d.commercial_username = 'COM016'
   AND c.tontine_collector = 'COM018'
   AND c.collector = 'COM016';

DO $$
DECLARE
    remaining int;
BEGIN
    SELECT COUNT(*)
      INTO remaining
      FROM tontine_delivery d
      JOIN tontine_member tm ON tm.id = d.tontine_member_id
      JOIN client c ON c.id = tm.client_id
     WHERE d.visibility = 'ENABLED'
       AND tm.visibility = 'ENABLED'
       AND c.visibility <> 'DELETED'
       AND d.commercial_username = 'COM016'
       AND c.tontine_collector = 'COM018'
       AND c.collector = 'COM016';
    IF remaining <> 0 THEN
        RAISE EXCEPTION 'Il reste % commande(s) COM018 encore écrite(s) sous COM016', remaining;
    END IF;
END $$;

COMMIT;
