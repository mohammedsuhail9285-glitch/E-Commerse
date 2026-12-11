package com.ecommerce.service;

import com.ecommerce.exception.BadRequestException;
import com.ecommerce.exception.PaymentGatewayException;
import com.razorpay.Order;
import com.razorpay.RazorpayClient;
import com.razorpay.RazorpayException;
import com.razorpay.Refund;
import com.razorpay.Utils;
import org.json.JSONObject;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

/**
 * Official Razorpay Java SDK integration reading credentials strictly from environment properties.
 */
@Service
public class RazorpaySdkGateway implements RazorpayGateway {

    private static final Logger log = LoggerFactory.getLogger(RazorpaySdkGateway.class);

    private final String keyId;
    private final String keySecret;
    private final String webhookSecret;

    public RazorpaySdkGateway(
            @Value("${app.payments.razorpay.key-id:}") String keyId,
            @Value("${app.payments.razorpay.key-secret:}") String keySecret,
            @Value("${app.payments.razorpay.webhook-secret:}") String webhookSecret
    ) {
        this.keyId = keyId == null ? "" : keyId.trim();
        this.keySecret = keySecret == null ? "" : keySecret.trim();
        this.webhookSecret = webhookSecret == null ? "" : webhookSecret.trim();
    }

    @Override
    public boolean isCheckoutConfigured() {
        return !keyId.isEmpty() && !keySecret.isEmpty();
    }

    @Override
    public boolean isWebhookConfigured() {
        return !webhookSecret.isEmpty();
    }

    @Override
    public String getPublicKeyId() {
        return keyId;
    }

    @Override
    public String createOrder(long amountPaise, String currency, String receiptOrderNumber) {
        if (!isCheckoutConfigured()) {
            throw new BadRequestException(
                    "Razorpay Test Mode credentials are not configured on the backend."
            );
        }
        try {
            RazorpayClient client = new RazorpayClient(keyId, keySecret);
            JSONObject orderRequest = new JSONObject();
            orderRequest.put("amount", amountPaise);
            orderRequest.put("currency", currency);
            orderRequest.put("receipt", receiptOrderNumber);
            orderRequest.put("payment_capture", 1);

            Order created = client.orders.create(orderRequest);
            String razorpayOrderId = created.get("id");
            if (razorpayOrderId == null || razorpayOrderId.isBlank()) {
                throw new PaymentGatewayException("Razorpay did not return a valid order ID.");
            }
            return razorpayOrderId;
        } catch (RazorpayException ex) {
            log.warn("Razorpay order creation failed for receipt {}: {}", receiptOrderNumber, ex.getMessage());
            throw new PaymentGatewayException(
                    "Unable to initialize payment with Razorpay right now. Please try again.",
                    ex
            );
        }
    }

    @Override
    public boolean verifyPaymentSignature(
            String razorpayOrderId,
            String razorpayPaymentId,
            String razorpaySignature
    ) {
        if (!isCheckoutConfigured()
                || razorpayOrderId == null || razorpayOrderId.isBlank()
                || razorpayPaymentId == null || razorpayPaymentId.isBlank()
                || razorpaySignature == null || razorpaySignature.isBlank()) {
            return false;
        }
        try {
            JSONObject attributes = new JSONObject();
            attributes.put("razorpay_order_id", razorpayOrderId.trim());
            attributes.put("razorpay_payment_id", razorpayPaymentId.trim());
            attributes.put("razorpay_signature", razorpaySignature.trim());
            return Utils.verifyPaymentSignature(attributes, keySecret);
        } catch (RazorpayException ex) {
            log.warn("Razorpay signature verification error for order {}: {}", razorpayOrderId, ex.getMessage());
            return false;
        }
    }

    @Override
    public boolean verifyWebhookSignature(String rawPayload, String signatureHeader) {
        if (!isWebhookConfigured()
                || rawPayload == null || rawPayload.isEmpty()
                || signatureHeader == null || signatureHeader.isBlank()) {
            return false;
        }
        try {
            return Utils.verifyWebhookSignature(rawPayload, signatureHeader.trim(), webhookSecret);
        } catch (RazorpayException ex) {
            log.warn("Razorpay webhook signature verification error: {}", ex.getMessage());
            return false;
        }
    }

    @Override
    public RefundResult createRefund(String paymentId, long amountPaise, String idempotencyKey) {
        if(!isCheckoutConfigured()) throw new PaymentGatewayException("Razorpay refund credentials are not configured.");
        try {
            RazorpayClient client=new RazorpayClient(keyId,keySecret);
            JSONObject body=new JSONObject(); body.put("amount",amountPaise);
            body.put("notes",new JSONObject().put("shopsphere_refund_key",idempotencyKey));
            Refund result=client.payments.refund(paymentId,body);
            return new RefundResult(result.get("id"),result.get("status"));
        } catch(RazorpayException ex) {
            throw new PaymentGatewayException("Razorpay refund outcome is uncertain; reconcile before retrying.",ex);
        }
    }

    @Override
    public RefundResult findRefundByIdempotencyKey(String paymentId,String idempotencyKey) {
        if(!isCheckoutConfigured()) throw new PaymentGatewayException("Razorpay refund credentials are not configured.");
        try {
            RazorpayClient client=new RazorpayClient(keyId,keySecret);
            for(Refund refund:client.payments.fetchAllRefunds(paymentId)) {
                Object notes=refund.get("notes");
                if(notes instanceof JSONObject json && idempotencyKey.equals(json.optString("shopsphere_refund_key")))
                    return new RefundResult(refund.get("id"),refund.get("status"));
            }
            return null;
        } catch(RazorpayException ex) {
            throw new PaymentGatewayException("Unable to reconcile refund with Razorpay.",ex);
        }
    }
}
