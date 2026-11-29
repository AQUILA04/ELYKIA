package com.optimize.elykia.commercialstock.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.entities.exception.ResourceNotFoundException;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.security.agency.AgencyContext;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.commercialstock.api.CommercialStockRequestFacade;
import com.optimize.elykia.commercialstock.api.CommercialStockRequestStatus;
import com.optimize.elykia.commercialstock.api.LegacyStockRequestGateway;
import com.optimize.elykia.commercialstock.api.StockActivityType;
import com.optimize.elykia.commercialstock.domain.CommercialStockRequest;
import com.optimize.elykia.commercialstock.domain.CommercialStockRequestItem;
import com.optimize.elykia.commercialstock.infrastructure.persistence.CommercialStockRequestRepository;
import com.optimize.elykia.inventory.application.StockCountService;
import com.optimize.elykia.inventory.application.document.StockDocument;
import com.optimize.elykia.inventory.domain.ArticleStockLot;
import com.optimize.elykia.inventory.domain.ArticleStockLotStatus;
import com.optimize.elykia.inventory.domain.Articles;
import com.optimize.elykia.inventory.domain.StockCountType;
import com.optimize.elykia.inventory.domain.WarehouseReservationStatus;
import com.optimize.elykia.inventory.domain.WarehouseReservationType;
import com.optimize.elykia.inventory.domain.WarehouseStockPosition;
import com.optimize.elykia.inventory.domain.WarehouseStockReservation;
import com.optimize.elykia.inventory.infrastructure.persistence.ArticleStockLotRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.ArticlesRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.WarehouseStockPositionRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.WarehouseStockReservationRepository;
import com.optimize.elykia.organization.infrastructure.persistence.AgencyRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.time.format.DateTimeFormatter;
import java.time.temporal.ChronoUnit;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Écrans Demandes et Préparation (maquettes 06 et 07) : liste par étape avec couverture, validation en lot,
 * priorité des reliquats, bon de préparation, saisie du prélevé et remise au commercial.
 *
 * <p>Une demande unifiée issue d'une ancienne demande (crédit, tontine) n'est qu'un miroir : sa validation et
 * sa livraison passent par le flux historique ({@link LegacyStockRequestGateway}), qui fait les mouvements puis
 * resynchronise le miroir. La préparation n'est qu'une saisie : elle ne sort rien du stock, mais plafonne
 * toute livraison ultérieure (voir {@link CommercialStockRequestFacade#preparedQuantities(Long)}).</p>
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class CommercialStockPreparationService {

    public static final List<String> STAGES = List.of("TO_VALIDATE", "TO_PREPARE", "READY", "BACKORDER", "DELIVERED", "CLOSED");
    public static final Set<String> GAP_DECISIONS = Set.of("BACKORDER", "TARGETED_COUNT");
    private static final EnumSet<WarehouseReservationStatus> OPEN_RESERVATIONS = EnumSet.of(
            WarehouseReservationStatus.ACTIVE, WarehouseReservationStatus.PARTIALLY_RESERVED,
            WarehouseReservationStatus.BACKORDERED);

    private final CommercialStockRequestRepository requestRepository;
    private final CommercialStockRequestFacade facade;
    private final ObjectProvider<LegacyStockRequestGateway> gateways;
    private final WarehouseStockReservationRepository reservationRepository;
    private final WarehouseStockPositionRepository positionRepository;
    private final ArticleStockLotRepository lotRepository;
    private final ArticlesRepository articlesRepository;
    private final AgencyRepository agencyRepository;
    private final StockCountService stockCountService;
    private final PlatformTransactionManager transactionManager;
    private final UserService userService;

    // ------------------------------------------------------------------ Contrats

    public record BoardRow(
            Long id, String reference, Long agencyId, String commercialUsername, StockActivityType activityType,
            CommercialStockRequestStatus status, String stage, LocalDate requestDate, LocalDate validationDate,
            LocalDate deliveryDate, int lineCount, int quantityRequested, int quantityReserved, Integer quantityPrepared,
            int quantityShortage, int quantityDelivered, String coverage, boolean priority, boolean legacy,
            Long parentRequestId, String preparedBy, String handedOverTo, LocalDateTime handedOverAt, String note) {
    }

    public record ProposedLot(Long lotId, String lotCode, LocalDate entryDate, int quantityRemaining, int quantityToPick) {
    }

    public record PreparationLine(
            Long itemId, Long articleId, String articleCode, String articleName, String binLocation,
            int quantityRequested, int quantityReserved, int quantityShortage, Integer quantityPrepared,
            String gapDecision, String preparationNote, List<ProposedLot> lots) {
    }

    public record PreparationView(BoardRow header, List<PreparationLine> lines) {
    }

    public record PrepareLine(Long itemId, Integer quantityPrepared, String gapDecision, String note) {
    }

    public record BulkResult(Long id, String reference, boolean ok, String message) {
    }

    // ------------------------------------------------------------------ Lecture

    public Page<BoardRow> board(Long agencyId, String stage, String q, Pageable pageable) {
        String s = stage == null || stage.isBlank() ? "TO_VALIDATE" : stage.trim().toUpperCase(Locale.ROOT);
        Set<CommercialStockRequestStatus> statuses;
        Boolean reserved = null;
        switch (s) {
            case "TO_VALIDATE" -> statuses = EnumSet.of(CommercialStockRequestStatus.CREATED);
            case "TO_PREPARE" -> { statuses = EnumSet.of(CommercialStockRequestStatus.VALIDATED); reserved = true; }
            case "BACKORDER" -> { statuses = EnumSet.of(CommercialStockRequestStatus.VALIDATED); reserved = false; }
            case "READY" -> statuses = EnumSet.of(CommercialStockRequestStatus.PREPARED);
            case "DELIVERED" -> statuses = EnumSet.of(CommercialStockRequestStatus.DELIVERED);
            case "CLOSED" -> statuses = EnumSet.of(CommercialStockRequestStatus.CANCELLED, CommercialStockRequestStatus.REFUSED);
            case "ALL" -> statuses = EnumSet.allOf(CommercialStockRequestStatus.class);
            default -> throw new CustomValidationException("Étape de demande inconnue : " + stage);
        }
        Page<CommercialStockRequest> page = requestRepository.searchByStage(statuses, effectiveAgency(agencyId), reserved, q, pageable);
        List<Long> ids = page.getContent().stream().map(CommercialStockRequest::getId).toList();
        Map<Long, CommercialStockRequest> withItems = ids.isEmpty() ? Map.of()
                : requestRepository.findWithItemsByIdIn(ids).stream()
                .collect(Collectors.toMap(CommercialStockRequest::getId, Function.identity()));
        Set<Long> prioritized = prioritizedRequests(ids);
        return page.map(r -> row(withItems.getOrDefault(r.getId(), r), prioritized.contains(r.getId())));
    }

    public Map<String, Long> counters(Long agencyId) {
        Long agency = effectiveAgency(agencyId);
        Map<String, Long> out = new LinkedHashMap<>();
        STAGES.forEach(st -> out.put(st, 0L));
        long validated = 0;
        for (Object[] row : requestRepository.countGroupedByStatus(agency)) {
            CommercialStockRequestStatus status = (CommercialStockRequestStatus) row[0];
            long count = ((Number) row[1]).longValue();
            switch (status) {
                case CREATED -> out.put("TO_VALIDATE", count);
                case VALIDATED -> validated = count;
                case PREPARED -> out.put("READY", count);
                case DELIVERED -> out.put("DELIVERED", count);
                case CANCELLED, REFUSED -> out.merge("CLOSED", count, Long::sum);
            }
        }
        long toPrepare = requestRepository.countValidatedWithReservation(agency);
        out.put("TO_PREPARE", toPrepare);
        out.put("BACKORDER", Math.max(0, validated - toPrepare));
        return out;
    }

    /** Indicateurs de service sur 30 jours : taux de service, délai validation → remise, reliquats ouverts. */
    public Map<String, Object> kpis(Long agencyId) {
        Long agency = effectiveAgency(agencyId);
        LocalDate since = LocalDate.now(ZoneOffset.UTC).minusDays(30);
        long delivered = nz(requestRepository.sumDeliveredSince(agency, since));
        long shortage = nz(requestRepository.sumOpenShortage(agency));
        List<Object[]> leads = requestRepository.leadTimesSince(agency, since);
        double avgLead = leads.stream()
                .mapToLong(p -> ChronoUnit.DAYS.between((LocalDate) p[0], (LocalDate) p[1]))
                .average().orElse(0);
        Map<String, Long> counters = counters(agencyId);
        Map<String, Object> kpis = new LinkedHashMap<>();
        kpis.put("serviceRate30d", delivered + shortage == 0 ? 100.0 : Math.round(delivered * 1000.0 / (delivered + shortage)) / 10.0);
        kpis.put("deliveredUnits30d", delivered);
        kpis.put("avgLeadTimeDays30d", Math.round(avgLead * 10) / 10.0);
        kpis.put("openBackorderUnits", shortage);
        kpis.put("openBackorderRequests", counters.get("BACKORDER"));
        kpis.put("toPrepare", counters.get("TO_PREPARE"));
        kpis.put("ready", counters.get("READY"));
        return kpis;
    }

    /** Bon de préparation : lignes triées par rayon, lots proposés dans l'ordre FIFO de l'agence. */
    public PreparationView preparation(Long id) {
        CommercialStockRequest r = load(id);
        Map<Long, Articles> articles = articles(r);
        Map<Long, WarehouseStockPosition> positions = positionRepository
                .findByAgencyIdAndArticleIdIn(r.getAgencyId(), articles.keySet()).stream()
                .collect(Collectors.toMap(WarehouseStockPosition::getArticleId, Function.identity(), (a, b) -> a));
        List<PreparationLine> lines = new ArrayList<>();
        for (CommercialStockRequestItem item : r.getItems()) {
            Articles a = articles.get(item.getArticleId());
            WarehouseStockPosition pos = positions.get(item.getArticleId());
            int toPick = item.getQuantityPrepared() != null ? item.getQuantityPrepared() : nz(item.getQuantityReserved());
            lines.add(new PreparationLine(item.getId(), item.getArticleId(), a != null ? a.getCode() : null,
                    item.getItemName() != null ? item.getItemName() : (a != null ? a.getCommercialName() : "Article #" + item.getArticleId()),
                    pos != null ? pos.getBinLocation() : null,
                    nz(item.getQuantityRequested()), nz(item.getQuantityReserved()), nz(item.getShortageQuantity()),
                    item.getQuantityPrepared(), item.getGapDecision(), item.getPreparationNote(),
                    proposeLots(item.getArticleId(), r.getAgencyId(), toPick)));
        }
        lines.sort(Comparator.comparing((PreparationLine l) -> l.binLocation() == null ? "~" : l.binLocation())
                .thenComparing(PreparationLine::articleName, Comparator.nullsLast(Comparator.naturalOrder())));
        return new PreparationView(row(r, !prioritizedRequests(List.of(r.getId())).isEmpty()), lines);
    }

    // ------------------------------------------------------------------ Actions

    /** Validation en lot : chaque demande dans sa propre transaction, un résultat par demande. */
    @Transactional(propagation = org.springframework.transaction.annotation.Propagation.NOT_SUPPORTED)
    public List<BulkResult> bulkValidate(List<Long> ids) {
        if (ids == null || ids.isEmpty()) {
            throw new CustomValidationException("Sélectionnez au moins une demande à valider.");
        }
        TransactionTemplate tx = new TransactionTemplate(transactionManager);
        tx.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
        List<BulkResult> results = new ArrayList<>();
        for (Long id : new LinkedHashSet<>(ids)) {
            try {
                String reference = tx.execute(status -> {
                    CommercialStockRequest r = load(id);
                    if (r.getStatus() != CommercialStockRequestStatus.CREATED) {
                        throw new CustomValidationException("Demande déjà traitée.");
                    }
                    LegacyStockRequestGateway gateway = gatewayFor(r);
                    if (gateway != null) {
                        gateway.validate(legacyId(r));
                    } else {
                        facade.validateRequest(id);
                    }
                    return r.getReference();
                });
                results.add(new BulkResult(id, reference, true, "Validée"));
            } catch (RuntimeException e) {
                String ref = requestRepository.findById(id).map(CommercialStockRequest::getReference).orElse("#" + id);
                results.add(new BulkResult(id, ref, false, e.getMessage()));
            }
        }
        return results;
    }

    /** Priorité d'un reliquat : ses réservations ouvertes sont servies avant les autres à la prochaine entrée. */
    @Transactional
    public BoardRow setPriority(Long id, boolean priority, String reason) {
        if (reason == null || reason.isBlank()) {
            throw new CustomValidationException("Un motif est obligatoire pour changer la priorité d'une demande.");
        }
        CommercialStockRequest r = load(id);
        List<WarehouseStockReservation> open = reservationRepository
                .findByReservationTypeAndReferenceId(WarehouseReservationType.COMMERCIAL_STOCK_REQUEST, r.getId()).stream()
                .filter(res -> OPEN_RESERVATIONS.contains(res.getStatus()))
                .toList();
        if (open.isEmpty()) {
            throw new CustomValidationException("Cette demande n'a aucune réservation ouverte à prioriser.");
        }
        for (WarehouseStockReservation res : open) {
            res.setPriorityRank(priority ? 1 : 0);
            res.setPriorityReason(reason.trim());
        }
        reservationRepository.saveAll(open);
        return row(r, priority);
    }

    /**
     * Saisie du prélevé, sans sortie de stock. Un prélevé inférieur au réservé exige une décision :
     * {@code BACKORDER} (l'écart reste en reliquat) ou {@code TARGETED_COUNT} (idem, plus un comptage ponctuel).
     */
    @Transactional
    public PreparationView prepare(Long id, List<PrepareLine> input) {
        CommercialStockRequest r = load(id);
        if (r.getStatus() != CommercialStockRequestStatus.VALIDATED && r.getStatus() != CommercialStockRequestStatus.PREPARED) {
            throw new CustomValidationException("Seule une demande validée peut être préparée.");
        }
        Map<Long, PrepareLine> byItem = new HashMap<>();
        if (input != null) {
            input.stream().filter(l -> l.itemId() != null).forEach(l -> byItem.put(l.itemId(), l));
        }
        String actor = currentUsername();
        Set<Long> countArticles = new HashSet<>();
        int total = 0;
        for (CommercialStockRequestItem item : r.getItems()) {
            PrepareLine line = byItem.get(item.getId());
            int reserved = nz(item.getQuantityReserved());
            int prepared = line != null && line.quantityPrepared() != null ? line.quantityPrepared() : reserved;
            if (prepared < 0 || prepared > reserved) {
                throw new CustomValidationException("« " + item.getItemName() + " » : le prélevé doit être compris entre 0 et "
                        + reserved + " (quantité réservée).");
            }
            String decision = null;
            if (prepared < reserved) {
                decision = line != null && line.gapDecision() != null ? line.gapDecision().trim().toUpperCase(Locale.ROOT) : null;
                if (decision == null || !GAP_DECISIONS.contains(decision)) {
                    throw new CustomValidationException("« " + item.getItemName()
                            + " » : indiquez la décision sur l'écart (reliquat ou comptage ciblé).");
                }
                if ("TARGETED_COUNT".equals(decision)) {
                    countArticles.add(item.getArticleId());
                }
            }
            item.setQuantityPrepared(prepared);
            item.setGapDecision(decision);
            item.setPreparationNote(line != null && line.note() != null && !line.note().isBlank() ? line.note().trim() : null);
            total += prepared;
        }
        if (total <= 0) {
            throw new CustomValidationException("Rien n'a été prélevé : la demande reste à préparer.");
        }
        r.setStatus(CommercialStockRequestStatus.PREPARED);
        r.setPreparedAt(LocalDateTime.now(ZoneOffset.UTC));
        r.setPreparedBy(actor);
        requestRepository.save(r);
        if (!countArticles.isEmpty()) {
            stockCountService.createCampaign(r.getAgencyId(), StockCountType.SPOT, LocalDate.now(ZoneOffset.UTC),
                    null, null, null, new ArrayList<>(countArticles),
                    "Comptage ciblé après la préparation de " + r.getReference(),
                    "Écart constaté au prélèvement", actor);
        }
        return preparation(id);
    }

    /**
     * Remise au commercial : sortie par le moteur de la seule quantité préparée (par le flux historique pour une
     * ancienne demande), puis enregistrement de la personne qui a reçu la marchandise.
     */
    @Transactional
    public BoardRow handOver(Long id, String receivedBy) {
        if (receivedBy == null || receivedBy.isBlank()) {
            throw new CustomValidationException("Indiquez la personne qui reçoit la marchandise.");
        }
        CommercialStockRequest r = load(id);
        if (r.getStatus() != CommercialStockRequestStatus.PREPARED) {
            throw new CustomValidationException("La demande doit être préparée avant la remise.");
        }
        LegacyStockRequestGateway gateway = gatewayFor(r);
        if (gateway != null) {
            gateway.deliver(legacyId(r));
        } else {
            facade.deliverRequest(id);
        }
        CommercialStockRequest delivered = requestRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Demande de stock introuvable : " + id));
        delivered.setHandedOverTo(receivedBy.trim());
        delivered.setHandedOverAt(LocalDateTime.now(ZoneOffset.UTC));
        requestRepository.save(delivered);
        return row(delivered, false);
    }

    // ------------------------------------------------------------------ Document

    /** Bon de préparation imprimable : sans prix, avec cases à cocher et lots proposés. */
    public StockDocument pickingList(Long id) {
        PreparationView view = preparation(id);
        BoardRow h = view.header();
        List<List<String>> rows = new ArrayList<>();
        int i = 1;
        int reserved = 0;
        for (PreparationLine l : view.lines()) {
            reserved += l.quantityReserved();
            String lots = l.lots().isEmpty() ? "—" : l.lots().stream()
                    .map(lot -> (lot.lotCode() != null ? lot.lotCode() : "Lot #" + lot.lotId()) + " × " + lot.quantityToPick())
                    .collect(Collectors.joining("\n"));
            rows.add(List.of(String.valueOf(i++), l.binLocation() != null ? l.binLocation() : "—",
                    l.articleCode() != null ? l.articleCode() : "—", l.articleName(), String.valueOf(l.quantityRequested()),
                    String.valueOf(l.quantityReserved()), lots, ""));
        }
        String agency = h.agencyId() == null ? "—"
                : agencyRepository.findById(h.agencyId()).map(a -> a.getName()).orElse("Agence #" + h.agencyId());
        return new StockDocument(
                "BP-" + h.reference(),
                "Bon de préparation",
                h.reference(),
                stageLabel(h.stage()),
                List.of(
                        new StockDocument.Card("Commercial", h.commercialUsername(), List.of(
                                h.activityType() == StockActivityType.TONTINE ? "Tontine" : "Crédit")),
                        new StockDocument.Card("Magasin", agency, List.of(
                                "Validée le " + (h.validationDate() != null ? h.validationDate().format(DateTimeFormatter.ofPattern("dd/MM/yyyy")) : "—"))),
                        new StockDocument.Card("Préparation", h.preparedBy() != null ? h.preparedBy() : "À préparer",
                                h.priority() ? List.of("Reliquat prioritaire") : List.of())),
                List.of(new StockDocument.Section("Articles à prélever (triés par rayon)",
                        List.of(StockDocument.Column.text("#"), StockDocument.Column.text("Rayon"), StockDocument.Column.text("Code"),
                                StockDocument.Column.text("Article"), StockDocument.Column.number("Demandé"),
                                StockDocument.Column.number("Réservé"), StockDocument.Column.text("Lots FIFO proposés"),
                                StockDocument.Column.handwritten("Prélevé")),
                        rows, "Aucune ligne sur cette demande.")),
                List.of(new StockDocument.Total("Quantité réservée à prélever", String.valueOf(reserved))),
                null,
                h.note(),
                List.of("Préparé par", "Contrôlé par", "Reçu par (commercial)"),
                LocalDateTime.now(ZoneId.of("Africa/Lome")).format(DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm")));
    }

    // ------------------------------------------------------------------ Outils

    private List<ProposedLot> proposeLots(Long articleId, Long agencyId, int quantity) {
        List<ProposedLot> out = new ArrayList<>();
        if (quantity <= 0 || agencyId == null) {
            return out;
        }
        int remaining = quantity;
        for (ArticleStockLot lot : lotRepository.findOpenLotsForArticleAndAgencyStrictOrderByFifo(articleId, agencyId, ArticleStockLotStatus.OPEN)) {
            if (remaining <= 0) {
                break;
            }
            int take = Math.min(remaining, nz(lot.getQuantityRemaining()));
            if (take <= 0) {
                continue;
            }
            out.add(new ProposedLot(lot.getId(), lot.getLotCode(), lot.getEntryDate(), nz(lot.getQuantityRemaining()), take));
            remaining -= take;
        }
        return out;
    }

    static String stage(CommercialStockRequest r) {
        return switch (r.getStatus()) {
            case CREATED -> "TO_VALIDATE";
            case VALIDATED -> r.getItems().stream().anyMatch(i -> nz(i.getQuantityReserved()) > 0) ? "TO_PREPARE" : "BACKORDER";
            case PREPARED -> "READY";
            case DELIVERED -> "DELIVERED";
            case CANCELLED, REFUSED -> "CLOSED";
        };
    }

    /** Couverture du stock réservé : complète, partielle ou nulle. */
    static String coverage(CommercialStockRequest r) {
        int requested = r.getItems().stream().mapToInt(i -> nz(i.getQuantityRequested())).sum();
        int reserved = r.getItems().stream().mapToInt(i -> nz(i.getQuantityReserved())).sum();
        if (requested > 0 && reserved >= requested) {
            return "COMPLETE";
        }
        return reserved > 0 ? "PARTIAL" : "NONE";
    }

    private static String stageLabel(String stage) {
        return switch (stage) {
            case "TO_VALIDATE" -> "À valider";
            case "TO_PREPARE" -> "À préparer";
            case "READY" -> "Prête à remettre";
            case "BACKORDER" -> "Reliquat";
            case "DELIVERED" -> "Remise";
            default -> "Clôturée";
        };
    }

    private BoardRow row(CommercialStockRequest r, boolean priority) {
        List<CommercialStockRequestItem> items = r.getItems();
        boolean anyPrepared = items.stream().anyMatch(i -> i.getQuantityPrepared() != null);
        return new BoardRow(r.getId(), r.getReference(), r.getAgencyId(), r.getCommercialUsername(), r.getActivityType(),
                r.getStatus(), stage(r), r.getRequestDate(), r.getValidationDate(), r.getDeliveryDate(), items.size(),
                items.stream().mapToInt(i -> nz(i.getQuantityRequested())).sum(),
                items.stream().mapToInt(i -> nz(i.getQuantityReserved())).sum(),
                anyPrepared ? items.stream().mapToInt(i -> nz(i.getQuantityPrepared())).sum() : null,
                items.stream().mapToInt(i -> nz(i.getShortageQuantity())).sum(),
                items.stream().mapToInt(i -> nz(i.getQuantityDelivered())).sum(),
                coverage(r), priority, isLegacy(r), r.getParentRequestId(), r.getPreparedBy(), r.getHandedOverTo(),
                r.getHandedOverAt(), r.getNote());
    }

    private Set<Long> prioritizedRequests(List<Long> ids) {
        Set<Long> out = new HashSet<>();
        for (Long id : ids) {
            boolean prioritized = reservationRepository
                    .findByReservationTypeAndReferenceId(WarehouseReservationType.COMMERCIAL_STOCK_REQUEST, id).stream()
                    .anyMatch(res -> OPEN_RESERVATIONS.contains(res.getStatus())
                            && res.getPriorityRank() != null && res.getPriorityRank() > 0);
            if (prioritized) {
                out.add(id);
            }
        }
        return out;
    }

    private CommercialStockRequest load(Long id) {
        CommercialStockRequest r = requestRepository.findByIdWithItems(id)
                .orElseThrow(() -> new ResourceNotFoundException("Demande de stock introuvable : " + id));
        Long ctx = AgencyContext.getCurrentAgencyId();
        if (ctx != null && r.getAgencyId() != null && !ctx.equals(r.getAgencyId())) {
            throw new ResourceNotFoundException("Demande introuvable pour votre agence.");
        }
        return r;
    }

    private static boolean isLegacy(CommercialStockRequest r) {
        return r.getLegacyCreditRequestId() != null || r.getLegacyTontineRequestId() != null;
    }

    private static Long legacyId(CommercialStockRequest r) {
        return r.getLegacyTontineRequestId() != null ? r.getLegacyTontineRequestId() : r.getLegacyCreditRequestId();
    }

    private LegacyStockRequestGateway gatewayFor(CommercialStockRequest r) {
        if (!isLegacy(r)) {
            return null;
        }
        StockActivityType type = r.getLegacyTontineRequestId() != null ? StockActivityType.TONTINE : StockActivityType.CREDIT;
        return gateways.orderedStream()
                .filter(g -> g.activityType() == type)
                .findFirst()
                .orElseThrow(() -> new IllegalStateException("Flux historique indisponible pour l'activité " + type));
    }

    private Map<Long, Articles> articles(CommercialStockRequest r) {
        Set<Long> ids = r.getItems().stream().map(CommercialStockRequestItem::getArticleId).collect(Collectors.toSet());
        return articlesRepository.findAllById(ids).stream().collect(Collectors.toMap(Articles::getId, Function.identity()));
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

    private static long nz(Long v) {
        return v != null ? v : 0L;
    }
}
