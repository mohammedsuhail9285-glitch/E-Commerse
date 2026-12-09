package com.ecommerce;

import org.junit.jupiter.api.Test;
import org.springframework.boot.test.context.SpringBootTest;

@SpringBootTest(properties = {
        "app.seed.enabled=false",
        "app.orders.sequence-init=false",
        "app.security.admin-init=false",
        "app.payments.expiration-job-enabled=false",
        "spring.flyway.enabled=false",
        "spring.jpa.hibernate.ddl-auto=none",
        "spring.jpa.properties.hibernate.boot.allow_jdbc_metadata_access=false",
        "spring.jpa.properties.jakarta.persistence.database-product-name=PostgreSQL",
        "spring.jpa.properties.jakarta.persistence.database-major-version=19",
        "spring.datasource.hikari.initialization-fail-timeout=-1"
})
class EcommerceApplicationTests {

    @Test
    void contextLoads() {
    }
}
