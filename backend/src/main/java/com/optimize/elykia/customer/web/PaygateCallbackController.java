package com.optimize.elykia.customer.web;

import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;
import com.optimize.elykia.customer.infrastructure.paygate.OptimizePaygateClient;
import com.optimize.elykia.customer.application.CustomerAutomaticPaymentService;
import jakarta.servlet.http.HttpServletRequest;
import org.springframework.http.ResponseEntity;
import org.springframework.util.StreamUtils;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.util.HexFormat;

@RestController
@RequestMapping("/api/v1/paygate/callbacks")
public class PaygateCallbackController {

    private final OptimizePaygateClient paygateClient;
    private final CustomerAutomaticPaymentService automaticPaymentService;
    private final com.optimize.elykia.customer.application.CustomerMembershipFeePaymentService membershipFeePaymentService;
    private final ObjectMapper objectMapper;

    public PaygateCallbackController(
            OptimizePaygateClient paygateClient,
            CustomerAutomaticPaymentService automaticPaymentService,
            com.optimize.elykia.customer.application.CustomerMembershipFeePaymentService membershipFeePaymentService,
            ObjectMapper objectMapper) {
        this.paygateClient = paygateClient;
        this.automaticPaymentService = automaticPaymentService;
        this.membershipFeePaymentService = membershipFeePaymentService;
        this.objectMapper = objectMapper;
    }

    @PostMapping
    public ResponseEntity<Void> callback(HttpServletRequest request) throws Exception {
        String raw = StreamUtils.copyToString(request.getInputStream(), StandardCharsets.UTF_8);
        String signature = request.getHeader("X-Paygate-Signature");
        if (!matches(paygateClient.callbackSecret(), raw, signature)) {
            return ResponseEntity.status(401).build();
        }
        JsonNode node = objectMapper.readTree(raw);
        String merchantReference = text(node, "merchantReference");
        String paymentId = text(node, "paymentId");
        String status = text(node, "status");
        String operatorReference = text(node, "operatorReference");
        if (merchantReference != null && merchantReference.startsWith("TONTINE-FEE-")) {
            membershipFeePaymentService.applyCallback(merchantReference, paymentId, status, operatorReference);
        } else {
            automaticPaymentService.applyCallback(merchantReference, paymentId, status, operatorReference);
        }
        return ResponseEntity.ok().build();
    }

    private static boolean matches(String secret, String payload, String signature) {
        if (secret == null || secret.isBlank() || signature == null || signature.isBlank()) {
            return false;
        }
        try {
            Mac mac = Mac.getInstance("HmacSHA256");
            mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
            String expected = HexFormat.of().formatHex(mac.doFinal(payload.getBytes(StandardCharsets.UTF_8)));
            return MessageDigest.isEqual(
                    expected.getBytes(StandardCharsets.UTF_8),
                    signature.trim().getBytes(StandardCharsets.UTF_8));
        } catch (Exception ex) {
            return false;
        }
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || value.isNull()) {
            return null;
        }
        String text = value.asString();
        return text == null || text.isBlank() ? null : text;
    }
}
