package com.waypoint.feedback;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.List;

public interface FeedbackRecordRepository extends JpaRepository<FeedbackRecord, Long> {
    List<FeedbackRecord> findByBatchIdAndTenantId(String batchId, Long tenantId);
    List<FeedbackRecord> findByTenantId(Long tenantId);
}
