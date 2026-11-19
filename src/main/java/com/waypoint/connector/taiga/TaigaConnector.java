package com.waypoint.connector.taiga;

import com.waypoint.connector.PmoConnector;
import com.waypoint.domain.*;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Component
public class TaigaConnector implements PmoConnector {
    private final TaigaProperties properties;
    private final TaigaAuthService authService;

    public TaigaConnector(TaigaProperties properties, TaigaAuthService authService) {
        this.properties = properties;
        this.authService = authService;
    }

    @Override
    public String systemKey() {
        return "taiga";
    }

    @Override
    public List<WorkItem> fetchWorkItems(Long tenantId) {
        authService.login(properties.getUsername(), properties.getPassword());
        return new ArrayList<>();
    }

    @Override
    public void pushPriority(WorkItem workItem, PriorityResult priorityResult) {
        if (workItem.getCustomFields() == null) {
            workItem.setCustomFields(new java.util.HashMap<>());
        }
        workItem.getCustomFields().put("score", priorityResult.getScore());
        workItem.getCustomFields().put("rank", priorityResult.getRank());
    }
}
