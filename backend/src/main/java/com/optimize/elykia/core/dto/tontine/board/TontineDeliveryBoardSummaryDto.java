package com.optimize.elykia.core.dto.tontine.board;

import java.time.LocalDate;
import java.util.List;

/** Indicateurs du board de pilotage des livraisons tontine. */
public record TontineDeliveryBoardSummaryDto(
        Integer year,
        String sessionStatus,
        /** Commercial filtré, null pour tous. */
        String commercial,
        /** Localités (quartiers) des membres, pour le filtre. */
        List<String> localities,
        Totals totals,
        List<StageStat> stages,
        Alerts alerts,
        List<CommercialStat> commercials,
        List<RequestStat> requests,
        long requestCount,
        List<ArticleStat> articles,
        Rhythm rhythm) {

    public record Totals(
            long members,
            /** Commandes hors livraisons directes. */
            long orders,
            /** Commandes reprises dans une demande de sortie (validée ou non, servie ou non). */
            long ordersInRequest,
            /** Commandes dont la marchandise est sortie du magasin. */
            long ordersSortedOut,
            long requestsServed,
            double sortedOutAmount,
            /** Marchandise sortie du magasin et pas encore remise aux membres. */
            double inHandAmount,
            long membersDelivered,
            long membersDeliveredDirect,
            double deliveredAmount,
            double deliveredDirectAmount,
            /** Somme des soldes disponibles de la session (après part société). */
            double sessionTotal,
            double societyShareTotal,
            double societyShareAcquired) {
    }

    public record StageStat(String stage, long count, double amount, double societyShare, boolean direct) {
    }

    public record Alerts(
            long staleWithCommercial,
            long requestsToValidate,
            long ordersWithoutRequest,
            long plannedToday) {
    }

    public record CommercialStat(
            String commercial,
            long members,
            long orders,
            long inRequest,
            long sortedOut,
            long delivered,
            long deliveredDirect,
            long inHand,
            double deliveredAmount,
            double societyShareAcquired,
            /** Part des membres livrés, de 0 à 100. */
            double deliveryRate) {
    }

    public record RequestStat(
            Long id,
            String reference,
            String status,
            String commercial,
            LocalDate requestDate,
            long orders,
            double amount) {
    }

    public record ArticleStat(String article, long sortedOut, long delivered) {
    }

    public record Rhythm(
            List<DailyCount> days,
            double averagePerDay,
            long remaining,
            /** Fin estimée au rythme actuel (lundi à samedi), null sans rythme. */
            LocalDate estimatedEnd) {
    }

    public record DailyCount(LocalDate day, long delivered) {
    }
}
