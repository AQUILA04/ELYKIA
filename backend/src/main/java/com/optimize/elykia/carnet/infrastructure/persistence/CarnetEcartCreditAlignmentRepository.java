package com.optimize.elykia.carnet.infrastructure.persistence;

import com.optimize.elykia.carnet.domain.CarnetEcartCreditAlignment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CarnetEcartCreditAlignmentRepository extends JpaRepository<CarnetEcartCreditAlignment, Long> {

    List<CarnetEcartCreditAlignment> findByDecisionIdOrderByIdAsc(Long decisionId);

    List<CarnetEcartCreditAlignment> findByDecisionIdAndRevertedAtIsNullOrderByIdAsc(Long decisionId);
}
