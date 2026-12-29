-- L4 : la part société tontine n'est plus calculée qu'en V3.
-- V1 et V2 restent dans le code, dépréciées, jusqu'au lot L-PURGE.
UPDATE public.parameters
SET parval = 'V3',
    pardesc = 'Version du calcul part société tontine. Seule V3 est acceptée.',
    date_mod = NOW(),
    mod_user_id = 'system'
WHERE parkey = 'TONTINE_SOCIETY_SHARE_VERSION'
  AND (parval IS NULL OR UPPER(TRIM(parval)) <> 'V3');
