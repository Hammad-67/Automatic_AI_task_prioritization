package com.waypoint.connector.openproject;

import com.waypoint.connector.PmoConnector;
import com.waypoint.domain.*;
import org.springframework.stereotype.Component;

import java.util.ArrayList;
import java.util.List;

@Component
public class OpenProjectConnector implements PmoConnector {
    private final OpenProjectProperties properties;

    public OpenProjectConnector(OpenProjectProperties properties) {
        this.properties = properties;
    }

    @Override
    public String systemKey() {
        return "openproject";
    }

    @Override
    public List<WorkItem> fetchWorkItems(Long tenantId) {
        return new ArrayList<>();
    }

    @Override
    public void pushPriority(WorkItem workItem, PriorityResult priorityResult) {
        if (workItem.getCustomFields() == null) {
            workItem.setCustomFields(new java.util.HashMap<>());
        }
        workItem.getCustomFields().put("customField3", priorityResult.getScore());
        workItem.getCustomFields().put("customField4", priorityResult.getRank());
    }
}
