package com.example.app;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.Test;
import org.testcontainers.containers.PostgreSQLContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.ResultSet;
import java.sql.Statement;
import java.util.HashMap;
import java.util.Map;

import static org.assertj.core.api.Assertions.assertThat;

@Testcontainers
class NoteMigrationTest {

    @Container
    static final PostgreSQLContainer<?> POSTGRES = new PostgreSQLContainer<>("postgres:16");

    @Test
    void flywayCreatesNotesTable() throws Exception {
        Flyway flyway = Flyway.configure()
                .dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                .locations("classpath:db/migration")
                .load();
        flyway.migrate();

        Map<String, String> columns = new HashMap<>();
        try (Connection connection = DriverManager.getConnection(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
             Statement statement = connection.createStatement();
             ResultSet resultSet = statement.executeQuery(
                     "select column_name, data_type from information_schema.columns where table_name = 'notes'")) {
            while (resultSet.next()) {
                columns.put(resultSet.getString("column_name"), resultSet.getString("data_type"));
            }
        }

        assertThat(columns).containsKeys("id", "title", "content", "created_at", "updated_at");
        assertThat(columns.get("title")).isEqualTo("character varying");
        assertThat(columns.get("content")).isEqualTo("text");
        assertThat(columns.get("created_at")).isEqualTo("timestamp with time zone");
        assertThat(columns.get("updated_at")).isEqualTo("timestamp with time zone");
    }
}
