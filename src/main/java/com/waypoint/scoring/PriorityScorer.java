package com.waypoint.scoring;

import com.waypoint.domain.WorkItem;
import com.waypoint.domain.PriorityResult;

import java.util.List;

public interface PriorityScorer {
    List<PriorityResult> scoreBatch(List<WorkItem> workItems);
}
