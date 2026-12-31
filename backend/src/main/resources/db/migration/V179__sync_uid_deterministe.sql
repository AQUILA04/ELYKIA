-- Une ligne créée par le serveur reçoit l'identifiant de synchro déduit de son identifiant numérique,
-- comme les lignes reprises par la V134. Un téléphone encore en production au moment de la mise à jour
-- du serveur recalcule ces identifiants à partir des numéros : un identifiant aléatoire ferait refuser
-- ses saisies en attente et doublerait ses fiches. Les lignes créées par le mobile gardent le leur.
CREATE OR REPLACE FUNCTION public.trg_elykia_default_sync_uid()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
BEGIN
    IF NEW.sync_uid IS NULL THEN
        NEW.sync_uid := public.elykia_legacy_sync_uid(TG_ARGV[0], (to_jsonb(NEW) ->> TG_ARGV[1])::BIGINT);
    END IF;
    RETURN NEW;
END;
$$;

DO $$
DECLARE
    entry RECORD;
BEGIN
    FOR entry IN
        SELECT * FROM
        (VALUES
            ('articles',                      'id',    'ARTICLE'),
            ('locality',                      'id',    'LOCALITY'),
            ('parameters',                    'parid', 'PARAMETER'),
            ('warehouse_stock_position',      'id',    'WAREHOUSE_STOCK'),
            ('commercial_stock_position',     'id',    'COMMERCIAL_STOCK'),
            ('client',                        'id',    'CLIENT'),
            ('account',                       'id',    'ACCOUNT'),
            ('credit',                        'id',    'DISTRIBUTION'),
            ('credit_articles',               'id',    'DISTRIBUTION_ITEM'),
            ('credit_timeline',               'id',    'RECOVERY'),
            ('orders',                        'id',    'ORDER'),
            ('order_items',                   'id',    'ORDER_ITEM'),
            ('client_reliquats',              'id',    'RELIQUAT'),
            ('tontine_session',               'id',    'TONTINE_SESSION'),
            ('tontine_pack',                  'id',    'TONTINE_PACK'),
            ('tontine_pack_item',             'id',    'TONTINE_PACK_ITEM'),
            ('tontine_member',                'id',    'TONTINE_MEMBER'),
            ('tontine_collection',            'id',    'TONTINE_COLLECTION'),
            ('tontine_delivery',              'id',    'TONTINE_DELIVERY'),
            ('tontine_delivery_item',         'id',    'TONTINE_DELIVERY_ITEM'),
            ('tontine_member_amount_history', 'id',    'TONTINE_AMOUNT_HISTORY')
        ) AS t(tbl_name, pk_col, entity_type)
    LOOP
        EXECUTE format('ALTER TABLE public.%I ALTER COLUMN sync_uid DROP DEFAULT', entry.tbl_name);
        EXECUTE format('DROP TRIGGER IF EXISTS trg_default_sync_uid ON public.%I', entry.tbl_name);
        EXECUTE format(
            'CREATE TRIGGER trg_default_sync_uid BEFORE INSERT ON public.%I FOR EACH ROW EXECUTE FUNCTION public.trg_elykia_default_sync_uid(%L, %L)',
            entry.tbl_name, entry.entity_type, entry.pk_col
        );
        -- Actif aussi pendant une restauration (session_replication_role = replica) : sans valeur par
        -- défaut, la ligne serait sinon refusée.
        EXECUTE format('ALTER TABLE public.%I ENABLE ALWAYS TRIGGER trg_default_sync_uid', entry.tbl_name);
    END LOOP;
END;
$$;
