# G5 — Suspension, alertes, profil

Lot unique du plan d'audit. Écarts E22, E23, E28, E29.

## Cas qui faussent l'opération

| Cas | Fait observable | Test |
|---|---|---|
| Suspension HYBRID | Refresh révoqué, autorisation OAuth2 du principal supprimée | `UserService.setActive` + test Flyway `oauth2_authorization` |
| Suspension d'un commercial | Affectation close, compte COM encore réaffectable | `closeOpenAssignmentFreesTheAccountTheSameDay` + exclusion gist |
| Compte COM encore tenu | Pas de désactivation du compte commercial distinct | clôture d'affectation seulement |
| Alerte J-30 | Ligne `staff_alert_log` + notification `STAFF_ALERT` | `alertSchedulerEmitsIdempotentlyAcrossThresholds` |
| Pièce expirée | Alerte `DOCUMENT_EXPIRY` unique | index `uq_staff_alert_log_document` |
| Import matricule inconnu | Aucun contrat créé | `unknownMatriculeDoesNotInventAContract` |
| `/my-profile` | Identité et contrat, pas la rémunération | route + `GET /my-profile` |
