package com.sktang.cronscheduler.scheduling;

import com.sktang.cronscheduler.model.ExecutionStatus;
import com.sktang.cronscheduler.model.JobDefinition;
import com.sktang.cronscheduler.model.JobExecution;
import com.sktang.cronscheduler.model.JobStatus;
import com.sktang.cronscheduler.queue.ExecutionMessage;
import com.sktang.cronscheduler.queue.ExecutionQueue;
import com.sktang.cronscheduler.repository.JobDefinitionRepository;
import com.sktang.cronscheduler.repository.JobExecutionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.annotation.Profile;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.scheduling.support.CronExpression;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

import java.time.Instant;
import java.util.List;

@Component
@Profile("scheduler")
@RequiredArgsConstructor
@Slf4j
public class JobScheduler {

    private final JobDefinitionRepository jobDefinitionRepository;
    private final JobExecutionRepository jobExecutionRepository;
    private final ExecutionQueue executionQueue;

    @Scheduled(fixedDelayString = "${scheduler.poll-interval-ms:5000}")
    @Transactional
    public void pollAndEnqueueDueJobs() {
        Instant now = Instant.now();
        List<JobDefinition> dueJobs = jobDefinitionRepository
                .findByStatusAndNextRunAtLessThanEqual(JobStatus.ACTIVE, now);

        if (dueJobs.isEmpty()) {
            return;
        }

        log.debug("Found {} due jobs to schedule", dueJobs.size());

        for (JobDefinition job : dueJobs) {
            scheduleSingleJob(job, now);
        }
    }

    private void scheduleSingleJob(JobDefinition job, Instant now) {
        JobExecution execution = JobExecution.builder()
                .job(job)
                .scheduledFor(now)
                .status(ExecutionStatus.PENDING)
                .attempt(0)
                .build();

        execution = jobExecutionRepository.save(execution);

        ExecutionMessage message = new ExecutionMessage(execution.getId(), job.getId(), execution.getAttempt());
        executionQueue.enqueue(message);

        CronExpression cron = CronExpression.parse(job.getCronExpression());
        Instant next = cron.next(now);
        job.setNextRunAt(next);
        jobDefinitionRepository.save(job);

        log.info("Enqueued execution {} for job {} and updated next run to {}", execution.getId(), job.getId(), next);
    }
}

