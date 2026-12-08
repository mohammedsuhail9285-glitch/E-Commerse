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
                        "FATAL: password authentication failed for user neondb_owner at ep-hidden.ap-southeast-1.aws.neon.tech; password=mySecret123"
                )
        );

        HealthService service = new HealthService(dataSource);

        HealthResponse response = service.checkHealth();

        assertThat(response.status()).isEqualTo("DEGRADED");
        assertThat(response.service()).isEqualTo("ecommerce-backend");
        assertThat(response.database().status()).isEqualTo("DOWN");
        assertThat(response.message()).doesNotContain(
                "mySecret123",
                "neondb_owner",
                "neon.tech",
                "FATAL",
                "password",
                "jdbc:"
        );
    }

    @Test
    void maskSensitiveDataRedactsUriCredentialsAndPasswordKeyValues() {
        String masked = HealthService.maskSensitiveData(
                "Connection failed to jdbc:postgresql://neondb_owner:SuperSecret@ep-1.neon.tech/neondb?password=AnotherSecret"
        );

        assertThat(masked).doesNotContain("SuperSecret", "AnotherSecret", "neondb_owner");
        assertThat(masked).contains("jdbc:postgresql://***@ep-1.neon.tech/neondb?password=***");
    }
}
