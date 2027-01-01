package com.optimize.elykia.customer.web.dto;

import lombok.Builder;
import lombok.Getter;

import java.util.List;

/** Commande vue par son client : montants de vente seulement, jamais le coût d'achat. */
@Getter
@Builder
public class CustomerOrderViewDto {
    private String id;
    private String reference;
    private String status;
    private double totalAmount;
    private String createdAt;
    private int articleCount;
    /** Détail seulement. */
    private List<Item> items;
    /** Détail seulement, dans l'ordre chronologique. */
    private List<Step> history;

    @Getter
    @Builder
    public static class Item {
        private String articleName;
        private int quantity;
        private double unitPrice;
        private double totalPrice;
    }

    @Getter
    @Builder
    public static class Step {
        private String status;
        private String at;
    }
}
