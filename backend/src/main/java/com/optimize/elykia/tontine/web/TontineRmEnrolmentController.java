package com.optimize.elykia.tontine.web;

import com.optimize.common.entities.util.Response;
import com.optimize.common.entities.util.ResponseUtil;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.shared.security.UserPermissionConstant;
import com.optimize.elykia.tontine.application.TontineEnrolmentActors;
import com.optimize.elykia.tontine.application.TontineRmEnrolmentService;
import com.optimize.elykia.tontine.application.TontineSettings;
import com.optimize.elykia.tontine.domain.TontineAcknowledgementStatus;
import com.optimize.elykia.tontine.web.dto.RmEnrolmentDtos;
import io.swagger.v3.oas.annotations.Operation;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

@RestController
@RequestMapping("/api/v2/tontine/rm-enrolments")
@RequiredArgsConstructor
public class TontineRmEnrolmentController {

    private static final String ENROL = "hasAnyAuthority('ROLE_TONTINE_RM_ENROL', '"
            + UserPermissionConstant.ADMIN + "')";
    private static final String FOLLOW = "hasAnyAuthority('ROLE_TONTINE_RM_ENROL', '"
            + UserPermissionConstant.TONTINE_COLLECT + "', '" + UserPermissionConstant.EDIT_TONTINE + "', '"
            + UserPermissionConstant.ADMIN + "')";

    private final TontineRmEnrolmentService service;
    private final TontineSettings settings;
    private final UserService userService;

    @PostMapping
    @PreAuthorize(ENROL)
    @Operation(summary = "Inscrit un membre pendant la collecte ou après sa clôture")
    public ResponseEntity<Response> enrol(@RequestBody @Valid RmEnrolmentDtos.EnrolRequest request) {
        return new ResponseEntity<>(ResponseUtil.successResponse(service.enrol(request)), HttpStatus.CREATED);
    }

    @GetMapping
    @PreAuthorize(FOLLOW)
    @Operation(summary = "Prises en charge attendues ou refusées ; un commercial ne voit que ses clients")
    public ResponseEntity<Response> list(@RequestParam(required = false) TontineAcknowledgementStatus status) {
        return ResponseEntity.ok(ResponseUtil.successResponse(service.list(status)));
    }

    @PostMapping("/{memberId}/take-charge")
    @PreAuthorize(FOLLOW)
    public ResponseEntity<Response> takeCharge(@PathVariable Long memberId) {
        return ResponseEntity.ok(ResponseUtil.successResponse(service.takeCharge(memberId)));
    }

    @PostMapping("/{memberId}/reject")
    @PreAuthorize(FOLLOW)
    public ResponseEntity<Response> reject(@PathVariable Long memberId,
                                           @RequestBody @Valid RmEnrolmentDtos.RejectRequest request) {
        return ResponseEntity.ok(ResponseUtil.successResponse(service.reject(memberId, request.reason())));
    }

    @PostMapping("/{memberId}/reassign")
    @PreAuthorize(FOLLOW)
    public ResponseEntity<Response> reassign(@PathVariable Long memberId,
                                             @RequestBody @Valid RmEnrolmentDtos.ReassignRequest request) {
        return ResponseEntity.ok(ResponseUtil.successResponse(
                service.reassign(memberId, request.commercialUsername())));
    }

    @DeleteMapping("/{memberId}")
    @PreAuthorize(FOLLOW)
    public ResponseEntity<Response> cancel(@PathVariable Long memberId) {
        service.cancel(memberId);
        return ResponseEntity.ok(ResponseUtil.successResponse(true));
    }

    @GetMapping("/settings")
    @PreAuthorize(FOLLOW)
    public ResponseEntity<Response> settings() {
        return ResponseEntity.ok(ResponseUtil.successResponse(
                new RmEnrolmentDtos.SettingsView(settings.isRmEnrolmentDirectAcceptance())));
    }

    @PutMapping("/settings")
    @PreAuthorize(FOLLOW)
    public ResponseEntity<Response> updateSettings(@RequestBody RmEnrolmentDtos.SettingsView request) {
        if (!TontineEnrolmentActors.isManager(userService.getCurrentUser())) {
            throw new AccessDeniedException("Réglage réservé au gestionnaire.");
        }
        settings.setRmEnrolmentDirectAcceptance(request.directAcceptance());
        return settings();
    }
}
