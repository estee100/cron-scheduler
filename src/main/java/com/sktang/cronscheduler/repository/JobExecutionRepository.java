package com.sktang.cronscheduler.repository;

import com.sktang.cronscheduler.model.JobExecution;
import org.springframework.data.jpa.repository.JpaRepository;
import org.springframework.data.repository.PagingAndSortingRepository;

public interface JobExecutionRepository extends JpaRepository<JobExecution, Long>, PagingAndSortingRepository<JobExecution, Long> {
}

