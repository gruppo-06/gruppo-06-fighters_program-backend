package it.fightersprogram;

import static org.hamcrest.Matchers.containsInAnyOrder;
import static org.hamcrest.Matchers.hasItems;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;

import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.ResultActions;
import org.springframework.transaction.annotation.Transactional;

import com.jayway.jsonpath.JsonPath;

@SpringBootTest(properties = {"game.starter-collection.enabled=true", "game.modes.advanced.enabled=true"})
@AutoConfigureMockMvc
@Transactional
class MatchEffectApiTest {

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private String alice;
    private String bob;

    @BeforeEach
    void twoPlayers() throws Exception {
        alice = TestUsers.registerAndLogin(mockMvc, "me_alice");
        bob = TestUsers.registerAndLogin(mockMvc, "me_bob");
    }

    @Test
    void inTheAdvancedModeTheEffectCardsOfBothDecksAreShuffledIntoTheMatch() throws Exception {
        List<String> aliceEffects = TestDecks.ownedEffects(jdbcTemplate, alice).subList(0, 2);
        List<String> bobEffects = TestDecks.ownedEffects(jdbcTemplate, bob).subList(0, 2);

        playMatch(aliceEffects, bobEffects, "ADVANCED")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status", is("FINISHED")))
                .andExpect(jsonPath("$.challengerEffects[*].code", containsInAnyOrder(aliceEffects.toArray())))
                .andExpect(jsonPath("$.opponentEffects[*].code", containsInAnyOrder(bobEffects.toArray())))
                .andExpect(jsonPath("$.challengerEffects[0].name").isNotEmpty())
                .andExpect(jsonPath("$.challengerEffects[0].type").isNotEmpty())
                .andExpect(jsonPath("$.log.deckOneOrder", hasSize(12)))
                .andExpect(jsonPath("$.log.deckOneOrder", hasItems(aliceEffects.toArray())))
                .andExpect(jsonPath("$.log.deckTwoOrder", hasItems(bobEffects.toArray())));
    }

    @Test
    void theBaseModeLeavesTheEffectCardsOut() throws Exception {
        List<String> aliceEffects = TestDecks.ownedEffects(jdbcTemplate, alice).subList(0, 2);
        List<String> bobEffects = TestDecks.ownedEffects(jdbcTemplate, bob).subList(0, 2);

        playMatch(aliceEffects, bobEffects, "BASE")
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.log.deckOneOrder", hasSize(10)))
                .andExpect(jsonPath("$.log.deckTwoOrder", hasSize(10)));
    }

    private ResultActions playMatch(List<String> aliceEffects, List<String> bobEffects, String mode)
            throws Exception {
        long aliceDeck = createDeck(alice, aliceEffects);
        long bobDeck = createDeck(bob, bobEffects);
        long matchId = idOf(mockMvc.perform(post("/api/matches").header(HttpHeaders.AUTHORIZATION, alice)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("{\"opponentNickname\": \"me_bob\", \"deckId\": %d, \"mode\": \"%s\"}"
                                .formatted(aliceDeck, mode)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString());
        return mockMvc.perform(post("/api/matches/" + matchId + "/accept").header(HttpHeaders.AUTHORIZATION, bob)
                .contentType(MediaType.APPLICATION_JSON)
                .content("{\"deckId\": %d}".formatted(bobDeck)));
    }

    private long createDeck(String token, List<String> effects) throws Exception {
        return idOf(mockMvc.perform(post("/api/me/decks").header(HttpHeaders.AUTHORIZATION, token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(TestDecks.body("Main", TestDecks.starterDeck(jdbcTemplate), effects)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString());
    }

    private static long idOf(String body) {
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }
}
