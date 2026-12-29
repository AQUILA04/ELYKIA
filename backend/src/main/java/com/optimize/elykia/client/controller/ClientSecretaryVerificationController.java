package com.optimize.elykia.client.controller;

import com.optimize.common.entities.util.ResponseUtil;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.client.dto.ClientRespDto;
import com.optimize.elykia.client.dto.ClientSecretaryVerificationHistoryDto;
import com.optimize.elykia.client.enumeration.SecretaryVerificationStatus;
import com.optimize.elykia.client.service.ClientSecretaryVerificationService;
import com.optimize.elykia.shared.security.UserPermissionConstant;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v1/clients/secretary-verification")
@RequiredArgsConstructor
@CrossOrigin
public class ClientSecretaryVerificationController {

    private final ClientSecretaryVerificationService verificationService;
    private final UserService userService;

    @GetMapping
    @PreAuthorize("hasAuthority('" + UserPermissionConstant.VERIFY_CLIENT + "')")
    public ResponseEntity<?> list(
            @RequestParam(required = false) SecretaryVerificationStatus status,
            @RequestParam(required = false) String search,
            @PageableDefault(size = 20) Pageable pageable) {
        Page<ClientRespDto> page = verificationService.list(status, search, pageable);
        return ResponseEntity.ok(ResponseUtil.successResponse(page));
    }

    @GetMapping("/pending-count")
    @PreAuthorize("hasAuthority('" + UserPermissionConstant.VERIFY_CLIENT + "')")
    public ResponseEntity<?> pendingCount() {
        return ResponseEntity.ok(ResponseUtil.successResponse(Map.of("count", verificationService.countPending())));
    }

    @PostMapping("/{clientId}/verify")
    @PreAuthorize("hasAuthority('" + UserPermissionConstant.VERIFY_CLIENT + "')")
    public ResponseEntity<?> verify(
            @PathVariable Long clientId,
            @RequestBody(required = false) VerificationDecisionRequest request) {
        User actor = userService.getCurrentUser();
        String note = request != null ? request.getNote() : null;
        return ResponseEntity.ok(ResponseUtil.successResponse(
                verificationService.verify(actor, clientId, note)));
    }

    @PostMapping("/{clientId}/reject")
    @PreAuthorize("hasAuthority('" + UserPermissionConstant.VERIFY_CLIENT + "')")
    public ResponseEntity<?> reject(
            @PathVariable Long clientId,
            @RequestBody VerificationDecisionRequest request) {
        User actor = userService.getCurrentUser();
        String reason = request != null ? (request.getReason() != null ? request.getReason() : request.getNote()) : null;
        return ResponseEntity.ok(ResponseUtil.successResponse(
                verificationService.reject(actor, clientId, reason)));
    }

    @PostMapping("/{clientId}/review")
    @PreAuthorize("hasAuthority('" + UserPermissionConstant.VERIFY_CLIENT + "')")
    public ResponseEntity<?> review(
            @PathVariable Long clientId,
            @RequestBody VerificationReviewRequest request) {
        User actor = userService.getCurrentUser();
        SecretaryVerificationStatus outcome = request != null ? request.getOutcome() : null;
        String reason = request != null ? request.getReason() : null;
        return ResponseEntity.ok(ResponseUtil.successResponse(
                verificationService.review(actor, clientId, outcome, reason)));
    }

    @GetMapping("/{clientId}/history")
    @PreAuthorize("hasAuthority('" + UserPermissionConstant.VERIFY_CLIENT + "')")
    public ResponseEntity<?> history(@PathVariable Long clientId) {
        List<ClientSecretaryVerificationHistoryDto> rows = verificationService.history(clientId);
        return ResponseEntity.ok(ResponseUtil.successResponse(rows));
    }

    @Data
    public static class VerificationDecisionRequest {
        private String note;
        private String reason;
    }

    @Data
    public static class VerificationReviewRequest {
        private SecretaryVerificationStatus outcome;
        private String reason;
    }
}
