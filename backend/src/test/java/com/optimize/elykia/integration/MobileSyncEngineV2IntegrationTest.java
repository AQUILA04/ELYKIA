package com.optimize.elykia.integration;

import com.optimize.elykia.mobilesync.application.MobileSyncHydratorService;
import com.optimize.elykia.mobilesync.application.MobileSyncPullService;
import com.optimize.elykia.mobilesync.application.MobileSyncRetentionJob;
import com.optimize.elykia.mobilesync.domain.MobileSyncCursorExpiredException;
import com.optimize.elykia.mobilesync.domain.SyncEntityType;
import com.optimize.elykia.mobilesync.domain.SyncUidCodec;
import com.optimize.elykia.mobilesync.infrastructure.MobileSyncEventRepository;
import com.optimize.elykia.mobilesync.infrastructure.SyncUidResolver;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.sql.Statement;
import java.sql.Timestamp;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Map;
import java.util.UUID;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

/**
 * Tests d'intégration réels PostgreSQL + Flyway V000..V134 du Mobile Sync Engine v2 :
 * parité UUID déterministe SQL/Java, triggers Change Log, tombstones de réaffectation et
 * d'archivage, barrière xid8 sur transactions concurrentes, liaison sync_uid sans id_mappings,
 * idempotence et rétention 35 jours (410 GONE).
 */
class MobileSyncEngineV2IntegrationTest extends IntegrationTestSupport {

    @Test
    void verifiesSqlJavaUuidParityTriggersReassignmentXid8BarrierAndRetention() throws Exception {
        String url = freshDatabase("mobile_sync_v2_test");
        Flyway flyway = flyway(url);
        flyway.migrate();

        DriverManagerDataSource ds = new DriverManagerDataSource(url, "elykia", "elykia");
        JdbcClient jdbc = JdbcClient.create(ds);
        Clock fixedClock = Clock.fixed(Instant.parse("2026-12-27T08:00:00Z"), ZoneOffset.UTC);

        SyncUidResolver uidResolver = new SyncUidResolver(jdbc);
        MobileSyncEventRepository eventRepo = new MobileSyncEventRepository(jdbc);
        MobileSyncHydratorService hydrator = new MobileSyncHydratorService(jdbc, fixedClock);
        MobileSyncPullService pullService = new MobileSyncPullService(eventRepo, hydrator, fixedClock);
        MobileSyncRetentionJob retentionJob = new MobileSyncRetentionJob(eventRepo, fixedClock);

        // 1. Parité bit-à-bit SQL elykia_legacy_sync_uid <-> Java SyncUidCodec
        UUID sqlClient42 = jdbc.sql("SELECT public.elykia_legacy_sync_uid('CLIENT', 42)").query(UUID.class).single();
        assertThat(sqlClient42).isEqualTo(SyncUidCodec.legacySyncUid(SyncEntityType.CLIENT, 42L));

        // Une ligne créée après la V134 reçoit elle aussi l'identifiant recalculable par le téléphone (V179).
        assertThat(jdbc.sql("SELECT count(*) FROM information_schema.triggers WHERE trigger_name = 'trg_default_sync_uid'")
                .query(Integer.class).single()).isEqualTo(21);
        jdbc.sql("INSERT INTO public.locality (id, reg_user_id, date_reg, visibility, name) "
                + "VALUES (987654, 'test', NOW(), 'ENABLED', 'Quartier V179')").update();
        assertThat(jdbc.sql("SELECT sync_uid = public.elykia_legacy_sync_uid('LOCALITY', 987654) FROM public.locality WHERE id = 987654")
                .query(Boolean.class).single()).isTrue();
        jdbc.sql("DELETE FROM public.locality WHERE id = 987654").update();

        UUID sqlDist999 = jdbc.sql("SELECT public.elykia_legacy_sync_uid('DISTRIBUTION', 999)").query(UUID.class).single();
        assertThat(sqlDist999).isEqualTo(SyncUidCodec.legacySyncUid(SyncEntityType.DISTRIBUTION, 999L));

        // Vérifier rétention par défaut = 35 jours
        var caps = pullService.getCapabilities();
        assertThat(caps.protocolVersion()).isEqualTo(2);
        assertThat(caps.retentionDays()).isEqualTo(35);

        long cursor0 = caps.latestCursor();

        // 2. Insertion client pour comA -> trigger émet UPSERT sur comA avec sync_uid client
        UUID clientUid = UUID.randomUUID();
        Long clientId = jdbc.sql("""
                INSERT INTO public.client (
                    id, reg_user_id, date_reg, visibility, firstname, lastname, phone,
                    collector, commercial_username, activation_status, sync_uid
                ) VALUES (
                    900001, 'admin', NOW(), 'ENABLED', 'Kofi', 'Mensah', '90001122',
                    'comA', 'comA', 'ACTIVE', :uid
                ) RETURNING id
                """)
                .param("uid", clientUid)
                .query(Long.class)
                .single();

        assertThat(uidResolver.resolveServerId(SyncEntityType.CLIENT, clientUid)).contains(clientId);

        // 2b. Alias transparent (ex. dédoublonnage localité)
        UUID aliasUid = UUID.randomUUID();
        uidResolver.registerAlias(aliasUid, SyncEntityType.CLIENT, clientUid);
        assertThat(uidResolver.resolveServerId(SyncEntityType.CLIENT, aliasUid)).contains(clientId);

        // 2c. Idempotence reçu
        UUID mutId = UUID.randomUUID();
        eventRepo.saveReceipt(mutId, "comA", "CLIENT", clientUid, clientId.toString(), "APPLIED", null, null, "{}", 1L, fixedClock.instant());
        eventRepo.saveReceipt(mutId, "comA", "CLIENT", clientUid, clientId.toString(), "APPLIED", null, null, "{}", 1L, fixedClock.instant());
        assertThat(eventRepo.findReceipt(mutId)).isPresent();
        assertThat(eventRepo.findReceipt(mutId).get().serverEntityId()).isEqualTo(clientId.toString());

        var pullA1 = pullService.pull(cursor0, "comA", null, 100);
        assertThat(pullA1.upserts()).hasSize(1);
        assertThat(pullA1.upserts().get(0).uid()).isEqualTo(clientUid);
        assertThat(pullA1.upserts().get(0).payload().get("firstname")).isEqualTo("Kofi");
        long cursorA1 = pullA1.nextCursor();

        // comB ne voit pas le client de comA
        var pullB1 = pullService.pull(cursor0, "comB", null, 100);
        assertThat(pullB1.upserts()).isEmpty();
        long cursorB1 = pullB1.nextCursor();

        // 3. Réaffectation portefeuille comA -> comB : comA reçoit DELETE, comB reçoit UPSERT
        jdbc.sql("""
                UPDATE public.client
                SET collector = 'comB', commercial_username = 'comB'
                WHERE id = :id
                """)
                .param("id", clientId)
                .update();

        var pullA2 = pullService.pull(cursorA1, "comA", null, 100);
        assertThat(pullA2.deletes()).hasSize(1);
        assertThat(pullA2.deletes().get(0).uid()).isEqualTo(clientUid);

        var pullB2 = pullService.pull(cursorB1, "comB", null, 100);
        assertThat(pullB2.upserts()).hasSize(1);
        assertThat(pullB2.upserts().get(0).uid()).isEqualTo(clientUid);
        long cursorB2 = pullB2.nextCursor();

        // 4. Archivage du client -> tombstone DELETE pour comB
        jdbc.sql("UPDATE public.client SET activation_status = 'ARCHIVED' WHERE id = :id")
                .param("id", clientId)
                .update();

        var pullB3 = pullService.pull(cursorB2, "comB", null, 100);
        assertThat(pullB3.deletes()).hasSize(1);
        assertThat(pullB3.deletes().get(0).uid()).isEqualTo(clientUid);
        long cursorBeforeConcurrent = pullB3.nextCursor();

        // 5. Barrière xid8 : Tx1 ouverte avant Tx2, Tx2 commit avant Tx1 -> Tx1 ne doit JAMAIS être perdue !
        UUID loc1Uid = UUID.randomUUID();
        UUID loc2Uid = UUID.randomUUID();
        try (Connection tx1 = connect(url);
             Connection tx2 = connect(url)) {
            tx1.setAutoCommit(false);
            tx2.setAutoCommit(false);

            try (PreparedStatement ps1 = tx1.prepareStatement(
                    "INSERT INTO public.locality (id, reg_user_id, date_reg, visibility, name, sync_uid) "
                            + "VALUES (900010, 'admin', NOW(), 'ENABLED', 'Lome-Tx1', ?)")) {
                ps1.setObject(1, loc1Uid);
                ps1.executeUpdate();
            }

            try (PreparedStatement ps2 = tx2.prepareStatement(
                    "INSERT INTO public.locality (id, reg_user_id, date_reg, visibility, name, sync_uid) "
                            + "VALUES (900011, 'admin', NOW(), 'ENABLED', 'Lome-Tx2', ?)")) {
                ps2.setObject(1, loc2Uid);
                ps2.executeUpdate();
            }
            // Tx2 commit pendant que Tx1 est toujours ouverte !
            tx2.commit();

            // Pull pendant que Tx1 est encore ouverte : ne doit pas avancer le curseur au-delà de Tx1
            var pullDuringOpenTx = pullService.pull(cursorBeforeConcurrent, "comA", null, 100);
            long cursorMid = pullDuringOpenTx.nextCursor();
            assertThat(pullDuringOpenTx.upserts().stream().map(r -> r.uid()).toList())
                    .doesNotContain(loc1Uid);

            // Maintenant Tx1 commit
            tx1.commit();

            // Pull suivant depuis cursorMid : doit voir loc1Uid (jamais perdu !) et loc2Uid
            var pullAfterTx1 = pullService.pull(cursorMid, "comA", null, 100);
            var seenUids = pullAfterTx1.upserts().stream().map(r -> r.uid()).toList();
            assertThat(seenUids).contains(loc1Uid, loc2Uid);
        }

        // 6. Rétention 35 jours : vieillir les événements <= cursorB2 (> 35j), lancer le job -> 410 GONE sur cursorA1 (< oldest)
        jdbc.sql("UPDATE public.mobile_sync_event SET occurred_at = :occurredAt WHERE seq <= :seq")
                .param("occurredAt", Timestamp.from(fixedClock.instant().minus(Duration.ofDays(40))))
                .param("seq", cursorB2)
                .update();

        retentionJob.purgeExpiredEvents();

        assertThatThrownBy(() -> pullService.pull(cursorA1, "comA", null, 100))
                .isInstanceOf(MobileSyncCursorExpiredException.class);
        assertThat(pullService.pull(cursorB2, "comA", null, 100)).isNotNull();
    }

    /** G11 / E42 : le déclencheur V160 n'existe qu'avec Flyway, d'où sa place ici. */
    @Test
    void changingASubstituteLinkEmitsTheSourceArticle() throws Exception {
        String url = freshDatabase("g11_substitutes_test");
        flyway(url).migrate();
        JdbcClient jdbc = JdbcClient.create(new DriverManagerDataSource(url, "elykia", "elykia"));
        for (long id : new long[] {900001L, 900002L}) {
            jdbc.sql("""
                    INSERT INTO public.articles (id, reg_user_id, date_reg, visibility, name, marque, model, type,
                        purchase_price, selling_price, credit_sale_price)
                    VALUES (:id, 'admin', NOW(), 'ENABLED', 'Riz', 'G11', 'G11', 'G11', 100, 120, 150)
                    """).param("id", id).update();
        }
        long before = articleEvents(jdbc, "900001");

        jdbc.sql("INSERT INTO public.article_substitute (article_id, substitute_article_id) VALUES (900001, 900002)")
                .update();
        jdbc.sql("DELETE FROM public.article_substitute WHERE article_id = 900001").update();

        assertThat(articleEvents(jdbc, "900001")).isEqualTo(before + 2);
    }

    private static long articleEvents(JdbcClient jdbc, String articleId) {
        return jdbc.sql("SELECT COUNT(*) FROM public.mobile_sync_event WHERE entity_type = 'ARTICLE' AND entity_id = :id")
                .param("id", articleId)
                .query(Long.class)
                .single();
    }

    private static Flyway flyway(String url) {
        return Flyway.configure()
                .dataSource(url, "elykia", "elykia")
                .locations("classpath:db/migration")
                .baselineOnMigrate(true)
                .baselineVersion("0")
                .validateOnMigrate(true)
                .outOfOrder(false)
                .placeholders(Map.of("project", "optimize-elykia-core"))
                .load();
    }

    private static Connection connect(String url) throws SQLException {
        long deadline = System.nanoTime() + Duration.ofSeconds(60).toNanos();
        while (true) {
            try {
                return DriverManager.getConnection(url, "elykia", "elykia");
            } catch (SQLException exception) {
                if (System.nanoTime() > deadline) {
                    throw exception;
                }
                try {
                    Thread.sleep(500);
                } catch (InterruptedException interrupted) {
                    Thread.currentThread().interrupt();
                    throw exception;
                }
            }
        }
    }

    private static String freshDatabase(String name) throws SQLException {
        try (Connection connection = connect(jdbcUrl("elykia_test"));
             Statement statement = connection.createStatement()) {
            statement.execute("DROP DATABASE IF EXISTS " + name + " WITH (FORCE)");
            statement.execute("CREATE DATABASE " + name);
        }
        return jdbcUrl(name);
    }
}
