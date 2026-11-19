package com.waypoint.connector;

import com.waypoint.domain.PriorityResult;
import com.waypoint.domain.WorkItem;

import java.util.List;

public interface PmoConnector {
    String systemKey();
    List<WorkItem> fetchWorkItems(Long tenantId);
    void pushPriority(WorkItem workItem, PriorityResult priorityResult);
}
