package com.optimize.elykia.tontine.infrastructure.persistence;

import com.optimize.elykia.tontine.domain.TontineMembershipFeePayment;
import com.optimize.elykia.tontine.domain.TontineMembershipFeeStatus;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.jpa.repository.Query;
import org.springframework.data.repository.query.Param;

import java.util.Collection;
import java.util.List;
import java.util.Optional;

public interface TontineMembershipFeePaymentRepository extends JpaRepository<TontineMembershipFeePayment, Long> {

    Optional<TontineMembershipFeePayment> findFirstByMembershipRequestIdAndStatusInOrderByIdDesc(
            Long membershipRequestId, Collection<TontineMembershipFeeStatus> statuses);

    Optional<TontineMembershipFeePayment> findByPaygatePaymentId(String paygatePaymentId);

    Optional<TontineMembershipFeePayment> findByMerchantReference(String merchantReference);

    List<TontineMembershipFeePayment> findByStatus(TontineMembershipFeeStatus status);

    @Query("""
            SELECT p FROM TontineMembershipFeePayment p
            WHERE p.clientId = :clientId AND p.tontineSessionId = :sessionId
              AND p.status IN :statuses
            """)
    List<TontineMembershipFeePayment> findOpenForClientSession(
            @Param("clientId") Long clientId,
            @Param("sessionId") Long sessionId,
            @Param("statuses") Collection<TontineMembershipFeeStatus> statuses);
}
