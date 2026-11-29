package com.optimize.elykia.core.repository;

import com.optimize.elykia.core.entity.carnet.CarnetEcartCreditAlignment;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface CarnetEcartCreditAlignmentRepository extends JpaRepository<CarnetEcartCreditAlignment, Long> {

    List<CarnetEcartCreditAlignment> findByDecisionIdOrderByIdAsc(Long decisionId);

    List<CarnetEcartCreditAlignment> findByDecisionIdAndRevertedAtIsNullOrderByIdAsc(Long decisionId);
}
