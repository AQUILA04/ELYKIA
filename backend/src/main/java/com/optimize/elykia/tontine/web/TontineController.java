package com.optimize.elykia.tontine.web;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.entities.util.Response;
import com.optimize.common.entities.util.ResponseUtil;
import com.optimize.common.securities.models.User;
import com.optimize.elykia.tontine.web.dto.BulkTontineAssignCollectorDto;
import com.optimize.elykia.tontine.web.dto.BulkTontineMemberCarnetVerificationDto;
import com.optimize.elykia.tontine.web.dto.CreateTontineMemberFieldControlDto;
import com.optimize.elykia.tontine.web.dto.TontineCollectionDto;
import com.optimize.elykia.tontine.web.dto.TontineCatchupPreviewDto;
import com.optimize.elykia.tontine.web.dto.TontineMemberAdhesionDateDto;
import com.optimize.elykia.tontine.web.dto.TontineMemberCarnetVerificationDto;
import com.optimize.elykia.tontine.web.dto.TontineMemberDto;
import com.optimize.elykia.tontine.web.dto.TontineSessionUpdateDto;
import com.optimize.elykia.shared.security.UserPermissionConstant;
import com.optimize.elykia.sale.application.CreditArticlesService;
import com.optimize.elykia.tontine.application.StockExportService;
import com.optimize.elykia.tontine.application.TontineCarnetVerificationPdfService;
import com.optimize.elykia.tontine.application.TontineExportService;
import com.optimize.elykia.tontine.application.TontineMemberCarnetVerificationService;
import com.optimize.elykia.tontine.application.TontineMemberFieldControlService;
import com.optimize.elykia.tontine.application.TontineMemberContributionService;
import com.optimize.elykia.tontine.api.FormerPortfolioTontinePort;
import com.optimize.elykia.tontine.application.TontineMemberRelayService;
import com.optimize.elykia.tontine.application.TontineService;
import com.optimize.elykia.tontine.domain.TontineMemberCommercialAssignment;
import com.optimize.elykia.tontine.application.TontineStockService;
import io.swagger.v3.oas.annotations.Operation;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;
import java.util.Set;

@RestController
@RequiredArgsConstructor
@RequestMapping("api/v1/tontines")
@SecurityRequirement(name = "bearerAuth")
@Tag(name = "API de gestion des tontines")
@CrossOrigin
public class TontineController {

    private final TontineService tontineService;
    private final com.optimize.elykia.tontine.application.TontineSessionClosureService sessionClosureService;
    private final com.optimize.elykia.tontine.application.TontineCollectionCancelRequestService collectionCancelRequestService;
    private final TontineMemberRelayService tontineMemberRelayService;
    private final FormerPortfolioTontinePort formerPortfolioService;
    private final TontineStockService tontineStockService;
    private final TontineMemberFieldControlService tontineMemberFieldControlService;
    private final TontineMemberCarnetVerificationService tontineMemberCarnetVerificationService;
    private final TontineCarnetVerificationPdfService tontineCarnetVerificationPdfService;
    private final CreditArticlesService creditArticlesService;
    private final StockExportService stockExportService;
    private final TontineExportService tontineExportService;
    private final TontineMemberContributionService tontineMemberContributionService;
    private final com.optimize.elykia.tontine.application.TontineSocietyShareAdjustmentService societyShareAdjustmentService;

    @GetMapping("/sessions/current")
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.CONSULT_TONTINE + "', '" + UserPermissionConstant.EDIT_TONTINE + "', '" + UserPermissionConstant.TONTINE_COLLECT + "', '" + UserPermissionConstant.ADMIN + "')")
    public ResponseEntity<Response> getCurrentSession() {
        return new ResponseEntity<>(ResponseUtil.successResponse(tontineService.getActiveSession()), HttpStatus.OK);
    }

    @GetMapping("/sessions/operational")
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.CONSULT_TONTINE + "', '" + UserPermissionConstant.EDIT_TONTINE + "', '" + UserPermissionConstant.TONTINE_COLLECT + "', '" + UserPermissionConstant.ADMIN + "')")
    public ResponseEntity<Response> listOperationalSessions() {
        return new ResponseEntity<>(ResponseUtil.successResponse(tontineService.listOperationalSessions()),
                HttpStatus.OK);
    }

    @PutMapping("/sessions/current")
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.TONTINE_SESSION_MANAGE + "', '" + UserPermissionConstant.ADMIN + "')")
    public ResponseEntity<Response> updateCurrentSession(@RequestBody @Valid TontineSessionUpdateDto dto) {
        return new ResponseEntity<>(ResponseUtil.successResponse(tontineService.updateCurrentSession(dto)),
                HttpStatus.OK);
    }

    /**
     * @deprecated Utiliser {@code POST /api/v2/tontine/sessions/{id}/close}.
     */
    @Deprecated(since = "2.35.0", forRemoval = true)
    @PostMapping("/sessions/current/close")
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.TONTINE_SESSION_CLOSE + "', '" + UserPermissionConstant.ADMIN + "')")
    public ResponseEntity<Response> closeCurrentSession() {
        return new ResponseEntity<>(ResponseUtil.successResponse(tontineService.closeCurrentSession()),
                HttpStatus.OK);
    }

    /**
     * @deprecated Outil E2E retiré de la production : utiliser {@code POST /api/v2/tontine/sessions/{id}/reopen}
     * avec motif obligatoire et permission {@code ROLE_TONTINE_SESSION_REOPEN}.
     */
    @Deprecated(since = "2.35.0", forRemoval = true)
    @PostMapping("/sessions/current/reopen")
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.TONTINE_SESSION_REOPEN + "', '" + UserPermissionConstant.ADMIN + "')")
    public ResponseEntity<Response> reopenCurrentSession(
            @RequestParam(required = false) String reason) {
        if (reason == null || reason.isBlank()) {
            throw new CustomValidationException(
                    "La réouverture d'une session exige un motif tracé (utilisez POST /api/v2/tontine/sessions/{id}/reopen).");
        }
        // Même règle que la v2 : motif tracé, refus si des remises ont eu lieu (K14), journal de clôture.
        Long sessionId = tontineService.getActiveSession().getId();
        return new ResponseEntity<>(ResponseUtil.successResponse(
                sessionClosureService.reopenSession(sessionId, reason, false)), HttpStatus.OK);
    }

    @GetMapping("/allocation-migration/status")
    @Operation(summary = "Statut du recalcul des parts société (migration V1/V2)")
    public ResponseEntity<Response> getAllocationMigrationStatus() {
        return new ResponseEntity<>(
                ResponseUtil.successResponse(tontineService.getAllocationMigrationStatus()), HttpStatus.OK);
    }

    @GetMapping("/allocation-migration/runs")
    @PreAuthorize("hasAnyRole('" + UserPermissionConstant.ADMIN + "')")
    @Operation(summary = "Historique des recalculs des parts société")
    public ResponseEntity<Response> getAllocationMigrationRuns(
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return new ResponseEntity<>(
                ResponseUtil.successResponse(tontineService.listAllocationMigrationRuns(page, size)), HttpStatus.OK);
    }

    @GetMapping("/allocation-migration/runs/{runId}")
    @PreAuthorize("hasAnyRole('" + UserPermissionConstant.ADMIN + "')")
    @Operation(summary = "Détail d'un recalcul des parts société")
    public ResponseEntity<Response> getAllocationMigrationRun(@PathVariable Long runId) {
        return new ResponseEntity<>(
                ResponseUtil.successResponse(tontineService.getAllocationMigrationRun(runId)), HttpStatus.OK);
    }

    @GetMapping("/allocation-migration/runs/{runId}/failures")
    @PreAuthorize("hasAnyRole('" + UserPermissionConstant.ADMIN + "')")
    @Operation(summary = "Membres en échec d'un recalcul des parts société")
    public ResponseEntity<Response> getAllocationMigrationFailures(
            @PathVariable Long runId,
            @RequestParam(defaultValue = "0") int page, @RequestParam(defaultValue = "20") int size) {
        return new ResponseEntity<>(
                ResponseUtil.successResponse(tontineService.listAllocationMigrationFailures(runId, page, size)),
                HttpStatus.OK);
    }

    @PostMapping("/allocation-migration/runs/{runId}/retry")
    @PreAuthorize("hasAnyRole('" + UserPermissionConstant.ADMIN + "')")
    @Operation(summary = "Reprendre un recalcul des parts société échoué")
    public ResponseEntity<Response> retryAllocationMigrationRun(@PathVariable Long runId) {
        return new ResponseEntity<>(
                ResponseUtil.successResponse(tontineService.retryAllocationMigrationRun(runId)), HttpStatus.OK);
    }

    @PostMapping("/sessions/current/recalculate-allocations")
    @PreAuthorize("hasAnyRole('" + UserPermissionConstant.ADMIN + "')")
    @Operation(summary = "Relancer manuellement le recalcul des allocations tontine")
    public ResponseEntity<Response> recalculateAllocations() {
        String username = tontineService.getUserService().getCurrentUser().getUsername();
        return new ResponseEntity<>(
                ResponseUtil.successResponse(tontineService.triggerAllocationRecalculation(username)),
                HttpStatus.OK);
    }

    @PostMapping("/members")
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.EDIT_TONTINE + "', '" + UserPermissionConstant.TONTINE_COLLECT + "', '" + UserPermissionConstant.ADMIN + "')")
    public ResponseEntity<Response> registerMember(@RequestBody @Valid TontineMemberDto dto) {
        return new ResponseEntity<>(ResponseUtil.successResponse(tontineService.registerMember(dto)),
                HttpStatus.CREATED);
    }

    @PostMapping("/members/add-list")
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.EDIT_TONTINE + "', '" + UserPermissionConstant.TONTINE_COLLECT + "', '" + UserPermissionConstant.ADMIN + "')")
    public ResponseEntity<Response> registerMembers(@RequestBody @Valid Set<TontineMemberDto> dto) {
        return new ResponseEntity<>(ResponseUtil.successResponse(tontineService.registerMembers(dto)),
                HttpStatus.CREATED);
    }

    @GetMapping("/members")
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.CONSULT_TONTINE + "', '" + UserPermissionConstant.EDIT_TONTINE + "', '" + UserPermissionConstant.TONTINE_COLLECT + "', '" + UserPermissionConstant.ADMIN + "')")
    public ResponseEntity<Response> getMembersForCommercial(
            Pageable pageable,
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String commercial,
            @RequestParam(required = false) String deliveryStatus,
            @RequestParam(required = false) Boolean carnetVerified,
            @RequestParam(required = false) String registrationSource,
            @RequestParam(required = false) Long sessionId,
            @RequestParam(required = false, defaultValue = "false") boolean excludeDelivered) {
        User user = tontineService.getUserService().getCurrentUser();
        return new ResponseEntity<>(ResponseUtil.successResponse(
                tontineService.getMembers(user, search, deliveryStatus, commercial, carnetVerified,
                        registrationSource, sessionId, excludeDelivered, pageable)), HttpStatus.OK);
    }

    @GetMapping("/members/history")
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.CONSULT_TONTINE + "', '" + UserPermissionConstant.EDIT_TONTINE + "', '" + UserPermissionConstant.ADMIN + "')")
    public ResponseEntity<Response> getMembersHistory(
            @RequestParam(required = false) String commercial) {
        return new ResponseEntity<>(ResponseUtil.successResponse(
                tontineService.getMembersHistory(commercial)), HttpStatus.OK);
    }

    @GetMapping("/members/history/page")
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.CONSULT_TONTINE + "', '" + UserPermissionConstant.EDIT_TONTINE + "', '" + UserPermissionConstant.ADMIN + "')")
    public ResponseEntity<Response> getMembersHistoryPage(
            Pageable pageable,
            @RequestParam(required = false) String commercial) {
        return new ResponseEntity<>(ResponseUtil.successResponse(
                tontineService.getMembersHistoryPage(commercial, pageable)), HttpStatus.OK);
    }

    @GetMapping("/members/export/pdf")
    @PreAuthorize("hasAnyRole('" + UserPermissionConstant.TONTINE_MEMBER_PDF + "', '" + UserPermissionConstant.ADMIN + "')")
    @Operation(summary = "Exporter en PDF les membres d'un commercial (session en cours)")
    public ResponseEntity<byte[]> exportCommercialMembersPdf(@RequestParam String commercial) {
        byte[] pdfContent = tontineExportService.exportCommercialMembersPdf(commercial);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_PDF);
        String safeCommercial = commercial.replaceAll("[^a-zA-Z0-9_-]", "_");
        headers.setContentDispositionFormData("attachment",
                "membres_tontine_" + safeCommercial + "_" + LocalDate.now() + ".pdf");
        headers.setCacheControl("must-revalidate, post-check=0, pre-check=0");
        return new ResponseEntity<>(pdfContent, headers, HttpStatus.OK);
    }

    @GetMapping("/members/{id}")
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.CONSULT_TONTINE + "', '" + UserPermissionConstant.EDIT_TONTINE + "', '" + UserPermissionConstant.TONTINE_COLLECT + "', '" + UserPermissionConstant.ADMIN + "')")
    public ResponseEntity<Response> getMemberById(@PathVariable Long id) {
        FormerPortfolioTontinePort.AccessLevel access = formerPortfolioService.decideTontineMember(id);
        if (access == FormerPortfolioTontinePort.AccessLevel.DENIED) {
            throw new CustomValidationException(formerPortfolioService.deniedMessage());
        }
        Object body = access == FormerPortfolioTontinePort.AccessLevel.FORMER
                ? formerPortfolioService.getFormerTontineMember(id)
                : tontineService.getMemberResponse(id);
        return new ResponseEntity<>(ResponseUtil.successResponse(body), HttpStatus.OK);
    }

    @GetMapping("/members/{id}/contributions-by-commercial")
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.CONSULT_TONTINE + "', '" + UserPermissionConstant.EDIT_TONTINE + "', '" + UserPermissionConstant.ADMIN + "')")
    @Operation(summary = "Répartition des cotisations d'un membre par commercial collecteur")
    public ResponseEntity<Response> getMemberContributionsByCommercial(@PathVariable Long id) {
        formerPortfolioService.assertFullTontineMember(id);
        return new ResponseEntity<>(
                ResponseUtil.successResponse(tontineMemberContributionService.getByMember(id)),
                HttpStatus.OK);
    }

    @GetMapping("/members/{id}/export/pdf")
    @PreAuthorize("hasAnyRole('" + UserPermissionConstant.TONTINE_MEMBER_PDF + "', '" + UserPermissionConstant.ADMIN + "')")
    @Operation(summary = "Exporter en PDF le détail des cotisations d'un membre")
    public ResponseEntity<byte[]> exportMemberDetailsPdf(@PathVariable Long id) {
        formerPortfolioService.assertFullTontineMember(id);
        byte[] pdfContent = tontineExportService.exportMemberDetailsPdf(id);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_PDF);
        headers.setContentDispositionFormData("attachment",
                "cotisations_membre_" + id + "_" + LocalDate.now() + ".pdf");
        headers.setCacheControl("must-revalidate, post-check=0, pre-check=0");
        return new ResponseEntity<>(pdfContent, headers, HttpStatus.OK);
    }

    @GetMapping("/members/{id}/amount-history")
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.CONSULT_TONTINE + "', '" + UserPermissionConstant.EDIT_TONTINE + "', '" + UserPermissionConstant.ADMIN + "')")
    public ResponseEntity<Response> getMemberAmountHistory(@PathVariable Long id) {
        formerPortfolioService.assertFullTontineMember(id);
        return new ResponseEntity<>(ResponseUtil.successResponse(
                tontineService.getMemberAmountHistory(id)), HttpStatus.OK);
    }

    @GetMapping("/members/{id}/amount-history-archives")
    @PreAuthorize("hasRole('ADMIN')")
    public ResponseEntity<Response> getMemberAmountHistoryArchives(@PathVariable Long id) {
        return new ResponseEntity<>(ResponseUtil.successResponse(
                tontineService.getMemberAmountHistoryArchives(id)), HttpStatus.OK);
    }

    @PostMapping("/members/{id}/society-share-adjustments")
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.EDIT_TONTINE + "', '" + UserPermissionConstant.RECOVERY_MANAGER + "', '" + UserPermissionConstant.TONTINE_CARNET_VERIFY + "', '" + UserPermissionConstant.ADMIN + "')")
    @Operation(summary = "Saisir la part société réelle de l'année d'un membre (valide si égale, sinon corrige)")
    public ResponseEntity<Response> adjustMemberSocietyShare(
            @PathVariable Long id,
            @RequestBody @Valid com.optimize.elykia.tontine.web.dto.AdjustTontineSocietyShareDto dto) {
        return new ResponseEntity<>(
                ResponseUtil.successResponse(societyShareAdjustmentService.adjust(id, dto)),
                HttpStatus.OK);
    }

    @GetMapping("/members/{id}/society-share-adjustments")
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.CONSULT_TONTINE + "', '" + UserPermissionConstant.EDIT_TONTINE + "', '" + UserPermissionConstant.ADMIN + "')")
    @Operation(summary = "Historique des saisies de part société d'un membre")
    public ResponseEntity<Response> getMemberSocietyShareAdjustments(@PathVariable Long id) {
        formerPortfolioService.assertFullTontineMember(id);
        return new ResponseEntity<>(
                ResponseUtil.successResponse(societyShareAdjustmentService.history(id)),
                HttpStatus.OK);
    }

    @PostMapping("/members/{id}/society-share-adjustments/reset")
    @PreAuthorize("hasAnyRole('" + UserPermissionConstant.RESET_TONTINE_SOCIETY_SHARE + "')")
    @Operation(summary = "Rendre la part société d'un membre au calcul automatique")
    public ResponseEntity<Response> resetMemberSocietyShare(
            @PathVariable Long id,
            @RequestBody(required = false) com.optimize.elykia.tontine.web.dto.AdjustTontineSocietyShareDto dto) {
        return new ResponseEntity<>(
                ResponseUtil.successResponse(societyShareAdjustmentService.reset(id, dto != null ? dto.getComment() : null)),
                HttpStatus.OK);
    }

    @PostMapping("/members/{id}/field-controls")
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.RECOVERY_MANAGER + "', '" + UserPermissionConstant.TONTINE_CARNET_VERIFY + "', '" + UserPermissionConstant.MANAGER + "', '" + UserPermissionConstant.ADMIN + "')")
    public ResponseEntity<Response> createMemberFieldControl(
            @PathVariable Long id,
            @RequestBody @Valid CreateTontineMemberFieldControlDto dto) {
        return new ResponseEntity<>(
                ResponseUtil.successResponse(tontineMemberFieldControlService.create(id, dto)),
                HttpStatus.CREATED);
    }

    @GetMapping("/members/{id}/field-controls/latest")
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.CONSULT_TONTINE + "', '" + UserPermissionConstant.TONTINE_CARNET_VERIFY + "', '" + UserPermissionConstant.ADMIN + "')")
    public ResponseEntity<Response> getLatestMemberFieldControl(@PathVariable Long id) {
        formerPortfolioService.assertFullTontineMember(id);
        return new ResponseEntity<>(
                ResponseUtil.successResponse(tontineMemberFieldControlService.getLatest(id)),
                HttpStatus.OK);
    }

    @GetMapping("/members/{id}/field-controls")
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.CONSULT_TONTINE + "', '" + UserPermissionConstant.TONTINE_CARNET_VERIFY + "', '" + UserPermissionConstant.ADMIN + "')")
    public ResponseEntity<Response> getMemberFieldControlHistory(@PathVariable Long id) {
        formerPortfolioService.assertFullTontineMember(id);
        return new ResponseEntity<>(
                ResponseUtil.successResponse(tontineMemberFieldControlService.getHistory(id)),
                HttpStatus.OK);
    }

    @PatchMapping("/members/{id}/carnet-verification")
    @PreAuthorize("hasAnyRole('" + UserPermissionConstant.TONTINE_CARNET_VERIFY + "', '" + UserPermissionConstant.ADMIN + "')")
    @Operation(summary = "Marquer ou décocher la vérification de carnet d'un membre")
    public ResponseEntity<Response> setMemberCarnetVerification(
            @PathVariable Long id,
            @RequestBody @Valid TontineMemberCarnetVerificationDto dto) {
        return new ResponseEntity<>(
                ResponseUtil.successResponse(tontineMemberCarnetVerificationService.setVerified(id, dto.getVerified())),
                HttpStatus.OK);
    }

    @PostMapping("/members/carnet-verifications")
    @PreAuthorize("hasAnyRole('" + UserPermissionConstant.TONTINE_CARNET_VERIFY + "', '" + UserPermissionConstant.ADMIN + "')")
    @Operation(summary = "Marquer en masse la vérification de carnet")
    public ResponseEntity<Response> bulkSetMemberCarnetVerification(
            @RequestBody @Valid BulkTontineMemberCarnetVerificationDto dto) {
        return new ResponseEntity<>(
                ResponseUtil.successResponse(
                        tontineMemberCarnetVerificationService.bulkSet(dto.getMemberIds(), dto.getVerified())),
                HttpStatus.OK);
    }

    @GetMapping("/members/carnet-verifications/export/pdf")
    @PreAuthorize("hasAnyRole('" + UserPermissionConstant.TONTINE_CARNET_VERIFY + "', '" + UserPermissionConstant.ADMIN + "')")
    @Operation(summary = "Exporter en PDF les membres selon le statut de vérification de carnet")
    public ResponseEntity<byte[]> exportCarnetVerificationPdf(
            @RequestParam boolean verified,
            @RequestParam(required = false) String commercial) {
        byte[] pdfContent = tontineCarnetVerificationPdfService.export(verified, commercial);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_PDF);
        String statusPart = verified ? "verifies" : "a_verifier";
        String commercialPart = (commercial == null || commercial.isBlank() || "ALL".equalsIgnoreCase(commercial.trim()))
                ? "tous"
                : commercial.replaceAll("[^a-zA-Z0-9_-]", "_");
        headers.setContentDispositionFormData("attachment",
                "carnets_" + statusPart + "_" + commercialPart + "_" + LocalDate.now() + ".pdf");
        headers.setCacheControl("must-revalidate, post-check=0, pre-check=0");
        return new ResponseEntity<>(pdfContent, headers, HttpStatus.OK);
    }

    @PostMapping("/members/bulk-assign-collector")
    @PreAuthorize("hasAnyRole('" + UserPermissionConstant.ASSIGN_CLIENT_COLLECTOR + "', '" + UserPermissionConstant.ADMIN + "')")
    @Operation(summary = "Changer le commercial tontine pour une liste de membres")
    public ResponseEntity<Response> bulkAssignCollector(
            @RequestBody @Valid BulkTontineAssignCollectorDto dto) {
        tontineService.bulkAssignCollector(dto);
        return new ResponseEntity<>(ResponseUtil.successResponse(true), HttpStatus.OK);
    }

    @PutMapping("/members/{id}")
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.EDIT_TONTINE + "', '" + UserPermissionConstant.TONTINE_COLLECT + "', '" + UserPermissionConstant.ADMIN + "')")
    public ResponseEntity<Response> updateMember(@PathVariable Long id, @RequestBody @Valid TontineMemberDto dto) {
        return new ResponseEntity<>(ResponseUtil.successResponse(tontineService.updateMember(id, dto)), HttpStatus.OK);
    }

    @PatchMapping("/members/{id}/adhesion-date")
    @PreAuthorize("hasAnyRole('" + UserPermissionConstant.EDIT_TONTINE_ADHESION_DATE + "', '"
            + UserPermissionConstant.ADMIN + "', '" + UserPermissionConstant.SU + "')")
    @Operation(summary = "Modifier la date d'adhésion d'un membre de tontine")
    public ResponseEntity<Response> updateMemberAdhesionDate(
            @PathVariable Long id,
            @RequestBody @Valid TontineMemberAdhesionDateDto dto) {
        return new ResponseEntity<>(
                ResponseUtil.successResponse(tontineService.updateAdhesionDate(id, dto.getRegistrationDate())),
                HttpStatus.OK);
    }

    @PostMapping("/collections")
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.TONTINE_COLLECT + "', '" + UserPermissionConstant.EDIT_TONTINE + "', '" + UserPermissionConstant.ADMIN + "')")
    public ResponseEntity<Response> recordCollection(@RequestBody @Valid TontineCollectionDto dto) {
        return new ResponseEntity<>(ResponseUtil.successResponse(tontineService.recordCollection(dto)),
                HttpStatus.CREATED);
    }

    @GetMapping("/members/{memberId}/catchup-preview")
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.TONTINE_COLLECT + "', '" + UserPermissionConstant.CONSULT_TONTINE + "', '" + UserPermissionConstant.ADMIN + "')")
    public ResponseEntity<Response> getCatchupPreview(
            @PathVariable Long memberId,
            @RequestParam LocalDate collectionDate) {
        formerPortfolioService.assertFullTontineMember(memberId);
        TontineCatchupPreviewDto preview = tontineService.getCatchupPreview(memberId, collectionDate);
        return new ResponseEntity<>(ResponseUtil.successResponse(preview), HttpStatus.OK);
    }

    @GetMapping("/collections")
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.CONSULT_TONTINE + "', '" + UserPermissionConstant.TONTINE_COLLECT + "', '" + UserPermissionConstant.ADMIN + "')")
    public ResponseEntity<Response> getCollection(Pageable pageable) {
        return new ResponseEntity<>(ResponseUtil.successResponse(tontineService.getCollections(pageable)),
                HttpStatus.OK);
    }

    @GetMapping("/members/{memberId}/collections")
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.CONSULT_TONTINE + "', '" + UserPermissionConstant.TONTINE_COLLECT + "', '" + UserPermissionConstant.ADMIN + "')")
    public ResponseEntity<Response> getCollectionHistory(@PathVariable Long memberId, Pageable pageable) {
        FormerPortfolioTontinePort.AccessLevel access = formerPortfolioService.decideTontineMember(memberId);
        if (access == FormerPortfolioTontinePort.AccessLevel.DENIED) {
            throw new CustomValidationException(formerPortfolioService.deniedMessage());
        }
        Object body = access == FormerPortfolioTontinePort.AccessLevel.FORMER
                ? formerPortfolioService.ownTontineCollections(memberId)
                : com.optimize.elykia.tontine.web.dto.TontineCollectionHistoryDto.fromPage(
                        tontineService.getTontineCollectionRepository().findByTontineMember_IdAndState(
                                memberId, com.optimize.common.entities.enums.State.ENABLED, pageable));
        return new ResponseEntity<>(ResponseUtil.successResponse(body), HttpStatus.OK);
    }

    /**
     * @deprecated Écran historique. L'annulation suit le circuit demande / décision (§5.4) : utiliser
     * {@code POST /api/v2/tontine/collections/{id}/cancel-requests} puis la décision de l'administrateur.
     * Réservé à l'administrateur ; l'annulation est tracée comme une demande approuvée par lui.
     */
    @Deprecated(since = "2.35.0", forRemoval = true)
    @DeleteMapping("/collections/{id}")
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.TONTINE_COLLECTION_CANCEL + "', '" + UserPermissionConstant.ADMIN + "')")
    public ResponseEntity<Response> cancelCollection(
            @PathVariable Long id,
            @RequestParam(required = false) String reason) {
        String motive = reason != null && !reason.isBlank()
                ? reason.trim()
                : "Annulation directe par l'administrateur (écran historique)";
        var request = collectionCancelRequestService.requestCancellation(id, motive, null);
        collectionCancelRequestService.decide(request.getId(), true, motive);
        return new ResponseEntity<>(ResponseUtil.successResponse(
                com.optimize.elykia.tontine.web.dto.TontineCollectionRespDto.fromId(id)), HttpStatus.OK);
    }

    @GetMapping("/stock/items/{tontineItemId}/sales-details")
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.CONSULT_TONTINE + "', '" + UserPermissionConstant.STOREKEEPER + "', '" + UserPermissionConstant.ADMIN + "')")
    public ResponseEntity<Response> getTontineStockSalesDetails(@PathVariable Long tontineItemId) {
        return new ResponseEntity<>(
                ResponseUtil.successResponse(creditArticlesService.getDetailsByTontineItemId(tontineItemId)),
                HttpStatus.OK);
    }

    @GetMapping("/stock/export/pdf")
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.CONSULT_TONTINE + "', '" + UserPermissionConstant.STOREKEEPER + "', '" + UserPermissionConstant.ADMIN + "')")
    public ResponseEntity<byte[]> exportStockPdf(
            @RequestParam String commercial,
            @RequestParam Integer year) {

        byte[] pdfContent = stockExportService.generateTontineDashboardPdfExport(commercial, year);

        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_PDF);
        String filename = "rapport_stock_tontine_" + commercial + "_" + year + ".pdf";
        headers.setContentDispositionFormData("attachment", filename);
        headers.setCacheControl("must-revalidate, post-check=0, pre-check=0");

        return new ResponseEntity<>(pdfContent, headers, HttpStatus.OK);
    }

    /**
     * @deprecated Lecture de compatibilité : le stock tontine vient des positions continues {@code TONTINE}.
     */
    @Deprecated(since = "2.54.0", forRemoval = true)
    @GetMapping("/stock")
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.CONSULT_TONTINE + "', '" + UserPermissionConstant.STOREKEEPER + "', '" + UserPermissionConstant.ADMIN + "')")
    public ResponseEntity<Response> getStock(
            @RequestParam(required = false) String commercial,
            @RequestParam(required = false) Boolean historic,
            Pageable pageable) {
        return new ResponseEntity<>(
                ResponseUtil.successResponse(tontineStockService.getAll(commercial, pageable, historic)),
                HttpStatus.OK);
    }

    @GetMapping("/members/{memberId}/stewardship")
    @PreAuthorize("hasAnyAuthority('" + UserPermissionConstant.CONSULT_TONTINE + "', '" + UserPermissionConstant.EDIT_TONTINE + "', '" + UserPermissionConstant.ADMIN + "')")
    public ResponseEntity<java.util.List<TontineMemberCommercialAssignment>> getMemberStewardship(@PathVariable Long memberId) {
        return ResponseEntity.ok(tontineMemberRelayService.listStewardship(memberId));
    }

    @PostMapping("/members/{memberId}/relay")
    @PreAuthorize("hasAuthority('" + UserPermissionConstant.ASSIGN_CLIENT_COLLECTOR + "')")
    public ResponseEntity<TontineMemberCommercialAssignment> relayMember(
            @PathVariable Long memberId,
            @RequestBody TontineRelayRequest request) {
        return ResponseEntity.ok(tontineMemberRelayService.assignOrRelayMember(
                memberId, request.targetCommercialUsername(), request.handoverFromExisting(), request.reason()));
    }

    @PostMapping("/members/bulk-relay")
    @PreAuthorize("hasAuthority('" + UserPermissionConstant.ASSIGN_CLIENT_COLLECTOR + "')")
    public ResponseEntity<java.util.Map<String, Integer>> bulkRelayMembers(@RequestBody BulkTontineRelayRequest request) {
        int count = tontineMemberRelayService.bulkRelayMembers(request.sourceCommercialUsername(),
                request.targetCommercialUsername(), request.memberIds(), request.handoverFromExisting(),
                request.reason());
        return ResponseEntity.ok(java.util.Map.of("impactedMembersCount", count));
    }

    public record TontineRelayRequest(String targetCommercialUsername, boolean handoverFromExisting, String reason) {
    }

    public record BulkTontineRelayRequest(String sourceCommercialUsername, String targetCommercialUsername,
                                          java.util.List<Long> memberIds, boolean handoverFromExisting, String reason) {
    }
}
