package com.optimize.elykia.customer.web;

import com.optimize.elykia.customer.web.dto.CustomerAdhesionDeclarationRequest;
import com.optimize.elykia.customer.web.dto.CustomerArticleDto;
import com.optimize.elykia.customer.web.dto.CustomerArticleTypeDto;
import com.optimize.elykia.customer.web.dto.CustomerAutomaticPaymentDto;
import com.optimize.elykia.customer.web.dto.CustomerAutomaticPaymentRequest;
import com.optimize.elykia.customer.web.dto.CustomerDashboardDto;
import com.optimize.elykia.customer.web.dto.CustomerIdDocumentRequest;
import com.optimize.elykia.customer.web.dto.CustomerInitialDepositDto;
import com.optimize.elykia.customer.web.dto.CustomerInitialDepositRequest;
import com.optimize.elykia.customer.web.dto.CustomerMobileMoneyRecipientDto;
import com.optimize.elykia.customer.web.dto.CustomerMobileMoneyRequest;
import com.optimize.elykia.customer.web.dto.CustomerNotificationDto;
import com.optimize.elykia.customer.web.dto.CustomerOnboardingStatusDto;
import com.optimize.elykia.customer.web.dto.CustomerOrderRequest;
import com.optimize.elykia.customer.web.dto.CustomerOrderResponse;
import com.optimize.elykia.customer.web.dto.CustomerPaymentProofDto;
import com.optimize.elykia.customer.web.dto.CustomerPurchaseDto;
import com.optimize.elykia.customer.web.dto.CustomerRecoveryDto;
import com.optimize.elykia.customer.web.dto.CustomerTontineContributionDetailDto;
import com.optimize.elykia.customer.web.dto.CustomerTontineContributionSummaryDto;
import com.optimize.elykia.customer.web.dto.CustomerTontineJoinRequest;
import com.optimize.elykia.customer.web.dto.CustomerTontineJoinResponse;
import com.optimize.elykia.customer.web.dto.CustomerTontineMobileMoneyRequest;
import com.optimize.elykia.customer.web.dto.CustomerTontinePaymentDto;
import com.optimize.elykia.customer.web.dto.CustomerTontinePaymentPageDto;
import com.optimize.elykia.customer.web.dto.CustomerTontineSessionDto;
import com.optimize.elykia.customer.web.dto.PaymentCollectionOptionsDto;
import com.optimize.elykia.customer.application.CustomerAutomaticPaymentService;
import com.optimize.elykia.customer.application.CustomerContextService;
import com.optimize.elykia.customer.application.CustomerNotificationService;
import com.optimize.elykia.customer.application.CustomerOnboardingService;
import com.optimize.elykia.customer.application.CustomerPortalService;
import com.optimize.elykia.customer.application.PaymentProofService;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.HttpStatus;
import org.springframework.http.MediaType;
import org.springframework.http.ResponseEntity;
import org.springframework.security.access.prepost.PreAuthorize;
import org.springframework.web.bind.annotation.*;
import org.springframework.web.multipart.MultipartFile;

import java.util.List;
import java.util.Map;

@RestController
@RequestMapping("/api/customer")
@RequiredArgsConstructor
@CrossOrigin
@PreAuthorize("hasRole('ROLE_CLIENT')")
public class CustomerApiController {

    private final CustomerPortalService customerPortalService;
    private final com.optimize.elykia.customer.application.CustomerOrderService customerOrderService;
    private final CustomerOnboardingService customerOnboardingService;
    private final CustomerNotificationService customerNotificationService;
    private final PaymentProofService paymentProofService;
    private final CustomerContextService customerContextService;
    private final CustomerAutomaticPaymentService customerAutomaticPaymentService;
    private final com.optimize.elykia.customer.application.CustomerMembershipFeePaymentService membershipFeePaymentService;

    @GetMapping("/dashboard")
    public ResponseEntity<CustomerDashboardDto> getDashboard() {
        return ResponseEntity.ok(customerPortalService.getDashboard());
    }

    @GetMapping("/adhesions")
    public ResponseEntity<com.optimize.elykia.customer.web.dto.CustomerAdhesionOverviewDto> adhesions() {
        return ResponseEntity.ok(customerPortalService.adhesionOverview());
    }

    @PostMapping("/adhesions/declarations")
    public ResponseEntity<com.optimize.elykia.customer.web.dto.CustomerAdhesionSubmissionDto> declareAdhesion(
            @Valid @RequestBody com.optimize.elykia.customer.web.dto.CustomerAdhesionDeclarationRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(customerPortalService.declareAdhesion(request));
    }

    @GetMapping("/purchases")
    public ResponseEntity<List<CustomerPurchaseDto>> getPurchases() {
        return ResponseEntity.ok(customerPortalService.getPurchases());
    }

    @GetMapping("/purchases/{id}")
    public ResponseEntity<CustomerPurchaseDto> getPurchase(@PathVariable Long id) {
        return ResponseEntity.ok(customerPortalService.getPurchase(id));
    }

    @GetMapping("/purchases/{id}/recoveries")
    public ResponseEntity<List<CustomerRecoveryDto>> getRecoveries(@PathVariable Long id) {
        return ResponseEntity.ok(customerPortalService.getRecoveries(id));
    }

    @GetMapping("/tontine/contributions")
    public ResponseEntity<List<CustomerTontineContributionSummaryDto>> getTontineContributions() {
        return ResponseEntity.ok(customerPortalService.getTontineContributions());
    }

    @GetMapping("/tontine/session/current")
    public ResponseEntity<CustomerTontineSessionDto> getCurrentTontineSession() {
        return ResponseEntity.ok(customerPortalService.getCurrentTontineSession());
    }

    @GetMapping("/tontine/sessions")
    public ResponseEntity<List<CustomerTontineSessionDto>> listJoinableTontineSessions() {
        return ResponseEntity.ok(customerPortalService.listJoinableTontineSessions());
    }

    @GetMapping("/tontine/packs")
    public ResponseEntity<List<com.optimize.elykia.tontine.web.dto.TontinePackDtos.PackView>> listPublishedTontinePacks(
            @RequestParam(required = false) Long sessionId) {
        return ResponseEntity.ok(customerPortalService.listPublishedTontinePacks(sessionId));
    }

    @GetMapping("/tontine/mobile-money-recipients")
    public ResponseEntity<CustomerMobileMoneyRecipientDto> getTontineJoinRecipients() {
        return ResponseEntity.ok(customerPortalService.getTontineJoinRecipients());
    }

    @PostMapping("/tontine/join")
    public ResponseEntity<CustomerTontineJoinResponse> joinTontineSession(
            @Valid @RequestBody CustomerTontineJoinRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(customerPortalService.joinTontineSession(request));
    }

    @PostMapping("/tontine/membership-fee/declare")
    public ResponseEntity<Map<String, Object>> declareMembershipFee(@RequestBody Map<String, String> body) {
        var payment = membershipFeePaymentService.declare(
                Long.valueOf(body.get("requestId")),
                body.get("mobileMoneyPhone"),
                body.get("mobileMoneyReference"));
        return ResponseEntity.status(HttpStatus.CREATED).body(Map.of(
                "paymentId", payment.getId(),
                "status", payment.getStatus().name(),
                "amount", payment.getAmount()));
    }

    @PostMapping("/tontine/membership-fee/automatic")
    public ResponseEntity<CustomerAutomaticPaymentDto> startMembershipFeePayment(@RequestBody Map<String, String> body) {
        return ResponseEntity.status(HttpStatus.CREATED).body(membershipFeePaymentService.start(
                Long.valueOf(body.get("requestId")),
                body.get("network"),
                body.get("phone")));
    }

    @GetMapping("/tontine/membership-fee/automatic/{id}")
    public ResponseEntity<CustomerAutomaticPaymentDto> membershipFeePaymentStatus(@PathVariable Long id) {
        return ResponseEntity.ok(membershipFeePaymentService.refresh(id));
    }

    @GetMapping("/tontine/contributions/{memberId}")
    public ResponseEntity<CustomerTontineContributionDetailDto> getTontineContribution(
            @PathVariable Long memberId) {
        return ResponseEntity.ok(customerPortalService.getTontineContribution(memberId));
    }

    @GetMapping("/tontine/contributions/{memberId}/pack-progress")
    public ResponseEntity<com.optimize.elykia.customer.web.dto.CustomerTontinePackProgressDto> getTontinePackProgress(
            @PathVariable Long memberId) {
        return ResponseEntity.ok(customerPortalService.getTontinePackProgress(memberId));
    }

    @GetMapping("/tontine/members/{memberId}/packs")
    public ResponseEntity<List<com.optimize.elykia.tontine.web.dto.TontinePackDtos.MemberPackView>> getTontineMemberPacks(
            @PathVariable Long memberId) {
        return ResponseEntity.ok(customerPortalService.getTontineMemberPacks(memberId));
    }

    @PutMapping("/tontine/members/{memberId}/packs/{packId}/choices")
    public ResponseEntity<List<com.optimize.elykia.tontine.web.dto.TontinePackDtos.PackSlotView>> updateTontinePackChoices(
            @PathVariable Long memberId,
            @PathVariable Long packId,
            @RequestBody com.optimize.elykia.tontine.web.dto.TontinePackDtos.UpdatePackChoicesRequest request) {
        return ResponseEntity.ok(customerPortalService.updateTontinePackChoices(
                memberId, packId, request != null ? request.choices() : null));
    }

    @GetMapping("/tontine/contributions/{memberId}/payments")
    public ResponseEntity<CustomerTontinePaymentPageDto> getTontineContributionPayments(
            @PathVariable Long memberId,
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "50") int size) {
        return ResponseEntity.ok(customerPortalService.getTontinePayments(memberId, page, size));
    }

    @GetMapping("/tontine/contributions/{memberId}/mobile-money-recipients")
    public ResponseEntity<CustomerMobileMoneyRecipientDto> getTontineMobileMoneyRecipients(
            @PathVariable Long memberId) {
        return ResponseEntity.ok(customerPortalService.getTontineMobileMoneyRecipients(memberId));
    }

    @PostMapping("/tontine/contributions/{memberId}/mobile-money")
    public ResponseEntity<CustomerTontinePaymentDto> submitTontineMobileMoney(
            @PathVariable Long memberId,
            @Valid @RequestBody CustomerTontineMobileMoneyRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(customerPortalService.submitTontineMobileMoney(memberId, request));
    }

    @GetMapping("/purchases/{id}/mobile-money-recipients")
    public ResponseEntity<CustomerMobileMoneyRecipientDto> getMobileMoneyRecipients(@PathVariable Long id) {
        return ResponseEntity.ok(customerPortalService.getMobileMoneyRecipients(id));
    }

    @GetMapping("/payments/collection-options")
    public ResponseEntity<PaymentCollectionOptionsDto> collectionOptions(@RequestParam double amount) {
        return ResponseEntity.ok(customerAutomaticPaymentService.options(amount));
    }

    @PostMapping("/payments/automatic")
    public ResponseEntity<CustomerAutomaticPaymentDto> startAutomaticPayment(
            @Valid @RequestBody CustomerAutomaticPaymentRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(customerAutomaticPaymentService.start(request));
    }

    @GetMapping("/payments/automatic/{purpose}/{id}")
    public ResponseEntity<CustomerAutomaticPaymentDto> automaticPaymentStatus(
            @PathVariable String purpose,
            @PathVariable Long id) {
        return ResponseEntity.ok(customerAutomaticPaymentService.refresh(purpose, id));
    }

    @PostMapping("/recoveries/mobile-money")
    public ResponseEntity<CustomerRecoveryDto> submitMobileMoney(@Valid @RequestBody CustomerMobileMoneyRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(customerPortalService.submitMobileMoney(request));
    }

    @PostMapping(value = "/payment-proofs", consumes = MediaType.MULTIPART_FORM_DATA_VALUE)
    public ResponseEntity<CustomerPaymentProofDto> uploadPaymentProof(
            @RequestPart("file") MultipartFile file,
            @RequestParam(required = false) Long replacesProofId) {
        Long clientId = customerContextService.requireClient(customerContextService.currentUsername()).getId();
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(paymentProofService.upload(clientId, file, replacesProofId));
    }

    @DeleteMapping("/payment-proofs/{id}")
    public ResponseEntity<Void> deletePaymentProof(@PathVariable Long id) {
        Long clientId = customerContextService.requireClient(customerContextService.currentUsername()).getId();
        paymentProofService.deleteUnlinkedOwned(clientId, id);
        return ResponseEntity.noContent().build();
    }

    @GetMapping("/articles/top-types")
    public ResponseEntity<List<CustomerArticleTypeDto>> getTopArticleTypes(
            @RequestParam(defaultValue = "10") int limit) {
        return ResponseEntity.ok(customerPortalService.getTopArticleTypes(limit));
    }

    @GetMapping("/articles")
    public ResponseEntity<List<CustomerArticleDto>> getArticles(
            @RequestParam(required = false) String search,
            @RequestParam(required = false) String category) {
        return ResponseEntity.ok(customerPortalService.getArticles(search, category));
    }

    @GetMapping("/articles/{articleId}/substitutes")
    public ResponseEntity<java.util.List<com.optimize.elykia.inventory.web.dto.ArticleSubstituteDto>> getSubstitutes(
            @PathVariable Long articleId,
            @RequestParam(required = false, defaultValue = "1") Integer quantity) {
        return ResponseEntity.ok(customerPortalService.getAvailableSubstitutes(articleId, quantity));
    }

    @GetMapping("/orders")
    public ResponseEntity<java.util.List<com.optimize.elykia.customer.web.dto.CustomerOrderViewDto>> getOrders() {
        return ResponseEntity.ok(customerOrderService.list());
    }

    @GetMapping("/orders/{id}")
    public ResponseEntity<com.optimize.elykia.customer.web.dto.CustomerOrderViewDto> getOrder(@PathVariable Long id) {
        return ResponseEntity.ok(customerOrderService.detail(id));
    }

    @PostMapping("/orders")
    public ResponseEntity<CustomerOrderResponse> submitOrder(@Valid @RequestBody CustomerOrderRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED).body(customerPortalService.submitOrder(request));
    }

    @GetMapping("/onboarding/status")
    public ResponseEntity<CustomerOnboardingStatusDto> getOnboardingStatus() {
        return ResponseEntity.ok(customerOnboardingService.getStatus());
    }

    @PostMapping("/onboarding/id-document")
    public ResponseEntity<CustomerOnboardingStatusDto> uploadIdDocument(
            @Valid @RequestBody CustomerIdDocumentRequest request) {
        return ResponseEntity.ok(customerOnboardingService.uploadIdDocument(request));
    }

    @GetMapping("/onboarding/mobile-money-recipients")
    public ResponseEntity<CustomerMobileMoneyRecipientDto> getInitialDepositRecipients() {
        return ResponseEntity.ok(customerOnboardingService.getInitialDepositRecipients());
    }

    @PostMapping("/onboarding/initial-deposit")
    public ResponseEntity<CustomerInitialDepositDto> submitInitialDeposit(
            @Valid @RequestBody CustomerInitialDepositRequest request) {
        return ResponseEntity.status(HttpStatus.CREATED)
                .body(customerOnboardingService.submitInitialDeposit(request));
    }

    @GetMapping("/onboarding/initial-deposit")
    public ResponseEntity<CustomerInitialDepositDto> getInitialDeposit() {
        return customerOnboardingService.getInitialDeposit()
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.noContent().build());
    }

    @GetMapping("/notifications")
    public ResponseEntity<List<CustomerNotificationDto>> listNotifications(
            @RequestParam(defaultValue = "50") int limit) {
        return ResponseEntity.ok(customerNotificationService.listMine(limit));
    }

    @GetMapping("/notifications/unread-count")
    public ResponseEntity<Map<String, Long>> unreadNotificationCount() {
        return ResponseEntity.ok(Map.of("count", customerNotificationService.unreadCountMine()));
    }

    @PostMapping("/notifications/{id}/read")
    public ResponseEntity<CustomerNotificationDto> markNotificationRead(@PathVariable Long id) {
        return ResponseEntity.ok(customerNotificationService.markRead(id));
    }

    @PostMapping("/notifications/read-all")
    public ResponseEntity<Map<String, Integer>> markAllNotificationsRead() {
        return ResponseEntity.ok(Map.of("updated", customerNotificationService.markAllRead()));
    }
}
