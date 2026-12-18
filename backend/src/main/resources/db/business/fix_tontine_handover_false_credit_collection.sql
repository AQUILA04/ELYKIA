-- NON EXÉCUTÉ. Correctif préparé, hors Flyway. Ne pas déplacer dans db/migration.
-- Ne pas lancer tant qu'un humain n'a pas relu le contrôle ci-dessous sur elykia_prod_db.
--
-- Une remise tontine soldait la vente et publiait un recouvrement de caisse.
-- Le rapport du commercial comptait le montant de la commande dans les recouvrements
-- et dans le total à verser, en plus des collectes tontine. La vente et sa timeline restent.
--
-- Identification : credit.type = 'TONTINE' seulement.
-- Un CREDIT_COLLECTION dont la vente est de type CREDIT reste, même chez un commercial tontine.
--
-- Lignes connues, non exécutées :
--   98284  COM011  2026-12-17  9 050  vente TC2629843320 (crédit 3674, TONTINE)
--          rapport 2346 : recouvrements 9 050 / 1, à verser 10 450 → 0 et 1 400
--   95180  COM015  2026-12-08  24 000 vente TC2625479289 (crédit 3537, TONTINE) FRIDOSE
--   95182  COM015  2026-12-08   4 800 vente TC2625467176 (crédit 3538, TONTINE) MOHAMED
--          rapport 2279 : recouvrements 29 800 / 3, à verser 38 325 → 1 000 / 1 et 9 525
--   95368  COM015  2026-12-08   1 000 vente DIST-013-C28AFD (crédit 2925, CREDIT) VENAVINO
--          recouvrement réel : ne pas y toucher.
-- L'écran du 8 décembre affichait 5 collectes tontine ; le rapport stocké en a 3, pour 8 525.
-- Ce script ne modifie pas les compteurs de collectes ni de livraisons tontine.
--
-- Le journal n'est pas effacé : on ajoute une ligne CREDIT_COLLECTION_CANCEL,
-- comme l'annulation d'un recouvrement (montant négatif, même journée).
-- La contrainte daily_operation_log_type_check (migration V025) autorise ce type.
-- Les compteurs de livraisons tontine et les versements déjà enregistrés ne sont pas touchés.
--
-- Contrôle, à lancer seul avant le bloc DO :
--
-- SELECT l.id,
--        l.commercial_username,
--        l.date,
--        l.amount,
--        l.description,
--        c.id AS credit_id,
--        c.reference AS credit_reference,
--        c.status AS credit_status,
--        ct.id AS timeline_id,
--        ct.reference AS recovery_reference,
--        ct.visibility AS timeline_visibility
--   FROM daily_operation_log l
--   JOIN credit_timeline ct
--     ON position('Rec: ' || ct.reference || ')' IN l.description) > 0
--   JOIN credit c ON c.id = ct.credit_id
--  WHERE l.type = 'CREDIT_COLLECTION'
--    AND l.visibility = 'ENABLED'
--    AND c.type = 'TONTINE'
--    AND NOT EXISTS (
--        SELECT 1
--          FROM daily_operation_log x
--         WHERE x.type = 'CREDIT_COLLECTION_CANCEL'
--           AND x.visibility = 'ENABLED'
--           AND position('Rec: ' || ct.reference || ')' IN x.description) > 0
--    )
--  ORDER BY l.date, l.commercial_username, l.id;

DO $$
DECLARE
    false_line record;
    report_id bigint;
    report_count int;
    report_collections_count int;
    report_collections_amount numeric;
    report_generated numeric;
    report_used numeric;
    report_deposit numeric;
    report_deliveries_count int;
    report_deliveries_amount numeric;
    report_tontine_count int;
    report_tontine_amount numeric;
    cash_to_reverse numeric;
    cancel_description text;
    credit_3674_seen boolean := false;
    credit_3674_status text;
    credit_3674_visibility text;
    credit_3537_seen boolean := false;
    credit_3537_status text;
    credit_3537_visibility text;
    credit_3538_seen boolean := false;
    credit_3538_status text;
    credit_3538_visibility text;
    timeline_seen boolean := false;
    timeline_amount numeric;
    timeline_visibility text;
    corrected int := 0;
BEGIN
    IF EXISTS (SELECT 1 FROM credit WHERE id = 3674) THEN
        credit_3674_seen := true;
        SELECT status, visibility
          INTO credit_3674_status, credit_3674_visibility
          FROM credit
         WHERE id = 3674;
    END IF;

    IF EXISTS (SELECT 1 FROM credit WHERE id = 3537) THEN
        credit_3537_seen := true;
        SELECT status, visibility
          INTO credit_3537_status, credit_3537_visibility
          FROM credit
         WHERE id = 3537;
    END IF;

    IF EXISTS (SELECT 1 FROM credit WHERE id = 3538) THEN
        credit_3538_seen := true;
        SELECT status, visibility
          INTO credit_3538_status, credit_3538_visibility
          FROM credit
         WHERE id = 3538;
    END IF;

    IF EXISTS (SELECT 1 FROM credit_timeline WHERE reference = 'REC-202612-19c0182f') THEN
        timeline_seen := true;
        SELECT amount, visibility
          INTO timeline_amount, timeline_visibility
          FROM credit_timeline
         WHERE reference = 'REC-202612-19c0182f';
    END IF;

    IF EXISTS (SELECT 1 FROM daily_operation_log WHERE id = 98284) THEN
        IF NOT EXISTS (
            SELECT 1
              FROM daily_operation_log
             WHERE id = 98284
               AND commercial_username = 'COM011'
               AND date = DATE '2026-12-17'
               AND type = 'CREDIT_COLLECTION'
               AND amount = 9050
               AND visibility = 'ENABLED'
               AND description = 'Recouvrement crédit (Ref: TC2629843320 | Client : KAFUI KAFUI, Rec: REC-202612-19c0182f)'
               AND date_trunc('second', "timestamp") = TIMESTAMP '2026-12-17 11:16:23'
        ) THEN
            RAISE EXCEPTION
                'La ligne 98284 est présente mais ne correspond plus au recouvrement tontine COM011. Aucune modification.';
        END IF;
    END IF;

    IF EXISTS (SELECT 1 FROM daily_commercial_report WHERE id = 2346) THEN
        IF NOT EXISTS (
            SELECT 1
              FROM daily_commercial_report r
             WHERE r.id = 2346
               AND r.commercial_username = 'COM011'
               AND r.date = DATE '2026-12-17'
               AND r.visibility = 'ENABLED'
               AND (
                    (r.collections_count = 1 AND r.collections_amount = 9050 AND r.total_amount_to_deposit = 10450)
                    OR (r.collections_count = 0 AND r.collections_amount = 0 AND r.total_amount_to_deposit = 1400)
               )
               AND r.tontine_collections_count = 4
               AND r.tontine_collections_amount = 1400
               AND r.tontine_deliveries_count = 1
               AND r.tontine_deliveries_amount = 9050
        ) THEN
            RAISE EXCEPTION
                'Le rapport 2346 est présent mais ne correspond plus au 17 décembre COM011. Aucune modification.';
        END IF;
    END IF;

    IF EXISTS (SELECT 1 FROM daily_operation_log WHERE id = 95180) THEN
        IF NOT EXISTS (
            SELECT 1
              FROM daily_operation_log
             WHERE id = 95180
               AND commercial_username = 'COM015'
               AND date = DATE '2026-12-08'
               AND type = 'CREDIT_COLLECTION'
               AND amount = 24000
               AND visibility = 'ENABLED'
               AND position('TC2625479289' IN description) > 0
        ) THEN
            RAISE EXCEPTION
                'La ligne 95180 est présente mais ne correspond plus à la remise tontine FRIDOSE. Aucune modification.';
        END IF;
    END IF;

    IF EXISTS (SELECT 1 FROM daily_operation_log WHERE id = 95182) THEN
        IF NOT EXISTS (
            SELECT 1
              FROM daily_operation_log
             WHERE id = 95182
               AND commercial_username = 'COM015'
               AND date = DATE '2026-12-08'
               AND type = 'CREDIT_COLLECTION'
               AND amount = 4800
               AND visibility = 'ENABLED'
               AND position('TC2625467176' IN description) > 0
        ) THEN
            RAISE EXCEPTION
                'La ligne 95182 est présente mais ne correspond plus à la remise tontine MOHAMED. Aucune modification.';
        END IF;
    END IF;

    IF EXISTS (SELECT 1 FROM daily_operation_log WHERE id = 95368) THEN
        IF NOT EXISTS (
            SELECT 1
              FROM daily_operation_log
             WHERE id = 95368
               AND commercial_username = 'COM015'
               AND date = DATE '2026-12-08'
               AND type = 'CREDIT_COLLECTION'
               AND amount = 1000
               AND visibility = 'ENABLED'
               AND position('DIST-013-C28AFD' IN description) > 0
        ) THEN
            RAISE EXCEPTION
                'La ligne 95368 est présente mais ne correspond plus au recouvrement crédit VENAVINO. Aucune modification.';
        END IF;
    END IF;

    IF EXISTS (SELECT 1 FROM daily_commercial_report WHERE id = 2279) THEN
        IF NOT EXISTS (
            SELECT 1
              FROM daily_commercial_report r
             WHERE r.id = 2279
               AND r.commercial_username = 'COM015'
               AND r.date = DATE '2026-12-08'
               AND r.visibility = 'ENABLED'
               AND (
                    (r.collections_count = 3 AND r.collections_amount = 29800 AND r.total_amount_to_deposit = 38325)
                    OR (r.collections_count = 1 AND r.collections_amount = 1000 AND r.total_amount_to_deposit = 9525)
               )
               AND r.tontine_collections_count = 3
               AND r.tontine_collections_amount = 8525
               AND r.tontine_deliveries_count = 2
               AND r.tontine_deliveries_amount = 28800
        ) THEN
            RAISE EXCEPTION
                'Le rapport 2279 est présent mais ne correspond plus au 8 décembre COM015. Aucune modification.';
        END IF;
    END IF;

    FOR false_line IN
        SELECT l.id,
               l.commercial_username,
               l.date,
               l.amount,
               coalesce(l.reliquat_generated_amount, 0) AS generated,
               coalesce(l.reliquat_used_amount, 0) AS used,
               l.description,
               ct.reference AS recovery_reference
          FROM daily_operation_log l
          JOIN credit_timeline ct
            ON position('Rec: ' || ct.reference || ')' IN l.description) > 0
          JOIN credit c ON c.id = ct.credit_id
         WHERE l.type = 'CREDIT_COLLECTION'
           AND l.visibility = 'ENABLED'
           AND c.type = 'TONTINE'
           AND ct.reference IS NOT NULL
           AND NOT EXISTS (
                SELECT 1
                  FROM daily_operation_log x
                 WHERE x.type = 'CREDIT_COLLECTION_CANCEL'
                   AND x.visibility = 'ENABLED'
                   AND position('Rec: ' || ct.reference || ')' IN x.description) > 0
           )
         ORDER BY l.id
    LOOP
        IF position('(Ref:' IN false_line.description) = 0 THEN
            RAISE EXCEPTION 'Description sans référence de vente, ligne %', false_line.id;
        END IF;

        SELECT count(*)
          INTO report_count
          FROM daily_commercial_report r
         WHERE r.commercial_username = false_line.commercial_username
           AND r.date = false_line.date
           AND r.visibility = 'ENABLED';
        IF report_count <> 1 THEN
            RAISE EXCEPTION
                'Rapport ENABLED introuvable ou en double pour % le % (ligne %).',
                false_line.commercial_username, false_line.date, false_line.id;
        END IF;

        SELECT r.id,
               coalesce(r.collections_count, 0),
               coalesce(r.collections_amount, 0),
               coalesce(r.total_reliquat_generated_amount, 0),
               coalesce(r.total_reliquat_used_amount, 0),
               coalesce(r.total_amount_to_deposit, 0),
               coalesce(r.tontine_deliveries_count, 0),
               coalesce(r.tontine_deliveries_amount, 0),
               coalesce(r.tontine_collections_count, 0),
               coalesce(r.tontine_collections_amount, 0)
          INTO report_id, report_collections_count, report_collections_amount, report_generated, report_used,
               report_deposit, report_deliveries_count, report_deliveries_amount, report_tontine_count,
               report_tontine_amount
          FROM daily_commercial_report r
         WHERE r.commercial_username = false_line.commercial_username
           AND r.date = false_line.date
           AND r.visibility = 'ENABLED'
         FOR UPDATE;

        cash_to_reverse := false_line.amount + false_line.generated - false_line.used;
        IF report_collections_count < 1
           OR report_collections_amount < false_line.amount
           OR report_generated < false_line.generated
           OR report_used < false_line.used
           OR report_deposit < cash_to_reverse THEN
            RAISE EXCEPTION
                'Rapport % du % insuffisant pour retirer le recouvrement % (ligne %).',
                false_line.commercial_username, false_line.date, false_line.amount, false_line.id;
        END IF;

        cancel_description := 'Annulation recouvrement crédit '
            || substring(false_line.description FROM position('(Ref:' IN false_line.description));

        INSERT INTO daily_operation_log (
            reg_user_id, date_reg, visibility,
            amount, commercial_username, date, description, reference, "timestamp", type,
            reliquat_generated_amount, reliquat_used_amount
        ) VALUES (
            'SCRIPT', now(), 'ENABLED',
            -false_line.amount, false_line.commercial_username, false_line.date,
            cancel_description, 'Annulation Recouvrement', now(), 'CREDIT_COLLECTION_CANCEL',
            -false_line.generated, -false_line.used
        );

        UPDATE daily_commercial_report AS report_row
           SET collections_count = report_row.collections_count - 1,
               collections_amount = report_row.collections_amount - false_line.amount,
               total_reliquat_generated_amount = coalesce(report_row.total_reliquat_generated_amount, 0) - false_line.generated,
               total_reliquat_used_amount = coalesce(report_row.total_reliquat_used_amount, 0) - false_line.used,
               total_amount_to_deposit = report_row.total_amount_to_deposit - cash_to_reverse,
               mod_user_id = 'SCRIPT',
               date_mod = now()
         WHERE report_row.id = report_id;

        IF (SELECT r.tontine_deliveries_count FROM daily_commercial_report r WHERE r.id = report_id) <> report_deliveries_count
           OR (SELECT r.tontine_deliveries_amount FROM daily_commercial_report r WHERE r.id = report_id) <> report_deliveries_amount
           OR (SELECT r.tontine_collections_count FROM daily_commercial_report r WHERE r.id = report_id) <> report_tontine_count
           OR (SELECT r.tontine_collections_amount FROM daily_commercial_report r WHERE r.id = report_id) <> report_tontine_amount THEN
            RAISE EXCEPTION 'Les compteurs tontine du rapport % ont bougé.', report_id;
        END IF;

        corrected := corrected + 1;
        RAISE NOTICE 'Recouvrement de remise retiré : % % ligne % montant %',
            false_line.commercial_username, false_line.date, false_line.id, false_line.amount;
    END LOOP;

    IF EXISTS (
        SELECT 1 FROM daily_operation_log
         WHERE id = 98284
           AND type = 'CREDIT_COLLECTION'
           AND visibility = 'ENABLED'
    ) AND NOT EXISTS (
        SELECT 1 FROM daily_operation_log
         WHERE type = 'CREDIT_COLLECTION_CANCEL'
           AND visibility = 'ENABLED'
           AND position('Rec: REC-202612-19c0182f)' IN description) > 0
    ) THEN
        RAISE EXCEPTION 'La ligne 98284 est toujours un recouvrement non extourné.';
    END IF;

    IF EXISTS (
        SELECT 1 FROM daily_operation_log
         WHERE id = 95180 AND type = 'CREDIT_COLLECTION' AND visibility = 'ENABLED'
    ) AND NOT EXISTS (
        SELECT 1 FROM daily_operation_log
         WHERE type = 'CREDIT_COLLECTION_CANCEL' AND visibility = 'ENABLED'
           AND position('TC2625479289' IN description) > 0
    ) THEN
        RAISE EXCEPTION 'La ligne 95180 est toujours un recouvrement non extourné.';
    END IF;

    IF EXISTS (
        SELECT 1 FROM daily_operation_log
         WHERE id = 95182 AND type = 'CREDIT_COLLECTION' AND visibility = 'ENABLED'
    ) AND NOT EXISTS (
        SELECT 1 FROM daily_operation_log
         WHERE type = 'CREDIT_COLLECTION_CANCEL' AND visibility = 'ENABLED'
           AND position('TC2625467176' IN description) > 0
    ) THEN
        RAISE EXCEPTION 'La ligne 95182 est toujours un recouvrement non extourné.';
    END IF;

    IF EXISTS (SELECT 1 FROM daily_operation_log WHERE id = 95368) AND (
        NOT EXISTS (
            SELECT 1 FROM daily_operation_log
             WHERE id = 95368
               AND type = 'CREDIT_COLLECTION'
               AND visibility = 'ENABLED'
               AND amount = 1000
        )
        OR EXISTS (
            SELECT 1 FROM daily_operation_log
             WHERE type = 'CREDIT_COLLECTION_CANCEL'
               AND visibility = 'ENABLED'
               AND position('DIST-013-C28AFD' IN description) > 0
        )
    ) THEN
        RAISE EXCEPTION 'Le recouvrement réel 95368 (VENAVINO, 1 000 FCFA) ne doit pas être extourné.';
    END IF;

    IF credit_3674_seen AND (
        (SELECT status FROM credit WHERE id = 3674) IS DISTINCT FROM credit_3674_status
        OR (SELECT visibility FROM credit WHERE id = 3674) IS DISTINCT FROM credit_3674_visibility
    ) THEN
        RAISE EXCEPTION 'La vente 3674 a été modifiée.';
    END IF;

    IF credit_3537_seen AND (
        (SELECT status FROM credit WHERE id = 3537) IS DISTINCT FROM credit_3537_status
        OR (SELECT visibility FROM credit WHERE id = 3537) IS DISTINCT FROM credit_3537_visibility
    ) THEN
        RAISE EXCEPTION 'La vente tontine 3537 a été modifiée.';
    END IF;

    IF credit_3538_seen AND (
        (SELECT status FROM credit WHERE id = 3538) IS DISTINCT FROM credit_3538_status
        OR (SELECT visibility FROM credit WHERE id = 3538) IS DISTINCT FROM credit_3538_visibility
    ) THEN
        RAISE EXCEPTION 'La vente tontine 3538 a été modifiée.';
    END IF;

    IF timeline_seen AND (
        (SELECT amount FROM credit_timeline WHERE reference = 'REC-202612-19c0182f') IS DISTINCT FROM timeline_amount
        OR (SELECT visibility FROM credit_timeline WHERE reference = 'REC-202612-19c0182f') IS DISTINCT FROM timeline_visibility
    ) THEN
        RAISE EXCEPTION 'La timeline REC-202612-19c0182f a été modifiée.';
    END IF;

    RAISE NOTICE 'Lignes de remise extournées : %', corrected;
END $$;
