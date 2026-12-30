package com.optimize.elykia.carnet.web;

import com.optimize.common.entities.util.Response;
import com.optimize.common.entities.util.ResponseUtil;
import com.optimize.elykia.carnet.application.RecoveryVisitAndPromiseService;
import com.optimize.elykia.carnet.domain.RecoveryCaseStage;
import com.optimize.elykia.carnet.domain.RecoveryPromiseStatus;
import com.optimize.elykia.carnet.web.dto.RecoveryCrmDtos.*;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpStatus;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/v2/recovery")
@SecurityRequirement(name = "bearerAuth")
@RequiredArgsConstructor
@Tag(name = "API CRM Recouvrement (Visites, Promesses, Contentieux)")
@CrossOrigin
public class RecoveryCaseController {

    private static final String RM_OR_MANAGER = "hasAnyRole('RECOVERY_MANAGER','GESTIONNAIRE','ADMIN','SUPER_ADMIN','ROOT')";
    private static final String MANAGER_ONLY = "hasAnyRole('GESTIONNAIRE','ADMIN','SUPER_ADMIN','ROOT')";

    private final RecoveryVisitAndPromiseService crmService;

    @PostMapping("/visits")
    @PreAuthorize(RM_OR_MANAGER)
    public ResponseEntity<Response> recordVisit(@RequestBody @Valid CreateVisitRequest request) {
        return new ResponseEntity<>(
                ResponseUtil.successResponse(crmService.recordVisit(request, null)),
                HttpStatus.CREATED);
    }

    @GetMapping("/visits")
    @PreAuthorize(RM_OR_MANAGER)
    public ResponseEntity<Response> searchVisits(
            @RequestParam(required = false) Long creditId,
            @RequestParam(required = false) String recoveryManagerUsername,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @PageableDefault(size = 30) Pageable pageable) {
        return ResponseEntity.ok(ResponseUtil.successResponse(
                crmService.searchVisits(creditId, recoveryManagerUsername, startDate, endDate, pageable)));
    }

    @GetMapping("/credits/{creditId}/visits")
    @PreAuthorize(RM_OR_MANAGER)
    public ResponseEntity<Response> visitsForCredit(@PathVariable Long creditId) {
        return ResponseEntity.ok(ResponseUtil.successResponse(crmService.listVisitsForCredit(creditId)));
    }

    @PostMapping("/promises")
    @PreAuthorize(RM_OR_MANAGER)
    public ResponseEntity<Response> createPromise(@RequestBody @Valid CreatePromiseRequest request) {
        return new ResponseEntity<>(
                ResponseUtil.successResponse(crmService.createPromise(request, null)),
                HttpStatus.CREATED);
    }

    @GetMapping("/promises")
    @PreAuthorize(RM_OR_MANAGER)
    public ResponseEntity<Response> searchPromises(
            @RequestParam(required = false) String recoveryManagerUsername,
            @RequestParam(required = false) String commercialUsername,
            @RequestParam(required = false) RecoveryPromiseStatus status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dueFrom,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate dueTo,
            @PageableDefault(size = 30) Pageable pageable) {
        return ResponseEntity.ok(ResponseUtil.successResponse(
                crmService.searchPromises(recoveryManagerUsername, commercialUsername, status, dueFrom, dueTo, pageable)));
    }

    @GetMapping("/credits/{creditId}/promises")
    @PreAuthorize(RM_OR_MANAGER)
    public ResponseEntity<Response> promisesForCredit(@PathVariable Long creditId) {
        return ResponseEntity.ok(ResponseUtil.successResponse(crmService.listPromisesForCredit(creditId)));
    }

    @PostMapping("/promises/{promiseId}/cancel")
    @PreAuthorize(RM_OR_MANAGER)
    public ResponseEntity<Response> cancelPromise(@PathVariable Long promiseId,
                                                  @RequestParam(required = false) String note) {
        return ResponseEntity.ok(ResponseUtil.successResponse(crmService.cancelPromise(promiseId, note)));
    }

    @GetMapping("/cases")
    @PreAuthorize(RM_OR_MANAGER)
    public ResponseEntity<Response> searchCases(
            @RequestParam(required = false) RecoveryCaseStage stage,
            @RequestParam(required = false) String recoveryManagerUsername,
            @RequestParam(required = false) String commercialUsername,
            @PageableDefault(size = 30) Pageable pageable) {
        return ResponseEntity.ok(ResponseUtil.successResponse(
                crmService.searchCases(stage, recoveryManagerUsername, commercialUsername, pageable)));
    }

    @GetMapping("/cases/{creditId}")
    @PreAuthorize(RM_OR_MANAGER)
    public ResponseEntity<Response> getCase(@PathVariable Long creditId) {
        return ResponseEntity.ok(ResponseUtil.successResponse(crmService.getCaseForCredit(creditId).orElse(null)));
    }

    @PutMapping("/cases/{creditId}/stage")
    @PreAuthorize(RM_OR_MANAGER)
    public ResponseEntity<Response> updateCaseStage(@PathVariable Long creditId,
                                                    @RequestBody @Valid UpdateCaseStageRequest request) {
        return ResponseEntity.ok(ResponseUtil.successResponse(crmService.updateCaseStage(creditId, request)));
    }

    @PostMapping("/cases/{creditId}/decide")
    @PreAuthorize(MANAGER_ONLY)
    public ResponseEntity<Response> decideCase(@PathVariable Long creditId,
                                               @RequestBody @Valid DecideCaseRequest request) {
        return ResponseEntity.ok(ResponseUtil.successResponse(crmService.decideCase(creditId, request)));
    }
}
