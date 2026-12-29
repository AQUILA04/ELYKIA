package com.optimize.elykia.integration;

import com.optimize.common.entities.enums.State;
import com.optimize.common.entities.util.TontineParameterConstant;
import com.optimize.common.securities.models.Parameter;
import com.optimize.common.securities.repository.ParameterRepository;
import com.optimize.elykia.client.entity.Client;
import com.optimize.elykia.client.enumeration.ClientType;
import com.optimize.elykia.client.repository.ClientRepository;
import com.optimize.elykia.tontine.application.TontineAllocationMigrationService;
import com.optimize.elykia.tontine.application.TontineSocietyShareV3CutoverService;
import com.optimize.elykia.tontine.domain.TontineAllocationMigrationRun;
import com.optimize.elykia.tontine.domain.TontineAllocationMigrationRunStatus;
import com.optimize.elykia.tontine.domain.TontineCollection;
import com.optimize.elykia.tontine.domain.TontineMember;
import com.optimize.elykia.tontine.domain.TontineMemberDeliveryStatus;
import com.optimize.elykia.tontine.domain.TontineMemberFrequency;
import com.optimize.elykia.tontine.domain.TontineMoney;
import com.optimize.elykia.tontine.domain.TontineSession;
import com.optimize.elykia.tontine.domain.TontineSessionKind;
import com.optimize.elykia.tontine.domain.TontineSessionStatus;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineAllocationMigrationRunRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineCollectionRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineMemberAllocationSnapshotRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineMemberRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineSessionRepository;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.test.context.ActiveProfiles;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.LocalTime;

import static org.assertj.core.api.Assertions.assertThat;

@SpringBootTest
@ActiveProfiles("test")
class L4SocietyShareV3CutoverIntegrationTest extends IntegrationTestSupport {

    @Autowired private TontineSocietyShareV3CutoverService cutoverService;
    @Autowired private TontineAllocationMigrationService migrationService;
    @Autowired private ParameterRepository parameterRepository;
    @Autowired private TontineSessionRepository sessionRepository;
    @Autowired private TontineMemberRepository memberRepository;
    @Autowired private TontineCollectionRepository collectionRepository;
    @Autowired private TontineMemberAllocationSnapshotRepository snapshotRepository;
    @Autowired private TontineAllocationMigrationRunRepository runRepository;
    @Autowired private ClientRepository clientRepository;

    @Test
    void cutoverRecalculatesV2MemberThenIsIdempotent() throws Exception {
        Fixture fixture = seedClosedSessionMember("v3-cutover-a", 31_000);
        setParameter(TontineParameterConstant.SOCIETY_SHARE_VERSION, "V2");
        setParameter(TontineParameterConstant.SOCIETY_SHARE_V3_CUTOVER, "PENDING");

        cutoverService.startOrResume();
        awaitDone();

        TontineMember recalculated = memberRepository.findById(fixture.memberId()).orElseThrow();
        assertThat(recalculated.getTotalContribution()).isEqualByComparingTo("31000");
        assertThat(recalculated.getSocietyShare()).isEqualByComparingTo("1000");
        assertThat(recalculated.getAvailableContribution()).isEqualByComparingTo("30000");
        assertThat(parameterRepository.findByKey(TontineParameterConstant.SOCIETY_SHARE_VERSION).orElseThrow().getValue())
                .isEqualTo("V3");

        long runsAfterFirst = runRepository.count();
        cutoverService.startOrResume();
        assertThat(runRepository.count()).isEqualTo(runsAfterFirst);
        assertThat(parameterRepository.findByKey(TontineParameterConstant.SOCIETY_SHARE_V3_CUTOVER).orElseThrow().getValue())
                .isEqualTo("DONE");
    }

    @Test
    void interruptedRunResumesWithoutDuplicatingSnapshots() throws Exception {
        Fixture fixture = seedClosedSessionMember("v3-cutover-b", 31_000);
        setParameter(TontineParameterConstant.SOCIETY_SHARE_VERSION, "V2");
        setParameter(TontineParameterConstant.SOCIETY_SHARE_V3_CUTOVER, "PENDING");

        TontineAllocationMigrationRun run = new TontineAllocationMigrationRun();
        run.setSessionId(fixture.sessionId());
        run.setFromVersion("V2");
        run.setToVersion("V3");
        run.setStatus(TontineAllocationMigrationRunStatus.RUNNING);
        run.setTriggeredBy("deploy-v3");
        run.setTotalMembers(1);
        run.setProcessedMembers(0);
        run.setFailedMembers(0);
        run.setLastProcessedMemberId(0L);
        run = runRepository.saveAndFlush(run);

        migrationService.processMemberInNewTransaction(run.getId(), fixture.memberId());
        assertThat(snapshotRepository.existsByRun_IdAndMemberId(run.getId(), fixture.memberId())).isTrue();

        cutoverService.startOrResume();
        awaitDone();

        long snapshots = snapshotRepository.findAll().stream()
                .filter(snapshot -> fixture.memberId().equals(snapshot.getMemberId()))
                .count();
        assertThat(snapshots).isEqualTo(1);
        assertThat(runRepository.findById(run.getId()).orElseThrow().getStatus())
                .isEqualTo(TontineAllocationMigrationRunStatus.COMPLETED);
    }

    @Test
    void alreadyV3DoesNotStartAnotherRun() {
        setParameter(TontineParameterConstant.SOCIETY_SHARE_VERSION, "V3");
        setParameter(TontineParameterConstant.SOCIETY_SHARE_V3_CUTOVER, "DONE");
        long before = runRepository.count();

        cutoverService.startOrResume();

        assertThat(runRepository.count()).isEqualTo(before);
        assertThat(cutoverService.writesBlocked()).isFalse();
    }

    private void awaitDone() throws InterruptedException {
        long deadline = System.nanoTime() + java.time.Duration.ofSeconds(30).toNanos();
        while (System.nanoTime() < deadline) {
            String marker = parameterRepository.findByKey(TontineParameterConstant.SOCIETY_SHARE_V3_CUTOVER)
                    .map(Parameter::getValue).orElse("");
            if ("DONE".equals(marker)) {
                return;
            }
            Thread.sleep(200);
        }
        throw new AssertionError("La bascule V3 n'est pas terminée : "
                + parameterRepository.findByKey(TontineParameterConstant.SOCIETY_SHARE_V3_CUTOVER)
                .map(Parameter::getValue).orElse("absent"));
    }

    private Fixture seedClosedSessionMember(String code, double collected) {
        int year = LocalDate.now().getYear();
        TontineSession session = sessionRepository.findAllByYearAndKind(year, TontineSessionKind.ANNUAL).stream()
                .findFirst()
                .orElseGet(() -> {
                    TontineSession created = new TontineSession();
                    created.setYear(year);
                    created.setName("Session bascule " + year);
                    created.setCode("CUTOVER-" + year);
                    created.setKind(TontineSessionKind.ANNUAL);
                    created.setStartDate(LocalDate.of(year, 1, 1));
                    created.setEndDate(LocalDate.of(year, 11, 30));
                    created.setStatus(TontineSessionStatus.CLOSED);
                    created.setTotalRevenue(TontineMoney.of(0));
                    return sessionRepository.saveAndFlush(created);
                });

        Client client = new Client();
        client.setFirstname("Afi");
        client.setLastname(code);
        client.setCode(code);
        client.setPhone("0700000789");
        client.setCollector("cutover.com");
        client.setTontineCollector("cutover.com");
        client.setClientType(ClientType.CLIENT);
        client = clientRepository.saveAndFlush(client);

        TontineMember member = new TontineMember();
        member.setTontineSession(session);
        member.setClient(client);
        member.setRegistrationDate(LocalDateTime.of(session.getStartDate(), LocalTime.NOON));
        member.setFrequency(TontineMemberFrequency.DAILY);
        member.setAmount(TontineMoney.of(1000));
        member.setTotalContribution(TontineMoney.of(collected));
        member.setSocietyShare(TontineMoney.ZERO);
        member.setAvailableContribution(TontineMoney.of(collected));
        member.setValidatedMonths(1);
        member.setCurrentMonthDays(30);
        member.setDeliveryStatus(TontineMemberDeliveryStatus.SESSION_INPROGRESS);
        member.setCarnetVerified(false);
        member.setState(State.ENABLED);
        member = memberRepository.saveAndFlush(member);

        TontineCollection collection = new TontineCollection();
        collection.setTontineMember(member);
        collection.setAmount(TontineMoney.of(collected));
        collection.setCollectionDate(LocalDateTime.of(year, 3, 15, 10, 0));
        collection.setCommercialUsername("cutover.com");
        collection.setReference("CUT-" + code);
        collection.setSocietyShareAmount(TontineMoney.ZERO);
        collection.setState(State.ENABLED);
        collectionRepository.saveAndFlush(collection);
        return new Fixture(session.getId(), member.getId());
    }

    private void setParameter(String key, String value) {
        Parameter parameter = parameterRepository.findByKey(key).orElseGet(() -> {
            Parameter created = new Parameter();
            created.setKey(key);
            return created;
        });
        parameter.setValue(value);
        parameter.setDescription(key);
        parameterRepository.saveAndFlush(parameter);
    }

    private record Fixture(Long sessionId, Long memberId) {
    }
}
