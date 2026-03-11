package com.sktang.cronscheduler.repository;

import com.sktang.cronscheduler.model.JobDefinition;
import com.sktang.cronscheduler.model.JobStatus;
import org.springframework.data.jpa.repository.JpaRepository;

import java.time.Instant;
import java.util.List;

public interface JobDefinitionRepository extends JpaRepository<JobDefinition, Long> {

    List<JobDefinition> findByStatusAndNextRunAtLessThanEqual(JobStatus status, Instant now);
}

