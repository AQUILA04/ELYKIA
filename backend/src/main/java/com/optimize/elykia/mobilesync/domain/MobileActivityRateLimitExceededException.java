package com.optimize.elykia.mobilesync.domain;

public class MobileActivityRateLimitExceededException extends RuntimeException {
    public MobileActivityRateLimitExceededException(String message) {
        super(message);
    }
}
