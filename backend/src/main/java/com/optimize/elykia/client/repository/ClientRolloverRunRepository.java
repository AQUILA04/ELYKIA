package com.optimize.elykia.client.repository;

import com.optimize.elykia.client.entity.ClientRolloverRun;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ClientRolloverRunRepository extends JpaRepository<ClientRolloverRun, Long> {
    List<ClientRolloverRun> findAllByOrderByExecutedAtDesc();

    Optional<ClientRolloverRun> findFirstByTargetYearOrderByExecutedAtDesc(int targetYear);
}
