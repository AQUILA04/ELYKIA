package com.optimize.elykia.customer.web.dto;

import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class CustomerTontineJoinResponse {
    private String memberId;
    private String requestId;
    private String requestStatus;
    private Integer sessionYear;
    private Double dailyStake;
    private Double membershipFeeAmount;
    private String membershipFeeStatus;
    /** "INITIE" ou "EN_COURS" si un premier paiement a été lancé, sinon null. */
    private String initialPaymentStatus;
    private Long automaticPaymentId;
}
