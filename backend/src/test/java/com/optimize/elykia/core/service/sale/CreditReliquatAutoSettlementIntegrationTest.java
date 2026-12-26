package com.optimize.elykia.core.service.sale;

import com.optimize.elykia.client.entity.Client;
import com.optimize.elykia.client.enumeration.ClientType;
import com.optimize.elykia.client.repository.ClientRepository;
import com.optimize.elykia.core.dto.CollectorDailyStakeDto;
import com.optimize.elykia.core.dto.DefaultDailyStakeUnitDto;
import com.optimize.elykia.core.entity.sale.ClientReliquat;
import com.optimize.elykia.core.entity.sale.Credit;
import com.optimize.elykia.core.entity.sale.CreditTimeline;
import com.optimize.elykia.core.enumaration.CreditStatus;
import com.optimize.elykia.core.enumaration.OperationType;
import com.optimize.elykia.core.repository.ClientReliquatRepository;
import com.optimize.elykia.core.repository.CreditRepository;
import com.optimize.elykia.core.repository.CreditTimelineRepository;
import com.optimize.elykia.core.support.IntegrationTestSupport;
import jakarta.persistence.EntityManager;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDate;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@SpringBootTest
@ActiveProfiles("test")
class CreditReliquatAutoSettlementIntegrationTest extends IntegrationTestSupport {

    @Autowired private CreditReliquatAutoSettlementService settlementService;
    @Autowired private ClientReliquatService clientReliquatService;
    @Autowired private CreditTimelineService creditTimelineService;
    @Autowired private ClientRepository clientRepository;
    @Autowired private CreditRepository creditRepository;
    @Autowired private CreditTimelineRepository timelineRepository;
    @Autowired private ClientReliquatRepository reliquatRepository;
    @Autowired private EntityManager entityManager;

    @Test
    void settleCoveredCredits_exactReliquatSettlesCreditAndClearsBalance() {
        Client client = persistClient("client.reliquat.exact");
        Credit credit = persistActiveCredit(client, "CR-REL-EXACT", 225.0);
        persistReliquat(client, 225.0);

        int settled = settlementService.settleCoveredCreditsForClient(client.getId(), false);
        entityManager.clear();

        assertEquals(1, settled);
        Credit persisted = creditRepository.findById(credit.getId()).orElseThrow();
        assertEquals(CreditStatus.SETTLED, persisted.getStatus());
        assertEquals(0.0, persisted.getTotalAmountRemaining());
        assertEquals(15400.0, persisted.getTotalAmountPaid());
        assertEquals(0, persisted.getRemainingDaysCount());
        assertEquals(100.0, persisted.getPaymentCompletionRate());
        assertTrue(persisted.getEffectiveEndDate() != null);
        ClientReliquat reliquat = reliquatRepository.findByClientId(client.getId()).orElseThrow();
        assertEquals(0.0, reliquat.getTotalAmount());
        List<CreditTimeline> timelines = timelineRepository.findByCredit_id(credit.getId());
        assertEquals(1, timelines.size());
        assertEquals("REL-AUTO-" + credit.getId(), timelines.get(0).getReference());
        assertEquals(225.0, timelines.get(0).getReliquatUsedAmount());
    }

    @Test
    void settleCoveredCredits_excessReliquatKeepsRemainder() {
        Client client = persistClient("client.reliquat.excess");
        Credit credit = persistActiveCredit(client, "CR-REL-EXCESS", 225.0);
        persistReliquat(client, 400.0);

        settlementService.settleCoveredCreditsForClient(client.getId(), false);
        entityManager.clear();

        assertEquals(CreditStatus.SETTLED, creditRepository.findById(credit.getId()).orElseThrow().getStatus());
        assertEquals(175.0, reliquatRepository.findByClientId(client.getId()).orElseThrow().getTotalAmount());
    }

    @Test
    void settleCoveredCredits_partialReliquatLeavesCreditInProgress() {
        Client client = persistClient("client.reliquat.partial");
        Credit credit = persistActiveCredit(client, "CR-REL-PARTIAL", 500.0);
        persistReliquat(client, 100.0);

        int settled = settlementService.settleCoveredCreditsForClient(client.getId(), false);
        entityManager.clear();

        assertEquals(0, settled);
        Credit persisted = creditRepository.findById(credit.getId()).orElseThrow();
        assertEquals(CreditStatus.INPROGRESS, persisted.getStatus());
        assertEquals(500.0, persisted.getTotalAmountRemaining());
        assertEquals(100.0, reliquatRepository.findByClientId(client.getId()).orElseThrow().getTotalAmount());
        assertTrue(timelineRepository.findByCredit_id(credit.getId()).isEmpty());
    }

    @Test
    void settleCoveredCredits_multiCreditSettlesOnlyFullyCoveredInDeterministicOrder() {
        Client client = persistClient("client.reliquat.multi");
        Credit olderLarge = persistActiveCredit(client, "CR-REL-MULTI-A", 500.0);
        olderLarge.setExpectedEndDate(LocalDate.now().minusDays(20));
        creditRepository.saveAndFlush(olderLarge);
        Credit newerSmall = persistActiveCredit(client, "CR-REL-MULTI-B", 200.0);
        newerSmall.setExpectedEndDate(LocalDate.now().minusDays(5));
        creditRepository.saveAndFlush(newerSmall);
        persistReliquat(client, 300.0);

        settlementService.settleCoveredCreditsForClient(client.getId(), false);
        entityManager.clear();

        Credit persistedLarge = creditRepository.findById(olderLarge.getId()).orElseThrow();
        Credit persistedSmall = creditRepository.findById(newerSmall.getId()).orElseThrow();
        assertEquals(CreditStatus.INPROGRESS, persistedLarge.getStatus());
        assertEquals(500.0, persistedLarge.getTotalAmountRemaining());
        assertEquals(CreditStatus.SETTLED, persistedSmall.getStatus());
        assertEquals(100.0, reliquatRepository.findByClientId(client.getId()).orElseThrow().getTotalAmount());
    }

    @Test
    void catchUpCoveredCredits_isIdempotent() {
        Client client = persistClient("client.reliquat.catchup");
        Credit credit = persistActiveCredit(client, "CR-REL-CATCHUP", 225.0);
        persistReliquat(client, 225.0);

        int first = settlementService.catchUpCoveredCredits();
        int second = settlementService.catchUpCoveredCredits();
        entityManager.clear();

        assertEquals(1, first);
        assertEquals(0, second);
        assertEquals(CreditStatus.SETTLED, creditRepository.findById(credit.getId()).orElseThrow().getStatus());
        assertEquals(1, timelineRepository.findByCredit_id(credit.getId()).size());
        assertEquals(0.0, reliquatRepository.findByClientId(client.getId()).orElseThrow().getTotalAmount());
    }

    @Test
    void addReliquat_settlesInProgressCreditWhenBalanceThenCoversRemaining() {
        Client client = persistClient("client.reliquat.add");
        Credit credit = persistActiveCredit(client, "CR-REL-ADD", 225.0);

        clientReliquatService.addReliquat(client.getId(), 225.0, "REC-ADD-1", LocalDate.now());
        entityManager.clear();

        assertEquals(CreditStatus.SETTLED, creditRepository.findById(credit.getId()).orElseThrow().getStatus());
        assertEquals(0.0, reliquatRepository.findByClientId(client.getId()).orElseThrow().getTotalAmount());
    }

    @Test
    void mobileStakeWithoutUsingReliquat_settlesWhenRemainingBecomesCovered() {
        Client client = persistClient("client.reliquat.mobile");
        Credit credit = persistActiveCredit(client, "CR-REL-MOBILE", 100.0);
        credit.setDailyStake(10.0);
        creditRepository.saveAndFlush(credit);
        persistReliquat(client, 90.0);

        CollectorDailyStakeDto dto = new CollectorDailyStakeDto();
        dto.setCollector("commercial.reliquat");
        dto.setSyncConsentCode("sync-reliquat-auto");
        DefaultDailyStakeUnitDto unit = new DefaultDailyStakeUnitDto();
        unit.setCreditId(credit.getId());
        unit.setRecoveryId("REC-REL-AUTO-MOBILE");
        unit.setReliquatGeneratedAmount(0.0);
        unit.setReliquatUsedAmount(0.0);
        unit.setOperationConsentCode("consent-auto");
        unit.setConfirmedAmount(10.0);
        dto.setStakeUnits(List.of(unit));

        creditTimelineService.defaultDailyStakeByCollector(dto);
        entityManager.clear();

        Credit persisted = creditRepository.findById(credit.getId()).orElseThrow();
        assertEquals(CreditStatus.SETTLED, persisted.getStatus());
        assertEquals(0.0, persisted.getTotalAmountRemaining());
        assertEquals(0.0, reliquatRepository.findByClientId(client.getId()).orElseThrow().getTotalAmount());
        assertTrue(timelineRepository.existsByReference("REC-REL-AUTO-MOBILE"));
        assertTrue(timelineRepository.existsByReference("REL-AUTO-" + credit.getId()));
    }

    private Client persistClient(String code) {
        Client client = new Client();
        client.setFirstname("Client");
        client.setLastname("Reliquat");
        client.setCode(code);
        client.setPhone("0700000000");
        client.setCollector("commercial.reliquat");
        client.setClientType(ClientType.CLIENT);
        client.setCreditInProgress(true);
        return clientRepository.saveAndFlush(client);
    }

    private Credit persistActiveCredit(Client client, String reference, double remaining) {
        Credit credit = new Credit();
        credit.setClient(client);
        credit.setReference(reference);
        credit.setCollector("commercial.reliquat");
        credit.setType(OperationType.CREDIT);
        credit.setClientType(ClientType.CLIENT);
        credit.setStatus(CreditStatus.INPROGRESS);
        credit.setBeginDate(LocalDate.now().minusDays(40));
        credit.setExpectedEndDate(LocalDate.now().minusDays(10));
        credit.setTotalAmount(15400.0);
        credit.setTotalPurchase(70.0);
        credit.setTotalAmountPaid(15400.0 - remaining);
        credit.setTotalAmountRemaining(remaining);
        credit.setDailyStake(100.0);
        credit.setRemainingDaysCount(3);
        credit.setMobileFinancialTermsLocked(true);
        return creditRepository.saveAndFlush(credit);
    }

    private void persistReliquat(Client client, double amount) {
        ClientReliquat reliquat = new ClientReliquat(client, amount);
        reliquatRepository.saveAndFlush(reliquat);
    }
}
