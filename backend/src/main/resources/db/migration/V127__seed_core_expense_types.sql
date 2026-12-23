-- Référentiel minimal des types de dépenses métier requis par l'approvisionnement et la paie
-- sur une base vierge Flyway (V12 archivée dans db/legacy). Idempotent en prod/test.
INSERT INTO expense_type (
    reg_user_id,
    date_reg,
    visibility,
    name,
    code,
    description,
    category,
    counts_as_agency_charge
)
VALUES
    ('SYSTEM', CURRENT_TIMESTAMP, 'ENABLED', 'Approvisionnement', 'APPROVISIONNEMENT', 'Dépenses liées à l''approvisionnement', 'APPROVISIONNEMENT', FALSE),
    ('SYSTEM', CURRENT_TIMESTAMP, 'ENABLED', 'Achat', 'ACHAT', 'Achats divers', 'FONCTIONNEMENT', FALSE),
    ('SYSTEM', CURRENT_TIMESTAMP, 'ENABLED', 'Salaire', 'SALAIRE', 'Paiement des salaires', 'PERSONNEL', TRUE)
ON CONFLICT DO NOTHING;
