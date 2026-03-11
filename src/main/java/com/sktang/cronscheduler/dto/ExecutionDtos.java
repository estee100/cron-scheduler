package com.sktang.cronscheduler.dto;

import com.sktang.cronscheduler.model.ExecutionStatus;
import com.sktang.cronscheduler.model.JobExecution;
import lombok.Builder;
import lombok.Value;
import org.springframework.data.domain.Page;

import java.time.Instant;
import java.util.List;

public class ExecutionDtos {

    @Value
    @Builder
    public static class ExecutionResponse {
        Long id;
        Long jobId;
        Instant scheduledFor;
        Instant startedAt;
        Instant finishedAt;
        ExecutionStatus status;
        Integer attempt;
        Integer httpStatus;
        String errorMessage;
        String responseBodySnippet;

        public static ExecutionResponse fromEntity(JobExecution exec) {
            return ExecutionResponse.builder()
                    .id(exec.getId())
                    .jobId(exec.getJob().getId())
                    .scheduledFor(exec.getScheduledFor())
                    .startedAt(exec.getStartedAt())
                    .finishedAt(exec.getFinishedAt())
                    .status(exec.getStatus())
                    .attempt(exec.getAttempt())
                    .httpStatus(exec.getHttpStatus())
                    .errorMessage(exec.getErrorMessage())
                    .responseBodySnippet(exec.getResponseBodySnippet())
                    .build();
        }
    }

    @Value
    @Builder
    public static class ExecutionPageResponse {
        List<ExecutionResponse> items;
        int page;
        int size;
        long totalElements;
        int totalPages;

        public static ExecutionPageResponse fromPage(Page<JobExecution> page) {
            List<ExecutionResponse> items = page.getContent().stream()
                    .map(ExecutionResponse::fromEntity)
                    .toList();
            return ExecutionPageResponse.builder()
                    .items(items)
                    .page(page.getNumber())
                    .size(page.getSize())
                    .totalElements(page.getTotalElements())
                    .totalPages(page.getTotalPages())
                    .build();
        }
    }
}

