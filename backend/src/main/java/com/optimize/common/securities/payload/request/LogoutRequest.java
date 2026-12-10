package com.optimize.common.securities.payload.request;

import lombok.Getter;
import lombok.Setter;

@Getter
@Setter
public class LogoutRequest {
    private String refreshToken;
    private String idTokenHint;
    private String postLogoutRedirectUri;
}
