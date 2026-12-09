-- Refonte Tontine (lot 3) : passage en numeric(19,2) des montants tontine sans perte au centime.

CREATE OR REPLACE FUNCTION elykia_tontine_money_to_numeric(target_table text, target_column text) RETURNS void
LANGUAGE plpgsql AS $$
DECLARE
    before_sum numeric;
    after_sum numeric;
    qualified text;
BEGIN
    qualified := format('%I.%I', target_table, target_column);
    EXECUTE format(
        'SELECT COALESCE(SUM(ROUND(%I::numeric, 2)), 0) FROM %I',
        target_column, target_table) INTO before_sum;
    EXECUTE format(
        'ALTER TABLE %I ALTER COLUMN %I TYPE numeric(19,2) USING CASE WHEN %I IS NULL THEN NULL ELSE ROUND(%I::numeric, 2) END',
        target_table, target_column, target_column, target_column);
    EXECUTE format(
        'SELECT COALESCE(SUM(%I), 0) FROM %I',
        target_column, target_table) INTO after_sum;
    IF before_sum IS DISTINCT FROM after_sum THEN
        RAISE EXCEPTION 'Somme modifiée sur % : % -> %', qualified, before_sum, after_sum;
    END IF;
END $$;

SELECT elykia_tontine_money_to_numeric('tontine_session', 'total_revenue');

SELECT elykia_tontine_money_to_numeric('tontine_member', 'amount');
SELECT elykia_tontine_money_to_numeric('tontine_member', 'total_contribution');
SELECT elykia_tontine_money_to_numeric('tontine_member', 'society_share');
SELECT elykia_tontine_money_to_numeric('tontine_member', 'available_contribution');
SELECT elykia_tontine_money_to_numeric('tontine_member', 'society_share_override');
SELECT elykia_tontine_money_to_numeric('tontine_member', 'society_share_computed');

SELECT elykia_tontine_money_to_numeric('tontine_member_amount_history', 'amount');

SELECT elykia_tontine_money_to_numeric('tontine_collection', 'amount');
SELECT elykia_tontine_money_to_numeric('tontine_collection', 'confirmed_amount');
SELECT elykia_tontine_money_to_numeric('tontine_collection', 'society_share_amount');

SELECT elykia_tontine_money_to_numeric('tontine_delivery', 'total_amount');
SELECT elykia_tontine_money_to_numeric('tontine_delivery', 'remaining_balance');
SELECT elykia_tontine_money_to_numeric('tontine_delivery', 'projected_balance');
SELECT elykia_tontine_money_to_numeric('tontine_delivery', 'available_at_order');

SELECT elykia_tontine_money_to_numeric('tontine_delivery_item', 'unit_price');
SELECT elykia_tontine_money_to_numeric('tontine_delivery_item', 'total_price');
SELECT elykia_tontine_money_to_numeric('tontine_delivery_item', 'pack_price');
SELECT elykia_tontine_money_to_numeric('tontine_delivery_item', 'line_amount');
SELECT elykia_tontine_money_to_numeric('tontine_delivery_item', 'line_purchase_amount');
SELECT elykia_tontine_money_to_numeric('tontine_delivery_item', 'line_margin');

SELECT elykia_tontine_money_to_numeric('client_account_movement', 'amount');

SELECT elykia_tontine_money_to_numeric('tontine_society_share_adjustment', 'regular_contribution');
SELECT elykia_tontine_money_to_numeric('tontine_society_share_adjustment', 'computed_society_share');
SELECT elykia_tontine_money_to_numeric('tontine_society_share_adjustment', 'previous_society_share');
SELECT elykia_tontine_money_to_numeric('tontine_society_share_adjustment', 'declared_society_share');
SELECT elykia_tontine_money_to_numeric('tontine_society_share_adjustment', 'new_society_share');
SELECT elykia_tontine_money_to_numeric('tontine_society_share_adjustment', 'delta');
SELECT elykia_tontine_money_to_numeric('tontine_society_share_adjustment', 'previous_available');
SELECT elykia_tontine_money_to_numeric('tontine_society_share_adjustment', 'new_available');

DROP FUNCTION elykia_tontine_money_to_numeric(text, text);
