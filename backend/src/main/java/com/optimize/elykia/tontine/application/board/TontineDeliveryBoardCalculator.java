package com.optimize.elykia.tontine.application.board;

import com.optimize.elykia.tontine.web.dto.board.TontineDeliveryBoardMemberDto;
import com.optimize.elykia.tontine.web.dto.board.TontineDeliveryBoardSummaryDto;
import com.optimize.elykia.tontine.web.dto.board.TontineDeliveryBoardSummaryDto.*;
import com.optimize.elykia.sale.domain.StockRequestStatus;
import com.optimize.elykia.tontine.domain.TontineMemberDeliveryStatus;

import java.text.Normalizer;
import java.time.DayOfWeek;
import java.time.LocalDate;
import java.time.temporal.ChronoUnit;
import java.util.*;
import java.util.function.Predicate;
import java.util.stream.Collectors;

/**
 * Calcul pur du board de pilotage des livraisons : étape de chaque membre, indicateurs, filtre et tri.
 * Aucun accès base : les lignes sont chargées par {@link TontineDeliveryBoardService}.
 */
public final class TontineDeliveryBoardCalculator {

    /** Au-delà, une marchandise sortie et non remise est signalée en retard. */
    public static final int STALE_DAYS = 7;
    static final int RHYTHM_DAYS = 12;
    static final int AVERAGE_DAYS = 6;
    static final int TOP_REQUESTS = 10;
    static final int TOP_ARTICLES = 8;

    private TontineDeliveryBoardCalculator() {
    }

    /** Membre rangé à son étape, avec ses demandes de sortie actives. */
    public record Classified(BoardMemberRow row,
                             TontineDeliveryBoardStage stage,
                             boolean direct,
                             List<BoardLinkRow> links,
                             BoardLinkRow lead) {

        double amount() {
            return stage == TontineDeliveryBoardStage.NO_ORDER
                    ? value(row.availableContribution())
                    : value(row.deliveryAmount());
        }

        boolean sortedOutOfStore() {
            return stage == TontineDeliveryBoardStage.WITH_COMMERCIAL
                    || (stage == TontineDeliveryBoardStage.DELIVERED && !direct);
        }
    }

    public static List<Classified> classify(List<BoardMemberRow> rows, List<BoardLinkRow> links) {
        Map<Long, List<BoardLinkRow>> byDelivery = links.stream()
                .filter(l -> l.deliveryId() != null)
                .collect(Collectors.groupingBy(BoardLinkRow::deliveryId));
        List<Classified> result = new ArrayList<>(rows.size());
        for (BoardMemberRow row : rows) {
            List<BoardLinkRow> own = row.deliveryId() == null
                    ? List.of()
                    : byDelivery.getOrDefault(row.deliveryId(), List.of());
            List<StockRequestStatus> statuses = own.stream().map(BoardLinkRow::requestStatus).toList();
            boolean delivered = row.deliveryStatus() == TontineMemberDeliveryStatus.DELIVERED;
            TontineDeliveryBoardStage stage =
                    TontineDeliveryBoardStage.classify(row.deliveryId() != null, delivered, statuses);
            boolean direct = TontineDeliveryBoardStage.isDirect(delivered, statuses);
            result.add(new Classified(row, stage, direct, own, leadOf(own)));
        }
        return result;
    }

    /** Demande la plus avancée : servie, puis validée, puis créée. */
    private static BoardLinkRow leadOf(List<BoardLinkRow> links) {
        return links.stream()
                .max(Comparator.comparingInt((BoardLinkRow l) -> rank(l.requestStatus()))
                        .thenComparing(l -> l.requestId() == null ? 0L : l.requestId()))
                .orElse(null);
    }

    private static int rank(StockRequestStatus status) {
        if (status == StockRequestStatus.DELIVERED) {
            return 3;
        }
        return status == StockRequestStatus.VALIDATED ? 2 : 1;
    }

    // ------------------------------------------------------------------ résumé

    public static TontineDeliveryBoardSummaryDto summarize(Integer year,
                                                           String sessionStatus,
                                                           String commercial,
                                                           List<String> localities,
                                                           List<Classified> members,
                                                           List<BoardItemRow> items,
                                                           LocalDate today) {
        return summarize(year, sessionStatus, commercial, localities, members, items, today,
                TOP_REQUESTS, TOP_ARTICLES);
    }

    /** Comme {@link #summarize}, avec des listes de demandes et d'articles plus longues (exports PDF). */
    public static TontineDeliveryBoardSummaryDto summarize(Integer year,
                                                           String sessionStatus,
                                                           String commercial,
                                                           List<String> localities,
                                                           List<Classified> members,
                                                           List<BoardItemRow> items,
                                                           LocalDate today,
                                                           int requestLimit,
                                                           int articleLimit) {
        long inRequest = 0;
        long ordersSorted = 0;
        long delivered = 0;
        long deliveredDirect = 0;
        double sortedOutAmount = 0;
        double inHandAmount = 0;
        double deliveredAmount = 0;
        double deliveredDirectAmount = 0;
        double sessionTotal = 0;
        double shareTotal = 0;
        double shareAcquired = 0;
        long orders = 0;
        long stale = 0;
        long toValidate;
        long withoutRequest = 0;
        long plannedToday = 0;

        Map<String, double[]> stageAcc = new LinkedHashMap<>();
        for (String key : List.of("NO_ORDER", "ORDERED", "REQUESTED", "WITH_COMMERCIAL", "DELIVERED", "DELIVERED_DIRECT")) {
            stageAcc.put(key, new double[3]);
        }

        for (Classified m : members) {
            double available = value(m.row().availableContribution());
            double share = value(m.row().societyShare());
            sessionTotal += available;
            shareTotal += share;

            String key = m.stage().name();
            if (m.stage() == TontineDeliveryBoardStage.DELIVERED && m.direct()) {
                key = "DELIVERED_DIRECT";
            }
            double[] acc = stageAcc.get(key);
            acc[0] += 1;
            acc[1] += m.amount();
            acc[2] += share;

            if (m.row().deliveryId() != null && !m.direct()) {
                orders++;
            }
            if (!m.links().isEmpty()) {
                inRequest++;
            }
            if (m.sortedOutOfStore()) {
                ordersSorted++;
                sortedOutAmount += value(m.row().deliveryAmount());
            }
            switch (m.stage()) {
                case WITH_COMMERCIAL -> {
                    inHandAmount += value(m.row().deliveryAmount());
                    if (daysWithCommercial(m, today) != null && daysWithCommercial(m, today) > STALE_DAYS) {
                        stale++;
                    }
                }
                case ORDERED -> withoutRequest++;
                case DELIVERED -> {
                    delivered++;
                    deliveredAmount += value(m.row().deliveryAmount());
                    shareAcquired += share;
                    if (m.direct()) {
                        deliveredDirect++;
                        deliveredDirectAmount += value(m.row().deliveryAmount());
                    }
                }
                default -> {
                }
            }
            if (m.stage() != TontineDeliveryBoardStage.DELIVERED
                    && m.row().plannedDeliveryDate() != null
                    && m.row().plannedDeliveryDate().equals(today)) {
                plannedToday++;
            }
        }

        Map<Long, BoardLinkRow> requestsById = new LinkedHashMap<>();
        Map<Long, Set<Long>> requestDeliveries = new HashMap<>();
        Map<Long, Double> requestAmounts = new HashMap<>();
        for (Classified m : members) {
            for (BoardLinkRow link : m.links()) {
                requestsById.putIfAbsent(link.requestId(), link);
                if (requestDeliveries.computeIfAbsent(link.requestId(), k -> new HashSet<>()).add(link.deliveryId())) {
                    requestAmounts.merge(link.requestId(), value(m.row().deliveryAmount()), Double::sum);
                }
            }
        }
        long requestsServed = requestsById.values().stream()
                .filter(r -> r.requestStatus() == StockRequestStatus.DELIVERED).count();
        toValidate = requestsById.values().stream()
                .filter(r -> r.requestStatus() == StockRequestStatus.CREATED).count();

        List<StageStat> stages = new ArrayList<>();
        stageAcc.forEach((key, acc) -> {
            boolean direct = key.equals("DELIVERED_DIRECT");
            stages.add(new StageStat(direct ? "DELIVERED" : key, (long) acc[0], acc[1], acc[2], direct));
        });

        List<RequestStat> requests = requestsById.values().stream()
                .sorted(Comparator.comparing(BoardLinkRow::requestId, Comparator.nullsLast(Comparator.reverseOrder())))
                .limit(requestLimit)
                .map(r -> new RequestStat(r.requestId(), r.requestReference(), r.requestStatus().name(),
                        r.requestCollector(), r.requestDate(),
                        requestDeliveries.getOrDefault(r.requestId(), Set.of()).size(),
                        requestAmounts.getOrDefault(r.requestId(), 0.0)))
                .toList();

        Totals totals = new Totals(members.size(), orders, inRequest, ordersSorted, requestsServed,
                sortedOutAmount, inHandAmount, delivered, deliveredDirect, deliveredAmount, deliveredDirectAmount,
                sessionTotal, shareTotal, shareAcquired);

        return new TontineDeliveryBoardSummaryDto(year, sessionStatus, commercial, localities, totals, stages,
                new Alerts(stale, toValidate, withoutRequest, plannedToday),
                commercialStats(members),
                requests, requestsById.size(),
                articleStats(members, items, articleLimit),
                rhythm(members, today));
    }

    private static List<CommercialStat> commercialStats(List<Classified> members) {
        Map<String, List<Classified>> byCommercial = members.stream()
                .collect(Collectors.groupingBy(m -> m.row().commercial() == null ? "—" : m.row().commercial(),
                        TreeMap::new, Collectors.toList()));
        List<CommercialStat> stats = new ArrayList<>();
        byCommercial.forEach((name, list) -> {
            long orders = list.stream().filter(m -> m.row().deliveryId() != null && !m.direct()).count();
            long inReq = list.stream().filter(m -> !m.links().isEmpty()).count();
            long sorted = list.stream().filter(Classified::sortedOutOfStore).count();
            long done = list.stream().filter(m -> m.stage() == TontineDeliveryBoardStage.DELIVERED).count();
            long direct = list.stream()
                    .filter(m -> m.stage() == TontineDeliveryBoardStage.DELIVERED && m.direct()).count();
            long inHand = list.stream().filter(m -> m.stage() == TontineDeliveryBoardStage.WITH_COMMERCIAL).count();
            double amount = list.stream().filter(m -> m.stage() == TontineDeliveryBoardStage.DELIVERED)
                    .mapToDouble(m -> value(m.row().deliveryAmount())).sum();
            double share = list.stream().filter(m -> m.stage() == TontineDeliveryBoardStage.DELIVERED)
                    .mapToDouble(m -> value(m.row().societyShare())).sum();
            double rate = list.isEmpty() ? 0 : Math.round(done * 1000.0 / list.size()) / 10.0;
            stats.add(new CommercialStat(name, list.size(), orders, inReq, sorted, done, direct, inHand,
                    amount, share, rate));
        });
        stats.sort(Comparator.comparingDouble(CommercialStat::deliveryRate).reversed()
                .thenComparing(CommercialStat::commercial));
        return stats;
    }

    private static List<ArticleStat> articleStats(List<Classified> members, List<BoardItemRow> items,
                                                  int limit) {
        Map<Long, Classified> byDelivery = new HashMap<>();
        for (Classified m : members) {
            if (m.row().deliveryId() != null) {
                byDelivery.put(m.row().deliveryId(), m);
            }
        }
        Map<String, long[]> acc = new HashMap<>();
        for (BoardItemRow item : items) {
            Classified m = byDelivery.get(item.deliveryId());
            if (m == null || !m.sortedOutOfStore() || item.quantity() == null) {
                continue;
            }
            long[] counts = acc.computeIfAbsent(item.articleName(), k -> new long[2]);
            counts[0] += item.quantity();
            if (m.stage() == TontineDeliveryBoardStage.DELIVERED) {
                counts[1] += item.quantity();
            }
        }
        return acc.entrySet().stream()
                .sorted(Map.Entry.<String, long[]>comparingByValue(Comparator.comparingLong(a -> -a[0]))
                        .thenComparing(Map.Entry.comparingByKey()))
                .limit(limit)
                .map(e -> new ArticleStat(e.getKey(), e.getValue()[0], e.getValue()[1]))
                .toList();
    }

    private static Rhythm rhythm(List<Classified> members, LocalDate today) {
        Map<LocalDate, Long> perDay = members.stream()
                .filter(m -> m.stage() == TontineDeliveryBoardStage.DELIVERED && m.row().deliveryDate() != null)
                .collect(Collectors.groupingBy(m -> m.row().deliveryDate().toLocalDate(), Collectors.counting()));
        List<DailyCount> days = new ArrayList<>();
        LocalDate cursor = today;
        while (days.size() < RHYTHM_DAYS) {
            if (isWorkingDay(cursor)) {
                days.add(new DailyCount(cursor, perDay.getOrDefault(cursor, 0L)));
            }
            cursor = cursor.minusDays(1);
        }
        Collections.reverse(days);
        double average = days.subList(days.size() - AVERAGE_DAYS, days.size()).stream()
                .mapToLong(DailyCount::delivered).average().orElse(0);
        long remaining = members.stream().filter(m -> m.stage() != TontineDeliveryBoardStage.DELIVERED).count();
        LocalDate end = null;
        if (average > 0 && remaining > 0) {
            end = addWorkingDays(today, (long) Math.ceil(remaining / average));
        }
        return new Rhythm(days, Math.round(average * 10) / 10.0, remaining, end);
    }

    static boolean isWorkingDay(LocalDate day) {
        return day.getDayOfWeek() != DayOfWeek.SUNDAY;
    }

    static LocalDate addWorkingDays(LocalDate from, long count) {
        LocalDate day = from;
        long left = count;
        while (left > 0) {
            day = day.plusDays(1);
            if (isWorkingDay(day)) {
                left--;
            }
        }
        return day;
    }

    // ------------------------------------------------------------------ liste

    /** Filtre d'étape : une étape, REMAINING (tous sauf livrés), DIRECT, DELIVERED ou ALL. */
    public static Predicate<Classified> stageFilter(String stage) {
        String value = stage == null || stage.isBlank() ? "REMAINING" : stage.trim().toUpperCase(Locale.ROOT);
        return switch (value) {
            case "ALL" -> m -> true;
            case "REMAINING" -> m -> m.stage() != TontineDeliveryBoardStage.DELIVERED;
            case "DIRECT" -> m -> m.stage() == TontineDeliveryBoardStage.DELIVERED && m.direct();
            default -> {
                TontineDeliveryBoardStage target = TontineDeliveryBoardStage.valueOf(value);
                yield m -> m.stage() == target;
            }
        };
    }

    public static Predicate<Classified> searchFilter(String search) {
        String needle = fold(search);
        if (needle.isEmpty()) {
            return m -> true;
        }
        return m -> {
            BoardMemberRow r = m.row();
            StringBuilder hay = new StringBuilder();
            hay.append(nz(r.firstname())).append(' ').append(nz(r.lastname())).append(' ')
                    .append(nz(r.lastname())).append(' ').append(nz(r.firstname())).append(' ')
                    .append(nz(r.phone())).append(' ').append(nz(r.clientCode())).append(' ')
                    .append(nz(r.deliveryReference()));
            m.links().forEach(l -> hay.append(' ').append(nz(l.requestReference())));
            return fold(hay.toString()).contains(needle);
        };
    }

    /**
     * Garde les membres dont la livraison est prévue dans l'intervalle (bornes incluses, l'une ou l'autre peut manquer).
     * Sans borne, tout passe ; avec une borne, un membre sans date prévue est écarté.
     */
    public static Predicate<Classified> plannedDateFilter(LocalDate from, LocalDate to) {
        if (from == null && to == null) {
            return m -> true;
        }
        return m -> {
            LocalDate planned = m.row().plannedDeliveryDate();
            return planned != null
                    && (from == null || !planned.isBefore(from))
                    && (to == null || !planned.isAfter(to));
        };
    }

    /** Tri quand un filtre de date prévue est actif : date prévue croissante, puis l'ordre habituel. */
    public static Comparator<Classified> plannedDateOrder(LocalDate today) {
        Comparator<LocalDate> plannedFirst = Comparator.nullsLast(Comparator.<LocalDate>naturalOrder());
        return Comparator.comparing((Classified m) -> m.row().plannedDeliveryDate(), plannedFirst)
                .thenComparing(memberOrder(today));
    }

    public static Comparator<Classified> memberOrder(LocalDate today) {
        Comparator<LocalDate> plannedFirst = Comparator.nullsLast(Comparator.<LocalDate>naturalOrder());
        Comparator<java.time.LocalDateTime> latestFirst =
                Comparator.nullsLast(Comparator.<java.time.LocalDateTime>reverseOrder());
        return Comparator
                .comparingInt((Classified m) -> priority(m.stage()))
                .thenComparingInt(m -> -Optional.ofNullable(daysWithCommercial(m, today)).orElse(-1))
                .thenComparing(m -> m.row().plannedDeliveryDate(), plannedFirst)
                .thenComparing(m -> m.row().deliveryDate(), latestFirst)
                .thenComparing(m -> fold(m.row().lastname()))
                .thenComparing(m -> fold(m.row().firstname()))
                .thenComparing(m -> m.row().memberId());
    }

    private static int priority(TontineDeliveryBoardStage stage) {
        return switch (stage) {
            case WITH_COMMERCIAL -> 0;
            case REQUESTED -> 1;
            case ORDERED -> 2;
            case NO_ORDER -> 3;
            case DELIVERED -> 4;
        };
    }

    public static TontineDeliveryBoardMemberDto toDto(Classified m, LocalDate today) {
        BoardMemberRow r = m.row();
        String name = ((r.lastname() == null ? "" : r.lastname()) + " "
                + (r.firstname() == null ? "" : r.firstname())).trim();
        return new TontineDeliveryBoardMemberDto(
                r.memberId(), r.clientId(), r.clientCode(), name, r.phone(), r.quarter(), r.commercial(),
                m.stage(), m.direct(), m.amount(), value(r.availableContribution()), value(r.societyShare()),
                r.plannedDeliveryDate(), m.stage() == TontineDeliveryBoardStage.DELIVERED ? r.deliveryDate() : null,
                r.deliveryReference(),
                m.lead() == null ? null : m.lead().requestReference(),
                m.lead() == null ? null : m.lead().requestStatus().name(),
                daysWithCommercial(m, today), r.packName());
    }

    /** Jours depuis la sortie du magasin, pour une marchandise chez le commercial. */
    static Integer daysWithCommercial(Classified m, LocalDate today) {
        if (m.stage() != TontineDeliveryBoardStage.WITH_COMMERCIAL || m.lead() == null
                || m.lead().requestDeliveryDate() == null) {
            return null;
        }
        return (int) Math.max(0, ChronoUnit.DAYS.between(m.lead().requestDeliveryDate(), today));
    }

    private static String nz(String text) {
        return text == null ? "" : text;
    }

    static double value(Double number) {
        return number == null ? 0.0 : number;
    }

    /** Minuscules sans accents, pour une recherche tolérante. */
    static String fold(String text) {
        if (text == null) {
            return "";
        }
        String decomposed = Normalizer.normalize(text, Normalizer.Form.NFD);
        return decomposed.replaceAll("\\p{M}+", "").toLowerCase(Locale.ROOT).replaceAll("\\s+", " ").trim();
    }
}
