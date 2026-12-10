package com.optimize.elykia.customer.web.dto;

import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Getter;

@Getter
@Builder
@AllArgsConstructor
public class CustomerLoginResponse {
    private String token;
    private String refreshToken;
    private String authMode;
    private String clientId;
    private String fullName;
    private String phone;
    private String expiresAt;
    /** PENDING | ACTIVE | REJECTED */
    private String activationStatus;
}
