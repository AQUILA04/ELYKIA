package com.optimize.elykia.integration;

import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.optimize.common.entities.enums.State;
import com.optimize.elykia.client.entity.Client;
import com.optimize.elykia.client.enumeration.ClientType;
import com.optimize.elykia.client.repository.ClientRepository;
import com.optimize.elykia.customer.application.CustomerTontineProgressService;
import com.optimize.elykia.customer.web.dto.CustomerTontinePackProgressDto;
import com.optimize.elykia.tontine.domain.TontineFormulaType;
import com.optimize.elykia.tontine.domain.TontineMember;
import com.optimize.elykia.tontine.domain.TontineMemberDeliveryStatus;
import com.optimize.elykia.tontine.domain.TontineMemberFrequency;
import com.optimize.elykia.tontine.domain.TontineMoney;
import com.optimize.elykia.tontine.domain.TontinePack;
import com.optimize.elykia.tontine.domain.TontinePackStatus;
import com.optimize.elykia.tontine.domain.TontineSession;
import com.optimize.elykia.tontine.domain.TontineSessionKind;
import com.optimize.elykia.tontine.domain.TontineSessionStatus;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineMemberRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontinePackRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineSessionRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;

@SpringBootTest
@ActiveProfiles("test")
class CustomerTontineProgressIntegrationTest extends IntegrationTestSupport {

    @Autowired private CustomerTontineProgressService progressService;
    @Autowired private ClientRepository clientRepository;
    @Autowired private TontineSessionRepository sessionRepository;
    @Autowired private TontineMemberRepository memberRepository;
    @Autowired private TontinePackRepository packRepository;
    @Autowired private com.optimize.elykia.inventory.infrastructure.persistence.CatalogPackRepository catalogPackRepository;
    @Autowired private com.optimize.elykia.inventory.infrastructure.persistence.CatalogPackVersionRepository catalogPackVersionRepository;
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void packMemberHalfway_gaugeFollowsContributionsAndHidesTheNetBalance() throws Exception {
        TontineSession session = persistSession("G9-PACK-" + System.nanoTime());
        TontinePack pack = persistPack(session.getId(), "PACK-G9-" + System.nanoTime(), new BigDecimal("80000.00"));
        Client client = persistClient("g9.pack." + System.nanoTime());
        TontineMember member = persistMember(session, client);
        member.setTontinePackId(pack.getId());
        member.setFormulaType(TontineFormulaType.PACK);
        member.setAvailableContribution(new BigDecimal("40000.00"));
        member.setTotalContribution(new BigDecimal("44000.00"));
        member.setSocietyShare(new BigDecimal("4000.00"));
        member.setDeliveryStatus(TontineMemberDeliveryStatus.READY);
        memberRepository.saveAndFlush(member);

        CustomerTontinePackProgressDto dto = progressService.progressFor(
                memberRepository.findByIdWithClient(member.getId()).orElseThrow());

        assertEquals("PACK", dto.getProgressKind());
        assertEquals(55, dto.getProgressPercent());
        assertEquals(55, dto.getPackProgressPercent());
        assertEquals("Prête", dto.getDeliveryStatusLabel());
        assertEquals(11, dto.getSessionMonthCount());
        JsonNode json = objectMapper.valueToTree(dto);
        assertFalse(json.has("availableContribution"));
        assertFalse(json.has("societyShare"));
        assertFalse(json.has("estimatedCost"));
        assertFalse(json.has("estimatedMargin"));
        assertFalse(json.has("projectedBalance"));
        assertNull(json.get("societyShare"));
    }

    @Test
    void missingPackRow_fallsBackToSessionMonthsWithoutError() {
        TontineSession session = persistSession("G9-MISS-" + System.nanoTime());
        Client client = persistClient("g9.miss." + System.nanoTime());
        TontineMember member = persistMember(session, client);
        member.setTontinePackId(9_999_999L);
        member.setValidatedMonths(5);
        memberRepository.saveAndFlush(member);

        CustomerTontinePackProgressDto dto = progressService.progressFor(
                memberRepository.findByIdWithClient(member.getId()).orElseThrow());

        assertEquals("SESSION", dto.getProgressKind());
        assertEquals(11, dto.getSessionMonthCount());
        assertEquals(45, dto.getProgressPercent());
        assertNull(dto.getPackId());
    }

    private TontineSession persistSession(String code) {
        TontineSession session = new TontineSession();
        session.setYear(2091);
        session.setName("Session G9");
        session.setCode(code);
        session.setKind(TontineSessionKind.EXTRA);
        session.setStartDate(LocalDate.of(2026, 1, 1));
        session.setEndDate(LocalDate.of(2026, 11, 30));
        session.setStatus(TontineSessionStatus.ACTIVE);
        session.setTotalRevenue(TontineMoney.ZERO);
        return sessionRepository.saveAndFlush(session);
    }

    private TontinePack persistPack(Long sessionId, String code, BigDecimal price) {
        TontinePack pack = new TontinePack();
        pack.setTontineSessionId(sessionId);
        pack.setCode(code);
        pack.setName("Pack G9");
        pack.setPackPrice(price);
        pack.setRetailValue(price);
        pack.setEstimatedCost(new BigDecimal("50000.00"));
        pack.setEstimatedMargin(new BigDecimal("30000.00"));
        pack.setStatus(TontinePackStatus.PUBLISHED);
        pack.setCreatedAt(LocalDateTime.now());
        pack.setUpdatedAt(LocalDateTime.now());
        pack.setCreatedBy("test");
        pack.setUpdatedBy("test");
        com.optimize.elykia.inventory.domain.CatalogPack catalog = new com.optimize.elykia.inventory.domain.CatalogPack();
        catalog.setCode(code);
        catalog.setName("Pack G9");
        catalog.setStatus(com.optimize.elykia.inventory.domain.CatalogPackStatus.ACTIVE);
        catalog.setCreatedAt(LocalDateTime.now());
        catalog.setUpdatedAt(LocalDateTime.now());
        catalog.setCreatedBy("test");
        catalog.setUpdatedBy("test");
        catalog.getUsages().add(com.optimize.elykia.inventory.domain.CatalogPackUsage.TONTINE);
        catalog = catalogPackRepository.saveAndFlush(catalog);
        com.optimize.elykia.inventory.domain.CatalogPackVersion version =
                new com.optimize.elykia.inventory.domain.CatalogPackVersion();
        version.setCatalogPackId(catalog.getId());
        version.setVersionNumber(1);
        version.setCreatedAt(LocalDateTime.now());
        version.setCreatedBy("test");
        version = catalogPackVersionRepository.saveAndFlush(version);
        catalog.setCurrentVersionId(version.getId());
        catalogPackRepository.saveAndFlush(catalog);
        pack.setCatalogPackId(catalog.getId());
        pack.setCatalogPackVersionId(version.getId());
        return packRepository.saveAndFlush(pack);
    }

    private Client persistClient(String code) {
        Client client = new Client();
        client.setFirstname("Client");
        client.setLastname("G9");
        client.setCode(code);
        client.setPhone("07" + String.valueOf(Math.abs(System.nanoTime())).substring(0, 8));
        client.setCollector("COMG9");
        client.setTontineCollector("COMG9");
        client.setClientType(ClientType.CLIENT);
        return clientRepository.saveAndFlush(client);
    }

    private TontineMember persistMember(TontineSession session, Client client) {
        TontineMember member = new TontineMember();
        member.setTontineSession(session);
        member.setClient(client);
        member.setRegistrationDate(LocalDateTime.of(2026, 1, 10, 9, 0));
        member.setFrequency(TontineMemberFrequency.DAILY);
        member.setAmount(TontineMoney.of(200));
        member.setTotalContribution(TontineMoney.ZERO);
        member.setSocietyShare(TontineMoney.ZERO);
        member.setAvailableContribution(TontineMoney.ZERO);
        member.setValidatedMonths(0);
        member.setCurrentMonthDays(0);
        member.setDeliveryStatus(TontineMemberDeliveryStatus.SESSION_INPROGRESS);
        member.setCarnetVerified(false);
        member.setState(State.ENABLED);
        return memberRepository.saveAndFlush(member);
    }
}
