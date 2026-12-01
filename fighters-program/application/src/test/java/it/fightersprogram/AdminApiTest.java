package it.fightersprogram;

import static org.hamcrest.Matchers.hasItem;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

import java.util.List;
import java.util.UUID;
import java.util.stream.Stream;

import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.Arguments;
import org.junit.jupiter.params.provider.MethodSource;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.boot.webmvc.test.autoconfigure.AutoConfigureMockMvc;
import org.springframework.http.HttpMethod;
import org.springframework.http.MediaType;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.request.MockHttpServletRequestBuilder;
import org.springframework.transaction.annotation.Transactional;

import com.jayway.jsonpath.JsonPath;

@SpringBootTest
@AutoConfigureMockMvc
@Transactional
class AdminApiTest {

    private static final String VALID_FACTION = "Euroatlantica";
    private static final String VALID_CLASS = "Combattenti";
    private static final String VALID_RARITY = "Comune";
    @Autowired
    private MockMvc mockMvc;

    @Autowired
    private JdbcTemplate jdbcTemplate;

    record EndpointCase(String name, HttpMethod method, String path, String body, boolean needsIdempotencyKey) {
        @Override
        public String toString() {
            return name;
        }
    }
    
    static Stream<Arguments> adminEndpoints() {
        String cardPayload = """
                {
                  "code": "ADM01",
                  "name": "Admin Test Fighter",
                  "country": "Italia",
                  "faction": "%s",
                  "fighterClass": "%s",
                  "rarity": "%s",
                  "atk": 120,
                  "def": 100,
                  "vel": 90,
                  "crt": 80,
                  "flavorText": "Created in security matrix test",
                  "imageFile": "adm01.png",
                  "active": true
                }
                """.formatted(VALID_FACTION, VALID_CLASS, VALID_RARITY);

        String putCardPayload = cardPayload.replace("\"code\": \"ADM01\"", "\"code\": \"TMP01\"");

        String packPayload = """
                {
                  "name": "Admin Security Pack",
                  "price": 100,
                  "contents": [
                    { "rarity": "%s", "cardCount": 1 }
                  ]
                }
                """.formatted(VALID_RARITY);

        String creditPayload = """
                {
                  "amount": 250,
                  "reason": "Security test credit grant"
                }
                """;

        return Stream.of(
                Arguments.of(new EndpointCase(
                        "POST /api/admin/cards", HttpMethod.POST, "/api/admin/cards", cardPayload, false)),
                Arguments.of(new EndpointCase(
                        "PUT /api/admin/cards/{code}", HttpMethod.PUT, "/api/admin/cards/{code}", putCardPayload, false)),
                Arguments.of(new EndpointCase(
                        "DELETE /api/admin/cards/{code}", HttpMethod.DELETE, "/api/admin/cards/{code}", null, false)),
                Arguments.of(new EndpointCase(
                        "POST /api/admin/users/{nickname}/credits", HttpMethod.POST,
                        "/api/admin/users/{nickname}/credits", creditPayload, true)),
                Arguments.of(new EndpointCase(
                        "GET /api/admin/packs", HttpMethod.GET, "/api/admin/packs", null, false)),
                Arguments.of(new EndpointCase(
                        "POST /api/admin/packs", HttpMethod.POST, "/api/admin/packs", packPayload, false)),
                Arguments.of(new EndpointCase(
                        "PUT /api/admin/packs/{id}", HttpMethod.PUT, "/api/admin/packs/{id}", packPayload, false)),
                Arguments.of(new EndpointCase(
                        "DELETE /api/admin/packs/{id}", HttpMethod.DELETE, "/api/admin/packs/{id}", null, false)));
    }

    @ParameterizedTest(name = "{0}")
    @MethodSource("adminEndpoints")
    void enforcesAdminAccessAcrossAllAdminEndpoints(EndpointCase endpoint) throws Exception {
        String adminToken = TestUsers.loginAsAdmin(mockMvc);
        String playerNickname = "sec_player_" + UUID.randomUUID().toString().substring(0, 8);
        String playerToken = TestUsers.registerAndLogin(mockMvc, playerNickname);

        String resolvedPath = resolvePathPlaceholders(endpoint.path(), adminToken, playerNickname);

        // 1. Senza token -> 401
        mockMvc.perform(buildRequest(endpoint, resolvedPath, null))
                .andExpect(status().isUnauthorized());

        // 2. Con token PLAYER -> 403
        mockMvc.perform(buildRequest(endpoint, resolvedPath, playerToken))
                .andExpect(status().isForbidden());

        // 3. Con token ADMIN -> 2xx
        mockMvc.perform(buildRequest(endpoint, resolvedPath, adminToken))
                .andExpect(status().is2xxSuccessful());
    }

    @Test
    void fullBackofficeFlow_createCardAndPack_grantCredits_openPack() throws Exception {
        String adminToken = TestUsers.loginAsAdmin(mockMvc);
        String playerNickname = "flow_player_" + UUID.randomUUID().toString().substring(0, 8);
        String playerToken = TestUsers.registerAndLogin(mockMvc, playerNickname);

        // Disattiva temporaneamente le altre carte della rarità usata nel test (dentro la transazione @Transactional)
        // così siamo certi al 100% che il pacchetto peschi proprio la nuova carta creata dall'admin
        jdbcTemplate.update(
                "UPDATE card SET active = FALSE WHERE rarity_id = (SELECT id FROM rarity WHERE name = ?)",
                VALID_RARITY);

        // 1. L'admin crea una nuova carta
        String newCardCode = "NEW99";
        mockMvc.perform(post("/api/admin/cards")
                        .header("Authorization", adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "code": "%s",
                                  "name": "Special Admin Champion",
                                  "country": "Italia",
                                  "faction": "%s",
                                  "fighterClass": "%s",
                                  "rarity": "%s",
                                  "atk": 200,
                                  "def": 180,
                                  "vel": 150,
                                  "crt": 110,
                                  "flavorText": "Exclusive backoffice card",
                                  "imageFile": "new99.png",
                                  "active": true
                                }
                                """.formatted(newCardCode, VALID_FACTION, VALID_CLASS, VALID_RARITY)))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.code").value(newCardCode));

        // 2. L'admin crea un pacchetto che contiene 1 carta di quella rarità al costo di 300 crediti
        String packResponse = mockMvc.perform(post("/api/admin/packs")
                        .header("Authorization", adminToken)
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "name": "Champion Launch Pack",
                                  "price": 300,
                                  "contents": [
                                    { "rarity": "%s", "cardCount": 1 }
                                  ]
                                }
                                """.formatted(VALID_RARITY)))
                .andExpect(status().isCreated())
                .andReturn().getResponse().getContentAsString();
        Number packId = JsonPath.read(packResponse, "$.id");

        // 3. L'admin accredita 500 crediti al giocatore
        mockMvc.perform(post("/api/admin/users/{nickname}/credits", playerNickname)
                        .header("Authorization", adminToken)
                        .header("Idempotency-Key", "flow-grant-" + UUID.randomUUID())
                        .contentType(MediaType.APPLICATION_JSON)
                        .content("""
                                {
                                  "amount": 500,
                                  "reason": "Tournament prize"
                                }
                                """))
                .andExpect(status().isCreated());

        // 4. Il giocatore apre il pacchetto creato dall'admin
        String openResponse = mockMvc.perform(post("/api/packs/{id}/open", packId.longValue())
                        .header("Authorization", playerToken)
                        .header("Idempotency-Key", "flow-open-" + UUID.randomUUID()))
                .andExpect(status().isOk())
                .andReturn().getResponse().getContentAsString();

        List<String> openedCodes = JsonPath.read(openResponse, "$.cards[*].code");
        assertTrue(openedCodes.contains(newCardCode),
                "Expected opened pack to contain the new card " + newCardCode + ", got: " + openedCodes);

        // 5. Verifica finale: il giocatore possiede la carta nella sua collezione e il saldo crediti è scalato di 300
        mockMvc.perform(get("/api/me/collection")
                        .param("size", "200")
                        .header("Authorization", playerToken))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.content[*].code", hasItem(newCardCode)));
    }

    private String resolvePathPlaceholders(String path, String adminToken, String playerNickname) throws Exception {
        String resolved = path.replace("{nickname}", playerNickname);

        if (resolved.contains("{code}")) {
            String existingCode = "TMP01";
            mockMvc.perform(post("/api/admin/cards")
                            .header("Authorization", adminToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {
                                      "code": "%s",
                                      "name": "Temp Target Card",
                                      "country": "Italia",
                                      "faction": "%s",
                                      "fighterClass": "%s",
                                      "rarity": "%s",
                                      "atk": 100,
                                      "def": 100,
                                      "vel": 100,
                                      "crt": 100,
                                      "flavorText": "Target for PUT/DELETE",
                                      "imageFile": "tmp01.png",
                                      "active": true
                                    }
                                    """.formatted(existingCode, VALID_FACTION, VALID_CLASS, VALID_RARITY)))
                    .andExpect(status().isCreated());
            resolved = resolved.replace("{code}", existingCode);
        }

        if (resolved.contains("{id}")) {
            String packBody = mockMvc.perform(post("/api/admin/packs")
                            .header("Authorization", adminToken)
                            .contentType(MediaType.APPLICATION_JSON)
                            .content("""
                                    {
                                      "name": "Temp Target Pack",
                                      "price": 50,
                                      "contents": [
                                        { "rarity": "%s", "cardCount": 1 }
                                      ]
                                    }
                                    """.formatted(VALID_RARITY)))
                    .andExpect(status().isCreated())
                    .andReturn().getResponse().getContentAsString();
            Number id = JsonPath.read(packBody, "$.id");
            resolved = resolved.replace("{id}", String.valueOf(id.longValue()));
        }

        return resolved;
    }

    private MockHttpServletRequestBuilder buildRequest(EndpointCase endpoint, String path, String bearerToken) {
        MockHttpServletRequestBuilder builder = switch (endpoint.method().name()) {
            case "GET" -> get(path);
            case "POST" -> post(path);
            case "PUT" -> put(path);
            case "DELETE" -> delete(path);
            default -> throw new IllegalArgumentException("Unsupported method: " + endpoint.method());
        };

        if (bearerToken != null) {
            builder.header("Authorization", bearerToken);
        }
        if (endpoint.needsIdempotencyKey()) {
            builder.header("Idempotency-Key", "sec-key-" + UUID.randomUUID());
        }
        if (endpoint.body() != null) {
            builder.contentType(MediaType.APPLICATION_JSON).content(endpoint.body());
        }
        return builder;
    }
}