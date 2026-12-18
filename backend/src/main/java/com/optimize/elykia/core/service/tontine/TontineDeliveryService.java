package com.optimize.elykia.core.service.tontine;

import com.optimize.common.entities.enums.State;
import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.entities.exception.ResourceNotFoundException;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.models.UserPermission;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.common.securities.service.ParameterService;
import com.optimize.elykia.client.entity.Account;
import com.optimize.elykia.client.service.AccountService;
import com.optimize.elykia.client.service.ClientService;
import com.optimize.elykia.core.dto.CreateDeliveryDto;
import com.optimize.elykia.core.dto.DeliveryItemDto;
import com.optimize.elykia.core.dto.TontineDeliveryDto;
import com.optimize.elykia.core.dto.TontineDeliveryItemDto;
import com.optimize.elykia.core.entity.article.Articles;
import com.optimize.elykia.core.entity.tontine.TontineCollection;
import com.optimize.elykia.core.entity.tontine.TontineDelivery;
import com.optimize.elykia.core.entity.tontine.TontineDeliveryItem;
import com.optimize.elykia.core.entity.tontine.TontineMember;
import com.optimize.elykia.core.entity.tontine.TontineSession;
import com.optimize.elykia.core.enumaration.TontineDeliveryConflictOperation;
import com.optimize.elykia.core.enumaration.TontineDeliveryConflictOutcome;
import com.optimize.elykia.core.enumaration.TontineDeliveryConflictReason;
import com.optimize.elykia.core.enumaration.TontineDeliveryOrderStatus;
import com.optimize.elykia.core.enumaration.TontineMemberDeliveryStatus;
import com.optimize.elykia.core.enumaration.TontineSessionStatus;
import com.optimize.elykia.core.repository.ArticlesRepository;
import com.optimize.elykia.core.repository.TontineCollectionRepository;
import com.optimize.elykia.core.repository.TontineDeliveryRepository;
import com.optimize.elykia.core.monitoring.BusinessMetricsPublisher;
import com.optimize.elykia.core.repository.TontineMemberRepository;
import com.optimize.elykia.core.repository.TontineSessionRepository;
import com.optimize.elykia.core.service.util.ClientAccountService;
import com.optimize.elykia.core.util.UserPermissionConstant;
import com.optimize.elykia.core.util.UserProfilConstant;
import com.optimize.elykia.core.service.sale.CashSalePricingService;
import com.optimize.elykia.core.service.sale.CreditService;
import com.optimize.elykia.core.service.tontine.allocation.TontineOrderCeiling;
import com.optimize.elykia.core.service.tontine.allocation.TontineOrderPriceGuard;
import com.optimize.elykia.core.service.tontine.allocation.TontineProjectedBalanceCalculator;
import com.optimize.elykia.core.service.tontine.conflict.TontineDeliveryConflictService;
import com.optimize.elykia.core.service.tontine.conflict.TontineDeliveryDuplicateException;
import org.springframework.beans.factory.annotation.Autowired;
import com.optimize.elykia.core.dto.TontineSocietyShareAdjustmentDto;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageImpl;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.Iterator;
import java.util.List;
import java.util.Optional;
import java.util.stream.Collectors;

@Service
@Transactional
@RequiredArgsConstructor
@Slf4j
public class TontineDeliveryService {

    private final TontineDeliveryRepository deliveryRepository;
    private final TontineMemberRepository memberRepository;
    private final TontineSessionRepository sessionRepository;
    private final ArticlesRepository articlesRepository;
    private final UserService userService;
    private final CreditService creditService;
    private final ClientAccountService clientAccountService;
    private final AccountService accountService;
    private final org.springframework.context.ApplicationEventPublisher eventPublisher;
    private final ClientService clientService;
    private final TontineDeliveryReferenceService deliveryReferenceService;
    private final TontineProjectedBalanceCalculator projectedBalanceCalculator;
    private final TontineDeliveryConflictService conflictService;
    private final ParameterService parameterService;

    /** Paramètre applicatif : activé, toute commande créée est validée directement (sinon elle reste en attente). */
    public static final String AUTO_VALIDATION_PARAMETER = "TONTINE_ORDER_AUTO_VALIDATION";

    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    @Autowired(required = false)
    private CashSalePricingService cashSalePricingService;

    @Autowired(required = false)
    @org.springframework.context.annotation.Lazy
    private TontineSocietyShareAdjustmentService societyShareAdjustmentService;
    /** Garde les demandes de stock d'accord avec la commande quand ses articles changent. */
    @Autowired(required = false)
    @org.springframework.context.annotation.Lazy
    private TontineOrderStockRequestSync stockRequestSync;

    @Autowired(required = false)
    private BusinessCalendar businessCalendar;

    @Autowired(required = false)
    private TontineCollectionRepository collectionRepository;

    @Autowired(required = false)
    private TontineOrderPriceGuard orderPriceGuard;

    private BusinessMetricsPublisher metricsPublisher;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setMetricsPublisher(BusinessMetricsPublisher metricsPublisher) {
        this.metricsPublisher = metricsPublisher;
    }

    @Transactional
    public TontineDeliveryDto createDelivery(CreateDeliveryDto dto) {
        log.info("Creating delivery for tontine member ID: {}", dto.getTontineMemberId());
        TontineDeliveryDates.requireOrderDate(dto.getPlannedDeliveryDate(), businessToday());

        TontineMember member = memberRepository.findById(dto.getTontineMemberId())
                .orElseThrow(() -> new ResourceNotFoundException("Membre de tontine non trouvé"));

        requireSessionStatus(member,
                "La commande tontine n'est possible que tant que la session est ouverte ou clôturée.",
                TontineSessionStatus.ACTIVE, TontineSessionStatus.CLOSED);

        // La part société saisie avec la commande passe avant le plafond, qui en dépend.
        TontineSocietyShareAdjustmentDto adjustment = applySocietyShareAdjustment(member, dto);

        Optional<TontineDelivery> existing = deliveryRepository.findByTontineMemberId(member.getId());
        TontineDeliveryDto result = existing.isPresent()
                ? handleSecondOrder(member, existing.get(), dto)
                : persistNewDelivery(member, dto);
        result.setSocietyShareAdjustment(adjustment);
        return result;
    }

    private TontineSocietyShareAdjustmentDto applySocietyShareAdjustment(TontineMember member, CreateDeliveryDto dto) {
        if (societyShareAdjustmentService == null) {
            return null;
        }
        if (!isDelivered(member) && deliveryRepository.findByTontineMemberId(member.getId()).isEmpty()) {
            // Première commande ou livraison directe : l'étape de part société peut être imposée par la session.
            societyShareAdjustmentService.requireMandatoryStep(member, dto.getSocietyShareAdjustment());
        }
        if (dto.getSocietyShareAdjustment() == null
                || dto.getSocietyShareAdjustment().getDeclaredSocietyShare() == null) {
            return null;
        }
        if (isDelivered(member)) {
            // Membre livré : lecture seule. Le rejeu de la remise est traité plus loin.
            return null;
        }
        return societyShareAdjustmentService.adjustForDelivery(member, dto.getSocietyShareAdjustment(), dto.getReference());
    }

    public TontineDeliveryDto distributeTontineDelivery(CreateDeliveryDto dto) {
        // Même verrou que la remise d'une commande : deux livraisons directes concurrentes
        // attendent, puis la seconde voit le membre déjà remis et s'arrête avant l'insert.
        // Ce contrôle passe avant celui de la session : la première remise peut l'avoir
        // terminée (tout le monde est livré). Le second appel doit rester un refus de doublon,
        // pas « la session n'est plus clôturée ».
        TontineMember member = lockMember(dto.getTontineMemberId());

        Optional<TontineDelivery> existing = deliveryRepository.findByTontineMemberId(member.getId());
        if (existing.isPresent()) {
            TontineDelivery current = existing.get();
            if (isReplayOf(current, dto.getReference()) && isDelivered(member)) {
                // La synchronisation renvoie une livraison déjà enregistrée : rien à refaire.
                return mapToDto(current);
            }
            TontineDeliveryConflictReason reason = isDelivered(member)
                    ? TontineDeliveryConflictReason.ALREADY_DELIVERED
                    : TontineDeliveryConflictReason.ORDER_ALREADY_PENDING;
            throw rejectSecondRecord(member, current,
                    incomingOf(member, TontineDeliveryConflictOperation.DIRECT_DELIVERY, dto), reason);
        }

        requireSessionStatus(member, TontineSessionStatus.CLOSED,
                "La livraison directe n'est possible qu'une fois la session clôturée.");
        LocalDate today = businessToday();
        if (dto.getPlannedDeliveryDate() == null) {
            dto.setPlannedDeliveryDate(today);
        } else {
            TontineDeliveryDates.requireHandoverDay(dto.getPlannedDeliveryDate(), today);
        }

        TontineSocietyShareAdjustmentDto adjustment = applySocietyShareAdjustment(member, dto);
        TontineDeliveryDto resp = persistNewDelivery(member, dto);
        this.validateDelivery(resp.getId());
        TontineDeliveryDto delivered = this.deliverDelivery(resp.getId());
        delivered.setSocietyShareAdjustment(adjustment);
        return delivered;
    }

    /**
     * Plusieurs téléphones peuvent utiliser le même compte commercial sans être synchronisés.
     * Une seconde commande pour le même membre s'ajoute à la première si le solde prévisionnel
     * couvre les deux ; sinon elle est refusée. Dans les deux cas, elle est inscrite au journal.
     */
    private TontineDeliveryDto handleSecondOrder(TontineMember member, TontineDelivery current, CreateDeliveryDto dto) {
        if (isReplayOf(current, dto.getReference())
                || conflictService.wasAlreadyMerged(member.getId(), dto.getReference())) {
            // Même saisie renvoyée par la synchronisation : elle est déjà enregistrée.
            TontineDeliveryDto replay = mapToDto(current);
            replay.setMergedIntoExisting(!isReplayOf(current, dto.getReference()));
            return replay;
        }

        TontineDeliveryConflictService.Incoming incoming =
                incomingOf(member, TontineDeliveryConflictOperation.ORDER, dto);
        if (isDelivered(member)) {
            throw rejectSecondRecord(member, current, incoming, TontineDeliveryConflictReason.ALREADY_DELIVERED);
        }

        List<TontineDeliveryItem> newItems = new ArrayList<>();
        double incomingTotal = buildItems(member, dto.getItems(), newItems, dto.getRequestDate());
        double currentTotal = current.getTotalAmount() != null ? current.getTotalAmount() : 0.0;
        double combined = currentTotal + incomingTotal;
        double projected = projectedBalanceCalculator.project(member);
        if (TontineProjectedBalanceCalculator.exceeds(combined, projected)) {
            throw rejectSecondRecord(member, current, incoming, TontineDeliveryConflictReason.BALANCE_EXCEEDED);
        }

        newItems.forEach(current::addItem);
        if (current.getPlannedDeliveryDate() == null && dto.getPlannedDeliveryDate() != null) {
            // La première commande n'avait pas de date prévue : on garde celle de la seconde saisie.
            current.setPlannedDeliveryDate(dto.getPlannedDeliveryDate());
        }
        current.setTotalAmount(combined);
        current.setProjectedBalance(projected);
        current.setRemainingBalance(Math.max(0.0, availableOf(member) - combined));
        // Le contenu a changé : une commande validée repasse en attente, sauf saisie d'un gestionnaire
        // ou validation automatique activée (paramètre TONTINE_ORDER_AUTO_VALIDATION).
        member.setDeliveryStatus(validatesOnCreation(userService.getCurrentUser())
                ? TontineMemberDeliveryStatus.VALIDATED
                : TontineMemberDeliveryStatus.PENDING);
        memberRepository.save(member);
        TontineDelivery saved = deliveryRepository.save(current);

        conflictService.record(member, saved, incoming,
                TontineDeliveryConflictOutcome.MERGED, TontineDeliveryConflictReason.ORDER_MERGED);
        log.info("Second order {} merged into delivery {} for member {}.",
                dto.getReference(), saved.getId(), member.getId());
        TontineDeliveryDto result = mapToDto(saved);
        result.setMergedIntoExisting(true);
        return result;
    }

    /** Inscrit le refus au journal (transaction séparée) et renvoie l'exception 409 à lever. */
    private TontineDeliveryDuplicateException rejectSecondRecord(TontineMember member,
                                                                 TontineDelivery current,
                                                                 TontineDeliveryConflictService.Incoming incoming,
                                                                 TontineDeliveryConflictReason reason) {
        conflictService.record(member, current, incoming, TontineDeliveryConflictOutcome.REJECTED, reason);
        return new TontineDeliveryDuplicateException(reason, duplicateMessage(member, current, incoming, reason));
    }

    private String duplicateMessage(TontineMember member,
                                    TontineDelivery current,
                                    TontineDeliveryConflictService.Incoming incoming,
                                    TontineDeliveryConflictReason reason) {
        String reference = current.getReference() != null ? current.getReference() : "sans référence";
        String amount = formatAmount(current.getTotalAmount());
        return switch (reason) {
            case ALREADY_DELIVERED -> String.format(
                    "Ce membre a déjà été livré le %s (réf. %s, %s FCFA). Cette seconde saisie est refusée et signalée au gestionnaire.",
                    current.getDeliveryDate() != null ? current.getDeliveryDate().format(DATE_TIME) : "—",
                    reference, amount);
            case ORDER_ALREADY_PENDING -> String.format(
                    "Une commande est déjà enregistrée pour ce membre (réf. %s, %s FCFA). Livrez cette commande depuis la fiche du membre : la livraison directe est refusée et signalée au gestionnaire.",
                    reference, amount);
            case BALANCE_EXCEEDED -> String.format(
                    "Une commande de %s FCFA (réf. %s) est déjà enregistrée pour ce membre. Avec cette seconde commande (%s FCFA), le total (%s FCFA) dépasse le plafond (%s FCFA) de %s FCFA : elle est refusée et signalée au gestionnaire.",
                    amount, reference, formatAmount(incoming.amount()),
                    formatAmount(combinedOf(current, incoming)),
                    formatAmount(projectedBalanceCalculator.project(member)),
                    formatAmount(combinedOf(current, incoming) - projectedBalanceCalculator.project(member)));
            case ORDER_MERGED -> "Commande ajoutée à la commande déjà enregistrée.";
        };
    }

    private TontineDeliveryConflictService.Incoming incomingOf(TontineMember member,
                                                               TontineDeliveryConflictOperation operation,
                                                               CreateDeliveryDto dto) {
        List<DeliveryItemDto> lines = dto.getItems() != null ? dto.getItems() : List.of();
        double amount;
        try {
            amount = buildItems(member, lines, new ArrayList<>(), dto.getRequestDate());
        } catch (RuntimeException e) {
            // Article inconnu ou prix introuvable : le journal garde le montant envoyé par le téléphone.
            amount = lines.stream()
                    .mapToDouble(line -> (line.getQuantity() != null ? line.getQuantity() : 0)
                            * (line.getUnitPrice() != null ? line.getUnitPrice() : 0.0))
                    .sum();
        }
        String items = lines.stream()
                .map(line -> (line.getQuantity() != null ? line.getQuantity() : 0) + " × "
                        + articlesRepository.findById(line.getArticleId())
                                .map(Articles::getCommercialName)
                                .orElse("article " + line.getArticleId()))
                .collect(Collectors.joining("\n"));
        return new TontineDeliveryConflictService.Incoming(operation, dto.getReference(), amount, items,
                dto.getAuthenticityCode());
    }

    private TontineDeliveryConflictService.Incoming incomingOf(TontineDelivery delivery) {
        String items = delivery.getItems().stream()
                .map(item -> item.getQuantity() + " × " + item.getArticleName())
                .collect(Collectors.joining("\n"));
        return new TontineDeliveryConflictService.Incoming(TontineDeliveryConflictOperation.DELIVER,
                delivery.getReference(), delivery.getTotalAmount(), items);
    }

    private static boolean isReplayOf(TontineDelivery current, String incomingReference) {
        return StringUtils.hasText(incomingReference)
                && incomingReference.trim().equals(current.getReference());
    }

    private static boolean isDelivered(TontineMember member) {
        return member.getDeliveryStatus() == TontineMemberDeliveryStatus.DELIVERED;
    }

    private static boolean isManager(User user) {
        return user != null && (user.is("GESTIONNAIRE") || user.is("ADMIN"));
    }

    /**
     * Une commande créée (ou complétée) passe directement en VALIDATED quand elle est saisie
     * par un gestionnaire, ou pour tous quand le paramètre {@value #AUTO_VALIDATION_PARAMETER} est activé.
     */
    private boolean validatesOnCreation(User user) {
        return isManager(user) || parameterService.isEnabled(AUTO_VALIDATION_PARAMETER);
    }

    private static double combinedOf(TontineDelivery current, TontineDeliveryConflictService.Incoming incoming) {
        return (current.getTotalAmount() != null ? current.getTotalAmount() : 0.0)
                + (incoming.amount() != null ? incoming.amount() : 0.0);
    }

    /** Montant au format français, espace simple comme séparateur des milliers : « 12 800 ». */
    public static String formatAmount(Double value) {
        String formatted = String.format(java.util.Locale.FRANCE, "%,.0f", value != null ? value : 0.0);
        return formatted.replace(' ', ' ').replace(' ', ' ');
    }

    private TontineDeliveryDto persistNewDelivery(TontineMember member, CreateDeliveryDto dto) {
        LocalDateTime requestDate = dto.getRequestDate() != null ? dto.getRequestDate() : LocalDateTime.now();
        List<TontineDeliveryItem> items = new ArrayList<>();
        double totalAmount = buildItems(member, dto.getItems(), items, requestDate);
        double projected = requireWithinProjectedBalance(member, totalAmount, dto.getReference(),
                dto.getDeclaredDeliveryTopUp());
        double available = availableOf(member);

        TontineDelivery delivery = new TontineDelivery();
        delivery.setTontineMember(member);
        // Placeholder until effective delivery (column is NOT NULL); overwritten on deliver/distribute.
        delivery.setDeliveryDate(requestDate);
        delivery.setTotalAmount(totalAmount);
        delivery.setRemainingBalance(Math.max(0.0, available - totalAmount));
        delivery.setProjectedBalance(projected);
        delivery.setAvailableAtOrder(available);
        String commercial = tontineCommercialOf(member);
        delivery.setCommercialUsername(commercial);
        delivery.setRequestDate(requestDate);
        delivery.setPlannedDeliveryDate(dto.getPlannedDeliveryDate());
        delivery.setReference(deliveryReferenceService.resolveReference(dto.getReference(), requestDate));
        delivery.setAuthenticityCode(deliveryReferenceService.resolveAuthenticityCode(dto.getAuthenticityCode()));
        delivery.setOperationConsentCode(dto.getOperationConsentCode());
        delivery.setSyncConsentCode(dto.getSyncConsentCode());

        items.forEach(delivery::addItem);

        User currentUser = userService.getCurrentUser();
        if (validatesOnCreation(currentUser)) {
            member.setDeliveryStatus(TontineMemberDeliveryStatus.VALIDATED);
            TontineDelivery savedDelivery = deliveryRepository.save(delivery);
            attachPendingTopUps(savedDelivery);
            if (metricsPublisher != null) {
                metricsPublisher.tontineDeliveryCreated(commercial);
            }
            log.info("Delivery for member {} created and auto-validated.", member.getId());
            return mapToDto(savedDelivery);
        }

        member.setDeliveryStatus(TontineMemberDeliveryStatus.PENDING);
        TontineDelivery savedDelivery = deliveryRepository.save(delivery);
        attachPendingTopUps(savedDelivery);
        log.info("Delivery for member {} created with PENDING status (commande).", member.getId());
        return mapToDto(savedDelivery);
    }

    /** Relie les compléments arrivés avant la commande, grâce à la référence saisie sur le téléphone. */
    private void attachPendingTopUps(TontineDelivery delivery) {
        if (collectionRepository == null || delivery.getTontineMember() == null
                || !StringUtils.hasText(delivery.getReference())) {
            return;
        }
        java.util.List<TontineCollection> pending = collectionRepository.findPendingDeliveryTopUps(
                delivery.getTontineMember().getId(), delivery.getReference().trim(), State.ENABLED);
        if (pending.isEmpty()) {
            return;
        }
        for (TontineCollection collection : pending) {
            collection.setDelivery(delivery);
        }
        collectionRepository.saveAll(pending);
        double available = delivery.getTontineMember().getAvailableContribution() != null
                ? delivery.getTontineMember().getAvailableContribution() : 0.0;
        double total = delivery.getTotalAmount() != null ? delivery.getTotalAmount() : 0.0;
        delivery.setRemainingBalance(Math.max(0.0, available - total));
        deliveryRepository.save(delivery);
    }

    private void requireSessionStatus(TontineMember member, TontineSessionStatus expected, String message) {
        requireSessionStatus(member, message, expected);
    }

    private void requireSessionStatus(TontineMember member, String message, TontineSessionStatus... allowed) {
        TontineSession session = member.getTontineSession();
        if (session == null || !java.util.Arrays.asList(allowed).contains(session.getStatus())) {
            throw new CustomValidationException(message);
        }
    }

    @Transactional
    public TontineDeliveryDto validateDelivery(Long deliveryId) {
        TontineDelivery delivery = deliveryRepository.findById(deliveryId)
                .orElseThrow(() -> new ResourceNotFoundException("Livraison non trouvée"));
        TontineMember member = delivery.getTontineMember();

        // Valider une commande déjà livrée la ferait repasser en VALIDATED et rouvrirait la remise.
        if (isDelivered(member)) {
            throw new CustomValidationException("Cette commande est déjà livrée : elle ne peut plus être validée.");
        }

        member.setDeliveryStatus(TontineMemberDeliveryStatus.VALIDATED);
        memberRepository.save(member);
        //
        log.info("Delivery {} validated.", delivery.getId());
        return mapToDto(delivery);
    }

    /**
     * Valide les livraisons demandées. Toutes doivent être en attente : sinon le lot est refusé.
     */
    public int validateSelected(List<Long> deliveryIds) {
        List<Long> distinctIds = distinctIds(deliveryIds);
        for (Long deliveryId : distinctIds) {
            TontineDelivery delivery = requireDelivery(deliveryId);
            if (delivery.getTontineMember().getDeliveryStatus() != TontineMemberDeliveryStatus.PENDING) {
                throw new CustomValidationException(
                        "Seules les livraisons en attente peuvent être validées ("
                                + displayReference(delivery) + ").");
            }
        }
        return markPendingValidated(distinctIds);
    }

    /**
     * Passe en validée les livraisons encore en attente. Les autres statuts sont ignorés.
     */
    public int validateStillPending(List<Long> deliveryIds) {
        return markPendingValidated(distinctIds(deliveryIds));
    }

    private int markPendingValidated(List<Long> deliveryIds) {
        int validated = 0;
        for (Long deliveryId : deliveryIds) {
            TontineDelivery delivery = requireDelivery(deliveryId);
            TontineMember member = delivery.getTontineMember();
            if (member.getDeliveryStatus() != TontineMemberDeliveryStatus.PENDING) {
                continue;
            }
            member.setDeliveryStatus(TontineMemberDeliveryStatus.VALIDATED);
            memberRepository.save(member);
            validated++;
            log.info("Delivery {} validated.", delivery.getId());
        }
        return validated;
    }

    private TontineDelivery requireDelivery(Long deliveryId) {
        return deliveryRepository.findById(deliveryId)
                .orElseThrow(() -> new ResourceNotFoundException("Livraison non trouvée"));
    }

    /**
     * Verrouille le membre, puis relit la livraison.
     * Le verrou est pris avant toute lecture du membre : une instance déjà en session
     * garderait le statut d'avant l'attente, et la seconde remise créerait une vente.
     */
    private TontineDelivery lockedDelivery(Long deliveryId) {
        TontineMember member = lockMember(memberIdOf(deliveryId));
        TontineDelivery delivery = deliveryRepository.findById(deliveryId)
                .orElseThrow(() -> new ResourceNotFoundException("Livraison non trouvée"));
        delivery.setTontineMember(member);
        return delivery;
    }

    private Long memberIdOf(Long deliveryId) {
        java.util.List<Number> ids = deliveryRepository.findMemberIdById(deliveryId);
        if (ids == null || ids.isEmpty() || ids.get(0) == null) {
            throw new ResourceNotFoundException("Livraison non trouvée");
        }
        return ids.get(0).longValue();
    }

    private TontineMember lockMember(Long memberId) {
        if (memberId == null) {
            throw new ResourceNotFoundException("Membre de tontine non trouvé");
        }
        java.util.List<Number> locked = memberRepository.lockById(memberId);
        if (locked == null || locked.isEmpty()) {
            throw new ResourceNotFoundException("Membre de tontine non trouvé");
        }
        return memberRepository.findById(memberId)
                .orElseThrow(() -> new ResourceNotFoundException("Membre de tontine non trouvé"));
    }

    private List<Long> distinctIds(List<Long> deliveryIds) {
        if (deliveryIds == null || deliveryIds.isEmpty()) {
            throw new CustomValidationException("Au moins une livraison est requise.");
        }
        return deliveryIds.stream().distinct().toList();
    }

    private String displayReference(TontineDelivery delivery) {
        return delivery.getReference() != null ? delivery.getReference() : "livraison " + delivery.getId();
    }

    public Page<TontineDeliveryDto> getValidatedDeliveries(Pageable pageable) {
        Page<TontineMember> membersPage = memberRepository.findByDeliveryStatus(TontineMemberDeliveryStatus.VALIDATED,
                pageable);

        List<TontineDeliveryDto> content = membersPage.stream()
                .map(member -> {
                    if (member.getDelivery() != null) {
                        return mapToDto(member.getDelivery());
                    }
                    log.warn("Member {} has VALIDATED status but no associated delivery found.", member.getId());
                    return null;
                })
                .filter(java.util.Objects::nonNull)
                .collect(Collectors.toList());

        return new PageImpl<>(content, pageable, membersPage.getTotalElements());
    }

    @Transactional
    public TontineDeliveryDto deliverDelivery(Long deliveryId) {
        // Le contrôle « déjà remis » et les écritures (vente, stock, encaissement, rapport)
        // doivent voir le même état. Sans verrou, deux transactions lisent PENDING, puis
        // chacune crée une vente. Le reliquat positif bute ensuite sur l'unicité du mouvement
        // de compte (erreur SQL). Le reliquat nul n'écrit pas ce mouvement : les deux passent.
        TontineDelivery delivery = lockedDelivery(deliveryId);
        TontineMember member = delivery.getTontineMember();

        if (delivery.getOrderStatus() == TontineDeliveryOrderStatus.CANCELLED) {
            throw new CustomValidationException(
                    "Cette livraison est annulée. Enregistrez une nouvelle commande pour la remettre.");
        }

        // Deux téléphones peuvent remettre la même commande : la seconde remise ne doit ni recréer
        // le crédit tontine ni reverser le reliquat sur le compte client.
        if (isDelivered(member)) {
            throw rejectSecondRecord(member, delivery, incomingOf(delivery),
                    TontineDeliveryConflictReason.ALREADY_DELIVERED);
        }

        requireSessionStatus(member, TontineSessionStatus.CLOSED,
                "La remise n'est possible qu'une fois la session clôturée.");
        TontineDeliveryDates.requireHandoverDay(delivery.getPlannedDeliveryDate(), businessToday());

        double available = availableOf(member);
        double total = delivery.getTotalAmount() != null ? delivery.getTotalAmount() : 0.0;
        if (TontineProjectedBalanceCalculator.exceeds(total, available)) {
            throw new CustomValidationException(String.format(
                    "Le solde net cotisé (%s FCFA) ne couvre pas la commande (%s FCFA) : il manque %s FCFA. Complétez le solde ou réduisez la commande.",
                    formatAmount(available), formatAmount(total), formatAmount(total - available)));
        }
        delivery.setRemainingBalance(available - total);

        creditService.createTontineCredit(delivery);
        delivery.setDeliveryDate(LocalDateTime.now());
        deliveryRepository.save(delivery);
        member.setDeliveryStatus(TontineMemberDeliveryStatus.DELIVERED);
        memberRepository.save(member);

        // Add remaining balance to client account
        if (delivery.getRemainingBalance() > 0) {
            Account clientAccount = member.getClient().getAccount();
            if (clientAccount == null) {
                // Fetch account if not eager loaded or throw if client must always have an
                // account
                // clientAccount = accountService.findByClientId(member.getClient().getId())
                // .orElseThrow(() -> new CustomValidationException("Le client n'a pas de compte
                // pour y verser le solde."));
                throw new CustomValidationException(
                        "Le client n'a pas de compte pour y verser le solde. (AccountService not implemented or findByClientId missing)");
            }
            clientAccount.setAccountBalance(clientAccount.getAccountBalance() + delivery.getRemainingBalance());
            accountService.update(clientAccount); // Assuming update method exists and saves
            log.warn(
                    "AccountService.update(clientAccount) is commented out as AccountService.findByClientId is missing.");
            clientAccountService.recordMovement(member.getClient(), delivery.getRemainingBalance(),
                    "TONTINE_DELIVERY_DEPOSIT", delivery);
        }

        // Check if all members of the session are delivered
        TontineSession session = member.getTontineSession();
        // Reload session to ensure 'members' collection is initialized if LAZY fetched
        session = sessionRepository.findById(session.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Tontine Session non trouvée pour le membre."));

        boolean allDelivered = session.getMembers().stream()
                .allMatch(m -> m.getDeliveryStatus() == TontineMemberDeliveryStatus.DELIVERED);

        if (allDelivered) {
            session.setStatus(TontineSessionStatus.ENDED);
            sessionRepository.save(session);
            log.info("Tontine session {} has been ENDED as all members are delivered.", session.getId());
        }

        if (eventPublisher != null) {
            // Publier l'événement de livraison tontine
            eventPublisher.publishEvent(new com.optimize.elykia.core.event.TontineDeliveryEvent(
                    this,
                    delivery.getTotalAmount(),
                    delivery.getCommercialUsername(),
                    member.getClient().getFullName()));

        }

        clientService.updateTontineStatus(member.getClient().getId(), Boolean.FALSE);
        log.info("Delivery {} marked as DELIVERED.", delivery.getId());
        return mapToDto(delivery);
    }

    @Transactional
    public TontineDeliveryDto replaceItems(Long deliveryId, List<DeliveryItemDto> itemDtos) {
        return replaceItems(deliveryId, itemDtos, false, null);
    }

    /** Remplace les articles ; la date de livraison prévue n'est touchée que si {@code updatePlannedDate}. */
    @Transactional
    public TontineDeliveryDto replaceItems(Long deliveryId, List<DeliveryItemDto> itemDtos,
                                           boolean updatePlannedDate, LocalDate plannedDeliveryDate) {
        TontineDelivery delivery = deliveryRepository.findById(deliveryId)
                .orElseThrow(() -> new ResourceNotFoundException("Livraison non trouvée"));
        TontineMember member = delivery.getTontineMember();
        if (member.getDeliveryStatus() == TontineMemberDeliveryStatus.DELIVERED) {
            throw new CustomValidationException("Une commande déjà livrée ne peut plus être modifiée.");
        }
        TontineSession session = member.getTontineSession();
        if (session == null || session.getStatus() == TontineSessionStatus.ENDED) {
            throw new CustomValidationException("La session est terminée. La commande ne peut plus être modifiée.");
        }
        if (itemDtos == null || itemDtos.isEmpty()) {
            throw new CustomValidationException("La commande doit contenir au moins un article.");
        }

        List<TontineDeliveryItem> items = new ArrayList<>();
        double totalAmount = buildItems(member, itemDtos, items, delivery.getRequestDate(),
                new ArrayList<>(delivery.getItems()));
        // Édition autorisée jusqu'au prévisionnel tant que non livré ; le solde réel est
        // vérifié uniquement à la remise (deliver / Compléter le solde).
        requireWithinProjectedBalance(member, totalAmount, delivery.getReference(), null);

        // Les demandes de stock qui citent les anciennes lignes sont annulées ou allégées avant leur suppression.
        if (stockRequestSync != null) {
            stockRequestSync.detach(delivery);
        }
        new ArrayList<>(delivery.getItems()).forEach(delivery::removeItem);
        items.forEach(delivery::addItem);
        delivery.setTotalAmount(totalAmount);
        delivery.setRemainingBalance(Math.max(0.0, availableOf(member) - totalAmount));
        if (updatePlannedDate) {
            TontineDeliveryDates.requireOrderDate(plannedDeliveryDate, businessToday());
            delivery.setPlannedDeliveryDate(plannedDeliveryDate);
        }
        return mapToDto(deliveryRepository.save(delivery));
    }

    /**
     * Annule une commande pas encore remise. La ligne reste (statut annulé, auteur, horodatage).
     * Une demande de stock pas encore livrée qui ne contient que cette commande est annulée ;
     * si elle en regroupe d'autres, seule cette commande en sort. Une demande déjà livrée reste
     * telle quelle (lignes, montants, statut) : seul son lien avec la commande est retiré. Le retour
     * de marchandise est un parcours à part, pas un restock automatique.
     * Les collectes de livraison déjà encaissées restent dans le solde du membre.
     */
    @Transactional
    public TontineDeliveryDto cancelOrder(Long deliveryId) {
        TontineDelivery delivery = requireDelivery(deliveryId);
        if (delivery.getOrderStatus() == TontineDeliveryOrderStatus.CANCELLED) {
            throw new CustomValidationException("Cette commande est déjà annulée.");
        }
        TontineMember member = delivery.getTontineMember();
        if (isDelivered(member)) {
            throw new CustomValidationException("Une commande déjà remise ne peut pas être annulée.");
        }
        TontineSession session = member.getTontineSession();
        if (session != null && session.getStatus() == TontineSessionStatus.ENDED) {
            throw new CustomValidationException("La session tontine est terminée : la commande ne peut plus être annulée.");
        }
        assertCanCancel(member);
        if (stockRequestSync != null) {
            stockRequestSync.detachForCancellation(delivery);
        }
        User user = userService.getCurrentUser();
        delivery.setOrderStatus(TontineDeliveryOrderStatus.CANCELLED);
        delivery.setCancelledAt(LocalDateTime.now());
        delivery.setCancelledBy(user != null ? user.getUsername() : null);
        deliveryRepository.save(delivery);
        if (collectionRepository != null) {
            // Charger les articles avant la mise à jour groupée : elle ne doit pas
            // fermer la session avant la réponse, qui relit ces lignes.
            org.hibernate.Hibernate.initialize(delivery.getItems());
            collectionRepository.detachFromDelivery(delivery.getId());
        }
        if (session == null || session.getStatus() == TontineSessionStatus.ACTIVE) {
            member.setDeliveryStatus(TontineMemberDeliveryStatus.SESSION_INPROGRESS);
        } else {
            member.setDeliveryStatus(TontineMemberDeliveryStatus.PENDING);
        }
        memberRepository.save(member);
        log.info("Delivery {} cancelled by {}.", delivery.getId(), delivery.getCancelledBy());
        return mapToDto(delivery);
    }

    private void assertCanCancel(TontineMember member) {
        User user = userService.getCurrentUser();
        boolean allowed = hasPermission(user, UserPermissionConstant.CANCEL_TONTINE_ORDER)
                || (user != null && (user.is(UserProfilConstant.ADMIN) || user.is(UserProfilConstant.SU)));
        if (!allowed) {
            throw new CustomValidationException("Vous n'avez pas le droit d'annuler cette commande.");
        }
        if (user != null && user.is(UserProfilConstant.PROMOTER)
                && !user.is(UserProfilConstant.GESTIONNAIRE)
                && !user.is(UserProfilConstant.SECRETARY)
                && !user.is(UserProfilConstant.ADMIN)
                && !user.is(UserProfilConstant.SU)) {
            String collector = member.getClient() != null ? member.getClient().getTontineCollector() : null;
            if (collector == null || !collector.trim().equalsIgnoreCase(user.getUsername())) {
                throw new CustomValidationException("Cette commande n'est pas dans votre portefeuille tontine.");
            }
        }
    }

    private static boolean hasPermission(User user, String permission) {
        if (user == null || user.getPermissions() == null) {
            return false;
        }
        return user.getPermissions().stream().map(UserPermission::getName).anyMatch(permission::equals);
    }

    private static TontineDeliveryItem takeStoredLine(List<TontineDeliveryItem> remaining, DeliveryItemDto line) {
        if (remaining == null || remaining.isEmpty() || line == null) {
            return null;
        }
        Iterator<TontineDeliveryItem> it = remaining.iterator();
        while (it.hasNext()) {
            TontineDeliveryItem stored = it.next();
            Long articleId = stored.getArticles() != null ? stored.getArticles().getId() : stored.getArticleId();
            var pricing = stored.getSaleLine();
            if (TontineOrderPriceGuard.sameStoredOffer(
                    articleId,
                    pricing != null ? pricing.getSalePackMode() : null,
                    pricing != null ? pricing.getUnitsPerPack() : null,
                    line)) {
                it.remove();
                return stored;
            }
        }
        return null;
    }

    private LocalDate businessToday() {
        return businessCalendar != null
                ? businessCalendar.today()
                : LocalDate.now(java.time.ZoneId.of(BusinessCalendar.DEFAULT_ZONE));
    }

    private double buildItems(TontineMember member, List<DeliveryItemDto> itemDtos, List<TontineDeliveryItem> items,
                               LocalDateTime requestDate) {
        return buildItems(member, itemDtos, items, requestDate, null);
    }

    private double buildItems(TontineMember member, List<DeliveryItemDto> itemDtos, List<TontineDeliveryItem> items,
                               LocalDateTime requestDate, List<TontineDeliveryItem> storedLines) {
        double totalAmount = 0;
        String commercial = member.getClient() != null ? member.getClient().getTontineCollector() : null;
        List<TontineDeliveryItem> remaining = storedLines == null ? List.of() : storedLines;
        for (DeliveryItemDto itemDto : itemDtos) {
            Articles article = articlesRepository.findById(itemDto.getArticleId())
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Article non trouvé avec l'ID: " + itemDto.getArticleId()));

            TontineDeliveryItem item = new TontineDeliveryItem();
            item.setArticles(article);
            item.setArticleName(article.getCommercialName());
            item.setArticleId(article.getId());
            item.setArticleCode(article.getType() + "-" + article.getMarque());
            double itemTotal;
            if (orderPriceGuard != null) {
                TontineDeliveryItem stored = takeStoredLine(remaining, itemDto);
                Double storedPrice = stored == null ? null : stored.getUnitPrice();
                TontineOrderPriceGuard.Accepted accepted = orderPriceGuard.accept(
                        article, itemDto, requestDate, commercial, storedPrice);
                item.setQuantity(accepted.quantity());
                item.setUnitPrice(accepted.phoneUnitPrice());
                item.setTotalPrice(accepted.phoneLineAmount());
                item.setCatalogPrice(accepted.catalogPrice());
                item.setCatalogPriceGap(accepted.catalogPriceGap());
                com.optimize.elykia.core.entity.sale.SaleLinePricing pricing =
                        new com.optimize.elykia.core.entity.sale.SaleLinePricing();
                pricing.setSalePackMode(accepted.mode());
                pricing.setPackPrice(accepted.phoneUnitPrice());
                pricing.setLineAmount(accepted.phoneLineAmount());
                if (accepted.mode() != com.optimize.elykia.core.enumaration.SalePackMode.UNIT) {
                    pricing.setUnitsPerPack(accepted.unitsPerPack());
                    int perPack = accepted.unitsPerPack();
                    pricing.setPackCount(perPack > 0 ? accepted.quantity() / perPack : null);
                }
                item.setSaleLine(pricing);
                itemTotal = accepted.phoneLineAmount();
            } else if (cashSalePricingService != null && commercial != null) {
                var quote = cashSalePricingService.quoteTontine(
                        article,
                        commercial,
                        itemDto.getSalePackMode(),
                        itemDto.getPackCount(),
                        itemDto.getUnitsPerPack(),
                        itemDto.getQuantity());
                quote.apply(item);
                itemTotal = quote.getLineAmount();
            } else {
                item.setQuantity(itemDto.getQuantity());
                item.setUnitPrice(itemDto.getUnitPrice());
                itemTotal = itemDto.getQuantity() * itemDto.getUnitPrice();
                item.setTotalPrice(itemTotal);
            }
            totalAmount += itemTotal;
            items.add(item);
        }
        return totalAmount;
    }

    private double requireWithinProjectedBalance(TontineMember member, double totalAmount, String reference,
                                                 Double declaredDeliveryTopUp) {
        double projected = projectedBalanceCalculator.project(member);
        double alreadyLinked = 0.0;
        if (collectionRepository != null && member.getId() != null && StringUtils.hasText(reference)) {
            Double sum = collectionRepository.sumDeliveryTopUpsByReference(
                    member.getId(), reference.trim(), State.ENABLED);
            alreadyLinked = sum != null ? sum : 0.0;
        }
        double ceiling = TontineOrderCeiling.effective(
                projected, availableOf(member), alreadyLinked, declaredDeliveryTopUp);
        if (TontineProjectedBalanceCalculator.exceeds(totalAmount, ceiling)) {
            if (metricsPublisher != null && member.getClient() != null
                    && StringUtils.hasText(member.getClient().getTontineCollector())) {
                metricsPublisher.tontineDeliveryAmountExceeded(member.getClient().getTontineCollector());
            }
            throw new CustomValidationException(ceilingExceededMessage(totalAmount, ceiling));
        }
        return projected;
    }

    /**
     * Message lu tel quel par le commercial sur le terrain : plafond, montant demandé et dépassement,
     * en francs CFA au format français.
     */
    public static String ceilingExceededMessage(double totalAmount, double ceiling) {
        return String.format(
                "La commande (%s FCFA) dépasse le plafond de ce membre (%s FCFA) de %s FCFA. "
                        + "Le plafond est le plus grand du solde prévisionnel et du solde net cotisé. Réduisez la commande.",
                formatAmount(totalAmount), formatAmount(ceiling), formatAmount(totalAmount - ceiling));
    }

    /**
     * Commercial de la commande : celui de la tontine du client, pas le commercial crédit.
     * La liste des livraisons filtre sur ce nom.
     */
    private String tontineCommercialOf(TontineMember member) {
        var client = member.getClient();
        if (client == null || !StringUtils.hasText(client.getTontineCollector())) {
            throw new CustomValidationException(
                    "Le client n'a pas de commercial tontine associé : impossible d'enregistrer la commande.");
        }
        return client.getTontineCollector();
    }

    private double availableOf(TontineMember member) {
        return member.getAvailableContribution() != null ? member.getAvailableContribution() : 0.0;
    }

    public TontineDeliveryDto getDeliveryByMemberId(Long tontineMemberId) {
        log.info("Fetching delivery for tontine member ID: {}", tontineMemberId);
        TontineDelivery delivery = deliveryRepository.findByTontineMemberId(tontineMemberId)
                .orElseThrow(() -> new ResourceNotFoundException("Aucune livraison trouvée pour ce membre"));
        return mapToDto(delivery);
    }

    public TontineDeliveryDto toDto(TontineDelivery delivery) {
        return mapToDto(delivery);
    }

    private TontineDeliveryDto mapToDto(TontineDelivery delivery) {
        if (delivery == null) {
            return null;
        }
        List<TontineDeliveryItemDto> itemDtos = delivery.getItems().stream()
                .map(item -> TontineDeliveryItemDto.builder()
                        .id(item.getId())
                        .articleId(item.getArticles().getId())
                        .articleName(item.getArticles().getCommercialName()) // Changed from
                                                                             // item.getArticles().getName() or
                                                                             // getCommercialName()
                        .articleCode(item.getArticles().getType() + "-" + item.getArticles().getMarque()) // Changed
                                                                                                          // from
                                                                                                          // item.getArticles().getReference()
                        .quantity(item.getQuantity())
                        .unitPrice(item.getUnitPrice())
                        .totalPrice(item.getTotalPrice())
                        .salePackMode(item.getSaleLine() != null && item.getSaleLine().getSalePackMode() != null
                                ? item.getSaleLine().getSalePackMode().name() : null)
                        .packLabel(item.getSaleLine() != null ? item.getSaleLine().getPackLabel() : null)
                        .packCount(item.getSaleLine() != null ? item.getSaleLine().getPackCount() : null)
                        .unitsPerPack(item.getSaleLine() != null ? item.getSaleLine().getUnitsPerPack() : null)
                        .packPrice(item.getSaleLine() != null ? item.getSaleLine().getPackPrice() : null)
                        .catalogPrice(item.getCatalogPrice())
                        .catalogPriceGap(item.getCatalogPriceGap())
                        .build())
                .collect(Collectors.toList());

        TontineOrderBalance balance = TontineOrderBalance.of(delivery);
        return TontineDeliveryDto.builder()
                .netContribution(balance.netContribution())
                .amountDue(balance.amountDue())
                .refundableBalance(balance.refundableBalance())
                .id(delivery.getId())
                .tontineMemberId(delivery.getTontineMember().getId())
                .reference(delivery.getReference())
                .authenticityCode(delivery.getAuthenticityCode())
                .clientName(delivery.getTontineMember().getClient().getFullName())
                .requestDate(delivery.getRequestDate())
                .plannedDeliveryDate(delivery.getPlannedDeliveryDate())
                .deliveryDate(delivery.getDeliveryDate())
                .totalAmount(delivery.getTotalAmount())
                .remainingBalance(delivery.getRemainingBalance())
                .projectedBalance(delivery.getProjectedBalance())
                .availableAtOrder(delivery.getAvailableAtOrder())
                .commercialUsername(delivery.getCommercialUsername())
                .deliveryStatus(delivery.getTontineMember().getDeliveryStatus())
                .items(itemDtos)
                .operationConsentCode(delivery.getOperationConsentCode())
                .syncConsentCode(delivery.getSyncConsentCode())
                .build();
    }
}
