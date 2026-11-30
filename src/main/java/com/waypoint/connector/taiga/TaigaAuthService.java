package com.waypoint.connector.taiga;

import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.Map;

@Component
public class TaigaAuthService {
    private static final ParameterizedTypeReference<Map<String, Object>> MAP_TYPE = new ParameterizedTypeReference<>() {};
    private final RestClient restClient;
    private String bearerToken;

    @Autowired
    public TaigaAuthService(TaigaProperties properties, RestClient.Builder restClientBuilder) {
        String base = properties.getBaseUrl() == null || properties.getBaseUrl().isBlank()
                ? "https://api.taiga.io"
                : properties.getBaseUrl().replaceAll("/+$", "");
        this.restClient = restClientBuilder.baseUrl(base).build();
    }

    public synchronized String login(String username, String password) {
        Map<String, Object> body = restClient.post()
                .uri("/api/v1/auth")
                .contentType(MediaType.APPLICATION_JSON)
                .body(Map.of(
                        "type", "normal",
                        "username", username == null ? "" : username,
                        "password", password == null ? "" : password))
                .retrieve()
                .body(MAP_TYPE);

        if (body == null || body.get("auth_token") == null) {
            throw new IllegalStateException("Taiga authentication did not return an auth_token");
        }
        this.bearerToken = String.valueOf(body.get("auth_token"));
        return this.bearerToken;
    }

    public synchronized String ensureAuthenticated(TaigaProperties properties) {
        if (this.bearerToken == null || this.bearerToken.isBlank()) {
            login(properties.getUsername(), properties.getPassword());
        }
        return this.bearerToken;
    }

    public String getBearerToken() {
        return bearerToken;
    }
}
