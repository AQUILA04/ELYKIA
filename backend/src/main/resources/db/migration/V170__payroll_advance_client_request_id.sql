-- G4 : une demande d'avance renvoyée par le téléphone ne crée pas de seconde avance.
ALTER TABLE public.payroll_salary_advance
    ADD COLUMN IF NOT EXISTS client_request_id VARCHAR(120);

CREATE UNIQUE INDEX IF NOT EXISTS uk_payroll_salary_advance_client_request
    ON public.payroll_salary_advance (staff_member_id, client_request_id)
    WHERE client_request_id IS NOT NULL;
