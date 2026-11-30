package com.waypoint.connector.taiga;

import com.waypoint.connector.PmoConnector;
import com.waypoint.domain.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.core.ParameterizedTypeReference;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.client.RestClient;

import java.util.*;

@Component
public class TaigaConnector implements PmoConnector {
    private static final ParameterizedTypeReference<List<Map<String, Object>>> LIST_TYPE = new ParameterizedTypeReference<>() {};
    private static final ParameterizedTypeReference<Map<String, Object>> MAP_TYPE = new ParameterizedTypeReference<>() {};
    private final TaigaProperties properties;
    private final TaigaAuthService authService;
    private final RestClient restClient;

    @Autowired
    public TaigaConnector(TaigaProperties properties, TaigaAuthService authService, RestClient.Builder restClientBuilder) {
        this.properties = properties;
        this.authService = authService;
        String base = properties.getBaseUrl() == null || properties.getBaseUrl().isBlank()
                ? "https://api.taiga.io"
                : properties.getBaseUrl().replaceAll("/+$", "");
        this.restClient = restClientBuilder.baseUrl(base).build();
    }

    @Override
    public String systemKey() {
        return "taiga";
    }

    @Override
    public List<WorkItem> fetchWorkItems(Long tenantId) {
        String token = authService.ensureAuthenticated(properties);
        String uri = properties.getProjectId() != null
                ? "/api/v1/userstories?project=" + properties.getProjectId()
                : "/api/v1/userstories";

        List<Map<String, Object>> stories = restClient.get()
                .uri(uri)
                .header("Authorization", "Bearer " + token)
                .header("x-disable-pagination", "true")
                .accept(MediaType.APPLICATION_JSON)
                .retrieve()
                .body(LIST_TYPE);

        if (stories == null) {
            return List.of();
        }
        List<WorkItem> items = new ArrayList<>(stories.size());
        for (Map<String, Object> story : stories) {
            items.add(TaigaWorkItemMapper.toWorkItem(story, tenantId));
        }
        return items;
    }

    @Override
    public void pushPriority(WorkItem workItem, PriorityResult priorityResult) {
        if (workItem == null || priorityResult == null) return;
        String token = authService.ensureAuthenticated(properties);
        String externalId = workItem.getExternalId() != null
                ? workItem.getExternalId()
                : String.valueOf(workItem.getId());

        if (workItem.getCustomFields() == null) {
            workItem.setCustomFields(new HashMap<>());
        }
        Object version = workItem.getCustomFields().get("version");
        if (version == null) {
            Map<String, Object> current = restClient.get()
                    .uri("/api/v1/userstories/{id}", externalId)
                    .header("Authorization", "Bearer " + token)
                    .accept(MediaType.APPLICATION_JSON)
                    .retrieve()
                    .body(MAP_TYPE);
            version = current != null ? current.get("version") : 1;
        }

        Map<String, Object> patchPayload = new LinkedHashMap<>();
        patchPayload.put("version", version != null ? version : 1);
        patchPayload.put("score", priorityResult.getScore());
        patchPayload.put("rank", priorityResult.getRank());

        restClient.patch()
                .uri("/api/v1/userstories/{id}", externalId)
                .header("Authorization", "Bearer " + token)
                .contentType(MediaType.APPLICATION_JSON)
                .body(patchPayload)
                .retrieve()
                .toBodilessEntity();

        workItem.getCustomFields().put("score", priorityResult.getScore());
        workItem.getCustomFields().put("rank", priorityResult.getRank());
    }
}
