package it.fightersprogram;

import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.Base64;
import java.util.List;
import java.util.stream.Collectors;

import org.springframework.jdbc.core.JdbcTemplate;

import com.jayway.jsonpath.JsonPath;

final class TestDecks {

    static final int EFFECTS_PER_DECK = 2;

    private TestDecks() {
    }

    static List<Long> cardIds(JdbcTemplate jdbcTemplate, String rarity, int count) {
        return jdbcTemplate.queryForList("""
                SELECT c.id FROM card c JOIN rarity r ON r.id = c.rarity_id
                WHERE r.name = ? AND c.code NOT LIKE 'Z%' ORDER BY c.code LIMIT ?
                """, Long.class, rarity, count);
    }

    static long legendaryCardId(JdbcTemplate jdbcTemplate, String faction) {
        return jdbcTemplate.queryForObject("""
                SELECT c.id FROM card c JOIN rarity r ON r.id = c.rarity_id JOIN faction f ON f.id = c.faction_id
                WHERE r.name = 'Leggendaria' AND f.name = ?
                """, Long.class, faction);
    }

    static String cardName(JdbcTemplate jdbcTemplate, long cardId) {
        return jdbcTemplate.queryForObject("SELECT name FROM card WHERE id = ?", String.class, cardId);
    }

    static long cardId(JdbcTemplate jdbcTemplate, String code) {
        return jdbcTemplate.queryForObject("SELECT id FROM card WHERE code = ?", Long.class, code);
    }

    static List<Long> starterDeck(JdbcTemplate jdbcTemplate) {
        List<Long> deck = new ArrayList<>(cardIds(jdbcTemplate, "Rara", 2));
        deck.addAll(cardIds(jdbcTemplate, "Comune", 8));
        return deck;
    }

    static String body(String name, List<Long> cardIds) {
        return body(name, cardIds, List.of());
    }

    static String body(JdbcTemplate jdbcTemplate, String token, String name, List<Long> cardIds) {
        return body(name, cardIds, ownedEffects(jdbcTemplate, token).subList(0, EFFECTS_PER_DECK));
    }

    static String body(String name, List<Long> cardIds, List<String> effects) {
        String cards = cardIds.stream()
                .map(id -> "{\"cardId\": " + id + ", \"copies\": 1}")
                .collect(Collectors.joining(", "));
        String effectCodes = effects.stream().map(code -> "\"" + code + "\"").collect(Collectors.joining(", "));
        return "{\"name\": \"" + name + "\", \"cards\": [" + cards + "], \"effects\": [" + effectCodes + "]}";
    }

    static List<String> ownedEffects(JdbcTemplate jdbcTemplate, String token) {
        return jdbcTemplate.queryForList("""
                SELECT e.code FROM user_effect_card u JOIN effect_card e ON e.id = u.effect_card_id
                WHERE u.user_id = ? ORDER BY e.code
                """, String.class, userId(token));
    }

    static List<String> notOwnedEffects(JdbcTemplate jdbcTemplate, String token) {
        return jdbcTemplate.queryForList("""
                SELECT code FROM effect_card
                WHERE id NOT IN (SELECT effect_card_id FROM user_effect_card WHERE user_id = ?)
                ORDER BY code
                """, String.class, userId(token));
    }

    private static long userId(String token) {
        String payload = token.substring("Bearer ".length()).split("\\.")[1];
        String json = new String(Base64.getUrlDecoder().decode(payload), StandardCharsets.UTF_8);
        return Long.parseLong(JsonPath.<String>read(json, "$.sub"));
    }
}
