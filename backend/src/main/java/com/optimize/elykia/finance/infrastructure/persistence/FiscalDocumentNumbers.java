package com.optimize.elykia.finance.infrastructure.persistence;

import com.optimize.elykia.organization.domain.Agency;
import com.optimize.elykia.organization.infrastructure.persistence.AgencyRepository;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

import java.time.LocalDate;
import java.util.Optional;

/**
 * Séries de pièces par exercice et par agence, qui repartent à 1 chaque 1er janvier (plan §7.4).
 * Le compteur avance dans la transaction de la pièce : un échec ne laisse pas de trou.
 */
@Component
public class FiscalDocumentNumbers {

    private static final int FIRST_YEAR = 2027;
    private static final String NEXT = """
            INSERT INTO fiscal_document_sequence (series, fiscal_year, agency_id, last_value)
            VALUES (?, ?, ?, 1)
            ON CONFLICT (series, fiscal_year, agency_id)
            DO UPDATE SET last_value = fiscal_document_sequence.last_value + 1
            RETURNING last_value
            """;

    private final JdbcTemplate jdbc;
    private final AgencyRepository agencies;

    public FiscalDocumentNumbers(JdbcTemplate jdbc, AgencyRepository agencies) {
        this.jdbc = jdbc;
        this.agencies = agencies;
    }

    /** Vide avant 2027 : la pièce garde son ancienne série. */
    public Optional<String> next(String series, Long agencyId, LocalDate date, int width) {
        if (date.getYear() < FIRST_YEAR) {
            return Optional.empty();
        }
        String code = agencies.findById(agencyId).map(Agency::getCode).orElse(String.valueOf(agencyId));
        Long value = jdbc.queryForObject(NEXT, Long.class, series, date.getYear(), agencyId);
        return Optional.of(String.format("%s-%d-%s-%0" + width + "d", series, date.getYear(), code, value));
    }
}
