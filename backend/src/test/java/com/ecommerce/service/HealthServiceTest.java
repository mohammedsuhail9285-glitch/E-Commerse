package com.ecommerce.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.ecommerce.dto.HealthResponse;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;

class HealthServiceTest {

    @Test
    void checkHealthReturnsUpAndSanitizesJdbcUrlWhenConnected() throws Exception {
        DataSource dataSource = mock(DataSource.class);
        Connection connection = mock(Connection.class);
        PreparedStatement statement = mock(PreparedStatement.class);
        ResultSet resultSet = mock(ResultSet.class);
        DatabaseMetaData metaData = mock(DatabaseMetaData.class);

        when(dataSource.getConnection()).thenReturn(connection);
        when(connection.prepareStatement("SELECT 1, current_database()")).thenReturn(statement);
        when(statement.executeQuery()).thenReturn(resultSet);
        when(resultSet.next()).thenReturn(true);
        when(resultSet.getInt(1)).thenReturn(1);
        when(resultSet.getString(2)).thenReturn("ecommerce_db");
        when(connection.getMetaData()).thenReturn(metaData);
        when(metaData.getDatabaseProductName()).thenReturn("PostgreSQL");
        when(metaData.getDatabaseProductVersion()).thenReturn("19.0");
        when(metaData.getURL()).thenReturn("jdbc:postgresql://localhost:5432/ecommerce_db?user=postgres&password=secret");

        HealthService service = new HealthService(
                dataSource,
                "jdbc:postgresql://localhost:5432/ecommerce_db?password=secret"
        );

        HealthResponse response = service.checkHealth();

        assertThat(response.status()).isEqualTo("UP");
        assertThat(response.database().status()).isEqualTo("UP");
        assertThat(response.database().databaseProduct()).isEqualTo("PostgreSQL");
        assertThat(response.database().databaseVersion()).isEqualTo("19.0");
        assertThat(response.database().databaseName()).isEqualTo("ecommerce_db");
        assertThat(response.database().url()).isEqualTo("jdbc:postgresql://localhost:5432/ecommerce_db");
        assertThat(response.database().url()).doesNotContain("secret");
        assertThat(response.database().error()).isNull();
    }

    @Test
    void checkHealthReturnsDegradedAndMasksSensitiveDataWhenConnectionFails() throws Exception {
        DataSource dataSource = mock(DataSource.class);

        when(dataSource.getConnection()).thenThrow(
                new SQLException("FATAL: password authentication failed; password=mySecret123")
        );

        HealthService service = new HealthService(
                dataSource,
                "jdbc:postgresql://postgres:mySecret123@localhost:5432/ecommerce_db?sslmode=disable"
        );

        HealthResponse response = service.checkHealth();

        assertThat(response.status()).isEqualTo("DEGRADED");
        assertThat(response.database().status()).isEqualTo("DOWN");
        assertThat(response.database().databaseProduct()).isEqualTo("PostgreSQL");
        assertThat(response.database().databaseName()).isEqualTo("ecommerce_db");
        assertThat(response.database().url()).isEqualTo("jdbc:postgresql://localhost:5432/ecommerce_db");
        assertThat(response.database().error()).doesNotContain("mySecret123");
        assertThat(response.database().error()).contains("password=***");
    }
}
