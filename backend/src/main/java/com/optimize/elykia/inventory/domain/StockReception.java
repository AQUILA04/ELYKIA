package com.optimize.elykia.inventory.domain;

import com.optimize.elykia.shared.fiscal.FiscalDated;
import com.optimize.elykia.shared.fiscal.FiscalDatedListener;
import com.optimize.common.entities.entity.Auditable;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.util.HashSet;
import java.util.Set;


@Entity
@Getter
@Setter
@NoArgsConstructor
@EntityListeners(FiscalDatedListener.class)
public class    StockReception extends Auditable<String> implements FiscalDated {
    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "agency_id")
    private Long agencyId;

    @Enumerated(EnumType.STRING)
    @Column(nullable = false)
    private ReceptionStatus status = ReceptionStatus.PENDING;

    @Column(unique = true)
    private String reference;

    private LocalDate receptionDate;

    private String receivedBy;

    @Column(columnDefinition = "double precision default 0")
    private Double totalAmount;

    private String validatedBy;

    private LocalDateTime validatedAt;

    private String refusedBy;

    private LocalDateTime refusedAt;

    private String refusalReason;

    private String cancelledBy;

    private LocalDateTime cancelledAt;

    /** Fournisseur (réception v2). */
    @Column(name = "supplier_id")
    private Long supplierId;

    /** Bon de commande d'origine, si la réception en découle. */
    @Column(name = "purchase_order_id")
    private Long purchaseOrderId;

    @Column(name = "delivery_note_number", length = 100)
    private String deliveryNoteNumber;

    @Column(name = "invoice_number", length = 100)
    private String invoiceNumber;

    /** Soumission par le magasinier : la réception attend la validation du responsable. */
    @Column(name = "submitted_at")
    private LocalDateTime submittedAt;

    @Column(name = "submitted_by", length = 100)
    private String submittedBy;

    @OneToMany(mappedBy = "stockReception", cascade = CascadeType.ALL, orphanRemoval = true)
    private Set<StockReceptionItem> items = new HashSet<>();

    public void addItem(StockReceptionItem item) {
        items.add(item);
        item.setStockReception(this);
    }

    public void removeItem(StockReceptionItem item) {
        items.remove(item);
        item.setStockReception(null);
    }

    @Override
    public java.time.LocalDate fiscalDate() {
        return receptionDate;
    }

    @Override
    public Long fiscalAgencyId() {
        return agencyId;
    }
}
