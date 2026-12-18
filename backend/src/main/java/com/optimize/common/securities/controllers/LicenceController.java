package com.optimize.common.securities.controllers;

import com.optimize.common.securities.exception.InvalidLicenceException;
import com.optimize.common.securities.models.Licence;
import com.optimize.common.securities.security.facade.AuthRateLimiter;
import com.optimize.common.securities.payload.request.DeploymentRequest;
import com.optimize.common.securities.service.DeploymentLicenceService;
import com.optimize.common.securities.service.LicenceService;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.*;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/licences")
@RequiredArgsConstructor
@CrossOrigin
public class LicenceController {
    private final LicenceService licenceService;
    private final DeploymentLicenceService deploymentLicenceService;
    private final AuthRateLimiter authRateLimiter;

    @PostMapping("/validate")
    public ResponseEntity<Boolean> validateLicence(@RequestBody String activationCode,
                                                   HttpServletRequest request) {
        String clientIp = request.getRemoteAddr();
        authRateLimiter.checkAllowed("licence", clientIp, "activation");
        boolean valid = licenceService.isValidLicence(activationCode);
        if (!valid) {
            authRateLimiter.recordFailure("licence", clientIp, "activation");
        }
        return ResponseEntity.ok(valid);
    }

    @PostMapping("/renew")
    public ResponseEntity<Map<String, Boolean>> renewLicence(@RequestBody Map<String, String> licence,
                                                             HttpServletRequest request) {
        // Public : un utilisateur dont la licence a expiré ne peut pas se connecter.
        String clientIp = request.getRemoteAddr();
        authRateLimiter.checkAllowed("licence", clientIp, "activation");
        try {
            return ResponseEntity.ok(deploymentLicenceService.renew(licence.get("activationCode")));
        } catch (InvalidLicenceException ex) {
            authRateLimiter.recordFailure("licence", clientIp, "activation");
            throw ex;
        }
    }

    @PostMapping("/create")
    public ResponseEntity<Licence> createLicence(@RequestBody String activationCode) {
        return ResponseEntity.ok(licenceService.createLicence(activationCode));
    }

    @PostMapping("/deploy")
    public ResponseEntity<String> deploy(@RequestBody @Valid DeploymentRequest request) {
        return ResponseEntity.ok(deploymentLicenceService.deploy(request));
    }

    @PostMapping("/initialize")
    public ResponseEntity<List<Licence>> initializeLicences(@RequestParam int numberOfLicences, @RequestParam String type, @RequestParam String passCode) {
        return ResponseEntity.ok(licenceService.initializeLicences(numberOfLicences, type, passCode));
    }

}
