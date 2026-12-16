package com.optimize.elykia.payroll.infrastructure.persistence;

import org.springframework.data.repository.query.Param;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.jpa.repository.Lock;
import jakarta.persistence.LockModeType;
import com.optimize.elykia.payroll.domain.PayrollRun;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface PayrollRunRepository extends JpaRepository<PayrollRun, Long> {

    Optional<PayrollRun> findByAgencyIdAndPayrollMonth(Long agencyId, String payrollMonth);

    List<PayrollRun> findByAgencyIdOrderByPayrollMonthDesc(Long agencyId);

    List<PayrollRun> findAllByOrderByPayrollMonthDescIdDesc();

    boolean existsByPayrollMonth(String payrollMonth);

    boolean existsByPayrollMonthAndAgencyIdIsNull(String payrollMonth);

    @Lock(LockModeType.PESSIMISTIC_WRITE)
    @Query("SELECT r FROM PayrollRun r WHERE r.id = :id")
    Optional<PayrollRun> lockById(@Param("id") Long id);

    List<PayrollRun> findByPayrollMonthOrderByIdDesc(String payrollMonth);
}
