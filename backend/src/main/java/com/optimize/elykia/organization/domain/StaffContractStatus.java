package com.optimize.elykia.organization.domain;

public enum StaffContractStatus {
    DRAFT,
    PENDING_VALIDATION,
    ACTIVE,
    EXPIRING_SOON,
    SUSPENDED,
    EXPIRED,
    EXPIRED_NO_DECISION,
    TERMINATED,
    RENEWED;

    /** Contrat encore en vigueur pour la paie, la sortie et le chevauchement. */
    public boolean isInForce() {
        return this == ACTIVE || this == EXPIRING_SOON;
    }

    public boolean canBeRenewed() {
        return this == ACTIVE || this == EXPIRING_SOON || this == EXPIRED || this == EXPIRED_NO_DECISION;
    }

    public boolean canBeTerminated() {
        return this == ACTIVE || this == EXPIRING_SOON || this == SUSPENDED || this == EXPIRED_NO_DECISION;
    }
}
