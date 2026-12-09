package com.optimize.elykia.tontine.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.entities.exception.ResourceNotFoundException;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.security.agency.AgencyContext;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.client.entity.Client;
import com.optimize.elykia.shared.pdf.PdfDocumentIdentity;
import com.optimize.elykia.shared.pdf.PdfHtmlRenderer;
import com.optimize.elykia.shared.security.CollectorAudienceSecurity;
import com.optimize.elykia.tontine.domain.TontineCollection;
import com.optimize.elykia.tontine.domain.TontineMember;
import com.optimize.elykia.tontine.domain.TontineMoney;
import com.optimize.elykia.tontine.domain.TontineSession;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineCollectionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;

import java.time.format.DateTimeFormatter;
import java.util.Locale;

/**
 * Lot 5 (§5.3 q. 13, règle {@code receipt-authenticity}) : reçu PDF de cotisation tontine à la demande,
 * portant le code d'authenticité {@code ELY-XXXX-XXXX} persisté et vérifiable.
 */
@Service
@RequiredArgsConstructor
public class TontineCollectionReceiptPdfService {

    static final String DOCUMENT_TITLE = "Reçu de cotisation tontine";
    static final String UNKNOWN_MESSAGE = "Ce reçu ne provient pas d'Elykia.";
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    private final TontineCollectionRepository collectionRepository;
    private final TontineDeliveryReferenceService referenceService;
    private final UserService userService;
    private final TemplateEngine templateEngine;
    private final PdfHtmlRenderer pdfHtmlRenderer;

    @Transactional
    public byte[] generate(Long collectionId) {
        TontineCollection collection = collectionRepository.findById(collectionId)
                .orElseThrow(() -> new ResourceNotFoundException("Collecte introuvable."));
        assertCanRead(collection);
        if (!StringUtils.hasText(collection.getAuthenticityCode())) {
            collection.setAuthenticityCode(generateUniqueCode());
            collectionRepository.save(collection);
        }

        TontineMember member = collection.getTontineMember();
        Client client = member != null ? member.getClient() : null;
        TontineSession session = member != null ? member.getTontineSession() : null;

        Context context = new Context();
        PdfDocumentIdentity.applyTo(context, DOCUMENT_TITLE);
        context.setVariable("authenticityCode", collection.getAuthenticityCode());
        context.setVariable("reference", StringUtils.hasText(collection.getReference())
                ? collection.getReference() : "COL-" + collection.getId());
        context.setVariable("clientName", client != null && StringUtils.hasText(client.getFullName())
                ? client.getFullName().trim() : "—");
        context.setVariable("clientPhone", client != null && StringUtils.hasText(client.getPhone())
                ? client.getPhone().trim() : "—");
        context.setVariable("sessionName", session != null && StringUtils.hasText(session.getName())
                ? session.getName() : "—");
        context.setVariable("commercial", StringUtils.hasText(collection.getCommercialUsername())
                ? collection.getCommercialUsername() : "—");
        context.setVariable("cotisationDate", collection.getCotisationDate() != null
                ? DATE.format(collection.getCotisationDate())
                : (collection.getCollectionDate() != null ? DATE.format(collection.getCollectionDate()) : "—"));
        context.setVariable("receivedOn", collection.getReceivedOn() != null
                ? DATE.format(collection.getReceivedOn())
                : (collection.getOperationDate() != null ? DATE.format(collection.getOperationDate()) : "—"));
        context.setVariable("recordedAt", collection.getOperationDate() != null
                ? DATE_TIME.format(collection.getOperationDate()) : "—");
        context.setVariable("amount", TontineMoney.formatFcfa(TontineMoney.of(collection.getAmount())) + " FCFA");
        context.setVariable("societyShare", TontineMoney.formatFcfa(TontineMoney.of(collection.getSocietyShareAmount())) + " FCFA");
        context.setVariable("memberAvailable", TontineMoney.formatFcfa(
                TontineMoney.of(member != null ? member.getAvailableContribution() : null)) + " FCFA");
        context.setVariable("memberTotal", TontineMoney.formatFcfa(
                TontineMoney.of(member != null ? member.getTotalContribution() : null)) + " FCFA");
        context.setVariable("notes", StringUtils.hasText(collection.getNotes()) ? collection.getNotes().trim() : "—");

        String html = templateEngine.process("tontine-collection-receipt", context);
        return pdfHtmlRenderer.htmlToPdf(html, PdfDocumentIdentity.footerLabel(DOCUMENT_TITLE));
    }

    @Transactional(readOnly = true)
    public CollectionReceiptVerification verify(String rawCode) {
        if (!StringUtils.hasText(rawCode)) {
            return unknown();
        }
        String code = rawCode.trim().toUpperCase(Locale.ROOT).replace(" ", "");
        return collectionRepository.findByAuthenticityCode(code)
                .filter(this::canRead)
                .map(c -> {
                    TontineMember member = c.getTontineMember();
                    Client client = member != null ? member.getClient() : null;
                    return new CollectionReceiptVerification(
                            true,
                            "Ce reçu de cotisation est authentique.",
                            c.getAuthenticityCode(),
                            StringUtils.hasText(c.getReference()) ? c.getReference() : "COL-" + c.getId(),
                            client != null ? client.getFullName() : "—",
                            c.getCommercialUsername(),
                            c.getCotisationDate() != null ? DATE.format(c.getCotisationDate()) : "—",
                            c.getReceivedOn() != null ? DATE.format(c.getReceivedOn()) : "—",
                            TontineMoney.formatFcfa(TontineMoney.of(c.getAmount())) + " FCFA",
                            c.getState() != null ? c.getState().name() : "ENABLED");
                })
                .orElseGet(TontineCollectionReceiptPdfService::unknown);
    }

    public String generateUniqueCode() {
        for (int attempt = 0; attempt < 20; attempt++) {
            String candidate = referenceService.resolveAuthenticityCode(null);
            if (!collectionRepository.existsByAuthenticityCode(candidate)) {
                return candidate;
            }
        }
        return referenceService.resolveAuthenticityCode(null);
    }

    private void assertCanRead(TontineCollection collection) {
        if (!canRead(collection)) {
            throw new CustomValidationException("Accès non autorisé à ce reçu de cotisation.");
        }
    }

    private boolean canRead(TontineCollection collection) {
        User current = userService.getCurrentUser();
        if (current == null) {
            return false;
        }
        Long currentAgency = AgencyContext.getCurrentAgencyId();
        TontineSession session = collection.getTontineMember() != null
                ? collection.getTontineMember().getTontineSession()
                : null;
        if (currentAgency != null && session != null && session.getAgencyId() != null
                && !currentAgency.equals(session.getAgencyId())) {
            return false;
        }
        if (CollectorAudienceSecurity.isPromoterOnly(current)) {
            return StringUtils.hasText(collection.getCommercialUsername())
                    && collection.getCommercialUsername().trim().equalsIgnoreCase(current.getUsername());
        }
        return true;
    }

    private static CollectionReceiptVerification unknown() {
        return new CollectionReceiptVerification(false, UNKNOWN_MESSAGE, null, null, null, null, null, null, null, null);
    }

    public record CollectionReceiptVerification(
            boolean found,
            String message,
            String authenticityCode,
            String reference,
            String clientName,
            String commercialUsername,
            String cotisationDate,
            String receivedOn,
            String amount,
            String state) {
    }
}
