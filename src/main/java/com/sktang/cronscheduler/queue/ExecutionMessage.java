package com.sktang.cronscheduler.queue;

import lombok.AllArgsConstructor;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@NoArgsConstructor
@AllArgsConstructor
public class ExecutionMessage {
    private Long executionId;
    private Long jobId;
    private int attempt;
}

