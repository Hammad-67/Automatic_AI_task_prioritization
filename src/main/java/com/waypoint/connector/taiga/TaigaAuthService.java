package com.waypoint.connector.taiga;

import org.springframework.stereotype.Component;

@Component
public class TaigaAuthService {
    private String bearerToken;

    public String login(String username, String password) {
        this.bearerToken = "demo-bearer-token";
        return bearerToken;
    }

    public String getBearerToken() {
        return bearerToken;
    }
}
