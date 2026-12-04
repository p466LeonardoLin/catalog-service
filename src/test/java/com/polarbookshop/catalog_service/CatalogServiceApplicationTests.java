package com.polarbookshop.catalog_service;

import com.fasterxml.jackson.databind.JsonNode;
import dasniko.testcontainers.keycloak.KeycloakContainer;
import java.time.Duration;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.test.context.SpringBootTest;
import org.springframework.http.MediaType;
import org.springframework.test.context.ActiveProfiles;
import org.springframework.test.context.DynamicPropertyRegistry;
import org.springframework.test.context.DynamicPropertySource;
import org.springframework.test.web.reactive.server.WebTestClient;
import org.springframework.web.reactive.function.BodyInserters;
import org.springframework.web.reactive.function.client.WebClient;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

@SpringBootTest(webEnvironment = SpringBootTest.WebEnvironment.RANDOM_PORT)
@ActiveProfiles("integration")
@Testcontainers
class CatalogServiceApplicationTests {

    private static final String NEW_BOOK =
        "{\"isbn\":\"1234567899\",\"title\":\"Title\",\"author\":\"Author\",\"price\":9.90}";

    @Container
    static KeycloakContainer keycloak =
        new KeycloakContainer("quay.io/keycloak/keycloak:26.0")
            .withRealmImportFile("test-realm-config.json")
            .withStartupTimeout(Duration.ofMinutes(5));

    // getAuthServerUrl() may or may not end with a slash: normalise it
    private static String authServerUrl() {
        return keycloak.getAuthServerUrl().replaceAll("/+$", "");
    }

    @DynamicPropertySource
    static void keycloakProperties(DynamicPropertyRegistry registry) {
        registry.add("spring.security.oauth2.resourceserver.jwt.issuer-uri",
            () -> authServerUrl() + "/realms/PolarBookshop");
    }

    private static String isabelleToken;
    private static String bjornToken;

    @BeforeAll
    static void generateAccessTokens() {
        var webClient = WebClient.builder()
            .baseUrl(authServerUrl() + "/realms/PolarBookshop/protocol/openid-connect/token")
            .build();
        isabelleToken = tokenFor("isabelle", webClient);
        bjornToken = tokenFor("bjorn", webClient);
    }

    // Password grant: tests only, with a client that allows it. Never in production.
    private static String tokenFor(String username, WebClient webClient) {
        var response = webClient.post()
            .body(BodyInserters.fromFormData("grant_type", "password")
                .with("client_id", "polar-test")
                .with("username", username)
                .with("password", "password"))
            .retrieve()
            .bodyToMono(JsonNode.class)
            .block();
        return response.get("access_token").asText();
    }

    @Autowired
    WebTestClient webTestClient;

    @Test
    void whenPostAsEmployeeThen201() {
        webTestClient.post().uri("/books")
            .headers(h -> h.setBearerAuth(isabelleToken))
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(NEW_BOOK)
            .exchange()
            .expectStatus().isCreated();
    }

    @Test
    void whenPostAsCustomerThen403() {
        webTestClient.post().uri("/books")
            .headers(h -> h.setBearerAuth(bjornToken))
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(NEW_BOOK)
            .exchange()
            .expectStatus().isForbidden();
    }

    @Test
    void whenPostUnauthenticatedThen401() {
        webTestClient.post().uri("/books")
            .contentType(MediaType.APPLICATION_JSON)
            .bodyValue(NEW_BOOK)
            .exchange()
            .expectStatus().isUnauthorized();
    }
}
