package com.optimize.elykia.payroll.web;

import com.optimize.elykia.organization.domain.StaffPaymentMode;
import com.optimize.elykia.payroll.application.CommissionScaleService;
import com.optimize.elykia.payroll.application.DailyEarningsCalculator;
import com.optimize.elykia.payroll.application.PayrollDeductionService;
import com.optimize.elykia.payroll.application.PayrollDisputeQueryService;
import com.optimize.elykia.payroll.application.PayrollDisputeQueryService.DisputeView;
import com.optimize.elykia.payroll.application.PayrollRateOverrideService;
import com.optimize.elykia.payroll.application.PayrollRunService;
import com.optimize.elykia.payroll.application.DebtSalaryDeductionService;
import com.optimize.elykia.payroll.application.PayrollPdfService;
import com.optimize.elykia.payroll.application.StaffExitSettlementService;
import com.optimize.elykia.payroll.domain.PayrollContractRateOverride;
import com.optimize.elykia.payroll.domain.PayrollDailyEarning;
import com.optimize.elykia.payroll.domain.PayrollDeductionItem;
import com.optimize.elykia.payroll.domain.PayrollDisputeStatus;
import com.optimize.elykia.payroll.domain.PayrollEarningAdjustment;
import com.optimize.elykia.payroll.domain.PayrollPayment;
import com.optimize.elykia.payroll.domain.PayrollPayslip;
import com.optimize.elykia.payroll.domain.PayrollRoleScale;
import com.optimize.elykia.payroll.domain.PayrollRun;
import com.optimize.elykia.payroll.domain.PayrollSalaryAdvance;
import com.optimize.elykia.payroll.domain.PayrollScaleHistory;
import com.optimize.elykia.payroll.domain.PayrollScaleStatus;
import com.optimize.elykia.payroll.domain.PayrollStaffLoan;
import com.optimize.elykia.payroll.domain.StaffExitSettlement;
import lombok.RequiredArgsConstructor;
import org.springframework.format.annotation.DateTimeFormat;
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

import java.math.BigDecimal;
import java.time.LocalDate;
import java.util.List;

@RestController
@RequestMapping("/api/v2/payroll")
@RequiredArgsConstructor
public class PayrollV2Controller {

    private static final String SETTINGS =
            "hasAnyAuthority('ROLE_PAYROLL_SETTINGS','ROLE_ADMIN','ROLE_ROOT')";
    private static final String PREPARE =
            "hasAnyAuthority('ROLE_PAYROLL_PREPARE','ROLE_PAYROLL_VALIDATE','ROLE_ADMIN','ROLE_ROOT')";
    private static final String VALIDATE =
            "hasAnyAuthority('ROLE_PAYROLL_VALIDATE','ROLE_ADMIN','ROLE_ROOT')";
    private static final String PAY =
            "hasAnyAuthority('ROLE_PAYROLL_PAY','ROLE_ADMIN','ROLE_ROOT')";
    private static final String AUDIT =
            "hasAnyAuthority('ROLE_PAYROLL_AUDIT','ROLE_PAYROLL_PREPARE','ROLE_PAYROLL_VALIDATE','ROLE_ADMIN','ROLE_ROOT')";
    private static final String SELF =
            "hasAnyAuthority('ROLE_STAFF_SELF_VIEW','ROLE_ADMIN','ROLE_ROOT')";

    private final CommissionScaleService commissionScaleService;
    private final DailyEarningsCalculator dailyEarningsCalculator;
    private final com.optimize.elykia.payroll.application.DailyEarningsVolumeService dailyEarningsVolumeService;
    private final PayrollDeductionService deductionService;
    private final PayrollRunService payrollRunService;
    private final StaffExitSettlementService exitSettlementService;
    private final PayrollPdfService payrollPdfService;
    private final DebtSalaryDeductionService debtSalaryDeductionService;
    private final PayrollDisputeQueryService disputeQueryService;
    private final PayrollRateOverrideService rateOverrideService;

    // ─── Self-service (RG-28) ────────────────────────────────────────────────
    @GetMapping("/my-remuneration")
    @PreAuthorize(SELF)
    public ResponseEntity<PayrollRunService.MyRemunerationView> myRemuneration(
            @RequestParam(required = false) String month) {
        return ResponseEntity.ok(payrollRunService.getMyRemuneration(month));
    }

    @PostMapping("/my-remuneration/advances")
    @PreAuthorize(SELF)
    public ResponseEntity<PayrollRunService.MyAdvanceView> requestMyAdvance(@RequestBody MyAdvanceRequest body) {
        return ResponseEntity.ok(PayrollRunService.MyAdvanceView.of(deductionService.requestMyAdvance(
                body.payrollMonth(), body.amount(), body.reason(), body.clientRequestId())));
    }

    @GetMapping("/my-remuneration/disputes")
    @PreAuthorize(SELF)
    public ResponseEntity<List<DisputeView>> myDisputes() {
        return ResponseEntity.ok(disputeQueryService.listMine());
    }

    @PostMapping("/my-remuneration/disputes")
    @PreAuthorize(SELF)
    public ResponseEntity<DisputeView> openMyDispute(@RequestBody OpenDisputeRequest body) {
        return ResponseEntity.ok(disputeQueryService.view(dailyEarningsCalculator.openMyDispute(
                body.dailyEarningId(), body.reason(), body.expectedAmount())));
    }

    @GetMapping("/my-remuneration/payslips/{payslipId}/pdf")
    @PreAuthorize(SELF)
    public ResponseEntity<byte[]> myPayslipPdf(@PathVariable Long payslipId) {
        return ResponseEntity.ok()
                .header("Content-Type", "application/pdf")
                .body(payrollPdfService.myPayslip(payslipId));
    }

    // ─── Barèmes & Simulateur ────────────────────────────────────────────────
    @GetMapping("/scales")
    @PreAuthorize(AUDIT)
    public ResponseEntity<List<PayrollRoleScale>> listScales(
            @RequestParam(required = false) Long agencyId,
            @RequestParam(required = false) String jobRoleCode,
            @RequestParam(required = false) PayrollScaleStatus status) {
        return ResponseEntity.ok(commissionScaleService.search(agencyId, jobRoleCode, status));
    }

    @PostMapping("/scales")
    @PreAuthorize(SETTINGS)
    public ResponseEntity<PayrollRoleScale> createScale(@RequestBody CommissionScaleService.ScaleWriteCommand body) {
        return ResponseEntity.ok(commissionScaleService.createDraft(body));
    }

    @PostMapping("/scales/{id}/activate")
    @PreAuthorize(SETTINGS)
    public ResponseEntity<PayrollRoleScale> activateScale(@PathVariable Long id) {
        return ResponseEntity.ok(commissionScaleService.activate(id));
    }

    @PostMapping("/scales/{id}/archive")
    @PreAuthorize(SETTINGS)
    public ResponseEntity<PayrollRoleScale> archiveScale(@PathVariable Long id) {
        return ResponseEntity.ok(commissionScaleService.archive(id));
    }

    @GetMapping("/scales/{id}/history")
    @PreAuthorize(AUDIT)
    public ResponseEntity<List<PayrollScaleHistory>> scaleHistory(@PathVariable Long id) {
        return ResponseEntity.ok(commissionScaleService.history(id));
    }

    @GetMapping("/scales/overrides")
    @PreAuthorize(AUDIT)
    public ResponseEntity<List<PayrollContractRateOverride>> listOverrides(@RequestParam Long contractId) {
        return ResponseEntity.ok(rateOverrideService.list(contractId));
    }

    @PostMapping("/scales/overrides/{id}/stop")
    @PreAuthorize(SETTINGS)
    public ResponseEntity<PayrollContractRateOverride> stopOverride(@PathVariable Long id) {
        return ResponseEntity.ok(rateOverrideService.stop(id));
    }

    @PostMapping("/scales/overrides")
    @PreAuthorize(SETTINGS)
    public ResponseEntity<PayrollContractRateOverride> saveOverride(
            @RequestBody CommissionScaleService.OverrideWriteCommand body) {
        return ResponseEntity.ok(rateOverrideService.create(body));
    }

    @PostMapping("/scales/simulate")
    @PreAuthorize(AUDIT)
    public ResponseEntity<CommissionScaleService.SimulationResult> simulateScale(
            @RequestBody CommissionScaleService.SimulationRequest body) {
        return ResponseEntity.ok(commissionScaleService.simulate(body));
    }

    // ─── Gains quotidiens, ajustements & contestations ───────────────────────
    @GetMapping("/daily-earnings")
    @PreAuthorize(AUDIT)
    public ResponseEntity<List<PayrollDailyEarning>> listDailyEarnings(
            @RequestParam(required = false) Long agencyId,
            @RequestParam(required = false) Long staffMemberId,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate from,
            @RequestParam(required = false) @DateTimeFormat(iso = DateTimeFormat.ISO.DATE) LocalDate to) {
        return ResponseEntity.ok(dailyEarningsCalculator.listEarnings(agencyId, staffMemberId, from, to));
    }

    @PostMapping("/daily-earnings/compute")
    @PreAuthorize(PREPARE)
    public ResponseEntity<PayrollDailyEarning> computeDailyEarning(
            @RequestBody DailyEarningsCalculator.ComputeDailyEarningCommand body) {
        if (body.activityVolumes() != null && !body.activityVolumes().isEmpty()) {
            throw new com.optimize.common.entities.exception.CustomValidationException(
                    "Les volumes du jour sont lus sur les ventes et les mises. Ils ne se saisissent plus.");
        }
        PayrollDailyEarning earning = dailyEarningsVolumeService.recompute(body.staffMemberId(), body.businessDate());
        if (earning == null) {
            throw new com.optimize.common.entities.exception.CustomValidationException(
                    "Aucune vente ni mise enregistrée pour cette journée : le gain n'est pas calculé.");
        }
        return ResponseEntity.ok(earning);
    }

    @PostMapping("/daily-earnings/adjustments")
    @PreAuthorize(PREPARE)
    public ResponseEntity<PayrollEarningAdjustment> recordAdjustment(
            @RequestBody DailyEarningsCalculator.AdjustmentCommand body) {
        return ResponseEntity.ok(dailyEarningsCalculator.recordAdjustment(body));
    }

    @GetMapping("/disputes")
    @PreAuthorize(AUDIT)
    public ResponseEntity<List<DisputeView>> listDisputes(
            @RequestParam(required = false) PayrollDisputeStatus status) {
        return ResponseEntity.ok(disputeQueryService.list(status));
    }

    @PostMapping("/disputes/{id}/resolve")
    @PreAuthorize(VALIDATE)
    public ResponseEntity<DisputeView> resolveDispute(
            @PathVariable Long id,
            @RequestBody ResolveDisputeRequest body) {
        return ResponseEntity.ok(disputeQueryService.view(dailyEarningsCalculator.resolveDispute(
                id, body.approved(), body.resolutionNote(), body.adjustmentAmount())));
    }

    // ─── Avances, Prêts & Retenues ───────────────────────────────────────────
    @GetMapping("/advances")
    @PreAuthorize(AUDIT)
    public ResponseEntity<List<PayrollSalaryAdvance>> listAdvances(
            @RequestParam(required = false) Long agencyId,
            @RequestParam(required = false) String month) {
        return ResponseEntity.ok(deductionService.listAdvances(agencyId, month));
    }

    @PostMapping("/advances")
    @PreAuthorize(PREPARE)
    public ResponseEntity<PayrollSalaryAdvance> createAdvance(@RequestBody CreateAdvanceRequest body) {
        return ResponseEntity.ok(deductionService.requestAdvance(
                body.staffMemberId(), body.payrollMonth(), body.amount(), body.reason()));
    }

    @PostMapping("/advances/{id}/decide")
    @PreAuthorize(VALIDATE)
    public ResponseEntity<PayrollSalaryAdvance> decideAdvance(
            @PathVariable Long id,
            @RequestBody DecideBooleanRequest body) {
        return ResponseEntity.ok(deductionService.decideAdvance(id, body != null && body.approved()));
    }

    @PostMapping("/advances/{id}/disburse")
    @PreAuthorize(PAY)
    public ResponseEntity<PayrollSalaryAdvance> disburseAdvance(
            @PathVariable Long id,
            @RequestBody(required = false) DisburseRequest body) {
        return ResponseEntity.ok(deductionService.disburseAdvance(id, body != null ? body.paymentMode() : null));
    }

    @GetMapping("/loans")
    @PreAuthorize(AUDIT)
    public ResponseEntity<List<PayrollStaffLoan>> listLoans(@RequestParam(required = false) Long agencyId) {
        return ResponseEntity.ok(deductionService.listLoans(agencyId));
    }

    @PostMapping("/loans")
    @PreAuthorize(VALIDATE)
    public ResponseEntity<PayrollStaffLoan> createLoan(@RequestBody PayrollDeductionService.LoanCreateCommand body) {
        return ResponseEntity.ok(deductionService.createLoan(body));
    }

    @GetMapping("/deductions")
    @PreAuthorize(AUDIT)
    public ResponseEntity<List<PayrollDeductionItem>> listDeductions(
            @RequestParam(required = false) Long agencyId,
            @RequestParam(required = false) String month) {
        return ResponseEntity.ok(deductionService.listDeductions(agencyId, month));
    }

    @PostMapping("/deductions")
    @PreAuthorize(PREPARE)
    public ResponseEntity<PayrollDeductionItem> createDeduction(
            @RequestBody PayrollDeductionService.DeductionCreateCommand body) {
        return ResponseEntity.ok(deductionService.createDeduction(body));
    }

    // ─── Campagnes de paie, Bulletins & Paiements ────────────────────────────
    @GetMapping("/runs")
    @PreAuthorize(AUDIT)
    public ResponseEntity<List<PayrollRun>> listRuns(@RequestParam(required = false) Long agencyId) {
        return ResponseEntity.ok(payrollRunService.listRuns(agencyId));
    }

    @PostMapping("/runs/prepare")
    @PreAuthorize(PREPARE)
    public ResponseEntity<PayrollRun> prepareRun(@RequestBody PrepareRunRequest body) {
        return ResponseEntity.ok(payrollRunService.prepare(
                body != null ? body.agencyId() : null,
                body != null ? body.payrollMonth() : null,
                body != null ? body.notes() : null));
    }

    @PostMapping("/runs/{runId}/validate")
    @PreAuthorize(VALIDATE)
    public ResponseEntity<PayrollRun> validateRun(@PathVariable Long runId) {
        return ResponseEntity.ok(payrollRunService.validate(runId));
    }

    @PostMapping("/runs/{runId}/refresh")
    @PreAuthorize(PREPARE)
    public ResponseEntity<PayrollRun> refreshRun(@PathVariable Long runId) {
        return ResponseEntity.ok(payrollRunService.refresh(runId));
    }

    @GetMapping("/runs/{runId}/payslips")
    @PreAuthorize(AUDIT)
    public ResponseEntity<List<PayrollPayslip>> listPayslips(@PathVariable Long runId) {
        return ResponseEntity.ok(payrollRunService.listPayslips(runId));
    }

    @GetMapping("/runs/{runId}/payments")
    @PreAuthorize(AUDIT)
    public ResponseEntity<List<PayrollPayment>> listPayments(@PathVariable Long runId) {
        return ResponseEntity.ok(payrollRunService.listPayments(runId));
    }

    @GetMapping("/payslips/{payslipId}/pdf")
    @PreAuthorize(AUDIT)
    public ResponseEntity<byte[]> payslipPdf(@PathVariable Long payslipId) {
        return ResponseEntity.ok()
                .header("Content-Type", "application/pdf")
                .body(payrollPdfService.payslip(payslipId));
    }

    @GetMapping("/runs/{runId}/ledger.pdf")
    @PreAuthorize(AUDIT)
    public ResponseEntity<byte[]> ledgerPdf(@PathVariable Long runId) {
        return ResponseEntity.ok()
                .header("Content-Type", "application/pdf")
                .body(payrollPdfService.ledger(runId));
    }

    @GetMapping("/payslips/verify")
    @PreAuthorize(AUDIT)
    public ResponseEntity<com.optimize.elykia.payroll.domain.PayrollPayslip> verifyPayslip(
            @RequestParam String code) {
        return ResponseEntity.ok(payrollPdfService.verify(code));
    }

    @GetMapping("/exit-settlements/{id}/pdf")
    @PreAuthorize(AUDIT)
    public ResponseEntity<byte[]> exitPdf(@PathVariable Long id) {
        return ResponseEntity.ok()
                .header("Content-Type", "application/pdf")
                .body(payrollPdfService.exitSettlement(id));
    }

    @PostMapping("/debts/{debtId}/salary-deduction")
    @PreAuthorize(PREPARE)
    public ResponseEntity<PayrollDeductionItem> salaryDeduction(
            @PathVariable Long debtId,
            @RequestBody(required = false) SalaryDeductionRequest body) {
        return ResponseEntity.ok(debtSalaryDeductionService.schedule(
                debtId,
                body != null ? body.amount() : null,
                body != null ? body.payrollMonth() : null));
    }

    @PostMapping("/payslips/{payslipId}/pay")
    @PreAuthorize(PAY)
    public ResponseEntity<PayrollPayment> payPayslip(
            @PathVariable Long payslipId,
            @RequestBody PayPayslipRequest body) {
        return ResponseEntity.ok(payrollRunService.payPayslip(
                payslipId,
                body != null ? body.paymentMode() : StaffPaymentMode.CASH,
                body != null ? body.amount() : null,
                body != null ? body.externalReference() : null,
                body != null ? body.notes() : null));
    }

    // ─── Solde de tout compte (sortie personnel) ─────────────────────────────
    @GetMapping("/exit-settlements")
    @PreAuthorize(AUDIT)
    public ResponseEntity<List<StaffExitSettlement>> listExitSettlements(
            @RequestParam(required = false) Long agencyId) {
        return ResponseEntity.ok(exitSettlementService.list(agencyId));
    }

    @PostMapping("/exit-settlements")
    @PreAuthorize(PREPARE)
    public ResponseEntity<StaffExitSettlement> createExitSettlement(
            @RequestBody StaffExitSettlementService.ExitSettlementCommand body) {
        return ResponseEntity.ok(exitSettlementService.createDraft(body));
    }

    @PutMapping("/exit-settlements/{id}")
    @PreAuthorize(PREPARE)
    public ResponseEntity<StaffExitSettlement> updateExitSettlement(
            @PathVariable Long id,
            @RequestBody StaffExitSettlementService.ExitSettlementCommand body) {
        return ResponseEntity.ok(exitSettlementService.updateChecklist(id, body));
    }

    @PostMapping("/exit-settlements/{id}/validate")
    @PreAuthorize(VALIDATE)
    public ResponseEntity<StaffExitSettlement> validateExitSettlement(@PathVariable Long id) {
        return ResponseEntity.ok(exitSettlementService.validate(id));
    }

    @PostMapping("/exit-settlements/{id}/pay")
    @PreAuthorize(PAY)
    public ResponseEntity<StaffExitSettlement> payExitSettlement(
            @PathVariable Long id,
            @RequestBody(required = false) DisburseRequest body) {
        return ResponseEntity.ok(exitSettlementService.markPaid(id, body != null ? body.paymentMode() : null));
    }

    public record MyAdvanceRequest(String payrollMonth, BigDecimal amount, String reason, String clientRequestId) {}
    public record CreateAdvanceRequest(Long staffMemberId, String payrollMonth, BigDecimal amount, String reason) {}
    public record OpenDisputeRequest(Long dailyEarningId, String reason, BigDecimal expectedAmount) {}
    public record ResolveDisputeRequest(boolean approved, String resolutionNote, BigDecimal adjustmentAmount) {}
    public record DisburseRequest(StaffPaymentMode paymentMode) {}
    public record DecideBooleanRequest(boolean approved) {}
    public record PrepareRunRequest(Long agencyId, String payrollMonth, String notes) {}
    public record PayPayslipRequest(StaffPaymentMode paymentMode, BigDecimal amount, String externalReference, String notes) {}
    public record SalaryDeductionRequest(BigDecimal amount, String payrollMonth) {}
}
