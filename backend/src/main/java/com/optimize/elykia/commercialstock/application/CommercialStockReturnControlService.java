package com.optimize.elykia.commercialstock.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.entities.exception.ResourceNotFoundException;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.security.agency.AgencyContext;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.commercialstock.api.CommercialStockReturnStatus;
import com.optimize.elykia.commercialstock.api.LegacyStockReturnGateway;
import com.optimize.elykia.commercialstock.api.StockActivityType;
import com.optimize.elykia.commercialstock.domain.CommercialStockReturn;
import com.optimize.elykia.commercialstock.domain.CommercialStockReturnItem;
import com.optimize.elykia.commercialstock.infrastructure.persistence.CommercialStockReturnRepository;
import com.optimize.elykia.inventory.application.StockAdjustmentService;
import com.optimize.elykia.inventory.application.WarehouseStockService;
import com.optimize.elykia.inventory.domain.Articles;
import com.optimize.elykia.inventory.domain.StockAdjustment;
import com.optimize.elykia.inventory.domain.StockAdjustmentOrigin;
import com.optimize.elykia.inventory.infrastructure.persistence.ArticlesRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.StockAdjustmentRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Écran Retours (maquette 08) : contrôle ligne par ligne (bon, abîmé, périmé, manquant), puis validation.
 *
 * <p>À la validation, le stock du commercial diminue de la quantité déclarée ; au magasin entre tout sauf
 * le manquant. L'abîmé et le périmé passent aussitôt en quarantaine (hors stock disponible) et une mise au
 * rebut est soumise à approbation ; le manquant fait l'objet d'un ajustement imputé au commercial, lui aussi
 * soumis à approbation. Un retour miroir d'un retour v1 est validé et refusé par le flux historique
 * ({@link LegacyStockReturnGateway}).</p>
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CommercialStockReturnControlService {

    public static final List<String> STAGES = List.of("TO_INSPECT", "TO_VALIDATE", "VALIDATED", "REFUSED");
    static final String SCRAP_REASON = "RETURN_SCRAP";
    static final String MISSING_REASON = "LOSS";

    private final CommercialStockReturnRepository returnRepository;
    private final CommercialStockRequestService requestService;
    private final ObjectProvider<LegacyStockReturnGateway> gateways;
    private final WarehouseStockService warehouseStockService;
    private final StockAdjustmentService adjustmentService;
    private final StockAdjustmentRepository adjustmentRepository;
    private final ArticlesRepository articlesRepository;
    private final UserService userService;

    // ------------------------------------------------------------------ Contrats

    public record ReturnRow(
            Long id, String reference, Long agencyId, String commercialUsername, StockActivityType activityType,
            CommercialStockReturnStatus status, String stage, LocalDate returnDate, LocalDate receivedDate,
            int lineCount, int quantityDeclared, Integer quantityGood, Integer quantityDamaged, Integer quantityExpired,
            Integer quantityMissing, boolean legacy, String inspectedBy, LocalDateTime inspectedAt, String receivedBy,
            String refusalReason, String note) {
    }

    public record ReturnLine(
            Long itemId, Long articleId, String articleName, int quantity, double unitPurchaseCost,
            Integer quantityGood, Integer quantityDamaged, Integer quantityExpired, Integer quantityMissing,
            String inspectionNote) {
    }

    public record AdjustmentRef(Long id, String reference, String status) {
    }

    public record ReturnDetail(ReturnRow header, List<ReturnLine> lines, AdjustmentRef scrapAdjustment,
                               AdjustmentRef missingAdjustment) {
    }

    public record InspectLine(Long itemId, Integer good, Integer damaged, Integer expired, Integer missing, String note) {
    }

    public record ReturnStats(String commercialUsername, int days, long returns, long declared, long good,
                              long damaged, long expired, long missing, double goodRate) {
    }

    // ------------------------------------------------------------------ Lecture

    public Page<ReturnRow> board(Long agencyId, String stage, String q, Pageable pageable) {
        Set<CommercialStockReturnStatus> statuses = statusesFor(stage);
        Page<CommercialStockReturn> page = returnRepository.searchByStatuses(statuses, effectiveAgency(agencyId), q, pageable);
        List<Long> ids = page.getContent().stream().map(CommercialStockReturn::getId).toList();
        Map<Long, CommercialStockReturn> withItems = ids.isEmpty() ? Map.of()
                : returnRepository.findWithItemsByIdIn(ids).stream()
                .collect(Collectors.toMap(CommercialStockReturn::getId, Function.identity()));
        return page.map(r -> toRow(withItems.getOrDefault(r.getId(), r)));
    }

    public Map<String, Long> counters(Long agencyId) {
        Map<CommercialStockReturnStatus, Long> byStatus = new HashMap<>();
        for (Object[] row : returnRepository.countGroupedByStatus(effectiveAgency(agencyId))) {
            byStatus.put((CommercialStockReturnStatus) row[0], ((Number) row[1]).longValue());
        }
        Map<String, Long> counters = new LinkedHashMap<>();
        for (String stage : STAGES) {
            counters.put(stage, statusesFor(stage).stream().mapToLong(s -> byStatus.getOrDefault(s, 0L)).sum());
        }
        return counters;
    }

    public ReturnDetail detail(Long id) {
        CommercialStockReturn ret = returnRepository.findByIdWithItems(id)
                .orElseThrow(() -> new ResourceNotFoundException("Retour de stock introuvable : " + id));
        return toDetail(ret);
    }

    public ReturnStats stats(String username, Integer days) {
        if (username == null || username.isBlank()) {
            throw new CustomValidationException("Le commercial est obligatoire.");
        }
        int window = days == null || days <= 0 ? 90 : Math.min(days, 730);
        LocalDate since = LocalDate.now(ZoneOffset.UTC).minusDays(window);
        List<Object[]> rows = returnRepository.returnStats(username.trim(),
                EnumSet.of(CommercialStockReturnStatus.VALIDATED, CommercialStockReturnStatus.RECEIVED), since);
        Object[] r = rows.isEmpty() ? new Object[]{0L, 0L, 0L, 0L, 0L, 0L} : rows.get(0);
        long declared = num(r[1]);
        long good = num(r[2]);
        double rate = declared > 0 ? Math.round(good * 1000.0 / declared) / 10.0 : 0.0;
        return new ReturnStats(username.trim(), window, num(r[0]), declared, good, num(r[3]), num(r[4]), num(r[5]), rate);
    }

    // ------------------------------------------------------------------ Actions

    /**
     * Saisit la ventilation du contrôle. Sans ligne fournie, un article est réputé entièrement bon.
     * Le contrôle peut être repris tant que le retour n'est pas validé.
     */
    @Transactional
    public ReturnDetail inspect(Long id, List<InspectLine> lines) {
        CommercialStockReturn ret = lock(id);
        if (ret.getStatus() != CommercialStockReturnStatus.CREATED && ret.getStatus() != CommercialStockReturnStatus.INSPECTED) {
            throw new CustomValidationException("Seul un retour à contrôler peut être contrôlé (statut " + ret.getStatus() + ").");
        }
        Map<Long, InspectLine> byItem = new HashMap<>();
        if (lines != null) {
            for (InspectLine line : lines) {
                if (line != null && line.itemId() != null) {
                    byItem.put(line.itemId(), line);
                }
            }
        }
        for (Long itemId : byItem.keySet()) {
            if (ret.getItems().stream().noneMatch(i -> i.getId().equals(itemId))) {
                throw new CustomValidationException("Ligne " + itemId + " absente du retour " + ret.getReference() + ".");
            }
        }
        for (CommercialStockReturnItem item : ret.getItems()) {
            InspectLine line = byItem.get(item.getId());
            int declared = nz(item.getQuantity());
            int good = line != null ? nz(line.good()) : declared;
            int damaged = line != null ? nz(line.damaged()) : 0;
            int expired = line != null ? nz(line.expired()) : 0;
            int missing = line != null ? nz(line.missing()) : 0;
            if (good < 0 || damaged < 0 || expired < 0 || missing < 0) {
                throw new CustomValidationException("Quantités négatives sur « " + item.getItemName() + " ».");
            }
            if (good + damaged + expired + missing != declared) {
                throw new CustomValidationException("« " + item.getItemName() + " » : bon + abîmé + périmé + manquant ("
                        + (good + damaged + expired + missing) + ") doit égaler le déclaré (" + declared + ").");
            }
            item.setQuantityGood(good);
            item.setQuantityDamaged(damaged);
            item.setQuantityExpired(expired);
            item.setQuantityMissing(missing);
            item.setInspectionNote(line != null && line.note() != null && !line.note().isBlank() ? line.note().trim() : null);
        }
        ret.setInspectedAt(LocalDateTime.now(ZoneOffset.UTC));
        ret.setInspectedBy(currentUsername());
        ret.setStatus(CommercialStockReturnStatus.INSPECTED);
        return toDetail(returnRepository.save(ret));
    }

    @Transactional
    public ReturnDetail validate(Long id) {
        CommercialStockReturn ret = lock(id);
        if (ret.getStatus() != CommercialStockReturnStatus.INSPECTED) {
            throw new CustomValidationException("Le retour doit être contrôlé avant validation (statut " + ret.getStatus() + ").");
        }
        String actor = currentUsername();

        Map<Long, Integer> toWarehouse = new LinkedHashMap<>();
        Map<Long, int[]> unusable = new LinkedHashMap<>();   // articleId -> [abîmé, périmé]
        Map<Long, Integer> missing = new LinkedHashMap<>();
        Map<Long, Double> unitCost = new HashMap<>();
        for (CommercialStockReturnItem item : ret.getItems()) {
            int declared = nz(item.getQuantity());
            int miss = nz(item.getQuantityMissing());
            toWarehouse.merge(item.getArticleId(), declared - miss, Integer::sum);
            int[] u = unusable.computeIfAbsent(item.getArticleId(), k -> new int[2]);
            u[0] += nz(item.getQuantityDamaged());
            u[1] += nz(item.getQuantityExpired());
            if (miss > 0) {
                missing.merge(item.getArticleId(), miss, Integer::sum);
            }
            unitCost.putIfAbsent(item.getArticleId(), item.getUnitPurchaseCost());
        }

        LegacyStockReturnGateway gateway = gatewayFor(ret);
        if (gateway != null) {
            gateway.validate(legacyId(ret), toWarehouse);
        } else {
            requestService.validateUnifiedReturn(ret, toWarehouse);
        }

        List<Map<String, Object>> scrapLines = new ArrayList<>();
        for (Map.Entry<Long, int[]> e : unusable.entrySet()) {
            int qty = e.getValue()[0] + e.getValue()[1];
            if (qty <= 0) {
                continue;
            }
            Articles article = articlesRepository.findById(e.getKey())
                    .orElseThrow(() -> new ResourceNotFoundException("Article introuvable : " + e.getKey()));
            Double cost = positive(unitCost.get(e.getKey()), article);
            warehouseStockService.moveToQuarantine(ret.getAgencyId(), article, qty, cost,
                    "COMMERCIAL_STOCK_RETURN", ret.getId(), ret.getReference(),
                    "Quarantaine retour " + ret.getReference(), actor);
            scrapLines.add(line(e.getKey(), -qty, cost, null,
                    "Abîmé " + e.getValue()[0] + ", périmé " + e.getValue()[1]));
        }
        if (!scrapLines.isEmpty()) {
            StockAdjustment scrap = adjustmentService.createAdjustment(ret.getAgencyId(), SCRAP_REASON,
                    StockAdjustmentOrigin.RETURN_QUARANTINE, ret.getId(),
                    "Rebut du retour " + ret.getReference() + " (" + ret.getCommercialUsername() + ")", scrapLines, actor);
            ret.setScrapAdjustmentId(adjustmentService.submit(scrap.getId(), actor).getId());
        }

        List<Map<String, Object>> missingLines = new ArrayList<>();
        for (Map.Entry<Long, Integer> e : missing.entrySet()) {
            Articles article = articlesRepository.findById(e.getKey())
                    .orElseThrow(() -> new ResourceNotFoundException("Article introuvable : " + e.getKey()));
            missingLines.add(line(e.getKey(), -e.getValue(), positive(unitCost.get(e.getKey()), article),
                    ret.getCommercialUsername(), "Manquant au retour"));
        }
        if (!missingLines.isEmpty()) {
            StockAdjustment adj = adjustmentService.createAdjustment(ret.getAgencyId(), MISSING_REASON,
                    StockAdjustmentOrigin.RETURN_MISSING, ret.getId(),
                    "Manquant du retour " + ret.getReference() + " imputé à " + ret.getCommercialUsername(), missingLines, actor);
            ret.setMissingAdjustmentId(adjustmentService.submit(adj.getId(), actor).getId());
        }

        ret.setStatus(CommercialStockReturnStatus.VALIDATED);
        if (ret.getReceivedDate() == null) {
            ret.setReceivedDate(LocalDate.now(ZoneOffset.UTC));
        }
        ret.setReceivedBy(actor);
        return toDetail(returnRepository.save(ret));
    }

    @Transactional
    public ReturnDetail refuse(Long id, String reason) {
        if (reason == null || reason.isBlank()) {
            throw new CustomValidationException("Le motif du refus est obligatoire.");
        }
        CommercialStockReturn ret = lock(id);
        if (ret.getStatus() != CommercialStockReturnStatus.CREATED && ret.getStatus() != CommercialStockReturnStatus.INSPECTED) {
            throw new CustomValidationException("Seul un retour non validé peut être refusé (statut " + ret.getStatus() + ").");
        }
        LegacyStockReturnGateway gateway = gatewayFor(ret);
        if (gateway != null) {
            gateway.refuse(legacyId(ret));
        }
        ret.setStatus(CommercialStockReturnStatus.REFUSED);
        ret.setRefusalReason(reason.trim());
        return toDetail(returnRepository.save(ret));
    }

    // ------------------------------------------------------------------ Outils

    static Set<CommercialStockReturnStatus> statusesFor(String stage) {
        String s = stage == null || stage.isBlank() ? "TO_INSPECT" : stage.trim().toUpperCase(Locale.ROOT);
        return switch (s) {
            case "TO_INSPECT" -> EnumSet.of(CommercialStockReturnStatus.CREATED);
            case "TO_VALIDATE" -> EnumSet.of(CommercialStockReturnStatus.INSPECTED);
            case "VALIDATED" -> EnumSet.of(CommercialStockReturnStatus.VALIDATED, CommercialStockReturnStatus.RECEIVED);
            case "REFUSED" -> EnumSet.of(CommercialStockReturnStatus.REFUSED, CommercialStockReturnStatus.CANCELLED);
            case "ALL" -> EnumSet.allOf(CommercialStockReturnStatus.class);
            default -> throw new CustomValidationException("Étape de retour inconnue : " + stage);
        };
    }

    static String stageOf(CommercialStockReturnStatus status) {
        return switch (status) {
            case CREATED -> "TO_INSPECT";
            case INSPECTED -> "TO_VALIDATE";
            case VALIDATED, RECEIVED -> "VALIDATED";
            case REFUSED, CANCELLED -> "REFUSED";
        };
    }

    private ReturnRow toRow(CommercialStockReturn r) {
        int declared = 0;
        Integer good = null, damaged = null, expired = null, missingQty = null;
        boolean inspected = r.getInspectedAt() != null;
        for (CommercialStockReturnItem i : r.getItems()) {
            declared += nz(i.getQuantity());
            if (inspected) {
                good = nz(good) + nz(i.getQuantityGood());
                damaged = nz(damaged) + nz(i.getQuantityDamaged());
                expired = nz(expired) + nz(i.getQuantityExpired());
                missingQty = nz(missingQty) + nz(i.getQuantityMissing());
            }
        }
        return new ReturnRow(r.getId(), r.getReference(), r.getAgencyId(), r.getCommercialUsername(), r.getActivityType(),
                r.getStatus(), stageOf(r.getStatus()), r.getReturnDate(), r.getReceivedDate(), r.getItems().size(),
                declared, good, damaged, expired, missingQty,
                r.getLegacyCreditReturnId() != null || r.getLegacyTontineReturnId() != null,
                r.getInspectedBy(), r.getInspectedAt(), r.getReceivedBy(), r.getRefusalReason(), r.getNote());
    }

    private ReturnDetail toDetail(CommercialStockReturn r) {
        List<ReturnLine> lines = r.getItems().stream()
                .sorted(Comparator.comparing(CommercialStockReturnItem::getItemName, Comparator.nullsLast(String::compareTo)))
                .map(i -> new ReturnLine(i.getId(), i.getArticleId(), i.getItemName(), nz(i.getQuantity()),
                        i.getUnitPurchaseCost() != null ? i.getUnitPurchaseCost() : 0.0,
                        i.getQuantityGood(), i.getQuantityDamaged(), i.getQuantityExpired(), i.getQuantityMissing(),
                        i.getInspectionNote()))
                .toList();
        return new ReturnDetail(toRow(r), lines, adjustmentRef(r.getScrapAdjustmentId()), adjustmentRef(r.getMissingAdjustmentId()));
    }

    private AdjustmentRef adjustmentRef(Long id) {
        if (id == null) {
            return null;
        }
        return adjustmentRepository.findById(id)
                .map(a -> new AdjustmentRef(a.getId(), a.getReference(), a.getStatus() != null ? a.getStatus().name() : null))
                .orElse(null);
    }

    private CommercialStockReturn lock(Long id) {
        return returnRepository.findByIdForUpdate(id)
                .orElseThrow(() -> new ResourceNotFoundException("Retour de stock introuvable : " + id));
    }

    private LegacyStockReturnGateway gatewayFor(CommercialStockReturn r) {
        if (r.getLegacyCreditReturnId() == null && r.getLegacyTontineReturnId() == null) {
            return null;
        }
        StockActivityType type = r.getLegacyTontineReturnId() != null ? StockActivityType.TONTINE : StockActivityType.CREDIT;
        return gateways.orderedStream()
                .filter(g -> g.activityType() == type)
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("Flux historique indisponible pour l'activité " + type));
    }

    private static Long legacyId(CommercialStockReturn r) {
        return r.getLegacyTontineReturnId() != null ? r.getLegacyTontineReturnId() : r.getLegacyCreditReturnId();
    }

    private static Map<String, Object> line(Long articleId, int delta, Double unitCost, String impute, String notes) {
        Map<String, Object> m = new HashMap<>();
        m.put("articleId", articleId);
        m.put("quantityDelta", delta);
        m.put("unitCost", unitCost);
        m.put("imputeUsername", impute);
        m.put("notes", notes);
        return m;
    }

    private static Double positive(Double cost, Articles article) {
        if (cost != null && cost > 0) {
            return cost;
        }
        return article.getPurchasePrice() > 0 ? article.getPurchasePrice() : 0.0;
    }

    private static Long effectiveAgency(Long agencyId) {
        return AgencyContext.getCurrentAgencyId() != null ? AgencyContext.getCurrentAgencyId() : agencyId;
    }

    private String currentUsername() {
        User user = userService.getCurrentUser();
        return user != null && user.getUsername() != null ? user.getUsername() : "system";
    }

    private static int nz(Integer v) {
        return v != null ? v : 0;
    }

    private static long num(Object o) {
        return o instanceof Number n ? n.longValue() : 0L;
    }
}
