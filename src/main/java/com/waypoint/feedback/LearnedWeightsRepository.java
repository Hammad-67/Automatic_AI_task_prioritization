package com.waypoint.feedback;

import org.springframework.data.jpa.repository.JpaRepository;

import java.util.Optional;

public interface LearnedWeightsRepository extends JpaRepository<LearnedWeights, Long> {
    Optional<LearnedWeights> findByTenantId(Long tenantId);
}
