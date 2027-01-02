package com.optimize.elykia.sale.application;

import com.optimize.common.securities.models.User;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.sale.domain.Credit;
import com.optimize.elykia.sale.infrastructure.persistence.CreditRepository;
import com.optimize.elykia.sale.web.dto.CreditToCollectDto;
import com.optimize.elykia.shared.security.CollectorAudienceSecurity;
import com.optimize.elykia.shared.security.UserPermissionConstant;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.security.access.AccessDeniedException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.util.Locale;

/** Saisie des encaissements d'une tournée, par le commercial ou par le bureau en son nom. */
@Service
@RequiredArgsConstructor
public class RecoveryEntryService {

    private static final int MAX_PAGE_SIZE = 100;

    private final CreditRepository creditRepository;
    private final ClientReliquatService clientReliquatService;
    private final UserService userService;

    /** Un commercial ne saisit que pour lui ; le bureau a besoin d'un droit dédié. */
    public void assertMayEnterFor(String collector) {
        User user = userService.getCurrentUser();
        if (CollectorAudienceSecurity.isPromoterOnly(user)) {
            if (collector == null || !collector.equalsIgnoreCase(user.getUsername())) {
                throw new AccessDeniedException("Vous ne pouvez saisir que vos propres encaissements.");
            }
            return;
        }
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        boolean allowed = authentication != null && authentication.getAuthorities().stream()
                .anyMatch(a -> UserPermissionConstant.RECOVERY_ENTRY_FOR_OTHERS.equals(a.getAuthority()));
        if (!allowed) {
            throw new AccessDeniedException("Vous n'avez pas le droit de saisir les encaissements d'un commercial.");
        }
    }

    @Transactional(readOnly = true)
    public Page<CreditToCollectDto> creditsToCollect(String collector, String search, int page, int size) {
        User user = userService.getCurrentUser();
        String target = CollectorAudienceSecurity.isPromoterOnly(user) && !StringUtils.hasText(collector)
                ? user.getUsername()
                : collector;
        assertMayEnterFor(target);
        String term = search == null ? "" : search.trim().toLowerCase(Locale.FRENCH);
        return creditRepository
                .findToCollect(target, term, PageRequest.of(Math.max(page, 0), Math.clamp(size, 1, MAX_PAGE_SIZE)))
                .map(this::toDto);
    }

    private CreditToCollectDto toDto(Credit credit) {
        var client = credit.getClient();
        String name = ((client.getFirstname() == null ? "" : client.getFirstname()) + " "
                + (client.getLastname() == null ? "" : client.getLastname())).trim();
        return new CreditToCollectDto(
                credit.getId(),
                credit.getReference(),
                client.getId(),
                name,
                client.getQuarter(),
                credit.getDailyStake(),
                credit.getTotalAmountRemaining(),
                clientReliquatService.getReliquatForClient(client.getId()));
    }
}
