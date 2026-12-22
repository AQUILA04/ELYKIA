package com.optimize.elykia.notification.infrastructure.hub;

import org.springframework.context.annotation.Profile;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

import java.util.Map;

@RestController
@Profile("e2e-system")
@RequestMapping("/api/e2e-control/otp")
public class E2eOtpControlController {

    private final E2eNotificationHubOtpClient otpClient;

    public E2eOtpControlController(E2eNotificationHubOtpClient otpClient) {
        this.otpClient = otpClient;
    }

    @GetMapping("/last")
    public ResponseEntity<E2eNotificationHubOtpClient.StoredOtp> last(@RequestParam("phone") String phone) {
        return otpClient.getLastOtp(phone)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PostMapping("/fixed-code")
    public Map<String, String> setFixedCode(@RequestBody Map<String, String> body) {
        String code = body != null ? body.get("code") : null;
        otpClient.setFixedCode(code);
        return Map.of("fixedCode", code != null ? code : "");
    }

    @PostMapping("/clear")
    public ResponseEntity<Void> clear() {
        otpClient.clear();
        return ResponseEntity.noContent().build();
    }
}
