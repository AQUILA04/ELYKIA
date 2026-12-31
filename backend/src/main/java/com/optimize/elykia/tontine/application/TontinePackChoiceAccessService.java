package com.optimize.elykia.tontine.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.entities.exception.ResourceNotFoundException;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.shared.security.CollectorAudienceSecurity;
import com.optimize.elykia.tontine.domain.TontineMember;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineMemberRepository;
import com.optimize.elykia.tontine.web.dto.TontinePackDtos;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.util.List;

/**
 * Qui personnalise après l'inscription : le commercial du membre et le gestionnaire. Le client passe par
 * l'espace client ; le chef de recouvrement choisit à l'inscription seulement, comme pour le pack.
 */
@Service
@RequiredArgsConstructor
public class TontinePackChoiceAccessService {

    private final TontineMemberRepository memberRepository;
    private final TontinePackChoiceService choiceService;
    private final UserService userService;

    @Transactional
    public List<TontinePackDtos.PackSlotView> updateByStaff(
            Long memberId, Long packId, List<TontinePackDtos.PackChoiceRequest> choices, Long callerAgencyId) {
        TontineMember member = memberRepository.findById(memberId)
                .orElseThrow(() -> new ResourceNotFoundException("Membre tontine introuvable : " + memberId));
        Long memberAgency = member.getClient() != null ? member.getClient().getAgencyId() : null;
        if (callerAgencyId != null && memberAgency != null && !callerAgencyId.equals(memberAgency)) {
            throw new CustomValidationException("Accès refusé : ce membre appartient à une autre agence.");
        }
        User user = userService.getCurrentUser();
        if (TontineEnrolmentActors.isRecoveryManagerOnly(user)) {
            throw new CustomValidationException(
                    "Le chef de recouvrement choisit les articles à l'inscription, pas ensuite.");
        }
        if (CollectorAudienceSecurity.isPromoterOnly(user)
                && !CollectorAudienceSecurity.matchesTontineCollector(user,
                member.getClient() != null ? member.getClient().getTontineCollector() : null)) {
            throw new CustomValidationException("Ce membre n'est pas suivi par vous.");
        }
        return choiceService.updateChoices(member, packId, choices);
    }
}
