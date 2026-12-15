package com.optimize.elykia.core.service.tontine.allocation;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.elykia.core.dto.DeliveryItemDto;
import com.optimize.elykia.core.entity.article.ArticlePriceHistory;
import com.optimize.elykia.core.entity.article.ArticleSalePack;
import com.optimize.elykia.core.entity.article.Articles;
import com.optimize.elykia.core.entity.tontine.TontineStock;
import com.optimize.elykia.core.entity.tontine.TontineStockLayer;
import com.optimize.elykia.core.entity.tontine.TontineStockLayerSalePack;
import com.optimize.elykia.core.enumaration.SalePackMode;
import com.optimize.elykia.core.util.ArticlePackagingRules;
import com.optimize.elykia.core.repository.ArticlePriceHistoryRepository;
import com.optimize.elykia.core.repository.TontineStockLayerRepository;
import com.optimize.elykia.core.repository.TontineStockRepository;
import org.springframework.stereotype.Component;

import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.LocalDateTime;
import java.util.ArrayList;
import java.util.List;

/**
 * Le prix affiché sur le téléphone au moment de la commande est celui qui est enregistré.
 * Il n'est accepté que s'il correspond à un prix légitime du conditionnement choisi :
 * le catalogue actuel, un prix de vente unitaire figurant dans l'historique des 14 jours
 * précédant la date de la commande (prix d'avant ou d'après un changement), ou un prix
 * de lot du stock tontine du commercial pour l'année de la commande.
 * <p>
 * Quatorze jours, et non sept : le 11 décembre 2026, les prix de YADAH et Tradekey
 * changés le 2 décembre avaient neuf jours. Une fenêtre de sept jours les aurait refusés.
 */
@Component
public class TontineOrderPriceGuard {

    public static final int HISTORY_DAYS = 14;
    private static final double TOLERANCE = 0.02;

    private final ArticlePriceHistoryRepository priceHistoryRepository;
    private final TontineStockRepository tontineStockRepository;
    private final TontineStockLayerRepository layerRepository;

    public TontineOrderPriceGuard(ArticlePriceHistoryRepository priceHistoryRepository,
                                  TontineStockRepository tontineStockRepository,
                                  TontineStockLayerRepository layerRepository) {
        this.priceHistoryRepository = priceHistoryRepository;
        this.tontineStockRepository = tontineStockRepository;
        this.layerRepository = layerRepository;
    }

    public Accepted accept(Articles article, DeliveryItemDto line, LocalDateTime requestDate, String commercial) {
        return accept(article, line, requestDate, commercial, null);
    }

    /**
     * Comme {@link #accept(Articles, DeliveryItemDto, LocalDateTime, String)}, mais un prix déjà
     * enregistré sur la même ligne (même article, même conditionnement) est repris tel quel.
     * Le catalogue et l'écart sont quand même recalculés. Un prix modifié, ou une ligne nouvelle,
     * repasse par le contrôle complet.
     */
    public Accepted accept(Articles article, DeliveryItemDto line, LocalDateTime requestDate, String commercial,
                           Double storedUnitPrice) {
        if (line.getUnitPrice() == null || line.getUnitPrice() <= 0) {
            throw new CustomValidationException("Le prix de " + nameOf(article) + " doit être positif.");
        }
        SalePackMode mode = line.getSalePackMode() == null ? SalePackMode.UNIT : line.getSalePackMode();
        int perPack = perPack(article, mode, line.getUnitsPerPack());
        int quantity = physicalQuantity(line, mode, perPack);
        double phonePrice = round(line.getUnitPrice());
        double phoneLine = phoneLineAmount(line);
        Double catalog = catalogPrice(article, mode, perPack);
        if (storedUnitPrice != null && matches(round(storedUnitPrice), phonePrice)) {
            return priced(phonePrice, phoneLine, quantity, mode, perPack, catalog);
        }
        List<Double> allowed = new ArrayList<>();
        if (catalog != null) {
            allowed.add(catalog);
        }
        allowed.addAll(historyPrices(article, mode, requestDate));
        allowed.addAll(lotPrices(article, commercial, mode, perPack, requestDate));
        if (allowed.isEmpty()) {
            throw new CustomValidationException(
                    "Prix de vente indisponible pour " + nameOf(article) + " (" + label(mode, perPack) + ").");
        }
        boolean known = allowed.stream().anyMatch(price -> matches(price, phonePrice));
        if (!known) {
            throw new CustomValidationException(
                    "Le prix envoyé pour " + nameOf(article) + " (" + format(phonePrice) + " FCFA, "
                            + label(mode, perPack) + ") ne correspond pas au catalogue ("
                            + (catalog == null ? "aucun" : format(catalog) + " FCFA")
                            + "), à un prix des " + HISTORY_DAYS
                            + " jours précédant la commande, ni à un prix de lot tontine. La ligne est refusée.");
        }
        return priced(phonePrice, phoneLine, quantity, mode, perPack, catalog);
    }

    /**
     * Même article et même conditionnement (unité, gros, demi-gros, ou offre de même taille).
     * Sert à reconnaître une ligne déjà sur la commande lors d'une modification.
     */
    public static boolean sameStoredOffer(Long storedArticleId, SalePackMode storedMode, Integer storedUnitsPerPack,
                                          DeliveryItemDto line) {
        if (storedArticleId == null || line == null || line.getArticleId() == null
                || !storedArticleId.equals(line.getArticleId())) {
            return false;
        }
        SalePackMode sent = line.getSalePackMode() == null ? SalePackMode.UNIT : line.getSalePackMode();
        SalePackMode kept = storedMode == null ? SalePackMode.UNIT : storedMode;
        if (sent != kept) {
            return false;
        }
        if (sent == SalePackMode.UNIT) {
            return true;
        }
        if (storedUnitsPerPack == null || line.getUnitsPerPack() == null) {
            return true;
        }
        return storedUnitsPerPack.equals(line.getUnitsPerPack());
    }

    private static Accepted priced(double phonePrice, double phoneLine, int quantity, SalePackMode mode,
                                   int perPack, Double catalog) {
        Double gap = catalog == null ? null : round(catalog - phonePrice);
        if (gap != null && Math.abs(gap) < TOLERANCE) {
            gap = 0.0;
        }
        return new Accepted(phonePrice, phoneLine, quantity, mode, perPack, catalog, gap);
    }

    /** Montant de la ligne tel que le téléphone l'a additionné : prix affiché × nombre de colis (ou d'unités). */
    public static double phoneLineAmount(DeliveryItemDto line) {
        double price = line.getUnitPrice() == null ? 0.0 : line.getUnitPrice();
        SalePackMode mode = line.getSalePackMode() == null ? SalePackMode.UNIT : line.getSalePackMode();
        if (mode != SalePackMode.UNIT && line.getPackCount() != null && line.getPackCount() > 0) {
            return round(price * line.getPackCount());
        }
        int quantity = line.getQuantity() == null ? 0 : line.getQuantity();
        return round(price * quantity);
    }

    /**
     * Unités physiques. Pour un colis, c'est le nombre de packs fois la taille du catalogue,
     * pas la taille envoyée par le téléphone : un colis pair n'a pas de demi-gros saisi,
     * la moitié est calculée, et une taille vide ne doit pas devenir 1.
     */
    private static int physicalQuantity(DeliveryItemDto line, SalePackMode mode, int perPack) {
        if (mode == SalePackMode.UNIT) {
            return line.getQuantity() == null ? 0 : line.getQuantity();
        }
        int packs = line.getPackCount() == null ? 0 : line.getPackCount();
        if (packs > 0) {
            return packs * perPack;
        }
        int quantity = line.getQuantity() == null ? 0 : line.getQuantity();
        if (perPack > 1 && quantity > 0 && quantity % perPack == 0) {
            return quantity;
        }
        throw new CustomValidationException("Le nombre de packs est requis.");
    }

    private List<Double> historyPrices(Articles article, SalePackMode mode, LocalDateTime requestDate) {
        if (mode != SalePackMode.UNIT || article.getId() == null || priceHistoryRepository == null) {
            return List.of();
        }
        LocalDateTime at = requestDate != null ? requestDate : LocalDateTime.now();
        LocalDateTime from = at.minusDays(HISTORY_DAYS);
        LocalDateTime until = at.plusDays(1);
        List<Double> prices = new ArrayList<>();
        for (ArticlePriceHistory row : priceHistoryRepository.findByArticle_IdOrderByCreatedDateDesc(article.getId())) {
            LocalDateTime when = row.getCreatedDate();
            if (when == null || when.isBefore(from) || when.isAfter(until)) {
                continue;
            }
            addIfPositive(prices, row.getPreviousSellingPrice());
            addIfPositive(prices, row.getNewSellingPrice());
        }
        return prices;
    }

    private List<Double> lotPrices(Articles article, String commercial, SalePackMode mode, int perPack,
                                   LocalDateTime requestDate) {
        if (article.getId() == null || commercial == null || commercial.isBlank()
                || tontineStockRepository == null || layerRepository == null) {
            return List.of();
        }
        int year = requestDate != null ? requestDate.getYear() : java.time.LocalDate.now().getYear();
        TontineStock stock = tontineStockRepository
                .findByArticleIdAndCommercialAndYear(article.getId(), commercial, year)
                .orElse(null);
        if (stock == null || stock.getId() == null) {
            return List.of();
        }
        List<Double> prices = new ArrayList<>();
        for (TontineStockLayer layer : layerRepository.findByTontineStockIdOrderByIdAsc(stock.getId())) {
            addIfPositive(prices, priceOnLayer(layer, mode, perPack));
        }
        return prices;
    }

    private static Double priceOnLayer(TontineStockLayer layer, SalePackMode mode, int perPack) {
        return switch (mode) {
            case UNIT -> layer.getUnitSalePrice();
            case WHOLESALE -> layer.getWholesaleSalePrice();
            case HALF_WHOLESALE -> layer.getHalfWholesaleSalePrice();
            case CUSTOM -> layer.getSalePacks() == null ? null : layer.getSalePacks().stream()
                    .filter(pack -> pack.getQuantity() != null && pack.getQuantity() == perPack)
                    .map(TontineStockLayerSalePack::getSalePrice)
                    .findFirst()
                    .orElse(null);
        };
    }

    static Double catalogPrice(Articles article, SalePackMode mode, int perPack) {
        if (article == null) {
            return null;
        }
        Double price = switch (mode) {
            case UNIT -> article.getSellingPrice() > 0 ? article.getSellingPrice() : null;
            case WHOLESALE -> article.getWholesaleSalePrice();
            case HALF_WHOLESALE -> article.getHalfWholesaleSalePrice();
            case CUSTOM -> article.getSalePacks() == null ? null : article.getSalePacks().stream()
                    .filter(pack -> pack.getQuantity() != null && pack.getQuantity() == perPack)
                    .map(ArticleSalePack::getSalePrice)
                    .findFirst()
                    .orElse(null);
        };
        return price != null && price > 0 ? price : null;
    }

    private static int perPack(Articles article, SalePackMode mode, Integer requested) {
        return switch (mode) {
            case UNIT -> 1;
            case WHOLESALE -> {
                if (!ArticlePackagingRules.hasPackaging(article)) {
                    throw new CustomValidationException("Cet article n'a pas de colis.");
                }
                yield article.getUnitsPerPackage();
            }
            case HALF_WHOLESALE -> {
                Integer half = ArticlePackagingRules.halfUnits(article);
                if (half == null) {
                    throw new CustomValidationException("Cet article n'a pas de demi-gros.");
                }
                yield half;
            }
            case CUSTOM -> requested != null && requested >= 2 ? requested : 2;
        };
    }

    private static void addIfPositive(List<Double> prices, double value) {
        if (value > 0) {
            prices.add(value);
        }
    }

    private static void addIfPositive(List<Double> prices, Double value) {
        if (value != null && value > 0) {
            prices.add(value);
        }
    }

    private static boolean matches(double candidate, double phone) {
        return Math.abs(candidate - phone) < TOLERANCE;
    }

    private static String nameOf(Articles article) {
        if (article == null) {
            return "cet article";
        }
        String name = article.getCommercialName();
        return name != null && !name.isBlank() ? name : "cet article";
    }

    private static String label(SalePackMode mode, int perPack) {
        return switch (mode) {
            case UNIT -> "unité";
            case WHOLESALE -> "gros";
            case HALF_WHOLESALE -> "demi-gros";
            case CUSTOM -> "pack " + perPack;
        };
    }

    public static String format(double value) {
        return com.optimize.elykia.core.service.tontine.TontineDeliveryService.formatAmount(value);
    }

    private static double round(double value) {
        return BigDecimal.valueOf(value).setScale(2, RoundingMode.HALF_UP).doubleValue();
    }

    public record Accepted(double phoneUnitPrice, double phoneLineAmount, int quantity, SalePackMode mode,
                           int unitsPerPack, Double catalogPrice, Double catalogPriceGap) {
    }
}
