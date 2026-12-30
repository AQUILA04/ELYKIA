-- G11 / E42 : les substituts voyagent avec l'article dans la synchro mobile v2.
-- Toute modification d'un lien ré-émet l'article d'origine.
CREATE OR REPLACE FUNCTION public.trg_mse_article_substitute()
RETURNS TRIGGER
LANGUAGE plpgsql
AS $$
DECLARE
    v_art_id BIGINT;
    v_art_uid UUID;
BEGIN
    IF public.elykia_sync_is_suppressed() THEN
        RETURN COALESCE(NEW, OLD);
    END IF;

    v_art_id := CASE WHEN TG_OP = 'DELETE' THEN OLD.article_id ELSE NEW.article_id END;
    SELECT sync_uid INTO v_art_uid FROM public.articles WHERE id = v_art_id;
    IF v_art_uid IS NOT NULL THEN
        PERFORM public.elykia_emit_sync_event('ARTICLE', v_art_uid, v_art_id::TEXT, 'GLOBAL', '*', 'UPSERT');
    END IF;
    RETURN COALESCE(NEW, OLD);
END;
$$;

DROP TRIGGER IF EXISTS trg_mse_article_substitute ON public.article_substitute;
CREATE TRIGGER trg_mse_article_substitute
    AFTER INSERT OR UPDATE OR DELETE ON public.article_substitute
    FOR EACH ROW EXECUTE FUNCTION public.trg_mse_article_substitute();

-- Les liens déjà configurés doivent aussi atteindre les téléphones initialisés avant ce lot.
SELECT public.elykia_emit_sync_event('ARTICLE', a.sync_uid, a.id::TEXT, 'GLOBAL', '*', 'UPSERT')
FROM public.articles a
WHERE EXISTS (SELECT 1 FROM public.article_substitute s WHERE s.article_id = a.id);
