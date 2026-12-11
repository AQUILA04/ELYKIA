package com.optimize.elykia.core.service.tontine.board;

import com.optimize.elykia.core.dto.tontine.board.TontineDeliveryBoardMemberDto;
import com.optimize.elykia.core.dto.tontine.board.TontineDeliveryBoardPdfDto;
import com.optimize.elykia.core.dto.tontine.board.TontineDeliveryBoardPdfDto.Block;
import com.optimize.elykia.core.dto.tontine.board.TontineDeliveryBoardPdfDto.Card;
import com.optimize.elykia.core.dto.tontine.board.TontineDeliveryBoardPdfDto.Column;
import com.optimize.elykia.core.dto.tontine.board.TontineDeliveryBoardSummaryDto;
import com.optimize.elykia.core.dto.tontine.board.TontineDeliveryBoardSummaryDto.*;
import com.optimize.elykia.core.service.report.PdfDocumentIdentity;
import com.optimize.elykia.core.service.report.PdfHtmlRenderer;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.util.StringUtils;
import org.thymeleaf.TemplateEngine;
import org.thymeleaf.context.Context;

import java.text.NumberFormat;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;

/**
 * PDF du board de pilotage des livraisons : une catégorie d'information par document
 * (synthèse, par commercial, demandes de sortie, marchandises, listes de membres par étape).
 * Les filtres commercial, localité et recherche du board s'appliquent aux exports.
 */
@Service
@RequiredArgsConstructor
public class TontineDeliveryBoardPdfService {

    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final String EMPTY = "—";

    private static final List<Column> MEMBER_COLUMNS = List.of(
            new Column("Membre", "l", 22), new Column("Téléphone", "l", 11), new Column("Localité", "l", 13),
            new Column("Commercial", "l", 10), new Column("Étape", "l", 14), new Column("Détail", "l", 18),
            new Column("Montant", "r", 12));

    private final TontineDeliveryBoardService boardService;
    private final TemplateEngine templateEngine;
    private final PdfHtmlRenderer pdfHtmlRenderer;

    public byte[] generate(TontineDeliveryBoardPdfSection section, Integer year, String commercial,
                           String locality, String search) {
        return generate(section, year, commercial, locality, search, null, null);
    }

    public byte[] generate(TontineDeliveryBoardPdfSection section, Integer year, String commercial,
                           String locality, String search, LocalDate plannedFrom, LocalDate plannedTo) {
        TontineDeliveryBoardPdfDto doc = buildDto(section, year, commercial, locality, search, plannedFrom, plannedTo);
        Context context = new Context();
        PdfDocumentIdentity.applyTo(context, doc.title());
        context.setVariable("doc", doc);
        String html = templateEngine.process("tontine-delivery-board", context);
        return pdfHtmlRenderer.htmlToPdf(html, PdfDocumentIdentity.footerLabel(doc.title()));
    }

    public String fileName(TontineDeliveryBoardPdfSection section, Integer year) {
        int resolved = year != null ? year : LocalDate.now().getYear();
        return "livraisons-tontine-" + resolved + "-" + section.fileSlug() + ".pdf";
    }

    TontineDeliveryBoardPdfDto buildDto(TontineDeliveryBoardPdfSection section, Integer year, String commercial,
                                        String locality, String search, LocalDate plannedFrom, LocalDate plannedTo) {
        TontineDeliveryBoardSummaryDto summary = boardService.fullSummary(year, commercial, locality);
        List<Card> cards = List.of(
                new Card("Session", "Tontine " + summary.year() + " · " + sessionLabel(summary.sessionStatus())),
                new Card("Filtres", filtersLabel(commercial, locality, section.isMemberList() ? search : null,
                        section.isMemberList() ? plannedFrom : null, section.isMemberList() ? plannedTo : null)),
                new Card("Généré le", LocalDateTime.now().format(DATE_TIME)));

        return switch (section) {
            case SUMMARY -> summaryDoc(section, summary, cards);
            case COMMERCIALS -> commercialsDoc(section, summary, cards);
            case REQUESTS -> requestsDoc(section, summary, cards);
            case ARTICLES -> articlesDoc(section, summary, cards);
            default -> membersDoc(section, summary, cards,
                    boardService.exportMembers(year, section.memberStage(), commercial, locality, search,
                            plannedFrom, plannedTo));
        };
    }

    // ------------------------------------------------------------------ synthèse

    private TontineDeliveryBoardPdfDto summaryDoc(TontineDeliveryBoardPdfSection section,
                                                  TontineDeliveryBoardSummaryDto s, List<Card> cards) {
        Totals t = s.totals();
        List<List<String>> indicators = List.of(
                List.of("Commandes en demande de sortie",
                        t.ordersInRequest() + " sur " + t.orders() + " commandes (" + percent(t.ordersInRequest(), t.orders()) + ")"),
                List.of("Marchandises sorties du magasin",
                        money(t.sortedOutAmount()) + " · " + t.ordersSortedOut() + " commandes · "
                                + t.requestsServed() + " demandes servies"),
                List.of("Marchandises encore chez les commerciaux", money(t.inHandAmount())),
                List.of("Montant livré sur le total de la session",
                        money(t.deliveredAmount()) + " sur " + money(t.sessionTotal())
                                + " (" + percent(t.deliveredAmount(), t.sessionTotal()) + ")"),
                List.of("Part société acquise (membres livrés)",
                        money(t.societyShareAcquired()) + " sur " + money(t.societyShareTotal())),
                List.of("Membres livrés",
                        t.membersDelivered() + " sur " + t.members() + " (" + percent(t.membersDelivered(), t.members()) + ")"),
                List.of("Livraisons directes (stock pré-demandé)",
                        t.membersDeliveredDirect() + " membres · " + money(t.deliveredDirectAmount())));

        List<List<String>> stages = new ArrayList<>();
        for (StageStat stage : s.stages()) {
            stages.add(List.of(stageLabel(stage.stage(), stage.direct()), String.valueOf(stage.count()),
                    amount(stage.amount()), amount(stage.societyShare())));
        }
        Alerts a = s.alerts();
        List<List<String>> alerts = List.of(
                List.of("Marchandise sortie depuis plus de " + TontineDeliveryBoardCalculator.STALE_DAYS
                        + " jours, non remise", String.valueOf(a.staleWithCommercial())),
                List.of("Demandes de sortie à valider", String.valueOf(a.requestsToValidate())),
                List.of("Commandes sans demande de sortie", String.valueOf(a.ordersWithoutRequest())),
                List.of("Livraisons prévues aujourd'hui", String.valueOf(a.plannedToday())));

        return new TontineDeliveryBoardPdfDto(section.title(), String.valueOf(s.year()), cards,
                "Montant livré / total de la session",
                money(t.deliveredAmount()) + " / " + money(t.sessionTotal()),
                List.of(
                        new Block("Indicateurs", null, List.of(new Column("Indicateur", "l", 45), new Column("Valeur", "l", 55)),
                                indicators, null, null),
                        new Block("Où en est chaque membre", t.members() + " membres, chacun à son étape la plus avancée",
                                List.of(new Column("Étape", "l", 40), new Column("Membres", "r", 15),
                                        new Column("Montant (FCFA)", "r", 25), new Column("Part société (FCFA)", "r", 20)),
                                stages, null, null),
                        new Block("À traiter", null, List.of(new Column("Point d'attention", "l", 80), new Column("Nombre", "r", 20)),
                                alerts, null, null)));
    }

    // ------------------------------------------------------------------ par commercial

    private TontineDeliveryBoardPdfDto commercialsDoc(TontineDeliveryBoardPdfSection section,
                                                      TontineDeliveryBoardSummaryDto s, List<Card> cards) {
        List<List<String>> rows = new ArrayList<>();
        long members = 0, orders = 0, inReq = 0, sorted = 0, delivered = 0, direct = 0, inHand = 0;
        double amount = 0, share = 0;
        for (CommercialStat c : s.commercials()) {
            rows.add(List.of(c.commercial(), String.valueOf(c.members()), String.valueOf(c.orders()),
                    String.valueOf(c.inRequest()), String.valueOf(c.sortedOut()), String.valueOf(c.delivered()),
                    String.valueOf(c.deliveredDirect()), String.valueOf(c.inHand()), amount(c.deliveredAmount()),
                    amount(c.societyShareAcquired()), c.deliveryRate() + " %"));
            members += c.members();
            orders += c.orders();
            inReq += c.inRequest();
            sorted += c.sortedOut();
            delivered += c.delivered();
            direct += c.deliveredDirect();
            inHand += c.inHand();
            amount += c.deliveredAmount();
            share += c.societyShareAcquired();
        }
        List<String> footer = List.of("Total", String.valueOf(members), String.valueOf(orders), String.valueOf(inReq),
                String.valueOf(sorted), String.valueOf(delivered), String.valueOf(direct), String.valueOf(inHand),
                amount(amount), amount(share), percent(delivered, members));
        List<Column> columns = List.of(new Column("Commercial", "l", 13), new Column("Membres", "r", 8),
                new Column("Commandés", "r", 9), new Column("En demande", "r", 9), new Column("Sortis", "r", 7),
                new Column("Livrés", "r", 7), new Column("Directes", "r", 8), new Column("En main", "r", 7),
                new Column("Montant livré", "r", 12), new Column("Part société", "r", 11), new Column("Taux", "r", 9));
        return new TontineDeliveryBoardPdfDto(section.title(), String.valueOf(s.year()), cards,
                s.commercials().size() + " commerciaux", percent(delivered, members) + " livrés",
                List.of(new Block("Avancement par commercial",
                        "Commandés et En demande excluent les livraisons directes",
                        columns, rows, footer, "Aucun membre pour ces filtres.")));
    }

    // ------------------------------------------------------------------ demandes de sortie

    private TontineDeliveryBoardPdfDto requestsDoc(TontineDeliveryBoardPdfSection section,
                                                   TontineDeliveryBoardSummaryDto s, List<Card> cards) {
        List<List<String>> rows = new ArrayList<>();
        double total = 0;
        long orders = 0;
        for (RequestStat r : s.requests()) {
            rows.add(List.of(text(r.reference()), r.requestDate() != null ? r.requestDate().format(DATE) : EMPTY,
                    text(r.commercial()), requestStatusLabel(r.status()), String.valueOf(r.orders()), amount(r.amount())));
            total += r.amount();
            orders += r.orders();
        }
        List<Column> columns = List.of(new Column("Référence", "l", 20), new Column("Date", "l", 13),
                new Column("Commercial", "l", 17), new Column("Statut", "l", 20),
                new Column("Commandes", "r", 14), new Column("Montant (FCFA)", "r", 16));
        return new TontineDeliveryBoardPdfDto(section.title(), String.valueOf(s.year()), cards,
                s.requestCount() + " demandes", money(total),
                List.of(new Block("Demandes de sortie", "Demandes actives liées à des commandes de la session",
                        columns, rows, List.of("Total", "", "", "", String.valueOf(orders), amount(total)),
                        "Aucune demande de sortie pour ces filtres.")));
    }

    // ------------------------------------------------------------------ articles

    private TontineDeliveryBoardPdfDto articlesDoc(TontineDeliveryBoardPdfSection section,
                                                   TontineDeliveryBoardSummaryDto s, List<Card> cards) {
        List<List<String>> rows = new ArrayList<>();
        long out = 0, delivered = 0;
        for (ArticleStat a : s.articles()) {
            rows.add(List.of(text(a.article()), String.valueOf(a.sortedOut()), String.valueOf(a.delivered()),
                    String.valueOf(a.sortedOut() - a.delivered())));
            out += a.sortedOut();
            delivered += a.delivered();
        }
        List<Column> columns = List.of(new Column("Article", "l", 52), new Column("Sorti du magasin", "r", 16),
                new Column("Remis aux membres", "r", 16), new Column("Encore en main", "r", 16));
        return new TontineDeliveryBoardPdfDto(section.title(), String.valueOf(s.year()), cards,
                "Marchandises encore en main", String.valueOf(out - delivered) + " unités",
                List.of(new Block("Marchandises sorties du magasin",
                        "Quantités des commandes dont la demande de sortie est servie",
                        columns, rows, List.of("Total", String.valueOf(out), String.valueOf(delivered),
                                String.valueOf(out - delivered)),
                        "Aucune marchandise sortie pour ces filtres.")));
    }

    // ------------------------------------------------------------------ listes de membres

    private TontineDeliveryBoardPdfDto membersDoc(TontineDeliveryBoardPdfSection section,
                                                  TontineDeliveryBoardSummaryDto s, List<Card> cards,
                                                  List<TontineDeliveryBoardMemberDto> members) {
        List<List<String>> rows = new ArrayList<>();
        double total = 0;
        for (TontineDeliveryBoardMemberDto m : members) {
            rows.add(List.of(text(m.clientName()), text(m.phone()), text(m.quarter()), text(m.commercial()),
                    stageLabel(m.stage().name(), m.direct()), detail(m), amount(m.amount())));
            total += m.amount();
        }
        String amountHint = section == TontineDeliveryBoardPdfSection.NO_ORDER
                ? "Montant = solde disponible" : "Montant = panier de la commande";
        return new TontineDeliveryBoardPdfDto(section.title(), String.valueOf(s.year()), cards,
                members.size() + " membre(s)", money(total),
                List.of(new Block(section.title(), amountHint, MEMBER_COLUMNS, rows,
                        List.of("Total", "", "", "", "", members.size() + " membre(s)", amount(total)),
                        "Aucun membre à cette étape pour ces filtres.")));
    }

    private static String detail(TontineDeliveryBoardMemberDto m) {
        return switch (m.stage()) {
            case NO_ORDER -> "Solde dispo. " + amount(m.availableContribution());
            case ORDERED -> m.plannedDeliveryDate() != null ? "Prévue le " + m.plannedDeliveryDate().format(DATE) : EMPTY;
            case REQUESTED -> text(m.requestReference()) + " (" + requestStatusLabel(m.requestStatus()) + ")";
            case WITH_COMMERCIAL -> text(m.requestReference())
                    + (m.daysWithCommercial() != null ? " · sorti il y a " + m.daysWithCommercial() + " j" : "");
            case DELIVERED -> (m.deliveryDate() != null ? "Livré le " + m.deliveryDate().format(DATE) : "Livré")
                    + " · part société " + amount(m.societyShare());
        };
    }

    // ------------------------------------------------------------------ libellés et formats

    static String stageLabel(String stage, boolean direct) {
        return switch (stage) {
            case "NO_ORDER" -> "Pas de commande";
            case "ORDERED" -> "Commandé, stock non demandé";
            case "REQUESTED" -> "Stock demandé";
            case "WITH_COMMERCIAL" -> "Chez le commercial";
            case "DELIVERED" -> direct ? "Livraison directe" : "Livré sur commande";
            default -> stage;
        };
    }

    static String requestStatusLabel(String status) {
        if (status == null) {
            return EMPTY;
        }
        return switch (status) {
            case "CREATED" -> "À valider";
            case "VALIDATED" -> "Validée";
            case "DELIVERED" -> "Sortie du magasin";
            default -> status;
        };
    }

    private static String sessionLabel(String status) {
        return switch (status == null ? "" : status) {
            case "ACTIVE" -> "ouverte";
            case "CLOSED" -> "clôturée";
            case "ENDED" -> "terminée";
            default -> EMPTY;
        };
    }

    private static String filtersLabel(String commercial, String locality, String search,
                                       LocalDate plannedFrom, LocalDate plannedTo) {
        List<String> parts = new ArrayList<>();
        parts.add(StringUtils.hasText(commercial) && !"all".equalsIgnoreCase(commercial.trim())
                ? commercial.trim() : "Tous les commerciaux");
        if (StringUtils.hasText(locality) && !"all".equalsIgnoreCase(locality.trim())) {
            parts.add(locality.trim());
        }
        if (StringUtils.hasText(search)) {
            parts.add("« " + search.trim() + " »");
        }
        if (plannedFrom != null && plannedTo != null && plannedFrom.equals(plannedTo)) {
            parts.add("Livraison prévue le " + plannedFrom.format(DATE));
        } else if (plannedFrom != null || plannedTo != null) {
            parts.add("Livraison prévue "
                    + (plannedFrom != null ? "du " + plannedFrom.format(DATE) + " " : "")
                    + (plannedTo != null ? "au " + plannedTo.format(DATE) : "").trim());
        }
        return String.join(" · ", parts).trim();
    }

    private static String percent(double part, double total) {
        return total <= 0 ? "0 %" : Math.round(part * 100.0 / total) + " %";
    }

    private static String money(double value) {
        return amount(value) + " FCFA";
    }

    private static String amount(double value) {
        NumberFormat format = NumberFormat.getNumberInstance(Locale.FRANCE);
        format.setMaximumFractionDigits(0);
        // Espace insécable étroit absent de la police Helvetica de iText : on le remplace.
        return format.format(Math.round(value)).replace(' ', ' ');
    }

    private static String text(String value) {
        return StringUtils.hasText(value) ? value.trim() : EMPTY;
    }
}
