package com.optimize.elykia.inventory.domain;

import com.optimize.common.entities.exception.CustomValidationException;
import jakarta.persistence.*;
import lombok.Getter;
import lombok.NoArgsConstructor;
import lombok.Setter;

import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

@Entity
@Table(name = "purchase_order")
@Getter
@Setter
@NoArgsConstructor
public class PurchaseOrder {

    @Id
    @GeneratedValue(strategy = GenerationType.IDENTITY)
    private Long id;

    @Column(name = "reference", nullable = false, unique = true, length = 60)
    private String reference;

    @Column(name = "agency_id", nullable = false)
    private Long agencyId;

    @ManyToOne(fetch = FetchType.LAZY)
    @JoinColumn(name = "supplier_id", nullable = false)
    private Supplier supplier;

    @Enumerated(EnumType.STRING)
    @Column(name = "status", nullable = false, length = 30)
    private PurchaseOrderStatus status = PurchaseOrderStatus.DRAFT;

    @Column(name = "order_date", nullable = false)
    private LocalDate orderDate = LocalDate.now(ZoneOffset.UTC);

    @Column(name = "expected_delivery_date")
    private LocalDate expectedDeliveryDate;

    @Column(name = "total_amount", nullable = false)
    private Double totalAmount = 0.0;

    @Column(name = "notes", length = 1000)
    private String notes;

    @Column(name = "created_by", length = 100)
    private String createdBy;

    @Column(name = "created_at", nullable = false, updatable = false)
    private LocalDateTime createdAt = LocalDateTime.now(ZoneOffset.UTC);

    @Column(name = "submitted_at")
    private LocalDateTime submittedAt;

    @Column(name = "submitted_by", length = 100)
    private String submittedBy;

    @Column(name = "approved_at")
    private LocalDateTime approvedAt;

    @Column(name = "approved_by", length = 100)
    private String approvedBy;

    @Column(name = "sent_at")
    private LocalDateTime sentAt;

    @Column(name = "sent_by", length = 100)
    private String sentBy;

    @Column(name = "closed_at")
    private LocalDateTime closedAt;

    @Column(name = "closed_by", length = 100)
    private String closedBy;

    @Column(name = "cancelled_at")
    private LocalDateTime cancelledAt;

    @Column(name = "cancelled_by", length = 100)
    private String cancelledBy;

    @Column(name = "updated_at", nullable = false)
    private LocalDateTime updatedAt = LocalDateTime.now(ZoneOffset.UTC);

    @OneToMany(mappedBy = "purchaseOrder", cascade = CascadeType.ALL, orphanRemoval = true)
    private List<PurchaseOrderLine> lines = new ArrayList<>();

    public void addLine(PurchaseOrderLine line) {
        line.setPurchaseOrder(this);
        this.lines.add(line);
        recalculateTotal();
    }

    public void recalculateTotal() {
        this.totalAmount = this.lines.stream()
                .mapToDouble(l -> l.getTotalPrice() != null ? l.getTotalPrice() : 0.0)
                .sum();
    }

    public void submit(String actor) {
        if (status != PurchaseOrderStatus.DRAFT) {
            throw new CustomValidationException("Seul un bon de commande en brouillon peut être soumis.");
        }
        if (lines.isEmpty()) {
            throw new CustomValidationException("Un bon de commande doit contenir au moins une ligne.");
        }
        this.status = PurchaseOrderStatus.SUBMITTED;
        this.submittedAt = LocalDateTime.now(ZoneOffset.UTC);
        this.submittedBy = actor;
        touch();
    }

    public void approve(String actor) {
        if (status != PurchaseOrderStatus.SUBMITTED && status != PurchaseOrderStatus.DRAFT) {
            throw new CustomValidationException("Ce bon de commande ne peut pas être approuvé dans l'état " + status);
        }
        if (actor != null && actor.equals(this.submittedBy)) {
            throw new CustomValidationException("L'auteur de la soumission ne peut pas approuver son propre bon de commande.");
        }
        this.status = PurchaseOrderStatus.APPROVED;
        this.approvedAt = LocalDateTime.now(ZoneOffset.UTC);
        this.approvedBy = actor;
        touch();
    }

    public void send(String actor) {
        if (status != PurchaseOrderStatus.DRAFT && status != PurchaseOrderStatus.APPROVED) {
            throw new CustomValidationException("Ce bon de commande ne peut pas être envoyé dans l'état " + status);
        }
        this.status = PurchaseOrderStatus.SENT;
        this.sentAt = LocalDateTime.now(ZoneOffset.UTC);
        this.sentBy = actor;
        touch();
    }

    public void refreshReceptionStatus() {
        if (status == PurchaseOrderStatus.CANCELLED || status == PurchaseOrderStatus.CLOSED) {
            return;
        }
        boolean anyReceived = lines.stream().anyMatch(l -> l.getQuantityReceived() != null && l.getQuantityReceived() > 0);
        boolean allReceived = !lines.isEmpty() && lines.stream()
                .allMatch(l -> (l.getQuantityReceived() != null ? l.getQuantityReceived() : 0) >= l.getQuantityOrdered());
        if (allReceived) {
            this.status = PurchaseOrderStatus.RECEIVED;
        } else if (anyReceived) {
            this.status = PurchaseOrderStatus.PARTIALLY_RECEIVED;
        } else if (status == PurchaseOrderStatus.PARTIALLY_RECEIVED || status == PurchaseOrderStatus.RECEIVED) {
            // Annulation de la seule réception : le bon redevient « envoyé ».
            this.status = PurchaseOrderStatus.SENT;
        }
        touch();
    }

    public void close(String actor) {
        if (status != PurchaseOrderStatus.SENT
                && status != PurchaseOrderStatus.PARTIALLY_RECEIVED
                && status != PurchaseOrderStatus.RECEIVED) {
            throw new CustomValidationException("Ce bon de commande ne peut pas être soldé dans l'état " + status);
        }
        this.status = PurchaseOrderStatus.CLOSED;
        this.closedAt = LocalDateTime.now(ZoneOffset.UTC);
        this.closedBy = actor;
        touch();
    }

    public void cancel(String actor) {
        if (status == PurchaseOrderStatus.RECEIVED || status == PurchaseOrderStatus.CLOSED) {
            throw new CustomValidationException("Un bon de commande déjà reçu ou soldé ne peut pas être annulé.");
        }
        this.status = PurchaseOrderStatus.CANCELLED;
        this.cancelledAt = LocalDateTime.now(ZoneOffset.UTC);
        this.cancelledBy = actor;
        touch();
    }

    private void touch() {
        this.updatedAt = LocalDateTime.now(ZoneOffset.UTC);
    }
}
