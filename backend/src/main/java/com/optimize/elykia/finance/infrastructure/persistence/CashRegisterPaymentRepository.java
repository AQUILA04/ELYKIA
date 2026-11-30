package com.optimize.elykia.finance.infrastructure.persistence;

import com.optimize.elykia.finance.domain.CashRegisterPayment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CashRegisterPaymentRepository extends JpaRepository<CashRegisterPayment, Long> {

    List<CashRegisterPayment> findBySaleIdOrderByIdAsc(Long saleId);

    List<CashRegisterPayment> findBySessionIdOrderByIdAsc(Long sessionId);
}
