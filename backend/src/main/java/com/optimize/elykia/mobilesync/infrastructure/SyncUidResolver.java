package com.optimize.elykia.mobilesync.infrastructure;

import com.optimize.elykia.mobilesync.domain.SyncEntityType;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.util.Optional;
import java.util.UUID;

/**
 * Résout de façon déterministe et indexée les identifiants universels {@code sync_uid}
 * vers les clés internes PostgreSQL ({@code BIGINT id}) sans aucune table {@code id_mappings}
 * côté client. Supporte également les alias transparents ({@code mobile_uid_alias}) en cas
 * de dédoublonnage naturel (ex. localité créée avec un nom déjà existant).
 */
@Repository
@RequiredArgsConstructor
public class SyncUidResolver {

    private final JdbcClient jdbc;

    public Optional<Long> resolveServerId(SyncEntityType type, UUID uid) {
        if (type == null || uid == null) {
            return Optional.empty();
        }
        UUID effectiveUid = resolveCanonicalUid(type, uid);
        String sql = "SELECT " + type.primaryKeyColumn()
                + " FROM public." + type.tableName()
                + " WHERE sync_uid = :uid";
        return jdbc.sql(sql)
                .param("uid", effectiveUid)
                .query(Long.class)
                .optional();
    }

    public UUID resolveCanonicalUid(SyncEntityType type, UUID uid) {
        if (uid == null) {
            return null;
        }
        return jdbc.sql("""
                SELECT canonical_uid
                FROM public.mobile_uid_alias
                WHERE alias_uid = :aliasUid AND entity_type = :entityType
                """)
                .param("aliasUid", uid)
                .param("entityType", type.name())
                .query(UUID.class)
                .optional()
                .orElse(uid);
    }

    public Optional<UUID> resolveSyncUid(SyncEntityType type, Long serverId) {
        if (type == null || serverId == null) {
            return Optional.empty();
        }
        String sql = "SELECT sync_uid FROM public." + type.tableName()
                + " WHERE " + type.primaryKeyColumn() + " = :id";
        return jdbc.sql(sql)
                .param("id", serverId)
                .query(UUID.class)
                .optional();
    }

    /**
     * Lie de manière atomique le {@code sync_uid} généré par le mobile à l'entité PostgreSQL
     * fraîchement insérée dans la même transaction, et aligne les événements {@code mobile_sync_event}
     * émis dans cette transaction afin que le Change Log porte le {@code sync_uid} canonique.
     *
     * @return le {@code seq} le plus récent émis pour cette entité dans la transaction courante
     */
    public long bindSyncUid(SyncEntityType type, Long serverId, UUID clientSyncUid) {
        if (serverId == null || clientSyncUid == null) {
            return 0L;
        }
        jdbc.sql("SELECT set_config('elykia.sync_suppress_trigger', '1', true)").query(String.class).single();
        try {
            String updateEntitySql = "UPDATE public." + type.tableName()
                    + " SET sync_uid = :uid WHERE " + type.primaryKeyColumn() + " = :id";
            jdbc.sql(updateEntitySql)
                    .param("uid", clientSyncUid)
                    .param("id", serverId)
                    .update();

            jdbc.sql("""
                    UPDATE public.mobile_sync_event
                    SET entity_uid = :uid
                    WHERE txid = pg_current_xact_id()
                      AND entity_type = :entityType
                      AND entity_id = :entityId
                    """)
                    .param("uid", clientSyncUid)
                    .param("entityType", type.name())
                    .param("entityId", serverId.toString())
                    .update();
        } finally {
            jdbc.sql("SELECT set_config('elykia.sync_suppress_trigger', '0', true)").query(String.class).single();
        }

        return jdbc.sql("""
                SELECT COALESCE(MAX(seq), 0)
                FROM public.mobile_sync_event
                WHERE txid = pg_current_xact_id()
                  AND entity_type = :entityType
                  AND entity_id = :entityId
                """)
                .param("entityType", type.name())
                .param("entityId", serverId.toString())
                .query(Long.class)
                .single();
    }

    public long latestSeqForEntity(SyncEntityType type, Long serverId) {
        if (serverId == null) {
            return 0L;
        }
        return jdbc.sql("""
                SELECT COALESCE(MAX(seq), 0)
                FROM public.mobile_sync_event
                WHERE entity_type = :entityType AND entity_id = :entityId
                """)
                .param("entityType", type.name())
                .param("entityId", serverId.toString())
                .query(Long.class)
                .single();
    }

    public void registerAlias(UUID aliasUid, SyncEntityType type, UUID canonicalUid) {
        if (aliasUid == null || canonicalUid == null || aliasUid.equals(canonicalUid)) {
            return;
        }
        jdbc.sql("""
                INSERT INTO public.mobile_uid_alias (alias_uid, entity_type, canonical_uid)
                VALUES (:aliasUid, :entityType, :canonicalUid)
                ON CONFLICT (alias_uid) DO UPDATE SET canonical_uid = EXCLUDED.canonical_uid
                """)
                .param("aliasUid", aliasUid)
                .param("entityType", type.name())
                .param("canonicalUid", canonicalUid)
                .update();
    }
}
