package com.optimize.elykia.tontine.web;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.entities.util.Response;
import com.optimize.common.entities.util.ResponseUtil;
import com.optimize.common.securities.security.agency.AgencyContext;
import com.optimize.elykia.tontine.application.TontinePackCatalogService;
import com.optimize.elykia.tontine.application.TontinePackEnrollmentService;
import com.optimize.elykia.tontine.application.TontinePackOfferService;
import com.optimize.elykia.tontine.application.TontinePackTrackingAndDeliveryService;
import com.optimize.elykia.tontine.domain.TontinePackStatus;
import com.optimize.elykia.tontine.web.dto.TontinePackDtos;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.security.core.Authentication;
import org.springframework.web.bind.annotation.*;

/**
 * API REST v2 des Packs Tontine (`/api/v2/tontine/packs/**`) — Lots 3.1 & 3.2.
 * Masquage strict des coûts et marges prévisionnelles hors {@code ROLE_TONTINE_PACK_MANAGE} / {@code ROLE_ADMIN} (RG-48),
 * cloisonnement strict par agence via {@link AgencyContext} et séparation lecture / écriture.
 */
@RestController
@RequestMapping("/api/v2/tontine/packs")
@RequiredArgsConstructor
public class TontineV2PackController {

    private static final String VIEW = "hasAnyAuthority('ROLE_TONTINE','ROLE_CONSULT_TONTINE','ROLE_EDIT_TONTINE',"
            + "'ROLE_TONTINE_COLLECT','ROLE_TONTINE_ORDER_CREATE','ROLE_TONTINE_ORDER_VALIDATE',"
            + "'ROLE_TONTINE_DELIVER','ROLE_TONTINE_SESSION_MANAGE','ROLE_TONTINE_PACK_MANAGE','ROLE_ADMIN')";
    private static final String WRITE_MEMBER = "hasAnyAuthority('ROLE_EDIT_TONTINE','ROLE_TONTINE_COLLECT',"
            + "'ROLE_TONTINE_PACK_MANAGE','ROLE_TONTINE_PACK_CHANGE_APPROVE','ROLE_ADMIN')";
    private static final String SUBSTITUTION_REQUEST = "hasAnyAuthority('ROLE_STOREKEEPER','ROLE_STOREKEEPER_MANAGER',"
            + "'ROLE_TONTINE_ORDER_VALIDATE','ROLE_TONTINE_PACK_MANAGE','ROLE_ADMIN')";
    private static final String MANAGE = "hasAnyAuthority('ROLE_TONTINE_PACK_MANAGE','ROLE_ADMIN')";
    private static final String APPROVE = "hasAnyAuthority('ROLE_TONTINE_PACK_CHANGE_APPROVE','ROLE_ADMIN')";

    private final TontinePackCatalogService catalogService;
    private final TontinePackOfferService offerService;
    private final TontinePackEnrollmentService enrollmentService;
    private final com.optimize.elykia.tontine.application.TontinePackChoiceAccessService choiceAccessService;
    private final com.optimize.elykia.tontine.application.TontineService tontineService;
    private final TontinePackTrackingAndDeliveryService trackingService;
    private final com.optimize.elykia.tontine.application.TontinePackReportService reportService;

    @GetMapping
    @PreAuthorize(VIEW)
    public ResponseEntity<Response> list(
            @RequestParam(required = false) Long sessionId,
            @RequestParam(required = false) TontinePackStatus status,
            Pageable pageable,
            Authentication auth) {
        return ResponseEntity.ok(ResponseUtil.successResponse(
                catalogService.listPacks(sessionId, status, pageable, canSeeFinancials(auth))));
    }

    @GetMapping("/published")
    @PreAuthorize(VIEW)
    public ResponseEntity<Response> listPublished(
            @RequestParam(required = false) Long sessionId,
            @RequestParam(required = false) Long agencyId) {
        Long scopedAgency = resolveScopedAgency(agencyId);
        return ResponseEntity.ok(ResponseUtil.successResponse(
                catalogService.listPublishedForAgency(sessionId, scopedAgency)));
    }

    @GetMapping("/{id}")
    @PreAuthorize(VIEW)
    public ResponseEntity<Response> getOne(@PathVariable Long id, Authentication auth) {
        return ResponseEntity.ok(ResponseUtil.successResponse(
                catalogService.getPack(id, canSeeFinancials(auth))));
    }

    @GetMapping("/{id}/life")
    @PreAuthorize(VIEW)
    public ResponseEntity<Response> life(@PathVariable Long id) {
        return ResponseEntity.ok(ResponseUtil.successResponse(reportService.packLife(id)));
    }

    @GetMapping("/reports/control")
    @PreAuthorize(VIEW)
    public ResponseEntity<Response> controlReport(@RequestParam Long sessionId) {
        return ResponseEntity.ok(ResponseUtil.successResponse(reportService.controlReport(sessionId)));
    }

    @GetMapping("/{id}/history")
    @PreAuthorize(MANAGE)
    public ResponseEntity<Response> history(@PathVariable Long id) {
        return ResponseEntity.ok(ResponseUtil.successResponse(catalogService.getHistory(id)));
    }

    @PostMapping
    @PreAuthorize(MANAGE)
    public ResponseEntity<Response> create(@RequestBody TontinePackDtos.SavePackRequest request) {
        return new ResponseEntity<>(
                ResponseUtil.successResponse(catalogService.createPack(request)), HttpStatus.CREATED);
    }

    @GetMapping("/offers/preview")
    @PreAuthorize(MANAGE)
    public ResponseEntity<Response> previewOffer(
            @RequestParam Long catalogPackId,
            @RequestParam(required = false) java.math.BigDecimal packPrice,
            @RequestParam(required = false) Long agencyId) {
        return ResponseEntity.ok(ResponseUtil.successResponse(
                offerService.preview(catalogPackId, packPrice, agencyId)));
    }

    @PostMapping("/offers")
    @PreAuthorize(MANAGE)
    public ResponseEntity<Response> createOffer(@RequestBody TontinePackDtos.SaveOfferRequest request) {
        return new ResponseEntity<>(
                ResponseUtil.successResponse(offerService.createOffer(request)), HttpStatus.CREATED);
    }

    @PutMapping("/offers/{id}")
    @PreAuthorize(MANAGE)
    public ResponseEntity<Response> updateOffer(
            @PathVariable Long id, @RequestBody TontinePackDtos.SaveOfferRequest request) {
        return ResponseEntity.ok(ResponseUtil.successResponse(offerService.updateOffer(id, request)));
    }

    @PostMapping("/offers/carry-over")
    @PreAuthorize(MANAGE)
    public ResponseEntity<Response> carryOver(@RequestBody TontinePackDtos.CarryOverRequest request) {
        return ResponseEntity.ok(ResponseUtil.successResponse(offerService.carryOver(request)));
    }

    @PutMapping("/{id}")
    @PreAuthorize(MANAGE)
    public ResponseEntity<Response> update(
            @PathVariable Long id, @RequestBody TontinePackDtos.SavePackRequest request) {
        return ResponseEntity.ok(ResponseUtil.successResponse(catalogService.updatePack(id, request)));
    }

    @PostMapping("/{id}/publish")
    @PreAuthorize(MANAGE)
    public ResponseEntity<Response> publish(@PathVariable Long id) {
        return ResponseEntity.ok(ResponseUtil.successResponse(catalogService.publishPack(id)));
    }

    @PostMapping("/{id}/close")
    @PreAuthorize(MANAGE)
    public ResponseEntity<Response> close(
            @PathVariable Long id, @RequestBody TontinePackDtos.ClosePackRequest request) {
        return ResponseEntity.ok(ResponseUtil.successResponse(
                catalogService.closePack(id, request != null ? request.reason() : null)));
    }

    @PostMapping("/{id}/duplicate")
    @PreAuthorize(MANAGE)
    public ResponseEntity<Response> duplicate(
            @PathVariable Long id, @RequestBody(required = false) TontinePackDtos.DuplicatePackRequest request) {
        return new ResponseEntity<>(
                ResponseUtil.successResponse(catalogService.duplicatePack(id, request)), HttpStatus.CREATED);
    }

    @DeleteMapping("/{id}")
    @PreAuthorize(MANAGE)
    public ResponseEntity<Response> delete(@PathVariable Long id) {
        catalogService.deleteOrArchivePack(id);
        return ResponseEntity.ok(ResponseUtil.successResponse(Boolean.TRUE));
    }

    @PostMapping("/members/{memberId}/change")
    @PreAuthorize(WRITE_MEMBER)
    public ResponseEntity<Response> changeMemberPack(
            @PathVariable Long memberId,
            @RequestBody TontinePackDtos.ChangeMemberPackRequest request,
            Authentication auth) {
        tontineService.assertMayChangePack();
        return ResponseEntity.ok(ResponseUtil.successResponse(
                enrollmentService.changeMemberPack(
                        memberId,
                        request != null ? request.newPackId() : null,
                        request != null ? request.reason() : null,
                        canApproveChanges(auth),
                        AgencyContext.getCurrentAgencyId())));
    }

    @GetMapping("/members/{memberId}/packs")
    @PreAuthorize(VIEW)
    public ResponseEntity<Response> memberPacks(@PathVariable Long memberId) {
        return ResponseEntity.ok(ResponseUtil.successResponse(
                enrollmentService.listMemberPacks(memberId, AgencyContext.getCurrentAgencyId())));
    }

    @PostMapping("/members/{memberId}/packs/{packId}")
    @PreAuthorize(WRITE_MEMBER)
    public ResponseEntity<Response> addMemberPack(@PathVariable Long memberId, @PathVariable Long packId) {
        enrollmentService.listMemberPacks(memberId, AgencyContext.getCurrentAgencyId());
        return ResponseEntity.ok(ResponseUtil.successResponse(tontineService.addMemberPack(memberId, packId)));
    }

    @PutMapping("/members/{memberId}/packs/{packId}/choices")
    @PreAuthorize(WRITE_MEMBER)
    public ResponseEntity<Response> updatePackChoices(
            @PathVariable Long memberId,
            @PathVariable Long packId,
            @RequestBody TontinePackDtos.UpdatePackChoicesRequest request) {
        return ResponseEntity.ok(ResponseUtil.successResponse(
                choiceAccessService.updateByStaff(memberId, packId,
                        request != null ? request.choices() : null, AgencyContext.getCurrentAgencyId())));
    }

    @GetMapping("/members/{memberId}/history")
    @PreAuthorize(VIEW)
    public ResponseEntity<Response> memberHistory(@PathVariable Long memberId) {
        return ResponseEntity.ok(ResponseUtil.successResponse(
                enrollmentService.listMemberHistory(memberId, AgencyContext.getCurrentAgencyId())));
    }

    @GetMapping("/changes/pending")
    @PreAuthorize(APPROVE)
    public ResponseEntity<Response> pendingChanges() {
        return ResponseEntity.ok(ResponseUtil.successResponse(enrollmentService.listPendingChanges(AgencyContext.getCurrentAgencyId())));
    }

    @PostMapping("/changes/{historyId}/regularize")
    @PreAuthorize(WRITE_MEMBER)
    public ResponseEntity<Response> regularizeChange(
            @PathVariable Long historyId, @RequestBody TontinePackDtos.RegularizationRequest request) {
        return ResponseEntity.ok(ResponseUtil.successResponse(
                tontineService.settlePackRegularization(
                        historyId,
                        request != null ? request.amount() : null,
                        request != null ? request.reference() : null,
                        AgencyContext.getCurrentAgencyId())));
    }

    @PostMapping("/changes/{historyId}/decide")
    @PreAuthorize(APPROVE)
    public ResponseEntity<Response> decideChange(
            @PathVariable Long historyId, @RequestBody TontinePackDtos.DecideRequest request) {
        return ResponseEntity.ok(ResponseUtil.successResponse(
                enrollmentService.decidePackChange(
                        historyId,
                        request != null && Boolean.TRUE.equals(request.approve()),
                        request != null ? request.note() : null,
                        AgencyContext.getCurrentAgencyId())));
    }

    @GetMapping("/tracking")
    @PreAuthorize(VIEW)
    public ResponseEntity<Response> tracking(
            @RequestParam(required = false) Long sessionId,
            @RequestParam(required = false) Long agencyId,
            @RequestParam(required = false) String commercialUsername,
            @RequestParam(required = false) Long packId) {
        Long scopedAgency = resolveScopedAgency(agencyId);
        return ResponseEntity.ok(ResponseUtil.successResponse(
                trackingService.listMemberProgress(sessionId, scopedAgency, commercialUsername, packId)));
    }

    /** Lecture seule des besoins par article (n'écrit aucun instantané en base). */
    @GetMapping("/needs")
    @PreAuthorize(VIEW)
    public ResponseEntity<Response> needs(
            @RequestParam(required = false) Long sessionId,
            @RequestParam(required = false) Long agencyId) {
        Long scopedAgency = resolveScopedAgency(agencyId);
        return ResponseEntity.ok(ResponseUtil.successResponse(
                trackingService.computeNeedsReadOnly(sessionId, scopedAgency)));
    }

    /** Recalcul et persistance de l'instantané quotidien des besoins (écriture réservée au gestionnaire). */
    @PostMapping("/needs/refresh")
    @PreAuthorize(MANAGE)
    public ResponseEntity<Response> refreshNeeds(
            @RequestParam(required = false) Long sessionId,
            @RequestParam(required = false) Long agencyId) {
        Long scopedAgency = resolveScopedAgency(agencyId);
        return ResponseEntity.ok(ResponseUtil.successResponse(
                trackingService.computeAndSaveNeeds(sessionId, scopedAgency)));
    }

    @GetMapping("/dashboard")
    @PreAuthorize(VIEW)
    public ResponseEntity<Response> dashboard(
            @RequestParam(required = false) Long sessionId,
            @RequestParam(required = false) com.optimize.elykia.inventory.domain.PackOperation operation,
            Authentication auth) {
        return ResponseEntity.ok(ResponseUtil.successResponse(
                trackingService.buildDashboard(
                        sessionId, AgencyContext.getCurrentAgencyId(), canSeeFinancials(auth), operation)));
    }

    @GetMapping("/members/{memberId}/handover-preview")
    @PreAuthorize(VIEW)
    public ResponseEntity<Response> handoverPreview(@PathVariable Long memberId) {
        return ResponseEntity.ok(ResponseUtil.successResponse(
                trackingService.previewHandoverSettlement(memberId, AgencyContext.getCurrentAgencyId())));
    }

    @PostMapping("/deliveries/{deliveryId}/substitutions")
    @PreAuthorize(SUBSTITUTION_REQUEST)
    public ResponseEntity<Response> requestSubstitution(
            @PathVariable Long deliveryId, @RequestBody TontinePackDtos.SubstitutionRequestDto request) {
        return new ResponseEntity<>(
                ResponseUtil.successResponse(
                        trackingService.requestSubstitution(deliveryId, request, AgencyContext.getCurrentAgencyId())),
                HttpStatus.CREATED);
    }

    @GetMapping("/substitutions/pending")
    @PreAuthorize(APPROVE)
    public ResponseEntity<Response> pendingSubstitutions() {
        return ResponseEntity.ok(ResponseUtil.successResponse(trackingService.listPendingSubstitutions(AgencyContext.getCurrentAgencyId())));
    }

    @PostMapping("/substitutions/{substitutionId}/decide")
    @PreAuthorize(APPROVE)
    public ResponseEntity<Response> decideSubstitution(
            @PathVariable Long substitutionId, @RequestBody TontinePackDtos.DecideRequest request) {
        return ResponseEntity.ok(ResponseUtil.successResponse(
                trackingService.decideSubstitution(
                        substitutionId,
                        request != null && Boolean.TRUE.equals(request.approve()),
                        AgencyContext.getCurrentAgencyId())));
    }

    private static Long resolveScopedAgency(Long requestedAgencyId) {
        Long current = AgencyContext.getCurrentAgencyId();
        if (current != null) {
            if (requestedAgencyId != null && !current.equals(requestedAgencyId)) {
                throw new CustomValidationException("Accès refusé : agence non autorisée.");
            }
            return current;
        }
        return requestedAgencyId;
    }

    private static boolean canSeeFinancials(Authentication auth) {
        return hasAny(auth, "ROLE_TONTINE_PACK_MANAGE", "ROLE_ADMIN");
    }

    private static boolean canApproveChanges(Authentication auth) {
        return hasAny(auth, "ROLE_TONTINE_PACK_CHANGE_APPROVE", "ROLE_ADMIN");
    }

    private static boolean hasAny(Authentication auth, String... roles) {
        if (auth == null || auth.getAuthorities() == null) {
            return false;
        }
        for (var ga : auth.getAuthorities()) {
            for (String r : roles) {
                if (r.equals(ga.getAuthority())) {
                    return true;
                }
            }
        }
        return false;
    }
}
