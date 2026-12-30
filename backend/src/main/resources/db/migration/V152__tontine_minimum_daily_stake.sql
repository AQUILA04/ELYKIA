-- V2-K1 : mise minimale de 100 FCFA par jour, libre ou pack.
UPDATE parameters
SET parval = '100'
WHERE parkey = 'TONTINE_PACK_MIN_DAILY_STAKE' AND parval = '200';

UPDATE tontine_pack
SET associated_daily_stake = 100
WHERE associated_daily_stake < 100;

ALTER TABLE tontine_pack
    ADD CONSTRAINT ck_tontine_pack_min_daily_stake CHECK (associated_daily_stake >= 100);

ALTER TABLE tontine_member
    ADD CONSTRAINT ck_tontine_member_formula_type CHECK (formula_type IN ('FREE', 'PACK'));
