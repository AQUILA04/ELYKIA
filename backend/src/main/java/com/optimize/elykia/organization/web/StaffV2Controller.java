package com.optimize.elykia.organization.web;

import com.optimize.elykia.organization.application.StaffContractAlertScheduler;
import com.optimize.elykia.organization.application.StaffContractLifecycleService;
import com.optimize.elykia.organization.application.StaffDirectoryService;
import com.optimize.elykia.organization.domain.StaffAlertLog;
import com.optimize.elykia.organization.domain.StaffChangeHistory;
import com.optimize.elykia.organization.domain.StaffContract;
import com.optimize.elykia.organization.domain.StaffContractAmendment;
import com.optimize.elykia.organization.domain.StaffContractStatus;
import com.optimize.elykia.organization.domain.StaffContractTypeRef;
import com.optimize.elykia.organization.domain.StaffDocument;
import com.optimize.elykia.organization.domain.StaffJobRoleRef;
import com.optimize.elykia.organization.domain.StaffMember;
import com.optimize.elykia.organization.domain.StaffStatus;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.PutMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;
import org.springframework.web.multipart.MultipartFile;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/v2/staff")
@RequiredArgsConstructor
public class StaffV2Controller {

    private static final String VIEW =
            "hasAnyAuthority('ROLE_STAFF_VIEW','ROLE_STAFF_MANAGE','ROLE_ADMIN','ROLE_ROOT')";
    private static final String MANAGE =
            "hasAnyAuthority('ROLE_STAFF_MANAGE','ROLE_ADMIN','ROLE_ROOT')";
    private static final String CONTRACT_DECIDE =
            "hasAnyAuthority('ROLE_STAFF_CONTRACT_DECIDE','ROLE_ADMIN','ROLE_ROOT')";
    private static final String SUSPEND =
            "hasAnyAuthority('ROLE_STAFF_SUSPEND','ROLE_ADMIN','ROLE_ROOT')";
    private static final String SELF =
            "hasAnyAuthority('ROLE_STAFF_SELF_VIEW','ROLE_STAFF_VIEW','ROLE_ADMIN','ROLE_ROOT')";

    private final StaffDirectoryService staffDirectoryService;
    private final StaffContractLifecycleService contractLifecycleService;
    private final StaffContractAlertScheduler alertScheduler;
    private final com.optimize.elykia.organization.application.StaffContractImportService contractImportService;

    @GetMapping("/references")
    @PreAuthorize(SELF)
    public ResponseEntity<StaffReferencesView> references() {
        return ResponseEntity.ok(new StaffReferencesView(
                staffDirectoryService.listJobRoles(),
                staffDirectoryService.listContractTypes()));
    }

    @GetMapping("/my-profile")
    @PreAuthorize(SELF)
    public ResponseEntity<MyStaffProfileView> myProfile() {
        StaffMember member = staffDirectoryService.getMyProfile();
        StaffContract active = staffDirectoryService.getActiveContract(member.getId());
        return ResponseEntity.ok(new MyStaffProfileView(member, active));
    }

    @GetMapping
    @PreAuthorize(VIEW)
    public ResponseEntity<List<StaffMember>> list(
            @RequestParam(required = false) Long agencyId,
            @RequestParam(required = false) StaffStatus status,
            @RequestParam(required = false) String jobRoleCode,
            @RequestParam(required = false) String search) {
        return ResponseEntity.ok(staffDirectoryService.search(agencyId, status, jobRoleCode, search));
    }

    @GetMapping("/by-user/{userId}")
    @PreAuthorize(VIEW)
    public ResponseEntity<StaffMember> getByUser(@PathVariable Long userId) {
        return staffDirectoryService.findByUser(userId)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    @GetMapping("/{id}")
    @PreAuthorize(VIEW)
    public ResponseEntity<StaffMember> get(@PathVariable Long id) {
        return ResponseEntity.ok(staffDirectoryService.getById(id));
    }

    @PostMapping
    @PreAuthorize(MANAGE)
    public ResponseEntity<StaffMember> create(@RequestBody StaffDirectoryService.StaffWriteCommand body) {
        return ResponseEntity.ok(staffDirectoryService.create(body));
    }

    @PutMapping("/{id}")
    @PreAuthorize(MANAGE)
    public ResponseEntity<StaffMember> update(
            @PathVariable Long id,
            @RequestBody StaffDirectoryService.StaffWriteCommand body) {
        return ResponseEntity.ok(staffDirectoryService.update(id, body));
    }

    @PostMapping("/{id}/suspend")
    @PreAuthorize(SUSPEND)
    public ResponseEntity<StaffMember> suspend(
            @PathVariable Long id,
            @RequestBody ReasonRequest body) {
        return ResponseEntity.ok(staffDirectoryService.suspend(id, body != null ? body.reason() : null));
    }

    @PostMapping("/{id}/reactivate")
    @PreAuthorize(SUSPEND)
    public ResponseEntity<StaffMember> reactivate(
            @PathVariable Long id,
            @RequestBody(required = false) ReasonRequest body) {
        return ResponseEntity.ok(staffDirectoryService.reactivate(id, body != null ? body.reason() : null));
    }

    @GetMapping("/{id}/history")
    @PreAuthorize(VIEW)
    public ResponseEntity<List<StaffChangeHistory>> history(@PathVariable Long id) {
        return ResponseEntity.ok(staffDirectoryService.listHistory(id));
    }

    @GetMapping("/{id}/documents")
    @PreAuthorize(VIEW)
    public ResponseEntity<List<StaffDocument>> documents(@PathVariable Long id) {
        return ResponseEntity.ok(staffDirectoryService.listDocuments(id));
    }

    @PostMapping("/{id}/documents")
    @PreAuthorize(MANAGE)
    public ResponseEntity<StaffDocument> addDocument(
            @PathVariable Long id,
            @RequestBody StaffDirectoryService.StaffDocumentCommand body) {
        return ResponseEntity.ok(staffDirectoryService.addDocument(id, body));
    }

    @GetMapping("/contracts/{contractId}")
    @PreAuthorize(VIEW)
    public ResponseEntity<StaffContract> getContract(@PathVariable Long contractId) {
        return ResponseEntity.ok(contractLifecycleService.getById(contractId));
    }

    @PostMapping("/contracts/import")
    @PreAuthorize(MANAGE)
    public ResponseEntity<com.optimize.elykia.organization.application.StaffContractImportService.ImportResult> importContracts(
            @RequestParam("file") MultipartFile file) {
        return ResponseEntity.ok(contractImportService.importWorkbook(file));
    }

    @GetMapping("/contracts")
    @PreAuthorize(VIEW)
    public ResponseEntity<List<StaffContract>> listContracts(
            @RequestParam(required = false) Long agencyId,
            @RequestParam(required = false) Long staffMemberId,
            @RequestParam(required = false) StaffContractStatus status) {
        return ResponseEntity.ok(contractLifecycleService.search(agencyId, staffMemberId, status));
    }

    @PostMapping("/{id}/contracts")
    @PreAuthorize(MANAGE)
    public ResponseEntity<StaffContract> createContract(
            @PathVariable Long id,
            @RequestBody StaffContractLifecycleService.ContractCreateCommand body) {
        return ResponseEntity.ok(contractLifecycleService.createDraft(id, body));
    }

    @PostMapping("/contracts/{contractId}/validate")
    @PreAuthorize(CONTRACT_DECIDE)
    public ResponseEntity<StaffContract> validateContract(@PathVariable Long contractId) {
        return ResponseEntity.ok(contractLifecycleService.validateAndActivate(contractId));
    }

    @PostMapping("/contracts/{contractId}/renew")
    @PreAuthorize(CONTRACT_DECIDE)
    public ResponseEntity<StaffContract> renewContract(
            @PathVariable Long contractId,
            @RequestBody(required = false) RenewContractRequest body) {
        LocalDate start = body != null ? body.newStartDate() : null;
        LocalDate end = body != null ? body.newEndDate() : null;
        BigDecimal salary = body != null ? body.newBaseSalary() : null;
        return ResponseEntity.ok(contractLifecycleService.renew(contractId, start, end, salary));
    }

    @PostMapping("/contracts/{contractId}/terminate")
    @PreAuthorize(CONTRACT_DECIDE)
    public ResponseEntity<StaffContract> terminateContract(
            @PathVariable Long contractId,
            @RequestBody TerminateContractRequest body) {
        return ResponseEntity.ok(contractLifecycleService.terminate(
                contractId,
                body != null ? body.terminatedAt() : null,
                body != null ? body.reason() : null));
    }

    @GetMapping("/contracts/{contractId}/amendments")
    @PreAuthorize(VIEW)
    public ResponseEntity<List<StaffContractAmendment>> listAmendments(@PathVariable Long contractId) {
        return ResponseEntity.ok(contractLifecycleService.listAmendments(contractId));
    }

    @PostMapping("/contracts/{contractId}/amendments")
    @PreAuthorize(MANAGE)
    public ResponseEntity<StaffContractAmendment> createAmendment(
            @PathVariable Long contractId,
            @RequestBody StaffContractLifecycleService.AmendmentCommand body) {
        return ResponseEntity.ok(contractLifecycleService.requestAmendment(contractId, body));
    }

    @PostMapping("/contracts/amendments/{amendmentId}/decide")
    @PreAuthorize(CONTRACT_DECIDE)
    public ResponseEntity<StaffContractAmendment> decideAmendment(
            @PathVariable Long amendmentId,
            @RequestBody DecideAmendmentRequest body) {
        return ResponseEntity.ok(contractLifecycleService.decideAmendment(
                amendmentId,
                body != null && body.approved(),
                body != null ? body.decisionNote() : null));
    }

    @GetMapping("/alerts")
    @PreAuthorize(VIEW)
    public ResponseEntity<List<StaffAlertLog>> listAlerts() {
        return ResponseEntity.ok(alertScheduler.listRecentAlerts());
    }

    @PostMapping("/alerts/scan")
    @PreAuthorize(MANAGE)
    public ResponseEntity<Map<String, Integer>> triggerAlertScan() {
        return ResponseEntity.ok(Map.of("emitted", alertScheduler.scanAndEmitAlerts()));
    }

    public record StaffReferencesView(List<StaffJobRoleRef> jobRoles, List<StaffContractTypeRef> contractTypes) {}
    public record MyStaffProfileView(StaffMember member, StaffContract activeContract) {}
    public record ReasonRequest(String reason) {}
    public record RenewContractRequest(LocalDate newStartDate, LocalDate newEndDate, BigDecimal newBaseSalary) {}
    public record TerminateContractRequest(LocalDate terminatedAt, String reason) {}
    public record DecideAmendmentRequest(boolean approved, String decisionNote) {}
}
