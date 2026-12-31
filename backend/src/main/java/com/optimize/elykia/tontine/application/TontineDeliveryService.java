package com.optimize.elykia.tontine.application;

import com.optimize.elykia.tontine.domain.TontineMoney;

import com.optimize.elykia.tontine.domain.TontineOrderBalance;
import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.entities.exception.ResourceNotFoundException;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.common.securities.service.ParameterService;
import com.optimize.elykia.client.service.ClientService;
import com.optimize.elykia.tontine.web.dto.CreateDeliveryDto;
import com.optimize.elykia.tontine.web.dto.DeliveryItemDto;
import com.optimize.elykia.tontine.web.dto.TontineDeliveryDto;
import com.optimize.elykia.tontine.web.dto.TontineDeliveryItemDto;
import com.optimize.elykia.inventory.domain.Articles;
import com.optimize.elykia.tontine.domain.TontineDelivery;
import com.optimize.elykia.tontine.domain.TontineDeliveryCommercial;
import com.optimize.elykia.tontine.domain.TontineDeliveryItem;
import com.optimize.elykia.tontine.domain.TontineDeliveryOrderStatus;
import com.optimize.elykia.tontine.domain.TontineMember;
import com.optimize.elykia.tontine.domain.TontineSession;
import com.optimize.elykia.tontine.domain.TontineDeliveryConflictOperation;
import com.optimize.elykia.tontine.domain.TontineDeliveryConflictOutcome;
import com.optimize.elykia.tontine.domain.TontineDeliveryConflictReason;
import com.optimize.elykia.tontine.domain.TontineMemberDeliveryStatus;
import com.optimize.elykia.tontine.domain.TontineSessionStatus;
import com.optimize.elykia.inventory.infrastructure.persistence.ArticlesRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineDeliveryRepository;
import com.optimize.elykia.shared.monitoring.BusinessMetricsPublisher;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineMemberRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineSessionRepository;
import com.optimize.elykia.sale.application.CreditService;
import com.optimize.elykia.tontine.domain.TontineProjectedBalanceCalculator;
import com.optimize.elykia.tontine.domain.TontineDeliveryDuplicateException;
import org.springframework.beans.factory.annotation.Autowired;
import com.optimize.elykia.tontine.web.dto.TontineSocietyShareAdjustmentDto;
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
    private final TontineCreditCreationService tontineCreditCreationService;
    private final ClientAccountService clientAccountService;
    private final org.springframework.context.ApplicationEventPublisher eventPublisher;
    private final ClientService clientService;
    private final TontineDeliveryReferenceService deliveryReferenceService;
    private final TontineProjectedBalanceCalculator projectedBalanceCalculator;
    private final TontineDeliveryConflictService conflictService;
    private final ParameterService parameterService;
    private final com.optimize.elykia.tontine.infrastructure.persistence.TontineCollectionRepository collectionRepository;

    /** Paramètre applicatif : activé, toute commande créée est validée directement (sinon elle reste en attente). */
    public static final String AUTO_VALIDATION_PARAMETER = "TONTINE_ORDER_AUTO_VALIDATION";

    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");

    @Autowired(required = false)
    private CashSalePricingService cashSalePricingService;

    @Autowired(required = false)
    private TontinePriceGridService priceGridService;

    @Autowired(required = false)
    @org.springframework.context.annotation.Lazy
    private TontineSocietyShareAdjustmentService societyShareAdjustmentService;
    /** Garde les demandes de stock d'accord avec la commande quand ses articles changent. */
    @Autowired(required = false)
    @org.springframework.context.annotation.Lazy
    private TontineOrderStockRequestSync stockRequestSync;

    private BusinessMetricsPublisher metricsPublisher;
    private java.time.Clock clock = java.time.Clock.systemDefaultZone();
    private TontineOverdueCreditSettlementService overdueCreditSettlementService;
    private com.optimize.elykia.client.api.CommercialPortfolioAccessPort portfolioAccessPort;

    private TontinePackSurplusService packSurplusService;

    @Autowired
    public void setPackSurplusService(TontinePackSurplusService packSurplusService) {
        this.packSurplusService = packSurplusService;
    }

    @Autowired
    public void setPortfolioAccessPort(com.optimize.elykia.client.api.CommercialPortfolioAccessPort portfolioAccessPort) {
        this.portfolioAccessPort = portfolioAccessPort;
    }

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setMetricsPublisher(BusinessMetricsPublisher metricsPublisher) {
        this.metricsPublisher = metricsPublisher;
    }

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setOverdueCreditSettlementService(
            TontineOverdueCreditSettlementService overdueCreditSettlementService) {
        this.overdueCreditSettlementService = overdueCreditSettlementService;
    }

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setClock(java.time.Clock clock) {
        if (clock != null) {
            this.clock = clock;
        }
    }

    @Transactional
    public TontineDeliveryDto createDelivery(CreateDeliveryDto dto) {
        log.info("Creating delivery for tontine member ID: {}", dto.getTontineMemberId());

        TontineMember member = memberRepository.findById(dto.getTontineMemberId())
                .orElseThrow(() -> new ResourceNotFoundException("Membre de tontine non trouvé"));
        if (member.getClient() != null) {
            com.optimize.elykia.client.api.CommercialWriteAccess.assertPromoterMayOperate(
                    userService.getCurrentUser(),
                    member.getClient().getId(),
                    com.optimize.elykia.client.api.PortfolioActivityType.TONTINE,
                    portfolioAccessPort);
        }

        member.requireTakenCharge();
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
        TontineMember member = memberRepository.findById(dto.getTontineMemberId())
                .orElseThrow(() -> new ResourceNotFoundException("Membre de tontine non trouvé"));

        member.requireTakenCharge();
        requireSessionStatus(member, TontineSessionStatus.CLOSED,
                "La livraison directe n'est possible qu'une fois la session clôturée.");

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
        buildItems(member, dto.getItems(), newItems);
        // Les lignes déjà au prix du pack consomment leur part ; la suite ne l'obtient pas une seconde fois.
        java.math.BigDecimal linesBefore = sumOfLines(current.getItems());
        List<TontineDeliveryItem> allItems = new ArrayList<>(current.getItems());
        allItems.addAll(newItems);
        applyPackPricing(member, allItems);
        // On ajoute au total enregistré ce que la saisie apporte aux lignes.
        java.math.BigDecimal combined = TontineMoney.add(current.getTotalAmount(),
                TontineMoney.subtract(sumOfLines(allItems), linesBefore));
        java.math.BigDecimal projected = projectedBalanceCalculator.projectExact(member);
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
        current.setRemainingBalance(TontineMoney.maxZero(TontineMoney.subtract(member.getAvailableContribution(), combined)));
        // Le contenu a changé : une commande validée repasse en attente de validation, sauf permission
        // ROLE_TONTINE_ORDER_VALIDATE ou validation automatique activée (paramètre TONTINE_ORDER_AUTO_VALIDATION).
        member.setDeliveryStatus(validatesOnCreation(userService.getCurrentUser())
                ? TontineMemberDeliveryStatus.VALIDATED
                : TontineMemberDeliveryStatus.ORDER_AWAITING);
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
        String amount = formatAmount(TontineMoney.toDouble(current.getTotalAmount()));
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
            amount = buildItems(member, lines, new ArrayList<>()).doubleValue();
        } catch (RuntimeException e) {
            // Article inconnu ou prix introuvable : le journal garde le montant envoyé par le téléphone.
            amount = lines.stream()
                    .mapToDouble(line -> (line.getQuantity() != null ? line.getQuantity() : 0)
                            * (TontineMoney.toDouble(line.getUnitPrice())))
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
                delivery.getReference(), TontineMoney.toNullableDouble(delivery.getTotalAmount()), items);
    }

    private static boolean isReplayOf(TontineDelivery current, String incomingReference) {
        return StringUtils.hasText(incomingReference)
                && incomingReference.trim().equals(current.getReference());
    }

    private static boolean isDelivered(TontineMember member) {
        return member.getDeliveryStatus() == TontineMemberDeliveryStatus.DELIVERED;
    }

    /**
     * @deprecated Contrôle par nom de profil remplacé par la permission {@code ROLE_TONTINE_ORDER_VALIDATE}
     * (plan tontine_redesign §6, K15).
     */
    @Deprecated(since = "2.35.0", forRemoval = true)
    private static boolean isManager(User user) {
        return user != null && (user.is("GESTIONNAIRE") || user.is("ADMIN"));
    }

    /**
     * Vérifie le droit de validation par permission {@code ROLE_TONTINE_ORDER_VALIDATE} (ou {@code ROLE_ADMIN}),
     * jamais par nom de profil.
     */
    private static boolean hasOrderValidatePermission(User user) {
        var auth = org.springframework.security.core.context.SecurityContextHolder.getContext().getAuthentication();
        if (auth != null && auth.getAuthorities() != null) {
            boolean granted = auth.getAuthorities().stream()
                    .map(org.springframework.security.core.GrantedAuthority::getAuthority)
                    .anyMatch(a -> com.optimize.elykia.shared.security.UserPermissionConstant.TONTINE_ORDER_VALIDATE.equals(a)
                            || com.optimize.elykia.shared.security.UserPermissionConstant.ADMIN.equals(a));
            if (granted) {
                return true;
            }
        }
        if (user != null && user.getPermissions() != null) {
            return user.getPermissions().stream()
                    .anyMatch(p -> p != null
                            && (com.optimize.elykia.shared.security.UserPermissionConstant.TONTINE_ORDER_VALIDATE.equals(p.getName())
                            || com.optimize.elykia.shared.security.UserPermissionConstant.ADMIN.equals(p.getName())));
        }
        return false;
    }

    /**
     * Une commande créée (ou complétée) passe directement en VALIDATED quand l'opérateur détient la permission
     * {@code ROLE_TONTINE_ORDER_VALIDATE}, ou pour tous quand le paramètre {@value #AUTO_VALIDATION_PARAMETER} est activé.
     */
    private boolean validatesOnCreation(User user) {
        return hasOrderValidatePermission(user) || parameterService.isEnabled(AUTO_VALIDATION_PARAMETER);
    }

    private static double combinedOf(TontineDelivery current, TontineDeliveryConflictService.Incoming incoming) {
        return (TontineMoney.toDouble(current.getTotalAmount()))
                + (incoming.amount() != null ? incoming.amount() : 0.0);
    }

    /** Montant au format français, espace simple comme séparateur des milliers : « 12 800 ». */
    public static String formatAmount(Double value) {
        String formatted = String.format(java.util.Locale.FRANCE, "%,.0f", value != null ? value : 0.0);
        return formatted.replace('\u202f', ' ').replace('\u00a0', ' ');
    }

    private TontineDeliveryDto persistNewDelivery(TontineMember member, CreateDeliveryDto dto) {
        if (member.getDeliveryStatus() == TontineMemberDeliveryStatus.SETTLED_NO_DELIVERY) {
            throw new CustomValidationException("Ce membre a déjà été soldé sans livraison : aucune commande ne peut être créée.");
        }
        TontineDeliveryCommercial.require(member.getClient());
        List<TontineDeliveryItem> items = new ArrayList<>();
        buildItems(member, dto.getItems(), items);
        TontineDelivery delivery = new TontineDelivery();
        delivery.setTontineMember(member);
        items.forEach(delivery::addItem);
        attachPackMetadataIfApplicable(member, delivery);
        java.math.BigDecimal totalExact = sumOfLines(delivery.getItems());
        java.math.BigDecimal projected = requireWithinProjectedBalance(member, totalExact);
        java.math.BigDecimal availableExact = TontineMoney.of(member.getAvailableContribution());

        LocalDateTime requestDate = dto.getRequestDate() != null ? dto.getRequestDate() : LocalDateTime.now(clock);

        // Placeholder until effective delivery (column is NOT NULL); overwritten on deliver/distribute.
        delivery.setDeliveryDate(requestDate);
        delivery.setTotalAmount(totalExact);
        delivery.setRemainingBalance(TontineMoney.maxZero(TontineMoney.subtract(availableExact, totalExact)));
        delivery.setProjectedBalance(TontineMoney.of(projected));
        delivery.setAvailableAtOrder(availableExact);
        delivery.setCommercialUsername(TontineDeliveryCommercial.require(member.getClient()));
        delivery.setOrderStatus(TontineDeliveryOrderStatus.OPEN);
        delivery.setRequestDate(requestDate);
        delivery.setPlannedDeliveryDate(dto.getPlannedDeliveryDate());
        delivery.setReference(deliveryReferenceService.resolveReference(dto.getReference(), requestDate));
        delivery.setAuthenticityCode(deliveryReferenceService.resolveAuthenticityCode(dto.getAuthenticityCode()));
        delivery.setOperationConsentCode(dto.getOperationConsentCode());
        delivery.setSyncConsentCode(dto.getSyncConsentCode());


        User currentUser = userService.getCurrentUser();
        if (validatesOnCreation(currentUser)) {
            member.setDeliveryStatus(TontineMemberDeliveryStatus.VALIDATED);
            TontineDelivery savedDelivery = deliveryRepository.save(delivery);
            attachPendingTopUps(member.getId(), savedDelivery);
            if (metricsPublisher != null) {
                metricsPublisher.tontineDeliveryCreated(delivery.getCommercialUsername());
            }
            log.info("Delivery for member {} created and auto-validated.", member.getId());
            return mapToDto(savedDelivery);
        }

        member.setDeliveryStatus(TontineMemberDeliveryStatus.ORDER_AWAITING);
        TontineDelivery savedDelivery = deliveryRepository.save(delivery);
        attachPendingTopUps(member.getId(), savedDelivery);
        log.info("Delivery for member {} created with ORDER_AWAITING status (commande).", member.getId());
        return mapToDto(savedDelivery);
    }

    private void attachPendingTopUps(Long memberId, TontineDelivery delivery) {
        if (collectionRepository == null || delivery == null || delivery.getId() == null
                || delivery.getReference() == null || delivery.getReference().isBlank()) {
            return;
        }
        collectionRepository.attachPendingTopUps(memberId, delivery.getId(), delivery.getReference());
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

        // Valider une commande déjà livrée ou soldée la rouvrirait indûment.
        if (member.getDeliveryStatus().isTerminal()) {
            throw new CustomValidationException("Cette commande est déjà clôturée : elle ne peut plus être validée.");
        }

        member.requireTakenCharge();
        member.setDeliveryStatus(TontineMemberDeliveryStatus.VALIDATED);
        memberRepository.save(member);
        log.info("Delivery {} validated.", delivery.getId());
        return mapToDto(delivery);
    }

    /**
     * Lot 7 : passe une commande validée au statut {@code READY} (préparée par le magasinier et remise au commercial).
     */
    @Transactional
    public TontineDeliveryDto markReady(Long deliveryId, Long stockRequestId) {
        TontineDelivery delivery = requireDelivery(deliveryId);
        TontineMember member = delivery.getTontineMember();
        if (member.getDeliveryStatus() != TontineMemberDeliveryStatus.VALIDATED) {
            throw new CustomValidationException(
                    "Seule une commande validée peut passer au statut Prête (" + displayReference(delivery) + ").");
        }
        member.requireTakenCharge();
        User actor = userService.getCurrentUser();
        delivery.setReadyAt(LocalDateTime.now(clock));
        delivery.setReadyBy(actor != null ? actor.getUsername() : "system");
        if (stockRequestId != null) {
            delivery.setStockRequestId(stockRequestId);
        }
        member.setDeliveryStatus(TontineMemberDeliveryStatus.READY);
        memberRepository.save(member);
        return mapToDto(deliveryRepository.save(delivery));
    }

    /**
     * Valide les livraisons demandées. Toutes doivent être en attente : sinon le lot est refusé.
     */
    public int validateSelected(List<Long> deliveryIds) {
        List<Long> distinctIds = distinctIds(deliveryIds);
        for (Long deliveryId : distinctIds) {
            TontineDelivery delivery = requireDelivery(deliveryId);
            if (!delivery.getTontineMember().getDeliveryStatus().isAwaitingValidation()) {
                throw new CustomValidationException(
                        "Seules les livraisons en attente peuvent être validées ("
                                + displayReference(delivery) + ").");
            }
        }
        distinctIds.forEach(id -> requireDelivery(id).getTontineMember().requireTakenCharge());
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
            if (!member.getDeliveryStatus().isAwaitingValidation() || member.awaitsTakeCharge()) {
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
        TontineDelivery delivery = deliveryRepository.findById(deliveryId)
                .orElseThrow(() -> new ResourceNotFoundException("Livraison non trouvée"));
        TontineMember member = delivery.getTontineMember();
        if (member != null && member.getId() != null) {
            member = memberRepository.findByIdForUpdate(member.getId()).orElse(member);
            delivery.setTontineMember(member);
        }

        // Deux téléphones peuvent remettre la même commande : la seconde remise ne doit ni recréer
        // le crédit tontine ni reverser le reliquat sur le compte client (K11).
        if (isDelivered(member)) {
            throw rejectSecondRecord(member, delivery, incomingOf(delivery),
                    TontineDeliveryConflictReason.ALREADY_DELIVERED);
        }
        if (member.getDeliveryStatus() == TontineMemberDeliveryStatus.SETTLED_NO_DELIVERY) {
            throw new CustomValidationException("Ce membre a déjà été soldé sans livraison.");
        }
        member.requireTakenCharge();
        // Plan §5.5 : seule une commande validée (ou préparée) peut être remise au client.
        if (member.getDeliveryStatus() == null || !member.getDeliveryStatus().isReadyOrValidated()) {
            throw new CustomValidationException("La commande doit être validée avant d'être remise au client.");
        }

        requireSessionStatus(member, TontineSessionStatus.CLOSED,
                "La remise n'est possible qu'une fois la session clôturée.");

        java.math.BigDecimal available = TontineMoney.of(member.getAvailableContribution());
        if (overdueCreditSettlementService != null) {
            String actor = "system";
            try {
                if (userService != null && userService.getCurrentUser() != null) {
                    actor = userService.getCurrentUser().getUsername();
                }
            } catch (Exception ignored) {
                // fallback to system
            }
            var settlement = overdueCreditSettlementService.settleOverdueCreditsAtDelivery(member, delivery, actor);
            available = settlement.remainingForDelivery();
            if (settlement.fullyConsumedByOverdueCredit()) {
                delivery.setRemainingBalance(TontineMoney.ZERO);
                deliveryRepository.save(delivery);
                member.setDeliveryStatus(TontineMemberDeliveryStatus.SETTLED_NO_DELIVERY);
                memberRepository.save(member);
                TontineSession session = sessionRepository.findById(member.getTontineSession().getId())
                        .orElseThrow(() -> new ResourceNotFoundException("Tontine Session non trouvée pour le membre."));
                boolean allTerminal = !session.getMembers().isEmpty() && session.getMembers().stream()
                        .allMatch(m -> m.getDeliveryStatus() != null && m.getDeliveryStatus().isTerminal());
                if (allTerminal) {
                    session.setStatus(TontineSessionStatus.ENDED);
                    sessionRepository.save(session);
                }
                return mapToDto(delivery);
            }
        }
        java.math.BigDecimal total = com.optimize.elykia.tontine.domain.TontineMoney.of(delivery.getTotalAmount());
        if (TontineProjectedBalanceCalculator.exceeds(total, available)) {
            java.math.BigDecimal shortage = com.optimize.elykia.tontine.domain.TontineMoney.subtract(total, available);
            throw new CustomValidationException(String.format(
                    "Le solde net cotisé (%s FCFA) ne couvre pas la commande (%s FCFA) : il manque %s FCFA. Complétez le solde ou réduisez la commande.",
                    com.optimize.elykia.tontine.domain.TontineMoney.formatFcfa(available),
                    com.optimize.elykia.tontine.domain.TontineMoney.formatFcfa(total),
                    com.optimize.elykia.tontine.domain.TontineMoney.formatFcfa(shortage)));
        }
        java.math.BigDecimal reliquat = com.optimize.elykia.tontine.domain.TontineMoney.maxZero(
                com.optimize.elykia.tontine.domain.TontineMoney.subtract(available, total));
        delivery.setRemainingBalance(reliquat);
        // V2-K5 : espèces à partir d'une mise de 200, tout le reste au compte client.
        java.math.BigDecimal cash = packSurplusService != null
                ? packSurplusService.cashAmount(member, delivery, available)
                : TontineMoney.ZERO;
        java.math.BigDecimal toAccount = TontineMoney.maxZero(TontineMoney.subtract(reliquat, cash));
        if (TontineMoney.isPositive(cash)) {
            delivery.setSurplusAmount(cash);
            delivery.setSurplusPayoutMode("CASH");
            delivery.setSurplusTreasuryMovementId(packSurplusService.payOut(member, delivery, cash));
        } else if (delivery.getTontinePackId() != null) {
            delivery.setSurplusAmount(reliquat);
            delivery.setSurplusPayoutMode("ACCOUNT");
        }

        // 1. Consommation stock continu + création vente TONTINE dans la même transaction (K9, K10).
        tontineCreditCreationService.createTontineCredit(delivery);
        delivery.setDeliveryDate(LocalDateTime.now(clock));
        deliveryRepository.save(delivery);
        member.setDeliveryStatus(TontineMemberDeliveryStatus.DELIVERED);
        memberRepository.save(member);

        // 2. Reliquat ajouté au compte client avec pièce de mouvement exacte (décision q. 1, K19).
        if (com.optimize.elykia.tontine.domain.TontineMoney.isPositive(toAccount)) {
            clientAccountService.deposit(
                    member.getClient(),
                    toAccount,
                    "TONTINE_DELIVERY_DEPOSIT",
                    delivery,
                    "REL-DEL-" + delivery.getId(),
                    null,
                    null);
        }

        // 3. Session soldée dès que tous les membres sont dans un état terminal (DELIVERED ou SETTLED_NO_DELIVERY, K18).
        TontineSession session = member.getTontineSession();
        session = sessionRepository.findById(session.getId())
                .orElseThrow(() -> new ResourceNotFoundException("Tontine Session non trouvée pour le membre."));

        boolean allTerminal = !session.getMembers().isEmpty() && session.getMembers().stream()
                .allMatch(m -> m.getDeliveryStatus() != null && m.getDeliveryStatus().isTerminal());

        if (allTerminal) {
            session.setStatus(TontineSessionStatus.ENDED);
            sessionRepository.save(session);
            log.info("Tontine session {} has been ENDED as all members reached a terminal status.", session.getId());
        }

        if (eventPublisher != null) {
            eventPublisher.publishEvent(new com.optimize.elykia.tontine.event.TontineDeliveryEvent(
                    this,
                    TontineMoney.toNullableDouble(delivery.getTotalAmount()),
                    delivery.getCommercialUsername(),
                    member.getClient().getFullName()));
        }

        if (memberRepository.countOtherOpenMemberships(member.getClient().getId(), member.getId()) == 0) {
            clientService.updateTontineStatus(member.getClient().getId(), Boolean.FALSE);
        }
        log.info("Delivery {} marked as DELIVERED.", delivery.getId());
        return mapToDto(delivery);
    }

    /**
     * Annule une remise soldée sans marchandise après imputation du crédit échu :
     * extourne les recouvrements encore actifs et rend le disponible au membre.
     */
    @Transactional
    public TontineDeliveryDto cancelOverdueSettlement(Long deliveryId) {
        TontineDelivery delivery = deliveryRepository.findById(deliveryId)
                .orElseThrow(() -> new ResourceNotFoundException("Livraison non trouvée"));
        TontineMember member = delivery.getTontineMember();
        if (member != null && member.getId() != null) {
            member = memberRepository.findByIdForUpdate(member.getId()).orElse(member);
        }
        if (member == null || member.getDeliveryStatus() != TontineMemberDeliveryStatus.SETTLED_NO_DELIVERY) {
            throw new CustomValidationException(
                    "Seule une remise soldée sans marchandise après crédit échu peut être annulée.");
        }
        if (overdueCreditSettlementService == null) {
            throw new CustomValidationException("L'imputation du crédit échu n'est pas disponible.");
        }
        overdueCreditSettlementService.assertMemberVisibleInAgency(member);
        if (!overdueCreditSettlementService.hasActiveSettlementsForDelivery(deliveryId)) {
            throw new CustomValidationException(
                    "Seule une remise soldée sans marchandise après crédit échu peut être annulée.");
        }
        String actor = "system";
        try {
            if (userService != null && userService.getCurrentUser() != null) {
                actor = userService.getCurrentUser().getUsername();
            }
        } catch (Exception ignored) {
            // fallback to system
        }
        overdueCreditSettlementService.reverseSettlementsForDelivery(deliveryId, actor);
        member.setDeliveryStatus(TontineMemberDeliveryStatus.VALIDATED);
        memberRepository.save(member);
        TontineSession session = member.getTontineSession();
        if (session != null && session.getStatus() == TontineSessionStatus.ENDED) {
            session.setStatus(TontineSessionStatus.CLOSED);
            sessionRepository.save(session);
        }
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
        if (delivery.getOrderStatus() == TontineDeliveryOrderStatus.CANCELLED) {
            throw new CustomValidationException("Une commande annulée ne peut plus être modifiée.");
        }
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
        buildItems(member, itemDtos, items, delivery.getItems());
        applyPackPricing(member, items);
        java.math.BigDecimal totalAmount = sumOfLines(items);
        // Édition autorisée jusqu'au prévisionnel tant que non livré ; le solde réel est
        // vérifié uniquement à la remise (deliver / Compléter le solde).
        requireWithinProjectedBalance(member, totalAmount);

        // Les demandes de stock qui citent les anciennes lignes sont annulées ou allégées avant leur suppression.
        if (stockRequestSync != null) {
            stockRequestSync.detach(delivery);
        }
        new ArrayList<>(delivery.getItems()).forEach(delivery::removeItem);
        items.forEach(delivery::addItem);
        delivery.setTotalAmount(totalAmount);
        delivery.setRemainingBalance(TontineMoney.maxZero(TontineMoney.subtract(member.getAvailableContribution(), totalAmount)));
        if (updatePlannedDate) {
            delivery.setPlannedDeliveryDate(plannedDeliveryDate);
        }
        return mapToDto(deliveryRepository.save(delivery));
    }

    private java.math.BigDecimal buildItems(TontineMember member, List<DeliveryItemDto> itemDtos, List<TontineDeliveryItem> items) {
        return buildItems(member, itemDtos, items, List.of());
    }

    private java.math.BigDecimal buildItems(TontineMember member, List<DeliveryItemDto> itemDtos,
                                            List<TontineDeliveryItem> items, List<TontineDeliveryItem> previousItems) {
        java.math.BigDecimal totalAmount = TontineMoney.ZERO;
        for (DeliveryItemDto itemDto : itemDtos) {
            Articles article = articlesRepository.findById(itemDto.getArticleId())
                    .orElseThrow(() -> new ResourceNotFoundException(
                            "Article non trouvé avec l'ID: " + itemDto.getArticleId()));

            TontineDeliveryItem item = new TontineDeliveryItem();
            item.setArticles(article);
            item.setArticleName(article.getCommercialName());
            item.setArticleId(article.getId());
            item.setArticleCode(article.getType() + "-" + article.getMarque());
            item.setSubstitutedFromArticleId(itemDto.getSubstitutedFromArticleId());
            java.math.BigDecimal itemTotal;
            TontineDeliveryItem recorded = findUnchangedLine(previousItems, itemDto);
            if (recorded != null) {
                item.setQuantity(recorded.getQuantity());
                item.setUnitPrice(recorded.getUnitPrice());
                item.setTotalPrice(recorded.getTotalPrice());
                item.setTontinePackItemId(recorded.getTontinePackItemId());
                item.setAllocatedLineAmount(recorded.getAllocatedLineAmount());
                item.setChosenFromDefault(recorded.getChosenFromDefault());
                if (recorded.getSaleLine() != null) {
                    var pricing = new com.optimize.elykia.sale.domain.SaleLinePricing();
                    pricing.setSalePackMode(recorded.getSaleLine().getSalePackMode());
                    pricing.setPackLabel(recorded.getSaleLine().getPackLabel());
                    pricing.setPackCount(recorded.getSaleLine().getPackCount());
                    pricing.setUnitsPerPack(recorded.getSaleLine().getUnitsPerPack());
                    pricing.setPackPrice(recorded.getSaleLine().getPackPrice());
                    pricing.setLineAmount(recorded.getSaleLine().getLineAmount());
                    pricing.setLinePurchaseAmount(recorded.getSaleLine().getLinePurchaseAmount());
                    pricing.setLineMargin(recorded.getSaleLine().getLineMargin());
                    item.setSaleLine(pricing);
                }
                items.add(item);
                totalAmount = TontineMoney.add(totalAmount, recorded.getTotalPrice());
                continue;
            }
            String commercial = TontineDeliveryCommercial.of(member.getClient());
            if (cashSalePricingService != null && commercial != null) {
                var quote = cashSalePricingService.quoteTontine(
                        article,
                        commercial,
                        itemDto.getSalePackMode(),
                        itemDto.getPackCount(),
                        itemDto.getUnitsPerPack(),
                        itemDto.getQuantity());
                if (priceGridService != null) {
                    // Prix tontine distinct du crédit (q. 9) : la grille remplace le prix, le coût FIFO reste.
                    Long agencyId = member.getTontineSession() != null ? member.getTontineSession().getAgencyId() : null;
                    quote = priceGridService.apply(quote, article.getId(), agencyId);
                }
                item.setQuantity(quote.getUnitQuantity());
                item.setUnitPrice(TontineMoney.of(quote.getPackPrice()));
                item.setTotalPrice(TontineMoney.of(quote.getLineAmount()));
                var pricing = item.getSaleLine() != null ? item.getSaleLine() : new com.optimize.elykia.sale.domain.SaleLinePricing();
                quote.fill(pricing);
                item.setSaleLine(pricing);
                itemTotal = TontineMoney.of(quote.getLineAmount());
            } else {
                item.setQuantity(itemDto.getQuantity());
                item.setUnitPrice(TontineMoney.of(itemDto.getUnitPrice()));
                int quantity = itemDto.getQuantity() != null ? itemDto.getQuantity() : 0;
                itemTotal = TontineMoney.multiply(TontineMoney.of(itemDto.getUnitPrice()), quantity);
                item.setTotalPrice(itemTotal);
            }
            totalAmount = TontineMoney.add(totalAmount, itemTotal);
            items.add(item);
        }
        return totalAmount;
    }

    private static TontineDeliveryItem findUnchangedLine(List<TontineDeliveryItem> previousItems, DeliveryItemDto itemDto) {
        if (previousItems == null || itemDto == null || itemDto.getArticleId() == null) {
            return null;
        }
        for (TontineDeliveryItem previous : previousItems) {
            Long articleId = previous.getArticles() != null ? previous.getArticles().getId() : previous.getArticleId();
            if (!itemDto.getArticleId().equals(articleId)) {
                continue;
            }
            if (!java.util.Objects.equals(previous.getQuantity(), itemDto.getQuantity())) {
                continue;
            }
            var mode = previous.getSaleLine() != null ? previous.getSaleLine().getSalePackMode() : null;
            var requested = itemDto.getSalePackMode();
            if (mode != requested && !(mode == null && requested == null)) {
                continue;
            }
            Integer previousPacks = previous.getSaleLine() != null ? previous.getSaleLine().getPackCount() : null;
            if (!java.util.Objects.equals(previousPacks, itemDto.getPackCount())
                    && !(previousPacks == null && itemDto.getPackCount() == null)) {
                continue;
            }
            return previous;
        }
        return null;
    }

    private java.math.BigDecimal requireWithinProjectedBalance(TontineMember member, java.math.BigDecimal totalAmount) {
        java.math.BigDecimal projected = projectedBalanceCalculator.projectExact(member);
        if (TontineProjectedBalanceCalculator.exceeds(totalAmount, projected)) {
            if (metricsPublisher != null && member.getClient() != null) {
                metricsPublisher.tontineDeliveryAmountExceeded(TontineDeliveryCommercial.of(member.getClient()));
            }
            throw new CustomValidationException(ceilingExceededMessage(totalAmount.doubleValue(), projected.doubleValue()));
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

    private double availableOf(TontineMember member) {
        return TontineMoney.toDouble(member.getAvailableContribution());
    }

    public TontineDeliveryDto toDto(TontineDelivery delivery) {
        return mapToDto(delivery);
    }

    /**
     * Annule une commande pas encore remise. La ligne reste (statut annulé).
     * Une demande de stock déjà livrée reste telle quelle ; seul le lien est retiré.
     */
    @Transactional
    public TontineDeliveryDto cancelOrder(Long deliveryId) {
        TontineDelivery delivery = deliveryRepository.findById(deliveryId)
                .orElseThrow(() -> new ResourceNotFoundException("Livraison non trouvée"));
        if (delivery.getOrderStatus() == TontineDeliveryOrderStatus.CANCELLED) {
            throw new CustomValidationException("Cette commande est déjà annulée.");
        }
        TontineMember member = delivery.getTontineMember();
        if (member != null && member.getId() != null) {
            member = memberRepository.findByIdForUpdate(member.getId()).orElse(member);
            delivery.setTontineMember(member);
        }
        if (isDelivered(member)) {
            throw new CustomValidationException("Une commande déjà remise ne peut pas être annulée.");
        }
        TontineSession session = member.getTontineSession();
        if (session != null && session.getStatus() == TontineSessionStatus.ENDED) {
            throw new CustomValidationException("La session tontine est terminée : la commande ne peut plus être annulée.");
        }
        assertCanCancelOrder(member);
        if (stockRequestSync != null) {
            stockRequestSync.detachForCancellation(delivery);
        }
        User user = userService.getCurrentUser();
        delivery.setOrderStatus(TontineDeliveryOrderStatus.CANCELLED);
        delivery.setCancelledAt(java.time.LocalDateTime.now(clock));
        delivery.setCancelledBy(user != null ? user.getUsername() : null);
        deliveryRepository.save(delivery);
        if (collectionRepository != null) {
            org.hibernate.Hibernate.initialize(delivery.getItems());
            collectionRepository.detachFromDelivery(delivery.getId());
        }
        if (session == null || session.getStatus() == TontineSessionStatus.ACTIVE) {
            member.setDeliveryStatus(TontineMemberDeliveryStatus.SESSION_INPROGRESS);
        } else {
            member.setDeliveryStatus(TontineMemberDeliveryStatus.PENDING);
        }
        memberRepository.save(member);
        log.info("Commande {} annulée par {}.", delivery.getId(), delivery.getCancelledBy());
        return mapToDto(delivery);
    }

    private void assertCanCancelOrder(TontineMember member) {
        User user = userService.getCurrentUser();
        boolean allowed = hasPermission(user, com.optimize.elykia.shared.security.UserPermissionConstant.CANCEL_TONTINE_ORDER)
                || hasPermission(user, com.optimize.elykia.shared.security.UserPermissionConstant.ADMIN);
        if (!allowed) {
            throw new CustomValidationException("Vous n'avez pas le droit d'annuler cette commande.");
        }
        if (user != null && hasPermission(user, "ROLE_PROMOTER")
                && !hasPermission(user, com.optimize.elykia.shared.security.UserPermissionConstant.ADMIN)
                && !hasPermission(user, "ROLE_GESTIONNAIRE")
                && !hasPermission(user, "ROLE_SECRETARY")) {
            String collector = TontineDeliveryCommercial.of(member.getClient());
            if (collector == null || !collector.trim().equalsIgnoreCase(user.getUsername())) {
                throw new CustomValidationException("Cette commande n'est pas dans votre portefeuille tontine.");
            }
        }
    }

    private static boolean hasPermission(User user, String permission) {
        if (user == null || user.getPermissions() == null) {
            return false;
        }
        return user.getPermissions().stream()
                .map(com.optimize.common.securities.models.UserPermission::getName)
                .anyMatch(permission::equals);
    }

    public TontineDeliveryDto getDeliveryByMemberId(Long tontineMemberId) {
        log.info("Fetching delivery for tontine member ID: {}", tontineMemberId);
        TontineDelivery delivery = deliveryRepository.findByTontineMemberId(tontineMemberId)
                .orElseThrow(() -> new ResourceNotFoundException("Aucune livraison trouvée pour ce membre"));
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
                        .unitPrice(TontineMoney.toNullableDouble(item.getUnitPrice()))
                        .totalPrice(TontineMoney.toNullableDouble(item.getTotalPrice()))
                        .salePackMode(item.getSaleLine() != null && item.getSaleLine().getSalePackMode() != null
                                ? item.getSaleLine().getSalePackMode().name() : null)
                        .packLabel(item.getSaleLine() != null ? item.getSaleLine().getPackLabel() : null)
                        .packCount(item.getSaleLine() != null ? item.getSaleLine().getPackCount() : null)
                        .unitsPerPack(item.getSaleLine() != null ? item.getSaleLine().getUnitsPerPack() : null)
                        .packPrice(item.getSaleLine() != null ? item.getSaleLine().getPackPrice() : null)
                        .substitutedFromArticleId(item.getSubstitutedFromArticleId())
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
                .totalAmount(TontineMoney.toNullableDouble(delivery.getTotalAmount()))
                .remainingBalance(TontineMoney.toNullableDouble(delivery.getRemainingBalance()))
                .surplusCashAmount("CASH".equals(delivery.getSurplusPayoutMode())
                        ? TontineMoney.toNullableDouble(delivery.getSurplusAmount()) : null)
                .projectedBalance(TontineMoney.toNullableDouble(delivery.getProjectedBalance()))
                .availableAtOrder(TontineMoney.toNullableDouble(delivery.getAvailableAtOrder()))
                .commercialUsername(delivery.getCommercialUsername())
                .deliveryStatus(delivery.getTontineMember().getDeliveryStatus())
                .items(itemDtos)
                .operationConsentCode(delivery.getOperationConsentCode())
                .syncConsentCode(delivery.getSyncConsentCode())
                .overdueSettlementActive(overdueCreditSettlementService != null
                        && overdueCreditSettlementService.hasActiveSettlementsForDelivery(delivery.getId()))
                .build();
    }

    private com.optimize.elykia.tontine.infrastructure.persistence.TontinePackRepository tontinePackRepository;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    public void setTontinePackRepository(
            com.optimize.elykia.tontine.infrastructure.persistence.TontinePackRepository tontinePackRepository) {
        this.tontinePackRepository = tontinePackRepository;
    }

    private com.optimize.elykia.tontine.infrastructure.persistence.TontineMemberPackRepository memberPackRepository;

    @Autowired(required = false)
    public void setMemberPackRepository(
            com.optimize.elykia.tontine.infrastructure.persistence.TontineMemberPackRepository memberPackRepository) {
        this.memberPackRepository = memberPackRepository;
    }

    private TontinePackChoiceService packChoiceService;

    @Autowired(required = false)
    public void setPackChoiceService(TontinePackChoiceService packChoiceService) {
        this.packChoiceService = packChoiceService;
    }

    /**
     * Renseigne les métadonnées pack (tontinePackId, valeur détail, remise, tontinePackItemId, allocatedLineAmount)
     * sur la commande/livraison lorsqu'un membre est inscrit en formule Pack (RG-37, RG-42).
     */
    private void attachPackMetadataIfApplicable(TontineMember member, TontineDelivery delivery) {
        if (member.getTontinePackId() == null || tontinePackRepository == null) {
            return;
        }
        tontinePackRepository.findById(member.getTontinePackId()).ifPresent(pack -> {
            delivery.setTontinePackId(pack.getId());
            delivery.setPackRetailValue(pack.getRetailValue());
            delivery.setPackDiscountAmount(pack.getDiscountAmount());
        });
        applyPackPricing(member, delivery.getItems());
    }

    private static java.math.BigDecimal sumOfLines(java.util.Collection<TontineDeliveryItem> items) {
        return items.stream().map(TontineDeliveryItem::getTotalPrice)
                .reduce(TontineMoney.ZERO, TontineMoney::add);
    }

    /** Les articles des packs du membre sont facturés au prix du pack, comme à la clôture (V2-K4). */
    private void applyPackPricing(TontineMember member, java.util.Collection<TontineDeliveryItem> items) {
        if (tontinePackRepository == null) {
            return;
        }
        List<com.optimize.elykia.tontine.domain.TontineMemberPack> links = memberPackRepository == null
                ? List.of()
                : memberPackRepository.findByTontineMemberIdAndEndedAtIsNullOrderById(member.getId());
        List<Long> packIds = links.stream()
                .map(com.optimize.elykia.tontine.domain.TontineMemberPack::getPackId)
                .toList();
        if (packIds.isEmpty() && member.getTontinePackId() != null) {
            packIds = List.of(member.getTontinePackId());
        }
        TontinePackLinePricing.apply(packIds.stream()
                .map(tontinePackRepository::findById)
                .flatMap(Optional::stream)
                .toList(), items, chosenArticles(links));
    }

    private java.util.Map<Long, Long> chosenArticles(
            List<com.optimize.elykia.tontine.domain.TontineMemberPack> links) {
        if (packChoiceService == null) {
            return java.util.Map.of();
        }
        return packChoiceService.choicesByItem(links.stream()
                        .map(com.optimize.elykia.tontine.domain.TontineMemberPack::getId)
                        .toList())
                .entrySet().stream()
                .collect(Collectors.toMap(java.util.Map.Entry::getKey, e -> e.getValue().getChosenArticleId()));
    }
}
