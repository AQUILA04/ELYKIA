package com.optimize.elykia.tontine.application;

import com.optimize.elykia.tontine.domain.TontineMoney;

import com.optimize.common.entities.enums.State;
import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.client.entity.Client;
import com.optimize.elykia.tontine.web.dto.AdjustTontineSocietyShareDto;
import com.optimize.elykia.tontine.web.dto.TontineSocietyShareAdjustmentDto;
import com.optimize.elykia.tontine.domain.TontineCollection;
import com.optimize.elykia.tontine.domain.TontineMember;
import com.optimize.elykia.tontine.domain.TontineSession;
import com.optimize.elykia.tontine.domain.TontineSocietyShareAdjustment;
import com.optimize.elykia.tontine.domain.TontineMemberDeliveryStatus;
import com.optimize.elykia.tontine.domain.TontineSessionStatus;
import com.optimize.elykia.tontine.domain.TontineSocietyShareAdjustmentOutcome;
import com.optimize.elykia.tontine.domain.TontineSocietyShareStatus;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineCollectionRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineDeliveryRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineMemberRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineSocietyShareAdjustmentRepository;
import com.optimize.elykia.tontine.domain.TontineProjectedBalanceCalculator;
import com.optimize.elykia.tontine.domain.TontineSocietyShareAdjustmentMode;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.LocalDateTime;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.*;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.*;

@ExtendWith(MockitoExtension.class)
class TontineSocietyShareAdjustmentServiceTest {

    @Mock private TontineMemberRepository memberRepository;
    @Mock private TontineCollectionRepository collectionRepository;
    @Mock private TontineSocietyShareAdjustmentRepository adjustmentRepository;
    @Mock private TontineDeliveryRepository deliveryRepository;
    @Mock private TontineService tontineService;
    @Mock private UserService userService;
    @Mock private TontineProjectedBalanceCalculator projectedBalanceCalculator;
    @Mock private User user;

    private TontineSocietyShareAdjustmentService service;
    private TontineMember member;

    @BeforeEach
    void setUp() {
        service = new TontineSocietyShareAdjustmentService(memberRepository, collectionRepository,
                adjustmentRepository, deliveryRepository, tontineService, userService, projectedBalanceCalculator);
        member = new TontineMember();
        member.setId(7L);
        TontineSession session = new TontineSession();
        session.setId(1L);
        session.setStatus(TontineSessionStatus.ACTIVE);
        session.setSocietyShareAdjustmentMode(TontineSocietyShareAdjustmentMode.OPTIONAL);
        member.setTontineSession(session);
        Client client = new Client();
        client.setTontineCollector("com1");
        member.setClient(client);
        member.setDeliveryStatus(TontineMemberDeliveryStatus.SESSION_INPROGRESS);
        member.setTotalContribution(TontineMoney.of(10000.0));
        member.setSocietyShare(TontineMoney.of(1000.0));
        member.setSocietyShareComputed(TontineMoney.of(1000.0));
        member.setAvailableContribution(TontineMoney.of(9000.0));

        lenient().when(memberRepository.findByIdForUpdate(7L)).thenReturn(Optional.of(member));
        lenient().when(userService.getCurrentUser()).thenReturn(user);
        lenient().when(user.getUsername()).thenReturn("com1");
        lenient().when(user.is(anyString())).thenReturn(false);
        lenient().when(user.is("PROMOTER")).thenReturn(true);
        lenient().when(collectionRepository.findByTontineMember_IdAndStateOrderByCollectionDateAscIdAsc(7L, State.ENABLED))
                .thenReturn(List.of(collection(10000.0)));
        lenient().when(adjustmentRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        lenient().when(deliveryRepository.findByTontineMemberId(7L)).thenReturn(Optional.empty());
    }

    @Test
    void disabledSessionRefusesTheEntryAndIgnoresTheOrderOne() {
        member.getTontineSession().setSocietyShareAdjustmentMode(TontineSocietyShareAdjustmentMode.DISABLED);

        assertThrows(CustomValidationException.class, () -> service.adjust(7L, dto(3000.0)));
        assertNull(service.adjustForDelivery(member, dto(3000.0), "DLV-1"));
        assertNull(member.getSocietyShareOverride());
    }

    @Test
    void mandatorySessionBlocksAnOrderWithoutTheStep() {
        member.getTontineSession().setSocietyShareAdjustmentMode(TontineSocietyShareAdjustmentMode.MANDATORY);

        assertThrows(CustomValidationException.class, () -> service.requireMandatoryStep(member, null));
        assertDoesNotThrow(() -> service.requireMandatoryStep(member, dto(1000.0)));
        member.setSocietyShareStatus(TontineSocietyShareStatus.CONFIRMED);
        assertDoesNotThrow(() -> service.requireMandatoryStep(member, null));
    }

    @Test
    void mandatoryStepIsSkippedWithoutCollectionsOrOutsideTheMandatoryMode() {
        member.getTontineSession().setSocietyShareAdjustmentMode(TontineSocietyShareAdjustmentMode.OPTIONAL);
        assertDoesNotThrow(() -> service.requireMandatoryStep(member, null));

        member.getTontineSession().setSocietyShareAdjustmentMode(TontineSocietyShareAdjustmentMode.MANDATORY);
        when(collectionRepository.findByTontineMember_IdAndStateOrderByCollectionDateAscIdAsc(7L, State.ENABLED))
                .thenReturn(List.of());
        assertDoesNotThrow(() -> service.requireMandatoryStep(member, null));
    }

    @Test
    void equalAmountValidatesWithoutRecalculation() {
        TontineSocietyShareAdjustmentDto result = service.adjust(7L, dto(1000.4));

        assertEquals(TontineSocietyShareAdjustmentOutcome.VALIDATED, result.getOutcome());
        assertEquals(TontineSocietyShareStatus.CONFIRMED, member.getSocietyShareStatus());
        assertNull(member.getSocietyShareOverride());
        assertEquals(0.0, TontineMoney.toDouble(result.getDelta()));
        verify(tontineService, never()).recalculateMemberAfterSocietyShareChange(any());
    }

    @Test
    void differentAmountReplacesTheShareAndRecalculates() {
        doAnswer(inv -> {
            member.setSocietyShare(member.getSocietyShareOverride());
            member.setAvailableContribution(TontineMoney.subtract(TontineMoney.of(10000.0), member.getSocietyShareOverride()));
            return null;
        }).when(tontineService).recalculateMemberAfterSocietyShareChange(member);

        TontineSocietyShareAdjustmentDto result = service.adjust(7L, dto(3000.0));

        assertEquals(TontineSocietyShareAdjustmentOutcome.ADJUSTED, result.getOutcome());
        assertEquals(3000.0, TontineMoney.toDouble(member.getSocietyShareOverride()));
        assertEquals(TontineSocietyShareStatus.ADJUSTED, member.getSocietyShareStatus());
        assertFalse(Boolean.TRUE.equals(member.getSocietyShareLocked()));
        assertEquals(1000.0, TontineMoney.toDouble(result.getComputedSocietyShare()));
        assertEquals(1000.0, TontineMoney.toDouble(result.getPreviousSocietyShare()));
        assertEquals(3000.0, TontineMoney.toDouble(result.getNewSocietyShare()));
        assertEquals(2000.0, TontineMoney.toDouble(result.getDelta()));
        assertEquals(9000.0, TontineMoney.toDouble(result.getPreviousAvailable()));
        assertEquals(7000.0, TontineMoney.toDouble(result.getNewAvailable()));
    }

    @Test
    void recoveryManagerLocksTheShare() {
        lenient().when(user.is("PROMOTER")).thenReturn(false);
        when(user.is("RECOVERY_MANAGER")).thenReturn(true);

        service.adjust(7L, dto(1000.0));

        assertTrue(member.getSocietyShareLocked());
    }

    @Test
    void commercialIsRejectedOnceRecoveryManagerValidated() {
        member.setSocietyShareLocked(true);

        assertThrows(CustomValidationException.class, () -> service.adjust(7L, dto(3000.0)));
        verify(tontineService, never()).recalculateMemberAfterSocietyShareChange(any());
    }

    @Test
    void commercialAdjustmentDuringOrderIsRecordedAsRejected() {
        member.setSocietyShareLocked(true);

        TontineSocietyShareAdjustmentDto result = service.adjustForDelivery(member, dto(3000.0), "CMD-1");

        assertEquals(TontineSocietyShareAdjustmentOutcome.REJECTED, result.getOutcome());
        assertNull(member.getSocietyShareOverride());
        assertEquals(1000.0, TontineMoney.toDouble(member.getSocietyShare()));
    }

    @Test
    void deliveredMemberIsReadOnly() {
        member.setDeliveryStatus(TontineMemberDeliveryStatus.DELIVERED);
        assertThrows(CustomValidationException.class, () -> service.adjust(7L, dto(3000.0)));
    }

    @Test
    void noCollectionMeansNoAdjustment() {
        when(collectionRepository.findByTontineMember_IdAndStateOrderByCollectionDateAscIdAsc(7L, State.ENABLED))
                .thenReturn(List.of());
        assertThrows(CustomValidationException.class, () -> service.adjust(7L, dto(3000.0)));
    }

    @Test
    void amountAboveRegularContributionsIsRefused() {
        assertThrows(CustomValidationException.class, () -> service.adjust(7L, dto(10002.0)));
    }

    @Test
    void otherCommercialsMemberIsRefused() {
        when(user.getUsername()).thenReturn("com2");
        assertThrows(CustomValidationException.class, () -> service.adjust(7L, dto(3000.0)));
    }

    @Test
    void replayedReferenceReturnsTheStoredResult() {
        TontineSocietyShareAdjustment stored = new TontineSocietyShareAdjustment();
        stored.setReference("ref-1");
        stored.setOutcome(TontineSocietyShareAdjustmentOutcome.ADJUSTED);
        stored.setAdjustedAt(LocalDateTime.now());
        when(adjustmentRepository.findFirstByReference("ref-1")).thenReturn(Optional.of(stored));
        AdjustTontineSocietyShareDto dto = dto(3000.0);
        dto.setReference("ref-1");

        TontineSocietyShareAdjustmentDto result = service.adjust(7L, dto);

        assertEquals("ref-1", result.getReference());
        verify(adjustmentRepository, never()).save(any());
        verify(tontineService, never()).recalculateMemberAfterSocietyShareChange(any());
    }

    private static AdjustTontineSocietyShareDto dto(double amount) {
        AdjustTontineSocietyShareDto dto = new AdjustTontineSocietyShareDto();
        dto.setDeclaredSocietyShare(amount);
        return dto;
    }

    private static TontineCollection collection(double amount) {
        TontineCollection collection = new TontineCollection();
        collection.setAmount(TontineMoney.of(amount));
        return collection;
    }
}
