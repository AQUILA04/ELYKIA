package com.optimize.elykia.organization.application;

import com.optimize.common.entities.enums.State;
import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.models.UserAccount;
import com.optimize.common.securities.security.agency.AgencyContext;
import com.optimize.common.securities.security.services.UserDetailsImpl;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.organization.domain.StaffAlertType;
import com.optimize.elykia.organization.domain.StaffContract;
import com.optimize.elykia.organization.domain.StaffContractStatus;
import com.optimize.elykia.organization.domain.StaffMember;
import com.optimize.elykia.organization.domain.StaffStatus;
import com.optimize.elykia.organization.infrastructure.persistence.StaffAlertLogRepository;
import com.optimize.elykia.organization.infrastructure.persistence.StaffChangeHistoryRepository;
import com.optimize.elykia.organization.infrastructure.persistence.StaffContractAmendmentRepository;
import com.optimize.elykia.organization.infrastructure.persistence.StaffContractRepository;
import com.optimize.elykia.organization.infrastructure.persistence.StaffContractTypeRefRepository;
import com.optimize.elykia.organization.infrastructure.persistence.StaffDocumentRepository;
import com.optimize.elykia.organization.infrastructure.persistence.StaffJobRoleRefRepository;
import com.optimize.elykia.organization.infrastructure.persistence.StaffMemberRepository;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

import java.time.Clock;
import java.time.Instant;
import java.time.LocalDate;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyInt;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class StaffLifecycleAndSecurityTest {

    @Mock private StaffMemberRepository staffMemberRepository;
    @Mock private StaffDocumentRepository staffDocumentRepository;
    @Mock private StaffChangeHistoryRepository historyRepository;
    @Mock private StaffJobRoleRefRepository jobRoleRefRepository;
    @Mock private StaffContractTypeRefRepository contractTypeRefRepository;
    @Mock private StaffContractRepository contractRepository;
    @Mock private StaffContractAmendmentRepository amendmentRepository;
    @Mock private StaffAlertLogRepository alertLogRepository;
    @Mock private UserService userService;
    @Mock private CommercialAccountAssignmentService assignmentService;
    @Mock private com.optimize.elykia.notification.api.AppNotificationFacade notificationFacade;

    private final Clock fixedClock = Clock.fixed(Instant.parse("2026-06-15T08:00:00Z"), ZoneOffset.UTC);

    private StaffDirectoryService directoryService;
    private StaffContractLifecycleService contractService;
    private StaffContractAlertScheduler alertScheduler;

    @BeforeEach
    void setUp() {
        directoryService = new StaffDirectoryService(
                staffMemberRepository, staffDocumentRepository, historyRepository,
                jobRoleRefRepository, contractTypeRefRepository, contractRepository,
                userService, assignmentService, fixedClock);
        alertScheduler = new StaffContractAlertScheduler(
                contractRepository, alertLogRepository, staffDocumentRepository,
                staffMemberRepository, notificationFacade, fixedClock);
        contractService = new StaffContractLifecycleService(
                contractRepository, amendmentRepository, contractTypeRefRepository,
                jobRoleRefRepository, directoryService, userService, alertScheduler, fixedClock);
    }

    @Test
    void userDetailsImplReflectsActiveAndState() {
        UserAccount acc = new UserAccount();
        acc.setUsername("com01");
        acc.setPassword("secret");
        acc.setActive(false);

        User user = new User("Jean", "Koffi", "M", "jean@elykia.tg", "90000001", acc);
        user.setId(42L);
        user.setState(State.ENABLED);

        assertFalse(UserDetailsImpl.build(user).isEnabled());

        acc.setActive(true);
        assertTrue(UserDetailsImpl.build(user).isEnabled());

        user.setState(State.DISABLED);
        assertFalse(UserDetailsImpl.build(user).isEnabled());
    }

    @Test
    void findByUserIsScopedToTheCurrentAgency() {
        StaffMember member = new StaffMember();
        member.setUserId(99L);
        member.setAgencyId(2L);
        member.setState(State.ENABLED);
        when(staffMemberRepository.findByUserId(99L)).thenReturn(Optional.of(member));

        try {
            AgencyContext.setCurrentAgencyId(2L);
            assertTrue(directoryService.findByUser(99L).isPresent());
            AgencyContext.setCurrentAgencyId(3L);
            assertTrue(directoryService.findByUser(99L).isEmpty());
        } finally {
            AgencyContext.clear();
        }
    }

    @Test
    void suspendRevokesLinkedUserAccountImmediately() {
        StaffMember member = new StaffMember();
        member.setId(10L);
        member.setUserId(99L);
        member.setStatus(StaffStatus.ACTIVE);
        member.setState(State.ENABLED);

        when(staffMemberRepository.findById(10L)).thenReturn(Optional.of(member));
        when(staffMemberRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        lenient().when(userService.getCurrentUser()).thenReturn(null);

        StaffMember suspended = directoryService.suspend(10L, "Absence prolongée non justifiée");

        assertEquals(StaffStatus.SUSPENDED, suspended.getStatus());
        verify(userService).setActive(99L, false);
        verify(historyRepository).save(any());
    }

    @Test
    void suspendClosesCommercialAssignmentWithoutInventingAHolder() {
        StaffMember member = new StaffMember();
        member.setId(10L);
        member.setUserId(99L);
        member.setPromoterId(4L);
        member.setStatus(StaffStatus.ACTIVE);
        member.setState(State.ENABLED);

        when(staffMemberRepository.findById(10L)).thenReturn(Optional.of(member));
        when(staffMemberRepository.save(any())).thenAnswer(inv -> inv.getArgument(0));
        lenient().when(userService.getCurrentUser()).thenReturn(null);

        directoryService.suspend(10L, "Absence prolongée non justifiée");

        verify(assignmentService).closeOpenAssignmentsForPerson(eq(4L), eq(LocalDate.of(2026, 6, 15)));
    }

    @Test
    void validateContractBlocksOverlappingActiveContract() {
        StaffContract draft = new StaffContract();
        draft.setId(5L);
        draft.setStaffMemberId(10L);
        draft.setStatus(StaffContractStatus.DRAFT);
        draft.setState(State.ENABLED);
        draft.setStartDate(LocalDate.of(2026, 1, 1));
        draft.setEndDate(LocalDate.of(2026, 12, 31));

        when(contractRepository.findById(5L)).thenReturn(Optional.of(draft));
        when(contractRepository.existsOverlappingActiveContract(eq(10L), eq(5L), any(), any())).thenReturn(true);

        assertThrows(CustomValidationException.class, () -> contractService.validateAndActivate(5L));
    }

    @Test
    void alertSchedulerEmitsIdempotentlyAcrossThresholds() {
        StaffContract c = new StaffContract();
        c.setId(7L);
        c.setStaffMemberId(10L);
        c.setAgencyId(1L);
        c.setStatus(StaffContractStatus.ACTIVE);
        c.setEndDate(LocalDate.of(2026, 6, 22)); // J-7 from 2026-06-15

        when(contractRepository.findActiveWithAlertableDates()).thenReturn(List.of(c));
        when(alertLogRepository.existsByStaffContractIdAndAlertTypeAndThresholdDays(
                eq(7L), eq(StaffAlertType.CONTRACT_EXPIRY), anyInt())).thenReturn(false);
        when(alertLogRepository.save(any())).thenAnswer(inv -> {
            var log = inv.getArgument(0, com.optimize.elykia.organization.domain.StaffAlertLog.class);
            log.setId(100L);
            return log;
        });
        when(staffDocumentRepository.findByExpiresOnIsNotNullAndState(State.ENABLED)).thenReturn(List.of());
        when(staffMemberRepository.findById(10L)).thenReturn(Optional.empty());

        int emitted = alertScheduler.scanAndEmitAlerts();
        // J-30, J-15, J-7 are all >= 7 days remaining -> 3 alerts emitted
        assertEquals(3, emitted);
        verify(notificationFacade, org.mockito.Mockito.times(3))
                .notifyStaffAlert(eq(100L), any(), any(), eq("/equipe/contracts"));
        assertEquals(StaffContractStatus.EXPIRING_SOON, c.getStatus());
    }

    @Test
    void alertSchedulerMarksExpiredContractWithoutDecision() {
        StaffContract c = new StaffContract();
        c.setId(8L);
        c.setStaffMemberId(10L);
        c.setAgencyId(1L);
        c.setStatus(StaffContractStatus.EXPIRING_SOON);
        c.setEndDate(LocalDate.of(2026, 6, 1));

        when(contractRepository.findActiveWithAlertableDates()).thenReturn(List.of(c));
        when(alertLogRepository.existsByStaffContractIdAndAlertTypeAndThresholdDays(
                eq(8L), eq(StaffAlertType.EXPIRED_NO_DECISION), eq(0))).thenReturn(false);
        when(alertLogRepository.save(any())).thenAnswer(inv -> {
            var log = inv.getArgument(0, com.optimize.elykia.organization.domain.StaffAlertLog.class);
            log.setId(101L);
            return log;
        });
        when(staffDocumentRepository.findByExpiresOnIsNotNullAndState(State.ENABLED)).thenReturn(List.of());
        when(staffMemberRepository.findById(10L)).thenReturn(Optional.empty());

        int emitted = alertScheduler.scanAndEmitAlerts();

        assertEquals(1, emitted);
        assertEquals(StaffContractStatus.EXPIRED_NO_DECISION, c.getStatus());
        verify(notificationFacade).notifyStaffAlert(eq(101L), eq("Contrat expiré sans décision"), any(), eq("/equipe/contracts"));
    }

    @Test
    void alertSchedulerSkipsDuplicateContractAlert() {
        StaffContract c = new StaffContract();
        c.setId(7L);
        c.setStaffMemberId(10L);
        c.setAgencyId(1L);
        c.setStatus(StaffContractStatus.EXPIRING_SOON);
        c.setEndDate(LocalDate.of(2026, 6, 22));

        when(contractRepository.findActiveWithAlertableDates()).thenReturn(List.of(c));
        when(alertLogRepository.existsByStaffContractIdAndAlertTypeAndThresholdDays(
                eq(7L), eq(StaffAlertType.CONTRACT_EXPIRY), anyInt())).thenReturn(true);
        when(staffDocumentRepository.findByExpiresOnIsNotNullAndState(State.ENABLED)).thenReturn(List.of());

        assertEquals(0, alertScheduler.scanAndEmitAlerts());
        verify(notificationFacade, never()).notifyStaffAlert(any(), any(), any(), any());
    }

    @Test
    void alertSchedulerNotifiesExpiredIdentityDocument() {
        com.optimize.elykia.organization.domain.StaffDocument document =
                new com.optimize.elykia.organization.domain.StaffDocument();
        document.setId(55L);
        document.setStaffMemberId(10L);
        document.setTitle("CNI");
        document.setExpiresOn(LocalDate.of(2026, 6, 1));
        document.setState(State.ENABLED);

        when(contractRepository.findActiveWithAlertableDates()).thenReturn(List.of());
        when(staffDocumentRepository.findByExpiresOnIsNotNullAndState(State.ENABLED)).thenReturn(List.of(document));
        when(alertLogRepository.existsByStaffDocumentIdAndAlertTypeAndThresholdDays(
                eq(55L), eq(StaffAlertType.DOCUMENT_EXPIRY), eq(0))).thenReturn(false);
        when(alertLogRepository.save(any())).thenAnswer(inv -> {
            var log = inv.getArgument(0, com.optimize.elykia.organization.domain.StaffAlertLog.class);
            log.setId(102L);
            return log;
        });

        assertEquals(1, alertScheduler.scanAndEmitAlerts());
        verify(notificationFacade).notifyStaffAlert(eq(102L), eq("Pièce expirée"), any(), eq("/equipe/personnel"));
    }

    @Test
    void alertSchedulerSkipsDuplicateExpiredDocumentAlert() {
        com.optimize.elykia.organization.domain.StaffDocument document =
                new com.optimize.elykia.organization.domain.StaffDocument();
        document.setId(55L);
        document.setStaffMemberId(10L);
        document.setTitle("CNI");
        document.setExpiresOn(LocalDate.of(2026, 6, 1));

        when(contractRepository.findActiveWithAlertableDates()).thenReturn(List.of());
        when(staffDocumentRepository.findByExpiresOnIsNotNullAndState(State.ENABLED)).thenReturn(List.of(document));
        when(alertLogRepository.existsByStaffDocumentIdAndAlertTypeAndThresholdDays(
                eq(55L), eq(StaffAlertType.DOCUMENT_EXPIRY), eq(0))).thenReturn(true);

        assertEquals(0, alertScheduler.scanAndEmitAlerts());
        verify(notificationFacade, never()).notifyStaffAlert(any(), any(), any(), any());
    }

    @Test
    void resolveContractAlertsClearsManagerNotifications() {
        com.optimize.elykia.organization.domain.StaffAlertLog alert =
                new com.optimize.elykia.organization.domain.StaffAlertLog();
        alert.setId(100L);
        when(alertLogRepository.findByStaffContractId(7L)).thenReturn(List.of(alert));

        alertScheduler.resolveContractAlerts(7L);

        verify(notificationFacade).resolveByTypeAndEntityId(
                com.optimize.elykia.notification.api.AppNotificationType.STAFF_ALERT, 100L);
        alertScheduler.resolveContractAlerts(null);
    }
}
