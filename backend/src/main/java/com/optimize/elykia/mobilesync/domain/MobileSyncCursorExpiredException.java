package com.optimize.elykia.mobilesync.domain;

/**
 * Levée lorsqu'un client mobile demande un delta pull depuis un curseur
 * antérieur à la fenêtre de rétention (35 jours par défaut) et doit déclencher
 * un re-bootstrap complet (en préservant sa sync_outbox).
 */
public class MobileSyncCursorExpiredException extends RuntimeException {

    private final long requestedCursor;
    private final long oldestAvailableSeq;

    public MobileSyncCursorExpiredException(long requestedCursor, long oldestAvailableSeq) {
        super("Sync cursor " + requestedCursor + " expired (oldest available: " + oldestAvailableSeq + ")");
        this.requestedCursor = requestedCursor;
        this.oldestAvailableSeq = oldestAvailableSeq;
    }

    public long getRequestedCursor() {
        return requestedCursor;
    }

    public long getOldestAvailableSeq() {
        return oldestAvailableSeq;
    }
}
