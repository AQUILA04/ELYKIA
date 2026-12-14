package com.optimize.elykia.client.repository;

import com.optimize.elykia.client.entity.ClientStatusHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ClientStatusHistoryRepository extends JpaRepository<ClientStatusHistory, Long> {
    List<ClientStatusHistory> findByClientIdOrderByChangedAtDesc(Long clientId);
}
