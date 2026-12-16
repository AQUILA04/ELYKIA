package com.optimize.elykia.core.service.tontine.gap;

import java.time.LocalDate;
import java.util.ArrayList;
import java.util.Comparator;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;

/**
 * Manque de stock tontine pour une date de livraison (ou le jour « Non planifié »).
 *
 * <p>Total manque = max(0, besoin − max(0, disponible − promis aux dates antérieures)).
 * Le disponible est le stock déjà chez le commercial. Les demandes créées ou validées,
 * pas encore livrées, ne sont pas retirées de ce total : elles sont affichées à part.
 * La quantité d'une nouvelle demande est max(0, total manque − en attente − validées).
 * Le jour « Non planifié » passe en dernier : tout ce qui a une date lui est promis avant.
 * Une date réelle ne prend avant elle que les dates strictement antérieures.
 */
public final class TontineStockGapCalculator {

    public static final int MAX_ROWS = 2000;
    /** Une demande créée ou validée depuis au moins ce nombre de jours est mise en évidence. */
    public static final int STALE_OPEN_REQUEST_DAYS = 7;
    public static final Set<String> DEFAULT_STATUSES = Set.of("PENDING", "VALIDATED");

    private TontineStockGapCalculator() {
    }

    public record Slice(
            String commercial,
            long articleId,
            String articleName,
            String memberStatus,
            LocalDate planned,
            int quantity,
            boolean activeRequest) {
    }

    public record Transit(String commercial, long articleId, String requestStatus, int quantity) {
    }

    public record Stock(String commercial, long articleId, int available) {
    }

    public record Line(
            String commercial,
            long articleId,
            String articleName,
            int need,
            int available,
            int promisedBefore,
            int pending,
            int validated,
            int gap) {
    }

    public record Report(List<Line> lines, boolean truncated, int totalGap) {
    }

    public record Contribution(long deliveryId, long itemId, long articleId, int quantity, double unitPrice) {
    }

    public record SliceAllocation(long deliveryId, long itemId, int quantity, double lineAmount) {
    }

    public record Allocation(long articleId, int quantity, double unitPrice, double lineAmount, List<SliceAllocation> slices) {
    }

    /**
     * Le manque déjà calculé, relevé à la quantité des commandes sans demande de stock.
     * Une commande déjà liée ne compte pas une seconde fois : si le manque courant la couvre,
     * il reste tel quel.
     */
    public static int gapAtLeastUnlinked(int currentGap, int unlinkedQuantity) {
        return Math.max(Math.max(0, currentGap), Math.max(0, unlinkedQuantity));
    }

    /** Ce que le commercial n'a pas encore dans son stock. Les demandes pas livrées ne sont pas retirées. */
    public static int gap(int need, int available, int promisedBefore) {
        int free = Math.max(0, Math.max(0, available) - Math.max(0, promisedBefore));
        return Math.max(0, Math.max(0, need) - free);
    }

    /** Reste à mettre sur une nouvelle demande, une fois les demandes en attente et validées retirées. */
    /**
     * Écart entre les commandes encore ouvertes liées à la demande et la quantité de la demande.
     * Une commande agrandie après livraison reste visible : les parts supprimées avec les anciennes
     * lignes ne font pas disparaître le supplément.
     */
    public static int uncoveredAgainstRequest(int onLinkedOrders, int requested) {
        return Math.max(0, Math.max(0, onLinkedOrders) - Math.max(0, requested));
    }

    public static int requestable(int totalGap, int pending, int validated) {
        return Math.max(0, Math.max(0, totalGap) - Math.max(0, pending) - Math.max(0, validated));
    }

    public static boolean staleOpenRequest(int ageDays) {
        return ageDays >= STALE_OPEN_REQUEST_DAYS;
    }

    public static boolean countsAsPending(String requestStatus) {
        return "CREATED".equals(requestStatus);
    }

    public static boolean countsAsValidated(String requestStatus) {
        return "VALIDATED".equals(requestStatus);
    }

    public static Set<String> normalizeStatuses(String raw) {
        if (raw == null || raw.isBlank()) {
            return DEFAULT_STATUSES;
        }
        java.util.LinkedHashSet<String> out = new java.util.LinkedHashSet<>();
        for (String part : raw.split(",")) {
            String status = part.trim().toUpperCase(Locale.ROOT);
            if (!DEFAULT_STATUSES.contains(status)) {
                throw new IllegalArgumentException(
                        "Statut non pris en charge : " + part.trim() + ". Choisissez En attente, Validé, ou les deux.");
            }
            out.add(status);
        }
        if (out.isEmpty()) {
            throw new IllegalArgumentException("Choisissez au moins un statut : En attente ou Validé.");
        }
        return Set.copyOf(out);
    }

    /**
     * @param onlyWithoutActiveRequest besoin limité aux commandes sans demande active
     *                                 (alerte préventive). Le promis-avant reste global.
     */
    public static Report compute(List<Slice> orders, List<Stock> stocks, List<Transit> transits,
                                 LocalDate day, boolean unplanned, String commercial,
                                 Set<String> statuses, boolean onlyWithoutActiveRequest) {
        String wanted = blank(commercial);
        Set<String> filter = statuses == null || statuses.isEmpty() ? DEFAULT_STATUSES : statuses;
        Map<Key, Acc> need = new LinkedHashMap<>();
        Map<Key, Integer> promised = new HashMap<>();
        for (Slice slice : orders) {
            if (slice == null || slice.quantity <= 0 || blank(slice.commercial) == null) {
                continue;
            }
            if (wanted != null && !wanted.equals(slice.commercial)) {
                continue;
            }
            if (slice.memberStatus == null || !filter.contains(slice.memberStatus)) {
                continue;
            }
            Key key = new Key(slice.commercial, slice.articleId);
            boolean onTarget = unplanned ? slice.planned == null : day != null && day.equals(slice.planned);
            boolean before = slice.planned != null && (unplanned || (day != null && slice.planned.isBefore(day)));
            if (onTarget && (!onlyWithoutActiveRequest || !slice.activeRequest)) {
                need.computeIfAbsent(key, ignored -> new Acc()).add(slice.quantity, slice.articleName);
            }
            if (before) {
                promised.merge(key, slice.quantity, Integer::sum);
            }
        }
        Map<Key, Integer> onHand = new HashMap<>();
        for (Stock stock : stocks) {
            if (stock == null || blank(stock.commercial) == null) {
                continue;
            }
            if (wanted != null && !wanted.equals(stock.commercial)) {
                continue;
            }
            onHand.merge(new Key(stock.commercial, stock.articleId), Math.max(0, stock.available), Integer::sum);
        }
        Map<Key, Integer> pending = new HashMap<>();
        Map<Key, Integer> validated = new HashMap<>();
        for (Transit transit : transits) {
            if (transit == null || transit.quantity <= 0 || blank(transit.commercial) == null) {
                continue;
            }
            if (wanted != null && !wanted.equals(transit.commercial)) {
                continue;
            }
            Key key = new Key(transit.commercial, transit.articleId);
            if (countsAsPending(transit.requestStatus)) {
                pending.merge(key, transit.quantity, Integer::sum);
            } else if (countsAsValidated(transit.requestStatus)) {
                validated.merge(key, transit.quantity, Integer::sum);
            }
        }
        List<Line> lines = new ArrayList<>();
        int total = 0;
        for (Map.Entry<Key, Acc> entry : need.entrySet()) {
            Key key = entry.getKey();
            int needed = entry.getValue().quantity;
            int available = onHand.getOrDefault(key, 0);
            int before = promised.getOrDefault(key, 0);
            int waiting = pending.getOrDefault(key, 0);
            int checked = validated.getOrDefault(key, 0);
            int missing = gap(needed, available, before);
            total += missing;
            lines.add(new Line(key.commercial, key.articleId, entry.getValue().name,
                    needed, available, before, waiting, checked, missing));
        }
        lines.sort(Comparator.comparing(Line::commercial, Comparator.nullsLast(String::compareTo))
                .thenComparing(Line::articleName, Comparator.nullsLast(String::compareToIgnoreCase))
                .thenComparingLong(Line::articleId));
        boolean truncated = lines.size() > MAX_ROWS;
        if (truncated) {
            lines = new ArrayList<>(lines.subList(0, MAX_ROWS));
            total = lines.stream().mapToInt(Line::gap).sum();
        }
        return new Report(List.copyOf(lines), truncated, total);
    }

    /**
     * Assemble les agrégats SQL (une ligne par commercial et article). Même formule que {@link #compute}.
     */
    public static Report fromAggregates(List<Line> aggregated) {
        List<Line> lines = new ArrayList<>();
        if (aggregated != null) {
            for (Line line : aggregated) {
                if (line == null || line.need <= 0 || line.commercial == null || line.commercial.isBlank()) {
                    continue;
                }
                int missing = gap(line.need, line.available, line.promisedBefore);
                lines.add(new Line(line.commercial.trim(), line.articleId, line.articleName == null ? "" : line.articleName,
                        line.need, Math.max(0, line.available), Math.max(0, line.promisedBefore),
                        Math.max(0, line.pending), Math.max(0, line.validated), missing));
            }
        }
        lines.sort(Comparator.comparing(Line::commercial, Comparator.nullsLast(String::compareTo))
                .thenComparing(Line::articleName, Comparator.nullsLast(String::compareToIgnoreCase))
                .thenComparingLong(Line::articleId));
        boolean truncated = lines.size() > MAX_ROWS;
        if (truncated) {
            lines = new ArrayList<>(lines.subList(0, MAX_ROWS));
        }
        int total = lines.stream().mapToInt(Line::gap).sum();
        return new Report(List.copyOf(lines), truncated, total);
    }

    /**
     * Répartit le manque sur les lignes de commande, dans l'ordre fourni, sans dépasser la ligne.
     * Retourne moins que le manque si les lignes ne le couvrent pas : l'appelant doit refuser.
     */
    public static List<Allocation> allocate(Map<Long, Integer> gapByArticle, List<Contribution> lines) {
        Map<Long, Integer> left = new HashMap<>();
        if (gapByArticle != null) {
            gapByArticle.forEach((article, qty) -> {
                if (article != null && qty != null && qty > 0) {
                    left.put(article, qty);
                }
            });
        }
        Map<Long, MutableAllocation> built = new LinkedHashMap<>();
        if (lines != null) {
            for (Contribution line : lines) {
                if (line == null || line.quantity <= 0) {
                    continue;
                }
                int remaining = left.getOrDefault(line.articleId, 0);
                if (remaining <= 0) {
                    continue;
                }
                int take = Math.min(remaining, line.quantity);
                left.put(line.articleId, remaining - take);
                double amount = line.unitPrice * take;
                built.computeIfAbsent(line.articleId, MutableAllocation::new)
                        .add(line.deliveryId, line.itemId, take, amount);
            }
        }
        List<Allocation> result = new ArrayList<>();
        for (MutableAllocation allocation : built.values()) {
            result.add(allocation.freeze());
        }
        return result;
    }

    /**
     * Répartit le stock libre du jour sur les lignes dans l'ordre reçu.
     * Les demandes pas encore livrées ne couvrent pas le membre : le total manque non plus.
     * L'ordre est celui des commandes (identifiant croissant).
     */
    public static List<MemberShare> attributeShortage(int available, int promisedBefore,
                                                      List<MemberLine> linesInOrder) {
        int cover = Math.max(0, Math.max(0, available) - Math.max(0, promisedBefore));
        List<MemberShare> shares = new ArrayList<>();
        if (linesInOrder == null) {
            return shares;
        }
        for (MemberLine line : linesInOrder) {
            if (line == null || line.quantity() <= 0) {
                continue;
            }
            int taken = Math.min(cover, line.quantity());
            cover -= taken;
            int uncovered = line.quantity() - taken;
            if (uncovered > 0) {
                shares.add(new MemberShare(line, uncovered));
            }
        }
        return shares;
    }

    public record MemberLine(
            long deliveryId,
            long itemId,
            String reference,
            long memberId,
            String memberName,
            String commercial,
            String status,
            java.time.LocalDate planned,
            int quantity) {
    }

    public record MemberShare(MemberLine line, int uncovered) {
    }

    /**
     * Couvre les lignes dans l'ordre reçu avec le stock magasin de chaque article.
     * Une commande est retenue dès qu'il reste une quantité non couverte sur au moins un article.
     */
    public static List<ShortOrder> warehouseShortOrders(Map<Long, Integer> warehouse, List<OrderArticleLine> lines) {
        Map<Long, Integer> left = new HashMap<>();
        if (warehouse != null) {
            warehouse.forEach((id, qty) -> {
                if (id != null) {
                    left.put(id, Math.max(0, qty == null ? 0 : qty));
                }
            });
        }
        Map<Long, MutableShortOrder> orders = new LinkedHashMap<>();
        if (lines != null) {
            for (OrderArticleLine line : lines) {
                if (line == null || line.quantity() <= 0) {
                    continue;
                }
                int stock = left.getOrDefault(line.articleId(), 0);
                int taken = Math.min(stock, line.quantity());
                left.put(line.articleId(), stock - taken);
                int missing = line.quantity() - taken;
                if (missing <= 0) {
                    continue;
                }
                orders.computeIfAbsent(line.deliveryId(), id -> new MutableShortOrder(line)).add(line, missing);
            }
        }
        List<ShortOrder> result = new ArrayList<>();
        for (MutableShortOrder order : orders.values()) {
            result.add(order.freeze());
        }
        return result;
    }

    public record OrderArticleLine(
            long deliveryId,
            long itemId,
            long articleId,
            String articleName,
            String reference,
            long memberId,
            String memberName,
            String commercial,
            String status,
            java.time.LocalDate planned,
            int quantity) {
    }

    public record ShortArticle(long articleId, String name, int ordered, int missing) {
    }

    public record ShortOrder(
            long deliveryId,
            String reference,
            long memberId,
            String memberName,
            String commercial,
            String status,
            java.time.LocalDate planned,
            int missingArticleCount,
            List<ShortArticle> articles) {
    }

    private static final class MutableShortOrder {
        private final long deliveryId;
        private final String reference;
        private final long memberId;
        private final String memberName;
        private final String commercial;
        private final String status;
        private final java.time.LocalDate planned;
        private final List<ShortArticle> articles = new ArrayList<>();

        private MutableShortOrder(OrderArticleLine line) {
            this.deliveryId = line.deliveryId();
            this.reference = line.reference();
            this.memberId = line.memberId();
            this.memberName = line.memberName();
            this.commercial = line.commercial();
            this.status = line.status();
            this.planned = line.planned();
        }

        private void add(OrderArticleLine line, int missing) {
            articles.add(new ShortArticle(line.articleId(), line.articleName(), line.quantity(), missing));
        }

        private ShortOrder freeze() {
            return new ShortOrder(deliveryId, reference, memberId, memberName, commercial, status, planned,
                    articles.size(), List.copyOf(articles));
        }
    }

    /**
     * Jour sans date : toutes les commandes ouvertes. Sans demande de stock, chaque article
     * est un manque. Avec une demande, on garde le manque magasin, même s'il est nul.
     */
    public static List<ShortOrder> unplannedOrders(List<ShortOrder> warehouseShort, List<OrderArticleLine> lines,
                                                    Set<Long> withActiveRequest) {
        Map<Long, ShortOrder> shortByDelivery = new LinkedHashMap<>();
        if (warehouseShort != null) {
            for (ShortOrder order : warehouseShort) {
                shortByDelivery.put(order.deliveryId(), order);
            }
        }
        Map<Long, List<OrderArticleLine>> byDelivery = new LinkedHashMap<>();
        if (lines != null) {
            for (OrderArticleLine line : lines) {
                if (line != null && line.quantity() > 0) {
                    byDelivery.computeIfAbsent(line.deliveryId(), id -> new ArrayList<>()).add(line);
                }
            }
        }
        Set<Long> linked = withActiveRequest == null ? Set.of() : withActiveRequest;
        List<ShortOrder> result = new ArrayList<>();
        for (List<OrderArticleLine> group : byDelivery.values()) {
            OrderArticleLine first = group.get(0);
            if (!linked.contains(first.deliveryId())) {
                result.add(asOrder(first, group, true));
            } else if (shortByDelivery.containsKey(first.deliveryId())) {
                result.add(shortByDelivery.get(first.deliveryId()));
            } else {
                result.add(asOrder(first, List.of(), false));
            }
        }
        return result;
    }

    private static ShortOrder asOrder(OrderArticleLine first, List<OrderArticleLine> group, boolean allMissing) {
        List<ShortArticle> articles = new ArrayList<>();
        if (allMissing) {
            for (OrderArticleLine line : group) {
                articles.add(new ShortArticle(line.articleId(), line.articleName(), line.quantity(), line.quantity()));
            }
        }
        return new ShortOrder(first.deliveryId(), first.reference(), first.memberId(), first.memberName(),
                first.commercial(), first.status(), first.planned(), articles.size(), List.copyOf(articles));
    }

    public static int warehouseShortage(int toShip, int warehouseAvailable) {
        return Math.max(0, Math.max(0, toShip) - Math.max(0, warehouseAvailable));
    }

    private static String blank(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    private record Key(String commercial, long articleId) {
    }

    private static final class Acc {
        private int quantity;
        private String name = "";

        private void add(int qty, String articleName) {
            this.quantity += qty;
            if ((name == null || name.isBlank()) && articleName != null && !articleName.isBlank()) {
                name = articleName.trim();
            }
        }
    }

    private static final class MutableAllocation {
        private final long articleId;
        private int quantity;
        private double amount;
        private final List<SliceAllocation> slices = new ArrayList<>();

        private MutableAllocation(long articleId) {
            this.articleId = articleId;
        }

        private void add(long deliveryId, long itemId, int take, double lineAmount) {
            quantity += take;
            amount += lineAmount;
            slices.add(new SliceAllocation(deliveryId, itemId, take, lineAmount));
        }

        private Allocation freeze() {
            double unit = quantity == 0 ? 0d : amount / quantity;
            return new Allocation(articleId, quantity, unit, amount, List.copyOf(slices));
        }
    }
}
