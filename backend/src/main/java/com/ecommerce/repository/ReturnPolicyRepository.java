package com.ecommerce.repository;

import com.ecommerce.entity.ReturnPolicy;
import com.ecommerce.entity.ReturnPolicyScope;
import java.util.Optional;
import org.springframework.data.jpa.repository.JpaRepository;

public interface ReturnPolicyRepository extends JpaRepository<ReturnPolicy, Long> {
    Optional<ReturnPolicy> findByScopeAndCategory(ReturnPolicyScope scope, String category);
    Optional<ReturnPolicy> findByScopeAndProductId(ReturnPolicyScope scope, Long productId);
    Optional<ReturnPolicy> findByScopeKey(String scopeKey);
}
