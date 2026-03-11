package com.sktang.cronscheduler.dto;

import com.sktang.cronscheduler.model.HttpMethodType;
import com.sktang.cronscheduler.model.JobDefinition;
import com.sktang.cronscheduler.model.JobStatus;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Builder;
import lombok.Value;
import lombok.extern.jackson.Jacksonized;

import java.time.Instant;

public class JobDtos {

    @Value
    @Builder
    @Jacksonized
    public static class CreateJobRequest {
        @NotBlank
        String name;

        /**
         * Cron expression in standard Spring format.
         */
        @NotBlank
        String cronExpression;

        @NotBlank
        String targetUrl;

        @NotNull
        HttpMethodType httpMethod;

        String body;

        /**
         * Optional JSON object of headers.
         */
        String headersJson;

        @Min(0)
        Integer maxRetries;
    }

    @Value
    @Builder
    @Jacksonized
    public static class UpdateJobRequest {
        String name;
        String cronExpression;
        String targetUrl;
        HttpMethodType httpMethod;
        String body;
        String headersJson;
        Integer maxRetries;
        JobStatus status;
    }

    @Value
    @Builder
    public static class JobResponse {
        Long id;
        String name;
        String cronExpression;
        JobStatus status;
        String targetUrl;
        HttpMethodType httpMethod;
        String body;
        String headersJson;
        Integer maxRetries;
        Instant nextRunAt;
        Instant createdAt;
        Instant updatedAt;

        public static JobResponse fromEntity(JobDefinition job) {
            return JobResponse.builder()
                    .id(job.getId())
                    .name(job.getName())
                    .cronExpression(job.getCronExpression())
                    .status(job.getStatus())
                    .targetUrl(job.getTargetUrl())
                    .httpMethod(job.getHttpMethod())
                    .body(job.getBody())
                    .headersJson(job.getHeadersJson())
                    .maxRetries(job.getMaxRetries())
                    .nextRunAt(job.getNextRunAt())
                    .createdAt(job.getCreatedAt())
                    .updatedAt(job.getUpdatedAt())
                    .build();
        }
    }
}

