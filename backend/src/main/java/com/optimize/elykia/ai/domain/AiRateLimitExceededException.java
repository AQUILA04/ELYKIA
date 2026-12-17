package com.optimize.elykia.ai.domain;

public class AiRateLimitExceededException extends RuntimeException {

    public AiRateLimitExceededException(String message) {
        super(message);
    }
}
