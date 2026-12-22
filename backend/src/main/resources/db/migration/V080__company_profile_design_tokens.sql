-- Extend company_profile with design system tokens (fonts, radius preset, square logo mark)
-- and align untouched legacy default palette (#003366) to the ELYKIA reference navy (#0a2472).

ALTER TABLE public.company_profile
    ADD COLUMN IF NOT EXISTS font_sans              VARCHAR(40)  NOT NULL DEFAULT 'INTER',
    ADD COLUMN IF NOT EXISTS font_mono              VARCHAR(40)  NOT NULL DEFAULT 'DM_MONO',
    ADD COLUMN IF NOT EXISTS radius_preset          VARCHAR(20)  NOT NULL DEFAULT 'DEFAULT',
    ADD COLUMN IF NOT EXISTS logo_mark_data         BYTEA,
    ADD COLUMN IF NOT EXISTS logo_mark_content_type VARCHAR(80),
    ADD COLUMN IF NOT EXISTS logo_mark_filename     VARCHAR(255);

-- Update only installations that still use the legacy unmodified default primary color (#003366).
-- Any customized enterprise palette is preserved untouched.
UPDATE public.company_profile
SET primary_color      = '#0a2472',
    secondary_color    = CASE WHEN secondary_color = '#0095c8' THEN '#1565c0' ELSE secondary_color END,
    sidebar_text_color = CASE WHEN sidebar_text_color = '#1e293b' THEN '#0d1b3e' ELSE sidebar_text_color END,
    background_color   = CASE WHEN background_color = '#f2f4f8' THEN '#f2f5fc' ELSE background_color END,
    -- New version so browsers holding the old palette (ETag "company-v<n>" + localStorage) reload it.
    theme_version      = theme_version + 1
WHERE LOWER(primary_color) = '#003366';
