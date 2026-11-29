package com.optimize.elykia.inventory.web;

import com.optimize.common.entities.util.Response;
import com.optimize.common.entities.util.ResponseUtil;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.inventory.application.StockV2QueryService;
import com.optimize.elykia.inventory.application.WarehouseStockService;
import com.optimize.elykia.inventory.application.document.StockSheetWriter;
import com.optimize.elykia.inventory.domain.Articles;
import com.optimize.elykia.inventory.domain.WarehouseStockLedgerEntry;
import com.optimize.elykia.inventory.infrastructure.persistence.ArticlesRepository;
import com.optimize.elykia.organization.domain.Agency;
import com.optimize.elykia.inventory.domain.StockReasonCode;
import com.optimize.elykia.inventory.domain.StockSettings;
import com.optimize.elykia.inventory.domain.StockState;
import com.optimize.elykia.inventory.domain.Supplier;
import com.optimize.elykia.organization.infrastructure.persistence.AgencyRepository;
import com.optimize.elykia.shared.web.PageResponse;
import com.optimize.elykia.shared.web.SortWhitelist;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;
import org.springframework.data.domain.Sort;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.servlet.mvc.method.annotation.StreamingResponseBody;

import java.io.OutputStreamWriter;
import java.io.PrintWriter;
import java.nio.charset.StandardCharsets;
import java.time.LocalDate;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;

/**
 * Contrôleur v2 du stock magasin : positions paginées, fiche article, journal, réservations,
 * seuils, paramètres, motifs et fournisseurs (§10.4, §10.6).
 */
@RestController
@RequestMapping("api/v2/stock")
@SecurityRequirement(name = "bearerAuth")
@RequiredArgsConstructor
@Tag(name = "API Stock Magasin v2")
@CrossOrigin
public class StockV2Controller {

    private static final SortWhitelist POSITION_SORT = SortWhitelist.mapped(Map.of(
            "articleId", "articleId",
            "onHand", "onHandQuantity",
            "reserved", "reservedQuantity",
            "inTransit", "inTransitQuantity",
            "quarantine", "quarantineQuantity",
            "coverageDays", "coverageDays",
            "stockState", "stockState",
            "binLocation", "binLocation",
            "updatedAt", "updatedAt"));

    private static final SortWhitelist LEDGER_SORT = SortWhitelist.of(
            "occurredAt", "operationDate", "movementType", "quantityDelta", "id");

    private static final SortWhitelist SUPPLIER_SORT = SortWhitelist.of(
            "name", "code", "defaultLeadTimeDays", "active");

    private final StockV2QueryService queryService;
    private final WarehouseStockService warehouseStockService;
    private final AgencyRepository agencyRepository;
    private final UserService userService;
    private final ArticlesRepository articlesRepository;

    private String currentUsername() {
        return userService.getCurrentUser() != null ? userService.getCurrentUser().getUsername() : "SYSTEM";
    }

    @GetMapping("/positions")
    @PreAuthorize("hasAnyAuthority('ROLE_STOREKEEPER','ROLE_STOREKEEPER_MANAGER','ROLE_REPORT','ROLE_ADMIN')")
    @Operation(summary = "Liste paginée des positions magasin par agence")
    public ResponseEntity<Response> positions(
            @RequestParam(required = false) Long agencyId,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) StockState state,
            @RequestParam(required = false) Long articleTypeId,
            @RequestParam(required = false) String bin,
            @PageableDefault(size = 20, sort = "articleId") Pageable pageable) {
        Pageable safe = POSITION_SORT.apply(pageable);
        return ResponseEntity.ok(ResponseUtil.successResponse(
                PageResponse.of(queryService.searchPositions(agencyId, q, state, articleTypeId, bin, safe))));
    }

    @GetMapping("/positions/summary")
    @PreAuthorize("hasAnyAuthority('ROLE_STOREKEEPER','ROLE_STOREKEEPER_MANAGER','ROLE_REPORT','ROLE_ADMIN')")
    @Operation(summary = "Compteurs par état et totaux des positions magasin")
    public ResponseEntity<Response> positionsSummary(
            @RequestParam(required = false) Long agencyId,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) Long articleTypeId,
            @RequestParam(required = false) String bin) {
        return ResponseEntity.ok(ResponseUtil.successResponse(
                queryService.summarizePositions(agencyId, q, articleTypeId, bin)));
    }

    @GetMapping("/positions/{articleId}")
    @PreAuthorize("hasAnyAuthority('ROLE_STOREKEEPER','ROLE_STOREKEEPER_MANAGER','ROLE_REPORT','ROLE_ADMIN')")
    @Operation(summary = "Panneau détail position + lots ouverts pour un article")
    public ResponseEntity<Response> positionDetail(
            @PathVariable Long articleId,
            @RequestParam(required = false) Long agencyId) {
        return ResponseEntity.ok(ResponseUtil.successResponse(queryService.getArticleStockDetail(articleId, agencyId)));
    }

    @GetMapping("/positions/export")
    @PreAuthorize("hasAnyAuthority('ROLE_STOREKEEPER','ROLE_STOREKEEPER_MANAGER','ROLE_REPORT','ROLE_ADMIN')")
    @Operation(summary = "Export en flux des positions magasin (format=csv par défaut, ou xlsx)")
    public ResponseEntity<StreamingResponseBody> exportPositions(
            @RequestParam(required = false) Long agencyId,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) StockState state,
            @RequestParam(required = false) Long articleTypeId,
            @RequestParam(required = false) String bin,
            @RequestParam(defaultValue = "csv") String format) {
        if ("xlsx".equalsIgnoreCase(format)) {
            return exportPositionsXlsx(agencyId, q, state, articleTypeId, bin);
        }
        StreamingResponseBody body = out -> {
            try (PrintWriter w = new PrintWriter(new OutputStreamWriter(out, StandardCharsets.UTF_8))) {
                w.println("ArticleId;Code;Article;EnStock;Reserve;Disponible;EnTransit;Quarantaine;ValeurFIFO;Etat;Rayon");
                int pageIdx = 0;
                Page<StockV2QueryService.PositionRowDto> page;
                do {
                    page = queryService.searchPositions(agencyId, q, state, articleTypeId, bin,
                            PageRequest.of(pageIdx++, 100, Sort.by("articleId")));
                    for (var r : page.getContent()) {
                        w.printf("%d;%s;%s;%d;%d;%d;%d;%d;%.2f;%s;%s%n",
                                r.articleId(), safeCsv(r.articleCode()), safeCsv(r.articleName()),
                                r.onHand(), r.reserved(), r.available(), r.inTransit(), r.quarantine(),
                                r.fifoValue(), safeCsv(r.stockState()), safeCsv(r.binLocation()));
                    }
                    w.flush();
                } while (page.hasNext() && pageIdx < 100);
            }
        };
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"stock-magasin.csv\"")
                .contentType(MediaType.parseMediaType("text/csv; charset=UTF-8"))
                .body(body);
    }

    @GetMapping("/articles/{id}/stock")
    @PreAuthorize("hasAnyAuthority('ROLE_STOREKEEPER','ROLE_STOREKEEPER_MANAGER','ROLE_REPORT','ROLE_ADMIN')")
    public ResponseEntity<Response> articleStock(@PathVariable Long id, @RequestParam(required = false) Long agencyId) {
        return ResponseEntity.ok(ResponseUtil.successResponse(queryService.getArticleStockDetail(id, agencyId)));
    }

    @GetMapping("/articles/{id}/positions")
    @PreAuthorize("hasAnyAuthority('ROLE_STOREKEEPER','ROLE_STOREKEEPER_MANAGER','ROLE_REPORT','ROLE_ADMIN')")
    public ResponseEntity<Response> articlePositions(@PathVariable Long id) {
        return ResponseEntity.ok(ResponseUtil.successResponse(queryService.getArticlePositionsAcrossAgencies(id)));
    }

    @GetMapping("/articles/{id}/lots")
    @PreAuthorize("hasAnyAuthority('ROLE_STOREKEEPER','ROLE_STOREKEEPER_MANAGER','ROLE_REPORT','ROLE_ADMIN')")
    public ResponseEntity<Response> articleLots(
            @PathVariable Long id,
            @RequestParam(required = false) Long agencyId,
            @PageableDefault(size = 20) Pageable pageable) {
        int size = Math.min(Math.max(pageable.getPageSize(), 1), SortWhitelist.MAX_PAGE_SIZE);
        Pageable safe = PageRequest.of(Math.max(0, pageable.getPageNumber()), size);
        return ResponseEntity.ok(ResponseUtil.successResponse(
                PageResponse.of(queryService.searchArticleLots(id, agencyId, safe))));
    }

    @GetMapping("/reservations")
    @PreAuthorize("hasAnyAuthority('ROLE_STOREKEEPER','ROLE_STOREKEEPER_MANAGER','ROLE_REPORT','ROLE_ADMIN')")
    public ResponseEntity<Response> reservations(
            @RequestParam(required = false) Long agencyId,
            @RequestParam(required = false) Long articleId,
            @PageableDefault(size = 20, sort = "createdAt", direction = Sort.Direction.ASC) Pageable pageable) {
        Pageable safe = RESERVATION_SORT.apply(pageable);
        return ResponseEntity.ok(ResponseUtil.successResponse(
                PageResponse.of(warehouseStockService.searchOpenReservations(agencyId, articleId, safe))));
    }

    private static final SortWhitelist RESERVATION_SORT =
            SortWhitelist.of("createdAt", "priorityRank", "quantityRequested", "shortageQuantity");

    @PatchMapping("/reservations/{id}/priority")
    @PreAuthorize("hasAnyAuthority('ROLE_STOREKEEPER_MANAGER','ROLE_ADMIN')")
    public ResponseEntity<Response> updateReservationPriority(
            @PathVariable Long id,
            @RequestBody Map<String, Object> body) {
        int rank = body.get("rank") != null ? ((Number) body.get("rank")).intValue() : 0;
        String reason = body.get("reason") != null ? body.get("reason").toString() : null;
        return ResponseEntity.ok(ResponseUtil.successResponse(
                queryService.updateReservationPriority(id, rank, reason)));
    }

    @GetMapping("/ledger")
    @PreAuthorize("hasAnyAuthority('ROLE_STOREKEEPER','ROLE_STOREKEEPER_MANAGER','ROLE_REPORT','ROLE_ADMIN')")
    @Operation(summary = "Journal paginé des mouvements magasin (grand livre unique)")
    public ResponseEntity<Response> ledger(
            @RequestParam(required = false) Long agencyId,
            @RequestParam(required = false) Long articleId,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String movementType,
            @RequestParam(required = false) String documentType,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @PageableDefault(size = 20, sort = "occurredAt", direction = Sort.Direction.DESC) Pageable pageable) {
        Pageable safe = LEDGER_SORT.apply(pageable);
        return ResponseEntity.ok(ResponseUtil.successResponse(
                PageResponse.of(queryService.searchLedgerV2(agencyId, articleId, q, movementType, documentType, from, to, safe))));
    }

    @GetMapping("/ledger/summary")
    @PreAuthorize("hasAnyAuthority('ROLE_STOREKEEPER','ROLE_STOREKEEPER_MANAGER','ROLE_REPORT','ROLE_ADMIN')")
    public ResponseEntity<Response> ledgerSummary(
            @RequestParam(required = false) Long agencyId,
            @RequestParam(required = false) Long articleId,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String movementType,
            @RequestParam(required = false) String documentType,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return ResponseEntity.ok(ResponseUtil.successResponse(
                queryService.summarizeLedgerV2(agencyId, articleId, q, movementType, documentType, from, to)));
    }

    private ResponseEntity<StreamingResponseBody> exportPositionsXlsx(
            Long agencyId, String q, StockState state, Long articleTypeId, String bin) {
        Map<Long, String> agencies = agencyNames();
        StreamingResponseBody body = out -> {
            try (StockSheetWriter w = new StockSheetWriter("Stock magasin", List.of(
                    "Agence", "Code", "Article", "Type", "En stock", "Réservé", "Disponible", "En transit", "Quarantaine",
                    "Commandé en cours", "Seuil mini", "Seuil maxi", "Couverture (jours)", "Valeur FIFO (FCFA)", "État", "Rayon", "Gelé"))) {
                w.columnWidth(2, 40);
                int pageIdx = 0;
                Page<StockV2QueryService.PositionRowDto> page;
                do {
                    page = queryService.searchPositions(agencyId, q, state, articleTypeId, bin,
                            PageRequest.of(pageIdx++, 500, Sort.by("articleId")));
                    for (var r : page.getContent()) {
                        w.row(agencies.getOrDefault(r.agencyId(), String.valueOf(r.agencyId())), r.articleCode(), r.articleName(),
                                r.articleType(), r.onHand(), r.reserved(), r.available(), r.inTransit(), r.quarantine(),
                                r.pendingOrdered(), r.minQuantity(), r.maxQuantity(), r.coverageDays(), r.fifoValue(),
                                stateLabel(r.stockState()), r.binLocation(), r.frozen());
                    }
                } while (page.hasNext());
                w.write(out);
            }
        };
        return xlsxStream(body, "stock-magasin.xlsx");
    }

    @GetMapping("/ledger/export")
    @PreAuthorize("hasAnyAuthority('ROLE_STOREKEEPER','ROLE_STOREKEEPER_MANAGER','ROLE_REPORT','ROLE_ADMIN')")
    public ResponseEntity<StreamingResponseBody> exportLedger(
            @RequestParam(required = false) Long agencyId,
            @RequestParam(required = false) Long articleId,
            @RequestParam(required = false) String q,
            @RequestParam(required = false) String movementType,
            @RequestParam(required = false) String documentType,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to,
            @RequestParam(defaultValue = "csv") String format) {
        if ("xlsx".equalsIgnoreCase(format)) {
            return exportLedgerXlsx(agencyId, articleId, q, movementType, documentType, from, to);
        }
        StreamingResponseBody body = out -> {
            try (PrintWriter w = new PrintWriter(new OutputStreamWriter(out, StandardCharsets.UTF_8))) {
                w.println("Date;Agence;ArticleId;Type;Delta;Avant;Apres;CoutUnitaire;Document;Reference;Auteur;Motif");
                int pageIdx = 0;
                Page<com.optimize.elykia.inventory.domain.WarehouseStockLedgerEntry> page;
                do {
                    page = queryService.searchLedgerV2(agencyId, articleId, q, movementType, documentType, from, to,
                            PageRequest.of(pageIdx++, 100, Sort.by(Sort.Direction.DESC, "occurredAt")));
                    for (var e : page.getContent()) {
                        w.printf("%s;%d;%d;%s;%d;%d;%d;%s;%s;%s;%s;%s%n",
                                e.getOccurredAt(), e.getAgencyId(), e.getArticleId(),
                                safeCsv(e.getMovementType()), e.getQuantityDelta(),
                                e.getOnHandBefore(), e.getOnHandAfter(),
                                e.getUnitCost() != null ? String.format("%.2f", e.getUnitCost()) : "",
                                safeCsv(e.getDocumentType() != null ? e.getDocumentType() : e.getReferenceType()),
                                safeCsv(e.getReferenceCode()), safeCsv(e.getPerformedBy()), safeCsv(e.getReason()));
                    }
                    w.flush();
                } while (page.hasNext() && pageIdx < 100);
            }
        };
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=\"journal-stock.csv\"")
                .contentType(MediaType.parseMediaType("text/csv; charset=UTF-8"))
                .body(body);
    }

    @GetMapping("/positions/thresholds")
    @PreAuthorize("hasAnyAuthority('ROLE_STOCK_SETTINGS','ROLE_STOREKEEPER_MANAGER','ROLE_REPORT','ROLE_ADMIN')")
    public ResponseEntity<Response> thresholds(
            @RequestParam(required = false) Long agencyId,
            @RequestParam(required = false) String q,
            @PageableDefault(size = 20, sort = "articleId") Pageable pageable) {
        Pageable safe = POSITION_SORT.apply(pageable);
        return ResponseEntity.ok(ResponseUtil.successResponse(
                PageResponse.of(queryService.searchPositions(agencyId, q, null, null, null, safe))));
    }

    @PutMapping("/positions/thresholds")
    @PreAuthorize("hasAnyAuthority('ROLE_STOCK_SETTINGS','ROLE_ADMIN')")
    public ResponseEntity<Response> updateThresholds(
            @RequestParam(required = false) Long agencyId,
            @RequestBody Map<String, Object> body) {
        @SuppressWarnings("unchecked")
        List<Map<String, Object>> rows = (List<Map<String, Object>>) body.getOrDefault("rows", List.of());
        return ResponseEntity.ok(ResponseUtil.successResponse(queryService.updateThresholds(agencyId, rows)));
    }

    @GetMapping("/settings")
    @PreAuthorize("hasAnyAuthority('ROLE_STOREKEEPER','ROLE_STOREKEEPER_MANAGER','ROLE_REPORT','ROLE_ADMIN','ROLE_STOCK_SETTINGS')")
    public ResponseEntity<Response> getSettings(@RequestParam(required = false) Long agencyId) {
        return ResponseEntity.ok(ResponseUtil.successResponse(queryService.getSettings(agencyId)));
    }

    @PutMapping("/settings")
    @PreAuthorize("hasAnyAuthority('ROLE_STOCK_SETTINGS','ROLE_ADMIN')")
    public ResponseEntity<Response> saveSettings(
            @RequestParam(required = false) Long agencyId,
            @RequestBody StockSettings payload) {
        return ResponseEntity.ok(ResponseUtil.successResponse(
                queryService.saveSettings(agencyId, payload, currentUsername())));
    }

    @GetMapping("/reason-codes")
    @PreAuthorize("hasAnyAuthority('ROLE_STOREKEEPER','ROLE_STOREKEEPER_MANAGER','ROLE_REPORT','ROLE_ADMIN')")
    public ResponseEntity<Response> reasonCodes(@RequestParam(defaultValue = "false") boolean activeOnly) {
        return ResponseEntity.ok(ResponseUtil.successResponse(queryService.listReasonCodes(activeOnly)));
    }

    @PostMapping("/reason-codes")
    @PreAuthorize("hasAnyAuthority('ROLE_STOCK_SETTINGS','ROLE_ADMIN')")
    public ResponseEntity<Response> createReasonCode(@RequestBody StockReasonCode payload) {
        return ResponseEntity.ok(ResponseUtil.successResponse(queryService.saveReasonCode(payload)));
    }

    @PutMapping("/reason-codes")
    @PreAuthorize("hasAnyAuthority('ROLE_STOCK_SETTINGS','ROLE_ADMIN')")
    public ResponseEntity<Response> updateReasonCode(@RequestBody StockReasonCode payload) {
        return ResponseEntity.ok(ResponseUtil.successResponse(queryService.saveReasonCode(payload)));
    }

    @GetMapping("/suppliers")
    @PreAuthorize("hasAnyAuthority('ROLE_STOREKEEPER','ROLE_STOREKEEPER_MANAGER','ROLE_REPORT','ROLE_ADMIN','ROLE_PURCHASE_ORDER')")
    public ResponseEntity<Response> suppliers(
            @RequestParam(required = false) String q,
            @RequestParam(defaultValue = "false") boolean activeOnly,
            @PageableDefault(size = 20, sort = "name") Pageable pageable) {
        Pageable safe = SUPPLIER_SORT.apply(pageable);
        return ResponseEntity.ok(ResponseUtil.successResponse(
                PageResponse.of(queryService.searchSuppliers(q, activeOnly, safe))));
    }

    @PostMapping("/suppliers")
    @PreAuthorize("hasAnyAuthority('ROLE_STOCK_SETTINGS','ROLE_PURCHASE_ORDER','ROLE_ADMIN')")
    public ResponseEntity<Response> createSupplier(@RequestBody Supplier payload) {
        return ResponseEntity.ok(ResponseUtil.successResponse(queryService.saveSupplier(payload, currentUsername())));
    }

    @PutMapping("/suppliers")
    @PreAuthorize("hasAnyAuthority('ROLE_STOCK_SETTINGS','ROLE_PURCHASE_ORDER','ROLE_ADMIN')")
    public ResponseEntity<Response> updateSupplier(@RequestBody Supplier payload) {
        return ResponseEntity.ok(ResponseUtil.successResponse(queryService.saveSupplier(payload, currentUsername())));
    }

    @GetMapping("/agencies")
    @Operation(summary = "Agences actives (listes de choix des écrans du stock)")
    public ResponseEntity<Response> agencies() {
        List<Map<String, Object>> rows = agencyRepository.findAll().stream()
                .filter(a -> a.isActive())
                .map(a -> {
                    Map<String, Object> m = new LinkedHashMap<>();
                    m.put("id", a.getId());
                    m.put("code", a.getCode());
                    m.put("name", a.getName());
                    return m;
                })
                .toList();
        return ResponseEntity.ok(ResponseUtil.successResponse(rows));
    }

    @GetMapping("/dashboard/agencies")
    @PreAuthorize("hasAnyAuthority('ROLE_STOREKEEPER_MANAGER','ROLE_REPORT','ROLE_ADMIN')")
    @Operation(summary = "Comparaison du stock par agence (tableau de bord gestionnaire)")
    public ResponseEntity<Response> dashboardAgencies() {
        List<Map<String, Object>> rows = agencyRepository.findAll().stream().map(ag -> {
            StockV2QueryService.PositionsSummaryDto sum = queryService.summarizePositions(ag.getId(), null, null, null);
            Map<String, Object> m = new LinkedHashMap<>();
            m.put("agencyId", ag.getId());
            m.put("agencyCode", ag.getCode());
            m.put("agencyName", ag.getName());
            m.put("totalArticles", sum.totalArticles());
            m.put("totalOnHand", sum.totalOnHand());
            m.put("totalAvailable", sum.totalAvailable());
            m.put("outOfStockCount", sum.outOfStockCount());
            m.put("reorderCount", sum.reorderCount());
            return m;
        }).toList();
        return ResponseEntity.ok(ResponseUtil.successResponse(rows));
    }

    private ResponseEntity<StreamingResponseBody> exportLedgerXlsx(Long agencyId, Long articleId, String q, String movementType,
                                                                   String documentType, LocalDate from, LocalDate to) {
        Map<Long, String> agencies = agencyNames();
        StreamingResponseBody body = out -> {
            try (StockSheetWriter w = new StockSheetWriter("Journal du stock", List.of(
                    "Date", "Agence", "Code", "Article", "Mouvement", "Quantité", "Avant", "Après", "Coût unitaire (FCFA)",
                    "Valeur (FCFA)", "Document", "Référence", "Bénéficiaire", "Motif", "Auteur"))) {
                w.columnWidth(3, 40);
                int pageIdx = 0;
                Page<WarehouseStockLedgerEntry> page;
                do {
                    page = queryService.searchLedgerV2(agencyId, articleId, q, movementType, documentType, from, to,
                            PageRequest.of(pageIdx++, 500, Sort.by(Sort.Direction.DESC, "occurredAt")));
                    Map<Long, Articles> articles = new HashMap<>();
                    articlesRepository.findAllById(page.getContent().stream()
                                    .map(WarehouseStockLedgerEntry::getArticleId)
                                    .filter(Objects::nonNull).distinct().toList())
                            .forEach(a -> articles.put(a.getId(), a));
                    for (var e : page.getContent()) {
                        Articles a = articles.get(e.getArticleId());
                        w.row(e.getOccurredAt(), agencies.getOrDefault(e.getAgencyId(), String.valueOf(e.getAgencyId())),
                                a != null ? a.getCode() : null,
                                a != null ? a.getCommercialName() : "Article #" + e.getArticleId(),
                                e.getMovementType(), e.getQuantityDelta(), e.getOnHandBefore(), e.getOnHandAfter(),
                                e.getUnitCost(), e.getTotalCost(),
                                e.getDocumentType() != null ? e.getDocumentType() : e.getReferenceType(),
                                e.getReferenceCode(), e.getBeneficiary(), e.getReason(), e.getPerformedBy());
                    }
                } while (page.hasNext());
                w.write(out);
            }
        };
        return xlsxStream(body, "journal-stock.xlsx");
    }

    private Map<Long, String> agencyNames() {
        Map<Long, String> names = new HashMap<>();
        for (Agency a : agencyRepository.findAll()) {
            names.put(a.getId(), a.getName());
        }
        return names;
    }

    private static ResponseEntity<StreamingResponseBody> xlsxStream(StreamingResponseBody body, String filename) {
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, StockFileResponses.attachment(filename))
                .header(HttpHeaders.ACCESS_CONTROL_EXPOSE_HEADERS, HttpHeaders.CONTENT_DISPOSITION)
                .contentType(StockFileResponses.XLSX)
                .body(body);
    }

    private static String stateLabel(String state) {
        if (state == null) {
            return null;
        }
        return switch (state) {
            case "OUT_OF_STOCK" -> "Rupture";
            case "REORDER" -> "À commander";
            case "RESERVED" -> "Tout réservé";
            case "OVERSTOCK" -> "Surstock";
            case "DORMANT" -> "Dormant";
            case "FROZEN" -> "Gelé (inventaire)";
            case "NORMAL" -> "Normal";
            default -> state;
        };
    }

    private static String safeCsv(String value) {
        if (value == null) return "";
        return value.replace(";", ",").replace("\n", " ").replace("\r", " ");
    }
}
