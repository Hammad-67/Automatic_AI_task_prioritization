package com.waypoint.connector.openproject;

import com.waypoint.connector.PmoConnector;
import com.waypoint.domain.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.nio.charset.StandardCharsets;
import java.util.*;

@Component
public class OpenProjectConnector implements PmoConnector {
    private static final ParameterizedTypeReference<Map<String, Object>> MAP_TYPE = new ParameterizedTypeReference<>() {};
    private final OpenProjectProperties properties;
    private final RestClient restClient;

    @Autowired
    public OpenProjectConnector(OpenProjectProperties properties, RestClient.Builder restClientBuilder) {
        this.properties = properties;
        this.restClient = restClientBuilder.baseUrl(normalizeBaseUrl(properties.getBaseUrl())).build();
    }

    @Override
    public String systemKey() {
        return "openproject";
    }

    @Override
    @SuppressWarnings("unchecked")
    public List<WorkItem> fetchWorkItems(Long tenantId) {
        Map<String, Object> body = restClient.get()
                .uri("/api/v3/work_packages?pageSize=100")
                .header("Authorization", basicAuthHeader())
                .accept(MediaType.APPLICATION_JSON)
                .retrieve()
                .body(MAP_TYPE);

        if (body == null || !(body.get("_embedded") instanceof Map<?, ?> embedded)) {
            return List.of();
        }
        Object elementsObj = embedded.get("elements");
        if (!(elementsObj instanceof List<?> elements)) {
            return List.of();
        }

        List<WorkItem> items = new ArrayList<>();
        for (Object el : elements) {
            if (el instanceof Map<?, ?> wpMap) {
                items.add(OpenProjectWorkPackageMapper.toWorkItem((Map<String, Object>) wpMap, properties, tenantId));
            }
        }
        return items;
    }

    @Override
    public void pushPriority(WorkItem workItem, PriorityResult priorityResult) {
        if (workItem == null || priorityResult == null) return;
        String externalId = workItem.getExternalId() != null
                ? workItem.getExternalId()
                : String.valueOf(workItem.getId());

        if (workItem.getCustomFields() == null) {
            workItem.setCustomFields(new HashMap<>());
        }
        Object lockVersion = workItem.getCustomFields().get("lockVersion");
        if (lockVersion == null) {
            Map<String, Object> current = restClient.get()
                    .uri("/api/v3/work_packages/{id}", externalId)
                    .header("Authorization", basicAuthHeader())
                    .accept(MediaType.APPLICATION_JSON)
                    .retrieve()
                    .body(MAP_TYPE);
            lockVersion = current != null ? current.get("lockVersion") : 0;
        }

        String scoreField = properties.getCustomField3() != null ? properties.getCustomField3() : "customField3";
        String rankField = properties.getCustomField4() != null ? properties.getCustomField4() : "customField4";

        Map<String, Object> patchPayload = new LinkedHashMap<>();
        patchPayload.put("lockVersion", lockVersion != null ? lockVersion : 0);
        patchPayload.put(scoreField, priorityResult.getScore());
        patchPayload.put(rankField, priorityResult.getRank());

        restClient.patch()
                .uri("/api/v3/work_packages/{id}", externalId)
                .header("Authorization", basicAuthHeader())
                .contentType(MediaType.APPLICATION_JSON)
                .body(patchPayload)
                .retrieve()
                .toBodilessEntity();

        workItem.getCustomFields().put(scoreField, priorityResult.getScore());
        workItem.getCustomFields().put(rankField, priorityResult.getRank());
    }

    private String basicAuthHeader() {
        String user = properties.getUsername() != null ? properties.getUsername() : "apikey";
        String key = properties.getApiKey() != null ? properties.getApiKey() : "";
        String token = Base64.getEncoder().encodeToString((user + ":" + key).getBytes(StandardCharsets.UTF_8));
        return "Basic " + token;
    }

    private static String normalizeBaseUrl(String baseUrl) {
        if (baseUrl == null || baseUrl.isBlank()) return "https://example.openproject.com";
        return baseUrl.replaceAll("/+$", "");
    }
}
