package com.example.banking;

import javax.sql.DataSource;
import java.io.IOException;
import java.io.InputStream;
import java.nio.charset.StandardCharsets;
import java.sql.Connection;
import java.sql.SQLException;

public final class SchemaInitializer {
    private SchemaInitializer() {}

    public static void initialize(DataSource dataSource) {
        executeResource(dataSource, "/db/schema.sql");
    }

    public static void seed(DataSource dataSource) {
        executeResource(dataSource, "/db/seed.sql");
    }

    private static void executeResource(DataSource dataSource, String resource) {
        try (InputStream stream = SchemaInitializer.class.getResourceAsStream(resource)) {
            if (stream == null) throw new IllegalStateException("Missing " + resource);
            String ddl = new String(stream.readAllBytes(), StandardCharsets.UTF_8);
            try (Connection connection = dataSource.getConnection(); var statement = connection.createStatement()) {
                for (String command : ddl.split(";")) {
                    if (!command.isBlank()) statement.execute(command);
                }
            }
        } catch (IOException | SQLException e) {
            throw new IllegalStateException("Could not execute database resource " + resource, e);
        }
    }
}
