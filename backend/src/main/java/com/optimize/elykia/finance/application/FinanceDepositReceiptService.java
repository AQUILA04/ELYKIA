package com.optimize.elykia.finance.application;

import com.optimize.elykia.finance.web.dto.DepositAllocationView;
import com.optimize.elykia.finance.web.dto.DepositPaymentView;
import com.optimize.elykia.finance.web.dto.FinanceDepositDetailView;
import com.optimize.elykia.shared.pdf.PdfHtmlRenderer;
import org.springframework.stereotype.Service;

import java.math.BigDecimal;
import java.text.NumberFormat;
import java.time.format.DateTimeFormatter;
import java.util.Locale;

@Service
public class FinanceDepositReceiptService {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final NumberFormat AMOUNT = NumberFormat.getIntegerInstance(Locale.FRANCE);

    private final FinanceDepositService deposits;
    private final PdfHtmlRenderer pdf;

    public FinanceDepositReceiptService(FinanceDepositService deposits, PdfHtmlRenderer pdf) {
        this.deposits = deposits;
        this.pdf = pdf;
    }

    public byte[] pdf(Long id) {
        return pdf.htmlToPdf(html(deposits.detail(id)), "Reçu de versement", PdfHtmlRenderer.FooterStyle.MODERN);
    }

    String html(FinanceDepositDetailView detail) {
        var deposit = detail.deposit();
        StringBuilder rows = new StringBuilder();
        for (DepositAllocationView line : detail.allocations()) {
            rows.append("<tr><td>")
                    .append(line.businessDate().format(DATE))
                    .append("</td><td>")
                    .append(label(line.category()))
                    .append("</td><td style=\"text-align:right\">")
                    .append(money(line.amount()))
                    .append("</td></tr>");
        }
        StringBuilder payments = new StringBuilder();
        for (DepositPaymentView payment : detail.payments()) {
            payments.append("<tr><td>")
                    .append(paymentLabel(payment.mode()))
                    .append("</td><td>")
                    .append(payment.reference() == null ? "" : escape(payment.reference()))
                    .append("</td><td style=\"text-align:right\">")
                    .append(money(payment.amount()))
                    .append("</td></tr>");
        }
        return """
                <html><head><meta charset="utf-8"/></head>
                <body style="font-family:sans-serif;color:#0d1b3e;font-size:12px">
                <div style="height:8px;background:#0a2472"></div>
                <h1 style="color:#0a2472;font-size:22px">Reçu de versement</h1>
                <p>N° %s · %s · reçu par %s</p>
                <p>Commercial : <b>%s</b></p>
                <table width="100%%" cellspacing="0" cellpadding="6" style="border-collapse:collapse">
                <tr style="background:#f2f5fc;color:#0a2472"><th align="left">Jour</th><th align="left">Catégorie</th><th align="right">Montant</th></tr>
                %s
                </table>
                <p style="margin-top:16px"><b>Paiement</b></p>
                <table width="100%%" cellspacing="0" cellpadding="6">%s</table>
                <p>Surplus : %s</p>
                <p style="background:#0a2472;color:#fff;padding:10px;font-size:16px">Total versé : %s</p>
                <p style="color:#94a3b8;font-size:9px">vérif. reçu Elykia %s</p>
                </body></html>
                """.formatted(
                escape(deposit.receiptNumber()),
                deposit.businessDate().format(DATE),
                escape(deposit.receivedBy()),
                escape(deposit.commercialUsername()),
                rows,
                payments,
                money(deposit.surplusAmount()),
                money(deposit.amount()),
                escape(deposit.authenticityCode()));
    }

    private static String money(BigDecimal amount) {
        return AMOUNT.format(amount == null ? BigDecimal.ZERO : amount) + " FCFA";
    }

    private static String label(String category) {
        return switch (category) {
            case "CREDIT" -> "Crédit";
            case "TONTINE" -> "Tontine";
            case "ADHESION" -> "Adhésions";
            case "TONTINE_MEMBERSHIP_FEE" -> "Droit d'entrée tontine";
            case "FIELD_CONTROL" -> "Contrôle terrain";
            default -> category;
        };
    }

    private static String paymentLabel(String mode) {
        return switch (mode) {
            case "CASH" -> "Espèces";
            case "FLOOZ" -> "Flooz";
            case "MIXX_BY_YAS" -> "Mixx by Yas";
            default -> mode;
        };
    }

    private static String escape(String value) {
        if (value == null) {
            return "";
        }
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
    }
}
