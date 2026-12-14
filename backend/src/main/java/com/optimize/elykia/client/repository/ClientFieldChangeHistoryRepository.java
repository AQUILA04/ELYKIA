package com.optimize.elykia.client.repository;

import com.optimize.elykia.client.entity.ClientFieldChangeHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ClientFieldChangeHistoryRepository extends JpaRepository<ClientFieldChangeHistory, Long> {
    List<ClientFieldChangeHistory> findByClientIdOrderByChangedAtDesc(Long clientId);
}
