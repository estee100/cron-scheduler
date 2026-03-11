package com.sktang.cronscheduler.controller;

import com.sktang.cronscheduler.dto.JobDtos;
import com.sktang.cronscheduler.model.JobDefinition;
import com.sktang.cronscheduler.model.JobStatus;
import com.sktang.cronscheduler.repository.JobDefinitionRepository;
import jakarta.validation.Valid;
import lombok.RequiredArgsConstructor;
import org.springframework.http.ResponseEntity;
import org.springframework.scheduling.support.CronExpression;
import org.springframework.web.bind.annotation.*;

import java.net.URI;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZonedDateTime;
import java.util.List;
import java.util.Optional;

@RestController
@RequestMapping("/api/jobs")
@RequiredArgsConstructor
public class JobController {

    private final JobDefinitionRepository jobDefinitionRepository;

    @PostMapping
    public ResponseEntity<JobDtos.JobResponse> createJob(
            @Valid @RequestBody JobDtos.CreateJobRequest request
    ) {
        validateCron(request.getCronExpression());
        ZonedDateTime now = ZonedDateTime.now(ZoneId.systemDefault());
        Instant nextRun = CronExpression.parse(request.getCronExpression()).next(now).toInstant();

        JobDefinition job = JobDefinition.builder()
                .name(request.getName())
                .cronExpression(request.getCronExpression())
                .status(JobStatus.ACTIVE)
                .targetUrl(request.getTargetUrl())
                .httpMethod(request.getHttpMethod())
                .body(request.getBody())
                .headersJson(request.getHeadersJson())
                .maxRetries(Optional.ofNullable(request.getMaxRetries()).orElse(3))
                .nextRunAt(nextRun)
                .build();

        job = jobDefinitionRepository.save(job);

        return ResponseEntity
                .created(URI.create("/api/jobs/" + job.getId()))
                .body(JobDtos.JobResponse.fromEntity(job));
    }

    @GetMapping
    public List<JobDtos.JobResponse> listJobs() {
        return jobDefinitionRepository.findAll().stream()
                .map(JobDtos.JobResponse::fromEntity)
                .toList();
    }

    @GetMapping("/{id}")
    public ResponseEntity<JobDtos.JobResponse> getJob(@PathVariable("id") Long id) {
        return jobDefinitionRepository.findById(id)
                .map(JobDtos.JobResponse::fromEntity)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PutMapping("/{id}")
    public ResponseEntity<JobDtos.JobResponse> updateJob(
            @PathVariable("id") Long id,
            @Valid @RequestBody JobDtos.UpdateJobRequest request
    ) {
        return jobDefinitionRepository.findById(id)
                .map(existing -> applyUpdates(existing, request))
                .map(jobDefinitionRepository::save)
                .map(JobDtos.JobResponse::fromEntity)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    @PostMapping("/{id}/pause")
    public ResponseEntity<JobDtos.JobResponse> pauseJob(@PathVariable("id") Long id) {
        return changeStatus(id, JobStatus.PAUSED);
    }

    @PostMapping("/{id}/resume")
    public ResponseEntity<JobDtos.JobResponse> resumeJob(@PathVariable("id") Long id) {
        return changeStatus(id, JobStatus.ACTIVE);
    }

    @DeleteMapping("/{id}")
    public ResponseEntity<Void> deleteJob(@PathVariable("id") Long id) {
        if (!jobDefinitionRepository.existsById(id)) {
            return ResponseEntity.notFound().build();
        }
        jobDefinitionRepository.deleteById(id);
        return ResponseEntity.noContent().build();
    }

    private ResponseEntity<JobDtos.JobResponse> changeStatus(Long id, JobStatus newStatus) {
        return jobDefinitionRepository.findById(id)
                .map(job -> {
                    job.setStatus(newStatus);
                    return jobDefinitionRepository.save(job);
                })
                .map(JobDtos.JobResponse::fromEntity)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }

    private JobDefinition applyUpdates(JobDefinition job, JobDtos.UpdateJobRequest request) {
        if (request.getName() != null) {
            job.setName(request.getName());
        }
        if (request.getCronExpression() != null) {
            validateCron(request.getCronExpression());
            job.setCronExpression(request.getCronExpression());
            ZonedDateTime now = ZonedDateTime.now(ZoneId.systemDefault());
            Instant next = CronExpression.parse(request.getCronExpression()).next(now).toInstant();
            job.setNextRunAt(next);
        }
        if (request.getTargetUrl() != null) {
            job.setTargetUrl(request.getTargetUrl());
        }
        if (request.getHttpMethod() != null) {
            job.setHttpMethod(request.getHttpMethod());
        }
        if (request.getBody() != null) {
            job.setBody(request.getBody());
        }
        if (request.getHeadersJson() != null) {
            job.setHeadersJson(request.getHeadersJson());
        }
        if (request.getMaxRetries() != null) {
            job.setMaxRetries(request.getMaxRetries());
        }
        if (request.getStatus() != null) {
            job.setStatus(request.getStatus());
        }
        return job;
    }

    private void validateCron(String cronExpression) {
        CronExpression.parse(cronExpression);
    }
}

