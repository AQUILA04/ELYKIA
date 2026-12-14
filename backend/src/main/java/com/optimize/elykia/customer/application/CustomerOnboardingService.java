package com.optimize.elykia.customer.application;

import com.optimize.common.entities.enums.State;
import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.entities.util.Converter;
import com.optimize.elykia.client.entity.Client;
import com.optimize.elykia.client.enumeration.ClientActivationStatus;
import com.optimize.elykia.client.enumeration.PhotoType;
import com.optimize.elykia.client.repository.ClientRepository;
import com.optimize.elykia.client.service.ClientService;
import com.optimize.elykia.customer.web.dto.CustomerIdDocumentRequest;
import com.optimize.elykia.customer.web.dto.CustomerInitialDepositDto;
import com.optimize.elykia.customer.web.dto.CustomerInitialDepositRequest;
import com.optimize.elykia.customer.web.dto.CustomerMobileMoneyRecipientDto;
import com.optimize.elykia.customer.web.dto.CustomerOnboardingStatusDto;
import com.optimize.elykia.customer.domain.CustomerInitialDepositSubmission;
import com.optimize.elykia.customer.domain.CustomerPaymentProof;
import com.optimize.elykia.customer.domain.CustomerSubmissionStatus;
import com.optimize.elykia.customer.domain.PaymentProofLinkedType;
import com.optimize.elykia.customer.infrastructure.persistence.CustomerInitialDepositSubmissionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.EnumSet;
import java.util.List;
import java.util.Objects;
import java.util.Optional;

@Service
@RequiredArgsConstructor
@Transactional
public class CustomerOnboardingService {

    private static final EnumSet<CustomerSubmissionStatus> ACTIVE_DEPOSIT_STATUSES =
            EnumSet.of(CustomerSubmissionStatus.INITIE, CustomerSubmissionStatus.VALIDE);

    private final CustomerContextService contextService;
    private final ClientRepository clientRepository;
    private final ClientService clientService;
    private final CustomerInitialDepositSubmissionRepository depositRepository;
    private final CommercialMobileMoneyConfigService commercialMobileMoneyConfigService;
    private final PaymentProofService paymentProofService;

    @Transactional(readOnly = true)
    public CustomerOnboardingStatusDto getStatus() {
        Client client = contextService.requireClient(contextService.currentUsername());
        return toStatus(client);
    }

    public CustomerOnboardingStatusDto uploadIdDocument(CustomerIdDocumentRequest request) {
        Client client = contextService.requireClient(contextService.currentUsername());
        assertPendingOrActiveForKyc(client);

        byte[] cardBytes = Converter.convertToByteImage(Objects.requireNonNull(request.getCardPhoto()));
        if (cardBytes == null || cardBytes.length == 0) {
            throw new CustomValidationException("La photo de la pièce d'identité est obligatoire.");
        }
        if (StringUtils.hasText(request.getCardType())) {
            client.setCardType(request.getCardType().trim());
        }
        if (StringUtils.hasText(request.getCardID())) {
            String cardId = request.getCardID().trim();
            if (clientRepository.existsByCardIDAndIdNot(cardId, client.getId())) {
                throw new CustomValidationException("Ce numéro de pièce d'identité est déjà utilisé.");
            }
            client.setCardID(cardId);
        }
        clientRepository.save(client);
        clientService.uploadPhotoWithThumb(client.getId(), cardBytes, PhotoType.CARD);
        return toStatus(clientRepository.findById(client.getId()).orElse(client));
    }

    @Transactional(readOnly = true)
    public CustomerMobileMoneyRecipientDto getInitialDepositRecipients() {
        Client client = contextService.requireClient(contextService.currentUsername());
        assertPending(client);
        return commercialMobileMoneyConfigService.resolveForCollector(client.getCollector());
    }

    public CustomerInitialDepositDto submitInitialDeposit(CustomerInitialDepositRequest request) {
        Client client = contextService.requireClient(contextService.currentUsername());
        assertPending(client);
        if (depositRepository.existsActiveForClient(client.getId(), ACTIVE_DEPOSIT_STATUSES, State.ENABLED)) {
            throw new CustomValidationException(
                    "Une déclaration de dépôt initial est déjà en cours ou validée.");
        }
        CustomerPaymentProof proof = paymentProofService.requireUnlinkedOwned(
                client.getId(), request.getPaymentProofId());
        CustomerInitialDepositSubmission submission = new CustomerInitialDepositSubmission();
        submission.setClientId(client.getId());
        submission.setMobileMoneyPhone(request.getMobileMoneyPhone().trim());
        submission.setMobileMoneyAmount(request.getMobileMoneyAmount());
        submission.setMobileMoneyReference(request.getMobileMoneyReference().trim());
        submission.setNotes(StringUtils.hasText(request.getNotes()) ? request.getNotes().trim() : null);
        submission.setStatus(CustomerSubmissionStatus.INITIE);
        submission.setCreatedBy(contextService.currentUsername());
        submission.setState(State.ENABLED);
        if (proof != null) {
            submission.setPaymentProofId(proof.getId());
        }
        submission = depositRepository.save(submission);
        paymentProofService.link(proof, PaymentProofLinkedType.INITIAL_DEPOSIT, submission.getId());
        return toDepositDto(submission);
    }

    @Transactional(readOnly = true)
    public Optional<CustomerInitialDepositDto> getInitialDeposit() {
        Client client = contextService.requireClient(contextService.currentUsername());
        return latestDeposit(client.getId()).map(this::toDepositDto);
    }

    /** Code d'erreur stable renvoyé à l'espace client lorsqu'un renouvellement de dossier est requis. */
    public static final String CLIENT_RENEWAL_REQUIRED = "CLIENT_RENEWAL_REQUIRED";

    /**
     * Consultation (achats, tontines, paiements d'une opération existante) : seuls les comptes en attente ou
     * refusés sont bloqués. Un client {@code DORMANT}/{@code ARCHIVED} conserve la lecture et l'encaissement (CH-04 B).
     */
    public void assertPortalFeatureAllowed(Client client) {
        if (client == null) {
            return;
        }
        if (client.isActivationRejected()) {
            throw new CustomValidationException("Inscription refusée. Contactez votre agence.");
        }
        if (client.isActivationPending()) {
            throw new CustomValidationException(
                    "Votre compte est en attente de validation. Complétez votre dossier ou effectuez un dépôt initial.");
        }
    }

    /**
     * Nouvelle commande, adhésion tontine ou déclaration d'adhésion : exige un client {@code ACTIVE}. Pour un
     * {@code DORMANT}/{@code ARCHIVED}, l'erreur porte le code stable {@link #CLIENT_RENEWAL_REQUIRED}.
     */
    public void assertPortalNewOperationAllowed(Client client) {
        assertPortalFeatureAllowed(client);
        if (client == null) {
            return;
        }
        if (client.isActivationDormant()) {
            throw new CustomValidationException(
                    "Votre dossier doit être mis à jour pour l'année en cours. Rapprochez-vous de votre commercial ou de votre agence.",
                    CLIENT_RENEWAL_REQUIRED);
        }
        if (client.isActivationArchived()) {
            throw new CustomValidationException(
                    "Votre dossier est archivé. Rapprochez-vous de votre commercial ou de votre agence pour le réactiver.",
                    CLIENT_RENEWAL_REQUIRED);
        }
    }

    private void assertPending(Client client) {
        if (client.isActivationRejected()) {
            throw new CustomValidationException("Inscription refusée. Contactez votre agence.");
        }
        if (!client.isActivationPending()) {
            throw new CustomValidationException("Cette action est réservée aux comptes en attente d'activation.");
        }
    }

    private void assertPendingOrActiveForKyc(Client client) {
        if (client.isActivationRejected()) {
            throw new CustomValidationException("Inscription refusée. Contactez votre agence.");
        }
        if (!client.isActivationPending() && !client.isActivationActive()) {
            throw new CustomValidationException("Impossible de mettre à jour la pièce d'identité.");
        }
    }

    private CustomerOnboardingStatusDto toStatus(Client client) {
        Optional<CustomerInitialDepositSubmission> deposit = latestDeposit(client.getId());
        String depositStatus = deposit.map(d -> d.getStatus().name()).orElse("NONE");
        Double depositAmount = deposit.map(CustomerInitialDepositSubmission::getMobileMoneyAmount).orElse(null);
        ClientActivationStatus activation = client.getActivationStatus() != null
                ? client.getActivationStatus()
                : ClientActivationStatus.ACTIVE;
        boolean idUploaded = StringUtils.hasText(client.getCardPhotoUrl())
                || (client.getIDDoc() != null && client.getIDDoc().length > 0);
        return CustomerOnboardingStatusDto.builder()
                .clientId(String.valueOf(client.getId()))
                .fullName(client.getFullName())
                .phone(client.getPhone())
                .activationStatus(activation.name())
                .idDocumentUploaded(idUploaded)
                .profilPhotoUrl(client.getProfilPhotoUrl())
                .cardPhotoUrl(client.getCardPhotoUrl())
                .cardType(client.getCardType())
                .cardID(client.getCardID())
                .initialDepositStatus(depositStatus)
                .initialDepositAmount(depositAmount)
                .activationRejectionReason(client.getActivationRejectionReason())
                .build();
    }

    private Optional<CustomerInitialDepositSubmission> latestDeposit(Long clientId) {
        List<CustomerInitialDepositSubmission> all = depositRepository.findByClientIdInAndState(
                List.of(clientId), State.ENABLED);
        return all.stream()
                .sorted((a, b) -> Long.compare(
                        b.getId() != null ? b.getId() : 0L,
                        a.getId() != null ? a.getId() : 0L))
                .findFirst();
    }

    private CustomerInitialDepositDto toDepositDto(CustomerInitialDepositSubmission submission) {
        CustomerPaymentProof proof = paymentProofService.findById(submission.getPaymentProofId());
        boolean hasProof = proof != null;
        return CustomerInitialDepositDto.builder()
                .id(submission.getId())
                .clientId(submission.getClientId())
                .mobileMoneyPhone(submission.getMobileMoneyPhone())
                .mobileMoneyAmount(submission.getMobileMoneyAmount())
                .mobileMoneyReference(submission.getMobileMoneyReference())
                .notes(submission.getNotes())
                .status(submission.getStatus())
                .validatedAt(submission.getValidatedAt())
                .validatedBy(submission.getValidatedBy())
                .rejectedAt(submission.getRejectedAt())
                .rejectedBy(submission.getRejectedBy())
                .rejectionReason(submission.getRejectionReason())
                .hasProof(hasProof)
                .proofContentType(hasProof ? proof.getContentType() : null)
                .ocrReference(hasProof ? proof.getOcrReference() : null)
                .referenceMismatch(paymentProofService.isReferenceMismatch(
                        proof, submission.getMobileMoneyReference()))
                .duplicateProof(paymentProofService.isDuplicateProof(
                        proof, PaymentProofLinkedType.INITIAL_DEPOSIT, submission.getId()))
                .build();
    }
}
