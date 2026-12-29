package com.optimize.elykia.payroll.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.entities.exception.ResourceNotFoundException;
import com.optimize.elykia.payroll.domain.PayrollPayslip;
import com.optimize.elykia.payroll.domain.PayrollPayslipLine;
import com.optimize.elykia.payroll.domain.PayrollRun;
import com.optimize.elykia.payroll.domain.StaffExitSettlement;
import com.optimize.elykia.payroll.infrastructure.persistence.PayrollPayslipRepository;
import com.optimize.elykia.shared.pdf.PdfHtmlRenderer;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class PayrollPdfService {

    private final PayrollRunService payrollRunService;
    private final PayrollPayslipRepository payslipRepository;
    private final StaffExitSettlementService exitSettlementService;
    private final PdfHtmlRenderer pdf;

    public byte[] payslip(Long payslipId) {
        PayrollPayslip slip = payslipRepository.findById(payslipId)
                .orElseThrow(() -> new ResourceNotFoundException("Bulletin de paie introuvable."));
        payrollRunService.getRun(slip.getPayrollRunId());
        return renderPayslip(slip);
    }

    public byte[] myPayslip(Long payslipId) {
        return renderPayslip(payrollRunService.requireVisibleOwnPayslip(payslipId));
    }

    /** Rendu du bulletin déjà autorisé (audit agence ou self-service du titulaire). */
    public byte[] renderPayslip(PayrollPayslip slip) {
        StringBuilder lines = new StringBuilder();
        for (PayrollPayslipLine line : slip.getLines()) {
            lines.append("<tr><td>").append(escape(line.getLabel())).append("</td><td>")
                    .append(line.getAmount()).append("</td></tr>");
        }
        String html = """
                <html><body style="font-family:sans-serif;font-size:12px">
                <h1>Bulletin de paie</h1>
                <p>%s — %s</p>
                <p>Mois %s · Poste %s</p>
                <table border="1" cellspacing="0" cellpadding="4">
                <tr><th>Libellé</th><th>Montant (FCFA)</th></tr>
                %s
                </table>
                <p>Brut : %s · Retenues : %s · Net : %s</p>
                <p>Code d'authenticité : <strong>%s</strong></p>
                </body></html>
                """.formatted(
                escape(slip.getMatricule()), escape(slip.getStaffFullName()),
                escape(slip.getPayrollMonth()), escape(slip.getJobRoleCode()),
                lines, slip.getGrossTotal(), slip.getDeductionsTotal(), slip.getNetPayable(),
                escape(slip.getAuthenticityCode()));
        return pdf.htmlToPdf(html, slip.getAuthenticityCode(), PdfHtmlRenderer.FooterStyle.MODERN);
    }

    public byte[] ledger(Long runId) {
        PayrollRun run = payrollRunService.getRun(runId);
        StringBuilder rows = new StringBuilder();
        for (PayrollPayslip slip : payrollRunService.listPayslips(runId)) {
            rows.append("<tr><td>").append(escape(slip.getMatricule())).append("</td><td>")
                    .append(escape(slip.getStaffFullName())).append("</td><td>")
                    .append(slip.getGrossTotal()).append("</td><td>")
                    .append(slip.getDeductionsTotal()).append("</td><td>")
                    .append(slip.getNetPayable()).append("</td><td>")
                    .append(slip.getPaidAmount()).append("</td><td>")
                    .append(escape(slip.getAuthenticityCode())).append("</td></tr>");
        }
        String html = """
                <html><body style="font-family:sans-serif;font-size:12px">
                <h1>Livre de paie %s</h1>
                <p>Mois %s · Effectif %s · Net %s · Payé %s</p>
                <table border="1" cellspacing="0" cellpadding="4">
                <tr><th>Matricule</th><th>Collaborateur</th><th>Brut</th><th>Retenues</th><th>Net</th><th>Payé</th><th>Code</th></tr>
                %s
                </table>
                </body></html>
                """.formatted(escape(run.getReference()), escape(run.getPayrollMonth()),
                run.getStaffCount(), run.getTotalNet(), run.getTotalPaid(), rows);
        return pdf.htmlToPdf(html, run.getReference(), PdfHtmlRenderer.FooterStyle.MODERN);
    }

    public byte[] exitSettlement(Long id) {
        StaffExitSettlement settlement = exitSettlementService.getById(id);
        String html = """
                <html><body style="font-family:sans-serif;font-size:12px">
                <h1>Solde de tout compte</h1>
                <p>Collaborateur %s · Date de sortie %s</p>
                <p>Motif : %s</p>
                <p>Salaire proratisé : %s · Commissions : %s · Avoir : %s · Indemnité : %s · Retenues : %s</p>
                <p>Net : %s FCFA · Statut : %s</p>
                </body></html>
                """.formatted(settlement.getStaffMemberId(), settlement.getExitDate(),
                escape(settlement.getExitReason()), settlement.getProratedSalary(),
                settlement.getUnpaidCommissions(), settlement.getCreditBalanceRefund(),
                settlement.getExitIndemnity(), settlement.getRemainingDeductions(),
                settlement.getNetExitAmount(), settlement.getStatus());
        return pdf.htmlToPdf(html, "EXIT-" + settlement.getId(), PdfHtmlRenderer.FooterStyle.MODERN);
    }

    public PayrollPayslip verify(String code) {
        if (!StringUtils.hasText(code)) {
            throw new CustomValidationException("Le code d'authenticité est obligatoire.");
        }
        return payslipRepository.findByAuthenticityCodeIgnoreCase(code.trim())
                .orElseThrow(() -> new ResourceNotFoundException("Aucun bulletin ne porte ce code."));
    }

    private static String escape(String value) {
        if (value == null) {
            return "";
        }
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
