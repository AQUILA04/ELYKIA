package com.optimize.elykia.tontine.application;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.securities.models.User;
import com.optimize.common.securities.security.services.UserService;
import com.optimize.elykia.sale.web.dto.PendingOrderStockPreviewDto;
import com.optimize.elykia.inventory.domain.Articles;
import com.optimize.elykia.commercialstock.api.CommercialStockRequestFacade;
import com.optimize.elykia.commercialstock.api.CommercialStockRequestStatus;
import com.optimize.elykia.commercialstock.api.StockActivityType;
import com.optimize.elykia.tontine.domain.StockTontineRequestDeliveryLink;
import com.optimize.elykia.tontine.domain.TontineDelivery;
import com.optimize.elykia.sale.domain.StockRequestStatus;
import com.optimize.elykia.tontine.domain.TontineMemberDeliveryStatus;
import com.optimize.elykia.tontine.infrastructure.persistence.StockTontineRequestDeliveryLinkRepository;
import com.optimize.elykia.tontine.infrastructure.persistence.TontineDeliveryRepository;
import com.optimize.elykia.tontine.domain.TontineStockRequestSlices;
import com.optimize.elykia.tontine.domain.TontineStockRequestSlices.Draft;
import com.optimize.elykia.shared.security.UserPermissionConstant;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.Collection;
import java.util.Comparator;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

@Service
@RequiredArgsConstructor
@Transactional
public class TontineDeliveryStockRequestService {

    static final List<StockRequestStatus> ACTIVE_STATUSES = List.of(
            StockRequestStatus.CREATED,
            StockRequestStatus.VALIDATED,
            StockRequestStatus.DELIVERED);

    private final TontineDeliveryRepository deliveryRepository;
    private final TontineDeliveryWebService deliveryWebService;
    private final CommercialStockRequestFacade commercialStockRequestFacade;
    private final StockTontineRequestDeliveryLinkRepository linkRepository;
    private final UserService userService;

    public PendingOrderStockPreviewDto preview(List<Long> deliveryIds) {
        List<PendingOrderStockPreviewDto.Group> groups = toPreviewGroups(loadEligible(deliveryIds, false));
        return previewOf(groups);
    }

    public List<CommercialStockRequestFacade.CommercialStockRequestView> create(List<Long> deliveryIds) {
        return createFor(loadEligible(deliveryIds, true));
    }

    public PendingOrderStockPreviewDto previewPending(LocalDateTime dateFrom, LocalDateTime dateTo,
            String commercial, String search) {
        return previewPending(dateFrom, dateTo, null, null, commercial, search);
    }

    public PendingOrderStockPreviewDto previewPending(LocalDateTime dateFrom, LocalDateTime dateTo,
            LocalDate plannedFrom, LocalDate plannedTo, String commercial, String search) {
        return previewOf(toPreviewGroups(loadEligiblePending(dateFrom, dateTo, plannedFrom, plannedTo, commercial, search)));
    }

    public List<CommercialStockRequestFacade.CommercialStockRequestView> createFromPending(LocalDateTime dateFrom, LocalDateTime dateTo,
            String commercial, String search) {
        return createFromPending(dateFrom, dateTo, null, null, commercial, search);
    }

    public List<CommercialStockRequestFacade.CommercialStockRequestView> createFromPending(LocalDateTime dateFrom, LocalDateTime dateTo,
            LocalDate plannedFrom, LocalDate plannedTo, String commercial, String search) {
        List<TontineDelivery> deliveries = loadEligiblePending(dateFrom, dateTo, plannedFrom, plannedTo, commercial, search);
        if (deliveries.isEmpty()) {
            throw new CustomValidationException(
                    "Aucune livraison en attente éligible pour une demande de stock.");
        }
        return createFor(deliveries);
    }

    private PendingOrderStockPreviewDto previewOf(List<PendingOrderStockPreviewDto.Group> groups) {
        int count = groups.stream().mapToInt(group -> group.getOrderIds().size()).sum();
        return PendingOrderStockPreviewDto.builder()
                .orderCount(count)
                .groups(groups)
                .build();
    }

    private List<CommercialStockRequestFacade.CommercialStockRequestView> createFor(List<TontineDelivery> deliveries) {
        Map<String, List<TontineDelivery>> byCommercial = deliveries.stream()
                .collect(Collectors.groupingBy(
                        delivery -> delivery.getCommercialUsername().trim(),
                        LinkedHashMap::new,
                        Collectors.toList()));
        List<CommercialStockRequestFacade.CommercialStockRequestView> created = new ArrayList<>();
        for (Map.Entry<String, List<TontineDelivery>> entry : byCommercial.entrySet()) {
            created.add(createForCommercial(entry.getKey(), entry.getValue()));
        }
        return created;
    }

    private List<TontineDelivery> loadEligiblePending(LocalDateTime dateFrom, LocalDateTime dateTo,
            LocalDate plannedFrom, LocalDate plannedTo, String commercial, String search) {
        assertCanRequestStock(userService.getCurrentUser());
        List<Long> ids = deliveryWebService.findPending(dateFrom, dateTo, plannedFrom, plannedTo, commercial, search).stream()
                .map(TontineDelivery::getId)
                .toList();
        if (ids.isEmpty()) {
            return List.of();
        }
        Map<Long, TontineDelivery> found = new LinkedHashMap<>();
        for (TontineDelivery delivery : deliveryRepository.findAllWithItemsByIdIn(ids)) {
            found.put(delivery.getId(), delivery);
        }
        List<TontineDelivery> eligible = new ArrayList<>();
        for (TontineDelivery delivery : found.values()) {
            // Commande en attente de validation : ORDER_AWAITING depuis V103 (PENDING pour les données non migrées).
            if (delivery.getTontineMember() == null
                    || delivery.getTontineMember().getDeliveryStatus() == null
                    || !delivery.getTontineMember().getDeliveryStatus().isAwaitingValidation()) {
                continue;
            }
            if (!StringUtils.hasText(delivery.getCommercialUsername())) {
                continue;
            }
            if (delivery.getItems() == null || delivery.getItems().isEmpty()) {
                continue;
            }
            if (hasActiveStockRequest(delivery.getId())) {
                continue;
            }
            eligible.add(delivery);
        }
        return eligible;
    }

    private List<TontineDelivery> loadEligible(Collection<Long> deliveryIds, boolean failOnEmptyItems) {
        if (deliveryIds == null || deliveryIds.isEmpty()) {
            throw new CustomValidationException("Au moins une livraison est requise.");
        }
        User currentUser = userService.getCurrentUser();
        assertCanRequestStock(currentUser);
        List<Long> distinctIds = deliveryIds.stream().distinct().toList();
        Map<Long, TontineDelivery> found = new LinkedHashMap<>();
        for (TontineDelivery delivery : deliveryRepository.findAllWithItemsByIdIn(distinctIds)) {
            found.put(delivery.getId(), delivery);
        }
        List<TontineDelivery> eligible = new ArrayList<>();
        for (Long deliveryId : distinctIds) {
            TontineDelivery delivery = found.get(deliveryId);
            if (delivery == null) {
                throw new CustomValidationException("Livraison introuvable : " + deliveryId);
            }
            validateEligible(delivery);
            if (delivery.getItems() == null || delivery.getItems().isEmpty()) {
                if (failOnEmptyItems) {
                    throw new CustomValidationException(
                            "La livraison " + label(delivery) + " n'a aucun article.");
                }
                continue;
            }
            eligible.add(delivery);
        }
        return eligible;
    }

    private CommercialStockRequestFacade.CommercialStockRequestView createForCommercial(
            String commercial, List<TontineDelivery> deliveries) {
        List<Draft> slices = TontineStockRequestSlices.aggregate(deliveries);
        if (slices.isEmpty()) {
            throw new CustomValidationException(
                    "Aucune ligne d'article à inclure dans la demande de stock pour " + commercial + ".");
        }

        String note = "Livraisons " + deliveries.stream()
                .map(this::label)
                .collect(Collectors.joining(", "));

        List<CommercialStockRequestFacade.RequestLineInput> lines = slices.stream()
                .map(slice -> new CommercialStockRequestFacade.RequestLineInput(
                        slice.article().getId(),
                        slice.quantity(),
                        slice.article().getSellingPrice(),
                        slice.article().getPurchasePrice()))
                .toList();
        CommercialStockRequestFacade.CommercialStockRequestView saved = commercialStockRequestFacade.createRequest(
                new CommercialStockRequestFacade.CreateRequestCommand(
                        null, commercial, StockActivityType.TONTINE, null,
                        note.length() > 500 ? note.substring(0, 497) + "..." : note,
                        null, null, lines));
        for (TontineDelivery delivery : deliveries) {
            StockTontineRequestDeliveryLink link = new StockTontineRequestDeliveryLink();
            link.setCommercialStockRequestId(saved.id());
            link.setDelivery(delivery);
            linkRepository.save(link);
        }
        return saved;
    }

    private boolean hasActiveStockRequest(Long deliveryId) {
        if (linkRepository.existsActiveForDelivery(deliveryId, ACTIVE_STATUSES)) {
            return true;
        }
        return linkRepository.findUnifiedRequestIdsByDeliveryId(deliveryId).stream()
                .map(commercialStockRequestFacade::getRequestById)
                .anyMatch(view -> view.status() == CommercialStockRequestStatus.CREATED
                        || view.status() == CommercialStockRequestStatus.VALIDATED
                        || view.status() == CommercialStockRequestStatus.PREPARED);
    }

    private List<PendingOrderStockPreviewDto.Group> toPreviewGroups(List<TontineDelivery> deliveries) {
        Map<String, List<TontineDelivery>> byCommercial = deliveries.stream()
                .filter(delivery -> StringUtils.hasText(delivery.getCommercialUsername()))
                .collect(Collectors.groupingBy(
                        delivery -> delivery.getCommercialUsername().trim(),
                        LinkedHashMap::new,
                        Collectors.toList()));

        List<PendingOrderStockPreviewDto.Group> groups = new ArrayList<>();
        for (Map.Entry<String, List<TontineDelivery>> entry : byCommercial.entrySet()) {
            List<Long> deliveryIds = new ArrayList<>();
            for (TontineDelivery delivery : entry.getValue()) {
                deliveryIds.add(delivery.getId());
            }
            deliveryIds.sort(Comparator.naturalOrder());
            List<PendingOrderStockPreviewDto.ArticleLine> articles = TontineStockRequestSlices.aggregate(entry.getValue())
                    .stream()
                    .map(slice -> PendingOrderStockPreviewDto.ArticleLine.builder()
                            .name(articleName(slice.article()))
                            .quantity(slice.quantity())
                            .salePackMode(slice.mode().name())
                            .packLabel(slice.label())
                            .packCount(slice.packCount())
                            .unitsPerPack(slice.unitsPerPack())
                            .packPrice(slice.packPrice())
                            .lineAmount(slice.lineAmount())
                            .build())
                    .toList();
            groups.add(PendingOrderStockPreviewDto.Group.builder()
                    .collector(entry.getKey())
                    .orderIds(deliveryIds)
                    .articles(articles)
                    .build());
        }
        groups.sort(Comparator.comparing(
                PendingOrderStockPreviewDto.Group::getCollector, String.CASE_INSENSITIVE_ORDER));
        return groups;
    }

    private void validateEligible(TontineDelivery delivery) {
        TontineMemberDeliveryStatus status = delivery.getTontineMember().getDeliveryStatus();
        if (status == null || !(status.isAwaitingValidation() || status == TontineMemberDeliveryStatus.VALIDATED)) {
            throw new CustomValidationException(
                    "Seules les livraisons en attente ou validées peuvent générer une demande de stock ("
                            + label(delivery) + ").");
        }
        if (!StringUtils.hasText(delivery.getCommercialUsername())) {
            throw new CustomValidationException(
                    "La livraison " + label(delivery) + " n'a pas de commercial associé.");
        }
        if (hasActiveStockRequest(delivery.getId())) {
            throw new CustomValidationException(
                    "La livraison " + label(delivery) + " est déjà liée à une demande de stock active.");
        }
    }

    private void assertCanRequestStock(User user) {
        boolean allowed = user != null && user.getPermissions() != null && user.getPermissions().stream()
                .anyMatch(permission -> UserPermissionConstant.ORDER_STOCK_REQUEST.equals(permission.getName()));
        if (!allowed) {
            throw new CustomValidationException(
                    "Vous n'êtes pas autorisé à créer une demande de stock depuis une commande.");
        }
    }

    private String label(TontineDelivery delivery) {
        return StringUtils.hasText(delivery.getReference())
                ? delivery.getReference().trim()
                : "LIV-" + delivery.getId();
    }

    private String articleName(Articles article) {
        if (article != null && StringUtils.hasText(article.getCommercialName())) {
            return article.getCommercialName().trim();
        }
        if (article != null && StringUtils.hasText(article.getName())) {
            return article.getName().trim();
        }
        return "Article";
    }
}
