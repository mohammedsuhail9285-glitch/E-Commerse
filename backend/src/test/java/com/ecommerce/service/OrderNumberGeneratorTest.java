package com.ecommerce.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.JdbcTemplate;

class OrderNumberGeneratorTest {

    @Test
    void nextOrderNumberFormatsSequenceValueWithYearAndZeroPadding() {
        JdbcTemplate jdbcTemplate = mock(JdbcTemplate.class);
        when(jdbcTemplate.queryForObject("SELECT nextval('order_number_seq')", Long.class))
                .thenReturn(1L, 42L);

        OrderNumberGenerator generator = new OrderNumberGenerator(jdbcTemplate);

        assertThat(generator.nextOrderNumber()).matches("^SHOP-\\d{4}-000001$");
        assertThat(generator.nextOrderNumber()).matches("^SHOP-\\d{4}-000042$");
    }
}
