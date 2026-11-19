package com.waypoint.auth;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "waypoint.admin")
public class AdminProperties {
    private String bootstrapSecret = "change-me";

    public String getBootstrapSecret() { return bootstrapSecret; }
    public void setBootstrapSecret(String bootstrapSecret) { this.bootstrapSecret = bootstrapSecret; }
}
