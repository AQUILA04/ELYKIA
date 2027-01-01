package com.optimize.elykia.customer.web;

import com.optimize.common.entities.util.Response;
import org.junit.jupiter.api.Test;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.ServletServerHttpRequest;
import org.springframework.http.server.ServletServerHttpResponse;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import static org.assertj.core.api.Assertions.assertThat;

class CustomerErrorStatusAdviceTest {

    private final CustomerErrorStatusAdvice advice = new CustomerErrorStatusAdvice();

    private int statusAfter(String path, HttpStatus bodyStatus) {
        MockHttpServletResponse servletResponse = new MockHttpServletResponse();
        ServletServerHttpResponse response = new ServletServerHttpResponse(servletResponse);
        Response body = Response.builder().status(bodyStatus).statusCode(bodyStatus.value()).message("m").build();
        advice.beforeBodyWrite(body, null, null, null,
                new ServletServerHttpRequest(new MockHttpServletRequest("POST", path)), response);
        response.close();
        return servletResponse.getStatus();
    }

    @Test
    void refusedCustomerOperationLeavesWithItsErrorStatus() {
        assertThat(statusAfter("/api/customer/orders", HttpStatus.INTERNAL_SERVER_ERROR)).isEqualTo(500);
    }

    @Test
    void successAndOtherApisAreUntouched() {
        assertThat(statusAfter("/api/customer/orders", HttpStatus.OK)).isEqualTo(200);
        assertThat(statusAfter("/api/v1/orders", HttpStatus.INTERNAL_SERVER_ERROR)).isEqualTo(200);
    }
}
