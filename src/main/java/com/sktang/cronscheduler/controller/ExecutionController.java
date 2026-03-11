package com.sktang.cronscheduler.controller;

import com.sktang.cronscheduler.dto.ExecutionDtos;
import com.sktang.cronscheduler.model.JobExecution;
import com.sktang.cronscheduler.repository.JobExecutionRepository;
import lombok.RequiredArgsConstructor;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RequestParam;
import org.springframework.web.bind.annotation.RestController;

@RestController
@RequestMapping("/api/executions")
@RequiredArgsConstructor
public class ExecutionController {

    private final JobExecutionRepository jobExecutionRepository;

    @GetMapping
    public ExecutionDtos.ExecutionPageResponse listExecutions(
            @RequestParam(defaultValue = "0") int page,
            @RequestParam(defaultValue = "20") int size
    ) {
        Page<JobExecution> result = jobExecutionRepository.findAll(
                PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "createdAt"))
        );
        return ExecutionDtos.ExecutionPageResponse.fromPage(result);
    }

    @GetMapping("/{id}")
    public ResponseEntity<ExecutionDtos.ExecutionResponse> getExecution(@PathVariable("id") Long id) {
        return jobExecutionRepository.findById(id)
                .map(ExecutionDtos.ExecutionResponse::fromEntity)
                .map(ResponseEntity::ok)
                .orElseGet(() -> ResponseEntity.notFound().build());
    }
}

