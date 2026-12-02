package com.optimize.elykia.finance.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.security.agency.AgencyContext;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.finance.domain.CommercialCreditBalance;
import com.optimize.elykia.finance.domain.CreditBalanceMovement;
import com.optimize.elykia.finance.domain.CreditBalanceNature;
import com.optimize.elykia.finance.domain.TreasuryAccountKind;
import com.optimize.elykia.finance.domain.TreasuryMovementNature;
import com.optimize.elykia.finance.infrastructure.persistence.CommercialCreditBalanceRepository;
import com.optimize.elykia.finance.infrastructure.persistence.CreditBalanceMovementRepository;
import com.optimize.elykia.finance.web.dto.CreditBalanceView;
import com.optimize.elykia.finance.web.dto.RefundCreditBalanceRequest;
import com.optimize.elykia.shared.security.UserPermissionConstant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.List;

@Service
@Transactional
public class CreditBalanceService {

    private final CommercialCreditBalanceRepository balances;
    private final CreditBalanceMovementRepository movements;
    private final TreasuryLedgerService treasury;
    private final FinanceDayService financeDays;
    private final UserService users;

    public CreditBalanceService(
            CommercialCreditBalanceRepository balances,
            CreditBalanceMovementRepository movements,
            TreasuryLedgerService treasury,
            FinanceDayService financeDays,
            UserService users) {
        this.balances = balances;
        this.movements = movements;
        this.treasury = treasury;
        this.financeDays = financeDays;
        this.users = users;
    }

    public void creditFromDeposit(Long agencyId, String commercial, LocalDate date, BigDecimal amount, Long depositId) {
        add(agencyId, commercial, date, amount, CreditBalanceNature.DEPOSIT_SURPLUS,
                "DEPOSIT", "deposit-" + depositId, "Surplus du versement");
    }

    /** Refuse l'annulation d'un versement dont le surplus a déjà servi à régler un écart ou a été restitué. */
    public void assertDepositReversible(Long depositId) {
        String sourceId = "deposit-" + depositId;
        if (movements.existsBySourceTypeAndSourceId("DEPOSIT_REVERSAL", sourceId)) {
            return;
        }
        for (CreditBalanceMovement original : movements.findBySourceTypeAndSourceId("DEPOSIT", sourceId)) {
            if (original.getAmount() == null || original.getAmount().signum() <= 0) {
                continue;
            }
            BigDecimal available = lockedHeader(original.getAgencyId(), original.getCommercialUsername()).getBalance();
            if (available.compareTo(original.getAmount()) < 0) {
                throw new CustomValidationException(
                        "Le surplus de ce versement a déjà servi à régler un écart ou a été restitué : "
                                + "l'annulation n'est plus possible.");
            }
        }
    }

    public void reverseDeposit(Long depositId) {
        String sourceId = "deposit-" + depositId;
        if (movements.existsBySourceTypeAndSourceId("DEPOSIT_REVERSAL", sourceId)) {
            return;
        }
        List<CreditBalanceMovement> originals = movements.findBySourceTypeAndSourceId("DEPOSIT", sourceId);
        for (CreditBalanceMovement original : originals) {
            if (original.getAmount() == null || original.getAmount().signum() <= 0) {
                continue;
            }
            add(original.getAgencyId(), original.getCommercialUsername(), LocalDate.now(),
                    original.getAmount().negate(), CreditBalanceNature.REVERSAL,
                    "DEPOSIT_REVERSAL", sourceId, "Annulation du surplus");
            return;
        }
    }

    public BigDecimal available(Long agencyId, String commercial) {
        return header(agencyId, commercial).getBalance();
    }

    public BigDecimal take(Long agencyId, String commercial, LocalDate date, BigDecimal amount, String sourceId, String note) {
        if (amount == null || amount.signum() <= 0 || movements.existsBySourceTypeAndSourceId("GAP", sourceId)) {
            return BigDecimal.ZERO.setScale(2);
        }
        CommercialCreditBalance header = header(agencyId, commercial);
        BigDecimal taken = amount.min(header.getBalance());
        if (taken.signum() <= 0) {
            return BigDecimal.ZERO.setScale(2);
        }
        add(agencyId, commercial, date, taken.negate(), CreditBalanceNature.GAP_IMPUTATION, "GAP", sourceId, note);
        return taken.setScale(2);
    }

    @Transactional(readOnly = true)
    public List<CreditBalanceView> list() {
        Long agencyId = requireAgency();
        return balances.findByAgencyIdOrderByCommercialUsernameAsc(agencyId).stream()
                .filter(row -> row.getBalance().signum() != 0)
                .map(row -> new CreditBalanceView(row.getCommercialUsername(), row.getBalance()))
                .toList();
    }

    public CreditBalanceView refund(RefundCreditBalanceRequest request) {
        if (request == null || !StringUtils.hasText(request.commercialUsername()) || request.amount() == null) {
            throw new CustomValidationException("Indiquez le commercial et le montant à restituer.");
        }
        if (!FinanceAccess.has(users.getCurrentUser(), UserPermissionConstant.FINANCE_CREDIT_BALANCE_REFUND)) {
            throw new CustomValidationException("Vous n'êtes pas autorisé à restituer un avoir.");
        }
        String reason = request.reason() == null ? "" : request.reason().trim();
        if (!"DEPARTURE".equals(reason)) {
            throw new CustomValidationException(
                    "L'avoir ne se restitue qu'à la fin du contrat du commercial ; en fin d'exercice il est imputé sur ses dettes et le reste est conservé.");
        }
        if (!StringUtils.hasText(request.note())) {
            throw new CustomValidationException("Indiquez le motif de la restitution.");
        }
        Long agencyId = requireAgency();
        String commercial = request.commercialUsername().trim();
        BigDecimal amount = CommercialCashDayBalances.scale(request.amount());
        if (amount.signum() <= 0) {
            throw new CustomValidationException("Le montant à restituer est nul.");
        }
        CommercialCreditBalance header = header(agencyId, commercial);
        if (header.getBalance().compareTo(amount) < 0) {
            throw new CustomValidationException("L'avoir ne couvre pas ce montant.");
        }
        LocalDate today = LocalDate.now();
        financeDays.ensureWritable(agencyId, today);
        String sourceId = "refund-" + commercial + "-" + System.currentTimeMillis();
        add(agencyId, commercial, today, amount.negate(), CreditBalanceNature.REFUND, "REFUND", sourceId, request.note().trim());
        treasury.ensureDefaults(agencyId);
        treasury.post(agencyId, treasury.accountId(agencyId, TreasuryAccountKind.GUICHET), null, amount,
                TreasuryMovementNature.CREDIT_BALANCE_REFUND, "REFUND", sourceId, today, null,
                request.note().trim(), currentUsername());
        return new CreditBalanceView(commercial, header.getBalance());
    }

    private void add(
            Long agencyId, String commercial, LocalDate date, BigDecimal raw, CreditBalanceNature nature,
            String sourceType, String sourceId, String note) {
        if (raw == null || raw.signum() == 0) {
            return;
        }
        if (StringUtils.hasText(sourceType) && StringUtils.hasText(sourceId)
                && movements.existsBySourceTypeAndSourceId(sourceType, sourceId)) {
            return;
        }
        BigDecimal amount = CommercialCashDayBalances.scale(raw);
        CommercialCreditBalance header = header(agencyId, commercial);
        header.setBalance(header.getBalance().add(amount));
        balances.save(header);
        CreditBalanceMovement movement = new CreditBalanceMovement();
        movement.setBalanceId(header.getId());
        movement.setAgencyId(agencyId);
        movement.setCommercialUsername(commercial);
        movement.setBusinessDate(date != null ? date : LocalDate.now());
        movement.setAmount(amount);
        movement.setNature(nature);
        movement.setSourceType(sourceType);
        movement.setSourceId(sourceId);
        movement.setNote(note);
        movement.setCreatedBy(currentUsername());
        movement.setCreatedAt(LocalDateTime.now());
        movements.save(movement);
    }

    private CommercialCreditBalance header(Long agencyId, String commercial) {
        return lockedHeader(agencyId, commercial);
    }

    private CommercialCreditBalance lockedHeader(Long agencyId, String commercial) {
        return balances.lockByAgencyAndCommercial(agencyId, commercial).orElseGet(() -> {
            CommercialCreditBalance created = new CommercialCreditBalance();
            created.setAgencyId(agencyId);
            created.setCommercialUsername(commercial);
            created.setBalance(BigDecimal.ZERO.setScale(2));
            return balances.saveAndFlush(created);
        });
    }

    private String currentUsername() {
        User user = users.getCurrentUser();
        if (user == null || !StringUtils.hasText(user.getUsername())) {
            return "system";
        }
        return user.getUsername();
    }

    private static Long requireAgency() {
        Long agencyId = AgencyContext.getCurrentAgencyId();
        if (agencyId == null) {
            throw new CustomValidationException("Aucune agence n'est sélectionnée.");
        }
        return agencyId;
    }
}
