package com.optimize.elykia.client.repository;

import com.optimize.elykia.client.entity.ClientSecretaryVerificationHistory;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface ClientSecretaryVerificationHistoryRepository
        extends JpaRepository<ClientSecretaryVerificationHistory, Long> {

    List<ClientSecretaryVerificationHistory> findByClientIdOrderByChangedAtDescIdDesc(Long clientId);
}
