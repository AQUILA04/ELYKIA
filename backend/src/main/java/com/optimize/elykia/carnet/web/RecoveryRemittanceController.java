package com.optimize.elykia.carnet.web;

import com.optimize.common.entities.util.Response;
import com.optimize.common.entities.util.ResponseUtil;
import com.optimize.elykia.carnet.application.RecoveryManagerRemittanceService;
import com.optimize.elykia.carnet.application.RecoveryOperationReceiptPdfService;
import com.optimize.elykia.carnet.domain.RmCancelRequestStatus;
import com.optimize.elykia.carnet.domain.RmRemittanceStatus;
import com.optimize.elykia.carnet.web.dto.RecoveryRemittanceDtos.*;
import io.swagger.v3.oas.annotations.security.SecurityRequirement;
import io.swagger.v3.oas.annotations.tags.Tag;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Pageable;
import org.springframework.data.web.PageableDefault;
import org.springframework.format.annotation.DateTimeFormat;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;

import java.time.LocalDate;

@RestController
@RequestMapping("/api/v2/recovery")
@SecurityRequirement(name = "bearerAuth")
@RequiredArgsConstructor
@Tag(name = "API Trésorerie & Reçus Chef de Recouvrement")
@CrossOrigin
public class RecoveryRemittanceController {

    private static final String RM_OR_MANAGER = "hasAnyRole('RECOVERY_MANAGER','GESTIONNAIRE','ADMIN','SUPER_ADMIN','ROOT')";
    private static final String CASH_VALIDATOR = "hasAnyAuthority('ROLE_FINANCE_REMITTANCE_RECEIVE','ROLE_FINANCE_DEPOSIT_RECEIVE','ROLE_GESTIONNAIRE','ROLE_ADMIN','ROLE_ROOT')";
    private static final String MANAGER_ONLY = "hasAnyRole('GESTIONNAIRE','ADMIN','SUPER_ADMIN','ROOT')";

    private final RecoveryManagerRemittanceService remittanceService;
    private final RecoveryOperationReceiptPdfService receiptPdfService;

    @GetMapping("/remittances/pending-balance")
    @PreAuthorize(RM_OR_MANAGER)
    public ResponseEntity<Response> pendingBalance(@RequestParam(required = false) String recoveryManagerUsername) {
        return ResponseEntity.ok(ResponseUtil.successResponse(remittanceService.getPendingBalance(recoveryManagerUsername)));
    }

    @PostMapping("/remittances")
    @PreAuthorize("hasRole('RECOVERY_MANAGER')")
    public ResponseEntity<Response> submitRemittance(@RequestBody @Valid SubmitRemittanceRequest request) {
        return new ResponseEntity<>(
                ResponseUtil.successResponse(remittanceService.submitRemittance(request)),
                HttpStatus.CREATED);
    }

    @GetMapping("/remittances")
    @PreAuthorize("hasAnyAuthority('ROLE_RECOVERY_MANAGER','ROLE_FINANCE_VIEW','ROLE_FINANCE_REMITTANCE_RECEIVE','ROLE_FINANCE_DEPOSIT_RECEIVE','ROLE_GESTIONNAIRE','ROLE_ADMIN','ROLE_ROOT')")
    public ResponseEntity<Response> searchRemittances(
            @RequestParam(required = false) String recoveryManagerUsername,
            @RequestParam(required = false) RmRemittanceStatus status,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate startDate,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate endDate,
            @PageableDefault(size = 30) Pageable pageable) {
        return ResponseEntity.ok(ResponseUtil.successResponse(
                remittanceService.searchRemittances(recoveryManagerUsername, status, startDate, endDate, pageable)));
    }

    @PostMapping("/remittances/{id}/validate")
    @PreAuthorize(CASH_VALIDATOR)
    public ResponseEntity<Response> validateRemittance(@PathVariable Long id,
                                                       @RequestBody @Valid ValidateRemittanceRequest request) {
        return ResponseEntity.ok(ResponseUtil.successResponse(remittanceService.validateRemittance(id, request)));
    }

    @PostMapping("/remittances/{id}/reject")
    @PreAuthorize(CASH_VALIDATOR)
    public ResponseEntity<Response> rejectRemittance(@PathVariable Long id,
                                                     @RequestBody @Valid RejectRemittanceRequest request) {
        return ResponseEntity.ok(ResponseUtil.successResponse(remittanceService.rejectRemittance(id, request)));
    }

    @GetMapping("/remittances/{id}/receipt/pdf")
    @PreAuthorize("hasAnyAuthority('ROLE_RECOVERY_MANAGER','ROLE_FINANCE_VIEW','ROLE_GESTIONNAIRE','ROLE_ADMIN','ROLE_ROOT')")
    public ResponseEntity<byte[]> remittanceReceiptPdf(@PathVariable Long id) {
        byte[] bytes = receiptPdfService.generateRemittanceReceiptPdf(id);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_PDF);
        headers.setContentDispositionFormData("filename", "bordereau_remise_rm_" + id + ".pdf");
        return new ResponseEntity<>(bytes, headers, HttpStatus.OK);
    }

    @GetMapping("/operations/{id}/receipt/pdf")
    @PreAuthorize(RM_OR_MANAGER)
    public ResponseEntity<byte[]> operationReceiptPdf(@PathVariable Long id) {
        byte[] bytes = receiptPdfService.generateOperationReceiptPdf(id);
        HttpHeaders headers = new HttpHeaders();
        headers.setContentType(MediaType.APPLICATION_PDF);
        headers.setContentDispositionFormData("filename", "recu_recouvrement_" + id + ".pdf");
        return new ResponseEntity<>(bytes, headers, HttpStatus.OK);
    }

    @PostMapping("/operations/{id}/cancel-request")
    @PreAuthorize(RM_OR_MANAGER)
    public ResponseEntity<Response> requestCancel(@PathVariable Long id,
                                                  @RequestBody @Valid CreateCancelRequest request) {
        return new ResponseEntity<>(
                ResponseUtil.successResponse(remittanceService.requestCancellation(id, request)),
                HttpStatus.CREATED);
    }

    @GetMapping("/cancel-requests")
    @PreAuthorize(RM_OR_MANAGER)
    public ResponseEntity<Response> searchCancelRequests(
            @RequestParam(required = false) RmCancelRequestStatus status,
            @PageableDefault(size = 30) Pageable pageable) {
        return ResponseEntity.ok(ResponseUtil.successResponse(remittanceService.searchCancelRequests(status, pageable)));
    }

    @PostMapping("/cancel-requests/{id}/approve")
    @PreAuthorize(MANAGER_ONLY)
    public ResponseEntity<Response> approveCancel(@PathVariable Long id,
                                                  @RequestBody(required = false) DecideCancelRequest decision) {
        return ResponseEntity.ok(ResponseUtil.successResponse(remittanceService.approveCancellation(id, decision)));
    }

    @PostMapping("/cancel-requests/{id}/reject")
    @PreAuthorize(MANAGER_ONLY)
    public ResponseEntity<Response> rejectCancel(@PathVariable Long id,
                                                 @RequestBody(required = false) DecideCancelRequest decision) {
        return ResponseEntity.ok(ResponseUtil.successResponse(remittanceService.rejectCancellation(id, decision)));
    }

    @GetMapping("/receipts/verify/{code}")
    public ResponseEntity<Response> verifyReceipt(@PathVariable String code) {
        return ResponseEntity.ok(ResponseUtil.successResponse(remittanceService.verifyAuthenticityCode(code)));
    }
}
