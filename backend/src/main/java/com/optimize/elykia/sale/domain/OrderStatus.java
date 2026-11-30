package com.optimize.elykia.sale.domain;

public enum OrderStatus {
    PENDING,    // En attente
    ACCEPTED,   // Acceptée
    READY,      // Prête : la marchandise est dans le stock du commercial
    DENIED,     // Refusée
    CANCEL,     // Annulée
    SOLD        // Vendu
}
