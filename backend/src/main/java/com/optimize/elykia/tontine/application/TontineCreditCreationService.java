package com.optimize.elykia.tontine.application;

import com.optimize.elykia.tontine.domain.TontineMoney;

import com.optimize.elykia.client.entity.Client;
import com.optimize.elykia.sale.application.TontineSaleService;
import com.optimize.elykia.sale.domain.Credit;
import com.optimize.elykia.sale.domain.CreditArticles;
import com.optimize.elykia.sale.domain.SaleLinePricing;
import com.optimize.elykia.tontine.domain.TontineDelivery;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.time.Clock;
import java.time.LocalDate;
import java.util.Set;
import java.util.stream.Collectors;

/**
 * Orchestrates creation of a settled {@link Credit} from a {@link TontineDelivery}, keeping the
 * dependency strictly unidirectional ({@code tontine -> sale}).
 *
 * <p>Lot 2 : consomme le stock continu du commercial (activité {@code TONTINE}) via
 * {@link CommercialStockTontineGateway} dans la même transaction, en reportant le coût d'achat FIFO réel
 * des couches consommées sur le crédit et ses lignes.
 */
@Service
public class TontineCreditCreationService {

    private final TontineSaleService tontineSaleService;
    private final TontineStockService tontineStockService;
    private CommercialStockTontineGateway commercialStockGateway;
    private Clock clock = Clock.systemDefaultZone();

    @Autowired
    public TontineCreditCreationService(
            TontineSaleService tontineSaleService,
            TontineStockService tontineStockService) {
        this.tontineSaleService = tontineSaleService;
        this.tontineStockService = tontineStockService;
    }

    @Autowired(required = false)
    public void setCommercialStockGateway(CommercialStockTontineGateway commercialStockGateway) {
        this.commercialStockGateway = commercialStockGateway;
    }

    @Autowired(required = false)
    public void setClock(Clock clock) {
        if (clock != null) {
            this.clock = clock;
        }
    }

    @Transactional
    public void createTontineCredit(TontineDelivery delivery) {
        LocalDate accountingDate = LocalDate.now(clock);
        Credit credit = buildFromDelivery(delivery, accountingDate);
        String resolvedCommercial = com.optimize.elykia.tontine.domain.TontineDeliveryCommercial.of(delivery);
        if (resolvedCommercial == null || resolvedCommercial.isBlank()) {
            resolvedCommercial = credit.getCommercialUsername();
        }
        final String commercial = resolvedCommercial;

        if (commercialStockGateway != null) {
            tontineSaleService.createTontineSale(
                    credit,
                    String.valueOf(delivery.getTontineMember().getClient().getId()),
                    () -> commercialStockGateway.assertAvailability(credit.getArticles(), commercial),
                    savedCredit -> {
                        double fifoCost = commercialStockGateway.consumeForDelivery(
                                savedCredit.getArticles(),
                                commercial,
                                savedCredit.getId(),
                                savedCredit.getReference(),
                                delivery,
                                accountingDate,
                                commercial);
                        savedCredit.setTotalPurchase(fifoCost);
                    });
            return;
        }

        // Repli uniquement pour les anciens tests unitaires construits sans CommercialStockTontineGateway.
        tontineSaleService.createTontineSale(
                credit,
                String.valueOf(delivery.getTontineMember().getClient().getId()),
                () -> tontineStockService.validateTontineStockAvailability(credit.getArticles(), credit.getCollector()),
                savedCredit -> tontineStockService.deductTontineStockForDelivery(
                        savedCredit.getArticles(),
                        savedCredit.getCollector(),
                        savedCredit.getId(),
                        savedCredit.getReference(),
                        delivery));
    }

    public static Credit buildFromDelivery(TontineDelivery delivery) {
        return buildFromDelivery(delivery, LocalDate.now(Clock.systemDefaultZone()));
    }

    public static Credit buildFromDelivery(TontineDelivery delivery, LocalDate accountingDate) {
        double totalPurchase = delivery.getItems().stream()
                .mapToDouble(item -> {
                    if (item.getSaleLine() != null && item.getSaleLine().getLinePurchaseAmount() != null
                            && item.getSaleLine().getLinePurchaseAmount() > 0) {
                        return item.getSaleLine().getLinePurchaseAmount();
                    }
                    return item.getQuantity() * item.getArticles().getPurchasePrice();
                })
                .sum();

        Set<CreditArticles> creditArticles = delivery.getItems().stream()
                .map(tontineDeliveryItem -> {
                    CreditArticles ca = new CreditArticles();
                    ca.setArticles(tontineDeliveryItem.getArticles());
                    ca.setQuantity(tontineDeliveryItem.getQuantity());
                    ca.setUnitPrice(TontineMoney.toDouble(tontineDeliveryItem.getUnitPrice()));
                    if (tontineDeliveryItem.getSaleLine() != null) {
                        SaleLinePricing source = tontineDeliveryItem.getSaleLine();
                        SaleLinePricing copy = new SaleLinePricing();
                        copy.setSalePackMode(source.getSalePackMode());
                        copy.setPackLabel(source.getPackLabel());
                        copy.setPackCount(source.getPackCount());
                        copy.setUnitsPerPack(source.getUnitsPerPack());
                        copy.setPackPrice(source.getPackPrice());
                        copy.setLineAmount(source.getLineAmount());
                        copy.setLinePurchaseAmount(source.getLinePurchaseAmount());
                        copy.setLineMargin(source.getLineMargin());
                        ca.setSaleLine(copy);
                    }
                    return ca;
                })
                .collect(Collectors.toSet());

        Client client = delivery.getTontineMember().getClient();
        String collector = com.optimize.elykia.tontine.domain.TontineDeliveryCommercial.of(delivery);
        if (collector == null || collector.isBlank()) {
            collector = client.getCollector();
        }
        return Credit.newTontineSale(
                client,
                collector,
                TontineMoney.toDouble(delivery.getTotalAmount()),
                totalPurchase,
                creditArticles,
                accountingDate);
    }
}
