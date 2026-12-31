package com.optimize.elykia.tontine.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.entities.exception.ResourceNotFoundException;
import com.optimize.elykia.tontine.domain.*;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineMemberPackHistoryRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineMemberRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontinePackRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineMemberPackRepository;
import com.optimize.elykia.tontine.web.dto.TontinePackDtos;
import lombok.RequiredArgsConstructor;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.math.BigDecimal;
import java.time.Clock;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.temporal.ChronoUnit;
import java.util.List;
import java.util.Objects;

/**
 * Rattachement et changement de pack d'un membre tontine (RG-05, RG-10, RG-12, RG-15, CH-08).
 * Verrouillage déterministe par ordre croissant d'ID pour prévenir tout deadlock lors d'échanges croisés.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class TontinePackEnrollmentService {

    private static final int MAX_REASON_LEN = 500;

    private final TontinePackRepository packRepository;
    private final TontineMemberRepository memberRepository;
    private final TontineMemberPackHistoryRepository packHistoryRepository;
    private final TontineSettings settings;
    private final Clock clock;
    private final TontineMemberPackRepository memberPackRepository;
    private final org.springframework.context.ApplicationEventPublisher eventPublisher;

    private TontineNotifier notifier;

    @org.springframework.beans.factory.annotation.Autowired
    public void setNotifier(TontineNotifier notifier) {
        this.notifier = notifier;
    }

    private TontinePackChoiceService choiceService;

    @org.springframework.beans.factory.annotation.Autowired
    public void setChoiceService(TontinePackChoiceService choiceService) {
        this.choiceService = choiceService;
    }

    private static final List<TontinePackChangeStatus> OPEN_CHANGES =
            List.of(TontinePackChangeStatus.PENDING_APPROVAL, TontinePackChangeStatus.PENDING_REGULARIZATION);

    /**
     * Valide et attache un pack publié au membre lors de son adhésion (sous verrou pessimiste sur le pack).
     * Ferme automatiquement le pack aux nouvelles adhésions lorsque le quota atteint 100 % (RG-05).
     */
    @Transactional
    public void attachPackOnEnrollment(TontineMember member, Long packId) {
        attachPackOnEnrollment(member, packId, false, null);
    }

    private void attachPackOnEnrollment(TontineMember member, Long packId, boolean lateEnrolment,
                                        List<TontinePackDtos.PackChoiceRequest> choices) {
        if (packId == null) {
            member.setFormulaType(TontineFormulaType.FREE);
            member.setTontinePackId(null);
            member.setPackChosenAt(null);
            return;
        }
        TontinePack pack = packRepository.findByIdForUpdate(packId)
                .orElseThrow(() -> new ResourceNotFoundException("Pack tontine introuvable : " + packId));

        validatePackForMember(member, pack, member.getRegistrationDate() != null
                ? member.getRegistrationDate().toLocalDate()
                : LocalDate.now(clock), lateEnrolment);

        LocalDateTime now = LocalDateTime.now(clock);
        pack.setEnrolledCount(pack.getEnrolledCount() + 1);
        if (pack.isQuotaReached()) {
            pack.setStatus(TontinePackStatus.CLOSED_TO_ENROLLMENT);
            pack.setCloseReason("Quota atteint (" + pack.getQuota() + "/" + pack.getQuota() + ")");
            pack.setUpdatedAt(now);
        }
        packRepository.save(pack);
        if (notifier != null) {
            notifier.quotaLevel(pack);
        }

        member.setTontinePackId(pack.getId());
        member.setFormulaType(TontineFormulaType.PACK);
        member.setPackChosenAt(now);
        linkPack(member, pack, now, choices);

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
     * Adhésion à un ou plusieurs packs. Le premier reste le pack principal des écrans et rapports existants.
     */
    @Transactional
    public void attachPacksOnEnrollment(TontineMember member, List<Long> packIds) {
        attachPacksOnEnrollment(member, packIds, false);
    }

    @Transactional
    public void attachPacksOnEnrollment(TontineMember member, List<Long> packIds, boolean lateEnrolment) {
        attachPacksOnEnrollment(member, packIds, lateEnrolment, null);
    }

    @Transactional
    public void attachPacksOnEnrollment(TontineMember member, List<Long> packIds, boolean lateEnrolment,
                                        List<TontinePackDtos.PackChoiceRequest> choices) {
        if (choiceService != null) {
            choiceService.assertChoicesTargetPacks(packIds, choices);
        }
        // Verrous pris par identifiant croissant : deux adhésions aux mêmes packs ne s'interbloquent pas.
        for (Long packId : packIds.stream().sorted().toList()) {
            attachPackOnEnrollment(member, packId, lateEnrolment, choices);
        }
        member.setTontinePackId(packIds.getFirst());
    }

    /** Mise journalière imposée par les offres choisies : leur somme (CH-03 A). */
    public BigDecimal requiredDailyStake(List<Long> packIds) {
        BigDecimal total = BigDecimal.ZERO;
        for (Long packId : packIds) {
            TontinePack pack = packRepository.findById(packId)
                    .orElseThrow(() -> new ResourceNotFoundException("Pack tontine introuvable : " + packId));
            total = total.add(pack.getAssociatedDailyStake());
        }
        return total;
    }

    public List<TontineMemberPack> activePacks(Long memberId) {
        return memberPackRepository.findByTontineMemberIdAndEndedAtIsNullOrderById(memberId);
    }

    /** Packs suivis par un membre, avec le nom de l'offre et sa mise. */
    public List<TontinePackDtos.MemberPackView> listMemberPacks(Long memberId, Long callerAgencyId) {
        TontineMember member = memberRepository.findById(memberId)
                .orElseThrow(() -> new ResourceNotFoundException("Membre tontine introuvable : " + memberId));
        assertMemberAgency(member, callerAgencyId);
        boolean editable = choiceService != null && choiceService.isEditable(member);
        return activePacks(memberId).stream()
                .map(link -> {
                    TontinePack pack = packRepository.findById(link.getPackId()).orElse(null);
                    return new TontinePackDtos.MemberPackView(
                            link.getPackId(),
                            pack != null ? pack.getName() : null,
                            link.getDailyStake(),
                            link.getStartDate(),
                            pack != null && choiceService != null ? choiceService.slots(link, pack) : List.of(),
                            editable);
                })
                .toList();
    }

    /**
     * Pack pris en plus après l'adhésion : sa mise court à partir d'aujourd'hui, séparée des précédentes.
     * L'appelant relève la mise du membre.
     */
    @Transactional
    public BigDecimal addPack(TontineMember member, Long packId) {
        assertMemberEligibleForPackChange(member);
        List<TontineMemberPack> current = activePacks(member.getId());
        if (current.isEmpty()) {
            throw new CustomValidationException("Le membre n'a pas de pack : utilisez le choix de pack.");
        }
        if (current.stream().anyMatch(link -> link.getPackId().equals(packId))) {
            throw new CustomValidationException("Le membre suit déjà ce pack.");
        }
        Long primary = member.getTontinePackId();
        attachPackOnEnrollment(member, packId);
        member.setTontinePackId(primary);
        return requiredDailyStake(List.of(packId));
    }

    private void linkPack(TontineMember member, TontinePack pack, LocalDateTime now,
                          List<TontinePackDtos.PackChoiceRequest> choices) {
        if (member.getId() == null) {
            return;
        }
        TontineMemberPack link = new TontineMemberPack();
        link.setTontineMemberId(member.getId());
        link.setPackId(pack.getId());
        link.setDailyStake(pack.getAssociatedDailyStake());
        link.setStartDate(now.toLocalDate());
        link.setCreatedAt(now);
        link.setCreatedBy(currentActor());
        TontineMemberPack saved = memberPackRepository.save(link);
        if (choiceService != null) {
            choiceService.writeChoices(saved != null ? saved : link, pack, choices);
        }
    }

    private void endActivePacks(TontineMember member, LocalDateTime now) {
        List<TontineMemberPack> links = activePacks(member.getId());
        if (links.size() > 1) {
            throw new CustomValidationException(
                    "Ce membre suit plusieurs packs : le changement de formule n'est pas disponible.");
        }
        links.forEach(link -> link.setEndedAt(now));
        memberPackRepository.saveAllAndFlush(links);
    }

    /**
     * Changement de pack d'un membre existant : appliqué immédiatement dans le délai paramétré
     * (ou si l'appelant détient {@code ROLE_TONTINE_PACK_CHANGE_APPROVE}), sinon mis en attente d'approbation (RG-15, CH-08).
     */
    @Transactional
    public TontinePackDtos.MemberPackChangeView changeMemberPack(
            Long memberId, Long newPackId, String reason, boolean canApproveOutOfDeadline, Long callerAgencyId) {
        TontineMember member = memberRepository.findById(memberId)
                .orElseThrow(() -> new ResourceNotFoundException("Membre tontine introuvable : " + memberId));
        assertMemberAgency(member, callerAgencyId);
        assertMemberEligibleForPackChange(member);

        if (packHistoryRepository.existsByTontineMemberIdAndStatusIn(member.getId(), OPEN_CHANGES)) {
            throw new CustomValidationException(
                    "Une demande de changement de pack est déjà en cours pour ce membre.");
        }

        Long oldPackId = member.getTontinePackId();
        if (Objects.equals(oldPackId, newPackId)) {
            throw new CustomValidationException("Le membre est déjà inscrit sur cette formule.");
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
        history.setReason(truncate(StringUtils.hasText(reason) ? reason.trim() : "Changement de pack"));
        history.setRequestedBy(actor);
        history.setOccurredAt(now);

        if (withinDeadline || canApproveOutOfDeadline) {
            history.setApprovedBy(actor);
            applyOrAwaitRegularization(history, member, now);
        } else {
            // Vérification préalable de la cible sans verrou prolongé avant soumission.
            if (newPackId != null) {
                TontinePack targetPack = packRepository.findById(newPackId)
                        .orElseThrow(() -> new ResourceNotFoundException("Pack cible introuvable : " + newPackId));
                validatePackForMember(member, targetPack, now.toLocalDate());
            }
            history.setStatus(TontinePackChangeStatus.PENDING_APPROVAL);
        }

        TontineMemberPackHistory saved = packHistoryRepository.save(history);
        if (notifier != null && saved.getStatus() == TontinePackChangeStatus.PENDING_APPROVAL) {
            notifier.packChangeToDecide(saved.getId());
        }
        return toView(saved);
    }

    @Transactional
    public TontinePackDtos.MemberPackChangeView decidePackChange(
            Long historyId, boolean approve, String note, Long callerAgencyId) {
        TontineMemberPackHistory history = packHistoryRepository.findById(historyId)
                .orElseThrow(() -> new ResourceNotFoundException("Demande de changement introuvable : " + historyId));
        if (!OPEN_CHANGES.contains(history.getStatus())) {
            throw new CustomValidationException("Cette demande a déjà été traitée.");
        }
        TontineMember member = memberRepository.findById(history.getTontineMemberId())
                .orElseThrow(() -> new ResourceNotFoundException("Membre introuvable : " + history.getTontineMemberId()));
        assertMemberAgency(member, callerAgencyId);

        LocalDateTime now = LocalDateTime.now(clock);
        String actor = currentActor();
        history.setApprovedBy(actor);
        if (StringUtils.hasText(note)) {
            history.setReason(truncate((history.getReason() != null ? history.getReason() : "")
                    + " · Décision : " + note.trim()));
        }
        if (approve) {
            if (history.getStatus() == TontinePackChangeStatus.PENDING_REGULARIZATION) {
                throw new CustomValidationException("La demande est acceptée : elle attend le versement de la période écoulée.");
            }
            // Revérification complète à l'approbation (commande/livraison survenue entre-temps ou pack modifié).
            assertMemberEligibleForPackChange(member);
            if (!Objects.equals(member.getTontinePackId(), history.getOldPackId())) {
                throw new CustomValidationException(
                        "Le pack actuel du membre a changé depuis la demande ; la demande est obsolète.");
            }
            applyOrAwaitRegularization(history, member, now);
        } else {
            history.setStatus(TontinePackChangeStatus.REJECTED);
        }
        return toView(packHistoryRepository.save(history));
    }

    public List<TontinePackDtos.MemberPackChangeView> listMemberHistory(Long memberId, Long callerAgencyId) {
        TontineMember member = memberRepository.findById(memberId)
                .orElseThrow(() -> new ResourceNotFoundException("Membre introuvable : " + memberId));
        assertMemberAgency(member, callerAgencyId);
        return packHistoryRepository.findByTontineMemberIdOrderByOccurredAtDesc(memberId).stream()
                .map(this::toView)
                .toList();
    }

    /** Demandes en attente, limitées à l'agence de l'appelant lorsqu'il en a une (RG agence). */
    public List<TontinePackDtos.MemberPackChangeView> listPendingChanges(Long callerAgencyId) {
        return OPEN_CHANGES.stream()
                .flatMap(status -> packHistoryRepository.findByStatusOrderByOccurredAtDesc(status).stream())
                .filter(h -> callerAgencyId == null || memberInAgency(h.getTontineMemberId(), callerAgencyId))
                .map(this::toView)
                .toList();
    }

    private void applyOrAwaitRegularization(
            TontineMemberPackHistory history, TontineMember member, LocalDateTime now) {
        BigDecimal due = regularizationDue(member, history.getNewPackId(), now.toLocalDate());
        if (due.signum() > 0) {
            // La cible est vérifiée tout de suite ; la place n'est prise qu'au versement.
            TontinePack target = packRepository.findById(history.getNewPackId())
                    .orElseThrow(() -> new ResourceNotFoundException("Pack cible introuvable : " + history.getNewPackId()));
            validatePackForMember(member, target, now.toLocalDate());
            history.setRegularizationAmount(due);
            history.setStatus(TontinePackChangeStatus.PENDING_REGULARIZATION);
            return;
        }
        applySwapOrdered(member, history.getOldPackId(), history.getNewPackId(), now);
        history.setStatus(TontinePackChangeStatus.APPLIED);
    }

    /**
     * Montée de pack : écart de mise multiplié par les jours écoulés depuis le début du pack (RG-32).
     * Une descente ou un changement le jour même ne demande rien.
     */
    BigDecimal regularizationDue(TontineMember member, Long newPackId, LocalDate today) {
        if (newPackId == null) {
            return BigDecimal.ZERO;
        }
        List<TontineMemberPack> links = activePacks(member.getId());
        BigDecimal oldStake = links.isEmpty() ? member.getAmount() : links.getFirst().getDailyStake();
        BigDecimal newStake = requiredDailyStake(List.of(newPackId));
        if (oldStake == null || newStake.compareTo(oldStake) <= 0) {
            return BigDecimal.ZERO;
        }
        LocalDate start = !links.isEmpty() ? links.getFirst().getStartDate()
                : member.getRegistrationDate() != null ? member.getRegistrationDate().toLocalDate() : today;
        if (member.getTontineSession() != null && member.getTontineSession().getStartDate() != null
                && member.getTontineSession().getStartDate().isAfter(start)) {
            start = member.getTontineSession().getStartDate();
        }
        long days = Math.max(0, ChronoUnit.DAYS.between(start, today));
        return newStake.subtract(oldStake).multiply(BigDecimal.valueOf(days));
    }

    /**
     * Applique la montée de pack au moment du versement. Le montant encaissé doit être celui dû ce jour.
     */
    @Transactional
    public TontineMemberPackHistory applyRegularizedChange(Long historyId, BigDecimal paid, Long callerAgencyId) {
        TontineMemberPackHistory history = packHistoryRepository.findById(historyId)
                .orElseThrow(() -> new ResourceNotFoundException("Demande de changement introuvable : " + historyId));
        if (history.getStatus() != TontinePackChangeStatus.PENDING_REGULARIZATION) {
            throw new CustomValidationException("Cette demande n'attend pas de versement.");
        }
        TontineMember member = memberRepository.findById(history.getTontineMemberId())
                .orElseThrow(() -> new ResourceNotFoundException("Membre introuvable : " + history.getTontineMemberId()));
        assertMemberAgency(member, callerAgencyId);
        assertMemberEligibleForPackChange(member);
        if (!Objects.equals(member.getTontinePackId(), history.getOldPackId())) {
            throw new CustomValidationException(
                    "Le pack actuel du membre a changé depuis la demande ; la demande est obsolète.");
        }
        LocalDateTime now = LocalDateTime.now(clock);
        BigDecimal due = regularizationDue(member, history.getNewPackId(), now.toLocalDate());
        if (paid == null || paid.compareTo(due) != 0) {
            throw new CustomValidationException("Le versement dû ce jour est de "
                    + due.stripTrailingZeros().toPlainString() + " FCFA.");
        }
        applySwapOrdered(member, history.getOldPackId(), history.getNewPackId(), now);
        history.setRegularizationAmount(due);
        history.setStatus(TontinePackChangeStatus.APPLIED);
        return packHistoryRepository.save(history);
    }

    /**
     * Verrouille l'ancien et le nouveau pack par ordre croissant d'identifiant pour éviter tout deadlock
     * en cas d'échanges croisés A→B et B→A. Rouvre automatiquement un pack fermé pour quota si une place se libère.
     */
    /**
     * Le versement d'une montée de pack est annulé : l'ancien pack reprend avec sa date d'origine
     * et la demande attend de nouveau son versement.
     */
    @Transactional
    public void revertRegularization(Long collectionId) {
        TontineMemberPackHistory history = packHistoryRepository.findByRegularizationCollectionId(collectionId)
                .orElse(null);
        if (history == null || history.getStatus() != TontinePackChangeStatus.APPLIED) {
            return;
        }
        TontineMember member = memberRepository.findById(history.getTontineMemberId())
                .orElseThrow(() -> new ResourceNotFoundException("Membre introuvable : " + history.getTontineMemberId()));
        if (!Objects.equals(member.getTontinePackId(), history.getNewPackId())) {
            throw new CustomValidationException(
                    "Le pack du membre a encore changé depuis ce versement : annulez d'abord ce changement.");
        }
        LocalDateTime now = LocalDateTime.now(clock);
        List<TontineMemberPack> current = activePacks(member.getId());
        current.forEach(link -> link.setEndedAt(now));
        memberPackRepository.saveAllAndFlush(current);

        TontinePack newPack = packRepository.findByIdForUpdate(history.getNewPackId()).orElse(null);
        if (newPack != null) {
            release(newPack, now);
        }
        if (history.getOldPackId() == null) {
            member.setTontinePackId(null);
            member.setFormulaType(TontineFormulaType.FREE);
            member.setPackChosenAt(null);
        } else {
            TontinePack oldPack = packRepository.findByIdForUpdate(history.getOldPackId())
                    .orElseThrow(() -> new ResourceNotFoundException("Ancien pack introuvable."));
            memberPackRepository
                    .findByTontineMemberIdAndPackIdAndEndedAtIsNotNullOrderByEndedAtDesc(member.getId(), oldPack.getId())
                    .stream()
                    .findFirst()
                    .ifPresent(link -> {
                        link.setEndedAt(null);
                        memberPackRepository.save(link);
                    });
            // La place est reprise sans contrôle de quota ni de fenêtre : le membre l'occupait déjà.
            oldPack.setEnrolledCount(oldPack.getEnrolledCount() + 1);
            packRepository.save(oldPack);
            member.setTontinePackId(oldPack.getId());
            member.setFormulaType(TontineFormulaType.PACK);
            eventPublisher.publishEvent(new com.optimize.elykia.tontine.event.TontineMemberStakeImposedEvent(
                    member.getId(), oldPack.getAssociatedDailyStake()));
        }
        memberRepository.save(member);
        history.setRegularizationCollectionId(null);
        history.setRegularizationAmount(null);
        history.setStatus(TontinePackChangeStatus.PENDING_REGULARIZATION);
        packHistoryRepository.save(history);
    }

    /** Libère une place et rouvre un pack fermé par la seule atteinte de son quota. */
    private void release(TontinePack pack, LocalDateTime now) {
        pack.setEnrolledCount(Math.max(0, pack.getEnrolledCount() - 1));
        if (pack.getStatus() == TontinePackStatus.CLOSED_TO_ENROLLMENT
                && pack.getQuota() != null
                && pack.getEnrolledCount() < pack.getQuota()
                && pack.getCloseReason() != null
                && pack.getCloseReason().startsWith("Quota atteint")) {
            pack.setStatus(TontinePackStatus.PUBLISHED);
            pack.setCloseReason(null);
            pack.setUpdatedAt(now);
        }
        packRepository.save(pack);
    }

    private void applySwapOrdered(TontineMember member, Long oldPackId, Long newPackId, LocalDateTime now) {
        TontinePack oldPack = null;
        TontinePack newPack = null;

        if (oldPackId != null && newPackId != null) {
            Long firstId = Math.min(oldPackId, newPackId);
            Long secondId = Math.max(oldPackId, newPackId);
            TontinePack first = packRepository.findByIdForUpdate(firstId).orElse(null);
            TontinePack second = packRepository.findByIdForUpdate(secondId).orElse(null);
            oldPack = firstId.equals(oldPackId) ? first : second;
            newPack = firstId.equals(newPackId) ? first : second;
        } else if (oldPackId != null) {
            oldPack = packRepository.findByIdForUpdate(oldPackId).orElse(null);
        } else if (newPackId != null) {
            newPack = packRepository.findByIdForUpdate(newPackId).orElse(null);
        }

        if (newPackId != null) {
            if (newPack == null) {
                throw new ResourceNotFoundException("Pack cible introuvable : " + newPackId);
            }
            validatePackForMember(member, newPack, now.toLocalDate());
        }

        endActivePacks(member, now);
        if (newPack != null) {
            linkPack(member, newPack, now, null);
        }

        if (oldPack != null) {
            release(oldPack, now);
        }

        if (newPack != null) {
            newPack.setEnrolledCount(newPack.getEnrolledCount() + 1);
            if (newPack.isQuotaReached()) {
                newPack.setStatus(TontinePackStatus.CLOSED_TO_ENROLLMENT);
                newPack.setCloseReason("Quota atteint (" + newPack.getQuota() + "/" + newPack.getQuota() + ")");
                newPack.setUpdatedAt(now);
            }
            packRepository.save(newPack);
            if (notifier != null) {
                notifier.quotaLevel(newPack);
            }
            member.setTontinePackId(newPack.getId());
            member.setFormulaType(TontineFormulaType.PACK);
            member.setPackChosenAt(now);
            eventPublisher.publishEvent(new com.optimize.elykia.tontine.event.TontineMemberStakeImposedEvent(
                    member.getId(), newPack.getAssociatedDailyStake()));
        } else {
            member.setTontinePackId(null);
            member.setFormulaType(TontineFormulaType.FREE);
            member.setPackChosenAt(null);
        }
        memberRepository.save(member);
    }

    private boolean memberInAgency(Long memberId, Long agencyId) {
        return memberRepository.findById(memberId)
                .map(m -> m.getClient() == null || m.getClient().getAgencyId() == null
                        || agencyId.equals(m.getClient().getAgencyId()))
                .orElse(false);
    }

    private static void assertMemberEligibleForPackChange(TontineMember member) {
        if (member.getDelivery() != null
                || member.getDeliveryStatus() == TontineMemberDeliveryStatus.DELIVERED
                || member.getDeliveryStatus() == TontineMemberDeliveryStatus.SETTLED_NO_DELIVERY) {
            throw new CustomValidationException(
                    "Impossible de changer de pack : une commande, livraison ou clôture existe déjà pour ce membre.");
        }
    }

    private static void assertMemberAgency(TontineMember member, Long callerAgencyId) {
        if (callerAgencyId == null) {
            return;
        }
        Long memberAgency = member.getClient() != null ? member.getClient().getAgencyId() : null;
        if (memberAgency != null && !callerAgencyId.equals(memberAgency)) {
            throw new CustomValidationException("Accès refusé : ce membre appartient à une autre agence.");
        }
    }

    private void validatePackForMember(TontineMember member, TontinePack pack, LocalDate enrollmentDate) {
        validatePackForMember(member, pack, enrollmentDate, false);
    }

    /** CH-24 : après la clôture, un pack de l'édition reste possible même offre fermée (hors brouillon). */
    private void validatePackForMember(TontineMember member, TontinePack pack, LocalDate enrollmentDate,
                                       boolean lateEnrolment) {
        if (lateEnrolment ? pack.getStatus() == TontinePackStatus.DRAFT
                : pack.getStatus() != TontinePackStatus.PUBLISHED) {
            throw new CustomValidationException(
                    "Le pack « " + pack.getName() + " » n'est pas ouvert aux adhésions.");
        }
        if (!lateEnrolment && !pack.isOpenOn(enrollmentDate)) {
            throw new CustomValidationException(
                    "Le pack « " + pack.getName() + " » n'est pas ouvert aux adhésions à cette date.");
        }
        if (member.getTontineSession() != null
                && !pack.getTontineSessionId().equals(member.getTontineSession().getId())) {
            throw new CustomValidationException("Ce pack appartient à une autre édition de tontine.");
        }
        Long agencyId = member.getClient() != null ? member.getClient().getAgencyId() : null;
        if (!pack.isAvailableForAgency(agencyId)) {
            throw new CustomValidationException("Ce pack n'est pas disponible dans l'agence du client (RG-11).");
        }
        if (!lateEnrolment && pack.isQuotaReached()) {
            throw new CustomValidationException("Le quota d'inscriptions pour le pack « " + pack.getName() + " » est atteint (RG-05).");
        }
        BigDecimal minDaily = settings.packMinDailyStake();
        // La mise du membre est déjà une mise par jour : le rythme de versement ne la divise pas.
        BigDecimal memberStake = member.getAmount() != null ? member.getAmount() : BigDecimal.ZERO;
        if (memberStake.compareTo(minDaily) < 0) {
            throw new CustomValidationException(
                    "La mise journalière minimale pour adhérer à un pack est de " + minDaily.intValue() + " FCFA (RG-10).");
        }
    }

    private static String truncate(String s) {
        if (s == null) {
            return null;
        }
        return s.length() <= MAX_REASON_LEN ? s : s.substring(0, MAX_REASON_LEN);
    }

    private TontinePackDtos.MemberPackChangeView toView(TontineMemberPackHistory h) {
        return new TontinePackDtos.MemberPackChangeView(
                h.getId(), h.getTontineMemberId(), h.getOldPackId(), h.getNewPackId(),
                h.getReason(), h.getStatus(), h.getRequestedBy(), h.getApprovedBy(), h.getOccurredAt(),
                h.getRegularizationAmount(),
                memberRepository.findById(h.getTontineMemberId())
                        .map(member -> member.getClient() == null ? null : member.getClient().getFullName())
                        .orElse(null),
                packName(h.getOldPackId()),
                packName(h.getNewPackId()));
    }

    private String packName(Long packId) {
        return packId == null ? null : packRepository.findById(packId).map(TontinePack::getName).orElse(null);
    }

    private static String currentActor() {
        Authentication auth = SecurityContextHolder.getContext().getAuthentication();
        return auth != null && StringUtils.hasText(auth.getName()) ? auth.getName() : "System";
    }
}
