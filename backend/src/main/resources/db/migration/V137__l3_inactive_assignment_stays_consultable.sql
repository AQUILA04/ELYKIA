-- L3 : un dossier passé INACTIVE reste consultable sur le téléphone.
-- Le trigger V134 émettait un DELETE dès que l'affectation n'était plus ACTIVE,
-- ce qui retirait le client du delta. On émet désormais un UPSERT pour INACTIVE
-- et un DELETE seulement si la ligne d'affectation disparaît.

CREATE OR REPLACE FUNCTION public.trg_mse_client_assignment()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
DECLARE
    v_client_id  BIGINT := COALESCE(NEW.client_id, OLD.client_id);
    v_com        TEXT   := COALESCE(NEW.commercial_username, OLD.commercial_username);
    v_client_uid UUID;
    v_op         TEXT;
BEGIN
    IF public.elykia_sync_is_suppressed() THEN
        RETURN COALESCE(NEW, OLD);
    END IF;

    SELECT sync_uid INTO v_client_uid FROM public.client WHERE id = v_client_id;
    IF v_client_uid IS NULL THEN
        RETURN COALESCE(NEW, OLD);
    END IF;

    IF TG_OP = 'DELETE' THEN
        v_op := 'DELETE';
    ELSE
        v_op := 'UPSERT';
    END IF;

    PERFORM public.elykia_emit_sync_event('CLIENT', v_client_uid, v_client_id::TEXT, 'COMMERCIAL', v_com, v_op);
    RETURN COALESCE(NEW, OLD);
END;
$$;
