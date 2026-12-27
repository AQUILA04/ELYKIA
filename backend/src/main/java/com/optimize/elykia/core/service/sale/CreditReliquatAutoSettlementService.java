package com.optimize.elykia.core.service.sale;

import com.optimize.common.entities.enums.State;
import com.optimize.elykia.core.entity.accounting.DailyAccountancy;
import com.optimize.elykia.core.entity.sale.ClientReliquat;
import com.optimize.elykia.core.entity.sale.Credit;
import com.optimize.elykia.core.entity.sale.CreditTimeline;
import com.optimize.elykia.core.enumaration.CreditStatus;
import com.optimize.elykia.core.enumaration.OperationType;
import com.optimize.elykia.core.event.CreditCollectionEvent;
import com.optimize.elykia.core.monitoring.BusinessMetricsPublisher;
import com.optimize.elykia.core.repository.ClientReliquatRepository;
import com.optimize.elykia.core.repository.CreditRepository;
import com.optimize.elykia.core.repository.CreditTimelineRepository;
import com.optimize.elykia.core.service.accounting.DailyAccountancyService;
import com.optimize.elykia.core.service.bi.BiAggregationService;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.PlatformTransactionManager;
import org.springframework.transaction.TransactionDefinition;
import org.springframework.transaction.annotation.Propagation;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionTemplate;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.List;

/**
 * Solde un crédit en cours dès que le reliquat client couvre entièrement le reste à payer.
 * Un reliquat partiel n'est pas consommé : le crédit reste en cours.
 */
@Service
@Slf4j
public class CreditReliquatAutoSettlementService {

    static final double MONEY_EPSILON = 0.001;
    static final String AUTO_SETTLE_REFERENCE_PREFIX = "REL-AUTO-";

    private final CreditRepository creditRepository;
    private final CreditTimelineRepository creditTimelineRepository;
    private final ClientReliquatRepository clientReliquatRepository;
    private final ClientReliquatService clientReliquatService;
    private final CreditService creditService;
    private final DailyAccountancyService dailyAccountancyService;
    private final ApplicationEventPublisher eventPublisher;
    private final TransactionTemplate requiresNewTransactionTemplate;

    private CreditPaymentEventService creditPaymentEventService;
    private CreditEnrichmentService creditEnrichmentService;
    private BiAggregationService biAggregationService;
    private BusinessMetricsPublisher metricsPublisher;

    public CreditReliquatAutoSettlementService(
            CreditRepository creditRepository,
            CreditTimelineRepository creditTimelineRepository,
            ClientReliquatRepository clientReliquatRepository,
            ClientReliquatService clientReliquatService,
            @Lazy CreditService creditService,
            DailyAccountancyService dailyAccountancyService,
            ApplicationEventPublisher eventPublisher,
            PlatformTransactionManager transactionManager) {
        this.creditRepository = creditRepository;
        this.creditTimelineRepository = creditTimelineRepository;
        this.clientReliquatRepository = clientReliquatRepository;
        this.clientReliquatService = clientReliquatService;
        this.creditService = creditService;
        this.dailyAccountancyService = dailyAccountancyService;
        this.eventPublisher = eventPublisher;
        this.requiresNewTransactionTemplate = new TransactionTemplate(transactionManager);
        this.requiresNewTransactionTemplate.setPropagationBehavior(TransactionDefinition.PROPAGATION_REQUIRES_NEW);
    }

    @Autowired(required = false)
    public void setCreditPaymentEventService(CreditPaymentEventService creditPaymentEventService) {
        this.creditPaymentEventService = creditPaymentEventService;
    }

    @Autowired(required = false)
    public void setCreditEnrichmentService(CreditEnrichmentService creditEnrichmentService) {
        this.creditEnrichmentService = creditEnrichmentService;
    }

    @Autowired(required = false)
    public void setBiAggregationService(BiAggregationService biAggregationService) {
        this.biAggregationService = biAggregationService;
    }

    @Autowired(required = false)
    public void setMetricsPublisher(BusinessMetricsPublisher metricsPublisher) {
        this.metricsPublisher = metricsPublisher;
    }

    public static String autoSettleReference(Long creditId) {
        return AUTO_SETTLE_REFERENCE_PREFIX + creditId;
    }

    /**
     * Solde les crédits du client entièrement couverts par le reliquat.
     *
     * @param publishCollectionEvent vrai pour un solde live (même journal qu'une clôture à cash 0) ;
     *                               faux pour le rattrapage historique, afin de ne pas gonfler la caisse du jour.
     */
    @Transactional
    public int settleCoveredCreditsForClient(Long clientId, boolean publishCollectionEvent) {
        if (clientId == null) {
            return 0;
        }
        ClientReliquat reliquat = clientReliquatRepository.findByClientIdForUpdate(clientId).orElse(null);
        double available = reliquat != null && reliquat.getTotalAmount() != null
                ? Math.max(0.0, reliquat.getTotalAmount())
                : 0.0;

        List<Credit> credits = new ArrayList<>(creditRepository.findInProgressCreditSalesByClientId(clientId));
        credits.sort(creditOrder());

        int settled = 0;
        for (Credit credit : credits) {
            if (!isEligible(credit)) {
                continue;
            }
            double remaining = remainingOf(credit);
            if (remaining <= MONEY_EPSILON) {
                settleWithoutReliquat(credit);
                settled++;
                continue;
            }
            if (available + MONEY_EPSILON < remaining) {
                continue;
            }
            String reference = autoSettleReference(credit.getId());
            if (creditTimelineRepository.existsByReference(reference)) {
                log.info("Solde auto reliquat déjà tracé creditId={} reference={}", credit.getId(), reference);
                continue;
            }
            settleWithReliquat(credit, remaining, reference, publishCollectionEvent);
            available = Math.max(0.0, available - remaining);
            settled++;
        }
        return settled;
    }

    /**
     * Rattrapage idempotent des crédits déjà couverts. Une transaction par client.
     * N'échoue pas l'appelant : un client en erreur est journalisé, les suivants continuent.
     */
    @Transactional(propagation = Propagation.NOT_SUPPORTED)
    public int catchUpCoveredCredits() {
        List<Long> clientIds = creditRepository.findClientIdsWithInProgressCreditAndPositiveReliquat();
        int settled = 0;
        for (Long clientId : clientIds) {
            try {
                Integer count = requiresNewTransactionTemplate.execute(
                        status -> settleCoveredCreditsForClient(clientId, false));
                settled += count != null ? count : 0;
            } catch (RuntimeException e) {
                log.error("Rattrapage reliquat impossible clientId={}: {}", clientId, e.getMessage(), e);
            }
        }
        if (settled > 0) {
            log.info("Rattrapage reliquat : {} crédit(s) soldé(s) sur {} client(s) candidats",
                    settled, clientIds.size());
        }
        return settled;
    }

    static Comparator<Credit> creditOrder() {
        return Comparator
                .comparing(Credit::getExpectedEndDate, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(Credit::getBeginDate, Comparator.nullsLast(Comparator.naturalOrder()))
                .thenComparing(credit -> credit.getId() != null ? credit.getId() : 0L);
    }

    private boolean isEligible(Credit credit) {
        return credit != null
                && credit.getId() != null
                && CreditStatus.INPROGRESS.equals(credit.getStatus())
                && OperationType.CREDIT.equals(credit.getType())
                && State.ENABLED.equals(credit.getState());
    }

    private double remainingOf(Credit credit) {
        return credit.getTotalAmountRemaining() != null ? credit.getTotalAmountRemaining() : 0.0;
    }

    private void settleWithReliquat(
            Credit credit, double remaining, String reference, boolean publishCollectionEvent) {
        CreditTimeline timeline = new CreditTimeline();
        timeline.setCredit(credit);
        timeline.setCollector(credit.getCollector());
        timeline.setAmount(remaining);
        timeline.setReliquatGeneratedAmount(0.0);
        timeline.setReliquatUsedAmount(remaining);
        timeline.setNormalStake(Boolean.FALSE);
        timeline.setReference(reference);
        timeline.setOperationDate(LocalDateTime.now());
        timeline.setAccountingDate(LocalDate.now());
        attachDailyAccountancyIfPossible(credit, timeline);

        if (credit.getTotalAmountPaid() == null) {
            credit.setTotalAmountPaid(0.0);
        }
        if (credit.getRemainingDaysCount() == null) {
            credit.setRemainingDaysCount(0);
        }
        if (credit.getExpectedEndDate() == null) {
            credit.setExpectedEndDate(LocalDate.now());
        }
        credit.dailyStakeOperation(timeline);
        forceSettledIfCleared(credit);
        if (!CreditStatus.SETTLED.equals(credit.getStatus()) || remainingOf(credit) > MONEY_EPSILON) {
            throw new IllegalStateException(
                    "Le solde automatique n'a pas pu solder le crédit " + credit.getReference());
        }
        creditRepository.save(credit);
        creditTimelineRepository.save(timeline);

        clientReliquatService.consumeReliquat(
                credit.getClientId(), remaining, reference, LocalDate.now());

        afterSettlement(credit, timeline, publishCollectionEvent);
        log.info("Crédit soldé par reliquat creditId={} reference={} amount={} publishEvent={}",
                credit.getId(), reference, remaining, publishCollectionEvent);
    }

    private void settleWithoutReliquat(Credit credit) {
        credit.setTotalAmountRemaining(0.0);
        credit.setRemainingDaysCount(0);
        if (CreditStatus.INPROGRESS.equals(credit.getStatus())) {
            credit.setStatus(CreditStatus.SETTLED);
            credit.setEffectiveEndDate(LocalDate.now());
        }
        creditRepository.save(credit);
        creditService.syncClientCreditFlagsAfterClose(credit);
        log.info("Crédit déjà à reste 0 passé en soldé creditId={}", credit.getId());
    }

    private void forceSettledIfCleared(Credit credit) {
        double remaining = remainingOf(credit);
        if (remaining > MONEY_EPSILON) {
            return;
        }
        credit.setTotalAmountRemaining(0.0);
        credit.setRemainingDaysCount(0);
        if (CreditStatus.INPROGRESS.equals(credit.getStatus())) {
            credit.setStatus(CreditStatus.SETTLED);
            if (credit.getEffectiveEndDate() == null) {
                credit.setEffectiveEndDate(LocalDate.now());
            }
        }
        if (credit.getTotalAmount() != null && credit.getTotalAmount() > 0) {
            double paid = credit.getTotalAmountPaid() != null ? credit.getTotalAmountPaid() : 0.0;
            credit.setPaymentCompletionRate((paid / credit.getTotalAmount()) * 100);
        }
    }

    private void attachDailyAccountancyIfPossible(Credit credit, CreditTimeline timeline) {
        if (credit.getCollector() == null) {
            return;
        }
        try {
            // REQUIRES_NEW : un échec (journée absente) ne doit pas marquer rollback-only
            // la transaction de solde, même si l'exception est ensuite rattrapée.
            DailyAccountancy dailyAccountancy = requiresNewTransactionTemplate.execute(
                    status -> dailyAccountancyService.getByCollectorOrCreateNew(credit.getCollector()));
            timeline.setDailyAccountancy(dailyAccountancy);
        } catch (RuntimeException e) {
            log.warn("Caisse du jour indisponible pour le solde auto creditId={} collector={}: {}",
                    credit.getId(), credit.getCollector(), e.getMessage());
        }
    }

    private void afterSettlement(Credit credit, CreditTimeline timeline, boolean publishCollectionEvent) {
        if (CreditStatus.SETTLED.equals(credit.getStatus()) || remainingOf(credit) <= MONEY_EPSILON) {
            creditService.syncClientCreditFlagsAfterClose(credit);
        }
        if (creditPaymentEventService != null) {
            creditPaymentEventService.recordPayment(credit, timeline.getAmount(), "RELIQUAT");
        }
        if (creditEnrichmentService != null) {
            creditEnrichmentService.enrichCredit(credit);
            creditRepository.save(credit);
        }
        if (metricsPublisher != null) {
            metricsPublisher.collectionRecorded(credit.getCollector(), timeline.getAmount());
            if (CreditStatus.SETTLED.equals(credit.getStatus())) {
                metricsPublisher.creditSettled(credit.getCollector());
            }
        }
        if (publishCollectionEvent && eventPublisher != null) {
            String clientName = credit.getClient() != null ? credit.getClient().getFullName() : "N/A";
            String ref = credit.getReference() + " | Client : " + clientName;
            eventPublisher.publishEvent(new CreditCollectionEvent(
                    this,
                    timeline.getAmount(),
                    timeline.getCollector(),
                    ref,
                    timeline.getReference(),
                    timeline.getReliquatGeneratedAmount(),
                    timeline.getReliquatUsedAmount()));
        }
        if (biAggregationService != null) {
            try {
                biAggregationService.updateCollectionAggregation(timeline);
            } catch (Exception e) {
                log.error("Échec agrégation BI solde auto recoveryRef={} creditId={}: {}",
                        timeline.getReference(), credit.getId(), e.getMessage(), e);
            }
        }
    }
}
