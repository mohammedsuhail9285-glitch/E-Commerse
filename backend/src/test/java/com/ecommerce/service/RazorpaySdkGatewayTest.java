package com.ecommerce.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.assertj.core.api.Assertions.assertThatThrownBy;

import java.nio.charset.StandardCharsets;
import javax.crypto.Mac;
import javax.crypto.spec.SecretKeySpec;
import org.junit.jupiter.api.Test;
import com.ecommerce.exception.BadRequestException;

class RazorpaySdkGatewayTest {

    @Test
    void missingSandboxCredentialsDoNotCreateOrdersOrEnableGatewayOperations() {
        RazorpaySdkGateway gateway = new RazorpaySdkGateway("", "", "");

        assertThat(gateway.isCheckoutConfigured()).isFalse();
        assertThat(gateway.isWebhookConfigured()).isFalse();
        assertThat(gateway.getPublicKeyId()).isEmpty();
        assertThat(gateway.verifyPaymentSignature("order_dummy", "pay_dummy", "sig_dummy")).isFalse();
        assertThat(gateway.verifyWebhookSignature("{\"event\":\"payment.captured\"}", "sig_dummy")).isFalse();
        assertThatThrownBy(() -> gateway.createOrder(10000L, "INR", "SHOP-DUMMY"))
                .isInstanceOf(BadRequestException.class)
                .hasMessageContaining("Test Mode credentials");
    }

    @Test
    void verifyPaymentAndWebhookSignaturesUseHmacSha256WithSdk() throws Exception {
        String keySecret = "test_secret_not_real_123456";
        String webhookSecret = "webhook_secret_not_real_789";

        RazorpaySdkGateway gateway = new RazorpaySdkGateway(
                "rzp_test_dummy_id",
                keySecret,
                webhookSecret
        );

        String orderId = "order_9A33XWu170gUtm";
        String paymentId = "pay_29QQoUBi66xm2f";
        String validSignature = hmacSha256Hex(orderId + "|" + paymentId, keySecret);

        assertThat(gateway.isCheckoutConfigured()).isTrue();
        assertThat(gateway.isWebhookConfigured()).isTrue();
        assertThat(gateway.verifyPaymentSignature(orderId, paymentId, validSignature)).isTrue();
        assertThat(gateway.verifyPaymentSignature(orderId, paymentId, "invalid_hex_sig")).isFalse();
        assertThat(gateway.verifyPaymentSignature("other_order", paymentId, validSignature)).isFalse();

        String webhookBody = "{\"event\":\"payment.captured\"}";
        String validHookSig = hmacSha256Hex(webhookBody, webhookSecret);
        assertThat(gateway.verifyWebhookSignature(webhookBody, validHookSig)).isTrue();
        assertThat(gateway.verifyWebhookSignature(webhookBody + " ", validHookSig)).isFalse();
    }

    private static String hmacSha256Hex(String data, String secret) throws Exception {
        Mac mac = Mac.getInstance("HmacSHA256");
        mac.init(new SecretKeySpec(secret.getBytes(StandardCharsets.UTF_8), "HmacSHA256"));
        byte[] digest = mac.doFinal(data.getBytes(StandardCharsets.UTF_8));
        StringBuilder sb = new StringBuilder(digest.length * 2);
        for (byte b : digest) {
            sb.append(String.format("%02x", b));
        }
        return sb.toString();
    }
}
