package com.optimize.elykia.tontine.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.entities.exception.ResourceNotFoundException;
import com.optimize.elykia.tontine.domain.*;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineMemberPackHistoryRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineMemberRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontinePackRepository;
import com.optimize.elykia.tontine.web.dto.TontinePackDtos;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;

/**
 * Rattachement et changement de pack d'un membre tontine (RG-05, RG-10, RG-12, RG-15, CH-08).
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TontinePackEnrollmentService {

    private final TontinePackRepository packRepository;
    private final TontineMemberRepository memberRepository;
    private final TontineMemberPackHistoryRepository packHistoryRepository;
    private final TontineSettings settings;
    private final Clock clock;

    /**
     * Valide et attache un pack publié au membre lors de son adhésion (sous verrou pessimiste sur le pack).
     * Ferme automatiquement le pack aux nouvelles adhésions lorsque le quota atteint 100 % (RG-05).
     */
    @Transactional
    public void attachPackOnEnrollment(TontineMember member, Long packId) {
        if (packId == null) {
            member.setFormulaType(TontineFormulaType.FREE);
            member.setTontinePackId(null);
            member.setPackChosenAt(null);
            return;
        }
        TontinePack pack = packRepository.findByIdForUpdate(packId)
                .orElseThrow(() -> new ResourceNotFoundException("Pack tontine introuvable : " + packId));

        validatePackForMember(member, pack);

        LocalDateTime now = LocalDateTime.now(clock);
        pack.setEnrolledCount(pack.getEnrolledCount() + 1);
        if (pack.isQuotaReached()) {
            pack.setStatus(TontinePackStatus.CLOSED_TO_ENROLLMENT);
            pack.setCloseReason("Quota atteint (" + pack.getQuota() + "/" + pack.getQuota() + ")");
            pack.setUpdatedAt(now);
        }
        packRepository.save(pack);

        member.setTontinePackId(pack.getId());
        member.setFormulaType(TontineFormulaType.PACK);
        member.setPackChosenAt(now);

        TontineMemberPackHistory history = new TontineMemberPackHistory();
        history.setTontineMemberId(member.getId());
        history.setOldPackId(null);
        history.setNewPackId(pack.getId());
        history.setReason("Choix initial à l'adhésion");
        history.setStatus(TontinePackChangeStatus.APPLIED);
        history.setRequestedBy(currentActor());
        history.setApprovedBy(currentActor());
        history.setOccurredAt(now);
        if (member.getId() != null) {
            packHistoryRepository.save(history);
        }
    }

    /**
     * Changement de pack d'un membre existant : appliqué immédiatement dans le délai paramétré
     * (ou si l'appelant détient {@code ROLE_TONTINE_PACK_CHANGE_APPROVE}), sinon mis en attente d'approbation (RG-15, CH-08).
     */
    @Transactional
    public TontinePackDtos.MemberPackChangeView changeMemberPack(
            Long memberId, Long newPackId, String reason, boolean canApproveOutOfDeadline) {
        TontineMember member = memberRepository.findById(memberId)
                .orElseThrow(() -> new ResourceNotFoundException("Membre tontine introuvable : " + memberId));
        if (member.getDelivery() != null) {
            throw new CustomValidationException("Impossible de changer de pack : une commande/livraison existe déjà.");
        }
        Long oldPackId = member.getTontinePackId();
        if (oldPackId != null && oldPackId.equals(newPackId)) {
            throw new CustomValidationException("Le membre est déjà inscrit sur ce pack.");
        }
        TontinePack targetPack = null;
        if (newPackId != null) {
            targetPack = packRepository.findByIdForUpdate(newPackId)
                    .orElseThrow(() -> new ResourceNotFoundException("Pack cible introuvable : " + newPackId));
            validatePackForMember(member, targetPack);
        }

        LocalDateTime now = LocalDateTime.now(clock);
        String actor = currentActor();
        long daysSinceRegistration = member.getRegistrationDate() != null
                ? ChronoUnit.DAYS.between(member.getRegistrationDate().toLocalDate(), now.toLocalDate())
                : 0L;
        boolean withinDeadline = daysSinceRegistration <= settings.packSelectionDeadlineDays();

        TontineMemberPackHistory history = new TontineMemberPackHistory();
        history.setTontineMemberId(member.getId());
        history.setOldPackId(oldPackId);
        history.setNewPackId(newPackId);
        history.setReason(StringUtils.hasText(reason) ? reason.trim() : "Changement de pack");
        history.setRequestedBy(actor);
        history.setOccurredAt(now);

        if (withinDeadline || canApproveOutOfDeadline) {
            applySwap(member, oldPackId, targetPack, now);
            history.setStatus(TontinePackChangeStatus.APPLIED);
            history.setApprovedBy(actor);
        } else {
            history.setStatus(TontinePackChangeStatus.PENDING_APPROVAL);
        }

        TontineMemberPackHistory saved = packHistoryRepository.save(history);
        return toView(saved);
    }

    @Transactional
    public TontinePackDtos.MemberPackChangeView decidePackChange(Long historyId, boolean approve, String note) {
        TontineMemberPackHistory history = packHistoryRepository.findById(historyId)
                .orElseThrow(() -> new ResourceNotFoundException("Demande de changement introuvable : " + historyId));
        if (history.getStatus() != TontinePackChangeStatus.PENDING_APPROVAL) {
            throw new CustomValidationException("Cette demande a déjà été traitée.");
        }
        LocalDateTime now = LocalDateTime.now(clock);
        String actor = currentActor();
        history.setApprovedBy(actor);
        if (StringUtils.hasText(note)) {
            history.setReason(history.getReason() + " · Décision : " + note.trim());
        }
        if (approve) {
            TontineMember member = memberRepository.findById(history.getTontineMemberId())
                    .orElseThrow(() -> new ResourceNotFoundException("Membre introuvable : " + history.getTontineMemberId()));
            TontinePack targetPack = history.getNewPackId() != null
                    ? packRepository.findByIdForUpdate(history.getNewPackId())
                    .orElseThrow(() -> new ResourceNotFoundException("Pack cible introuvable : " + history.getNewPackId()))
                    : null;
            if (targetPack != null) {
                validatePackForMember(member, targetPack);
            }
            applySwap(member, member.getTontinePackId(), targetPack, now);
            history.setStatus(TontinePackChangeStatus.APPLIED);
        } else {
            history.setStatus(TontinePackChangeStatus.REJECTED);
        }
        return toView(packHistoryRepository.save(history));
    }

    public List<TontinePackDtos.MemberPackChangeView> listMemberHistory(Long memberId) {
        return packHistoryRepository.findByTontineMemberIdOrderByOccurredAtDesc(memberId).stream()
                .map(this::toView)
                .toList();
    }

    public List<TontinePackDtos.MemberPackChangeView> listPendingChanges() {
        return packHistoryRepository.findByStatusOrderByOccurredAtDesc(TontinePackChangeStatus.PENDING_APPROVAL).stream()
                .map(this::toView)
                .toList();
    }

    private void applySwap(TontineMember member, Long oldPackId, TontinePack targetPack, LocalDateTime now) {
        if (oldPackId != null) {
            packRepository.findByIdForUpdate(oldPackId).ifPresent(oldPack -> {
                oldPack.setEnrolledCount(Math.max(0, oldPack.getEnrolledCount() - 1));
                packRepository.save(oldPack);
            });
        }
        if (targetPack != null) {
            targetPack.setEnrolledCount(targetPack.getEnrolledCount() + 1);
            if (targetPack.isQuotaReached()) {
                targetPack.setStatus(TontinePackStatus.CLOSED_TO_ENROLLMENT);
                targetPack.setCloseReason("Quota atteint (" + targetPack.getQuota() + "/" + targetPack.getQuota() + ")");
            }
            packRepository.save(targetPack);
            member.setTontinePackId(targetPack.getId());
            member.setFormulaType(TontineFormulaType.PACK);
            member.setPackChosenAt(now);
        } else {
            member.setTontinePackId(null);
            member.setFormulaType(TontineFormulaType.FREE);
            member.setPackChosenAt(null);
        }
        memberRepository.save(member);
    }

    private void validatePackForMember(TontineMember member, TontinePack pack) {
        if (pack.getStatus() != TontinePackStatus.PUBLISHED) {
            throw new CustomValidationException(
                    "Le pack « " + pack.getName() + " » n'est pas ouvert aux adhésions.");
        }
        if (member.getTontineSession() != null
                && !pack.getTontineSessionId().equals(member.getTontineSession().getId())) {
            throw new CustomValidationException("Ce pack appartient à une autre édition de tontine.");
        }
        Long agencyId = member.getClient() != null ? member.getClient().getAgencyId() : null;
        if (!pack.isAvailableForAgency(agencyId)) {
            throw new CustomValidationException("Ce pack n'est pas disponible dans l'agence du client (RG-11).");
        }
        if (pack.isQuotaReached()) {
            throw new CustomValidationException("Le quota d'inscriptions pour le pack « " + pack.getName() + " » est atteint (RG-05).");
        }
        BigDecimal minDaily = settings.packMinDailyStake();
        BigDecimal memberStake = member.getAmount() != null ? member.getAmount() : BigDecimal.ZERO;
        BigDecimal dailyEquivalent = member.getFrequency() == TontineMemberFrequency.WEEKLY
                ? memberStake.divide(BigDecimal.valueOf(7), 2, java.math.RoundingMode.HALF_UP)
                : member.getFrequency() == TontineMemberFrequency.MONTHLY
                ? memberStake.divide(BigDecimal.valueOf(30), 2, java.math.RoundingMode.HALF_UP)
                : memberStake;
        if (dailyEquivalent.compareTo(minDaily) < 0) {
            throw new CustomValidationException(
                    "La mise journalière minimale pour adhérer à un pack est de " + minDaily.intValue() + " FCFA (RG-10).");
        }
    }

    private TontinePackDtos.MemberPackChangeView toView(TontineMemberPackHistory h) {
        return new TontinePackDtos.MemberPackChangeView(
                h.getId(), h.getTontineMemberId(), h.getOldPackId(), h.getNewPackId(),
                h.getReason(), h.getStatus(), h.getRequestedBy(), h.getApprovedBy(), h.getOccurredAt());
    }

    private static String currentActor() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && StringUtils.hasText(auth.getName()) ? auth.getName() : "System";
    }
}
