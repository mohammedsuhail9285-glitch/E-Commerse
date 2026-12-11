package com.ecommerce.entity;

import static org.junit.jupiter.api.Assertions.*;
import java.math.BigDecimal;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class RefundTest {
    @Test void codRefundRequiresEvidenceBeforeConfirmedState(){
        ReturnRequest request=new ReturnRequest(new SellerOrder(),new User(),ReturnReason.DAMAGED,"damage");
        User admin=new User(); Refund refund=new Refund(request,new BigDecimal("50.00"),RefundMethod.COD_MANUAL,"return:1",admin,Instant.now());
        assertThrows(IllegalArgumentException.class,()->refund.confirmManual(admin," ",Instant.now()));
        refund.confirmManual(admin,"manual-transfer-voucher-1",Instant.now());
        assertEquals(RefundStatus.PROCESSED,refund.getStatus());
    }
    @Test void providerRefundCanRemainUnknownAndCannotBeSilentlyReplayed(){
        ReturnRequest request=new ReturnRequest(new SellerOrder(),new User(),ReturnReason.DAMAGED,"damage");
        Refund refund=new Refund(request,new BigDecimal("50.00"),RefundMethod.RAZORPAY,"return:2",new User(),Instant.now());
        refund.processing(); refund.providerResult(RefundStatus.UNKNOWN,"timeout",Instant.now());
        assertEquals(RefundStatus.UNKNOWN,refund.getStatus());
        assertThrows(IllegalStateException.class,refund::processing);
    }
}
