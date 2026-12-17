-- Origine des quantités réservées au magasin (articles.reserved_quantity).
-- Le compteur reste la source du disponible. Cette table dit qui le tient.

CREATE TABLE IF NOT EXISTS article_warehouse_reservation (
    id            bigserial PRIMARY KEY,
    reg_user_id   varchar(50)  NOT NULL DEFAULT 'System',
    date_reg      timestamp    NOT NULL DEFAULT NOW(),
    mod_user_id   varchar(50),
    date_mod      timestamp,
    visibility    varchar(20)  NOT NULL DEFAULT 'ENABLED',
    article_id    bigint       NOT NULL REFERENCES articles (id),
    quantity      integer      NOT NULL,
    source_type   varchar(40)  NOT NULL,
    source_id     bigint,
    reference     varchar(80),
    commercial    varchar(80),
    client_name   varchar(200),
    client_type   varchar(40),
    reserved_at   timestamp    NOT NULL DEFAULT NOW(),
    CONSTRAINT ck_article_warehouse_reservation_qty CHECK (quantity >= 0)
);

CREATE INDEX IF NOT EXISTS idx_article_warehouse_reservation_article
    ON article_warehouse_reservation (article_id)
    WHERE quantity > 0 AND visibility = 'ENABLED';

-- Ventes comptant encore en attente de sortie : seule origine connue du compteur.
INSERT INTO article_warehouse_reservation (
    reg_user_id, date_reg, visibility, article_id, quantity, source_type, source_id,
    reference, commercial, client_name, client_type, reserved_at
)
SELECT 'System',
       NOW(),
       'ENABLED',
       line.articles_id,
       line.quantity,
       'CASH_SALE',
       sale.id,
       sale.reference,
       sale.collector,
       trim(both ' ' FROM concat(coalesce(person.firstname, ''), ' ', coalesce(person.lastname, ''))),
       sale.client_type,
       COALESCE(sale.date_reg, NOW())
FROM credit_articles line
JOIN credit sale ON sale.id = line.credit_id
LEFT JOIN client person ON person.id = sale.client_id
WHERE sale.type = 'CASH'
  AND sale.status = 'VALIDATED'
  AND sale.pending_warehouse_delivery = true
  AND sale.visibility = 'ENABLED'
  AND line.visibility = 'ENABLED'
  AND COALESCE(line.quantity, 0) > 0;

-- Écart entre le compteur et ces ventes : origine inconnue (réservation déjà en place).
INSERT INTO article_warehouse_reservation (
    reg_user_id, date_reg, visibility, article_id, quantity, source_type, reserved_at
)
SELECT 'System',
       NOW(),
       'ENABLED',
       article.id,
       article.reserved_quantity - COALESCE(traced.qty, 0),
       'UNATTRIBUTED',
       NOW()
FROM articles article
LEFT JOIN (
    SELECT article_id, SUM(quantity) AS qty
    FROM article_warehouse_reservation
    WHERE visibility = 'ENABLED'
    GROUP BY article_id
) traced ON traced.article_id = article.id
WHERE COALESCE(article.reserved_quantity, 0) > COALESCE(traced.qty, 0);

INSERT INTO uperm (reg_user_id, date_reg, visibility, permnam, permdfltnam)
SELECT 'System', NOW(), 'ENABLED', 'ROLE_VIEW_ARTICLE_RESERVATIONS', 'ROLE_VIEW_ARTICLE_RESERVATIONS'
WHERE NOT EXISTS (
    SELECT 1 FROM uperm WHERE permnam = 'ROLE_VIEW_ARTICLE_RESERVATIONS'
);

DO $$
DECLARE
  grant_spec record;
BEGIN
  FOR grant_spec IN
    SELECT *
    FROM (VALUES
      ('ROLE_VIEW_ARTICLE_RESERVATIONS', ARRAY['GESTIONNAIRE', 'STOREKEEPER', 'SECRETARY', 'ADMIN', 'SUPER_ADMIN'])
    ) AS planned(permission_name, profile_names)
  LOOP
    INSERT INTO upro_perms (permid, proid)
    SELECT permission.permid, profile.proid
    FROM uperm permission
    CROSS JOIN upro profile
    WHERE permission.permnam = grant_spec.permission_name
      AND profile.name = ANY (grant_spec.profile_names)
      AND NOT EXISTS (
          SELECT 1 FROM upro_perms already
          WHERE already.permid = permission.permid AND already.proid = profile.proid
      );

    INSERT INTO uacc_perms (accid, permid)
    SELECT account.accid, permission.permid
    FROM uacc account
    JOIN upro profile ON profile.proid = account.proid
    JOIN uperm permission ON permission.permnam = grant_spec.permission_name
    WHERE profile.name = ANY (grant_spec.profile_names)
      AND NOT EXISTS (
          SELECT 1 FROM uacc_perms already
          WHERE already.accid = account.accid AND already.permid = permission.permid
      );
  END LOOP;
END $$;
