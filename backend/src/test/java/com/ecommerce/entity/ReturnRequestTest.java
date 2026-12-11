package com.ecommerce.entity;

import static org.junit.jupiter.api.Assertions.*;
import java.time.Instant;
import org.junit.jupiter.api.Test;

class ReturnRequestTest {
    @Test void decisionsRequireReasonAndTransitionsAreOneWay(){
        ReturnRequest request=new ReturnRequest(new SellerOrder(),new User(),ReturnReason.DAMAGED,"item damaged");
        User admin=new User();
        assertThrows(IllegalArgumentException.class,()->request.decide(admin,true," ",Instant.now()));
        request.decide(admin,true,"Condition verified",Instant.now());
        assertEquals(ReturnStatus.APPROVED,request.getStatus());
        request.receive(Instant.now());
        request.inspect("Inspected and approved",Instant.now());
        request.beginRefund();
        request.refundProcessed();
        assertEquals(ReturnStatus.REFUNDED,request.getStatus());
        assertThrows(IllegalStateException.class,request::beginRefund);
    }
    @Test void customerMayCancelOnlyUnreviewedRequest(){
        ReturnRequest request=new ReturnRequest(new SellerOrder(),new User(),ReturnReason.INCORRECT,"wrong item");
        request.cancel();
        assertEquals(ReturnStatus.CANCELLED,request.getStatus());
        assertThrows(IllegalStateException.class,request::cancel);
    }
}
