-- Remise caisse portée par la ligne (brut − net, motif, auteur) et cumul des remises de la session.
-- Modes de paiement : Flooz et Mixx by Yas remplacent le Mobile Money générique (les lignes existantes restent lisibles).

ALTER TABLE credit_articles ADD COLUMN IF NOT EXISTS discount_amount double precision;
ALTER TABLE credit_articles ADD COLUMN IF NOT EXISTS discount_reason varchar(200);
ALTER TABLE credit_articles ADD COLUMN IF NOT EXISTS discount_by varchar(120);

ALTER TABLE cash_sales_register_session ADD COLUMN IF NOT EXISTS total_discounts double precision NOT NULL DEFAULT 0;

COMMENT ON COLUMN credit_articles.discount_amount IS 'Remise caisse de la ligne (brut - net), permission ROLE_CASH_SALE_DISCOUNT';
COMMENT ON COLUMN cash_sales_register_session.total_discounts IS 'Remises caisse accordées pendant la session (indicateur, hors tiroir)';
COMMENT ON COLUMN cash_register_payment.mode IS 'CASH, FLOOZ, MIXX_BY_YAS (MOBILE_MONEY : ancienne saisie, déprécié)';
