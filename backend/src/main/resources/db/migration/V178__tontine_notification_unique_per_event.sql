-- Les notifications tontine se dédoublonnent par (type, entité, événement) : une offre et une demande
-- d'adhésion de même numéro, ou deux événements d'un même membre, ne doivent pas se heurter.
DROP INDEX IF EXISTS uk_app_notification_type_entity_enabled;

CREATE UNIQUE INDEX uk_app_notification_type_entity_enabled ON app_notification (type, entity_id)
    WHERE entity_id IS NOT NULL AND visibility = 'ENABLED' AND resolved_at IS NULL
      AND type NOT IN ('TONTINE_PACK', 'TONTINE_ENROLMENT');

CREATE UNIQUE INDEX uk_app_notification_tontine_event_enabled ON app_notification (type, entity_id, entity_reference)
    WHERE entity_id IS NOT NULL AND visibility = 'ENABLED' AND resolved_at IS NULL
      AND type IN ('TONTINE_PACK', 'TONTINE_ENROLMENT');
