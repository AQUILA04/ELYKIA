-- Montants encore actifs hors du nouveau modèle : numeric(19,2), sans perte au centime.
-- Les tables gelées (cash_deposit, remises, surplus, journal, journée comptable, opérations d'agence) ne sont pas modifiées.

CREATE OR REPLACE FUNCTION elykia_money_to_numeric(target_table text, target_column text) RETURNS void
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

SELECT elykia_money_to_numeric('cash_register_payment', 'amount');

SELECT elykia_money_to_numeric('cash_sales_register_entry', 'amount');
SELECT elykia_money_to_numeric('cash_sales_register_entry', 'signed_amount');

SELECT elykia_money_to_numeric('cash_sales_register_session', 'opening_float');
SELECT elykia_money_to_numeric('cash_sales_register_session', 'total_receipts');
SELECT elykia_money_to_numeric('cash_sales_register_session', 'total_reversals');
SELECT elykia_money_to_numeric('cash_sales_register_session', 'total_discounts');
SELECT elykia_money_to_numeric('cash_sales_register_session', 'expected_closing');
SELECT elykia_money_to_numeric('cash_sales_register_session', 'counted_closing');
SELECT elykia_money_to_numeric('cash_sales_register_session', 'discrepancy');

SELECT elykia_money_to_numeric('daily_commercial_report', 'total_stock_request_amount');
SELECT elykia_money_to_numeric('daily_commercial_report', 'total_tontine_stock_request_amount');
SELECT elykia_money_to_numeric('daily_commercial_report', 'credit_sales_amount');
SELECT elykia_money_to_numeric('daily_commercial_report', 'credit_sales_margin');
SELECT elykia_money_to_numeric('daily_commercial_report', 'stock_request_margin');
SELECT elykia_money_to_numeric('daily_commercial_report', 'new_accounts_balance');
SELECT elykia_money_to_numeric('daily_commercial_report', 'collections_amount');
SELECT elykia_money_to_numeric('daily_commercial_report', 'orders_amount');
SELECT elykia_money_to_numeric('daily_commercial_report', 'tontine_collections_amount');
SELECT elykia_money_to_numeric('daily_commercial_report', 'tontine_deliveries_amount');
SELECT elykia_money_to_numeric('daily_commercial_report', 'total_amount_to_deposit');
SELECT elykia_money_to_numeric('daily_commercial_report', 'total_amount_deposited');
SELECT elykia_money_to_numeric('daily_commercial_report', 'total_credit_amount_deposited');
SELECT elykia_money_to_numeric('daily_commercial_report', 'total_tontine_amount_deposited');
SELECT elykia_money_to_numeric('daily_commercial_report', 'total_new_balance_amount_deposited');
SELECT elykia_money_to_numeric('daily_commercial_report', 'total_surplus_amount_deposited');
SELECT elykia_money_to_numeric('daily_commercial_report', 'surplus_coverage_credit');
SELECT elykia_money_to_numeric('daily_commercial_report', 'surplus_coverage_tontine');
SELECT elykia_money_to_numeric('daily_commercial_report', 'surplus_coverage_new_balance');
SELECT elykia_money_to_numeric('daily_commercial_report', 'total_advances_amount');
SELECT elykia_money_to_numeric('daily_commercial_report', 'recovery_manager_collections_amount');
SELECT elykia_money_to_numeric('daily_commercial_report', 'total_reliquat_generated_amount');
SELECT elykia_money_to_numeric('daily_commercial_report', 'total_reliquat_used_amount');
SELECT elykia_money_to_numeric('daily_commercial_report', 'tontine_catchup_amount');

DROP FUNCTION elykia_money_to_numeric(text, text);
