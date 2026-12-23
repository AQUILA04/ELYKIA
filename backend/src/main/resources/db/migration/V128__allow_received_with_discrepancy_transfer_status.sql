-- Autorise le statut RECEIVED_WITH_DISCREPANCY (présent dans l'enum WarehouseTransferStatus).
ALTER TABLE public.warehouse_stock_transfer DROP CONSTRAINT IF EXISTS ck_wst_status;
ALTER TABLE public.warehouse_stock_transfer ADD CONSTRAINT ck_wst_status
    CHECK (status IN ('CREATED','VALIDATED','SHIPPED','RECEIVED','RECEIVED_WITH_DISCREPANCY','CANCELLED'));
