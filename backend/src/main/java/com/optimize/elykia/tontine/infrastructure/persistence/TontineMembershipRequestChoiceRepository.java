package com.optimize.elykia.tontine.infrastructure.persistence;

import com.optimize.elykia.tontine.domain.TontineMembershipRequestChoice;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface TontineMembershipRequestChoiceRepository
        extends JpaRepository<TontineMembershipRequestChoice, Long> {

    List<TontineMembershipRequestChoice> findByRequestId(Long requestId);
}
