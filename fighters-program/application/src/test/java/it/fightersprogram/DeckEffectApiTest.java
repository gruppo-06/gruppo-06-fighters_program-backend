package it.fightersprogram;

import static org.hamcrest.Matchers.contains;
import static org.hamcrest.Matchers.hasItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.startsWith;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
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

@SpringBootTest(properties = "game.starter-collection.enabled=true")
@AutoConfigureMockMvc
@Transactional
class DeckEffectApiTest {

    private static final String DECKS = "/api/me/decks";

    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    private String token;
    private List<String> owned;
    private List<Long> fighters;

    @BeforeEach
    void aPlayerWithStarterCards() throws Exception {
        token = TestUsers.registerAndLogin(mockMvc, "de_player");
        owned = TestDecks.ownedEffects(jdbcTemplate, token);
        fighters = TestDecks.starterDeck(jdbcTemplate);
    }

    @Test
    void aDeckCarriesTwoOwnedEffectCards() throws Exception {
        long deckId = idOf(create(TestDecks.body("Main", fighters, owned.subList(0, 2)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.effects", hasSize(2)))
                .andExpect(jsonPath("$.effects[*].code", contains(owned.get(0), owned.get(1))))
                .andExpect(jsonPath("$.effects[0].name").isNotEmpty())
                .andExpect(jsonPath("$.effects[0].imageUrl", startsWith("/api/effect-cards/")))
                .andReturn().getResponse().getContentAsString());

        mockMvc.perform(get(DECKS + "/" + deckId).header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(jsonPath("$.effects[*].code", contains(owned.get(0), owned.get(1))));
    }

    @Test
    void updatingADeckReplacesItsEffectCards() throws Exception {
        long deckId = idOf(create(TestDecks.body("Main", fighters, owned.subList(0, 2)))
                .andReturn().getResponse().getContentAsString());

        mockMvc.perform(put(DECKS + "/" + deckId).header(HttpHeaders.AUTHORIZATION, token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(TestDecks.body("Main", fighters, owned.subList(1, 3))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.effects[*].code", contains(owned.get(1), owned.get(2))));
    }

    @Test
    void aDeckNeedsExactlyTwoEffectCards() throws Exception {
        expectViolation(TestDecks.body("None", fighters, List.of()), "EFFECT_COUNT");
        expectViolation(TestDecks.body("One", fighters, owned.subList(0, 1)), "EFFECT_COUNT");
        expectViolation(TestDecks.body("Three", fighters, owned), "EFFECT_COUNT");
    }

    @Test
    void theSameEffectCardCannotBeUsedTwice() throws Exception {
        expectViolation(TestDecks.body("Twice", fighters, List.of(owned.get(0), owned.get(0))), "DUPLICATE_EFFECT");
    }

    @Test
    void anUnknownEffectCardIsRefused() throws Exception {
        expectViolation(TestDecks.body("Ghost", fighters, List.of(owned.get(0), "EF99")), "UNKNOWN_EFFECT");
    }

    @Test
    void onlyOwnedEffectCardsCanBeUsed() throws Exception {
        String notOwned = TestDecks.notOwnedEffects(jdbcTemplate, token).getFirst();

        expectViolation(TestDecks.body("Borrowed", fighters, List.of(owned.get(0), notOwned)), "EFFECT_NOT_OWNED");
    }

    @Test
    void theValidationEndpointChecksTheEffectCardsToo() throws Exception {
        mockMvc.perform(post(DECKS + "/validate").header(HttpHeaders.AUTHORIZATION, token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(TestDecks.body("Check", fighters, owned.subList(0, 1))))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.valid", is(false)))
                .andExpect(jsonPath("$.violations[*].code", hasItem("EFFECT_COUNT")));
        mockMvc.perform(post(DECKS + "/validate").header(HttpHeaders.AUTHORIZATION, token)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content(TestDecks.body("Check", fighters, owned.subList(0, 2))))
                .andExpect(jsonPath("$.valid", is(true)));
    }

    private void expectViolation(String body, String code) throws Exception {
        create(body)
                .andExpect(status().isUnprocessableContent())
                .andExpect(jsonPath("$.code", is("INVALID_DECK")))
                .andExpect(jsonPath("$.details", hasItem(startsWith(code + ":"))));
    }

    private ResultActions create(String body) throws Exception {
        return mockMvc.perform(post(DECKS).header(HttpHeaders.AUTHORIZATION, token)
                .contentType(MediaType.APPLICATION_JSON).content(body));
    }

    private static long idOf(String body) {
        return ((Number) JsonPath.read(body, "$.id")).longValue();
    }
}
