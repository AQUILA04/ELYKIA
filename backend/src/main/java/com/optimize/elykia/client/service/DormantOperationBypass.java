package com.optimize.elykia.client.service;

import com.optimize.elykia.client.entity.Client;

/**
 * Point d'extension appelé par {@link Client#requireActiveForNewOperation()}.
 * Sans enregistrement Spring, un client non actif est toujours refusé.
 * Au démarrage, le service d'anomalie autorise l'opération si le marqueur CH-05 A est présent.
 */
public final class DormantOperationBypass {

    @FunctionalInterface
    public interface Handler {
        boolean allow(Client client);
    }

    private static volatile Handler handler = client -> false;

    private DormantOperationBypass() {
    }

    public static void register(Handler next) {
        handler = next == null ? client -> false : next;
    }

    public static boolean tryAccept(Client client) {
        return handler.allow(client);
    }
}
