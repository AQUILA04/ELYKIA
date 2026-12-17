package com.optimize.elykia.finance.infrastructure.persistence;

import com.optimize.common.entities.exception.CustomValidationException;
import com.optimize.elykia.shared.fiscal.ClosedYearCheck;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.time.LocalDate;

/** Lecture en SQL : appelée pendant l'écriture JPA, elle ne doit pas déclencher de flush. */
@Component
public class JdbcClosedYearCheck implements ClosedYearCheck {

    private static final String CLOSED = """
            SELECT EXISTS (SELECT 1 FROM fiscal_year WHERE fiscal_year = ? AND closed_at IS NOT NULL)
                OR EXISTS (SELECT 1 FROM fiscal_year_agency_closure
                           WHERE fiscal_year = ? AND agency_id = CAST(? AS BIGINT) AND closed_at IS NOT NULL)
            """;

    private final JdbcTemplate jdbc;

    public JdbcClosedYearCheck(JdbcTemplate jdbc) {
        this.jdbc = jdbc;
    }

    @Override
    public void ensureWritable(Long agencyId, LocalDate date) {
        if (Boolean.TRUE.equals(jdbc.queryForObject(CLOSED, Boolean.class, date.getYear(), date.getYear(), agencyId))) {
            throw new CustomValidationException("L'exercice " + date.getYear() + " est clos.");
        }
    }
}
