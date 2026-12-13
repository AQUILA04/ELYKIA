-- Script métier, hors Flyway (db/business). Ne pas déplacer dans db/migration.
-- À appliquer manuellement sur elykia_prod_db.
--
-- Un demi-gros de colis pair (la moitié du carton, colonne unités du demi-gros vide)
-- a été enregistré avec une taille de 1. La quantité de la commande, elle, est la
-- vraie moitié. À la livraison de TRQ-2026-12-00000047, le magasin n'a sorti que
-- cette unité au prix du demi-gros. Le reste est sur TRQ-2026-12-00000049,
-- validée, montant 0, mais encore au prix unitaire : la livrer telle quelle
-- facturerait une seconde fois.
--
-- 1. Commandes encore ouvertes : la taille devient la moitié du colis.
--    La quantité et le montant ne changent pas.
-- 2. Demandes pas encore livrées dont la quantité tombe juste (TRQ-4A) :
--    même alignement, pour que la sortie parte en colis entier.
-- 3. Reliquat TRQ-49 (quantité qui ne tombe pas juste, montant 0) :
--    reclassé en unités, prix de vente 0. Le coût d'achat déjà calculé reste.
--    La demande n'est pas livrée par ce script. TRQ-47 n'est pas rouverte.

BEGIN;

-- Aperçu des commandes ouvertes à aligner.
SELECT di.id,
       d.reference,
       a.name,
       di.quantity,
       di.pack_count,
       di.units_per_pack AS taille_actuelle,
       a.units_per_package / 2 AS taille_attendue,
       di.line_amount
  FROM tontine_delivery_item di
  JOIN tontine_delivery d ON d.id = di.delivery_id
  JOIN tontine_member tm ON tm.id = d.tontine_member_id
  JOIN articles a ON a.id = di.article_id
 WHERE d.visibility = 'ENABLED'
   AND tm.visibility = 'ENABLED'
   AND d.order_status = 'OPEN'
   AND tm.delivery_status IN ('PENDING', 'VALIDATED')
   AND di.sale_pack_mode = 'HALF_WHOLESALE'
   AND a.packaging_type <> 'NONE'
   AND a.units_per_package >= 2
   AND a.units_per_package % 2 = 0
   AND di.pack_count IS NOT NULL
   AND di.pack_count > 0
   AND di.quantity = di.pack_count * (a.units_per_package / 2)
   AND di.units_per_pack IS DISTINCT FROM (a.units_per_package / 2)
 ORDER BY d.reference, di.id;

UPDATE tontine_delivery_item di
   SET units_per_pack = a.units_per_package / 2
  FROM tontine_delivery d, tontine_member tm, articles a
 WHERE di.delivery_id = d.id
   AND d.tontine_member_id = tm.id
   AND di.article_id = a.id
   AND d.visibility = 'ENABLED'
   AND tm.visibility = 'ENABLED'
   AND d.order_status = 'OPEN'
   AND tm.delivery_status IN ('PENDING', 'VALIDATED')
   AND di.sale_pack_mode = 'HALF_WHOLESALE'
   AND a.packaging_type <> 'NONE'
   AND a.units_per_package >= 2
   AND a.units_per_package % 2 = 0
   AND di.pack_count IS NOT NULL
   AND di.pack_count > 0
   AND di.quantity = di.pack_count * (a.units_per_package / 2)
   AND di.units_per_pack IS DISTINCT FROM (a.units_per_package / 2);

-- Demandes créées ou validées : la ligne part entière si la quantité tombe juste.
UPDATE stock_tontine_request_item i
   SET units_per_pack = a.units_per_package / 2,
       pack_count = i.quantity / (a.units_per_package / 2),
       mod_user_id = 'ops-half-pack',
       date_mod = NOW()
  FROM stock_tontine_request r, articles a
 WHERE i.stock_tontine_request_id = r.id
   AND i.article_id = a.id
   AND r.visibility = 'ENABLED'
   AND i.visibility = 'ENABLED'
   AND r.status IN ('CREATED', 'VALIDATED')
   AND i.sale_pack_mode = 'HALF_WHOLESALE'
   AND a.packaging_type <> 'NONE'
   AND a.units_per_package >= 2
   AND a.units_per_package % 2 = 0
   AND i.quantity > 0
   AND i.quantity % (a.units_per_package / 2) = 0
   AND i.units_per_pack IS DISTINCT FROM (a.units_per_package / 2);

-- Reliquat déjà coupé : unités à 0 FCFA, pour ne pas revendre le prix unitaire.
UPDATE stock_tontine_request_item i
   SET sale_pack_mode = 'UNIT',
       pack_label = 'Unité',
       units_per_pack = 1,
       pack_count = i.quantity,
       pack_price = 0,
       line_amount = 0,
       unit_price = 0,
       line_margin = -COALESCE(i.line_purchase_amount, 0),
       mod_user_id = 'ops-half-pack',
       date_mod = NOW()
  FROM stock_tontine_request r
 WHERE i.stock_tontine_request_id = r.id
   AND r.reference = 'TRQ-2026-12-00000049'
   AND r.visibility = 'ENABLED'
   AND i.visibility = 'ENABLED'
   AND r.status = 'VALIDATED'
   AND i.sale_pack_mode = 'HALF_WHOLESALE'
   AND COALESCE(i.line_amount, 0) = 0
   AND i.units_per_pack = 1
   AND i.pack_count = i.quantity;

COMMIT;
