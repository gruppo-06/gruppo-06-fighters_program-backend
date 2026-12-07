package it.fightersprogram;

import static org.junit.jupiter.api.Assertions.assertEquals;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.jdbc.core.JdbcTemplate;

@SpringBootTest
class PlayerResetMigrationTest {

    @Autowired
    private JdbcTemplate jdbcTemplate;

    @Test
    void theResetKeepsTheCatalog() {
        assertEquals(80, count("card"));
        assertEquals(15, count("effect_card"));
        assertEquals(true, count("pack") > 0);
        assertEquals(true, count("subcard") > 0);
    }

    @Test
    void theResetHasBeenApplied() {
        Integer applied = jdbcTemplate.queryForObject(
                "SELECT count(*) FROM flyway_schema_history WHERE script = 'V16__reset_players.sql' AND success",
                Integer.class);
        assertEquals(1, applied);
    }

    private int count(String table) {
        return jdbcTemplate.queryForObject("SELECT count(*) FROM " + table, Integer.class);
    }
}
