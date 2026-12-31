package com.optimize.elykia.integration;

import com.optimize.elykia.customer.api.PayrollBookletVolumeApi;
import com.optimize.elykia.customer.application.PayrollBookletVolumeService;
import com.optimize.elykia.sale.api.PayrollSaleVolumeApi;
import com.optimize.elykia.sale.application.PayrollSaleVolumeService;
import com.optimize.elykia.tontine.api.PayrollTontineVolumeApi;
import com.optimize.elykia.tontine.application.PayrollTontineVolumeService;
import jakarta.persistence.EntityManager;
import jakarta.persistence.EntityManagerFactory;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.springframework.orm.jpa.LocalContainerEntityManagerFactoryBean;
import org.springframework.orm.jpa.vendor.HibernateJpaVendorAdapter;
import org.springframework.test.util.ReflectionTestUtils;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.LocalDate;
import java.util.List;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

/** Barèmes par défaut des contrats et volumes qui les alimentent, sur le schéma migré. */
class PayrollContractScalesIntegrationTest extends IntegrationTestSupport {

    private static final LocalDate DAY = LocalDate.of(2026, 6, 20);

    @Test
    void defaultScalesAreSeededAndTheTenDayLimitSplitsRecoveries() throws SQLException {
        String url = freshDatabase("payroll_contract_scales");
        Flyway.configure().dataSource(url, "elykia", "elykia").locations("classpath:db/migration")
                .baselineOnMigrate(true).baselineVersion("0")
                .placeholders(Map.of("project", "optimize-elykia-core")).load().migrate();
        // Les clés étrangères sont levées : seules les colonnes lues par la paie sont renseignées.
        DriverManagerDataSource dataSource = new DriverManagerDataSource(
                url + "?options=-c%20session_replication_role=replica", "elykia", "elykia");
        JdbcClient jdbc = JdbcClient.create(dataSource);

        assertThat(jdbc.sql("""
                SELECT s.job_role_code || ' ' || s.late_grace_days || ' ' || r.activity_type || ' '
                       || CASE r.calc_mode WHEN 'FLAT_PER_OP' THEN r.flat_amount ELSE r.rate_percent END
                FROM payroll_role_scale s JOIN payroll_scale_rule r ON r.scale_id = s.id
                WHERE s.status = 'ACTIVE' ORDER BY 1
                """).query(String.class).list()).containsExactly(
                "CHEF_RECOUVREMENT 10 CREDIT_RECOVERY 0.2500",
                "CHEF_RECOUVREMENT 10 RM_LATE_RECOVERY 0.2500",
                "COMMERCIAL 10 CREDIT_RECOVERY 2.0000",
                "COMMERCIAL 10 CREDIT_SALE 0.5000",
                "COMMERCIAL 10 MEMBERSHIP_FEE 50.00",
                "COMMERCIAL 10 RM_SHARED_RECOVERY 0.2500",
                "COMMERCIAL 10 TONTINE_COLLECTION 1.0000",
                "COMMERCIAL 10 TONTINE_ONLINE 0.5000");

        // Trois crédits : échus depuis 10 jours (toléré), 11 jours (hors délai), pas encore échus.
        int i = 0;
        for (LocalDate end : List.of(DAY.minusDays(10), DAY.minusDays(11), DAY.plusDays(5))) {
            i++;
            jdbc.sql("""
                    INSERT INTO credit (id, reg_user_id, date_reg, visibility, type, status, reference, expected_end_date)
                    VALUES (:id, 'test', NOW(), 'ENABLED', 'CREDIT', 'INPROGRESS', :ref, :end)
                    """).param("id", 900 + i).param("ref", "CR-" + i).param("end", end).update();
            // Encaissé par le commercial (OWN) puis par le chef (RM) sur le même crédit.
            for (String kind : List.of("OWN", "RM")) {
                jdbc.sql("""
                        INSERT INTO credit_timeline (id, reg_user_id, date_reg, visibility, commercial_username,
                            amount, credit_id, reference, accounting_date, operation_date)
                        VALUES (:id, 'test', NOW(), 'ENABLED', 'com01', :amount, :credit, :ref, :day, :day)
                        """).param("id", 900 + i + (kind.equals("RM") ? 10 : 0)).param("amount", i * 1000)
                        .param("credit", 900 + i).param("ref", kind + "-" + i).param("day", DAY).update();
            }
            jdbc.sql("""
                    INSERT INTO recovery_manager_operation (reg_user_id, date_reg, visibility, recovery_manager_username,
                        commercial_username, credit_id, credit_timeline_id, amount_collected, is_partial,
                        original_amount_remaining, operation_date, reference)
                    VALUES ('test', NOW(), 'ENABLED', 'chef01', 'com01', :credit, :timeline, :amount, FALSE, 0, :day, :ref)
                    """).param("credit", 900 + i).param("timeline", 910 + i).param("amount", i * 1000)
                    .param("day", DAY).param("ref", "OP-" + i).update();
        }
        jdbc.sql("""
                INSERT INTO tontine_collection (reg_user_id, date_reg, visibility, tontine_member_id, amount,
                    commercial_username, collection_date, accounting_date, reference)
                VALUES ('test', NOW(), 'ENABLED', 1, 500, 'com01', :day, :day, 'MOB-1'),
                       ('test', NOW(), 'ENABLED', 1, 800, 'com01', :day, :day, 'CS-TONTINE-1')
                """).param("day", DAY).update();
        jdbc.sql("""
                INSERT INTO tontine_membership_fee_payment (client_id, tontine_session_id, amount, source, channel,
                    status, commercial_username, collected_at, created_at)
                VALUES (1, 1, 200, 'STAFF', 'STAFF_CASH', 'COLLECTED', 'com01', :day, NOW()),
                       (2, 1, 200, 'STAFF', 'STAFF_CASH', 'REFUNDED', 'com01', :day, NOW())
                """).param("day", DAY).update();

        jdbc.sql("""
                INSERT INTO client_adhesion (reg_user_id, date_reg, visibility, client_id, adhesion_type, status,
                    adhesion_fee, source, booklet_commercial_username, booklet_sold_on, booklet_cash_key)
                VALUES ('test', NOW(), 'ENABLED', 1, 'PERSONAL', 'ACTIVE', 500, 'COUNTER', 'com01', :day, 'new-account:A1'),
                       ('test', NOW(), 'ENABLED', 2, 'PERSONAL', 'ACTIVE', 0, 'MIGRATION', NULL, NULL, NULL)
                """).param("day", DAY).update();

        LocalContainerEntityManagerFactoryBean factory = new LocalContainerEntityManagerFactoryBean();
        factory.setDataSource(dataSource);
        factory.setPackagesToScan("com.optimize.elykia.sale.api");
        factory.setJpaVendorAdapter(new HibernateJpaVendorAdapter());
        factory.afterPropertiesSet();
        try (EntityManagerFactory emf = factory.getObject(); EntityManager entityManager = emf.createEntityManager()) {
            PayrollSaleVolumeApi sales = new PayrollSaleVolumeService();
            PayrollTontineVolumeApi tontine = new PayrollTontineVolumeService();
            ReflectionTestUtils.setField(sales, "entityManager", entityManager);
            ReflectionTestUtils.setField(tontine, "entityManager", entityManager);
            PayrollBookletVolumeApi booklets = new PayrollBookletVolumeService();
            ReflectionTestUtils.setField(booklets, "entityManager", entityManager);
            List<String> commercial = List.of("com01");
            List<String> chef = List.of("chef01");

            assertThat(sales.creditRecoveries(commercial, DAY, 10).amount()).isEqualByComparingTo("4000");
            assertThat(sales.creditRecoveries(commercial, DAY, null).amount()).isEqualByComparingTo("6000");
            assertThat(sales.recoveryManagerCollections(chef, DAY, false, 10).amount()).isEqualByComparingTo("4000");
            assertThat(sales.recoveryManagerCollections(chef, DAY, true, 10).amount()).isEqualByComparingTo("2000");
            assertThat(sales.sharedRecoveries(commercial, DAY, 10).amount()).isEqualByComparingTo("4000");
            assertThat(sales.recoveryCommercialOf("RM-1")).contains("com01");
            assertThat(tontine.collections(commercial, DAY).amount()).isEqualByComparingTo("1300");
            assertThat(tontine.onlineCollections(commercial, DAY).amount()).isEqualByComparingTo("800");
            assertThat(tontine.membershipFees(commercial, DAY).operationCount()).isEqualTo(1);
            assertThat(booklets.booklets(commercial, DAY)).singleElement()
                    .satisfies(piece -> assertThat(piece.ledgerKey()).isEqualTo("new-account:A1"));
        }
    }

    private static String freshDatabase(String name) throws SQLException {
        try (Connection connection = DriverManager.getConnection(jdbcUrl("elykia_test"), "elykia", "elykia");
             Statement statement = connection.createStatement()) {
            statement.execute("DROP DATABASE IF EXISTS " + name + " WITH (FORCE)");
            statement.execute("CREATE DATABASE " + name);
        }
        return jdbcUrl(name);
    }
}
