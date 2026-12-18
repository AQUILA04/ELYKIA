package com.optimize.common.securities.config;

import org.springframework.stereotype.Component;

import javax.sql.DataSource;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.SQLException;

/**
 * Sérialise les initialisations de démarrage entre instances avec un verrou consultatif Postgres.
 * La seconde instance attend puis rejoue des initialisations qui ne trouvent plus rien à créer.
 * Le verrou tient à sa connexion : un arrêt brutal le libère.
 */
@Component
public class ClusterInitLock {

    /** Clé du verrou, propre à ELYKIA dans sa base. */
    static final long LOCK_KEY = 0x454C594B4941L;

    private final DataSource dataSource;
    private final ThreadLocal<Boolean> held = ThreadLocal.withInitial(() -> false);

    public ClusterInitLock(DataSource dataSource) {
        this.dataSource = dataSource;
    }

    public void run(Runnable initialization) {
        if (held.get()) {
            initialization.run();
            return;
        }
        try (Connection connection = dataSource.getConnection()) {
            execute(connection, "SELECT pg_advisory_lock(?)");
            held.set(true);
            try {
                initialization.run();
            } finally {
                held.remove();
                execute(connection, "SELECT pg_advisory_unlock(?)");
            }
        } catch (SQLException ex) {
            throw new IllegalStateException("Verrou d'initialisation indisponible", ex);
        }
    }

    private static void execute(Connection connection, String sql) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setLong(1, LOCK_KEY);
            statement.execute();
        }
        if (!connection.getAutoCommit()) {
            connection.commit();
        }
    }
}
