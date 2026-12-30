package es.e1sordo.worknote.configuration;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.io.TempDir;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.jdbc.datasource.SingleConnectionDataSource;

import java.nio.file.Path;
import java.sql.DriverManager;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

class WorklogSchemaMigrationTest {

    @TempDir
    Path tempDir;

    @Test
    void addsMissingColumnWithoutChangingWorklogsAndCanRunAgain() throws Exception {
        final String url = "jdbc:sqlite:" + tempDir.resolve("legacy.db");
        try (var connection = DriverManager.getConnection(url)) {
            final var dataSource = new SingleConnectionDataSource(connection, true);
            try (var statement = connection.createStatement()) {
                statement.execute("CREATE TABLE worklogs (id INTEGER PRIMARY KEY, synced BOOLEAN NOT NULL DEFAULT FALSE)");
                statement.execute("INSERT INTO worklogs (id, synced) VALUES (1, TRUE)");
            }

            final JdbcTemplate jdbcTemplate = new JdbcTemplate(dataSource);
            final WorklogSchemaMigration migration = new WorklogSchemaMigration(jdbcTemplate);
            migration.run(null);

            assertFalse(jdbcTemplate.queryForObject(
                    "SELECT modified_after_sync FROM worklogs WHERE id = 1", Boolean.class));
            assertTrue(jdbcTemplate.queryForObject("SELECT synced FROM worklogs WHERE id = 1", Boolean.class));

            jdbcTemplate.update("UPDATE worklogs SET modified_after_sync = TRUE WHERE id = 1");
            assertDoesNotThrow(() -> migration.run(null));
            assertTrue(jdbcTemplate.queryForObject(
                    "SELECT modified_after_sync FROM worklogs WHERE id = 1", Boolean.class));
        }
    }
}
