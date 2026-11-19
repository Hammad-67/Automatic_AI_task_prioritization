package com.waypoint.connector.openproject;

import org.springframework.boot.context.properties.ConfigurationProperties;
import org.springframework.stereotype.Component;

@Component
@ConfigurationProperties(prefix = "waypoint.connectors.openproject")
public class OpenProjectProperties {
    private String baseUrl = "https://example.openproject.com";
    private String apiKey = "demo-key";
    private String username = "apikey";
    private String customField1 = "customField1";
    private String customField2 = "customField2";
    private String customField3 = "customField3";
    private String customField4 = "customField4";

    public String getBaseUrl() { return baseUrl; }
    public void setBaseUrl(String baseUrl) { this.baseUrl = baseUrl; }
    public String getApiKey() { return apiKey; }
    public void setApiKey(String apiKey) { this.apiKey = apiKey; }
    public String getUsername() { return username; }
    public void setUsername(String username) { this.username = username; }
    public String getCustomField1() { return customField1; }
    public void setCustomField1(String customField1) { this.customField1 = customField1; }
    public String getCustomField2() { return customField2; }
    public void setCustomField2(String customField2) { this.customField2 = customField2; }
    public String getCustomField3() { return customField3; }
    public void setCustomField3(String customField3) { this.customField3 = customField3; }
    public String getCustomField4() { return customField4; }
    public void setCustomField4(String customField4) { this.customField4 = customField4; }
}
