package com.optimize.elykia.core.dto.stock;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

import java.time.LocalDate;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class LinkedTontineOrderDto {
    private Long deliveryId;
    private Long memberId;
    private String reference;
    private String clientName;
    private String status;
    private LocalDate plannedDeliveryDate;
}
