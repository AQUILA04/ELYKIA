package com.optimize.elykia.mobilesync.domain;

import java.util.Arrays;
import java.util.Optional;

/**
 * Catalogue canonique des types d'entités synchronisés par le Mobile Sync Engine v2.
 * Les noms correspondent strictement aux valeurs de {@code mobile_sync_event.entity_type}
 * et au backfill {@code elykia_legacy_sync_uid}.
 */
public enum SyncEntityType {
    PARAMETER("parameters", "parid", Scope.GLOBAL),
    ARTICLE("articles", "id", Scope.GLOBAL),
    LOCALITY("locality", "id", Scope.GLOBAL),
    COMMERCIAL_STOCK("commercial_stock_position", "id", Scope.COMMERCIAL),
    CLIENT("client", "id", Scope.COMMERCIAL),
    ACCOUNT("account", "id", Scope.COMMERCIAL),
    DISTRIBUTION("credit", "id", Scope.COMMERCIAL),
    RECOVERY("credit_timeline", "id", Scope.COMMERCIAL),
    ORDER("orders", "id", Scope.COMMERCIAL),
    RELIQUAT("client_reliquats", "id", Scope.COMMERCIAL),
    TONTINE_SESSION("tontine_session", "id", Scope.AGENCY),
    TONTINE_PACK("tontine_pack", "id", Scope.GLOBAL),
    TONTINE_MEMBER("tontine_member", "id", Scope.COMMERCIAL),
    TONTINE_COLLECTION("tontine_collection", "id", Scope.COMMERCIAL),
    TONTINE_DELIVERY("tontine_delivery", "id", Scope.COMMERCIAL),
    TONTINE_AMOUNT_HISTORY("tontine_member_amount_history", "id", Scope.COMMERCIAL),
    /** Push seulement : demande d'annulation d'une collecte déjà synchronisée. */
    TONTINE_COLLECTION_CANCEL_REQUEST("tontine_collection_cancel_request", "id", Scope.COMMERCIAL);

    public enum Scope {
        GLOBAL,
        AGENCY,
        COMMERCIAL
    }

    private final String tableName;
    private final String primaryKeyColumn;
    private final Scope scope;

    SyncEntityType(String tableName, String primaryKeyColumn, Scope scope) {
        this.tableName = tableName;
        this.primaryKeyColumn = primaryKeyColumn;
        this.scope = scope;
    }

    public String tableName() {
        return tableName;
    }

    public String primaryKeyColumn() {
        return primaryKeyColumn;
    }

    public Scope scope() {
        return scope;
    }

    public static Optional<SyncEntityType> fromCode(String raw) {
        if (raw == null || raw.isBlank()) {
            return Optional.empty();
        }
        String normalized = raw.trim().toUpperCase(java.util.Locale.ROOT);
        return Arrays.stream(values())
                .filter(v -> v.name().equals(normalized))
                .findFirst();
    }
}
