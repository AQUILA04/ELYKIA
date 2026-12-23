-- Lot 3 : Substitution d'articles en rupture (même Articles.type, stock canonique)
CREATE TABLE IF NOT EXISTS article_substitute (
    id BIGSERIAL PRIMARY KEY,
    article_id BIGINT NOT NULL REFERENCES articles(id) ON DELETE CASCADE,
    substitute_article_id BIGINT NOT NULL REFERENCES articles(id) ON DELETE CASCADE,
    sort_order INTEGER NOT NULL DEFAULT 0,
    CONSTRAINT uq_article_substitute UNIQUE (article_id, substitute_article_id),
    CONSTRAINT chk_article_substitute_no_self CHECK (article_id <> substitute_article_id)
);

CREATE INDEX IF NOT EXISTS idx_article_substitute_article_order
    ON article_substitute (article_id, sort_order);

CREATE INDEX IF NOT EXISTS idx_article_substitute_target
    ON article_substitute (substitute_article_id);

ALTER TABLE credit_articles
    ADD COLUMN IF NOT EXISTS substituted_from_article_id BIGINT;

ALTER TABLE order_items
    ADD COLUMN IF NOT EXISTS substituted_from_article_id BIGINT;

ALTER TABLE tontine_delivery_item
    ADD COLUMN IF NOT EXISTS substituted_from_article_id BIGINT;
