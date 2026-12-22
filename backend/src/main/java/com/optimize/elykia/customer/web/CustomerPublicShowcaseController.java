package com.optimize.elykia.customer.web;

import com.optimize.elykia.customer.application.CustomerPortalService;
import com.optimize.elykia.customer.web.dto.CustomerShowcasePackDto;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.util.List;

/**
 * Public read-only showcase used by the customer-space login page before authentication.
 */
@RestController
@RequestMapping("/api/public/customer")
@RequiredArgsConstructor
public class CustomerPublicShowcaseController {

    private final CustomerPortalService customerPortalService;

    @GetMapping("/showcase")
    public ResponseEntity<List<CustomerShowcasePackDto>> showcase() {
        return ResponseEntity.ok(customerPortalService.listPublicShowcasePacks());
    }
}
