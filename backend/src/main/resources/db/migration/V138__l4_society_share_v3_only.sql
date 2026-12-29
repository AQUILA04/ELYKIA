-- L4 : prépare la bascule V3 de la part société sans recalculer ici.
-- Le paramètre TONTINE_SOCIETY_SHARE_VERSION n'est pas modifié.
-- Le runner applicatif lance le recalcul V2 -> V3 (run, snapshots, échecs)
-- puis passe le paramètre à V3 seulement si le run se termine sans échec.
-- Si la base est déjà en V3, le marqueur est DONE et le démarrage ne relance rien.

INSERT INTO public.parameters (
    parkey, parval, pardesc, visibility, reg_user_id, date_reg
)
SELECT
    'TONTINE_SOCIETY_SHARE_V3_CUTOVER',
    CASE
        WHEN EXISTS (
            SELECT 1
            FROM public.parameters
            WHERE parkey = 'TONTINE_SOCIETY_SHARE_VERSION'
              AND UPPER(TRIM(parval)) = 'V3'
        ) THEN 'DONE'
        ELSE 'PENDING'
    END,
    'Bascule V3 de la part société. PENDING tant que le recalcul n''est pas terminé.',
    'ENABLED',
    'SYSTEM_MIGRATION',
    NOW()
WHERE NOT EXISTS (
    SELECT 1
    FROM public.parameters
    WHERE parkey = 'TONTINE_SOCIETY_SHARE_V3_CUTOVER'
);
