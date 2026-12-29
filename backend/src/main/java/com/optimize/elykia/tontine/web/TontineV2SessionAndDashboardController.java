package com.optimize.elykia.tontine.web;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.securities.security.agency.AgencyContext;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.shared.security.UserPermissionConstant;
import com.optimize.elykia.shared.web.PageResponse;
import com.optimize.elykia.shared.web.SortWhitelist;
import com.optimize.elykia.tontine.application.*;
import com.optimize.elykia.tontine.domain.*;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineArticlePriceRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineSessionRepository;
import com.optimize.elykia.tontine.web.dto.CreateTontineSessionDto;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

/**
 * API v2 du module Tontine : tableau de bord de pilotage (§7), sessions paginées,
 * clôture et préparation (§5.7), prolongation, réouverture motivée, paramètres, grille tarifaire
 * et double validation des outils d'administration.
 */
@RestController
@RequestMapping("/api/v2/tontine")
@RequiredArgsConstructor
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "Tontine v2 — Pilotage, sessions, clôture et paramètres")
@CrossOrigin
public class TontineV2SessionAndDashboardController {

    private static final SortWhitelist SESSION_SORT = SortWhitelist.of("year", "startDate", "endDate", "status", "name", "id");
    private static final SortWhitelist APPROVAL_SORT = SortWhitelist.of("requestedAt", "status", "id");

    private final TontineDashboardV2Service dashboardService;
    private final TontineSessionRepository sessionRepository;
    private final TontineService tontineService;
    private final TontineSessionClosureService closureService;
    private final TontineSettings settings;
    private final TontineAdminToolApprovalService adminToolApprovalService;
    private final TontineArticlePriceRepository articlePriceRepository;
    private final TontinePriceGridService priceGridService;
    private final UserService userService;
    private final Clock clock;

    @GetMapping("/dashboard")
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.CONSULT_TONTINE + "', '" + UserPermissionConstant.EDIT_TONTINE + "', '" + UserPermissionConstant.TONTINE_COLLECT + "', '" + UserPermissionConstant.ADMIN + "')")
    @Operation(summary = "Tableau de bord de pilotage Tontine (§7) par agence et par session")
    public ResponseEntity<TontineDashboardV2Service.TontineDashboardView> dashboard(
            @RequestParam(required = false) Long sessionId,
            @RequestParam(defaultValue = "MONTH") String period) {
        return ResponseEntity.ok(dashboardService.getDashboard(sessionId, period));
    }

    @GetMapping("/sessions")
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.CONSULT_TONTINE + "', '" + UserPermissionConstant.EDIT_TONTINE + "', '" + UserPermissionConstant.TONTINE_COLLECT + "', '" + UserPermissionConstant.ADMIN + "')")
    @Operation(summary = "Liste paginée des sessions de tontine de l'agence")
    public ResponseEntity<PageResponse<SessionRowView>> listSessions(
            @RequestParam(required = false) TontineSessionStatus status,
            @RequestParam(required = false) TontineSessionKind kind,
            @RequestParam(required = false) Integer year,
            Pageable pageable) {
        Long agencyId = AgencyContext.getCurrentAgencyId();
        Pageable safe = SESSION_SORT.apply(pageable);
        Page<SessionRowView> page = sessionRepository.search(agencyId, status, kind, year, safe)
                .map(SessionRowView::from);
        return ResponseEntity.ok(PageResponse.of(page));
    }

    @PostMapping("/sessions")
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.TONTINE_SESSION_MANAGE + "', '" + UserPermissionConstant.ADMIN + "')")
    @Operation(summary = "Créer une session extraordinaire pour l'agence")
    public ResponseEntity<SessionRowView> createSession(@RequestBody @Valid CreateTontineSessionDto dto) {
        TontineSession created = tontineService.createExtraSession(dto);
        return ResponseEntity.status(HttpStatus.CREATED).body(SessionRowView.from(created));
    }

    @PutMapping("/sessions/{id}")
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.TONTINE_SESSION_MANAGE + "', '" + UserPermissionConstant.ADMIN + "')")
    @Operation(summary = "Modifier une session ouverte, y compris les droits d'entrée")
    public ResponseEntity<SessionRowView> updateSession(
            @PathVariable Long id,
            @RequestBody @Valid com.optimize.elykia.tontine.web.dto.TontineSessionUpdateDto dto) {
        return ResponseEntity.ok(SessionRowView.from(tontineService.updateSession(id, dto)));
    }

    @GetMapping("/sessions/{id}/close-checks")
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.CONSULT_TONTINE + "', '" + UserPermissionConstant.TONTINE_SESSION_CLOSE + "', '" + UserPermissionConstant.TONTINE_SESSION_MANAGE + "', '" + UserPermissionConstant.ADMIN + "')")
    @Operation(summary = "Préparation de clôture de session en lecture seule (7 points de contrôle)")
    public ResponseEntity<TontineSessionClosureService.SessionClosureCheckReport> getCloseChecks(@PathVariable Long id) {
        return ResponseEntity.ok(closureService.computeChecks(id));
    }

    @PostMapping("/sessions/{id}/close-checks")
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.CONSULT_TONTINE + "', '" + UserPermissionConstant.TONTINE_SESSION_CLOSE + "', '" + UserPermissionConstant.TONTINE_SESSION_MANAGE + "', '" + UserPermissionConstant.ADMIN + "')")
    @Operation(summary = "Calculer les contrôles de clôture de la session")
    public ResponseEntity<TontineSessionClosureService.SessionClosureCheckReport> computeCloseChecks(@PathVariable Long id) {
        return ResponseEntity.ok(closureService.computeChecks(id));
    }

    @PostMapping("/sessions/{id}/close")
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.TONTINE_SESSION_CLOSE + "', '" + UserPermissionConstant.ADMIN + "')")
    @Operation(summary = "Clôturer la collecte d'une session (trace complète dans tontine_session_closure)")
    public ResponseEntity<TontineSessionClosure> closeSession(
            @PathVariable Long id,
            @RequestBody(required = false) ReasonRequest body) {
        return ResponseEntity.ok(closureService.closeSession(id, false, body != null ? body.reason() : null));
    }

    @PostMapping("/sessions/{id}/extend")
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.TONTINE_SESSION_MANAGE + "', '" + UserPermissionConstant.ADMIN + "')")
    @Operation(summary = "Prolonger la date de fin de collecte d'une session ouverte (motif obligatoire)")
    public ResponseEntity<SessionRowView> extendSession(
            @PathVariable Long id,
            @RequestBody @Valid ExtendSessionRequest body) {
        return ResponseEntity.ok(SessionRowView.from(closureService.extendSession(id, body.newEndDate(), body.reason())));
    }

    @PostMapping("/sessions/{id}/reopen")
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.TONTINE_SESSION_REOPEN + "', '" + UserPermissionConstant.ADMIN + "')")
    @Operation(summary = "Rouvrir une session clôturée (ADM uniquement, motif obligatoire)")
    public ResponseEntity<SessionRowView> reopenSession(
            @PathVariable Long id,
            @RequestBody @Valid ReopenSessionRequest body) {
        return ResponseEntity.ok(SessionRowView.from(
                closureService.reopenSession(id, body.reason(), Boolean.TRUE.equals(body.confirmAfterDeliveries()))));
    }

    @GetMapping("/sessions/{id}/closure-history")
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.CONSULT_TONTINE + "', '" + UserPermissionConstant.TONTINE_SESSION_CLOSE + "', '" + UserPermissionConstant.ADMIN + "')")
    @Operation(summary = "Historique des événements de clôture / prolongation / réouverture d'une session")
    public ResponseEntity<List<TontineSessionClosure>> closureHistory(@PathVariable Long id) {
        return ResponseEntity.ok(closureService.history(id));
    }

    @GetMapping("/sessions/{id}/closure-sheet/pdf")
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.CONSULT_TONTINE + "', '" + UserPermissionConstant.TONTINE_SESSION_CLOSE + "', '" + UserPermissionConstant.ADMIN + "')")
    @Operation(summary = "Télécharger la fiche de clôture PDF de la session")
    public ResponseEntity<byte[]> closureSheetPdf(@PathVariable Long id) {
        byte[] pdf = closureService.generateClosureSheetPdf(id);
        return ResponseEntity.ok()
                .header(HttpHeaders.CONTENT_DISPOSITION, "attachment; filename=fiche-cloture-tontine-" + id + ".pdf")
                .contentType(MediaType.APPLICATION_PDF)
                .body(pdf);
    }

    @GetMapping("/settings")
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.CONSULT_TONTINE + "', '" + UserPermissionConstant.TONTINE_SETTINGS + "', '" + UserPermissionConstant.ADMIN + "')")
    @Operation(summary = "Lire les paramètres métier du module Tontine")
    public ResponseEntity<TontineSettings.TontineSettingsSnapshot> getSettings() {
        return ResponseEntity.ok(settings.snapshot());
    }

    @PutMapping("/settings")
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.TONTINE_SETTINGS + "', '" + UserPermissionConstant.ADMIN + "')")
    @Operation(summary = "Mettre à jour les paramètres métier du module Tontine")
    public ResponseEntity<TontineSettings.TontineSettingsSnapshot> updateSettings(
            @RequestBody UpdateSettingsRequest body) {
        return ResponseEntity.ok(settings.update(
                body.orderAutoValidation(),
                body.catchupMaxDays(),
                body.dormantDays(),
                body.collectionMaxFactor(),
                body.autoCloseEnabled()));
    }

    @GetMapping("/pricing")
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.CONSULT_TONTINE + "', '" + UserPermissionConstant.TONTINE_SETTINGS + "', '" + UserPermissionConstant.ADMIN + "')")
    @Operation(summary = "Lister la grille tarifaire spécifique tontine (distincte du crédit)")
    public ResponseEntity<List<TontineArticlePrice>> listPricing() {
        return ResponseEntity.ok(priceGridService.listApplicablePrices(AgencyContext.getCurrentAgencyId()));
    }

    @PostMapping("/pricing")
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.TONTINE_SETTINGS + "', '" + UserPermissionConstant.ADMIN + "')")
    @Operation(summary = "Définir ou mettre à jour le prix tontine d'un article")
    public ResponseEntity<TontineArticlePrice> savePricing(@RequestBody @Valid SaveTontinePriceRequest body) {
        if (!TontineMoney.isPositive(body.unitPrice())) {
            throw new CustomValidationException("Le prix unitaire tontine doit être strictement positif.");
        }
        Long agencyId = AgencyContext.getCurrentAgencyId();
        TontineArticlePrice price = new TontineArticlePrice();
        price.setAgencyId(agencyId);
        price.setArticleId(body.articleId());
        price.setUnitPrice(TontineMoney.of(body.unitPrice()));
        price.setPackMode(body.packMode());
        price.setPackLabel(body.packLabel());
        price.setUnitsPerPack(body.unitsPerPack());
        price.setPackPrice(body.packPrice() != null ? TontineMoney.of(body.packPrice()) : null);
        price.setActive(Boolean.TRUE);
        price.setUpdatedBy(userService.getCurrentUser() != null ? userService.getCurrentUser().getUsername() : "system");
        price.setUpdatedAt(LocalDateTime.now(clock));
        return ResponseEntity.status(HttpStatus.CREATED).body(articlePriceRepository.save(price));
    }

    @GetMapping("/admin-tools/approvals")
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.CONSULT_TONTINE_COLLECTION_RESET + "', '" + UserPermissionConstant.RESET_TONTINE_COLLECTIONS + "', '" + UserPermissionConstant.ADMIN + "')")
    @Operation(summary = "Lister les demandes de double validation des outils d'administration")
    public ResponseEntity<PageResponse<TontineAdminToolApproval>> listApprovals(
            @RequestParam(required = false) TontineAdminToolStatus status,
            Pageable pageable) {
        Pageable safe = APPROVAL_SORT.apply(pageable);
        return ResponseEntity.ok(PageResponse.of(adminToolApprovalService.search(null, status, safe)));
    }

    @PostMapping("/admin-tools/approvals")
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.CONSULT_TONTINE_COLLECTION_RESET + "', '" + UserPermissionConstant.TONTINE_SESSION_MANAGE + "', '" + UserPermissionConstant.ADMIN + "')")
    @Operation(summary = "Soumettre une demande d'opération d'administration lourde (aperçu et motif obligatoires)")
    public ResponseEntity<TontineAdminToolApproval> requestAdminTool(@RequestBody @Valid AdminToolApprovalRequest body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(adminToolApprovalService.requestApproval(
                body.toolType(), body.scopeLabel(), body.commercialUsername(),
                body.sessionYear(), body.previewSummary(), body.reason()));
    }

    @PostMapping("/admin-tools/approvals/{id}/decision")
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.RESET_TONTINE_COLLECTIONS + "', '" + UserPermissionConstant.ADMIN + "')")
    @Operation(summary = "Approuver ou refuser une demande d'opération d'administration (ADM distinct du demandeur)")
    public ResponseEntity<TontineAdminToolApproval> decideAdminTool(
            @PathVariable Long id,
            @RequestBody @Valid DecisionRequest body) {
        return ResponseEntity.ok(adminToolApprovalService.decide(id, body.approve(), body.decisionNote()));
    }

    public record ReasonRequest(String reason) {}

    public record ExtendSessionRequest(
            @NotNull @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate newEndDate,
            @NotBlank String reason) {}

    public record ReopenSessionRequest(@NotBlank String reason, Boolean confirmAfterDeliveries) {}

    public record UpdateSettingsRequest(
            Boolean orderAutoValidation,
            Integer catchupMaxDays,
            Integer dormantDays,
            Integer collectionMaxFactor,
            Boolean autoCloseEnabled) {}

    public record SaveTontinePriceRequest(
            @NotNull Long articleId,
            @NotNull BigDecimal unitPrice,
            String packMode,
            String packLabel,
            Integer unitsPerPack,
            BigDecimal packPrice) {}

    public record AdminToolApprovalRequest(
            @NotBlank String toolType,
            @NotBlank String scopeLabel,
            String commercialUsername,
            Integer sessionYear,
            @NotBlank String previewSummary,
            @NotBlank String reason) {}

    public record DecisionRequest(boolean approve, String decisionNote) {}

    public record SessionRowView(
            Long id,
            Long agencyId,
            String name,
            String code,
            String kind,
            Integer year,
            LocalDate startDate,
            LocalDate endDate,
            LocalDate effectiveEndDate,
            String status,
            BigDecimal totalRevenue,
            String societyShareAdjustmentMode,
            boolean autoCloseEnabled,
            String closureRule,
            String extensionReason,
            BigDecimal membershipFeeStaff,
            BigDecimal membershipFeeCustomerSpace) {

        static SessionRowView from(TontineSession s) {
            return new SessionRowView(
                    s.getId(),
                    s.getAgencyId(),
                    s.getName(),
                    s.getCode(),
                    s.getKind() != null ? s.getKind().name() : null,
                    s.getYear(),
                    s.getStartDate(),
                    s.getEndDate(),
                    s.effectiveEndDate(),
                    s.getStatus() != null ? s.getStatus().name() : null,
                    TontineMoney.of(s.getTotalRevenue()),
                    s.getSocietyShareAdjustmentMode() != null ? s.getSocietyShareAdjustmentMode().name() : null,
                    Boolean.TRUE.equals(s.getAutoCloseEnabled()),
                    s.getClosureRule(),
                    s.getExtensionReason(),
                    TontineMoney.of(s.getMembershipFeeStaff()),
                    TontineMoney.of(s.getMembershipFeeCustomerSpace()));
        }
    }
}
