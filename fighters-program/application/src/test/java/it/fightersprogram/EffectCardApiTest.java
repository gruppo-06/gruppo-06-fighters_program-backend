package it.fightersprogram;

import static org.hamcrest.Matchers.everyItem;
import static org.hamcrest.Matchers.hasSize;
import static org.hamcrest.Matchers.is;
import static org.hamcrest.Matchers.not;
import static org.hamcrest.Matchers.startsWith;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.content;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.HashSet;
import java.util.List;

import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpHeaders;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.transaction.annotation.Transactional;

import com.jayway.jsonpath.JsonPath;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class EffectCardApiTest {

    @Autowired
    private MockMvc mockMvc;

    @Test
    void theCatalogListsTheFifteenEffectCardsWithoutLoggingIn() throws Exception {
        mockMvc.perform(get("/api/effect-cards"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(15)))
                .andExpect(jsonPath("$[0].code", is("EF01")))
                .andExpect(jsonPath("$[0].name", is("3 Hit Combo")))
                .andExpect(jsonPath("$[0].type", is("HIT_COMBO_3")))
                .andExpect(jsonPath("$[0].description").isNotEmpty())
                .andExpect(jsonPath("$[0].imageUrl", is("/api/effect-cards/EF01/image")))
                .andExpect(jsonPath("$[14].code", is("EF15")))
                .andExpect(jsonPath("$[14].name", is("Continue?")));
    }

    @Test
    void everyEffectCardHasItsIllustration() throws Exception {
        mockMvc.perform(get("/api/effect-cards/EF07/image"))
                .andExpect(status().isOk())
                .andExpect(content().contentType("image/webp"));
        mockMvc.perform(get("/api/effect-cards/EF99/image"))
                .andExpect(status().isNotFound());
    }

    @Test
    void aNewPlayerOwnsThreeDifferentRandomEffectCards() throws Exception {
        String token = TestUsers.registerAndLogin(mockMvc, "effect_owner");

        String body = mockMvc.perform(get("/api/me/effect-cards").header(HttpHeaders.AUTHORIZATION, token))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$", hasSize(3)))
                .andExpect(jsonPath("$[*].code", everyItem(startsWith("EF"))))
                .andReturn().getResponse().getContentAsString();

        List<String> codes = JsonPath.read(body, "$[*].code");
        assertEquals(3, new HashSet<>(codes).size());
    }

    @Test
    void newPlayersDoNotAllGetTheSameEffectCards() throws Exception {
        var seen = new HashSet<List<String>>();
        for (int index = 0; index < 6; index++) {
            String token = TestUsers.registerAndLogin(mockMvc, "effect_player" + index);
            String body = mockMvc.perform(get("/api/me/effect-cards").header(HttpHeaders.AUTHORIZATION, token))
                    .andReturn().getResponse().getContentAsString();
            seen.add(JsonPath.read(body, "$[*].code"));
        }

        assertEquals(true, seen.size() > 1, "every new player got " + seen);
    }

    @Test
    void ownedEffectCardsNeedAToken() throws Exception {
        mockMvc.perform(get("/api/me/effect-cards")).andExpect(status().isUnauthorized());
        mockMvc.perform(get("/api/effect-cards")).andExpect(status().is(not(401)));
    }
}
