package com.optimize.elykia.finance.infrastructure.persistence;

import com.optimize.elykia.finance.domain.NonWorkingDay;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.LocalDate;
import java.util.List;

public interface NonWorkingDayRepository extends JpaRepository<NonWorkingDay, Long> {
    List<NonWorkingDay> findByDateBetweenOrderByDateAsc(LocalDate from, LocalDate to);

    boolean existsByDate(LocalDate date);
}
