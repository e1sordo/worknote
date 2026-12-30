package es.e1sordo.worknote.configuration;

import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.boot.ApplicationArguments;
import org.springframework.boot.ApplicationRunner;
import org.springframework.jdbc.BadSqlGrammarException;
import org.springframework.jdbc.UncategorizedSQLException;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class WorklogSchemaMigration implements ApplicationRunner {

    private static final String ADD_MODIFIED_AFTER_SYNC_SQL =
            "ALTER TABLE worklogs ADD COLUMN modified_after_sync BOOLEAN NOT NULL DEFAULT FALSE";

    private final JdbcTemplate jdbcTemplate;

    @Override
    public void run(ApplicationArguments args) {
        try {
            jdbcTemplate.queryForList("SELECT modified_after_sync FROM worklogs WHERE 1 = 0");
        } catch (BadSqlGrammarException | UncategorizedSQLException exception) {
            log.info("Adding the missing worklogs.modified_after_sync column");
            jdbcTemplate.execute(ADD_MODIFIED_AFTER_SYNC_SQL);
        }
    }
}
