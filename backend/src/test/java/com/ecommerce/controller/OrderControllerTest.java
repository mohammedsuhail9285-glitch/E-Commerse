package com.ecommerce.controller;

import static org.mockito.ArgumentMatchers.any;
import static org.mockito.Mockito.when;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ecommerce.dto.OrderItemResponse;
import com.ecommerce.dto.OrderResponse;
import com.ecommerce.dto.ShippingAddressResponse;
import com.ecommerce.entity.OrderStatus;
import com.ecommerce.exception.InsufficientStockException;
import com.ecommerce.exception.ResourceNotFoundException;
import com.ecommerce.service.OrderService;
import com.ecommerce.service.OrderService.OrderPlacementResult;
import java.math.BigDecimal;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.autoconfigure.web.servlet.WebMvcTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(OrderController.class)
class OrderControllerTest {

    @Autowired
    private MockMvc mockMvc;

    @MockitoBean
    private OrderService orderService;

    @Test
    void placeOrderReturns201WhenRequestIsValid() throws Exception {
        OrderResponse order = sampleOrderResponse();
        when(orderService.placeOrder(any())).thenReturn(new OrderPlacementResult(order, true));

        String payload = """
                {
                  "idempotencyKey": "req-001",
                  "customerName": "Ananya Iyer",
                  "customerEmail": "ananya@example.com",
                  "customerPhone": "9876543210",
                  "shippingAddress": {
                    "addressLine1": "12 Residency Road",
                    "addressLine2": "Suite 4B",
                    "city": "Bengaluru",
                    "state": "Karnataka",
                    "postalCode": "560025",
                    "country": "India"
                  },
                  "items": [
                    { "productId": 8, "quantity": 2 }
                  ]
                }
                """;

        mockMvc.perform(post("/api/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.orderNumber").value("SHOP-2026-000001"))
                .andExpect(jsonPath("$.status").value("PLACED"))
                .andExpect(jsonPath("$.totalAmount").value(29998.00));
    }

    @Test
    void placeOrderReturns200OnIdempotentReplay() throws Exception {
        when(orderService.placeOrder(any()))
                .thenReturn(new OrderPlacementResult(sampleOrderResponse(), false));

        String payload = """
                {
                  "idempotencyKey": "req-001",
                  "customerName": "Ananya Iyer",
                  "customerEmail": "ananya@example.com",
                  "customerPhone": "9876543210",
                  "shippingAddress": {
                    "addressLine1": "12 Residency Road",
                    "city": "Bengaluru",
                    "state": "Karnataka",
                    "postalCode": "560025",
                    "country": "India"
                  },
                  "items": [
                    { "productId": 8, "quantity": 2 }
                  ]
                }
                """;

        mockMvc.perform(post("/api/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.orderNumber").value("SHOP-2026-000001"));
    }

    @Test
    void placeOrderReturns400OnInvalidCustomerAndAddressFields() throws Exception {
        String invalidPayload = """
                {
                  "customerName": "",
                  "customerEmail": "not-an-email",
                  "customerPhone": "12",
                  "shippingAddress": {
                    "addressLine1": "",
                    "city": "",
                    "state": "",
                    "postalCode": "!",
                    "country": ""
                  },
                  "items": []
                }
                """;

        mockMvc.perform(post("/api/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(invalidPayload))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.validationErrors.customerName").exists())
                .andExpect(jsonPath("$.validationErrors.customerEmail").exists())
                .andExpect(jsonPath("$.validationErrors.customerPhone").exists())
                .andExpect(jsonPath("$.validationErrors['shippingAddress.postalCode']").exists())
                .andExpect(jsonPath("$.validationErrors.items").exists());
    }

    @Test
    void placeOrderReturns409WhenStockIsInsufficient() throws Exception {
        when(orderService.placeOrder(any()))
                .thenThrow(new InsufficientStockException("Insufficient stock for 'Marshall Emberton II'."));

        String payload = """
                {
                  "customerName": "Ananya Iyer",
                  "customerEmail": "ananya@example.com",
                  "customerPhone": "9876543210",
                  "shippingAddress": {
                    "addressLine1": "12 Residency Road",
                    "city": "Bengaluru",
                    "state": "Karnataka",
                    "postalCode": "560025",
                    "country": "India"
                  },
                  "items": [
                    { "productId": 8, "quantity": 50 }
                  ]
                }
                """;

        mockMvc.perform(post("/api/orders")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(payload))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.status").value(409));
    }

    @Test
    void guestLookupReturnsOrderWhenEmailMatchesAnd404WhenMismatched() throws Exception {
        when(orderService.lookupGuestOrder("SHOP-2026-000001", "ananya@example.com"))
                .thenReturn(sampleOrderResponse());
        when(orderService.lookupGuestOrder("SHOP-2026-000001", "wrong@example.com"))
                .thenThrow(new ResourceNotFoundException("No order found matching order number and email."));

        mockMvc.perform(post("/api/orders/lookup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "orderNumber": "SHOP-2026-000001", "customerEmail": "ananya@example.com" }
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.orderNumber").value("SHOP-2026-000001"));

        mockMvc.perform(post("/api/orders/lookup")
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                { "orderNumber": "SHOP-2026-000001", "customerEmail": "wrong@example.com" }
                                """))
                .andExpect(status().isNotFound());
    }

    @Test
    void getOrderByNumberRequiresEmailParamAndListOrdersIsForbiddenByDefault() throws Exception {
        when(orderService.lookupGuestOrder("SHOP-2026-000001", "ananya@example.com"))
                .thenReturn(sampleOrderResponse());

        mockMvc.perform(get("/api/orders/SHOP-2026-000001"))
                .andExpect(status().isBadRequest());

        mockMvc.perform(get("/api/orders/SHOP-2026-000001").param("email", "ananya@example.com"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.orderNumber").value("SHOP-2026-000001"));

        mockMvc.perform(get("/api/orders"))
                .andExpect(status().isForbidden());
    }

    private static OrderResponse sampleOrderResponse() {
        return new OrderResponse(
                1L,
                "SHOP-2026-000001",
                OrderStatus.PLACED,
                "Ananya Iyer",
                "ananya@example.com",
                "9876543210",
                new ShippingAddressResponse(
                        "12 Residency Road",
                        "Suite 4B",
                        "Bengaluru",
                        "Karnataka",
                        "560025",
                        "India"
                ),
                2,
                new BigDecimal("29998.00"),
                new BigDecimal("29998.00"),
                List.of(new OrderItemResponse(
                        1L,
                        8L,
                        "Marshall Emberton II Portable Speaker",
                        "AUD-MAR-EMB2",
                        "Marshall",
                        "https://example.com/speaker.jpg",
                        new BigDecimal("14999.00"),
                        2,
                        new BigDecimal("29998.00")
                )),
                Instant.parse("2026-12-02T15:00:00Z"),
                Instant.parse("2026-12-02T15:00:00Z")
        );
    }
}
