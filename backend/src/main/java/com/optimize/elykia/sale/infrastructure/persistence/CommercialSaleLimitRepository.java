package com.optimize.elykia.sale.infrastructure.persistence;

import com.optimize.elykia.sale.domain.CommercialSaleLimit;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface CommercialSaleLimitRepository extends JpaRepository<CommercialSaleLimit, Long> {

    Optional<CommercialSaleLimit> findByCommercialUsernameIgnoreCase(String commercialUsername);

    List<CommercialSaleLimit> findAllByOrderByCommercialUsernameAsc();
}
