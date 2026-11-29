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
    public ResponseEntity<Response> getCurrentSession() {
        return new ResponseEntity<>(ResponseUtil.successResponse(tontineService.getActiveSession()), HttpStatus.OK);
    }

    @GetMapping("/sessions/operational")
    public ResponseEntity<Response> listOperationalSessions() {
        return new ResponseEntity<>(ResponseUtil.successResponse(tontineService.listOperationalSessions()),
                HttpStatus.OK);
    }

    @PutMapping("/sessions/current")
    public ResponseEntity<Response> updateCurrentSession(@RequestBody @Valid TontineSessionUpdateDto dto) {
        return new ResponseEntity<>(ResponseUtil.successResponse(tontineService.updateCurrentSession(dto)),
                HttpStatus.OK);
    }

    @PostMapping("/sessions/current/close")
    public ResponseEntity<Response> closeCurrentSession() {
        return new ResponseEntity<>(ResponseUtil.successResponse(tontineService.closeCurrentSession()),
                HttpStatus.OK);
    }

    @PostMapping("/sessions/current/reopen")
    public ResponseEntity<Response> reopenCurrentSession() {
        return new ResponseEntity<>(ResponseUtil.successResponse(tontineService.reopenCurrentSessionForE2e()),
                HttpStatus.OK);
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
    public ResponseEntity<Response> registerMember(@RequestBody @Valid TontineMemberDto dto) {
        return new ResponseEntity<>(ResponseUtil.successResponse(tontineService.registerMember(dto)),
                HttpStatus.CREATED);
    }

    @PostMapping("/members/add-list")
    public ResponseEntity<Response> registerMembers(@RequestBody @Valid Set<TontineMemberDto> dto) {
        return new ResponseEntity<>(ResponseUtil.successResponse(tontineService.registerMembers(dto)),
                HttpStatus.CREATED);
    }

    @GetMapping("/members")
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
    public ResponseEntity<Response> getMembersHistory(
            @RequestParam(required = false) String commercial) {
        return new ResponseEntity<>(ResponseUtil.successResponse(
                tontineService.getMembersHistory(commercial)), HttpStatus.OK);
    }

    @GetMapping("/members/history/page")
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
    @PreAuthorize("hasAnyRole('" + UserPermissionConstant.EDIT_TONTINE + "', 'RECOVERY_MANAGER', '"
            + UserPermissionConstant.ADMIN + "')")
    @Operation(summary = "Saisir la part société réelle de l'année d'un membre (valide si égale, sinon corrige)")
    public ResponseEntity<Response> adjustMemberSocietyShare(
            @PathVariable Long id,
            @RequestBody @Valid com.optimize.elykia.tontine.web.dto.AdjustTontineSocietyShareDto dto) {
        return new ResponseEntity<>(
                ResponseUtil.successResponse(societyShareAdjustmentService.adjust(id, dto)),
                HttpStatus.OK);
    }

    @GetMapping("/members/{id}/society-share-adjustments")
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
    @PreAuthorize("hasAnyRole('RECOVERY_MANAGER', 'MANAGER', 'ADMIN')")
    public ResponseEntity<Response> createMemberFieldControl(
            @PathVariable Long id,
            @RequestBody @Valid CreateTontineMemberFieldControlDto dto) {
        return new ResponseEntity<>(
                ResponseUtil.successResponse(tontineMemberFieldControlService.create(id, dto)),
                HttpStatus.CREATED);
    }

    @GetMapping("/members/{id}/field-controls/latest")
    public ResponseEntity<Response> getLatestMemberFieldControl(@PathVariable Long id) {
        formerPortfolioService.assertFullTontineMember(id);
        return new ResponseEntity<>(
                ResponseUtil.successResponse(tontineMemberFieldControlService.getLatest(id)),
                HttpStatus.OK);
    }

    @GetMapping("/members/{id}/field-controls")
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
    public ResponseEntity<Response> recordCollection(@RequestBody @Valid TontineCollectionDto dto) {
        return new ResponseEntity<>(ResponseUtil.successResponse(tontineService.recordCollection(dto)),
                HttpStatus.CREATED);
    }

    @GetMapping("/members/{memberId}/catchup-preview")
    public ResponseEntity<Response> getCatchupPreview(
            @PathVariable Long memberId,
            @RequestParam LocalDate collectionDate) {
        formerPortfolioService.assertFullTontineMember(memberId);
        TontineCatchupPreviewDto preview = tontineService.getCatchupPreview(memberId, collectionDate);
        return new ResponseEntity<>(ResponseUtil.successResponse(preview), HttpStatus.OK);
    }

    @GetMapping("/collections")
    public ResponseEntity<Response> getCollection(Pageable pageable) {
        return new ResponseEntity<>(ResponseUtil.successResponse(tontineService.getCollections(pageable)),
                HttpStatus.OK);
    }

    @GetMapping("/members/{memberId}/collections")
    public ResponseEntity<Response> getCollectionHistory(@PathVariable Long memberId, Pageable pageable) {
        FormerPortfolioTontinePort.AccessLevel access = formerPortfolioService.decideTontineMember(memberId);
        if (access == FormerPortfolioTontinePort.AccessLevel.DENIED) {
            throw new CustomValidationException(formerPortfolioService.deniedMessage());
        }
        Object body = access == FormerPortfolioTontinePort.AccessLevel.FORMER
                ? formerPortfolioService.ownTontineCollections(memberId)
                : tontineService.getTontineCollectionRepository().findByTontineMember_IdAndState(
                        memberId, com.optimize.common.entities.enums.State.ENABLED, pageable);
        return new ResponseEntity<>(ResponseUtil.successResponse(body), HttpStatus.OK);
    }

    @DeleteMapping("/collections/{id}")
    @PreAuthorize("hasAnyRole('" + UserPermissionConstant.CANCEL_TONTINE_COLLECTION + "', '" + UserPermissionConstant.ADMIN + "')")
    public ResponseEntity<Response> cancelCollection(@PathVariable Long id) {
        return new ResponseEntity<>(ResponseUtil.successResponse(tontineService.cancelCollection(id)), HttpStatus.OK);
    }

    @GetMapping("/stock/items/{tontineItemId}/sales-details")
    public ResponseEntity<Response> getTontineStockSalesDetails(@PathVariable Long tontineItemId) {
        return new ResponseEntity<>(
                ResponseUtil.successResponse(creditArticlesService.getDetailsByTontineItemId(tontineItemId)),
                HttpStatus.OK);
    }

    @GetMapping("/stock/export/pdf")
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

    @GetMapping("/stock")
    public ResponseEntity<Response> getStock(
            @RequestParam(required = false) String commercial,
            @RequestParam(required = false) Boolean historic,
            Pageable pageable) {

        // Si pageable est présent (size/page), on retourne une Page
        // Sinon on garde le comportement liste pour compatibilité (si nécessaire, mais
        // ici on va migrer vers Page)
        // Spring Data Web Support injecte un Pageable par défaut si non fourni.

        return new ResponseEntity<>(
                ResponseUtil.successResponse(tontineStockService.getAll(commercial, pageable, historic)),
                HttpStatus.OK);
    }

    @GetMapping("/members/{memberId}/stewardship")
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
