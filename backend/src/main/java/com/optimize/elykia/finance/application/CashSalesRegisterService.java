package com.optimize.elykia.finance.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.security.agency.AgencyContext;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.finance.api.CashSalesRegisterPort;
import com.optimize.elykia.finance.api.CashSalesRegisterPort.CashRegisterPaymentLine;
import com.optimize.elykia.finance.domain.CashRegisterPayment;
import com.optimize.elykia.finance.domain.CashRegisterPaymentMode;
import com.optimize.elykia.finance.domain.CashSalesRegisterEntry;
import com.optimize.elykia.finance.domain.CashSalesRegisterEntryType;
import com.optimize.elykia.finance.domain.CashSalesRegisterSession;
import com.optimize.elykia.finance.domain.CashSalesRegisterStatus;
import com.optimize.elykia.finance.infrastructure.persistence.CashRegisterPaymentRepository;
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
    private final CashRegisterPaymentRepository paymentRepository;
    private final UserService userService;
    private final FinanceRemittanceService remittances;

    public CashSalesRegisterService(CashSalesRegisterSessionRepository sessionRepository,
                                    CashSalesRegisterEntryRepository entryRepository,
                                    CashRegisterPaymentRepository paymentRepository,
                                    UserService userService,
                                    FinanceRemittanceService remittances) {
        this.sessionRepository = sessionRepository;
        this.entryRepository = entryRepository;
        this.paymentRepository = paymentRepository;
        this.userService = userService;
        this.remittances = remittances;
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
        if (Math.abs(session.getDiscrepancy()) > 0.5 && (closingNotes == null || closingNotes.isBlank())) {
            throw new CustomValidationException("Indiquez le motif de l'écart de caisse.");
        }
        session.setClosingNotes(closingNotes);
        session.setStatus(CashSalesRegisterStatus.CLOSED);
        session.setClosedAt(LocalDateTime.now(ZoneOffset.UTC));
        session.setClosedBy(cashier);
        CashSalesRegisterSession saved = sessionRepository.save(session);
        remittances.openFromClosedSession(saved);
        return saved;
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

    @Override
    public Long recordPosPayments(Long saleId, String saleReference, Long clientId, String clientName, String collector,
                                  LocalDate accountingDate, Long agencyId, List<CashRegisterPaymentLine> payments,
                                  double discountAmount) {
        if (payments == null || payments.isEmpty()) {
            throw new CustomValidationException("Indiquez au moins un paiement.");
        }
        LocalDate date = accountingDate != null ? accountingDate : LocalDate.now(ZoneOffset.UTC);
        String actor = requireCashier();
        CashSalesRegisterSession session = requireOpenSession(agencyId, actor);
        double cash = 0.0;
        for (CashRegisterPaymentLine line : payments) {
            CashRegisterPaymentMode mode = parseMode(line.mode());
            if (line.amount() <= 0) {
                throw new CustomValidationException("Chaque paiement doit être supérieur à zéro.");
            }
            if (mode.isElectronic()
                    && (line.externalReference() == null || line.externalReference().isBlank())) {
                throw new CustomValidationException("Flooz et Mixx by Yas exigent la référence de transaction.");
            }
            if (mode == CashRegisterPaymentMode.CASH) {
                cash += line.amount();
            }
            CashRegisterPayment payment = new CashRegisterPayment();
            payment.setAgencyId(session.getAgencyId());
            payment.setSessionId(session.getId());
            payment.setSaleId(saleId);
            payment.setMode(mode);
            payment.setAmount(line.amount());
            payment.setExternalReference(line.externalReference());
            payment.setCreatedAt(LocalDateTime.now(ZoneOffset.UTC));
            paymentRepository.save(payment);
        }
        if (discountAmount > 0) {
            session.addDiscount(discountAmount);
        }
        if (cash > 0) {
            session.addReceipt(cash);
        }
        sessionRepository.save(session);
        if (cash > 0) {
            saveEntry(session, CashSalesRegisterEntryType.RECEIPT, cash, cash, saleId, saleReference,
                    clientId, clientName, collector, actor, date, "Encaissement espèces " + saleReference);
        }
        return session.getId();
    }

    @Override
    public void reversePosPayments(Long saleId, String saleReference, Long clientId, String clientName, String collector,
                                   LocalDate accountingDate, Long agencyId, double discountAmount) {
        double cash = paymentRepository.findBySaleIdOrderByIdAsc(saleId).stream()
                .filter(payment -> payment.getMode() == CashRegisterPaymentMode.CASH)
                .mapToDouble(payment -> payment.getAmount() != null ? payment.getAmount() : 0.0)
                .sum();
        if (cash <= 0 && discountAmount <= 0) {
            return;
        }
        LocalDate date = accountingDate != null ? accountingDate : LocalDate.now(ZoneOffset.UTC);
        String actor = requireCashier();
        CashSalesRegisterSession session = requireOpenSession(agencyId, actor);
        if (discountAmount > 0) {
            session.addDiscount(-discountAmount);
        }
        if (cash <= 0) {
            sessionRepository.save(session);
            return;
        }
        session.addReversal(cash);
        sessionRepository.save(session);
        saveEntry(session, CashSalesRegisterEntryType.REVERSAL, cash, -cash, saleId, saleReference,
                clientId, clientName, collector, actor, date, "Annulation espèces " + saleReference);
    }

    @Override
    public boolean hasPosPayments(Long saleId) {
        return saleId != null && !paymentRepository.findBySaleIdOrderByIdAsc(saleId).isEmpty();
    }

    public com.optimize.elykia.finance.web.dto.CashRegisterZReportDto zReport(Long sessionId) {
        CashSalesRegisterSession session = sessionRepository.findById(sessionId)
                .orElseThrow(() -> new CustomValidationException("Session de caisse introuvable."));
        Long agencyId = requireAgencyId();
        if (!agencyId.equals(session.getAgencyId())) {
            throw new CustomValidationException("Cette session n'appartient pas à l'agence en cours.");
        }
        List<CashRegisterPayment> payments = paymentRepository.findBySessionIdOrderByIdAsc(sessionId);
        double cash = 0.0;
        double flooz = 0.0;
        double mixx = 0.0;
        double legacyMobile = 0.0;
        for (CashRegisterPayment payment : payments) {
            double amount = payment.getAmount() != null ? payment.getAmount() : 0.0;
            CashRegisterPaymentMode mode = payment.getMode();
            if (mode == CashRegisterPaymentMode.FLOOZ) {
                flooz += amount;
            } else if (mode == CashRegisterPaymentMode.MIXX_BY_YAS) {
                mixx += amount;
            } else if (mode != null && mode.isElectronic()) {
                legacyMobile += amount;
            } else {
                cash += amount;
            }
        }
        session.refreshExpected();
        return new com.optimize.elykia.finance.web.dto.CashRegisterZReportDto(
                session.getId(),
                session.getCashierUsername(),
                session.getSessionDate(),
                session.getStatus() != null ? session.getStatus().name() : null,
                session.getOpeningFloat() != null ? session.getOpeningFloat() : 0.0,
                cash,
                flooz,
                mixx,
                flooz + mixx + legacyMobile,
                session.getTotalDiscounts() != null ? session.getTotalDiscounts() : 0.0,
                session.getTotalReversals() != null ? session.getTotalReversals() : 0.0,
                session.getExpectedClosing() != null ? session.getExpectedClosing() : 0.0,
                session.getCountedClosing(),
                session.getDiscrepancy(),
                session.getClosingNotes());
    }

    public byte[] zReportPdf(Long sessionId) {
        com.optimize.elykia.finance.web.dto.CashRegisterZReportDto report = zReport(sessionId);
        String html = """
                <html><body style="font-family:sans-serif;font-size:12px">
                <h1>Z de caisse</h1>
                <p>Session %s — %s — %s</p>
                <p>Fond %s · Espèces %s · Flooz %s · Mixx by Yas %s · Extournes %s</p>
                <p>Ventes nettes de remise · dont remises %s</p>
                <p>Attendu tiroir %s · Compté %s · Écart %s</p>
                <p>%s</p>
                </body></html>
                """.formatted(
                report.sessionId(),
                report.cashier(),
                report.sessionDate(),
                report.openingFloat(),
                report.cashAmount(),
                report.floozAmount(),
                report.mixxByYasAmount(),
                report.reversals(),
                report.discountAmount(),
                report.expectedClosing(),
                report.countedClosing(),
                report.discrepancy(),
                report.closingNotes() == null ? "" : escape(report.closingNotes()));
        java.io.ByteArrayOutputStream out = new java.io.ByteArrayOutputStream();
        com.itextpdf.html2pdf.HtmlConverter.convertToPdf(html, out);
        return out.toByteArray();
    }

    private static CashRegisterPaymentMode parseMode(String mode) {
        if (mode == null || mode.isBlank()) {
            throw new CustomValidationException("Le mode de paiement est obligatoire.");
        }
        try {
            return CashRegisterPaymentMode.valueOf(mode.trim().toUpperCase());
        } catch (IllegalArgumentException ex) {
            throw new CustomValidationException("Mode de paiement inconnu : " + mode);
        }
    }

    private static String escape(String value) {
        return value.replace("&", "&amp;").replace("<", "&lt;").replace(">", "&gt;");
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
