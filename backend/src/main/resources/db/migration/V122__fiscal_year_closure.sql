-- Clôture d'exercice annuel : exercice, clôtures d'agence, points attestés et jours fériés.

CREATE TABLE fiscal_year (
    id                 BIGSERIAL PRIMARY KEY,
    fiscal_year        INTEGER NOT NULL,
    complementary_end  DATE,
    closed_by          VARCHAR(120),
    closed_at          TIMESTAMP,
    reopen_reason      VARCHAR(500),
    CONSTRAINT uq_fiscal_year UNIQUE (fiscal_year)
);

CREATE TABLE fiscal_year_agency_closure (
    id             BIGSERIAL PRIMARY KEY,
    fiscal_year    INTEGER NOT NULL,
    agency_id      BIGINT NOT NULL,
    closed_by      VARCHAR(120),
    closed_at      TIMESTAMP,
    reopen_reason  VARCHAR(500),
    CONSTRAINT uq_fiscal_year_agency_closure UNIQUE (fiscal_year, agency_id)
);

CREATE TABLE fiscal_year_check (
    id            BIGSERIAL PRIMARY KEY,
    fiscal_year   INTEGER NOT NULL,
    agency_id     BIGINT NOT NULL,
    code          VARCHAR(40) NOT NULL,
    confirmed_by  VARCHAR(120) NOT NULL,
    confirmed_at  TIMESTAMP NOT NULL,
    CONSTRAINT uq_fiscal_year_check UNIQUE (fiscal_year, agency_id, code)
);

CREATE TABLE non_working_day (
    id        BIGSERIAL PRIMARY KEY,
    off_date  DATE NOT NULL,
    label     VARCHAR(120) NOT NULL,
    CONSTRAINT uq_non_working_day UNIQUE (off_date)
);

-- Droits. La délégation au secrétariat (ROLE_YEAR_CLOSE_AGENCY) reste accordée au cas par cas.
INSERT INTO public.uperm (reg_user_id, date_reg, visibility, permnam, permdfltnam)
SELECT 'System', NOW(), 'ENABLED', p.name, p.name
FROM (VALUES ('ROLE_YEAR_CLOSE_AGENCY'), ('ROLE_YEAR_CLOSE'), ('ROLE_YEAR_REOPEN')) AS p(name)
WHERE NOT EXISTS (SELECT 1 FROM public.uperm u WHERE u.permnam = p.name);

INSERT INTO public.upro_perms (permid, proid)
SELECT u.permid, pr.proid
FROM public.uperm u
CROSS JOIN public.upro pr
WHERE u.permnam IN ('ROLE_YEAR_CLOSE_AGENCY', 'ROLE_YEAR_CLOSE', 'ROLE_YEAR_REOPEN')
  AND pr.name IN ('GESTIONNAIRE', 'ADMIN', 'SUPER_ADMIN')
  AND NOT EXISTS (SELECT 1 FROM public.upro_perms up WHERE up.permid = u.permid AND up.proid = pr.proid);

INSERT INTO public.uacc_perms (accid, permid)
SELECT a.accid, u.permid
FROM public.uacc a
JOIN public.upro pr ON pr.proid = a.proid
CROSS JOIN public.uperm u
WHERE u.permnam IN ('ROLE_YEAR_CLOSE_AGENCY', 'ROLE_YEAR_CLOSE', 'ROLE_YEAR_REOPEN')
  AND pr.name IN ('GESTIONNAIRE', 'ADMIN', 'SUPER_ADMIN')
  AND NOT EXISTS (SELECT 1 FROM public.uacc_perms ap WHERE ap.accid = a.accid AND ap.permid = u.permid);
