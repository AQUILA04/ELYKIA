package com.optimize.elykia.customer.web.dto;

import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
public class CustomerTontineSessionDto {
    private boolean available;
    private String id;
    private String name;
    private String kind;
    private Integer year;
    private String startDate;
    private String endDate;
    private String status;
    private boolean joinable;
    private boolean alreadyMember;
    private String memberId;
    private boolean pendingMembershipRequest;
    private String pendingRequestId;
    /** Articles demandés avec la demande en attente, défauts compris. Vide sans pack à variantes. */
    private java.util.List<com.optimize.elykia.tontine.web.dto.TontinePackDtos.PackSlotView> pendingPackSlots;
    private double membershipFeeAmount;
    private String membershipFeeStatus;
    private double minDailyStake;
    private Integer sessionMonthCount;
    private Integer remainingSessionMonths;
}
