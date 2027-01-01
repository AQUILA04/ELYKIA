package com.optimize.elykia.mobilesync.web;

import com.optimize.elykia.mobilesync.application.MobileActivityLogService;
import com.optimize.elykia.mobilesync.domain.MobileActivityRateLimitExceededException;
import com.optimize.elykia.mobilesync.web.dto.MobileActivityLogBatchRequest;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.BadCredentialsException;

import java.util.List;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;

@ExtendWith(MockitoExtension.class)
class MobileActivityLogControllerTest {

    @Mock
    private MobileActivityLogService activityLogService;

    @InjectMocks
    private MobileActivityLogController controller;

    @Test
    void ingest_returns401WhenBearerIsExpiredOrEventRequiresAuth() {
        when(activityLogService.ingestMobileBatch(any(), any()))
                .thenThrow(new BadCredentialsException("Expired JWT"));

        MobileActivityLogBatchRequest req = new MobileActivityLogBatchRequest();
        req.setEvents(List.of());
        var resp = controller.ingest(req, "Bearer expired");

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.UNAUTHORIZED);
    }

    @Test
    void ingest_returns429WhenAnonymousRateLimitExceeded() {
        when(activityLogService.ingestMobileBatch(any(), any()))
                .thenThrow(new MobileActivityRateLimitExceededException("Rate limit"));

        MobileActivityLogBatchRequest req = new MobileActivityLogBatchRequest();
        req.setEvents(List.of());
        var resp = controller.ingest(req, null);

        assertThat(resp.getStatusCode()).isEqualTo(HttpStatus.TOO_MANY_REQUESTS);
    }
}
