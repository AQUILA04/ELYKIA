package com.optimize.elykia.inventory.application.document;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.common.entities.exception.ResourceNotFoundException;
import com.optimize.elykia.inventory.application.StockPeriodService;
import com.optimize.elykia.inventory.application.document.StockDocument.Card;
import com.optimize.elykia.inventory.application.document.StockDocument.Column;
import com.optimize.elykia.inventory.application.document.StockDocument.Section;
import com.optimize.elykia.inventory.application.document.StockDocument.Total;
import com.optimize.elykia.inventory.domain.Articles;
import com.optimize.elykia.inventory.domain.PurchaseOrder;
import com.optimize.elykia.inventory.domain.PurchaseOrderLine;
import com.optimize.elykia.inventory.domain.StockAdjustment;
import com.optimize.elykia.inventory.domain.StockAdjustmentLine;
import com.optimize.elykia.inventory.domain.StockCount;
import com.optimize.elykia.inventory.domain.StockCountLine;
import com.optimize.elykia.inventory.domain.StockCountStatus;
import com.optimize.elykia.inventory.domain.StockPeriod;
import com.optimize.elykia.inventory.domain.StockPeriodStatus;
import com.optimize.elykia.inventory.domain.StockReception;
import com.optimize.elykia.inventory.domain.StockReceptionItem;
import com.optimize.elykia.inventory.domain.StockValuationSnapshot;
import com.optimize.elykia.inventory.domain.Supplier;
import com.optimize.elykia.inventory.domain.WarehouseStockTransfer;
import com.optimize.elykia.inventory.domain.WarehouseStockTransferItem;
import com.optimize.elykia.inventory.infrastructure.persistence.ArticlesRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.PurchaseOrderRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.StockAdjustmentRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.StockCountLineRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.StockCountRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.StockPeriodRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.StockReasonCodeRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.StockReceptionRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.SupplierRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.StockValuationSnapshotRepository;
import com.optimize.elykia.inventory.infrastructure.persistence.WarehouseStockTransferRepository;
import com.optimize.elykia.organization.domain.Agency;
import com.optimize.elykia.organization.infrastructure.persistence.AgencyRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

import java.text.DecimalFormat;
import java.text.DecimalFormatSymbols;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneId;
import java.time.format.DateTimeFormatter;
import java.time.format.TextStyle;
import java.util.ArrayList;
import java.util.Collection;
import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;

/**
 * Construit les documents imprimables du stock magasin v2 (plan {@code stock_pdf_documents.plan.md}).
 * Lecture seule : rien n'est stocké, chaque document est recalculé depuis la base. Les prix ne
 * figurent que sur les documents de gestion ; la feuille de comptage n'imprime jamais la quantité système.
 */
@Service
@RequiredArgsConstructor
@Transactional(readOnly = true)
public class StockDocumentService {

    private static final Locale FR = Locale.FRANCE;
    private static final DateTimeFormatter DATE = DateTimeFormatter.ofPattern("dd/MM/yyyy");
    private static final DateTimeFormatter DATE_TIME = DateTimeFormatter.ofPattern("dd/MM/yyyy HH:mm");
    private static final String DASH = "—";

    private final PurchaseOrderRepository purchaseOrderRepository;
    private final StockAdjustmentRepository adjustmentRepository;
    private final StockReasonCodeRepository reasonCodeRepository;
    private final StockCountRepository countRepository;
    private final StockCountLineRepository countLineRepository;
    private final StockPeriodRepository periodRepository;
    private final StockValuationSnapshotRepository snapshotRepository;
    private final StockPeriodService periodService;
    private final WarehouseStockTransferRepository transferRepository;
    private final ArticlesRepository articlesRepository;
    private final AgencyRepository agencyRepository;
    private final StockReceptionRepository receptionRepository;
    private final SupplierRepository supplierRepository;

    // ---------------------------------------------------------------- Bon de réception

    /**
     * Bon de réception v2 : commandé, reçu, refusé, accepté, motifs et prix facturé.
     * Sans le droit de voir les prix d'achat, les colonnes de prix sont retirées.
     */
    public StockDocument reception(Long id, boolean withPrices) {
        StockReception r = receptionRepository.findByIdWithItems(id)
                .orElseThrow(() -> new ResourceNotFoundException("Réception introuvable : " + id));
        List<StockReceptionItem> items = r.getItems().stream()
                .sorted(java.util.Comparator.comparing(StockReceptionItem::getId,
                        java.util.Comparator.nullsLast(java.util.Comparator.naturalOrder())))
                .toList();
        Map<Long, Articles> articles = articles(items.stream().map(i -> i.getArticle().getId()).toList());
        Supplier supplier = r.getSupplierId() != null ? supplierRepository.findById(r.getSupplierId()).orElse(null) : null;
        String poRef = r.getPurchaseOrderId() != null
                ? purchaseOrderRepository.findById(r.getPurchaseOrderId()).map(PurchaseOrder::getReference).orElse(null)
                : null;

        List<List<String>> rows = new ArrayList<>();
        List<List<String>> remarks = new ArrayList<>();
        int i = 1;
        int received = 0;
        int refused = 0;
        int accepted = 0;
        double amount = 0;
        for (StockReceptionItem item : items) {
            Articles a = articles.get(item.getArticle().getId());
            String name = name(a, item.getArticle().getId());
            int rec = item.getQuantityReceived() != null ? item.getQuantityReceived() : nz(item.getQuantity());
            int ref = nz(item.getQuantityRejected());
            int acc = Math.max(0, rec - ref);
            double line = acc * (item.getUnitPrice() != null ? item.getUnitPrice() : 0.0);
            received += rec;
            refused += ref;
            accepted += acc;
            amount += line;
            List<String> row = new ArrayList<>(List.of(String.valueOf(i++), code(a), name, optQty(item.getQuantityOrdered()),
                    qty(rec), qty(ref), qty(acc)));
            if (withPrices) {
                row.add(money(item.getUnitPrice()));
                row.add(money(line));
            }
            rows.add(row);
            if (ref > 0) {
                remarks.add(List.of(name, "Refus de " + qty(ref), orDash(item.getRejectionReason())));
            }
            if (withPrices && item.getPriceComment() != null && !item.getPriceComment().isBlank()) {
                remarks.add(List.of(name, "Prix facturé", item.getPriceComment()));
            }
        }
        List<Column> columns = new ArrayList<>(List.of(Column.text("#"), Column.text("Code"), Column.text("Article"),
                Column.number("Commandé"), Column.number("Reçu"), Column.number("Refusé"), Column.number("Accepté")));
        if (withPrices) {
            columns.add(Column.number("Prix facturé"));
            columns.add(Column.number("Montant"));
        }
        List<Section> sections = new ArrayList<>();
        sections.add(new Section("Articles livrés", columns, rows, "Aucune ligne sur cette réception."));
        if (!remarks.isEmpty()) {
            sections.add(new Section("Refus et remarques",
                    List.of(Column.text("Article"), Column.text("Objet"), Column.text("Motif")), remarks, null));
        }
        String stage = r.getStatus().name().equals("PENDING") && r.getSubmittedAt() != null ? "SUBMITTED" : r.getStatus().name();
        return new StockDocument(
                "BR-" + r.getReference(),
                "Bon de réception fournisseur",
                r.getReference(),
                label(stage, RECEPTION_STATUS),
                List.of(
                        new Card("Fournisseur", supplier != null ? supplier.getName() : DASH, nonBlank(
                                poRef != null ? "Bon de commande " + poRef : "Réception sans bon de commande",
                                r.getDeliveryNoteNumber() != null ? "BL " + r.getDeliveryNoteNumber() : null,
                                r.getInvoiceNumber() != null ? "Facture " + r.getInvoiceNumber() : null)),
                        new Card("Livraison", agencyName(r.getAgencyId()), nonBlank("Reçue le " + date(r.getReceptionDate()))),
                        new Card("Réception", orDash(r.getReceivedBy()), nonBlank(
                                r.getSubmittedAt() != null ? "Soumise le " + dateTime(r.getSubmittedAt()) : null,
                                r.getValidatedBy() != null ? "Validée par " + r.getValidatedBy() + " le " + dateTime(r.getValidatedAt()) : null,
                                r.getRefusedBy() != null ? "Refusée par " + r.getRefusedBy() : null))),
                sections,
                List.of(new Total("Quantité reçue", qty(received)), new Total("Quantité refusée", qty(refused)),
                        new Total("Quantité acceptée", qty(accepted))),
                withPrices ? new Total("Montant accepté", money(amount) + " FCFA") : null,
                r.getRefusalReason() != null ? "Motif du refus : " + r.getRefusalReason() : null,
                List.of("Livré par (fournisseur)", "Reçu par", "Validé par"),
                now());
    }

    // ---------------------------------------------------------------- Bon de commande

    public StockDocument purchaseOrder(Long id) {
        PurchaseOrder po = purchaseOrderRepository.findByIdWithLines(id)
                .orElseThrow(() -> new ResourceNotFoundException("Bon de commande introuvable : " + id));
        Map<Long, Articles> articles = articles(po.getLines().stream().map(PurchaseOrderLine::getArticleId).toList());
        Supplier supplier = po.getSupplier();

        List<List<String>> rows = new ArrayList<>();
        int i = 1;
        int ordered = 0;
        int received = 0;
        for (PurchaseOrderLine l : po.getLines()) {
            int q = nz(l.getQuantityOrdered());
            int r = nz(l.getQuantityReceived());
            ordered += q;
            received += r;
            Articles a = articles.get(l.getArticleId());
            rows.add(List.of(String.valueOf(i++), code(a), name(a, l.getArticleId()), qty(q), qty(r), qty(Math.max(0, q - r)),
                    money(l.getUnitPrice()), money(l.getTotalPrice())));
        }
        double total = po.getTotalAmount() != null ? po.getTotalAmount()
                : po.getLines().stream().mapToDouble(l -> l.getTotalPrice() != null ? l.getTotalPrice() : 0.0).sum();

        return new StockDocument(
                "BC-" + po.getReference(),
                "Bon de commande fournisseur",
                po.getReference(),
                label(po.getStatus().name(), PO_STATUS),
                List.of(
                        new Card("Fournisseur", supplier != null ? supplier.getName() : DASH, nonBlank(
                                supplier != null ? supplier.getContactName() : null,
                                supplier != null ? supplier.getPhone() : null,
                                supplier != null ? supplier.getAddress() : null,
                                supplier != null && supplier.getPaymentTerms() != null ? "Paiement : " + supplier.getPaymentTerms() : null)),
                        new Card("Livraison", agencyName(po.getAgencyId()), nonBlank(
                                po.getExpectedDeliveryDate() != null ? "Prévue le " + date(po.getExpectedDeliveryDate()) : null)),
                        new Card("Commande", date(po.getOrderDate()), nonBlank(
                                "Établie par " + orDash(po.getCreatedBy()),
                                po.getApprovedBy() != null ? "Approuvée par " + po.getApprovedBy() + " le " + dateTime(po.getApprovedAt()) : null,
                                po.getSentAt() != null ? "Envoyée le " + dateTime(po.getSentAt()) : null))),
                List.of(new Section("Articles commandés",
                        List.of(Column.text("#"), Column.text("Code"), Column.text("Article"), Column.number("Commandé"),
                                Column.number("Reçu"), Column.number("Reliquat"), Column.number("Prix unitaire"), Column.number("Montant")),
                        rows, "Aucune ligne sur ce bon de commande.")),
                List.of(new Total("Quantité commandée", qty(ordered)), new Total("Quantité reçue", qty(received))),
                new Total("Total commande", money(total) + " FCFA"),
                po.getNotes(),
                List.of("Établi par", "Approuvé par", "Fournisseur (cachet)"),
                now());
    }

    // ---------------------------------------------------------------- Bon de transfert

    public StockDocument transfer(Long id) {
        WarehouseStockTransfer t = transferRepository.findByIdWithItems(id)
                .orElseThrow(() -> new ResourceNotFoundException("Transfert introuvable : " + id));
        Map<Long, Articles> articles = articles(t.getItems().stream().map(WarehouseStockTransferItem::getArticleId).toList());
        boolean received = t.getReceivedAt() != null;

        List<List<String>> rows = new ArrayList<>();
        List<List<String>> gaps = new ArrayList<>();
        int i = 1;
        int shipped = 0;
        int got = 0;
        for (WarehouseStockTransferItem item : t.getItems()) {
            Articles a = articles.get(item.getArticleId());
            String name = a != null ? a.getCommercialName() : orDash(item.getArticleName());
            int s = nz(item.getQuantityShipped());
            int r = nz(item.getQuantityReceived());
            shipped += s;
            got += r;
            rows.add(List.of(String.valueOf(i++), code(a), name, qty(nz(item.getQuantityRequested())), qty(s),
                    received ? qty(r) : "", received ? qty(nz(item.getDiscrepancyQuantity())) : ""));
            if (nz(item.getDiscrepancyQuantity()) != 0) {
                gaps.add(List.of(code(a), name, qty(nz(item.getDiscrepancyQuantity())), orDash(item.getDiscrepancyReason())));
            }
        }
        List<Section> sections = new ArrayList<>();
        sections.add(new Section("Articles transférés",
                List.of(Column.text("#"), Column.text("Code"), Column.text("Article"), Column.number("Demandé"),
                        Column.number("Expédié"), received ? Column.number("Reçu") : Column.handwritten("Reçu"),
                        received ? Column.number("Écart") : Column.handwritten("Écart")),
                rows, "Aucun article sur ce transfert."));
        if (!gaps.isEmpty()) {
            sections.add(new Section("Écarts à la réception (en litige, soumis à approbation)",
                    List.of(Column.text("Code"), Column.text("Article"), Column.number("Écart"), Column.text("Motif")),
                    gaps, null));
        }
        List<Total> totals = new ArrayList<>();
        totals.add(new Total("Quantité expédiée", qty(shipped)));
        if (received) {
            totals.add(new Total("Quantité reçue", qty(got)));
        }
        return new StockDocument(
                "TRF-" + t.getReference(),
                "Bon de transfert",
                t.getReference(),
                label(t.getStatus().name(), TRANSFER_STATUS),
                List.of(
                        new Card("Agence d'origine", agencyName(t.getSourceAgencyId()), nonBlank(
                                t.getShippedBy() != null ? "Expédié par " + t.getShippedBy() + " le " + dateTime(t.getShippedAt()) : null)),
                        new Card("Agence de destination", agencyName(t.getTargetAgencyId()), nonBlank(
                                received ? "Reçu par " + orDash(t.getReceivedBy()) + " le " + dateTime(t.getReceivedAt()) : "Réception à compter")),
                        new Card("Transfert", dateTime(t.getCreatedAt()), nonBlank(
                                "Créé par " + orDash(t.getCreatedBy()),
                                t.getValidatedBy() != null ? "Validé par " + t.getValidatedBy() : null))),
                sections,
                totals,
                null,
                t.getNote(),
                List.of("Expédié par", "Transporteur", "Reçu par"),
                now());
    }

    // ---------------------------------------------------------------- Bon d'ajustement

    public StockDocument adjustment(Long id) {
        StockAdjustment adj = adjustmentRepository.findByIdWithLines(id)
                .orElseThrow(() -> new ResourceNotFoundException("Ajustement introuvable : " + id));
        Map<Long, Articles> articles = articles(adj.getLines().stream().map(StockAdjustmentLine::getArticleId).toList());
        String reason = adj.getReasonCode() == null ? DASH : reasonCodeRepository.findByCode(adj.getReasonCode())
                .map(rc -> rc.getLabel()).orElse(adj.getReasonCode());

        List<List<String>> rows = new ArrayList<>();
        int i = 1;
        int in = 0;
        int out = 0;
        for (StockAdjustmentLine l : adj.getLines()) {
            int d = nz(l.getQuantityDelta());
            if (d > 0) {
                in += d;
            } else {
                out -= d;
            }
            Articles a = articles.get(l.getArticleId());
            rows.add(List.of(String.valueOf(i++), code(a), name(a, l.getArticleId()), signed(d), money(l.getUnitCost()),
                    money(l.getTotalCost()), orDash(l.getImputeUsername())));
        }
        double total = adj.getTotalValue() != null ? adj.getTotalValue() : 0.0;
        String notes = adj.getRejectionReason() != null
                ? join(adj.getNotes(), "Motif du refus : " + adj.getRejectionReason()) : adj.getNotes();
        return new StockDocument(
                "AJ-" + adj.getReference(),
                "Bon d'ajustement de stock",
                adj.getReference(),
                label(adj.getStatus().name(), ADJ_STATUS),
                List.of(
                        new Card("Agence", agencyName(adj.getAgencyId()), List.of()),
                        new Card("Motif", reason, nonBlank("Origine : " + label(adj.getOriginType().name(), ADJ_ORIGIN))),
                        new Card("Circuit", dateTime(adj.getCreatedAt()), nonBlank(
                                "Demandé par " + orDash(adj.getCreatedBy()),
                                adj.getApprovedBy() != null ? "Approuvé par " + adj.getApprovedBy() + " le " + dateTime(adj.getApprovedAt()) : null,
                                adj.getRejectedBy() != null ? "Refusé par " + adj.getRejectedBy() + " le " + dateTime(adj.getRejectedAt()) : null,
                                adj.getPostedAt() != null ? "Passé en stock le " + dateTime(adj.getPostedAt()) : null))),
                List.of(new Section("Lignes ajustées",
                        List.of(Column.text("#"), Column.text("Code"), Column.text("Article"), Column.number("Quantité"),
                                Column.number("Coût unitaire"), Column.number("Valeur"), Column.text("Imputé à")),
                        rows, "Aucune ligne sur cet ajustement.")),
                List.of(new Total("Entrées", qty(in)), new Total("Sorties", qty(out))),
                new Total("Valeur de l'ajustement", money(total) + " FCFA"),
                notes,
                List.of("Demandé par", "Approuvé par"),
                now());
    }

    // ---------------------------------------------------------------- Inventaire

    /** Feuille de comptage terrain : à l'aveugle, sans quantité système ni prix. */
    public StockDocument countSheet(Long id) {
        StockCount count = count(id);
        if (count.getStatus() == StockCountStatus.CANCELLED) {
            throw new CustomValidationException("Campagne annulée : pas de feuille de comptage.");
        }
        List<StockCountLine> lines = countLineRepository.findByStockCountIdOrderByBinLocationAscIdAsc(id);
        Map<Long, Articles> articles = articles(lines.stream().map(StockCountLine::getArticleId).toList());
        List<Column> columns = new ArrayList<>(List.of(Column.text("#"), Column.text("Rayon"), Column.text("Code"),
                Column.text("Article"), Column.handwritten("1er comptage")));
        if (Boolean.TRUE.equals(count.getSecondCountEnabled())) {
            columns.add(Column.handwritten("2e comptage"));
        }
        columns.add(new Column("Observations", false, true));
        List<List<String>> rows = new ArrayList<>();
        int i = 1;
        for (StockCountLine l : lines) {
            Articles a = articles.get(l.getArticleId());
            List<String> row = new ArrayList<>(List.of(String.valueOf(i++), orDash(l.getBinLocation()), code(a), name(a, l.getArticleId())));
            while (row.size() < columns.size()) {
                row.add("");
            }
            rows.add(row);
        }
        return new StockDocument(
                "COMPTAGE-" + count.getReference(),
                "Feuille de comptage",
                count.getReference(),
                label(count.getStatus().name(), COUNT_STATUS),
                countCards(count),
                List.of(new Section("Articles à compter — " + lines.size() + " ligne(s)", columns, rows,
                        "Aucun article dans le périmètre de la campagne.")),
                List.of(),
                null,
                "Comptez physiquement chaque article et inscrivez la quantité trouvée. "
                        + "La quantité attendue n'est volontairement pas imprimée.",
                List.of("Compté par", "Contrôlé par"),
                now());
    }

    /** Rapport d'inventaire : disponible à partir de la revue des écarts. */
    public StockDocument countReport(Long id) {
        StockCount count = count(id);
        if (count.getStatus() == StockCountStatus.PLANNED || count.getStatus() == StockCountStatus.COUNTING) {
            throw new CustomValidationException("Le rapport d'inventaire est disponible une fois le comptage terminé.");
        }
        List<StockCountLine> lines = countLineRepository.findByStockCountIdOrderByBinLocationAscIdAsc(id);
        Map<Long, Articles> articles = articles(lines.stream().map(StockCountLine::getArticleId).toList());
        List<List<String>> rows = new ArrayList<>();
        int exact = 0;
        double net = 0.0;
        double abs = 0.0;
        for (StockCountLine l : lines) {
            Articles a = articles.get(l.getArticleId());
            int gap = nz(l.getDiscrepancyQuantity());
            double val = l.getDiscrepancyValue() != null ? l.getDiscrepancyValue() : 0.0;
            if (gap == 0) {
                exact++;
            }
            net += val;
            abs += Math.abs(val);
            String decision = l.getDecision() == null ? (gap == 0 ? "Conforme" : DASH) : label(l.getDecision().name(), DECISION);
            if (l.getImputeUsername() != null) {
                decision = decision + " (" + l.getImputeUsername() + ")";
            }
            rows.add(List.of(orDash(l.getBinLocation()), code(a), name(a, l.getArticleId()), qty(nz(l.getSystemQuantity())),
                    optQty(l.getFirstCountQuantity()), optQty(l.getSecondCountQuantity()), optQty(l.getFinalQuantity()),
                    signed(gap), money(val), decision, orDash(l.getDecisionReason())));
        }
        double accuracy = lines.isEmpty() ? 100.0 : exact * 100.0 / lines.size();
        return new StockDocument(
                "INVENTAIRE-" + count.getReference(),
                "Rapport d'inventaire",
                count.getReference(),
                label(count.getStatus().name(), COUNT_STATUS),
                countCards(count),
                List.of(new Section("Résultat par article",
                        List.of(Column.text("Rayon"), Column.text("Code"), Column.text("Article"), Column.number("Système"),
                                Column.number("1er comptage"), Column.number("2e comptage"), Column.number("Retenu"),
                                Column.number("Écart"), Column.number("Valeur écart"), Column.text("Décision"), Column.text("Motif")),
                        rows, "Aucune ligne dans cette campagne.")),
                List.of(new Total("Lignes comptées", qty(lines.size())),
                        new Total("Lignes sans écart", qty(exact)),
                        new Total("Exactitude", new DecimalFormat("0.0", DecimalFormatSymbols.getInstance(FR)).format(accuracy) + " %"),
                        new Total("Écart absolu", money(abs) + " FCFA")),
                new Total("Écart net valorisé", money(net) + " FCFA"),
                count.getNotes(),
                List.of("Responsable du comptage", "Chef magasinier", "Approuvé par"),
                now());
    }

    // ---------------------------------------------------------------- Clôture mensuelle

    public StockDocument periodReport(Long id) {
        StockPeriod period = periodRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Période introuvable : " + id));
        if (period.getStatus() != StockPeriodStatus.CLOSED) {
            throw new CustomValidationException("Le rapport de clôture est disponible une fois la période close.");
        }
        List<StockValuationSnapshot> snaps = snapshotRepository.findByPeriodIdOrderByArticleIdAsc(id);
        Map<Long, Articles> articles = articles(snaps.stream().map(StockValuationSnapshot::getArticleId).toList());
        List<List<String>> rows = new ArrayList<>();
        int onHand = 0;
        double value = 0.0;
        for (StockValuationSnapshot s : snaps) {
            Articles a = articles.get(s.getArticleId());
            onHand += nz(s.getOnHandQuantity());
            value += s.getFifoValuation() != null ? s.getFifoValuation() : 0.0;
            rows.add(List.of(code(a), name(a, s.getArticleId()), qty(nz(s.getEntriesQuantity())), qty(nz(s.getReleasesQuantity())),
                    signed(nz(s.getAdjustmentsQuantity())), qty(nz(s.getOnHandQuantity())), qty(nz(s.getReservedQuantity())),
                    qty(nz(s.getInTransitQuantity())), money(s.getFifoValuation())));
        }
        List<List<String>> checks = periodService.getClosingChecklist(id).stream()
                .map(c -> List.of(String.valueOf(c.get("label")), Boolean.TRUE.equals(c.get("ok")) ? "Conforme" : "À justifier",
                        String.valueOf(c.get("blockingCount"))))
                .toList();
        String month = LocalDate.of(period.getPeriodYear(), period.getPeriodMonth(), 1).getMonth().getDisplayName(TextStyle.FULL, FR);
        String periodLabel = capitalize(month) + " " + period.getPeriodYear();
        String ref = String.format("%d-%02d", period.getPeriodYear(), period.getPeriodMonth());
        double total = period.getTotalValuation() != null && period.getTotalValuation() > 0 ? period.getTotalValuation() : value;
        return new StockDocument(
                "CLOTURE-" + ref + "-" + period.getAgencyId(),
                "Rapport de clôture du stock",
                ref,
                label(period.getStatus().name(), PERIOD_STATUS),
                List.of(
                        new Card("Agence", agencyName(period.getAgencyId()), List.of()),
                        new Card("Période", periodLabel, nonBlank(
                                period.getClosingStartedBy() != null ? "Clôture ouverte par " + period.getClosingStartedBy() : null)),
                        new Card("Clôture", dateTime(period.getClosedAt()), nonBlank(
                                "Clôturée par " + orDash(period.getClosedBy()),
                                period.getReopenedAt() != null ? "Rouverte le " + dateTime(period.getReopenedAt()) + " : " + orDash(period.getReopenReason()) : null))),
                List.of(
                        new Section("Liste de contrôle", List.of(Column.text("Contrôle"), Column.text("État"), Column.number("Éléments")),
                                checks, null),
                        new Section("Valorisation figée par article (FIFO)",
                                List.of(Column.text("Code"), Column.text("Article"), Column.number("Entrées"), Column.number("Sorties"),
                                        Column.number("Ajustements"), Column.number("En stock"), Column.number("Réservé"),
                                        Column.number("En transit"), Column.number("Valeur FIFO")),
                                rows, "Aucun article valorisé pour cette période.")),
                List.of(new Total("Articles valorisés", qty(snaps.size())), new Total("Quantité en stock", qty(onHand))),
                new Total("Valeur du stock", money(total) + " FCFA"),
                null,
                List.of("Chef magasinier", "Gestionnaire"),
                now());
    }

    // ---------------------------------------------------------------- Aides

    private StockCount count(Long id) {
        return countRepository.findById(id)
                .orElseThrow(() -> new ResourceNotFoundException("Campagne d'inventaire introuvable : " + id));
    }

    private List<Card> countCards(StockCount c) {
        return List.of(
                new Card("Agence", agencyName(c.getAgencyId()), nonBlank(c.getScopeDescription())),
                new Card("Campagne", label(c.getCountType().name(), COUNT_TYPE), nonBlank(
                        "Prévue le " + date(c.getPlannedDate()),
                        Boolean.TRUE.equals(c.getBlindCount()) ? "Comptage à l'aveugle" : null,
                        Boolean.TRUE.equals(c.getSecondCountEnabled()) ? "Second comptage hors tolérance" : null)),
                new Card("Circuit", c.getStartedAt() != null ? dateTime(c.getStartedAt()) : DASH, nonBlank(
                        c.getStartedBy() != null ? "Lancée par " + c.getStartedBy() : null,
                        c.getApprovedBy() != null ? "Approuvée par " + c.getApprovedBy() + " le " + dateTime(c.getApprovedAt()) : null,
                        c.getPostedAt() != null ? "Passée en stock le " + dateTime(c.getPostedAt()) : null)));
    }

    private Map<Long, Articles> articles(Collection<Long> ids) {
        Set<Long> distinct = new HashSet<>(ids);
        distinct.remove(null);
        return articlesRepository.findAllById(distinct).stream().collect(Collectors.toMap(Articles::getId, Function.identity()));
    }

    private String agencyName(Long agencyId) {
        if (agencyId == null) {
            return DASH;
        }
        return agencyRepository.findById(agencyId).map(Agency::getName).orElse("Agence #" + agencyId);
    }

    private static String code(Articles a) {
        return a != null && a.getCode() != null ? a.getCode() : DASH;
    }

    private static String name(Articles a, Long id) {
        return a != null ? a.getCommercialName() : "Article #" + id;
    }

    private static int nz(Integer v) {
        return v != null ? v : 0;
    }

    static String qty(int v) {
        return grouped(v);
    }

    private static String optQty(Integer v) {
        return v == null ? DASH : qty(v);
    }

    private static String signed(int v) {
        return v > 0 ? "+" + qty(v) : qty(v);
    }

    static String money(Double v) {
        return grouped(Math.round(v != null ? v : 0.0));
    }

    private static String grouped(long v) {
        DecimalFormatSymbols sym = DecimalFormatSymbols.getInstance(FR);
        sym.setGroupingSeparator(' ');
        return new DecimalFormat("#,##0", sym).format(v);
    }

    private static String date(LocalDate d) {
        return d != null ? d.format(DATE) : DASH;
    }

    private static String dateTime(LocalDateTime d) {
        return d != null ? d.format(DATE_TIME) : DASH;
    }

    private static String now() {
        return LocalDateTime.now(ZoneId.of("Africa/Lome")).format(DATE_TIME);
    }

    private static String orDash(String v) {
        return v == null || v.isBlank() ? DASH : v;
    }

    private static String join(String a, String b) {
        return a == null || a.isBlank() ? b : a + "\n" + b;
    }

    private static String capitalize(String s) {
        return s.isEmpty() ? s : Character.toUpperCase(s.charAt(0)) + s.substring(1);
    }

    private static List<String> nonBlank(String... values) {
        List<String> out = new ArrayList<>();
        for (String v : values) {
            if (v != null && !v.isBlank()) {
                out.add(v);
            }
        }
        return out;
    }

    private static String label(String code, Map<String, String> labels) {
        return Objects.requireNonNullElse(labels.get(code), code);
    }

    private static final Map<String, String> PO_STATUS = Map.of(
            "DRAFT", "Brouillon", "SUBMITTED", "Soumis", "APPROVED", "Approuvé", "SENT", "Envoyé au fournisseur",
            "PARTIALLY_RECEIVED", "Reçu partiellement", "RECEIVED", "Reçu", "CLOSED", "Soldé", "CANCELLED", "Annulé");
    private static final Map<String, String> RECEPTION_STATUS = Map.of(
            "PENDING", "En saisie", "SUBMITTED", "À valider", "VALIDATED", "Validée, entrée en stock",
            "REFUSED", "Refusée", "CANCELLED", "Annulée");
    private static final Map<String, String> TRANSFER_STATUS = Map.of(
            "CREATED", "Créé", "VALIDATED", "Validé", "SHIPPED", "Expédié, en transit", "RECEIVED", "Reçu",
            "RECEIVED_WITH_DISCREPANCY", "Reçu avec écart", "CANCELLED", "Annulé");
    private static final Map<String, String> ADJ_STATUS = Map.of(
            "DRAFT", "Brouillon", "SUBMITTED", "En attente d'approbation", "APPROVED", "Approuvé",
            "POSTED", "Passé en stock", "REJECTED", "Refusé");
    private static final Map<String, String> ADJ_ORIGIN = Map.of(
            "MANUAL", "saisie manuelle", "STOCK_COUNT", "inventaire", "TRANSFER", "écart de transfert", "RETURN", "retour");
    private static final Map<String, String> COUNT_STATUS = Map.of(
            "PLANNED", "Planifiée", "COUNTING", "En comptage", "REVIEW", "En revue des écarts", "APPROVED", "Approuvée",
            "POSTED", "Passée en stock", "CANCELLED", "Annulée");
    private static final Map<String, String> COUNT_TYPE = Map.of(
            "FULL", "Inventaire complet", "CYCLE", "Inventaire tournant", "SPOT", "Comptage ponctuel");
    private static final Map<String, String> DECISION = Map.of(
            "ACCEPT", "Accepté", "RECOUNT", "À recompter", "IMPUTE_STOREKEEPER", "Imputé au magasinier");
    private static final Map<String, String> PERIOD_STATUS = Map.of(
            "OPEN", "Ouverte", "CLOSING", "En clôture", "CLOSED", "Close");
}
