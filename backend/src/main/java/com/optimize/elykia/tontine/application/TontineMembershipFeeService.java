package com.optimize.elykia.tontine.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.entities.exception.ResourceNotFoundException;
import com.optimize.elykia.client.entity.Client;
import com.optimize.elykia.client.service.ClientService;
import com.optimize.elykia.tontine.domain.TontineMember;
import com.optimize.elykia.tontine.domain.TontineMemberRegistrationSource;
import com.optimize.elykia.tontine.domain.TontineMembershipFeeChannel;
import com.optimize.elykia.tontine.domain.TontineMembershipFeePayment;
import com.optimize.elykia.tontine.domain.TontineMembershipFeeStatus;
import com.optimize.elykia.tontine.domain.TontineMembershipRequest;
import com.optimize.elykia.tontine.domain.TontineMoney;
import com.optimize.elykia.tontine.domain.TontineRequestStatus;
import com.optimize.elykia.tontine.domain.TontineSession;
import com.optimize.elykia.tontine.event.TontineMembershipFeeCashEvent;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineMembershipFeePaymentRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineMembershipRequestRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineSessionRepository;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.EnumSet;
import java.util.List;
import java.util.Set;

/**
 * Droit d'entrée tontine : tarif de session par source, encaissement, et reprise
 * si la demande est refusée ou expirée après paiement.
 */
@Service
public class TontineMembershipFeeService {

    static final Set<TontineMembershipFeeStatus> OPEN_PAYMENT = EnumSet.of(
            TontineMembershipFeeStatus.DUE,
            TontineMembershipFeeStatus.DECLARED,
            TontineMembershipFeeStatus.IN_PROGRESS,
            TontineMembershipFeeStatus.COLLECTED,
            TontineMembershipFeeStatus.REFUND_DUE);

    static final Set<TontineMembershipFeeStatus> SETTLED_OR_HELD = EnumSet.of(
            TontineMembershipFeeStatus.COLLECTED,
            TontineMembershipFeeStatus.REFUND_DUE);

    private final TontineMembershipFeePaymentRepository paymentRepository;
    private final TontineMembershipRequestRepository requestRepository;
    private final TontineSessionRepository sessionRepository;
    private final ClientService clientService;
    private final ApplicationEventPublisher eventPublisher;
    private final Clock clock;

    public TontineMembershipFeeService(
            TontineMembershipFeePaymentRepository paymentRepository,
            TontineMembershipRequestRepository requestRepository,
            TontineSessionRepository sessionRepository,
            ClientService clientService,
            ApplicationEventPublisher eventPublisher,
            Clock clock) {
        this.paymentRepository = paymentRepository;
        this.requestRepository = requestRepository;
        this.sessionRepository = sessionRepository;
        this.clientService = clientService;
        this.eventPublisher = eventPublisher;
        this.clock = clock;
    }

    public BigDecimal feeFor(TontineSession session, TontineMemberRegistrationSource source) {
        if (session == null) {
            return TontineMoney.ZERO;
        }
        BigDecimal fee = source == TontineMemberRegistrationSource.CUSTOMER_SPACE
                ? session.getMembershipFeeCustomerSpace()
                : session.getMembershipFeeStaff();
        return TontineMoney.of(fee);
    }

    public BigDecimal requireDeclaredFee(BigDecimal expected, BigDecimal declared) {
        BigDecimal tariff = TontineMoney.of(expected);
        if (!TontineMoney.isPositive(tariff)) {
            if (declared != null && TontineMoney.isPositive(TontineMoney.of(declared))) {
                throw new CustomValidationException(
                        "L'adhésion est gratuite pour cette session : aucun droit d'entrée ne doit être payé.");
            }
            return TontineMoney.ZERO;
        }
        if (declared == null || TontineMoney.of(declared).compareTo(tariff) != 0) {
            throw new CustomValidationException(
                    "Le droit d'entrée de cette session est de "
                            + tariff.stripTrailingZeros().toPlainString() + " FCFA.");
        }
        return tariff;
    }

    public void assertNoUnsettledPayment(Long clientId, Long sessionId) {
        List<TontineMembershipFeePayment> held = paymentRepository.findOpenForClientSession(
                clientId, sessionId, SETTLED_OR_HELD);
        if (!held.isEmpty()) {
            throw new CustomValidationException(
                    "Un droit d'entrée déjà reçu pour cette session n'est pas encore régularisé. "
                            + "Traitez le remboursement ou l'action manuelle avant une nouvelle demande.");
        }
    }

    @Transactional
    public TontineMembershipFeePayment collectStaffFee(
            TontineMember member, TontineSession session, Client client, BigDecimal declaredFee, boolean confirmed) {
        BigDecimal tariff = feeFor(session, TontineMemberRegistrationSource.STAFF);
        BigDecimal amount = requireDeclaredFee(tariff, declaredFee);
        member.setMembershipFeeAmount(amount);
        member.setMembershipFeeSource(TontineMemberRegistrationSource.STAFF);
        if (!TontineMoney.isPositive(amount)) {
            return null;
        }
        if (!confirmed) {
            throw new CustomValidationException(
                    "Confirmez l'encaissement du droit d'entrée de "
                            + amount.stripTrailingZeros().toPlainString() + " FCFA.");
        }
        String commercial = requireCommercial(client);
        TontineMembershipFeePayment payment = newPayment(
                session, client, amount, TontineMemberRegistrationSource.STAFF, TontineMembershipFeeChannel.STAFF_CASH);
        payment.setTontineMemberId(member.getId());
        payment.setCommercialUsername(commercial);
        markCollected(payment, commercial);
        payment = paymentRepository.save(payment);
        recordCash(payment, false);
        return payment;
    }

    @Transactional
    public void attachCustomerFeeOnSubmit(TontineMembershipRequest request, TontineSession session, BigDecimal declaredFee) {
        BigDecimal tariff = feeFor(session, TontineMemberRegistrationSource.CUSTOMER_SPACE);
        BigDecimal amount = requireDeclaredFee(tariff, declaredFee == null && !TontineMoney.isPositive(tariff)
                ? TontineMoney.ZERO
                : declaredFee);
        request.setMembershipFeeAmount(amount);
        request.setMembershipFeeStatus(TontineMoney.isPositive(amount)
                ? TontineMembershipFeeStatus.DUE
                : TontineMembershipFeeStatus.NOT_REQUIRED);
    }

    public void assertCustomerFeeReadyForApproval(TontineMembershipRequest request) {
        BigDecimal amount = TontineMoney.of(request.getMembershipFeeAmount());
        if (!TontineMoney.isPositive(amount)) {
            return;
        }
        TontineMembershipFeeStatus status = request.getMembershipFeeStatus();
        if (status != TontineMembershipFeeStatus.DECLARED && status != TontineMembershipFeeStatus.COLLECTED) {
            throw new CustomValidationException(
                    "Le droit d'entrée de "
                            + amount.stripTrailingZeros().toPlainString()
                            + " FCFA doit être déclaré ou encaissé avant d'accepter la demande.");
        }
    }

    @Transactional
    public void collectDeclaredFeeOnApproval(TontineMembershipRequest request, TontineMember member, String commercial) {
        // Le droit d'entrée du membre est celui de la demande : un tarif de session modifié entre-temps ne s'applique pas.
        if (member != null) {
            member.setMembershipFeeAmount(TontineMoney.of(request.getMembershipFeeAmount()));
        }
        if (request.getMembershipFeeStatus() != TontineMembershipFeeStatus.DECLARED) {
            if (request.getMembershipFeeStatus() == TontineMembershipFeeStatus.COLLECTED) {
                bindMemberAndCash(request, member, commercial);
            }
            return;
        }
        TontineMembershipFeePayment payment = openPayment(request.getId());
        if (payment == null) {
            throw new CustomValidationException("La déclaration du droit d'entrée est introuvable.");
        }
        payment.setCommercialUsername(commercial);
        payment.setTontineMemberId(member.getId());
        markCollected(payment, commercial);
        paymentRepository.save(payment);
        request.setMembershipFeeStatus(TontineMembershipFeeStatus.COLLECTED);
        recordCash(payment, false);
    }

    @Transactional
    public void bindMemberAndCash(TontineMembershipRequest request, TontineMember member, String commercial) {
        TontineMembershipFeePayment payment = paymentRepository
                .findFirstByMembershipRequestIdAndStatusInOrderByIdDesc(
                        request.getId(), EnumSet.of(TontineMembershipFeeStatus.COLLECTED))
                .orElse(null);
        if (payment == null) {
            return;
        }
        payment.setTontineMemberId(member.getId());
        if (!StringUtils.hasText(payment.getCommercialUsername()) && StringUtils.hasText(commercial)) {
            payment.setCommercialUsername(commercial.trim());
        }
        paymentRepository.save(payment);
        recordCash(payment, false);
    }

    @Transactional
    public TontineMembershipFeePayment declareManual(
            Long requestId, Long clientId, String phone, String reference) {
        TontineMembershipRequest request = requirePendingOwned(requestId, clientId);
        BigDecimal amount = TontineMoney.of(request.getMembershipFeeAmount());
        if (!TontineMoney.isPositive(amount)) {
            throw new CustomValidationException("Cette demande n'exige aucun droit d'entrée.");
        }
        if (request.getMembershipFeeStatus() == TontineMembershipFeeStatus.COLLECTED) {
            throw new CustomValidationException("Le droit d'entrée est déjà encaissé.");
        }
        if (!StringUtils.hasText(phone) || !StringUtils.hasText(reference)) {
            throw new CustomValidationException("Indiquez le numéro et la référence du paiement.");
        }
        TontineMembershipFeePayment payment = openPayment(request.getId());
        if (payment != null && payment.getStatus() == TontineMembershipFeeStatus.IN_PROGRESS) {
            throw new CustomValidationException("Un paiement automatique est déjà en cours pour ce droit d'entrée.");
        }
        if (payment == null) {
            TontineSession session = sessionRepository.findById(request.getTontineSessionId())
                    .orElseThrow(() -> new ResourceNotFoundException("Session de tontine introuvable."));
            Client client = clientService.getById(clientId);
            payment = newPayment(session, client, amount,
                    TontineMemberRegistrationSource.CUSTOMER_SPACE, TontineMembershipFeeChannel.MANUAL);
            payment.setMembershipRequestId(request.getId());
        }
        payment.setChannel(TontineMembershipFeeChannel.MANUAL);
        payment.setStatus(TontineMembershipFeeStatus.DECLARED);
        payment.setMobileMoneyPhone(phone.trim());
        payment.setMobileMoneyReference(reference.trim());
        payment = paymentRepository.save(payment);
        request.setMembershipFeeStatus(TontineMembershipFeeStatus.DECLARED);
        requestRepository.save(request);
        return payment;
    }

    @Transactional
    public TontineMembershipFeePayment startAutomatic(Long requestId, Long clientId, String network, String phone) {
        TontineMembershipRequest request = requirePendingOwned(requestId, clientId);
        BigDecimal amount = TontineMoney.of(request.getMembershipFeeAmount());
        if (!TontineMoney.isPositive(amount)) {
            throw new CustomValidationException("Cette demande n'exige aucun droit d'entrée.");
        }
        if (request.getMembershipFeeStatus() == TontineMembershipFeeStatus.COLLECTED) {
            throw new CustomValidationException("Le droit d'entrée est déjà encaissé.");
        }
        TontineMembershipFeePayment existing = openPayment(request.getId());
        if (existing != null && existing.getStatus() == TontineMembershipFeeStatus.IN_PROGRESS) {
            return existing;
        }
        if (existing != null && existing.getStatus() == TontineMembershipFeeStatus.COLLECTED) {
            return existing;
        }
        TontineSession session = sessionRepository.findById(request.getTontineSessionId())
                .orElseThrow(() -> new ResourceNotFoundException("Session de tontine introuvable."));
        Client client = clientService.getById(clientId);
        TontineMembershipFeePayment payment = existing != null ? existing : newPayment(
                session, client, amount,
                TontineMemberRegistrationSource.CUSTOMER_SPACE, TontineMembershipFeeChannel.AUTOMATIC);
        payment.setMembershipRequestId(request.getId());
        payment.setChannel(TontineMembershipFeeChannel.AUTOMATIC);
        payment.setStatus(TontineMembershipFeeStatus.IN_PROGRESS);
        payment.setNetwork(network);
        payment.setMobileMoneyPhone(phone);
        payment = paymentRepository.save(payment);
        payment.setMerchantReference("TONTINE-FEE-" + payment.getId());
        payment = paymentRepository.save(payment);
        request.setMembershipFeeStatus(TontineMembershipFeeStatus.IN_PROGRESS);
        requestRepository.save(request);
        return payment;
    }

    @Transactional
    public TontineMembershipFeePayment attachPaygate(Long paymentId, String paygatePaymentId) {
        TontineMembershipFeePayment payment = paymentRepository.findById(paymentId)
                .orElseThrow(() -> new ResourceNotFoundException("Paiement du droit d'entrée introuvable."));
        payment.setPaygatePaymentId(paygatePaymentId);
        return paymentRepository.save(payment);
    }

    /**
     * Callback ou rapprochement : dès que la gateway valide, le droit d'entrée est encaissé.
     * Un second appel ne crée pas de second encaissement.
     */
    @Transactional
    public TontineMembershipFeePayment applyGatewaySuccess(Long paymentId, String operatorReference) {
        TontineMembershipFeePayment payment = paymentRepository.findById(paymentId)
                .orElseThrow(() -> new ResourceNotFoundException("Paiement du droit d'entrée introuvable."));
        if (payment.getStatus() == TontineMembershipFeeStatus.COLLECTED
                || payment.getStatus() == TontineMembershipFeeStatus.REFUND_DUE
                || payment.getStatus() == TontineMembershipFeeStatus.REFUNDED
                || payment.getStatus() == TontineMembershipFeeStatus.MANUAL_SETTLED) {
            recordCash(payment, false);
            return payment;
        }
        if (payment.getStatus() != TontineMembershipFeeStatus.IN_PROGRESS
                && payment.getStatus() != TontineMembershipFeeStatus.FAILED) {
            throw new CustomValidationException("Ce paiement du droit d'entrée ne peut plus être validé.");
        }
        if (StringUtils.hasText(operatorReference)) {
            payment.setMobileMoneyReference(operatorReference.trim());
        }
        markCollected(payment, "paygate");
        payment = paymentRepository.save(payment);
        if (payment.getMembershipRequestId() != null) {
            TontineMembershipRequest request = requestRepository.findById(payment.getMembershipRequestId()).orElse(null);
            if (request != null) {
                request.setMembershipFeeStatus(TontineMembershipFeeStatus.COLLECTED);
                requestRepository.save(request);
                if (request.getStatus() == TontineRequestStatus.REJECTED
                        || request.getStatus() == TontineRequestStatus.EXPIRED) {
                    markRefundDue(payment, request, "Paiement reçu après "
                            + (request.getStatus() == TontineRequestStatus.EXPIRED ? "expiration" : "refus")
                            + " de la demande.");
                }
            }
        }
        recordCash(payment, false);
        return paymentRepository.findById(payment.getId()).orElse(payment);
    }

    @Transactional
    public TontineMembershipFeePayment applyGatewayFailure(Long paymentId) {
        TontineMembershipFeePayment payment = paymentRepository.findById(paymentId)
                .orElseThrow(() -> new ResourceNotFoundException("Paiement du droit d'entrée introuvable."));
        if (payment.getStatus() != TontineMembershipFeeStatus.IN_PROGRESS) {
            return payment;
        }
        payment.setStatus(TontineMembershipFeeStatus.FAILED);
        paymentRepository.save(payment);
        if (payment.getMembershipRequestId() != null) {
            requestRepository.findById(payment.getMembershipRequestId()).ifPresent(request -> {
                if (request.getMembershipFeeStatus() == TontineMembershipFeeStatus.IN_PROGRESS) {
                    request.setMembershipFeeStatus(TontineMembershipFeeStatus.DUE);
                    requestRepository.save(request);
                }
            });
        }
        return payment;
    }

    @Transactional
    public void onRequestClosedWithoutMember(TontineMembershipRequest request, String reason) {
        TontineMembershipFeePayment payment = paymentRepository
                .findFirstByMembershipRequestIdAndStatusInOrderByIdDesc(request.getId(), OPEN_PAYMENT)
                .orElse(null);
        if (payment == null) {
            return;
        }
        if (payment.getStatus() == TontineMembershipFeeStatus.COLLECTED) {
            markRefundDue(payment, request, reason);
            return;
        }
        // Le client déclare avoir déjà envoyé l'argent : la demande fermée reste à régulariser
        // (remboursement, ou action manuelle si le paiement n'a jamais été reçu).
        if (payment.getStatus() == TontineMembershipFeeStatus.DECLARED) {
            markRefundDue(payment, request, reason);
            return;
        }
        if (payment.getStatus() == TontineMembershipFeeStatus.DUE
                || payment.getStatus() == TontineMembershipFeeStatus.IN_PROGRESS) {
            // Un paiement encore en cours chez la gateway reste suivi : le rapprochement
            // encaissera s'il aboutit, puis ouvrira le remboursement.
            if (payment.getStatus() != TontineMembershipFeeStatus.IN_PROGRESS) {
                payment.setStatus(TontineMembershipFeeStatus.FAILED);
                paymentRepository.save(payment);
            }
        }
    }

    @Transactional
    public TontineMembershipFeePayment settleRefund(Long paymentId, boolean refunded, String note, String actor) {
        if (!StringUtils.hasText(note)) {
            throw new CustomValidationException("Indiquez le motif du remboursement ou de l'action manuelle.");
        }
        TontineMembershipFeePayment payment = paymentRepository.findById(paymentId)
                .orElseThrow(() -> new ResourceNotFoundException("Paiement du droit d'entrée introuvable."));
        if (payment.getStatus() != TontineMembershipFeeStatus.REFUND_DUE) {
            throw new CustomValidationException("Ce droit d'entrée n'attend pas de régularisation.");
        }
        payment.setStatus(refunded ? TontineMembershipFeeStatus.REFUNDED : TontineMembershipFeeStatus.MANUAL_SETTLED);
        payment.setSettlementNote(note.trim());
        payment.setSettledAt(LocalDateTime.now(clock));
        payment.setSettledBy(StringUtils.hasText(actor) ? actor.trim() : "system");
        payment = paymentRepository.save(payment);
        if (refunded) {
            recordCash(payment, true);
        }
        if (payment.getMembershipRequestId() != null) {
            TontineMembershipFeeStatus settled = payment.getStatus();
            requestRepository.findById(payment.getMembershipRequestId()).ifPresent(request -> {
                request.setMembershipFeeStatus(settled);
                requestRepository.save(request);
            });
        }
        return payment;
    }

    @Transactional
    public int expirePendingRequestsOfClosedSessions() {
        LocalDate today = LocalDate.now(clock);
        int expired = 0;
        for (TontineMembershipRequest request : requestRepository.findByStatus(TontineRequestStatus.PENDING)) {
            TontineSession session = sessionRepository.findById(request.getTontineSessionId()).orElse(null);
            boolean closed = session == null
                    || session.getStatus() != com.optimize.elykia.tontine.domain.TontineSessionStatus.ACTIVE
                    || (session.effectiveEndDate() != null && today.isAfter(session.effectiveEndDate()));
            if (!closed) {
                continue;
            }
            request.setStatus(TontineRequestStatus.EXPIRED);
            request.setDecidedBy("system");
            request.setDecidedAt(LocalDateTime.now(clock));
            request.setDecisionNote("Session close ou échue : la demande d'adhésion a expiré.");
            requestRepository.save(request);
            onRequestClosedWithoutMember(request, "Demande expirée après paiement du droit d'entrée.");
            expired++;
        }
        return expired;
    }

    public List<TontineMembershipFeePayment> paymentsInProgress() {
        return paymentRepository.findByStatus(TontineMembershipFeeStatus.IN_PROGRESS);
    }

    public java.util.Optional<TontineMembershipFeePayment> findOpenPayment(Long requestId) {
        return requestId == null ? java.util.Optional.empty() : java.util.Optional.ofNullable(openPayment(requestId));
    }

    public Long requireOpenPaymentId(Long requestId) {
        if (requestId == null) {
            return null;
        }
        return paymentRepository
                .findFirstByMembershipRequestIdAndStatusInOrderByIdDesc(requestId, OPEN_PAYMENT)
                .map(TontineMembershipFeePayment::getId)
                .orElse(null);
    }

    public TontineMembershipFeePayment requirePayment(Long id) {
        return paymentRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Paiement du droit d'entrée introuvable."));
    }

    private void markRefundDue(TontineMembershipFeePayment payment, TontineMembershipRequest request, String reason) {
        payment.setStatus(TontineMembershipFeeStatus.REFUND_DUE);
        payment.setSettlementNote(reason);
        paymentRepository.save(payment);
        request.setMembershipFeeStatus(TontineMembershipFeeStatus.REFUND_DUE);
        requestRepository.save(request);
    }

    private void markCollected(TontineMembershipFeePayment payment, String actor) {
        payment.setStatus(TontineMembershipFeeStatus.COLLECTED);
        payment.setCollectedAt(LocalDateTime.now(clock));
        payment.setCollectedBy(actor);
    }

    private void recordCash(TontineMembershipFeePayment payment, boolean reversal) {
        if (payment.getStatus() != TontineMembershipFeeStatus.COLLECTED
                && payment.getStatus() != TontineMembershipFeeStatus.REFUND_DUE
                && payment.getStatus() != TontineMembershipFeeStatus.REFUNDED
                && payment.getStatus() != TontineMembershipFeeStatus.MANUAL_SETTLED) {
            return;
        }
        if (!reversal && payment.isCashRecorded()) {
            return;
        }
        if (reversal && !payment.isCashRecorded()) {
            return;
        }
        String commercial = payment.getCommercialUsername();
        if (!StringUtils.hasText(commercial)) {
            Client client = clientService.getById(payment.getClientId());
            commercial = client != null && StringUtils.hasText(client.getTontineCollector())
                    ? client.getTontineCollector().trim()
                    : null;
        }
        if (!StringUtils.hasText(commercial)) {
            return;
        }
        payment.setCommercialUsername(commercial);
        LocalDate day = payment.getCollectedAt() != null
                ? payment.getCollectedAt().toLocalDate()
                : LocalDate.now(clock);
        eventPublisher.publishEvent(new TontineMembershipFeeCashEvent(
                this, commercial, payment.getAmount(), payment.getId(), day, reversal));
        payment.setCashRecorded(!reversal);
        paymentRepository.save(payment);
    }

    private TontineMembershipFeePayment newPayment(
            TontineSession session,
            Client client,
            BigDecimal amount,
            TontineMemberRegistrationSource source,
            TontineMembershipFeeChannel channel) {
        TontineMembershipFeePayment payment = new TontineMembershipFeePayment();
        // Hors espace client, l'agence de travail choisie passe avant celle du client.
        Long chosenAgencyId = com.optimize.common.securities.security.agency.AgencyContext.getCurrentAgencyId();
        payment.setAgencyId(session.getAgencyId() != null ? session.getAgencyId()
                : chosenAgencyId != null ? chosenAgencyId : client.getAgencyId());
        payment.setClientId(client.getId());
        payment.setTontineSessionId(session.getId());
        payment.setAmount(TontineMoney.of(amount));
        payment.setSource(source);
        payment.setChannel(channel);
        payment.setStatus(TontineMembershipFeeStatus.DUE);
        payment.setCreatedAt(LocalDateTime.now(clock));
        return payment;
    }

    private TontineMembershipFeePayment openPayment(Long requestId) {
        return paymentRepository
                .findFirstByMembershipRequestIdAndStatusInOrderByIdDesc(requestId, OPEN_PAYMENT)
                .orElse(null);
    }

    private TontineMembershipRequest requirePendingOwned(Long requestId, Long clientId) {
        TontineMembershipRequest request = requestRepository.findById(requestId)
                .orElseThrow(() -> new ResourceNotFoundException("Demande d'adhésion introuvable."));
        if (!clientId.equals(request.getClientId())) {
            throw new CustomValidationException("Cette demande d'adhésion ne vous appartient pas.");
        }
        if (request.getStatus() != TontineRequestStatus.PENDING) {
            throw new CustomValidationException("Cette demande d'adhésion n'accepte plus de paiement.");
        }
        return request;
    }

    private static String requireCommercial(Client client) {
        if (client == null || !StringUtils.hasText(client.getTontineCollector())) {
            throw new CustomValidationException(
                    "Le client n'a pas de commercial tontine associé : impossible d'enregistrer le droit d'entrée.");
        }
        return client.getTontineCollector().trim();
    }
}
