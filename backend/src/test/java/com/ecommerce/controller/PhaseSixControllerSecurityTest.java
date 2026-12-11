package com.ecommerce.controller;

import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.csrf;
import static org.springframework.security.test.web.servlet.request.SecurityMockMvcRequestPostProcessors.user;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import com.ecommerce.config.SecurityConfig;
import com.ecommerce.dto.PagedResponse;
import com.ecommerce.dto.ProductReviewResponse;
import com.ecommerce.dto.UnreadNotificationCountResponse;
import com.ecommerce.entity.ProductReviewStatus;
import com.ecommerce.entity.Role;
import com.ecommerce.entity.User;
import com.ecommerce.security.JwtAuthenticationFilter;
import com.ecommerce.security.JwtService;
import com.ecommerce.security.RestAccessDeniedHandler;
import com.ecommerce.security.RestAuthenticationEntryPoint;
import com.ecommerce.security.ShopSphereUserDetails;
import com.ecommerce.security.ShopSphereUserDetailsService;
import com.ecommerce.security.TokenRevocationService;
import com.ecommerce.service.NotificationService;
import com.ecommerce.service.ProductReviewService;
import java.time.Instant;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.webmvc.test.autoconfigure.WebMvcTest;
import org.springframework.context.annotation.Import;
import org.springframework.test.context.bean.override.mockito.MockitoBean;
import org.springframework.test.web.servlet.MockMvc;

@WebMvcTest(controllers = {
        ProductReviewController.class, SellerReviewController.class,
        AdminReviewController.class, NotificationController.class
})
@Import({SecurityConfig.class, JwtAuthenticationFilter.class, JwtService.class,
        TokenRevocationService.class, RestAuthenticationEntryPoint.class, RestAccessDeniedHandler.class})
class PhaseSixControllerSecurityTest {

    @Autowired MockMvc mockMvc;
    @MockitoBean ProductReviewService reviews;
    @MockitoBean NotificationService notifications;
    @MockitoBean ShopSphereUserDetailsService userDetailsService;

    @Test
    void customerReviewRoutesRequireCustomerRoleAndSellerAdminViewsAreScoped() throws Exception {
        ShopSphereUserDetails customer = principal(7L, Role.CUSTOMER);
        ShopSphereUserDetails seller = principal(8L, Role.SELLER);
        ShopSphereUserDetails admin = principal(1L, Role.ADMIN);
        when(reviews.myReviews(7L, 0, 20)).thenReturn(emptyPage());
        when(reviews.sellerReviews(8L, 0, 20)).thenReturn(emptyPage());
        when(reviews.adminReviews(null, 0, 20)).thenReturn(emptyPage());
        when(reviews.publicReviews(4L, 0, 10)).thenReturn(emptyPage());

        mockMvc.perform(get("/api/reviews/mine")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/reviews/mine").with(user(seller))).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/reviews/mine").with(user(customer))).andExpect(status().isOk());
        mockMvc.perform(get("/api/seller/reviews").with(user(customer))).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/seller/reviews").with(user(seller))).andExpect(status().isOk());
        mockMvc.perform(get("/api/admin/reviews").with(user(seller))).andExpect(status().isForbidden());
        mockMvc.perform(get("/api/admin/reviews").with(user(admin))).andExpect(status().isOk());
        mockMvc.perform(get("/api/products/4/reviews")).andExpect(status().isOk());
        verify(reviews).sellerReviews(8L, 0, 20);
    }

    @Test
    void notificationAccessAndReviewModerationRequireAuthenticationAndCorrectRole() throws Exception {
        ShopSphereUserDetails customer = principal(7L, Role.CUSTOMER);
        ShopSphereUserDetails seller = principal(8L, Role.SELLER);
        ShopSphereUserDetails admin = principal(1L, Role.ADMIN);
        when(notifications.unreadCount(7L)).thenReturn(new UnreadNotificationCountResponse(0));
        ProductReviewResponse approved = new ProductReviewResponse(
                14L, 4L, null, "Product", "Verified purchaser", 5, "Excellent", "Great.",
                ProductReviewStatus.APPROVED, null, true, Instant.now(), Instant.now(), Instant.now());
        when(reviews.approve(14L, 1L)).thenReturn(approved);

        mockMvc.perform(get("/api/notifications")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/notifications/unread-count").with(user(customer))).andExpect(status().isOk());
        mockMvc.perform(post("/api/admin/reviews/14/approve").with(user(seller)).with(csrf()))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/admin/reviews/14/approve").with(user(admin)))
                .andExpect(status().isForbidden());
        mockMvc.perform(post("/api/admin/reviews/14/approve").with(user(admin)).with(csrf()))
                .andExpect(status().isOk());
        verify(reviews).approve(14L, 1L);
    }

    private static PagedResponse<ProductReviewResponse> emptyPage() {
        return new PagedResponse<>(List.of(), 0, 20, 0, 0, true, true);
    }

    private static ShopSphereUserDetails principal(Long id, Role role) {
        User user = new User();
        user.setId(id);
        user.setEmail("phase6-" + id + "@shopsphere.test");
        user.setFullName("Phase 6 User");
        user.setPasswordHash("not-used");
        user.setRole(role);
        user.setActive(true);
        return new ShopSphereUserDetails(user);
    }
}
