package com.optimize.elykia.client.controller;

import com.optimize.common.entities.util.Response;
import com.optimize.common.entities.util.ResponseUtil;
import com.optimize.elykia.client.dto.ClientLifecycleDtos;
import com.optimize.elykia.client.dto.ClientRenewRequestDto;
import com.optimize.elykia.client.dto.ClientValidationRulesDto;
import com.optimize.elykia.client.service.ClientHistoryService;
import com.optimize.elykia.client.service.ClientRenewalService;
import com.optimize.elykia.client.service.ClientRolloverService;
import com.optimize.elykia.client.service.ClientValidationRulesService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

/**
 * Endpoints du cycle de vie et de validation des clients 2027 (Lot 1.1) :
 * règles de référence (RG-03), renouvellement (Modules 4 & 5), historique (RG-06/RG-07),
 * recherche agence exacte (CH-06 A) et bascule annuelle (Module 3).
 */
@RestController
@RequiredArgsConstructor
@RequestMapping("api/v1/clients")
public class ClientLifecycleController {

    private final ClientValidationRulesService validationRulesService;
    private final ClientRenewalService renewalService;
    private final ClientHistoryService historyService;
    private final ClientRolloverService rolloverService;

    @GetMapping("/validation-rules")
    public ResponseEntity<Response> getValidationRules() {
        return new ResponseEntity<>(
                ResponseUtil.successResponse(validationRulesService.getRulesDto()),
                HttpStatus.OK);
    }

    @PutMapping("/validation-rules")
    @PreAuthorize("hasAnyAuthority('ROLE_CLIENT_VALIDATION_SETTINGS', 'ROLE_ADMIN')")
    public ResponseEntity<Response> updateValidationRules(@RequestBody ClientValidationRulesDto dto) {
        return new ResponseEntity<>(
                ResponseUtil.successResponse(validationRulesService.updateRules(dto)),
                HttpStatus.OK);
    }

    @PostMapping("/{id}/renew")
    @PreAuthorize("hasAnyAuthority('ROLE_EDIT_CLIENT', 'ROLE_ADMIN')")
    public ResponseEntity<Response> renewClient(@PathVariable Long id, @RequestBody @Valid ClientRenewRequestDto dto) {
        return new ResponseEntity<>(
                ResponseUtil.successResponse(renewalService.renew(id, dto)),
                HttpStatus.OK);
    }

    @GetMapping("/{id}/history")
    @PreAuthorize("hasAnyAuthority('ROLE_CONSULT_CLIENT', 'ROLE_EDIT_CLIENT', 'ROLE_ADMIN')")
    public ResponseEntity<Response> getClientHistory(@PathVariable Long id) {
        return new ResponseEntity<>(
                ResponseUtil.successResponse(historyService.getHistory(id)),
                HttpStatus.OK);
    }

    @GetMapping("/agency-lookup")
    @PreAuthorize("hasAnyAuthority('ROLE_CONSULT_CLIENT', 'ROLE_EDIT_CLIENT', 'ROLE_ADMIN')")
    public ResponseEntity<Response> lookupInAgency(
            @RequestParam(required = false) String phone,
            @RequestParam(required = false) String cardId) {
        return new ResponseEntity<>(
                ResponseUtil.successResponse(renewalService.lookupInAgency(phone, cardId)),
                HttpStatus.OK);
    }

    @PostMapping("/rollover")
    @PreAuthorize("hasAnyAuthority('ROLE_CLIENT_ARCHIVE_DORMANT', 'ROLE_ADMIN')")
    public ResponseEntity<Response> executeRollover(
            @RequestBody(required = false) ClientLifecycleDtos.RolloverRequest request) {
        return new ResponseEntity<>(
                ResponseUtil.successResponse(rolloverService.executeRollover(request)),
                HttpStatus.OK);
    }

    @GetMapping("/rollover/runs")
    @PreAuthorize("hasAnyAuthority('ROLE_CLIENT_ARCHIVE_DORMANT', 'ROLE_CLIENT_VALIDATION_SETTINGS', 'ROLE_ADMIN')")
    public ResponseEntity<Response> listRolloverRuns() {
        return new ResponseEntity<>(
                ResponseUtil.successResponse(rolloverService.listRuns()),
                HttpStatus.OK);
    }

    @PostMapping("/{id}/archive")
    @PreAuthorize("hasAnyAuthority('ROLE_CLIENT_ARCHIVE_DORMANT', 'ROLE_ADMIN')")
    public ResponseEntity<Response> archiveClient(
            @PathVariable Long id,
            @RequestBody(required = false) ClientLifecycleDtos.ArchiveRequest request) {
        rolloverService.archiveClient(id, request != null ? request.reason() : null);
        return new ResponseEntity<>(ResponseUtil.successResponse(Boolean.TRUE), HttpStatus.OK);
    }

    @PostMapping("/archive-dormant")
    @PreAuthorize("hasAnyAuthority('ROLE_CLIENT_ARCHIVE_DORMANT', 'ROLE_ADMIN')")
    public ResponseEntity<Response> archiveDormants(
            @RequestBody(required = false) ClientLifecycleDtos.ArchiveRequest request) {
        return new ResponseEntity<>(
                ResponseUtil.successResponse(
                        rolloverService.archiveDormants(request != null ? request.reason() : null)),
                HttpStatus.OK);
    }
}
