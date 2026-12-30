package com.optimize.elykia.carnet.application;

import com.optimize.common.entities.exception.ResourceNotFoundException;
import com.optimize.elykia.carnet.domain.RecoveryManagerOperation;
import com.optimize.elykia.carnet.domain.RecoveryManagerRemittance;
import com.optimize.elykia.carnet.infrastructure.persistence.RecoveryManagerOperationRepository;
import com.optimize.elykia.carnet.infrastructure.persistence.RecoveryManagerRemittanceRepository;
import com.optimize.elykia.shared.pdf.PdfHtmlRenderer;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Génération des reçus PDF authentifiés ({@code ELY-XXXX-XXXX}) pour les encaissements terrain
 * et les bordereaux de remise caisse du Chef de recouvrement.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class RecoveryOperationReceiptPdfService {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final NumberFormat AMOUNT = NumberFormat.getIntegerInstance(Locale.FRANCE);

    private final RecoveryManagerOperationRepository operationRepository;
    private final RecoveryManagerRemittanceRepository remittanceRepository;
    private final PdfHtmlRenderer pdf;

    public byte[] generateOperationReceiptPdf(Long operationId) {
        RecoveryManagerOperation op = operationRepository.findById(operationId)
                .orElseThrow(() -> new ResourceNotFoundException("Opération RM introuvable : " + operationId));
        String html = buildOperationReceiptHtml(op);
        return pdf.htmlToPdf(html, "Reçu d'encaissement recouvrement", PdfHtmlRenderer.FooterStyle.MODERN);
    }

    public byte[] generateRemittanceReceiptPdf(Long remittanceId) {
        RecoveryManagerRemittance rem = remittanceRepository.findById(remittanceId)
                .orElseThrow(() -> new ResourceNotFoundException("Bordereau de remise introuvable : " + remittanceId));
        String html = buildRemittanceReceiptHtml(rem);
        return pdf.htmlToPdf(html, "Bordereau de remise Chef de recouvrement", PdfHtmlRenderer.FooterStyle.MODERN);
    }

    String buildOperationReceiptHtml(RecoveryManagerOperation op) {
        String receiptNo = op.getReceiptNumber() != null ? op.getReceiptNumber() : op.getReference();
        String dateStr = op.getOperationDate() != null ? op.getOperationDate().format(DATE) : "";
        String typeLabel = Boolean.TRUE.equals(op.getIsPartial()) ? "Encaissement partiel" : "Clôture totale";
        String authCode = op.getAuthenticityCode() != null ? op.getAuthenticityCode() : "N/A";
        return """
                <html><head><meta charset="utf-8"/></head>
                <body style="font-family:sans-serif;color:#0d1b3e;font-size:12px">
                <div style="height:8px;background:#0a2472"></div>
                <h1 style="color:#0a2472;font-size:20px">Reçu d'encaissement recouvrement</h1>
                <p>N° <b>%s</b> · Date : %s · Type : <b>%s</b></p>
                <table width="100%%" cellspacing="0" cellpadding="6" style="border-collapse:collapse;margin-top:10px">
                  <tr style="background:#f2f5fc;color:#0a2472"><th align="left">Client</th><th align="left">Réf. Crédit</th><th align="left">Commercial</th></tr>
                  <tr><td>%s</td><td>%s</td><td>%s</td></tr>
                </table>
                <p style="margin-top:12px">Encaissé par (Chef de recouvrement) : <b>%s</b></p>
                <p style="background:#0a2472;color:#fff;padding:10px;font-size:16px">Montant encaissé : %s</p>
                <p style="color:#64748b;font-size:10px">Statut : %s</p>
                <p style="color:#94a3b8;font-size:9px">vérif. reçu Elykia %s</p>
                </body></html>
                """.formatted(
                escape(receiptNo),
                escape(dateStr),
                escape(typeLabel),
                escape(op.getClientName()),
                escape(op.getCreditReference()),
                escape(op.getCommercialUsername()),
                escape(op.getRecoveryManagerUsername()),
                money(op.getAmountCollected()),
                escape(op.getStatus() != null ? op.getStatus().name() : "ACTIVE"),
                escape(authCode));
    }

    String buildRemittanceReceiptHtml(RecoveryManagerRemittance rem) {
        String dateStr = rem.getBusinessDate() != null ? rem.getBusinessDate().format(DATE) : "";
        BigDecimal displayAmount = rem.getReceivedAmount() != null ? rem.getReceivedAmount() : rem.getDeclaredAmount();
        return """
                <html><head><meta charset="utf-8"/></head>
                <body style="font-family:sans-serif;color:#0d1b3e;font-size:12px">
                <div style="height:8px;background:#0a2472"></div>
                <h1 style="color:#0a2472;font-size:20px">Bordereau de remise — Chef de recouvrement</h1>
                <p>Référence : <b>%s</b> · Date : %s · Statut : <b>%s</b></p>
                <p>Chef de recouvrement : <b>%s</b> · Opérations : <b>%d</b></p>
                <p>Validé par : <b>%s</b></p>
                <table width="100%%" cellspacing="0" cellpadding="6" style="border-collapse:collapse;margin-top:10px">
                  <tr style="background:#f2f5fc;color:#0a2472"><th align="left">Attendu</th><th align="left">Déclaré</th><th align="left">Reçu caisse</th><th align="left">Écart</th></tr>
                  <tr><td>%s</td><td>%s</td><td>%s</td><td>%s</td></tr>
                </table>
                <p style="background:#0a2472;color:#fff;padding:10px;font-size:16px;margin-top:14px">Montant remis : %s</p>
                <p style="color:#94a3b8;font-size:9px">vérif. reçu Elykia %s</p>
                </body></html>
                """.formatted(
                escape(rem.getReference()),
                escape(dateStr),
                escape(rem.getStatus() != null ? rem.getStatus().name() : ""),
                escape(rem.getRecoveryManagerUsername()),
                rem.getOperationsCount() != null ? rem.getOperationsCount() : 0,
                escape(rem.getReceivedBy() != null ? rem.getReceivedBy() : "En attente"),
                money(rem.getExpectedAmount()),
                money(rem.getDeclaredAmount()),
                money(rem.getReceivedAmount()),
                money(rem.getGapAmount()),
                money(displayAmount),
                escape(rem.getAuthenticityCode()));
    }

    private static String money(Double amount) {
        return AMOUNT.format(amount != null ? Math.round(amount) : 0L) + " FCFA";
    }

    private static String money(BigDecimal amount) {
        return AMOUNT.format(amount != null ? amount.longValue() : 0L) + " FCFA";
    }

    private static String escape(String value) {
        if (value == null) {
            return "";
        }
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
