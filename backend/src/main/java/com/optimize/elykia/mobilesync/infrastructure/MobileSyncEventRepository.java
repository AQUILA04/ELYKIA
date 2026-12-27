package com.optimize.elykia.mobilesync.infrastructure;

import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Repository;

import java.sql.Timestamp;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

/**
 * Accès PostgreSQL au Change Log monotone ({@code mobile_sync_event}),
 * aux métadonnées de rétention ({@code mobile_sync_meta}) et au journal
 * d'idempotence ({@code mobile_mutation_receipt}).
 *
 * <p>Utilise la visibilité transactionnelle PostgreSQL ({@code txid < pg_snapshot_xmin(pg_current_snapshot())})
 * afin de garantir qu'aucune transaction concurrente plus ancienne ne puisse jamais passer
 * sous le curseur retourné au client mobile.</p>
 */
@Repository
@RequiredArgsConstructor
public class MobileSyncEventRepository {

    private final JdbcClient jdbc;

    public record SyncMeta(long oldestAvailableSeq, int retentionDays) {
    }

    public record SyncEventRow(
            long seq,
            String entityType,
            UUID entityUid,
            String entityId,
            String op
    ) {
    }

    public record MutationReceiptRow(
            UUID mutationId,
            String commercialUsername,
            String aggregateType,
            UUID aggregateUid,
            String serverEntityId,
            String status,
            String errorCode,
            String errorMessage,
            String responseJson,
            Long serverSeq
    ) {
    }

    public SyncMeta loadMeta() {
        return jdbc.sql("""
                SELECT oldest_available_seq, retention_days
                FROM public.mobile_sync_meta
                WHERE id = 1
                """)
                .query((rs, rowNum) -> new SyncMeta(
                        rs.getLong("oldest_available_seq"),
                        rs.getInt("retention_days")
                ))
                .optional()
                .orElse(new SyncMeta(0L, 35));
    }

    /**
     * Retourne le plus grand {@code seq} strictement commité et antérieur à toute
     * transaction actuellement ouverte dans PostgreSQL (barrière {@code xid8}).
     */
    public long getSafeLatestCursor() {
        Long value = jdbc.sql("""
                SELECT COALESCE(MAX(seq), 0)
                FROM public.mobile_sync_event
                WHERE txid < pg_snapshot_xmin(pg_current_snapshot())
                """)
                .query(Long.class)
                .single();
        return value != null ? value : 0L;
    }

    /**
     * Retourne les événements strictement postérieurs à {@code cursor} et visibles en sécurité
     * ({@code txid < pg_snapshot_xmin(pg_current_snapshot())}) dans le périmètre du commercial.
     *
     * <p>Important : ne saute jamais un événement appartenant à une transaction concurrente
     * encore ouverte — on coupe à la première séquence non encore committée
     * ({@code seq < min_open_tx_seq}) pour que {@code nextCursor} reste strictement monotone
     * sans trou.</p>
     */
    public List<SyncEventRow> fetchVisibleEventsAfter(
            long cursor,
            String commercialUsername,
            Long agencyId,
            int limit
    ) {
        String agencyKey = agencyId != null ? agencyId.toString() : "__NONE__";
        return jdbc.sql("""
                WITH barrier AS (
                    SELECT COALESCE(
                        (SELECT MIN(seq)
                         FROM public.mobile_sync_event
                         WHERE seq > :cursor
                           AND txid >= pg_snapshot_xmin(pg_current_snapshot())),
                        9223372036854775807
                    ) AS max_safe_exclusive
                )
                SELECT e.seq, e.entity_type, e.entity_uid, e.entity_id, e.op
                FROM public.mobile_sync_event e, barrier b
                WHERE e.seq > :cursor
                  AND e.seq < b.max_safe_exclusive
                  AND e.txid < pg_snapshot_xmin(pg_current_snapshot())
                  AND (
                      e.scope_type = 'GLOBAL'
                      OR (e.scope_type = 'AGENCY' AND e.scope_key = :agencyKey)
                      OR (e.scope_type = 'COMMERCIAL' AND e.scope_key = :commercialUsername)
                  )
                ORDER BY e.seq ASC
                LIMIT :limit
                """)
                .param("cursor", cursor)
                .param("agencyKey", agencyKey)
                .param("commercialUsername", commercialUsername)
                .param("limit", limit)
                .query((rs, rowNum) -> new SyncEventRow(
                        rs.getLong("seq"),
                        rs.getString("entity_type"),
                        rs.getObject("entity_uid", UUID.class),
                        rs.getString("entity_id"),
                        rs.getString("op")
                ))
                .list();
    }

    public Optional<MutationReceiptRow> findReceipt(UUID mutationId) {
        return jdbc.sql("""
                SELECT mutation_id, commercial_username, aggregate_type, aggregate_uid,
                       server_entity_id, status, error_code, error_message,
                       response_json::TEXT AS response_json, server_seq
                FROM public.mobile_mutation_receipt
                WHERE mutation_id = :mutationId
                """)
                .param("mutationId", mutationId)
                .query((rs, rowNum) -> new MutationReceiptRow(
                        rs.getObject("mutation_id", UUID.class),
                        rs.getString("commercial_username"),
                        rs.getString("aggregate_type"),
                        rs.getObject("aggregate_uid", UUID.class),
                        rs.getString("server_entity_id"),
                        rs.getString("status"),
                        rs.getString("error_code"),
                        rs.getString("error_message"),
                        rs.getString("response_json"),
                        rs.getObject("server_seq") != null ? rs.getLong("server_seq") : null
                ))
                .optional();
    }

    public void saveReceipt(
            UUID mutationId,
            String commercialUsername,
            String aggregateType,
            UUID aggregateUid,
            String serverEntityId,
            String status,
            String errorCode,
            String errorMessage,
            String responseJson,
            Long serverSeq,
            Instant createdAt
    ) {
        jdbc.sql("""
                INSERT INTO public.mobile_mutation_receipt (
                    mutation_id, commercial_username, aggregate_type, aggregate_uid,
                    server_entity_id, status, error_code, error_message,
                    response_json, server_seq, created_at
                ) VALUES (
                    :mutationId, :commercialUsername, :aggregateType, :aggregateUid,
                    :serverEntityId, :status, :errorCode, :errorMessage,
                    CAST(:responseJson AS JSONB), :serverSeq, :createdAt
                )
                ON CONFLICT (mutation_id) DO NOTHING
                """)
                .param("mutationId", mutationId)
                .param("commercialUsername", commercialUsername)
                .param("aggregateType", aggregateType)
                .param("aggregateUid", aggregateUid)
                .param("serverEntityId", serverEntityId)
                .param("status", status)
                .param("errorCode", errorCode)
                .param("errorMessage", errorMessage)
                .param("responseJson", responseJson)
                .param("serverSeq", serverSeq)
                .param("createdAt", Timestamp.from(createdAt))
                .update();
    }

    /**
     * Purge les événements plus anciens que {@code cutoff} (35 jours par défaut)
     * et avance {@code mobile_sync_meta.oldest_available_seq} de façon atomique.
     */
    public int purgeEventsOlderThan(Instant cutoff, Instant now) {
        Long maxPurgedSeq = jdbc.sql("""
                SELECT MAX(seq)
                FROM public.mobile_sync_event
                WHERE occurred_at < :cutoff
                """)
                .param("cutoff", Timestamp.from(cutoff))
                .query(Long.class)
                .optional()
                .orElse(null);

        if (maxPurgedSeq == null) {
            return 0;
        }

        int deleted = jdbc.sql("""
                DELETE FROM public.mobile_sync_event
                WHERE seq <= :maxPurgedSeq
                """)
                .param("maxPurgedSeq", maxPurgedSeq)
                .update();

        jdbc.sql("""
                UPDATE public.mobile_sync_meta
                SET oldest_available_seq = GREATEST(oldest_available_seq, :maxPurgedSeq),
                    updated_at = :now
                WHERE id = 1
                """)
                .param("maxPurgedSeq", maxPurgedSeq)
                .param("now", Timestamp.from(now))
                .update();

        return deleted;
    }
}
