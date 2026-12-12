package com.ecommerce.service;

import static org.assertj.core.api.Assertions.assertThat;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import com.ecommerce.dto.HealthResponse;
import java.sql.Connection;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import javax.sql.DataSource;
import org.junit.jupiter.api.Test;

class HealthServiceTest {

    @Test
    void checkLivenessReturnsProcessOnlyWithoutDatabaseDetails() {
        HealthService service = new HealthService(mock(DataSource.class));

        HealthResponse response = service.checkLiveness();

        assertThat(response.status()).isEqualTo("UP");
        assertThat(response.service()).isEqualTo("ecommerce-backend");
        assertThat(response.message()).isEqualTo("Backend process is alive.");
        assertThat(response.database()).isNull();
    }

    @Test
    void checkHealthReturnsUpWithOnlySafeStatusWhenConnected() throws Exception {
        DataSource dataSource = mock(DataSource.class);
        Connection connection = mock(Connection.class);
        PreparedStatement statement = mock(PreparedStatement.class);
        ResultSet resultSet = mock(ResultSet.class);

        when(dataSource.getConnection()).thenReturn(connection);
        when(connection.prepareStatement("SELECT 1")).thenReturn(statement);
        when(statement.executeQuery()).thenReturn(resultSet);
        when(resultSet.next()).thenReturn(true);
        when(resultSet.getInt(1)).thenReturn(1);

        HealthService service = new HealthService(dataSource);

        HealthResponse response = service.checkHealth();

        assertThat(response.status()).isEqualTo("UP");
        assertThat(response.service()).isEqualTo("ecommerce-backend");
        assertThat(response.database().status()).isEqualTo("UP");
        assertThat(response.message()).doesNotContain("jdbc:", "PostgreSQL", "neondb", "localhost");
    }

    @Test
    void checkHealthReturnsDegradedAndHidesConnectionDetailsWhenConnectionFails() throws Exception {
        DataSource dataSource = mock(DataSource.class);

        when(dataSource.getConnection()).thenThrow(
                new SQLException(
                        "FATAL: password authentication failed for user local_user at 127.0.0.1:5432; password=mySecret123"
                )
        );

        HealthService service = new HealthService(dataSource);

        HealthResponse response = service.checkHealth();

        assertThat(response.status()).isEqualTo("DEGRADED");
        assertThat(response.service()).isEqualTo("ecommerce-backend");
        assertThat(response.database().status()).isEqualTo("DOWN");
        assertThat(response.message()).doesNotContain(
                "mySecret123",
                "local_user",
                "127.0.0.1",
                "FATAL",
                "password",
                "jdbc:"
        );
    }

    @Test
    void maskSensitiveDataRedactsUriCredentialsAndPasswordKeyValues() {
        String masked = HealthService.maskSensitiveData(
                "Connection failed to jdbc:postgresql://local_user:SuperSecret@127.0.0.1:5432/ecommerce_db?password=AnotherSecret"
        );

        assertThat(masked).doesNotContain("SuperSecret", "AnotherSecret", "local_user");
        assertThat(masked).contains("jdbc:postgresql://***@127.0.0.1:5432/ecommerce_db?password=***");
    }
}
