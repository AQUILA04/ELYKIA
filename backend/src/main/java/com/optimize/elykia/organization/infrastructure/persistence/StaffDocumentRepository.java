package com.optimize.elykia.organization.infrastructure.persistence;

import com.optimize.elykia.organization.domain.StaffDocument;
import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface StaffDocumentRepository extends JpaRepository<StaffDocument, Long> {
    List<StaffDocument> findByStaffMemberIdOrderByIdDesc(Long staffMemberId);

    List<StaffDocument> findByExpiresOnIsNotNullAndState(com.optimize.common.entities.enums.State state);
}
