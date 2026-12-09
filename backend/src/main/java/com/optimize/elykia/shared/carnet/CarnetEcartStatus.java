package com.optimize.elykia.shared.carnet;

public enum CarnetEcartStatus {
    PENDING,
    ACCEPTED,
    REJECTED,
    /** Alignement accepté puis annulé par un administrateur ; l'écart redevient traitable. */
    REVERTED
}
