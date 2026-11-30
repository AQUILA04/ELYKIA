package com.optimize.elykia.inventory.domain;

public enum WarehouseReservationType {
    CASH_SALE,
    COMMERCIAL_STOCK_REQUEST,
    TRANSFER,
    /** Commande client acceptée, réservée au magasin de l'agence ({@code ORDER_STOCK_RESERVATION = WAREHOUSE}). */
    CUSTOMER_ORDER
}
