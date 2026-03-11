package com.sktang.cronscheduler.worker;

import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.sktang.cronscheduler.model.ExecutionStatus;
import com.sktang.cronscheduler.model.JobDefinition;
import com.sktang.cronscheduler.model.JobExecution;
import com.sktang.cronscheduler.queue.ExecutionMessage;
import com.sktang.cronscheduler.queue.ExecutionQueue;
import com.sktang.cronscheduler.repository.JobDefinitionRepository;
import com.sktang.cronscheduler.repository.JobExecutionRepository;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Profile;
import org.springframework.http.HttpEntity;
import org.springframework.http.HttpHeaders;
import org.springframework.http.HttpMethod;
import org.springframework.http.ResponseEntity;
import org.springframework.scheduling.annotation.Scheduled;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;
import org.springframework.web.client.RestTemplate;

import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.time.Instant;
import java.util.Map;

@Component
@Profile("worker")
@RequiredArgsConstructor
@Slf4j
public class JobWorker {

    private final ExecutionQueue executionQueue;
    private final JobExecutionRepository jobExecutionRepository;
    private final JobDefinitionRepository jobDefinitionRepository;
    private final RestTemplate restTemplate = new RestTemplate();
    private final ObjectMapper objectMapper;

    @Value("${worker.max-backoff-seconds:60}")
    private int maxBackoffSeconds;

    @Scheduled(fixedDelayString = "${worker.poll-interval-ms:1000}")
    public void pollAndExecute() {
        ExecutionMessage message = executionQueue.poll();

        if (message == null) {
            return;
        }

        handleMessage(message);
    }

    @Transactional
    protected void handleMessage(ExecutionMessage message) {
        JobExecution execution = jobExecutionRepository.findById(message.getExecutionId())
                .orElse(null);
        if (execution == null) {
            log.warn("Execution {} not found, skipping", message.getExecutionId());
            return;
        }

        JobDefinition job = jobDefinitionRepository.findById(message.getJobId())
                .orElse(null);
        if (job == null) {
            log.warn("Job {} not found for execution {}", message.getJobId(), message.getExecutionId());
            return;
        }

        execution.setStartedAt(Instant.now());
        execution.setStatus(ExecutionStatus.RUNNING);
        execution.setAttempt(message.getAttempt());
        jobExecutionRepository.save(execution);

        try {
            HttpHeaders headers = buildHeaders(job.getHeadersJson());
            HttpMethod method = HttpMethod.valueOf(job.getHttpMethod().name());
            HttpEntity<String> entity = new HttpEntity<>(job.getBody(), headers);

            ResponseEntity<String> response = restTemplate.exchange(
                    job.getTargetUrl(),
                    method,
                    entity,
                    String.class
            );

            execution.setHttpStatus(response.getStatusCode().value());
            execution.setResponseBodySnippet(snippet(response.getBody()));
            execution.setStatus(ExecutionStatus.SUCCESS);
            execution.setFinishedAt(Instant.now());
            jobExecutionRepository.save(execution);

            log.info("Execution {} for job {} succeeded with status {}",
                    execution.getId(), job.getId(), response.getStatusCode());
        } catch (Exception e) {
            log.warn("Execution {} for job {} failed: {}", execution.getId(), job.getId(), e.getMessage());
            handleFailure(job, execution, e);
        }
    }

    private void handleFailure(JobDefinition job, JobExecution execution, Exception e) {
        int nextAttempt = execution.getAttempt() + 1;
        execution.setStatus(ExecutionStatus.FAILED);
        execution.setErrorMessage(e.getMessage());
        execution.setFinishedAt(Instant.now());
        jobExecutionRepository.save(execution);

        if (nextAttempt <= job.getMaxRetries()) {
            int backoffSeconds = Math.min((int) Math.pow(2, nextAttempt), maxBackoffSeconds);
            log.info("Retrying execution {} for job {} in {} seconds (attempt {}/{})",
                    execution.getId(), job.getId(), backoffSeconds, nextAttempt, job.getMaxRetries());

            Runnable retryTask = () -> {
                try {
                    Thread.sleep(Duration.ofSeconds(backoffSeconds).toMillis());
                    ExecutionMessage retryMessage =
                            new ExecutionMessage(execution.getId(), job.getId(), nextAttempt);
                    executionQueue.enqueue(retryMessage);
                } catch (InterruptedException interruptedException) {
                    Thread.currentThread().interrupt();
                }
            };

            // Ensure the retry scheduling happens only after the surrounding transaction
            // has been committed so that workers always see the updated FAILED state.
            if (TransactionSynchronizationManager.isActualTransactionActive()) {
                TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                    @Override
                    public void afterCommit() {
                        new Thread(retryTask).start();
                    }
                });
            } else {
                new Thread(retryTask).start();
            }
        }
    }

    private HttpHeaders buildHeaders(String headersJson) {
        HttpHeaders headers = new HttpHeaders();
        if (headersJson == null || headersJson.isBlank()) {
            return headers;
        }
        try {
            Map<String, String> map = objectMapper.readValue(
                    headersJson,
                    new TypeReference<Map<String, String>>() {
                    });
            map.forEach(headers::add);
        } catch (Exception e) {
            log.warn("Failed to parse headers JSON, ignoring: {}", e.getMessage());
        }
        return headers;
    }

    private String snippet(String body) {
        if (body == null) {
            return null;
        }
        byte[] bytes = body.getBytes(StandardCharsets.UTF_8);
        int maxLen = Math.min(bytes.length, 2000);
        return new String(bytes, 0, maxLen, StandardCharsets.UTF_8);
    }
}

