package com.optimize.elykia.mobilesync.application;

import com.optimize.elykia.mobilesync.domain.MobileSyncCursorExpiredException;
import com.optimize.elykia.mobilesync.domain.SyncEntityType;
import com.optimize.elykia.mobilesync.infrastructure.MobileSyncEventRepository;
import com.optimize.elykia.mobilesync.infrastructure.MobileSyncEventRepository.SyncEventRow;
import com.optimize.elykia.mobilesync.infrastructure.MobileSyncEventRepository.SyncMeta;
import com.optimize.elykia.mobilesync.web.dto.MobileSyncDtos.BootstrapResponse;
import com.optimize.elykia.mobilesync.web.dto.MobileSyncDtos.CapabilitiesResponse;
import com.optimize.elykia.mobilesync.web.dto.MobileSyncDtos.PullResponse;
import com.optimize.elykia.mobilesync.web.dto.MobileSyncDtos.SyncDelete;
import com.optimize.elykia.mobilesync.web.dto.MobileSyncDtos.SyncRecord;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.EnumMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.UUID;

/**
 * Orchestrateur des lectures synchronisées ({@code /capabilities}, {@code /bootstrap}, {@code /pull}).
 */
@Service
@RequiredArgsConstructor
public class MobileSyncPullService {

    public static final int PROTOCOL_VERSION = 2;
    public static final int MAX_BATCH_SIZE = 500;

    /** Ordre canonique du bootstrap respectant les clés étrangères SQLite (parents avant enfants). */
    public static final List<SyncEntityType> BOOTSTRAP_ORDER = List.of(
            SyncEntityType.PARAMETER,
            SyncEntityType.ARTICLE,
            SyncEntityType.LOCALITY,
            SyncEntityType.COMMERCIAL_STOCK,
            SyncEntityType.CLIENT,
            SyncEntityType.ACCOUNT,
            SyncEntityType.DISTRIBUTION,
            SyncEntityType.RECOVERY,
            SyncEntityType.ORDER,
            SyncEntityType.RELIQUAT,
            SyncEntityType.TONTINE_SESSION,
            SyncEntityType.TONTINE_PACK,
            SyncEntityType.TONTINE_MEMBER,
            SyncEntityType.TONTINE_AMOUNT_HISTORY,
            SyncEntityType.TONTINE_COLLECTION,
            SyncEntityType.TONTINE_DELIVERY
    );

    private final MobileSyncEventRepository eventRepository;
    private final MobileSyncHydratorService hydratorService;
    private final Clock clock;

    @Transactional(readOnly = true)
    public CapabilitiesResponse getCapabilities() {
        SyncMeta meta = eventRepository.loadMeta();
        long latestCursor = eventRepository.getSafeLatestCursor();
        return new CapabilitiesResponse(
                PROTOCOL_VERSION,
                meta.retentionDays(),
                MobileSyncHydratorService.HISTORY_WINDOW_DAYS,
                MAX_BATCH_SIZE,
                latestCursor,
                Instant.now(clock),
                BOOTSTRAP_ORDER.stream().map(Enum::name).toList()
        );
    }

    @Transactional(readOnly = true)
    public BootstrapResponse bootstrap(
            SyncEntityType entityType,
            String commercialUsername,
            Long agencyId,
            long afterId,
            int limit,
            Long existingSnapshotCursor
    ) {
        int clampedLimit = Math.max(1, Math.min(limit, MAX_BATCH_SIZE));
        long snapshotCursor = existingSnapshotCursor != null && existingSnapshotCursor > 0
                ? existingSnapshotCursor
                : eventRepository.getSafeLatestCursor();

        var page = hydratorService.hydrateBootstrapPage(
                entityType, commercialUsername, agencyId, afterId, clampedLimit, snapshotCursor
        );
        return new BootstrapResponse(
                entityType.name(),
                snapshotCursor,
                page.items(),
                page.nextAfterId(),
                page.hasMore(),
                Instant.now(clock)
        );
    }

    @Transactional(readOnly = true)
    public PullResponse pull(
            long cursor,
            String commercialUsername,
            Long agencyId,
            int limit
    ) {
        SyncMeta meta = eventRepository.loadMeta();
        if (cursor > 0 && meta.oldestAvailableSeq() > 0 && cursor < meta.oldestAvailableSeq()) {
            throw new MobileSyncCursorExpiredException(cursor, meta.oldestAvailableSeq());
        }

        int clampedLimit = Math.max(1, Math.min(limit, MAX_BATCH_SIZE));
        List<SyncEventRow> events = eventRepository.fetchVisibleEventsAfter(
                cursor, commercialUsername, agencyId, clampedLimit + 1
        );

        boolean hasMore = events.size() > clampedLimit;
        List<SyncEventRow> batch = hasMore ? events.subList(0, clampedLimit) : events;
        if (batch.isEmpty()) {
            return new PullResponse(cursor, false, List.of(), List.of(), Instant.now(clock));
        }

        long nextCursor = batch.get(batch.size() - 1).seq();

        // Déduplication par (entityType, entityUid) en conservant le dernier événement (seq max)
        Map<SyncEntityType, Map<UUID, SyncEventRow>> latestByType = new EnumMap<>(SyncEntityType.class);
        for (SyncEventRow event : batch) {
            SyncEntityType.fromCode(event.entityType()).ifPresent(type ->
                    latestByType.computeIfAbsent(type, k -> new LinkedHashMap<>())
                            .put(event.entityUid(), event)
            );
        }

        List<SyncRecord> upserts = new ArrayList<>();
        List<SyncDelete> deletes = new ArrayList<>();

        // Respecte l'ordre parent -> enfant (BOOTSTRAP_ORDER) pour permettre PRAGMA foreign_keys = ON côté SQLite
        for (SyncEntityType type : BOOTSTRAP_ORDER) {
            Map<UUID, SyncEventRow> byUid = latestByType.get(type);
            if (byUid == null || byUid.isEmpty()) {
                continue;
            }
            Map<UUID, Long> upsertSeqs = new LinkedHashMap<>();
            for (SyncEventRow row : byUid.values()) {
                if ("DELETE".equalsIgnoreCase(row.op())) {
                    deletes.add(new SyncDelete(type.name(), row.entityUid(), parseLongOrNull(row.entityId()), row.seq()));
                } else {
                    upsertSeqs.put(row.entityUid(), row.seq());
                }
            }
            if (!upsertSeqs.isEmpty()) {
                List<SyncRecord> hydrated = hydratorService.hydrateByUids(
                        type, upsertSeqs.keySet(), upsertSeqs, commercialUsername, agencyId
                );
                upserts.addAll(hydrated);
                // Un client archivé sort du périmètre mobile : l'événement UPDATE doit retirer la fiche locale.
                if (type == SyncEntityType.CLIENT) {
                    Set<UUID> hydratedUids = new HashSet<>();
                    for (SyncRecord record : hydrated) {
                        hydratedUids.add(record.uid());
                    }
                    for (Map.Entry<UUID, Long> entry : upsertSeqs.entrySet()) {
                        if (!hydratedUids.contains(entry.getKey())) {
                            deletes.add(new SyncDelete(type.name(), entry.getKey(), null, entry.getValue()));
                        }
                    }
                }
            }
        }

        return new PullResponse(nextCursor, hasMore, upserts, deletes, Instant.now(clock));
    }

    private static Long parseLongOrNull(String raw) {
        if (raw == null || raw.isBlank()) {
            return null;
        }
        try {
            return Long.parseLong(raw.trim());
        } catch (NumberFormatException ignored) {
            return null;
        }
    }
}
