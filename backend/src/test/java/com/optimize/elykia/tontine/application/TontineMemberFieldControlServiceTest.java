package com.optimize.elykia.tontine.application;

import com.optimize.elykia.tontine.domain.TontineMoney;

import com.optimize.common.entities.enums.State;
import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.client.entity.Client;
import com.optimize.elykia.tontine.web.dto.CreateTontineMemberFieldControlDto;
import com.optimize.elykia.tontine.web.dto.CreateTontineMemberFieldControlMonthDto;
import com.optimize.elykia.tontine.web.dto.TontineMemberFieldControlDto;
import com.optimize.elykia.tontine.domain.TontineCollection;
import com.optimize.common.securities.service.ParameterService;
import com.optimize.elykia.tontine.domain.TontineMember;
import com.optimize.elykia.tontine.domain.TontineMemberFieldControl;
import com.optimize.elykia.tontine.domain.TontineMemberFieldControlLine;
import com.optimize.elykia.tontine.domain.TontineSession;
import com.optimize.elykia.sale.domain.FieldControlStatus;
import com.optimize.elykia.tontine.domain.TontineSessionStatus;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineCollectionRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineMemberFieldControlRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineMemberRepository;
import com.optimize.elykia.tontine.api.TontineCarnetRecontrolPort;
import com.optimize.elykia.tontine.domain.TontineAmountHistoryHelper;
import com.optimize.elykia.shared.security.UserProfilConstant;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.YearMonth;
import java.util.List;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyList;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.lenient;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class TontineMemberFieldControlServiceTest {

    @Mock
    private TontineMemberFieldControlRepository repository;
    @Mock
    private TontineMemberRepository tontineMemberRepository;
    @Mock
    private TontineCollectionRepository tontineCollectionRepository;
    @Mock
    private TontineCarnetRecontrolPort recontrolPolicy;
    @Mock
    private ParameterService parameterService;
    @Mock
    private ApplicationEventPublisher eventPublisher;
    @Mock
    private UserService userService;
    @Mock
    private TontineAmountHistoryHelper amountHistoryHelper;
    @Mock
    private TontineService tontineService;
    @InjectMocks
    private TontineMemberFieldControlService service;

    @BeforeEach
    void stubPromoters() {
        User com001 = mock(User.class);
        User com003 = mock(User.class);
        User com015 = mock(User.class);
        User com020 = mock(User.class);
        lenient().when(com001.getUsername()).thenReturn("COM001");
        lenient().when(com003.getUsername()).thenReturn("COM003");
        lenient().when(com015.getUsername()).thenReturn("COM015");
        lenient().when(com020.getUsername()).thenReturn("COM020");
        lenient().when(userService.getByUserProfil(UserProfilConstant.PROMOTER))
                .thenReturn(List.of(com001, com003, com015, com020));
    }

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void create_rejectsMonthOutsideTontineCalendar() {
        CreateTontineMemberFieldControlDto request = request("CTRL-001", month(2026, 12, "COM003", 25_000.0));
        when(repository.existsByReference("CTRL-001")).thenReturn(false);
        when(tontineMemberRepository.findById(10L)).thenReturn(Optional.of(member(10L, "COM003")));

        CustomValidationException exception = assertThrows(CustomValidationException.class,
                () -> service.create(10L, request));
        assertEquals("Le mois 12 n'est pas un mois de session tontine (janvier–novembre).", exception.getMessage());
        verify(tontineCollectionRepository, never())
                .findByTontineMember_IdAndStateOrderByCollectionDateAscIdAsc(10L, State.ENABLED);
    }

    @Test
    void create_acceptsJanuaryInFallbackCalendar() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("RM001", "N/A", List.of()));
        CreateTontineMemberFieldControlDto request = request("CTRL-JAN-001", month(2027, 1, "COM003", 10_000.0));
        when(repository.existsByReference("CTRL-JAN-001")).thenReturn(false);
        when(tontineMemberRepository.findById(10L)).thenReturn(Optional.of(member(10L, "COM003")));
        when(tontineCollectionRepository.findByTontineMember_IdAndStateOrderByCollectionDateAscIdAsc(10L, State.ENABLED))
                .thenReturn(List.of());
        when(repository.save(any(TontineMemberFieldControl.class))).thenAnswer(inv -> {
            TontineMemberFieldControl c = inv.getArgument(0);
            c.setId(99L);
            return c;
        });

        TontineMemberFieldControlDto result = service.create(10L, request);

        assertEquals(99L, result.getId());
        assertEquals(1, result.getLines().size());
        assertEquals(1, result.getLines().get(0).getMonth());
    }

    @Test
    void create_rejectsDuplicateMonthForSameCommercial() {
        CreateTontineMemberFieldControlDto request = request("CTRL-002",
                month(2026, 2, "COM003", 25_000.0), month(2026, 2, "COM003", 30_000.0));
        when(repository.existsByReference("CTRL-002")).thenReturn(false);
        when(tontineMemberRepository.findById(10L)).thenReturn(Optional.of(member(10L, "COM003")));

        CustomValidationException exception = assertThrows(CustomValidationException.class,
                () -> service.create(10L, request));
        assertTrue(exception.getMessage().contains("en double"));
        verify(repository, never()).save(any());
    }

    @Test
    void create_rejectsMissingCommercial() {
        CreateTontineMemberFieldControlMonthDto withoutCommercial = month(2026, 2, null, 10_000.0);
        withoutCommercial.setCommercialUsername("  ");
        CreateTontineMemberFieldControlDto request = request("CTRL-004", withoutCommercial);
        when(repository.existsByReference("CTRL-004")).thenReturn(false);
        when(tontineMemberRepository.findById(10L)).thenReturn(Optional.of(member(10L, "COM003")));

        CustomValidationException exception = assertThrows(CustomValidationException.class,
                () -> service.create(10L, request));
        assertEquals("Le commercial est obligatoire pour chaque mois contrôlé.", exception.getMessage());
    }

    @Test
    void create_splitsSystemAmountsByCommercialAndIgnoresClientSystemHint() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("field.agent", "n/a"));
        // Client envoie un systemAmount implicite via notebook seulement ; le serveur recalcule.
        CreateTontineMemberFieldControlDto request = request("CTRL-003",
                month(2026, 2, "COM003", 100_000.0),
                month(2026, 2, "COM015", 40_000.0),
                month(2026, 3, "COM015", 20_000.0));
        request.setObservedAt(LocalDateTime.of(2026, 3, 31, 17, 0));
        request.setNote("Contrôle multi-commerciaux");
        TontineMember member = member(10L, "COM015");
        when(repository.existsByReference("CTRL-003")).thenReturn(false);
        when(tontineMemberRepository.findById(10L)).thenReturn(Optional.of(member));
        when(tontineCollectionRepository.findByTontineMember_IdAndStateOrderByCollectionDateAscIdAsc(10L, State.ENABLED))
                .thenReturn(List.of(
                        collection(80_000.0, LocalDateTime.of(2026, 2, 4, 9, 0), "COM003"),
                        collection(20_000.0, LocalDateTime.of(2026, 2, 10, 9, 0), "COM003"),
                        collection(35_000.0, LocalDateTime.of(2026, 2, 12, 9, 0), "COM015"),
                        collection(30_000.0, LocalDateTime.of(2026, 3, 12, 9, 0), "COM015"),
                        collection(50_000.0, LocalDateTime.of(2025, 2, 4, 9, 0), "COM003")));
        when(repository.save(any(TontineMemberFieldControl.class))).thenAnswer(invocation -> {
            TontineMemberFieldControl control = invocation.getArgument(0);
            control.setId(90L);
            return control;
        });

        TontineMemberFieldControlDto result = service.create(10L, request);

        assertEquals(90L, result.getId());
        assertEquals(160_000.0, result.getNotebookTotalAmount());
        // Système : COM003/fév 100k + COM015/fév 35k + COM015/mars 30k = 165k
        assertEquals(165_000.0, result.getSystemTotalAmount());
        assertEquals(-5_000.0, result.getDifferenceAmount());
        assertEquals(FieldControlStatus.ECART, result.getStatus());
        assertEquals(3, result.getLines().size());
        assertEquals("COM003", result.getLines().get(0).getCommercialUsername());
        assertEquals(100_000.0, result.getLines().get(0).getSystemAmount());
        assertEquals("COM015", result.getLines().get(1).getCommercialUsername());
        assertEquals(35_000.0, result.getLines().get(1).getSystemAmount());
        assertEquals(2, result.getCollectors().size());
        assertTrue(result.getUncontrolledCollectors().isEmpty());
        verify(repository).save(any(TontineMemberFieldControl.class));
    }

    @Test
    void create_allowsSameMonthForDifferentCommercials() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("field.agent", "n/a"));
        CreateTontineMemberFieldControlDto request = request("CTRL-005",
                month(2026, 2, "COM003", 50_000.0),
                month(2026, 2, "COM015", 50_000.0));
        when(repository.existsByReference("CTRL-005")).thenReturn(false);
        when(tontineMemberRepository.findById(10L)).thenReturn(Optional.of(member(10L, "COM015")));
        when(tontineCollectionRepository.findByTontineMember_IdAndStateOrderByCollectionDateAscIdAsc(10L, State.ENABLED))
                .thenReturn(List.of(
                        collection(50_000.0, LocalDateTime.of(2026, 2, 4, 9, 0), "COM003"),
                        collection(50_000.0, LocalDateTime.of(2026, 2, 10, 9, 0), "COM015")));
        when(repository.save(any(TontineMemberFieldControl.class))).thenAnswer(invocation -> {
            TontineMemberFieldControl control = invocation.getArgument(0);
            control.setId(91L);
            return control;
        });

        TontineMemberFieldControlDto result = service.create(10L, request);

        assertEquals(FieldControlStatus.CONFORME, result.getStatus());
        assertEquals(2, result.getLines().size());
        assertEquals(2, result.getCollectors().size());
    }

    @Test
    void create_listsUncontrolledCommercialWhenOnlyOneIsChecked() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("field.agent", "n/a"));
        CreateTontineMemberFieldControlDto request = request("CTRL-006",
                month(2026, 2, "COM003", 100_000.0));
        when(repository.existsByReference("CTRL-006")).thenReturn(false);
        when(tontineMemberRepository.findById(10L)).thenReturn(Optional.of(member(10L, "COM015")));
        when(tontineCollectionRepository.findByTontineMember_IdAndStateOrderByCollectionDateAscIdAsc(10L, State.ENABLED))
                .thenReturn(List.of(
                        collection(100_000.0, LocalDateTime.of(2026, 2, 4, 9, 0), "COM003"),
                        collection(40_000.0, LocalDateTime.of(2026, 3, 4, 9, 0), "COM015")));
        when(repository.save(any(TontineMemberFieldControl.class))).thenAnswer(invocation -> {
            TontineMemberFieldControl control = invocation.getArgument(0);
            control.setId(92L);
            return control;
        });

        TontineMemberFieldControlDto result = service.create(10L, request);

        assertEquals(List.of("COM015"), result.getUncontrolledCollectors());
        assertEquals(1, result.getCollectors().size());
        assertEquals(FieldControlStatus.CONFORME, result.getCollectors().get(0).getStatus());
    }

    @Test
    void getLatest_exposesLegacyLinesWithoutCommercial() {
        TontineMemberFieldControl legacy = new TontineMemberFieldControl();
        legacy.setId(5L);
        legacy.setReference("LEGACY");
        legacy.setNotebookTotalAmount(10_000.0);
        legacy.setSystemTotalAmount(10_000.0);
        legacy.setDifferenceAmount(0.0);
        legacy.setStatus(FieldControlStatus.CONFORME);
        legacy.setObservedAt(LocalDateTime.of(2025, 6, 1, 10, 0));
        legacy.setObservedBy("old.agent");
        TontineMemberFieldControlLine line = new TontineMemberFieldControlLine();
        line.setYear(2025);
        line.setMonth(5);
        line.setNotebookAmount(10_000.0);
        line.setSystemAmount(10_000.0);
        line.setDifferenceAmount(0.0);
        legacy.addLine(line);
        TontineMember member = member(10L, "COM015");
        legacy.setTontineMember(member);

        when(repository.findFirstByTontineMember_idAndStateOrderByObservedAtDesc(10L, State.ENABLED))
                .thenReturn(Optional.of(legacy));
        when(tontineCollectionRepository.findByTontineMember_IdAndStateOrderByCollectionDateAscIdAsc(10L, State.ENABLED))
                .thenReturn(List.of(collection(10_000.0, LocalDateTime.of(2025, 5, 1, 9, 0), "COM015")));
        when(tontineMemberRepository.findById(10L)).thenReturn(Optional.of(member));

        TontineMemberFieldControlDto result = service.getLatest(10L);

        assertEquals(1, result.getLines().size());
        assertEquals(null, result.getLines().get(0).getCommercialUsername());
        assertTrue(result.getCollectors().isEmpty());
        assertEquals(List.of("COM015"), result.getUncontrolledCollectors());
    }

    @Test
    void create_updatesPendingEcartInsteadOfAppendingHistory() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("field.agent", "n/a"));
        TontineMember member = member(10L, "COM003");
        TontineMemberFieldControl pending = new TontineMemberFieldControl();
        pending.setId(77L);
        pending.setTontineMember(member);
        pending.setReference("CTRL-OLD");
        pending.setStatus(FieldControlStatus.ECART);
        pending.setObservedAt(LocalDateTime.of(2026, 2, 1, 8, 0));
        pending.setObservedBy("field.agent");
        TontineMemberFieldControlLine previous = new TontineMemberFieldControlLine();
        previous.setId(5L);
        previous.setYear(2026);
        previous.setMonth(2);
        previous.setCommercialUsername("COM003");
        previous.setNotebookAmount(120_000.0);
        previous.setSystemAmount(100_000.0);
        previous.setDifferenceAmount(20_000.0);
        pending.addLine(previous);

        CreateTontineMemberFieldControlDto request = request("CTRL-NEW", month(2026, 2, "COM003", 110_000.0));
        when(repository.existsByReference("CTRL-NEW")).thenReturn(false);
        when(tontineMemberRepository.findById(10L)).thenReturn(Optional.of(member));
        when(repository.findFirstByTontineMember_idAndStateOrderByObservedAtDesc(10L, State.ENABLED))
                .thenReturn(Optional.of(pending));
        when(recontrolPolicy.mustModifyTontine(pending)).thenReturn(true);
        when(recontrolPolicy.terminalTontineLineIds(pending)).thenReturn(Set.of());
        when(tontineCollectionRepository.findByTontineMember_IdAndStateOrderByCollectionDateAscIdAsc(10L, State.ENABLED))
                .thenReturn(List.of(collection(100_000.0, LocalDateTime.of(2026, 2, 4, 9, 0), "COM003")));
        when(repository.save(any(TontineMemberFieldControl.class))).thenAnswer(invocation -> invocation.getArgument(0));

        TontineMemberFieldControlDto result = service.create(10L, request);

        assertEquals(77L, result.getId());
        assertEquals("CTRL-NEW", result.getReference());
        assertEquals(110_000.0, result.getNotebookTotalAmount());
        assertEquals(10_000.0, result.getDifferenceAmount());
        assertEquals(FieldControlStatus.ECART, result.getStatus());
        assertEquals(1, result.getLines().size());
    }

    @Test
    void create_appendsControlWhenLatestEcartIsAlreadyAccepted() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("field.agent", "n/a"));
        TontineMember member = member(10L, "COM003");
        TontineMemberFieldControl accepted = new TontineMemberFieldControl();
        accepted.setId(77L);
        accepted.setTontineMember(member);
        accepted.setReference("CTRL-OLD");
        accepted.setStatus(FieldControlStatus.ECART);
        accepted.addLine(line(2026, 2, "COM003", 110_000.0, 100_000.0));

        CreateTontineMemberFieldControlDto request = request("CTRL-NEXT", month(2026, 2, "COM003", 100_000.0));
        when(repository.existsByReference("CTRL-NEXT")).thenReturn(false);
        when(tontineMemberRepository.findById(10L)).thenReturn(Optional.of(member));
        when(repository.findFirstByTontineMember_idAndStateOrderByObservedAtDesc(10L, State.ENABLED))
                .thenReturn(Optional.of(accepted));
        when(recontrolPolicy.mustModifyTontine(accepted)).thenReturn(false);
        when(tontineCollectionRepository.findByTontineMember_IdAndStateOrderByCollectionDateAscIdAsc(10L, State.ENABLED))
                .thenReturn(List.of(collection(100_000.0, LocalDateTime.of(2026, 2, 4, 9, 0), "COM003")));
        when(repository.save(any(TontineMemberFieldControl.class))).thenAnswer(invocation -> {
            TontineMemberFieldControl control = invocation.getArgument(0);
            assertNotEquals(77L, control.getId());
            control.setId(88L);
            return control;
        });

        TontineMemberFieldControlDto result = service.create(10L, request);

        assertEquals(88L, result.getId());
        assertEquals(FieldControlStatus.CONFORME, result.getStatus());
        assertFalse(Boolean.TRUE.equals(result.getCarnetVerified()));
        verify(tontineMemberRepository, never()).save(any());
    }

    @Test
    void create_verifiesCarnetWhenParameterIsEnabledOnActiveSession() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("field.agent", "n/a"));
        when(parameterService.isEnabled(TontineMemberFieldControlService.AUTO_VERIFY_PARAMETER_KEY)).thenReturn(true);
        TontineMember member = activeSessionMember();
        CreateTontineMemberFieldControlDto request = request("CTRL-AUTO", month(2026, 2, "COM003", 100_000.0));
        when(repository.existsByReference("CTRL-AUTO")).thenReturn(false);
        when(tontineMemberRepository.findById(10L)).thenReturn(Optional.of(member));
        when(tontineCollectionRepository.findByTontineMember_IdAndStateOrderByCollectionDateAscIdAsc(10L, State.ENABLED))
                .thenReturn(List.of(collection(100_000.0, LocalDateTime.of(2026, 2, 4, 9, 0), "COM003")));
        when(repository.save(any(TontineMemberFieldControl.class))).thenAnswer(invocation -> {
            TontineMemberFieldControl control = invocation.getArgument(0);
            control.setId(92L);
            return control;
        });
        when(tontineMemberRepository.save(any(TontineMember.class))).thenAnswer(invocation -> invocation.getArgument(0));

        TontineMemberFieldControlDto result = service.create(10L, request);

        assertTrue(result.getCarnetVerified());
        assertEquals("field.agent", result.getCarnetVerifiedBy());
        assertTrue(member.getCarnetVerified());
        verify(tontineMemberRepository).save(member);
    }

    @Test
    void create_rejectsUnknownCommercial() {
        CreateTontineMemberFieldControlDto request = request("CTRL-UNK", month(2026, 2, "COM999", 10_000.0));
        when(repository.existsByReference("CTRL-UNK")).thenReturn(false);
        when(tontineMemberRepository.findById(10L)).thenReturn(Optional.of(member(10L, "COM015")));

        CustomValidationException exception = assertThrows(CustomValidationException.class,
                () -> service.create(10L, request));
        assertTrue(exception.getMessage().contains("inconnu"));
    }

    @Test
    void create_rejectsTwoCommercialsOnAnEmptyMonth() {
        CreateTontineMemberFieldControlDto request = request("CTRL-EMPTY",
                month(2026, 2, "COM003", 10_000.0),
                month(2026, 2, "COM015", 12_000.0));
        when(repository.existsByReference("CTRL-EMPTY")).thenReturn(false);
        when(tontineMemberRepository.findById(10L)).thenReturn(Optional.of(member(10L, "COM015")));
        when(tontineCollectionRepository.findByTontineMember_IdAndStateOrderByCollectionDateAscIdAsc(10L, State.ENABLED))
                .thenReturn(List.of());

        CustomValidationException exception = assertThrows(CustomValidationException.class,
                () -> service.create(10L, request));
        assertTrue(exception.getMessage().contains("un seul commercial"));
    }

    @Test
    void create_allowsExtraCarnetCommercialOnACollectedMonth() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("field.agent", "n/a"));
        // COM015 a déjà cotisé février ; COM003 n'a que le carnet physique → système 0, écart positif.
        CreateTontineMemberFieldControlDto request = request("CTRL-EXTRA",
                month(2026, 2, "COM015", 40_000.0),
                month(2026, 2, "COM003", 10_000.0));
        when(repository.existsByReference("CTRL-EXTRA")).thenReturn(false);
        when(tontineMemberRepository.findById(10L)).thenReturn(Optional.of(member(10L, "COM015")));
        when(tontineCollectionRepository.findByTontineMember_IdAndStateOrderByCollectionDateAscIdAsc(10L, State.ENABLED))
                .thenReturn(List.of(collection(40_000.0, LocalDateTime.of(2026, 2, 4, 9, 0), "COM015")));
        when(repository.save(any(TontineMemberFieldControl.class))).thenAnswer(invocation -> {
            TontineMemberFieldControl control = invocation.getArgument(0);
            control.setId(96L);
            return control;
        });

        TontineMemberFieldControlDto result = service.create(10L, request);

        assertEquals(2, result.getLines().size());
        assertEquals("COM015", result.getLines().get(0).getCommercialUsername());
        assertEquals(40_000.0, result.getLines().get(0).getSystemAmount());
        assertEquals("COM003", result.getLines().get(1).getCommercialUsername());
        assertEquals(0.0, result.getLines().get(1).getSystemAmount());
        assertEquals(10_000.0, result.getLines().get(1).getNotebookAmount());
        assertEquals(10_000.0, result.getLines().get(1).getDifferenceAmount());
        assertEquals(FieldControlStatus.ECART, result.getStatus());
    }

    @Test
    void create_allowsUpToTwoExtraCarnetLinesOnACollectedMonth() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("field.agent", "n/a"));
        CreateTontineMemberFieldControlDto request = request("CTRL-2EXTRA",
                month(2026, 3, "COM015", 6_200.0),
                month(2026, 3, "COM003", 5_000.0),
                month(2026, 3, "COM001", 4_000.0));
        when(repository.existsByReference("CTRL-2EXTRA")).thenReturn(false);
        when(tontineMemberRepository.findById(10L)).thenReturn(Optional.of(member(10L, "COM015")));
        when(tontineCollectionRepository.findByTontineMember_IdAndStateOrderByCollectionDateAscIdAsc(10L, State.ENABLED))
                .thenReturn(List.of(collection(6_200.0, LocalDateTime.of(2026, 3, 10, 9, 0), "COM015")));
        when(repository.save(any(TontineMemberFieldControl.class))).thenAnswer(invocation -> {
            TontineMemberFieldControl control = invocation.getArgument(0);
            control.setId(97L);
            return control;
        });

        TontineMemberFieldControlDto result = service.create(10L, request);

        assertEquals(3, result.getLines().size());
        assertEquals(FieldControlStatus.ECART, result.getStatus());
    }

    @Test
    void create_rejectsMoreThanTwoExtraCarnetLinesOnACollectedMonth() {
        CreateTontineMemberFieldControlDto request = request("CTRL-3EXTRA",
                month(2026, 3, "COM015", 6_200.0),
                month(2026, 3, "COM003", 5_000.0),
                month(2026, 3, "COM001", 4_000.0),
                month(2026, 3, "COM020", 3_000.0));
        when(repository.existsByReference("CTRL-3EXTRA")).thenReturn(false);
        when(tontineMemberRepository.findById(10L)).thenReturn(Optional.of(member(10L, "COM015")));
        when(tontineCollectionRepository.findByTontineMember_IdAndStateOrderByCollectionDateAscIdAsc(10L, State.ENABLED))
                .thenReturn(List.of(collection(6_200.0, LocalDateTime.of(2026, 3, 10, 9, 0), "COM015")));

        CustomValidationException exception = assertThrows(CustomValidationException.class,
                () -> service.create(10L, request));
        assertTrue(exception.getMessage().contains("lignes carnet"));
        assertTrue(exception.getMessage().contains(
                String.valueOf(TontineMemberFieldControlService.MAX_EXTRA_CARNET_LINES_PER_MONTH)));
        verify(repository, never()).save(any());
    }

    @Test
    void create_storesDeclaredStakeOnlyWhenItDiffers() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("field.agent", "n/a"));
        CreateTontineMemberFieldControlMonthDto february = month(2026, 2, "COM003", 9_300.0);
        february.setDeclaredDailyAmount(300.0);
        CreateTontineMemberFieldControlMonthDto march = month(2026, 3, "COM003", 15_500.0);
        march.setDeclaredDailyAmount(500.0);
        CreateTontineMemberFieldControlDto request = request("CTRL-MISE", february, march);
        when(repository.existsByReference("CTRL-MISE")).thenReturn(false);
        when(tontineMemberRepository.findById(10L)).thenReturn(Optional.of(member(10L, "COM003")));
        when(tontineCollectionRepository.findByTontineMember_IdAndStateOrderByCollectionDateAscIdAsc(10L, State.ENABLED))
                .thenReturn(List.of());
        when(amountHistoryHelper.getDailyAmountForMonth(any(), anyList(), eq(YearMonth.of(2026, 2)))).thenReturn(TontineMoney.of(500.0));
        when(amountHistoryHelper.getDailyAmountForMonth(any(), anyList(), eq(YearMonth.of(2026, 3)))).thenReturn(TontineMoney.of(500.0));
        when(repository.save(any(TontineMemberFieldControl.class))).thenAnswer(invocation -> {
            TontineMemberFieldControl control = invocation.getArgument(0);
            control.setId(94L);
            return control;
        });

        TontineMemberFieldControlDto result = service.create(10L, request);

        assertEquals(300.0, result.getLines().get(0).getDeclaredDailyAmount());
        assertNull(result.getLines().get(1).getDeclaredDailyAmount());
    }

    @Test
    void create_keepsDeclaredStakeOnAMonthAlreadyCollectedAndAppliesItWhenAmountsMatch() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("field.agent", "n/a"));
        CreateTontineMemberFieldControlMonthDto march = month(2026, 3, "COM003", 15_000.0);
        march.setDeclaredDailyAmount(1_000.0);
        CreateTontineMemberFieldControlDto request = request("CTRL-MISE-COTISE", march);
        when(repository.existsByReference("CTRL-MISE-COTISE")).thenReturn(false);
        when(tontineMemberRepository.findById(10L)).thenReturn(Optional.of(member(10L, "COM003")));
        when(tontineCollectionRepository.findByTontineMember_IdAndStateOrderByCollectionDateAscIdAsc(10L, State.ENABLED))
                .thenReturn(List.of(collection(15_000.0, LocalDateTime.of(2026, 3, 12, 9, 0), "COM003")));
        when(amountHistoryHelper.getDailyAmountForMonth(any(), anyList(), eq(YearMonth.of(2026, 3)))).thenReturn(TontineMoney.of(500.0));
        when(repository.save(any(TontineMemberFieldControl.class))).thenAnswer(invocation -> {
            TontineMemberFieldControl control = invocation.getArgument(0);
            control.setId(95L);
            return control;
        });

        TontineMemberFieldControlDto result = service.create(10L, request);

        assertEquals(1_000.0, result.getLines().get(0).getDeclaredDailyAmount());
        verify(tontineService).correctFieldControlMonthStake(10L, java.time.LocalDate.of(2026, 3, 1), 1_000.0);
    }

    @Test
    void create_doesNotApplyStakeYetWhenTheMonthHasAnAmountGap() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("field.agent", "n/a"));
        CreateTontineMemberFieldControlMonthDto march = month(2026, 3, "COM003", 20_000.0);
        march.setDeclaredDailyAmount(1_000.0);
        CreateTontineMemberFieldControlDto request = request("CTRL-MISE-ECART", march);
        when(repository.existsByReference("CTRL-MISE-ECART")).thenReturn(false);
        when(tontineMemberRepository.findById(10L)).thenReturn(Optional.of(member(10L, "COM003")));
        when(tontineCollectionRepository.findByTontineMember_IdAndStateOrderByCollectionDateAscIdAsc(10L, State.ENABLED))
                .thenReturn(List.of(collection(15_000.0, LocalDateTime.of(2026, 3, 12, 9, 0), "COM003")));
        when(amountHistoryHelper.getDailyAmountForMonth(any(), anyList(), eq(YearMonth.of(2026, 3)))).thenReturn(TontineMoney.of(500.0));
        when(repository.save(any(TontineMemberFieldControl.class))).thenAnswer(invocation -> invocation.getArgument(0));

        service.create(10L, request);

        verify(tontineService, never()).correctFieldControlMonthStake(any(), any(), any());
    }

    @Test
    void create_verifiesCarnetWhenSessionIsClosed() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("field.agent", "n/a"));
        when(parameterService.isEnabled(TontineMemberFieldControlService.AUTO_VERIFY_PARAMETER_KEY)).thenReturn(true);
        TontineMember member = activeSessionMember();
        member.getTontineSession().setStatus(TontineSessionStatus.CLOSED);
        CreateTontineMemberFieldControlDto request = request("CTRL-CLOSED", month(2026, 2, "COM003", 100_000.0));
        when(repository.existsByReference("CTRL-CLOSED")).thenReturn(false);
        when(tontineMemberRepository.findById(10L)).thenReturn(Optional.of(member));
        when(tontineCollectionRepository.findByTontineMember_IdAndStateOrderByCollectionDateAscIdAsc(10L, State.ENABLED))
                .thenReturn(List.of(collection(100_000.0, LocalDateTime.of(2026, 2, 4, 9, 0), "COM003")));
        when(repository.save(any(TontineMemberFieldControl.class))).thenAnswer(invocation -> {
            TontineMemberFieldControl control = invocation.getArgument(0);
            control.setId(93L);
            return control;
        });
        when(tontineMemberRepository.save(any(TontineMember.class))).thenAnswer(invocation -> invocation.getArgument(0));

        TontineMemberFieldControlDto result = service.create(10L, request);

        assertTrue(result.getCarnetVerified());
        verify(tontineMemberRepository).save(member);
    }

    @Test
    void create_skipsAutoVerifyWhenSessionYearIsNotCurrent() {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken("field.agent", "n/a"));
        when(parameterService.isEnabled(TontineMemberFieldControlService.AUTO_VERIFY_PARAMETER_KEY)).thenReturn(true);
        TontineMember member = activeSessionMember();
        member.getTontineSession().setYear(LocalDate.now().getYear() - 1);
        member.getTontineSession().setStatus(TontineSessionStatus.CLOSED);
        CreateTontineMemberFieldControlDto request = request("CTRL-OLD", month(2026, 2, "COM003", 100_000.0));
        when(repository.existsByReference("CTRL-OLD")).thenReturn(false);
        when(tontineMemberRepository.findById(10L)).thenReturn(Optional.of(member));
        when(tontineCollectionRepository.findByTontineMember_IdAndStateOrderByCollectionDateAscIdAsc(10L, State.ENABLED))
                .thenReturn(List.of(collection(100_000.0, LocalDateTime.of(2026, 2, 4, 9, 0), "COM003")));
        when(repository.save(any(TontineMemberFieldControl.class))).thenAnswer(invocation -> {
            TontineMemberFieldControl control = invocation.getArgument(0);
            control.setId(95L);
            return control;
        });

        TontineMemberFieldControlDto result = service.create(10L, request);

        assertFalse(Boolean.TRUE.equals(result.getCarnetVerified()));
        verify(tontineMemberRepository, never()).save(any());
    }

    private TontineMemberFieldControlLine line(
            int year, int month, String commercial, double notebook, double system) {
        TontineMemberFieldControlLine line = new TontineMemberFieldControlLine();
        line.setYear(year);
        line.setMonth(month);
        line.setCommercialUsername(commercial);
        line.setNotebookAmount(notebook);
        line.setSystemAmount(system);
        line.setDifferenceAmount(notebook - system);
        return line;
    }

    private CreateTontineMemberFieldControlDto request(String reference, CreateTontineMemberFieldControlMonthDto... months) {
        CreateTontineMemberFieldControlDto request = new CreateTontineMemberFieldControlDto();
        request.setReference(reference);
        request.setMonths(List.of(months));
        return request;
    }

    private CreateTontineMemberFieldControlMonthDto month(
            int year, int month, String commercial, double notebookAmount) {
        CreateTontineMemberFieldControlMonthDto dto = new CreateTontineMemberFieldControlMonthDto();
        dto.setYear(year);
        dto.setMonth(month);
        dto.setCommercialUsername(commercial);
        dto.setNotebookAmount(notebookAmount);
        return dto;
    }

    private TontineMember member(Long id, String currentCollector) {
        TontineMember member = new TontineMember();
        member.setId(id);
        Client client = new Client();
        client.setTontineCollector(currentCollector);
        member.setClient(client);
        return member;
    }

    private TontineMember activeSessionMember() {
        TontineMember member = member(10L, "COM003");
        TontineSession session = new TontineSession();
        session.setYear(LocalDate.now().getYear());
        session.setStatus(TontineSessionStatus.ACTIVE);
        member.setTontineSession(session);
        member.setCarnetVerified(false);
        return member;
    }

    private TontineCollection collection(double amount, LocalDateTime collectionDate, String commercial) {
        TontineCollection collection = new TontineCollection();
        collection.setAmount(TontineMoney.of(amount));
        collection.setCollectionDate(collectionDate);
        collection.setCommercialUsername(commercial);
        return collection;
    }
}
