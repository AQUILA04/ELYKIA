package com.optimize.elykia.customer.web.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class CustomerRefreshRequest {
    @NotBlank(message = "Le refresh token est obligatoire.")
    private String refreshToken;
}
