-- Lien entre le paiement de salaire et la dépense SALAIRE créée au décaissement.
ALTER TABLE public.payroll_payment
    ADD COLUMN IF NOT EXISTS expense_id BIGINT REFERENCES public.expense(id);

CREATE UNIQUE INDEX IF NOT EXISTS uq_payroll_payment_expense
    ON public.payroll_payment (expense_id)
    WHERE expense_id IS NOT NULL;
