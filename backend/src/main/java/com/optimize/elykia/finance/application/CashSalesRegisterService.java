package com.optimize.elykia.finance.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.security.agency.AgencyContext;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.finance.api.CashSalesRegisterPort;
import com.optimize.elykia.finance.domain.CashSalesRegisterEntry;
import com.optimize.elykia.finance.domain.CashSalesRegisterEntryType;
import com.optimize.elykia.finance.domain.CashSalesRegisterSession;
import com.optimize.elykia.finance.domain.CashSalesRegisterStatus;
import com.optimize.elykia.finance.infrastructure.persistence.CashSalesRegisterEntryRepository;
import com.optimize.elykia.finance.infrastructure.persistence.CashSalesRegisterSessionRepository;
import com.optimize.elykia.finance.web.dto.CashSalesRegisterSummaryDto;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

/**
 * Caisse dédiée aux ventes au comptant, une session ouverte par caissier et par agence.
 * Les droits sont portés par {@code ROLE_CASH_REGISTER_SALE} et {@code ROLE_CASH_REGISTER_MANAGE}.
 */
@Service
@Transactional
public class CashSalesRegisterService implements CashSalesRegisterPort {

    private final CashSalesRegisterSessionRepository sessionRepository;
    private final CashSalesRegisterEntryRepository entryRepository;
    private final UserService userService;

    public CashSalesRegisterService(CashSalesRegisterSessionRepository sessionRepository,
                                    CashSalesRegisterEntryRepository entryRepository,
                                    UserService userService) {
        this.sessionRepository = sessionRepository;
        this.entryRepository = entryRepository;
        this.userService = userService;
    }

    public CashSalesRegisterSession openSession(double openingFloat) {
        if (openingFloat < 0) {
            throw new CustomValidationException("Le fond de caisse ne peut pas être négatif.");
        }
        Long agencyId = requireAgencyId();
        String cashier = requireCashier();
        Optional<CashSalesRegisterSession> active = sessionRepository
                .findFirstByAgencyIdAndCashierUsernameAndStatusOrderByOpenedAtDesc(
                        agencyId, cashier, CashSalesRegisterStatus.OPEN);
        if (active.isPresent()) {
            throw new CustomValidationException("Votre session de caisse est déjà ouverte pour cette agence (#"
                    + active.get().getId() + ").");
        }
        return createOpenSession(agencyId, cashier, openingFloat, LocalDate.now(ZoneOffset.UTC));
    }

    public CashSalesRegisterSession closeSession(Long sessionId, Double countedClosing, String closingNotes) {
        Long agencyId = requireAgencyId();
        String cashier = requireCashier();
        CashSalesRegisterSession session = sessionId != null
                ? sessionRepository.findById(sessionId)
                .orElseThrow(() -> new CustomValidationException("Aucune session de caisse à clôturer."))
                : requireOpenSession(agencyId, cashier);
        if (!agencyId.equals(session.getAgencyId())) {
            throw new CustomValidationException("Cette session n'appartient pas à l'agence en cours.");
        }
        if (session.getStatus() == CashSalesRegisterStatus.CLOSED) {
            throw new CustomValidationException("Cette session de caisse est déjà clôturée.");
        }
        session.refreshExpected();
        double counted = countedClosing != null ? countedClosing : session.getExpectedClosing();
        session.setCountedClosing(counted);
        session.setDiscrepancy(counted - session.getExpectedClosing());
        session.setClosingNotes(closingNotes);
        session.setStatus(CashSalesRegisterStatus.CLOSED);
        session.setClosedAt(LocalDateTime.now(ZoneOffset.UTC));
        session.setClosedBy(cashier);
        return sessionRepository.save(session);
    }

    @Transactional(readOnly = true)
    public Optional<CashSalesRegisterSession> getCurrentOpenSession() {
        Long agencyId = AgencyContext.getCurrentAgencyId();
        User user = userService.getCurrentUser();
        if (agencyId == null || user == null || user.getUsername() == null) {
            return Optional.empty();
        }
        return sessionRepository.findFirstByAgencyIdAndCashierUsernameAndStatusOrderByOpenedAtDesc(
                agencyId, user.getUsername(), CashSalesRegisterStatus.OPEN);
    }

    @Override
    public void recordCashSaleReceipt(Long saleId, String saleReference, double amount, Long clientId,
                                      String clientName, String collector, String performedBy,
                                      LocalDate accountingDate, Long agencyId) {
        if (amount <= 0) {
            return;
        }
        LocalDate date = accountingDate != null ? accountingDate : LocalDate.now(ZoneOffset.UTC);
        String actor = requireCashier();
        CashSalesRegisterSession session = requireOpenSession(agencyId, actor);
        session.addReceipt(amount);
        sessionRepository.save(session);
        saveEntry(session, CashSalesRegisterEntryType.RECEIPT, amount, amount, saleId, saleReference,
                clientId, clientName, collector, actor, date, "Encaissement vente comptant " + saleReference);
    }

    @Override
    public void recordCashSaleReversal(Long saleId, String saleReference, double amount, Long clientId,
                                       String clientName, String collector, String performedBy,
                                       LocalDate accountingDate, Long agencyId) {
        if (amount <= 0) {
            return;
        }
        LocalDate date = accountingDate != null ? accountingDate : LocalDate.now(ZoneOffset.UTC);
        String actor = requireCashier();
        CashSalesRegisterSession session = requireOpenSession(agencyId, actor);
        session.addReversal(amount);
        sessionRepository.save(session);
        saveEntry(session, CashSalesRegisterEntryType.REVERSAL, amount, -amount, saleId, saleReference,
                clientId, clientName, collector, actor, date, "Annulation vente comptant " + saleReference);
    }

    @Transactional(readOnly = true)
    public CashSalesRegisterSummaryDto getReport(LocalDate startDate, LocalDate endDate) {
        LocalDate from = startDate != null ? startDate : LocalDate.now(ZoneOffset.UTC);
        LocalDate to = endDate != null ? endDate : from;
        if (to.isBefore(from)) {
            throw new CustomValidationException("La plage de dates du rapport de caisse est invalide.");
        }
        List<CashSalesRegisterSession> sessions = sessionRepository
                .findBySessionDateBetweenOrderBySessionDateDescOpenedAtDesc(from, to);
        List<CashSalesRegisterEntry> entries = entryRepository
                .findByAccountingDateBetweenOrderByOccurredAtDescIdDesc(from, to);
        int openCount = (int) sessions.stream()
                .filter(s -> s.getStatus() == CashSalesRegisterStatus.OPEN).count();
        double openingFloat = sessions.stream()
                .mapToDouble(s -> s.getOpeningFloat() != null ? s.getOpeningFloat() : 0.0).sum();
        double totalDiscrepancy = sessions.stream()
                .mapToDouble(s -> s.getDiscrepancy() != null ? s.getDiscrepancy() : 0.0).sum();
        int receiptsCount = 0;
        int reversalsCount = 0;
        double receipts = 0.0;
        double reversals = 0.0;
        for (CashSalesRegisterEntry entry : entries) {
            double amt = entry.getAmount() != null ? entry.getAmount() : 0.0;
            if (entry.getEntryType() == CashSalesRegisterEntryType.RECEIPT) {
                receiptsCount++;
                receipts += amt;
            } else {
                reversalsCount++;
                reversals += amt;
            }
        }
        return new CashSalesRegisterSummaryDto(from, to, sessions.size(), openCount, receiptsCount, reversalsCount,
                openingFloat, receipts, reversals, receipts - reversals, totalDiscrepancy, sessions, entries);
    }

    private Long requireAgencyId() {
        Long agencyId = AgencyContext.getCurrentAgencyId();
        if (agencyId == null) {
            throw new CustomValidationException("Aucune agence n'est sélectionnée pour cette caisse.");
        }
        return agencyId;
    }

    private String requireCashier() {
        User user = userService.getCurrentUser();
        if (user == null || user.getUsername() == null || user.getUsername().isBlank()) {
            throw new CustomValidationException("Utilisateur de caisse introuvable.");
        }
        return user.getUsername();
    }

    private CashSalesRegisterSession requireOpenSession(Long agencyId, String cashier) {
        Long agency = agencyId != null ? agencyId : AgencyContext.getCurrentAgencyId();
        if (agency == null) {
            throw new CustomValidationException("Aucune agence n'est sélectionnée pour cette caisse.");
        }
        Optional<CashSalesRegisterSession> own = sessionRepository
                .findFirstByAgencyIdAndCashierUsernameAndStatusOrderByOpenedAtDesc(
                        agency, cashier, CashSalesRegisterStatus.OPEN);
        if (own.isPresent()) {
            return own.get();
        }
        List<CashSalesRegisterSession> open = sessionRepository.findByAgencyIdAndStatusOrderByOpenedAtDesc(
                agency, CashSalesRegisterStatus.OPEN);
        if (open.size() == 1) {
            return open.get(0);
        }
        if (open.isEmpty()) {
            throw new CustomValidationException(
                    "Ouvrez une session de caisse pour cette agence avant d'enregistrer la vente.");
        }
        throw new CustomValidationException(
                "Plusieurs caisses sont ouvertes dans l'agence. Enregistrez la vente depuis la session du caissier.");
    }

    private CashSalesRegisterSession createOpenSession(Long agencyId, String cashier, double openingFloat, LocalDate date) {
        CashSalesRegisterSession session = new CashSalesRegisterSession();
        session.setAgencyId(agencyId);
        session.setSessionDate(date);
        session.setCashierUsername(cashier);
        session.setStatus(CashSalesRegisterStatus.OPEN);
        session.setOpeningFloat(openingFloat);
        session.setOpenedAt(LocalDateTime.now(ZoneOffset.UTC));
        session.refreshExpected();
        return sessionRepository.save(session);
    }

    private void saveEntry(CashSalesRegisterSession session, CashSalesRegisterEntryType type, double amount, double signed,
                           Long saleId, String saleRef, Long clientId, String clientName, String collector,
                           String performedBy, LocalDate accountingDate, String notes) {
        CashSalesRegisterEntry entry = new CashSalesRegisterEntry();
        entry.setSessionId(session.getId());
        entry.setAgencyId(session.getAgencyId());
        entry.setEntryType(type);
        entry.setAmount(amount);
        entry.setSignedAmount(signed);
        entry.setSaleId(saleId);
        entry.setSaleReference(saleRef);
        entry.setClientId(clientId);
        entry.setClientName(clientName);
        entry.setCollector(collector);
        entry.setPerformedBy(performedBy);
        entry.setAccountingDate(accountingDate);
        entry.setOccurredAt(LocalDateTime.now(ZoneOffset.UTC));
        entry.setNotes(notes);
        entryRepository.save(entry);
    }
}
