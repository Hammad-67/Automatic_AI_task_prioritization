package com.waypoint.scoring;

import com.waypoint.domain.PriorityResult;
import com.waypoint.domain.WorkItem;
import com.waypoint.feedback.LearnedWeights;

import java.util.List;

public class HybridPriorityScorer implements PriorityScorer {
    private final LearnedWeights learnedWeights;
    private final long feedbackCount;

    public HybridPriorityScorer(LearnedWeights learnedWeights, long feedbackCount) {
        this.learnedWeights = learnedWeights == null ? new LearnedWeights() : learnedWeights;
        this.feedbackCount = feedbackCount;
    }

    @Override
    public List<PriorityResult> scoreBatch(List<WorkItem> workItems) {
        if (feedbackCount >= 20) {
            return new MlPriorityScorer(learnedWeights).scoreBatch(workItems);
        }
        return new RuleBasedPriorityScorer().scoreBatch(workItems);
    }
}
