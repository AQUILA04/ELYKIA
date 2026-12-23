package com.optimize.elykia.organization.infrastructure.persistence;

import com.optimize.elykia.organization.domain.StaffMember;
import com.optimize.elykia.organization.domain.StaffStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.List;
import java.util.Optional;

public interface StaffMemberRepository extends JpaRepository<StaffMember, Long> {

    Optional<StaffMember> findByMatriculeIgnoreCase(String matricule);

    boolean existsByMatriculeIgnoreCase(String matricule);

    Optional<StaffMember> findByPromoterId(Long promoterId);

    Optional<StaffMember> findByUserId(Long userId);

    List<StaffMember> findByAgencyIdAndStatusOrderByFullNameAsc(Long agencyId, StaffStatus status);

    @Query("""
            SELECT s FROM StaffMember s
            WHERE s.state <> com.optimize.common.entities.enums.State.DELETED
              AND (:agencyId IS NULL OR s.agencyId = :agencyId)
              AND (:status IS NULL OR s.status = :status)
              AND (:jobRoleCode IS NULL OR s.jobRoleCode = :jobRoleCode)
              AND (:search IS NULL OR LOWER(s.fullName) LIKE LOWER(CONCAT('%', CAST(:search AS string), '%'))
                   OR LOWER(s.matricule) LIKE LOWER(CONCAT('%', CAST(:search AS string), '%'))
                   OR LOWER(COALESCE(s.phoneNumber, '')) LIKE LOWER(CONCAT('%', CAST(:search AS string), '%')))
            ORDER BY s.fullName ASC
            """)
    List<StaffMember> search(
            @Param("agencyId") Long agencyId,
            @Param("status") StaffStatus status,
            @Param("jobRoleCode") String jobRoleCode,
            @Param("search") String search);
}
