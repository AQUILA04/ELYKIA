-- V115 : l'unicité des instantanés de besoins doit aussi couvrir agency_id NULL (vue « toutes agences »).
-- Postgres traite les NULL comme distincts par défaut ; NULLS NOT DISTINCT (PG15+) évite les doublons concurrents.
-- Migration additive : V114 reste inchangée (checksum Flyway préservé sur les bases où elle est déjà appliquée).
ALTER TABLE public.tontine_pack_need_snapshot
    DROP CONSTRAINT IF EXISTS uq_tontine_pack_need_snapshot;

-- Purge préalable d'éventuels doublons (agency_id NULL) créés avant cette contrainte : on garde le plus récent.
DELETE FROM public.tontine_pack_need_snapshot a
USING public.tontine_pack_need_snapshot b
WHERE a.id < b.id
  AND a.snapshot_date = b.snapshot_date
  AND a.session_id = b.session_id
  AND a.article_id = b.article_id
  AND a.agency_id IS NOT DISTINCT FROM b.agency_id;

ALTER TABLE public.tontine_pack_need_snapshot
    ADD CONSTRAINT uq_tontine_pack_need_snapshot
    UNIQUE NULLS NOT DISTINCT (snapshot_date, session_id, agency_id, article_id);
