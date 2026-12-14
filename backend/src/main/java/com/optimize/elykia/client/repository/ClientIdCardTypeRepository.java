package com.optimize.elykia.client.repository;

import com.optimize.elykia.client.entity.ClientIdCardType;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;
import java.util.Optional;

public interface ClientIdCardTypeRepository extends JpaRepository<ClientIdCardType, Long> {
    List<ClientIdCardType> findAllByOrderByIdAsc();
    List<ClientIdCardType> findByActiveTrueOrderByIdAsc();
    Optional<ClientIdCardType> findByCodeIgnoreCase(String code);
}
