package com.optimize.elykia.mobilesync.application;

import com.optimize.elykia.mobilesync.domain.SyncEntityType;
import com.optimize.elykia.mobilesync.web.dto.MobileSyncDtos.SyncRecord;
import lombok.RequiredArgsConstructor;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.stereotype.Service;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.UUID;

/**
 * Hydrate les entités canoniques du périmètre d'un commercial en format Sync v2
 * (chaque entité et chaque relation parent/enfant utilise exclusivement {@code sync_uid}).
 *
 * <p>Utilise {@link JdbcClient} avec pagination keyset ({@code id > :afterId}) pour le
 * bootstrap initial et hydratation batch ({@code sync_uid IN (...)}) pour le delta pull.</p>
 */
@Service
@RequiredArgsConstructor
public class MobileSyncHydratorService {

    public static final int HISTORY_WINDOW_DAYS = 30;

    private final JdbcClient jdbc;
    private final Clock clock;

    public record BootstrapPage(List<SyncRecord> items, Long nextAfterId, boolean hasMore) {
    }

    public BootstrapPage hydrateBootstrapPage(
            SyncEntityType entityType,
            String commercialUsername,
            Long agencyId,
            long afterId,
            int limit,
            long snapshotCursor
    ) {
        int fetchLimit = Math.max(1, Math.min(limit, 500)) + 1;
        List<SyncRecord> fetched = switch (entityType) {
            case PARAMETER -> loadParameters(null, afterId, fetchLimit, snapshotCursor);
            case ARTICLE -> loadArticles(null, agencyId, afterId, fetchLimit, snapshotCursor);
            case LOCALITY -> loadLocalities(null, afterId, fetchLimit, snapshotCursor);
            case COMMERCIAL_STOCK -> loadCommercialStock(null, commercialUsername, afterId, fetchLimit, snapshotCursor);
            case CLIENT -> loadClients(null, commercialUsername, afterId, fetchLimit, snapshotCursor);
            case ACCOUNT -> loadAccounts(null, commercialUsername, afterId, fetchLimit, snapshotCursor);
            case DISTRIBUTION -> loadDistributions(null, commercialUsername, afterId, fetchLimit, snapshotCursor);
            case RECOVERY -> loadRecoveries(null, commercialUsername, afterId, fetchLimit, snapshotCursor);
            case ORDER -> loadOrders(null, commercialUsername, afterId, fetchLimit, snapshotCursor);
            case RELIQUAT -> loadReliquats(null, commercialUsername, afterId, fetchLimit, snapshotCursor);
            case TONTINE_SESSION -> loadTontineSessions(null, agencyId, afterId, fetchLimit, snapshotCursor);
            case TONTINE_PACK -> loadTontinePacks(null, afterId, fetchLimit, snapshotCursor);
            case TONTINE_MEMBER -> loadTontineMembers(null, commercialUsername, afterId, fetchLimit, snapshotCursor);
            case TONTINE_COLLECTION -> loadTontineCollections(null, commercialUsername, afterId, fetchLimit, snapshotCursor);
            case TONTINE_DELIVERY -> loadTontineDeliveries(null, commercialUsername, afterId, fetchLimit, snapshotCursor);
            case TONTINE_AMOUNT_HISTORY -> loadTontineAmountHistory(null, commercialUsername, afterId, fetchLimit, snapshotCursor);
            case TONTINE_COLLECTION_CANCEL_REQUEST -> List.of();
        };

        boolean hasMore = fetched.size() > limit;
        List<SyncRecord> pageItems = hasMore ? fetched.subList(0, limit) : fetched;
        Long nextAfterId = pageItems.isEmpty() ? null : pageItems.get(pageItems.size() - 1).serverId();
        return new BootstrapPage(pageItems, nextAfterId, hasMore);
    }

    public List<SyncRecord> hydrateByUids(
            SyncEntityType entityType,
            Collection<UUID> uids,
            Map<UUID, Long> seqByUid,
            String commercialUsername,
            Long agencyId
    ) {
        if (uids == null || uids.isEmpty()) {
            return List.of();
        }
        List<SyncRecord> raw = switch (entityType) {
            case PARAMETER -> loadParameters(uids, 0L, uids.size(), 0L);
            case ARTICLE -> loadArticles(uids, agencyId, 0L, uids.size(), 0L);
            case LOCALITY -> loadLocalities(uids, 0L, uids.size(), 0L);
            case COMMERCIAL_STOCK -> loadCommercialStock(uids, commercialUsername, 0L, uids.size(), 0L);
            case CLIENT -> loadClients(uids, commercialUsername, 0L, uids.size(), 0L);
            case ACCOUNT -> loadAccounts(uids, commercialUsername, 0L, uids.size(), 0L);
            case DISTRIBUTION -> loadDistributions(uids, commercialUsername, 0L, uids.size(), 0L);
            case RECOVERY -> loadRecoveries(uids, commercialUsername, 0L, uids.size(), 0L);
            case ORDER -> loadOrders(uids, commercialUsername, 0L, uids.size(), 0L);
            case RELIQUAT -> loadReliquats(uids, commercialUsername, 0L, uids.size(), 0L);
            case TONTINE_SESSION -> loadTontineSessions(uids, agencyId, 0L, uids.size(), 0L);
            case TONTINE_PACK -> loadTontinePacks(uids, 0L, uids.size(), 0L);
            case TONTINE_MEMBER -> loadTontineMembers(uids, commercialUsername, 0L, uids.size(), 0L);
            case TONTINE_COLLECTION -> loadTontineCollections(uids, commercialUsername, 0L, uids.size(), 0L);
            case TONTINE_DELIVERY -> loadTontineDeliveries(uids, commercialUsername, 0L, uids.size(), 0L);
            case TONTINE_AMOUNT_HISTORY -> loadTontineAmountHistory(uids, commercialUsername, 0L, uids.size(), 0L);
            case TONTINE_COLLECTION_CANCEL_REQUEST -> List.of();
        };
        if (seqByUid == null || seqByUid.isEmpty()) {
            return raw;
        }
        List<SyncRecord> enriched = new ArrayList<>(raw.size());
        for (SyncRecord r : raw) {
            long seq = seqByUid.getOrDefault(r.uid(), r.serverSeq());
            enriched.add(new SyncRecord(r.entityType(), r.uid(), r.serverId(), seq, r.payload()));
        }
        return enriched;
    }

    public SyncRecord hydrateSingle(
            SyncEntityType entityType,
            UUID uid,
            long serverSeq,
            String commercialUsername,
            Long agencyId
    ) {
        if (uid == null) {
            return null;
        }
        List<SyncRecord> rows = hydrateByUids(entityType, List.of(uid), Map.of(uid, serverSeq), commercialUsername, agencyId);
        return rows.isEmpty() ? null : rows.get(0);
    }

    // ------------------------------------------------------------------------
    // Loaders par type d'entité (strictement cloisonnés commercial / agence)
    // ------------------------------------------------------------------------

    private List<SyncRecord> loadParameters(Collection<UUID> uids, long afterId, int limit, long seq) {
        String filter = uids != null ? " AND p.sync_uid = ANY(:uids)" : " AND p.parid > :afterId";
        var spec = jdbc.sql("""
                SELECT p.parid, p.sync_uid, p.parkey, p.parval, p.pardesc
                FROM public.parameters p
                WHERE upper(COALESCE(p.visibility, 'ENABLED')) <> 'DELETED'
                """ + filter + " ORDER BY p.parid ASC LIMIT :limit")
                .param("limit", limit);
        spec = uids != null ? spec.param("uids", uids.toArray(UUID[]::new)) : spec.param("afterId", afterId);
        return spec.query((rs, rowNum) -> {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("key", rs.getString("parkey"));
            payload.put("value", rs.getString("parval"));
            payload.put("description", rs.getString("pardesc"));
            return new SyncRecord(SyncEntityType.PARAMETER.name(), rs.getObject("sync_uid", UUID.class), rs.getLong("parid"), seq, payload);
        }).list();
    }

    private List<SyncRecord> loadArticles(Collection<UUID> uids, Long agencyId, long afterId, int limit, long seq) {
        String filter = uids != null ? " AND a.sync_uid = ANY(:uids)" : " AND a.id > :afterId";
        var spec = jdbc.sql("""
                SELECT a.id, a.sync_uid, a.name, a.marque, a.model, a.type,
                       a.credit_sale_price, a.selling_price, a.visibility,
                       COALESCE(w.on_hand_quantity, 0) AS warehouse_on_hand,
                       COALESCE(w.reserved_quantity, 0) AS warehouse_reserved,
                       GREATEST(0, COALESCE(w.on_hand_quantity, 0) - COALESCE(w.reserved_quantity, 0)) AS warehouse_available
                FROM public.articles a
                LEFT JOIN public.warehouse_stock_position w
                       ON w.article_id = a.id AND w.agency_id = :agencyId
                WHERE upper(COALESCE(a.visibility, 'ENABLED')) <> 'DELETED'
                """ + filter + " ORDER BY a.id ASC LIMIT :limit")
                .param("agencyId", agencyId != null ? agencyId : -1L)
                .param("limit", limit);
        spec = uids != null ? spec.param("uids", uids.toArray(UUID[]::new)) : spec.param("afterId", afterId);
        List<SyncRecord> articles = spec.query((rs, rowNum) -> {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("name", rs.getString("name"));
            payload.put("commercialName", rs.getString("name"));
            payload.put("marque", rs.getString("marque"));
            payload.put("model", rs.getString("model"));
            payload.put("type", rs.getString("type"));
            payload.put("creditSalePrice", rs.getObject("credit_sale_price"));
            payload.put("sellingPrice", rs.getObject("selling_price"));
            payload.put("warehouseOnHandQuantity", rs.getInt("warehouse_on_hand"));
            payload.put("warehouseReservedQuantity", rs.getInt("warehouse_reserved"));
            payload.put("warehouseAvailableQuantity", rs.getInt("warehouse_available"));
            payload.put("state", rs.getString("visibility"));
            return new SyncRecord(SyncEntityType.ARTICLE.name(), rs.getObject("sync_uid", UUID.class), rs.getLong("id"), seq, payload);
        }).list();
        attachSubstitutes(articles);
        return articles;
    }

    /**
     * Ajoute à chaque article la liste complète de ses substituts, dans l'ordre configuré.
     * Une liste vide est envoyée telle quelle : le téléphone retire alors les anciens liens.
     */
    private void attachSubstitutes(List<SyncRecord> articles) {
        if (articles.isEmpty()) {
            return;
        }
        Map<Long, List<Map<String, Object>>> byArticle = new LinkedHashMap<>();
        jdbc.sql("""
                SELECT s.article_id, s.substitute_article_id, s.sort_order, sub.sync_uid AS substitute_uid
                FROM public.article_substitute s
                JOIN public.articles sub ON sub.id = s.substitute_article_id
                WHERE s.article_id = ANY(:articleIds)
                  AND upper(COALESCE(sub.visibility, 'ENABLED')) <> 'DELETED'
                ORDER BY s.article_id ASC, s.sort_order ASC, s.id ASC
                """)
                .param("articleIds", articles.stream().map(SyncRecord::serverId).toArray(Long[]::new))
                .query((org.springframework.jdbc.core.RowCallbackHandler) rs -> {
                    Map<String, Object> link = new LinkedHashMap<>();
                    link.put("articleUid", rs.getObject("substitute_uid", UUID.class).toString());
                    link.put("articleServerId", rs.getLong("substitute_article_id"));
                    link.put("sortOrder", rs.getInt("sort_order"));
                    byArticle.computeIfAbsent(rs.getLong("article_id"), k -> new ArrayList<>()).add(link);
                });
        for (SyncRecord article : articles) {
            article.payload().put("substitutes", byArticle.getOrDefault(article.serverId(), List.of()));
        }
    }

    private List<SyncRecord> loadLocalities(Collection<UUID> uids, long afterId, int limit, long seq) {
        String filter = uids != null ? " AND l.sync_uid = ANY(:uids)" : " AND l.id > :afterId";
        var spec = jdbc.sql("""
                SELECT l.id, l.sync_uid, l.name, l.date_reg
                FROM public.locality l
                WHERE upper(COALESCE(l.visibility, 'ENABLED')) <> 'DELETED'
                """ + filter + " ORDER BY l.id ASC LIMIT :limit")
                .param("limit", limit);
        spec = uids != null ? spec.param("uids", uids.toArray(UUID[]::new)) : spec.param("afterId", afterId);
        return spec.query((rs, rowNum) -> {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("name", rs.getString("name"));
            payload.put("isActive", true);
            payload.put("createdAt", toIso(rs.getTimestamp("date_reg")));
            return new SyncRecord(SyncEntityType.LOCALITY.name(), rs.getObject("sync_uid", UUID.class), rs.getLong("id"), seq, payload);
        }).list();
    }

    private List<SyncRecord> loadCommercialStock(Collection<UUID> uids, String commercialUsername, long afterId, int limit, long seq) {
        String filter = uids != null ? " AND csp.sync_uid = ANY(:uids)" : " AND csp.id > :afterId";
        var spec = jdbc.sql("""
                SELECT csp.id, csp.sync_uid, csp.article_id, a.sync_uid AS article_uid,
                       csp.activity_type, csp.quantity_on_hand, csp.current_sale_unit_price,
                       COALESCE(csp.commercial_username, csp.collector) AS commercial_username,
                       csp.updated_at
                FROM public.commercial_stock_position csp
                JOIN public.articles a ON a.id = csp.article_id
                WHERE COALESCE(csp.commercial_username, csp.collector) = :commercialUsername
                """ + filter + " ORDER BY csp.id ASC LIMIT :limit")
                .param("commercialUsername", commercialUsername)
                .param("limit", limit);
        spec = uids != null ? spec.param("uids", uids.toArray(UUID[]::new)) : spec.param("afterId", afterId);
        return spec.query((rs, rowNum) -> {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("articleUid", rs.getObject("article_uid", UUID.class).toString());
            payload.put("articleServerId", rs.getLong("article_id"));
            payload.put("activityType", rs.getString("activity_type"));
            payload.put("quantityRemaining", rs.getInt("quantity_on_hand"));
            payload.put("unitPrice", rs.getObject("current_sale_unit_price"));
            payload.put("commercialUsername", rs.getString("commercial_username"));
            payload.put("updatedAt", toIso(rs.getTimestamp("updated_at")));
            return new SyncRecord(SyncEntityType.COMMERCIAL_STOCK.name(), rs.getObject("sync_uid", UUID.class), rs.getLong("id"), seq, payload);
        }).list();
    }

    private List<SyncRecord> loadClients(Collection<UUID> uids, String commercialUsername, long afterId, int limit, long seq) {
        String filter = uids != null ? " AND c.sync_uid = ANY(:uids)" : " AND c.id > :afterId";
        var spec = jdbc.sql("""
                SELECT c.id, c.sync_uid, c.firstname, c.lastname, c.phone, c.address, c.date_of_birth,
                       c.occupation, c.client_type, c.card_type, c.cardid, c.quarter,
                       COALESCE(c.commercial_username, c.collector) AS commercial,
                       COALESCE(c.tontine_commercial_username, c.tontine_collector) AS tontine_collector,
                       c.latitude, c.longitude, c.mll,
                       c.contact_person_name, c.contact_person_phone, c.contact_person_address,
                       c.code, c.credit_in_progress, c.business_credit_in_progress,
                       c.business_credit_authorized, c.business_credit_authorized_by, c.business_credit_authorized_at,
                       c.profil_photo_url, c.card_photo_url, c.profil_photo_thumb_url, c.card_photo_thumb_url,
                       c.activation_status, c.captured_at, c.last_renewed_at,
                       c.phone_verified_with_client, c.active_cycle_year,
                       c.secretary_verification_status, c.date_reg,
                       (SELECT cca.status FROM public.client_commercial_assignment cca
                         WHERE cca.client_id = c.id
                           AND lower(cca.commercial_username) = lower(:commercialUsername)
                           AND cca.activity_type = 'CREDIT'
                         LIMIT 1) AS credit_assignment_status,
                       (SELECT cca.status FROM public.client_commercial_assignment cca
                         WHERE cca.client_id = c.id
                           AND lower(cca.commercial_username) = lower(:commercialUsername)
                           AND cca.activity_type = 'TONTINE'
                         LIMIT 1) AS tontine_assignment_status
                FROM public.client c
                WHERE upper(COALESCE(c.visibility, 'ENABLED')) <> 'DELETED'
                  AND upper(COALESCE(c.activation_status, 'ACTIVE')) <> 'ARCHIVED'
                  AND (
                      COALESCE(c.commercial_username, c.collector) = :commercialUsername
                      OR COALESCE(c.tontine_commercial_username, c.tontine_collector) = :commercialUsername
                      OR EXISTS (
                          SELECT 1 FROM public.client_commercial_assignment cca
                          WHERE cca.client_id = c.id
                            AND lower(cca.commercial_username) = lower(:commercialUsername)
                            AND cca.status IN ('ACTIVE', 'INACTIVE')
                      )
                  )
                """ + filter + " ORDER BY c.id ASC LIMIT :limit")
                .param("commercialUsername", commercialUsername)
                .param("limit", limit);
        spec = uids != null ? spec.param("uids", uids.toArray(UUID[]::new)) : spec.param("afterId", afterId);
        return spec.query((rs, rowNum) -> {
            Map<String, Object> payload = new LinkedHashMap<>();
            String fn = rs.getString("firstname");
            String ln = rs.getString("lastname");
            payload.put("firstname", fn);
            payload.put("lastname", ln);
            payload.put("fullName", ((fn != null ? fn : "") + " " + (ln != null ? ln : "")).trim());
            payload.put("phone", rs.getString("phone"));
            payload.put("address", rs.getString("address"));
            payload.put("dateOfBirth", rs.getObject("date_of_birth") != null ? rs.getObject("date_of_birth").toString() : null);
            payload.put("occupation", rs.getString("occupation"));
            payload.put("clientType", rs.getString("client_type"));
            payload.put("cardType", rs.getString("card_type"));
            payload.put("cardID", rs.getString("cardid"));
            payload.put("quarter", rs.getString("quarter"));
            payload.put("commercial", rs.getString("commercial"));
            payload.put("tontineCollector", rs.getString("tontine_collector"));
            payload.put("latitude", rs.getObject("latitude"));
            payload.put("longitude", rs.getObject("longitude"));
            payload.put("mll", rs.getString("mll"));
            payload.put("contactPersonName", rs.getString("contact_person_name"));
            payload.put("contactPersonPhone", rs.getString("contact_person_phone"));
            payload.put("contactPersonAddress", rs.getString("contact_person_address"));
            payload.put("code", rs.getString("code"));
            payload.put("creditInProgress", rs.getBoolean("credit_in_progress"));
            payload.put("businessCreditInProgress", rs.getBoolean("business_credit_in_progress"));
            payload.put("businessCreditAuthorized", rs.getBoolean("business_credit_authorized"));
            payload.put("businessCreditAuthorizedBy", rs.getString("business_credit_authorized_by"));
            payload.put("businessCreditAuthorizedAt", toIso(rs.getTimestamp("business_credit_authorized_at")));
            payload.put("profilPhotoUrl", rs.getString("profil_photo_url"));
            payload.put("cardPhotoUrl", rs.getString("card_photo_url"));
            payload.put("profilPhotoThumbUrl", rs.getString("profil_photo_thumb_url"));
            payload.put("cardPhotoThumbUrl", rs.getString("card_photo_thumb_url"));
            payload.put("activationStatus", rs.getString("activation_status"));
            payload.put("capturedAt", toIso(rs.getTimestamp("captured_at")));
            payload.put("lastRenewedAt", toIso(rs.getTimestamp("last_renewed_at")));
            payload.put("phoneVerifiedWithClient", rs.getBoolean("phone_verified_with_client"));
            payload.put("activeCycleYear", rs.getObject("active_cycle_year"));
            payload.put("secretaryVerificationStatus", rs.getString("secretary_verification_status"));
            payload.put("createdAt", toIso(rs.getTimestamp("date_reg")));
            payload.put("creditAssignmentStatus", rs.getString("credit_assignment_status"));
            payload.put("tontineAssignmentStatus", rs.getString("tontine_assignment_status"));
            return new SyncRecord(SyncEntityType.CLIENT.name(), rs.getObject("sync_uid", UUID.class), rs.getLong("id"), seq, payload);
        }).list();
    }

    private List<SyncRecord> loadAccounts(Collection<UUID> uids, String commercialUsername, long afterId, int limit, long seq) {
        String filter = uids != null ? " AND a.sync_uid = ANY(:uids)" : " AND a.id > :afterId";
        var spec = jdbc.sql("""
                SELECT a.id, a.sync_uid, a.account_number, a.account_balance, a.status,
                       a.client_id, c.sync_uid AS client_uid,
                       COALESCE(c.commercial_username, c.collector) AS commercial_username,
                       a.date_reg
                FROM public.account a
                JOIN public.client c ON c.id = a.client_id
                WHERE upper(COALESCE(a.visibility, 'ENABLED')) <> 'DELETED'
                  AND upper(COALESCE(c.visibility, 'ENABLED')) <> 'DELETED'
                  AND upper(COALESCE(c.activation_status, 'ACTIVE')) <> 'ARCHIVED'
                  AND (
                      COALESCE(c.commercial_username, c.collector) = :commercialUsername
                      OR COALESCE(c.tontine_commercial_username, c.tontine_collector) = :commercialUsername
                  )
                """ + filter + " ORDER BY a.id ASC LIMIT :limit")
                .param("commercialUsername", commercialUsername)
                .param("limit", limit);
        spec = uids != null ? spec.param("uids", uids.toArray(UUID[]::new)) : spec.param("afterId", afterId);
        return spec.query((rs, rowNum) -> {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("accountNumber", rs.getString("account_number"));
            payload.put("accountBalance", rs.getDouble("account_balance"));
            payload.put("status", rs.getString("status"));
            payload.put("clientUid", rs.getObject("client_uid", UUID.class).toString());
            payload.put("clientServerId", rs.getLong("client_id"));
            payload.put("commercialUsername", rs.getString("commercial_username"));
            payload.put("createdAt", toIso(rs.getTimestamp("date_reg")));
            return new SyncRecord(SyncEntityType.ACCOUNT.name(), rs.getObject("sync_uid", UUID.class), rs.getLong("id"), seq, payload);
        }).list();
    }

    private List<SyncRecord> loadDistributions(Collection<UUID> uids, String commercialUsername, long afterId, int limit, long seq) {
        String filter = uids != null ? " AND cr.sync_uid = ANY(:uids)" : " AND cr.id > :afterId";
        var spec = jdbc.sql("""
                SELECT cr.id, cr.sync_uid, cr.reference, cr.total_amount, cr.total_amount_paid,
                       cr.total_amount_remaining, cr.advance, cr.daily_stake,
                       cr.begin_date, cr.expected_end_date, cr.status,
                       cr.client_id, c.sync_uid AS client_uid,
                       COALESCE(cr.commercial_username, cr.collector) AS commercial_username,
                       cr.credit_purpose, cr.carnet_verified, cr.carnet_verified_at, cr.carnet_verified_by,
                       cr.date_reg
                FROM public.credit cr
                JOIN public.client c ON c.id = cr.client_id
                WHERE upper(COALESCE(cr.visibility, 'ENABLED')) <> 'DELETED'
                  AND COALESCE(cr.commercial_username, cr.collector) = :commercialUsername
                """ + filter + " ORDER BY cr.id ASC LIMIT :limit")
                .param("commercialUsername", commercialUsername)
                .param("limit", limit);
        spec = uids != null ? spec.param("uids", uids.toArray(UUID[]::new)) : spec.param("afterId", afterId);
        List<SyncRecord> credits = spec.query((rs, rowNum) -> {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("reference", rs.getString("reference"));
            payload.put("totalAmount", rs.getDouble("total_amount"));
            payload.put("paidAmount", rs.getDouble("total_amount_paid"));
            payload.put("remainingAmount", rs.getDouble("total_amount_remaining"));
            payload.put("advance", rs.getDouble("advance"));
            payload.put("dailyPayment", rs.getDouble("daily_stake"));
            payload.put("startDate", rs.getObject("begin_date") != null ? rs.getObject("begin_date").toString() : null);
            payload.put("endDate", rs.getObject("expected_end_date") != null ? rs.getObject("expected_end_date").toString() : null);
            payload.put("status", rs.getString("status"));
            payload.put("clientUid", rs.getObject("client_uid", UUID.class).toString());
            payload.put("clientServerId", rs.getLong("client_id"));
            payload.put("commercialUsername", rs.getString("commercial_username"));
            payload.put("creditPurpose", rs.getString("credit_purpose"));
            payload.put("carnetVerified", rs.getBoolean("carnet_verified"));
            payload.put("carnetVerifiedAt", toIso(rs.getTimestamp("carnet_verified_at")));
            payload.put("carnetVerifiedBy", rs.getString("carnet_verified_by"));
            payload.put("createdAt", toIso(rs.getTimestamp("date_reg")));
            return new SyncRecord(SyncEntityType.DISTRIBUTION.name(), rs.getObject("sync_uid", UUID.class), rs.getLong("id"), seq, payload);
        }).list();

        if (!credits.isEmpty()) {
            Long[] creditIds = credits.stream().map(SyncRecord::serverId).toArray(Long[]::new);
            Map<Long, List<Map<String, Object>>> itemsByCredit = new LinkedHashMap<>();
            jdbc.sql("""
                    SELECT ca.id, ca.sync_uid, ca.credit_id, ca.articles_id, a.sync_uid AS article_uid,
                           ca.quantity, ca.unit_price, ca.substituted_from_article_id,
                           sub.sync_uid AS substituted_from_article_uid
                    FROM public.credit_articles ca
                    JOIN public.articles a ON a.id = ca.articles_id
                    LEFT JOIN public.articles sub ON sub.id = ca.substituted_from_article_id
                    WHERE ca.credit_id = ANY(:creditIds)
                      AND upper(COALESCE(ca.visibility, 'ENABLED')) <> 'DELETED'
                    ORDER BY ca.id ASC
                    """)
                    .param("creditIds", creditIds)
                    .query((rs, rowNum) -> {
                        Map<String, Object> item = new LinkedHashMap<>();
                        item.put("uid", rs.getObject("sync_uid", UUID.class).toString());
                        item.put("articleUid", rs.getObject("article_uid", UUID.class).toString());
                        item.put("articleServerId", rs.getLong("articles_id"));
                        int qty = rs.getInt("quantity");
                        double unitPrice = rs.getDouble("unit_price");
                        item.put("quantity", qty);
                        item.put("unitPrice", unitPrice);
                        item.put("totalPrice", qty * unitPrice);
                        item.put("substitutedFromArticleId", rs.getObject("substituted_from_article_id"));
                        UUID subUid = rs.getObject("substituted_from_article_uid", UUID.class);
                        item.put("substitutedFromArticleUid", subUid != null ? subUid.toString() : null);
                        itemsByCredit.computeIfAbsent(rs.getLong("credit_id"), k -> new ArrayList<>()).add(item);
                        return item;
                    }).list();

            for (SyncRecord rec : credits) {
                List<Map<String, Object>> items = itemsByCredit.getOrDefault(rec.serverId(), List.of());
                rec.payload().put("items", items);
                rec.payload().put("articleCount", items.size());
            }
        }
        return credits;
    }

    private List<SyncRecord> loadRecoveries(Collection<UUID> uids, String commercialUsername, long afterId, int limit, long seq) {
        LocalDateTime cutoff = LocalDateTime.now(clock).minusDays(HISTORY_WINDOW_DAYS);
        String filter = uids != null
                ? " AND ct.sync_uid = ANY(:uids)"
                : " AND ct.id > :afterId AND ct.date_reg >= :cutoff";
        var spec = jdbc.sql("""
                SELECT ct.id, ct.sync_uid, ct.amount, ct.date_reg, ct.reference,
                       ct.credit_id, cr.sync_uid AS distribution_uid,
                       cr.client_id, c.sync_uid AS client_uid,
                       COALESCE(ct.commercial_username, ct.collector) AS commercial_username,
                       ct.normal_stake, ct.reliquat_generated_amount, ct.reliquat_used_amount,
                       ct.operation_consent_code, ct.confirmed_amount
                FROM public.credit_timeline ct
                JOIN public.credit cr ON cr.id = ct.credit_id
                JOIN public.client c ON c.id = cr.client_id
                WHERE upper(COALESCE(ct.visibility, 'ENABLED')) <> 'DELETED'
                  AND COALESCE(ct.commercial_username, ct.collector) = :commercialUsername
                """ + filter + " ORDER BY ct.id ASC LIMIT :limit")
                .param("commercialUsername", commercialUsername)
                .param("limit", limit);
        if (uids != null) {
            spec = spec.param("uids", uids.toArray(UUID[]::new));
        } else {
            spec = spec.param("afterId", afterId).param("cutoff", Timestamp.valueOf(cutoff));
        }
        return spec.query((rs, rowNum) -> {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("amount", rs.getDouble("amount"));
            payload.put("paymentDate", toIso(rs.getTimestamp("date_reg")));
            payload.put("reference", rs.getString("reference"));
            payload.put("distributionUid", rs.getObject("distribution_uid", UUID.class).toString());
            payload.put("distributionServerId", rs.getLong("credit_id"));
            payload.put("clientUid", rs.getObject("client_uid", UUID.class).toString());
            payload.put("clientServerId", rs.getLong("client_id"));
            payload.put("commercialUsername", rs.getString("commercial_username"));
            payload.put("isDefaultStake", rs.getBoolean("normal_stake"));
            payload.put("reliquatGeneratedAmount", rs.getDouble("reliquat_generated_amount"));
            payload.put("reliquatUsedAmount", rs.getDouble("reliquat_used_amount"));
            payload.put("operationConsentCode", rs.getString("operation_consent_code"));
            payload.put("confirmedAmount", rs.getObject("confirmed_amount"));
            payload.put("createdAt", toIso(rs.getTimestamp("date_reg")));
            return new SyncRecord(SyncEntityType.RECOVERY.name(), rs.getObject("sync_uid", UUID.class), rs.getLong("id"), seq, payload);
        }).list();
    }

    private List<SyncRecord> loadOrders(Collection<UUID> uids, String commercialUsername, long afterId, int limit, long seq) {
        String filter = uids != null ? " AND o.sync_uid = ANY(:uids)" : " AND o.id > :afterId";
        var spec = jdbc.sql("""
                SELECT o.id, o.sync_uid, o.order_date, o.status, o.total_amount,
                       o.client_id, c.sync_uid AS client_uid,
                       COALESCE(c.commercial_username, c.collector) AS commercial_username,
                       o.operation_consent_code, o.confirmed_amount, o.date_reg
                FROM public.orders o
                JOIN public.client c ON c.id = o.client_id
                WHERE upper(COALESCE(o.visibility, 'ENABLED')) <> 'DELETED'
                  AND COALESCE(c.commercial_username, c.collector) = :commercialUsername
                """ + filter + " ORDER BY o.id ASC LIMIT :limit")
                .param("commercialUsername", commercialUsername)
                .param("limit", limit);
        spec = uids != null ? spec.param("uids", uids.toArray(UUID[]::new)) : spec.param("afterId", afterId);
        List<SyncRecord> orders = spec.query((rs, rowNum) -> {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("reference", "ORD-" + rs.getLong("id"));
            payload.put("totalAmount", rs.getDouble("total_amount"));
            payload.put("startDate", toIso(rs.getTimestamp("order_date")));
            payload.put("status", rs.getString("status"));
            payload.put("clientUid", rs.getObject("client_uid", UUID.class).toString());
            payload.put("clientServerId", rs.getLong("client_id"));
            payload.put("commercialUsername", rs.getString("commercial_username"));
            payload.put("operationConsentCode", rs.getString("operation_consent_code"));
            payload.put("confirmedAmount", rs.getObject("confirmed_amount"));
            payload.put("createdAt", toIso(rs.getTimestamp("date_reg")));
            return new SyncRecord(SyncEntityType.ORDER.name(), rs.getObject("sync_uid", UUID.class), rs.getLong("id"), seq, payload);
        }).list();

        if (!orders.isEmpty()) {
            Long[] orderIds = orders.stream().map(SyncRecord::serverId).toArray(Long[]::new);
            Map<Long, List<Map<String, Object>>> itemsByOrder = new LinkedHashMap<>();
            jdbc.sql("""
                    SELECT oi.id, oi.sync_uid, oi.order_id, oi.article_id, a.sync_uid AS article_uid,
                           a.name AS article_name, oi.quantity, oi.unit_price, oi.substituted_from_article_id
                    FROM public.order_items oi
                    JOIN public.articles a ON a.id = oi.article_id
                    WHERE oi.order_id = ANY(:orderIds)
                      AND upper(COALESCE(oi.visibility, 'ENABLED')) <> 'DELETED'
                    ORDER BY oi.id ASC
                    """)
                    .param("orderIds", orderIds)
                    .query((rs, rowNum) -> {
                        Map<String, Object> item = new LinkedHashMap<>();
                        item.put("uid", rs.getObject("sync_uid", UUID.class).toString());
                        item.put("articleUid", rs.getObject("article_uid", UUID.class).toString());
                        item.put("articleServerId", rs.getLong("article_id"));
                        item.put("articleName", rs.getString("article_name"));
                        int qty = rs.getInt("quantity");
                        double unitPrice = rs.getDouble("unit_price");
                        item.put("quantity", qty);
                        item.put("unitPrice", unitPrice);
                        item.put("totalPrice", qty * unitPrice);
                        item.put("substitutedFromArticleId", rs.getObject("substituted_from_article_id"));
                        itemsByOrder.computeIfAbsent(rs.getLong("order_id"), k -> new ArrayList<>()).add(item);
                        return item;
                    }).list();
            for (SyncRecord rec : orders) {
                List<Map<String, Object>> items = itemsByOrder.getOrDefault(rec.serverId(), List.of());
                rec.payload().put("items", items);
                rec.payload().put("articleCount", items.size());
            }
        }
        return orders;
    }

    private List<SyncRecord> loadReliquats(Collection<UUID> uids, String commercialUsername, long afterId, int limit, long seq) {
        String filter = uids != null ? " AND r.sync_uid = ANY(:uids)" : " AND r.id > :afterId";
        var spec = jdbc.sql("""
                SELECT r.id, r.sync_uid, r.client_id, c.sync_uid AS client_uid,
                       r.total_amount, r.last_recovery_id, r.last_accounted_date,
                       COALESCE(c.commercial_username, c.collector) AS commercial_username
                FROM public.client_reliquats r
                JOIN public.client c ON c.id = r.client_id
                WHERE upper(COALESCE(r.visibility, 'ENABLED')) <> 'DELETED'
                  AND COALESCE(c.commercial_username, c.collector) = :commercialUsername
                """ + filter + " ORDER BY r.id ASC LIMIT :limit")
                .param("commercialUsername", commercialUsername)
                .param("limit", limit);
        spec = uids != null ? spec.param("uids", uids.toArray(UUID[]::new)) : spec.param("afterId", afterId);
        return spec.query((rs, rowNum) -> {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("clientUid", rs.getObject("client_uid", UUID.class).toString());
            payload.put("clientServerId", rs.getLong("client_id"));
            payload.put("totalAmount", rs.getDouble("total_amount"));
            payload.put("lastRecoveryId", rs.getString("last_recovery_id"));
            payload.put("lastAccountedDate", rs.getObject("last_accounted_date") != null ? rs.getObject("last_accounted_date").toString() : null);
            payload.put("commercialUsername", rs.getString("commercial_username"));
            return new SyncRecord(SyncEntityType.RELIQUAT.name(), rs.getObject("sync_uid", UUID.class), rs.getLong("id"), seq, payload);
        }).list();
    }

    /** Le téléphone ne reçoit que l'édition de l'année en cours ; les précédentes relèveront d'un historique. */
    private int currentTontineYear() {
        return LocalDate.now(clock).getYear();
    }

    private List<SyncRecord> loadTontineSessions(Collection<UUID> uids, Long agencyId, long afterId, int limit, long seq) {
        String filter = uids != null ? " AND s.sync_uid = ANY(:uids)" : " AND s.id > :afterId";
        var spec = jdbc.sql("""
                SELECT s.id, s.sync_uid, s.year, s.name, s.code, s.kind,
                       s.start_date, s.end_date, s.status, s.total_revenue,
                       s.society_share_adjustment_mode,
                       s.membership_fee_staff, s.membership_fee_customer_space
                FROM public.tontine_session s
                WHERE upper(COALESCE(s.visibility, 'ENABLED')) <> 'DELETED'
                  AND (s.agency_id IS NULL OR s.agency_id = :agencyId)
                  AND s.year = :year
                """ + filter + " ORDER BY s.id ASC LIMIT :limit")
                .param("agencyId", agencyId != null ? agencyId : -1L)
                .param("year", currentTontineYear())
                .param("limit", limit);
        spec = uids != null ? spec.param("uids", uids.toArray(UUID[]::new)) : spec.param("afterId", afterId);
        return spec.query((rs, rowNum) -> {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("year", rs.getInt("year"));
            payload.put("name", rs.getString("name"));
            payload.put("code", rs.getString("code"));
            payload.put("kind", rs.getString("kind"));
            payload.put("startDate", rs.getObject("start_date") != null ? rs.getObject("start_date").toString() : null);
            payload.put("endDate", rs.getObject("end_date") != null ? rs.getObject("end_date").toString() : null);
            payload.put("status", rs.getString("status"));
            payload.put("totalCollected", rs.getObject("total_revenue"));
            payload.put("societyShareAdjustmentMode", rs.getString("society_share_adjustment_mode"));
            payload.put("membershipFeeStaff", rs.getObject("membership_fee_staff"));
            payload.put("membershipFeeCustomerSpace", rs.getObject("membership_fee_customer_space"));
            return new SyncRecord(SyncEntityType.TONTINE_SESSION.name(), rs.getObject("sync_uid", UUID.class), rs.getLong("id"), seq, payload);
        }).list();
    }

    private List<SyncRecord> loadTontinePacks(Collection<UUID> uids, long afterId, int limit, long seq) {
        String filter = uids != null ? " AND tp.sync_uid = ANY(:uids)" : " AND tp.id > :afterId";
        var spec = jdbc.sql("""
                SELECT tp.id, tp.sync_uid, tp.tontine_session_id, ts.sync_uid AS session_uid,
                       tp.code, tp.name, tp.retail_value, tp.pack_price, tp.discount_amount,
                       tp.associated_daily_stake, tp.quota, tp.enrolled_count, tp.status,
                       tp.enrollment_start_date, tp.enrollment_end_date
                FROM public.tontine_pack tp
                JOIN public.tontine_session ts ON ts.id = tp.tontine_session_id
                WHERE upper(COALESCE(tp.status, 'PUBLISHED')) <> 'ARCHIVED'
                  AND ts.year = :year
                """ + filter + " ORDER BY tp.id ASC LIMIT :limit")
                .param("year", currentTontineYear())
                .param("limit", limit);
        spec = uids != null ? spec.param("uids", uids.toArray(UUID[]::new)) : spec.param("afterId", afterId);
        List<SyncRecord> packs = spec.query((rs, rowNum) -> {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("tontineSessionUid", rs.getObject("session_uid", UUID.class).toString());
            payload.put("tontineSessionServerId", rs.getLong("tontine_session_id"));
            payload.put("code", rs.getString("code"));
            payload.put("name", rs.getString("name"));
            payload.put("retailValue", rs.getObject("retail_value"));
            payload.put("packPrice", rs.getObject("pack_price"));
            payload.put("discountAmount", rs.getObject("discount_amount"));
            payload.put("associatedDailyStake", rs.getObject("associated_daily_stake"));
            payload.put("quota", rs.getObject("quota"));
            payload.put("enrolledCount", rs.getInt("enrolled_count"));
            payload.put("status", rs.getString("status"));
            payload.put("enrollmentStartDate", rs.getString("enrollment_start_date"));
            payload.put("enrollmentEndDate", rs.getString("enrollment_end_date"));
            return new SyncRecord(SyncEntityType.TONTINE_PACK.name(), rs.getObject("sync_uid", UUID.class), rs.getLong("id"), seq, payload);
        }).list();

        if (!packs.isEmpty()) {
            Long[] packIds = packs.stream().map(SyncRecord::serverId).toArray(Long[]::new);
            Map<Long, List<Map<String, Object>>> itemsByPack = new LinkedHashMap<>();
            jdbc.sql("""
                    SELECT pi.id, pi.sync_uid, pi.pack_id, pi.article_id, a.sync_uid AS article_uid,
                           a.name AS article_name, pi.quantity, pi.tontine_unit_price,
                           pi.retail_line_amount, pi.allocated_line_amount, pi.slot_label,
                           d.id AS default_id, d.sync_uid AS default_uid
                    FROM public.tontine_pack_item pi
                    JOIN public.articles a ON a.id = pi.article_id
                    JOIN public.articles d ON d.id = COALESCE(pi.default_article_id, pi.article_id)
                    WHERE pi.pack_id = ANY(:packIds)
                    ORDER BY pi.id ASC
                    """)
                    .param("packIds", packIds)
                    .query((rs, rowNum) -> {
                        Map<String, Object> item = new LinkedHashMap<>();
                        item.put("uid", rs.getObject("sync_uid", UUID.class).toString());
                        item.put("serverId", rs.getLong("id"));
                        item.put("slotLabel", rs.getString("slot_label") != null
                                ? rs.getString("slot_label") : rs.getString("article_name"));
                        item.put("defaultArticleUid", rs.getObject("default_uid", UUID.class).toString());
                        item.put("defaultArticleServerId", rs.getLong("default_id"));
                        item.put("articleUid", rs.getObject("article_uid", UUID.class).toString());
                        item.put("articleServerId", rs.getLong("article_id"));
                        item.put("articleName", rs.getString("article_name"));
                        item.put("quantity", rs.getInt("quantity"));
                        item.put("tontineUnitPrice", rs.getObject("tontine_unit_price"));
                        item.put("retailLineAmount", rs.getObject("retail_line_amount"));
                        item.put("allocatedLineAmount", rs.getObject("allocated_line_amount"));
                        itemsByPack.computeIfAbsent(rs.getLong("pack_id"), k -> new ArrayList<>()).add(item);
                        return item;
                    }).list();
            addPackVariants(itemsByPack.values().stream().flatMap(List::stream).toList(), packIds);
            for (SyncRecord rec : packs) {
                rec.payload().put("items", itemsByPack.getOrDefault(rec.serverId(), List.of()));
            }
        }
        return packs;
    }

    /** Articles au choix de chaque poste, au même prix tontine : aucun coût ni marge. */
    private void addPackVariants(List<Map<String, Object>> items, Long[] packIds) {
        Map<Long, List<Map<String, Object>>> byItem = new LinkedHashMap<>();
        jdbc.sql("""
                SELECT v.tontine_pack_item_id, v.article_id, a.sync_uid AS article_uid, v.article_name,
                       v.sort_order, v.tontine_unit_price
                FROM public.tontine_pack_item_variant v
                JOIN public.tontine_pack_item pi ON pi.id = v.tontine_pack_item_id
                JOIN public.articles a ON a.id = v.article_id
                WHERE pi.pack_id = ANY(:packIds)
                ORDER BY v.sort_order, v.id
                """)
                .param("packIds", packIds)
                .query(rs -> {
                    Map<String, Object> variant = new LinkedHashMap<>();
                    variant.put("articleUid", rs.getObject("article_uid", UUID.class).toString());
                    variant.put("articleServerId", rs.getLong("article_id"));
                    variant.put("articleName", rs.getString("article_name"));
                    variant.put("sortOrder", rs.getInt("sort_order"));
                    variant.put("tontineUnitPrice", rs.getBigDecimal("tontine_unit_price"));
                    byItem.computeIfAbsent(rs.getLong("tontine_pack_item_id"), id -> new ArrayList<>()).add(variant);
                });
        items.forEach(item -> item.put("variants", byItem.getOrDefault((Long) item.get("serverId"), List.of())));
    }

    /** Article retenu pour chaque poste des packs suivis. */
    private void addPackChoices(Map<Long, List<Map<String, Object>>> packsByMember, Long[] memberIds) {
        Map<String, List<Map<String, Object>>> byMemberPack = new LinkedHashMap<>();
        jdbc.sql("""
                SELECT mp.tontine_member_id, mp.pack_id, pi.id AS item_id, pi.sync_uid AS item_uid, pi.slot_label,
                       c.chosen_article_id, a.sync_uid AS article_uid, c.chosen_article_name, c.customized
                FROM public.tontine_member_pack_choice c
                JOIN public.tontine_member_pack mp ON mp.id = c.tontine_member_pack_id
                JOIN public.tontine_pack_item pi ON pi.id = c.tontine_pack_item_id
                JOIN public.articles a ON a.id = c.chosen_article_id
                WHERE mp.ended_at IS NULL AND mp.tontine_member_id = ANY(:memberIds)
                ORDER BY pi.id
                """)
                .param("memberIds", memberIds)
                .query(rs -> {
                    Map<String, Object> choice = new LinkedHashMap<>();
                    choice.put("packItemUid", rs.getObject("item_uid", UUID.class).toString());
                    choice.put("packItemServerId", rs.getLong("item_id"));
                    choice.put("slotLabel", rs.getString("slot_label") != null
                            ? rs.getString("slot_label") : rs.getString("chosen_article_name"));
                    choice.put("articleUid", rs.getObject("article_uid", UUID.class).toString());
                    choice.put("articleServerId", rs.getLong("chosen_article_id"));
                    choice.put("articleName", rs.getString("chosen_article_name"));
                    choice.put("customized", rs.getBoolean("customized"));
                    byMemberPack.computeIfAbsent(rs.getLong("tontine_member_id") + ":" + rs.getLong("pack_id"),
                            key -> new ArrayList<>()).add(choice);
                });
        packsByMember.forEach((memberId, packs) -> packs.forEach(pack -> pack.put("choices",
                byMemberPack.getOrDefault(memberId + ":" + pack.get("packServerId"), List.of()))));
    }

    private List<SyncRecord> loadTontineMembers(Collection<UUID> uids, String commercialUsername, long afterId, int limit, long seq) {
        String filter = uids != null ? " AND tm.sync_uid = ANY(:uids)" : " AND tm.id > :afterId";
        var spec = jdbc.sql("""
                SELECT tm.id, tm.sync_uid, tm.tontine_session_id, ts.sync_uid AS session_uid,
                       tm.client_id, c.sync_uid AS client_uid,
                       COALESCE(c.tontine_commercial_username, c.tontine_collector, c.commercial_username, c.collector) AS commercial_username,
                       tm.total_contribution, tm.delivery_status, tm.registration_date,
                       tm.frequency, tm.amount, tm.notes, tm.operation_consent_code,
                       tm.society_share, tm.available_contribution, tm.validated_months, tm.current_month_days,
                       tm.society_share_override, tm.society_share_status, tm.society_share_locked,
                       tm.society_share_computed, tm.tontine_pack_id, tp.sync_uid AS pack_uid,
                       tm.formula_type, tp.name AS pack_name, tp.pack_price,
                       tm.membership_fee_amount, tm.membership_fee_source
                FROM public.tontine_member tm
                JOIN public.tontine_session ts ON ts.id = tm.tontine_session_id
                JOIN public.client c ON c.id = tm.client_id
                LEFT JOIN public.tontine_pack tp ON tp.id = tm.tontine_pack_id
                WHERE upper(COALESCE(tm.visibility, 'ENABLED')) <> 'DELETED'
                  AND ts.year = :year
                  AND (
                      COALESCE(c.tontine_commercial_username, c.tontine_collector, c.commercial_username, c.collector) = :commercialUsername
                      OR COALESCE(c.commercial_username, c.collector) = :commercialUsername
                      OR EXISTS (
                          SELECT 1 FROM public.tontine_member_commercial_assignment tmca
                          WHERE tmca.tontine_member_id = tm.id
                            AND tmca.commercial_username = :commercialUsername
                            AND tmca.status = 'ACTIVE'
                      )
                  )
                """ + filter + " ORDER BY tm.id ASC LIMIT :limit")
                .param("commercialUsername", commercialUsername)
                .param("year", currentTontineYear())
                .param("limit", limit);
        spec = uids != null ? spec.param("uids", uids.toArray(UUID[]::new)) : spec.param("afterId", afterId);
        List<SyncRecord> members = spec.query((rs, rowNum) -> {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("tontineSessionUid", rs.getObject("session_uid", UUID.class).toString());
            payload.put("tontineSessionServerId", rs.getLong("tontine_session_id"));
            payload.put("clientUid", rs.getObject("client_uid", UUID.class).toString());
            payload.put("clientServerId", rs.getLong("client_id"));
            payload.put("commercialUsername", rs.getString("commercial_username"));
            payload.put("totalContribution", rs.getDouble("total_contribution"));
            payload.put("deliveryStatus", rs.getString("delivery_status"));
            payload.put("registrationDate", toIso(rs.getTimestamp("registration_date")));
            payload.put("frequency", rs.getString("frequency"));
            payload.put("amount", rs.getObject("amount"));
            payload.put("notes", rs.getString("notes"));
            payload.put("operationConsentCode", rs.getString("operation_consent_code"));
            payload.put("societyShare", rs.getDouble("society_share"));
            payload.put("availableContribution", rs.getDouble("available_contribution"));
            payload.put("validatedMonths", rs.getInt("validated_months"));
            payload.put("currentMonthDays", rs.getInt("current_month_days"));
            payload.put("societyShareOverride", rs.getObject("society_share_override"));
            payload.put("societyShareStatus", rs.getString("society_share_status"));
            payload.put("societyShareLocked", rs.getBoolean("society_share_locked"));
            payload.put("societyShareComputed", rs.getObject("society_share_computed"));
            payload.put("tontinePackId", rs.getObject("tontine_pack_id"));
            UUID packUid = rs.getObject("pack_uid", UUID.class);
            payload.put("tontinePackUid", packUid != null ? packUid.toString() : null);
            payload.put("formulaType", rs.getString("formula_type"));
            payload.put("packName", rs.getString("pack_name"));
            payload.put("packPrice", rs.getObject("pack_price"));
            payload.put("membershipFeeAmount", rs.getObject("membership_fee_amount"));
            payload.put("membershipFeeSource", rs.getString("membership_fee_source"));
            return new SyncRecord(SyncEntityType.TONTINE_MEMBER.name(), rs.getObject("sync_uid", UUID.class), rs.getLong("id"), seq, payload);
        }).list();
        addMemberPacks(members);
        return members;
    }

    private void addMemberPacks(List<SyncRecord> members) {
        if (members.isEmpty()) {
            return;
        }
        Map<Long, List<Map<String, Object>>> packsByMember = new LinkedHashMap<>();
        jdbc.sql("""
                SELECT mp.tontine_member_id, mp.pack_id, tp.sync_uid AS pack_uid, tp.name, mp.daily_stake
                FROM public.tontine_member_pack mp
                JOIN public.tontine_pack tp ON tp.id = mp.pack_id
                WHERE mp.ended_at IS NULL AND mp.tontine_member_id = ANY(:memberIds)
                ORDER BY mp.id ASC
                """)
                .param("memberIds", members.stream().map(SyncRecord::serverId).toArray(Long[]::new))
                .query(rs -> {
                    Map<String, Object> pack = new LinkedHashMap<>();
                    pack.put("packUid", rs.getObject("pack_uid", UUID.class).toString());
                    pack.put("packServerId", rs.getLong("pack_id"));
                    pack.put("name", rs.getString("name"));
                    pack.put("dailyStake", rs.getBigDecimal("daily_stake"));
                    packsByMember.computeIfAbsent(rs.getLong("tontine_member_id"), id -> new ArrayList<>()).add(pack);
                });
        if (!packsByMember.isEmpty()) {
            addPackChoices(packsByMember, members.stream().map(SyncRecord::serverId).toArray(Long[]::new));
        }
        members.forEach(member -> member.payload()
                .put("packs", packsByMember.getOrDefault(member.serverId(), List.of())));
    }

    private List<SyncRecord> loadTontineCollections(Collection<UUID> uids, String commercialUsername, long afterId, int limit, long seq) {
        LocalDate cutoffDate = LocalDate.now(clock).minusDays(HISTORY_WINDOW_DAYS);
        String filter = uids != null
                ? " AND tc.sync_uid = ANY(:uids)"
                : " AND tc.id > :afterId AND COALESCE(tc.cotisation_date, tc.collection_date::DATE, tc.date_reg::DATE) >= :cutoffDate";
        var spec = jdbc.sql("""
                SELECT tc.id, tc.sync_uid, tc.tontine_member_id, tm.sync_uid AS member_uid,
                       tc.amount, tc.collection_date, tc.commercial_username,
                       tc.is_delivery_collection, tc.notes, tc.operation_consent_code,
                       tc.confirmed_amount, tc.society_share_amount, tc.contribution_month,
                       tc.advance_to_next_month, tc.cotisation_date, tc.received_on,
                       tc.delivery_client_reference
                FROM public.tontine_collection tc
                JOIN public.tontine_member tm ON tm.id = tc.tontine_member_id
                JOIN public.tontine_session ts ON ts.id = tm.tontine_session_id AND ts.year = :year
                WHERE upper(COALESCE(tc.visibility, 'ENABLED')) <> 'DELETED'
                  AND tc.commercial_username = :commercialUsername
                """ + filter + " ORDER BY tc.id ASC LIMIT :limit")
                .param("commercialUsername", commercialUsername)
                .param("year", currentTontineYear())
                .param("limit", limit);
        if (uids != null) {
            spec = spec.param("uids", uids.toArray(UUID[]::new));
        } else {
            spec = spec.param("afterId", afterId).param("cutoffDate", java.sql.Date.valueOf(cutoffDate));
        }
        return spec.query((rs, rowNum) -> {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("tontineMemberUid", rs.getObject("member_uid", UUID.class).toString());
            payload.put("tontineMemberServerId", rs.getLong("tontine_member_id"));
            payload.put("amount", rs.getDouble("amount"));
            payload.put("collectionDate", toIso(rs.getTimestamp("collection_date")));
            payload.put("commercialUsername", rs.getString("commercial_username"));
            payload.put("isDeliveryCollection", rs.getBoolean("is_delivery_collection"));
            payload.put("notes", rs.getString("notes"));
            payload.put("operationConsentCode", rs.getString("operation_consent_code"));
            payload.put("confirmedAmount", rs.getObject("confirmed_amount"));
            payload.put("societyShareAmount", rs.getDouble("society_share_amount"));
            payload.put("contributionMonth", rs.getString("contribution_month"));
            payload.put("advanceToNextMonth", rs.getBoolean("advance_to_next_month"));
            payload.put("cotisationDate", rs.getObject("cotisation_date") != null ? rs.getObject("cotisation_date").toString() : null);
            payload.put("receivedOn", rs.getObject("received_on") != null ? rs.getObject("received_on").toString() : null);
            payload.put("deliveryReference", rs.getString("delivery_client_reference"));
            return new SyncRecord(SyncEntityType.TONTINE_COLLECTION.name(), rs.getObject("sync_uid", UUID.class), rs.getLong("id"), seq, payload);
        }).list();
    }

    private List<SyncRecord> loadTontineDeliveries(Collection<UUID> uids, String commercialUsername, long afterId, int limit, long seq) {
        String filter = uids != null ? " AND td.sync_uid = ANY(:uids)" : " AND td.id > :afterId";
        var spec = jdbc.sql("""
                SELECT td.id, td.sync_uid, td.reference, td.tontine_member_id, tm.sync_uid AS member_uid,
                       td.commercial_username, td.request_date, td.delivery_date, td.total_amount,
                       tm.delivery_status, td.operation_consent_code, td.authenticity_code,
                       td.planned_delivery_date, td.order_status
                FROM public.tontine_delivery td
                JOIN public.tontine_member tm ON tm.id = td.tontine_member_id
                JOIN public.tontine_session ts ON ts.id = tm.tontine_session_id AND ts.year = :year
                WHERE upper(COALESCE(td.visibility, 'ENABLED')) <> 'DELETED'
                  AND td.commercial_username = :commercialUsername
                """ + filter + " ORDER BY td.id ASC LIMIT :limit")
                .param("commercialUsername", commercialUsername)
                .param("year", currentTontineYear())
                .param("limit", limit);
        spec = uids != null ? spec.param("uids", uids.toArray(UUID[]::new)) : spec.param("afterId", afterId);
        List<SyncRecord> deliveries = spec.query((rs, rowNum) -> {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("reference", rs.getString("reference"));
            payload.put("tontineMemberUid", rs.getObject("member_uid", UUID.class).toString());
            payload.put("tontineMemberServerId", rs.getLong("tontine_member_id"));
            payload.put("commercialUsername", rs.getString("commercial_username"));
            payload.put("requestDate", toIso(rs.getTimestamp("request_date")));
            payload.put("deliveryDate", toIso(rs.getTimestamp("delivery_date")));
            payload.put("totalAmount", rs.getDouble("total_amount"));
            payload.put("status", resolveDeliveryStatus(rs));
            payload.put("operationConsentCode", rs.getString("operation_consent_code"));
            payload.put("authenticityCode", rs.getString("authenticity_code"));
            payload.put("plannedDeliveryDate", rs.getObject("planned_delivery_date") != null ? rs.getObject("planned_delivery_date").toString() : null);
            return new SyncRecord(SyncEntityType.TONTINE_DELIVERY.name(), rs.getObject("sync_uid", UUID.class), rs.getLong("id"), seq, payload);
        }).list();

        if (!deliveries.isEmpty()) {
            Long[] delIds = deliveries.stream().map(SyncRecord::serverId).toArray(Long[]::new);
            Map<Long, List<Map<String, Object>>> itemsByDel = new LinkedHashMap<>();
            jdbc.sql("""
                    SELECT tdi.id, tdi.sync_uid, tdi.delivery_id, tdi.article_id, a.sync_uid AS article_uid,
                           tdi.quantity, tdi.unit_price, tdi.total_price, tdi.substituted_from_article_id,
                           tdi.sale_pack_mode, tdi.pack_count, tdi.units_per_pack, tdi.pack_label
                    FROM public.tontine_delivery_item tdi
                    LEFT JOIN public.articles a ON a.id = tdi.article_id
                    WHERE tdi.delivery_id = ANY(:delIds)
                    ORDER BY tdi.id ASC
                    """)
                    .param("delIds", delIds)
                    .query((rs, rowNum) -> {
                        Map<String, Object> item = new LinkedHashMap<>();
                        item.put("uid", rs.getObject("sync_uid", UUID.class).toString());
                        UUID artUid = rs.getObject("article_uid", UUID.class);
                        item.put("articleUid", artUid != null ? artUid.toString() : null);
                        item.put("articleServerId", rs.getObject("article_id"));
                        item.put("quantity", rs.getInt("quantity"));
                        item.put("unitPrice", rs.getDouble("unit_price"));
                        item.put("totalPrice", rs.getDouble("total_price"));
                        item.put("substitutedFromArticleId", rs.getObject("substituted_from_article_id"));
                        item.put("salePackMode", rs.getString("sale_pack_mode"));
                        item.put("packCount", rs.getObject("pack_count"));
                        item.put("unitsPerPack", rs.getObject("units_per_pack"));
                        item.put("packLabel", rs.getString("pack_label"));
                        itemsByDel.computeIfAbsent(rs.getLong("delivery_id"), k -> new ArrayList<>()).add(item);
                        return item;
                    }).list();
            for (SyncRecord rec : deliveries) {
                rec.payload().put("items", itemsByDel.getOrDefault(rec.serverId(), List.of()));
            }
        }
        return deliveries;
    }

    private List<SyncRecord> loadTontineAmountHistory(Collection<UUID> uids, String commercialUsername, long afterId, int limit, long seq) {
        String filter = uids != null ? " AND h.sync_uid = ANY(:uids)" : " AND h.id > :afterId";
        var spec = jdbc.sql("""
                SELECT h.id, h.sync_uid, h.tontine_member_id, tm.sync_uid AS member_uid,
                       h.amount, h.start_date, h.end_date, h.creation_date
                FROM public.tontine_member_amount_history h
                JOIN public.tontine_member tm ON tm.id = h.tontine_member_id
                JOIN public.tontine_session ts ON ts.id = tm.tontine_session_id AND ts.year = :year
                JOIN public.client c ON c.id = tm.client_id
                WHERE upper(COALESCE(h.visibility, 'ENABLED')) <> 'DELETED'
                  AND (
                      COALESCE(c.tontine_commercial_username, c.tontine_collector, c.commercial_username, c.collector) = :commercialUsername
                      OR COALESCE(c.commercial_username, c.collector) = :commercialUsername
                  )
                """ + filter + " ORDER BY h.id ASC LIMIT :limit")
                .param("commercialUsername", commercialUsername)
                .param("year", currentTontineYear())
                .param("limit", limit);
        spec = uids != null ? spec.param("uids", uids.toArray(UUID[]::new)) : spec.param("afterId", afterId);
        return spec.query((rs, rowNum) -> {
            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("tontineMemberUid", rs.getObject("member_uid", UUID.class).toString());
            payload.put("tontineMemberServerId", rs.getLong("tontine_member_id"));
            payload.put("amount", rs.getDouble("amount"));
            payload.put("startDate", rs.getObject("start_date") != null ? rs.getObject("start_date").toString() : null);
            payload.put("endDate", rs.getObject("end_date") != null ? rs.getObject("end_date").toString() : null);
            payload.put("creationDate", toIso(rs.getTimestamp("creation_date")));
            return new SyncRecord(SyncEntityType.TONTINE_AMOUNT_HISTORY.name(), rs.getObject("sync_uid", UUID.class), rs.getLong("id"), seq, payload);
        }).list();
    }

    private static String resolveDeliveryStatus(ResultSet rs) throws SQLException {
        String orderStatus = rs.getString("order_status");
        if (orderStatus != null && "CANCELLED".equalsIgnoreCase(orderStatus.trim())) {
            return "CANCELLED";
        }
        String memberStatus = rs.getString("delivery_status");
        if (memberStatus != null && "DELIVERED".equalsIgnoreCase(memberStatus.trim())
                && rs.getTimestamp("delivery_date") != null) {
            return "DELIVERED";
        }
        return memberStatus != null ? memberStatus : "PENDING";
    }

    private static String toIso(Timestamp ts) {
        return ts != null ? ts.toInstant().toString() : null;
    }
}
